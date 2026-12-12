package com.projectsevenhavens.spirit.ability.lightspirit.passive;

import java.util.Comparator;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.GameMode;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Afterglow extends LightAbility implements PassiveAbility {
	
	private static final String path = "Abilities.Spirits.LightSpirit.Passive.Afterglow.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double damage;
	private double healAmount;
	private long duration;
	
	public Location location;
	
    private final org.bukkit.World castWorld;
    private BukkitTask pulse;
    private int age;
    private int lifetime;

    public Afterglow(Player player, Location location) {
        super(player);
        castWorld = location.getWorld();
        if (bPlayer == null || !bPlayer.hasElement(SpiritElement.LIGHT)
                || hasAbility(player, Afterglow.class) || getAbilities(Afterglow.class).size() >= 64
                || GeneralMethods.isRegionProtectedFromBuild(this, location)) return;
        this.location = location.clone();
        cooldown = config.getLong(path + "Cooldown");
        duration = Math.clamp(config.getLong(path + "Duration"), 0L, 20000L);
        lifetime = Math.max(1, Math.ceilDiv((int) duration, 50));
        double configuredDamage = config.getDouble(path + "Damage");
        damage = Double.isFinite(configuredDamage) ? Math.clamp(configuredDamage, 0, 100) : 0;
        double configuredHeal = config.getDouble(path + "HealAmount");
        healAmount = Double.isFinite(configuredHeal) ? Math.clamp(configuredHeal / 13.0, 0.0, 100.0) : 0;
        start(false);
        if (isStarted() && !isRemoved()) {
            if (getAbilities(Afterglow.class).size() > 64 || !hasLiveOrigin()) { remove(); return; }
            bPlayer.addCooldown(this);
            if (!hasLiveOrigin()) { remove(); return; }
            pulse = player.getServer().getScheduler().runTaskTimer(SpiritModule.plugin, this::progress, 1, 1);
        }
    }
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Passive.Afterglow.Enabled");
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
	public String getName() {
		return "Afterglow";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
    public void progress() {
        if (age++ >= lifetime || !hasLiveOrigin()) {
            remove();
            return;
        }
        boolean recipientNearby = false;
        final var pulseCenter = location.toVector();
        final var candidates = castWorld.getNearbyEntities(location, 1, 1, 1).stream()
                .filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .filter(this::isNearbyRecipient)
                .sorted(Comparator.comparingDouble(target -> target.getBoundingBox().getCenter().distanceSquared(pulseCenter)))
                .limit(64)
                .toList();
        for (final LivingEntity living : candidates) {
            if (isRemoved()) return;
            if (!canReachRecipient(living)) continue;
            BendingPlayer spirit = living instanceof Player recipient ? BendingPlayer.getBendingPlayer(recipient) : null;
            boolean restores = spirit != null && spirit.hasElement(SpiritElement.LIGHT);
            boolean harms = living instanceof Monster || spirit != null && spirit.hasElement(SpiritElement.DARK);
            if (restores) {
                recipientNearby = true;
                if (!heal(living)) {
                    if (!hasLiveOrigin()) {
                        remove();
                        return;
                    }
                    continue;
                }
                Methods.spawnParticle(Particle.HEART, living.getLocation().add(0, 2, 0), 1);
            } else if (harms && Methods.canHarm(this, living)) {
                recipientNearby = true;
                double before = living.getHealth() + living.getAbsorptionAmount();
                if (damage <= 0) continue;
                DamageHandler.damageEntity(living, damage, this);
                if (!hasLiveOrigin()) {
                    remove();
                    return;
                }
                if (!living.isDead() && living.getHealth() + living.getAbsorptionAmount() >= before) continue;
            } else continue;
            remove();
            return;
        }
        if (recipientNearby && age % 4 == 0) {
            Location particles = location.clone().add(0, .4, 0);
            Methods.spawnParticle(Particle.ENCHANT, particles, 2, .6F, .4F, .6F, 0);
            Methods.displaySpellInstantParticle(particles, 1, .2F, .2F, .2F, 0);
        }
    }

    private boolean hasLiveOrigin() {
        return !isRemoved() && location != null && location.getWorld() == castWorld
                && player.isOnline() && player.getWorld() == castWorld && bPlayer == BendingPlayer.getBendingPlayer(player)
                && isEnabled() && bPlayer.canBendPassive(this)
                && castWorld.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, location);
    }

    private boolean isNearbyRecipient(final LivingEntity living) {
        if (living == player || !living.isValid() || living.isDead() || living.getWorld() != castWorld
                || location == null || location.getWorld() != castWorld) return false;
        if (living instanceof Player recipient && (!recipient.isOnline() || recipient.getGameMode() == GameMode.SPECTATOR
                || recipient.getGameMode() == GameMode.CREATIVE)) return false;
        return living.getLocation().distanceSquared(location) <= 1;
    }

    private boolean canReachRecipient(final LivingEntity target) {
        return isNearbyRecipient(target) && !GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
                && hasClearContact(target);
    }

    private boolean hasClearContact(LivingEntity target) {
        var path = target.getLocation().add(0, Math.min(1, target.getHeight() / 2), 0).subtract(location).toVector();
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, location, path, .08);
    }

    private boolean heal(LivingEntity target) {
        var maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return false;
        double amount = Math.min(healAmount, maxHealth.getValue() - target.getHealth());
        if (amount <= 0) return false;
        var event = new EntityRegainHealthEvent(target, amount, EntityRegainHealthEvent.RegainReason.MAGIC);
        player.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled() || !Double.isFinite(event.getAmount()) || event.getAmount() <= 0
                || event.getAmount() > 100 || !hasLiveOrigin() || !canReachRecipient(target)) return false;
        final BendingPlayer light = target instanceof Player recipient ? BendingPlayer.getBendingPlayer(recipient) : null;
        if (light == null || !light.hasElement(SpiritElement.LIGHT)) return false;
        double current = target.getHealth();
        double result = Math.min(maxHealth.getValue(), current + event.getAmount());
        if (result <= current) return false;
        target.setHealth(result);
        return true;
    }

    @Override
    public void remove() {
        if (pulse != null) {
            pulse.cancel();
            pulse = null;
        }
        super.remove();
    }
	@Override
	public boolean isInstantiable() {
		return false;
	}

	@Override
	public boolean isProgressable() {
		return false;
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.PASSIVE;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}
}
