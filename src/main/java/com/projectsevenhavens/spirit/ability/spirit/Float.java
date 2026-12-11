package com.projectsevenhavens.spirit.ability.spirit;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;

import com.projectsevenhavens.ability.util.MultiAbilityManager;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;

public class Float extends SpiritAbility {
	
	private static String path = "Abilities.Spirits.Neutral.Float.";
	FileConfiguration config = SpiritModule.getConfig();
	
    private final int castSlot;
    private final World castWorld;
	private long cooldown;
	private int floatPower;
	private int durationTicks;
	
	private boolean committed;

	public Float(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
		
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Float.class)) {
			return;
		}
		
		cooldown = SpiritModule.getConfig().getLong(path + "Cooldown");
		long durationMillis = config.getLong(path + "FloatDuration", 4500);
		durationTicks = (int) Math.clamp(Math.ceil(durationMillis / 50.0), 1, Integer.MAX_VALUE);
		floatPower = Math.clamp(config.getInt(path + "FloatPower", 1), 0, 4);
		committed = Methods.startFloat(this);
	}


    private boolean ownsCast() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

	@Override
	public void progress() {
		if (!committed || !ownsCast() || !player.isOnline() || player.isDead() || getRunningTicks() > durationTicks || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}
		SpiritElement palette = Methods.getSpiritType(player);
		if (palette == SpiritElement.DARK) {
			Methods.spawnParticle(Particle.WITCH, player.getLocation(), 5, 0.2F, 0.2F, 0.2F, 0.2F);
			
		} else if (palette == SpiritElement.LIGHT) {
			Methods.displaySpellInstantParticle(player.getLocation(), 5, 0.2F, 0.2F, 0.2F, 0.2F);
		} else {
			Methods.spawnParticle(Particle.ENCHANTED_HIT, player.getLocation(), 5, 0.2F, 0.2F, 0.2F, 0.2F);
		}
		
		if (committed && !isRemoved()) SpiritBuffs.maintain(player, this, PotionEffectType.LEVITATION, floatPower);
	}

	@Override
	public void remove() {
		if (committed) {
			committed = false;
			SpiritBuffs.release(player, this, PotionEffectType.LEVITATION);
			bPlayer.addCooldown(this);
		}
		super.remove();
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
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
	public String getAbilityType() {
		return UTILITY;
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
		return "Float";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}
}
