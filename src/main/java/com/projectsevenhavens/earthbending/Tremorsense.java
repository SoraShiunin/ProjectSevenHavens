package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Effect;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Server;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.util.BlockSource;

public class Tremorsense extends EarthAbility {

	private static final BlockData FOOTSTEP = Material.SANDSTONE.createBlockData();
	private long senseUntil = -1;
	private long sneakSince = -1;
	private int senseDuration;
	private int senseDelay;
	private double senseRange;
	private double blindMultiplier;
	private double sandMultiplier;
	private boolean earthOnly;
	private boolean senseWaves;
	private boolean senseEarthbending;
	private boolean improvedWaves;
	private double shockwaveRange;
	private double currentRange;
	private int remainingSamples;
	private final org.bukkit.World castWorld;
	private final List<TerrainPulse> pulses = new ArrayList<>(4);
	private final java.util.Map<java.util.UUID, Long> contacts = new java.util.HashMap<>();
	private byte lightThreshold;
	@Attribute("Depth")
	private int maxDepth;
	@Attribute(Attribute.RADIUS)
	private int radius;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Block block;
	@Attribute(Attribute.RANGE)
	private int stickyRange;

	private boolean canBreak = false;
	private Block breakBlock;
	private boolean glowing;
	private GroundListening listening;

	private Tremorsense(final Player player) {
		super(player);
		castWorld = player.getWorld();
	}

	public Tremorsense(final Player player, final boolean clicked) {
		this(player);

		if (this.bPlayer == null || (clicked ? !this.bPlayer.canBendIgnoreBinds(this) : !this.canGlow())) return;

		this.setFields();
		final Location feet = player.getLocation();
		if (!loaded(feet) || !player.isOnGround()) return;
		boolean glow = feet.getBlock().getLightLevel() < lightThreshold && validSupport(feet.clone().subtract(0, 1, 0).getBlock());
		if (!glow && (clicked || !wantsSense() || !grounded(player, feet))) return;

		final boolean alreadySensing = hasAbility(player, Tremorsense.class);
		this.start(clicked);
		if (clicked && this.isStarted() && !this.isRemoved()) {
			try {
				this.bPlayer.addCooldown(this);
				this.activate();
			} finally {
				if (alreadySensing) this.remove();
			}
		}
	}

	/** Looking down at the support reserves Sneak for the listening stance. */
	public static boolean listeningAim(Player player) {
		return GroundListening.aim(player) != null;
	}

	public static boolean tryListen(Player player) {
		Tremorsense sense = getAbility(player, Tremorsense.class);
		if (sense != null && sense.listening != null) return true;
		if (!player.isSneaking()) return false;
		Block floor = GroundListening.aim(player);
		if (floor == null) return false;
		BlockSource.reserveMiningClick(player, floor);
		if (sense == null) sense = new Tremorsense(player);
		sense.beginListening(floor);
		return true;
	}

	private void beginListening(Block floor) {
		if (bPlayer == null || bPlayer.isOnCooldown(GroundListening.COOLDOWN) || !bPlayer.canBend(this)) return;
		if (!isStarted()) {
			setFields();
			start(false);
		}
		if (!isStarted() || isRemoved() || listening != null) return;
		GroundListening attempt = new GroundListening(this, floor);
		if (!attempt.valid() || !floor.equals(GroundListening.aim(player))) return;
		listening = attempt;
		if (!Stamina.spendForAction(this, "Listen")) { listening = null; return; }
		contacts.clear();
		pulses.clear();
		senseUntil = sneakSince = -1;
		bPlayer.addCooldown(GroundListening.COOLDOWN,
				Math.max(0, getConfig().getLong(GroundListening.CONFIG + "Cooldown", 6000)));
		if (listening == attempt && attempt.valid()) attempt.dust();
	}

	public static void interruptListen(Player player) {
		Tremorsense sense = getAbility(player, Tremorsense.class);
		if (sense != null) sense.listening = null;
	}

	void footstep(Player actor, Location from, Location to) {
		if (listening != null && actor != player) listening.step(actor, from, to);
	}

