package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.World;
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
	private World castWorld;
	private long firstLaunchTick = -1;
	private long lastLaunchTick = -1;

	public HighJump(final Player player) {
		this(player, false);
	}

	public HighJump(final Player player, boolean sneak) {
		super(player);
		if (bPlayer == null || !this.bPlayer.canBend(this)) return;
		HighJump active = getAbility(player, HighJump.class);
		if (active != null && active.refreshSession(getCurrentTick())) {
			active.launch(sneak);
			return;
		}
		castWorld = player.getWorld();
		height = getConfig().getInt("Abilities.Chi.HighJump.Height");
		cooldown = getConfig().getLong("Abilities.Chi.HighJump.Cooldown");
		sharedCooldown = getConfig().getBoolean("Abilities.Chi.HighJump.SharedCooldown", true);
		start(false);
		if (isStarted() && !isRemoved() && !launch(sneak)) remove();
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

	private boolean launch(boolean sneak) {
		long now = getCurrentTick();
		if (!refreshSession(now)) return false;
		boolean ground = player.isOnGround();
		boolean chained = firstLaunchTick >= 0 && now - firstLaunchTick <= 600;
		if (!sharedCooldown && (chained && now - lastLaunchTick < 4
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
		if (!(sharedCooldown || !chained ? Stamina.spend(this, false) : Stamina.spendForAction(this, "FollowUp"))) return false;
		if (!ground) usedAirJump = true;
		airborne |= !ground;
		if (!chained) firstLaunchTick = now;
		lastLaunchTick = now;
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

	private boolean refreshSession(long now) {
		if (isRemoved()) return false;
		boolean ground = player.isOnGround();
		if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| (firstLaunchTick >= 0 && ground && (airborne || now - firstLaunchTick > 6))) {
			remove();
			return false;
		}
		if (firstLaunchTick >= 0 && !ground) airborne = true;
		return true;
	}

	@Override
	public void progress() {
		refreshSession(getCurrentTick());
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
