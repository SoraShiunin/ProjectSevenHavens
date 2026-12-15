package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

public class LightBlast extends LightAbility {

    //TODO: Add sounds.

    private Particle.DustOptions white = new Particle.DustOptions(Color.fromRGB(255, 255, 255), 1);
    private Particle.DustOptions pink = new Particle.DustOptions(Color.fromRGB(255, 160, 160), 1);
    private LivingEntity target;
    private LightBlastType type;
    private Location location, origin;
    // The core particles spread by .2 on each axis, with lighter motes beyond.
    private static final double CORE_RADIUS = .4;
    private Vector direction;
    private boolean burst = true, canHeal, controllable;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.SPEED)
    private double initialBlastSpeed;
    @Attribute(Attribute.RADIUS)
    private double blastRadius;
    @Attribute(Attribute.SPEED)
    private double finalBlastSpeed;
    @Attribute(Attribute.RANGE)
    private double range;
    private int potionDuration, potionPower;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private long selectionDuration;

    public enum LightBlastType {
        SHIFT, CLICK
    }

    public LightBlast(Player player, LightBlastType type) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this) || type == null) return;
        this.type = type;
        LightBlast active = getAbility(player, LightBlast.class);
        if (active != null && type == LightBlastType.SHIFT) {
            if (active.type != type || active.target == null || active.canHeal || !active.selected()
                    || !active.target.equals(GeneralMethods.getTargetedEntity(player, active.range))) return;
            active.location = player.getLocation().add(0, 1, 0);
            active.canHeal = true;
            return;
        }
        setFields();
        if (!validFlight() || !AirMovementRoute.permitted(this, location, new Vector())) return;
        start();
        if (isStarted() && !isRemoved() && type == LightBlastType.CLICK && cooldown > 0) bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightBlast.Cooldown");
        this.controllable = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightBlast.Controllable");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.Damage");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.Range");
        this.selectionDuration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightBlast.SelectionDuration");
        this.potionDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightBlast.PotionDuration");
        this.potionPower = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightBlast.PotionPower");
        this.initialBlastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.FirstBlastSpeed");
        this.blastRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.BlastRadius");
        this.finalBlastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightBlast.SecondBlastSpeed");

        this.direction = player.getLocation().getDirection();
        this.origin = player.getLocation().add(0, 1, 0);
        this.location = origin.clone();

    }

    private boolean validFlight() {
        return Double.isFinite(range) && range > 0 && Double.isFinite(blastRadius) && blastRadius >= 0
                && Double.isFinite(initialBlastSpeed) && initialBlastSpeed > 0
                && (type == LightBlastType.CLICK || Double.isFinite(finalBlastSpeed) && finalBlastSpeed > 0);
    }

    private boolean validTarget(LivingEntity victim) {
        if (victim == player || victim instanceof ArmorStand || !victim.isValid() || victim.isDead()
                || victim.getWorld() != origin.getWorld() || player.getWorld() != origin.getWorld()
                || GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())) return false;
        if (victim instanceof Player other && (!other.isOnline() || !player.canSee(other)
                || other.getGameMode() == GameMode.SPECTATOR
                || type == LightBlastType.CLICK && other.getGameMode() == GameMode.CREATIVE)) return false;
        return type == LightBlastType.SHIFT || !victim.isInvulnerable() && !victim.hasMetadata("BendingImmunity")
                && Methods.canTargetOpponent(player, victim, this);
    }

    private boolean selected() {
        return validTarget(target) && player.getLocation().distanceSquared(target.getLocation()) <= range * range
                && origin.distanceSquared(target.getLocation()) <= range * range
                && (canHeal || getRunningTicks() * 50L <= selectionDuration);
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || origin.getWorld() != player.getWorld() || !validFlight()
                || !bPlayer.canBendIgnoreCooldowns(this)) {
            remove();
            return;
        }
        if (target != null) {
            if (!selected() || canHeal && !player.isSneaking()) { remove(); return; }
            showSelectedTarget();
            if (!canHeal) return;
            Vector offset = target.getBoundingBox().getCenter().subtract(location.toVector());
            if (offset.lengthSquared() <= .000001) {
                healEntity();
                return;
            }
            double distance = Math.min(finalBlastSpeed, offset.length());
            advance(offset.normalize(), distance);
            return;
        }
        if (controllable) direction = player.getLocation().getDirection();
        advance(direction, initialBlastSpeed);
    }

    private void advance(Vector aim, double speed) {
        double distance = Math.min(64, speed);
        int steps = Math.max(1, (int) Math.ceil(distance / .2));
        Vector motion = aim.clone().multiply(distance / steps);
        for (int step = 0; step < steps; step++) {
            Location next = location.clone().add(motion);
            if (origin.distanceSquared(next) > range * range || !AirMovementRoute.clear(this, location, motion, .04)
                    || next.getBlock().isLiquid() || AirShield.blocksAttack(this, location, next)) { remove(); return; }
            Location previous = location;
            location = next;
            if (canHeal) {
                if (contact(previous, target)) { healEntity(); return; }
            } else if (contactNearby(previous)) return;
        }
        if (canHeal) player.getWorld().spawnParticle(Particle.DUST, location, 2, .1, .1, .1, 0, pink);
        else genericBlast(location, type == LightBlastType.SHIFT);
    }

    private boolean contact(Location previous, LivingEntity victim) {
        if (!validTarget(victim) || !ProjectileContact.touches(previous, location,
                ProjectileContact.radius(blastRadius, CORE_RADIUS), victim.getBoundingBox())) return false;
        Vector delta = victim.getBoundingBox().getCenter().subtract(location.toVector());
        return AirMovementRoute.clear(this, location, delta, .04);
    }

    private boolean contactNearby(Location previous) {
        boolean hit = false;
        double radius = ProjectileContact.radius(blastRadius, CORE_RADIUS);
        for (Entity entity : ProjectileContact.between(this, previous, location, radius)) {
            if (!(entity instanceof LivingEntity living) || !contact(previous, living)) continue;
            if (type == LightBlastType.SHIFT) {
                target = living;
                return true;
            }
            hit = true;
            player.getWorld().spawnParticle(Particle.FIREWORK, living.getLocation().add(0, 1, 0), 10, 0, 0, 0, .2);
            DamageHandler.damageEntity(living, damage, this);
            if (isRemoved()) return true;
        }
        if (hit) remove();
        return hit;
    }

    private void healEntity() {
        if (selected() && contact(location, target)) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                    20 * Math.clamp(potionDuration, 1, 3600), Math.clamp(potionPower, 0, 254), false, true, false));
            if (cooldown > 0) bPlayer.addCooldown(this);
        }
        if (!isRemoved()) remove();
    }

    private void genericBlast(Location location, boolean healing) {
        player.getWorld().spawnParticle(Particle.END_ROD, location, 2, 0.1, 0.1, 0.1, 0);
        player.getWorld().spawnParticle(Particle.DUST, location, 2, 0.2, 0.2, 0.2, 0, white);

        if (healing)
            player.getWorld().spawnParticle(Particle.DUST, location, 2, 0.2, 0.2, 0.2, 0, pink);

        if (burst) {
            player.getWorld().spawnParticle(Particle.FIREWORK, location, 10, 0, 0, 0, 0.1);
            burst = false;
        }
    }

    private void showSelectedTarget() {
        if (target != null)
            player.getWorld().spawnParticle(
                    Particle.DUST, target.getLocation().add(0, 1, 0),
                    2, 0.5, 1, 0.5, 0, white);
    }

    @Override
    public boolean isSneakAbility() {
        return true;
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
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public double getCollisionRadius() {
        return blastRadius;
    }

    @Override
    public String getName() {
        return "LightBlast";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isCollidable() {
        return type == LightBlastType.CLICK && isStarted() && !isRemoved() && location != null
                && target == null && !canHeal && player.isOnline() && !player.isDead()
                && location.getWorld() == player.getWorld() && validFlight();
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? location.clone() : null;
    }

    @Override
    public java.util.List<Location> getLocations() {
        Location shot = getLocation();
        return shot == null ? java.util.List.of() : java.util.List.of(shot);
    }
}