	private void setFields() {
		this.maxDepth = getConfig().getInt("Abilities.Earth.Tremorsense.MaxDepth");
		this.radius = getConfig().getInt("Abilities.Earth.Tremorsense.Radius");
		this.lightThreshold = (byte) getConfig().getInt("Abilities.Earth.Tremorsense.LightThreshold");
		this.cooldown = getConfig().getLong("Abilities.Earth.Tremorsense.Cooldown");
		this.stickyRange = getConfig().getInt("Abilities.Earth.Tremorsense.StickyRange");
		senseDuration = Math.clamp(getConfig().getInt("Abilities.Earth.Tremorsense.SenseDurationTicks", 15), 1, 1200);
		senseDelay = Math.clamp(getConfig().getInt("Abilities.Earth.Tremorsense.SenseDelayTicks", 0), 0, 1200);
		senseRange = getConfig().getDouble("Abilities.Earth.Tremorsense.SenseRange", 23);
		blindMultiplier = getConfig().getDouble("Abilities.Earth.Tremorsense.BlindMultiplier", 5);
		sandMultiplier = getConfig().getDouble("Abilities.Earth.Tremorsense.SandMultiplier", .4);
		earthOnly = getConfig().getBoolean("Abilities.Earth.Tremorsense.EarthOnly", false);
		senseWaves = getConfig().getBoolean("Abilities.Earth.Tremorsense.SenseWaves", true);
		senseEarthbending = getConfig().getBoolean("Abilities.Earth.Tremorsense.SenseEarthbending", true);
		improvedWaves = getConfig().getBoolean("Abilities.Earth.Tremorsense.ImprovedWaves", true);
		shockwaveRange = getConfig().getDouble("Abilities.Earth.Tremorsense.ShockwaveRange", 8);
	}

