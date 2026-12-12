package com.projectsevenhavens.firebending;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;

public class Blaze extends FireAbility {

	@Attribute("Arc") @DayNightFactor
	private int arc;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;

	public Blaze(final Player player) {
		super(player);

		this.speed = Math.max(0.25, Math.min(180, getConfig().getDouble("Abilities.Fire.Blaze.ArcStep", 2)));
		this.cooldown = getConfig().getLong("Abilities.Fire.Blaze.Cooldown");
		this.arc = getConfig().getInt("Abilities.Fire.Blaze.Arc");
		this.range = getConfig().getDouble("Abilities.Fire.Blaze.Range");

		if (bPlayer == null || !this.bPlayer.canBend(this) || this.bPlayer.isOnCooldown("BlazeArc")) {
			return;
		}

		//this.range = this.getDayFactor(this.range);
		//this.range = AvatarState.getValue(this.range, player);
		//this.arc = (int) this.getDayFactor(this.arc);
		final Location location = player.getLocation();

		var branches = new java.util.ArrayList<Vector>();
		final int halfAngle = Math.max(0, Math.min(180, this.arc));
		for (int branch = 0; branch < 180 && branch * this.speed <= 2 * halfAngle; branch++) {
			final double angle = Math.toRadians(-halfAngle + branch * this.speed);
			final Vector direction = player.getEyeLocation().getDirection().clone();
			double x, z, vx, vz;

			x = direction.getX();
			z = direction.getZ();

			vx = x * Math.cos(angle) - z * Math.sin(angle);
			vz = x * Math.sin(angle) + z * Math.cos(angle);

			direction.setX(vx);
			direction.setZ(vz);

			if (BlazeArc.canStartBranch(location, direction, this)) branches.add(direction);
		}

		if (branches.isEmpty()) return;
        this.start();
        if (!isStarted() || isRemoved()) return;
        for (Vector direction : branches) new BlazeArc(player, location, direction, this.range);
		this.bPlayer.addCooldown("BlazeArc", this.cooldown);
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
