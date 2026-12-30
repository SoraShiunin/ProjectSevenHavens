package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;

/**
 * Cosmetic fragments only. A crater supplies the old face of each successfully emptied
 * cell. An impact without a crater sprays much smaller chips without borrowing terrain.
 * Explosion debris lives up to 14 ticks. Released wall chips share the budget and finish a longer arc.
 */
public final class ExplosionDebris {
    private static final int MAX_CHUNKS = BloodTuning.Constant_ExplosionDebris_MAX_CHUNKS, CHIPS = BloodTuning.Constant_ExplosionDebris_CHIPS, LIMIT = BloodTuning.Constant_ExplosionDebris_LIMIT;
    private static final Display.Brightness CHIP_LIGHT = new Display.Brightness(13, 15);
    private static final Set<Fragment> FLYING = new LinkedHashSet<>();
    private static final List<Detonation> PENDING = new ArrayList<>();
    private static long generation;
    // Keep Bukkit's canonical scan order, including SELF for material selection.
    private static final double[] SIDES = sides();
    private static double[] sides() {
        double[] sides = new double[7 * 3];
        int i = 0;
        for (var face : org.bukkit.block.BlockFace.values()) {
            var gate1565 = BloodGate.ExplosionDebris_sides_gate1.observe(face.isCartesian());
            if (gate1565.probe == 2) gate1565 = gate1565.observe(face != org.bukkit.block.BlockFace.SELF);
            if (gate1565.accept()) continue;
            Vector normal = face.getDirection();
            sides[i++] = normal.getX();
            sides[i++] = normal.getY();
            sides[i++] = normal.getZ();
        }
        return sides;
    }

    private record Piece(Location center, BlockData data) {}
    private record Detonation(EntityExplodeEvent event, ExplosionDebris burst, List<Piece> before) {}

    private final CoreAbility cast;
    private final Location center;
    private final Material accent;
    private final List<Piece> pieces = new ArrayList<>();
    private final long created = generation;
    private int changed;
    private int[] choice;
    private boolean emitted;

    public ExplosionDebris(CoreAbility cast, Location at, Material accent) {
        this.cast = cast;
        this.center = at.clone();
        this.accent = accent != null && accent.isBlock() && !accent.isAir() && accent != Material.LAVA
                && accent != Material.WATER ? accent : Material.STONE;
    }

    /** Called after the normal protection, event and terrain ownership checks, never instead of them. */
    public void changed(Block cell, BlockData before) {
        var gate1566 = BloodGate.ExplosionDebris_changed_gate1.observe(emitted);
        if (gate1566.probe == 2) gate1566 = gate1566.observe(cell == null);
        if (gate1566.probe == 3) gate1566 = gate1566.observe(before == null);
        if (gate1566.probe == 4) gate1566 = gate1566.observe(before.getMaterial().isSolid());
        if (gate1566.probe == 5) gate1566 = gate1566.observe(cell.getWorld() != center.getWorld());
        if (gate1566.probe == 6) gate1566 = gate1566.observe(BlockSource.loaded(cell.getLocation()));
        if (gate1566.accept()) return;
        boolean air = cell.getType().isAir();
        var decision804 = BloodGate.ExplosionDebris_changed_decision1.observe(air);
        if (decision804.probe == 2) decision804 = decision804.observe(cell.isLiquid());
        boolean liquid = decision804.accept();
        var decision805 = BloodGate.ExplosionDebris_changed_decision2.observe(air);
        if (decision805.probe == 2) decision805 = decision805.observe(liquid);
        if (decision805.probe == 3) decision805 = decision805.observe(cell.getType() == Material.FIRE);
        if (decision805.probe == 4) decision805 = decision805.observe(cell.getType() == Material.SOUL_FIRE);
        boolean flame = decision805.accept();
        if (choice == null) choice = new int[4];
        if (!BloodRules.debrisfall_reservoir(air, liquid, flame, changed, MAX_CHUNKS, choice)) return;
        changed = choice[0];
        int index = choice[2] == 0 ? choice[1] : ThreadLocalRandom.current().nextInt(choice[2]);
        if (index >= choice[3]) return;
        Piece piece = new Piece(cell.getLocation().add(.5, .5, .5), before.clone());
        if (index == pieces.size()) pieces.add(piece);
        else pieces.set(index, piece);
    }

