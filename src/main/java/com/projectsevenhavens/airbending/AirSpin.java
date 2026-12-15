package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.combo.WindCombos;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A separate accelerating gust follows each opponent initially in the forward cone. */
public final class AirSpin extends AirAbility implements ComboAbility {
    private static final double WIDTH = .55;
    private final List<Gust> gusts = new ArrayList<>();
    private Location origin;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private int duration;

    public AirSpin(Player player) {
        super(player);
        WindCombos.open(this, this::launch);
    }

    private void launch() {
        if (hasAbility(player, AirSpin.class)) return;
        range = Wilds.number(this, "range", 12);
        cooldown = Wilds.cooldown(this, 4000);
        duration = Math.clamp(Wilds.ticks(this, "duration", 600), 1, 600);
        Location feet = GeneralMethods.getBendingPosition(player);
        origin = feet.clone().add(0, 1, 0);
        if (range <= 0 || !CastChecks.permitted(this, origin)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        range = Math.clamp(range, 0, 32);
        Vector aim = feet.getDirection();
        for (var entity : feet.getWorld().getNearbyEntities(feet, range, range, range)) {
            if (!(entity instanceof LivingEntity living) || living == player) continue;
            Vector offset = living.getLocation().toVector().subtract(feet.toVector());
            if (offset.lengthSquared() < 1e-8 || offset.normalize().dot(aim) <= .5 || !valid(living)) continue;
            gusts.add(new Gust(living));
            if (gusts.size() >= 32) break;
        }
        if (gusts.isEmpty() || !WindCombos.commit(this)) { remove(); return; }
        bPlayer.addCooldown(this);
        if (!isRemoved() && getConfig().getBoolean("Properties.Air.PlaySound")) {
            feet.getWorld().playSound(feet, Sound.ENTITY_CREEPER_HURT, 1, 2);
        }
    }

    private boolean valid(LivingEntity target) {
        return GustContact.movable(this, target) && target.getWorld() == origin.getWorld()
                && target.getLocation().distanceSquared(origin) <= 4 * range * range
                && GustContact.clear(this, origin, GustContact.center(target), .08);
    }

    @Override public void progress() {
        if (getRunningTicks() > duration || !CastChecks.maintain(this, false)) { remove(); return; }
        for (Gust gust : List.copyOf(gusts)) {
            if (isRemoved()) return;
            if (gusts.contains(gust) && !gust.advance()) gusts.remove(gust);
        }
        if (gusts.isEmpty()) remove();
    }

    private final class Gust {
        private final LivingEntity target;
        private Location point = origin;
        private final Vector steering;

        Gust(LivingEntity target) {
            this.target = target;
            steering = GustContact.center(target).toVector().subtract(origin.toVector()).add(new Vector(0, 1, 0));
            if (steering.lengthSquared() > 1e-8) steering.normalize();
        }

        boolean advance() {
            if (!valid(target) || point.distanceSquared(origin) > 4 * range * range) return false;
            Vector offset = GustContact.center(target).toVector().subtract(point.toVector());
            steering.add(offset.subtract(steering.clone().multiply(.05)).multiply(.75));
            Vector step = steering.clone().multiply(.05);
            int steps = Math.clamp((int) Math.ceil(step.length() / .25), 1, 64);
            step.multiply(1d / steps);
            for (int n = 0; n < steps; n++) {
                Location from = point;
                Location next = point.clone().add(step);
                if (!GustContact.clear(AirSpin.this, point, next, .1) || !next.getBlock().getType().isAir()
                        || reactAt(next, step) || isRemoved()) return false;
                point = next;
                if (ProjectileContact.touches(from, point, WIDTH, target.getBoundingBox())
                        && GustContact.exposed(AirSpin.this, point, target)) {
                    reverse(target);
                    return false;
                }
            }
            GustContact.cloud(point, 5, WIDTH / 2);
            return true;
        }
    }

    private void reverse(LivingEntity target) {
        Location before = target.getLocation();
        Vector facing = target.getEyeLocation().getDirection().multiply(-1);
        Location turn = before.clone().setDirection(facing);
        // Spigot requires teleport for a player's camera. Only turn in place and respect both events.
        if (!GustContact.push(this, target, target.getVelocity().multiply(-1), () ->
                target.teleport(turn, TeleportCause.PLUGIN) && target.getWorld() == before.getWorld()
                && before.distanceSquared(target.getLocation()) < 1e-6
                && facing.dot(target.getEyeLocation().getDirection()) > .99 && GustContact.movable(this, target))) return;
        for (int i = 0; i <= 24; i++) {
            double phase = i * Math.PI / 24;
            double radius = Math.sin(phase) * 1.15;
            Location at = before.clone().add(radius * Math.cos(phase * 5), i * .1, radius * Math.sin(phase * 5));
            if (GustContact.visible(this, before, at)) GustContact.cloud(at, 1, 0);
        }
    }

    @Override public void handleCollision(Collision collision) {
        Location hit = collision.getLocationFirst();
        if (!collision.isRemovingFirst() || hit == null || !isCollidable()) return;
        for (Gust gust : List.copyOf(gusts)) {
            if (gust.point.getWorld() != hit.getWorld() || gust.point.distanceSquared(hit) > 1e-6) continue;
            gusts.remove(gust);
            if (gusts.isEmpty()) remove();
            return;
        }
    }

    @Override public Object createNewComboInstance(Player player) { return new AirSpin(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "AirSpin"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 4000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return isStarted() && !isRemoved() && !gusts.isEmpty(); }
    @Override public double getCollisionRadius() { return WIDTH; }
    @Override public Location getLocation() { return isCollidable() ? gusts.getFirst().point : origin; }
    @Override public List<Location> getLocations() { return isCollidable() ? gusts.stream().map(g -> g.point).toList() : List.of(); }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.AIR_SHOT; }
}
