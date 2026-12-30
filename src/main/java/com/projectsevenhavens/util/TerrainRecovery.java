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
import org.bukkit.Material;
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
    private static final int MAX_DATA = 2048;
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

    record Proof(String encoded, String original, String installed) {
        boolean matchesInstalled(BlockData visible) {
            return matchesInstalled(visible, visible.getAsString());
        }

        private boolean matchesInstalled(BlockData visible, String actual) {
            if (installed.equals(actual)) return true;
            // A saved flame may have aged before unload. Never reclaim a restored cell
            // or let a partial or noncanonical record stand in for the installed state.
            if (visible.getMaterial() != Material.FIRE || original.equals(actual)
                    || !installed.startsWith("minecraft:fire[")) return false;
            try {
                BlockData expected = Bukkit.createBlockData(installed);
                return installed.equals(expected.getAsString()) && TempBlock.matchesInstalled(expected, visible);
            } catch (IllegalArgumentException malformed) {
                warn();
                return false;
            }
        }
    }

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
        var liveBranch680 = BloodGate.TerrainRecovery_read_branch1.observe(encoded == null);
        if (liveBranch680.probe == 2) liveBranch680 = liveBranch680.observe(encoded.length() > MAX_DATA * 2 + 512);
        if (liveBranch680.accept()) return null;
        String[] parts = encoded.split("\\|", -1);
        var gate2378 = BloodGate.TerrainRecovery_proof_gate1.observe(parts.length != 10);
        if (gate2378.probe == 2) gate2378 = gate2378.observe("1".equals(parts[0]));
        if (gate2378.probe == 3) gate2378 = gate2378.observe(parts[7].length() > MAX_DATA);
        if (gate2378.probe == 4) gate2378 = gate2378.observe(parts[8].length() > MAX_DATA);
        if (gate2378.probe == 5) gate2378 = gate2378.observe(checksum(encoded.substring(0, encoded.lastIndexOf('|'))).equals(parts[9]));
        if (gate2378.accept()) return null;
        try {
            World world = chunk.getWorld();
            var gate2379 = BloodGate.TerrainRecovery_proof_gate2.observe(UUID.fromString(parts[1]).toString().equals(parts[1]));
            if (gate2379.probe == 2) gate2379 = gate2379.observe(world.getUID().toString().equals(parts[2]));
            if (gate2379.probe == 3) gate2379 = gate2379.observe(world.getKey().toString().equals(parts[3]));
            if (gate2379.accept()) return null;
            Cell cell = new Cell(world.getUID(), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]), Integer.parseInt(parts[6]));
            if (!BloodRules.recover_record_cell(cell.x, cell.y, cell.z, chunk.getX(), chunk.getZ(),
                    world.getMinHeight(), world.getMaxHeight(), cell.key().equals(key))) return null;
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
        var decision1146 = BloodGate.TerrainRecovery_current_decision1.observe(data.has(key, PersistentDataType.STRING));
        if (decision1146.probe == 2) decision1146 = decision1146.observe(proof.encoded.equals(data.get(key, PersistentDataType.STRING)));
        return decision1146.accept();
    }

    static boolean hasRecord(Block block) {
        var policy = BloodGate.TerrainRecovery_hasRecord;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TempBlock.loaded(block);
                case 2 -> wrapper(block).getPersistentDataContainer().has(Cell.at(block).key());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static void remember(Cell cell, Proof proof) {
        if (pending.put(cell, proof) == null)
            pendingByChunk.computeIfAbsent(cell.chunk(), ignored -> new HashSet<>()).add(cell);
    }

    private static void forget(Cell cell) {
        if (pending.remove(cell) == null) return;
        var id = cell.chunk();
        var cells = pendingByChunk.get(id);
        var effectGate458 = BloodGate.TerrainRecovery_forget_effect1.observe(cells != null);
        if (effectGate458.probe == 2) effectGate458 = effectGate458.observe(cells.remove(cell));
        if (effectGate458.probe == 3) effectGate458 = effectGate458.observe(cells.isEmpty());
        if (effectGate458.accept()) pendingByChunk.remove(id);
    }

    /** Change only the generation the caller actually owns. A pending or malformed proof fences a new cast. */
    static boolean replace(Block block, Proof previous, Proof next) {
        if (!TempBlock.loaded(block)) return false;
        Chunk chunk = wrapper(block);
        var data = chunk.getPersistentDataContainer();
        Cell cell = Cell.at(block);
        var key = cell.key();
        boolean exists = previous == null ? data.has(key) : data.has(key, PersistentDataType.STRING);
        var decision1147 = BloodGate.TerrainRecovery_replace_decision1.observe(previous != null);
        if (decision1147.probe == 2) decision1147 = decision1147.observe(exists);
        if (decision1147.probe == 3) decision1147 = decision1147.observe(previous.encoded.equals(data.get(key, PersistentDataType.STRING)));
        boolean matches = decision1147.accept();
        int action = BloodRules.recover_proof(previous != null, exists, matches, previous == next, next != null);
        if (action == 0) return false;
        if (action == BloodRules.RECOVER_OP_UNCHANGED) return true;
        ChunkId id = ChunkId.at(chunk);
        if (action != BloodRules.RECOVER_OP_ERASE) {
            var decision1148 = BloodGate.TerrainRecovery_replace_decision2.observe(action == BloodRules.RECOVER_OP_INSERT);
            if (decision1148.probe == 2) decision1148 = decision1148.observe(discovery.contains(id));
            if (decision1148.probe == 3) decision1148 = decision1148.observe(counts.containsKey(id));
            if (decision1148.accept()) {
                // A cast can precede this chunk's queued scan. Count the already saved cells once.
                int count = 0;
                for (var existing : data.getKeys())
                    {
                        var liveBranch681 = BloodGate.TerrainRecovery_replace_branch1.observe(existing.getNamespace().equals(key.getNamespace()));
                        if (liveBranch681.probe == 2) liveBranch681 = liveBranch681.observe(existing.getKey().startsWith(PREFIX));
                        if (liveBranch681.accept()) count++;
                    }
                counts.put(id, count);
            }
            if (!BloodRules.terrain_record_allowed(next.original.length(), next.installed.length(),
                    counts.getOrDefault(id, 0), previous != null)) {
                warn();
                return false;
            }
            data.set(key, PersistentDataType.STRING, next.encoded);
            if (action == BloodRules.RECOVER_OP_INSERT) counts.merge(id, 1, Integer::sum);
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
        var liveBranch682 = BloodGate.TerrainRecovery_displaced_branch1.observe(proof == null);
        if (liveBranch682.probe == 2) liveBranch682 = liveBranch682.observe(current(block, proof));
        if (liveBranch682.accept()) {
            Chunk chunk = wrapper(block);
            var entry = read(chunk, chunk.getPersistentDataContainer(), cell.key());
            var liveBranch683 = BloodGate.TerrainRecovery_displaced_branch2.observe(entry == null);
            if (liveBranch683.probe == 2) liveBranch683 = liveBranch683.observe(entry.getKey().equals(cell));
            if (liveBranch683.accept()) return;
            proof = entry.getValue();
        }
        replace(block, proof, null);
    }

    static boolean owns(Block block, BlockData before, boolean edit) {
        var gate2380 = BloodGate.TerrainRecovery_owns_gate1.observe(block == null);
        if (gate2380.probe == 2) gate2380 = gate2380.observe(probing);
        if (gate2380.probe == 3) gate2380 = gate2380.observe(pending.isEmpty());
        if (gate2380.probe == 4) gate2380 = gate2380.observe(discovery.isEmpty());
        if (gate2380.accept()) return false;
        Cell cell = Cell.at(block);
        Proof proof = pending.get(cell);
        ChunkId id = cell.chunk();
        int probe = BloodRules.recover_probe(proof != null, discovery.contains(id), announced.contains(id), edit);
        var gate2381 = BloodGate.TerrainRecovery_owns_gate2.observe(probe == 0);
        if (gate2381.probe == 2) gate2381 = gate2381.observe(TempBlock.loaded(block));
        if (gate2381.accept()) return false;
        probing = true;
        try {
            if (probe == 1) {
                // Admission to the recovery queue can lag behind play. Resolve this one key
                // directly without scanning the chunk, adopting a lease or writing any state.
                Chunk chunk = wrapper(block);
                var entry = read(chunk, chunk.getPersistentDataContainer(), cell.key());
                var liveBranch684 = BloodGate.TerrainRecovery_owns_branch1.observe(entry == null);
                if (liveBranch684.probe == 2) liveBranch684 = liveBranch684.observe(cell.equals(entry.getKey()));
                if (liveBranch684.accept()) return false;
                proof = entry.getValue();
            } else if (!current(block, proof)) return false;
            return proof.matchesInstalled(before == null ? block.getBlockData() : before);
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
        if (discovery.isEmpty()) return;
        // Take the whole batch before accessing Bukkit. A nested load always waits for another tick.
        int size = BloodRules.terrain_discovery_budget(discovery.size(), pending.size());
        if (size == 0) return;
        var batch = new ArrayList<ChunkId>(size);
        for (var id : discovery) {
            batch.add(id);
            if (batch.size() == size) break;
        }
        for (var id : batch) {
            var gate2382 = BloodGate.TerrainRecovery_drainDiscovery_gate1.observe(discovery.contains(id));
            if (gate2382.probe == 2) gate2382 = gate2382.observe(announced.contains(id));
            if (gate2382.accept()) continue;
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
            var gate2383 = BloodGate.TerrainRecovery_discover_gate1.observe(key.getNamespace().equals(namespace));
            if (gate2383.probe == 2) gate2383 = gate2383.observe(key.getKey().startsWith(PREFIX));
            if (gate2383.accept()) continue;
            count++;
            var entry = read(chunk, data, key);
            if (entry == null) {
                warn();
                continue;
            }
            var cell = entry.getKey();
            boolean live = TempBlock.get(chunk.getBlock(cell.x & 15, cell.y, cell.z & 15)) != null;
            int admission = BloodRules.recover_admit(live, pending.size(), pending.containsKey(cell));
            if (admission == 0) continue;
            if (admission < 0) {
                // Apply backpressure without losing the remainder or creating per-event tasks.
                incomplete = true;
                continue;
            }
            remember(cell, entry.getValue());
        }
        if (count > 0) counts.put(id, count);
        else counts.remove(id);
        var effectGate459 = BloodGate.TerrainRecovery_discover_effect1.observe(incomplete);
        if (effectGate459.probe == 2) effectGate459 = effectGate459.observe(announced.contains(id));
        if (effectGate459.accept()) discovery.addLast(id);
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
        if (pending.isEmpty()) return;
        int budget = BloodRules.recover_budget(BloodRules.RECOVER_OP_RETRY, pending.size(), true, 0, 0);
        while (budget-- > 0 && !pending.isEmpty()) {
            var entry = pending.firstEntry();
            Cell cell = entry.getKey();
            Proof proof = entry.getValue();
            forget(cell);
            World world = Bukkit.getWorld(cell.world);
            // A future load will rediscover the native marker. Never request that load here.
            var liveBranch685 = BloodGate.TerrainRecovery_retrySavedCells_branch1.observe(world == null);
            if (liveBranch685.probe == 2) liveBranch685 = liveBranch685.observe(world.isChunkLoaded(cell.x >> 4, cell.z >> 4));
            if (liveBranch685.probe == 3) liveBranch685 = liveBranch685.observe(cell.y < world.getMinHeight());
            if (liveBranch685.probe == 4) liveBranch685 = liveBranch685.observe(cell.y >= world.getMaxHeight());
            if (liveBranch685.accept()) continue;
            try {
                Block block = world.getBlockAt(cell.x, cell.y, cell.z);
                var gate2384 = BloodGate.TerrainRecovery_retrySavedCells_gate1.observe(TempBlock.get(block) != null);
                if (gate2384.probe == 2) gate2384 = gate2384.observe(current(block, proof));
                if (gate2384.accept()) continue;
                BlockData visible = block.getBlockData();
                String actual = visible.getAsString();
                boolean installed = proof.matchesInstalled(visible, actual);
                boolean originalState = proof.original.equals(actual);
                if (!BloodRules.terrain_saved_cell(installed, originalState,
                        installed && !originalState && block.getState() instanceof TileState)) {
                    replace(block, proof, null);
                    continue;
                }
                BlockData original = Bukkit.createBlockData(proof.original);
                boolean valid = original.getAsString().equals(proof.original);
                var decision1149 = BloodGate.TerrainRecovery_retrySavedCells_decision1.observe(valid);
                if (decision1149.probe == 2) decision1149 = decision1149.observe(original.createBlockState() instanceof TileState);
                boolean tile = decision1149.accept();
                int action = BloodRules.recover_saved(valid, tile, valid && !tile && TempBlock.occupied(block, original));
                if (action == BloodRules.RECOVER_OP_WARN) {
                    warn();
                    continue;
                }
                if (action == BloodRules.RECOVER_OP_WAIT) {
                    remember(cell, proof);
                    continue;
                }
                block.setBlockData(original, false);
                var gate2385 = BloodGate.TerrainRecovery_retrySavedCells_gate2.observe(TempBlock.loaded(block));
                if (gate2385.probe == 2) gate2385 = gate2385.observe(current(block, proof));
                if (gate2385.accept()) continue;
                if (proof.matchesInstalled(block.getBlockData())) remember(cell, proof);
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
