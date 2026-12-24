package com.projectsevenhavens.firebending;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.LinkedHashMap;
import java.util.Map;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ProjectileContact;
import org.bukkit.Location;
import org.bukkit.Material;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.FluidCollisionMode;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

public class FireBlast extends FireAbility {

	private static final int MAX_TICKS = 1200;

	@Attribute("PowerFurnace")
	private boolean powerFurnace;
	private boolean showParticles;
	private boolean dissipate;
	private boolean isFireBurst = false;
	private boolean inheritsBurstAttributes;
	private boolean fireBurstIgnite;
	private int ticks;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double speedFactor;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double collisionRadius;
	@Attribute(Attribute.FIRE_TICK) @DayNightFactor
	private double fireTicks;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	private double flameRadius;
	private Random random;
	private Location location;
	private Location origin;
	private Vector direction;
	private Steering steering;
	private List<Block> safeBlocks;
	private Map<Block, TempBlock> drying = new LinkedHashMap<>();
	private BurstGroup group;
	private long visibleAfter = Long.MAX_VALUE;
	private boolean retiring;
	private long lastObjectPush = Long.MIN_VALUE;

	/** The last live ray retires terrain borrowed by this burst, including earlier rays. */
	static final class BurstGroup {
		final Map<Block, TempBlock> drying = new LinkedHashMap<>();
		int live;
		int ignitions;
	}

	static long blastCapacityUsed() {
		return getAbilities(FireBlastCharged.class).size() + getAbilities(FireBlast.class).stream()
				.filter(ray -> !ray.isFireBurst).limit(256).count();
	}

	static long activeBursts() {
		return getAbilities(FireBlast.class).stream().map(ray -> ray.group)
				.filter(java.util.Objects::nonNull).distinct().limit(128).count();
	}

	void joinBurst(BurstGroup group) {
		this.group = group;
		drying = group.drying;
		group.live++;
		collisionRadius = Math.clamp(collisionRadius, .05, 8);
	}

	void showAfter(long age) {
		visibleAfter = age;
	}

	@Override
	public boolean consumesSustainedStamina() {
		return !isFireBurst;
	}

	public FireBlast(final Location location, final Vector direction, final Player player, final double damage, final List<Block> safeBlocks) {
		this(location, direction, player, damage, safeBlocks, null);
	}

	FireBlast(final Location location, final Vector direction, final Player player, final double damage, final List<Block> safeBlocks, FireBurst parent) {
		super(player);

		if (bPlayer == null || !loaded(location) || player.getWorld() != location.getWorld() || immersed(location.getBlock())) {
			return;
		}

		this.setFields(true);
		this.safeBlocks = safeBlocks;
		this.damage = damage;
		// Inherit the parent's final values before start() caches attributes for future recalculation.
		if (parent != null) {
			inheritsBurstAttributes = true;
			range = Math.clamp(parent.getRange(), .1, 128);
		}
		this.location = location.clone();
		this.origin = location.clone();
		this.direction = direction.clone().normalize();

		this.start(false);
	}

	public boolean inheritsBurstAttributes() {
		return inheritsBurstAttributes;
	}
	
	public FireBlast(final Player player) {
		super(player);

		if (this.bPlayer == null || this.bPlayer.isOnCooldown("FireBlast") || FireBlastCharged.isCharging(player)
				|| blastCapacityUsed() >= 256) return;
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!loaded(eye) || immersed(eye.getBlock()) || RegionProtection.isRegionProtected(this, eye)) return;

		this.setFields(false);
		this.isFireBurst = false;
		this.safeBlocks = new ArrayList<>();
		this.location = eye.clone();
		this.origin = eye.clone();
		this.direction = eye.getDirection().normalize();
		steering = new Steering();
		// Sweep the opening offset on the first tick, before any target behind it can be hit.

