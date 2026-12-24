package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class SurgeWave extends WaterAbility {

	private boolean freezing;
	private boolean activateFreeze;
	private boolean progressing;
	private boolean canHitSelf;
	private boolean solidifyLava;
	private long time;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long interval;
	@Attribute("IceRevertTime")
	private long iceRevertTime;
	private long obsidianDuration;
	private double currentRadius;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double maxRadius;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SELECT_RANGE) @DayNightFactor
	private double selectRange;
	@Attribute(Attribute.KNOCKBACK) @DayNightFactor
	private double knockback;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	@Attribute("Freeze" + Attribute.RADIUS) @DayNightFactor
	private double maxFreezeRadius;
	private Block sourceBlock;
	private int ownerSlot;
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();

	int ownerSlot() {
		return ownerSlot;
	}
	private WaterSourceVolume.Selection selected;
	private final Map<Block, TempBlock> waterLeases = new ConcurrentHashMap<>();
	private final Map<Block, TempBlock> iceLeases = new ConcurrentHashMap<>();
	private Location location;
	private Location targetDestination;
    private Location sourceSurface, launchAim;
	private Location frozenLocation;
	private Vector targetDirection;
	private Map<Block, Block> waveBlocks;
	private Map<Block, Material> frozenBlocks;

	private boolean portable, returnableWater;

	/** Frozen terrain keeps its own cleanup timer but no longer receives the caster's inputs. */
	public static SurgeWave active(Player player) {
		for (SurgeWave wave : getAbilities(player, SurgeWave.class)) {
			if (!wave.isRemoved() && !wave.activateFreeze) return wave;
		}
		return null;
	}

    public SurgeWave(final Player player) {
        this(player, null);
    }

    SurgeWave(final Player player, Block portableOrigin) {
		super(player);
		ownerSlot = player.getInventory().getHeldItemSlot() + 1;

		SurgeWave wave = active(player);
		if (portableOrigin == null && wave != null) {
			if (wave.progressing && !wave.freezing) {
				wave.freezing = true;
				return;
			}
		}

		this.canHitSelf = false;
		this.currentRadius = 1;
		this.cooldown = getConfig().getLong("Abilities.Water.Surge.Wave.Cooldown");
		this.interval = getConfig().getLong("Abilities.Water.Surge.Wave.Interval");
		this.maxRadius = getConfig().getDouble("Abilities.Water.Surge.Wave.Radius");
		this.knockback = getConfig().getDouble("Abilities.Water.Surge.Wave.Knockback");
		this.knockup = getConfig().getDouble("Abilities.Water.Surge.Wave.Knockup");
		this.maxFreezeRadius = getConfig().getDouble("Abilities.Water.Surge.Wave.MaxFreezeRadius");
		this.iceRevertTime = getConfig().getLong("Abilities.Water.Surge.Wave.IceRevertTime");
		this.range = getConfig().getDouble("Abilities.Water.Surge.Wave.Range");
		this.selectRange = getConfig().getDouble("Abilities.Water.Surge.Wave.SelectRange");
		this.solidifyLava = getConfig().getBoolean("Abilities.Water.Surge.Wave.SolidifyLava.Enabled");
		this.obsidianDuration = getConfig().getLong("Abilities.Water.Surge.Wave.SolidifyLava.Duration");
		this.waveBlocks = new ConcurrentHashMap<>();
		this.frozenBlocks = new ConcurrentHashMap<>();

		if (portableOrigin != null) {
            if (!WaterSourceVolume.selectPortable(this)) return;
            portable = true;
            sourceBlock = portableOrigin;
            focusBlock();
        }
        if (portable || this.prepare()) {
			wave = active(player);
			if (portableOrigin == null && wave != null) {
				wave.remove();
			}
			this.start(false);
			this.time = System.currentTimeMillis();
		}
	}

	private void addWater(final Block block) {
		if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
			return;
		} else if (contactWater(block) && !TempBlock.isTempBlock(block)) {
			if (block.getState() instanceof org.bukkit.block.TileState || isRemoved()) return;
			TempBlock water = new TempBlock(block, Material.WATER.createBlockData(), this).setBendableSource(false);
			if (isRemoved() || !water.isExposed()) {
				WaterSourceVolume.releaseLayer(water);
				return;
			}
			waterLeases.put(block, water);
			water.setRevertTask(() -> {
				if (waterLeases.remove(block, water)) waveBlocks.remove(block);
			});
			this.waveBlocks.put(block, block);
		}
	}

	/** The first lifted cell belongs to the wave itself so the first disc can reuse or retire it. */
	private boolean liftWater(Block cell) {
		TempBlock water = waterLeases.get(cell);
		if (water != null) return water.isExposed();
		if (TempBlock.isTempBlock(cell) || TempBlock.hasRecoveryRecord(cell)) return false;
		// Pass through existing water or passable vegetation without claiming the cell.
		if (!isAir(cell.getType()) && !isFire(cell)) return cell.getType() != Material.LAVA;
		addWater(cell);
		return waveBlocks.containsKey(cell);
	}

	private void cancelPrevious() {
		final SurgeWave oldWave = active(this.player);
		if (oldWave != null) {
			oldWave.remove();
		}
	}

	private void clearWave() {
		ContactFields.forget(this);
		for (final Block block : this.waveBlocks.keySet()) {
			finalRemoveWater(block);
		}
		this.waveBlocks.clear();
	}

	private void finalRemoveWater(final Block block) {
		if (this.waveBlocks.containsKey(block)) {
			TempBlock owned = waterLeases.remove(block);
			WaterSourceVolume.releaseLayer(owned);
			this.waveBlocks.remove(block);
		}
	}

	private void focusBlock() {
		this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
		this.location = this.sourceBlock.getLocation();
	}

	private boolean sourceAvailable() {
		return sourceBlock != null && sourceBlock.getWorld() == player.getWorld()
				&& sourceBlock.getWorld().isChunkLoaded(sourceBlock.getX() >> 4, sourceBlock.getZ() >> 4)
				&& selected != null && selected.matches(sourceBlock) && getRunningTicks() < 1200
				&& !RegionProtection.isRegionProtected(this, sourceBlock.getLocation())
				&& (portable ? WaterSourceVolume.available(this)
					: WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.RING_UNITS));
	}

	private void freeze() {
		this.clearWave();
		if (!this.bPlayer.canIcebend()) {
			return;
		}

		double freezeradius = this.currentRadius;
		if (freezeradius > this.maxFreezeRadius) {
			freezeradius = this.maxFreezeRadius;
		}
		final List<Entity> trapped = GeneralMethods.getEntitiesAroundPoint(this.frozenLocation, freezeradius);
		int remaining = WaterSourceVolume.RING_UNITS;
		ICE_SETTING: for (final Block block : ImpactIce.nearestFirst(this.frozenLocation, freezeradius)) {
			if (!allowedWavePoint(block.getLocation())) {
				continue;
			} else if (TempBlock.isTempBlock(block)) {
				continue;
			}

			for (final Entity entity : trapped) {
				if (entity instanceof Player) {
					if (Commands.invincible.contains(((Player) entity).getName())) {
						return;
					}
					if (!getConfig().getBoolean("Properties.Water.FreezePlayerHead") && GeneralMethods.playerHeadIsInBlock((Player) entity, block)) {
						continue ICE_SETTING;
					}
					if (!getConfig().getBoolean("Properties.Water.FreezePlayerFeet") && GeneralMethods.playerFeetIsInBlock((Player) entity, block)) {
						continue ICE_SETTING;
					}
				}
			}

			if (isRemoved()) return;
			if (block.getState() instanceof org.bukkit.block.TileState || SurgeWall.occupied(block)) continue;
			final Material oldType = block.getType();
			if (!isAir(block.getType()) && block.getType() != Material.SNOW && !isWater(block) && !isPlant(block)) {
				continue;
			}

			final TempBlock tblock = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
			    .surface(ElementalPart.ICE, entry -> thawOwned(entry.getBlock()));

			if (isRemoved() || !tblock.isExposed()) {
				WaterSourceVolume.releaseLayer(tblock);
				continue;
			}
			iceLeases.put(block, tblock);
			tblock.setRevertTask(() -> {
				if (iceLeases.remove(block, tblock)) frozenBlocks.remove(block);
			});

			tblock.setRevertTime(this.iceRevertTime + ThreadLocalRandom.current().nextInt(1000));
			this.frozenBlocks.put(block, oldType);

			if (ThreadLocalRandom.current().nextInt(4) == 0) playWaterbendingSound(block.getLocation());
			if (--remaining == 0) break;
		}
	}

	private Vector getDirection(final Location location, final Location destination) {
		double x1, y1, z1;
		double x0, y0, z0;

		x1 = destination.getX();
		y1 = destination.getY();
		z1 = destination.getZ();

		x0 = location.getX();
		y0 = location.getY();
		z0 = location.getZ();

		return new Vector(x1 - x0, y1 - y0, z1 - z0);
	}

	public void moveWater() {
		if (!isStarted() || isRemoved() || progressing || !bPlayer.canBendIgnoreBindsCooldowns(this) || this.bPlayer.isOnCooldown("SurgeWave")) {
			return;
		}


		if (this.sourceBlock != null) {
			if (!sourceAvailable()) { remove(); return; }
			if (!this.sourceBlock.getWorld().equals(this.player.getWorld())) {
				return;
			}

			final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range);
			if (target instanceof LivingEntity living && player.hasLineOfSight(living)
                    && !RegionProtection.isRegionProtected(this, living.getLocation())) {
                this.targetDestination = living.getEyeLocation();
            } else {
                this.targetDestination = GeneralMethods.getTargetedLocation(player, range);
            }

			if (this.targetDestination.distanceSquared(this.location) <= 1) {
				this.progressing = false;
				this.targetDestination = null;
			} else {
				if (RegionProtection.isRegionProtected(this, sourceBlock.getLocation())) { remove(); return; }
                boolean paid = portable
                        ? WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false))
                        : WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS, () -> Stamina.spend(this, false));
				if (!paid || isRemoved()) { if (!isRemoved()) remove(); return; }
				progressing = true;
				bPlayer.addCooldown("SurgeWave", cooldown);
				if (isRemoved()) return;
                returnableWater = true;
                launchAim = targetDestination.clone();
                location = sourceBlock.getLocation().add(.5, .5, .5);
				if (portable) {
					targetDirection = launchAim.toVector().subtract(location.toVector());
					if (targetDirection.lengthSquared() <= .0001) { remove(); return; }
					targetDirection.normalize();
					targetDestination = location.clone().add(targetDirection.clone().multiply(range));
				} else {
					sourceSurface = sourceBlock.getLocation().add(.5, 1.06, .5);
				}

			}
		}
	}

	public boolean prepare() {
		this.cancelPrevious();
		boolean recovered = WaterSourceVolume.hasRecovered(this);
		final Block block = recovered ? null : WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(this.player,
				this.selectRange, ClickType.SHIFT_DOWN, true, true, this.bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);
		if (block != null) {
			if (!WaterSourceVolume.canSelect(this, block, WaterSourceVolume.RING_UNITS)) {
				return false;
			}
			this.sourceBlock = block;
		} else if (recovered || WaterReturn.hasPortableWater(player)) {
			Location eye = GeneralMethods.getBendingEye(player);
			Location at = eye.clone().add(eye.getDirection());
			if (!allowedWavePoint(at) || !at.getBlock().isPassable() || !WaterSourceVolume.selectPortable(this)) return false;
			portable = true;
			canHitSelf = false;
			sourceBlock = at.getBlock();
		} else {
			WaterSourceVolume.missingSource(this, selectRange);
			return false;
		}
		this.focusBlock();
		return true;
	}

	@Override
	public void progress() {
		if (location == null || location.getWorld() != player.getWorld() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		} else if (!this.progressing && !sourceAvailable()) {
			this.remove();
			return;
		}

		if (cadence.due(getRunningTicks(), interval, WaterPace.ATTACK)) {
			this.time = System.currentTimeMillis();
			if (!this.progressing && !this.bPlayer.getBoundAbilityName().equals(this.getName())) {
				this.remove();
				return;
			} else if (!this.progressing) {
				playFocusWaterEffect(player, selected);
				return;
			}

			if (sourceSurface != null) {
				Location step = location.clone().add(0, Math.min(.55, sourceSurface.getY() - location.getY()), 0);
				if (!allowedWavePoint(step)) { remove(); return; }
				Block cell = step.getBlock();
				// Keep the cast's own dry patch intact while lifting through it.
				if (isAir(cell.getType()) || !PlantRegrowth.extracted(this, cell)) {
					if (!cell.isPassable()) { returnWater(); return; }
					if (!liftWater(cell)) { remove(); return; }
				}
				location = step;
				if (location.distanceSquared(sourceSurface) <= .0001) {
					sourceSurface = null;
					Vector advanced = launchAim.toVector().subtract(location.toVector());
					if (advanced.lengthSquared() <= .0001) { returnWater(); return; }
					this.targetDirection = advanced.normalize();
					this.targetDestination = location.clone().add(targetDirection.clone().multiply(range));
				}
				return;
			}
			if (this.activateFreeze) {
				if (iceLeases.isEmpty() || this.location.distanceSquared(this.player.getLocation()) > this.range * this.range) {
					returnWater();
					return;
				}
			} else {
				final Vector direction = this.targetDirection;
				Location next = location.clone().add(direction);
				if (!allowedWavePoint(next)) {
                    remove();
                    return;
                }
                if (!WaterSpout.clearTravelPath(location, direction, .01) || AirShield.blocksAttack(this, location, next)) {
                    returnWater();
                    return;
                }
                if (reactAt(next, direction)) { remove(); return; }
                this.location = next;
				final Block blockl = this.location.getBlock();
				final ArrayList<Block> blocks = new ArrayList<Block>();
                if (!RegionProtection.isRegionProtected(this, this.location) && (((isAir(blockl.getType()) || isFire(blockl) || isPlant(blockl) || isWater(blockl) || this.isWaterbendable(this.player, blockl))))) {
					for (double i = 0; i <= Math.min(6, this.currentRadius); i += .5) {
						int index = 0;
						for (double angle = 0; angle < 360; angle += 10) {

							final Vector vec = GeneralMethods.getOrthogonalVector(this.targetDirection, angle, i);
							final Block block = this.location.clone().add(vec).getBlock();

							// The wave's own water is deliberately unavailable as a fresh bending source.
							// Keep overlapping disk cells in place instead of removing them every other frame.
							TempBlock owned = waterLeases.get(block);
							if (!blocks.contains(block) && allowedWavePoint(block.getLocation())
									&& (selected == null || !selected.matchesIce(block))
									&& (owned != null && owned.isExposed() || isAir(block.getType())
											|| isFire(block.getType()) || this.isWaterbendable(block))) {
								if (isWater(block)) {
									if (ThreadLocalRandom.current().nextInt(8) == 0) {
										block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().clone().add(.5, .5, .5), 1, ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), 0, null, true);
									}
								}
								blocks.add(block);

								if ((this.getStartTick() + index + this.getRunningTicks()) % (int)(((this.currentRadius * this.currentRadius) + 3) * 3) == 0) {
									playWaterbendingSound(block.getLocation());
								}
							}

							index++;
						}
					}
				}

				for (final Block block : this.waveBlocks.keySet()) {
					TempBlock water = waterLeases.get(block);
					if (!blocks.contains(block) || water == null || !water.isExposed()) {
						this.finalRemoveWater(block);
					}

				}
				for (final Block block : blocks) {
					if (!this.waveBlocks.containsKey(block)) this.addWater(block);
					if (isRemoved()) return;
					if (solidifyLava && waveBlocks.containsKey(block)) SurgeWall.coolAdjacent(this, block, obsidianDuration);
				}

				if (this.waveBlocks.isEmpty()) {
					this.location = this.location.subtract(direction);
					returnWater();
					return;
				}

				if (com.projectsevenhavens.team.TeamLinks.partner(player.getUniqueId()) != null) {
					for (Block cell : waveBlocks.keySet())
						com.projectsevenhavens.team.TeamContact.sample(this, cell.getLocation().add(.5, .5, .5), direction);
				}
				ContactFields.waterScreen(this, waveBlocks.keySet());
				for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, this.location, 2 * this.currentRadius + 2)) {
					if (!(entity instanceof LivingEntity target) || !canContact(target)) continue;
					final Location feet = target.getLocation();
					boolean touchingWater = false;
					for (final Block cell : this.waveBlocks.keySet()) {
						final Location at = cell.getLocation();
						TempBlock water = waterLeases.get(cell);
						if (water != null && water.isExposed() && target.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(cell)) && allowedWavePoint(at) && isWater(cell)) {
							touchingWater = true;
							break;
						}
					}
					if (!touchingWater) continue;

					final boolean controlImmune = target.hasMetadata("BendingImmunity");
					if (target != this.player && this.freezing && this.bPlayer.canIcebend() && !controlImmune) {
						this.activateFreeze = true;
						this.frozenLocation = feet;
						this.freeze();
						return;
					}

					final Vector dir = direction.clone();
					dir.setY(dir.getY() * this.knockup);
					final Vector proposed = target.getVelocity().clone().add(dir.multiply(this.knockback));
					if (!controlImmune && allowedImpulse(feet, proposed)) {
						boolean moved = GeneralMethods.trySetVelocity(this, target, proposed, (affected, actual) ->
								affected == target && !isRemoved() && canContact(target) && allowedImpulse(target.getLocation(), actual));
						if (isRemoved()) return;
						if (!target.isValid() || target.isDead() || !allowedWavePoint(target.getLocation())) continue;
						if (moved) target.setFallDistance(0);
					}
					if (target.getFireTicks() > 0) {
						target.getWorld().playEffect(target.getLocation(), Effect.EXTINGUISH, 0);
					}
					target.setFireTicks(0);
					AirAbility.breakBreathbendingHold(target);
					if (isRemoved()) return;
				}

				if (!this.progressing) {
					this.remove();
					return;
				}

				if (this.location.distanceSquared(this.targetDestination) < 1) {
                    returnWater();
					return;
				}
				if (this.currentRadius < this.maxRadius) {
					this.currentRadius = Math.min(this.maxRadius, this.currentRadius + 0.5);
				}
			}
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		returnableWater = false;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		this.thaw();
		
		if (this.waveBlocks != null) {
			for (final Block block : this.waveBlocks.keySet()) {
				this.finalRemoveWater(block);
			}
		}
	}

	private boolean canContact(final LivingEntity target) {
		if (!target.isValid() || target.isDead() || target instanceof org.bukkit.entity.ArmorStand
				|| target.hasMetadata("BendingImmunity") || target.isInvulnerable()
				|| target != player && BendingBoardManager.isTeammate(player, target)
				|| target.getWorld() != this.location.getWorld()
				|| target == player && !this.canHitSelf || !allowedWavePoint(target.getLocation())) return false;
		if (target instanceof Player other) {
			if (Commands.invincible.contains(other.getName())
					|| other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR) return false;
			if (other != player) {
				if (!player.getWorld().getPVP() || !other.isOnline() || !player.canSee(other)) return false;
			}
		}

		final Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
		final Vector route = center.toVector().subtract(this.location.toVector());
		return allowedWaveSegment(this.location, route)
				&& WaterSpout.clearTravelPath(this.location, route, .1)
				&& !AirShield.blocksAttack(this, this.location, center);
	}

	private boolean allowedWavePoint(final Location at) {
		final World world = at.getWorld();
		return world == player.getWorld() && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
				&& !RegionProtection.isRegionProtected(this, at);
	}

	private boolean allowedWaveSegment(final Location from, final Vector travel) {
		final int steps = Math.max(1, (int) Math.ceil(travel.length() / .2));
		for (int step = 0; step <= steps; step++) {
			if (!allowedWavePoint(from.clone().add(travel.clone().multiply(step / (double) steps)))) return false;
		}
		return true;
	}

	private boolean allowedImpulse(final Location from, final Vector proposed) {
		if (!Double.isFinite(proposed.getX()) || !Double.isFinite(proposed.getY()) || !Double.isFinite(proposed.getZ())) return false;
		// Native velocity application clamps each component to this packet limit.
		final Vector travel = new Vector(Math.clamp(proposed.getX(), -4, 4), Math.clamp(proposed.getY(), -4, 4),
				Math.clamp(proposed.getZ(), -4, 4));
		return allowedWaveSegment(from, travel);
	}

	/** Complete once while the final water cell is still visible. Interrupted waves only remove. */
	public void returnWater() {
		if (!progressing || isRemoved()) return;
		try {
			if (!returnableWater) return;
			returnableWater = false;
			WaterSourceVolume.recallSurge(this, selected, portable, location);
		} finally {
			progressing = false;
			remove();
		}
	}

    @Override
    public boolean consumesSustainedStamina() {
        return progressing && !activateFreeze;
    }

    private void thaw() {
		for (Block block : iceLeases.keySet()) thawOwned(block);
	}

	private void thawOwned(Block block) {
		TempBlock owned = iceLeases.remove(block);
		frozenBlocks.remove(block);
		WaterSourceVolume.releaseLayer(owned);
	}

	public static boolean canThaw(final Block block) {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			if (surgeWave.frozenBlocks.containsKey(block)) {
				return false;
			}
		}
		return true;
	}

	public static void removeAllCleanup() {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			surgeWave.clearWave();
			surgeWave.thaw();
		}
	}

	public static boolean isBlockWave(final Block block) {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			if (surgeWave.waveBlocks.containsKey(block)) {
				return true;
			}
		}
		return false;
	}

	public static void thaw(final Block block) {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			surgeWave.thawOwned(block);
		}
	}

	@Override
	public String getName() {
		return "Surge";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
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
		return false;
	}

	@Override
	public boolean isCollidable() {
		return this.progressing && !this.activateFreeze;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final Block block : this.waveBlocks.keySet()) {
			locations.add(block.getLocation());
		}
		for (final Block block : this.frozenBlocks.keySet()) {
			locations.add(block.getLocation());
		}
		return locations;
	}

	public boolean isFreezing() {
		return this.freezing;
	}

	public void setFreezing(final boolean freezing) {
		this.freezing = freezing;
	}

	public boolean isActivateFreeze() {
		return this.activateFreeze;
	}

	public void setActivateFreeze(final boolean activateFreeze) {
		this.activateFreeze = activateFreeze;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	@Override public boolean allowsSelfContact() { return canHitSelf; }

	public boolean isCanHitSelf() {
		return this.canHitSelf;
	}

	public void setCanHitSelf(final boolean canHitSelf) {
		this.canHitSelf = canHitSelf;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public double getMaxRadius() {
		return this.maxRadius;
	}

	public void setMaxRadius(final double maxRadius) {
		this.maxRadius = maxRadius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public double getKnockup() {
		return this.knockup;
	}

	public void setKnockup(final double knockup) {
		this.knockup = knockup;
	}

	public double getMaxFreezeRadius() {
		return this.maxFreezeRadius;
	}

	public void setMaxFreezeRadius(final double maxFreezeRadius) {
		this.maxFreezeRadius = maxFreezeRadius;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getTargetDestination() {
		return this.targetDestination;
	}

	public void setTargetDestination(final Location targetDestination) {
		this.targetDestination = targetDestination;
	}

	public Location getFrozenLocation() {
		return this.frozenLocation;
	}

	public void setFrozenLocation(final Location frozenLocation) {
		this.frozenLocation = frozenLocation;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public Map<Block, Block> getWaveBlocks() {
		return this.waveBlocks;
	}

	public Map<Block, Material> getFrozenBlocks() {
		return this.frozenBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing && !isActivateFreeze() ? ElementalPart.WATER_SHOT : isActivateFreeze() ? ElementalPart.FROST : ElementalPart.NONE;
    }
}
