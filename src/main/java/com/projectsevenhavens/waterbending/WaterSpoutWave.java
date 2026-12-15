package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.combo.IceWave;

import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class WaterSpoutWave extends WaterAbility {

	public enum AbilityType {
		CLICK, SHIFT, RELEASE
	}

	public enum AnimateState {
		RISE, TOWARD_PLAYER, CIRCLE, SHRINK
	}

	private static final Map<Block, TempBlock> FROZEN_BLOCKS = new ConcurrentHashMap<>();

	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	private boolean charging;
	private boolean missingSource, shortSupply;
	private IceWave iceOwner;
	private record Frozen(TempBlock layer, boolean sphere) {}
	private final Map<Block, Frozen> frozen = new LinkedHashMap<>();
	private final java.util.Set<Block> pendingIceTrail = new java.util.HashSet<>();
	private final Map<LivingEntity, Long> pendingIceSpheres = new LinkedHashMap<>();
	private boolean iceOnly;
	private boolean moving;
	private boolean plant;
	private boolean collidable;
	private boolean revertIceSphere;
	private int progressCounter;
	private long lastProgressTick = Long.MIN_VALUE;
	private long time;
	private long chargeTick;
	private int preparedSlot;
	private World castWorld;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long revertSphereTime;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.SPEED) @DayNightFactor(factor = 1.35F)
	private double speed;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private double chargeTime;
	@Attribute("Flight" + Attribute.DURATION) @DayNightFactor
	private double flightDuration;
	@Attribute("Wave" + Attribute.RADIUS)
	private double waveRadius;
	@Attribute("IceSphere" + Attribute.RADIUS) @DayNightFactor
	private double iceSphereRadius;
	@Attribute("Thaw" + Attribute.RADIUS)
	private double thawRadius;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private double animationSpeed;
	private long trailRevertTime;
	private AbilityType type;
	private int rideTicks;
	private AnimateState animation;
	private Block sourceBlock;
	private WaterSourceVolume.Selection selected;
	private Vector direction;
	private Location origin;
	private Location location;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;
	private ConcurrentHashMap<Block, TempBlock> affectedBlocks;

	public WaterSpoutWave(final Player player, final AbilityType type) {
		super(player);

		this.charging = false;
		this.iceOnly = false;
		this.collidable = false;
		this.plant = getConfig().getBoolean("Abilities.Water.WaterSpout.Wave.AllowPlantSource");
		this.radius = Math.clamp(getConfig().getDouble("Abilities.Water.WaterSpout.Wave.Radius"), 1, 8);
		this.waveRadius = Math.clamp(getConfig().getDouble("Abilities.Water.WaterSpout.Wave.WaveRadius"), 1, 3);
		this.thawRadius = getConfig().getDouble("Abilities.Water.IceWave.ThawRadius");
		this.animationSpeed = Math.clamp(getConfig().getDouble("Abilities.Water.WaterSpout.Wave.AnimationSpeed"), .05, 2);
		this.selectRange = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.SelectRange");
		this.speed = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.Speed");
		this.damage = getConfig().getDouble("Abilities.Water.IceWave.Damage");
		this.chargeTime = getConfig().getLong("Abilities.Water.WaterSpout.Wave.ChargeTime");
		this.flightDuration = getConfig().getLong("Abilities.Water.WaterSpout.Wave.FlightDuration");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterSpout.Wave.Cooldown");
		this.revertSphereTime = getConfig().getLong("Abilities.Water.IceWave.RevertSphereTime");
		this.revertIceSphere = getConfig().getBoolean("Abilities.Water.IceWave.RevertSphere");
		this.iceSphereRadius = getConfig().getDouble("Abilities.Water.IceWave.IceSphereRadius");
		this.trailRevertTime = getConfig().getLong("Abilities.Water.WaterSpout.Wave.TrailRevertTime");
		this.affectedBlocks = new ConcurrentHashMap<>();
		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		if (this.bPlayer == null || !this.bPlayer.canBend(this) || bPlayer.isOnCooldown("WaterSpoutWave")) {
			return;
		}

		this.time = System.currentTimeMillis();
		this.type = type;
		this.castWorld = player.getWorld();
		this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;

		if (type == AbilityType.CLICK && CoreAbility.getAbility(player, WaterSpoutWave.class) != null) {
			final WaterSpoutWave wave = CoreAbility.getAbility(player, WaterSpoutWave.class);
			if (wave.type == AbilityType.SHIFT || wave.type == AbilityType.RELEASE) {
				this.remove();
				return;
			}
		}

		this.start(false);

		if (type == AbilityType.CLICK && isStarted() && !isRemoved()) {
			// Need to progress immediately for the WaterSpout check.
			this.progress();
		}
	}

	@Override
	public void progress() {
		// The click constructor selects immediately and may also start a held pull.
		// The normal tick dispatcher must not advance that first frame a second time.
		if (lastProgressTick == getCurrentTick()) return;
		lastProgressTick = getCurrentTick();
		this.progressCounter++;
		if (!ownsWave() || !charging && getRunningTicks() > 200) {
			if (!isRemoved()) this.remove();
			return;
		}

		if (CoreAbility.hasAbility(this.player, WaterSpout.class)) {
			final WaterSpout waterSpout = CoreAbility.getAbility(this.player, WaterSpout.class);
			waterSpout.remove();
		}

		if (this.type == AbilityType.CLICK) {
			if (this.origin == null) {
				this.removeOldType(this.player, AbilityType.CLICK);
				this.sourceBlock = com.projectsevenhavens.util.BlockSource.recentWater(this.player, this.selectRange, this.plant);
				sourceBlock = WaterSourceVolume.followUp(this, sourceBlock, selectRange, WaterSourceVolume.LARGE_DRAW_UNITS,
						cell -> (iceOnly ? isIcebendable(cell) || isSnow(cell) : plant || !isPlantSource(cell.getType()))
								&& cell.getY() + 1 < cell.getWorld().getMaxHeight()
								&& (cell.getRelative(BlockFace.UP).isPassable() || isWaterbendable(cell.getRelative(BlockFace.UP))));

				if (this.sourceBlock == null) {
					missingSource = plant && !iceOnly;
					this.remove();
					return;
				}

				final Block blockAbove = this.sourceBlock.getRelative(BlockFace.UP);
				if (!loaded(this.sourceBlock.getLocation()) || !loaded(blockAbove.getLocation())) {
					this.remove();
					return;
				}
				if (!blockAbove.isPassable() && !this.isWaterbendable(blockAbove)) {
					this.remove();
					return;
				}

				this.origin = this.sourceBlock.getLocation();
				this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
				if (!isSource(player, sourceBlock) || GeneralMethods.isRegionProtectedFromBuild(this, this.origin)) {
					this.remove();
					return;
				} else if (this.iceOnly && !(this.isIcebendable(this.sourceBlock) || isSnow(this.sourceBlock))) {
					this.remove();
					return;
				}
			}

			if (!validSelection()) {
				remove();
				return;
			}
			if (!WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS)) {
				shortSupply = true;
				this.remove();
				return;
			} else if (this.player.isSneaking()) {
				this.setType(AbilityType.SHIFT);
				// Let the wave win the click before attempting a pull. An immediately blocked
				// stream must not fall through to a paid column in the WaterSpout constructor.
				if (getRunningTicks() == 0) return;
			} else {
				playFocusWaterEffect(player, selected);
				return;
			}
		}
		if (this.type == AbilityType.SHIFT) {
			// A state change that did not reach the accepted release handler must not debit or launch.
			if (!this.player.isSneaking()) {
				this.remove();
				return;
			}
			this.removeOldType(this.player, AbilityType.CLICK);
			if (!charging && !advanceGathering()) return;
			if (this.animation == AnimateState.CIRCLE) {
				this.drawCircle(120, 5);
			}
			if (charging && !isRemoved()) {
				long age = getRunningTicks() - chargeTick;
				long duration = WaterPace.UTILITY.ticks(Math.round(chargeTime / 50.0)) + 1;
				var particle = isIceWave() ? org.bukkit.Particle.SNOWFLAKE : org.bukkit.Particle.SPLASH;
				ChargeParticles.gather(player.getLocation().add(0, .85, 0), age, duration, age >= duration,
						6, at -> at.getWorld().spawnParticle(particle, at, 1, 0, 0, 0, 0));
			}
		} else if (this.type == AbilityType.RELEASE) {
			if (this.animation == AnimateState.SHRINK) {
				this.radius -= (isIceWave() ? WaterPace.ATTACK : WaterPace.UTILITY).scale(.20);
				this.drawCircle(360, 15);

				if (this.radius < 1) {
					this.revertBlocks();
					this.time = System.currentTimeMillis();
					this.animation = null;
					this.rideTicks = Math.round(flightDuration / 50.0) > 1 ? 1 : 0;
				}
			} else {
				this.moving = true;
				this.collidable = true;
				if ((rideTicks >= Math.max(1, Math.round(flightDuration / 50.0))) || this.player.isSneaking()) {
					this.remove();
					return;
				}

				double rideDuration = Math.max(1, Math.round(flightDuration / 50.0));
				double currentSpeed = (isIceWave() ? WaterPace.ATTACK : WaterPace.UTILITY).scale(Math.clamp(speed, 0, 3)) * Math.max(0, 1 - rideTicks++ / rideDuration);
				Vector velocity = GeneralMethods.getBendingEye(player).getDirection().multiply(currentSpeed);
				if (!allowedRideMotion(velocity) || !GeneralMethods.tryDirectMotion(this, player, velocity,
						(target, motion) -> target == player && allowedRideMotion(motion))) {
					if (!isRemoved()) remove();
					return;
				}
				if (isRemoved() || player.getWorld() != castWorld) return;
				player.setFallDistance(0f);
				final Location feet = player.getLocation();
				if (progressCounter % 2 == 0) {
					final org.bukkit.Particle particle = isIceWave() ? org.bukkit.Particle.SNOWFLAKE : org.bukkit.Particle.SPLASH;
					for (int point = 0; point < 20; point++) {
						final double angle = rideTicks * .12 + Math.PI * 2 * point / 20;
						feet.getWorld().spawnParticle(particle, feet.getX() + Math.cos(angle) * waveRadius,
								feet.getY() + Math.sin(angle * 2) * .1, feet.getZ() + Math.sin(angle) * waveRadius,
								1, .02, .02, .02, 0);
					}
				}
				placeRideTrail(feet.clone().subtract(0, 1, 0));
				if (isRemoved() || player.getWorld() != castWorld) return;

				final IceWave owner = iceOwner;
				if (owner != null && owner.ownsRide(this)) {
					if (owner.getRunningTicks() % 3 != 0) return;
					final Location wake = feet.clone().add(0, -1, 0);
					for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(owner, wake, this.waveRadius * 1.5 + 3)) {
						if (entity instanceof LivingEntity living && iceTarget(owner, living) && !this.affectedEntities.contains(entity)
								&& living.getLocation().distanceSquared(wake) <= waveRadius * waveRadius * 2.25
								&& this.affectedEntities.size() < 128) {
							if (iceOwner != owner || !owner.ownsRide(this)) return;
							// Reserve during the damage callbacks; only a confirmed hit keeps its slot.
							this.affectedEntities.add(entity);
							boolean confirmed = false;
							try {
								confirmed = DamageHandler.damageEntityConfirmed(living, this.damage, owner);
							} finally {
								if (!confirmed && iceOwner == owner) this.affectedEntities.remove(entity);
							}
							if (iceOwner != owner || !owner.ownsIce(this)) return;
							if (confirmed) pendingIceSpheres.put(living, getCurrentTick() + 6);
							if (isRemoved()) return;
						}
					}
				}
			}
		}
	}

    @Override
    public boolean consumesSustainedStamina() {
        return charging;
    }

	private boolean allowedRideMotion(final Vector motion) {
		final double lengthSquared = motion.lengthSquared();
		if (!Double.isFinite(lengthSquared) || lengthSquared <= 1e-12 || isRemoved() || !player.isOnline()
				|| player.isDead() || player.getWorld() != castWorld
				|| type != AbilityType.RELEASE || animation == AnimateState.SHRINK) return false;
		final Location feet = player.getLocation();
		final Location eyes = player.getEyeLocation();
		final Location destination = feet.clone().add(motion);
		return loaded(eyes) && loaded(destination) && !RegionProtection.isRegionProtected(this, destination)
				&& !isRemoved() && player.getWorld() == castWorld
				&& WaterSpout.clearTravelPath(eyes, motion, .3)
				&& WaterSpout.clearTravelPath(feet.clone().add(0, .31, 0), motion, .25);
	}

	private void placeRideTrail(final Location center) {
		if (!Double.isFinite(waveRadius) || waveRadius < 0 || center.getWorld() != castWorld) return;
		center.setX(center.getBlockX());
		center.setY(center.getBlockY());
		center.setZ(center.getBlockZ());
		final IceWave owner = iceOwner;
		final double extent = owner != null ? Math.min(3, waveRadius) : Math.clamp((int) waveRadius, 1, 3);
		final double squared = extent * extent;
		final Location min = center.clone().subtract(extent, extent, extent);
		final Location max = center.clone().add(extent, extent, extent);
		for (int x = min.getBlockX(); x <= max.getBlockX(); x++) {
			for (int y = Math.max(castWorld.getMinHeight(), min.getBlockY()); y <= Math.min(castWorld.getMaxHeight() - 1, max.getBlockY()); y++) {
				for (int z = min.getBlockZ(); z <= max.getBlockZ(); z++) {
					if (isRemoved() || player.getWorld() != castWorld) return;
					final Location point = new Location(castWorld, x, y, z);
					if (point.distanceSquared(center) > squared || !loaded(point)) continue;
					final Block block = point.getBlock();
					if (!(ElementalAbility.isAir(block.getType()) || owner == null && isFire(block)) || RegionProtection.isRegionProtected(this, point)
							|| isRemoved() || player.getWorld() != castWorld || !loaded(point)) continue;
					if (owner != iceOwner || owner != null && !owner.ownsRide(this)) return;
					if (owner != null) this.createBlockDelay(block, Material.ICE, 2L);
					else this.createBlock(block, Material.WATER);
				}
			}
		}
	}

    private boolean loaded(Location point) {
        final var world = point.getWorld();
        final int y = point.getBlockY();
        return world == this.castWorld && y >= world.getMinHeight() && y < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

	/** Rise out of the selected cell, then join the forward edge of the first ring. */
	private boolean advanceGathering() {
		if (!validSelection() || bPlayer.isOnCooldown("WaterSpoutWave")) {
			remove();
			return false;
		}
		if (animation == null) {
			animation = AnimateState.RISE;
			chargeTick = getRunningTicks();
		}
		boolean rising = animation == AnimateState.RISE;
		Location goal;
		if (rising) {
			goal = origin.clone().add(.5, 2.5, .5);
		} else {
			goal = GeneralMethods.getBendingEye(player);
			goal.setPitch(0);
			direction = goal.getDirection();
			goal.add(direction.clone().multiply(radius));
		}

		var status = WaterIntake.step(this, sourceBlock, goal, !rising);
		if (status == WaterIntake.Status.BLOCKED || isRemoved()) {
			remove();
			return false;
		}
		if (status == WaterIntake.Status.MOVING) {
			location = WaterIntake.head(this);
			return false;
		}
		location = goal;
		if (rising) {
			animation = AnimateState.TOWARD_PLAYER;
			return false;
		}

		// Hold time can accrue during the pull, but only a paid ring can release into a ride.
		if (!ownsWave() || !validSelection()
				|| !WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS,
						() -> type == AbilityType.SHIFT && player.isSneaking() && ownsWave()
								&& !bPlayer.isOnCooldown("WaterSpoutWave") && Stamina.spend(this, false))
				|| isRemoved()) {
			remove();
			return false;
		}
		charging = true;
		time = System.currentTimeMillis();
		animation = AnimateState.CIRCLE;
		return true;
	}

	public void drawCircle(final double theta, final double increment) {
		final double rotateSpeed = 45;
		final var nextFrame = new LinkedHashSet<Block>();
		this.direction = GeneralMethods.rotateXZ(this.direction, rotateSpeed);
		for (double i = 0; i < theta; i += increment) {
			final Vector dir = GeneralMethods.rotateXZ(this.direction, i - theta / 2).normalize().multiply(this.radius);
			dir.setY(0);
			final Location ringPoint = this.player.getEyeLocation().add(dir);
			if (!loaded(ringPoint)) continue;
			final Block block = ringPoint.getBlock();
			this.location = block.getLocation();
			if (GeneralMethods.isRegionProtectedFromBuild(this, this.location)) continue;
			final TempBlock retained = affectedBlocks.get(block);
			if (retained != null ? exposedRingWater(block, retained)
					: ElementalAbility.isAir(block.getType()) && !TempBlock.isTempBlock(block)) {
				nextFrame.add(block);
			}
		}

		// Expire the difference only. A cell shared with the last frame never has to become air again.
		for (final var entry : affectedBlocks.entrySet()) {
			if (!nextFrame.contains(entry.getKey())) releaseBlock(entry.getKey(), entry.getValue());
		}
		for (final Block block : nextFrame) {
			// Ring water is owned by the current frame. The moving trail still uses its configured expiry.
			if (loaded(block.getLocation()) && ElementalAbility.isAir(block.getType())) createOwnedBlock(block, Material.WATER, 0);
		}
	}

	private boolean exposedRingWater(Block block, TempBlock lease) {
		return !lease.isReverted() && TempBlock.get(block) == lease
				&& lease.getBlockData().getMaterial() == Material.WATER
				&& block.getBlockData().equals(lease.getBlockData());
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		if (iceOwner != null) iceOwner.detachRide(this);
		super.remove();
		if (this.charging) {
			this.bPlayer.addCooldown("WaterSpoutWave", getCooldown());
		}
		this.revertBlocks();
		cancelPendingTrail();
		affectedEntities.clear();
	}

	private void cancelPendingTrail() {
		for (final BukkitRunnable task : tasks) task.cancel();
		tasks.clear();
		pendingIceTrail.clear();
	}

	public void createBlockDelay(final Block block, final Material mat, final long delay) {
		final IceWave owner = iceOwner;
		if (owner == null || !owner.ownsRide(this) || !loaded(block.getLocation())
				|| pendingIceTrail.size() >= 512 || !pendingIceTrail.add(block)) return;
		var original = block.getBlockData();
		final BukkitRunnable br = new BukkitRunnable() {
			@Override
			public void run() {
				pendingIceTrail.remove(block);
				tasks.remove(this);
				if (iceOwner == owner && owner.ownsRide(WaterSpoutWave.this) && loaded(block.getLocation())
						&& block.getBlockData().equals(original) && block.getType().isAir()) {
					Material material = block.getLocation().distance(player.getLocation()) >= 1.6 ? mat : Material.WATER;
					freeze(owner, block, material, false);
				}
			}
		};
		br.runTaskLater(ProjectSevenHavens.plugin, delay);
		this.tasks.add(br);
	}

	public void createBlock(final Block block, final Material mat) {
		createOwnedBlock(block, mat, this.trailRevertTime);
	}

	private void createOwnedBlock(final Block block, final Material mat, final long lifetime) {
		if (!loaded(block.getLocation()) || affectedBlocks.size() >= 128 || affectedBlocks.containsKey(block)
				|| !block.isPassable() || block.getState() instanceof org.bukkit.block.TileState
				|| RegionProtection.isRegionProtected(this, block.getLocation())) return;
		if (mat == Material.WATER && !contactWater(block) || TempBlock.isTempBlock(block)) return;
		TempBlock tb = new TempBlock(block, mat.createBlockData(), lifetime, this).setBendableSource(false);
		if (mat == Material.ICE) tb.surface(ElementalPart.ICE, null);
		if (isRemoved() || !tb.isExposed()) {
			WaterSourceVolume.releaseLayer(tb);
			return;
		}
		tb.setRevertTask(() -> this.affectedBlocks.remove(block, tb));
		this.affectedBlocks.put(block, tb);
	}

	public void revertBlocks() {
		for (final var entry : affectedBlocks.entrySet()) releaseBlock(entry.getKey(), entry.getValue());
	}

	private void releaseBlock(Block block, TempBlock lease) {
		if (!affectedBlocks.remove(block, lease)) return;
		WaterSourceVolume.releaseLayer(lease);
	}

    private boolean iceTarget(IceWave owner, LivingEntity target) {
        if (iceOwner != owner || !owner.ownsIce(this) || target == player || !target.isValid() || target.isDead()
                || target.getWorld() != castWorld || target.getLocation().distanceSquared(player.getLocation()) > 128 * 128
                || target instanceof org.bukkit.entity.ArmorStand || target.hasMetadata("BendingImmunity")
                || iceProtected(owner, target.getLocation()) || iceOwner != owner || !owner.ownsIce(this)
                || target.getWorld() != castWorld) return false;
        if (!(target instanceof Player other)) return true;
        return other.isOnline() && other.getGameMode() != org.bukkit.GameMode.CREATIVE
                && other.getGameMode() != org.bukkit.GameMode.SPECTATOR && player.canSee(other)
                && other.getWorld().getPVP() && !BendingBoardManager.isTeammate(player, other)
                && !Commands.invincible.contains(other.getName());
    }

    private boolean occupiedIce(Block block) {
        Location center = block.getLocation().add(.5, .5, .5);
        var bounds = org.bukkit.util.BoundingBox.of(block);
        return center.getWorld().getNearbyEntities(center, .5, .5, .5, entity ->
                entity instanceof LivingEntity && entity.getBoundingBox().overlaps(bounds)).size() > 0;
    }

	private boolean iceProtected(IceWave owner, Location point) {
		return RegionProtection.isRegionProtected(this, point) || RegionProtection.isRegionProtected(owner, point);
	}

	/** IceWave keeps ticking after dismount. Only installed leases and confirmed victims follow it. */
	public boolean maintainIceSpheres() {
		final IceWave owner = iceOwner;
		if (owner == null || !owner.ownsIce(this)) return false;
		for (var entry : List.copyOf(frozen.entrySet())) {
			if (iceOwner != owner || !owner.ownsIce(this)) return false;
			Block block = entry.getKey();
			Frozen cell = entry.getValue();
			if (!cell.layer().isExposed() || cell.sphere()
					&& block.getLocation().distanceSquared(player.getLocation()) >= thawRadius * thawRadius
					|| iceProtected(owner, block.getLocation())) {
				releaseFrozen(block, cell);
			}
		}
		for (var entry : List.copyOf(pendingIceSpheres.entrySet())) {
			if (iceOwner != owner || !owner.ownsIce(this)) return false;
			if (getCurrentTick() < entry.getValue() || !pendingIceSpheres.remove(entry.getKey(), entry.getValue())) continue;
			createIceSphere(player, entry.getKey(), iceSphereRadius);
		}
		return !frozen.isEmpty() || !pendingIceSpheres.isEmpty();
	}

	public void createIceSphere(Player player, Entity entity, double radius) {
		final IceWave owner = iceOwner;
		if (player != this.player || owner == null || !(entity instanceof LivingEntity living) || !iceTarget(owner, living)) return;
		double effectiveRadius = Math.clamp(radius, 1, 4);
		int bound = (int) Math.ceil(effectiveRadius);
		Block center = entity.getLocation().getBlock();
		for (int x = -bound; x <= bound; x++) {
			for (int y = -bound; y <= bound; y++) {
				for (int z = -bound; z <= bound; z++) {
					if (x * x + y * y + z * z > effectiveRadius * effectiveRadius) continue;
					if (owner != iceOwner || !owner.ownsIce(this)) return;
					freeze(owner, center.getRelative(x, y, z), Material.ICE, true);
				}
			}
		}
	}

	private void freeze(IceWave owner, Block block, Material material, boolean sphere) {
		if (material != Material.ICE && material != Material.WATER || frozen.size() >= 1024 || FROZEN_BLOCKS.size() >= 1024
				|| !loaded(block.getLocation()) || frozen.containsKey(block) || TempBlock.isTempBlock(block)) return;
		// Natural ice already forms a solid wall. Do not cover a reusable source with an unbendable lease.
		Material before = block.getType();
		if (!before.isAir() && !(sphere && before == Material.WATER)) return;
		var selection = WaterSourceVolume.Selection.capture(block);
		if (iceProtected(owner, block.getLocation()) || owner != iceOwner || !owner.ownsIce(this)
				|| !sphere && !owner.ownsRide(this) || !selection.matches(block)
				|| material == Material.ICE && occupiedIce(block)) return;
		TempBlock layer = new TempBlock(block, material.createBlockData(), owner).setCanSuffocate(false).setBendableSource(false);
		if (material == Material.ICE) layer.surface(ElementalPart.ICE, null);
		if (!layer.isExposed() || owner != iceOwner || !owner.ownsIce(this) || !sphere && !owner.ownsRide(this)
				|| material == Material.ICE && FROZEN_BLOCKS.putIfAbsent(block, layer) != null) {
			WaterSourceVolume.releaseLayer(layer);
			return;
		}
		Frozen cell = new Frozen(layer, sphere);
		frozen.put(block, cell);
		layer.setRevertTask(() -> {
			frozen.remove(block, cell);
			FROZEN_BLOCKS.remove(block, layer);
		});
		if (!sphere) layer.setRevertTime(Math.max(1, trailRevertTime));
		else if (revertIceSphere) layer.setRevertTime(Math.max(1,
				revertSphereTime + ThreadLocalRandom.current().nextLong(-500, 500)));
	}

	private void releaseFrozen(Block block, Frozen cell) {
		if (!frozen.remove(block, cell)) return;
		FROZEN_BLOCKS.remove(block, cell.layer());
		WaterSourceVolume.releaseLayer(cell.layer());
	}

	/** Consume the accepted Sneak-up gesture for this owner's gathering wave. */
	public static void releaseCharge(final Player player) {
		for (final WaterSpoutWave wave : java.util.List.copyOf(getAbilities(player, WaterSpoutWave.class))) {
			if (wave.type == AbilityType.SHIFT && !wave.isRemoved()) wave.releaseHeldWave();
		}
	}

	private boolean validSelection() {
		return origin != null && loaded(origin) && selected != null && selected.matches(sourceBlock)
				&& player.getLocation().distanceSquared(origin) <= selectRange * selectRange
				&& (plant || !isPlantSource(sourceBlock.getType())) && (!iceOnly || isIcebendable(sourceBlock) || isSnow(sourceBlock))
				&& isSource(player, sourceBlock) && !GeneralMethods.isRegionProtectedFromBuild(this, origin);
	}

	private boolean ownsWave() {
		return !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& player.hasPermission("bending.ability.WaterSpout.Wave")
				&& getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot))
				&& bPlayer.canBendIgnoreBindsCooldowns(this) && !isRemoved();
	}

	static void slotChanged(Player player, int newSlot) {
		for (WaterSpoutWave wave : java.util.List.copyOf(getAbilities(player, WaterSpoutWave.class))) {
			if (wave.type == AbilityType.CLICK && !wave.charging && wave.preparedSlot != newSlot) wave.remove();
		}
	}

	static void bindingChanged(Player player, int editedSlot) {
		for (WaterSpoutWave wave : java.util.List.copyOf(getAbilities(player, WaterSpoutWave.class))) {
			if ((editedSlot == -1 || wave.preparedSlot == editedSlot) && !wave.isRemoved()) wave.remove();
		}
	}

	private void releaseHeldWave() {
		if (!ownsWave() || !charging || animation != AnimateState.CIRCLE
				|| getRunningTicks() - chargeTick <= WaterPace.UTILITY.ticks(Math.round(chargeTime / 50.0))) {
			if (!isRemoved()) this.remove();
			return;
		}
		final Location look = GeneralMethods.getBendingEye(player);
		look.setPitch(0);
		this.direction = look.getDirection();
		this.type = AbilityType.RELEASE;
		this.animation = AnimateState.SHRINK;
	}

	/** A gathering or shrinking wave owns foreign bending punches, not vanilla hits. */
	public static WaterSpoutWave preparingForeignPunch(final Player player, final String boundName) {
		if ("WaterSpout".equalsIgnoreCase(boundName)) return null;
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (!wave.ownsWave()) continue;
			if (wave.type == AbilityType.SHIFT
					|| wave.type == AbilityType.RELEASE && wave.animation == AnimateState.SHRINK) return wave;
		}
		return null;
	}

	/** Both the shrinking ring and the moving ride accept an immediate IceWave attachment. */
	public boolean acceptsIceWave(Player caster) {
		return player == caster && isStarted() && charging && iceOwner == null && type == AbilityType.RELEASE
				&& (animation == AnimateState.SHRINK || animation == null)
				&& rideTicks < Math.max(1, Math.round(flightDuration / 50.0)) && ownsWave();
	}

	public boolean attachIceWave(IceWave owner) {
		if (owner == null || !acceptsIceWave(owner.getPlayer()) || iceOwner != null || !owner.belongsTo(this)
				|| player.getWorld() != castWorld || player != owner.getPlayer()) return false;
		iceOwner = owner;
		return true;
	}

	public void releaseIceWave(IceWave owner) {
		if (owner == null || iceOwner != owner || !owner.isRemoved()) return;
		cancelPendingTrail();
		pendingIceSpheres.clear();
		affectedEntities.clear();
		for (var entry : List.copyOf(frozen.entrySet())) releaseFrozen(entry.getKey(), entry.getValue());
		iceOwner = null;
	}

	public boolean acceptsReservedIceWavePunch(final String boundName) {
		return "PhaseChange".equalsIgnoreCase(boundName) && iceOwner == null
				&& this.type == AbilityType.RELEASE && this.animation == AnimateState.SHRINK;
	}

	public static boolean containsType(final Player player, final AbilityType type) {
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (wave.type.equals(type)) {
				return true;
			}
		}
		return false;
	}

	public void removeOldType(final Player player, final AbilityType type) {
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (wave.type.equals(type) && !wave.equals(this)) {
				wave.remove();
			}
		}
	}

	public static ArrayList<WaterSpoutWave> getType(final Player player, final AbilityType type) {
		final ArrayList<WaterSpoutWave> list = new ArrayList<>();
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (wave.type.equals(type)) {
				list.add(wave);
			}
		}
		return list;
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final ArrayList<WaterSpoutWave> waves = getType(player, AbilityType.CLICK);
		if (!waves.isEmpty()) {
			final WaterSpoutWave wave = waves.get(0);
			if (wave.origin == null) {
				return false;
			} else if (wave.origin.getBlock().equals(block)) {
				return true;
			}
		}
		return false;
	}

	private static void releaseSphere(Block block, TempBlock ice) {
		if (FROZEN_BLOCKS.remove(block, ice)) WaterSourceVolume.releaseLayer(ice);
	}

	public static void progressAllCleanup() {
		for (var entry : FROZEN_BLOCKS.entrySet()) {
			if (!entry.getValue().isExposed()) releaseSphere(entry.getKey(), entry.getValue());
		}
	}

	public static boolean canThaw(final Block block) {
		TempBlock ice = FROZEN_BLOCKS.get(block);
		return ice != null && ice.isExposed();
	}

	public static void thaw(final Block block) {
		TempBlock ice = FROZEN_BLOCKS.get(block);
		if (ice != null && ice.isExposed()) releaseSphere(block, ice);
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else {
			return this.origin;
		}
	}

	@Override
	public String getName() {
		return "WaterSpout";
	}

	@Override
	public Element getElement() {
		return this.isIceWave() ? Element.ICE : Element.WATER;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return this.isIceWave();
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public boolean isCollidable() {
		return this.collidable;
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public boolean isCharging() {
		return this.charging;
	}

	public void setCharging(final boolean charging) {
		this.charging = charging;
	}

	public boolean isIceWave() {
		return iceOwner != null && iceOwner.ownsRide(this);
	}

	/** Freezing requires the paid combo. Existing callers can still end it explicitly. */
	@Deprecated
	public void setIceWave(final boolean iceWave) {
		if (!iceWave && iceOwner != null) iceOwner.remove();
	}

	public boolean isIceOnly() {
		return this.iceOnly;
	}

	public void setIceOnly(final boolean iceOnly) {
		this.iceOnly = iceOnly;
	}

	/** A successful column fallback must not display a wave failure. */
	void explainWaveMiss(WaterSpout spout) {
		if (shortSupply) WaterSourceVolume.canSelect(spout, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS);
		else if (missingSource) WaterSourceVolume.explainPlantAccess(spout, selectRange);
	}

	@Override
	public Block getSourceBlock() { return this.sourceBlock; }

	@Override
	public boolean isEnabled() {
		return getConfig().getBoolean("Abilities.Water.WaterSpout.Wave.Enabled");
	}

	public boolean isMoving() {
		return this.moving;
	}

	public void setMoving(final boolean moving) {
		this.moving = moving;
	}

	public int getProgressCounter() {
		return this.progressCounter;
	}

	public void setProgressCounter(final int progressCounter) {
		this.progressCounter = progressCounter;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final double chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getFlightDuration() {
		return this.flightDuration;
	}

	public void setFlightDuration(final double flightDuration) {
		this.flightDuration = flightDuration;
	}

	public double getWaveRadius() {
		return this.waveRadius;
	}

	public void setWaveRadius(final double waveRadius) {
		this.waveRadius = waveRadius;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getAnimationSpeed() {
		return this.animationSpeed;
	}

	public void setAnimationSpeed(final double animationSpeed) {
		this.animationSpeed = animationSpeed;
	}

	public AbilityType getType() {
		return this.type;
	}

	public void setType(final AbilityType type) {
		this.type = type;
	}

	public AnimateState getAnimation() {
		return this.animation;
	}

	public void setAnimation(final AnimateState animation) {
		this.animation = animation;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public static Map<Block, TempBlock> getFrozenBlocks() {
		return FROZEN_BLOCKS;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public ConcurrentHashMap<Block, TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	@Override
	public boolean allowBreakPlants() {
		return false;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isIceWave() ? ElementalPart.FROST : ElementalPart.WATER;
    }
}
