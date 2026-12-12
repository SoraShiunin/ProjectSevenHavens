package com.projectsevenhavens.earthbending;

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
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class EarthBlast extends EarthAbility {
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
	private boolean hovering, ready, queued;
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
		this.speed = getConfig().getDouble("Abilities.Earth.EarthBlast.Speed");
		this.pushFactor = getConfig().getDouble("Abilities.Earth.EarthBlast.Push");
		this.selectRange = getConfig().getDouble("Abilities.Earth.EarthBlast.SelectRange");
		this.time = System.currentTimeMillis();
		this.interval = (long) (1000.0 / this.speed);

		hovering = getConfig().getBoolean("Abilities.Earth.EarthBlast.HoveringSource", true);
		if (this.bPlayer == null || getAbilities(EarthBlast.class).size() + SELECTING.size() >= 256
				|| !SELECTING.add(player.getUniqueId())) return;
		try {
			if (!(hovering ? bPlayer.canBend(this) : bPlayer.canBendIgnoreCooldowns(this))
					|| getAbilities(player, EarthBlast.class).stream().anyMatch(shot -> !shot.isRemoved() && !shot.isProgressing)
					|| deflectIncoming()) return;
			if (prepare()) {
				start(!hovering);
				if (hovering && isStarted() && !isRemoved()) extractSource();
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
		if (!shot.isProgressing || shot.isRemoved() || shot.player.equals(player)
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
		return !shot.isRemoved() && (obstruction == null || !shot.hovering && shot.ownsLegacyCell()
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
		if (!nearest.hovering) {
			if (Stamina.spend(this, false)) {
				nearest.setPlayer(player);
				nearest.redirect(player, nearest.getTargetLocation());
				bPlayer.addCooldown(this);
			}
			return true;
		}
		// A redirected shot has the recipient's own cast and range. The original owner
		// retires the borrowed source. Only the visual follows the new projectile.
		final Player sender = nearest.player;
		hovering = true;
		sourceType = nearest.sourceType;
		sourceBlock = nearest.sourceBlock;
		appearance = nearest.appearance;
		location = nearest.location.clone();
		if (isMetal(sourceType)) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.MetalDamageMultiplier", 1.25);
		isProgressing = true;
		isSettingUp = false;
		destination = getTargetLocation();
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
			display = nearest.display;
			nearest.display = null;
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
		if (hovering) return location.clone().add(GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(range, .1, 128)));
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

	public boolean prepare() {
		// A paid hover must come from this gesture, never a previously cached block behind an obstruction.
		final Block block = hovering ? EarthAim.target(player, selectRange)
				: BlockSource.getEarthSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN);
		if (block == null || !this.isEarthbendable(block) || block.isLiquid() && (!hovering || !isLavabendable(block))) {
			return false;
		} else if (TempBlock.isTempBlock(block) && !DensityShift.isPassiveSand(block)
				&& !EarthAbility.isBendableEarthTempBlock(block)) {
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


		if (!hovering && block.getLocation().distanceSquared(this.player.getLocation()) > this.selectRange * this.selectRange) {
			return false;
		}

		if (block.getState() instanceof org.bukkit.block.TileState || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
		selectedCover = EarthLayers.snowOver(this, block);
		if (selectedCover == null) return false;
		this.sourceBlock = block;
		appearance = block.getBlockData();
		if (hovering) {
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
		if (TempBlock.get(sourceBlock) != selectedLayer || selectedLayer != null && !isBendableEarthTempBlock(selectedLayer)
				|| !selectedCover.matches(this) || !appearance.equals(sourceBlock.getBlockData()) || isRemoved()
				|| !Stamina.spend(this, false) || isRemoved() || !selectedCover.borrow(this, snowLayers)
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
		if (getConfig().getBoolean("Abilities.Earth.EarthBlast.BlockDisplays", true)) {
			display = location.getWorld().spawn(location.clone().subtract(.275,.275,.275), org.bukkit.entity.BlockDisplay.class);
			if (isRemoved() || !display.isValid()) { display.remove(); remove(); return; }
			display.setPersistent(false);
			display.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
			display.setBlock(sourceType == Material.LAVA ? Material.MAGMA_BLOCK.createBlockData() : appearance);
			var transform = display.getTransformation();
			transform.getScale().set(.55f,.55f,.55f);
			display.setTransformation(transform);
		}
		com.projectsevenhavens.util.ChatUtil.castStarted(this);
		bPlayer.addCooldown(this);
	}

	private void launchSound() {
		var sound = isMetal(sourceType) ? org.bukkit.Sound.BLOCK_ANVIL_HIT
				: isLava(sourceType) ? org.bukkit.Sound.ITEM_BUCKET_EMPTY_LAVA : org.bukkit.Sound.BLOCK_STONE_BREAK;
		location.getWorld().playSound(location, sound, .55F, 1F);
	}

	private void hoverProgress() {
		if (location == null || !player.getWorld().equals(location.getWorld())
				|| !loadedHoverCell(location) || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !isProgressing && (castSlot != bPlayer.getCurrentSlot() + 1
				|| !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()))) { remove(); return; }
		Location hand = GeneralMethods.pointAhead(player, 1);
		Vector delta = (isProgressing ? destination : hand).toVector().subtract(location.toVector());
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
		double step = Math.min(delta.length(), isProgressing ? Math.min(range - travelled, Math.clamp(speed / 20, .05, 8)) : .55);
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
		double radius = Double.isFinite(collisionRadius) ? Math.clamp(collisionRadius, 0, 8) : 1;
		for (int i = 1; i <= samples; i++) {
			Location sample = location.clone().add(direction.clone().multiply(step * i / samples));
			if (!loadedHoverCell(sample) || GeneralMethods.isRegionProtectedFromBuild(this, sample)
					|| isProgressing && com.projectsevenhavens.airbending.AirShield.blocksAttack(this, previous, sample)) { remove(); return; }
			// A gathered stone still fits out of its source cell. A launched boulder
			// must clear the same volume against terrain as it uses to hit targets.
			if (isProgressing && radius > 0 && !GeneralMethods.projectileClear(location.getWorld(), sample.toVector(), radius)) {
				clearance = step * (i - 1) / samples;
				break;
			}
			previous = sample;
		}
		var world = location.getWorld();
		if (clearance <= 0) { remove(); return; }
		var collision = world.rayTraceBlocks(location, direction, clearance, org.bukkit.FluidCollisionMode.NEVER, true);
		double reach = collision == null ? clearance : Math.min(clearance, collision.getHitPosition().distance(location.toVector()));
		if (isProgressing && reach > 0) {
			var contact = world.rayTraceEntities(location, direction, reach, radius,
					entity -> entity instanceof LivingEntity living && mayHit(living));
			if (isRemoved()) return;
			if (contact != null && contact.getHitEntity() instanceof LivingEntity victim && mayHit(victim) && !isRemoved()) {
				final Player attacker = player;
				final Location struckAt = victim.getLocation();
				double before = victim.getHealth() + victim.getAbsorptionAmount();
				final boolean confirmed = DamageHandler.damageEntityConfirmed(victim, damage, this);
				if (victim.getHealth() + victim.getAbsorptionAmount() < before) {
					if (confirmed) applyHitImpulse(attacker, victim, struckAt, direction);
					if (confirmed && sourceType == Material.LAVA && !isRemoved() && mayHit(victim) && !isRemoved())
						victim.setFireTicks(Math.max(victim.getFireTicks(), Math.clamp(getConfig().getInt("Abilities.Earth.EarthBlast.LavaBurnTicks", 40), 0, 200)));
				}
				world.spawnParticle(org.bukkit.Particle.BLOCK, contact.getHitPosition().toLocation(world), 12, .25,.25,.25, 0, appearance);
				remove();
				return;
			}
		}
		if (collision != null || clearance < step) { remove(); return; }
		location = next;
		if (isProgressing) travelled += step;
		if (display != null) {
			if (!display.isValid() || !display.teleport(location.clone().subtract(.275,.275,.275)) || isRemoved()) { remove(); return; }
		}
		else world.spawnParticle(org.bukkit.Particle.BLOCK, location, 5,.15,.15,.15,0,appearance);
		if (isProgressing && sourceType == Material.LAVA) world.spawnParticle(org.bukkit.Particle.FLAME, location, 3,.07,.07,.07,0);
		if (isProgressing && travelled >= range) remove();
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
		if (hovering) { hoverProgress(); return; }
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
					return;
				}

				if (this.sourceBlock.getY() == this.firstDestination.getBlockY()) {
					this.isSettingUp = false;
				}

				Location next = legacyStep(isSettingUp ? firstDestination : destination);
				if (!loadedHoverCell(next)) { remove(); return; }
				Block block = next.getBlock();
				if (!block.equals(sourceBlock) && !canEnterLegacyCell(block)) {
					if (!isSettingUp || isRemoved()) { remove(); return; }
					// A blocked lift can try the direct route from the same starting point.
					next = legacyStep(destination);
					if (!loadedHoverCell(next)) { remove(); return; }
					block = next.getBlock();
					if (!block.equals(sourceBlock) && !canEnterLegacyCell(block)) { remove(); return; }
				}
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

				for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this.location, this.collisionRadius)) {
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
		if (this.isProgressing && targetlocation.getWorld() == this.location.getWorld()) {
			if (this.location.distanceSquared(player.getLocation()) <= this.range * this.range) {
				this.isSettingUp = false;
				this.destination = targetlocation;
			}
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		if (hovering) {
			if (display != null) display.remove();
			if (borrowed != null) { EarthLayers.retire(borrowed); borrowed = null; }
			EarthLayers.rollback(snowLayers);
			return;
		}
		if (!ownsLegacyCell()) return;
		if (this.destination != null) sourceBlock.setType(Material.AIR);
		else if (appearance != null) sourceBlock.setBlockData(appearance, false);
	}

	public void throwEarth() {
		if (hovering) {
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
				&& (hovering ? borrowed != null && borrowed.isExposed() : ownsLegacyCell());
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
			if (!blast.isProgressing && (blast.hovering ? bPlayer.canBendIgnoreCooldowns(blast) : bPlayer.canBend(blast))) {
				blast.throwEarth();
				ignore.add(blast);
				earthBlast = blast;
			}
		}

		if (earthBlast != null && !earthBlast.hovering) {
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
