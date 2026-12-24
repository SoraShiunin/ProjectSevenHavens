package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.util.ProjectileContact;

import java.util.ArrayList;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;

public class EarthBlast extends EarthAbility {
	private final DisplayMotion displayMotion = new DisplayMotion();
	private boolean isProgressing;
	final int castSlot;
	private boolean isAtDestination;
	private boolean isSettingUp;
	private boolean canHitSelf;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute("DeflectRange")
	private double deflectRange;
	private double collisionRadius;
	private Material sourceType;
	private Location location;
	private Location destination;
	private Location firstDestination;
	private Block sourceBlock;
	// Direct flight leases one real block. Only the optional pull-to-hand style uses a display.
	private static final double BLOCK_RADIUS = .5;
	private static final double DISPLAY_RADIUS = .275;
	private final ArrayList<TempBlock> flight = new ArrayList<>(1);
	private org.bukkit.block.data.BlockData stone;
	private long lastFrame;
	private WaterPace.Cadence waterCadence;
	private boolean managed, direct, ready, queued;
	private DynamicSources.FollowUp automaticMark;
	private double travelled;
	private org.bukkit.entity.BlockDisplay display;
	private org.bukkit.block.data.BlockData appearance;
	private TempBlock selectedLayer;
	private TempBlock borrowed;
	private EarthLayers.SnowCover selectedCover;
	private final ArrayList<TempBlock> snowLayers = new ArrayList<>(1);
	private static final java.util.Set<java.util.UUID> SELECTING = new java.util.HashSet<>();
	private boolean redirecting;
	private org.bukkit.block.data.BlockData legacyCell;

	public EarthBlast(final Player player) {
		this(player, false);
	}

	private EarthBlast(Player player, boolean repeat) {
		super(player);
		this.castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;

		this.isProgressing = false;
		this.isAtDestination = false;
		this.isSettingUp = true;
		this.deflectRange = getConfig().getDouble("Abilities.Earth.EarthBlast.DeflectRange");
		this.collisionRadius = getConfig().getDouble("Abilities.Earth.EarthBlast.CollisionRadius");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthBlast.Cooldown");
		this.canHitSelf = getConfig().getBoolean("Abilities.Earth.EarthBlast.CanHitSelf");
		this.range = getConfig().getDouble("Abilities.Earth.EarthBlast.Range");
		this.damage = getConfig().getDouble("Abilities.Earth.EarthBlast.Damage");
		this.pushFactor = getConfig().getDouble("Abilities.Earth.EarthBlast.Push");
		this.selectRange = getConfig().getDouble("Abilities.Earth.EarthBlast.SelectRange");
		this.time = System.currentTimeMillis();

		managed = getConfig().getBoolean("Abilities.Earth.EarthBlast.HoveringSource", true);
		direct = managed && getConfig().getBoolean("Abilities.Earth.EarthBlast.DirectLaunch", true);
		if (direct && getConfig().getBoolean("Abilities.Earth.EarthBlast.MatchWaterSpeed", false)) waterCadence = new WaterPace.Cadence();
		this.speed = waterCadence != null
				? getConfig().getDouble("Abilities.Water.WaterManipulation.Speed", 20)
				: getConfig().getDouble("Abilities.Earth.EarthBlast.Speed", 5);
		if (direct && (!Double.isFinite(speed) || speed <= 0)) return;
		this.interval = (long) (1000.0 / this.speed);
		if (repeat && !direct) return;
		if (this.bPlayer == null || getAbilities(EarthBlast.class).size() + SELECTING.size() >= 256
				|| !SELECTING.add(player.getUniqueId())) return;
		try {
			if (repeat || managed && !direct) {
				if (!bPlayer.canBend(this)) return;
			} else if (!bPlayer.canBendIgnoreCooldowns(this)) return;
			for (var shot : java.util.List.copyOf(getAbilities(player, EarthBlast.class))) {
				if (shot.isRemoved() || shot.isProgressing) continue;
				if (repeat || !shot.direct || shot.redirecting) return;
				shot.remove();
			}
			if (!repeat && deflectIncoming()) {
				DynamicSources.forget(player);
				return;
			}
			if (repeat ? prepare(followUp()) : markSource()) {
				start(!managed);
				if (managed && isStarted() && !isRemoved()) {
					if (!direct) extractSource();
					else if (repeat) fireMark();
					else SourceFocus.earth(player, sourceBlock, appearance);
				}
				this.time = System.currentTimeMillis();
			}
		} finally {
			SELECTING.remove(player.getUniqueId());
		}
	}

