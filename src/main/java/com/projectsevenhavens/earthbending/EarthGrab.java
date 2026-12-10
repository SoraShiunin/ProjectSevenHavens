package com.projectsevenhavens.earthbending;

import java.util.Arrays;
import java.util.List;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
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
import org.bukkit.entity.Trident;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempArmorStand;
import com.projectsevenhavens.util.TempBlock;

public class EarthGrab extends EarthAbility {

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
	private ArmorStand trap;
	private Location origin;
	private Vector direction;
	private TempArmor armor;
	private final Material[] crops = new Material[] { Material.WHEAT, Material.BEETROOTS, Material.CARROTS, Material.POTATOES, Material.SUGAR_CANE, Material.MELON, Material.PUMPKIN };

	public static enum GrabMode {
		TRAP, DRAG, PROJECTING;
	}

	public EarthGrab(final Player player, final GrabMode mode) {
		super(player);

		if (hasAbility(player, EarthGrab.class)) {
			getAbility(player, EarthGrab.class).remove();
			return;
		}

		if (bPlayer != null && this.bPlayer.isOnCooldown(this)) { //bPlayer can be null if the ability is disabled. If it is, it just won't start()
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
		this.origin = this.player.getLocation().clone();
		this.direction = this.player.getLocation().getDirection().setY(0);
		if (this.direction.lengthSquared() > 1e-10) this.direction.normalize();
		else this.direction.zero();
		this.lastHit = 0;
	}

	@Override
	public void progress() {
		if (!this.player.isOnline() || this.player.isDead() || !this.player.getWorld().equals(origin.getWorld())) {
			this.remove();
			return;
		}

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
		if (this.direction.lengthSquared() == 0) { this.remove(); return; }
		this.origin = this.origin.add(this.direction);
		if (this.origin.distance(this.player.getLocation()) > this.range) {
			this.remove();
			return;
		}

		Block top = surface(this.origin);
		final Block above = top == null ? null : loadedBlock(top.getLocation().add(0, 1, 0));
		if (above == null || !above.isPassable()) {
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
			if (extinguish.isCancelled() || TempBlock.isTempBlock(top)) { remove(); return; }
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

		if (GeneralMethods.isRegionProtectedFromBuild(this.player, this.origin)
				|| GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation())) {
			this.remove();
			return;
		}

		this.origin.setY(top.getY() + 1);

		this.origin.getWorld().spawnParticle(Particle.BLOCK, this.origin, 27, 0.2, 0.5, 0.2, 0, this.origin.getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);
		playEarthbendingSound(this.origin);
		final BoundingBox contact = BoundingBox.of(this.origin, 1, 1, 1);
		for (final Entity entity : this.origin.getWorld().getNearbyEntities(this.origin, 1, 1, 1)) {
			if (entity instanceof LivingEntity && entity.isValid() && entity.getEntityId() != this.player.getEntityId()
					&& contact.overlaps(entity.getBoundingBox())) {
				final Block support = loadedBlock(entity.getLocation().subtract(0, 1, 0));
				if (support == null || !this.isEarthbendable(support)
						|| GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation())) continue;
				if (entity instanceof Player && BendingPlayer.getBendingPlayer((Player) entity) != null) {
					if (CoreAbility.hasAbility((Player) entity, AvatarState.class)) {
						continue;
					}
				}
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || entity.hasMetadata("BendingImmunity")
						|| entity instanceof Player && (!player.getWorld().getPVP()
							|| com.projectsevenhavens.command.Commands.invincible.contains(entity.getName()))) continue;
				final var team = player.getScoreboard().getEntryTeam(player.getName());
				if (team != null && team.hasEntry(entity instanceof Player ? entity.getName() : entity.getUniqueId().toString())) continue;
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
		if (!this.initiated) {
			final Material m = this.target.getLocation().getBlock().getRelative(BlockFace.DOWN).getType();
			final TempArmorStand tas = new TempArmorStand(this.target.getLocation());
			this.trap = tas.getArmorStand();
			this.trap.setVisible(false);
			this.trap.setInvulnerable(false);
			this.trap.setSmall(true);
			this.trap.setHelmet(new ItemStack(m));
			this.trap.setHealth(this.trapHP);
			this.trap.setMetadata("earthgrab:trap", new FixedMetadataValue(ProjectSevenHavens.plugin, this));

			new TempBlock(this.target.getLocation().clone().subtract(0, 1, 0).getBlock(), this.target.getLocation().clone().subtract(0, 1, 0).getBlock().getType());

			this.mHandler = new MovementHandler(this.target, this);
			this.mHandler.stop(Element.EARTH.getColor() + "* Trapped *");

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
					if (crop == null || !Arrays.asList(crops).contains(crop.getType()) || TempBlock.isTempBlock(crop)
							|| GeneralMethods.isRegionProtectedFromBuild(this, crop.getLocation())) continue;
					boolean mature = crop.getBlockData() instanceof Ageable age && age.getAge() == age.getMaximumAge()
							|| crop.getType() == Material.MELON || crop.getType() == Material.PUMPKIN
							|| crop.getType() == Material.SUGAR_CANE && crop.getY() > crop.getWorld().getMinHeight()
							&& crop.getRelative(BlockFace.DOWN).getType() == Material.SUGAR_CANE;
					if (!mature) continue;
					var permission = new org.bukkit.event.block.BlockBreakEvent(crop, player);
					org.bukkit.Bukkit.getPluginManager().callEvent(permission);
					if (!permission.isCancelled() && commitDrag() && crop.breakNaturally()) harvested++;
				}
			}
		}

		final List<Entity> ents = GeneralMethods.getEntitiesAroundPoint(this.player.getLocation(), this.range);
		if (ents.isEmpty()) {
			this.remove();
			return;
		}

		for (Entity entity : ents) {
			if (!(entity instanceof Item || entity instanceof Arrow)
					|| entity.getLocation().distanceSquared(this.player.getLocation()) > this.range * this.range) continue;
			Block ground = loadedBlock(entity.getLocation().subtract(0, 1, 0));
			if (ground == null || (!isEarthbendable(ground) && ground.getType() != Material.FARMLAND)
					|| GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())
					|| GeneralMethods.isRegionProtectedFromBuild(this, ground.getLocation())) continue;
			if (entity instanceof Arrow arrow) {
				if (!arrow.isInBlock() || arrow.getPickupStatus() != Arrow.PickupStatus.ALLOWED || !commitDrag()) continue;
				Location at = arrow.getLocation();
				ItemStack pickup = arrow.getItem().clone();
				arrow.remove();
				entity = at.getWorld().dropItem(at, pickup);
			} else if (!commitDrag()) return;
			final Block b = entity.getLocation().getBlock().getRelative(BlockFace.DOWN);
			GeneralMethods.setVelocity(this, entity, GeneralMethods.getDirection(entity.getLocation(), this.player.getLocation()).normalize().multiply(this.dragSpeed));
			entity.getLocation().getWorld().spawnParticle(Particle.BLOCK, entity.getLocation(), 2, 0, 0, 0, 0, b.getBlockData(), true);
			playEarthbendingSound(entity.getLocation());
		}
	}

	private boolean commitDrag() {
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
		super.remove();
		if (this.mode == GrabMode.TRAP && this.initiated) {
			this.mHandler.reset();
			this.trap.remove();
			if (TempArmor.getTempArmorList(this.target).contains(this.armor)) {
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
