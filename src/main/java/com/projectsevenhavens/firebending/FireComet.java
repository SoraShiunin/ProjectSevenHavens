package com.projectsevenhavens.firebending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A held six-block focus followed by a straight, independently moving comet. */
public final class FireComet extends FlameCast {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final int slot;
    private final int charge;
    private final double speed, range, radius;
    private BlockDisplay core;
    private Vector direction;
    private double travelled;
    private boolean ready, launched, releasing;

    public FireComet(Player player) {
        super(player);
        slot = player.getInventory().getHeldItemSlot();
        charge = Math.min(599, Wilds.ticks(this, "charge", 140));
        speed = number("speed", 1, .05, 8);
        range = number("range", 35, .1, 128);
        radius = number("radius", 3, .1, 8);
        begin(true, this::focus);
    }

    private boolean focus() {
        Location eye = GeneralMethods.getBendingEye(player);
        if (slot != player.getInventory().getHeldItemSlot() || !open(eye)) return false;
        direction = eye.getDirection();
        at = eye;
        for (int i = 1; i <= 30; i++) {
            Location next = eye.clone().add(direction.clone().multiply(i * .2));
            if (!permitted(next)) return false;
            if (!next.getBlock().getType().isAir() || !clear(at, next)) break;
            at = next;
        }
        return true;
    }

    boolean preparing() {
        return !launched && !isRemoved();
    }

    void release() {
        if (!preparing() || releasing) return;
        releasing = true;
        try {
            if (getRunningTicks() <= charge || getRunningTicks() > 600 || !CastChecks.maintain(this, true)
                    || !focus() || !pay()) {
                remove();
                return;
            }
            launched = true;
            ready = true;
            render();
        } finally {
            releasing = false;
        }
    }

