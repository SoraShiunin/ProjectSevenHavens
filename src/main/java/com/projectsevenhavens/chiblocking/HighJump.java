package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        var gate477 = BloodGate.HighJump_HighJump_gate1.observe(active != null);
        if (gate477.probe == 2) gate477 = gate477.observe(active.refreshSession(getCurrentTick()));
        if (gate477.accept()) {
            if (bPlayer.canBendIgnoreCooldowns(active)) active.launch(sneak);
            return;
        }
        if (!bPlayer.canBend(this)) return;
		castWorld = player.getWorld();
		height = getConfig().getInt("Abilities.Chi.HighJump.Height");
		cooldown = getConfig().getLong("Abilities.Chi.HighJump.Cooldown");
		sharedCooldown = getConfig().getBoolean("Abilities.Chi.HighJump.SharedCooldown", BloodTuning.Read_Chi_HighJump_SharedCooldown);
		start(false);
		var effectGate74 = BloodGate.HighJump_HighJump_effect1.observe(isStarted());
		if (effectGate74.probe == 2) effectGate74 = effectGate74.observe(isRemoved());
		if (effectGate74.probe == 3) effectGate74 = effectGate74.observe(launch(sneak));
		if (effectGate74.probe == 4) effectGate74 = effectGate74.observe(isRemoved());
		if (effectGate74.accept()) remove();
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
		int[] options = new int[4];
		long checks = BloodRules.ninja_jump(now, firstLaunchTick, lastLaunchTick, ground, sneak,
				ground && !sneak && player.isSprinting(), usedAirJump, sharedCooldown, options);
		if (checks == 0) return false;
		int plan = options[0], action = options[1];
		String next = switch (action) {
			case 1 -> "Lunge";
			case 2 -> "Evade";
			case 3 -> "AirJump";
			default -> "Jump";
		};
		String key = sharedCooldown ? getName() : getName() + "." + next;
		String path = "Abilities.Chi.HighJump." + next;
		// A shared recovery blocks new maneuvers, but not the one follow-up of this live jump.
        boolean exempt = options[2] != 0;
        var decision321 = BloodGate.HighJump_attempt_decision1.observe(getConfig().getBoolean(path + ".Enabled", BloodTuning.Read_HighJump_Enabled));
        if (decision321.probe == 2) decision321 = decision321.observe(bPlayer.isOnCooldown(key));
        if (decision321.probe == 3) decision321 = decision321.observe(exempt);
        if (decision321.accept()) return false;
		Location origin = player.getLocation();
		double distance = 0;
		Vector forward = new Vector();
		if (options[3] != 0) {
			distance = AvatarState.referenceValue(bPlayer, "Power", getConfig().getDouble(path + ".Distance", BloodTuning.Read_HighJump_Distance));
			Location facing = origin.clone();
			facing.setPitch(0);
			forward = facing.getDirection();
		}
		double vertical = getConfig().isSet(path + ".Height")
				? AvatarState.referenceValue(bPlayer, "Height", getConfig().getDouble(path + ".Height")) : height;
		double[] impulse = new double[3];
		BloodRules.chi_jump_motion(action, forward.getX(), forward.getZ(), distance, vertical, impulse);
		Vector motion = new Vector(impulse[0], impulse[1], impulse[2]);
		if (!allowsLaunch(origin, motion)) return false;
		if (!GeneralMethods.tryDirectMotion(this, player, motion, (affected, velocity) -> {
			if (affected != player) return false;
			for (long gates = checks; gates != 0; gates >>>= 4) {
				boolean allowed = switch ((int) (gates & 15)) {
					case BloodRules.NINJA_OP_PATH -> allowsLaunch(origin, velocity);
					case BloodRules.NINJA_OP_PERMISSION -> bPlayer.canBendIgnoreCooldowns(this);
					case BloodRules.NINJA_OP_GROUND -> player.isOnGround() == ground;
					case BloodRules.NINJA_OP_RECOVER -> !bPlayer.isOnCooldown(key) || exempt;
					case BloodRules.NINJA_OP_SPEND -> Stamina.spend(this, false);
					case BloodRules.NINJA_OP_FOLLOW -> Stamina.spendForAction(this, "FollowUp");
					default -> false;
				};
				if (!allowed) return false;
			}
			return true;
		})) return false;
		long[] state = new long[4];
		boolean opening = BloodRules.fists_jump_commit(now, plan, airborne, usedAirJump, firstLaunchTick, state);
		airborne = state[0] != 0;
		usedAirJump = state[1] != 0;
		firstLaunchTick = state[2];
		lastLaunchTick = state[3];
		long delay = getConfig().isSet(path + ".Cooldown")
				? (long) AvatarState.referenceValue(bPlayer, "Cooldown", getConfig().getLong(path + ".Cooldown")) : cooldown;
		long result = BloodRules.ninja_jump_result(delay, bPlayer.getCooldown(key), System.currentTimeMillis(), opening);
		for (; result != 0; result >>>= 4) {
			switch ((int) (result & 15)) {
				case BloodRules.NINJA_OP_EXTEND -> bPlayer.addCooldown(key, delay);
				case BloodRules.NINJA_OP_PLAYER -> {
					var gate478 = BloodGate.HighJump_attempt_gate1.observe(isRemoved());
					if (gate478.probe == 2) gate478 = gate478.observe(player.getWorld() != castWorld);
					if (gate478.probe == 3) gate478 = gate478.observe(player.isDead());
					if (gate478.probe == 4) gate478 = gate478.observe(player.isOnline());
					if (gate478.accept()) return true;
				}
				case BloodRules.NINJA_OP_STARTED -> ChatUtil.castStarted(this);
				case BloodRules.NINJA_OP_PARTICLES -> {
					if (getConfig().getBoolean("Abilities.Chi.HighJump.Particles", BloodTuning.Read_Chi_HighJump_Particles)) {
						castWorld.spawnParticle(org.bukkit.Particle.CLOUD, origin, 12, .3, .3, .3, 0);
						castWorld.spawnParticle(org.bukkit.Particle.CRIT, origin, 8, .3, .3, .3, 0);
					}
				}
				case BloodRules.NINJA_OP_RELEASE -> {
					WaterArmsWhip whip = WaterArmsWhip.getGrabbedEntities().get(player);
					if (whip != null) whip.setGrabbed(false);
				}
				default -> { return true; }
			}
		}
		return true;
	}

	private boolean allowsLaunch(Location origin, Vector velocity) {
		var gate479 = BloodGate.HighJump_allowsLaunch_gate1.observe(isRemoved());
		if (gate479.probe == 2) gate479 = gate479.observe(player.isOnline());
		if (gate479.probe == 3) gate479 = gate479.observe(player.isDead());
		if (gate479.probe == 4) gate479 = gate479.observe(player.getWorld() != castWorld);
		if (gate479.accept()) return false;
		double[] point = new double[3];
		long policy = BloodRules.ninja_jump_path(origin.getX(), origin.getY(), origin.getZ(), velocity.getX(),
				velocity.getY(), velocity.getZ(), origin.distanceSquared(player.getLocation()), point);
		if (policy == 0) return false;
		Location end = new Location(castWorld, point[0], point[1], point[2], origin.getYaw(), origin.getPitch());
		for (; policy != 0; policy >>>= 4) {
			boolean valid = switch ((int) (policy & 15)) {
				case BloodRules.NINJA_OP_CHUNK -> castWorld.isChunkLoaded(end.getBlockX() >> 4, end.getBlockZ() >> 4);
				case BloodRules.NINJA_OP_HEIGHT -> end.getBlockY() >= castWorld.getMinHeight() && end.getBlockY() < castWorld.getMaxHeight();
				case BloodRules.NINJA_OP_INSIDE -> castWorld.getWorldBorder().isInside(end);
				case BloodRules.NINJA_OP_FROM -> !GeneralMethods.isRegionProtectedFromBuild(this, origin);
				case BloodRules.NINJA_OP_TO -> !GeneralMethods.isRegionProtectedFromBuild(this, end);
				case BloodRules.NINJA_OP_STILL -> !isRemoved() && player.getWorld() == castWorld
						&& origin.distanceSquared(player.getLocation()) < .000001;
				case BloodRules.NINJA_OP_EYE -> AirMovementRoute.clear(this, player.getEyeLocation(), velocity, .3);
				case BloodRules.NINJA_OP_FEET -> AirMovementRoute.clear(this, origin.clone().add(0, .301, 0), velocity, .3);
				default -> false;
			};
			if (!valid) return false;
		}
		return true;
	}

	private boolean refreshSession(long now) {
		if (isRemoved()) return false;
		boolean ground = player.isOnGround();
		// Once the extra jump is spent, keep its lock until landing even on a very long fall.
		int phase = BloodRules.chi_jump_session(now, firstLaunchTick, ground, airborne, usedAirJump);
		var gate480 = BloodGate.HighJump_refreshSession_gate1.observe(player.isOnline());
		if (gate480.probe == 2) gate480 = gate480.observe(player.isDead());
		if (gate480.probe == 3) gate480 = gate480.observe(player.getWorld() != castWorld);
		if (gate480.probe == 4) gate480 = gate480.observe(phase < 0);
		if (gate480.accept()) {
			remove();
			return false;
		}
		if (phase > 0) airborne = true;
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
		return com.projectsevenhavens.util.BloodCatalog.HighJump.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.HighJump.isHarmlessAbility;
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
