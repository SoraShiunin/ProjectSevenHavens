package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class EarthSmash extends EarthAbility {

	public static enum State {
		START, LIFTING, LIFTED, GRABBED, SHOT, FLYING, REMOVED
	}

	@Attribute("AllowGrab")
	private boolean allowGrab;
	@Attribute("AllowFlight")
	private boolean allowFlight;
	private int animationCounter;
	private int progressCounter;
	int castSlot;
	private boolean requestedLift;

	boolean tiedToSlot() {
		return state == State.START || state == State.LIFTING || state == State.GRABBED;
	}

	void releaseInput() {
		if (state == State.START) {
			if (getRunningTicks() * 50L < chargeTime) remove();
			else requestedLift = true;
		} else if (state == State.GRABBED || state == State.FLYING) state = State.LIFTED;
	}
	private int requiredBendableBlocks;
	private int maxBlocksToPassThrough;
	private long delay;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.CHARGE_DURATION)
	private long chargeTime;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute("Flight" + Attribute.DURATION)
	private long flightDuration;
	private long flightStartTime;
	private long flightStartedTick;
	private long shootAnimationInterval;
	private long flightAnimationInterval;
	private long liftAnimationInterval;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute("GrabRange")
	private double grabRange;
	@Attribute("ShootRange")
	private double shootRange;
	@Attribute("Min" + Attribute.DAMAGE)
	private double minDamage;
	@Attribute(Attribute.DAMAGE)
	private double maxDamage;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	private double liftKnockup;
	private double liftRange;
	@Attribute(Attribute.SPEED)
	private double flightSpeed;
	private double grabbedDistance;
	private double grabDetectionRadius;
	private double hitRadius;
	private double flightDetectionRadius;
	private State state;
	private Block origin;
	private Location location;
	private Location destination;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BlockRepresenter> currentBlocks;
	private ArrayList<TempBlock> affectedBlocks;
    private final List<TempBlock> excavated = new ArrayList<>();

	public EarthSmash(final Player player, final ClickType type) {
		super(player);

		this.state = State.START;
		this.requiredBendableBlocks = getConfig().getInt("Abilities.Earth.EarthSmash.RequiredBendableBlocks");
		this.maxBlocksToPassThrough = getConfig().getInt("Abilities.Earth.EarthSmash.MaxBlocksToPassThrough");
		this.setFields();
		this.affectedEntities = new ArrayList<>();
		this.currentBlocks = new ArrayList<>();
		this.affectedBlocks = new ArrayList<>();

		if (type == ClickType.SHIFT_DOWN || type == ClickType.SHIFT_UP && !player.isSneaking()) {
			final EarthSmash flySmash = flyingInSmashCheck(player);
			if (flySmash != null && bPlayer.canBendIgnoreCooldowns(this) && canTake(flySmash)) {
				flySmash.state = State.FLYING;
				flySmash.setPlayer(player);
				flySmash.setFields();
				flySmash.setFlightStartTime(System.currentTimeMillis());
				return;
			}

			EarthSmash grabbedSmash = this.aimingAtSmashCheck(player, State.LIFTED);
			if (grabbedSmash == null) {
				if (this.bPlayer.isOnCooldown(this)) {
					return;
				}
				grabbedSmash = this.aimingAtSmashCheck(player, State.SHOT);
			}

			if (grabbedSmash != null && bPlayer.canBendIgnoreCooldowns(this) && canTake(grabbedSmash)) {
				grabbedSmash.state = State.GRABBED;
				grabbedSmash.grabbedDistance = 0;
				if (grabbedSmash.location.getWorld().equals(player.getWorld())) {
					grabbedSmash.grabbedDistance = grabbedSmash.location.distance(player.getEyeLocation());
				}
				grabbedSmash.setPlayer(player);
				grabbedSmash.setFields();
				return;
			}

			this.start(false);
		} else if (type == ClickType.LEFT_CLICK && player.isSneaking()) {
			for (final EarthSmash smash : getAbilities(EarthSmash.class)) {
				if (smash.state == State.GRABBED && smash.player == player) {
					if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(smash, "Throw")) return;
					smash.state = State.SHOT;
					smash.destination = player.getEyeLocation().clone().add(player.getEyeLocation().getDirection().normalize().multiply(smash.shootRange));
					smash.location.getWorld().playEffect(smash.location, Effect.GHAST_SHOOT, 0, 10);
				}
			}
			return;
		} else if (type == ClickType.RIGHT_CLICK && player.isSneaking()) {
			final EarthSmash grabbedSmash = this.aimingAtSmashCheck(player, State.GRABBED);
			if (grabbedSmash != null && grabbedSmash.player.equals(player) && grabbedSmash.allowFlight) {
				Location seat = grabbedSmash.location.getBlock().getLocation().add(.5, 2.02, .5);
				if (!seat.getBlock().isPassable() || !seat.clone().add(0,1,0).getBlock().isPassable()
						|| GeneralMethods.isRegionProtectedFromBuild(this, seat) || !player.teleport(seat)) return;
				grabbedSmash.state = State.FLYING;
				grabbedSmash.setPlayer(player);
				grabbedSmash.setFields();
				grabbedSmash.setFlightStartTime(System.currentTimeMillis());
			}
			return;
		}
	}

	public void setFields() {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(this.player);
		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		this.shootAnimationInterval = getConfig().getLong("Abilities.Earth.EarthSmash.Shoot.AnimationInterval");
		this.flightAnimationInterval = getConfig().getLong("Abilities.Earth.EarthSmash.Flight.AnimationInterval");
		this.liftAnimationInterval = getConfig().getLong("Abilities.Earth.EarthSmash.LiftAnimationInterval");
		this.grabDetectionRadius = getConfig().getDouble("Abilities.Earth.EarthSmash.Grab.DetectionRadius");
		this.flightDetectionRadius = getConfig().getDouble("Abilities.Earth.EarthSmash.Flight.DetectionRadius");
		this.hitRadius = getConfig().getDouble("Abilities.Earth.EarthSmash.Shoot.CollisionRadius");
		this.allowGrab = getConfig().getBoolean("Abilities.Earth.EarthSmash.Grab.Enabled");
		this.allowFlight = getConfig().getBoolean("Abilities.Earth.EarthSmash.Flight.Enabled");
		this.selectRange = getConfig().getDouble("Abilities.Earth.EarthSmash.SelectRange");
		this.grabRange = getConfig().getDouble("Abilities.Earth.EarthSmash.Grab.Range");
		this.shootRange = getConfig().getDouble("Abilities.Earth.EarthSmash.Shoot.Range");
		this.minDamage = getConfig().getDouble("Abilities.Earth.EarthSmash.MinimumDamage");
		this.maxDamage = getConfig().getDouble("Abilities.Earth.EarthSmash.MaximumDamage");
		this.knockback = getConfig().getDouble("Abilities.Earth.EarthSmash.Knockback");
		this.knockup = getConfig().getDouble("Abilities.Earth.EarthSmash.Knockup");
		this.liftKnockup = getConfig().getDouble("Abilities.Earth.EarthSmash.Lift.Knockup");
		this.liftRange = getConfig().getDouble("Abilities.Earth.EarthSmash.Lift.Range");
		this.flightSpeed = getConfig().getDouble("Abilities.Earth.EarthSmash.Flight.Speed");
		this.chargeTime = getConfig().getLong("Abilities.Earth.EarthSmash.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthSmash.Cooldown");
		this.flightDuration = getConfig().getLong("Abilities.Earth.EarthSmash.Flight.Duration");
		this.duration = getConfig().getLong("Abilities.Earth.EarthSmash.Duration");
	}

	@Override
    public boolean consumesSustainedStamina() {
        return state == State.GRABBED || state == State.FLYING;
    }

    @Override
	public void progress() {
		this.progressCounter++;
		if (this.state == State.LIFTED && this.duration > 0 && this.getRunningTicks() * 50L > this.duration) {
			this.remove();
			return;
		}

        boolean preparing = state == State.START;
        boolean steering = state == State.LIFTING || state == State.GRABBED || state == State.FLYING;
        if (tiedToSlot() && castSlot != bPlayer.getCurrentSlot() + 1
                || (preparing && !bPlayer.canBend(this)) || (steering && !bPlayer.canBendIgnoreCooldowns(this))
                || (location != null && (location.getWorld() != player.getWorld() || !EarthAim.loaded(location)
                        || GeneralMethods.isRegionProtectedFromBuild(this, location)))) {
            remove();
            return;
        }
		if (this.state == State.START && this.progressCounter > 1) {
			if (requestedLift || !this.player.isSneaking()) {
				if (this.getRunningTicks() * 50L >= this.chargeTime) {
					this.origin = this.getEarthSourceBlock(this.selectRange);
					if (this.origin == null) {
						this.remove();
						return;
					} else if (!eligibleSource(this.origin)) {
						this.remove();
						return;
					}
					this.location = this.origin.getLocation();
					this.state = State.LIFTING;
					this.minDamage = applyMetalPowerFactor(this.minDamage, this.origin);
					this.maxDamage = applyMetalPowerFactor(this.maxDamage, this.origin);
				} else {
					this.remove();
					return;
				}
			} else if (this.getRunningTicks() * 50L > this.chargeTime) {
				final Location tempLoc = this.player.getEyeLocation().add(this.player.getEyeLocation().getDirection().normalize().multiply(1.2));
				tempLoc.add(0, 0.3, 0);
				tempLoc.getWorld().spawnParticle(Particle.SMOKE, tempLoc, 4, 0.3, 0.1, 0.3, 0, null, true);
			}
		} else if (this.state == State.LIFTING) {
			if (System.currentTimeMillis() - this.delay >= this.liftAnimationInterval) {
				this.delay = System.currentTimeMillis();
				this.animateLift();
			}
		} else if (this.state == State.GRABBED) {
			if (this.player.isSneaking()) {
				this.revert();
				final Location oldLoc = this.location.clone();
				Location aim = player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(grabbedDistance));
				Vector movement = aim.toVector().subtract(location.toVector());
				if (movement.lengthSquared() > .36) movement.normalize().multiply(.6);
				this.location = oldLoc.clone().add(movement);

				// Check to make sure the new location is available to move to.
				for (final Block block : this.getBlocks()) {
					if (!EarthAim.loaded(block.getLocation()) || foreignTemporary(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
							|| (!ElementalAbility.isAir(block.getType()) && !this.isTransparent(block))) {
						this.location = oldLoc;
						break;
					}
				}
				this.draw();
				return;
			} else {
				this.state = State.LIFTED;
				return;
			}
		} else if (this.state == State.SHOT) {
			if (System.currentTimeMillis() - this.delay >= this.shootAnimationInterval) {
				this.delay = System.currentTimeMillis();
				if (GeneralMethods.isRegionProtectedFromBuild(this, this.location)) {
					this.remove();
					return;
				}

				this.revert();
				this.location.add(GeneralMethods.getDirection(this.location, this.destination).normalize().multiply(1));
				if (this.location.distanceSquared(this.destination) < 4) {
					this.remove();
					return;
				}

                final List<Block> shotPieces = currentBlocks.stream().map(this::shotPieceCell).toList();
                final EarthSmash clash = overlappingSmash(shotPieces);
                final var footprint = new HashSet<>(getBlocks());
                footprint.addAll(shotPieces);
                if (footprint.stream().anyMatch(cell -> !loadedShotCell(cell.getLocation())
                        || GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())
                        || cell.getState() instanceof org.bukkit.block.TileState
                        || foreignTemporary(cell) && (clash == null || !shotPieces.contains(cell)
                                || !clash.occupiesBoulderCell(cell)))) {
                    remove();
                    return;
                }
                // If an earthsmash runs into too many blocks we should remove it.
                var obstructed = new ArrayList<BlockRepresenter>();
                for (BlockRepresenter piece : currentBlocks) {
                    final Block cell = shotPieceCell(piece);
                    if (clash != null && clash.occupiesBoulderCell(cell)) continue;
                    if (!cell.isPassable() || cell.isLiquid()) obstructed.add(piece);
                }
                if (obstructed.size() > maxBlocksToPassThrough) {
                    remove();
                    return;
                }
                currentBlocks.removeAll(obstructed);
                if (currentBlocks.isEmpty()) {
                    remove();
                    return;
                }
				this.shootingCollisionDetection();
                if (clash != null) {
                    if (!isRemoved() && canClashWith(clash) && currentBlocks.stream()
                            .map(this::shotPieceCell).anyMatch(cell -> loadedShotCell(cell.getLocation())
                                    && !GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())
                                    && clash.occupiesBoulderCell(cell))) {
                        clash.remove();
                    }
                    if (!isRemoved()) remove();
                    return;
                }
				this.draw();
				if (!isRemoved()) this.smashToSmashCollisionDetection();
			}
			return;
		} else if (this.state == State.FLYING) {
			if (!player.isSneaking()) {
				state = State.LIFTED;
				return;
			}
			if ((this.getRunningTicks() - this.flightStartedTick) * 50L > this.flightDuration) {
				this.remove();
				return;
			}
			if (System.currentTimeMillis() - delay >= flightAnimationInterval) {
				delay = System.currentTimeMillis();
				revert();
				Location previous = location.clone();
				Vector heading = player.getEyeLocation().getDirection().setY(0);
				if (heading.lengthSquared() > .0001) heading.normalize().multiply(Math.clamp(flightSpeed, .1, .5));
				Location next = previous.clone().add(heading);
				double floor = previous.getY() - 3;
				for (Block piece : getBlocks()) {
					Block below = piece.getRelative(0, -1, 0);
					for (int depth = 1; depth <= 6; depth++, below = below.getRelative(0, -1, 0)) {
						if (!EarthAim.loaded(below.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, below.getLocation())) {
							remove();
							return;
						}
						if (below.getType().isSolid()) {
							floor = Math.max(floor, below.getY() + 1 + previous.getBlockY() - piece.getY());
							break;
						}
					}
				}
				if (Math.abs(floor - previous.getY()) > .05) next = previous.clone().add(0, Math.clamp(floor - previous.getY(), -.35, .35), 0);
				location = next;
				for (Block cell : getBlocks()) {
					if (!EarthAim.loaded(cell.getLocation()) || !cell.isPassable() || cell.isLiquid() || foreignTemporary(cell) || GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())) { location = previous; break; }
				}
				draw();
				if (isRemoved()) return;
				Vector motion = location.getBlock().getLocation().add(.5, 2.02, .5).toVector().subtract(player.getLocation().toVector());
				if (motion.lengthSquared() > 1) motion.normalize();
				applyBoulderImpulse(player, motion);
			}
		}
	}

	/**
	 * Begins animating the EarthSmash from the ground. The lift animation
	 * consists of 3 steps, and each one has to design the shape in the ground
	 * that removes the Earthbendable material. We also need to make sure that
	 * there is a clear path for the EarthSmash to rise, and that there is
	 * enough Earthbendable material for it to be created.
	 */
	public void animateLift() {
		if (this.animationCounter < 4) {
			this.revert();
			this.location.add(0, 1, 0);
			// Remove the blocks underneath the rising smash.
			if (this.animationCounter == 0) {
				// Check all of the blocks and make sure that they can be removed AND make sure there is enough dirt.
				int totalBendableBlocks = 0;
				for (int x = -1; x <= 1; x++) {
					for (int y = -2; y <= -1; y++) {
						for (int z = -1; z <= 1; z++) {
							final Block block = this.location.clone().add(x, y, z).getBlock();
							if (!EarthAim.loaded(block.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
								this.remove();
								return;
							}
							if (eligibleSource(block)) {
								totalBendableBlocks++;
							}
						}
					}
				}
				if (totalBendableBlocks < this.requiredBendableBlocks) {
					this.remove();
					return;
				}
				// Make sure there is a clear path upward otherwise remove.
				for (int y = 0; y <= 3; y++) {
					final Block tempBlock = this.location.clone().add(0, y, 0).getBlock();
					if (!EarthAim.loaded(tempBlock.getLocation()) || !tempBlock.isPassable() || tempBlock.isLiquid() || TempBlock.isTempBlock(tempBlock)
                            || GeneralMethods.isRegionProtectedFromBuild(this, tempBlock.getLocation())) {
						this.remove();
						return;
					}
				}
				if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
					remove();
					return;
				}
				bPlayer.addCooldown(this);
				// Design what this EarthSmash looks like by using BlockRepresenters.
				final Location tempLoc = this.location.clone().add(0, -2, 0);
				for (int x = -1; x <= 1; x++) {
					for (int y = -1; y <= 1; y++) {
						for (int z = -1; z <= 1; z++) {
							if ((Math.abs(x) + Math.abs(y) + Math.abs(z)) % 2 == 0) {
								final Block block = tempLoc.clone().add(x, y, z).getBlock();
                                Material material = selectMaterialForRepresenter(block.getType());
                                currentBlocks.add(new BlockRepresenter(x, y, z, material,
                                        block.getType() == material ? block.getBlockData() : material.createBlockData()));
							}
						}
					}
				}

				// Remove the design of the second level of removed dirt.
				for (int x = -1; x <= 1; x++) {
					for (int z = -1; z <= 1; z++) {
						if ((Math.abs(x) + Math.abs(z)) % 2 == 1) {
							final Block block = this.location.clone().add(x, -2, z).getBlock();
							if (eligibleSource(block) && !EarthLayers.place(this, block, Material.AIR.createBlockData(), excavated)) {
								remove();
								return;
							}
						}

						// Remove the first level of dirt.
						final Block block = this.location.clone().add(x, -1, z).getBlock();
						if (eligibleSource(block) && !EarthLayers.place(this, block, Material.AIR.createBlockData(), excavated)) {
							remove();
							return;
						}
					}
				}

				/*
				 * We needed to calculate all of the blocks based on the
				 * location being 1 above the initial bending block, however we
				 * want to animate it starting from the original bending block.
				 * We must readjust the location back to what it originally was.
				 */
				this.location.add(0, -1, 0);

				// Move any entities that are above the rock.
				final List<Entity> entities = GeneralMethods.getEntitiesAroundPoint(this.location, this.liftRange);
				for (final Entity entity : entities) {
                    if (entity instanceof LivingEntity living) {
                        applyBoulderImpulse(living, living.getVelocity().add(new Vector(0, liftKnockup, 0)));
                    }
				}
			}

			this.location.getWorld().playEffect(this.location, Effect.GHAST_SHOOT, 0, 7);
			this.draw();
		} else {
			this.state = State.LIFTED;
		}
		this.animationCounter++;
	}

	/**
	 * Redraws the blocks for this instance of EarthSmash.
	 */
    private boolean eligibleSource(Block block) {
        return EarthAim.loaded(block.getLocation()) && block.getType().isSolid() && !block.isLiquid()
                && !isWater(block.getBlockData()) && !TempBlock.isTempBlock(block)
                && !(block.getState() instanceof org.bukkit.block.TileState)
                && !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()) && isEarthbendable(block);
    }

    private boolean foreignTemporary(Block block) {
        TempBlock lease = TempBlock.get(block);
        return lease != null && (!excavated.contains(lease) || !lease.isExposed());
    }

    private Block shotPieceCell(final BlockRepresenter piece) {
        return location.clone().add(piece.getX(), piece.getY(), piece.getZ()).getBlock();
    }

    private static boolean loadedShotCell(final Location at) {
        final var world = at.getWorld();
        return at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean occupiesBoulderCell(final Block cell) {
        final TempBlock lease = TempBlock.get(cell);
        return lease != null && lease.getAbility().orElse(null) == this
                && affectedBlocks.contains(lease) && lease.isExposed();
    }

    private boolean canClashWith(final EarthSmash other) {
        if (other == this || !other.isStarted() || other.isRemoved() || other.state == State.REMOVED
                || location == null || other.location == null || location.getWorld() != other.location.getWorld()
                || !loadedShotCell(other.location) || other.currentBlocks.isEmpty()) return false;
        final double radius = Math.max(0, this.flightDetectionRadius);
        return other.location.distanceSquared(location) < radius * radius
                && !GeneralMethods.isRegionProtectedFromBuild(this, other.location);
    }

    private EarthSmash overlappingSmash(final List<Block> pieces) {
        EarthSmash nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (final EarthSmash other : getAbilities(EarthSmash.class)) {
            if (!canClashWith(other)) continue;
            final double distance = other.location.distanceSquared(location);
            if (distance < best && pieces.stream().anyMatch(other::occupiesBoulderCell)) {
                nearest = other;
                best = distance;
            }
        }
        return nearest;
    }

    private boolean canTake(EarthSmash smash) {
        if (smash.location == null || GeneralMethods.isRegionProtectedFromBuild(this, smash.location)
                || smash.player != player && !mayAffect(smash.player)) return false;
        return !smash.currentBlocks.isEmpty() && smash.currentBlocks.stream().allMatch(piece ->
                EarthAbility.isEarthbendable(piece.getType(), bPlayer.canMetalbend(), true, bPlayer.canLavabend()));
    }

    private boolean mayAffect(Entity target) {
        if (target.hasMetadata("BendingImmunity") || target.getWorld() != player.getWorld()
                || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
                || target instanceof Player other && (!player.getWorld().getPVP() || !player.canSee(other)
                || Commands.invincible.contains(other.getName()))) return false;
        return !BendingBoardManager.isTeammate(player, target);
    }
    private void applyBoulderImpulse(final LivingEntity target, final Vector requested) {
        if (!Double.isFinite(requested.lengthSquared())) return;
        // Check the normal velocity cap before dispatch; validate the event's actual result independently.
        final Vector bounded = requested.clone()
                .setX(Math.clamp(requested.getX(), -4, 4))
                .setY(Math.clamp(requested.getY(), -4, 4))
                .setZ(Math.clamp(requested.getZ(), -4, 4));
        if (permitsBoulderImpulse(target, bounded)) {
            GeneralMethods.trySetVelocity(this, target, requested,
                    (affected, motion) -> affected == target && permitsBoulderImpulse(target, motion));
        }
    }

    private boolean permitsBoulderImpulse(final LivingEntity target, final Vector motion) {
        final double distance = motion.length();
        if (isRemoved() || location == null || !player.isOnline() || player.isDead()
                || !target.isValid() || target.isDead() || !Double.isFinite(distance) || distance < .00001
                || target.getWorld() != location.getWorld() || player.getWorld() != target.getWorld()) return false;
        if (target != player && target instanceof Player other
                && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)) return false;
        final Location start = target.getLocation();
        final var world = target.getWorld();
        final int steps = Math.max(1, (int) Math.ceil(distance / .2));
        for (int i = 0; i <= steps; i++) {
            final Location point = start.clone().add(motion.clone().multiply(i / (double) steps));
            if (point.getBlockY() < world.getMinHeight() || point.getBlockY() >= world.getMaxHeight()
                    || !world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                    || !world.getWorldBorder().isInside(point) || GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
        }
        return target == player || mayAffect(target);
    }

	public void draw() {
		if (isRemoved()) return;
		if (this.currentBlocks.size() == 0) {
			this.remove();
			return;
		}
		for (final BlockRepresenter blockRep : List.copyOf(this.currentBlocks)) {
			if (isRemoved()) return;
			final Block block = this.location.clone().add(blockRep.getX(), blockRep.getY(), blockRep.getZ()).getBlock();
			if (!EarthAim.loaded(block.getLocation()) || block.getWorld() != this.player.getWorld()) {
				remove();
				return;
			}
			if (block.isPassable() && !block.isLiquid() && !isWater(block.getBlockData()) && !(block.getState() instanceof org.bukkit.block.TileState)
					&& !foreignTemporary(block) && !getPreventEarthbendingBlocks().contains(block) && !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
					&& block.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(block), e -> e instanceof LivingEntity).isEmpty()) {
				if (!EarthLayers.place(this, block, blockRep.getData(), this.affectedBlocks)) {
					remove();
					return;
				}
				getPreventEarthbendingBlocks().add(block);
			}
		}
	}

	public void revert() {
		this.checkRemainingBlocks();
		while (!this.affectedBlocks.isEmpty()) {
			final TempBlock tblock = this.affectedBlocks.removeLast();
			getPreventEarthbendingBlocks().remove(tblock.getBlock());
			EarthLayers.retire(tblock);
		}
	}

	/**
	 * Checks to see which of the blocks are still attached to the EarthSmash,
	 * remember that blocks can be broken or used in other abilities so we need
	 * to double check and remove any that are not still attached.
	 *
	 * Also when we remove the blocks from instances, movedearth, or tempair we
	 * should do it on a delay because tempair takes a couple seconds before the
	 * block shows up in that map.
	 */
	public void checkRemainingBlocks() {
        for (TempBlock lease : affectedBlocks) {
            Block block = lease.getBlock();
            if (lease.isExposed()) continue;
            currentBlocks.removeIf(piece -> location.clone().add(piece.getX(), piece.getY(), piece.getZ()).getBlock().equals(block));
        }
    }

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		this.state = State.REMOVED;
        this.revert();
        EarthLayers.rollback(excavated);
	}

	/**
	 * Gets the blocks surrounding the EarthSmash's loc. This method ignores the
	 * blocks that should be Air, and only returns the ones that are dirt.
	 */
	public List<Block> getBlocks() {
		final List<Block> blocks = new ArrayList<Block>();
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if ((Math.abs(x) + Math.abs(y) + Math.abs(z)) % 2 == 0) { // Give it the cool shape.
						if (this.location != null) {
							blocks.add(this.location.getWorld().getBlockAt(this.location.clone().add(x, y, z)));
						}
					}
				}
			}
		}
		return blocks;
	}

	/**
	 * Gets the blocks surrounding the EarthSmash's loc. This method returns all
	 * the blocks surrounding the loc, including dirt and air.
	 */
	public List<Block> getBlocksIncludingInner() {
		final List<Block> blocks = new ArrayList<Block>();
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (this.location != null) {
						blocks.add(this.location.getWorld().getBlockAt(this.location.clone().add(x, y, z)));
					}
				}
			}
		}
		return blocks;
	}

	/**
	 * Switches the Sand Material and Gravel to SandStone and stone
	 * respectively, since gravel and sand cannot be bent due to gravity.
	 */
	public static Material selectMaterial(final Material mat) {
		if (mat == Material.SAND) {
			return Material.SANDSTONE;
		} else if (mat == Material.GRAVEL) {
			return Material.STONE;
		} else {
			return mat;
		}
	}

	public Material selectMaterialForRepresenter(final Material mat) {
		final Material tempMat = selectMaterial(mat);
		final Random rand = new Random();
		if (!isEarthbendable(tempMat, true, true, true) && !this.isMetalbendable(tempMat)) {
			if (this.currentBlocks.size() < 1) {
				return Material.DIRT;
			} else {
				return this.currentBlocks.get(rand.nextInt(this.currentBlocks.size())).getType();
			}
		}
		return tempMat;
	}

	/**
	 * Determines if a player is trying to grab an EarthSmash. A player is
	 * trying to grab an EarthSmash if they are staring at it and holding shift.
	 */
	private EarthSmash aimingAtSmashCheck(final Player player, final State reqState) {
		if (!this.allowGrab) {
			return null;
		}

        Location eye = player.getEyeLocation();
        Vector aim = eye.getDirection();
        EarthSmash nearest = null;
        double nearestDistance = grabRange;
        for (EarthSmash smash : getAbilities(EarthSmash.class)) {
            if (smash.location == null || smash.location.getWorld() != eye.getWorld()
                    || reqState != null && smash.state != reqState || !canTake(smash)) continue;
            Vector offset = smash.location.clone().add(.5, .5, .5).toVector().subtract(eye.toVector());
            double along = offset.dot(aim);
            if (along < 0 || along > nearestDistance
                    || offset.subtract(aim.clone().multiply(along)).lengthSquared() > grabDetectionRadius * grabDetectionRadius) continue;
            nearest = smash;
            nearestDistance = along;
        }
        return nearest;
	}

	/**
	 * This method handles any collision between an EarthSmash and the
	 * surrounding entities, the method only applies to earthsmashes that have
	 * already been shot.
	 */
	public void shootingCollisionDetection() {
		final List<Entity> entities = GeneralMethods.getEntitiesAroundPoint(this.location, this.hitRadius);
		for (final Entity entity : entities) {
			if (entity instanceof LivingEntity && entity != this.player && !this.affectedEntities.contains(entity)) {
                if (!mayAffect(entity) || com.projectsevenhavens.airbending.AirShield.blocksAttack(
                        this, entity.getLocation().add(0, entity.getHeight() / 2, 0))) continue;
				this.affectedEntities.add(entity);
				double damage = this.currentBlocks.size() / 13.0 * this.maxDamage;
				if (damage < this.minDamage) {
					damage = this.minDamage;
				}

				LivingEntity victim = (LivingEntity) entity;
				double health = victim.getHealth() + victim.getAbsorptionAmount();
				DamageHandler.damageEntity(entity, damage, this);
				if (victim.getHealth() + victim.getAbsorptionAmount() >= health) continue;
				final Vector travelVec = GeneralMethods.getDirection(this.location, entity.getLocation());
				applyBoulderImpulse(victim, travelVec.setY(this.knockup).normalize().multiply(this.knockback));
			}
		}
	}

	/**
	 * EarthSmash to EarthSmash collision can only happen when one of the
	 * Smashes have been shot by a player. If we find out that one of them have
	 * collided then we want to return since a smash can only remove 1 at a
	 * time.
	 */
	public void smashToSmashCollisionDetection() {
		for (final EarthSmash smash : getAbilities(EarthSmash.class)) {
			if (smash.location != null && smash != this && smash.location.getWorld() == this.location.getWorld() && smash.location.distanceSquared(this.location) < Math.pow(this.flightDetectionRadius, 2)) {
				smash.remove();
				this.remove();
				return;
			}
		}
	}

	/**
	 * Determines whether or not a player is trying to fly ontop of an
	 * EarthSmash. A player is considered "flying" if they are standing ontop of
	 * the earthsmash and holding shift.
	 */
	private static EarthSmash flyingInSmashCheck(final Player player) {
		for (final EarthSmash smash : getAbilities(EarthSmash.class)) {
			if (!smash.allowFlight) {
				continue;
			}
			// Check to see if the player is standing on top of the smash.
			if (smash.state == State.LIFTED) {
				if (smash.location.getWorld().equals(player.getWorld()) && smash.location.clone().add(0, 2, 0).distanceSquared(player.getLocation()) <= Math.pow(smash.flightDetectionRadius, 2)) {
					return smash;
				}
			}
		}
		return null;
	}

	/**
	 * A BlockRepresenter is used to keep track of each of the individual types
	 * of blocks that are attached to an EarthSmash. Without the representer
	 * then an EarthSmash can only be made up of 1 material at a time. For
	 * example, an ESmash that is entirely dirt, coalore, or sandstone. Using
	 * the representer will allow all the materials to be mixed together.
	 */
	public class BlockRepresenter {
		private int x, y, z;
		private Material type;
		private BlockData data;

		public BlockRepresenter(final int x, final int y, final int z, final Material type, final BlockData data) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.type = type;
			this.data = data;
		}

		public int getX() {
			return this.x;
		}

		public int getY() {
			return this.y;
		}

		public int getZ() {
			return this.z;
		}

		public Material getType() {
			return this.type;
		}

		public BlockData getData() {
			return this.data;
		}

		public void setX(final int x) {
			this.x = x;
		}

		public void setY(final int y) {
			this.y = y;
		}

		public void setZ(final int z) {
			this.z = z;
		}

		public void setType(final Material type) {
			this.type = type;
		}

		public void setData(final BlockData data) {
			this.data = data;
		}

		@Override
		public String toString() {
			return this.x + ", " + this.y + ", " + this.z + ", " + this.type.toString();
		}
	}

	public class Pair<F, S> {
		private F first; // first member of pair.
		private S second; // second member of pair.

		public Pair(final F first, final S second) {
			this.first = first;
			this.second = second;
		}

		public void setFirst(final F first) {
			this.first = first;
		}

		public void setSecond(final S second) {
			this.second = second;
		}

		public F getFirst() {
			return this.first;
		}

		public S getSecond() {
			return this.second;
		}
	}

	@Override
	public String getName() {
		return "EarthSmash";
	}

	@Override
	public Location getLocation() {
		return this.location;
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
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final TempBlock tblock : this.affectedBlocks) {
			locations.add(tblock.getLocation());
		}
		return locations;
	}

	public boolean isAllowGrab() {
		return this.allowGrab;
	}

	public void setAllowGrab(final boolean allowGrab) {
		this.allowGrab = allowGrab;
	}

	public boolean isAllowFlight() {
		return this.allowFlight;
	}

	public void setAllowFlight(final boolean allowFlight) {
		this.allowFlight = allowFlight;
	}

	public int getAnimationCounter() {
		return this.animationCounter;
	}

	public void setAnimationCounter(final int animationCounter) {
		this.animationCounter = animationCounter;
	}

	public int getProgressCounter() {
		return this.progressCounter;
	}

	public void setProgressCounter(final int progressCounter) {
		this.progressCounter = progressCounter;
	}

	public int getRequiredBendableBlocks() {
		return this.requiredBendableBlocks;
	}

	public void setRequiredBendableBlocks(final int requiredBendableBlocks) {
		this.requiredBendableBlocks = requiredBendableBlocks;
	}

	public int getMaxBlocksToPassThrough() {
		return this.maxBlocksToPassThrough;
	}

	public void setMaxBlocksToPassThrough(final int maxBlocksToPassThrough) {
		this.maxBlocksToPassThrough = maxBlocksToPassThrough;
	}

	public long getDelay() {
		return this.delay;
	}

	public void setDelay(final long delay) {
		this.delay = delay;
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public long getFlightDuration() {
		return this.flightDuration;
	}

	public void setFlightDuration(final long flightDuration) {
		this.flightDuration = flightDuration;
	}

	public long getFlightStartTime() {
		return this.flightStartTime;
	}

	public void setFlightStartTime(final long flightStartTime) {
		this.flightStartTime = flightStartTime;
		this.flightStartedTick = this.getRunningTicks();
	}

	public long getShootAnimationInterval() {
		return this.shootAnimationInterval;
	}

	public void setShootAnimationInterval(final long shootAnimationInterval) {
		this.shootAnimationInterval = shootAnimationInterval;
	}

	public long getFlightAnimationInterval() {
		return this.flightAnimationInterval;
	}

	public void setFlightAnimationInterval(final long flightAnimationInterval) {
		this.flightAnimationInterval = flightAnimationInterval;
	}

	public long getLiftAnimationInterval() {
		return this.liftAnimationInterval;
	}

	public void setLiftAnimationInterval(final long liftAnimationInterval) {
		this.liftAnimationInterval = liftAnimationInterval;
	}

	public double getGrabRange() {
		return this.grabRange;
	}

	public void setGrabRange(final double grabRange) {
		this.grabRange = grabRange;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getShootRange() {
		return this.shootRange;
	}

	public void setShootRange(final double shootRange) {
		this.shootRange = shootRange;
	}

	public double getMaxDamage() {
		return this.maxDamage;
	}

	public void setMaxDamage(final double maxDamage) {
		this.maxDamage = maxDamage;
	}

	public double getMinDamage() {
		return this.minDamage;
	}

	public void setMinDamage(final double minDamage) {
		this.minDamage = minDamage;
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

	public double getFlightSpeed() {
		return this.flightSpeed;
	}

	public void setFlightSpeed(final double flightSpeed) {
		this.flightSpeed = flightSpeed;
	}

	public double getGrabbedDistance() {
		return this.grabbedDistance;
	}

	public void setGrabbedDistance(final double grabbedDistance) {
		this.grabbedDistance = grabbedDistance;
	}

	public double getGrabDetectionRadius() {
		return this.grabDetectionRadius;
	}

	public void setGrabDetectionRadius(final double grabDetectionRadius) {
		this.grabDetectionRadius = grabDetectionRadius;
	}

	public double getFlightDetectionRadius() {
		return this.flightDetectionRadius;
	}

	public void setFlightDetectionRadius(final double flightDetectionRadius) {
		this.flightDetectionRadius = flightDetectionRadius;
	}

	public State getState() {
		return this.state;
	}

	public void setState(final State state) {
		this.state = state;
	}

	public Block getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Block origin) {
		this.origin = origin;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BlockRepresenter> getCurrentBlocks() {
		return this.currentBlocks;
	}

	public ArrayList<TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