	private boolean mayHit(LivingEntity target) {
		if (!target.isValid() || target.isDead() || target.getWorld() != player.getWorld()
				|| target.hasMetadata("BendingImmunity") || target.isInvulnerable()
				|| GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
		if (target.equals(player)) return canHitSelf;
		if (target instanceof Player other && (!other.isOnline() || !player.getWorld().getPVP() || !player.canSee(other)
				|| other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR
				|| Commands.invincible.contains(other.getName()))) return false;
		return !BendingBoardManager.isTeammate(player, target);
	}

	private boolean canTake(EarthBlast shot, Location eye, double limit) {
		if (!shot.isProgressing || shot.direct && (shot.isSettingUp || !shot.holdsHead()) || shot.isRemoved() || shot.player.equals(player)
				|| shot.location == null || shot.location.getWorld() != eye.getWorld() || shot.sourceType == null
				|| isLava(shot.sourceType) || isMetal(shot.sourceType) && !bPlayer.canMetalbend()
				|| isSand(shot.sourceType) && !bPlayer.canSandbend()) return false;
		Vector delta = shot.location.toVector().subtract(eye.toVector());
		double distance = delta.lengthSquared();
		if (distance <= .0001 || distance > limit || delta.dot(eye.getDirection()) <= 0
				|| GeneralMethods.getDistanceFromLine(eye.getDirection(), eye, shot.location) > deflectRange
				|| !mayHit(shot.player) || GeneralMethods.isRegionProtectedFromBuild(this, shot.location)
				|| GeneralMethods.isRegionProtectedFromBuild(shot, shot.location)) return false;
		int samples = (int) Math.ceil(Math.sqrt(distance) / .2);
		for (int i = 0; i <= samples; i++) {
			if (!EarthAim.loaded(eye.clone().add(delta.clone().multiply(i / (double) samples)))) return false;
		}
		var obstruction = eye.getWorld().rayTraceBlocks(eye, delta.normalize(), Math.sqrt(distance),
				org.bukkit.FluidCollisionMode.NEVER, true);
		return !shot.isRemoved() && (obstruction == null
				|| shot.direct && shot.holdsHead() && shot.head().getBlock().equals(obstruction.getHitBlock())
				|| !shot.managed && shot.ownsLegacyCell()
				&& shot.sourceBlock.equals(obstruction.getHitBlock()));
	}

	private boolean deflectIncoming() {
		if (bPlayer.isOnCooldown(this) || !Double.isFinite(selectRange) || !Double.isFinite(deflectRange)) return false;
		Location eye = GeneralMethods.getBendingEye(player);
		EarthBlast nearest = null;
		double reach = Math.clamp(selectRange, 0, 24);
		double nearestDistance = reach * reach;
		for (EarthBlast shot : getAbilities(EarthBlast.class)) {
			if (shot.redirecting || !canTake(shot, eye, nearestDistance)) continue;
			nearest = shot;
			nearestDistance = eye.distanceSquared(shot.location);
		}
		if (nearest == null) return false;
		if (!nearest.managed) {
			if (Stamina.spend(this, false)) {
				nearest.setPlayer(player);
				nearest.redirect(player, nearest.getTargetLocation());
				bPlayer.addCooldown(this);
			}
			return true;
		}
		// A redirected shot has the recipient's own cast and range. The original owner
		// retires the borrowed source. Transfer the moving cell without rewriting it.
		final Player sender = nearest.player;
		managed = true;
		direct = nearest.direct;
		stone = nearest.stone;
		sourceType = nearest.sourceType;
		sourceBlock = nearest.sourceBlock;
		appearance = nearest.appearance;
		location = nearest.location.clone();
		if (isMetal(sourceType)) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.MetalDamageMultiplier", 1.25);
		isProgressing = true;
		isSettingUp = false;
		destination = direct ? directTarget(nearest.head()) : getTargetLocation();
		if (destination == null) return true;
		// Neither projectile can be taken from a nested cast during start or protection callbacks.
		redirecting = nearest.redirecting = true;
		try {
			start(false);
			if (!isStarted() || isRemoved() || !bPlayer.canBend(this) || nearest.player != sender
					|| !canTake(nearest, GeneralMethods.getBendingEye(player), reach * reach)
					|| !location.equals(nearest.location) || isRemoved() || !Stamina.spend(this, false)) {
				if (isStarted() && !isRemoved()) remove();
				return true;
			}
			if (direct) {
				if (!nearest.holdsHead() || isRemoved()) { remove(); return true; }
				flight.add(nearest.flight.removeLast().setAbility(this));
				lastFrame = nearest.lastFrame;
				waterCadence = nearest.waterCadence;
			} else {
				display = nearest.display;
				nearest.display = null;
			}
			nearest.remove();
		} finally {
			redirecting = nearest.redirecting = false;
		}
		if (!isRemoved()) {
			launchSound();
			com.projectsevenhavens.util.ChatUtil.castStarted(this);
			bPlayer.addCooldown(this);
		}
		return true;
	}

	private void focusBlock() {
		if (DensityShift.isPassiveSand(this.sourceBlock)) {
			DensityShift.revertSand(this.sourceBlock);
		}
		if (this.sourceBlock.getType() == Material.SAND) {
			this.sourceType = Material.SAND;
			this.sourceBlock.setType(Material.SANDSTONE);
		} else if (this.sourceBlock.getType() == Material.RED_SAND) {
			this.sourceType = Material.RED_SAND;
			this.sourceBlock.setType(Material.RED_SANDSTONE);
		} else if (this.sourceBlock.getType() == Material.STONE) {
			this.sourceBlock.setType(Material.COBBLESTONE);
			this.sourceType = Material.STONE;
		} else {
			this.sourceType = this.sourceBlock.getType();
			this.sourceBlock.setType(Material.STONE);
		}

		this.damage = applyMetalPowerFactor(this.damage, this.sourceBlock);

		this.location = this.sourceBlock.getLocation();
	}

	private Location getTargetLocation() {
		if (direct) return directTarget(null);
		if (managed) return location.clone().add(GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(range, .1, 128)));
		final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range, new ArrayList<Entity>());
		Location location;
		final Material[] trans = new Material[getTransparentMaterials().length + this.getEarthbendableBlocks().size()];
		int i = 0;
		for (int j = 0; j < getTransparentMaterials().length; j++) {
			trans[j] = getTransparentMaterials()[j];
			i++;
		}
		for (int j = 0; j < this.getEarthbendableBlocks().size(); j++) {
			try {
				trans[i] = Material.valueOf(this.getEarthbendableBlocks().get(j));
			} catch (final IllegalArgumentException e) {
				continue;
			}
			i++;
		}

		if (target == null) {
			location = GeneralMethods.getTargetedLocation(this.player, this.range, true, trans);
		} else {
			location = ((LivingEntity) target).getEyeLocation();
		}

