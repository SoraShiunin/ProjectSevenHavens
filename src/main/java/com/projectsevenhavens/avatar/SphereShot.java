package com.projectsevenhavens.avatar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.avatar.ElementSphere.Mode;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

/** One independently aimed, swept and retired portion of a sphere. */
final class SphereShot implements AutoCloseable {
    private static final int TRAIL = 6;
    private final ElementSphere owner;
    private final Mode mode;
    private final SphereTerrain terrain;
    private final AvatarVisuals visuals;
    private final Set<UUID> hit = new HashSet<>();
    private final List<TempBlock> water = new ArrayList<>();
    private final double range, damage, speed, width;
    private final boolean guided, blue;
    private Location point;
    private Vector direction, velocity;
    private Block previous;
    private int age;
    private double distance;
    private final Location launchRoot;
    private boolean closed;

    SphereShot(ElementSphere owner, Mode mode, Location eye, boolean blue, SphereTerrain terrain) {
        this.owner = owner;
        this.mode = mode;
        this.blue = blue;
        this.terrain = terrain;
        this.point = eye;
        direction = eye.getDirection().normalize();
        range = Math.clamp(owner.power(mode.key + "-range", 20), .1, 128);
        damage = Math.clamp(owner.power(mode.key + "-damage", mode == Mode.STREAM ? 8 : 3), 0, 100);
        double base = Math.clamp(Wilds.number(owner, mode.key + "-speed", mode == Mode.STREAM ? 1.2 : mode == Mode.WATER ? 2 : 3), .05, 8);
        speed = mode == Mode.WATER ? WaterPace.ATTACK.scale(base) : mode == Mode.EARTH ? base * .75 : base;
        velocity = direction.clone().multiply(speed);
        guided = mode == Mode.WATER || mode == Mode.STREAM || mode == Mode.FIRE && Wilds.flag(owner, "fire-controllable", true);
        width = switch (mode) {
            case EARTH -> .5;
            case AIR, FIRE -> .25;
            case WATER -> .18;
            case STREAM -> .28;
        };
        visuals = new AvatarVisuals(owner, mode == Mode.STREAM ? 4 * TRAIL : 1);
        launchRoot = mode == Mode.STREAM || mode == Mode.EARTH ? DisplayOrigin.body(owner.getPlayer()) : null;
    }

    void launch() {
        if (mode == Mode.EARTH) visuals.place(0, launchRoot, Material.DIRT, .45f, .45f, new Quaternionf());
    }

    Location point() { return point; }
    ElementalPart material() { return mode.material; }

    private boolean live() {
        return !closed && CastChecks.active(owner) && point.getWorld() == owner.getPlayer().getWorld();
    }

    boolean advance() {
        if (!live() || ++age > 1200 || distance >= range || !CastChecks.permitted(owner, point)) return false;
        if (guided && owner.controls()) {
            Location aim = BlockSource.projectileBlockAim(owner.getPlayer(), range, null);
            if (aim == null) return false;
            Location pivot = mode == Mode.STREAM ? point : GeneralMethods.getBendingEye(owner.getPlayer());
            Vector course = aim.toVector().subtract(pivot.toVector());
            if (course.lengthSquared() > .000001) direction = course.normalize();
        }
        if (mode == Mode.EARTH && velocity.lengthSquared() > .000001) direction = velocity.clone().normalize();
        double length = Math.min(range - distance, mode == Mode.EARTH ? velocity.length() : speed);
        int steps = Math.max(1, (int) Math.ceil(length / .16));
        Vector stride = direction.clone().multiply(length / steps);
        for (int step = 0; step < steps; step++) {
            Location next = point.clone().add(stride);
            if (!live() || !CastChecks.permitted(owner, next) || GeneralMethods.crossesClosedCorner(point, next)
                    || AirShield.blocksAttack(owner, point, next)) return false;
            if (blocked(next, mode == Mode.EARTH || mode == Mode.STREAM)) return false;
            if (owner.reactAt(next, material(), direction) || !live() || blocked(next, false)) return false;
            Block cell = next.getBlock();
            boolean fresh = !cell.equals(previous);
            if (fresh && (mode == Mode.WATER || mode == Mode.FIRE)) {
                if (mode == Mode.WATER) water.removeIf(TempBlock::isReverted);
                TempBlock lease = terrain.trail(cell, mode == Mode.WATER, blue);
                if (mode == Mode.WATER && lease != null) {
                    if (!live()) WaterSourceVolume.releaseLayer(lease);
                    else water.add(lease);
                }
            }
            if (!live()) return false;
            Location from = point;
            point = next;
            previous = cell;
            distance += length / steps;
            if (fresh) trail();
            if (directHit(from, cell) && mode != Mode.EARTH && mode != Mode.STREAM) return false;
        }
        if (!live()) return false;
        if (mode == Mode.EARTH) {
            velocity.setY(velocity.getY() - .04 * .75 * .75).multiply(Math.pow(.98, .75));
            if (!visuals.place(0, point, Material.DIRT, 1, 1, new Quaternionf()))
                point.getWorld().spawnParticle(Particle.BLOCK, point, 7, .35, .35, .35, 0, Material.DIRT.createBlockData());
        } else if (mode == Mode.STREAM) drawStream();
        return true;
    }