    public static void burst(CoreAbility cast, Location at, Material accent) {
        new ExplosionDebris(cast, at, accent).emit();
    }

    /** Only for native explosions attributed to an ability. The event precedes the terrain change. */
    public static void afterExplosion(CoreAbility cast, EntityExplodeEvent event) {
        var decision806 = BloodGate.ExplosionDebris_afterExplosion_decision1.observe(event.isCancelled());
        if (decision806.probe == 2) decision806 = decision806.observe(BloodTuning.Quota_ExplosionDebris_PENDING.admit(PENDING.size()));
        if (decision806.accept()) return;
        var burst = new ExplosionDebris(cast, event.getLocation(), Material.OCHRE_FROGLIGHT);
        if (!burst.permitted(burst.center)) return;
        List<Piece> snapshots = new ArrayList<>();
        for (Block block : event.blockList()) {
            if (!BloodTuning.Quota_ExplosionDebris_snapshots.admit(snapshots.size())) break;
            var liveBranch519 = BloodGate.ExplosionDebris_afterExplosion_branch1.observe(BlockSource.loaded(block.getLocation()));
            if (liveBranch519.probe == 2) liveBranch519 = liveBranch519.observe(block.getType().isSolid());
            if (liveBranch519.probe == 3) liveBranch519 = liveBranch519.observe(block.getState() instanceof TileState);
            if (liveBranch519.accept())
                snapshots.add(new Piece(block.getLocation(), block.getBlockData()));
        }
        // A region hook can synchronously queue another detonation during the permission check.
        if (event.isCancelled() || !BloodTuning.Quota_ExplosionDebris_PENDING.admit(PENDING.size())) return;
        PENDING.add(new Detonation(event, burst, snapshots));
    }

    private boolean permitted(Location at) {
        var player = cast.getPlayer();
        var decision807 = BloodGate.ExplosionDebris_permitted_decision1.observe(created == generation);
        if (decision807.probe == 2) decision807 = decision807.observe(player != null);
        if (decision807.probe == 3) decision807 = decision807.observe(player.isOnline());
        if (decision807.probe == 4) decision807 = decision807.observe(player.isDead());
        if (decision807.probe == 5) decision807 = decision807.observe(at.isWorldLoaded());
        if (decision807.probe == 6) decision807 = decision807.observe(at.getWorld() == player.getWorld());
        if (decision807.probe == 7) decision807 = decision807.observe(BlockSource.loaded(at));
        if (decision807.probe == 8) decision807 = decision807.observe(RegionProtection.isRegionProtected(cast, at));
        if (decision807.probe == 9) decision807 = decision807.observe(created == generation);
        return decision807.accept();
    }

