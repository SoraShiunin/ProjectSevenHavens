package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import com.projectsevenhavens.ability.util.Stamina;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip;

public class HighJump extends ChiAbility {

	@Attribute(Attribute.HEIGHT)
	private int height;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private boolean airborne, usedAirJump;
	private boolean sharedCooldown;
	private int lastLaunch;

	public HighJump(final Player player) {
		this(player, false);
	}

	public HighJump(final Player player, boolean sneak) {
		super(player);
		if (bPlayer == null || !this.bPlayer.canBend(this)) return;
		HighJump active = getAbility(player, HighJump.class);
		if (active != null) {
			active.launch(sneak, false);
			return;
		}
		height = getConfig().getInt("Abilities.Chi.HighJump.Height");
		cooldown = getConfig().getLong("Abilities.Chi.HighJump.Cooldown");
		sharedCooldown = getConfig().getBoolean("Abilities.Chi.HighJump.SharedCooldown", true);
		start(false);
		if (isStarted() && !isRemoved() && !launch(sneak, true)) remove();
	}

	private boolean obstructed(Location origin, Vector motion) {
		int steps = (int) Math.ceil(motion.length() / .2);
		var world = origin.getWorld();
		for (int step = 1; step <= steps; step++) {
			Vector point = origin.toVector().add(motion.clone().multiply((double) step / steps));
			BoundingBox sweep = BoundingBox.of(point, .3, .3, .3);
			for (int x = getBlockCoordinate(sweep.getMinX()); x <= sweep.getMaxX(); x++) {
				for (int z = getBlockCoordinate(sweep.getMinZ()); z <= sweep.getMaxZ(); z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return true;
					for (int y = getBlockCoordinate(sweep.getMinY()); y <= sweep.getMaxY(); y++) {
						if (y < world.getMinHeight() || y >= world.getMaxHeight()) return true;
						var block = world.getBlockAt(x, y, z);
						if (!block.isPassable() && block.getBoundingBox().overlaps(sweep)) return true;
					}
				}
			}
		}
		return false;
	}

	private static int getBlockCoordinate(double value) {
		return (int) Math.floor(value);
	}

	private boolean launch(boolean sneak, boolean first) {
		boolean ground = player.isOnGround();
		if (!sharedCooldown && (!first && player.getTicksLived() - lastLaunch < 4
				|| !ground && (!sneak || usedAirJump))) return false;
		String next;
		if (sneak) next = ground ? "Evade" : "AirJump";
		else next = player.isSprinting() ? "Lunge" : "Jump";
		String key = sharedCooldown ? getName() : getName() + "." + next;
		String path = "Abilities.Chi.HighJump." + next;
		if (!getConfig().getBoolean(path + ".Enabled", true) || bPlayer.isOnCooldown(key)) return false;
		Vector motion = sharedCooldown ? player.getVelocity() : new Vector();
		if (next.equals("Lunge") || next.equals("Evade")) {
			double distance = Math.clamp(getConfig().getDouble(path + ".Distance", 1), 0, 3);
			motion = player.getLocation().getDirection();
			if (!sharedCooldown) {
				motion.setY(0);
				if (motion.lengthSquared() > .000001) motion.normalize();
			}
			motion.multiply(next.equals("Evade") ? -distance : distance);
		}
		motion.setY(Math.clamp(getConfig().getDouble(path + ".Height", height), 0, 2.5));
		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation().add(motion))
				|| obstructed(player.getEyeLocation(), motion) || obstructed(player.getLocation().add(0, .2, 0), motion)) return false;
		if (!(first || sharedCooldown ? Stamina.spend(this, false) : Stamina.spendForAction(this, "FollowUp"))) return false;
		if (!ground) usedAirJump = true;
		airborne |= !ground;
		lastLaunch = player.getTicksLived();
		bPlayer.addCooldown(key, getConfig().getLong(path + ".Cooldown", cooldown));
		if (getConfig().getBoolean("Abilities.Chi.HighJump.Particles", true)) {
			player.getWorld().spawnParticle(org.bukkit.Particle.CRIT, player.getLocation(), 20, .5, 1, .5, .5);
			player.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, player.getLocation(), 30, .5, 1, .5, .002);
		}
		GeneralMethods.setVelocity(this, player, motion);
		WaterArmsWhip whip = WaterArmsWhip.getGrabbedEntities().get(player);
		if (whip != null) whip.setGrabbed(false);
		return true;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || (player.isOnGround() && (airborne || player.getTicksLived() - lastLaunch > 6))) {
			remove();
		} else if (!player.isOnGround()) {
			airborne = true;
		}
	}

	@Override
	public String getName() {
		return "HighJump";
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
		return true;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
