package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.util.BlockSource;

import java.util.List;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempArmorStand;
import com.projectsevenhavens.util.TempBlock;

public class EarthGrab extends EarthAbility {

	final int castSlot;
	private LivingEntity target;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long lastHit;
	private long interval;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.SPEED)
	private double dragSpeed;
	@Attribute("TrapHealth")
	private double trapHP;
	private double trappedHP;
	private double damageThreshold;
	private GrabMode mode;
	private boolean initiated = false;
	private boolean committed;
	private MovementHandler mHandler;
	private TempBlock trapFloor;
	private long trapReleaseTick;
	private boolean releaseWarned;
	private boolean closing;
	private ArmorStand trap;
	private Location origin;
	private Vector direction;
	private TempArmor armor;

	public static enum GrabMode {
		TRAP, DRAG, PROJECTING;
	}

	public EarthGrab(final Player player, final GrabMode mode) {
		super(player);
		this.castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;

		if (hasAbility(player, EarthGrab.class)) {
			getAbility(player, EarthGrab.class).remove();
			return;
		}

		if (bPlayer == null || !bPlayer.canBend(this)) {
			return;
		}

		final Block source = loadedBlock(player.getLocation().subtract(0, 1, 0));
		if (source == null || !this.isEarthbendable(source)
				|| GeneralMethods.isRegionProtectedFromBuild(this, source.getLocation())) {
			return;
		}

		this.mode = mode;
		this.setFields();
		this.start(mode != GrabMode.DRAG);
		committed = isStarted() && !isRemoved() && mode != GrabMode.DRAG;
	}

	private void setFields() {
		this.range = getConfig().getDouble("Abilities.Earth.EarthGrab.Range");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthGrab.Cooldown");
		this.dragSpeed = getConfig().getDouble("Abilities.Earth.EarthGrab.DragSpeed");
		this.interval = getConfig().getLong("Abilities.Earth.EarthGrab.TrapHitInterval");
		this.trapHP = getConfig().getDouble("Abilities.Earth.EarthGrab.TrapHP");
		this.damageThreshold = getConfig().getDouble("Abilities.Earth.EarthGrab.DamageThreshold");
		this.origin = GeneralMethods.getBendingPosition(this.player).clone();
		// A ground pulse follows the cast yaw, including when the player looks straight up or down.
		final double yaw = Math.toRadians(this.origin.getYaw());
		this.direction = new Vector(-Math.sin(yaw), 0, Math.cos(yaw)).multiply(.75);
		this.lastHit = 0;
	}

	private boolean ownsCastBinding() {
		if (bPlayer == null || origin == null || isRemoved() || !player.isOnline() || player.isDead()
				|| player.getWorld() != origin.getWorld() || mode == GrabMode.DRAG && !player.isSneaking()) return false;
		final var saved = MultiAbilityManager.playerAbilities.get(player);
		final var binds = saved != null ? saved : bPlayer.getAbilities();
		return getName().equalsIgnoreCase(binds.get(castSlot));
	}

	@Override
	public boolean consumesSustainedStamina() {
		return committed && (mode == GrabMode.PROJECTING || mode == GrabMode.DRAG);
	}

	@Override
	public void progress() {
		if (!this.player.isOnline() || this.player.isDead() || !this.player.getWorld().equals(origin.getWorld())
				|| mode != GrabMode.TRAP && (!ownsCastBinding() || !bPlayer.canBendIgnoreBindsCooldowns(this))) {
			this.remove();
			return;
		}

		if (!Double.isFinite(this.range) || this.range <= 0) { remove(); return; }

		if (this.target != null) {
			if (this.target instanceof Player) {
				final Player pt = (Player) this.target;
				if (!pt.isOnline()) {
					this.remove();
					return;
				}
			}

			if (this.target.isDead()) {
				this.remove();
				return;
			}
		}

		switch (this.mode) {
			case PROJECTING:
				this.project();
				break;
			case TRAP:
				this.trap();
				break;
			case DRAG:
				this.drag();
				break;
		}
	}

	private static Block loadedBlock(Location point) {
		final var world = point.getWorld();
		final int y = point.getBlockY();
		if (world == null || y < world.getMinHeight() || y >= world.getMaxHeight()
				|| !world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) return null;
		return point.getBlock();
	}

	private static Block surface(Location point) {
		Block top = loadedBlock(point);
		if (top == null) return null;
		if (top.getType().isAir()) {
			for (int dy = 1; dy <= 2 && top.getType().isAir(); dy++) {
				top = loadedBlock(point.clone().subtract(0, dy, 0));
				if (top == null) return null;
			}
		} else {
			for (int dy = 1; dy <= 2; dy++) {
				final Block above = loadedBlock(point.clone().add(0, dy, 0));
				if (above == null) return null;
				if (above.getType().isAir()) break;
				top = above;
			}
		}
		return top;
	}

	public void project() {
		Location previous = origin.clone();
		this.origin = this.origin.add(this.direction);
		if (this.origin.distance(this.player.getLocation()) > Math.min(this.range, 80)) {
			this.remove();
			return;
		}

		Block top = BlockSource.earthGround(player, surface(this.origin), Math.min(80, range));
		final Block above = top == null ? null : loadedBlock(top.getLocation().add(0, 1, 0));
		if (above == null || !EarthLayers.openSurface(this, above)) {
			this.remove();
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation())) {
			remove();
			return;
		}
		if (top.getType() == Material.FIRE || top.getType() == Material.SOUL_FIRE) {
			final var extinguish = new org.bukkit.event.block.BlockBreakEvent(top, player);
			extinguish.setDropItems(false);
			org.bukkit.Bukkit.getPluginManager().callEvent(extinguish);
			if (extinguish.isCancelled() || !ownsCastBinding() || loadedBlock(top.getLocation()) == null
					|| TempBlock.isTempBlock(top) || GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation())) {
				if (!isRemoved()) remove();
				return;
			}
			if (top.getType() == Material.FIRE || top.getType() == Material.SOUL_FIRE) top.setType(Material.AIR);
		}

		if (!this.isEarthbendable(top)) {
			Block under = loadedBlock(top.getLocation().subtract(0, 1, 0));

			if (under != null && top.isPassable() && this.isEarthbendable(under)) {
				top = under;
			} else {
				this.remove();
				return;
			}
		}

		this.origin.setY(top.getY() + 1);
		if (loadedBlock(this.origin) == null || GeneralMethods.isRegionProtectedFromBuild(this, this.origin)
				|| GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation())) {
			this.remove();
			return;
		}

		this.origin.getWorld().spawnParticle(Particle.BLOCK, this.origin, 27, 0.2, 0.5, 0.2, 0, this.origin.getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);
		playEarthbendingSound(this.origin);
		for (final Entity entity : ProjectileContact.between(this, previous, origin, .4)) {
			if (entity instanceof LivingEntity && entity.isValid() && entity.getEntityId() != this.player.getEntityId()) {
				final Block support = loadedBlock(entity.getLocation().subtract(0, 1, 0));
				if (support == null || !this.isEarthbendable(support)
						|| GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation())) continue;
				if (entity instanceof Player && BendingPlayer.getBendingPlayer((Player) entity) != null) {
					if (CoreAbility.hasAbility((Player) entity, AvatarState.class)) {
						continue;
					}
				}
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || entity.hasMetadata("BendingImmunity")
						|| entity.isDead() || entity.isInvulnerable() || entity.hasMetadata("BendingMovementImmunity")
						|| entity instanceof Player other && (!player.getWorld().getPVP() || !player.canSee(other)
							|| other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR
							|| com.projectsevenhavens.command.Commands.invincible.contains(entity.getName()))) continue;
				if (BendingBoardManager.isTeammate(player, entity)) continue;
				this.target = (LivingEntity) entity;
				if (!getConfig().getBoolean("Abilities.Earth.EarthGrab.UseMovementTrap", false)) {
					target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,
							Math.max(1, getConfig().getInt("Abilities.Earth.EarthGrab.SlowTicks", 60)), 0));
					remove();
					return;
				}
				this.trappedHP = this.target.getHealth();
				this.mode = GrabMode.TRAP;
				this.origin = this.target.getLocation().clone();
				break;
			}
		}
	}

	public void trap() {
		if (isRemoved() || closing) return;
		if (target == null || !target.isValid() || target.isDead() || target.getWorld() != player.getWorld()
				|| target.hasMetadata("BendingImmunity") || target.hasMetadata("BendingMovementImmunity")
				|| target.isInvulnerable() || BendingBoardManager.isTeammate(player, target)
				|| target instanceof Player other && (!other.isOnline() || !player.canSee(other)
				|| !player.getWorld().getPVP() || other.getGameMode() == org.bukkit.GameMode.CREATIVE
				|| other.getGameMode() == org.bukkit.GameMode.SPECTATOR || CoreAbility.hasAbility(other, AvatarState.class)
				|| com.projectsevenhavens.command.Commands.invincible.contains(other.getName()))
				|| GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
				|| initiated && (getCurrentTick() >= trapReleaseTick || trapFloor == null || !trapFloor.isExposed())) {
			remove();
			return;
		}
		if (!this.initiated) {
			Block support = loadedBlock(target.getLocation().subtract(0, 1, 0));
			if (support == null || !isEarthbendable(support)
					|| !EarthColumnGuard.unclaimed(support) && !EarthLayers.settledSource(support)
					|| support.getState() instanceof org.bukkit.block.TileState
					|| GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation())) {
				remove();
				return;
			}
			final Material m = support.getType();
			// Keep the support locked during the optional movement trap without resetting its block data.
			trapFloor = new TempBlock(support, support.getBlockData(), this);
			if (isRemoved() || !trapFloor.isExposed()) {
				EarthLayers.retire(trapFloor);
				remove();
				return;
			}
			final TempArmorStand tas = new TempArmorStand(this.target.getLocation());
			this.trap = tas.getArmorStand();
			if (isRemoved()) { this.trap.remove(); return; }
			this.trap.setVisible(false);
			this.trap.setInvulnerable(false);
			this.trap.setSmall(true);
			this.trap.setHelmet(new ItemStack(m));
			this.trap.setHealth(this.trapHP);
			this.trap.setMetadata("earthgrab:trap", new FixedMetadataValue(ProjectSevenHavens.plugin, this));

			this.mHandler = new MovementHandler(this.target, this);
			this.mHandler.setResetTask(this::remove);
			this.mHandler.stop(Element.EARTH.getColor() + "* Trapped *");
			if (isRemoved()) return;
			trapReleaseTick = getCurrentTick() + Math.clamp(getConfig().getInt("Abilities.Earth.EarthGrab.TrapDurationTicks", 24), 1, 1200);

			if (this.target instanceof Player || this.target instanceof Zombie || this.target instanceof Skeleton) {
				final ItemStack legs = new ItemStack(Material.LEATHER_LEGGINGS);
				final LeatherArmorMeta legmeta = (LeatherArmorMeta) legs.getItemMeta();
				legmeta.setColor(Color.fromRGB(EarthArmor.getColor(m)));
				legs.setItemMeta(legmeta);

				final ItemStack feet = new ItemStack(Material.LEATHER_BOOTS);
				final LeatherArmorMeta footmeta = (LeatherArmorMeta) feet.getItemMeta();
				footmeta.setColor(Color.fromRGB(EarthArmor.getColor(m)));
				feet.setItemMeta(footmeta);

				final ItemStack[] pieces = { (this.target.getEquipment().getArmorContents()[0] == null || this.target.getEquipment().getArmorContents()[0].getType() == Material.AIR) ? feet : null, (this.target.getEquipment().getArmorContents()[1] == null || this.target.getEquipment().getArmorContents()[1].getType() == Material.AIR) ? legs : null, null, null };
				this.armor = new TempArmor(this.target, 36000000L, this, pieces);
			}

			playEarthbendingSound(this.target.getLocation());
			this.initiated = true;
		}

		this.target.getWorld().spawnParticle(Particle.BLOCK, this.target.getLocation(), 36, 0.3, 0.6, 0.3, 0, this.target.getLocation().getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);

		if (!ElementalAbility.isAir(this.trap.getLocation().clone().subtract(0, 0.1, 0).getBlock().getType())) {
			this.trap.setGravity(false);
		} else {
			this.trap.setGravity(true);
		}

		if (!this.isEarthbendable(this.target.getLocation().getBlock().getRelative(BlockFace.DOWN))) {
			this.remove();
			return;
		}

		if (this.trap.getLocation().distance(this.target.getLocation()) > 2) {
			this.remove();
			return;
		}

		if (this.trappedHP - this.target.getHealth() >= this.damageThreshold) {
			this.remove();
			return;
		}

		if (this.trapHP <= 0) {
			this.remove();
			return;
		}

		if (this.trap.isDead()) {
			this.remove();
			return;
		}

		if (this.player.getLocation().distance(this.target.getLocation()) > this.range) {
			this.remove();
			return;
		}

		if (!GeneralMethods.isSolid(this.target.getLocation().getBlock().getRelative(BlockFace.DOWN))) {
			this.remove();
			return;
		}

		if (GeneralMethods.isSolid(this.target.getLocation().getBlock())) {
			this.remove();
			return;
		}

		// Check early releases first so a broken trap never announces a later expiry.
		if (!releaseWarned && trapReleaseTick - getCurrentTick() <= 8) {
			releaseWarned = true;
			Location center = trap.getLocation().add(0, .12, 0);
			if (loadedBlock(center) == null || GeneralMethods.isRegionProtectedFromBuild(this, center) || isRemoved()) return;
			var dust = trapFloor.getBlock().getBlockData();
			for (int i = 0; i < 12; i++) {
				double angle = i * Math.PI / 6;
				Location point = center.clone().add(.6 * Math.cos(angle), 0, .6 * Math.sin(angle));
				center.getWorld().spawnParticle(Particle.BLOCK, point, 2, .025, .02, .025, .01, dust);
			}
			if (getConfig().getBoolean("Properties.Earth.PlaySound"))
				center.getWorld().playSound(center, Sound.BLOCK_GRAVEL_BREAK, .65f, .8f);
		}
	}

	public void drag() {
		if (!this.player.isSneaking()) {
			this.remove();
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this.player, this.player.getLocation())) {
			this.remove();
			return;
		}

		if (!this.player.isOnGround()) return;
		int radius = Math.clamp((int) Math.floor(range), 1, 24);
		Location center = player.getLocation();
		int harvested = 0;
		for (int x = -radius; x <= radius && harvested < 16; x++) {
			for (int z = -radius; z <= radius && harvested < 16; z++) {
				if (x*x + z*z > radius*radius) continue;
				for (int y = 0; y < 2 && harvested < 16; y++) {
					Block crop = loadedBlock(center.clone().add(x, y, z));
					if (crop != null && harvestCrop(crop)) harvested++;
				}
			}
		}

		final double reach = Math.min(range, 80);
		final List<Entity> ents = GeneralMethods.getEntitiesAroundPoint(this, center, reach);
		if (ents.stream().noneMatch(entity -> !entity.equals(this.player))) {
			this.remove();
			return;
		}
		if (!Double.isFinite(dragSpeed) || dragSpeed <= 0 || dragSpeed > 3) return;
		for (Entity entity : ents) {
			if (!(entity instanceof Item || entity instanceof Arrow) || !entity.isValid()) continue;
			final Location at = entity.getLocation();
			if (at.getWorld() != center.getWorld()) continue;
			final Vector motion = center.toVector().subtract(at.toVector());
			final double distanceSq = motion.lengthSquared();
			if (distanceSq > reach * reach) continue;
			if (distanceSq > 0) motion.multiply(dragSpeed / Math.sqrt(distanceSq));
			final Block ground = loadedBlock(at.clone().subtract(0, 1, 0));
			if (ground == null || (!isEarthbendable(ground) && ground.getType() != Material.FARMLAND)
					|| GeneralMethods.isRegionProtectedFromBuild(this, ground.getLocation())
					|| !mayPullAcross(at, motion)) continue;

			if (entity instanceof Arrow arrow) {
				// PSH currently recovers embedded, naturally collectible arrows only.
				if (!arrow.isInBlock() || arrow.getPickupStatus() != Arrow.PickupStatus.ALLOWED) continue;
				final ItemStack pickup = arrow.getItem().clone();
				if (pickup.getType().isAir() || pickup.getAmount() != 1 || !commitDrag()) continue;
				final Item drop = at.getWorld().dropItem(at, pickup.clone());
				// Spawn callbacks can veto the drop or alter the original. Never retire the arrow first.
				if (!ownsCastBinding() || !drop.isValid() || !arrow.isValid() || !arrow.isInBlock()
						|| arrow.getPickupStatus() != Arrow.PickupStatus.ALLOWED || !pickup.equals(arrow.getItem())
						|| !samePoint(at, arrow.getLocation()) || !samePoint(at, drop.getLocation()) || !pickup.equals(drop.getItemStack())
						|| !mayPullAcross(at, motion)) {
					if (drop.isValid()) drop.remove();
					continue;
				}
				arrow.remove();
				entity = drop;
			} else if (!commitDrag()) return;

			final Entity pulled = entity;
			if (!GeneralMethods.trySetVelocity(this, pulled, motion, (affected, actual) ->
					affected == pulled && pulled.isValid() && ownsCastBinding() && samePoint(at, pulled.getLocation())
					&& mayPullAcross(at, actual))) continue;
			entity.getWorld().spawnParticle(Particle.BLOCK, at, 2, 0, 0, 0, 0, ground.getBlockData(), true);
			playEarthbendingSound(at);
		}
	}

	private static boolean samePoint(Location a, Location b) {
		return a.getWorld() == b.getWorld() && a.getX() == b.getX() && a.getY() == b.getY() && a.getZ() == b.getZ();
	}

	private boolean mayPullAcross(Location at, Vector motion) {
		if (!Double.isFinite(motion.lengthSquared()) || motion.lengthSquared() > 9.000001) return false;
		int steps = Math.max(1, (int) Math.ceil(motion.length() / .2));
		for (int step = 0; step <= steps; step++) {
			Location sample = at.clone().add(motion.clone().multiply(step / (double) steps));
			if (loadedBlock(sample) == null || !sample.getWorld().getWorldBorder().isInside(sample)
					|| GeneralMethods.isRegionProtectedFromBuild(this, sample)) return false;
		}
		return ownsCastBinding();
	}

	private boolean harvestCrop(Block crop) {
		final var before = crop.getBlockData();
		final boolean mature = switch (before.getMaterial()) {
			case MELON, PUMPKIN -> true;
			case WHEAT, BEETROOTS, CARROTS, POTATOES -> before instanceof Ageable age && age.getAge() == age.getMaximumAge();
			default -> false;
		};
		if (!mature || !ownsCastBinding() || TempBlock.isTempBlock(crop)
				|| GeneralMethods.isRegionProtectedFromBuild(this, crop.getLocation())) return false;
		final var event = new org.bukkit.event.block.BlockBreakEvent(crop, player);
		org.bukkit.Bukkit.getPluginManager().callEvent(event);
		if (event.isCancelled() || loadedBlock(crop.getLocation()) == null || !before.equals(crop.getBlockData())
				|| TempBlock.isTempBlock(crop) || GeneralMethods.isRegionProtectedFromBuild(this, crop.getLocation())
				|| !commitDrag()) return false;
		if (event.isDropItems()) return crop.breakNaturally();
		crop.setType(Material.AIR);
		return true;
	}

	private boolean commitDrag() {
		if (!ownsCastBinding()) return false;
		if (!committed) committed = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		return committed;
	}

	public void damageTrap() {
		if (System.currentTimeMillis() >= this.lastHit + this.interval) {
			this.trapHP -= 1;
			this.lastHit = System.currentTimeMillis();
			this.target.getWorld().spawnParticle(Particle.BLOCK, this.target.getLocation().clone().add(0, 1, 0), 7, 0.06, 0.3, 0.06, 0, this.target.getLocation().getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);
			playEarthbendingSound(this.target.getLocation());
		}
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
		closing = true;
		super.remove();
		if (trapFloor != null) EarthLayers.retire(trapFloor);
		if (this.mode == GrabMode.TRAP) {
			if (mHandler != null) mHandler.reset();
			if (trap != null) trap.remove();
			if (armor != null && TempArmor.getTempArmorList(this.target).contains(this.armor)) {
				this.armor.revert();
			}
		}
		if (committed) this.bPlayer.addCooldown(this);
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
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "EarthGrab";
	}

	@Override
	public Location getLocation() {
		return this.target == null ? null : this.target.getLocation();
	}

	public GrabMode getMode() {
		return this.mode;
	}

	public double getRange() {
		return this.range;
	}

	public LivingEntity getTarget() {
		return this.target;
	}
}
