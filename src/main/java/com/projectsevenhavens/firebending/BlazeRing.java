package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
		this.angleIncrement = BloodRules.fire_blaze_angle(getConfig().getDouble("Abilities.Fire.Blaze.Ring.Angle", BloodTuning.Read_Fire_Blaze_Ring_Angle), true);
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
		return com.projectsevenhavens.util.BloodCatalog.BlazeRing.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.BlazeRing.isHarmlessAbility;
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
