package com.projectsevenhavens.firebending.lightning;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreeperPowerEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FootRestraint;

public class Lightning extends LightningAbility implements Conduction.Receiver {

	public enum State {
		START, STRIKE, MAINBOLT, CHAIN
	}

	private static final int POINT_GENERATION = 5;

	@Attribute("Charged")
	private boolean charged;
	private boolean hitWater;
	private boolean hitIce;
	private boolean hitCopper;
	private boolean selfHitWater;
	private boolean selfHitClose;
	private boolean allowOnFireJet;
	private boolean transformMobs;
	private boolean chargeCreeper;
	private boolean chainLightningRods;
	@Attribute("ArcOnIce")
	private boolean arcOnIce;
	@Attribute("ArcOnCopper")
	private boolean arcOnCopper;
	private int waterArcs;
	@Attribute("MaxCopperArcs")
	private int maxCopperArcs;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private double chargeTime;
	@Attribute("SubArcChance")
	private double subArcChance;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute("MaxChainArcs")
	private double maxChainArcs;
	@Attribute("Chain" + Attribute.RANGE) @DayNightFactor
	private double chainRange;
	@Attribute("WaterArc" + Attribute.RANGE) @DayNightFactor
	private double waterArcRange;
	@Attribute("Conductivity" + Attribute.RANGE) @DayNightFactor
	private double conductivityRange;
	@Attribute("ChainArcChance")
	private double chainArcChance;
	@Attribute("StunChance")
	private double stunChance;
	@Attribute("Stun" + Attribute.DURATION)
	private double stunDuration;
	@Attribute("MaxArcAngle")
	private double maxArcAngle;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private State state;
	private Location origin;
    private Location visualOrigin;
	private Location destination;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<Arc> arcs;
	private ArrayList<BukkitRunnable> tasks;
	private ArrayList<Location> locations;
	private static final double TRAVEL_SPEED = 1.5;
	static final double ARC_RADIUS = .3;
	private static final int MAX_ARCS = 32;
	private static final int MAX_SAMPLES = 4096;
	private static final int VISUAL_FRAMES = 6;
	// A 1.25-block center-to-center radius includes only these faces, in x/y/z scan order.
	private static final List<BlockFace> ROD_NEIGHBORS = List.of(BlockFace.WEST, BlockFace.DOWN,
			BlockFace.NORTH, BlockFace.SOUTH, BlockFace.UP, BlockFace.EAST);
	private final ArrayList<Sample> samples = new ArrayList<>();
	private final Set<UUID> struck = new HashSet<>();
	private final Set<Block> visitedConductors = new HashSet<>();
	private final Set<Block> visitedWater = new HashSet<>();
	private final Map<Block, Long> rods = new HashMap<>();
	private final List<TimedHold> holds = new ArrayList<>();
	private final LightningVisual visual = new LightningVisual(this);
	private CloudStrike cloud;
	private boolean committed;
	private boolean recoveryStarted;
	private final World castWorld;
	private Arc mainArc;
	private SurfaceMark startMark, endMark;
	private int queuedArcs;
	private int bodyChains;

	private record Sample(Arc arc, Location at, long due) {}
	private record TimedHold(LivingEntity target, FootRestraint hold, long expires) {}

	/**
	 * One warned column. The team cast drives this bolt rather than registering a second
	 * hand cast. It owns damage, protection and cancellation, and has already paid for the hit.
	 */
	public static final class CloudStrike implements AutoCloseable {
		private final CoreAbility owner;
		private final Predicate<Location> permitted;
		private final Predicate<LivingEntity> enemy;
		private final Lightning bolt;
		private boolean closed;

		public CloudStrike(CoreAbility owner, Player caster, Predicate<Location> permitted, Predicate<LivingEntity> enemy) {
			this.owner = owner;
			this.permitted = permitted;
			this.enemy = enemy;
			bolt = new Lightning(caster, false);
			bolt.cloud = this;
			bolt.damage = 3;
			bolt.selfHitClose = bolt.selfHitWater = false;
		}

		public void warn(Location at) {
			if (bolt.isRemoved() || bolt.player == null || !bolt.allowed(at)) return;
			bolt.visual.begin();
			try { bolt.visual.spark(at, getCurrentTick()); }
			finally { bolt.visual.end(); }
		}

		public void launch(Location at) {
			if (bolt.isRemoved() || bolt.player == null || bolt.origin != null || !bolt.allowed(at)) return;
			bolt.state = State.STRIKE;
			bolt.origin = at.clone();
			bolt.destination = at.clone().subtract(0, 16, 0);
			playLightningbendingSound(at);
			// As for LightningSpan, never pre-seed random branches behind an untested roof.
			// Conduction and body chains are queued only after the front reaches them.
			bolt.queueArc(bolt.origin, bolt.destination, getCurrentTick(), null, 3);
		}

		/** A bolt can still be conducting or holding a target after the next aim window opens. */
		public boolean advance() {
			if (bolt.isRemoved() || bolt.origin == null) return false;
			bolt.visual.begin();
			try {
				bolt.retireEffects();
				bolt.locations.clear();
				bolt.arcs.clear();
				bolt.progressBolt();
				return !bolt.isRemoved() && (!bolt.samples.isEmpty() || !bolt.rods.isEmpty() || !bolt.holds.isEmpty());
			} finally { bolt.visual.end(); }
		}

		@Override public void close() {
			if (closed) return;
			closed = true;
			bolt.releaseEffects();
		}
	}

	public static boolean catchAt(CoreAbility source, Location point, Predicate<? super Player> eligible) {
		return Conduction.redirect(source, point, eligible);
	}

	@Override public boolean isRemoved() {
		return super.isRemoved() || cloud != null && (cloud.closed || cloud.owner.isRemoved());
	}

