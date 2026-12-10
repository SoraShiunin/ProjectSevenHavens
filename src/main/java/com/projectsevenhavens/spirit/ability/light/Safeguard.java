package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;


import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Safeguard extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Safeguard.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private long duration;
	
	private int rotation;
	private double y;
	private long time;
    private final java.util.Map<PotionEffectType, Integer> appliedAt = new java.util.HashMap<>();
	
	private PotionEffectType[] negativeEffects = new PotionEffectType[] {
			PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA, PotionEffectType.POISON,
			PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
			PotionEffectType.UNLUCK, PotionEffectType.WITHER };

	public Safeguard(Player player) {
		super(player);
		
		if (!bPlayer.canBend(this)) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		
		y = 2.5;
		
		time = System.currentTimeMillis();
		
        start();
        if (isStarted()) {
            bPlayer.addCooldown(this);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1F, 1F);
        }
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return player.getLocation();
	}

	@Override
	public String getName() {
		return "Safeguard";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || System.currentTimeMillis() - time >= Math.min(60000L, duration)
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            bPlayer.addCooldown(this);
            remove();
            return;
        }
        maintain(PotionEffectType.FIRE_RESISTANCE, 0);
        maintain(PotionEffectType.RESISTANCE, 0);
        maintain(PotionEffectType.WATER_BREATHING, 1);
        maintain(PotionEffectType.INVISIBILITY, 0);
        maintain(PotionEffectType.GLOWING, 0);
        {
            animate(player);
			
			Methods.spawnParticle(Particle.ENCHANT, player.getLocation().add(0, 1, 0), 3, 0F, 0F, 0F, 0.1F);
			for (PotionEffectType nEffects : negativeEffects) {
				if (player.hasPotionEffect(nEffects)) {
					player.removePotionEffect(nEffects);
				}
			}
		}
	}
	
	private void animate(Player player) {
		rotation++;
		
		y -= 0.15;
		
		if (y <= 0) {
			return;
		}
		
		for (int i = -180; i < 180; i += 20) {
			Location playerLoc = player.getLocation();
			
	        double angle = i * 3.141592653589793D / 180.0D;
	        double x = 0.9 * Math.cos(angle + rotation);
	        double z = 0.9 * Math.sin(angle + rotation);
	        
	        Location loc = playerLoc.clone();
	        
	        loc.add(x, y, z);
	        if (!com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, loc)) {
                Methods.spawnParticle(Particle.ENCHANTED_HIT, loc, 1);
            }
    	}
	}
	
	@Override
	public void remove() {
		for (var entry : appliedAt.entrySet()) {
            PotionEffect current = player.getPotionEffect(entry.getKey());
            if (matchesApplied(current, entry.getValue())) player.removePotionEffect(entry.getKey());
        }
        appliedAt.clear();
        super.remove();
    }

    private boolean matchesApplied(PotionEffect effect, int tick) {
        if (effect == null) return false;
        int expected = 40 - (player.getTicksLived() - tick);
        return effect.getAmplifier() == (effect.getType() == PotionEffectType.WATER_BREATHING ? 1 : 0)
                && expected >= 0 && Math.abs(effect.getDuration() - expected) <= 1;
    }

    private void maintain(PotionEffectType type, int amplifier) {
        PotionEffect current = player.getPotionEffect(type);
        Integer tick = appliedAt.get(type);
        if (current != null && (tick == null || !matchesApplied(current, tick))) {
            appliedAt.remove(type);
            return;
        }
        if (current == null || current.getDuration() < 20) {
            if (player.addPotionEffect(new PotionEffect(type, 40, amplifier))) appliedAt.put(type, player.getTicksLived());
        }
    }
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
    }
    
	@Override
	public String getAbilityType() {
		return SpiritAbility.DEFENSE;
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