    public void emit() {
        var gate1567 = BloodGate.ExplosionDebris_emit_gate1.observe(emitted);
        if (gate1567.probe == 2) gate1567 = gate1567.observe(FLYING.size() >= LIMIT);
        if (gate1567.probe == 3) gate1567 = gate1567.observe(permitted(center));
        if (gate1567.accept()) return;
        emitted = true;
        if (!pieces.isEmpty()) {
            for (Piece piece : pieces) {
                if (FLYING.size() >= LIMIT) break;
                Location point = piece.center();
                if (permitted(point)) launch(point, piece.data(), false);
            }
            return;
        }
        double[] recent = new double[Math.max(2, 2 * FLYING.size())];
        int samples = 0;
        for (Fragment fragment : FLYING) {
            ExplosionDebris prior = fragment.source;
            var gate1568 = BloodGate.ExplosionDebris_emit_gate2.observe(cast == prior.cast);
            if (gate1568.probe == 2) gate1568 = gate1568.observe(prior.center.isWorldLoaded()
                    && prior.center.getWorld() == center.getWorld());
            if (gate1568.probe == 3) gate1568 = gate1568.observe(prior.pieces.isEmpty());
            if (gate1568.accept()) {
                recent[samples++] = prior.center.distanceSquared(center);
                recent[samples++] = fragment.age;
            }
        }
        double[] probes = new double[7 * 8 + 1];
        int[] materials = new int[CHIPS];
        int count = BloodRules.boom_burst(center.getX(), center.getY(), center.getZ(), SIDES,
                recent, samples, probes, materials);
        if (count == 0) return;
        BlockData theme = accent.createBlockData();
        BlockData face = nearbySurface(probes);
        Location origin = exposedOrigin(probes);
        var liveBranch520 = BloodGate.ExplosionDebris_emit_branch1.observe(origin == null);
        if (liveBranch520.probe == 2) liveBranch520 = liveBranch520.observe(permitted(origin));
        if (liveBranch520.accept()) return;
        for (int i = 0; i < count && FLYING.size() < LIMIT && created == generation; i++)
            launch(origin, face != null && materials[i] != 0 ? face : theme, true);
    }

    /** A chip starts on the open side of a struck face, never buried inside the wall. */
    private Location exposedOrigin(double[] probes) {
        Block solid = center.getBlock();
        if (solid.isPassable()) return center;
        Location best = null;
        int[] rows = new int[8];
        int eligible = BloodRules.debrisfall_faces(false, Double.POSITIVE_INFINITY, probes, rows);
        for (int face = 0, i = 0; face < 7; face++, i += 8) {
            if ((eligible & (1 << face)) == 0) continue;
            Location point = center.clone().add(probes[i], probes[i+1], probes[i+2]);
            var gate1569 = BloodGate.ExplosionDebris_exposedOrigin_gate1.observe(permitted(point));
            if (gate1569.probe == 2) gate1569 = gate1569.observe(point.getBlock().isPassable());
            if (gate1569.accept()) {
                best = point;
                eligible = rows[face];
            }
        }
        return best;
    }

    /** Sample the struck face rather than an arbitrary distant floor. Never load a neighboring chunk. */
    private BlockData nearbySurface(double[] probes) {
        BlockData closest = null;
        int[] rows = new int[8];
        int eligible = BloodRules.debrisfall_faces(true, Double.POSITIVE_INFINITY, probes, rows);
        for (int face = 0, i = 0; face < 7; face++, i += 8) {
            Location sample = center.clone().add(probes[i+4], probes[i+5], probes[i+6]);
            if (!BlockSource.loaded(sample)) continue;
            Block block = sample.getBlock();
            if (!block.getType().isSolid()) continue;
            var gate1570 = BloodGate.ExplosionDebris_nearbySurface_gate1.observe((eligible & (1 << face)) != 0);
            if (gate1570.probe == 2) gate1570 = gate1570.observe(permitted(sample));
            if (gate1570.probe == 3) gate1570 = gate1570.observe(block.getState() instanceof TileState);
            if (gate1570.accept()) {
                eligible = rows[face];
                closest = block.getBlockData();
            }
        }
        return closest;
    }

    private Vector motion(Location point, boolean chip, ThreadLocalRandom random) {
        Vector offset = point.toVector().subtract(center.toVector());
        double[] profile = (chip ? FragmentKind.CHIP : FragmentKind.CHUNK).profile;
        double horizontal = chip ? 0 : Math.hypot(offset.getX(), offset.getZ());
        double angle = chip || horizontal < profile[10] ? random.nextDouble(2 * Math.PI)
                : Math.atan2(offset.getZ(), offset.getX()) + random.nextDouble(-profile[11], profile[11]);
        double lateral = random.nextDouble(profile[2], profile[3]);
        double vertical = random.nextDouble(profile[4], profile[5]);
        double[] impulse = new double[3];
        BloodRules.boom_eject(chip, offset.getX(), offset.getY(), offset.getZ(), horizontal,
                lateral, vertical, Math.cos(angle), Math.sin(angle), impulse);
        return new Vector(impulse[0], impulse[1], impulse[2]);
    }