	public Lightning(final Player player) {
		this(player, true);
	}

	/** Spans and storm strikes supply their own origin and payment. */
	Lightning(final Player player, boolean chargeFromHand) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();

		if (bPlayer == null || chargeFromHand && (!bPlayer.canBend(this) || getAbilities(Lightning.class).size() >= 256
				|| getAbilities(player, Lightning.class).stream().anyMatch(active -> active.state == State.START))) return;

		this.charged = false;
		this.hitWater = false;
		this.hitIce = false;
		this.hitCopper = false;
		this.state = State.START;
		this.affectedEntities = new ArrayList<>();
		this.arcs = new ArrayList<>();
		this.tasks = new ArrayList<>();
		this.locations = new ArrayList<>();

		this.selfHitWater = getConfig().getBoolean("Abilities.Fire.Lightning.SelfHitWater");
		this.selfHitClose = getConfig().getBoolean("Abilities.Fire.Lightning.SelfHitClose");
		this.arcOnIce = getConfig().getBoolean("Abilities.Fire.Lightning.ArcOnIce");
		this.arcOnCopper = getConfig().getBoolean("Abilities.Fire.Lightning.ArcOnCopper");
		this.range = getConfig().getDouble("Abilities.Fire.Lightning.Range");
		this.damage = getConfig().getDouble("Abilities.Fire.Lightning.Damage");
		this.maxArcAngle = getConfig().getDouble("Abilities.Fire.Lightning.MaxArcAngle");
		this.subArcChance = getConfig().getDouble("Abilities.Fire.Lightning.SubArcChance");
		this.chainRange = getConfig().getDouble("Abilities.Fire.Lightning.ChainArcRange");
		this.chainArcChance = getConfig().getDouble("Abilities.Fire.Lightning.ChainArcChance");
		this.waterArcRange = getConfig().getDouble("Abilities.Fire.Lightning.WaterArcRange");
		this.conductivityRange = getConfig().getDouble("Abilities.Fire.Lightning.ConductivityRange");
		this.stunChance = getConfig().getDouble("Abilities.Fire.Lightning.StunChance");
		this.stunDuration = getConfig().getDouble("Abilities.Fire.Lightning.StunDuration");
		this.maxChainArcs = getConfig().getInt("Abilities.Fire.Lightning.MaxChainArcs");
		this.waterArcs = getConfig().getInt("Abilities.Fire.Lightning.WaterArcs");
		this.maxCopperArcs = getConfig().getInt("Abilities.Fire.Lightning.MaxCopperArcs");
		this.chargeTime = getConfig().getLong("Abilities.Fire.Lightning.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Fire.Lightning.Cooldown");
		this.allowOnFireJet = getConfig().getBoolean("Abilities.Fire.Lightning.AllowOnFireJet");
		this.transformMobs = getConfig().getBoolean("Abilities.Fire.Lightning.TransformMobs");
		this.chargeCreeper = getConfig().getBoolean("Abilities.Fire.Lightning.ChargeCreeper");
		this.chainLightningRods = getConfig().getBoolean("Abilities.Fire.Lightning.ChainLightningRods");
		if (!chargeFromHand) return;
		this.start(false);
		if (isStarted() && !isRemoved()) Conduction.listen(player, this);
	}

	/**
	 * Damages an entity, and may cause paralysis depending on the config.
	 *
	 * @param target the living entity that is being damaged
	 */
	public void electrocute(final LivingEntity target) {
		damageTarget(target, damage);
	}

	private CoreAbility source() { return cloud == null ? this : cloud.owner; }

	private boolean damageTarget(LivingEntity target, double amount) {
		if (!target.equals(player) && (!opponent(target) || AirShield.blocksAttack(source(), target.getLocation()))) return false;
		playLightningbendingSound(target.getLocation());
		playLightningbendingSound(player.getLocation());
		playLightningbendingHitSound(target.getLocation());
		playLightningbendingHitSound(player.getLocation());
		double before = target.getHealth() + target.getAbsorptionAmount();
		if (target.equals(player)) DamageHandler.damageSelf(this, amount, false);
		else DamageHandler.damageEntity(target, amount, source());
		if (!target.isDead() && target.getHealth() + target.getAbsorptionAmount() >= before) return false;
		if (isRemoved() || target.getWorld() != castWorld || !allowed(target.getLocation())) return false;
		if (target.isDead()) return true;
		// Conducted and close-range backlash is a hazard, never a control hit.
		if (target.equals(player)) return true;
		if (!opponent(target)) return false;
		if (target instanceof Player victim) {
			BendingPlayer bending = BendingPlayer.getBendingPlayer(victim);
			if (bending != null && bending.isAvatarState()) return true;
		}
		long ticks = Math.clamp((long) stunDuration, 0, 200);
		if (ticks > 0 && !target.hasMetadata("BendingImmunity")
				&& ThreadLocalRandom.current().nextDouble() < Math.clamp(stunChance, 0, 1)) {
			FootRestraint hold = FootRestraint.apply(target, source(), () -> {});
			if (hold != null) {
				if (isRemoved() || !opponent(target)) hold.close();
				else holds.add(new TimedHold(target, hold, getCurrentTick() + ticks));
			}
		}
		return true;
	}

	boolean opponent(LivingEntity target) {
		if (target.hasMetadata("BendingImmunity") || (cloud == null ? !canAffectTarget(this, target)
				: target instanceof org.bukkit.entity.ArmorStand || !cloud.enemy.test(target))) return false;
		return !(target instanceof Player victim) || (victim.getGameMode() != org.bukkit.GameMode.CREATIVE
				&& victim.getGameMode() != org.bukkit.GameMode.SPECTATOR);
	}

	@Override public boolean allowed(Location at) {
		if (cloud != null) return !isRemoved() && at.getWorld() == castWorld && cloud.permitted.test(at);
		var world = at.getWorld();
		return !isRemoved() && world != null && world == this.castWorld && world == player.getWorld() && world.getWorldBorder().isInside(at) && at.getY() >= world.getMinHeight() && at.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
				&& !RegionProtection.isRegionProtected(this, at);
	}

	private boolean canTravel(Block block) {
		return isIce(block) ? Conduction.wet(block, arcOnIce) : block.isPassable() || block.isLiquid();
	}

	private boolean commit() {
		if (!committed) committed = Stamina.spend(this, false);
		return committed;
	}

	@Override public boolean receive(Location at) {
		if (!canReleaseCharge() || !player.isSneaking() || !allowed(at)) return false;
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!allowed(player.getLocation()) || !allowed(eye) || eye.distanceSquared(at) > 2.5 * 2.5
				|| !loadedCatchPath(at, eye) || blockedLine(at, eye) || !commit()) return false;
		charged = true;
		Location spark = eye.clone().add(eye.getDirection().multiply(1.2)).add(0, .3, 0);
		if (allowed(spark)) visual.spark(spark, getCurrentTick());
		return true;
	}

	private boolean loadedCatchPath(final Location from, final Location to) {
		final double margin = .1;
		if (Math.min(from.getY(), to.getY()) - margin < this.castWorld.getMinHeight()
				|| Math.max(from.getY(), to.getY()) + margin >= this.castWorld.getMaxHeight()) return false;
		final int minX = Location.locToBlock(Math.min(from.getX(), to.getX()) - margin) >> 4;
		final int maxX = Location.locToBlock(Math.max(from.getX(), to.getX()) + margin) >> 4;
		final int minZ = Location.locToBlock(Math.min(from.getZ(), to.getZ()) - margin) >> 4;
		final int maxZ = Location.locToBlock(Math.max(from.getZ(), to.getZ()) + margin) >> 4;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) if (!this.castWorld.isChunkLoaded(x, z)) return false;
		}
		return true;
	}

	private boolean blockedLine(Location from, Location to) {
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		return distance > .001 && from.getWorld().rayTraceBlocks(from, delta.normalize(), distance,
				org.bukkit.FluidCollisionMode.NEVER, true) != null;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || (!allowOnFireJet && CoreAbility.hasAbility(player, FireJet.class))
				|| (state == State.START ? !bPlayer.canBendIgnoreBinds(this) : !bPlayer.canBendIgnoreBindsCooldowns(this))
				|| this.castWorld != player.getWorld()) {
			remove();
			return;
		}

		visual.begin();
		try {
			retireEffects();
			locations.clear();
			arcs.clear();
			if (state == State.START) {
				progressCharge();
				return;
			}
			progressBolt();
			if (samples.isEmpty() && rods.isEmpty() && holds.isEmpty() && tasks.isEmpty()) remove();
		} finally {
			visual.end();
		}
	}

	/** Release the existing charge only after the accepted Sneak-up. */
	public static void release(final Player player) {
		getAbilities(player, Lightning.class).stream().filter(bolt -> bolt.state == State.START)
				.findFirst().ifPresent(Lightning::releaseCharge);
	}

	public static void worldChanged(final Player player) {
		for (Lightning bolt : List.copyOf(getAbilities(player, Lightning.class))) {
			if (bolt.castWorld != player.getWorld()) bolt.remove();
		}
		for (Lightning bolt : List.copyOf(getAbilities(player, LightningSpan.class))) {
			if (bolt.castWorld != player.getWorld()) bolt.remove();
		}
	}

	private boolean canReleaseCharge() {
		return state == State.START && !isRemoved() && player.isOnline() && !player.isDead()
				&& player.getWorld() == this.castWorld && getRunningTicks() <= 1200
				&& (allowOnFireJet || !CoreAbility.hasAbility(player, FireJet.class)) && bPlayer.canBendIgnoreBinds(this);
	}

	private boolean isReady(final long age) {
		return charged || age >= Math.ceil(chargeTime / 50.0);
	}

	private void releaseCharge() {
		final Location eye = GeneralMethods.getBendingEye(player);
		// A held charge can still catch a bolt off-slot. Only the selected move receives the release.
		if (!canReleaseCharge() || !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				|| !isReady(getRunningTicks()) || !allowed(player.getLocation())
				|| !allowed(eye) || !commit()) {
			remove();
			return;
		}
		launch(eye);
	}

	private void progressCharge() {
		long age = getRunningTicks();
		if (age > 1200 || !player.isSneaking()) {
			remove();
			return;
		}
		charged |= isReady(age);
		visual.charge(charged, getCurrentTick());
	}

	private void beginRecovery() {
		if (!isStarted() || !committed || recoveryStarted) return;
		recoveryStarted = true;
		bPlayer.addCooldown(this);
	}

	private void launch(final Location eye) {
		state = State.STRIKE;
		origin = eye;
        visualOrigin = DisplayOrigin.body(player);
		if (isRemoved()) return;
		if (!player.isOnline() || player.isDead() || !allowed(origin)) {
			remove();
			return;
		}
		destination = selectDestination(origin);
		beginRecovery();
		if (isRemoved()) return;
		origin.getWorld().playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, .6F, 1.6F);
		origin.getWorld().playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .7F, 1.3F);
		queueArc(origin, destination, getCurrentTick() + 2, null, 0);
	}

	final void strikeBetween(SurfaceMark first, SurfaceMark second) {
		startMark = first;
		endMark = second;
		state = State.STRIKE;
		origin = first.point().clone();
		destination = second.point().clone();
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			origin.getWorld().playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, .45F, 1.65F);
			origin.getWorld().playSound(destination, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .6F, 1.4F);
		}
		queueArc(origin, destination, getCurrentTick(), null, 3);
	}

	private void touchAnchor(SurfaceMark mark) {
		if (!mark.anchored(this)) return;
		Block block = mark.block();
		if (!Conduction.wet(block, arcOnIce) && !isLightningRod(block) && !(arcOnCopper && isCopper(block))) return;
		Location contact = mark.point().clone().subtract(mark.face().getDirection().multiply(.08));
		if (contact.getBlock().equals(block)) queueArc(mark.point(), contact, getCurrentTick() + 1, block, 3);
	}

	private Location selectDestination(Location start) {
		Vector aim = start.getDirection();
		double length = Math.clamp(range, 0, 128);
		Location last = start.clone();
		for (double distance = .25; distance <= length + .25; distance += .25) {
			Location next = start.clone().add(aim.clone().multiply(Math.min(distance, length)));
			if (!allowed(next) || AirShield.blocksAttack(this, next)) break;
			last = next;
			Location target = null;
			double bestDistance = Double.POSITIVE_INFINITY;
			for (Entity entity : next.getWorld().getNearbyEntities(next, .7, .7, .7)) {
				if (!(entity instanceof LivingEntity living) || !opponent(living)) continue;
				double squared = living.getBoundingBox().getCenter().distanceSquared(next.toVector());
				if (squared < bestDistance) {
					Location position = living.getLocation();
					if (!allowed(position) || AirShield.blocksAttack(this, position)) continue;
					target = position;
					bestDistance = squared;
				}
			}
			if (target != null) {
				last = target;
				break;
			}
			if (next.getBlock().getType().isSolid() || next.getBlock().isLiquid() || isLightningRod(next.getBlock())) break;
			if (distance >= length) break;
		}
		Block block = last.getBlock();
		Location middle = center(block);
		if (isCopper(block) || isLightningRod(block)) return middle;
		for (BlockFace face : ROD_NEIGHBORS) {
			Location candidate = middle.clone().add(face.getModX(), face.getModY(), face.getModZ());
			if (allowed(candidate) && isLightningRod(candidate.getBlock())
					&& !AirShield.blocksAttack(this, candidate)) return candidate;
		}
		return last;
	}

	private void queueArc(Location from, Location to, long start, Block conductor, int depth) {
		if (queuedArcs >= MAX_ARCS || samples.size() >= MAX_SAMPLES || from.getWorld() != to.getWorld()) return;
		double length = from.distance(to);
		if (length < .01 || length > 128) return;

		Arc arc = new Arc(from, to);
		if (queuedArcs == 0) mainArc = arc;
		arc.conductor = conductor;
		queuedArcs++;
		Vector delta = to.toVector().subtract(from.toVector());
		Vector direction = delta.clone().normalize();
		Vector right = LightningVisual.right(direction);
		// Keep marked paths on the warned line. LightningVisual still draws the jagged strokes.
		int knots = (startMark != null || cloud != null) && arc == mainArc ? 1 : Math.clamp((int) Math.ceil(length / 2), 1, 64);
		ThreadLocalRandom random = ThreadLocalRandom.current();
		List<Location> points = new ArrayList<>(knots + 1);
		points.add(from);
		for (int index = 1; index < knots; index++) {
			points.add(from.clone().add(delta.clone().multiply((double) index / knots))
					.add(right.clone().multiply((random.nextDouble() - .5) * .6))
					.add(0, (random.nextDouble() - .5) * .4, 0));
		}
		points.add(to);

		double traveled = 0;
		long[] knotTime = new long[points.size()];
		for (int index = 1; index < points.size(); index++) {
			Location first = points.get(index - 1);
			Vector segment = points.get(index).toVector().subtract(first.toVector());
			double size = segment.length();
			knotTime[index - 1] = start + (long) Math.floor(traveled / TRAVEL_SPEED);
			int steps = (int) Math.ceil(size / .15);
			for (int step = 0; step < steps && samples.size() < MAX_SAMPLES; step++) {
				double fraction = (double) step / steps;
				long due = start + (long) Math.floor((traveled + fraction * size) / TRAVEL_SPEED);
				samples.add(new Sample(arc, first.clone().add(segment.clone().multiply(fraction)), due));
			}
			traveled += size;
		}
		knotTime[points.size() - 1] = start + (long) Math.floor(traveled / TRAVEL_SPEED);
		if (samples.size() < MAX_SAMPLES) samples.add(new Sample(arc, to.clone(), knotTime[points.size() - 1]));

		if (depth >= 3 || cloud != null) return;
		double chance = Math.clamp(subArcChance, 0, 1) / Math.pow(2, depth);
		double branchRange = Math.min(64, range / Math.pow(2, depth + 1));
		for (int index = 0; index < points.size() && queuedArcs < MAX_ARCS; index++) {
			if (random.nextDouble() < chance) {
				double angle = Math.toRadians((random.nextDouble() - .5) * maxArcAngle * 2);
				Vector branch = direction.clone().rotateAroundY(angle).multiply(random.nextDouble() * branchRange + branchRange / 3);
				queueArc(points.get(index), points.get(index).clone().add(branch), knotTime[index], null, depth + 1);
			}
		}
	}

	private void progressBolt() {
		long now = getCurrentTick();
		Map<Arc, Location> strokeStarts = new HashMap<>();
		Map<Arc, Location> strokeEnds = new HashMap<>();
		Set<Arc> activeFronts = new HashSet<>();
		for (Sample sample : List.copyOf(samples)) {
			if (isRemoved()) return;
			if (sample.arc().cancelled || sample.due() > now || now >= sample.due() + VISUAL_FRAMES) continue;
			Location at = sample.at();
			Location previousContact = strokeEnds.get(sample.arc());
			if (!allowed(at) || (previousContact == null ? AirShield.blocksAttack(source(), at)
					: AirShield.blocksAttack(source(), previousContact, at))) {
				sample.arc().cancel();
				continue;
			}
			Location previous = strokeStarts.putIfAbsent(sample.arc(), at);
			if (previous != null && previous.distanceSquared(at) >= .55 * .55) {
                drawBolt(previous, at, now);
				if (isRemoved()) return;
				strokeStarts.put(sample.arc(), at);
			}
			strokeEnds.put(sample.arc(), at);

			if (sample.due() == now) {
				if (activeFronts.add(sample.arc())) {
					sample.arc().points.clear();
					arcs.add(sample.arc());
				}
				sample.arc().points.add(at);
				locations.add(at);
				contact(sample, previousContact == null ? at : previousContact, true);
				if (isRemoved()) return;
			}
		}
		strokeEnds.forEach((arc, end) -> {
			Location start = strokeStarts.get(arc);
			if (start.distanceSquared(end) >= .015 * .015) drawBolt(start, end, now);
		});
		samples.removeIf(sample -> sample.arc().cancelled || now >= sample.due() + VISUAL_FRAMES);
	}

    private void drawBolt(Location from, Location to, long now) {
        // Only the launch sample touches the caster. The tail and chained arcs stay in the world.
        visual.line(from, to, now, origin != null && from.distanceSquared(origin) < 1e-10 ? visualOrigin : null);
    }

	boolean intercepted(Location from, Location at) {
		return cloud != null && (FireShield.isWithinShield(at, player)
				|| cloud.owner.reactAt(at, ElementalPart.ELECTRIC, at.toVector().subtract(from.toVector())));
	}

	double arcRadius() { return ARC_RADIUS; }

	private void contact(Sample sample, Location from, boolean advancing) {
		Location at = sample.at();
		Block block = at.getBlock();
		if (intercepted(from, at)) {
			sample.arc().cancel();
			return;
		}
		if (cloud == null ? Conduction.redirect(this, at) : Conduction.redirect(cloud.owner, at, cloud.enemy)) {
			for (Sample other : samples) other.arc().cancel();
			return;
		}
		// Only a front that reached its mark may energize the supporting block.
		if (startMark != null && sample.arc() == mainArc) {
			if (at.distanceSquared(origin) < 1e-10) touchAnchor(startMark);
			else if (at.distanceSquared(destination) < 1e-10) touchAnchor(endMark);
		}
		boolean passable = canTravel(block);
		if (!(passable || isCopper(block) || isLightningRod(block))) {
			if (selfHitClose && player.getLocation().distanceSquared(at) < 9) hitSelf();
			if (sample.arc() == mainArc && !sample.arc().cancelled && !hitWater && !hitCopper) {
				if (cloud == null) FireBlast.wallImpact(this, block, from, at);
				else playLightningbendingHitSound(from);
			}
			sample.arc().cancel();
			return;
		}
		if (isLightningRod(block)) {
			Conduction.power(this, block, chainLightningRods, rods);
			if (Conduction.grounded(block)) {
				sample.arc().cancel();
				return;
			}
			if (sample.arc().conductor == null || block.equals(sample.arc().conductor)) {
				conduct(block);
				sample.arc().cancel();
				return;
			}
		}
		// Only the advancing hand-cast bolt can join a Torrent, before conduction creates branches.
		if (advancing && passable && cloud == null && getClass() == Lightning.class && sample.arc() == mainArc
				&& at.distanceSquared(origin) > 1e-10 && TeamContact.sample(this, at)) {
			remove();
			return;
		}
		if (isRemoved()) return;
		if (!hitWater && Conduction.wet(block, arcOnIce) && visitedWater.add(block)) {
			hitWater = true;
			hitIce |= isIce(block);
			branchThroughWater(at);
		} else if (arcOnCopper && isCopper(block)
				&& (sample.arc().conductor == null && !hitCopper || block.equals(sample.arc().conductor))) {
			hitCopper = true;
			checkConductedSelfHit(at);
			conduct(block);
			sample.arc().cancel();
			return;
		}

		// A nearby opponent must touch a rendered arc. Water and body chains create their own arcs.
		for (Entity entity : ProjectileContact.between(source(), from, at, arcRadius())) {
			if (isRemoved() || player.getWorld() != castWorld || cloud != null && struck.size() >= 12) return;
			if (!(entity instanceof LivingEntity target) || !opponent(target)
					|| affectedEntities.contains(target) || !struck.add(target.getUniqueId())) continue;
			affectedEntities.add(target);
			if (damageTarget(target, cloud != null && sample.arc() != mainArc ? damage * .5 : damage)) {
				if (cloud == null && !target.isDead()) transformMobs(target);
				if (!isRemoved() && target.getWorld() == castWorld && allowed(target.getLocation())) chainFrom(target);
			}
		}
		if (!isRemoved() && player.getWorld() == castWorld) checkConductedSelfHit(at);
	}

	private void checkConductedSelfHit(Location at) {
		if (selfHitWater && (hitIce || hitCopper || hitWater && isWater(player.getLocation().getBlock()))
				&& player.getLocation().distanceSquared(at) <= 2.5 * 2.5) hitSelf();
	}

	private void hitSelf() {
		if (!struck.add(player.getUniqueId())) return;
		affectedEntities.add(player);
		damageTarget(player, damage);
	}

	private void branchThroughWater(Location hit) {
		int budget = Math.min(MAX_ARCS - queuedArcs, Math.clamp(waterArcs, 0, 12) * 4);
		for (var edge : Conduction.connected(this, hit.getBlock(), arcOnIce, waterArcRange, budget)) {
			visitedWater.add(edge.to());
			queueArc(edge.start(), edge.end(), getCurrentTick() + 1, null, 3);
		}
	}

	private void chainFrom(LivingEntity target) {
		if (bodyChains >= Math.clamp(maxChainArcs, 0, 12)
				|| ThreadLocalRandom.current().nextDouble() >= Math.clamp(chainArcChance, 0, 1)) return;
		double range = Math.clamp(chainRange, 0, 16);
		Location hit = target.getLocation();
		LivingEntity next = hit.getWorld().getNearbyEntities(hit, range, range, range).stream()
				.filter(entity -> entity instanceof LivingEntity living && opponent(living)
						&& !struck.contains(living.getUniqueId()) && living.getLocation().distanceSquared(hit) <= range * range)
				.map(LivingEntity.class::cast)
				.min(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(hit))).orElse(null);
		if (next != null) {
			bodyChains++;
			queueArc(target.getBoundingBox().getCenter().toLocation(hit.getWorld()),
					next.getBoundingBox().getCenter().toLocation(hit.getWorld()), getCurrentTick() + 2, null, 0);
		}
	}

	private void conduct(Block start) {
		int maximum = Math.clamp(maxCopperArcs, 0, 12);
		if (visitedConductors.size() >= maximum || !visitedConductors.add(start)) return;
		state = State.CHAIN;
		Block next = Conduction.next(this, start, visitedConductors, arcOnCopper, arcOnIce, conductivityRange);
		if (next != null) queueArc(start.getLocation().add(.5,.65,.5), next.getLocation().add(.5,.8,.5),
				getCurrentTick() + 1, next, 3);
	}

	private void retireEffects() {
		long now = getCurrentTick();
		Conduction.retire(this, rods, false);
		holds.removeIf(effect -> {
			LivingEntity target = effect.target();
			if (effect.expires() > now && (target.equals(player) || opponent(target)) && effect.hold().progress()) {
				if (target instanceof Player victim) ChatUtil.sendActionBar(Element.LIGHTNING.getColor() + "* Electrocuted *", victim);
				return false;
			}
			effect.hold().close();
			return true;
		});
	}

	public static void unloadRodPulses(Chunk chunk) {
		LightningRodPulses.unload(chunk);
	}

	private boolean isCopper(Block block) {
		return Conduction.copper(block);
	}

	private boolean isLightningRod(Block block) {
		return Conduction.rod(block);
	}

	private static Location center(Block block) {
		return block.getLocation().add(.5, .5, .5);
	}

	private void transformMobs(LivingEntity entity) {
		if (!opponent(entity) || !entity.getPersistentDataContainer().getKeys().isEmpty()) return;
		if (entity instanceof Creeper creeper && chargeCreeper && !creeper.isPowered()) {
			CreeperPowerEvent event = new CreeperPowerEvent(creeper, CreeperPowerEvent.PowerCause.SET_ON);
			Bukkit.getPluginManager().callEvent(event);
			if (!event.isCancelled() && opponent(creeper)) creeper.setPowered(true);
		}
		if (!transformMobs) return;
		switch (entity.getType()) {
			case MOOSHROOM -> {
				MushroomCow cow = (MushroomCow) entity;
				cow.setVariant(cow.getVariant() == MushroomCow.Variant.RED ? MushroomCow.Variant.BROWN : MushroomCow.Variant.RED);
			}
			case VILLAGER, PIG -> {
				EntityType type = entity.getType() == EntityType.PIG ? EntityType.ZOMBIFIED_PIGLIN : EntityType.WITCH;
				Entity replacement = entity.getWorld().spawnEntity(entity.getLocation(), type);
				EntityTransformEvent event = new EntityTransformEvent(entity, List.of(replacement),
						EntityTransformEvent.TransformReason.LIGHTNING);
				Bukkit.getPluginManager().callEvent(event);
				if (event.isCancelled() || !replacement.isValid() || !opponent(entity)) {
					replacement.remove();
				} else {
					replacement.setCustomName(entity.getCustomName());
					entity.remove();
				}
			}
			case TURTLE -> {
				entity.getWorld().dropItem(entity.getLocation(), new ItemStack(Material.BOWL, 1));
				entity.setHealth(0);
			}
			default -> { }
		}
	}

	@Override
	public void handleCollision(Collision collision) {
		if (!collision.isRemovingFirst()) return;
		Location at = collision.getLocationFirst();
		if (at == null) {
			remove();
			return;
		}
		for (Arc arc : arcs) {
			if (arc.points.stream().anyMatch(point -> point.getWorld() == at.getWorld() && point.distanceSquared(at) < .01)) {
				arc.cancel();
			}
		}
	}

	public void removeWithTasks() {
		remove();
	}

	@Override
	public void remove() {
		if (cloud != null) { cloud.close(); return; }
		if (isRemoved()) return;
		for (BukkitRunnable task : List.copyOf(tasks)) {
			try {
				task.cancel();
			} catch (IllegalStateException ignored) {
				// Addons can attach a task before scheduling it.
			}
		}
		tasks.clear();
		samples.clear();
		arcs.clear();
		locations.clear();
		Conduction.forget(player, this);
		releaseEffects();
		super.remove();
		// A paid catch that never launched still owes recovery. Arc and stun cleanup never renew it.
		beginRecovery();
	}

	private void releaseEffects() {
		Conduction.retire(this, rods, true);
		for (TimedHold hold : holds) hold.hold().close();
		holds.clear();
		visual.close();
	}

	/**
	 * Represents a Lightning Arc Point particle animation. This basically just
	 * holds a location and counts the amount of times that a particle has been
	 * animated.
	 **/
	public class AnimationLocation {
		private Location location;
		private int animationCounter;


		public AnimationLocation(final Location loc, final int animationCounter) {
			this.location = loc;
			this.animationCounter = animationCounter;
		}

		public int getAnimCounter() {
			return this.animationCounter;
		}

		public Location getLocation() {
			return this.location;
		}

		public void setAnimationCounter(final int animationCounter) {
			this.animationCounter = animationCounter;
		}

		public void setLocation(final Location location) {
			this.location = location;
		}
	}

	/**
	 * An Arc represents a Lightning arc for the specific ability. These Arcs
	 * contain a list of Particles that are used to display the entire arc. Arcs
	 * can also generate a list of subarcs that chain off of their own instance.
	 **/
	public class Arc {
        private boolean cancelled;
        private Block conductor;
		private int animationCounter;

		private Vector direction;
		private final ArrayList<Location> points;
		private final ArrayList<AnimationLocation> animationLocations;
		private final ArrayList<LightningParticle> particles;
		private final ArrayList<Arc> subArcs;

		public Arc(final Location startPoint, final Location endPoint) {
			this.points = new ArrayList<>();
			this.points.add(startPoint.clone());
			this.points.add(endPoint.clone());
			this.direction = GeneralMethods.getDirection(startPoint, endPoint);
			this.particles = new ArrayList<>();
			this.subArcs = new ArrayList<>();
			this.animationLocations = new ArrayList<>();
			this.animationCounter = 0;
		}

		/**
		 * Stops this Arc from further animating or doing damage.
		 */
		public void cancel() {
			cancelled = true;
			for (LightningParticle particle : List.copyOf(particles)) particle.cancel();
			for (Arc subArc : subArcs) subArc.cancel();
		}

		/**
		 * Randomly generates subarcs off of this arc.
		 *
		 * @param chance The chance that an arc will be generated for each
		 *            specific point in the arc. Note: if you generate a lot of
		 *            points then chance will need to be lowered.
		 * @param range The length of each subarc.
		 *
		 **/
		public ArrayList<Arc> generateArcs(final double chance, final double range, final double maxArcAngle) {
			final ArrayList<Arc> arcs = new ArrayList<>();

			for (int i = 0; i < this.animationLocations.size(); i++) {
				if (ThreadLocalRandom.current().nextDouble() < chance) {
					final Location loc = this.animationLocations.get(i).getLocation();
					final double angle = (ThreadLocalRandom.current().nextDouble() - 0.5) * maxArcAngle * 2;
					final Vector dir = GeneralMethods.rotateXZ(this.direction.clone(), angle);
					final double randRange = (ThreadLocalRandom.current().nextDouble() * range) + (range / 3.0);

					final Location loc2 = loc.clone().add(dir.normalize().multiply(randRange));
					final Arc arc = new Arc(loc, loc2);

					this.subArcs.add(arc);
					arc.setAnimationCounter(this.animationLocations.get(i).getAnimCounter());
					arc.generatePoints(POINT_GENERATION);
					arcs.add(arc);
					arcs.addAll(arc.generateArcs(chance / 2.0, range / 2.0, maxArcAngle));
				}
			}
			return arcs;
		}

		/**
		 * Runs an arc generation algorithm by first creating two points, the
		 * starting point and the ending point. Next, it creates a point in the
		 * middle that has an offset relative to the beginning and end points.
		 * Now that the arc is split into 3 points, we continue this processes
		 * by generating middle points in the two halfs of this arc. This
		 * process continues the amount of times specified.
		 *
		 * @param times The amount of times that the arc will be split in half
		 *            causes O(n^2) complexity
		 **/
		public void generatePoints(final int times) {
			for (int i = 0; i < times; i++) {
				for (int j = 0; j < this.points.size() - 1; j += 2) {
					final Location loc1 = this.points.get(j);
					final Location loc2 = this.points.get(j + 1);
					double adjac = 0;
					if (loc1.getWorld().equals(loc2.getWorld())) {
						adjac = loc1.distance(loc2) / 2;
					}

					double angle = (ThreadLocalRandom.current().nextDouble() - 0.5) * Lightning.this.maxArcAngle;

					angle += angle >= 0 ? 10 : -10;

					final double radians = Math.toRadians(angle);
					final double hypot = adjac / Math.cos(radians);
					final Vector dir = GeneralMethods.rotateXZ(this.direction.clone(), angle);
					final Location newLoc = loc1.clone().add(dir.normalize().multiply(hypot));

					newLoc.add(0, (ThreadLocalRandom.current().nextDouble() - 0.5) / 2.0, 0);
					this.points.add(j + 1, newLoc);
				}
			}
			for (int i = 0; i < this.points.size(); i++) {
				this.animationLocations.add(new AnimationLocation(this.points.get(i), this.animationCounter));
				this.animationCounter++;
			}
		}

		public int getAnimationCounter() {
			return this.animationCounter;
		}

		public void setAnimationCounter(final int animationCounter) {
			this.animationCounter = animationCounter;
		}

		public Vector getDirection() {
			return this.direction;
		}

		public void setDirection(final Vector direction) {
			this.direction = direction;
		}

		public ArrayList<Location> getPoints() {
			return this.points;
		}

		public ArrayList<AnimationLocation> getAnimationLocations() {
			return this.animationLocations;
		}

		public ArrayList<LightningParticle> getParticles() {
			return this.particles;
		}

		public ArrayList<Arc> getSubArcs() {
			return this.subArcs;
		}

	}

	/**
	 * A Runnable Particle that continuously displays itself until it reaches a
	 * certain time limit.
	 *
	 * These LightningParticles do the actual checking for player collision and
	 * handle damaging any entities. These Runnables also check to see if they
	 * reach water, in which case they will generate subarcs to branch out.
	 **/
	public class LightningParticle extends BukkitRunnable {
		private boolean selfHitWater;
		private int count = 0;
		private int waterArcs;
		private Arc arc;
		private Location location;

		public LightningParticle(final Arc arc, final Location location, final boolean selfHitWater, final int waterArcs) {
			this.arc = arc;
			this.location = location;
			this.selfHitWater = selfHitWater;
			this.waterArcs = waterArcs;
			arc.particles.add(this);
		}

		/** Cancels this Runnable **/
		@Override
		public void cancel() {
			try {
				super.cancel();
			} catch (IllegalStateException ignored) {
				// A legacy particle can be cancelled before it is scheduled.
			}
			arc.particles.remove(this);
			Lightning.this.tasks.remove(this);
		}

		@Override
		public void run() {
			if (isRemoved() || arc.cancelled || !allowed(location) || count >= VISUAL_FRAMES) {
				cancel();
				return;
			}
			if (count++ == 0) contact(new Sample(arc, location, getCurrentTick()), location, false);
			playLightningbendingParticle(location, 0F, 0F, 0F);
		}

		public boolean isSelfHitWater() {
			return this.selfHitWater;
		}

		public void setSelfHitWater(final boolean selfHitWater) {
			this.selfHitWater = selfHitWater;
		}

		public int getCount() {
			return this.count;
		}

		public void setCount(final int count) {
			this.count = count;
		}

		public int getWaterArcs() {
			return this.waterArcs;
		}

		public void setWaterArcs(final int waterArcs) {
			this.waterArcs = waterArcs;
		}

		public Arc getArc() {
			return this.arc;
		}

		public void setArc(final Arc arc) {
			this.arc = arc;
		}

		public Location getLocation() {
			return this.location;
		}

		public void setLocation(final Location location) {
			this.location = location;
		}
	}

	@Override
	public String getName() {
		return "Lightning";
	}

	@Override
	public Location getLocation() {
		return origin != null ? origin : player == null ? null : player.getLocation();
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

	@Override
	public boolean isCollidable() {
		return locations != null && !locations.isEmpty();
	}

	@Override
	public List<Location> getLocations() {
		return this.locations;
	}

	public boolean isCharged() {
		return this.charged;
	}

	public void setCharged(final boolean charged) {
		this.charged = charged;
	}

	public boolean isHitWater() {
		return this.hitWater;
	}

	public void setHitWater(final boolean hitWater) {
		this.hitWater = hitWater;
	}

	public boolean isHitIce() {
		return this.hitIce;
	}

	public void setHitIce(final boolean hitIce) {
		this.hitIce = hitIce;
	}
	
	public boolean isHitCopper() {
		return this.hitCopper;
	}
	
	public void setHitCopper(final boolean hitCopper) {
		this.hitCopper = hitCopper;
	}
	
	public boolean isTransformMobs() {
		return this.transformMobs;
	}
	
	public void setTransformMobs(final boolean transformMobs) {
		this.transformMobs = transformMobs;
	}
	
	public boolean isChargeCreeper() {
		return this.chargeCreeper;
	}
	
	public void setChargeCreeper(final boolean chargeCreeper) {
		this.chargeCreeper = chargeCreeper;
	}
	
	public boolean isChainLightningRods() {
		return this.chainLightningRods;
	}
	
	public void setChainLightningRods(final boolean chainLightningRods) {
		this.chainLightningRods = chainLightningRods;
	}

	public boolean isSelfHitWater() {
		return this.selfHitWater;
	}

	public void setSelfHitWater(final boolean selfHitWater) {
		this.selfHitWater = selfHitWater;
	}

	public boolean isSelfHitClose() {
		return this.selfHitClose;
	}

	public void setSelfHitClose(final boolean selfHitClose) {
		this.selfHitClose = selfHitClose;
	}

	public boolean isArcOnIce() {
		return this.arcOnIce;
	}

	public void setArcOnIce(final boolean arcOnIce) {
		this.arcOnIce = arcOnIce;
	}
	
	public boolean isArcOnCopper() {
		return this.arcOnCopper;
	}
	
	public void setArcOnCopper(final boolean arcOnCopper) {
		this.arcOnCopper = arcOnCopper;
	}

	public int getWaterArcs() {
		return this.waterArcs;
	}

	public void setWaterArcs(final int waterArcs) {
		this.waterArcs = waterArcs;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final double chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getSubArcChance() {
		return this.subArcChance;
	}

	public void setSubArcChance(final double subArcChance) {
		this.subArcChance = subArcChance;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getMaxChainArcs() {
		return this.maxChainArcs;
	}

	public void setMaxChainArcs(final double maxChainArcs) {
		this.maxChainArcs = maxChainArcs;
	}

	public double getChainRange() {
		return this.chainRange;
	}

	public void setChainRange(final double chainRange) {
		this.chainRange = chainRange;
	}

	public double getWaterArcRange() {
		return this.waterArcRange;
	}

	public void setWaterArcRange(final double waterArcRange) {
		this.waterArcRange = waterArcRange;
	}

	public double getChainArcChance() {
		return this.chainArcChance;
	}

	public void setChainArcChance(final double chainArcChance) {
		this.chainArcChance = chainArcChance;
	}

	public double getStunChance() {
		return this.stunChance;
	}

	public void setStunChance(final double stunChance) {
		this.stunChance = stunChance;
	}

	public double getStunDuration() {
		return this.stunDuration;
	}

	public void setStunDuration(final double stunDuration) {
		this.stunDuration = stunDuration;
	}

	public double getMaxArcAngle() {
		return this.maxArcAngle;
	}

	public void setMaxArcAngle(final double maxArcAngle) {
		this.maxArcAngle = maxArcAngle;
	}

	public double getParticleRotation() {
		return visual.rotation();
	}

	public void setParticleRotation(final double particleRotation) {
		visual.rotation(particleRotation);
	}

	public State getState() {
		return this.state;
	}

	public void setState(final State state) {
		this.state = state;
	}

	public Location getOrigin() {
		return origin != null ? origin : player == null ? null : player.getLocation();
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public static int getPointGeneration() {
		return POINT_GENERATION;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<Arc> getArcs() {
		return this.arcs;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
