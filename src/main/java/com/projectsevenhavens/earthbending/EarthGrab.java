package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private final double[] pulse = new double[4];
	private boolean payOnStart;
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

		var gate645 = BloodGate.EarthGrab_EarthGrab_gate1.observe(bPlayer == null);
		if (gate645.probe == 2) gate645 = gate645.observe(bPlayer.canBend(this));
		if (gate645.accept()) {
			return;
		}

		final Block source = loadedBlock(player.getLocation().subtract(0, 1, 0));
		var gate646 = BloodGate.EarthGrab_EarthGrab_gate2.observe(source == null);
		if (gate646.probe == 2) gate646 = gate646.observe(this.isEarthbendable(source));
		if (gate646.probe == 3) gate646 = gate646.observe(GeneralMethods.isRegionProtectedFromBuild(this, source.getLocation()));
		if (gate646.accept()) {
			return;
		}

		this.mode = mode;
		this.setFields();
		this.start(payOnStart);
		var decision425 = BloodGate.EarthGrab_EarthGrab_decision1.observe(isStarted());
		if (decision425.probe == 2) decision425 = decision425.observe(isRemoved());
		if (decision425.probe == 3) decision425 = decision425.observe(payOnStart);
		committed = decision425.accept();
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
		payOnStart = BloodRules.finallandscape_grab(mode == GrabMode.DRAG, Math.sin(yaw), Math.cos(yaw), pulse);
		this.direction = new Vector(pulse[0], 0, pulse[1]);
		this.lastHit = 0;
	}

	private boolean ownsCastBinding() {
		var gate647 = BloodGate.EarthGrab_ownsCastBinding_gate1.observe(bPlayer == null);
		if (gate647.probe == 2) gate647 = gate647.observe(origin == null);
		if (gate647.probe == 3) gate647 = gate647.observe(isRemoved());
		if (gate647.probe == 4) gate647 = gate647.observe(player.isOnline());
		if (gate647.probe == 5) gate647 = gate647.observe(player.isDead());
		if (gate647.probe == 6) gate647 = gate647.observe(player.getWorld() != origin.getWorld());
		if (gate647.probe == 7) gate647 = gate647.observe(mode == GrabMode.DRAG);
		if (gate647.probe == 8) gate647 = gate647.observe(player.isSneaking());
		if (gate647.accept()) return false;
		final var saved = MultiAbilityManager.playerAbilities.get(player);
		final var binds = saved != null ? saved : bPlayer.getAbilities();
		return getName().equalsIgnoreCase(binds.get(castSlot));
	}

	@Override
	public boolean consumesSustainedStamina() {
		var policy = BloodGate.EarthGrab_consumesSustainedStamina;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> committed;
		        case 2 -> mode == GrabMode.PROJECTING;
		        case 3 -> mode == GrabMode.DRAG;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public void progress() {
		var decision426 = BloodGate.EarthGrab_progress_decision1.observe(player.isOnline());
		if (decision426.probe == 2) decision426 = decision426.observe(player.isDead());
		if (decision426.probe == 3) decision426 = decision426.observe(player.getWorld().equals(origin.getWorld()));
		if (decision426.probe == 4) decision426 = decision426.observe(mode == GrabMode.TRAP);
		if (decision426.probe == 5) decision426 = decision426.observe(ownsCastBinding());
		if (decision426.probe == 6) decision426 = decision426.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean valid = decision426.accept();
		int action = BloodRules.grip_grab(valid, mode.ordinal(), range);
		if (action < 0 || target instanceof Player pt && !pt.isOnline() || target != null && target.isDead()) {
			remove();
			return;
		}
		switch (action) {
			case 0 -> trap();
			case 1 -> drag();
			case 2 -> project();
		}
	}

	private static Block loadedBlock(Location point) {
		final var world = point.getWorld();
		final int y = point.getBlockY();
		var gate648 = BloodGate.EarthGrab_loadedBlock_gate1.observe(world == null);
		if (gate648.probe == 2) gate648 = gate648.observe(y < world.getMinHeight());
		if (gate648.probe == 3) gate648 = gate648.observe(y >= world.getMaxHeight());
		if (gate648.probe == 4) gate648 = gate648.observe(!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
		if (gate648.accept()) return null;
		return point.getBlock();
	}

	private final double[] scan = new double[4];

	private static Block surface(Location point) {
		Block top = loadedBlock(point);
		if (top == null) return null;
		double[] heights = new double[2];
		if (BloodRules.grip_surface(point.getY(), top.getType().isAir(), heights)) {
			for (int dy = 1; dy <= 2 && top.getType().isAir(); dy++) {
				top = loadedBlock(new Location(point.getWorld(), point.getX(), heights[dy - 1], point.getZ()));
				if (top == null) return null;
			}
		} else {
			for (int dy = 1; dy <= 2; dy++) {
				final Block above = loadedBlock(new Location(point.getWorld(), point.getX(), heights[dy - 1], point.getZ()));
				if (above == null) return null;
				if (above.getType().isAir()) break;
				top = above;
			}
		}
		return top;
	}

	public void project() {
		Location previous = origin.clone();
		Location caster = player.getLocation();
		boolean within = BloodRules.grip_pulse(origin.getX(), origin.getY(), origin.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), caster.getX(), caster.getY(), caster.getZ(), range, scan);
		origin.setX(scan[0]);
		origin.setY(scan[1]);
		origin.setZ(scan[2]);
		if (!within) { remove(); return; }

		Block top = BlockSource.earthGround(player, surface(origin), scan[3]);
		final Block above = top == null ? null : loadedBlock(top.getLocation().add(0, 1, 0));
		var gate649 = BloodGate.EarthGrab_project_gate1.observe(above == null);
		if (gate649.probe == 2) gate649 = gate649.observe(EarthLayers.openSurface(this, above));
		if (gate649.accept()) {
			this.remove();
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation())) {
			remove();
			return;
		}
		var gate650 = BloodGate.EarthGrab_project_gate2.observe(top.getType() == Material.FIRE);
		if (gate650.probe == 2) gate650 = gate650.observe(top.getType() == Material.SOUL_FIRE);
		if (gate650.accept()) {
			final var extinguish = new org.bukkit.event.block.BlockBreakEvent(top, player);
			extinguish.setDropItems(false);
			org.bukkit.Bukkit.getPluginManager().callEvent(extinguish);
			var gate651 = BloodGate.EarthGrab_project_gate3.observe(extinguish.isCancelled());
			if (gate651.probe == 2) gate651 = gate651.observe(ownsCastBinding());
			if (gate651.probe == 3) gate651 = gate651.observe(loadedBlock(top.getLocation()) == null);
			if (gate651.probe == 4) gate651 = gate651.observe(TempBlock.isTempBlock(top));
			if (gate651.probe == 5) gate651 = gate651.observe(GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation()));
			if (gate651.accept()) {
				if (!isRemoved()) remove();
				return;
			}
			var effectGate103 = BloodGate.EarthGrab_project_effect1.observe(top.getType() == Material.FIRE);
			if (effectGate103.probe == 2) effectGate103 = effectGate103.observe(top.getType() == Material.SOUL_FIRE);
			if (effectGate103.accept()) top.setType(Material.AIR);
		}

		if (!this.isEarthbendable(top)) {
			Block under = loadedBlock(top.getLocation().subtract(0, 1, 0));

			var gate652 = BloodGate.EarthGrab_project_gate4.observe(under != null);
			if (gate652.probe == 2) gate652 = gate652.observe(top.isPassable());
			if (gate652.probe == 3) gate652 = gate652.observe(this.isEarthbendable(under));
			if (gate652.accept()) {
				top = under;
			} else {
				this.remove();
				return;
			}
		}

		this.origin.setY(top.getY() + 1);
		var gate653 = BloodGate.EarthGrab_project_gate5.observe(loadedBlock(this.origin) == null);
		if (gate653.probe == 2) gate653 = gate653.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.origin));
		if (gate653.probe == 3) gate653 = gate653.observe(GeneralMethods.isRegionProtectedFromBuild(this, top.getLocation()));
		if (gate653.accept()) {
			this.remove();
			return;
		}

		this.origin.getWorld().spawnParticle(Particle.BLOCK, this.origin, 27, 0.2, 0.5, 0.2, 0, this.origin.getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);
		playEarthbendingSound(this.origin);
		for (final Entity entity : ProjectileContact.between(this, previous, origin, pulse[2])) {
			var gate654 = BloodGate.EarthGrab_project_gate6.observe(entity instanceof LivingEntity);
			if (gate654.probe == 2) gate654 = gate654.observe(entity.isValid());
			if (gate654.probe == 3) gate654 = gate654.observe(entity.getEntityId() != this.player.getEntityId());
			if (gate654.accept()) {
				final Block support = loadedBlock(entity.getLocation().subtract(0, pulse[3], 0));
				var gate655 = BloodGate.EarthGrab_project_gate7.observe(support == null);
				if (gate655.probe == 2) gate655 = gate655.observe(this.isEarthbendable(support));
				if (gate655.probe == 3) gate655 = gate655.observe(GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation()));
				if (gate655.accept()) continue;
				var gate656 = BloodGate.EarthGrab_project_gate8.observe(entity instanceof Player);
				if (gate656.probe == 2) gate656 = gate656.observe(BendingPlayer.getBendingPlayer((Player) entity) != null);
				if (gate656.accept()) {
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
				boolean movement = getConfig().getBoolean("Abilities.Earth.EarthGrab.UseMovementTrap", BloodTuning.Read_Earth_EarthGrab_UseMovementTrap);
				int slow = BloodRules.grip_catch(movement, movement ? 0 : getConfig().getInt("Abilities.Earth.EarthGrab.SlowTicks", BloodTuning.Read_Earth_EarthGrab_SlowTicks));
				if (slow > 0) {
					target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,
							slow, 0));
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

	private final double[] ring = new double[14];

	public void trap() {
		var gate657 = BloodGate.EarthGrab_trap_gate1.observe(isRemoved());
		if (gate657.probe == 2) gate657 = gate657.observe(closing);
		if (gate657.accept()) return;
		if (target == null || !target.isValid() || target.isDead() || target.getWorld() != player.getWorld()
				|| target.hasMetadata("BendingImmunity") || target.hasMetadata("BendingMovementImmunity")
				|| target.isInvulnerable() || BendingBoardManager.isTeammate(player, target)
				|| target instanceof Player other && (!other.isOnline() || !player.canSee(other)
				|| !player.getWorld().getPVP() || other.getGameMode() == org.bukkit.GameMode.CREATIVE
				|| other.getGameMode() == org.bukkit.GameMode.SPECTATOR || CoreAbility.hasAbility(other, AvatarState.class)
				|| com.projectsevenhavens.command.Commands.invincible.contains(other.getName()))
				|| GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) {
			remove();
			return;
		}
		int latch = BloodRules.grip_latch(initiated, getCurrentTick(), trapReleaseTick);
		var gate658 = BloodGate.EarthGrab_trap_gate2.observe(latch < 0);
		if (gate658.probe == 2) gate658 = gate658.observe(latch == 0);
		if (gate658.probe == 3) gate658 = gate658.observe(trapFloor == null);
		if (gate658.probe == 4) gate658 = gate658.observe(trapFloor.isExposed());
		if (gate658.accept()) {
			remove();
			return;
		}
		if (latch > 0) {
			Block support = loadedBlock(target.getLocation().subtract(0, 1, 0));
			var gate659 = BloodGate.EarthGrab_trap_gate3.observe(support == null);
			if (gate659.probe == 2) gate659 = gate659.observe(isEarthbendable(support));
			if (gate659.probe == 3) gate659 = gate659.observe(EarthColumnGuard.unclaimed(support));
			if (gate659.probe == 4) gate659 = gate659.observe(EarthLayers.settledSource(support));
			if (gate659.probe == 5) gate659 = gate659.observe(support.getState() instanceof org.bukkit.block.TileState);
			if (gate659.probe == 6) gate659 = gate659.observe(GeneralMethods.isRegionProtectedFromBuild(this, support.getLocation()));
			if (gate659.accept()) {
				remove();
				return;
			}
			final Material m = support.getType();
			// Keep the support locked during the optional movement trap without resetting its block data.
			trapFloor = new TempBlock(support, support.getBlockData(), this);
			var gate660 = BloodGate.EarthGrab_trap_gate4.observe(isRemoved());
			if (gate660.probe == 2) gate660 = gate660.observe(trapFloor.isExposed());
			if (gate660.accept()) {
				EarthLayers.retire(trapFloor);
				remove();
				return;
			}
			final TempArmorStand tas = new TempArmorStand(this.target.getLocation());
			this.trap = tas.getArmorStand();
			if (isRemoved()) { this.trap.remove(); return; }
			// Spawn callbacks can cancel the stand or displace its intended target.
			if (!this.trap.isValid() || !target.isValid() || target.getWorld() != player.getWorld()
					|| trap.getWorld() != target.getWorld() || !trapFloor.isExposed()
					|| !support.equals(loadedBlock(target.getLocation().subtract(0, 1, 0)))) {
				remove();
				return;
			}
			double standHealth = BloodRules.grip_stand_health(trapHP, this.trap.getMaxHealth());
			if (standHealth <= 0) { remove(); return; }
			this.trap.setVisible(false);
			this.trap.setInvulnerable(false);
			this.trap.setSmall(true);
			this.trap.setHelmet(new ItemStack(m));
			this.trap.setHealth(standHealth);
			this.trap.setMetadata("earthgrab:trap", new FixedMetadataValue(ProjectSevenHavens.plugin, this));

			this.mHandler = new MovementHandler(this.target, this);
			this.mHandler.setResetTask(this::remove);
			this.mHandler.stop(Element.EARTH.getColor() + "* Trapped *");
			if (isRemoved()) return;
			trapReleaseTick = BloodRules.grip_release(getCurrentTick(), getConfig().getInt("Abilities.Earth.EarthGrab.TrapDurationTicks", BloodTuning.Read_Earth_EarthGrab_TrapDurationTicks));

			var gate661 = BloodGate.EarthGrab_trap_gate5.observe(this.target instanceof Player);
			if (gate661.probe == 2) gate661 = gate661.observe(this.target instanceof Zombie);
			if (gate661.probe == 3) gate661 = gate661.observe(this.target instanceof Skeleton);
			if (gate661.accept()) {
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

		if (!trap.isValid() || !target.isValid() || trap.getWorld() != target.getWorld()
				|| player.getWorld() != target.getWorld()) {
			remove();
			return;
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

		int state = BloodRules.grip_trap(trap.getLocation().distance(target.getLocation()),
				trappedHP, target.getHealth(), damageThreshold, trapHP, trap.isDead(),
				player.getLocation().distance(target.getLocation()), range,
				GeneralMethods.isSolid(target.getLocation().getBlock().getRelative(BlockFace.DOWN)),
				GeneralMethods.isSolid(target.getLocation().getBlock()), releaseWarned, trapReleaseTick, getCurrentTick(), Math.PI, ring);
		if (state == 0) { remove(); return; }
		if (state == 2) {
			releaseWarned = true;
			Location center = trap.getLocation().add(0, ring[0], 0);
			var gate662 = BloodGate.EarthGrab_trap_gate6.observe(loadedBlock(center) == null);
			if (gate662.probe == 2) gate662 = gate662.observe(GeneralMethods.isRegionProtectedFromBuild(this, center));
			if (gate662.probe == 3) gate662 = gate662.observe(isRemoved());
			if (gate662.accept()) return;
			var dust = trapFloor.getBlock().getBlockData();
			for (int i = 2; i < ring.length; i++) {
				Location point = center.clone().add(ring[1] * Math.cos(ring[i]), 0, ring[1] * Math.sin(ring[i]));
				center.getWorld().spawnParticle(Particle.BLOCK, point, 2, .025, .02, .025, .01, dust);
			}
			if (getConfig().getBoolean("Properties.Earth.PlaySound"))
				center.getWorld().playSound(center, Sound.BLOCK_GRAVEL_BREAK, .65f, .8f);
		}
	}

	private static final java.util.concurrent.ConcurrentMap<Integer, int[]> HARVEST = new java.util.concurrent.ConcurrentHashMap<>();
	private static final java.util.concurrent.ConcurrentMap<Material, Integer> CROPS = new java.util.concurrent.ConcurrentHashMap<>();

	private static int[] disk(int radius) {
		int side = 2 * radius + 1;
		int[] cells = new int[1 + side * side * 6];
		int size = BloodRules.grip_harvest(radius, new int[49], cells);
		return java.util.Arrays.copyOf(cells, size);
	}

	public void drag() {
		var decision427 = BloodGate.EarthGrab_drag_decision1.observe(player.isSneaking());
		if (decision427.probe == 2) decision427 = decision427.observe(GeneralMethods.isRegionProtectedFromBuild(player, player.getLocation()));
		boolean valid = decision427.accept();
		int radius = BloodRules.grip_drag_area(valid, valid && player.isOnGround(), range);
		if (radius < 0) { remove(); return; }
		if (radius == 0) return;
		int[] disk = HARVEST.computeIfAbsent(radius, EarthGrab::disk);
		Location center = player.getLocation();
		for (int p = 1, remaining = disk[0]; p < disk.length && remaining > 0; p += 3) {
			Block crop = loadedBlock(center.clone().add(disk[p], disk[p+1], disk[p+2]));
			var liveBranch303 = BloodGate.EarthGrab_drag_branch1.observe(crop != null);
			if (liveBranch303.probe == 2) liveBranch303 = liveBranch303.observe(harvestCrop(crop));
			if (liveBranch303.accept()) remaining--;
		}

		final int[] probe = new int[2];
		final double reach = BloodRules.finallandscape_pickup(range, probe);
		final List<Entity> ents = GeneralMethods.getEntitiesAroundPoint(this, center, reach);
		if (ents.stream().noneMatch(entity -> !entity.equals(this.player))) {
			this.remove();
			return;
		}
		double[] pull = new double[3];
		for (Entity entity : ents) {
			var gate663 = BloodGate.EarthGrab_drag_gate1.observe(entity instanceof Item);
			if (gate663.probe == 2) gate663 = gate663.observe(entity instanceof Arrow);
			if (gate663.probe == 3) gate663 = gate663.observe(entity.isValid());
			if (gate663.accept()) continue;
			final Location at = entity.getLocation();
			if (at.getWorld() != center.getWorld()) continue;
			if (!com.projectsevenhavens.util.BloodRules.lands_drag(center.getX(), center.getY(), center.getZ(),
					at.getX(), at.getY(), at.getZ(), reach, dragSpeed, pull)) continue;
			final Vector motion = new Vector(pull[0], pull[1], pull[2]);
			final Block ground = loadedBlock(at.clone().subtract(0, probe[0], 0));
			var gate664 = BloodGate.EarthGrab_drag_gate2.observe(ground == null);
			if (gate664.probe == 2) gate664 = gate664.observe(isEarthbendable(ground));
			if (gate664.probe == 3) gate664 = gate664.observe(ground.getType() != Material.FARMLAND);
			if (gate664.probe == 4) gate664 = gate664.observe(GeneralMethods.isRegionProtectedFromBuild(this, ground.getLocation()));
			if (gate664.probe == 5) gate664 = gate664.observe(mayPullAcross(at, motion));
			if (gate664.accept()) continue;

			if (entity instanceof Arrow arrow) {
				// PSH currently recovers embedded, naturally collectible arrows only.
				var liveBranch304 = BloodGate.EarthGrab_drag_branch2.observe(arrow.isInBlock());
				if (liveBranch304.probe == 2) liveBranch304 = liveBranch304.observe(arrow.getPickupStatus() != Arrow.PickupStatus.ALLOWED);
				if (liveBranch304.accept()) continue;
				final ItemStack pickup = arrow.getItem().clone();
				var gate665 = BloodGate.EarthGrab_drag_gate3.observe(pickup.getType().isAir());
				if (gate665.probe == 2) gate665 = gate665.observe(pickup.getAmount() != probe[1]);
				if (gate665.probe == 3) gate665 = gate665.observe(commitDrag());
				if (gate665.accept()) continue;
				final Item drop = at.getWorld().dropItem(at, pickup.clone());
				// Spawn callbacks can veto the drop or alter the original. Never retire the arrow first.
				var liveBranch305 = BloodGate.EarthGrab_drag_branch3.observe(ownsCastBinding());
				if (liveBranch305.probe == 2) liveBranch305 = liveBranch305.observe(drop.isValid());
				if (liveBranch305.probe == 3) liveBranch305 = liveBranch305.observe(arrow.isValid());
				if (liveBranch305.probe == 4) liveBranch305 = liveBranch305.observe(arrow.isInBlock());
				if (liveBranch305.probe == 5) liveBranch305 = liveBranch305.observe(arrow.getPickupStatus() != Arrow.PickupStatus.ALLOWED);
				if (liveBranch305.probe == 6) liveBranch305 = liveBranch305.observe(pickup.equals(arrow.getItem()));
				if (liveBranch305.probe == 7) liveBranch305 = liveBranch305.observe(samePoint(at, arrow.getLocation()));
				if (liveBranch305.probe == 8) liveBranch305 = liveBranch305.observe(samePoint(at, drop.getLocation()));
				if (liveBranch305.probe == 9) liveBranch305 = liveBranch305.observe(pickup.equals(drop.getItemStack()));
				if (liveBranch305.probe == 10) liveBranch305 = liveBranch305.observe(mayPullAcross(at, motion));
				if (liveBranch305.accept()) {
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
		var policy = BloodGate.EarthGrab_samePoint;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> a.getWorld() == b.getWorld();
		        case 2 -> a.getX() == b.getX();
		        case 3 -> a.getY() == b.getY();
		        case 4 -> a.getZ() == b.getZ();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean mayPullAcross(Location at, Vector motion) {
		double[] path = new double[17 * 3];
		for (long step = 0;;) {
			int end = com.projectsevenhavens.util.BloodRules.lands_sweep(2, at.getX(), at.getY(), at.getZ(),
					motion.getX(), motion.getY(), motion.getZ(), step, path);
			if (end < 0) return false;
			for (int p = 0; p < end; p += 3) {
				Location sample = at.clone();
				sample.setX(path[p]);
				sample.setY(path[p+1]);
				sample.setZ(path[p+2]);
				var gate666 = BloodGate.EarthGrab_mayPullAcross_gate1.observe(loadedBlock(sample) == null);
				if (gate666.probe == 2) gate666 = gate666.observe(sample.getWorld().getWorldBorder().isInside(sample));
				if (gate666.probe == 3) gate666 = gate666.observe(GeneralMethods.isRegionProtectedFromBuild(this, sample));
				if (gate666.accept()) return false;
			}
			if (end < path.length) break;
			step += end / 3;
		}
		return ownsCastBinding();
	}

	private boolean harvestCrop(Block crop) {
		final var before = crop.getBlockData();
		int kind = CROPS.computeIfAbsent(before.getMaterial(), m -> BloodRules.grip_crop(m.name().chars().toArray()));
		boolean mature = kind == 1 || kind == 2 && before instanceof Ageable age && age.getAge() == age.getMaximumAge();
		var gate667 = BloodGate.EarthGrab_harvestCrop_gate1.observe(mature);
		if (gate667.probe == 2) gate667 = gate667.observe(ownsCastBinding());
		if (gate667.probe == 3) gate667 = gate667.observe(TempBlock.isTempBlock(crop));
		if (gate667.probe == 4) gate667 = gate667.observe(GeneralMethods.isRegionProtectedFromBuild(this, crop.getLocation()));
		if (gate667.accept()) return false;
		final var event = new org.bukkit.event.block.BlockBreakEvent(crop, player);
		org.bukkit.Bukkit.getPluginManager().callEvent(event);
		var gate668 = BloodGate.EarthGrab_harvestCrop_gate2.observe(event.isCancelled());
		if (gate668.probe == 2) gate668 = gate668.observe(loadedBlock(crop.getLocation()) == null);
		if (gate668.probe == 3) gate668 = gate668.observe(before.equals(crop.getBlockData()));
		if (gate668.probe == 4) gate668 = gate668.observe(TempBlock.isTempBlock(crop));
		if (gate668.probe == 5) gate668 = gate668.observe(GeneralMethods.isRegionProtectedFromBuild(this, crop.getLocation()));
		if (gate668.probe == 6) gate668 = gate668.observe(commitDrag());
		if (gate668.accept()) return false;
		if (event.isDropItems()) return crop.breakNaturally();
		crop.setType(Material.AIR);
		return true;
	}

	private boolean commitDrag() {
		int action = BloodRules.grip_commit(ownsCastBinding(), committed);
		if (action != 0) return action > 0;
		committed = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		return committed;
	}

	public void damageTrap() {
		double[] health = new double[1];
		if (BloodRules.grip_damage(System.currentTimeMillis(), lastHit, interval, trapHP, health)) {
			trapHP = health[0];
			this.lastHit = System.currentTimeMillis();
			this.target.getWorld().spawnParticle(Particle.BLOCK, this.target.getLocation().clone().add(0, 1, 0), 7, 0.06, 0.3, 0.06, 0, this.target.getLocation().getBlock().getRelative(BlockFace.DOWN).getBlockData(), true);
			playEarthbendingSound(this.target.getLocation());
		}
	}

	@Override
	public void remove() {
		var gate669 = BloodGate.EarthGrab_remove_gate1.observe(closing);
		if (gate669.probe == 2) gate669 = gate669.observe(isRemoved());
		if (gate669.accept()) return;
		closing = true;
		super.remove();
		if (trapFloor != null) EarthLayers.retire(trapFloor);
		long plan = BloodRules.starpush_release(mode == GrabMode.TRAP);
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> { if (mHandler != null) mHandler.reset(); }
				case 2 -> { if (trap != null) trap.remove(); }
				case 3 -> {
					var effectGate104 = BloodGate.EarthGrab_remove_effect1.observe(armor != null);
					if (effectGate104.probe == 2) effectGate104 = effectGate104.observe(TempArmor.getTempArmorList(target).contains(armor));
					if (effectGate104.accept()) armor.revert();
				}
				case 4 -> { if (committed) bPlayer.addCooldown(this); }
			}
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthGrab.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthGrab.isHarmlessAbility;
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
