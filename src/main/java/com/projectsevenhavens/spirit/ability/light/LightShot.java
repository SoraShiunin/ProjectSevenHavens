package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class LightShot extends LightAbility {
    private Location location, origin;
    private Vector direction;
    @Attribute(Attribute.DURATION)
    private int potionduration;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private double selfDamage;
	private double aoeRadius;

	
    public LightShot(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this) || getAbilities(LightShot.class).size() >= 256) {
            return;
        }

        setFields();

        if (!player.isSneaking() || !canPay(player.getHealth(), selfDamage) || !allowed(origin)) return;
        if (!beginSelection(false)) return;
        if (!selectedAtOrigin(origin.getWorld()) || !bPlayer.canBend(this) || !canPay(player.getHealth(), selfDamage)
                || !player.isSneaking() || !allowed(origin) || isRemoved()
                || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
        radius = Double.isFinite(radius) ? Math.clamp(radius, 0, 2) : 1;
        player.setHealth(player.getHealth() - selfDamage);
        bPlayer.addCooldown(this);
        if (!isRemoved() && allowed(location)) player.getWorld().playSound(location, Sound.ENTITY_EVOKER_CAST_SPELL, .5f, 2);
    }
    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightShot.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.Radius");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.SelfDamage");
        this.aoeRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.AoeRadius");
        this.potionduration = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightShot.PotionDuration"), 1, 12000);
        this.origin = GeneralMethods.getBendingEye(player);
        this.location = origin.clone();
        this.direction = origin.getDirection().normalize();

    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !location.getWorld().equals(player.getWorld())
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        double remaining = (Double.isFinite(range) ? Math.clamp(range, .1, 64) : 28) - origin.distance(location);
        double step = Math.min(.8, remaining);
        if (step <= 0) { burst(); return; }
        Location from = location.clone();
        var world = location.getWorld();
        int samples = Math.max(1, (int) Math.ceil(step / .2));
        Vector motion = direction.clone().multiply(step / samples);
        for (int i = 0; i < samples; i++) {
            Location next = location.clone().add(motion);
            if (!allowed(next) || !widthLoaded(next) || AirShield.blocksAttack(this, location, next)
                    || Shelter.blocksAttack(this, next)) {
                if (!isRemoved()) remove();
                return;
            }
            if (!AirMovementRoute.clear(this, location, motion, Math.max(.001, radius))) {
                // Keep the burst on the exposed side of a wall.
                burst();
                return;
            }
            var hit = world.rayTraceEntities(location, direction, motion.length(), radius,
                    e -> e instanceof LivingEntity living && !living.equals(player) && LightRecipients.eligible(player, living));
            location = hit == null ? next : hit.getHitPosition().toLocation(world);
            if (hit != null) {
                trail(from);
                burst();
                return;
            }
        }
        trail(from);
        if (remaining <= .8) burst();
    }

    private boolean allowed(Location at) {
        return !isRemoved() && at.getWorld() == player.getWorld()
                && AirMovementRoute.permitted(this, at, new Vector());
    }

    private boolean widthLoaded(Location at) {
        for (int x = (int) Math.floor(at.getX() - radius) >> 4; x <= (int) Math.floor(at.getX() + radius) >> 4; x++) {
            for (int z = (int) Math.floor(at.getZ() - radius) >> 4; z <= (int) Math.floor(at.getZ() + radius) >> 4; z++) {
                if (!at.getWorld().isChunkLoaded(x, z)) return false;
            }
        }
        return true;
    }

    private void trail(Location from) {
        var world = location.getWorld();
        Vector step = location.toVector().subtract(from.toVector());
        int samples = Math.clamp((int) Math.ceil(step.length() / .18), 1, 8);
        step.multiply(1.0 / samples);
        var white = new DustOptions(Color.WHITE, 1);
        for (int i = 0; i < samples; i++) {
            from.add(step);
            if (allowed(from)) world.spawnParticle(Particle.DUST, from, 1, 0, 0, 0, 0, white);
        }
        if (allowed(location)) world.spawnParticle(Particle.ELECTRIC_SPARK, location, 2, .12, .12, .12, 0);
    }

    static boolean canPay(double health, double cost) {
        return Double.isFinite(cost) && cost >= 0 && health - cost >= 2;
    }

    private void bless(LivingEntity recipient, double reach) {
        if (!LightRecipients.eligible(player, recipient) || recipient.getWorld() != location.getWorld() || !allowed(recipient.getLocation())) return;
        var world = location.getWorld();
        boolean caster = recipient.equals(player);
        Location feet = recipient.getLocation();
        Location end = caster ? player.getEyeLocation() : recipient.getBoundingBox().getCenter().toLocation(world);
        if ((caster ? feet : end).distanceSquared(location) > reach * reach
                || !AirMovementRoute.clear(this, location, end.toVector().subtract(location.toVector()), .05)) return;
        for (var effect : new PotionEffectType[]{PotionEffectType.REGENERATION, PotionEffectType.HEALTH_BOOST, PotionEffectType.RESISTANCE}) {
            if (!LightRecipients.eligible(player, recipient) || recipient.getWorld() != world || !allowed(recipient.getLocation())
                    || recipient.getLocation().distanceSquared(feet) > .01) return;
            recipient.addPotionEffect(new PotionEffect(effect, potionduration, 0));
        }
    }

    private void burst() {
        if (allowed(location)) {
            double reach = Double.isFinite(aoeRadius) ? Math.clamp(aoeRadius, 0, 16) : 6;
            var world = location.getWorld();
            bless(player, reach);
            for (Entity entity : world.getNearbyEntities(location, reach, reach, reach)) {
                if (entity instanceof LivingEntity living && !living.equals(player)) bless(living, reach);
            }
            for (int i = 0; i < 40; i++) {
                double y = 1 - 2 * (i + .5) / 40, horizontal = Math.sqrt(1 - y * y), angle = i * 2.3999632297;
                Location point = location.clone().add(reach * horizontal * Math.cos(angle), reach * y, reach * horizontal * Math.sin(angle));
                if (!allowed(point)) continue;
                world.spawnParticle(Particle.END_ROD, point, 1, .05, .05, .05, 0);
            }
        }
        if (!isRemoved()) remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "LightShot";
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