		this.start();
		if (isStarted() && !isRemoved()) this.bPlayer.addCooldown("FireBlast", this.cooldown);
	}

	private void setFields(boolean burst) {
		this.isFireBurst = burst;
		this.powerFurnace = true;
		this.showParticles = true;
		this.fireBurstIgnite = getConfig().getBoolean("Abilities.Fire.FireBurst.Ignite");
		this.dissipate = getConfig().getBoolean("Abilities.Fire.FireBlast.Dissipate");
		String base = "Abilities.Fire.FireBlast.";
		String mode = burst ? "Abilities.Fire.FireBurst." : base;
		this.cooldown = getConfig().getLong(base + "Cooldown");
		this.range = getConfig().getDouble(mode + "Range", getConfig().getDouble(base + "Range"));
		this.speed = getConfig().getDouble(mode + "Speed", getConfig().getDouble(base + "Speed"));
		this.collisionRadius = getConfig().getDouble(mode + "CollisionRadius", getConfig().getDouble(base + "CollisionRadius"));
		this.fireTicks = getConfig().getDouble(mode + "FireTicks", getConfig().getDouble(base + "FireTicks"));
		this.knockback = getConfig().getDouble(mode + "Knockback", getConfig().getDouble(base + "Knockback"));
		this.flameRadius = getConfig().getDouble(mode + "FlameParticleRadius", getConfig().getDouble(base + "FlameParticleRadius"));
		this.damage = getConfig().getDouble(mode + "Damage");
		this.random = new Random();
	}

	private void advanceLocation(java.util.Collection<Entity> candidates) {
		if (this.isFireBurst) {
			this.flameRadius += 0.06;
		}

		if (this.showParticles) {
			playFirebendingParticles(this.location, 6, this.flameRadius, this.flameRadius, this.flameRadius);
		}

		emitFirebendingLight(this.location);

		sweep(candidates, speedFactor);
		if (!isRemoved() && this.random.nextInt(4) == 0) playFirebendingSound(this.location);
	}

	/** Direct casts can follow small corrections. Spend a finite angle so sweeping the view cannot orbit a shot. */
	static final class Steering {
		private double remaining = Math.toRadians(8);

		Vector step(Player caster, Vector heading) {
			if (remaining <= 0) return heading;
			Vector look = GeneralMethods.getBendingEye(caster).getDirection();
			double alignment = heading.dot(look);
			if (!(alignment > 0 && alignment < 1 - 1e-10)) return heading;
			double turn = Math.min(remaining, Math.min(Math.toRadians(.75), Math.acos(alignment)));
			remaining -= turn;
			Vector sideways = look.subtract(heading.clone().multiply(alignment)).normalize();
			return heading.clone().multiply(Math.cos(turn)).add(sideways.multiply(Math.sin(turn))).normalize();
		}
	}

	private void sweep(java.util.Collection<Entity> candidates, double distance) {
		int steps = Math.max(1, (int) Math.ceil(distance / .2));
		Vector step = direction.clone().multiply(distance / steps);
		Block previousCell = null;
		for (int i = 0; i < steps; i++) {
			Location next = location.clone().add(step);
			if (!hasLoadedPath(location, next)
					|| next.distanceSquared(origin) > range * range || RegionProtection.isRegionProtected(this, next)
					|| AirShield.blocksAttack(this, next) || FireShield.isWithinShield(next, player)) {
				remove();
				return;
			}
			Block contact = BlockSource.fireObstacle(location, direction, step.length());
			if (!isFireBurst && contact != null && touchesEarthBlast(this, contact, location, direction, step.length())) {
				remove();
				return;
			}
			if (isRemoved()) return;
			if (contact == null) contact = next.getBlock();
			if (contact != null && !contact.equals(previousCell) && !checkLocation(contact, next)) return;
			if (isRemoved()) return;
			if ((!isFireBurst && TeamContact.sample(this, next)) || reactAt(next, direction)) { remove(); return; }
			previousCell = contact;
			Location from = location;
			location = next;
			checkTargets(candidates, from);
			if (isRemoved()) return;
		}
	}

	/** Both direct and legacy EarthBlast have a solid head. Meet its exposed face before wall impact. */
	static boolean touchesEarthBlast(FireAbility cast, Block block, Location from, Vector direction, double distance) {
		TempBlock layer = TempBlock.get(block);
		EarthBlast earth;
		if (layer == null) {
			Player partner = TeamComboManager.partner(cast.getPlayer());
			if (partner == null) return false;
			earth = getAbilities(partner, EarthBlast.class).stream()
					.filter(shot -> shot.liveLegacyStone(block)).findFirst().orElse(null);
			if (earth == null) return false;
		} else {
			if (!(layer.getAbility().orElse(null) instanceof EarthBlast shot)
					|| shot.isRemoved() || !shot.isProgressing() || shot.isSettingUp() || !layer.isExposed()
					|| !BlockSource.loaded(shot.getLocation()) || !block.equals(shot.getLocation().getBlock())) return false;
			earth = shot;
		}
		var hit = block.rayTrace(from, direction, distance + 1e-6, FluidCollisionMode.NEVER);
		if (hit == null) return false;
		Location face = hit.getHitPosition().toLocation(from.getWorld());
		face.subtract(direction.clone().normalize().multiply(Math.min(1e-5, from.distance(face))));
		return CastChecks.permitted(cast, block.getLocation()) && CastChecks.permitted(earth, block.getLocation())
				&& CastChecks.permitted(cast, face) && !AirShield.blocksAttack(cast, from, face)
				&& !FireShield.isWithinShield(face, cast.getPlayer()) && !earth.isRemoved()
				&& (layer == null ? earth.liveLegacyStone(block) : layer.isExposed())
				&& TeamContact.sample(cast, face);
	}

	public boolean checkLocation(Block block) {
		return checkLocation(block, null);
	}

	private boolean checkLocation(Block block, Location next) {
		if (!loaded(block.getLocation()) || RegionProtection.isRegionProtected(this, block.getLocation())) {
			this.remove();
			return false;
		}
		if (immersed(block)) {
			if (block.isLiquid() && !BlockSource.liquidStopsFire(block)) return true;
			remove();
			return false;
		}
		if (isIce(block) && TerrainReactions.thaw(this, block)) {
			remove();
			return false;
		}
		dryProjectileBlock(block, location, drying);
		for (org.bukkit.block.BlockFace face : java.util.List.of(org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN,
				org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.EAST)) {
			Block neighbor = block.getRelative(face);
			if (hasLoadedPath(location, neighbor.getLocation().add(.5, .5, .5))
					&& TerrainReactions.snow(neighbor.getType())) dryProjectileBlock(neighbor, location, drying);
		}
		if (!block.isPassable()) {
			if (this.powerFurnace && block.getState() instanceof Furnace furnace) {
				heatFurnace(block, furnace);
			} else if (block.getBlockData() instanceof Campfire campfire) {
				if(!campfire.isLit()) {
					if(block.getType() != Material.SOUL_CAMPFIRE || bPlayer.canUseSubElement(SubElement.BLUE_FIRE)) {
						campfire.setLit(true);
						block.setBlockData(campfire);
					}
				}
			} else if (safeToInspectFire(this.location) && isIgnitable(this.location.getBlock())) {
				if (!this.isFireBurst || this.fireBurstIgnite) {
					this.ignite(this.location);
				}
			} else if (block.getType() == Material.WET_SPONGE) {
				dryContactedBlock(block, this.location, this);
			}
			if (next != null && showParticles && !isFireBurst && group == null && !drying.containsKey(block)) {
				wallImpact(this, block, location, next);
			}
			this.remove();
			return false;
		}
		return true;
	}

	/** Cosmetic only. A stopped shot must actually cross a solid face, even on partial blocks. */
	public static void wallImpact(FireAbility cast, Block block, Location from, Location to) {
		if (!CastChecks.active(cast) || from.getWorld() != block.getWorld() || !CastChecks.permitted(cast, block.getLocation())
				|| !hasLoadedPath(from, to) || !block.getType().isSolid() || block.isPassable()
				|| immersed(from.getBlock()) || immersed(block) || isIce(block) || isSnow(block) || isPlant(block)
				|| block.getType() == Material.WET_SPONGE || TempBlock.isTempBlock(block)
				|| block.getState() instanceof org.bukkit.block.TileState) return;
		Vector step = to.toVector().subtract(from.toVector());
		double distance = step.length();
		if (distance < .000001) return;
		// Include a step that ends exactly on the leading face of this cell.
		var hit = block.rayTrace(from, step.normalize(), distance + .000001, FluidCollisionMode.NEVER);
		if (hit == null) return;
		Location face = hit.getHitPosition().toLocation(from.getWorld());
		if (AirShield.blocksAttack(cast, from, face)) return;
		for (FireShield shield : getAbilities(FireShield.class)) {
			if (shield.getPlayer() != cast.getPlayer() && shield.intercepts(cast, face)) return;
		}
		if (!CastChecks.active(cast)) return;
		Material accent = cast instanceof LightningAbility ? Material.LIGHT_BLUE_CONCRETE_POWDER
				: cast.getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK;
		ExplosionDebris.burst(cast, face, accent);
	}

	/** Check the live furnace and its inventory again after protection hooks, including smokers and blast furnaces. */
	private void heatFurnace(Block block, Furnace furnace) {
		String ability = isFireBurst ? "FireBurst" : "FireBlast";
		int desired = Math.clamp(getConfig().getInt("Abilities.Fire." + ability + ".FurnaceHeatTicks", 800), 0, 1200);
		int burn = furnace.getBurnTime();
		if (burn < 0 || burn >= desired || TempBlock.isTempBlock(block)) return;
		var before = furnace.getSnapshotInventory().getContents();
		if (RegionProtection.isRegionProtected(this, block.getLocation()) || isRemoved() || !player.isOnline()
				|| player.isDead() || block.getWorld() != player.getWorld() || !loaded(block.getLocation())
				|| TempBlock.isTempBlock(block) || !(block.getState() instanceof Furnace current)
				|| !current.getBlockData().equals(furnace.getBlockData()) || current.getBurnTime() != burn
				|| !java.util.Arrays.equals(current.getSnapshotInventory().getContents(), before)) return;
		current.setBurnTime((short) desired);
		if (current.update(false, false)) return;
		// Only undo our own partial write. Never install an old inventory over a later edit.
		if (loaded(block.getLocation()) && block.getType() == furnace.getType()
				&& block.getState() instanceof Furnace partial && partial.getBurnTime() == desired) {
			partial.setBurnTime((short) burn);
			partial.update(false, false);
		}
	}

	@Override
	public void remove() {
		if (retiring || isRemoved()) return;
		retiring = true;
		try {
			if (group == null || --group.live == 0) revertProjectileDrying(drying);
		} finally {
			super.remove();
		}
	}
	private boolean movableContact(Entity entity) {
		if (!entity.isValid() || entity.isDead() || entity.getWorld() != location.getWorld()
				|| entity.isInsideVehicle() || BendingBoardManager.blocksFriendlyFire(player, entity)
				|| entity.hasMetadata("BendingImmunity") || entity.isInvulnerable()
				|| !loaded(entity.getLocation()) || RegionProtection.isRegionProtected(this, entity.getLocation())) return false;
		// Avoid moving displays, markers, passengers and occupied vehicles.
		if (entity instanceof org.bukkit.entity.Projectile projectile) {
			if (projectile.getShooter() instanceof Entity owner && (owner.equals(player)
					|| BendingBoardManager.blocksFriendlyFire(player, owner)
					|| owner instanceof LivingEntity living && !canAffectTarget(this, living))) return false;
			return !projectile.isOnGround();
		}
		return entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.ExperienceOrb
				|| entity instanceof org.bukkit.entity.Vehicle && entity.getPassengers().isEmpty();
	}

	private void checkTargets(java.util.Collection<Entity> candidates, Location from) {
        if (com.projectsevenhavens.airbending.AirShield.blocksAttack(this, location) || FireShield.isWithinShield(location, player)) {
            remove();
            return;
        }
		Entity closest = null;
		double nearestDistance = Double.POSITIVE_INFINITY;
		// Burst flames grow in flight. Two particle spreads cover the visible core of each ray.
		double extent = ProjectileContact.radius(collisionRadius, Math.max(.125, 2 * flameRadius));
        for (Entity entity : candidates) {
			double entry = ProjectileContact.entryDistanceSquared(from, location, extent, entity.getBoundingBox());
			if (!Double.isFinite(entry) || entry > nearestDistance
					|| entry == nearestDistance && closest != null && entity.getEntityId() >= closest.getEntityId()) continue;
			if (entity instanceof LivingEntity living ? !loaded(living.getLocation()) || !canAffectTarget(this, living)
					: !movableContact(entity)) continue;
			Vector center = entity.getBoundingBox().getCenter();
			Vector delta = center.subtract(location.toVector());
			double distance = delta.lengthSquared();
			if (!hasLoadedPath(location, location.clone().add(delta))) continue;
			if (distance > .0001 && location.getWorld().rayTraceBlocks(location,
					delta.clone().normalize(), Math.sqrt(distance), FluidCollisionMode.NEVER, true) != null) continue;
			closest = entity;
			nearestDistance = entry;
		}
		if (closest == null || isRemoved()) return;
		if (!(closest instanceof LivingEntity nearest)) {
			Entity object = closest;
			if (knockback <= 0 || lastObjectPush == getCurrentTick()) return;
			lastObjectPush = getCurrentTick();
			GeneralMethods.trySetVelocity(this, object, direction.clone().multiply(Math.min(5, knockback)),
					(affected, velocity) -> affected == object && !isRemoved() && movableContact(object)
							&& ProjectileContact.touches(from, location, extent, object.getBoundingBox())
							&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, object, velocity));
			return;
		}
		// A wide blast can overlap the body before its centerline reaches an attached material.
		if (reactAt(nearest.getBoundingBox().getCenter().toLocation(location.getWorld()), direction)) { remove(); return; }
		double before = nearest.getHealth() + nearest.getAbsorptionAmount();
		DamageHandler.damageEntity(nearest, damage, this);
		if (before > nearest.getHealth() + nearest.getAbsorptionAmount()) {
			if (isRemoved()) return;
			if (!loaded(nearest.getLocation()) || nearest.getWorld() != location.getWorld()
					|| !ProjectileContact.touches(from, location, extent, nearest.getBoundingBox()) || !canAffectTarget(this, nearest)) {
				remove();
				return;
			}
			final Vector impulse = direction.clone().multiply(Math.min(5, knockback));
			final LivingEntity target = nearest;
			GeneralMethods.trySetVelocity(this, target, impulse, (affected, applied) -> {
				return affected == target && !isRemoved() && target.getWorld() == location.getWorld()
						&& canAffectTarget(this, target) && ProjectileContact.touches(from, location, extent, target.getBoundingBox())
						&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, target, applied);
			});
			if (isRemoved()) return;
			if (target.getWorld() != location.getWorld() || !ProjectileContact.touches(from, location, extent, target.getBoundingBox())
					|| !canAffectTarget(this, target)) { remove(); return; }
			AirAbility.breakBreathbendingHold(nearest);
			if (fireTicks > 0) {
				FireDamageTimer.ignite(this, nearest, Math.clamp((int) (fireTicks * 20), 1, 1200));
			}
		}
		remove();
	}
	static boolean safeToInspectFire(Location point) {
		return hasLoadedPath(point.clone().subtract(1, 1, 1), point.clone().add(1, 1, 1));
	}

	private void ignite(final Location location) {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(location, this.collisionRadius)) {
			if (isRemoved() || group != null && group.ignitions >= 1024) return;
			if (!canBurnCell(block) || !isIgnitable(block) || RegionProtection.isRegionProtected(this, block.getLocation())
					|| !canBurnCell(block) || !isIgnitable(block)) continue;
			if (canFireGrief() && (isPlant(block) || isSnow(block))) {
				if (!PlantRegrowth.burn(this, block, cell -> canBurnCell(cell) && (!cell.equals(block) || isIgnitable(cell)),
						() -> createTempFire(block.getLocation()))) continue;
			} else createTempFire(block.getLocation());
			if (group != null && getFlameSource(block) == this) group.ignitions++;
		}
	}

	private boolean canBurnCell(Block block) {
		return !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == block.getWorld()
				&& safeToInspectFire(block.getLocation()) && !safeBlocks.contains(block) && !TempBlock.isTempBlock(block)
				&& (!isFireBurst || player.getLocation().distanceSquared(block.getLocation()) > 4);
	}

	private static boolean immersed(Block block) {
		return block.isLiquid() || isWater(block.getBlockData());
	}

	private static boolean loaded(Location point) {
		final var world = point.getWorld();
		return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	/** Guard every chunk touched by a short ray, including corners between the sampled endpoints. */
	static boolean hasLoadedPath(Location from, Location to) {
		final var world = from.getWorld();
		if (world != to.getWorld() || !loaded(from) || !loaded(to)) return false;
		final int minX = Math.min(from.getBlockX(), to.getBlockX()) >> 4;
		final int maxX = Math.max(from.getBlockX(), to.getBlockX()) >> 4;
		final int minZ = Math.min(from.getBlockZ(), to.getBlockZ()) >> 4;
		final int maxZ = Math.max(from.getBlockZ(), to.getBlockZ()) >> 4;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				if (!world.isChunkLoaded(x, z)) return false;
			}
		}
		return true;
	}

	@Override
	public void progress() {
		if (!loaded(this.location) || player.getWorld() != this.location.getWorld()
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this) || RegionProtection.isRegionProtected(this, this.location)) {
			this.remove();
			return;
		}

		if (!Double.isFinite(speed) || !Double.isFinite(range) || !Double.isFinite(collisionRadius)) {
			remove();
			return;
		}
		range = Math.clamp(range, .1, 128);
		collisionRadius = Math.clamp(collisionRadius, .05, 8);
		this.speedFactor = Math.clamp(this.speed / 20.0, .05, 8);
		this.ticks++;

		if (isFireBurst && getRunningTicks() >= visibleAfter) showParticles = true;
		if (this.ticks > MAX_TICKS || isFireBurst && getRunningTicks() > 1200) {
			this.remove();
			return;
		}

		if (this.location.distanceSquared(this.origin) > this.range * this.range) {
			this.remove();
			return;
		}

		boolean opening = !isFireBurst && ticks == 1;
		if (!opening && !isFireBurst && steering != null && "FireBlast".equalsIgnoreCase(bPlayer.getBoundAbilityName()))
			direction = steering.step(player, direction);
		double scanRadius = collisionRadius + speedFactor + (opening ? 1 : 0);
		var candidates = location.getWorld().getNearbyEntities(location, scanRadius, scanRadius, scanRadius);
		if (opening) sweep(candidates, 1);
		else checkTargets(candidates, location);
		if (isRemoved()) return;
		this.advanceLocation(candidates);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		boolean broke = false;
		for (final FireBlast blast : getAbilities(FireBlast.class)) {
			final Location fireBlastLocation = blast.location;
			if (location.getWorld().equals(fireBlastLocation.getWorld()) && !blast.player.equals(source)) {
				if (location.distanceSquared(fireBlastLocation) <= radius * radius) {
					blast.remove();
					broke = true;
				}
			}
		}
		if (FireBlastCharged.annihilateBlasts(location, radius, source)) {
			broke = true;
		}
		return broke;
	}

	public static ArrayList<FireBlast> getAroundPoint(final Location location, final double radius) {
		final ArrayList<FireBlast> list = new ArrayList<FireBlast>();
		for (final FireBlast fireBlast : getAbilities(FireBlast.class)) {
			final Location fireblastlocation = fireBlast.location;
			if (location.getWorld().equals(fireblastlocation.getWorld())) {
				if (location.distanceSquared(fireblastlocation) <= radius * radius) {
					list.add(fireBlast);
				}
			}
		}
		return list;
	}

	public static void removeFireBlastsAroundPoint(final Location location, final double radius) {
		for (final FireBlast fireBlast : getAbilities(FireBlast.class)) {
			final Location fireBlastLocation = fireBlast.location;
			if (location.getWorld().equals(fireBlastLocation.getWorld())) {
				if (location.distanceSquared(fireBlastLocation) <= radius * radius) {
					fireBlast.remove();
				}
			}
		}
		FireBlastCharged.removeFireballsAroundPoint(location, radius);
	}

	@Override
	public String getName() {
		return this.isFireBurst ? "FireBurst" : "FireBlast";
	}

	@Override
	public Location getLocation() {
		return this.location != null ? this.location : this.origin;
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
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isPowerFurnace() {
		return this.powerFurnace;
	}

	public void setPowerFurnace(final boolean powerFurnace) {
		this.powerFurnace = powerFurnace;
	}

	public boolean isShowParticles() {
		return this.showParticles;
	}

	public void setShowParticles(final boolean showParticles) {
		this.showParticles = showParticles;
	}

	public boolean isDissipate() {
		return this.dissipate;
	}

	public void setDissipate(final boolean dissipate) {
		this.dissipate = dissipate;
	}

	public int getTicks() {
		return this.ticks;
	}

	public void setTicks(final int ticks) {
		this.ticks = ticks;
	}

	public double getSpeedFactor() {
		return this.speedFactor;
	}

	public void setSpeedFactor(final double speedFactor) {
		this.speedFactor = speedFactor;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getFireTicks() {
		return this.fireTicks;
	}

	public void setFireTicks(final double fireTicks) {
		this.fireTicks = fireTicks;
	}

	public double getPushFactor() {
		return this.knockback;
	}

	public void setPushFactor(final double pushFactor) {
		this.knockback = pushFactor;
	}

	public Random getRandom() {
		return this.random;
	}

	public void setRandom(final Random random) {
		this.random = random;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		steering = null; // Respect explicit redirections by other abilities.
		this.direction = direction;
	}

	public static int getMaxTicks() {
		return MAX_TICKS;
	}

	public List<Block> getSafeBlocks() {
		return this.safeBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public boolean isFireBurst() {
		return this.isFireBurst;
	}

	public void setFireBurst(final boolean isFireBurst) {
		this.isFireBurst = isFireBurst;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FIRE_SHOT;
    }
}