    /** Take over an existing chip after a brief movement burst, without spawning another entity. */
    public static boolean releaseChip(CoreAbility cast, BlockDisplay chip, Vector impulse) {
        var gate1571 = BloodGate.ExplosionDebris_releaseChip_gate1.observe(chip.isValid());
        if (gate1571.probe == 2) gate1571 = gate1571.observe(FLYING.size() >= LIMIT);
        if (gate1571.accept()) return false;
        Location point = chip.getLocation();
        var debris = new ExplosionDebris(cast, point, chip.getBlock().getMaterial());
        var gate1572 = BloodGate.ExplosionDebris_releaseChip_gate2.observe(debris.permitted(point));
        if (gate1572.probe == 2) gate1572 = gate1572.observe(point.isWorldLoaded() && point.getBlock().isPassable());
        if (gate1572.accept()) return false;
        // Keep ownership with WallRun if the callback removed, moved or crowded out this chip.
        if (!chip.isValid() || FLYING.size() >= LIMIT || chip.getWorld() != point.getWorld()
                || chip.getLocation().distanceSquared(point) > FragmentKind.WALL_KICK.profile[13]) return false;
        FLYING.add(new Fragment(debris, chip, impulse, chip.getTransformation().getScale().x(), FragmentKind.WALL_KICK));
        return true;
    }

    private void launch(Location point, BlockData data, boolean chip) {
        var random = ThreadLocalRandom.current();
        FragmentKind kind = chip ? FragmentKind.CHIP : FragmentKind.CHUNK;
        float size = (float) random.nextDouble(kind.profile[0], kind.profile[1]);
        Vector motion = motion(point, chip, random);
        Location at = new Location(point.getWorld(), point.getX(), point.getY(), point.getZ());
        BlockDisplay display;
        try {
            display = DisplaySpawn.block(at, part -> {
                part.setPersistent(false);
                part.setGravity(false);
                part.setInvulnerable(true);
                DisplayMotion.smooth(part);
                // Leave terrain chunks on client-side world lighting, including in caves and at night.
                if (chip) part.setBrightness(CHIP_LIGHT);
                part.addScoreboardTag("psh.debris");
                part.setBlock(data);
                MovingBlock.pose(part, size, size, size, new Quaternionf());
            }, true);
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            return; // A world that refuses displays must not abort the underlying ability.
        }
        var gate1573 = BloodGate.ExplosionDebris_launch_gate1.observe(display.isValid());
        if (gate1573.probe == 2) gate1573 = gate1573.observe(created != generation);
        if (gate1573.probe == 3) gate1573 = gate1573.observe(FLYING.size() >= LIMIT);
        if (gate1573.probe == 4) gate1573 = gate1573.observe(display.getWorld() != at.getWorld());
        if (gate1573.probe == 5) gate1573 = gate1573.observe(display.getLocation().distanceSquared(at) > kind.profile[13]);
        if (gate1573.accept()) {
            display.remove();
            return;
        }
        FLYING.add(new Fragment(this, display, motion, size, kind));
    }

    private enum FragmentKind {
        CHUNK, CHIP, WALL_KICK;

        final double[] profile = new double[15];
        FragmentKind() {
            if (!BloodRules.finalimpactfields_profile(ordinal(), profile))
                throw new IllegalStateException("Missing debris profile");
        }
    }

    private static final class Fragment {
        private final ExplosionDebris source;
        private final BlockDisplay display;
        private final Vector motion;
        private final double[] velocity = new double[7];
        private final double[] sweep = new double[3];
        private final DisplayMotion tumble = new DisplayMotion();
        private Location position;
        private final float size, spin;
        private final boolean chip, wallKick;
        private final Vector3f tumbleAxis;
        private final int life;
        private final double tolerance;
        private int age;

