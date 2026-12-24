package com.projectsevenhavens.firebending;


import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.ability.util.CastTiming;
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
		if (active != null || hasAbility(player, FireSki.class)
				|| getAbilities(FireJet.class).size() + getAbilities(FireSki.class).size() >= 256) return;
		if (!comboCarrier && !bPlayer.canBend(this)) return;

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
			if (!isStarted() || isRemoved()) return;
			if (world != player.getWorld() || !beginMotion(velocity, this)) {
				remove();
				return;
			}
			com.projectsevenhavens.util.ChatUtil.castStarted(this);
			launch();
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		return !comboCarrier;
	}

	public boolean isFlying() {
		return flightStarted && !isRemoved() && player.getWorld() == flightWorld;
	}

	boolean canYieldToSki() { return carrierEligible() && !changingBoost; }

    public static FireJet claimCombo(FireAbility combo, double speed, long duration) {
        return claimCombo(combo, speed, duration, null);
    }

    /** The optional wake runs only after this owner's boosted movement is applied. */
    public static FireJet claimCombo(FireAbility combo, double speed, long duration, Runnable wakeAfterMove) {
		Player player = combo.getPlayer();
        if (hasAbility(player, FireSki.class)) return null;
		FireJet carrier = getAbility(player, FireJet.class);
		if (carrier != null && (carrier.changingBoost || !carrier.carrierEligible())) return null;
		Vector velocity = GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(speed, 0, 3));
		if (!canTravel(combo, player, velocity)) return null;

		boolean created = carrier == null;
		if (created) {
			carrier = new FireJet(player, true);
			if (!carrier.isStarted() || carrier.isRemoved()) return null;
		}
		// Transfer the existing flight only after the new boost passes the final velocity and payment gates.
		FireAbility previous = carrier.boostOwner;
		carrier.changingBoost = true;
		try {
			if (combo.isRemoved() || carrier.isRemoved() || !carrier.beginMotion(velocity, combo)) {
				if (created && !carrier.isRemoved()) carrier.remove();
				return null;
			}
			carrier.boostOwner = combo;
			carrier.verticalThrust = false;
			carrier.boostSpeed = speed;
			carrier.wakeAfterBoostMove = wakeAfterMove;
			carrier.boostUntilTick = carrier.getRunningTicks() + CastTiming.ticksFromMillis(Math.clamp(duration, 50, 60000));
			if (created) carrier.launch();
			if (previous != null && previous != combo && !previous.isRemoved()) previous.remove();
			if (!carrier.isFlying() || combo.isRemoved() || carrier.boostOwner != combo) {
				carrier.releaseCombo(combo);
				return null;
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
		return GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
				affected == player && boostOwner == previous && !isRemoved() && !payer.isRemoved()
				&& player.getWorld() == world && player.isOnline() && !player.isDead()
				&& player.getLocation().distanceSquared(start) < .000001 && getAbility(player, FireJet.class) == this
				&& !hasAbility(player, FireSki.class) && (!flightStarted || carrierEligible())
				&& (payer == this ? bPlayer.canBend(this) : bPlayer.canBendIgnoreBinds(payer))
				&& canTravel(this, player, actual) && (payer == this || canTravel(payer, player, actual))
				&& !isRemoved() && !payer.isRemoved() && Stamina.spend(payer, false));
	}

	private void launch() {
		final var world = player.getWorld();
		AirSpout spout = getAbility(player, AirSpout.class);
		if (spout != null) spout.remove();
		if (isRemoved() || !player.isOnline() || player.isDead() || world != player.getWorld()
				|| hasAbility(player, FireSki.class)) {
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
		return GeneralMethods.tryDirectMotion(this, player, velocity, (affected, applied) ->
				affected == player && carrierEligible() && boostOwner == owner
						&& player.getLocation().distanceSquared(start) < .000001
						&& canTravel(this, player, applied)
						&& (owner == null || hasCombo(owner) && canTravel(owner, player, applied)));
	}

	public boolean hasCombo(FireAbility combo) {
		return boostOwner == combo && carrierEligible() && boostEligible();
	}

	private boolean carrierEligible() {
		return isFlying() && bPlayer != null && player.isOnline() && !player.isDead()
				&& (comboCarrier || bPlayer.canBendIgnoreBindsCooldowns(this));
	}

	private boolean boostEligible() {
		return boostOwner != null && !boostOwner.isRemoved() && getRunningTicks() <= boostUntilTick
				&& bPlayer.canBendIgnoreBindsCooldowns(boostOwner);
	}

	public void releaseCombo(FireAbility combo) {
		if (boostOwner != combo) return;
		boostOwner = null;
		wakeAfterBoostMove = null;
		if (comboCarrier) remove();
	}

	@Override
	public void progress() {
		if (!carrierEligible()) {
			remove();
			return;
		}
		if (boostOwner != null && !boostEligible()) releaseCombo(boostOwner);
		if (isRemoved()) return;
		final long elapsed = getRunningTicks() - flightStartTick;
		final long durationTicks = CastTiming.ticksFromMillis(duration);
		double thrust = boostSpeed;
		if (boostOwner == null) {
			if (comboCarrier || elapsed > durationTicks && (!bPlayer.isAvatarState() || !avatarStateToggled)) {
				remove();
				return;
			}
			thrust = speed;
		}
		Vector velocity = velocity(thrust);
		if (!canTravel(this, player, velocity) || boostOwner != null && !canTravel(boostOwner, player, velocity)) {
			remove();
			return;
		}
		final Runnable wake = wakeAfterBoostMove;
		final FireAbility owner = boostOwner;
		if (!applyMotion(velocity, owner)) {
			if (!isRemoved() && boostOwner == owner) {
				if (owner != null && !boostEligible()) releaseCombo(owner);
				else remove();
			}
			return;
		}
		player.setFallDistance(0);
		Location at = player.getLocation();
		if (reactAt(at)) return;
		if (ticks++ % 8 == 0) playFirebendingSound(at);
		if (verticalThrust) {
			Location plume = at.clone().subtract(0, .35, 0);
			if (BlockSource.loaded(plume) && plume.getBlock().isPassable() && !plume.getBlock().isLiquid()
					&& !GeneralMethods.isRegionProtectedFromBuild(this, plume)) {
				playFirebendingParticles(plume, 10, .075, .19, .075);
			} else {
				playFirebendingParticles(at, 10, .075, .06, .075);
			}
		} else {
			playFirebendingParticles(at, 10, .3, .3, .3);
		}
		emitFirebendingLight(at);
		if (wake != null && hasCombo(owner)) {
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
		verticalThrust = boostOwner == null && !comboCarrier
				&& look.getY() >= (verticalThrust ? VERTICAL_EXIT : VERTICAL_ENTER);
		double magnitude = Math.clamp(strength, 0, 3);
		return verticalThrust ? new Vector(0, magnitude, 0) : look.multiply(magnitude);
	}

	static boolean canTravel(FireAbility ability, Player player, Vector velocity) {
		Location feet = player.getLocation();
		var world = feet.getWorld();
		if (!Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() < .000001 || velocity.lengthSquared() > 25
				|| world == null || feet.getBlockY() < world.getMinHeight() || feet.getBlockY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(feet.getBlockX() >> 4, feet.getBlockZ() >> 4)
				|| isWater(feet.getBlock().getBlockData()) || GeneralMethods.isRegionProtectedFromBuild(ability, feet)) return false;
		var body = player.getBoundingBox();
		int steps = (int) Math.ceil(velocity.length() / .2);
		for (int step = 1; step <= steps; step++) {
			Vector offset = velocity.clone().multiply(step / (double) steps);
			Location at = feet.clone().add(offset);
			if (!world.getWorldBorder().isInside(at) || GeneralMethods.isRegionProtectedFromBuild(ability, at)) return false;
			var box = body.clone().shift(offset);
			if (box.getMinY() < world.getMinHeight() || box.getMaxY() > world.getMaxHeight()) return false;
			for (int x = (int) Math.floor(box.getMinX()); x < box.getMaxX(); x++) {
				for (int z = (int) Math.floor(box.getMinZ()); z < box.getMaxZ(); z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = Math.max(world.getMinHeight(), (int) Math.floor(box.getMinY()) - 1); y < box.getMaxY(); y++) {
						var block = world.getBlockAt(x, y, z);
						if (block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))
							|| y + 1 > box.getMinY() && isWater(block.getBlockData())) return false;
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
		if (owner != null && !owner.isRemoved()) owner.remove();
		if (!flightStarted) return;
		flightStarted = false;
		if (previousGlidingState != null) player.setGliding(previousGlidingState);
		flightHandler.removeInstance(player, getName());
		player.setFallDistance(0);
		if (!comboCarrier) bPlayer.addCooldown(this);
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
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
		final long elapsedMillis = System.currentTimeMillis() - Math.max(0L, time);
		this.flightStartTick = getRunningTicks() - elapsedMillis / 50;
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