    /** Test the head's full width, including taller collision shapes rooted in the block below it. */
    private boolean blocked(Location at, boolean detonate) {
        var world = at.getWorld();
        BoundingBox box = BoundingBox.of(at, width - .00001, width - .00001, width - .00001);
        // An unavailable cell stops travel but can never count as a terrain hit.
        if (box.getMinY() < world.getMinHeight() || box.getMaxY() >= world.getMaxHeight()
                || !world.getWorldBorder().isInside(box.getMin().toLocation(world))
                || !world.getWorldBorder().isInside(box.getMax().toLocation(world))) return true;
        Block cell = at.getBlock();
        if (mode != Mode.WATER && mode != Mode.STREAM && BlockSource.liquidStopsFire(cell)) {
            if (detonate) impact(cell);
            return true;
        }
        for (int x = Location.locToBlock(box.getMinX()); x <= Location.locToBlock(box.getMaxX()); x++) {
            for (int z = Location.locToBlock(box.getMinZ()); z <= Location.locToBlock(box.getMaxZ()); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return true;
                int low = Math.max(world.getMinHeight(), Location.locToBlock(box.getMinY()) - 1);
                int high = Math.min(world.getMaxHeight() - 1, Location.locToBlock(box.getMaxY()));
                for (int y = low; y <= high; y++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.isPassable() && block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) {
                        if (detonate) impact(block);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void trail() {
        switch (mode) {
            case AIR -> point.getWorld().spawnParticle(Particle.CLOUD, point, 5, .125, .125, .125, .01);
            case FIRE -> {
                point.getWorld().spawnParticle(blue ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, point, 5, .13, .13, .13, .015);
                point.getWorld().spawnParticle(Particle.LARGE_SMOKE, point, 1, .1, .1, .1, .005);
            }
            case WATER -> point.getWorld().spawnParticle(point.getBlock().isLiquid() ? Particle.BUBBLE : Particle.SPLASH,
                    point, 4, .1, .1, .1, .01);
            default -> { }
        }
    }

    private boolean directHit(Location from, Block cell) {
        boolean actualWater = mode == Mode.WATER && water.stream().anyMatch(lease -> lease.getBlock().equals(cell) && lease.isExposed());
        var contacts = actualWater ? ProjectileContact.inBlock(owner, cell, .5) : ProjectileContact.between(owner, from, point, width);
        for (var entry : contacts) {
            if (!(entry instanceof LivingEntity target) || !strike(target, from)) continue;
            if (mode != Mode.STREAM && mode != Mode.EARTH) return true;
        }
        return false;
    }

    private boolean strike(LivingEntity target, Location contact) {
        if (!live() || hit.contains(target.getUniqueId()) || !AvatarContact.enemy(owner, contact, target)) return false;
        hit.add(target.getUniqueId());
        if (!DamageHandler.damageEntityConfirmed(target, damage, owner)) return false;
        if (live() && AvatarContact.enemy(owner, contact, target)) {
            if (mode == Mode.AIR || mode == Mode.STREAM) {
                double force = Math.clamp(Wilds.number(owner, mode.key + "-push", mode == Mode.AIR ? 2 : 6), 0, 8);
                AvatarContact.push(owner, contact, target, direction.clone().multiply(force));
            }
            if (mode == Mode.FIRE) FireDamageTimer.ignite(owner, target, Math.clamp(Wilds.ticks(owner, "fire-burn", 60), 1, 1200));
        }
        return true;
    }

    private void impact(Block obstacle) {
        Location surface = obstacle.getLocation().add(.5, .5, .5);
        if (!live() || !CastChecks.permitted(owner, surface) || !CastChecks.permitted(owner, point)) return;
        boolean stream = mode == Mode.STREAM;
        int radius = Math.clamp(Math.round(owner.power(mode.key + "-crater-radius", stream ? 6 : 3)), 0, 6);
        point.getWorld().spawnParticle(Particle.EXPLOSION, point, stream ? 5 : 1, .1, .1, .1, 0);
        point.getWorld().playSound(point, Sound.ENTITY_GENERIC_EXPLODE, .55f, stream ? .75f : 1.2f);
        // Cover is evaluated before any terrain is removed.
        if (stream && radius > 0) {
            for (var entity : point.getWorld().getNearbyEntities(point, radius, radius, radius, GeneralMethods.getLivingEntityFilter())) {
                if (entity instanceof LivingEntity target && ProjectileContact.overlapsSphere(point, radius, target.getBoundingBox()))
                    strike(target, point);
            }
        }
        if (!live()) return;
        var debris = new ExplosionDebris(owner, point, stream ? Material.BLUE_CONCRETE : Material.DIRT);
        terrain.crater(point, surface, radius, stream, debris);
        if (live() && CastChecks.permitted(owner, surface) && CastChecks.permitted(owner, point)) debris.emit();
    }

    /** Four helical strands converge into the damaging head. The wake is purely visual. */
    private void drawStream() {
        Vector right = direction.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < .0001) right = new Vector(1, 0, 0);
        right.normalize();
        Vector up = right.clone().crossProduct(direction).normalize();
        Material[] palette = { Material.WHITE_STAINED_GLASS, Material.COARSE_DIRT,
                blue ? Material.LIGHT_BLUE_CONCRETE : Material.ORANGE_CONCRETE, Material.BLUE_CONCRETE };
        double length = Math.min(4, distance);
        Vector toRoot = distance <= 4 ? launchRoot.toVector().subtract(point.toVector()) : null;
        for (int strand = 0; strand < palette.length; strand++) {
            Location start = point;
            for (int segment = 0; segment < TRAIL; segment++) {
                int index = strand * TRAIL + segment;
                double d = length * (segment + 1) / TRAIL, r = Math.min(.75, .19 * d);
                double angle = age * .35 + strand * Math.PI / 2 - d * 1.2;
                Vector offset = direction.clone().multiply(-d).add(right.clone().multiply(Math.cos(angle) * r))
                        .add(up.clone().multiply(Math.sin(angle) * r));
                // Bring all four strands to the same point until the original tail clears the caster.
                if (toRoot != null) {
                    double t = (segment + 1.0) / TRAIL, weight = t * t * t;
                    offset.multiply(1 - t * t).add(toRoot.clone().multiply(weight));
                }
                Location end = point.clone().add(offset);
                if (!CastChecks.permitted(owner, end) || offset.lengthSquared() < 1e-8
                        || !BlockSource.clearAim(point, offset.clone().normalize(), offset.length(), null)) {
                    for (int i = segment; i < TRAIL; i++) visuals.hide(strand * TRAIL + i);
                    break;
                }
                if (!visuals.line(index, start, end, palette[strand], .14f) && live())
                    point.getWorld().spawnParticle(Particle.BLOCK, end, 2, .04, .04, .04, 0, palette[strand].createBlockData());
                start = end;
            }
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        visuals.close();
        for (TempBlock lease : water) WaterSourceVolume.releaseLayer(lease);
        water.clear();
    }
}
