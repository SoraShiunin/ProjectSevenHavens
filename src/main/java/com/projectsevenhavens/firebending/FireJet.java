package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;


import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.ability.util.Stamina;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;

public class FireJet extends FireAbility {

	private static final double VERTICAL_ENTER = Math.cos(Math.toRadians(6));
	private static final double VERTICAL_EXIT = Math.cos(Math.toRadians(10));
	private boolean verticalThrust;
	private final double[] thrustVector = new double[3];

	@Attribute("AvatarStateToggle")
	private boolean avatarStateToggled;
	private long time;
	private long flightStartTick;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	private int ticks;
	private Boolean previousGlidingState;
	private boolean showGliding;
	private boolean flightStarted;
	private org.bukkit.World flightWorld;
	private final boolean comboCarrier;
	private FireAbility boostOwner;
	private double boostSpeed;
	private Runnable wakeAfterBoostMove;
	private long boostUntilTick;
	private boolean changingBoost;

	public FireJet(final Player player) {
		this(player, false);
	}

	private FireJet(Player player, boolean comboCarrier) {
		super(player);
		this.comboCarrier = comboCarrier;
		if (bPlayer == null) return;
		FireJet active = getAbility(player, FireJet.class);
		// A second punch leaves the current jet available for a queued combo upgrade.
		var liveBranch437 = BloodGate.FireJet_open_branch1.observe(active != null);
		if (liveBranch437.probe == 2) liveBranch437 = liveBranch437.observe(hasAbility(player, FireSki.class));
		if (liveBranch437.probe == 3) liveBranch437 = liveBranch437.observe(BloodTuning.Quota_FireJetAndSkiCasts.admit(getAbilities(FireJet.class).size() + getAbilities(FireSki.class).size()));
		if (liveBranch437.accept()) return;
		var gate1222 = BloodGate.FireJet_FireJet_gate1.observe(comboCarrier);
		if (gate1222.probe == 2) gate1222 = gate1222.observe(bPlayer.canBend(this));
		if (gate1222.accept()) return;

		avatarStateToggled = getConfig().getBoolean("Abilities.Avatar.AvatarState.Fire.FireJet.IsAvatarStateToggle");
		duration = getConfig().getLong("Abilities.Fire.FireJet.Duration");
		speed = getConfig().getDouble("Abilities.Fire.FireJet.Speed");
		cooldown = getConfig().getLong("Abilities.Fire.FireJet.Cooldown");
		showGliding = getConfig().getBoolean("Abilities.Fire.FireJet.ShowGliding");
		recalculateAttributes();
		if (comboCarrier) {
			start(false);
		} else {
			Vector velocity = velocity(speed);
			if (!canTravel(this, player, velocity)) return;
			var world = player.getWorld();
			start(false);
			var gate1223 = BloodGate.FireJet_FireJet_gate2.observe(isStarted());
			if (gate1223.probe == 2) gate1223 = gate1223.observe(isRemoved());
			if (gate1223.accept()) return;
			var gate1224 = BloodGate.FireJet_FireJet_gate3.observe(world != player.getWorld());
			if (gate1224.probe == 2) gate1224 = gate1224.observe(beginMotion(velocity, this));
			if (gate1224.accept()) {
				remove();
				return;
			}
			com.projectsevenhavens.util.ChatUtil.castStarted(this);
			launch();
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		return BloodGate.FireJet_consumesSustainedStamina.observe(comboCarrier).accept();
	}

	public boolean isFlying() {
		var policy = BloodGate.FireJet_isFlying;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> flightStarted;
		        case 2 -> isRemoved();
		        case 3 -> player.getWorld() == flightWorld;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	boolean canYieldToSki() {
		var policy = BloodGate.FireJet_canYieldToSki;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> carrierEligible();
		        case 2 -> changingBoost;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

    public static FireJet claimCombo(FireAbility combo, double speed, long duration) {
        return claimCombo(combo, speed, duration, null);
    }

    /** The optional wake runs only after this owner's boosted movement is applied. */
    public static FireJet claimCombo(FireAbility combo, double speed, long duration, Runnable wakeAfterMove) {
		Player player = combo.getPlayer();
        if (hasAbility(player, FireSki.class)) return null;
		FireJet carrier = getAbility(player, FireJet.class);
		var gate1225 = BloodGate.FireJet_claimCombo_gate1.observe(carrier != null);
		if (gate1225.probe == 2) gate1225 = gate1225.observe(carrier.changingBoost);
		if (gate1225.probe == 3) gate1225 = gate1225.observe(carrier.carrierEligible());
		if (gate1225.accept()) return null;
		Vector look = GeneralMethods.getBendingEye(player).getDirection();
		double[] plan = new double[3];
		long window = BloodRules.flare_combo(look.getX(), look.getY(), look.getZ(), speed, duration, plan);
		Vector velocity = new Vector(plan[0], plan[1], plan[2]);
		if (!canTravel(combo, player, velocity)) return null;

		boolean created = carrier == null;
		if (created) {
			carrier = new FireJet(player, true);
			var gate1226 = BloodGate.FireJet_claimCombo_gate2.observe(carrier.isStarted());
			if (gate1226.probe == 2) gate1226 = gate1226.observe(carrier.isRemoved());
			if (gate1226.accept()) return null;
		}
		// Transfer the existing flight only after the new boost passes the final velocity and payment gates.
		FireAbility previous = carrier.boostOwner;
		carrier.changingBoost = true;
		try {
			var decision673 = BloodGate.FireJet_claimCombo_decision1.observe(combo.isRemoved());
			if (decision673.probe == 2) decision673 = decision673.observe(carrier.isRemoved());
			if (decision673.probe == 3) decision673 = decision673.observe(carrier.beginMotion(velocity, combo));
			boolean applied = decision673.accept();
			int transfer = BloodRules.flare_motion(true, created, applied, carrier.isRemoved(), true, false, false);
			if (transfer < 0) carrier.remove();
			if (transfer != 1) return null;
			carrier.boostOwner = combo;
			carrier.verticalThrust = false;
			carrier.boostSpeed = speed;
			carrier.wakeAfterBoostMove = wakeAfterMove;
			long[] timer = new long[1];
			long operations = BloodRules.fires_claim(carrier.getRunningTicks(), window, created, previous != null && previous != combo, timer);
			carrier.boostUntilTick = timer[0];
			for (; operations != 0; operations >>>= 4) {
				switch ((int) (operations & 15)) {
					case 1 -> carrier.launch();
					case 2 -> { if (!previous.isRemoved()) previous.remove(); }
					case 3 -> {
						var gate1227 = BloodGate.FireJet_claimCombo_gate3.observe(carrier.isFlying());
						if (gate1227.probe == 2) gate1227 = gate1227.observe(combo.isRemoved());
						if (gate1227.probe == 3) gate1227 = gate1227.observe(carrier.boostOwner != combo);
						if (gate1227.accept()) {
							carrier.releaseCombo(combo);
							return null;
						}
					}
				}
			}
			return carrier;
		} finally {
			carrier.changingBoost = false;
		}
	}

	/** Validate the final launch after velocity hooks. A veto must not buy a flight or a boost. */
	private boolean beginMotion(Vector velocity, FireAbility payer) {
		var world = player.getWorld();
		Location start = player.getLocation();
		FireAbility previous = boostOwner;
		return GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) -> {
			var decision674 = BloodGate.FireJet_beginMotion_decision1.observe(affected == player);
			if (decision674.probe == 2) decision674 = decision674.observe(boostOwner == previous);
			if (decision674.probe == 3) decision674 = decision674.observe(isRemoved());
			if (decision674.probe == 4) decision674 = decision674.observe(payer.isRemoved());
			if (decision674.probe == 5) decision674 = decision674.observe(player.getWorld() == world);
			if (decision674.probe == 6) decision674 = decision674.observe(player.isOnline());
			if (decision674.probe == 7) decision674 = decision674.observe(player.isDead());
			boolean live = decision674.accept();
			int gate = BloodRules.flare_gate(true, live,
					live ? player.getLocation().distanceSquared(start) : 0, payer == this);
			var gate1228 = BloodGate.FireJet_beginMotion_gate1.observe(gate == 0);
			if (gate1228.probe == 2) gate1228 = gate1228.observe(getAbility(player, FireJet.class) != this);
			if (gate1228.probe == 3) gate1228 = gate1228.observe(hasAbility(player, FireSki.class));
			if (gate1228.probe == 4) gate1228 = gate1228.observe(flightStarted);
			if (gate1228.probe == 5) gate1228 = gate1228.observe(carrierEligible());
			if (gate1228.accept()) return false;
			if (!(gate == 2 ? bPlayer.canBend(this) : bPlayer.canBendIgnoreBinds(payer))) return false;
			var gate1229 = BloodGate.FireJet_beginMotion_gate2.observe(canTravel(this, player, actual));
			if (gate1229.probe == 2) gate1229 = gate1229.observe(gate == 3);
			if (gate1229.probe == 3) gate1229 = gate1229.observe(canTravel(payer, player, actual));
			if (gate1229.accept()) return false;
			var decision675 = BloodGate.FireJet_beginMotion_decision2.observe(isRemoved());
			if (decision675.probe == 2) decision675 = decision675.observe(payer.isRemoved());
			if (decision675.probe == 3) decision675 = decision675.observe(Stamina.spend(payer, false));
			return decision675.accept();
		});
	}

	private void launch() {
		final var world = player.getWorld();
		AirSpout spout = getAbility(player, AirSpout.class);
		if (spout != null) spout.remove();
		var gate1230 = BloodGate.FireJet_launch_gate1.observe(isRemoved());
		if (gate1230.probe == 2) gate1230 = gate1230.observe(player.isOnline());
		if (gate1230.probe == 3) gate1230 = gate1230.observe(player.isDead());
		if (gate1230.probe == 4) gate1230 = gate1230.observe(world != player.getWorld());
		if (gate1230.probe == 5) gate1230 = gate1230.observe(hasAbility(player, FireSki.class));
		if (gate1230.accept()) {
			remove();
			return;
		}
		time = System.currentTimeMillis();
		flightStartTick = getRunningTicks();
		flightWorld = player.getWorld();
		flightHandler.createInstance(player, getName());
		flightStarted = true;
		player.setAllowFlight(true);
		player.setFallDistance(0);
		if (showGliding) {
			previousGlidingState = player.isGliding();
			player.setGliding(true);
		}
	}

	private boolean applyMotion(Vector velocity, FireAbility owner) {
		Location start = player.getLocation();
		return GeneralMethods.tryDirectMotion(this, player, velocity, (affected, applied) -> {
			var decision676 = BloodGate.FireJet_applyMotion_decision1.observe(affected == player);
			if (decision676.probe == 2) decision676 = decision676.observe(carrierEligible());
			if (decision676.probe == 3) decision676 = decision676.observe(boostOwner == owner);
			boolean live = decision676.accept();
			return BloodRules.flare_gate(false, live,
					live ? player.getLocation().distanceSquared(start) : 0, false) == 1
					&& canTravel(this, player, applied) && (owner == null || hasCombo(owner) && canTravel(owner, player, applied));
		});
	}

	public boolean hasCombo(FireAbility combo) {
		var policy = BloodGate.FireJet_hasCombo;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> boostOwner == combo;
		        case 2 -> carrierEligible();
		        case 3 -> boostEligible();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean carrierEligible() {
		var policy = BloodGate.FireJet_carrierEligible;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isFlying();
		        case 2 -> bPlayer != null;
		        case 3 -> player.isOnline();
		        case 4 -> player.isDead();
		        case 5 -> comboCarrier;
		        case 6 -> bPlayer.canBendIgnoreBindsCooldowns(this);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean boostEligible() {
		var decision677 = BloodGate.FireJet_boostEligible_decision1.observe(boostOwner != null);
		if (decision677.probe == 2) decision677 = decision677.observe(boostOwner.isRemoved());
		if (decision677.probe == 3) decision677 = decision677.observe(BloodRules.fires_boost(false, true, comboCarrier, getRunningTicks(), boostUntilTick) == 1);
		if (decision677.probe == 4) decision677 = decision677.observe(bPlayer.canBendIgnoreBindsCooldowns(boostOwner));
		return decision677.accept();
	}

	public void releaseCombo(FireAbility combo) {
		int action = BloodRules.fires_boost(true, boostOwner == combo, comboCarrier, 0, boostUntilTick);
		if (action == 0) return;
		boostOwner = null;
		wakeAfterBoostMove = null;
		if (action == 3) remove();
	}

	@Override
	public void progress() {
		if (!carrierEligible()) {
			remove();
			return;
		}
		var liveBranch438 = BloodGate.FireJet_progress_branch1.observe(boostOwner != null);
		if (liveBranch438.probe == 2) liveBranch438 = liveBranch438.observe(boostEligible());
		if (liveBranch438.accept()) releaseCombo(boostOwner);
		if (isRemoved()) return;
		if (!BloodRules.flare_thrust(getRunningTicks(), flightStartTick, duration, comboCarrier,
				boostOwner == null && bPlayer.isAvatarState(), avatarStateToggled, boostOwner != null,
				speed, boostSpeed, thrustVector)) {
			remove();
			return;
		}
		Vector velocity = velocity(thrustVector[0]);
		var gate1231 = BloodGate.FireJet_progress_gate1.observe(canTravel(this, player, velocity));
		if (gate1231.probe == 2) gate1231 = gate1231.observe(boostOwner != null);
		if (gate1231.probe == 3) gate1231 = gate1231.observe(canTravel(boostOwner, player, velocity));
		if (gate1231.accept()) {
			remove();
			return;
		}
		final Runnable wake = wakeAfterBoostMove;
		final FireAbility owner = boostOwner;
		boolean applied = applyMotion(velocity, owner);
		boolean removed = isRemoved(), unchanged = boostOwner == owner;
		var decision678 = BloodGate.FireJet_progress_decision1.observe(applied);
		if (decision678.probe == 2) decision678 = decision678.observe(removed);
		if (decision678.probe == 3) decision678 = decision678.observe(unchanged);
		if (decision678.probe == 4) decision678 = decision678.observe(owner != null);
		if (decision678.probe == 5) decision678 = decision678.observe(boostEligible());
		boolean eligible = decision678.accept();
		int result = BloodRules.flare_motion(false, false, applied, removed, unchanged, owner != null, eligible);
		if (result == 2) releaseCombo(owner);
		else if (result < 0) remove();
		if (result != 1) return;
		player.setFallDistance(0);
		Location at = player.getLocation();
		if (reactAt(at)) return;
		double[] plume = new double[3];
		if (BloodRules.flare_plume(ticks++, verticalThrust, plume)) playFirebendingSound(at);
		Location source = at;
		if (verticalThrust) {
			Location below = at.clone().subtract(0, .35, 0);
			var liveBranch439 = BloodGate.FireJet_progress_branch2.observe(BlockSource.loaded(below));
			if (liveBranch439.probe == 2) liveBranch439 = liveBranch439.observe(below.getBlock().isPassable());
			if (liveBranch439.probe == 3) liveBranch439 = liveBranch439.observe(below.getBlock().isLiquid());
			if (liveBranch439.probe == 4) liveBranch439 = liveBranch439.observe(GeneralMethods.isRegionProtectedFromBuild(this, below));
			if (liveBranch439.accept()) source = below;
		}
		playFirebendingParticles(source, 10, plume[0], source == at ? plume[2] : plume[1], plume[0]);
		emitFirebendingLight(at);
		var liveBranch440 = BloodGate.FireJet_progress_branch3.observe(wake != null);
		if (liveBranch440.probe == 2) liveBranch440 = liveBranch440.observe(hasCombo(owner));
		if (liveBranch440.accept()) {
			try {
				wake.run();
			} catch (RuntimeException failure) {
				org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE,
						"Unable to finish the " + owner.getName() + " wake", failure);
				owner.remove();
			}
		}
	}

	private Vector velocity(double strength) {
		Vector look = GeneralMethods.getBendingEye(player).getDirection();
		// A wider exit angle prevents small aim changes from toggling lateral thrust.
		verticalThrust = BloodRules.fire_jet(look.getX(), look.getY(), look.getZ(), strength,
				boostOwner != null, comboCarrier, verticalThrust, VERTICAL_ENTER, VERTICAL_EXIT, thrustVector);
		return new Vector(thrustVector[0], thrustVector[1], thrustVector[2]);
	}

	static boolean canTravel(FireAbility ability, Player player, Vector velocity) {
		Location feet = player.getLocation();
		var world = feet.getWorld();
		var decision679 = BloodGate.FireJet_canTravel_decision1.observe(world == null);
		if (decision679.probe == 2) decision679 = decision679.observe(BloodRules.fires_depart(velocity.getX(), velocity.getY(), velocity.getZ(), feet.getBlockY(), world.getMinHeight(), world.getMaxHeight()));
		if (decision679.probe == 3) decision679 = decision679.observe(!world.isChunkLoaded(feet.getBlockX() >> 4, feet.getBlockZ() >> 4));
		if (decision679.probe == 4) decision679 = decision679.observe(isWater(feet.getBlock().getBlockData()));
		if (decision679.probe == 5) decision679 = decision679.observe(GeneralMethods.isRegionProtectedFromBuild(ability, feet));
		if (decision679.accept()) return false;
		var body = player.getBoundingBox();
		double[] path = new double[25 * 10];
		int end = BloodRules.flare_route(velocity.getX(), velocity.getY(), velocity.getZ(),
				body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ(),
				world.getMinHeight(), world.getMaxHeight(), path);
		if (end < 0) return false;
		for (int k = 0; k < end; k += 10) {
			Vector offset = new Vector(path[k], path[k + 1], path[k + 2]);
			Location at = feet.clone().add(offset);
			var gate1232 = BloodGate.FireJet_canTravel_gate1.observe(world.getWorldBorder().isInside(at));
			if (gate1232.probe == 2) gate1232 = gate1232.observe(GeneralMethods.isRegionProtectedFromBuild(ability, at));
			if (gate1232.accept()) return false;
			if (path[k + 7] >= world.getMaxHeight()) return false;
			var box = body.clone().shift(offset);
			for (int x = (int) path[k + 3]; x < path[k + 4]; x++) {
				for (int z = (int) path[k + 5]; z < path[k + 6]; z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = (int) path[k + 7]; y < path[k + 8]; y++) {
						var block = world.getBlockAt(x, y, z);
						var gate1233 = BloodGate.FireJet_canTravel_gate2.observe(block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z)));
						if (gate1233.probe == 2) gate1233 = gate1233.observe(y >= path[k + 9]);
						if (gate1233.probe == 3) gate1233 = gate1233.observe(isWater(block.getBlockData()));
						if (gate1233.accept()) return false;
					}
				}
			}
		}
		return true;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		verticalThrust = false;
		FireAbility owner = boostOwner;
		boostOwner = null;
		wakeAfterBoostMove = null;
		super.remove();
		var liveBranch441 = BloodGate.FireJet_remove_branch1.observe(owner != null);
		if (liveBranch441.probe == 2) liveBranch441 = liveBranch441.observe(owner.isRemoved());
		if (liveBranch441.accept()) owner.remove();
		long actions = BloodRules.fires_land(flightStarted, previousGlidingState != null, comboCarrier);
		if (actions == 0) return;
		flightStarted = false;
		for (; actions != 0; actions >>>= 4) {
			switch ((int) (actions & 15)) {
				case 1 -> player.setGliding(previousGlidingState);
				case 2 -> {
					flightHandler.removeInstance(player, getName());
					player.setFallDistance(0);
				}
				case 3 -> bPlayer.addCooldown(this);
			}
		}
	}

	@Override
	public String getName() {
		return "FireJet";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireJet.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireJet.isHarmlessAbility;
	}

	public boolean isAvatarStateToggled() {
		return this.avatarStateToggled;
	}

	public void setAvatarStateToggled(final boolean avatarStateToggled) {
		this.avatarStateToggled = avatarStateToggled;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
		// Preserve the legacy timestamp setter as an explicit flight-age override.
		this.flightStartTick = BloodRules.flare_clock(System.currentTimeMillis(), time, getRunningTicks());
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
