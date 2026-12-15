package com.projectsevenhavens.interaction;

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
    private static final int MAX_CHUNKS = 20, CHIPS = 14, LIMIT = 320;
    private static final Display.Brightness CHIP_LIGHT = new Display.Brightness(13, 15);
    private static final Set<Fragment> FLYING = new LinkedHashSet<>();
    private static final List<Detonation> PENDING = new ArrayList<>();
    private static long generation;

    private record Piece(Location center, BlockData data) {}
    private record Detonation(EntityExplodeEvent event, ExplosionDebris burst, List<Piece> before) {}

    private final CoreAbility cast;
    private final Location center;
    private final Material accent;
    private final List<Piece> pieces = new ArrayList<>();
    private final long created = generation;
    private int changed;
    private boolean emitted;

    public ExplosionDebris(CoreAbility cast, Location at, Material accent) {
        this.cast = cast;
        this.center = at.clone();
        this.accent = accent != null && accent.isBlock() && !accent.isAir() && accent != Material.LAVA
                && accent != Material.WATER ? accent : Material.STONE;
    }

    /** Called after the normal protection, event and terrain ownership checks, never instead of them. */
    public void changed(Block cell, BlockData before) {
        if (emitted || cell == null || before == null || !before.getMaterial().isSolid()
                || cell.getWorld() != center.getWorld() || !BlockSource.loaded(cell.getLocation())
                || !(cell.getType().isAir() || cell.isLiquid() || cell.getType() == Material.FIRE
                || cell.getType() == Material.SOUL_FIRE)) return;
        // Reservoir sampling avoids bias towards the first row of a large spherical crater.
        int index = ++changed <= MAX_CHUNKS ? changed - 1 : ThreadLocalRandom.current().nextInt(changed);
        if (index >= MAX_CHUNKS) return;
        Piece piece = new Piece(cell.getLocation().add(.5, .5, .5), before.clone());
        if (index == pieces.size()) pieces.add(piece);
        else pieces.set(index, piece);
    }

    public static void burst(CoreAbility cast, Location at, Material accent) {
        new ExplosionDebris(cast, at, accent).emit();
    }

    /** Only for native explosions attributed to an ability. The event precedes the terrain change. */
    public static void afterExplosion(CoreAbility cast, EntityExplodeEvent event) {
        if (event.isCancelled() || PENDING.size() >= 16) return;
        var burst = new ExplosionDebris(cast, event.getLocation(), Material.OCHRE_FROGLIGHT);
        if (!burst.permitted(burst.center)) return;
        List<Piece> snapshots = new ArrayList<>();
        for (Block block : event.blockList()) {
            if (snapshots.size() >= 512) break;
            if (BlockSource.loaded(block.getLocation()) && block.getType().isSolid()
                    && !(block.getState() instanceof TileState))
                snapshots.add(new Piece(block.getLocation(), block.getBlockData()));
        }
        PENDING.add(new Detonation(event, burst, snapshots));
    }

    private boolean permitted(Location at) {
        var player = cast.getPlayer();
        return created == generation && player != null && player.isOnline() && !player.isDead()
                && at.isWorldLoaded() && at.getWorld() == player.getWorld() && BlockSource.loaded(at)
                && !RegionProtection.isRegionProtected(cast, at) && created == generation;
    }

    public void emit() {
        if (emitted || FLYING.size() >= LIMIT || !permitted(center)) return;
        emitted = true;
        if (!pieces.isEmpty()) {
            for (Piece piece : pieces) {
                if (FLYING.size() >= LIMIT) break;
                Location point = piece.center();
                if (permitted(point)) launch(point, piece.data(), false);
            }
            return;
        }
        // Keep rapid pulses on one face from producing a new cloud on every damage sample.
        for (Fragment fragment : FLYING) {
            ExplosionDebris prior = fragment.source;
            if (cast == prior.cast && prior.center.getWorld() == center.getWorld() && prior.pieces.isEmpty()
                    && prior.center.distanceSquared(center) < 1 && fragment.age < 6) return;
        }
        BlockData theme = accent.createBlockData();
        BlockData face = nearbySurface();
        Location origin = exposedOrigin();
        if (origin == null || !permitted(origin)) return;
        for (int i = 0; i < CHIPS && FLYING.size() < LIMIT && created == generation; i++)
            launch(origin, face != null && i % 3 != 0 ? face : theme, true);
    }

    /** A chip starts on the open side of a struck face, never buried inside the wall. */
    private Location exposedOrigin() {
        Block solid = center.getBlock();
        if (solid.isPassable()) return center;
        Location best = null;
        double closest = Double.POSITIVE_INFINITY;
        var cell = solid.getLocation().add(.5, .5, .5);
        for (var face : org.bukkit.block.BlockFace.values()) {
            if (!face.isCartesian()) continue;
            Vector normal = face.getDirection();
            double gap = .57 - center.toVector().subtract(cell.toVector()).dot(normal);
            if (gap >= closest) continue;
            Location point = center.clone().add(normal.multiply(gap));
            if (permitted(point) && point.getBlock().isPassable()) {
                best = point;
                closest = gap;
            }
        }
        return best;
    }

    /** Sample the struck face rather than an arbitrary distant floor. Never load a neighboring chunk. */
    private BlockData nearbySurface() {
        BlockData closest = null;
        double best = .83;
        for (var side : org.bukkit.block.BlockFace.values()) {
            if (!side.isCartesian() && side != org.bukkit.block.BlockFace.SELF) continue;
            Location sample = center.clone().add(side.getDirection().multiply(.55));
            if (!BlockSource.loaded(sample)) continue;
            Block block = sample.getBlock();
            if (!block.getType().isSolid()) continue;
            double distance = block.getLocation().add(.5, .5, .5).distanceSquared(center);
            if (distance < best && permitted(sample) && !(block.getState() instanceof TileState)) {
                best = distance;
                closest = block.getBlockData();
            }
        }
        return closest;
    }

    private static Vector chipMotion(ThreadLocalRandom random) {
        double angle = random.nextDouble(2 * Math.PI);
        return new Vector(Math.cos(angle), 0, Math.sin(angle)).multiply(random.nextDouble(.13, .39))
                .setY(random.nextDouble(.16, .38));
    }

    private Vector chunkMotion(Location point, ThreadLocalRandom random) {
        // The middle of a crater kicks harder. Pieces on its rim fan out at a lower angle.
        Vector offset = point.toVector().subtract(center.toVector());
        double distance = offset.length();
        double horizontal = Math.hypot(offset.getX(), offset.getZ());
        double pressure = 1 / (1 + .16 * distance);
        double elevation = offset.getY() / Math.max(1, distance);
        double spread = horizontal / Math.max(1, distance);
        double angle = horizontal < .1 ? random.nextDouble(2 * Math.PI)
                : Math.atan2(offset.getZ(), offset.getX()) + random.nextDouble(-.37, .37);
        // Vary the two impulses independently so the debris doesn't form a uniform shell.
        double speed = .275 + .34 * pressure + .10 * spread + random.nextDouble(-.135, .135);
        double lift = .48 + .39 * pressure + .10 * elevation + random.nextDouble(-.12, .12);
        return new Vector(speed * Math.cos(angle), lift, speed * Math.sin(angle));
    }

    /** Take over an existing chip after a brief movement burst, without spawning another entity. */
    public static boolean releaseChip(CoreAbility cast, BlockDisplay chip, Vector impulse) {
        if (!chip.isValid() || FLYING.size() >= LIMIT) return false;
        Location point = chip.getLocation();
        var debris = new ExplosionDebris(cast, point, chip.getBlock().getMaterial());
        if (!debris.permitted(point) || !point.getBlock().isPassable()) return false;
        FLYING.add(new Fragment(debris, chip, impulse, chip.getTransformation().getScale().x(), FragmentKind.WALL_KICK));
        return true;
    }

    private void launch(Location point, BlockData data, boolean chip) {
        var random = ThreadLocalRandom.current();
        float size = (float) (chip ? random.nextDouble(.07, .16) : random.nextDouble(.72, .94));
        Vector motion = chip ? chipMotion(random) : chunkMotion(point, random);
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
        if (!display.isValid() || created != generation || FLYING.size() >= LIMIT
                || display.getWorld() != at.getWorld() || display.getLocation().distanceSquared(at) > .001) {
            display.remove();
            return;
        }
        FLYING.add(new Fragment(this, display, motion, size, chip ? FragmentKind.CHIP : FragmentKind.CHUNK));
    }

    private enum FragmentKind { CHUNK, CHIP, WALL_KICK }

    private static final class Fragment {
        private final ExplosionDebris source;
        private final BlockDisplay display;
        private final Vector motion;
        private final DisplayMotion tumble = new DisplayMotion();
        private Location position;
        private final float size, spin;
        private final boolean chip, wallKick;
        private final Vector3f tumbleAxis;
        private final int life;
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
            life = wallKick ? 24 : chip ? random.nextInt(8, 12) : random.nextInt(12, 15);
            spin = (float) (chip ? random.nextDouble(.14, .42)
                    : random.nextDouble(.29, .59) * (random.nextBoolean() ? 1 : -1));
            // Each chunk rolls about its own fixed axis, roughly across its direction of travel.
            tumbleAxis = chip ? null : new Vector3f((float) motion.getZ(), (float) random.nextDouble(-.3, .3),
                    (float) -motion.getX()).normalize();
        }

        /** Check the swept path, including the lip of a crater and the far side of a chunk edge. */
        private boolean clear(Location here, Vector step) {
            int samples = Math.max(1, (int) Math.ceil(step.length() / .2));
            Location probe = here.clone();
            Vector delta = step.clone().multiply(1.0 / samples);
            for (int i = 0; i < samples; i++) {
                Location next = probe.clone().add(delta);
                if (!BlockSource.loaded(next) || GeneralMethods.crossesClosedCorner(probe, next)) return false;
                if (!probe.getBlock().equals(next.getBlock())
                        && (!source.permitted(next) || !next.getBlock().isPassable())) return false;
                probe = next;
            }
            return true;
        }

        private Vector redirect(Location here) {
            if (chip) {
                if (motion.getY() < 0) return null;
                motion.setX(-.65 * motion.getX()).setZ(-.65 * motion.getZ());
                return clear(here, motion) ? motion : null;
            }
            // A block ejected from the floor often has solid neighbors at its own height.
            // Let it rise past the lip before applying the rest of the sideways impulse.
            if (motion.getY() <= 0) return null;
            Vector lift = new Vector(0, motion.getY(), 0);
            if (clear(here, lift)) {
                Location above = here.clone().add(lift);
                if (!clear(above, motion))
                    motion.setX(-.78 * motion.getX()).setZ(-.78 * motion.getZ());
                return lift;
            }
            // Low ceilings eject pieces along the surface instead.
            motion.setY(0);
            if (clear(here, motion)) return motion;
            motion.multiply(-.8);
            return clear(here, motion) ? motion : null;
        }

        boolean advance() {
            // Fragments can be created during ability progress or by a later input event.
            // Count real renderer steps so both retire on the same schedule.
            if (++age >= life || !display.isValid() || display.getWorld() != source.center.getWorld()) return false;
            // Physics always advances from the last simulated position, even on quiet frames.
            Location here = position;
            if (!source.permitted(here) || !here.getBlock().isPassable()) return false;
            Vector step = clear(here, motion) ? motion : redirect(here);
            if (step == null) return false;
            Location next = here.clone().add(step);
            if (!source.permitted(next) || !next.getBlock().isPassable()) return false;
            position = next;
            if (source.created != generation || !display.isValid()) return false;
            if (wallKick) {
                // A gentler arc keeps the kick in view for about a second without extending the boost.
                motion.setX(motion.getX() * .91).setZ(motion.getZ() * .91);
                motion.setY(motion.getY() * .96 - .017);
            } else if (chip) {
                motion.multiply(.95);
                motion.setY(motion.getY() - .057);
            } else {
                motion.setX(motion.getX() * .90).setZ(motion.getZ() * .90);
                motion.setY(motion.getY() * .97 - .116);
            }
            if (age % DisplayMotion.TICKS != 0) return true;
            float scale = size * Math.min(1, (life - age) / (wallKick ? 6f : 4f));
            float turn = age * spin;
            Quaternionf rotation = chip ? new Quaternionf().rotateXYZ(turn, .7f * turn, -.4f * turn)
                    : new Quaternionf().rotationAxis(turn, tumbleAxis);
            if (!tumble.pose(0, display, next, scale, scale, scale, rotation)) return true;
            if (!display.teleport(next) || !display.isValid() || source.created != generation
                    || display.getWorld() != next.getWorld() || display.getLocation().distanceSquared(next) > .001)
                return false;
            MovingBlock.pose(display, scale, scale, scale, rotation);
            return true;
        }
    }

    public static void tick() {
        if (FLYING.isEmpty() && PENDING.isEmpty()) return;
        var queue = List.copyOf(PENDING);
        PENDING.clear();
        for (var part : List.copyOf(FLYING)) {
            try {
                if (part.advance()) continue;
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
                // The world can be unloaded or refuse a teleport mid-flight.
            }
            if (FLYING.remove(part)) part.display.remove();
        }
        // Newly confirmed native fragments appear at the exact original block positions.
        for (var detonation : queue) {
            if (detonation.event().isCancelled() || !detonation.burst().center.isWorldLoaded()) continue;
            var burst = detonation.burst();
            for (var old : detonation.before()) {
                if (BlockSource.loaded(old.center())) burst.changed(old.center().getBlock(), old.data());
            }
            burst.emit();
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
