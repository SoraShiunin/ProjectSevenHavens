package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.ProjectileContact;

public class AirStream extends AirAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long time;
	private long firstCapture = -1;
	private boolean closed;
	private static final double RING_RADIUS = BloodTuning.Constant_AirStream_RING_RADIUS;
	private double captureRadius;
	private record Ring(Location center, Vector side, Vector up, long born) {}
	private final java.util.Deque<Ring> rings = new java.util.ArrayDeque<>();
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute("EntityCarry" + Attribute.HEIGHT)
	private double airStreamMaxEntityHeight;
	@Attribute("EntityCarry" + Attribute.DURATION)
	private double airStreamEntityCarryDuration;
	private Location origin;
	private Location currentLoc;
	private Location destination;
	private Vector direction;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;

	public AirStream(final Player player) {
		super(player);

		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		var decision220 = BloodGate.AirStream_AirStream_decision1.observe(bPlayer == null);
		if (decision220.probe == 2) decision220 = decision220.observe(player.isSneaking());
		if (decision220.probe == 3) decision220 = decision220.observe(hasAbility(player, AirStream.class));
		if (decision220.probe == 4) decision220 = decision220.observe(BloodTuning.Quota_AirStreamCasts.admit(getAbilities(AirStream.class).size()));
		if (decision220.probe == 5) decision220 = decision220.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision220.accept()) {
			return;
		}

		if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		this.range = getConfig().getDouble("Abilities.Air.AirStream.Range");
		this.speed = getConfig().getDouble("Abilities.Air.AirStream.Speed");
		this.cooldown = getConfig().getLong("Abilities.Air.AirStream.Cooldown");
		this.airStreamMaxEntityHeight = getConfig().getDouble("Abilities.Air.AirStream.EntityCarry.Height");
		this.airStreamEntityCarryDuration = getConfig().getLong("Abilities.Air.AirStream.EntityCarry.Duration");

		captureRadius = getConfig().getDouble("Abilities.Air.AirStream.CaptureRadius", BloodTuning.Read_Air_AirStream_CaptureRadius);
		origin = player.getEyeLocation();
		currentLoc = origin.clone();
		if (!allowedCarryPoint(origin)) return;
		this.start();
		var gate323 = BloodGate.AirStream_AirStream_gate1.observe(isStarted());
		if (gate323.probe == 2) gate323 = gate323.observe(isRemoved());
		if (gate323.accept()) {
			AirShield.release(player);
			if (!isRemoved()) this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public String getName() {
		return "AirStream";
	}

	@Override
	public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.AirStream.isCollidable;
	}

	@Override
	public void progress() {
		long age = getRunningTicks();
		double[] plan = new double[10];
		int capacity = BloodRules.airstream_channel(age, closed, range, speed, captureRadius, RING_RADIUS, plan);
		var decision221 = BloodGate.AirStream_progress_decision1.observe(capacity == 0);
		if (decision221.probe == 2) decision221 = decision221.observe(validChannel());
		if (decision221.probe == 3) decision221 = decision221.observe(capacity < 0);
		if (decision221.probe == 4) decision221 = decision221.observe(allowedCarryPoint(currentLoc));
		if (decision221.probe == 5) decision221 = decision221.observe(BloodRules.currents_carry_time(age, firstCapture, airStreamEntityCarryDuration));
		if (decision221.accept()) {
			remove();
			return;
		}

		destination = aimedDestination(plan[0]);
		boolean moving = BloodRules.vortexes_vector(currentLoc.getX(), currentLoc.getY(), currentLoc.getZ(),
				destination.getX(), destination.getY(), destination.getZ(), plan);
		direction = new Vector(plan[2], plan[3], plan[4]);
		if (!moving) { remove(); return; }
		Vector step = new Vector(plan[5], plan[6], plan[7]);
		Location next = currentLoc.clone().add(step);
		var decision222 = BloodGate.AirStream_progress_decision2.observe(BloodRules.currents_in_reach(next.distanceSquared(player.getLocation()), plan[0], next.getY() - origin.getY(), airStreamMaxEntityHeight));
		if (decision222.probe == 2) decision222 = decision222.observe(allowedCarryPoint(next));
		if (decision222.probe == 3) decision222 = decision222.observe(AirMovementRoute.clear(this, currentLoc, step, .05));
		if (decision222.probe == 4) decision222 = decision222.observe(AirShield.blocksAttack(this, currentLoc, next));
		if (decision222.accept()) {
			remove();
			return;
		}
		if (reactAlong(currentLoc, step)) { remove(); return; }
		Location from = currentLoc;
		currentLoc = next;

		affectedEntities.removeIf(entity -> !canCarry(entity));
		for (Entity entity : ProjectileContact.between(this, from, currentLoc, plan[8])) {
			if (affectedEntities.size() >= capacity) break;
			boolean valid = canCarry(entity);
			int capture = BloodRules.vortexes_capture(valid, valid && affectedEntities.contains(entity), firstCapture);
			if (capture != 0) {
				affectedEntities.add(entity);
				if (capture == 2) {
					firstCapture = age;
					time = System.currentTimeMillis(); // Legacy API timestamp only.
				}
			}
		}
		double[] path = new double[4 + 22 * 3];
		for (final Entity body : java.util.List.copyOf(affectedEntities)) {
			if (!canCarry(body)) continue;
			final Location feet = body.getLocation();
			int end = BloodRules.finalfunnel_pull(feet.getX(), feet.getY(), feet.getZ(),
					currentLoc.getX(), currentLoc.getY(), currentLoc.getZ(), speed, plan, path);
			if (end == 0) continue;
			final Vector impulse = new Vector(plan[0], plan[1], plan[2]);
			if (!allowedImpulse(body.getLocation(), path, end)) continue;
			final boolean applied = GeneralMethods.trySetVelocity(this, body, impulse, (target, motion) ->
					target == body && validChannel() && motion.lengthSquared() > plan[9] && canCarry(body)
							&& AirMovementRoute.permitsImpulse(this, body, motion));
			if (isRemoved()) return;
			if (applied && body instanceof LivingEntity living && canCarry(living)) living.setFallDistance(0F);
		}
		if (!closed) mist(age);
	}

	private boolean validChannel() {
		var decision223 = BloodGate.AirStream_validChannel_decision1.observe(closed);
		if (decision223.probe == 2) decision223 = decision223.observe(BloodRules.currents_channel_valid(player.isOnline(), player.isDead(), player.isSneaking(), player.getWorld() == origin.getWorld(), currentLoc.getWorld() == origin.getWorld()));
		if (decision223.probe == 3) decision223 = decision223.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		return decision223.accept();
	}

	private Location aimedDestination(double reach) {
		Location eye = GeneralMethods.getBendingEye(player);
		Vector aim = eye.getDirection();
		Location target = null;
		double nearest = 0;
		double[] sight = new double[3];
		for (Entity body : eye.getWorld().getNearbyEntities(eye, reach, reach, reach)) {
			if (!(body instanceof LivingEntity living) || living == player || !living.isValid() || living.isDead()
					|| living instanceof Player other && (other.getGameMode() == GameMode.SPECTATOR || !player.canSee(other))) continue;
			var bounds = living.getBoundingBox();
			var center = bounds.getCenter();
			double distance = BloodRules.airstream_lock(eye.getX(), eye.getY(), eye.getZ(),
					center.getX(), center.getY(), center.getZ(), aim.getX(), aim.getY(), aim.getZ(),
					reach, bounds.getWidthX(), target != null, nearest, sight);
			var gate324 = BloodGate.AirStream_aimedDestination_gate1.observe(distance < 0);
			if (gate324.probe == 2) gate324 = gate324.observe(AirMovementRoute.clear(this, eye, new Vector(sight[0], sight[1], sight[2]), .05));
			if (gate324.accept()) continue;
			nearest = distance;
			target = living.getLocation();
		}
		double[] points = new double[3 + 3 * 256];
		int end = BloodRules.vortexes_seek(target != null, target == null ? 0 : currentLoc.distanceSquared(target),
				aim.getX(), aim.getY(), aim.getZ(), reach, points);
		if (end < 0) return target;
		for (int i = 3; i < end; i += 3) {
			Location at = eye.clone().add(points[i], points[i+1], points[i+2]);
			var gate325 = BloodGate.AirStream_aimedDestination_gate2.observe(allowedCarryPoint(at));
			if (gate325.probe == 2) gate325 = gate325.observe(at.getBlock().getType().isSolid());
			if (gate325.probe == 3) gate325 = gate325.observe(at.getBlock().isLiquid());
			if (gate325.accept()) return at;
		}
		return eye.add(points[0], points[1], points[2]);
	}

	private static final double[] RING_TRIG = ringTrig();

	private static double[] ringTrig() {
		double[] table = new double[18];
		for (int i = 0; i < table.length; i += 2) {
			double angle = Math.toRadians(-180 + i / 2 * 45);
			table[i] = Math.cos(angle);
			table[i + 1] = Math.sin(angle);
		}
		return table;
	}

	private void mist(long age) {
		double[] basis = new double[6];
		long oldest = BloodRules.currents_ring(age, direction.getX(), direction.getY(), direction.getZ(), basis);
		rings.addLast(new Ring(currentLoc.clone(), new Vector(basis[0], basis[1], basis[2]),
				new Vector(basis[3], basis[4], basis[5]), age));
		while (!rings.isEmpty() && rings.getFirst().born() < oldest) rings.removeFirst();
		int count = rings.size();
		long[] born = new long[count];
		double[] frames = new double[count * 9];
		int index = 0, frame = 0;
		for (Ring ring : rings) {
			born[index++] = ring.born();
			frames[frame++] = ring.center().getX();
			frames[frame++] = ring.center().getY();
			frames[frame++] = ring.center().getZ();
			frames[frame++] = ring.side().getX();
			frames[frame++] = ring.side().getY();
			frames[frame++] = ring.side().getZ();
			frames[frame++] = ring.up().getX();
			frames[frame++] = ring.up().getY();
			frames[frame++] = ring.up().getZ();
		}
		int[] ends = new int[count];
		double[] points = new double[27 * count];
		BloodRules.vortexes_mist(age, RING_RADIUS, born, frames, RING_TRIG, ends, points);
		index = 0;
		int i = 0;
		for (Ring ring : rings) {
			Location center = ring.center();
			int end = ends[index++];
			for (; i < end; i += 3) {
				Location point = center.clone();
				point.setX(points[i]);
				point.setY(points[i + 1]);
				point.setZ(points[i + 2]);
				if (allowedCarryPoint(point)) playAirbendingParticles(point, 1, 0F, 0F, 0F);
			}
		}
	}

	private boolean canCarry(final Entity entity) {
		if (entity == player || entity.hasMetadata("BendingImmunity") || !entity.isValid() || entity.isDead() || entity.getWorld() != player.getWorld()
				|| !BloodRules.currents_body(entity.getLocation().distanceSquared(player.getLocation()),
					entity.isInsideVehicle(), !entity.getPassengers().isEmpty(),
					entity instanceof org.bukkit.entity.Display, entity instanceof org.bukkit.entity.Interaction)
				|| !allowedCarryPoint(entity.getLocation())) return false;
		return switch (BloodRules.airstream_kind(entity instanceof LivingEntity,
				entity instanceof Player target && target.getGameMode() == GameMode.SPECTATOR,
				entity instanceof Projectile, false, false)) {
			case BloodRules.AIRSTREAM_OP_LIVING ->
					com.projectsevenhavens.airbending.AirWallImpact.allowed(this, (LivingEntity) entity);
			case BloodRules.AIRSTREAM_OP_MISSILE ->
					com.projectsevenhavens.airbending.AirWallImpact.opposingProjectile(this, (Projectile) entity);
			case BloodRules.AIRSTREAM_OP_LOOSE -> true;
			default -> false;
		};
	}

	private boolean allowedImpulse(final Location from, final Vector motion) {
		// Pull is capped at four blocks per tick (plus a rounding sample).
		double[] path = new double[4 + 22 * 3];
		int end = BloodRules.vortexes_route(0, 0, 0, motion.getX(), motion.getY(), motion.getZ(), path);
		return allowedImpulse(from, path, end);
	}

	private boolean allowedImpulse(final Location from, final double[] path, int end) {
		if (end < 0) return false;
		for (int i = 4; i < end; i += 3) {
			if (!allowedCarryPoint(from.clone().add(path[i], path[i+1], path[i+2]))) return false;
		}
		return true;
	}

	private boolean allowedCarryPoint(final Location point) {
		final var world = point.getWorld();
		var decision224 = BloodGate.AirStream_allowedCarryPoint_decision1.observe(world == player.getWorld());
		if (decision224.probe == 2) decision224 = decision224.observe(point.getBlockY() >= world.getMinHeight());
		if (decision224.probe == 3) decision224 = decision224.observe(point.getBlockY() < world.getMaxHeight());
		if (decision224.probe == 4) decision224 = decision224.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
		if (decision224.probe == 5) decision224 = decision224.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
		return decision224.accept();
	}
	public static void stop(Player player) {
		for (var stream : java.util.List.copyOf(getAbilities(player, AirStream.class))) stream.remove();
	}

	@Override
	public void remove() {
		if (closed) return;
		closed = true;
		rings.clear();
		affectedEntities.clear();
		try {
			for (final BukkitRunnable task : this.tasks) task.cancel();
			tasks.clear();
		} finally {
			super.remove();
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirStream.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirStream.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public Location getLocation() {
		return this.currentLoc;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new AirStream(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Air.AirStream.Combination"));
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Location getCurrentLoc() {
		return this.currentLoc;
	}

	public void setCurrentLoc(final Location currentLoc) {
		this.currentLoc = currentLoc;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
		firstCapture = BloodRules.currents_capture_tick(time, time <= 0 ? 0 : getRunningTicks(), System.currentTimeMillis());
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getAirStreamMaxEntityHeight() {
		return this.airStreamMaxEntityHeight;
	}

	public void setAirStreamMaxEntityHeight(final double airStreamMaxEntityHeight) {
		this.airStreamMaxEntityHeight = airStreamMaxEntityHeight;
	}

	public double getAirStreamEntityCarryDuration() {
		return this.airStreamEntityCarryDuration;
	}

	public void setAirStreamEntityCarryDuration(final double airStreamEntityCarryDuration) {
		this.airStreamEntityCarryDuration = airStreamEntityCarryDuration;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public void setTasks(final ArrayList<BukkitRunnable> tasks) {
		this.tasks = tasks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
