package com.projectsevenhavens.firebending;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.attribute.Attribute;

public class BlazeRing extends BlazeCast {

	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double angleIncrement;
	private Location location;

	public BlazeRing(final Player player) {
		super(player, "BlazeRing");

		this.range = getConfig().getDouble("Abilities.Fire.Blaze.Ring.Range");
		this.angleIncrement = Math.max(2, Math.min(180, getConfig().getDouble("Abilities.Fire.Blaze.Ring.Angle", 10)));
		this.cooldown = getConfig().getLong("Abilities.Fire.Blaze.Ring.Cooldown");
		if (player == null) return;
		this.location = player.getLocation();
		open(this.location, 0, 360, this.angleIncrement);
	}

	@Override
	public String getName() {
		return "Blaze";
	}

	@Override
	public void progress() {}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public double getRange() {
		return this.range;
	}

	public void setRange(final int range) {
		this.range = range;
	}

	public double getAngleIncrement() {
		return this.angleIncrement;
	}

	public void setAngleIncrement(final double angleIncrement) {
		this.angleIncrement = angleIncrement;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
