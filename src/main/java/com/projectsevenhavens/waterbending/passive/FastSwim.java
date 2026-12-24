package com.projectsevenhavens.waterbending.passive;

import com.projectsevenhavens.waterbending.WaterPace;

import org.bukkit.Location;
import org.bukkit.Particle;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.waterbending.OctopusForm;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterInputs;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;

public class FastSwim extends WaterAbility implements PassiveAbility {

	private long cooldown;
	private double swimSpeed;
	private long duration;
	private long holdBeganAt = -1;
	private boolean allowWaterArms;
	private boolean level;

	public FastSwim(final Player player) {
		super(player);
		if (this.bPlayer == null) {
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
		if (!this.bPlayer.canBendPassive(this)) {
			remove();
			return;
		}
		if (!player.isSneaking()) {
			this.finishHold();
			return;
		}
		// A new press can wait through recovery. Its duration starts on the first eligible tick.
		if (this.holdBeganAt < 0 && this.bPlayer.isOnCooldown(this)) return;
		if (!this.bPlayer.canUsePassive(this)) {
			remove();
			return;
		}
		final long now = CoreAbility.getCurrentTick();
		if (this.holdBeganAt < 0) this.holdBeganAt = now;
		boolean wasLevel = level;
		level = false;
		if (CoreAbility.hasAbility(player, WaterSpout.class) || CoreAbility.hasAbility(player, WaterSpoutWave.class)) return;
		if (this.duration > 0 && now - this.holdBeganAt > CastTiming.ticksFromMillis(this.duration)) {
			this.finishHold();
			return;
		}

		CoreAbility bound = bPlayer.getBoundAbility();
		// Torrent and OctopusForm start on a punch. Only a live channel needs the sneak hold.
		boolean sneakBind = bound != null && bound.isSneakAbility() && !(bound instanceof Torrent || bound instanceof OctopusForm);
		if (sneakBind || WaterInputs.reserves(player, "") || CoreAbility.hasAbility(player, EarthArmor.class)
				|| !allowWaterArms && WaterArms.active(player) != null
				|| !isWater(player.getLocation().getBlock())) return;

		final Location eye = GeneralMethods.getBendingEye(player);
		final double speed = WaterPace.UTILITY.scale(Math.clamp(swimSpeed, 0, 3));
		if (!(speed > 0)) return;
		final var motion = eye.getDirection().multiply(speed);
		// Near open air, retain full pitch control so a swimmer can surface.
		Location above = eye.clone().add(0, 1, 0);
		boolean horizontal = Math.abs(eye.getPitch()) <= (wasLevel ? 10 : 6)
				&& com.projectsevenhavens.util.BlockSource.loaded(above)
				&& isWater(eye.getBlock()) && isWater(above.getBlock());
		if (horizontal) motion.setY(0);
		final Location destination = player.getLocation().add(motion);
		final var world = player.getWorld();
		if (destination.getBlockY() < world.getMinHeight() || destination.getBlockY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)
				|| RegionProtection.isRegionProtected(this, destination)) return;
		if (WaterSpout.clearTravelPath(eye, motion, .2) && GeneralMethods.tryDirectMotion(this, player, motion,
				(entity, actual) -> entity == player && !isRemoved() && player.getWorld() == world
						&& allowedSwim(actual))) {
			level = horizontal;
			if (level && now % 4 == 0) {
				Location wake = eye.clone().subtract(motion.clone().normalize().multiply(.38));
				if (com.projectsevenhavens.util.BlockSource.loaded(wake) && isWater(wake.getBlock())
						&& !RegionProtection.isRegionProtected(this, wake))
					world.spawnParticle(Particle.BUBBLE, wake, 3, .15, .02, .15, 0);
			}
		}
	}

	private boolean allowedSwim(org.bukkit.util.Vector motion) {
		if (!Double.isFinite(motion.lengthSquared()) || motion.lengthSquared() > 49) return false;
		Location start = player.getLocation();
		var world = start.getWorld();
		int steps = Math.max(1, (int) Math.ceil(motion.length() * 4));
		for (int i = 0; i <= steps; i++) {
			Location at = start.clone().add(motion.clone().multiply(i / (double) steps));
			if (at.getBlockY() < world.getMinHeight() || at.getBlockY() >= world.getMaxHeight()
					|| !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
					|| RegionProtection.isRegionProtected(this, at)) return false;
		}
		return WaterSpout.clearTravelPath(player.getEyeLocation(), motion, .2);
	}

	private void finishHold() {
		level = false;
		if (this.isRemoved()) return;
		final boolean held = this.holdBeganAt >= 0;
		this.holdBeganAt = -1;
		if (held && this.cooldown > 0 && this.bPlayer.canUsePassive(this) && this.bPlayer.canBendPassive(this)) {
			this.bPlayer.addCooldown(this);
		}
		if (!this.isRemoved()) this.remove();
	}

	public static void release(final Player player) {
		final FastSwim swim = getAbility(player, FastSwim.class);
		if (swim != null) swim.finishHold();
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