    private void render() {
        float size = (float) (.15 + 1.45 * Math.min(1, getRunningTicks() / (double) Math.max(1, charge)));
        double yaw = Math.atan2(-direction.getX(), direction.getZ());
        boolean sample = displayMotion.due() || core == null;
        var rotation = sample ? new Quaternionf().rotateY((float) -yaw) : null;
        boolean draw = sample && displayMotion.pose(0, core, at, size, size, size, rotation);
        if (core == null) {
            core = MovingBlock.spawn(this, at, getFireType().createBlockData(), size);
            if (core == null) {
                remove();
                return;
            }
            core.setBrightness(new Display.Brightness(15, 15));
        } else if (!MovingBlock.move(this, core, at, draw)) {
            remove();
            return;
        }
        if (draw) MovingBlock.pose(core, size, size, size, rotation);
        // Two counter-tilted hoops. Each starts as a single spark and fills out when ready.
        int points = ready ? 8 : 1;
        double phase = ready ? getRunningTicks() - charge : getRunningTicks() * Math.PI / 18;
        for (int i = 0; i < points; i++) {
            double angle = phase + i * Math.PI / 4;
            for (int sign = -1; sign <= 1; sign += 2) {
                Vector offset = new Vector(Math.cos(angle) * 2.2, Math.sin(angle) * 2.2, 0)
                        .rotateAroundX(sign * .7 * Math.PI).rotateAroundY(Math.PI / 2 - yaw);
                Location spark = at.clone().add(offset);
                if (!open(spark)) continue;
                playFirebendingParticles(spark, 1, 0, 0, 0);
                spark.getWorld().spawnParticle(Particle.LARGE_SMOKE, spark, 1, 0, 0, 0, .02);
            }
        }
        emitFirebendingLight(at);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, !launched) || !permitted(at)) {
            remove();
            return;
        }
        if (!launched) {
            if (!player.isSneaking() || getRunningTicks() > 600 || !focus()) {
                remove();
                return;
            }
            if (!ready && getRunningTicks() > charge) {
                ready = true;
                at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2, .8f);
            }
            render();
            return;
        }

        double distance = Math.min(speed, range - travelled);
        int samples = Math.max(1, (int) Math.ceil(distance / .2));
        Vector stride = direction.clone().multiply(distance / samples);
        for (int i = 0; i < samples; i++) {
            Location next = at.clone().add(stride);
            Step result = step(at, next, ElementalPart.FIRE_SHOT);
            if (result != Step.OPEN) {
                if (result == Step.SOLID) blast(next.getBlock());
                else remove();
                return;
            }
            Location previous = at;
            at = next;
            for (var entity : ProjectileContact.between(this, previous, next, .8)) {
                if (entity instanceof LivingEntity target && reachable(at, target)) {
                    blast(at.getBlock());
                    return;
                }
            }
        }
        travelled += distance;
        if (travelled + .000001 >= range || nearEnemy()) {
            blast(at.getBlock());
            return;
        }
        if (getRunningTicks() % 3 == 0) playFirebendingSound(at);
        render();
    }

    /** The proximity fuse is distinct from direct contact with the 1.6-block core. */
    private boolean nearEnemy() {
        double fuse = Math.min(3, radius);
        for (var entity : at.getWorld().getNearbyEntities(at, fuse, fuse, fuse))
            if (entity instanceof LivingEntity target && ProjectileContact.overlapsSphere(at, fuse, target.getBoundingBox())
                    && reachable(at, target)) return true;
        return false;
    }

    private void blast(Block impact) {
        if (!CastChecks.active(this) || !permitted(at)) {
            remove();
            return;
        }
        try {
            playFirebendingParticles(at, 20, .5, .5, .5);
            at.getWorld().spawnParticle(Particle.FIREWORK, at, 20, .5, .5, .5, .5);
            at.getWorld().playSound(at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 5, 1);
            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 5, .8f);
            // Resolve sight lines before opening a crater. Cover still shields the far side.
            int checked = 0;
            for (var entity : at.getWorld().getNearbyEntities(at, radius, radius, radius, LivingEntity.class::isInstance)) {
                if (++checked > 128 || isRemoved()) break;
                if (entity instanceof LivingEntity target && ProjectileContact.overlapsSphere(at, radius, target.getBoundingBox())
                        && reachable(at, target))
                    DamageHandler.damageEntityConfirmed(target, number("damage", 12, 0, 1000), this);
            }
            if (!CastChecks.active(this)) return;
            var debris = new ExplosionDebris(this, at,
                    getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK);
            if (Wilds.flag(this, "terrain-enabled", true)) excavate(impact, debris);
            if (CastChecks.active(this) && CastChecks.permitted(this, at)) debris.emit();
        } finally {
            remove();
        }
    }

    private boolean editable(Block cell) {
        var material = cell.getType();
        return material.isSolid() && !cell.isPassable() && !material.hasGravity() && material.getHardness() >= 0
                && Float.isFinite(material.getBlastResistance()) && material.getBlastResistance() >= 0
                && !wet(cell) && !isIce(cell) && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell)
                && !(cell.getState() instanceof TileState) && !(cell.getBlockData() instanceof Bisected)
                && !(cell.getBlockData() instanceof Bed);
    }

    private void excavate(Block impact, ExplosionDebris debris) {
        int n = (int) Math.min(6, radius);
        List<Block> cells = new ArrayList<>();
        for (int x = -n; x <= n; x++) for (int y = -n; y <= n; y++) for (int z = -n; z <= n; z++) {
            if (x * x + y * y + z * z >= n * n) continue;
            Location point = impact.getLocation().add(x + .5, y + .5, z + .5);
            if (BlockSource.loaded(point) && editable(point.getBlock())) cells.add(point.getBlock());
        }
        cells.sort(Comparator.comparingDouble(b -> b.getLocation().add(.5, .5, .5).distanceSquared(at)));
        long duration = 50L * Math.clamp(Wilds.ticks(this, "terrain-duration", 2400), 1, 12000);
        for (Block cell : cells.stream().limit(128).toList()) {
            if (!CastChecks.active(this)) break;
            Location center = cell.getLocation().add(.5, .5, .5);
            if (!permitted(center) || !editable(cell)) continue;
            var before = cell.getBlockData();
            var event = new BlockBreakEvent(cell, player);
            event.setDropItems(false);
            event.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !CastChecks.active(this) || !permitted(center)
                    || !before.equals(cell.getBlockData()) || !editable(cell)) continue;
            new TempBlock(cell, Material.AIR.createBlockData(), duration, this).setCanSuffocate(false);
            debris.changed(cell, before);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        if (core != null) {
            core.remove();
            core = null;
        }
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "FireComet"; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return true; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000); }
    @Override public boolean isCollidable() { return launched; }
    @Override public double getCollisionRadius() { return .6; }
    @Override public List<Location> getLocations() { return launched ? List.of(at.clone()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return launched ? ElementalPart.FIRE_SHOT : ElementalPart.NONE; }
}
