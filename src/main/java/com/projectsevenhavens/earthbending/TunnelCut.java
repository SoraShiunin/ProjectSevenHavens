package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** One excavation step. A refused start, impulse or relocation returns only this step's layers. */
final class TunnelCut implements AutoCloseable {
    private static final class Flood {
        static final int[] CELLS = new int[729 * 3], LINKS = new int[64 * 7];
        static final int CENTER = BloodRules.deep_flood(CELLS, LINKS);
    }
    private static final java.util.Map<Material, Integer> FILTER = new java.util.concurrent.ConcurrentHashMap<>();

    static int restriction(Material type) {
        return FILTER.computeIfAbsent(type, key -> BloodRules.deep_material(key.name().chars().toArray()));
    }

    private final EarthAbility owner;
    private final List<TempBlock> changes = new ArrayList<>();
    private int count;

    TunnelCut(EarthAbility owner) { this.owner = owner; }

    static boolean mobile(EarthAbility cast) {
        Player player = cast.getPlayer();
        var decision563 = BloodGate.TunnelCut_mobile_decision1.observe(player != null);
        if (decision563.probe == 2) decision563 = decision563.observe(player.isInsideVehicle());
        if (decision563.probe == 3) decision563 = decision563.observe(player.getPassengers().isEmpty());
        if (decision563.probe == 4) decision563 = decision563.observe(player.isFlying());
        if (decision563.probe == 5) decision563 = decision563.observe(player.isGliding());
        if (decision563.probe == 6) decision563 = decision563.observe(player.isRiptiding());
        if (decision563.probe == 7) decision563 = decision563.observe(player.isInWater());
        if (decision563.probe == 8) decision563 = decision563.observe(player.hasMetadata("BendingMovementImmunity"));
        if (decision563.probe == 9) decision563 = decision563.observe(MovementHandler.isStopped(player));
        return decision563.accept();
    }

