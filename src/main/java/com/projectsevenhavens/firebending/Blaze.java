package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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

		this.speed = BloodRules.fire_blaze_angle(getConfig().getDouble("Abilities.Fire.Blaze.ArcStep", BloodTuning.Read_Fire_Blaze_ArcStep), false);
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
		return com.projectsevenhavens.util.BloodCatalog.Blaze.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Blaze.isHarmlessAbility;
	}

}
