package com.projectsevenhavens.airbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.configuration.ConfigManager;

public class AirAgility extends AirAbility implements PassiveAbility {

	// Configurable variables.
	@Attribute("Jump")
	private int jumpPower;
	@Attribute(Attribute.SPEED)
	private int speedPower;
	private long lastSprint = -10;
	private boolean grantedJump;
	private boolean grantedSpeed;

	public AirAgility(final Player player) {
		super(player);
		this.setFields();
	}

	public void setFields() {
		int[] power = {ConfigManager.getConfig().getInt("Abilities.Air.Passive.AirAgility.JumpPower"),
				ConfigManager.getConfig().getInt("Abilities.Air.Passive.AirAgility.SpeedPower")};
		BloodRules.currents_agility_settings(power);
		this.jumpPower = power[0];
		this.speedPower = power[1];
	}

	@Override
	public void progress() {
		long now = getCurrentTick();
		boolean sprint = player.isSprinting();
		int duration = BloodRules.wind_agility(sprint, now, lastSprint);
		if (duration == 0) {
			grantedJump = grantedSpeed = false;
			return;
		}
		var decision262 = BloodGate.AirAgility_progress_decision1.observe(bPlayer.canUsePassive(this));
		if (decision262.probe == 2) decision262 = decision262.observe(bPlayer.canBendPassive(this));
		boolean allowed = decision262.accept();
		lastSprint = BloodRules.currents_sprint(allowed, sprint, now, lastSprint);
		if (!allowed) {
			grantedJump = grantedSpeed = false;
			return;
		}
		grantedJump = applySprintBoost(PotionEffectType.JUMP_BOOST, jumpPower, duration, grantedJump);
		grantedSpeed = applySprintBoost(PotionEffectType.SPEED, speedPower, duration, grantedSpeed);
	}

	private boolean applySprintBoost(PotionEffectType type, int amplifier, int duration, boolean granted) {
		// During the ten-tick coast only replace an expired sprint grant. External effects win.
		int boost = BloodRules.wind_boost(amplifier, player.isSprinting(), granted, isRemoved(), player.hasPotionEffect(type));
		if (boost < 0) return boost == -2 && granted;
		return player.addPotionEffect(new PotionEffect(type, duration, boost, true, false));
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirAgility.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirAgility.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.AirAgility.getCooldown;
	}

	@Override
	public String getName() {
		return "AirAgility";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.AirAgility.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.AirAgility.isProgressable;
	}

	public int getJumpPower() {
		return this.jumpPower;
	}

	public int getSpeedPower() {
		return this.speedPower;
	}

}
