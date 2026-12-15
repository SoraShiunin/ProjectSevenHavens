package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;

public class Strike extends DarkAbility {

    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private LivingEntity target;
    private Location location, origin;
    private long acquired;
    private boolean committed, closing;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Strike(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this)) {
            return;
        }

        setFields();
        if (!Double.isFinite(radius) || !Double.isFinite(range) || !Double.isFinite(speed)
                || radius <= 0 || range <= 0 || speed <= 0) return;
        beginSelection();
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Strike.Cooldown");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Damage");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Speed", .9);
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Radius");
        this.location = GeneralMethods.getBendingEye(player);
    }

    private final java.util.List<org.bukkit.entity.BlockDisplay> tendril = new java.util.ArrayList<>();

    private boolean acquire(Location eye, double reach) {
        if (getRunningTicks() > 60) return false;
        Vector direction = eye.getDirection();
        double distance = Math.min(reach, .6 + getRunningTicks() * .55);
        location = eye.clone().add(direction.clone().multiply(distance));
        var world = eye.getWorld();
        if (!world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                || GeneralMethods.isRegionProtectedFromBuild(this, location)
                || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, eye, location)
                || !com.projectsevenhavens.airbending.AirMovementRoute.clear(this, eye, direction.clone().multiply(distance), .15)
                || isRemoved())
            return false;
        drawTendril(location);
        if (isRemoved()) return false;
        double search = Math.min(2, radius) + .5;
        Vector zone = location.toVector();
        target = world.getNearbyEntities(location, search, search, search).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(e -> DarkInputs.opponent(this, e) && player.hasLineOfSight(e))
                .filter(e -> e.getBoundingBox().getCenter().distanceSquared(zone) <= Math.pow(Math.max(radius, e.getWidth() / 2), 2)
                        && e.getBoundingBox().getCenter().distanceSquared(eye.toVector()) <= Math.pow(reach + 2, 2))
                .min(java.util.Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(zone))).orElse(null);
        if (target == null) return true;
        if (isRemoved() || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) return false;
        committed = true;
        acquired = getRunningTicks();
        origin = player.getLocation();
        return true;
    }

    @Override public boolean consumesSustainedStamina() { return false; }

    @Override public void progress() {
        if (!player.isOnline() || player.isDead() || !binding.valid(this) || bPlayer.getCurrentSlot() + 1 != binding.slot()
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            remove();
            return;
        }
        double reach = Math.min(24, range);
        Location eye = player.getEyeLocation();
        if (target == null && !acquire(eye, reach)) { remove(); return; }
        if (target == null || isRemoved()) return;
        double limit = (reach + 2) * (reach + 2);
        if (getRunningTicks() - acquired > 35 || !binding.valid(this) || origin.distanceSquared(player.getLocation()) > limit
                || !DarkInputs.opponent(this, target) || !player.hasLineOfSight(target)
                || target.getBoundingBox().getCenter().distanceSquared(eye.toVector()) > limit) { remove(); return; }
        Location center = player.getLocation().add(0, .9, 0);
        location = target.getBoundingBox().getCenter().toLocation(player.getWorld());
        Vector delta = location.toVector().subtract(center.toVector());
        if (delta.length() <= Math.max(1.1, target.getWidth() / 2 + .6)) {
            if (DamageHandler.damageEntityConfirmed(target, damage, this) && !isRemoved() && binding.valid(this)) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 1));
                if (closing || !binding.valid(this)) { remove(); return; }
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 7));
                if (closing || !binding.valid(this)) { remove(); return; }
                player.getWorld().playSound(location, Sound.ENTITY_PLAYER_BURP, .2F, .5F);
                location.getWorld().spawnParticle(Particle.REVERSE_PORTAL, location, 16, .3, .3, .3, 0);
            }
            remove();
            return;
        }
        if (!Double.isFinite(speed) || speed <= 0) { remove(); return; }
        Vector motion = delta.normalize().multiply(Math.min(1.5, speed));
        motion.setY(Math.clamp(motion.getY(), -.5, .5));
        Location next = center.clone().add(motion);
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, motion)
                || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center, next)
                || Shelter.blocksAttack(this, next)) {
            remove();
            return;
        }
        if (!GeneralMethods.trySetVelocity(this, player, motion, (affected, actual) -> {
            if (affected != player || closing || !binding.valid(this) || !player.isOnline() || player.isDead()
                    || bPlayer.getCurrentSlot() + 1 != binding.slot() || !DarkInputs.opponent(this, target)) return false;
            Location from = player.getLocation().add(0, .9, 0);
            Location destination = from.clone().add(actual);
            return com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual)
                    && !com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, destination)
                    && !Shelter.blocksAttack(this, destination) && !closing;
        })) { remove(); return; }
        if (!isRemoved()) drawTendril(location);
    }

    private void drawTendril(Location tip) {
        Location body = player.getLocation().add(0, 1, 0);
        Vector span = tip.toVector().subtract(body.toVector());
        double length = Math.min(span.length(), (getRunningTicks() + 1) * .45);
        if (length < .0001) return;
        span.normalize().multiply(length);
        int pieces = Math.clamp((int) Math.ceil(length / .6), 1, 24);
        Location previous = body;
        for (int i = 0; i < pieces; i++) {
            double fraction = (i + 1.0) / pieces;
            Location next = body.clone().add(span.clone().multiply(fraction)).subtract(0,
                    Math.sin(Math.PI * fraction) * Math.min(.8, length * .085), 0);
            Vector link = next.toVector().subtract(previous.toVector());
            Location anchor = previous.clone().setDirection(link);
            if (i == tendril.size()) {
                var display = anchor.getWorld().spawn(anchor, org.bukkit.entity.BlockDisplay.class);
                if (isRemoved()) { display.remove(); return; }
                display.setBlock(SpiritPalette.DARK.segment(i).createBlockData());
                display.setBrightness(SpiritPalette.DARK.brightness);
                display.setPersistent(false);
                tendril.add(display);
            }
            var display = tendril.get(i);
            display.teleport(anchor);
            if (isRemoved()) return;
            float width = i == pieces - 1 ? .12F : .22F;
            display.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-width / 2, -width / 2, 0),
                    new org.joml.Quaternionf(), new org.joml.Vector3f(width, width, (float) link.length() + .025F),
                    new org.joml.Quaternionf()));
            previous = next;
        }
        while (tendril.size() > pieces) tendril.remove(tendril.size() - 1).remove();
    }
    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        tendril.forEach(Entity::remove);
        tendril.clear();
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public boolean isCollidable() {
        return committed && !closing && isStarted() && !isRemoved() && binding.valid(this);
    }

    @Override
    public Location getLocation() {
        // The acquisition zone never launches. Only the rushing caster can collide.
        return isCollidable() ? player.getLocation().add(0, .9, 0) : null;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "Strike";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}
