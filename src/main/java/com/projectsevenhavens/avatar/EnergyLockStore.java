package com.projectsevenhavens.avatar;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.logging.Logger;

/**
 * UUID and absolute expiry only. No profile writes, online-player references or
 * Bukkit calls on the writer. Mutations and completion checks run on the server
 * thread. A slow write coalesces later edits into the next immutable snapshot.
 */
final class EnergyLockStore implements AutoCloseable {
    static final long SEVERED = Long.MAX_VALUE;
    private static final String HEADER = "# ProjectSevenHavens energy locks v1";
    private final Path file;
    private final Logger log;
    private volatile Map<UUID, Long> locks;
    private long nextExpiry = SEVERED;
    private CompletableFuture<Void> writing;
    private boolean dirty;
    private long retryAt;

    EnergyLockStore(Path file, Logger log) {
        this.file = file;
        this.log = log;
        Map<UUID, Long> loaded = new HashMap<>();
        if (!Files.notExists(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                if (!HEADER.equals(reader.readLine())) throw new IOException("Unexpected energy lock format");
                for (String line; (line = reader.readLine()) != null;) {
                    String[] parts = line.split("\\t", -1);
                    if (parts.length != 2) throw new IOException("Incomplete energy lock");
                    UUID id = UUID.fromString(parts[0]);
                    long until = parts[1].equals("severed") ? SEVERED : Long.parseLong(parts[1]);
                    if (!id.toString().equalsIgnoreCase(parts[0]) || until <= 0 || loaded.put(id, until) != null)
                        throw new IOException("Invalid or duplicate energy lock");
                    nextExpiry = Math.min(nextExpiry, until);
                }
            } catch (IOException | IllegalArgumentException error) {
                // Never replace an unreadable restriction file with an empty set.
                throw new IllegalStateException("Cannot load energy-locks.tsv. Check its format and file access.");
            }
        }
        locks = Map.copyOf(loaded);
    }

    long deadline(UUID id) {
        return locks.getOrDefault(id, 0L);
    }

    boolean writable() {
        return retryAt == 0;
    }

    void set(UUID id, long until) {
        var changed = new HashMap<>(locks);
        if (until == 0) changed.remove(id);
        else changed.put(id, until);
        publish(changed);
    }

    List<UUID> tick() {
        long now = System.currentTimeMillis();
        if (now < nextExpiry) {
            pump(now);
            return List.of();
        }
        var expired = new ArrayList<UUID>();
        var changed = new HashMap<>(locks);
        for (var entry : locks.entrySet()) {
            if (entry.getValue() > now) continue;
            expired.add(entry.getKey());
            changed.remove(entry.getKey());
        }
        publish(changed);
        return expired;
    }

    private void publish(Map<UUID, Long> changed) {
        locks = Map.copyOf(changed);
        nextExpiry = SEVERED;
        for (long until : locks.values()) nextExpiry = Math.min(nextExpiry, until);
        dirty = true;
        pump(System.currentTimeMillis());
    }

    private void pump(long now) {
        if (writing != null) {
            if (!writing.isDone()) return;
            finishWrite();
        }
        if (!dirty || now < retryAt) return;
        dirty = false;
        var snapshot = locks;
        writing = CompletableFuture.runAsync(() -> write(snapshot));
    }

    private void write(Map<UUID, Long> snapshot) {
        try {
            Path tmp = Files.createTempFile(file.getParent(), "energy-locks-", ".tmp");
            try {
                try (var out = Files.newBufferedWriter(tmp)) {
                    out.write(HEADER);
                    out.newLine();
                    for (var entry : snapshot.entrySet()) {
                        long until = entry.getValue();
                        out.write(entry.getKey() + "\t" + (until == SEVERED ? "severed" : Long.toString(until)));
                        out.newLine();
                    }
                }
                try (var channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                replace(tmp);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    // A concurrent read can briefly deny rename on Windows. Retry only on the writer thread.
    private void replace(Path tmp) throws IOException {
        for (int attempt = 0; ; attempt++) {
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AccessDeniedException busy) {
                if (attempt == 3) throw busy;
                try {
                    Thread.sleep(10L << (2 * attempt));
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw busy;
                }
            }
        }
    }

    private void finishWrite() {
        try {
            writing.join();
            if (retryAt != 0) log.info("Energy lock storage recovered.");
            retryAt = 0;
        } catch (CompletionException error) {
            if (retryAt == 0) log.severe("Cannot persist energy locks. Check write access and disk space. Retrying.");
            dirty = true;
            retryAt = System.currentTimeMillis() + 5000;
        } finally {
            writing = null;
        }
    }

    /** Only full plugin shutdown waits for disk. A settings reload keeps this store. */
    @Override public void close() {
        if (writing != null) finishWrite();
        if (dirty) {
            pump(Long.MAX_VALUE);
            finishWrite();
            if (dirty) log.severe("Energy lock changes could not be saved before shutdown.");
        }
    }
}
