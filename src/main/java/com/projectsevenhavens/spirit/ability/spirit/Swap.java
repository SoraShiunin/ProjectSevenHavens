package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.GeneralMethods;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;

/** A single paid cast owns up to three independently traveling portals. */
public class Swap extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Swap.";
    private static final Particle.DustOptions OUTER = new Particle.DustOptions(Color.fromRGB(0xb7a0ec), .65f);
    private static final Particle.DustOptions INNER = new Particle.DustOptions(Color.fromRGB(0x80cde5), .65f);
    private final List<Portal> shots = new ArrayList<>(3);
    private final World world;
    private final int limit;
    private int launched;
    private long next;
    private boolean cooling;
    private boolean closing;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public static void punch(Player player) {
        Swap volley = aiming(player);
        if (volley == null) new Swap(player);
        else if (player.isSneaking()) volley.fire();
    }

    private static Swap aiming(Player player) {
        for (Swap cast : getAbilities(player, Swap.class)) if (!cast.cooling && !cast.isRemoved()) return cast;
        return null;
    }

    public Swap(Player player) {
        super(player);
        world = player.getWorld();
        limit = player.isSneaking() ? 3 : 1;
        if (bPlayer == null || aiming(player) != null || !bPlayer.canBend(this)) return;
        var config = SpiritModule.getConfig();
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 3000), 0, 600_000_000L);
        range = config.getDouble(PATH + "Range", 32);
        radius = config.getDouble(PATH + "Radius", 2);
        speed = config.getDouble(PATH + "Speed", 1);
        if (!beginSelection(false)) return;
        if (!selectedAtOrigin(world) || !canLaunch() || !Stamina.spend(this, false)) {
            remove();
            return;
        }
        launch();
    }

    private boolean canLaunch() {
        return Double.isFinite(range) && range > 0 && Double.isFinite(radius) && Double.isFinite(speed) && speed > 0
                && player.isOnline() && !player.isDead() && player.getWorld() == world
                && bPlayer.canBend(this) && SpiritRelocation.allowed(this, player.getEyeLocation()) && !isRemoved();
    }

    private boolean stillBound() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        return getName().equalsIgnoreCase((saved == null ? bPlayer.getAbilities() : saved).get(inputSlot()));
    }

    private void fire() {
        long age = getRunningTicks();
        if (!cooling && launched > 0 && launched < limit && age >= next && age <= 100 && stillBound() && canLaunch()) launch();
    }

    private void launch() {
        shots.add(new Portal(GeneralMethods.getBendingEye(player)));
        next = getRunningTicks() + 6;
        launched++;
        world.playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1, .5F);
        if (launched >= limit) cool();
    }

    private void cool() {
        if (cooling || launched == 0) return;
        cooling = true;
        bPlayer.addCooldown(this);
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        Swap volley = aiming(player);
        if (volley != null && volley.inputSlot() == slot && !"Swap".equalsIgnoreCase(replacement)) volley.cool();
    }

    @Override public void progress() {
        if (player.getWorld() != world || !player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        for (var shot : List.copyOf(shots)) {
            if (isRemoved()) return;
            if (!shot.advance()) shots.remove(shot);
        }
        if (getRunningTicks() > 100 || !stillBound()) cool();
        if (cooling && shots.isEmpty()) remove();
    }

    private final class Portal {
        final Location origin;
        final Vector direction, side, up;
        Location point;
        double traveled;

        Portal(Location origin) {
            this.origin = origin;
            this.point = origin.clone();
            direction = origin.getDirection().normalize();
            var across = direction.clone().crossProduct(new Vector(0, 1, 0));
            side = across.lengthSquared() < .01 ? new Vector(1, 0, 0) : across.normalize();
            up = side.clone().crossProduct(direction).normalize();
        }

        boolean advance() {
            double step = Math.min(Math.clamp(speed, .05, 2), Math.min(range, 32) - traveled);
            if (!Double.isFinite(step) || step <= 1e-8) return false;
            Vector motion = direction.clone().multiply(step);
            Location destination = point.clone().add(motion);
            if (!SpiritRelocation.allowed(Swap.this, destination) || !AirMovementRoute.clear(Swap.this, point, motion, .2)
                    || AirShield.blocksAttack(Swap.this, point, destination)
                    || FireShield.isWithinShield(destination, player) || Shelter.blocksAttack(Swap.this, destination)) return false;
            var target = contact(destination, step);
            if (target != null) {
                Location impact = target.getBoundingBox().getCenter().toLocation(world);
                switch (SpiritRelocation.swap(Swap.this, target)) {
                    case SWAPPED -> {
                        if (SpiritRelocation.allowed(Swap.this, origin)) world.spawnParticle(Particle.ENCHANTED_HIT, origin, 5, .08, .08, .08, 0);
                        world.spawnParticle(Particle.ENCHANTED_HIT, impact, 5, .08, .08, .08, 0);
                        world.playSound(impact, Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, 2F);
                    }
                    case INTERRUPTED -> player.sendMessage("The swap was interrupted and one participant could not return.");
                    case DENIED -> { }
                }
                return false;
            }
            traveled += step;
            point = destination;
            ring(0, .5, OUTER);
            ring(.2, .35, INNER);
            return true;
        }

        private LivingEntity contact(Location destination, double step) {
            double reach = Math.clamp(radius, .05, 4);
            var bounds = BoundingBox.of(point, destination).expand(Math.max(2, reach));
            LivingEntity nearest = null;
            double distance = Double.POSITIVE_INFINITY;
            for (var entity : world.getNearbyEntities(bounds)) {
                if (!(entity instanceof LivingEntity candidate) || candidate == player) continue;
                var body = candidate.getBoundingBox();
                var offset = body.getCenter().subtract(point.toVector());
                double along = Math.clamp(offset.dot(direction), 0, step);
                var projected = direction.clone().multiply(along);
                double width = Math.max(reach, body.getWidthX() / 2);
                if (offset.distanceSquared(projected) > width * width || offset.lengthSquared() >= distance
                        || !SpiritRelocation.opponent(Swap.this, candidate)
                        || !AirMovementRoute.clear(Swap.this, point.clone().add(projected), offset.clone().subtract(projected), .05)) continue;
                distance = offset.lengthSquared();
                nearest = candidate;
            }
            return nearest;
        }

        private void ring(double phase, double size, Particle.DustOptions color) {
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6 + getRunningTicks() * .12 + phase;
                var offset = side.clone().multiply(Math.cos(angle) * size).add(up.clone().multiply(Math.sin(angle) * size));
                var at = point.clone().add(offset);
                if (SpiritRelocation.allowed(Swap.this, at) && AirMovementRoute.clear(Swap.this, point, offset, .02))
                    world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, color);
            }
        }
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || closing || isRemoved()) return;
        Location contact = collision.getLocationFirst();
        if (contact == null) {
            super.handleCollision(collision);
            return;
        }
        // The collision manager reports one portal's exact position, even for a three-shot cast.
        if (contact.getWorld() != world) return;
        for (int i = 0; i < shots.size(); i++) {
            if (shots.get(i).point.distanceSquared(contact) != 0) continue;
            shots.remove(i);
            if (cooling && shots.isEmpty()) remove();
            return;
        }
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        cool();
        shots.clear();
        super.remove();
    }

    @Override public Location getLocation() { return shots == null || shots.isEmpty() ? null : shots.getFirst().point.clone(); }
    @Override public List<Location> getLocations() { return shots == null ? List.of() : shots.stream().map(shot -> shot.point.clone()).toList(); }
    @Override public double getCollisionRadius() { return Math.clamp(radius, .05, 4); }
    @Override public String getName() { return "Swap"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
}
