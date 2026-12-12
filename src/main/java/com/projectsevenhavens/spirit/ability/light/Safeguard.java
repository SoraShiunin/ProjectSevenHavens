package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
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
	
	private org.bukkit.World castWorld;
	private static final java.util.List<PotionEffectType> GRANTS = java.util.List.of(PotionEffectType.FIRE_RESISTANCE,
            PotionEffectType.RESISTANCE, PotionEffectType.WATER_BREATHING, PotionEffectType.INVISIBILITY, PotionEffectType.GLOWING);
	private boolean closing;
	
	private PotionEffectType[] negativeEffects = new PotionEffectType[] {
			PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA, PotionEffectType.POISON,
			PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
			PotionEffectType.UNLUCK, PotionEffectType.WITHER };

    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    public Safeguard(Player player) {
		super(player);
		
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Safeguard.class) || getAbilities(Safeguard.class).size() >= 256) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		
		castWorld = player.getWorld();
        var id = player.getUniqueId();
        if (getAbilities(Safeguard.class).size() + opening.size() >= 256 || !opening.add(id)) return;
        try {
            start();
        } finally {
            opening.remove(id);
        }
        if (isStarted() && !isRemoved()) {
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
		if (!player.isOnline() || player.isDead() || castWorld != player.getWorld()
                || getRunningTicks() * 50L > Math.min(60000L, duration) || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            remove();
            return;
        }
        for (var type : GRANTS) {
            if (closing) return;
            SpiritBuffs.maintain(player, this, type, type == PotionEffectType.WATER_BREATHING ? 1 : 0);
        }
        if (!closing) {
            animate(player);
			
			Methods.spawnParticle(Particle.ENCHANT, player.getLocation().add(0, 1, 0), 3, 0F, 0F, 0F, 0.1F);
			for (PotionEffectType nEffects : negativeEffects) {
				if (!closing && player.hasPotionEffect(nEffects)) {
					player.removePotionEffect(nEffects);
				}
			}
		}
	}
	
	private void animate(Player player) {
		long rotation = getRunningTicks();
		double y = 2.5 - rotation * .15;
		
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
		if (closing) return;
		closing = true;
		try {
			if (isStarted()) {
				for (var type : GRANTS) SpiritBuffs.release(player, this, type);
				bPlayer.addCooldown(this);
			}
		} finally {
			super.remove();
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
