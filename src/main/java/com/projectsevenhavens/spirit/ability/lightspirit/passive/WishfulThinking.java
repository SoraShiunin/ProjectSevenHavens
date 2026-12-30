package com.projectsevenhavens.spirit.ability.lightspirit.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		
		var gate1954 = BloodGate.WishfulThinking_WishfulThinking_gate1.observe(bPlayer == null);
		if (gate1954.probe == 2) gate1954 = gate1954.observe(isEnabled());
		if (gate1954.probe == 3) gate1954 = gate1954.observe(bPlayer.hasElement(SpiritElement.LIGHT));
		if (gate1954.accept()) {
			return;
		}
		
        int[] effect = new int[2];
        int configuredPower = config.getInt(path + "EffectAmplifier");
        effectDuration = config.getLong(path + "EffectDuration");
        BloodRules.ray_regeneration(configuredPower, effectDuration, effect);
        regenPower = effect[0];
        regenDuration = effect[1];

		triggerWorld = player.getWorld();
		start(false);
	}
	
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.Enabled");
    }
    
	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.WishfulThinking.getCooldown;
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
		return com.projectsevenhavens.util.BloodCatalog.WishfulThinking.isSneakAbility;
	}

	@Override
	public void progress() {
        var gate1955 = BloodGate.WishfulThinking_progress_gate1.observe(player.isOnline());
        if (gate1955.probe == 2) gate1955 = gate1955.observe(player.isDead());
        if (gate1955.probe == 3) gate1955 = gate1955.observe(player.getWorld() != triggerWorld);
        if (gate1955.probe == 4) gate1955 = gate1955.observe(bPlayer.canBendPassive(this));
        if (gate1955.probe == 5) gate1955 = gate1955.observe(bPlayer.canUsePassive(this));
        if (gate1955.accept()) {
            remove();
            return;
        }
		
		Methods.spawnParticle(Particle.HEART, player.getLocation().add(0, 2, 0), 1, 0F, 0F, 0F, 0F);
		Methods.displaySpellInstantParticle(player.getLocation().add(0, 1, 0), 5, 0.3F, 0.3F, 0.3F, 0.3F);
		player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, regenDuration, regenPower));
		remove();
		return;
	}

	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.WishfulThinking.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.WishfulThinking.isProgressable;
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
