package com.projectsevenhavens.spirit.ability.lightspirit.passive;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class WishfulThinking extends LightAbility implements PassiveAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Passive.WishfulThinking.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private World triggerWorld;
	private int regenPower;
	private int regenDuration;
	private long effectDuration;

	public WishfulThinking(Player player) {
		super(player);
		
		if (!isEnabled() || !bPlayer.hasElement(SpiritElement.LIGHT)) {
			return;
		}
		
		regenPower = Math.clamp(config.getInt(path + "EffectAmplifier"), 0, 15);
		effectDuration = config.getLong(path + "EffectDuration");
		
		regenDuration = (int) Math.clamp(effectDuration * 20.0, 1, 1200);
		
		triggerWorld = player.getWorld();
		start();
	}
	
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.Enabled");
    }
    
	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public String getName() {
		return "WishfulThinking";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public void progress() {
        if (!player.isOnline() || player.isDead() || player.getWorld() != triggerWorld
                || !bPlayer.canBendPassive(this) || !bPlayer.canUsePassive(this)) {
            remove();
            return;
        }
		
		Methods.spawnParticle(Particle.HEART, player.getLocation().add(0, 2, 0), 1, 0F, 0F, 0F, 0F);
		Methods.displaySpellInstantParticle(player.getLocation().add(0, 1, 0), 5, 0.3F, 0.3F, 0.3F, 0.3F);
		player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, regenDuration, regenPower));

		bPlayer.addCooldown(this);
		remove();
		return;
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
