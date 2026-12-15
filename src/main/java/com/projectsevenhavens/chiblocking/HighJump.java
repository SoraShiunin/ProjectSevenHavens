package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.World;
import com.projectsevenhavens.ability.util.Stamina;
import org.bukkit.entity.Player;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip;

public class HighJump extends ChiAbility {

	@Attribute(Attribute.HEIGHT)
	private int height;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private boolean airborne, usedAirJump, launching;
	private boolean sharedCooldown;
	private World castWorld;
	private long firstLaunchTick = -1;
	private long lastLaunchTick = -1;

	public HighJump(final Player player) {
		this(player, false);
	}

	public HighJump(final Player player, boolean sneak) {
		super(player);
		if (bPlayer == null) return;
        HighJump active = getAbility(player, HighJump.class);
        if (active != null && active.refreshSession(getCurrentTick())) {
            if (bPlayer.canBendIgnoreCooldowns(active)) active.launch(sneak);
            return;
        }
        if (!bPlayer.canBend(this)) return;
		castWorld = player.getWorld();
		height = getConfig().getInt("Abilities.Chi.HighJump.Height");
		cooldown = getConfig().getLong("Abilities.Chi.HighJump.Cooldown");
		sharedCooldown = getConfig().getBoolean("Abilities.Chi.HighJump.SharedCooldown", true);
		start(false);
		if (isStarted() && !isRemoved() && !launch(sneak) && !isRemoved()) remove();
	}

	private boolean launch(boolean sneak) {
        if (launching) return false;
        launching = true;
        try {
            return attempt(sneak);
        } finally {
            launching = false;
        }
    }

    private boolean attempt(boolean sneak) {
        long now = getCurrentTick();
		if (!refreshSession(now)) return false;
		boolean ground = player.isOnGround();
		boolean chained = firstLaunchTick >= 0 && now - firstLaunchTick <= 600;
		if ((chained && now - lastLaunchTick < 4) || (!ground && (!sneak || usedAirJump))) return false;
		String next;
		if (sneak) next = ground ? "Evade" : "AirJump";
		else next = player.isSprinting() ? "Lunge" : "Jump";
		String key = sharedCooldown ? getName() : getName() + "." + next;
		String path = "Abilities.Chi.HighJump." + next;
		// A shared recovery blocks new maneuvers, but not the one follow-up of this live jump.
        boolean followUp = chained && !ground && sneak;
        if (!getConfig().getBoolean(path + ".Enabled", true) || bPlayer.isOnCooldown(key) && !(sharedCooldown && followUp)) return false;
		Location origin = player.getLocation();
		Vector motion = new Vector();
		if (next.equals("Lunge") || next.equals("Evade")) {
			// Both horizontal maneuvers use the reference's power scaling.
			double distance = Math.clamp(AvatarState.referenceValue(bPlayer, "Power",
					getConfig().getDouble(path + ".Distance", 1)), 0, 3);
			Location facing = origin.clone();
			facing.setPitch(0);
			motion = facing.getDirection();
			motion.multiply(next.equals("Evade") ? -distance : distance);
		}
		double vertical = getConfig().isSet(path + ".Height")
				? AvatarState.referenceValue(bPlayer, "Height", getConfig().getDouble(path + ".Height")) : height;
		motion.setY(Math.clamp(vertical, 0, 2.5));
		if (!allowsLaunch(origin, motion)) return false;
		if (!GeneralMethods.tryDirectMotion(this, player, motion, (affected, velocity) ->
                affected == player && allowsLaunch(origin, velocity) && bPlayer.canBendIgnoreCooldowns(this)
                && player.isOnGround() == ground && (!bPlayer.isOnCooldown(key) || sharedCooldown && followUp)
                && (chained ? Stamina.spendForAction(this, "FollowUp") : Stamina.spend(this, false)))) return false;
		if (!ground) usedAirJump = true;
		airborne |= !ground;
		if (!chained) firstLaunchTick = now;
		lastLaunchTick = now;
		long delay = getConfig().isSet(path + ".Cooldown")
				? (long) AvatarState.referenceValue(bPlayer, "Cooldown", getConfig().getLong(path + ".Cooldown")) : cooldown;
        if (delay > bPlayer.getCooldown(key) - System.currentTimeMillis()) bPlayer.addCooldown(key, delay);
		if (isRemoved() || player.getWorld() != castWorld || player.isDead() || !player.isOnline()) return true;
        if (!chained) ChatUtil.castStarted(this);
        if (getConfig().getBoolean("Abilities.Chi.HighJump.Particles", true)) {
			castWorld.spawnParticle(org.bukkit.Particle.CLOUD, origin, 12, .3, .3, .3, 0);
			castWorld.spawnParticle(org.bukkit.Particle.CRIT, origin, 8, .3, .3, .3, 0);
		}
		WaterArmsWhip whip = WaterArmsWhip.getGrabbedEntities().get(player);
		if (whip != null) whip.setGrabbed(false);
		return true;
	}

	private boolean allowsLaunch(Location origin, Vector velocity) {
		if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| !Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() < 1e-8 || origin.distanceSquared(player.getLocation()) >= .000001) return false;
		Location end = origin.clone().add(velocity);
		return castWorld.isChunkLoaded(end.getBlockX() >> 4, end.getBlockZ() >> 4)
				&& end.getBlockY() >= castWorld.getMinHeight() && end.getBlockY() < castWorld.getMaxHeight()
				&& castWorld.getWorldBorder().isInside(end)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, origin)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, end)
				&& !isRemoved() && player.getWorld() == castWorld && origin.distanceSquared(player.getLocation()) < .000001
				&& AirMovementRoute.clear(this, player.getEyeLocation(), velocity, .3)
                && AirMovementRoute.clear(this, origin.clone().add(0, .301, 0), velocity, .3)
                && !isRemoved() && player.getWorld() == castWorld && origin.distanceSquared(player.getLocation()) < .000001;
	}

	private boolean refreshSession(long now) {
		if (isRemoved()) return false;
		boolean ground = player.isOnGround();
		// Once the extra jump is spent, keep its lock until landing even on a very long fall.
		if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| (firstLaunchTick >= 0 && !usedAirJump && now - firstLaunchTick > 600)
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
