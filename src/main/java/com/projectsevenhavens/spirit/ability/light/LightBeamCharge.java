package com.projectsevenhavens.spirit.ability.light;

import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;


import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class LightBeamCharge extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.LightBeam.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long chargeTime;
	private long cooldown;
	
	private long time;
	public boolean charged;
	
	Random rand = new Random();

	public LightBeamCharge(Player player) {
		super(player);

		chargeTime = config.getLong(path + "ChargeTime");
		cooldown = config.getLong(path + "Cooldown");
		
		time = System.currentTimeMillis();
		
		start(false);
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightBeam.Enabled");
    }
	@Override
	public boolean isHiddenAbility() {
		return true;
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
		return "LightBeamCharge";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public void progress() {
		if (!"LightBeam".equalsIgnoreCase(bPlayer.getBoundAbilityName()) || !bPlayer.canBendIgnoreBinds(this)) {
			remove();
			return;
		}
		if (!player.isOnline() || player.isDead()) {

			remove();
			return;
		}
		if (player.isSneaking()) {
			if (System.currentTimeMillis() >= time + chargeTime) {
				charged = true;
				Methods.displaySpellInstantParticle(player.getLocation(), 5, 0F, 0.2F, 0F, 0.05F);
			} else {
				Methods.spawnParticle(Particle.END_ROD, player.getEyeLocation(), 5, 0.3F, 0.3F, 0.3F, 0.2F);
			}
		} else {

			remove();
			return;
		}
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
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
