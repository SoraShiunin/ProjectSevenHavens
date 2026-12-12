package com.projectsevenhavens.util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32C;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ProjectSevenHavens;

/**
 * Keep each non-tile block's original and exact visible data in the same native chunk save
 * as its edit. Live layers keep distinct handles, while an unchanged visible state can
 * share the same saved restoration. No separate world file or plugin chunk ticket is needed.
 */
final class TerrainRecovery {
    private TerrainRecovery() {}

    private static final String PREFIX = "terrain_";
    private static final int MAX_PER_CHUNK = 2048;
    private static final int MAX_DATA = 2048;
    private static final int MAX_PENDING = 65536;
    private static final Map<ChunkId, Integer> counts = new HashMap<>();
    private static final LinkedHashSet<ChunkId> discovery = new LinkedHashSet<>();
    private static final Set<ChunkId> announced = new HashSet<>();
    private static final LinkedHashMap<Cell, Proof> pending = new LinkedHashMap<>();
    private static final Map<ChunkId, Set<Cell>> pendingByChunk = new HashMap<>();
    private static boolean draining;
    private static boolean probing;
    private static boolean warned;

    private record ChunkId(UUID world, int x, int z) {
        static ChunkId at(Chunk chunk) {
            return new ChunkId(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
        }
    }

