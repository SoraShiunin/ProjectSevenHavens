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

public class FireJet extends FireAbility {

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
	private long boostUntilTick;

	public FireJet(final Player player) {
		this(player, false);
	}

	private FireJet(Player player, boolean comboCarrier) {
		super(player);
		this.comboCarrier = comboCarrier;
		if (bPlayer == null) return;
		FireJet active = getAbility(player, FireJet.class);
		if (active != null) {
			if (!comboCarrier && !active.comboCarrier && active.flightStarted) active.cancelAfterComboInput();
			return;
		}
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
			start();
			if (isStarted() && !isRemoved()) launch(velocity);
		}
	}

	private void cancelAfterComboInput() {
		// The combo manager queues a matching JetBlast/JetBlaze before this swing reaches us.
		FireAbility existingBoost = boostOwner;
		org.bukkit.Bukkit.getScheduler().runTaskLater(com.projectsevenhavens.ProjectSevenHavens.plugin, () -> {
			if (!isRemoved() && getAbility(player, FireJet.class) == this
					&& (boostOwner == null || boostOwner == existingBoost)) remove();
		}, 1L);
	}

	/** Shares an existing jet or prepares a temporary carrier whose only cost is the combo. */
	boolean canYieldToSki() { return flightStarted && boostOwner == null; }

    public static FireJet claimCombo(FireAbility combo, double speed, long duration) {
		Player player = combo.getPlayer();
        if (hasAbility(player, FireSki.class)) return null;
		FireJet carrier = getAbility(player, FireJet.class);
		if (carrier != null && (carrier.boostOwner != null || !carrier.carrierEligible())) return null;
		Vector velocity = player.getEyeLocation().getDirection().multiply(Math.clamp(speed, 0, 3));
		if (!canTravel(combo, player, velocity)) return null;

		boolean created = carrier == null;
		if (created) {
			carrier = new FireJet(player, true);
			if (!carrier.isStarted() || carrier.isRemoved()) return null;
		}
		if (!canTravel(carrier, player, velocity) || !Stamina.spend(combo, false)) {
			if (created) carrier.remove();
			return null;
		}
		carrier.boostOwner = combo;
		carrier.boostSpeed = speed;
		carrier.boostUntilTick = carrier.getRunningTicks() + CastTiming.ticksFromMillis(Math.clamp(duration, 50, 60000));
		if (created) carrier.launch(velocity);
		return carrier;
	}

	private void launch(Vector velocity) {
		AirSpout spout = getAbility(player, AirSpout.class);
		if (spout != null) spout.remove();
		time = System.currentTimeMillis();
		flightStartTick = getRunningTicks();
		flightWorld = player.getWorld();
		flightHandler.createInstance(player, getName());
		player.setAllowFlight(true);
		flightStarted = true;
		if (showGliding) {
			previousGlidingState = player.isGliding();
			player.setGliding(true);
		}
		GeneralMethods.setVelocity(this, player, velocity);
	}

	public boolean hasCombo(FireAbility combo) {
		return boostOwner == combo && carrierEligible() && boostEligible();
	}

	private boolean carrierEligible() {
		return flightStarted && !isRemoved() && bPlayer != null && player.isOnline() && !player.isDead()
				&& player.getWorld() == flightWorld && (comboCarrier || bPlayer.canBendIgnoreBindsCooldowns(this));
	}

	private boolean boostEligible() {
		return boostOwner != null && !boostOwner.isRemoved() && getRunningTicks() < boostUntilTick
				&& bPlayer.canBendIgnoreBindsCooldowns(boostOwner);
	}

	public void releaseCombo(FireAbility combo) {
		if (boostOwner != combo) return;
		boostOwner = null;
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
			if (comboCarrier || elapsed >= durationTicks && (!bPlayer.isAvatarState() || !avatarStateToggled)) {
				remove();
				return;
			}
			double ageFraction = Math.max(0, elapsed) / (double) durationTicks;
			thrust = speed * Math.max(.5, 1 - ageFraction / 2);
		}
		Vector velocity = velocity(thrust);
		if (!canTravel(this, player, velocity) || boostOwner != null && !canTravel(boostOwner, player, velocity)) {
			remove();
			return;
		}
		GeneralMethods.setVelocity(this, player, velocity);
		player.setFallDistance(0);
		Location at = player.getLocation();
		if (ticks++ % 8 == 0) playFirebendingSound(at);
		playFirebendingParticles(at, 10, .3, .3, .3);
		emitFirebendingLight(at);
	}

	private Vector velocity(double strength) {
		return player.getEyeLocation().getDirection().multiply(Math.clamp(strength, 0, 3));
	}

	static boolean canTravel(FireAbility ability, Player player, Vector velocity) {
		Location feet = player.getLocation();
		if (!Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() < .000001
				|| isWater(feet.getBlock().getBlockData()) || GeneralMethods.isRegionProtectedFromBuild(ability, feet)) return false;
		var world = feet.getWorld();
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
					for (int y = (int) Math.floor(box.getMinY()); y < box.getMaxY(); y++) {
						var block = world.getBlockAt(x, y, z);
						if ((!block.isPassable() && block.getBoundingBox().overlaps(box)) || isWater(block.getBlockData())) return false;
					}
				}
			}
		}
		return true;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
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

}
