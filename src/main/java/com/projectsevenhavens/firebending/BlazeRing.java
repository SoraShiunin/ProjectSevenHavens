package com.projectsevenhavens.firebending;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;

public class BlazeRing extends FireAbility {

	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double angleIncrement;
	private Location location;

	public BlazeRing(final Player player) {
		super(player);

		this.range = getConfig().getDouble("Abilities.Fire.Blaze.Ring.Range");
		this.angleIncrement = Math.max(2, Math.min(180, getConfig().getDouble("Abilities.Fire.Blaze.Ring.Angle", 10)));
		this.cooldown = getConfig().getLong("Abilities.Fire.Blaze.Ring.Cooldown");
		this.location = player.getLocation();

		if (bPlayer == null || !this.bPlayer.canBend(this) || this.bPlayer.isOnCooldown("BlazeRing")) {
			return;
		}

		var branches = new java.util.ArrayList<Vector>();
		for (double degrees = 0; degrees < 360; degrees += this.angleIncrement) {
			final double angle = Math.toRadians(degrees);
			final Vector direction = player.getEyeLocation().getDirection().clone();
			double x, z, vx, vz;

			x = direction.getX();
			z = direction.getZ();

			vx = x * Math.cos(angle) - z * Math.sin(angle);
			vz = x * Math.sin(angle) + z * Math.cos(angle);

			direction.setX(vx);
			direction.setZ(vz);

			if (BlazeArc.canStartBranch(this.location, direction, this)) branches.add(direction);
		}

		if (branches.isEmpty()) return;
        this.start();
        if (!isStarted() || isRemoved()) return;
        for (Vector direction : branches) new BlazeArc(player, this.location, direction, this.range);
		this.bPlayer.addCooldown("BlazeRing", this.cooldown);
		this.remove();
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