    private record Cell(UUID world, int x, int y, int z) {
        static Cell at(Block block) {
            return new Cell(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        NamespacedKey key() {
            return new NamespacedKey(ProjectSevenHavens.plugin, PREFIX + (x & 15) + "_" + y + "_" + (z & 15));
        }

        ChunkId chunk() {
            return new ChunkId(world, x >> 4, z >> 4);
        }
    }

    record Proof(String encoded, String original, String installed) {}

    private static String checksum(String value) {
        CRC32C crc = new CRC32C();
        crc.update(value.getBytes(StandardCharsets.UTF_8));
        return Long.toHexString(crc.getValue());
    }

    private static void warn() {
        if (warned) return;
        warned = true;
        ProjectSevenHavens.plugin.getLogger().warning(
                "A temporary terrain record could not be verified or exceeded a recovery limit. Its cell was left unchanged.");
    }

    static Proof proof(Block block, BlockData original, BlockData installed) {
        if (original.equals(installed)) return null;
        String before = original.getAsString(), after = installed.getAsString();
        String body = "1|" + UUID.randomUUID() + "|" + block.getWorld().getUID() + "|" + block.getWorld().getKey()
                + "|" + block.getX() + "|" + block.getY() + "|" + block.getZ() + "|" + before + "|" + after;
        return new Proof(body + "|" + checksum(body), before, after);
    }

    private static Map.Entry<Cell, Proof> read(Chunk chunk, PersistentDataContainer data, NamespacedKey key) {
        if (!data.has(key, PersistentDataType.STRING)) return null;
        String encoded = data.get(key, PersistentDataType.STRING);
        if (encoded == null || encoded.length() > MAX_DATA * 2 + 512) return null;
        String[] parts = encoded.split("\\|", -1);
        if (parts.length != 10 || !"1".equals(parts[0]) || parts[7].length() > MAX_DATA || parts[8].length() > MAX_DATA
                || !checksum(encoded.substring(0, encoded.lastIndexOf('|'))).equals(parts[9])) return null;
        try {
            World world = chunk.getWorld();
            if (!UUID.fromString(parts[1]).toString().equals(parts[1]) || !world.getUID().toString().equals(parts[2])
                    || !world.getKey().toString().equals(parts[3])) return null;
            Cell cell = new Cell(world.getUID(), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]), Integer.parseInt(parts[6]));
            if (cell.x >> 4 != chunk.getX() || cell.z >> 4 != chunk.getZ() || !cell.key().equals(key)
                    || cell.y < world.getMinHeight() || cell.y >= world.getMaxHeight()) return null;
            return Map.entry(cell, new Proof(encoded, parts[7], parts[8]));
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    /** Only after an isChunkLoaded check on the server thread. CraftBlock.getChunk() requests FULL. */
    private static Chunk wrapper(Block block) {
        return block.getWorld().getChunkAt(block.getX() >> 4, block.getZ() >> 4, false);
    }

    static boolean current(Block block, Proof proof) {
        if (proof == null) return true;
        if (!TempBlock.loaded(block)) return false;
        var data = wrapper(block).getPersistentDataContainer();
        var key = Cell.at(block).key();
        return data.has(key, PersistentDataType.STRING) && proof.encoded.equals(data.get(key, PersistentDataType.STRING));
    }

    static boolean hasRecord(Block block) {
        return TempBlock.loaded(block) && wrapper(block).getPersistentDataContainer().has(Cell.at(block).key());
    }

    private static void remember(Cell cell, Proof proof) {
        if (pending.put(cell, proof) == null)
            pendingByChunk.computeIfAbsent(cell.chunk(), ignored -> new HashSet<>()).add(cell);
    }

    private static void forget(Cell cell) {
        if (pending.remove(cell) == null) return;
        var id = cell.chunk();
        var cells = pendingByChunk.get(id);
        if (cells != null && cells.remove(cell) && cells.isEmpty()) pendingByChunk.remove(id);
    }

    /** Change only the generation the caller actually owns. A pending or malformed proof fences a new cast. */
    static boolean replace(Block block, Proof previous, Proof next) {
        if (!TempBlock.loaded(block)) return false;
        Chunk chunk = wrapper(block);
        var data = chunk.getPersistentDataContainer();
        Cell cell = Cell.at(block);
        var key = cell.key();
        if (previous == null ? data.has(key) : !data.has(key, PersistentDataType.STRING)
                || !previous.encoded.equals(data.get(key, PersistentDataType.STRING))) return false;
        if (previous == next) return true;
        ChunkId id = ChunkId.at(chunk);
        if (next != null) {
            if (previous == null && discovery.contains(id) && !counts.containsKey(id)) {
                // A cast can precede this chunk's queued scan. Count the already saved cells once.
                int count = 0;
                for (var existing : data.getKeys())
                    if (existing.getNamespace().equals(key.getNamespace()) && existing.getKey().startsWith(PREFIX)) count++;
                counts.put(id, count);
            }
            if (next.original.length() > MAX_DATA || next.installed.length() > MAX_DATA
                    || previous == null && counts.getOrDefault(id, 0) >= MAX_PER_CHUNK) {
                warn();
                return false;
            }
            data.set(key, PersistentDataType.STRING, next.encoded);
            if (previous == null) counts.merge(id, 1, Integer::sum);
        } else {
            data.remove(key);
            counts.computeIfPresent(id, (ignored, count) -> count <= 1 ? null : count - 1);
        }
        forget(cell);
        return true;
    }

    static void displaced(Block block) {
        if (block == null || !TempBlock.loaded(block)) return;
        Cell cell = Cell.at(block);
        Proof proof = pending.get(cell);
        // A confirmed player placement also wins before the recovery scan or when the
        // pending queue is full. Never remove an unrecognized or malformed record.
        if (proof == null || !current(block, proof)) {
            Chunk chunk = wrapper(block);
            var entry = read(chunk, chunk.getPersistentDataContainer(), cell.key());
            if (entry == null || !entry.getKey().equals(cell)) return;
            proof = entry.getValue();
        }
        replace(block, proof, null);
    }

    static boolean owns(Block block, BlockData before, boolean edit) {
        if (block == null || probing || pending.isEmpty() && discovery.isEmpty()) return false;
        Cell cell = Cell.at(block);
        Proof proof = pending.get(cell);
        if (proof == null) {
            ChunkId id = cell.chunk();
            // Neighbor physics may run inside the load callback. Only explicit edit events can
            // check this cell before the next manager pass. Never claim an entire unknown chunk.
            if (!discovery.contains(id) || !edit && announced.contains(id)) return false;
        }
        if (!TempBlock.loaded(block)) return false;
        probing = true;
        try {
            if (proof == null) {
                // Admission to the recovery queue can lag behind play. Resolve this one key
                // directly without scanning the chunk, adopting a lease or writing any state.
                Chunk chunk = wrapper(block);
                var entry = read(chunk, chunk.getPersistentDataContainer(), cell.key());
                if (entry == null || !cell.equals(entry.getKey())) return false;
                proof = entry.getValue();
            } else if (!current(block, proof)) return false;
            return proof.installed.equals((before == null ? block.getBlockData() : before).getAsString());
        } finally {
            probing = false;
        }
    }

    /** ChunkLoadEvent can run inside Spigot's ticket iteration. Even reading chunk PDC
     * there requests a native handle. Retain only coordinates and a world identifier. */
    static void queue(Chunk chunk) {
        ChunkId id = ChunkId.at(chunk);
        announced.add(id);
        discovery.add(id);
    }

    private static void drainDiscovery() {
        if (discovery.isEmpty() || pending.size() >= MAX_PENDING) return;
        // Take the whole batch before accessing Bukkit. A nested load always waits for another tick.
        int size = Math.min(32, discovery.size());
        var batch = new ArrayList<ChunkId>(size);
        for (var id : discovery) {
            batch.add(id);
            if (batch.size() == size) break;
        }
        for (var id : batch) {
            if (!discovery.contains(id) || announced.contains(id)) continue;
            World world = Bukkit.getWorld(id.world);
            if (world == null || !world.isChunkLoaded(id.x, id.z)) {
                discovery.remove(id);
                continue;
            }
            try {
                // On Spigot this overload returns a wrapper without a load/generation request.
                TempBlock.retryInChunk(world.getChunkAt(id.x, id.z, false));
            } catch (RuntimeException interrupted) {
                discovery.addLast(id);
                warn();
            }
        }
    }

    static void discover(Chunk chunk) {
        if (!chunk.getWorld().isChunkLoaded(chunk.getX(), chunk.getZ())) return;
        ChunkId id = ChunkId.at(chunk);
        // Keep the chunk eligible for exact queries until every proof is accounted for.
        announced.remove(id);
        discovery.add(id);
        boolean incomplete = false;
        var plugin = ProjectSevenHavens.plugin;
        String namespace = new NamespacedKey(plugin, "terrain").getNamespace();
        int count = 0;
        var data = chunk.getPersistentDataContainer();
        for (var key : data.getKeys()) {
            if (!key.getNamespace().equals(namespace) || !key.getKey().startsWith(PREFIX)) continue;
            count++;
            var entry = read(chunk, data, key);
            if (entry == null) {
                warn();
                continue;
            }
            var cell = entry.getKey();
            if (TempBlock.get(chunk.getBlock(cell.x & 15, cell.y, cell.z & 15)) != null) continue;
            if (pending.size() >= MAX_PENDING && !pending.containsKey(cell)) {
                // Apply backpressure without losing the remainder or creating per-event tasks.
                incomplete = true;
                continue;
            }
            remember(cell, entry.getValue());
        }
        if (count > 0) counts.put(id, count);
        else counts.remove(id);
        if (incomplete || announced.contains(id)) discovery.addLast(id);
        else discovery.remove(id);
    }

    static void unload(Chunk chunk) {
        ChunkId id = ChunkId.at(chunk);
        announced.remove(id);
        discovery.remove(id);
        counts.remove(id);
        var cells = pendingByChunk.remove(id);
        if (cells != null) cells.forEach(pending::remove);
    }

    static void unload(World world) {
        announced.removeIf(id -> id.world.equals(world.getUID()));
        discovery.removeIf(id -> id.world.equals(world.getUID()));
        pendingByChunk.keySet().removeIf(id -> id.world.equals(world.getUID()));
        counts.keySet().removeIf(id -> id.world.equals(world.getUID()));
        pending.keySet().removeIf(cell -> cell.world.equals(world.getUID()));
    }

    static void reset() {
        announced.clear();
        discovery.clear();
        pendingByChunk.clear();
        pending.clear();
        counts.clear();
        warned = false;
    }

    static void tick() {
        if (draining) return;
        draining = true;
        try {
            announced.clear();
            drainDiscovery();
            retrySavedCells();
        } finally {
            draining = false;
        }
    }

    private static void retrySavedCells() {
        int budget = Math.min(16, pending.size());
        while (budget-- > 0 && !pending.isEmpty()) {
            var entry = pending.firstEntry();
            Cell cell = entry.getKey();
            Proof proof = entry.getValue();
            forget(cell);
            World world = Bukkit.getWorld(cell.world);
            // A future load will rediscover the native marker. Never request that load here.
            if (world == null || !world.isChunkLoaded(cell.x >> 4, cell.z >> 4)
                    || cell.y < world.getMinHeight() || cell.y >= world.getMaxHeight()) continue;
            try {
                Block block = world.getBlockAt(cell.x, cell.y, cell.z);
                if (TempBlock.get(block) != null || !current(block, proof)) continue;
                String actual = block.getBlockData().getAsString();
                if (!actual.equals(proof.installed) || actual.equals(proof.original) || block.getState() instanceof TileState) {
                    replace(block, proof, null);
                    continue;
                }
                BlockData original = Bukkit.createBlockData(proof.original);
                if (!original.getAsString().equals(proof.original) || original.createBlockState() instanceof TileState) {
                    warn();
                    continue;
                }
                if (TempBlock.occupied(block, original)) {
                    remember(cell, proof);
                    continue;
                }
                block.setBlockData(original, false);
                if (!TempBlock.loaded(block) || !current(block, proof)) continue;
                if (block.getBlockData().getAsString().equals(proof.installed)) remember(cell, proof);
                else replace(block, proof, null);
            } catch (IllegalArgumentException invalid) {
                warn();
            } catch (RuntimeException unavailable) {
                if (!pending.containsKey(cell)) remember(cell, proof);
                warn();
            }
        }
    }
}