        Fragment(ExplosionDebris source, BlockDisplay display, Vector motion, float size, FragmentKind kind) {
            this.source = source;
            this.display = display;
            this.position = display.getLocation();
            this.motion = motion;
            this.size = size;
            this.chip = kind != FragmentKind.CHUNK;
            this.wallKick = kind == FragmentKind.WALL_KICK;
            var random = ThreadLocalRandom.current();
            double[] profile = kind.profile;
            tolerance = profile[13];
            int minLife = (int) profile[6], maxLife = (int) profile[7];
            life = minLife == maxLife ? minLife : random.nextInt(minLife, maxLife);
            double turn = random.nextDouble(profile[8], profile[9]);
            spin = (float) (profile[14] == 0 || random.nextBoolean() ? turn : -turn);
            // Each chunk rolls about its own fixed axis, roughly across its direction of travel.
            tumbleAxis = chip ? null : new Vector3f((float) motion.getZ(), (float) random.nextDouble(-profile[12], profile[12]),
                    (float) -motion.getX()).normalize();
        }

        /** Check the swept path, including the lip of a crater and the far side of a chunk edge. */
        private boolean clear(Location here, Vector step) {
            int samples = BloodRules.boom_probe(step.getX(), step.getY(), step.getZ(), sweep);
            Location probe = here.clone();
            for (int i = 0; i < samples; i++) {
                Location next = probe.clone().add(sweep[0], sweep[1], sweep[2]);
                var gate1574 = BloodGate.ExplosionDebris_clear_gate1.observe(BlockSource.loaded(next));
                if (gate1574.probe == 2) gate1574 = gate1574.observe(GeneralMethods.crossesClosedCorner(probe, next));
                if (gate1574.accept()) return false;
                var gate1575 = BloodGate.ExplosionDebris_clear_gate2.observe(probe.getBlock().equals(next.getBlock()));
                if (gate1575.probe == 2) gate1575 = gate1575.observe(source.permitted(next));
                if (gate1575.probe == 3) gate1575 = gate1575.observe(next.getBlock().isPassable());
                if (gate1575.accept()) return false;
                probe = next;
            }
            return true;
        }

        private Vector redirect(Location here) {
            // Blood chooses each alternate path. Feed back only the live result of a sweep.
            int phase = 0;
            Vector lift = null;
            boolean open = false;
            while (true) {
                phase = BloodRules.boom_redirect(phase, open, chip, motion.getX(), motion.getY(), motion.getZ(), velocity);
                switch (phase) {
                    case 0 -> { return null; }
                    case 1 -> { return motion; }
                    case 2 -> {
                        lift = new Vector(0, velocity[1], 0);
                        open = clear(here, lift);
                    }
                    case 3 -> open = clear(here.clone().add(lift), motion);
                    case 4 -> {
                        motion.setX(velocity[0]).setZ(velocity[2]);
                        return lift;
                    }
                    case 5, 6 -> {
                        motion.setX(velocity[0]).setY(velocity[1]).setZ(velocity[2]);
                        open = clear(here, motion);
                    }
                    case 7 -> { return lift; }
                    default -> throw new IllegalStateException("Unknown fragment route " + phase);
                }
            }
        }

