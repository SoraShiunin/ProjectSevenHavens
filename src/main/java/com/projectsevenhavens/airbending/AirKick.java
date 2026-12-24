package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.wilds.Wilds;

/** Push away from the caster's forward axis, preserving an airborne opponent's vertical speed. */
public final class AirKick extends AirAbility {
    private Location origin, eye;
    private Vector right;
    private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
    private double previous;
    private boolean paid;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double radius;
    @Attribute("Push") private double power;

    public AirKick(Player player) {
        super(player);
        CastChecks.open(this, this::kick);
    }

    private void kick() {
        origin = player.getLocation();
        eye = GeneralMethods.getBendingEye(player);
        Vector forward = CastChecks.horizontal(player);
        right = new Vector(-forward.getZ(), 0, forward.getX());
        radius = Wilds.number(this, "range", 4);
        power = Wilds.number(this, "push", 3.6);
        cooldown = Wilds.cooldown(this, 1500);
        if (radius <= 0 || power <= 0 || !CastChecks.permitted(this, eye)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        radius = Math.clamp(radius, 0, 10);
        power = Math.clamp(power, 0, 6);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, !paid) || !CastChecks.permitted(this, origin)) { remove(); return; }
        double front = EffectTravel.reach(getRunningTicks(), 1, radius);
        if (front <= previous) return;
        Location waist = origin.clone().add(0, .7, 0);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            Location point = waist.clone().add(Math.sin(angle) * front, 0, Math.cos(angle) * front);
            if (GustContact.visible(this, waist, point)) GustContact.cloud(point, 1, .055);
        }
        for (var entity : origin.getWorld().getNearbyEntities(origin, front, front, front)) {
            if (isRemoved() || hit.size() >= 32) break;
            if (!(entity instanceof LivingEntity target) || target == player || hit.contains(target.getUniqueId())) continue;
            double d2 = target.getLocation().distanceSquared(origin);
            if (d2 > front * front || d2 < previous * previous || !GustContact.movable(this, target)
                    || !GustContact.clear(this, eye, GustContact.center(target), .1)) continue;
            double offset = target.getLocation().toVector().subtract(origin.toVector()).dot(right);
            double y = target.getVelocity().getY();
            Vector push = right.clone().multiply(offset < 0 ? -power : power)
                    .setY(target.isOnGround() ? Math.max(.4, y) : y);
            if (!WindImpulse.push(this, target, push, () -> CastChecks.maintain(this, !paid),
                    () -> paid || (paid = CastChecks.pay(this)))) continue;
            hit.add(target.getUniqueId());
            if (hit.size() == 1) bPlayer.addCooldown(this);
            if (isRemoved()) break;
            Location at = target.getLocation().add(0, .6, 0);
            if (CastChecks.permitted(this, at) && !reactAt(at, push)) GustContact.cloud(at, 5, .15);
        }
        previous = front;
        if (front >= radius || hit.size() >= 32) remove();
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "AirKick"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 1500); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public Location getLocation() { return origin; }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.WIND; }
}