	private void activate() {
		final Block block = this.player.getLocation().subtract(0, 1, 0).getBlock();
		if (!this.player.isOnGround() || !this.validSupport(block)) return;
		for (int i = -this.radius; i <= this.radius; i++) {
			for (int j = -this.radius; j <= this.radius; j++) {
				boolean earth = false;
				boolean foundAir = false;
				Block smokeBlock = null;

				for (int k = 0; k <= this.maxDepth; k++) {
					final Block blocki = block.getRelative(BlockFace.EAST, i).getRelative(BlockFace.NORTH, j).getRelative(BlockFace.DOWN, k);
					// An unavailable or protected cell stops this column; it cannot reveal what is beneath.
					if (!loaded(blocki.getLocation()) || RegionProtection.isRegionProtected(this, blocki.getLocation())) {
						break;
					}
					if (this.isEarthbendable(blocki) && !earth) {
						earth = true;
						smokeBlock = blocki;
					} else if (!this.isEarthbendable(blocki) && earth) {
						foundAir = ElementalAbility.isAir(blocki.getType());
						break;
					} else if (!this.isEarthbendable(blocki) && !earth && !ElementalAbility.isAir(blocki.getType())) {
						break;
					}
				}
				if (foundAir && smokeBlock != null) {
					final Location marker = smokeBlock.getLocation().add(0, 1, 0);
					if (loaded(marker) && !RegionProtection.isRegionProtected(this, marker)) {
						this.player.playEffect(marker, Effect.SMOKE, 4);
					}
				}
			}
		}
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean validSupport(final Block support) {
		final Location at = support.getLocation();
		return loaded(at) && support.getWorld().equals(this.player.getWorld()) && support.getType().isSolid()
				&& !support.isLiquid() && this.isEarthbendable(support) && !RegionProtection.isRegionProtected(this, at);
	}

	private boolean canGlow() {
		return this.player.isOnline() && this.player.isValid() && !this.player.isDead() && this.player.getGameMode() != GameMode.SPECTATOR
				&& this.isEnabled() && this.bPlayer != null && this.bPlayer.isTremorSensing() && this.bPlayer.canBendPassive(this)
				&& this.bPlayer.canBind(this) && this.bPlayer.isElementToggled(this.getElement())
				&& (this.bPlayer.isToggled()
					|| !ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"))
				&& !this.bPlayer.isChiBlocked() && !this.bPlayer.isParalyzed() && !this.bPlayer.isBloodbent()
				&& !this.bPlayer.isControlledByMetalClips();
	}

	private void tryToSetGlowBlock() {
		if (this.block != null && !this.player.getWorld().equals(this.block.getWorld())) {
			this.remove();
			return;
		}
		if (!this.player.isOnGround()) {
			this.discardGlowBlock();
			return;
		}
		final Location at = this.player.getLocation().subtract(0, 1, 0);
		if (!loaded(at) || RegionProtection.isRegionProtected(this, at)) {
			this.discardGlowBlock();
			return;
		}
		final Block standBlock = at.getBlock();
		if (this.validSupport(standBlock) && !(standBlock.getBlockData() instanceof Slab)) {
			if (!standBlock.equals(this.block)) {
				this.revertGlowBlock();
				this.block = standBlock;
			}
			if (!this.glowing) this.showGlowBlock();
		} else if (this.block != null
				&& (!this.validSupport(this.block) || this.stickyRange <= 0
					|| at.distanceSquared(this.block.getLocation()) > (double)this.stickyRange * this.stickyRange)) {
			this.discardGlowBlock();
		}
	}

	private void discardGlowBlock() {
		this.revertGlowBlock();
		this.block = null;
	}

	private boolean wantsSense() {
		return player.isSneaking() || player.hasPotionEffect(PotionEffectType.BLINDNESS);
	}

	// Contact memory stores only expiry. Each private marker requires a current, visible, permitted target.
	private void sense(final Location feet) {
		if (this.player.hasPotionEffect(PotionEffectType.DARKNESS)
				|| Smokescreen.getBlindedToAbility().containsKey(this.player.getName())) {
			senseUntil = sneakSince = -1;
			contacts.clear();
			pulses.clear();
			return;
		}
		final long now = this.getRunningTicks();
		final boolean blind = this.player.hasPotionEffect(PotionEffectType.BLINDNESS);
		boolean contact = wantsSense() && grounded(player, feet);
		if (blind || !contact) sneakSince = -1;
		else if (sneakSince < 0) sneakSince = now;
		if (contact && (blind || now - sneakSince >= senseDelay)) senseUntil = now + senseDuration;
		if (now > senseUntil || senseRange <= 0) { contacts.clear(); pulses.clear(); return; }
		contacts.values().removeIf(until -> until < now);
		Block support = feet.clone().subtract(0, .06, 0).getBlock();
		if (support.getType() == Material.SNOW && support.getY() > support.getWorld().getMinHeight()) support = support.getRelative(BlockFace.DOWN);
		final double range = Math.clamp(senseRange * (blind ? blindMultiplier : 1)
				* (isSand(support) ? sandMultiplier : 1), 1, 115);
		if (!Double.isFinite(range)) { pulses.clear(); return; }
		currentRange = range;
		if (!pulses.isEmpty()) {
			remainingSamples = 768;
			Set<Block> drawn = new HashSet<>();
			for (TerrainPulse pulse : List.copyOf(pulses)) {
				if (isRemoved()) return;
				if (!pulse.advance(drawn)) pulses.remove(pulse);
			}
		}
		if ((now + this.player.getEntityId()) % 3 != 0) return;
		if (blind && senseEarthbending) activity(feet, range * range);
		if (isRemoved() || player.getWorld() != castWorld) return;
		final var filter = GeneralMethods.getEntityFilter();
		final var candidates = new ArrayList<LivingEntity>();
		int inspected = 0;
		for (var entity : feet.getWorld().getNearbyEntities(feet, range, range, range)) {
			if (++inspected > 128) break;
			if (!(entity instanceof LivingEntity target) || target == this.player || target instanceof ArmorStand
					|| !filter.test(target) || target.isDead() || target.isInvisible() || target.hasMetadata("NPC")
					|| target instanceof Player other && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)
					|| target.getLocation().distanceSquared(feet) > range * range) continue;
			candidates.add(target);
		}
		candidates.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(feet)));
		int shown = 0;
		for (int i = 0; i < candidates.size() && shown < 64; i++) {
			final var target = candidates.get(i);
			final Location at = target.getLocation();
			if (this.isRemoved() || feet.getWorld() != this.player.getWorld()) return;
			if (at.getWorld() != feet.getWorld() || !this.player.canSee(target) || !target.getTrackedBy().contains(this.player)
					|| !EarthAim.loaded(at) || RegionProtection.isRegionProtected(this, at)) continue;
			var id = target.getUniqueId();
			if (!grounded(target, at) || contacts.size() >= 64 && !contacts.containsKey(id)) continue;
			final Location marker = at.clone().add(0, .12, 0);
			if (!clearSight(marker) || !this.player.hasLineOfSight(target) || this.isRemoved()) continue;
			contacts.put(id, now + senseDuration);
			this.player.spawnParticle(Particle.BLOCK, marker, 1, .08, .02, .08, 0, FOOTSTEP);
			shown++;
		}
	}

	// A stationary caster can have a moving effect. Do not retain these locations in contact memory.
	private void activity(Location feet, double rangeSquared) {
		Set<Block> shown = new HashSet<>();
		int inspected = 0, candidates = 0;
		for (var active : getAbilitiesByInstances()) {
			if (++inspected > 256 || shown.size() >= 16 || isRemoved() || player.getWorld() != castWorld) break;
			if (!(active instanceof EarthAbility cast) || cast instanceof PassiveAbility || cast instanceof Tremorsense
					|| cast instanceof AddonAbility || !cast.isStarted() || cast.isRemoved()) continue;
			Player owner = cast.getPlayer();
			if (owner == null || owner == player || !owner.isOnline() || owner.getWorld() != castWorld) continue;
			Location at = cast.getLocation();
			if (at == null || at.getWorld() != castWorld || !Double.isFinite(at.distanceSquared(feet))
					|| at.distanceSquared(feet) > rangeSquared || !EarthAim.loaded(at)) continue;
			if (++candidates > 64) break;
			at = at.clone();
			Block cell = at.getBlock();
			if (shown.contains(cell) || !visibleActor(owner, feet, rangeSquared)
					|| RegionProtection.isRegionProtected(this, at) || !EarthAim.loaded(at)) continue;
			// These two locations may be a restrained entity's feet, independent of caster visibility.
			LivingEntity held = cast instanceof MetalClips clips ? clips.getTargetEntity()
					: cast instanceof EarthGrab grab ? grab.getTarget() : null;
			if (held != null && !visibleActor(held, feet, rangeSquared) || !EarthAim.loaded(at)) continue;
			Location marker = cell.isPassable() ? at.clone() : cell.getLocation().add(.5, 1.05, .5);
			if (feet.distanceSquared(marker) > rangeSquared || !clearSight(marker) || cast.isRemoved()
					|| cast.getPlayer() != owner || isRemoved() || player.getWorld() != castWorld
					|| !observable(owner) || held != null && !observable(held)
					|| !player.hasPotionEffect(PotionEffectType.BLINDNESS)) continue;
			player.spawnParticle(Particle.DUST_PLUME, marker, 1, .07, .06, .07, 0);
			shown.add(cell);
		}
	}

	private boolean visibleActor(LivingEntity actor, Location feet, double rangeSquared) {
		Location at = actor.getLocation();
		return observable(actor) && at.distanceSquared(feet) <= rangeSquared && EarthAim.loaded(at)
				&& !RegionProtection.isRegionProtected(this, at) && clearSight(at.add(0, .12, 0))
				&& player.getWorld() == castWorld && actor.getWorld() == castWorld && player.hasLineOfSight(actor);
	}

	boolean observable(LivingEntity actor) {
		return actor.getWorld() == castWorld && !(actor instanceof ArmorStand) && !actor.isInvisible()
				&& !actor.isDead() && !actor.hasMetadata("NPC")
				&& (!(actor instanceof Player other) || other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR)
				&& GeneralMethods.getEntityFilter().test(actor) && player.canSee(actor) && actor.getTrackedBy().contains(player);
	}

	void receive(Player actor, Location origin, TremorEvents.Kind kind) {
		if (!senseWaves || pulses.size() >= 4 || isRemoved() || !isStarted() || getRunningTicks() > senseUntil
				|| currentRange <= 0 || origin.getWorld() != castWorld || castWorld != player.getWorld()) return;
		if (kind == TremorEvents.Kind.FALL || kind == TremorEvents.Kind.MOVE) {
			if (!grounded(actor, actor.getLocation())) return;
			if (kind == TremorEvents.Kind.FALL && actor != player) {
				// A long descent may outlast contact memory. Only fresh, visible footing can renew it.
				var id = actor.getUniqueId();
				if (contacts.size() >= 64 && !contacts.containsKey(id)
						|| !visibleActor(actor, player.getLocation(), currentRange * currentRange)) return;
				contacts.put(id, getRunningTicks() + senseDuration);
			}
			origin = origin.clone();
			origin.setY(origin.getBlockY());
		}
		if (actor != player && !contacts.containsKey(actor.getUniqueId())
				|| !canObserve(actor, origin, kind) || isRemoved() || pulses.size() >= 4) return;
		pulses.add(new TerrainPulse(actor, origin, kind));
	}

	private boolean canObserve(Player actor, Location origin, TremorEvents.Kind kind) {
		if (!actor.isOnline() || !actor.isValid() || actor.isDead() || actor.getWorld() != player.getWorld()
				|| origin.getWorld() != player.getWorld() || !EarthAim.loaded(origin)
				|| origin.distanceSquared(player.getLocation()) > (currentRange + 6) * (currentRange + 6)
				|| RegionProtection.isRegionProtected(this, origin)) return false;
		if (kind == TremorEvents.Kind.BREAK) {
			Location broken = origin.clone().add(0, 1, 0);
			if (!EarthAim.loaded(broken) || RegionProtection.isRegionProtected(this, broken)) return false;
		}
		if (actor == player) return true;
		Location at = actor.getLocation();
		return contacts.getOrDefault(actor.getUniqueId(), -1L) >= getRunningTicks()
				&& at.distanceSquared(player.getLocation()) <= currentRange * currentRange
				&& !actor.isInvisible() && !actor.hasMetadata("NPC") && player.canSee(actor)
				&& actor.getGameMode() != GameMode.CREATIVE && actor.getGameMode() != GameMode.SPECTATOR
				&& GeneralMethods.getEntityFilter().test(actor) && actor.getTrackedBy().contains(player)
				&& clearSight(at.add(0, .12, 0)) && player.hasLineOfSight(actor);
	}

	private enum Surface { BLOCKED, OPEN, SOLID }

	private Surface surface(Location at) {
		if (--remainingSamples < 0 || isRemoved() || at.getWorld() != player.getWorld() || !EarthAim.loaded(at)
				|| RegionProtection.isRegionProtected(this, at)) return Surface.BLOCKED;
		Block cell = at.getBlock();
		if (com.projectsevenhavens.util.TempBlock.isTempBlock(cell)) return Surface.BLOCKED;
		if (cell.getType().isAir()) return Surface.OPEN;
		if (cell.getType() == Material.SNOW) return EarthLayers.openSurface(this, cell) ? Surface.OPEN : Surface.BLOCKED;
		if (cell.isLiquid() || isWater(cell.getBlockData()) || cell.getState() instanceof org.bukkit.block.TileState)
			return Surface.BLOCKED;
		if (!cell.getType().isSolid()) return Surface.OPEN;
		return earthOnly && !isEarthbendable(cell) ? Surface.BLOCKED : Surface.SOLID;
	}

	// Each cast owns its rays and advances them on the ability clock. No entity or global render task is needed.
	private final class TerrainPulse {
		private record Ray(Location point, double dx, double dz) {}
		private final Player source;
		private final Location origin;
		private final TremorEvents.Kind kind;
		private final List<Ray> rays = new ArrayList<>();
		private final boolean contour;
		private final int duration;
		private int age;

		TerrainPulse(Player source, Location origin, TremorEvents.Kind kind) {
			this.source = source;
			this.origin = origin.clone();
			this.kind = kind;
			boolean movement = kind == TremorEvents.Kind.MOVE;
			boolean fall = kind == TremorEvents.Kind.FALL;
			contour = improvedWaves && (movement || fall);
			duration = movement ? (improvedWaves ? 20 : 10) : fall ? 14 : 6;
			double radius = movement ? (improvedWaves ? 15 : 7) : fall ? (improvedWaves ? shockwaveRange : 10) : 2;
			if (!Double.isFinite(radius)) return;
			double step = Math.clamp(radius, .1, 115) / duration;
			int angle = movement || fall ? (improvedWaves ? 10 : 15) : 20;
			for (int degrees = 0; degrees < 360; degrees += angle) {
				double radians = Math.toRadians(degrees);
				rays.add(new Ray(origin.clone(), Math.cos(radians) * step, Math.sin(radians) * step));
			}
		}

		boolean advance(Set<Block> drawn) {
			if (age++ >= duration || !canObserve(source, origin, kind) || isRemoved()) return false;
			if (source != player && !clearSight(origin.clone().add(0, 1.04, 0))) return false;
			rays.removeIf(ray -> !advanceRay(ray, drawn));
			return !rays.isEmpty() && age < duration;
		}

		private boolean advanceRay(Ray ray, Set<Block> drawn) {
			Location point = ray.point();
			if (!contour) point.add(ray.dx(), 0, ray.dz());
			Surface here = surface(point);
			if (here == Surface.BLOCKED) return false;
			if (here == Surface.SOLID && drawn.size() < 64 && drawn.add(point.getBlock())) {
				Location marker = point.getBlock().getLocation().add(.5, 1.04, .5);
				if (clearSight(marker) && !isRemoved()) player.spawnParticle(Particle.BLOCK, marker, 1, 0, 0, 0, 0, FOOTSTEP);
			}
			if (!contour) return true;
			Surface above = surface(point.clone().add(0, 1, 0));
			if (above == Surface.BLOCKED) return false;
			if (above == Surface.SOLID) { point.add(0, 1, 0); return true; }
			point.add(ray.dx(), 0, ray.dz());
			Surface next = surface(point.clone().add(0, 1, 0));
			if (next == Surface.BLOCKED) return false;
			if (next == Surface.SOLID) { point.add(0, 1, 0); return true; }
			for (int depth = 0; depth <= 30; depth++) {
				Surface below = surface(point);
				if (below != Surface.OPEN) return below == Surface.SOLID;
				point.subtract(0, 1, 0);
			}
			return false;
		}
	}

	private boolean grounded(LivingEntity body, Location at) {
		if (!body.isOnGround() || !EarthAim.loaded(at) || RegionProtection.isRegionProtected(this, at)) return false;
		final Location below = at.clone().subtract(0, .06, 0);
		if (!EarthAim.loaded(below)) return false;
		final Block footprint = below.getBlock();
		if (footprint.getType() == Material.SNOW && (footprint.getY() <= at.getWorld().getMinHeight()
				|| !EarthLayers.openSurface(this, footprint))) return false;
		final Block floor = footprint.getType() == Material.SNOW ? footprint.getRelative(BlockFace.DOWN) : footprint;
		if (!floor.getType().isSolid() || floor.isLiquid() || isWater(floor.getBlockData())
				|| floor.getState() instanceof org.bukkit.block.TileState || com.projectsevenhavens.util.TempBlock.isTempBlock(floor)
				|| earthOnly && !isEarthbendable(floor) || RegionProtection.isRegionProtected(this, below)
				|| footprint != floor && RegionProtection.isRegionProtected(this, floor.getLocation())) return false;
		final var bounds = body.getBoundingBox().expand(.08);
		for (var shape : footprint.getCollisionShape().getBoundingBoxes()) {
			if (shape.clone().shift(footprint.getX(), footprint.getY(), footprint.getZ()).overlaps(bounds)) return true;
		}
		return false;
	}

	private boolean clearSight(Location marker) {
		final Location eye = this.player.getEyeLocation();
		if (eye.getWorld() != marker.getWorld() || !EarthAim.loaded(eye) || !EarthAim.loaded(marker)
				|| RegionProtection.isRegionProtected(this, marker)) return false;
		final var direction = marker.toVector().subtract(eye.toVector());
		final double distance = direction.length();
		if (distance < .01 || distance > 117) return false;
		// Avoid ray traces loading adjacent chunks, including at a diagonal corner.
		final int maxX = Math.max(eye.getBlockX(), marker.getBlockX()) >> 4;
		final int maxZ = Math.max(eye.getBlockZ(), marker.getBlockZ()) >> 4;
		for (int x = Math.min(eye.getBlockX(), marker.getBlockX()) >> 4; x <= maxX; x++) {
			for (int z = Math.min(eye.getBlockZ(), marker.getBlockZ()) >> 4; z <= maxZ; z++) {
				if (!eye.getWorld().isChunkLoaded(x, z)) return false;
			}
		}
		return eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.ALWAYS, false) == null;
	}

	public boolean canBreak() {
		return canBreak;
	}

	public void setUpBreaking() {
		this.canBreak = true;
		this.breakBlock = this.block;
		revertGlowBlock();
	}

	public void revertGlowBlock() {
		if (this.glowing && this.block != null && this.player.isOnline() && this.player.getWorld().equals(this.block.getWorld())
				&& loaded(this.block.getLocation())) {
			this.player.sendBlockChange(this.block.getLocation(), this.block.getBlockData());
		}
		this.glowing = false;
	}

	public void showGlowBlock() {
		if (this.block != null && this.player.isOnGround() && this.validSupport(this.block)) {
			if (this.canBreak && this.block.getX() == this.breakBlock.getX() && this.block.getZ() == this.breakBlock.getZ()) {
				return;
			}
			this.canBreak = false;
			this.player.sendBlockChange(this.block.getLocation(), Material.GLOWSTONE.createBlockData());
			this.glowing = true;
		}
	}

	/**
	 * @return True if Tremorsense has a light right now
	 */
	public boolean isGlowing() {
		return this.glowing;
	}

	@Override
	public void remove() {
		listening = null;
		super.remove();
		contacts.clear();
		pulses.clear();
		this.revertGlowBlock();
	}

	@Override
	public void progress() {
		if (listening != null) {
			GroundListening attempt = listening;
			if (!attempt.valid()) listening = null;
			else if (attempt.done()) {
				String cue = attempt.cue();
				if (listening == attempt && !isRemoved()) player.sendMessage(com.projectsevenhavens.Element.EARTH.getColor() + cue);
				listening = null;
			}
			return;
		}
		final Location feet = this.player.getLocation();
		if (player.getWorld() != castWorld || !this.canGlow() || !EarthAim.loaded(feet)
				|| RegionProtection.isRegionProtected(this, feet)) {
			this.remove();
		} else {
			if (feet.getBlock().getLightLevel() > lightThreshold) {
				discardGlowBlock();
				if (!wantsSense() && getRunningTicks() > senseUntil) { remove(); return; }
			} else this.tryToSetGlowBlock();
			if (!this.isRemoved()) this.sense(feet);
		}
	}

	public static void manage(final Server server) {
		for (final Player player : server.getOnlinePlayers()) {
			// Check the cheap physical conditions before resolving passive permissions.
			if (!player.isOnGround() || hasAbility(player, Tremorsense.class)) continue;
			Location feet = player.getLocation();
			if (!loaded(feet)) continue;
			if (!player.isSneaking() && !player.hasPotionEffect(PotionEffectType.BLINDNESS)
					&& feet.getBlock().getLightLevel() >= (byte) getConfig().getInt("Abilities.Earth.Tremorsense.LightThreshold")) continue;
			if (canTremorSense(player)) new Tremorsense(player, false);
		}
	}

	public static boolean canTremorSense(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

		final Tremorsense this_ = (Tremorsense) getAbility(Tremorsense.class);

		if (this_ != null && bPlayer != null && this_.isEnabled() && bPlayer.canBendPassive(this_) && bPlayer.canUsePassive(this_)) {
			return true;
		}

		return false;
	}

	@Override
	public String getName() {
		return "Tremorsense";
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	public byte getLightThreshold() {
		return this.lightThreshold;
	}

	public void setLightThreshold(final byte lightThreshold) {
		this.lightThreshold = lightThreshold;
	}

	public int getMaxDepth() {
		return this.maxDepth;
	}

	public void setMaxDepth(final int maxDepth) {
		this.maxDepth = maxDepth;
	}

	public int getRadius() {
		return this.radius;
	}

	public void setRadius(final int radius) {
		this.radius = radius;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
