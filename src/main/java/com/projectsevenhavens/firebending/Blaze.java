package com.projectsevenhavens.firebending;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.attribute.Attribute;

public class Blaze extends BlazeCast {

	@Attribute("Arc") @DayNightFactor
	private int arc;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;

	public Blaze(final Player player) {
		super(player, "BlazeArc");

		this.speed = Math.max(0.25, Math.min(180, getConfig().getDouble("Abilities.Fire.Blaze.ArcStep", 2)));
		this.cooldown = getConfig().getLong("Abilities.Fire.Blaze.Cooldown");
		this.arc = getConfig().getInt("Abilities.Fire.Blaze.Arc");
		this.range = getConfig().getDouble("Abilities.Fire.Blaze.Range");

		final int halfAngle = Math.max(0, Math.min(180, this.arc));
		if (player != null) open(player.getLocation(), -halfAngle, halfAngle + 1e-8, this.speed);
	}

	@Override
	public double getRange() {
		return this.range;
	}

	@Override
	public String getName() {
		return "Blaze";
	}

	@Override
	public void progress() {}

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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

}