		return location;
	}

	private boolean markSource() {
		if (direct && DynamicSources.armed(player, getName())) {
			Block hit = BlockSource.aimed(player, selectRange);
			// Looking along our own flight is still an open-air gesture.
			if (hit == null || ownHead(TempBlock.get(hit))) {
				automaticMark = new DynamicSources.FollowUp();
				return prepare(followUp());
			}
			DynamicSources.forget(player);
			return prepare(BlockSource.earthGround(player, hit, selectRange));
		}
		DynamicSources.forget(player);
		return prepare();
	}

	public boolean prepare() {
		// An explicit mark must come from this gesture, not a punch ray left by another move.
		return prepare(managed ? EarthAim.target(player, selectRange)
				: BlockSource.getEarthSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN));
	}

	private boolean prepare(Block block) {
		if (block == null || !this.isEarthbendable(block) || direct && isWater(block.getBlockData())
				|| block.isLiquid() && (!managed || !isLavabendable(block))) {
			return false;
		} else if (TempBlock.isTempBlock(block) && !DensityShift.isPassiveSand(block)
				&& !(managed ? EarthPatch.canSelect(player, getName(), block) : EarthAbility.isBendableEarthTempBlock(block))) {
			return false;
		}

		boolean selectedABlockInUse = false;
		for (final EarthBlast blast : getAbilities(this.player, EarthBlast.class)) {
			if (!blast.isProgressing) {
				blast.remove();
			} else if (blast.ownsSource(block)) {
				selectedABlockInUse = true;
			}
		}

		if (selectedABlockInUse) {
			return false;
		}

		// prevents duplication when using earthblast on blocks moved by other abilities (see bug #1376)
		if (getMovedEarth().containsKey(block) && (RaiseEarth.blockInAllAffectedBlocks(block) || Collapse.blockInAllAffectedBlocks(block))) {
			return false;
		}


		if (!managed && block.getLocation().distanceSquared(this.player.getLocation()) > this.selectRange * this.selectRange) {
			return false;
		}

		if (block.getState() instanceof org.bukkit.block.TileState || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
		selectedCover = EarthLayers.snowOver(this, block);
		if (selectedCover == null) return false;
		this.sourceBlock = block;
		appearance = block.getBlockData();
		if (managed) {
			selectedLayer = TempBlock.get(block);
			sourceType = block.getType();
			location = block.getLocation().add(.5, .5, .5);
			if (isMetalbendable(sourceType)) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.MetalDamageMultiplier", 1.25);
			else if (sourceType == Material.LAVA) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.LavaDamageMultiplier", 1);
		} else {
			if (TempBlock.isTempBlock(block)) return false;
			focusBlock();
			legacyCell = block.getBlockData();
		}
		return true;
	}

	private boolean markIntact() {
		return !isRemoved() && sourceBlock != null && loadedHoverCell(sourceBlock.getLocation())
				&& player.getWorld() == sourceBlock.getWorld() && castSlot == bPlayer.getCurrentSlot() + 1
				&& getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& location.distanceSquared(player.getEyeLocation()) <= selectRange * selectRange
				&& selectedLayer == TempBlock.get(sourceBlock) && appearance.equals(sourceBlock.getBlockData())
				&& selectedCover.matches(this) && isEarthbendable(sourceBlock)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()) && !isRemoved();
	}

	private Location lift(Block block, EarthLayers.SnowCover cover, Location aim) {
		Block snow = cover.before() == null ? null : cover.cell();
		Location exit = SourceExit.lift(this, block, snow, aim, BLOCK_RADIUS, BLOCK_RADIUS);
		if (exit == null) return null;
		// Check the actual cells before payment, including soft cover, claims and passable builds.
		Location center = block.getLocation().add(.5,.5,.5);
		Block first = center.add(exit.toVector().subtract(center.toVector()).normalize()).getBlock();
		if (!first.equals(snow) && !canOccupy(first)) return null;
		Block last = exit.getBlock();
		if (!first.equals(last) && !canOccupy(last)) return null;
		return last.getLocation().add(.5,.5,.5);
	}

	private Block followUp() {
		Location aim = getTargetLocation();
		return DynamicSources.next(this, selectRange, block -> {
			if (!EarthPatch.canSelect(player, getName(), block)) return false;
			var cover = EarthLayers.snowOver(this, block);
			return cover != null && lift(block, cover, aim) != null;
		});
	}

	private void fireMark() {
		if (isProgressing || redirecting || !isStarted()) return;
		if (automaticMark != null) {
			if (!automaticMark.valid(this)) { remove(); return; }
			if (!automaticMark.press(this)) return;
		} else if (bPlayer.isOnCooldown(this)) return;
		redirecting = true;
		try {
			if (!markIntact() || !bPlayer.canBend(this) || !Double.isFinite(range) || range <= 0) { remove(); return; }
			destination = getTargetLocation();
			firstDestination = lift(sourceBlock, selectedCover, destination);
			if (firstDestination == null || !markIntact() || destination.distanceSquared(firstDestination) < .001
					|| !DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), sourceBlock, selectRange)) {
				remove();
				return;
			}
			extractSource();
			if (isRemoved() || borrowed == null || !borrowed.isExposed() || !coverHeld()) { remove(); return; }
			isProgressing = true;
			isSettingUp = true;
			DynamicSources.remember(this, sourceBlock, sourceType);
			launchSound();
		} finally {
			redirecting = false;
		}
	}

	private void extractSource() {
		if (sourceBlock.getWorld() != player.getWorld() || !loadedHoverCell(sourceBlock.getLocation())
				|| !sourceBlock.getBlockData().equals(appearance) || !isEarthbendable(sourceBlock)
				|| castSlot != bPlayer.getCurrentSlot() + 1 || !bPlayer.canBend(this)
				|| GeneralMethods.isRegionProtectedFromBuild(this, location)
				|| TempBlock.get(sourceBlock) != selectedLayer || isRemoved()) { remove(); return; }
		if (DensityShift.isPassiveSand(sourceBlock)) {
			var underSand = selectedLayer.getState().getBlockData();
			DensityShift.revertSand(sourceBlock);
			selectedLayer = null;
			if (isRemoved() || !loadedHoverCell(sourceBlock.getLocation()) || !isEarthbendable(sourceBlock)
					|| !sourceBlock.getBlockData().equals(underSand) || sourceBlock.isLiquid()
					|| sourceBlock.getState() instanceof org.bukkit.block.TileState) { remove(); return; }
			sourceType = sourceBlock.getType();
			appearance = sourceBlock.getBlockData();
			if (isMetalbendable(sourceType)) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.MetalDamageMultiplier", 1.25);
		}
		if (TempBlock.get(sourceBlock) != selectedLayer || selectedLayer != null && !EarthPatch.canSelect(player, getName(), sourceBlock)
				|| !selectedCover.matches(this) || !appearance.equals(sourceBlock.getBlockData()) || isRemoved()
				|| !selectedCover.borrow(this, snowLayers)
				|| !loadedHoverCell(sourceBlock.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation())
				|| TempBlock.get(sourceBlock) != selectedLayer || !appearance.equals(sourceBlock.getBlockData()) || isRemoved()) {
			EarthLayers.rollback(snowLayers);
			if (!isRemoved()) remove();
			return;
		}
		selectedLayer = null;
		borrowed = new TempBlock(sourceBlock, Material.AIR.createBlockData(), this);
		if (isRemoved() || !borrowed.isExposed()) {
			EarthLayers.retire(borrowed);
			if (!isRemoved()) remove();
			return;
		}
		if (!bPlayer.canBend(this) || !borrowed.isExposed() || !coverHeld() || isRemoved()
				|| !Stamina.spend(this, false) || isRemoved()) { remove(); return; }
		if (direct) {
			stone = stoneData();
		} else if (getConfig().getBoolean("Abilities.Earth.EarthBlast.BlockDisplays", true)) {
			display = DisplaySpawn.pending(location.clone().subtract(DISPLAY_RADIUS, DISPLAY_RADIUS, DISPLAY_RADIUS));
			if (isRemoved() || !display.isValid()) { display.remove(); remove(); return; }
			display.setPersistent(false);
			display.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
			display.setTeleportDuration(DisplayMotion.TICKS);
			display.setBlock(sourceType == Material.LAVA ? Material.MAGMA_BLOCK.createBlockData() : appearance);
			var transform = display.getTransformation();
			transform.getScale().set((float) (2 * DISPLAY_RADIUS));
			display.setTransformation(transform);
		}
		if (direct) SourceFocus.release(player, sourceBlock);
		else SourceFocus.earth(player, sourceBlock, appearance);
		com.projectsevenhavens.util.ChatUtil.castStarted(this);
		bPlayer.addCooldown(this);
	}

	private void launchSound() {
		var sound = isMetal(sourceType) ? org.bukkit.Sound.BLOCK_ANVIL_HIT
				: isLava(sourceType) ? org.bukkit.Sound.ITEM_BUCKET_EMPTY_LAVA : org.bukkit.Sound.BLOCK_STONE_BREAK;
		location.getWorld().playSound(location, sound, .55F, 1F);
	}

	/** The moving cell is distinct from the hole kept at the original source. */
	private TempBlock head() {
		return flight.isEmpty() ? null : flight.getLast();
	}

	private boolean holdsHead() {
		TempBlock cell = head();
		return cell != null && cell.getAbility().orElse(null) == this && cell.isExposed()
				&& cell.getBlock().equals(location.getBlock());
	}

	private boolean ownHead(TempBlock layer) {
		return layer != null && layer.getAbility().orElse(null) instanceof EarthBlast shot
				&& shot.player == player && !shot.isRemoved() && shot.head() == layer;
	}

	private Location directTarget(TempBlock intercepted) {
		return BlockSource.projectileAim(player, Math.clamp(range, .1, 128), .65,
				target -> target != player && mayHit(target), layer -> layer == intercepted || ownHead(layer));
	}

	// A full cube in flight, even when the selected block was a slab or stair.
	// Keep the true source data for restoration and the original element for impacts.
	private org.bukkit.block.data.BlockData stoneData() {
		if (sourceType == Material.LAVA) return Material.MAGMA_BLOCK.createBlockData();
		if (appearance instanceof org.bukkit.block.data.type.Slab original) {
			var full = (org.bukkit.block.data.type.Slab) original.clone();
			full.setWaterlogged(false);
			full.setType(org.bukkit.block.data.type.Slab.Type.DOUBLE);
			return full;
		}
		if (sourceType.isOccluding()) return appearance;
		if (isMetal(sourceType)) return Material.IRON_BLOCK.createBlockData();
		if (isSand(sourceType)) return Material.SANDSTONE.createBlockData();
		return Material.STONE.createBlockData();
	}

	private boolean canOccupy(Block cell) {
		if (!EarthColumnGuard.canReadDryCell(this, cell)) return false;
		TempBlock prior = TempBlock.get(cell);
		if (prior != null) {
			return (prior == borrowed || snowLayers.contains(prior)) && prior.isExposed() && cell.getType().isAir();
		}
		return EarthColumnGuard.unclaimed(cell) && (cell.getType().isAir()
				|| BlockSource.groundCover(cell.getType()) && cell.isPassable());
	}

	private boolean advanceStone(Block next) {
		if (head() != null) {
			if (!holdsHead()) return false;
			if (head().getBlock().equals(next)) return true;
			EarthLayers.rollback(flight);
		}
		if (!canOccupy(next) || !EarthLayers.place(this, next, stone, flight)) return false;
		head().setBendableSource(false).setCanSuffocate(false).surface(elementAt(next.getLocation()), null);
		return true;
	}

	private boolean hitManaged(Location end, Vector direction) {
		var contacts = direct ? ProjectileContact.inBlock(this, end.getBlock(), collisionRadius)
				: ProjectileContact.between(this, location, end, ProjectileContact.radius(collisionRadius, DISPLAY_RADIUS));
		for (Entity entity : contacts) {
			if (isRemoved()) return true;
			if (!(entity instanceof LivingEntity victim) || !mayHit(victim) || isRemoved()) continue;
			final Player attacker = player;
			final Location struckAt = victim.getLocation();
			double before = victim.getHealth() + victim.getAbsorptionAmount();
			final boolean confirmed = DamageHandler.damageEntityConfirmed(victim, damage, this);
			if (victim.getHealth() + victim.getAbsorptionAmount() < before) {
				if (confirmed) applyHitImpulse(attacker, victim, struckAt, direction);
				if (confirmed && sourceType == Material.LAVA && !isRemoved() && mayHit(victim) && !isRemoved())
					victim.setFireTicks(Math.max(victim.getFireTicks(), Math.clamp(getConfig().getInt("Abilities.Earth.EarthBlast.LavaBurnTicks", 40), 0, 200)));
			}
			end.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, direct ? end.getBlock().getLocation().add(.5, .5, .5) : end, 12, .25,.25,.25, 0, appearance);
			remove();
			return true;
		}
		return isRemoved();
	}

	private void managedProgress() {
		if (location == null || !player.getWorld().equals(location.getWorld())
				|| !loadedHoverCell(location) || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !isProgressing && (castSlot != bPlayer.getCurrentSlot() + 1
				|| !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()))) { remove(); return; }
		if (direct && !isProgressing) {
			if (!markIntact() || automaticMark != null && !automaticMark.valid(this)) { remove(); return; }
			if (automaticMark != null && automaticMark.due(this)) { fireMark(); return; }
			if (getRunningTicks() % 5 == 0) SourceFocus.earth(player, sourceBlock, appearance);
			return;
		}
		if (direct) {
			// Lift on the first update after payment. Only an existing head waits for its next step.
			if (head() != null) {
				if (!holdsHead() || GeneralMethods.isRegionProtectedFromBuild(this, location)
						|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, location) || isRemoved()) { remove(); return; }
				// A body can enter the displayed cell between movement frames.
				Location aim = isSettingUp && firstDestination != null && location.distanceSquared(firstDestination) >= .0001
						? firstDestination : destination;
				if (aim == null || aim.getWorld() != location.getWorld()) { remove(); return; }
				Vector heading = aim.toVector().subtract(location.toVector());
				if (heading.lengthSquared() > 0) heading.normalize();
				if (hitManaged(location, heading)) return;
				if (waterCadence == null ? !BlockSource.projectileFrame(getCurrentTick(), lastFrame, interval)
						: !waterCadence.due(getCurrentTick(), interval, WaterPace.ATTACK)) return;
			} else if (waterCadence != null) {
				// The immediate lift counts as the first movement of a matched cast.
				waterCadence.due(getCurrentTick(), 50, WaterPace.ATTACK);
			}
			lastFrame = getCurrentTick();
			// WaterManipulation holds its top cell for one frame before travelling outward.
			if (isSettingUp && location.distanceSquared(firstDestination) < .0001) {
				isSettingUp = false;
				return;
			}
		}
		boolean lifting = direct && isSettingUp;
		Location hand = isProgressing ? null : GeneralMethods.pointAhead(player, 1);
		Location goal = lifting ? firstDestination : isProgressing ? destination : hand;
		if (goal == null || goal.getWorld() != location.getWorld()) { remove(); return; }
		Vector delta = goal.toVector().subtract(location.toVector());
		if (!isProgressing && (borrowed == null || !borrowed.isExposed() || !coverHeld() || !loadedHoverCell(sourceBlock.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()) || isRemoved())) {
			remove();
			return;
		}
		if (!isProgressing && delta.length() <= .3) {
			ready = true;
			if (display == null && getRunningTicks() % 4 == 0)
				location.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, location, 5,.15,.15,.15,0,appearance);
			if (queued) throwEarth();
			return;
		}
		ready = false;
		if (delta.lengthSquared() < .0001 || isProgressing && travelled >= range || !isProgressing && hand.distance(location) > selectRange + 2) { remove(); return; }
		double stride = direct ? 1 : Math.clamp(speed / 20, .05, 8);
		double step = Math.min(delta.length(), isProgressing ? Math.min(range - travelled, stride) : .55);
		if (!Double.isFinite(step) || step <= 0) { remove(); return; }
		// Clear the lip of a recessed floor source before moving diagonally toward the hand.
		// Use the same swept collision and protection checks for this first vertical step.
		if (!isProgressing && location.getBlock().equals(sourceBlock) && hand.getY() > sourceBlock.getY() + 1) {
			Location above = location.clone().add(0, 1, 0);
			if (loadedHoverCell(above) && above.getBlock().isPassable() && !above.getBlock().isLiquid())
				delta.setX(0).setZ(0);
		}
		Vector direction = delta.normalize();
		Location next = location.clone().add(direction.clone().multiply(step));
		final int samples = Math.max(1, (int) Math.ceil(step / .2));
		Location previous = location;
		double clearance = step;
		// Preserve the configured terrain clearance of the optional hovering style.
		double width = direct ? BLOCK_RADIUS : Double.isFinite(collisionRadius) ? Math.clamp(collisionRadius, 0, 8) : 1;
		TempBlock moving = head();
		// Record only a real obstruction in the existing sweep. Unloaded space also fails projectileClear.
		var ignoreHead = new java.util.function.Predicate<Block>() {
			private Block obstacle;

			@Override public boolean test(Block block) {
				if (moving != null && moving.getBlock().equals(block)) return true;
				obstacle = block;
				return false;
			}
		};
		for (int i = 1; i <= samples; i++) {
			Location sample = location.clone().add(direction.clone().multiply(step * i / samples));
			if (!loadedHoverCell(sample) || GeneralMethods.isRegionProtectedFromBuild(this, sample)
					|| isProgressing && com.projectsevenhavens.airbending.AirShield.blocksAttack(this, previous, sample)) { remove(); return; }
			if (isProgressing && !lifting && TeamContact.hitSurge(this, sample)) { remove(); return; }
			if (isProgressing && width > 0 && !GeneralMethods.projectileClear(location.getWorld(), sample.toVector(), width, ignoreHead)) {
				clearance = step * (i - 1) / samples;
				break;
			}
			if (isProgressing && reactAt(sample, elementAt(sample), direction)) { remove(); return; }
			previous = sample;
		}
		var world = location.getWorld();
		if (clearance <= 0) { stopAtWall(ignoreHead.obstacle, previous); return; }
		if (moving != null && !BlockSource.clearAim(location, direction, clearance, layer -> layer == moving)) {
			remove();
			return;
		}
		var collision = moving != null ? null : world.rayTraceBlocks(location, direction, clearance, org.bukkit.FluidCollisionMode.NEVER, true);
		double reach = collision == null ? clearance : Math.min(clearance, collision.getHitPosition().distance(location.toVector()));
		if (!direct && isProgressing && reach > 0) {
			Location end = reach == step ? next : location.clone().add(direction.clone().multiply(reach));
			if (hitManaged(end, direction)) return;
		}
		if (collision != null || clearance < step) {
			if (collision != null) stopAtWall(collision.getHitBlock(), collision.getHitPosition().toLocation(world));
			else stopAtWall(ignoreHead.obstacle, previous);
			return;
		}
		if (direct) {
			Block cell = next.getBlock();
			if (moving == null || !moving.getBlock().equals(cell)) {
				// A passable crop, liquid or foreign layer can still deny a real stone.
				if (!canOccupy(cell) || moving != null && !holdsHead()) { remove(); return; }
				if (hitManaged(next, direction)) return;
			}
			if (!advanceStone(cell)) { remove(); return; }
		}
		location = next;
		if (isProgressing && !lifting) travelled += step;
		if (display != null) {
			if (!display.isValid() || displayMotion.due() && displayMotion.position(0, display, location)
					&& !display.teleport(location.clone().subtract(DISPLAY_RADIUS, DISPLAY_RADIUS, DISPLAY_RADIUS)) || isRemoved()) { remove(); return; }
		}
		else if (!direct) world.spawnParticle(org.bukkit.Particle.BLOCK, location, 5,.15,.15,.15,0,appearance);
		// Record only a committed flight step, never a marked source, lift or failed placement.
		if (isProgressing && !lifting && TeamContact.sample(this, location)) { remove(); return; }
		if (isProgressing && sourceType == Material.LAVA) world.spawnParticle(org.bukkit.Particle.FLAME, location, 3,.07,.07,.07,0);
		if (isProgressing && travelled >= range) remove();
	}

	Material debrisMaterial() {
		if (stone != null) return stone.getMaterial();
		if (sourceType == Material.LAVA) return Material.MAGMA_BLOCK;
		return sourceType != null && sourceType.isBlock() && !sourceType.isAir() ? sourceType : Material.STONE;
	}

	private void stopAtWall(Block obstacle, Location at) {
		boolean burst = isProgressing && !isSettingUp && obstacle != null && EarthColumnGuard.canReadDryCell(this, obstacle)
				&& obstacle.getType().isSolid() && !obstacle.isPassable() && solidImpact(obstacle)
				&& !AirShield.blocksAttack(this, location, obstacle.getLocation().add(.5, .5, .5)) && !isRemoved();
		Material material = debrisMaterial();
		remove();
		if (burst) ExplosionDebris.burst(this, at, material);
	}

	private boolean solidImpact(Block obstacle) {
		TempBlock layer = TempBlock.get(obstacle);
		if (layer == null) return EarthColumnGuard.unclaimed(obstacle);
		return EarthLayers.settledSource(obstacle) || layer.getAbility().orElse(null) instanceof EarthBlast other
				&& other.player != player && other.isProgressing && !other.isSettingUp && !other.isRemoved()
				&& other.head() == layer && other.holdsHead();
	}

	private void applyHitImpulse(final Player attacker, final LivingEntity victim, final Location struckAt, final Vector direction) {
		final Vector push = direction.clone().multiply(pushFactor);
		if (!permitsHitImpulse(attacker, victim, struckAt, push)) return;
		GeneralMethods.trySetVelocity(this, victim, push, (affected, actual) ->
				affected == victim && permitsHitImpulse(attacker, victim, struckAt, actual));
	}

	private boolean permitsHitImpulse(final Player attacker, final LivingEntity victim, final Location struckAt, final Vector velocity) {
		final var world = struckAt.getWorld();
		if (isRemoved() || location == null || attacker != player || !attacker.isOnline() || attacker.isDead() || !mayHit(victim)
				|| attacker.getWorld() != world || location.getWorld() != world || !victim.isValid()
				|| victim.isDead() || victim.getWorld() != world || victim.getLocation().distanceSquared(struckAt) > .000001
				|| !Double.isFinite(velocity.lengthSquared())) return false;
		// Check the projected movement after the same packet cap the velocity hook applies.
		final Vector applied = new Vector(Math.clamp(velocity.getX(), -4, 4), Math.clamp(velocity.getY(), -4, 4),
				Math.clamp(velocity.getZ(), -4, 4));
		final double length = applied.length();
		if (length < .00001) return false;
		final int samples = Math.max(1, (int) Math.ceil(length / .2));
		for (int i = 0; i <= samples; ++i) {
			final Location sample = struckAt.clone().add(applied.clone().multiply(i / (double) samples));
			if (!loadedHoverCell(sample) || !world.getWorldBorder().isInside(sample)
					|| GeneralMethods.isRegionProtectedFromBuild(this, sample)) return false;
		}
		return true;
	}

	private static boolean loadedHoverCell(final Location at) {
		final var world = at.getWorld();
		return Double.isFinite(at.getX()) && Double.isFinite(at.getY()) && Double.isFinite(at.getZ())
				&& at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	@Override
	public void progress() {
		if (managed) { managedProgress(); return; }
		if (!ownsLegacyCell() || sourceBlock.getWorld() != player.getWorld()
				|| !bPlayer.canBendIgnoreBindsCooldowns(this) || GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation())) {
			this.remove();
			return;
		}

		if (System.currentTimeMillis() - this.time >= this.interval) {
			this.time = System.currentTimeMillis();

			if (this.isAtDestination) {
				this.remove();
				return;
			} else if (!this.isEarthbendable(this.sourceBlock) && this.sourceBlock.getType() != Material.COBBLESTONE) {
				this.remove();
				return;
			}

			if (!this.isProgressing && !this.isAtDestination) {
				if (this.sourceBlock == null || !this.bPlayer.getBoundAbilityName().equals(this.getName())) {
					this.remove();
					return;
				} else if (!this.player.getWorld().equals(this.sourceBlock.getWorld())) {
					this.remove();
					return;
				} else if (this.sourceBlock.getLocation().distanceSquared(this.player.getLocation()) > this.selectRange * this.selectRange) {
					this.remove();
					return;
				}
			}

			if (this.isAtDestination) {
				this.remove();
				return;
			} else {
				if (!this.isProgressing) {
					SourceFocus.earth(player, sourceBlock, appearance);
					return;
				}

				if (this.sourceBlock.getY() == this.firstDestination.getBlockY()) {
					this.isSettingUp = false;
				}

				boolean lifting = isSettingUp;
				Location next = legacyStep(lifting ? firstDestination : destination);
				if (!loadedHoverCell(next)) { remove(); return; }
				Block block = next.getBlock();
				// A paid Surge is a liquid obstacle. Offer the contact before rejecting the cell.
				if (!lifting && block.getType() == Material.WATER && !GeneralMethods.crossesClosedCorner(location, next)
						&& AirMovementRoute.clearFromSource(this, player, location, next.toVector().subtract(location.toVector()), .015)
						&& !AirShield.blocksAttack(this, location, next) && !isRemoved() && ownsLegacyCell()
						&& TeamContact.hitSurge(this, next)) { remove(); return; }
				if (isRemoved()) return;
				if (!block.equals(sourceBlock) && !canEnterLegacyCell(block)) {
					if (!isSettingUp || isRemoved()) { stopAtWall(block, location); return; }
					// A blocked lift can try the direct route from the same starting point.
					lifting = false;
					next = legacyStep(destination);
					if (!loadedHoverCell(next)) { remove(); return; }
					block = next.getBlock();
					if (!block.equals(sourceBlock) && !canEnterLegacyCell(block)) { remove(); return; }
				}
				if (reactAt(next, elementAt(next), next.toVector().subtract(location.toVector()))) { remove(); return; }
				location = next;
				// A diagonal step can stay in the current voxel. Keep the fractional
				// movement without taking a second step or editing our own stone.
				if (block.equals(sourceBlock)) {
					if (location.distanceSquared(destination) < 1) {
						isAtDestination = true;
						isProgressing = false;
					}
					return;
				}
				GeneralMethods.breakBlock(block);

				for (final Entity entity : ProjectileContact.inBlock(this, block, this.collisionRadius)) {
					if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) {
						continue;
					}

					if (entity instanceof LivingEntity victim && mayHit(victim) && !isRemoved()) {
						AirAbility.breakBreathbendingHold(entity);

						final Player attacker = this.player;
						final Location struckAt = victim.getLocation();
						final Vector vector = GeneralMethods.getBendingEye(attacker).getDirection().normalize();
						double damage = this.damage;

						if (isMetal(this.sourceBlock) && this.bPlayer.canMetalbend()) {
							damage = getMetalAugment(damage);
						}

						if (DamageHandler.damageEntityConfirmed(victim, damage, this)) {
							applyHitImpulse(attacker, victim, struckAt, vector);
						}
						this.isProgressing = false;
					}
				}

				if (!this.isProgressing) {
					this.remove();
					return;
				}

				if (isRemoved() || !ownsLegacyCell() || !canEnterLegacyCell(block)) { remove(); return; }
				if (isEarthRevertOn()) {
					this.sourceBlock.setType(this.sourceType);

					moveEarthBlock(this.sourceBlock, block);
					getMovedEarth().remove(this.sourceBlock);
					getMovedEarth().remove(block);

					if (block.getType() == Material.SAND) {
						block.setType(Material.SANDSTONE);
					}

					if (block.getType() == Material.GRAVEL) {
						block.setType(Material.STONE);
					}
				} else {
					block.setType(this.sourceType);
					this.sourceBlock.setType(Material.AIR);
				}

				this.sourceBlock = block;

				if (this.location.distanceSquared(this.destination) < 1) {
					if (this.sourceType == Material.SAND || this.sourceType == Material.GRAVEL) {
						this.isProgressing = false;
						if (this.sourceBlock.getType() == Material.RED_SANDSTONE) {
							this.sourceType = Material.SAND;
							this.sourceBlock.setType(this.sourceType);
						} else {
							this.sourceBlock.setType(this.sourceType);
						}
					}

					this.isAtDestination = true;
					this.isProgressing = false;
				}
				legacyCell = sourceBlock.getBlockData();
				if (!lifting && TeamContact.sample(this, sourceBlock.getLocation().add(.5, .5, .5))) remove();

				return;
			}
		}
	}

	private boolean coverHeld() {
		if (snowLayers.isEmpty()) return true;
		TempBlock cover = snowLayers.getFirst();
		return cover.isExposed() && !GeneralMethods.isRegionProtectedFromBuild(this, cover.getBlock().getLocation())
				&& cover.isExposed();
	}

	private boolean ownsLegacyCell() {
		return legacyCell != null && sourceBlock != null && loadedHoverCell(sourceBlock.getLocation())
				&& !TempBlock.isTempBlock(sourceBlock) && sourceBlock.getBlockData().equals(legacyCell);
	}

	/** Only a launched legacy head that remove() will actually clear can be handed off. */
	public boolean liveLegacyStone(Block cell) {
		return !managed && isStarted() && !isRemoved() && isProgressing && !isSettingUp && !isAtDestination
				&& destination != null && cell != null && cell.equals(sourceBlock) && ownsLegacyCell()
				&& location != null && location.getBlock().equals(cell);
	}

	private Location legacyStep(Location target) {
		Vector step = GeneralMethods.getDirection(location, target);
		if (step.lengthSquared() > 1) step.normalize();
		return location.clone().add(step);
	}

	private boolean canEnterLegacyCell(Block block) {
		return !block.equals(sourceBlock) && !block.isLiquid() && !TempBlock.isTempBlock(block)
				&& !(block.getState() instanceof org.bukkit.block.TileState) && isTransparent(block)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()) && !isRemoved();
	}

	private void redirect(final Player player, final Location targetlocation) {
		if (this.isProgressing && targetlocation != null && targetlocation.getWorld() == this.location.getWorld()) {
			if (this.location.distanceSquared(player.getLocation()) <= this.range * this.range) {
				if (!direct) this.isSettingUp = false;
				this.destination = targetlocation;
			}
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		if (managed) {
			if (display != null) display.remove();
			EarthLayers.rollback(flight);
			if (borrowed != null) {
				snowLayers.add(borrowed);
				borrowed = null;
			}
			if (isProgressing) EarthLayers.recoverSources(snowLayers);
			else EarthLayers.rollback(snowLayers);
			return;
		}
		if (!ownsLegacyCell()) return;
		if (this.destination != null) sourceBlock.setType(Material.AIR);
		else if (appearance != null) sourceBlock.setBlockData(appearance, false);
	}

	public void throwEarth() {
		if (direct) { fireMark(); return; }
		if (managed) {
			if (!ready) { queued = true; return; }
			if (!bPlayer.canBendIgnoreCooldowns(this) || castSlot != bPlayer.getCurrentSlot() + 1
					|| isRemoved() || isProgressing || borrowed == null || !borrowed.isExposed() || !coverHeld()
					|| !loadedHoverCell(location) || GeneralMethods.isRegionProtectedFromBuild(this, location)
					|| GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()) || isRemoved()) { remove(); return; }
			destination = getTargetLocation();
			isProgressing = true;
			isSettingUp = false;
			launchSound();
			return;
		}
		if (!ownsLegacyCell() || !sourceBlock.getWorld().equals(player.getWorld())
				|| GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()) || isRemoved()) {
			return;
		}

		// prevents duplication
		if (getMovedEarth().containsKey(this.sourceBlock)) {
			if (RaiseEarth.blockInAllAffectedBlocks(this.sourceBlock) || Collapse.blockInAllAffectedBlocks(this.sourceBlock)) {
				return;
			}

			if (!isEarthRevertOn()) {
				removeRevertIndex(this.sourceBlock);
			}
		}

		final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range, new ArrayList<Entity>());
		if (target != null) {
			this.destination = target.getLocation();
		} else {
			this.destination = this.getTargetLocation();
		}

		if (this.sourceBlock == null) {
			return;
		}
		this.location = this.sourceBlock.getLocation();
		if (this.destination.distanceSquared(this.location) < 1) {
			return;
		}

		if (selectedCover == null || !selectedCover.matches(this) || !ownsLegacyCell() || isRemoved()) {
			this.destination = null;
			remove();
			return;
		}
		if (selectedCover.before() != null) {
			if (isEarthRevertOn()) addTempAirBlock(selectedCover.cell());
			else selectedCover.clearPermanently(this);
			if (!selectedCover.cell().getType().isAir()) {
				this.destination = null;
				remove();
				return;
			}
		}
		this.firstDestination = this.location.clone();
		if (this.destination.getY() - this.location.getY() > 2) {
			this.firstDestination.setY(this.destination.getY() - 1);
		} else if (this.location.getY() > player.getEyeLocation().getY() && this.location.getBlock().getRelative(BlockFace.UP).isPassable()) {
			this.firstDestination.subtract(0, 2, 0);
		} else if (this.location.getBlock().getRelative(BlockFace.UP).isPassable() && this.location.getBlock().getRelative(BlockFace.UP, 2).isPassable()) {
			this.firstDestination.add(0, 2, 0);
		} else {
			this.firstDestination.add(GeneralMethods.getDirection(this.location, this.destination).normalize().setY(0));
		}

		if (this.destination.distanceSquared(this.location) <= 1) {
			this.isProgressing = false;
			this.destination = null;
		} else {
			this.isProgressing = true;
			playEarthbendingSound(this.sourceBlock.getLocation());

			final Material currentType = this.sourceBlock.getType();
			if (appearance != null && appearance.getMaterial() == sourceType) this.sourceBlock.setBlockData(appearance, false);
			else this.sourceBlock.setType(this.sourceType);
			if (isEarthRevertOn()) {
				addTempAirBlock(this.sourceBlock);
			} else {
				this.sourceBlock.breakNaturally();
			}

			this.sourceBlock.setType(currentType);
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		boolean broke = false;
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.location.getWorld().equals(location.getWorld()) && !source.equals(blast.player)) {
				if (blast.location.distanceSquared(location) <= radius * radius) {
					blast.remove();
					broke = true;
				}
			}
		}

		return broke;
	}

	public static ArrayList<EarthBlast> getAroundPoint(final Location location, final double radius) {
		final ArrayList<EarthBlast> list = new ArrayList<EarthBlast>();
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.location.getWorld().equals(location.getWorld())) {
				if (blast.location.distanceSquared(location) <= radius * radius) {
					list.add(blast);
				}
			}
		}

		return list;
	}

	/** Deflection keeps the material but leaves the original terrain with the sender. */
	private boolean ownsSource(Block block) {
		return !isRemoved() && block != null && block.equals(sourceBlock)
				&& (managed ? borrowed != null && borrowed.isExposed() : ownsLegacyCell());
	}

	@Override public ElementalPart elementAt(Location point) {
		return ElementalPart.earth(sourceType == null ? Material.STONE : sourceType,
				isProgressing ? ElementalPart.State.LAUNCHED
						: ElementalPart.State.HELD);
	}

	public static EarthBlast getBlastFromSource(final Block block) {
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.ownsSource(block)) {
				return blast;
			}
		}

		return null;
	}

	private static void redirectOwnedBlasts(final Player player, final ArrayList<EarthBlast> launched) {
		for (final EarthBlast blast : getAbilities(player, EarthBlast.class)) {
			if (!blast.isProgressing || blast.isRemoved() || launched.contains(blast) || blast.location == null
					|| blast.location.getWorld() != player.getWorld() || GeneralMethods.isRegionProtectedFromBuild(blast, blast.location)
					|| blast.player != player || blast.isRemoved()) continue;
			blast.redirect(player, blast.getTargetLocation());
		}
	}

	public static void removeAroundPoint(final Location location, final double radius) {
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.location.getWorld().equals(location.getWorld())) {
				if (blast.location.distanceSquared(location) <= radius * radius) {
					blast.remove();
				}
			}
		}
	}

	public static void throwEarth(final Player player) {
		final ArrayList<EarthBlast> ignore = new ArrayList<EarthBlast>();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		EarthBlast earthBlast = null;

		if (bPlayer == null) {
			return;
		}

		for (final EarthBlast blast : getAbilities(player, EarthBlast.class)) {
			if (!blast.isProgressing && (blast.managed ? bPlayer.canBendIgnoreCooldowns(blast) : bPlayer.canBend(blast))) {
				blast.throwEarth();
				ignore.add(blast);
				earthBlast = blast;
			}
		}

		if (earthBlast == null && !bPlayer.isOnCooldown("EarthBlast") && DynamicSources.armed(player, "EarthBlast")) {
			EarthBlast next = new EarthBlast(player, true);
			if (next.isProgressing && !next.isRemoved()) ignore.add(next);
		}
		if (earthBlast != null && !earthBlast.managed) {
			bPlayer.addCooldown(earthBlast);
		}

		redirectOwnedBlasts(player, ignore);
	}

	@Override
	public String getName() {
		return "EarthBlast";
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

	@Override public boolean consumesSustainedStamina() { return !direct || isProgressing; }

	@Override
	public boolean isCollidable() {
		return this.isProgressing;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isProgressing() {
		return this.isProgressing;
	}

	public void setProgressing(final boolean isProgressing) {
		this.isProgressing = isProgressing;
	}

	public boolean isAtDestination() {
		return this.isAtDestination;
	}

	public void setAtDestination(final boolean isAtDestination) {
		this.isAtDestination = isAtDestination;
	}

	public boolean isSettingUp() {
		return this.isSettingUp;
	}

	public void setSettingUp(final boolean isSettingUp) {
		this.isSettingUp = isSettingUp;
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

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public Material getSourcetype() {
		return this.sourceType;
	}

	public void setSourcetype(final Material sourcetype) {
		this.sourceType = sourcetype;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}
}
