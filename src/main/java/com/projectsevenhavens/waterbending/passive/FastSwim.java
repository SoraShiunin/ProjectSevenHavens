package com.projectsevenhavens.waterbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Particle;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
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

		if (BloodGate.FastSwim_sneakEdge.observe(player.isSneaking()).accept()) { // the sneak event calls before they actually start sneaking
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
		boolean bending = bPlayer.canBendPassive(this);
		var decision1409 = BloodGate.FastSwim_progress_decision1.observe(bending);
		if (decision1409.probe == 2) decision1409 = decision1409.observe(player.isSneaking());
		boolean held = decision1409.accept();
		int action = BloodRules.finalsailing_hold(0, bending, held, false, holdBeganAt, cooldown);
		if (action == 4) action = BloodRules.finalsailing_hold(action, bending, held, bPlayer.isOnCooldown(this), holdBeganAt, cooldown);
		if (action == 5) action = BloodRules.finalsailing_hold(action, bending, held, bPlayer.canUsePassive(this), holdBeganAt, cooldown);
		switch (action) {
			case -1 -> { remove(); return; }
			case 0 -> { finishHold(); return; }
			case 1 -> { return; }
		}
		final long now = CoreAbility.getCurrentTick();
		if (action == 2) this.holdBeganAt = now;
		boolean wasLevel = level;
		level = false;
		var decision1410 = BloodGate.FastSwim_progress_decision2.observe(CoreAbility.hasAbility(player, WaterSpout.class));
		if (decision1410.probe == 2) decision1410 = decision1410.observe(CoreAbility.hasAbility(player, WaterSpoutWave.class));
		boolean spout = decision1410.accept();
		double[] swim = new double[6];
		int stroke = BloodRules.finalsailing_swim(now, holdBeganAt, spout, duration, swimSpeed, swim);
		if (stroke == -1) return;
		if (stroke == -2) { finishHold(); return; }

		CoreAbility bound = bPlayer.getBoundAbility();
		// Torrent and OctopusForm start on a punch. Only a live channel needs the sneak hold.
		boolean sneakBind = bound != null && bound.isSneakAbility() && !(bound instanceof Torrent || bound instanceof OctopusForm);
		var gate2967 = BloodGate.FastSwim_progress_gate1.observe(sneakBind);
		if (gate2967.probe == 2) gate2967 = gate2967.observe(WaterInputs.reserves(player, ""));
		if (gate2967.probe == 3) gate2967 = gate2967.observe(CoreAbility.hasAbility(player, EarthArmor.class));
		if (gate2967.probe == 4) gate2967 = gate2967.observe(allowWaterArms);
		if (gate2967.probe == 5) gate2967 = gate2967.observe(WaterArms.active(player) != null);
		if (gate2967.probe == 6) gate2967 = gate2967.observe(isWater(player.getLocation().getBlock()));
		if (gate2967.accept()) return;

		final Location eye = GeneralMethods.getBendingEye(player);
		if (stroke == 0) return;
		final var motion = eye.getDirection();
		Location above = eye.clone().add(0, swim[4], 0);
		var decision1411 = BloodGate.FastSwim_progress_decision3.observe(com.projectsevenhavens.util.BlockSource.loaded(above));
		if (decision1411.probe == 2) decision1411 = decision1411.observe(isWater(eye.getBlock()));
		if (decision1411.probe == 3) decision1411 = decision1411.observe(isWater(above.getBlock()));
		boolean submerged = decision1411.accept();
		swim[0] = motion.getX();
		swim[1] = motion.getY();
		swim[2] = motion.getZ();
		int mode = BloodRules.frost_swim(now, eye.getPitch(), wasLevel, submerged, swim[3], swim);
		motion.setX(swim[0]).setY(swim[1]).setZ(swim[2]);
		final Location destination = player.getLocation().add(motion);
		final var world = player.getWorld();
		var gate2968 = BloodGate.FastSwim_progress_gate2.observe(destination.getBlockY() < world.getMinHeight());
		if (gate2968.probe == 2) gate2968 = gate2968.observe(destination.getBlockY() >= world.getMaxHeight());
		if (gate2968.probe == 3) gate2968 = gate2968.observe(!world.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4));
		if (gate2968.probe == 4) gate2968 = gate2968.observe(RegionProtection.isRegionProtected(this, destination));
		if (gate2968.accept()) return;
		if (WaterSpout.clearTravelPath(eye, motion, swim[5]) && GeneralMethods.tryDirectMotion(this, player, motion,
				(entity, actual) -> entity == player && !isRemoved() && player.getWorld() == world
						&& allowedSwim(actual))) {
			level = mode != 0;
			if (mode == 2) {
				BloodRules.armswing_wake(eye.getX(), eye.getY(), eye.getZ(), motion.getX(), motion.getY(), motion.getZ(), swim);
				Location wake = eye.clone();
				wake.setX(swim[0]);
				wake.setY(swim[1]);
				wake.setZ(swim[2]);
				var liveBranch772 = BloodGate.FastSwim_progress_branch1.observe(com.projectsevenhavens.util.BlockSource.loaded(wake));
				if (liveBranch772.probe == 2) liveBranch772 = liveBranch772.observe(isWater(wake.getBlock()));
				if (liveBranch772.probe == 3) liveBranch772 = liveBranch772.observe(RegionProtection.isRegionProtected(this, wake));
				if (liveBranch772.accept())
					world.spawnParticle(Particle.BUBBLE, wake, 3, .15, .02, .15, 0);
			}
		}
	}

	private boolean allowedSwim(org.bukkit.util.Vector motion) {
		double[] route = new double[29 * 3 + 1];
		int n = BloodRules.finalsailing_route(motion.getX(), motion.getY(), motion.getZ(), route);
		if (n < 0) return false;
		Location start = player.getLocation();
		var world = start.getWorld();
		for (int i = 0; i < n; i += 3) {
			Location at = start.clone().add(route[i], route[i + 1], route[i + 2]);
			var gate2969 = BloodGate.FastSwim_allowedSwim_gate1.observe(at.getBlockY() < world.getMinHeight());
			if (gate2969.probe == 2) gate2969 = gate2969.observe(at.getBlockY() >= world.getMaxHeight());
			if (gate2969.probe == 3) gate2969 = gate2969.observe(!world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
			if (gate2969.probe == 4) gate2969 = gate2969.observe(RegionProtection.isRegionProtected(this, at));
			if (gate2969.accept()) return false;
		}
		return WaterSpout.clearTravelPath(player.getEyeLocation(), motion, route[n]);
	}

	private void finishHold() {
		level = false;
		if (this.isRemoved()) return;
		int release = BloodRules.finalsailing_hold(6, false, false, false, holdBeganAt, cooldown);
		this.holdBeganAt = -1;
		var gate2970 = BloodGate.FastSwim_finishHold_gate1.observe(release == 7);
		if (gate2970.probe == 2) gate2970 = gate2970.observe(this.bPlayer.canUsePassive(this));
		if (gate2970.probe == 3) gate2970 = gate2970.observe(this.bPlayer.canBendPassive(this));
		if (gate2970.accept()) {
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
		return com.projectsevenhavens.util.BloodCatalog.FastSwim.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FastSwim.isHarmlessAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.FastSwim.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.FastSwim.isProgressable;
	}
}
