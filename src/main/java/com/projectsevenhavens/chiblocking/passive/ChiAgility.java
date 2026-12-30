package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.configuration.ConfigManager;

public class ChiAgility extends ChiAbility implements PassiveAbility {

	// Configurable variables.
	@Attribute("Jump")
	private int jumpPower;
	@Attribute(Attribute.SPEED)
	private int speedPower;

	public ChiAgility(final Player player) {
		super(player);
		this.setFields();
	}

	public void setFields() {
		int[] levels = new int[2];
		BloodRules.fists_levels(ConfigManager.getConfig().getInt("Abilities.Chi.Passive.ChiAgility.JumpPower"),
				ConfigManager.getConfig().getInt("Abilities.Chi.Passive.ChiAgility.SpeedPower"), true, levels);
		jumpPower = levels[0];
		speedPower = levels[1];
	}

	@Override
	public void progress() {
		var gate529 = BloodGate.ChiAgility_progress_gate1.observe(this.player.isSprinting());
		if (gate529.probe == 2) gate529 = gate529.observe(this.bPlayer.canUsePassive(this));
		if (gate529.probe == 3) gate529 = gate529.observe(this.bPlayer.canBendPassive(this));
		if (gate529.accept()) {
			return;
		}

		maintainBuff(PotionEffectType.JUMP_BOOST, jumpPower);
		// A jump effect listener may remove this passive or change the speed effect.
		if (!isRemoved()) maintainBuff(PotionEffectType.SPEED, speedPower);
	}

	private void maintainBuff(PotionEffectType type, int desired) {
		PotionEffect current = player.getPotionEffect(type);
		if (BloodRules.fists_buff(false, current != null, current == null ? 0 : current.getAmplifier(),
				desired, current == null ? 0 : current.getDuration())) {
			player.addPotionEffect(new PotionEffect(type, 10, desired, true, false), true);
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.ChiAgility.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.ChiAgility.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.ChiAgility.getCooldown;
	}

	@Override
	public String getName() {
		return "ChiAgility";
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.ChiAgility.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.ChiAgility.isProgressable;
	}

	public int getJumpPower() {
		return this.jumpPower;
	}

	public int getSpeedPower() {
		return this.speedPower;
	}

}
