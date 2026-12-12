package com.projectsevenhavens.spirit.ability.darkspirit.passive;

import java.util.ArrayList;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class SinisterAura extends DarkAbility implements PassiveAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Passive.SinisterAura.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Location> locations = new ArrayList<Location>();
	
	private long cooldown;
	private int power;
	private int duration;
	private double range;
	private Location origin;
	
	private double size;
	private int rotation;

	public SinisterAura(Player player) {
		super(player);
		
		if (bPlayer == null || !bPlayer.hasElement(SpiritElement.DARK)) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		power = Math.clamp(config.getInt(path + "EffectAmplifier"), 0, 15);
		origin = player.getLocation();
		range = Math.clamp(config.getDouble(path + "Range"), .1, 12);
		
		duration = (int) Math.clamp(config.getDouble(path + "EffectDuration") * 20, 1, 1200);
		
		if (isEnabled() && Double.isFinite(range)) {
			start(false);
		}
	}
    
	@Override
	public boolean isEnabled() {
		return SpiritModule.getConfig().getBoolean(path + "Enabled");
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public String getName() {
		return "SinisterAura";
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

	@Override
	public void progress() {
        Location center = player.getLocation();
        if (center.getWorld() != origin.getWorld() || center.distanceSquared(origin) > 1024
                || !player.isOnline() || player.isDead()
                || !bPlayer.canBendPassive(this) || !bPlayer.canUsePassive(this)) {
            remove();
            return;
        }
        double speed = config.getDouble(path + "ExpansionSpeed", .5);
        size = Math.min(range, size + (Double.isFinite(speed) ? Math.clamp(speed, .05, 2) : .5));
        rotation++;
        for (int angle = -180; angle < 180; angle += 40) {
            double theta = Math.toRadians(angle) + rotation;
            Location point = center.clone().add(size * Math.cos(theta), 0, size * Math.sin(theta));
            if (!com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, point)) continue;
            if (locations.size() < 2304) locations.add(point);
            Methods.spawnParticle(Particle.SMOKE, point, 1, .16F, .16F, .16F, 0);
            Methods.spawnParticle(Particle.WITCH, point, 1, .16F, .16F, .16F, 0);
        }

        if (locations.isEmpty()) {
            remove();
            return;
        }

        double extent = Math.min(48, center.distance(origin) + range + 3);
        int checked = 0;
        for (Entity entity : origin.getWorld().getNearbyEntities(origin, extent, extent, extent)) {
            if (isRemoved()) return;
            if (!(entity instanceof LivingEntity target) || !DarkInputs.opponent(this, target)) continue;
            if (++checked > 128) break;
            Location contact = null;
            double closest = 4;
            Location targetCenter = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            if (GeneralMethods.isRegionProtectedFromBuild(this, targetCenter)) continue;
            for (Location point : locations) {
                double distance = point.distanceSquared(targetCenter);
                if (distance <= closest) {
                    closest = distance;
                    contact = point;
                }
            }
            if (contact == null) continue;
            Location rayOrigin = contact.clone().add(0, .2, 0);
            var ray = targetCenter.toVector().subtract(rayOrigin.toVector());
            if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(this, rayOrigin, ray, .05)) continue;
            for (PotionEffectType effect : new PotionEffectType[]{PotionEffectType.SLOWNESS,
                    PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
                    PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA}) {
                if (player.getWorld() != origin.getWorld() || !DarkInputs.opponent(this, target)) break;
                target.addPotionEffect(new PotionEffect(effect, duration, power));
            }
        }
        if (size >= range) {
            remove();
        }
    }
	@Override
	public boolean isInstantiable() {
		return false;
	}

	@Override
	public boolean isProgressable() {
		return true;
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.PASSIVE;
	}
}