        boolean advance() {
            // Fragments can be created during ability progress or by a later input event.
            // Count real renderer steps so both retire on the same schedule.
            var liveBranch521 = BloodGate.ExplosionDebris_advance_branch1.observe(++age >= life);
            if (liveBranch521.probe == 2) liveBranch521 = liveBranch521.observe(display.isValid());
            if (liveBranch521.probe == 3) liveBranch521 = liveBranch521.observe(display.getWorld() != source.center.getWorld());
            if (liveBranch521.accept()) return false;
            // Physics always advances from the last simulated position, even on quiet frames.
            Location here = position;
            var gate1576 = BloodGate.ExplosionDebris_advance_gate1.observe(source.permitted(here));
            if (gate1576.probe == 2) gate1576 = gate1576.observe(here.getBlock().isPassable());
            if (gate1576.accept()) return false;
            Vector step = clear(here, motion) ? motion : redirect(here);
            if (step == null) return false;
            Location next = here.clone().add(step);
            var gate1577 = BloodGate.ExplosionDebris_advance_gate2.observe(source.permitted(next));
            if (gate1577.probe == 2) gate1577 = gate1577.observe(next.getBlock().isPassable());
            if (gate1577.accept()) return false;
            position = next;
            var gate1578 = BloodGate.ExplosionDebris_advance_gate3.observe(source.created != generation);
            if (gate1578.probe == 2) gate1578 = gate1578.observe(display.isValid());
            if (gate1578.accept()) return false;
            boolean draw = BloodRules.react_fragment(chip, wallKick, age, life, DisplayMotion.TICKS,
                    size, spin, motion.getX(), motion.getY(), motion.getZ(), velocity);
            motion.setX(velocity[0]).setY(velocity[1]).setZ(velocity[2]);
            if (!draw) return true;
            float scale = (float) velocity[3], turn = (float) velocity[4];
            Quaternionf rotation = chip ? new Quaternionf().rotateXYZ(turn, (float) velocity[5], (float) velocity[6])
                    : new Quaternionf().rotationAxis(turn, tumbleAxis);
            if (!tumble.pose(0, display, next, scale, scale, scale, rotation)) return true;
            var effectGate277 = BloodGate.ExplosionDebris_advance_effect1.observe(display.teleport(next));
            if (effectGate277.probe == 2) effectGate277 = effectGate277.observe(display.isValid());
            if (effectGate277.probe == 3) effectGate277 = effectGate277.observe(source.created != generation);
            if (effectGate277.probe == 4) effectGate277 = effectGate277.observe(display.getWorld() != next.getWorld());
            if (effectGate277.probe == 5) effectGate277 = effectGate277.observe(display.getLocation().distanceSquared(next) > tolerance);
            if (effectGate277.accept())
                return false;
            MovingBlock.pose(display, scale, scale, scale, rotation);
            return true;
        }
    }

    public static void tick() {
        if (FLYING.isEmpty() && PENDING.isEmpty()) return;
        int frame = BloodRules.debrisfall_tick(FLYING.size(), PENDING.size());
        if (frame == 0) return;
        var queue = List.copyOf(PENDING);
        PENDING.clear();
        flight: for (var part : List.copyOf(FLYING)) {
            for (int actions = frame & 255; actions != 0; actions >>>= 4) {
                switch (actions & 15) {
                    case BloodRules.DEBRISFALL_OP_ADVANCE -> {
                        try {
                            if (part.advance()) continue flight;
                        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
                            // A world unload or rejected teleport follows the failed-flight route.
                        }
                    }
                    case BloodRules.DEBRISFALL_OP_RETIRE -> {
                        if (FLYING.remove(part)) part.display.remove();
                    }
                    default -> throw new IllegalStateException("Unknown debris flight action");
                }
            }
        }
        // Never apply a cancellation or block snapshot from an earlier event phase.
        pending: for (var detonation : queue) {
            for (int actions = frame >>> 8; actions != 0; actions >>>= 4) {
                switch (actions & 15) {
                    case BloodRules.DEBRISFALL_OP_EVENT -> {
                        if (detonation.event().isCancelled()) continue pending;
                    }
                    case BloodRules.DEBRISFALL_OP_WORLD -> {
                        if (!detonation.burst().center.isWorldLoaded()) continue pending;
                    }
                    case BloodRules.DEBRISFALL_OP_DIFF -> {
                        for (var old : detonation.before()) {
                            if (BlockSource.loaded(old.center()))
                                detonation.burst().changed(old.center().getBlock(), old.data());
                        }
                    }
                    case BloodRules.DEBRISFALL_OP_EMIT -> detonation.burst().emit();
                    default -> throw new IllegalStateException("Unknown detonation action");
                }
            }
        }
    }

    public static void clear() {
        generation++;
        PENDING.clear();
        var retired = List.copyOf(FLYING);
        FLYING.clear();
        for (var part : retired) part.display.remove();
    }
}
