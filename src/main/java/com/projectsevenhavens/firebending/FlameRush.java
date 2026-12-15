package com.projectsevenhavens.firebending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Four orbits gather at the eyes. A second sneak sends them along the caster's live aim. */
public final class FlameRush extends FlameCast implements ComboAbility {
    private final Set<UUID> hit = new HashSet<>();
    private final Set<Block> flames = new HashSet<>();
    private final Location origin;
    private final int formation;
    private final double range, speed, damage;
    private final boolean createFlames;
    private boolean requested, launched;
    private double radius = .05;
    private int flight;

    public FlameRush(Player player) {
        super(player);
        origin = GeneralMethods.getBendingEye(player);
        at = origin.clone();
        formation = Math.clamp(Wilds.ticks(this, "formation", 18), 1, 2400);
        range = number("range", 35, .1, 128);
        speed = number("speed", 2, .05, 8);
        damage = number("damage", 3, 0, 1000);
        createFlames = Wilds.flag(this, "create-flames", true);
        if (begin(true, () -> open(origin))) {
            // The final FireBlast release belongs to the combo, not a second charged projectile.
            var charge = FireBlastCharged.reserveForKick(player);
            if (charge != null) charge.completeKickReservation(true);
        }
    }

    boolean preparing() {
        return !launched && !isRemoved();
    }

    void requestLaunch() {
        if (preparing()) requested = true;
    }

    private boolean commit() {
        if (paid) return CastChecks.active(this);
        if (!pay()) {
            remove();
            return false;
        }
        bPlayer.addCooldown(this);
        return CastChecks.active(this);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || getRunningTicks() > 2400 || !permitted(at)) {
            remove();
            return;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        Vector direction = eye.getDirection();
        if (!launched) {
            at = eye.clone().add(direction.clone().multiply(.02));
            if (!bPlayer.canCurrentlyBendWithWeapons() || !open(at) || origin.distanceSquared(at) > range * range / 4) {
                remove();
                return;
            }
            if (!requested && !player.isSneaking()) {
                radius = .05 + 1.8 * Math.min(1, getRunningTicks() / (double) formation);
                gather();
                damage(at, at);
                return;
            }
            if (!commit()) return;
            launched = true;
        }

        int count = Math.max(1, (int) Math.ceil(speed / .2));
        Vector stride = direction.clone().multiply(speed / count);
        Location previous = at;
        for (int i = 0; i < count; i++) {
            Location next = at.clone().add(stride);
            if (origin.distanceSquared(next) > range * range || step(at, next, ElementalPart.FIRE_SHOT) != Step.OPEN) {
                remove();
                return;
            }
            at = next;
        }
        if (at.distanceSquared(player.getLocation()) > 16 && radius < 1.4) radius = Math.min(1.4, radius + .2);
        flight++;
        swirl(direction);
        damage(previous, at);
        if (!isRemoved() && createFlames && flames.size() < 256) trail();
    }

    private void gather() {
        double angle = getRunningTicks() * Math.PI / 24;
        double c = Math.cos(angle), s = Math.sin(angle), x = radius * c, z = radius * s;
        Location[] orbits = {
                at.clone().add(x, s, z), at.clone().add(-x, -c, -z),
                at.clone().add(-x * c, -s, -z * c), at.clone().add(x * s, c, z * s)
        };
        for (int i = 0; i < orbits.length; i++) {
            if (!open(orbits[i]) || !clear(at, orbits[i])) continue;
            playFirebendingParticles(orbits[i], 4, 0, 0, 0, .005);
            if (i < 2) orbits[i].getWorld().spawnParticle(Particle.LARGE_SMOKE, orbits[i], 1, 0, 0, 0, .002);
        }
        if (getRunningTicks() % 12 == 0) playFirebendingSound(at);
    }

    private void swirl(Vector direction) {
        double phase = flight * Math.PI / 20;
        Vector right = Math.abs(direction.getY()) > .99 ? new Vector(1, 0, 0)
                : direction.clone().crossProduct(new Vector(0, 1, 0)).normalize();
        Vector up = right.clone().crossProduct(direction).normalize();
        double edge = getCollisionRadius();
        for (int n = 0; n < 20; n++) {
            double theta = phase + n * Math.PI / 10;
            Location spark = at.clone().add(right.clone().multiply(edge * Math.cos(theta)))
                    .add(up.clone().multiply(edge * Math.sin(theta)));
            if (!open(spark) || !clear(at, spark)) continue;
            playFirebendingParticles(spark, 1, .05, .05, .05, .02);
            if (n % 5 == 0) spark.getWorld().spawnParticle(Particle.LARGE_SMOKE, spark, 1, 0, 0, 0, .02);
        }
        playFirebendingParticles(at, 5 + (int) (12 * radius), radius / 3, radius / 3, radius / 3, radius / 40);
        if (flight % 6 == 1) playFirebendingSound(at);
    }

    private void damage(Location from, Location to) {
        double reach = launched ? getCollisionRadius() : Math.max(.25, radius);
        int checked = 0;
        for (var entity : ProjectileContact.between(this, from, to, reach)) {
            if (++checked > 128 || isRemoved() || hit.size() >= 256) break;
            if (!(entity instanceof LivingEntity target) || hit.contains(target.getUniqueId())) continue;
            Vector travel = to.toVector().subtract(from.toVector());
            double fraction = travel.lengthSquared() < .000001 ? 0
                    : Math.clamp(target.getBoundingBox().getCenter().subtract(from.toVector()).dot(travel) / travel.lengthSquared(), 0, 1);
            Location contact = from.clone().add(travel.multiply(fraction));
            if (!ProjectileContact.overlapsSphere(contact, reach, target.getBoundingBox()) || !reachable(contact, target)) continue;
            if (!commit()) return;
            if (reachable(contact, target) && DamageHandler.damageEntityConfirmed(target, damage, this)) hit.add(target.getUniqueId());
        }
    }

    private void trail() {
        double reach = 1.1 + radius;
        int n = (int) Math.ceil(reach);
        for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            for (int y = -n; y <= n; y++) {
                if (flames.size() >= 256 || isRemoved()) return;
                Location center = at.getBlock().getLocation().add(x + .5, y + .5, z + .5);
                if (center.distanceSquared(at) > reach * reach || !BlockSource.loaded(center)) continue;
                Block floor = center.getBlock();
                if (!dryFloor(floor)) continue;
                Location air = center.add(0, 1, 0);
                if (!open(air) || flames.contains(air.getBlock()) || !clear(at, air)) continue;
                if (light(air.getBlock(), 240) != null) flames.add(air.getBlock());
            }
        }
    }

    @Override public String getName() { return "FlameRush"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 1000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isCollidable() { return launched; }
    @Override public double getCollisionRadius() { return 1.5 + radius; }
    @Override public List<Location> getLocations() { return launched ? List.of(at.clone()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return launched ? ElementalPart.FIRE_SHOT : ElementalPart.NONE; }
    @Override public Object createNewComboInstance(Player player) { return new FlameRush(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
