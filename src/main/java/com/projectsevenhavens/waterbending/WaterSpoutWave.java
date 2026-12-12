package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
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
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.combo.IceWave;

import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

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
	private boolean iceWave;
	private final java.util.Set<Block> pendingIceTrail = new java.util.HashSet<>();
	private int pendingIceSpheres;
	private boolean iceOnly;
	private boolean moving;
	private boolean plant;
	private boolean collidable;
	private boolean revertIceSphere;
	private int progressCounter;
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
		this.iceWave = false;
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
			if (wave.charging || wave.moving) {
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
		this.progressCounter++;
		if (!ownsWave() || !charging && type == AbilityType.CLICK && getRunningTicks() > 200) {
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

				if (this.sourceBlock == null) {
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

			if (!validSelection() || !WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS)) {
                if (loaded(this.origin)) WaterSourceVolume.shortDraw(this, sourceBlock);
				this.remove();
				return;
			} else if (this.player.isSneaking()) {
				this.setType(AbilityType.SHIFT);
			} else {
				playFocusWaterEffect(this.origin.getBlock());
				return;
			}
		}
		if (this.type == AbilityType.SHIFT) {
			// A state change that did not reach the accepted release handler must not debit or launch.
			if (!this.player.isSneaking()) {
				this.remove();
				return;
			}
			if (this.direction == null) {
				this.direction = this.player.getEyeLocation().getDirection();
			}
			if (!this.charging) {
				if (!containsType(this.player, AbilityType.SHIFT)) {
					this.removeOldType(this.player, AbilityType.CLICK);
					this.remove();
					return;
				}

				if (!validSelection()) {
					remove();
					return;
				}
				Block source = this.sourceBlock;
				TempBlock borrowed = selected.layer();
				boolean paid = WaterSourceVolume.draw(this, source, WaterSourceVolume.LARGE_DRAW_UNITS,
						() -> ownsWave() && com.projectsevenhavens.ability.util.Stamina.spend(this, false));
				if (!paid || isRemoved()) {
                    remove();
                    return;
                }
                this.charging = true;
                this.chargeTick = getRunningTicks();
                this.time = System.currentTimeMillis();
                this.animation = AnimateState.RISE;
                this.location = this.origin.clone().add(.5, .5, .5);
				if (borrowed != null && borrowed.isExposed() && Torrent.getFrozenBlocks().containsKey(borrowed))
					Torrent.massThaw(borrowed);
				if (PlantRegrowth.drying(this)) return;
            }

			this.removeOldType(this.player, AbilityType.CLICK);

            if (this.animation == AnimateState.RISE && this.location != null) {
                this.revertBlocks();
                Location next = this.location.clone().add(0, this.animationSpeed, 0);
                if (!advanceGathering(next)) { remove(); return; }
				if (this.location.getY() - this.origin.getY() > 2.5) this.animation = AnimateState.TOWARD_PLAYER;
            } else if (this.animation == AnimateState.TOWARD_PLAYER) {
                this.revertBlocks();
                Location eye = player.getEyeLocation();
                Location aim = GeneralMethods.getTargetedLocation(player, 2, getTransparentMaterials());
                aim.setY(eye.getY());
                Vector delta = aim.toVector().subtract(location.toVector());
                if (delta.lengthSquared() >= 1.7) {
                    Location next = location.clone().add(delta.normalize().multiply(animationSpeed));
                    if (!advanceGathering(next)) { remove(); return; }
                }
                if (location.distanceSquared(aim) < 1.7) {
                    animation = AnimateState.CIRCLE;
					direction.setY(0);
                    if (direction.lengthSquared() < 1e-8) direction.setZ(1);
                    direction.normalize();
                    revertBlocks();
                }
            } else if (this.animation == AnimateState.CIRCLE) {
				this.drawCircle(120, 5);
			}
		} else if (this.type == AbilityType.RELEASE) {
			if (this.animation == AnimateState.SHRINK) {
				this.radius -= 0.20;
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
				double currentSpeed = Math.clamp(speed, 0, 3) * Math.max(0, 1 - rideTicks++ / rideDuration);
				Vector velocity = player.getEyeLocation().getDirection().multiply(currentSpeed);
				if (!allowedRideMotion(velocity) || !GeneralMethods.trySetVelocity(this, player, velocity,
						(target, motion) -> target == player && allowedRideMotion(motion))) {
					if (!isRemoved()) remove();
					return;
				}
				if (isRemoved() || player.getWorld() != castWorld) return;
				player.setFallDistance(0f);
				final Location feet = player.getLocation();
				if (progressCounter % 2 == 0) {
					final org.bukkit.Particle particle = iceWave ? org.bukkit.Particle.SNOWFLAKE : org.bukkit.Particle.SPLASH;
					for (int point = 0; point < 20; point++) {
						final double angle = rideTicks * .12 + Math.PI * 2 * point / 20;
						feet.getWorld().spawnParticle(particle, feet.getX() + Math.cos(angle) * waveRadius,
								feet.getY() + Math.sin(angle * 2) * .1, feet.getZ() + Math.sin(angle) * waveRadius,
								1, .02, .02, .02, 0);
					}
				}
				placeRideTrail(feet.clone().subtract(0, 1, 0));
				if (isRemoved() || player.getWorld() != castWorld) return;

				if (this.iceWave) {
					final IceWave iceOwner = CoreAbility.getAbility(player, IceWave.class);
					if (iceOwner == null || !iceOwner.ownsRide(this)) { iceWave = false; return; }
					if (iceOwner.getRunningTicks() % 3 != 0) return;
					final Location wake = feet.clone().add(0, -1, 0);
					for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(wake, this.waveRadius * 1.5 + 3)) {
						if (entity instanceof LivingEntity living && iceTarget(living) && !this.affectedEntities.contains(entity)
								&& living.getLocation().distanceSquared(wake) <= waveRadius * waveRadius * 2.25
								&& this.affectedEntities.size() < 128) {
							// Reserve during the damage callbacks; only a confirmed hit keeps its slot.
							this.affectedEntities.add(entity);
							boolean confirmed = false;
							try {
								confirmed = DamageHandler.damageEntityConfirmed(living, this.damage, iceOwner);
							} finally {
								if (!confirmed) this.affectedEntities.remove(entity);
							}
							if (isRemoved() || player.getWorld() != castWorld) return;
							if (!confirmed) continue;

							pendingIceSpheres++;
							new BukkitRunnable() {
								@Override
								public void run() {
									pendingIceSpheres--;
									if (player.isOnline() && !player.isDead() && player.getWorld() == castWorld
											&& iceOwner.ownsRide(WaterSpoutWave.this) && iceTarget(living)) {
										WaterSpoutWave.this.createIceSphere(player, living, iceSphereRadius);
									}
								}
							}.runTaskLater(ProjectSevenHavens.plugin, 6);
						}
					}
					maintainIceSpheres();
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
		final double extent = iceWave ? Math.min(3, waveRadius) : Math.clamp((int) waveRadius, 1, 3);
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
					if (!ElementalAbility.isAir(block.getType()) || RegionProtection.isRegionProtected(this, point)
							|| isRemoved() || player.getWorld() != castWorld || !loaded(point)) continue;
					if (iceWave) this.createBlockDelay(block, Material.ICE, 2L);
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

    private boolean advanceGathering(Location next) {
        Vector difference = next.toVector().subtract(location.toVector());
        int steps = Math.max(1, (int) Math.ceil(difference.length() / .1));
        for (int step = 0; step <= steps; step++) {
            Location point = location.clone().add(difference.clone().multiply((double) step / steps));
            if (!loaded(point)) return false;
            Block block = point.getBlock();
            if (RegionProtection.isRegionProtected(this, point)
					|| !block.isPassable() && !PlantRegrowth.extracted(this, block)
					&& (!block.equals(sourceBlock) || selected == null || !selected.matches(block))) return false;
        }
        location = next;
        if (next.getBlock().isPassable() && !next.getBlock().isLiquid()) createBlock(next.getBlock(), Material.WATER);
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
		super.remove();
		if (this.charging) {
			this.bPlayer.addCooldown("WaterSpoutWave", getCooldown());
		}
		this.revertBlocks();
		for (final BukkitRunnable task : this.tasks) {
			task.cancel();
		}
	}

	public void createBlockDelay(final Block block, final Material mat, final long delay) {
		if (!loaded(block.getLocation()) || pendingIceTrail.size() >= 512 || !pendingIceTrail.add(block)) return;
		var original = block.getBlockData();
		final BukkitRunnable br = new BukkitRunnable() {
			@Override
			public void run() {
				pendingIceTrail.remove(block);
				tasks.remove(this);
				if (!isRemoved() && loaded(block.getLocation()) && block.getWorld().equals(player.getWorld()) && block.getBlockData().equals(original)
						&& block.isPassable() && !block.isLiquid()
						&& !TempBlock.isTempBlock(block) && !RegionProtection.isRegionProtected(WaterSpoutWave.this, block.getLocation())) {
					Material material = block.getLocation().distance(player.getLocation()) >= 1.6 ? mat : Material.WATER;
					if (material != Material.ICE || !occupiedIce(block)) WaterSpoutWave.this.createBlock(block, material);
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
		if (!loaded(block.getLocation()) || affectedBlocks.size() >= 128 || affectedBlocks.containsKey(block) || TempBlock.isTempBlock(block)
				|| !block.isPassable() || block.getState() instanceof org.bukkit.block.TileState
				|| RegionProtection.isRegionProtected(this, block.getLocation())) return;
		TempBlock tb = new TempBlock(block, mat.createBlockData(), lifetime, this).setBendableSource(false);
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

    private boolean iceTarget(LivingEntity target) {
        if (target == player || !target.isValid() || target.isDead() || target.getWorld() != player.getWorld()
                || target instanceof org.bukkit.entity.ArmorStand || target.hasMetadata("BendingImmunity")
                || RegionProtection.isRegionProtected(this, target.getLocation())) return false;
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

    public boolean maintainIceSpheres() {
        boolean any = pendingIceSpheres > 0;
        for (var entry : FROZEN_BLOCKS.entrySet()) {
            TempBlock ice = entry.getValue();
            if (ice.getAbility().orElse(null) != this) continue;
            Block block = entry.getKey();
			if (!ice.isExposed() || block.getWorld() != player.getWorld()
					|| block.getLocation().distanceSquared(player.getLocation()) >= thawRadius * thawRadius
					|| RegionProtection.isRegionProtected(this, block.getLocation())) {
				releaseSphere(block, ice);
            } else {
                any = true;
            }
        }
        return any;
    }

    public void createIceSphere(Player player, Entity entity, double radius) {
        double effectiveRadius = Math.clamp(radius, 1, 4);
        int bound = (int) Math.ceil(effectiveRadius);
        Block center = entity.getLocation().getBlock();
        for (int x = -bound; x <= bound; x++) {
            for (int y = -bound; y <= bound; y++) {
                for (int z = -bound; z <= bound; z++) {
                    if (x * x + y * y + z * z > effectiveRadius * effectiveRadius) continue;
                    Block block = center.getRelative(x, y, z);
                    if (!loaded(block.getLocation())) continue;
                    Material material = block.getType();
                    if (FROZEN_BLOCKS.size() >= 1024 || TempBlock.isTempBlock(block) || occupiedIce(block)
                            || (!material.isAir() && material != Material.WATER && material != Material.ICE)
                            || RegionProtection.isRegionProtected(this, block.getLocation())) continue;
                    TempBlock ice = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false);
                    FROZEN_BLOCKS.put(block, ice);
                    ice.setRevertTask(() -> FROZEN_BLOCKS.remove(block, ice));
                    if (revertIceSphere) ice.setRevertTime(Math.max(1,
                            revertSphereTime + ThreadLocalRandom.current().nextLong(-500, 500)));
                }
            }
        }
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
				&& (plant || !isPlant(sourceBlock)) && (!iceOnly || isIcebendable(sourceBlock) || isSnow(sourceBlock))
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
		if (!ownsWave() || !charging || getRunningTicks() - chargeTick <= Math.max(0, Math.round(chargeTime / 50.0))) {
			if (!isRemoved()) this.remove();
			return;
		}
		final boolean gatheringPreview = animation != AnimateState.CIRCLE;
		final Location look = player.getEyeLocation();
		look.setPitch(0);
		this.direction = look.getDirection();
		this.type = AbilityType.RELEASE;
		this.animation = AnimateState.SHRINK;
		if (gatheringPreview) this.revertBlocks();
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

	/** Only an accepted, already paid release can be reserved by IceWave. */
    public boolean acceptsIceWave(Player caster) {
        return player == caster && isStarted() && charging && !iceWave && type == AbilityType.RELEASE
                && (animation == AnimateState.SHRINK || animation == null)
                && rideTicks < Math.max(1, Math.round(flightDuration / 50.0)) && ownsWave();
    }

	public boolean acceptsReservedIceWavePunch(final String boundName) {
		return "PhaseChange".equalsIgnoreCase(boundName) && !this.iceWave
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
		return this.iceWave;
	}

	public void setIceWave(final boolean iceWave) {
		this.iceWave = iceWave;
	}

	public boolean isIceOnly() {
		return this.iceOnly;
	}

	public void setIceOnly(final boolean iceOnly) {
		this.iceOnly = iceOnly;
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
}
