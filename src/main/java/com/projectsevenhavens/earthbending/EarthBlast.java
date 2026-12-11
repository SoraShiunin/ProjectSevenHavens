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
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class EarthBlast extends EarthAbility {
	private boolean isProgressing;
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
	private TempBlock borrowed;

	public EarthBlast(final Player player) {
		super(player);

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
		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreCooldowns(this) || deflectIncoming()) return;
		if (this.prepare()) {
			this.start(!hovering);
			this.time = System.currentTimeMillis();
		}
	}

	private boolean deflectIncoming() {
		if (bPlayer.isOnCooldown(this)) return false;
		Location eye = player.getEyeLocation();
		Vector facing = eye.getDirection();
		EarthBlast nearest = null;
		double nearestDistance = selectRange * selectRange;
		for (EarthBlast shot : getAbilities(EarthBlast.class)) {
			if (!shot.isProgressing || shot.player.equals(player) || shot.location == null || shot.location.getWorld() != eye.getWorld()) continue;
			Vector delta = shot.location.toVector().subtract(eye.toVector());
			double distance = delta.lengthSquared();
			if (distance <= .0001 || distance > nearestDistance || delta.dot(facing) <= 0
					|| GeneralMethods.getDistanceFromLine(facing, eye, shot.location) > deflectRange
					|| GeneralMethods.isRegionProtectedFromBuild(player, getName(), shot.location)) continue;
			if (eye.getWorld().rayTraceBlocks(eye, delta.normalize(), Math.sqrt(distance), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
			nearest = shot;
			nearestDistance = distance;
		}
		if (nearest == null || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) return false;
		nearest.setPlayer(player);
		nearest.redirect(player, nearest.getTargetLocation());
		bPlayer.addCooldown(this);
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
		final Block block = BlockSource.getEarthSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN);
		if (block == null || !this.isEarthbendable(block)) {
			return false;
		} else if (TempBlock.isTempBlock(block) && !EarthAbility.isBendableEarthTempBlock(block)) {
			return false;
		}

		boolean selectedABlockInUse = false;
		for (final EarthBlast blast : getAbilities(this.player, EarthBlast.class)) {
			if (!blast.isProgressing) {
				blast.remove();
			} else if (blast.isProgressing && block.equals(blast.sourceBlock)) {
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


		if (block.getLocation().distanceSquared(this.player.getLocation()) > this.selectRange * this.selectRange) {
			return false;
		}

		this.sourceBlock = block;
		if (hovering) {
			if (block.getState() instanceof org.bukkit.block.TileState || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
			sourceType = block.getType();
			appearance = block.getBlockData();
			location = block.getLocation().add(.5, .5, .5);
			if (isMetalbendable(sourceType)) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.MetalDamageMultiplier", 1.25);
			else if (sourceType == Material.LAVA) damage *= getConfig().getDouble("Abilities.Earth.EarthBlast.LavaDamageMultiplier", 1);
		} else this.focusBlock();
		return true;
	}

	private void hoverProgress() {
		if (location == null || !player.getWorld().equals(location.getWorld())
				|| !loadedHoverCell(location) || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !isProgressing && !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())) { remove(); return; }
		if (borrowed == null) {
			if (!loadedHoverCell(sourceBlock.getLocation()) || !sourceBlock.getBlockData().equals(appearance)
					|| GeneralMethods.isRegionProtectedFromBuild(this, location)) { remove(); return; }
			borrowed = new TempBlock(sourceBlock, Material.AIR);
			if (org.bukkit.entity.EntityType.fromName("block_display") != null && getConfig().getBoolean("Abilities.Earth.EarthBlast.BlockDisplays", true)) {
				display = location.getWorld().spawn(location.clone().subtract(.275,.275,.275), org.bukkit.entity.BlockDisplay.class);
				display.setPersistent(false);
				display.setBlock(appearance);
				var transform = display.getTransformation();
				transform.getScale().set(.55f,.55f,.55f);
				display.setTransformation(transform);
			}
		}
		Location hand = player.getEyeLocation().add(player.getEyeLocation().getDirection());
		Vector delta = (isProgressing ? destination : hand).toVector().subtract(location.toVector());
		if (!isProgressing && delta.length() <= .3) {
			ready = true;
			if (queued) throwEarth();
			return;
		}
		ready = false;
		if (delta.lengthSquared() < .0001 || isProgressing && travelled >= range || !isProgressing && hand.distance(location) > selectRange + 2) { remove(); return; }
		double step = Math.min(delta.length(), isProgressing ? Math.min(range - travelled, Math.clamp(speed / 20, .05, 8)) : .55);
		if (!Double.isFinite(step) || step <= 0) { remove(); return; }
		Vector direction = delta.normalize();
		Location next = location.clone().add(direction.clone().multiply(step));
		final int samples = Math.max(1, (int) Math.ceil(step / .2));
		Location previous = location;
		for (int i = 1; i <= samples; i++) {
			Location sample = location.clone().add(direction.clone().multiply(step * i / samples));
			if (!loadedHoverCell(sample) || GeneralMethods.isRegionProtectedFromBuild(this, sample)
					|| isProgressing && com.projectsevenhavens.airbending.AirShield.blocksAttack(this, previous, sample)) { remove(); return; }
			previous = sample;
		}
		var world = location.getWorld();
		var collision = world.rayTraceBlocks(location, direction, step, org.bukkit.FluidCollisionMode.NEVER, true);
		double reach = collision == null ? step : Math.min(step, collision.getHitPosition().distance(location.toVector()));
		if (isProgressing && reach > 0) {
			var contact = world.rayTraceEntities(location, direction, reach, collisionRadius,
					entity -> entity instanceof LivingEntity && (canHitSelf || !entity.equals(player)) && !GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()));
			if (contact != null && contact.getHitEntity() instanceof LivingEntity victim) {
				final Player attacker = player;
				final Location struckAt = victim.getLocation();
				double before = victim.getHealth() + victim.getAbsorptionAmount();
				final boolean confirmed = DamageHandler.damageEntityConfirmed(victim, damage, this);
				if (victim.getHealth() + victim.getAbsorptionAmount() < before) {
					if (confirmed) applyHitImpulse(attacker, victim, struckAt, direction);
					if (sourceType == Material.LAVA) victim.setFireTicks(Math.max(victim.getFireTicks(), getConfig().getInt("Abilities.Earth.EarthBlast.LavaBurnTicks", 40)));
				}
				world.spawnParticle(org.bukkit.Particle.BLOCK, contact.getHitPosition().toLocation(world), 12, .25,.25,.25, 0, appearance);
				remove();
				return;
			}
		}
		if (collision != null) { remove(); return; }
		location = next;
		if (isProgressing) travelled += step;
		if (display != null) display.teleport(location.clone().subtract(.275,.275,.275));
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
		if (isRemoved() || location == null || attacker != player || !attacker.isOnline() || attacker.isDead()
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
		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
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

				Vector direction;
				if (this.isSettingUp) {
					direction = GeneralMethods.getDirection(this.location, this.firstDestination).normalize();
				} else {
					direction = GeneralMethods.getDirection(this.location, this.destination).normalize();
				}

				this.location = this.location.clone().add(direction);
				Block block = this.location.getBlock();

				if (block.getLocation().equals(this.sourceBlock.getLocation())) {
					this.location = this.location.clone().add(direction);
					block = this.location.getBlock();
				}

				if (this.isTransparent(block) && !block.isLiquid()) {
					GeneralMethods.breakBlock(block);
				} else if (!this.isSettingUp) {
					this.remove();
					return;
				} else {
					this.location = this.location.clone().subtract(direction);
					direction = GeneralMethods.getDirection(this.location, this.destination).normalize();
					this.location = this.location.clone().add(direction);

					Block block2 = this.location.getBlock();
					if (block2.getLocation().equals(this.sourceBlock.getLocation())) {
						this.location = this.location.clone().add(direction);
						block2 = this.location.getBlock();
					}

					if (this.isTransparent(block) && !block.isLiquid()) {
						GeneralMethods.breakBlock(block);
					} else {
						this.remove();
						return;
					}
				}

				for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this.location, this.collisionRadius)) {
					if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) {
						continue;
					}

					if (entity instanceof LivingEntity victim && (entity.getEntityId() != this.player.getEntityId() || this.canHitSelf)) {
						AirAbility.breakBreathbendingHold(entity);

						final Player attacker = this.player;
						final Location struckAt = victim.getLocation();
						final Vector vector = attacker.getEyeLocation().getDirection().normalize();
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

				return;
			}
		}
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
		super.remove();
		if (hovering) {
			if (display != null) display.remove();
			if (borrowed != null) { borrowed.revertBlock(); borrowed = null; }
			return;
		}
		if (this.destination != null && this.sourceBlock != null) {
			this.sourceBlock.setType(Material.AIR);
		} else if (this.sourceBlock != null) {
			this.sourceBlock.setType(this.sourceType);
		}
	}

	public void throwEarth() {
		if (hovering) {
			if (!ready) { queued = true; return; }
			if (!bPlayer.canBend(this) || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
			destination = getTargetLocation();
			isProgressing = true;
			isSettingUp = false;
			bPlayer.addCooldown(this);
			return;
		}
		if (this.sourceBlock == null || !this.sourceBlock.getWorld().equals(this.player.getWorld())) {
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
			this.sourceBlock.setType(this.sourceType);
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

	public static EarthBlast getBlastFromSource(final Block block) {
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.sourceBlock.equals(block)) {
				return blast;
			}
		}

		return null;
	}

	private static void redirectTargettedBlasts(final Player player, final ArrayList<EarthBlast> ignore) {
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (!blast.isProgressing || ignore.contains(blast)) {
				continue;
			} else if (!blast.location.getWorld().equals(player.getWorld())) {
				continue;
			} else if (GeneralMethods.isRegionProtectedFromBuild(blast, blast.location)) {
				continue;
			} else if (blast.player.equals(player)) {
				blast.redirect(player, blast.getTargetLocation());
			}

			final Location location = player.getEyeLocation();
			final Vector vector = location.getDirection();
			final Location mloc = blast.location;

			if (mloc.distanceSquared(location) <= blast.range * blast.range && GeneralMethods.getDistanceFromLine(vector, location, blast.location) < blast.deflectRange && mloc.distanceSquared(location.clone().add(vector)) < mloc.distanceSquared(location.clone().add(vector.clone().multiply(-1)))) {
				blast.redirect(player, blast.getTargetLocation());
			}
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
			if (!blast.isProgressing && bPlayer.canBend(blast)) {
				blast.throwEarth();
				ignore.add(blast);
				earthBlast = blast;
			}
		}

		if (earthBlast != null && !earthBlast.hovering) {
			bPlayer.addCooldown(earthBlast);
		}

		redirectTargettedBlasts(player, ignore);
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