    static boolean dry(EarthAbility cast, Block block) {
        var policy = BloodGate.TunnelCut_dry;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> block != null;
                case 2 -> TempBlock.loaded(block);
                case 3 -> block.isPassable();
                case 4 -> block.isLiquid();
                case 5 -> EarthAbility.isWater(block.getBlockData());
                case 6 -> EarthAbility.isLava(block);
                case 7 -> block.getType() != Material.FIRE;
                case 8 -> block.getType() != Material.SOUL_FIRE;
                case 9 -> block.getType() != Material.POWDER_SNOW;
                case 10 -> CastChecks.permitted(cast, block.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Do not undermine a teammate, protected player or movement-immune occupant. */
    private static boolean canOpen(EarthAbility cast, Block block) {
        double[] height = new double[1];
        int checks = BloodRules.deepcave_occupants(block.getY(), block.getWorld().getMaxHeight(), height);
        if (checks == 0) return true;
        Block above = block.getRelative(BlockFace.UP);
        for (var entity : EarthColumnGuard.occupants(above)) {
            if (!(entity instanceof LivingEntity living) || living == cast.getPlayer()) continue;
            if (living.getBoundingBox().getMinY() > height[0]) continue;
            for (int plan = checks; plan != 0; plan >>>= 4) switch (plan & 15) {
                case 1 -> {
                    var gate983 = BloodGate.TunnelCut_canOpen_gate1.observe(living.hasMetadata("BendingMovementImmunity"));
                    if (gate983.probe == 2) gate983 = gate983.observe(MovementHandler.isStopped(living));
                    if (gate983.probe == 3) gate983 = gate983.observe(living.isInsideVehicle());
                    if (gate983.accept()) return false;
                }
                case 2 -> { if (!Wilds.hostile(cast, living)) return false; }
                case 3 -> {
                    if (living instanceof Player other && RegionProtection.isRegionProtected(other, block.getLocation(), cast))
                        return false;
                }
            }
        }
        return true;
    }

    static boolean earth(EarthAbility cast, Block block) {
        if (block == null || !TempBlock.loaded(block)) return false;
        Material type = block.getType();
        var gate984 = BloodGate.TunnelCut_earth_gate1.observe(type.isSolid());
        if (gate984.probe == 2) gate984 = gate984.observe(type.getHardness() < 0);
        if (gate984.probe == 3) gate984 = gate984.observe(restriction(type) == 1);
        if (gate984.probe == 4) gate984 = gate984.observe(block.isPassable());
        if (gate984.probe == 5) gate984 = gate984.observe(EarthAbility.isLava(block));
        if (gate984.accept()) return false;
        var decision564 = BloodGate.TunnelCut_earth_decision1.observe(EarthColumnGuard.canCaptureDrySource(cast, block));
        if (decision564.probe == 2) decision564 = decision564.observe(canOpen(cast, block));
        if (decision564.probe == 3) decision564 = decision564.observe(cast.isRemoved());
        if (decision564.probe == 4) decision564 = decision564.observe(TempBlock.loaded(block));
        if (decision564.probe == 5) decision564 = decision564.observe(block.getType() == type);
        return decision564.accept();
    }

    private record Cover(Block block, BlockData data) {
        boolean matches(EarthAbility cast) {
            var policy = BloodGate.TunnelCut_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> EarthColumnGuard.canReadRisingCell(cast, block);
                    case 2 -> data.equals(block.getBlockData());
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
    }

    record Source(Block block, EarthLayers.Source before, EarthLayers.SnowCover snow, List<Cover> plants) {
        boolean matches(EarthAbility cast) {
            var gate985 = BloodGate.TunnelCut_matches_gate1.observe(earth(cast, block));
            if (gate985.probe == 2) gate985 = gate985.observe(snow.matches(cast));
            if (gate985.accept()) return false;
            Block top = snow.cell();
            var gate986 = BloodGate.TunnelCut_matches_gate2.observe(plants.isEmpty());
            if (gate986.probe == 2) gate986 = gate986.observe(top != null);
            if (gate986.probe == 3) gate986 = gate986.observe(snow.before() == null);
            if (gate986.probe == 4) gate986 = gate986.observe(top.getType().isAir());
            if (gate986.probe == 5) gate986 = gate986.observe(top.isPassable());
            if (gate986.accept()) return false;
            return plants.stream().allMatch(c -> c.matches(cast)) && before.matches(block);
        }
    }

    /** The upper half must disappear first and return last. Crops and mechanisms are not ground cover. */
    static Source select(EarthAbility cast, Block block) {
        if (!earth(cast, block)) return null;
        var before = new EarthLayers.Source(block);
        var snow = EarthLayers.snowOver(cast, block);
        if (snow == null) return null;
        List<Cover> plants = List.of();
        Block top = snow.cell();
        var gate987 = BloodGate.TunnelCut_select_gate1.observe(top != null);
        if (gate987.probe == 2) gate987 = gate987.observe(snow.before() == null);
        if (gate987.probe == 3) gate987 = gate987.observe(top.getType().isAir());
        if (gate987.probe == 4) gate987 = gate987.observe(top.isPassable());
        if (gate987.accept()) {
            var gate988 = BloodGate.TunnelCut_select_gate2.observe(BlockSource.groundCover(top.getType()));
            if (gate988.probe == 2) gate988 = gate988.observe(EarthColumnGuard.canReadRisingCell(cast, top));
            if (gate988.accept()) return null;
            var stem = new Cover(top, top.getBlockData());
            int plan = BloodRules.deepcave_cover(stem.data instanceof Bisected,
                    stem.data instanceof Bisected lower && lower.getHalf() == Bisected.Half.BOTTOM);
            if (plan == 0) return null;
            plants = new ArrayList<>(2);
            for (; plan != 0; plan >>>= 4) switch (plan & 15) {
                case 1 -> {
                    Block upper = top.getRelative(BlockFace.UP);
                    if (!EarthColumnGuard.canReadRisingCell(cast, upper) || upper.getType() != top.getType()
                            || !(upper.getBlockData() instanceof Bisected half) || half.getHalf() != Bisected.Half.TOP) return null;
                    plants.add(new Cover(upper, upper.getBlockData()));
                }
                case 2 -> plants.add(stem);
            }
            plants = List.copyOf(plants);
        }
        return new Source(block, before, snow, plants);
    }

    boolean open(Source source) {
        var gate989 = BloodGate.TunnelCut_open_gate1.observe(source == null);
        if (gate989.probe == 2) gate989 = gate989.observe(source.matches(owner));
        if (gate989.probe == 3) gate989 = gate989.observe(snowAndPlants(source));
        if (gate989.probe == 4) gate989 = gate989.observe(source.before.take(owner, source.block, changes));
        if (gate989.accept()) return false;
        count++;
        return true;
    }

    private boolean snowAndPlants(Source source) {
        if (!source.snow.borrow(owner, changes)) return false;
        for (Cover cover : source.plants)
            {
                var liveBranch400 = BloodGate.TunnelCut_snowAndPlants_branch1.observe(cover.matches(owner));
                if (liveBranch400.probe == 2) liveBranch400 = liveBranch400.observe(EarthLayers.place(owner, cover.block, Material.AIR.createBlockData(), changes));
                if (liveBranch400.accept())
                return false;
            }
        return true;
    }

    /** Traverse only connected cells. The far side of a non-bendable or protected wall stays intact. */
    boolean sphere(Location center, double radius, int budget) {
        if (!CastChecks.permitted(owner, center)) return false;
        int[] edges = new int[729], queue = new int[729];
        Block root = center.getBlock();
        if (!BloodRules.ground_tunnel(center.getX(), center.getY(), center.getZ(),
                root.getX(), root.getY(), root.getZ(), radius, edges)) return false;
        int head = 0, tail = 0;
        queue[tail++] = Flood.CENTER;
        edges[Flood.CENTER] |= 64;
        while (head < tail && count < budget) {
            int index = queue[head++];
            int p = index * 3;
            Block cell = root.getRelative(Flood.CELLS[p], Flood.CELLS[p+1], Flood.CELLS[p+2]);
            if (!TempBlock.loaded(cell)) continue;
            if (!dry(owner, cell)) {
                Source source = select(owner, cell);
                if (source == null) {
                    if (cell.equals(center.getBlock())) return false;
                    continue;
                }
                if (!open(source)) return false;
            }
            int first = (edges[index] & 63) * 7;
            for (int i = first + 1; i < Flood.LINKS[first]; i++) {
                int next = index + Flood.LINKS[i];
                if ((edges[next] & 64) != 0) continue;
                edges[next] |= 64;
                queue[tail++] = next;
            }
        }
        return intact();
    }

    int count() { return count; }

    boolean intact() {
        var policy = BloodGate.TunnelCut_intact;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.active(owner);
                case 2 -> changes.stream().allMatch(TempBlock::isExposed);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void commit() { commit(null); }

    void commit(Collection<TempBlock> receipt) {
        long delay = TempBlock.terrainRecoveryTime();
        for (TempBlock layer : changes) layer.setRevertTime(delay);
        if (receipt != null) {
            for (TempBlock layer : changes) {
                receipt.add(layer);
                layer.setRevertTask((Runnable) () -> receipt.remove(layer));
            }
        }
        int shown = 0;
        for (TempBlock layer : changes) {
            if (shown >= 4) break;
            var data = layer.getState().getBlockData();
            var gate990 = BloodGate.TunnelCut_commit_gate1.observe(data.getMaterial().isSolid());
            if (gate990.probe == 2) gate990 = gate990.observe(layer.isExposed());
            if (gate990.accept()) {
                var point = layer.getLocation().add(.5, .5, .5);
                point.getWorld().spawnParticle(Particle.BLOCK, point, 3, .25, .25, .25, .02, data);
                shown++;
            }
        }
        changes.clear();
    }

    @Override public void close() { EarthLayers.rollback(changes); }
}
