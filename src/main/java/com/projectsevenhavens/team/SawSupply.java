package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Arrays;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** Keep the same inlet while the shared water rules allow another draw. */
final class SawSupply {
    private static final int RANGE = BloodTuning.Constant_SawSupply_RANGE;
    private static final int[] GATES = new int[72];
    private static final double[] LIMITS = new double[2];
    private static final int[] SEARCH = offsets();

    private final WaterSaw cast;
    private Location source;
    private int nextDraw = 1;

    SawSupply(WaterSaw cast) { this.cast = cast; }

    private static int[] offsets() {
        int side = 2 * RANGE + 1;
        int[] xyz = new int[side * side * side * 3];
        int used = BloodRules.teamwork_inlets(RANGE, xyz, LIMITS, GATES);
        return Arrays.copyOf(xyz, used);
    }

    // The component casts and stamina have not been committed at this point.
    boolean start(Location nozzle) {
        source = find(nozzle);
        return source != null;
    }

    Location origin() { return source.clone(); }

    private boolean connected(Location at, Location nozzle) {
        org.bukkit.util.Vector path = null;
        int op = 1;
        while (op > 0) {
            boolean passed = switch (op) {
                case 1 -> CastChecks.permitted(cast, at);
                case 2 -> CastChecks.permitted(cast, nozzle);
                case 3 -> {
                    path = nozzle.toVector().subtract(at.toVector());
                    yield GeneralMethods.checkDiagonalWall(at, path);
                }
                case 4 -> AirMovementRoute.clearFromSource(cast, cast.partner(), at, path, LIMITS[1]);
                case 5 -> AirShield.blocksAttack(cast, at, nozzle);
                case 6 -> cast.isRemoved();
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean partnerAllowed(Block cell) {
        var policy = BloodGate.SawSupply_partnerAllowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cast.solo();
                case 2 -> RegionProtection.isRegionProtected(cast.partner(), cell.getLocation(), cast);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean usable(Location at, Location nozzle) {
        Block cell = null, root = null;
        WaterSourceVolume.Selection selected = null;
        int op = 7;
        while (op > 0) {
            boolean passed = switch (op) {
                case 7 -> at.distanceSquared(nozzle) > LIMITS[0];
                case 8 -> BlockSource.loaded(at);
                case 9 -> (cell = at.getBlock()).getType().isAir();
                case 10 -> WaterAbility.isSource(cast.getPlayer(), cell);
                case 11 -> cast.solo();
                case 12 -> WaterAbility.isSource(cast.partner(), cell);
                case 13 -> {
                    selected = WaterSourceVolume.Selection.capture(cell);
                    root = PlantRegrowth.rootOf(cell);
                    yield partnerAllowed(root);
                }
                case 14 -> root.getBlockData() instanceof org.bukkit.block.data.Bisected;
                case 15 -> root.getY() + 1 < root.getWorld().getMaxHeight();
                case 16 -> root.getRelative(BlockFace.UP).getType() == root.getType();
                case 17 -> partnerAllowed(root.getRelative(BlockFace.UP));
                case 18 -> connected(at, nozzle);
                case 19 -> selected.matches(cell);
                case 20 -> WaterSourceVolume.canFeed(cast, cell);
                case 21 -> selected.matches(cell);
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    private Location find(Location nozzle) {
        Location pool = source;
        double[] points = new double[4 * (6 + SEARCH.length / 3)];
        int end = BloodRules.linked_supply(nozzle.getX(), nozzle.getY(), nozzle.getZ(),
                nozzle.getBlockX(), nozzle.getBlockY(), nozzle.getBlockZ(), RANGE, pool != null,
                pool == null ? 0 : pool.getX(), pool == null ? 0 : pool.getY(), pool == null ? 0 : pool.getZ(),
                SEARCH, points);
        Location shell = nozzle.clone();
        for (int i = 0; i < end; i += 4) {
            if (points[i + 3] < 0) {
                if (cast.isRemoved()) break;
                continue;
            }
            Location at = points[i + 3] != 0 ? pool.clone() : shell;
            at.setX(points[i]);
            at.setY(points[i + 1]);
            at.setZ(points[i + 2]);
            if (usable(at, nozzle)) return at;
            if (cast.isRemoved()) break;
        }
        return null;
    }

    boolean sustain(Location nozzle, int tick) {
        int deadline = BloodRules.alliance_feed(tick, nextDraw, source != null);
        int op = 22;
        while (op > 0) {
            boolean passed = switch (op) {
                case 22 -> deadline < 0;
                case 23 -> deadline == 0;
                case 24 -> connected(source, nozzle);
                case 25 -> usable(source, nozzle);
                case 26 -> (source = find(nozzle)) != null;
                case 27 -> source != null;
                case 28 -> cast.maintained();
                case 29 -> cast.holdingChannel();
                case 30 -> WaterSourceVolume.feed(cast, source.getBlock(), () -> stillFeeding(nozzle));
                case 31 -> { nextDraw = deadline; yield true; }
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean stillFeeding(Location nozzle) {
        int op = 32;
        while (op > 0) {
            boolean passed = switch (op) {
                case 32 -> cast.maintained();
                case 33 -> cast.holdingChannel();
                case 34 -> source != null;
                case 35 -> connected(source, nozzle);
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    void close() {
        // The shared water recovery system owns finite draws after the blade disappears.
        source = null;
    }
}
