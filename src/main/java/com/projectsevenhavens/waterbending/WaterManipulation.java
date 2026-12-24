package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.TeamContact;
import org.bukkit.Location;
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
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.ice.FlashFreeze;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class WaterManipulation extends WaterAbility {

    private boolean returnableWater, portable;
    private static final long PREPARATION_TICKS = 200;

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> AFFECTED_LAYERS = new ConcurrentHashMap<>();

	private static final BlockData WATER_6 = GeneralMethods.getWaterData(6);
	private static final BlockData WATER_7 = GeneralMethods.getWaterData(7);
	private static final BlockData WATER = Material.WATER.createBlockData();

	private boolean progressing;
	private boolean falling;
	private boolean settingUp;
	private boolean displacing;
	private boolean prepared;
	private DynamicSources.FollowUp automaticMark;
	private WaterSourceVolume.Selection selected;
	private int preparedSlot = -1;
	private static final java.util.Set<java.util.UUID> RELEASING = new java.util.HashSet<>();
	private int dispelRange;
	private long time;
	private long lastFrame;
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long interval;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute("Deflect" + Attribute.RANGE) @DayNightFactor
	private double deflectRange;
	private double collisionRadius;
	private Block sourceBlock;
	private Location location;
	private TempBlock trail, trail2, source;
	private Block lastDisplayCell;
	private Location firstDestination;
	private Location targetDestination;
	private Vector firstDirection;
	private Vector targetDirection;

	public WaterManipulation(final Player player) {
		this(player, false);
	}

	private WaterManipulation(Player player, boolean idlePunch) {
		super(player);
		setFields();
		recalculateAttributes();
		if (bPlayer == null || !bPlayer.canBendIgnoreBindsCooldowns(this)) return;
		boolean ready = !bPlayer.isOnCooldown(this);
		if (idlePunch && !ready) return;
		if (ready && deflectIncoming()) return;

		// A fresh gesture replaces an unlaunched selection, even on a miss. Never retire a flight.
		cancelPrevious(player);
		// A paid draw arms follow-ups on this slot only. The punch ray now aims the
		// stream. Search the nearby terrain independently, without using inventory bottles.
		boolean follow = DynamicSources.armed(player, getName());
		if (follow && (idlePunch || BlockSource.aimed(player, selectRange) == null)) {
			if (idlePunch && !bPlayer.canBend(this)) return;
			Block next = nextSource();
			if (next != null) {
				if (!idlePunch) automaticMark = new DynamicSources.FollowUp();
				prepare(next);
				if (idlePunch && isPreparingSource()) moveWater();
			} else if (!idlePunch) WaterSourceVolume.missingSource(this, selectRange);
			return;
		}
		// The first gesture only prepares a draw. A remembered sneak source takes priority over a bottle.
		Block block = WaterSourceVolume.hasRecovered(this) ? portableOrigin() : null;
		if (block == null) block = BlockSource.getWaterSourceBlock(player, selectRange,
				ClickType.SHIFT_DOWN, true, true, bPlayer.canPlantbend(), true, false);
		// The opening sneak of another WaterControl combo must preserve its own paid draw.
		if (!idlePunch && !DynamicSources.armed(player, "WaterControl")) DynamicSources.forget(player);
		if (block == null) block = portableOrigin();
		if (block == null) {
			WaterSourceVolume.missingSource(this, selectRange);
			return;
		}
		prepare(block);
	}

	private Block nextSource() {
		return DynamicSources.next(this, selectRange, block -> {
			if (!WaterSourceVolume.canDraw(this, block, 1)) return false;
			Location from = block.getLocation().add(.5, .5, .5);
			for (int i = 1; i <= 2; i++) {
				Location above = from.clone().add(0, i, 0);
				if (!loaded(above) || RegionProtection.isRegionProtected(this, above)) return false;
			}
			return WaterSpout.clearProjectilePath(from, new Vector(0, 2, 0), .03, block::equals);
		});
	}

	private Block portableOrigin() {
		Location eye = GeneralMethods.getBendingEye(player);
		Location at = eye.clone().add(eye.getDirection());
		if (!loaded(at) || !at.getBlock().getType().isAir() || !eye.getBlock().isPassable()
				|| TempBlock.isTempBlock(at.getBlock()) || RegionProtection.isRegionProtected(this, at)
				|| !WaterSourceVolume.selectPortable(this)) return null;
		portable = true;
		return at.getBlock();
	}

	public WaterManipulation(final Player player, final Block source) {
		super(player);
		setFields();
		if (source != null) prepare(source);
	}

	private void prepare(Block block) {
		sourceBlock = block;
		focusBlock();
		preparedSlot = player.getInventory().getHeldItemSlot();
		prepared = true;
		start(false);
		time = System.currentTimeMillis();
	}

	private void setFields() {
		this.progressing = false;
		this.falling = false;
		this.settingUp = false;
		this.displacing = false;
		this.collisionRadius = getConfig().getDouble("Abilities.Water.WaterManipulation.CollisionRadius");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterManipulation.Cooldown");
		this.selectRange = getConfig().getDouble("Abilities.Water.WaterManipulation.SelectRange");
		this.range = getConfig().getDouble("Abilities.Water.WaterManipulation.Range");
		this.knockback = getConfig().getDouble("Abilities.Water.WaterManipulation.Knockback");
		this.damage = getConfig().getDouble("Abilities.Water.WaterManipulation.Damage");
		this.speed = getConfig().getDouble("Abilities.Water.WaterManipulation.Speed");
		this.deflectRange = getConfig().getDouble("Abilities.Water.WaterManipulation.DeflectRange");

		this.interval = (long) (1000. / this.speed);
	}

	private static void cancelPrevious(final Player player) {
		for (final WaterManipulation oldmanip : List.copyOf(getAbilities(player, WaterManipulation.class))) {
			if (oldmanip.isPreparingSource()) oldmanip.remove();
		}
	}

	public static void preparationSlotChanged(final Player player, final int newSlot) {
		for (final WaterManipulation ability : List.copyOf(getAbilities(player, WaterManipulation.class))) {
			if (ability.isPreparingSource() && ability.preparedSlot != newSlot) ability.remove();
		}
	}

	private boolean isPreparingSource() {
		return this.prepared && !this.progressing && !this.falling && !this.isRemoved();
	}

	private boolean canUsePreparedSource() {
		if (this.sourceBlock == null || !this.sourceBlock.getWorld().equals(this.player.getWorld())
				|| this.getRunningTicks() > PREPARATION_TICKS
				|| this.preparedSlot != this.player.getInventory().getHeldItemSlot()
				|| !this.bPlayer.getBoundAbilityName().equalsIgnoreCase(this.getName())) return false;
		final Location sourceLoc = this.sourceBlock.getLocation();
		if (!loaded(sourceLoc) || RegionProtection.isRegionProtected(this, sourceLoc)
				|| selected == null || !selected.matches(sourceBlock)
				|| selected.layer() != null && !isBendableWaterTempBlock(selected.layer())) return false;
        if (portable) return WaterSourceVolume.available(this) && sourceBlock.getType().isAir()
                && !TempBlock.isTempBlock(sourceBlock);
		return Double.isFinite(selectRange) && selectRange > 0
				&& player.getEyeLocation().distanceSquared(sourceLoc.add(.5, .5, .5)) <= selectRange * selectRange
				&& isSource(player, sourceBlock);
	}

	private void releaseWater(TempBlock layer) {
		if (layer == null || layer.getAbility().orElse(null) != this) return;
		Block at = layer.getBlock();
		if (AFFECTED_LAYERS.remove(at, layer)) AFFECTED_BLOCKS.remove(at);
		WaterSourceVolume.releaseLayer(layer);
	}

	private void focusBlock() {
		this.location = this.sourceBlock.getLocation().add(.5, .5, .5);
		this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
	}

	private Location getToEyeLevel() {
		final Location loc = this.location.clone();
		final double dy = this.targetDestination.getY() - loc.getY();
		if (dy <= 2) {
			loc.add(0, 2, 0);
		} else {
			loc.setY(this.targetDestination.getY() - 1);
		}
		return loc;
	}

	boolean canLiftThrough(Block block) {
		return progressing && settingUp && !isRemoved() && !portable
				&& (selected != null && selected.matchesIce(block)
					|| WaterSourceVolume.spentIce(this, block)
					|| com.projectsevenhavens.waterbending.plant.PlantRegrowth.extracted(this, block));
	}

	public void moveWater() {
        if (!isStarted() || isRemoved() || this.progressing || this.falling) return;
        if (!this.canUsePreparedSource() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
            this.remove();
            return;
        }
        this.prepared = false;
		if (this.sourceBlock != null) {
			if (this.sourceBlock.getWorld().equals(this.player.getWorld())) {
				this.targetDestination = getTargetLocation(this.player, this.range);

				if (this.targetDestination == null || this.targetDestination.distanceSquared(this.location) <= 1) {
					this.progressing = false;
					this.targetDestination = null;
					this.remove();
					return;
				} else {
					
					this.settingUp = true;
					this.firstDestination = this.getToEyeLevel();
					this.firstDirection = GeneralMethods.getDirection(this.location, this.firstDestination).normalize();
					if (this.firstDestination.distanceSquared(this.targetDestination) < 1e-10
							|| !Double.isFinite(this.range) || this.range <= 0) {
						remove();
						return;
					}
					this.targetDestination = GeneralMethods.getPointOnLine(this.firstDestination, this.targetDestination, this.range);
					this.targetDirection = GeneralMethods.getDirection(this.firstDestination, this.targetDestination).normalize();
					if (!canUsePreparedSource() || this.bPlayer.isOnCooldown(this)) {
						remove();
						return;
					}
					boolean paid = portable ? WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false))
							: WaterSourceVolume.draw(this, sourceBlock, 1, () -> !isRemoved() && Stamina.spend(this, false));
					if (!paid || isRemoved()) {
						remove();
						return;
					}
					if (!portable) DynamicSources.remember(this, selected.source(), selected.data().getMaterial());
					this.returnableWater = portable;
					this.progressing = true;
				}
			}
			this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public void progress() {
		if (location == null || !location.getWorld().equals(player.getWorld()) || !loaded(location)
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		}

		if (!this.progressing && !this.falling) {
			if (!canUsePreparedSource() || automaticMark != null && !automaticMark.valid(this)) { remove(); return; }
			if (automaticMark != null && automaticMark.due(this)) { releaseMark(); return; }
		}

		if (progressing && !falling ? cadence.due(getRunningTicks(), interval, WaterPace.ATTACK)
				: BlockSource.projectileFrame(getRunningTicks(), lastFrame, interval)) {
			lastFrame = getRunningTicks();
			if (this.falling) {
				this.remove();
				recoverWater();
				return;
			} else {
				if (!this.progressing) {
					playFocusWaterEffect(player, selected);
					return;
				}

				this.time = System.currentTimeMillis();
				if (this.settingUp && this.location.getY() >= this.firstDestination.getY() - .5) {
					this.settingUp = false;
					return;
				}

				Vector direction;
				if (this.settingUp) {
					direction = this.firstDirection;
				} else {
					direction = this.targetDirection;
				}

				Location previous = location.clone();
				if (displacing) {
					Location target = BlockSource.projectileBlockAim(player, dispelRange, layer -> movingWater(player, layer));
					if (target == null) { remove(); return; }
					direction = target.toVector().subtract(location.toVector());
					if (direction.lengthSquared() > 1) direction.normalize();
				} else if (java.util.concurrent.ThreadLocalRandom.current().nextInt(4) == 0) {
					playWaterbendingSound(location);
				}
				// A shallow diagonal can end in the same cell. Keep its fractional movement and
				// the existing layer, instead of advancing twice and skipping a contact.
				location = previous.clone().add(direction);
				if (!loaded(location)) { remove(); return; }
				Block block = location.getBlock();

				Vector sweep = this.location.toVector().subtract(previous.toVector());
				if (RegionProtection.isRegionProtected(this, this.location) || AirShield.blocksAttack(this, previous, this.location)
						|| isRemoved()) {
					this.remove();
					return;
				}
				if (sweep.lengthSquared() > 0 && !WaterSpout.clearTravelPath(previous, sweep, .03, settingUp ? this : null)) {
					this.remove();
					if (!settingUp) recoverWater();
					return;
				}

				if (!settingUp && !displacing && reactAlong(previous, sweep)) { remove(); return; }
				if (canLiftThrough(block)) {
					// Never overwrite the original ice or a paid cell's dry result.
					return;
				}
				if (isTransparent(this.player, block) && !block.isLiquid()) {
					if (isPlant(block) && block.isPassable()
							&& (!com.projectsevenhavens.waterbending.plant.PlantRegrowth.drain(this, block, false) || isRemoved())) {
						remove();
						return;
					}
				} else if (block.getType() != Material.AIR && !isWater(block)) {
					this.remove();
					recoverWater();
					return;
				}

				if (!displacing && !settingUp && TeamContact.sample(this, location)) {
					// The combo takes the paid draw, just like a collision that consumes the shot.
					progressing = false;
					remove();
					return;
				}
				if (isRemoved()) return;
				if (!this.displacing && !this.settingUp && this.collisionRadius > 0) {
					final Location center = block.getLocation().add(.5, .5, .5);
					int visited = 0;
					for (final Entity entity : ProjectileContact.inBlock(this, block, this.collisionRadius)) {
						if (++visited > 128) break;
						if (!(entity instanceof LivingEntity living) || living.getWorld() != center.getWorld() || !opponent(player, entity)
								|| RegionProtection.isRegionProtected(this, entity.getLocation())) continue;
						final Vector toTarget = entity.getBoundingBox().getCenter().subtract(center.toVector());
						if (!WaterSpout.clearTravelPath(center, toTarget, .03)) continue;
						boolean accepted = DamageHandler.damageEntityConfirmed(living, this.damage, this);
						if (isRemoved() || player.getWorld() != center.getWorld()) return;
						if (!accepted) continue;
						boolean firstHit = this.progressing;
						this.progressing = false;
						if (!opponent(player, living) || living.getWorld() != player.getWorld()) continue;
						Vector push = GeneralMethods.getBendingEye(player).getDirection().multiply(this.knockback);
						GeneralMethods.trySetVelocity(this, living, push, (target, actual) ->
								target == living && !isRemoved() && opponent(player, living)
								&& living.getWorld() == center.getWorld() && loaded(living.getLocation().add(actual))
								&& !RegionProtection.isRegionProtected(this, living.getLocation())
								&& !RegionProtection.isRegionProtected(this, living.getLocation().add(actual)));
						if (isRemoved() || player.getWorld() != center.getWorld()) return;
						AirAbility.breakBreathbendingHold(living);
						if (firstHit) FlashFreeze.acceptedHit(this, living);
						if (isRemoved()) return;
					}
				}

				if (!this.progressing) {
					this.remove();
					recoverWater();
					return;
				}

				this.sourceBlock = block;
				if (isRemoved()) return;
				addWater(block);

				if (this.location.distanceSquared(this.targetDestination) <= 1 || this.location.distanceSquared(this.firstDestination) > this.range * this.range) {
					this.progressing = false;
					this.remove();
					recoverWater();
				}
			}
		}
	}

	private void steer(Location target) {
		if (target == null || location == null || target.getWorld() != location.getWorld()) return;
		// Looking through the head of a shot must not send it straight back into its own layer.
		if (target.getBlock().equals(location.getBlock()))
			target = GeneralMethods.pointAhead(player, Math.min(128, range));
		Vector delta = GeneralMethods.getDirection(location, target);
		if (delta.lengthSquared() < 1e-10) return;
		this.targetDirection = delta.normalize();
		this.targetDestination = target;
	}

	private TempBlock fade(TempBlock layer, BlockData data) {
		if (layer == null || layer.getAbility().orElse(null) != this) return null;
		if (!isRemoved() && layer.isExposed() && !RegionProtection.isRegionProtected(this, layer.getLocation())
				&& !isRemoved() && layer.isExposed()) {
			layer.setType(data);
			if (!isRemoved() && layer.isExposed()) return layer;
		}
		releaseWater(layer);
		return null;
	}

	private void addWater(final Block block) {
		// Repeated samples in one cell do not age the trail. Real water and other casts
		// occupy a position without a lease, so old water still recedes behind a crossing.
		if (block.equals(lastDisplayCell)) return;
		lastDisplayCell = block;
		TempBlock head = TempBlock.get(block);
		if (head != null && (head == source || head == trail || head == trail2)
				&& head.getAbility().orElse(null) == this && head.isExposed()) {
			if (head == source) return;
		} else if (isWater(block)) {
			block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().add(.5, .5, .5), 5, Math.random(), Math.random(), Math.random(), 0, null, true);
			head = null;
		} else if (head == null && block.getType().isAir() && !TempBlock.hasRecoveryRecord(block)) {
			head = new TempBlock(block, WATER, this).setBendableSource(false);
			if (isRemoved() || !head.isExposed()) {
				releaseWater(head);
				if (isRemoved()) return;
				head = null;
			} else {
				AFFECTED_LAYERS.put(block, head);
				AFFECTED_BLOCKS.put(block, block);
			}
		} else head = null;

		TempBlock expired = null;
		if (head == null || head != trail) {
			if (head != trail2) expired = trail2;
			trail2 = trail;
		}
		trail = source;
		source = head;
		releaseWater(expired);
		source = fade(source, WATER);
		trail = fade(trail, WATER_7);
		trail2 = fade(trail2, WATER_6);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player player) {
		boolean broke = false;
		for (final WaterManipulation manip : getAbilities(WaterManipulation.class)) {
			if (manip.location.getWorld().equals(location.getWorld()) && !player.equals(manip.player) && manip.progressing) {
				if (manip.location.distanceSquared(location) <= radius * radius) {
					manip.remove();
					broke = true;
				}
			}
		}
		return broke;
	}

	/** Blocks other water manips */
	public static void block(final Player player) {
		for (final WaterManipulation manip : getAbilities(WaterManipulation.class)) {
			if (!manip.location.getWorld().equals(player.getWorld())) {
				continue;
			} else if (!manip.progressing) {
				continue;
			} else if (manip.getPlayer().equals(player)) {
				continue;
			} else if (RegionProtection.isRegionProtected(manip, manip.location)) {
				continue;
			}

			if (canDeflect(player, manip)) {
                manip.remove();
			}
		}
	}

	public static boolean canBubbleWater(final Block block) {
		return canPhysicsChange(block);
	}

	public static boolean canFlowFromTo(final Block from, final Block to) {
		if (AFFECTED_BLOCKS.containsKey(to) || AFFECTED_BLOCKS.containsKey(from)) {
			return false;
		} else if (WaterSpout.getAffectedBlocks().containsKey(to) || WaterSpout.getAffectedBlocks().containsKey(from)) {
			return false;
		} else if (SurgeWall.getAffectedBlocks().containsKey(to) || SurgeWall.getAffectedBlocks().containsKey(from)) {
			return false;
		} else if (SurgeWall.getWallBlocks().containsKey(to) || SurgeWall.getWallBlocks().containsKey(from)) {
			return false;
		} else if (SurgeWave.isBlockWave(to) || SurgeWave.isBlockWave(from)) {
			return false;
		} else if (isAdjacentToFrozenBlock(to) || isAdjacentToFrozenBlock(from)) {
			return false;
		}
		return true;
	}

	public static boolean canPhysicsChange(final Block block) {
		if (AFFECTED_BLOCKS.containsKey(block)) {
			return false;
		} else if (WaterSpout.getAffectedBlocks().containsKey(block)) {
			return false;
		} else if (SurgeWall.getAffectedBlocks().containsKey(block)) {
			return false;
		} else if (SurgeWall.getWallBlocks().containsKey(block)) {
			return false;
		} else if (SurgeWave.isBlockWave(block)) {
			return false;
		} else if (TempBlock.isTempBlock(block) && !WaterAbility.isBendableWaterTempBlock(block)) {
			return false;
		}
		return true;
	}

	private static boolean movingWater(Player player, TempBlock layer) {
		return layer.getAbility().orElse(null) instanceof WaterManipulation shot
				&& shot.player == player && shot.progressing && !shot.isRemoved()
				&& (layer == shot.source || layer == shot.trail || layer == shot.trail2);
	}

	private static Location getTargetLocation(final Player player, final double range) {
		return BlockSource.projectileAim(player, range, 0, target -> opponent(player, target),
				layer -> movingWater(player, layer));
	}

	private void releaseMark() {
		if (!isPreparingSource()) return;
		if (automaticMark != null) {
			if (!automaticMark.valid(this)) { remove(); return; }
			if (!automaticMark.press(this)) return;
			if (!bPlayer.canBend(this) || !DynamicSources.visible(GeneralMethods.getBendingEye(player), sourceBlock, selectRange)) {
				remove();
				return;
			}
		} else if (bPlayer.isOnCooldown(this)) return;
		moveWater();
	}

	/** A punch steers every detached stream first, then releases at most one prepared draw. */
	public static void moveWater(final Player player) {
		if (!RELEASING.add(player.getUniqueId())) return;
		try { releaseOrPrepare(player); }
		finally { RELEASING.remove(player.getUniqueId()); }
	}

	private static void releaseOrPrepare(Player player) {
		final BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) return;
		WaterManipulation held = null;
		boolean inFlight = false;
		Location aim = null;
		double aimRange = 0;
		for (WaterManipulation shot : List.copyOf(getAbilities(player, WaterManipulation.class))) {
			if (shot.player != player || shot.bPlayer != profile || shot.isRemoved()) continue;
			if (shot.isPreparingSource()) {
				if (held == null || shot.getId() > held.getId()) held = shot;
				continue;
			}
			if (!shot.progressing || shot.falling || shot.location == null || shot.location.getWorld() != player.getWorld()) continue;
			inFlight = true;
			if (shot.settingUp || !loaded(shot.location) || !profile.canBendIgnoreBindsCooldowns(shot)
					|| RegionProtection.isRegionProtected(shot, shot.location) || shot.isRemoved()) continue;
			if (aim == null || shot.range != aimRange) {
				aimRange = shot.range;
				aim = getTargetLocation(player, aimRange);
			}
			if (aim != null && !shot.isRemoved() && aim.getWorld() == shot.location.getWorld()) shot.steer(aim.clone());
		}
		if (held != null) {
			held.releaseMark();
		} else if (!inFlight || DynamicSources.armed(player, "WaterManipulation")) {
			new WaterManipulation(player, true);
		}
	}

	private void recoverWater() {
        if (!returnableWater || sourceBlock == null || sourceBlock.getWorld() != player.getWorld()
                || !loaded(sourceBlock.getLocation()) || RegionProtection.isRegionProtected(this, sourceBlock.getLocation())) return;
        WaterSourceVolume.recover(this, () -> {
            if (!returnableWater) return false;
            returnableWater = false;
            return true;
        });
    }

    private static boolean opponent(Player caster, Entity entity) {
		if (entity == caster || !entity.isValid() || entity.isDead() || entity instanceof org.bukkit.entity.ArmorStand
				|| entity.hasMetadata("BendingImmunity") || entity.isInvulnerable() || BendingBoardManager.isTeammate(caster, entity)) return false;
        if (!(entity instanceof Player other)) return true;
		return other.isOnline() && caster.canSee(other) && other.getGameMode() != org.bukkit.GameMode.CREATIVE
				&& other.getGameMode() != org.bukkit.GameMode.SPECTATOR && caster.getWorld().getPVP()
                && !Commands.invincible.contains(other.getName());
    }

    private static boolean loaded(Location at) {
        final var world = at.getWorld();
        return Double.isFinite(at.getX()) && Double.isFinite(at.getY()) && Double.isFinite(at.getZ())
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private static boolean canDeflect(Player caster, WaterManipulation shot) {
		return canDeflect(caster, shot, shot.selectRange, shot.deflectRange);
	}

	private static boolean canDeflect(Player caster, WaterManipulation shot, double reach, double width) {
		if (shot.isRemoved() || !shot.progressing || shot.settingUp || shot.location == null || !loaded(shot.location)
				|| shot.location.getWorld() != caster.getWorld() || shot.player.getWorld() != caster.getWorld()
				|| !opponent(caster, shot.player)
                || RegionProtection.isRegionProtected(caster, shot.location, "WaterManipulation")
                || RegionProtection.isRegionProtected(shot, shot.location)) return false;
        Location eye = GeneralMethods.getBendingEye(caster);
        Location center = shot.location;
        Vector delta = center.toVector().subtract(eye.toVector());
		return delta.dot(eye.getDirection()) > 0 && delta.lengthSquared() <= Math.pow(Math.min(32, reach), 2)
				&& GeneralMethods.getDistanceFromLine(eye.getDirection(), eye, center) < Math.min(8, width)
                && WaterSpout.clearTravelPath(eye, delta, .01);
    }

	/** A fresh sneak or idle punch can intercept the nearest eligible stream as a new paid cast. */
	private boolean deflectIncoming() {
		Location eye = player.getEyeLocation();
		WaterManipulation incoming = null;
		double nearest = Double.POSITIVE_INFINITY;
		for (WaterManipulation shot : List.copyOf(getAbilities(WaterManipulation.class))) {
			if (!canDeflect(player, shot, selectRange, deflectRange)) continue;
			double distance = shot.location.distanceSquared(eye);
			if (distance < nearest) {
				incoming = shot;
				nearest = distance;
			}
		}
		if (incoming == null) return false;
		location = incoming.location.clone();
		sourceBlock = location.getBlock();
		firstDestination = location.clone();
		start(false);
		if (!isStarted() || isRemoved()) return true;
		steer(getTargetLocation(player, range));
		if (targetDirection == null || !canDeflect(player, incoming, selectRange, deflectRange)
				|| !location.equals(incoming.location) || !bPlayer.canBend(this) || isRemoved() || incoming.isRemoved()
				|| !Stamina.spend(this, false)) {
			remove();
			return true;
		}
		returnableWater = incoming.returnableWater;
		incoming.returnableWater = false;
		progressing = true;
		time = System.currentTimeMillis();
		incoming.remove();
		cancelPrevious(player);
		bPlayer.addCooldown(this);
		return true;
	}

	@Override
	public void remove() {
		if (this.isRemoved()) return;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		releaseWater(this.source);
		releaseWater(this.trail);
		releaseWater(this.trail2);
		this.source = this.trail = this.trail2 = null;
		lastDisplayCell = null;
	}

	public static void removeAroundPoint(final Location location, final double radius) {
		for (final WaterManipulation manip : getAbilities(WaterManipulation.class)) {
			if (manip.location.getWorld().equals(location.getWorld())) {
				if (manip.location.distanceSquared(location) <= radius * radius) {
					manip.remove();
				}
			}
		}
	}

	@Override
	public String getName() {
		return "WaterManipulation";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return null;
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
		return this.progressing;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public boolean isFalling() {
		return this.falling;
	}

	public void setFalling(final boolean falling) {
		this.falling = falling;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isDisplacing() {
		return this.displacing;
	}

	public void setDisplacing(final boolean displacing) {
		this.displacing = displacing;
	}

	public boolean isPrepared() {
		return this.prepared;
	}

	public void setPrepared(final boolean prepared) {
		this.prepared = prepared;
	}

	public int getDispelRange() {
		return this.dispelRange;
	}

	public void setDispelRange(final int dispelRange) {
		this.dispelRange = dispelRange;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getPushFactor() {
		return this.knockback;
	}

	public void setPushFactor(final double pushFactor) {
		this.knockback = pushFactor;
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

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public TempBlock getTrail() {
		return this.trail;
	}

	public void setTrail(final TempBlock trail) {
		this.trail = trail;
	}

	public TempBlock getTrail2() {
		return this.trail2;
	}

	public void setTrail2(final TempBlock trail2) {
		this.trail2 = trail2;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getTargetDestination() {
		return this.targetDestination;
	}

	public void setTargetDestination(final Location targetDestination) {
		this.targetDestination = targetDestination;
	}

	public Vector getFirstDirection() {
		return this.firstDirection;
	}

	public void setFirstDirection(final Vector firstDirection) {
		this.firstDirection = firstDirection;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public static Map<Block, Block> getAffectedBlocks() {
		return AFFECTED_BLOCKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing && !settingUp && !displacing ? ElementalPart.WATER_SHOT : ElementalPart.NONE;
    }
}
