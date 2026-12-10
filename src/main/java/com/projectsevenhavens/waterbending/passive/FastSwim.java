package com.projectsevenhavens.waterbending.passive;

import org.bukkit.Location;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;

public class FastSwim extends WaterAbility implements PassiveAbility {

	private long cooldown;
	private double swimSpeed;
	private long duration;
	private boolean allowWaterArms;

	public FastSwim(final Player player) {
		super(player);
		if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		if (player.isSneaking()) { // the sneak event calls before they actually start sneaking
			return;
		}

		this.cooldown = ConfigManager.getConfig().getLong("Abilities.Water.Passive.FastSwim.Cooldown");
		this.swimSpeed = ConfigManager.getConfig().getDouble("Abilities.Water.Passive.FastSwim.SpeedFactor");
		this.duration = ConfigManager.getConfig().getLong("Abilities.Water.Passive.FastSwim.Duration");
		this.allowWaterArms = ConfigManager.getConfig().getBoolean("Abilities.Water.Passive.FastSwim.AllowWaterArms");

		this.start();
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canUsePassive(this) || !this.bPlayer.canBendPassive(this)) {
			remove();
			return;
		}
		if (!player.isSneaking()) {
			bPlayer.addCooldown(this);
			remove();
			return;
		}
		if (CoreAbility.hasAbility(player, WaterSpout.class) || CoreAbility.hasAbility(player, WaterSpoutWave.class)) return;
		if (duration > 0 && System.currentTimeMillis() - getStartTime() > duration) {
			bPlayer.addCooldown(this);
			remove();
			return;
		}

		CoreAbility bound = bPlayer.getBoundAbility();
		if (bound != null && bound.isSneakAbility() || CoreAbility.hasAbility(player, EarthArmor.class)
				|| !allowWaterArms && CoreAbility.hasAbility(player, WaterArms.class)
				|| !isWater(player.getLocation().getBlock())) return;

		Location eye = player.getEyeLocation();
		double speed = Math.clamp(swimSpeed, 0, 3);
		if (speed > 0 && WaterSpout.clearTravelPath(eye, eye.getDirection().multiply(speed), .2)) {
			GeneralMethods.setVelocity(this, player, eye.getDirection().multiply(speed));
		}
	}

	public static double getSwimSpeed() {
		return ConfigManager.getConfig().getDouble("Abilities.Water.Passive.FastSwim.SpeedFactor");
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "FastSwim";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isInstantiable() {
		return false;
	}

	@Override
	public boolean isProgressable() {
		return true;
	}
}
