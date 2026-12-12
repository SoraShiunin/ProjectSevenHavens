package com.projectsevenhavens.airbending.passive;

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
		this.jumpPower = Math.clamp(ConfigManager.getConfig().getInt("Abilities.Air.Passive.AirAgility.JumpPower"), 0, 16) - 1;
		this.speedPower = Math.clamp(ConfigManager.getConfig().getInt("Abilities.Air.Passive.AirAgility.SpeedPower"), 0, 16) - 1;
	}

	@Override
	public void progress() {
		long now = getCurrentTick();
		boolean sprint = player.isSprinting();
		if (!sprint && now - lastSprint >= 10) {
			grantedJump = grantedSpeed = false;
			return;
		}
		if (!bPlayer.canUsePassive(this) || !bPlayer.canBendPassive(this)) {
			lastSprint = now - 10;
			grantedJump = grantedSpeed = false;
			return;
		}
		if (sprint) lastSprint = now;
		int duration = Math.clamp(10 - (now - lastSprint), 1, 10);
		grantedJump = applySprintBoost(PotionEffectType.JUMP_BOOST, jumpPower, duration, grantedJump);
		grantedSpeed = applySprintBoost(PotionEffectType.SPEED, speedPower, duration, grantedSpeed);
	}

	private boolean applySprintBoost(PotionEffectType type, int amplifier, int duration, boolean granted) {
		// During the ten-tick coast only replace an expired sprint grant. External effects win.
		if (amplifier < 0 || !player.isSprinting() && !granted || isRemoved()) return false;
		if (player.hasPotionEffect(type)) return granted;
		return player.addPotionEffect(new PotionEffect(type, duration, Math.min(15, amplifier), true, false));
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public long getCooldown() {
		return 0;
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
		return true;
	}

	@Override
	public boolean isProgressable() {
		return true;
	}

	public int getJumpPower() {
		return this.jumpPower;
	}

	public int getSpeedPower() {
		return this.speedPower;
	}

}
