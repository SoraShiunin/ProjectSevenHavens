package com.projectsevenhavens.earthbending.metal;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.BeifongAssault;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.MetalAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempArmor;

public class MetalClips extends MetalAbility {

	private static final org.bukkit.NamespacedKey PENDING_IRON = org.bukkit.NamespacedKey.fromString("projectsevenhavens:pending_clips");
	private static final Map<Entity, Integer> ENTITY_CLIPS_COUNT = new ConcurrentHashMap<>();
	private static final Map<Entity, MetalClips> TARGET_TO_ABILITY = new ConcurrentHashMap<>();
	private static final Material[] METAL_ITEMS = { Material.IRON_INGOT, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, Material.IRON_BLOCK, Material.IRON_AXE, Material.IRON_PICKAXE, Material.IRON_SWORD, Material.IRON_HOE, Material.IRON_SHOVEL, Material.IRON_DOOR };

	private boolean isBeingWorn;
	private boolean isControlling;
	@Attribute("CanThrow")
	private boolean canThrow;
	private boolean isMagnetized;
	@Attribute("CanUse4Clips")
	private boolean canUse4Clips;
	@Attribute("CanLoot")
	private boolean canLoot;
	private long controlAt = -1;
	private boolean keepWrapTimer;
	private int controlSlot, windup;
	private int metalClipsCount;
	private int abilityType;
	private int armorTime;
	@Attribute("Magnet" + Attribute.RANGE)
	private int magnetRange;
	private long armorStartTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute("Shoot" + Attribute.COOLDOWN)
	private long shootCooldown;
	@Attribute("Shoot" + Attribute.SPEED)
	private double shootSpeed;
	@Attribute("Crush" + Attribute.COOLDOWN)
	private long crushCooldown;
	@Attribute("Magnet" + Attribute.COOLDOWN)
	private long magnetCooldown;
	@Attribute("Magnet" + Attribute.SPEED)
	private double magnetSpeed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute("Crush" + Attribute.DAMAGE)
	private double crushDamage;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	private LivingEntity targetEntity;
	private record Wrap(long expiry, int count, TempArmor armor) {}
	private record Flight(Location last, Vector motion, double remaining) {}
	private final Map<Item, Flight> flights = new java.util.HashMap<>();
	private final java.util.Map<LivingEntity, Wrap> wrapped = new java.util.LinkedHashMap<>();
	private final org.bukkit.World castWorld;
	private int idleTicks;
	private boolean fired;
	private boolean paid;
	private boolean transferring;
	private boolean closing;
	private List<Item> trackedIngots;
	private String actionBarMessage;

	public MetalClips(final Player player, final int abilityType) {
		super(player);
		castWorld = player == null ? null : player.getWorld();
		if (hasAbility(player, MetalClips.class) || getAbilities(MetalClips.class).size() >= 128) {
			return;
		}

		this.abilityType = abilityType;
		this.canLoot = player.hasPermission("bending.ability.MetalClips.loot");
		this.canUse4Clips = player.hasPermission("bending.ability.MetalClips.4clips");
		this.armorTime = getConfig().getInt("Abilities.Earth.MetalClips.Duration");
		this.range = getConfig().getDouble("Abilities.Earth.MetalClips.Range");
		this.cooldown = getConfig().getLong("Abilities.Earth.MetalClips.Cooldown");
		this.shootCooldown = getConfig().getLong("Abilities.Earth.MetalClips.Shoot.Cooldown");
		this.shootSpeed = getConfig().getDouble("Abilities.Earth.MetalClips.Shoot.Speed");
		this.crushCooldown = getConfig().getLong("Abilities.Earth.MetalClips.Crush.Cooldown");
		this.magnetCooldown = getConfig().getLong("Abilities.Earth.MetalClips.Magnet.Cooldown");
		this.magnetRange = getConfig().getInt("Abilities.Earth.MetalClips.Magnet.Range");
		this.magnetSpeed = getConfig().getDouble("Abilities.Earth.MetalClips.Magnet.Speed");
		this.crushDamage = getConfig().getDouble("Abilities.Earth.MetalClips.Crush.Damage");
		this.damage = getConfig().getDouble("Abilities.Earth.MetalClips.Damage");
		this.canThrow = (getConfig().getBoolean("Abilities.Earth.MetalClips.ThrowEnabled") && player.hasPermission("bending.ability.metalclips.throw"));
		this.actionBarMessage = ChatUtil.color(ConfigManager.languageConfig.get().getString("Abilities.Earth.MetalClips.ActionBarMessage", "* MetalClipped *"));
		this.trackedIngots = new ArrayList<>();

		if (abilityType == 0) {
			if (!this.bPlayer.canBend(this)) {
				return;
			}
			if (!player.getInventory().containsAtLeast(new ItemStack(Material.IRON_INGOT), 1)) {
				return;
			}
			} else if (abilityType == 1) {
			if (this.bPlayer.isOnCooldown("MetalClips Magnet")) {
				return;
			}
			this.isMagnetized = true;
		}

		this.start(false);
		if (abilityType == 0 && isStarted() && !isRemoved()) shootMetal();
	}

    private boolean commit() {
        if (!paid) paid = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
        return paid;
    }

	/** Read and change one slot only. Bukkit spawn and velocity callbacks may edit other slots. */
	private record Source(ItemStack before, Supplier<ItemStack> read, Consumer<ItemStack> write) {
		static Source capture(Supplier<ItemStack> read, Consumer<ItemStack> write) {
			ItemStack item = read.get();
			return item == null || item.getType().isAir() || item.getAmount() < 1 ? null
					: new Source(item.clone(), read, write);
		}

		boolean matches(ItemStack expected) {
			ItemStack current = read.get();
			return expected == null ? current == null || current.getType().isAir() : expected.equals(current);
		}
	}

	private static Source storage(Player owner, int index) {
		return Source.capture(() -> owner.getInventory().getItem(index), item -> owner.getInventory().setItem(index, item));
	}

	public void shootMetal() {
		if (transferring || closing || isRemoved() || trackedIngots.size() >= 8 || bPlayer.isOnCooldown("MetalClips Shoot")) return;
		ItemStack plain = new ItemStack(Material.IRON_INGOT);
		int size = player.getInventory().getStorageContents().length;
		for (int index = 0; index < size; index++) {
			Source source = storage(player, index);
			if (source == null || !source.before().isSimilar(plain)) continue;
			Item shot = transfer(player, source, true);
			if (shot != null) {
				trackedIngots.add(shot);
				PhysicalObjects.manage(shot);
				flights.put(shot, new Flight(shot.getLocation(), shot.getVelocity(), Math.clamp(range, 1, 48)));
				fired = true;
				idleTicks = 0;
				bPlayer.addCooldown("MetalClips Shoot", shootCooldown);
			}
			return;
		}
	}

	private boolean launch(Item item) {
		if (!Double.isFinite(shootSpeed) || shootSpeed <= 0 || !Double.isFinite(range) || range <= 0) return false;
		Vector motion = GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(shootSpeed, .1, 4));
		return propel(item, motion);
	}

	private boolean propel(Item item, Vector motion) {
		return GeneralMethods.trySetVelocity(this, item, motion, (affected, velocity) ->
				affected == item && !isRemoved() && item.isValid() && item.getWorld() == castWorld
				&& velocity.lengthSquared() > .0001 && velocity.lengthSquared() <= 16.000001);
	}

	private boolean namedMagnet() {
		ItemStack held = player.getInventory().getItemInMainHand();
		return canLoot && player.hasPermission("bending.ability.MetalClips.loot")
				&& held.getType() == Material.IRON_INGOT && held.hasItemMeta()
				&& "Magnet".equalsIgnoreCase(held.getItemMeta().getDisplayName());
	}

	private static boolean inventoryFenced(LivingEntity owner) {
		return owner instanceof Player && Extraction.hasPending(owner.getUniqueId());
	}

	private boolean mayTransfer(LivingEntity owner, boolean shot) {
		if (inventoryFenced(owner) || closing || isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| !bPlayer.canBendIgnoreCooldowns(this)) return false;
		if (shot) return owner == player && !bPlayer.isOnCooldown("MetalClips Shoot") && trackedIngots.size() < 8;
		return isMagnetized && player.isSneaking() && namedMagnet() && mayControl(owner)
				&& TempArmor.getTempArmorList(owner).isEmpty() && player.hasLineOfSight(owner)
				&& player.getLocation().distanceSquared(owner.getLocation()) <= (double) magnetRange * magnetRange;
	}

	private boolean validDrop(Item item, ItemStack expected, Location at) {
		return !RegionProtection.isRegionProtected(this, at) && !isRemoved() && !closing
				&& item.isValid() && !item.isDead() && item.getWorld() == at.getWorld()
				&& item.getLocation().distanceSquared(at) < .000001 && item.getItemStack().equals(expected);
	}

	private Item transfer(LivingEntity owner, Source source, boolean shot) {
		// A quarantined borrowed piece can outlive its active layer after a restart.
		if (transferring || source == null || !Arrays.asList(METAL_ITEMS).contains(source.before().getType())
				|| TempArmor.isBorrowed(source.before())) return null;
		transferring = true;
		Item item = null;
		boolean attempted = false;
		boolean complete = false;
		ItemStack before = source.before();
		ItemStack remainder = null;
		if (shot && before.getAmount() > 1) {
			remainder = before.clone();
			remainder.setAmount(before.getAmount() - 1);
		}
		try {
			if (!mayTransfer(owner, shot) || !source.matches(before)) return null;
			Location at = shot ? owner.getEyeLocation() : owner.getLocation();
			if (at.getWorld() != castWorld || RegionProtection.isRegionProtected(this, at)) return null;
			ItemStack expected = before.clone();
			if (shot) expected.setAmount(1);
			item = castWorld.dropItem(at, expected.clone(), drop -> {
				if (shot) drop.setPickupDelay(61);
			});
			if (!validDrop(item, expected, at) || shot && !launch(item)) return null;
			boolean alreadyPaid = paid;
			if (!mayTransfer(owner, shot) || !validDrop(item, expected, at) || !source.matches(before) || inventoryFenced(owner)
					|| !commit() || shot && alreadyPaid && !com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot")) return null;
			if (!mayTransfer(owner, shot) || !validDrop(item, expected, at) || !source.matches(before) || inventoryFenced(owner)
					|| owner.getWorld() != castWorld || (shot ? owner.getEyeLocation() : owner.getLocation()).distanceSquared(at) > .000001) return null;
			attempted = true;
			source.write().accept(remainder == null ? null : remainder.clone());
			if (!validDrop(item, expected, at) || !source.matches(remainder)) return null;
			complete = true;
			return item;
		} finally {
			try {
				if (!complete) {
					if (item != null && item.isValid()) item.remove();
					if (attempted && !inventoryFenced(owner) && source.matches(remainder)) source.write().accept(before.clone());
				}
			} finally {
				transferring = false;
			}
		}
	}

	private void lootMetal(LivingEntity owner) {
		if (!(owner instanceof Player || owner instanceof Zombie || owner instanceof Skeleton)
				|| owner.getEquipment() == null || !mayTransfer(owner, false)) return;
		List<Source> slots = new ArrayList<>();
		if (owner instanceof Player victim) {
			int count = victim.getInventory().getStorageContents().length;
			for (int index = 0; index < count; index++) slots.add(storage(victim, index));
		}
		for (EquipmentSlot slot : List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.HAND)) {
			if (slot == EquipmentSlot.HAND && owner instanceof Player) continue;
			slots.add(Source.capture(() -> owner.getEquipment().getItem(slot), value -> owner.getEquipment().setItem(slot, value)));
		}
		for (Source source : slots) {
			if (isRemoved()) return;
			transfer(owner, source, false);
		}
	}

	/** Refresh existing bands without generating an unpaid clip. */
	public void formArmor() {
		Wrap mark = wrapped.get(targetEntity);
		if (mark != null && liveMark(targetEntity)) mark.armor().setArmor(bands(mark.count()));
	}

	private static ItemStack[] bands(int count) {
		ItemStack[] armor = new ItemStack[4];
		if (count >= 1) armor[3] = new ItemStack(Material.IRON_HELMET);
		if (count >= 2) armor[2] = new ItemStack(Material.IRON_CHESTPLATE);
		if (count >= 3) armor[1] = new ItemStack(Material.IRON_LEGGINGS);
		if (count >= 4) armor[0] = new ItemStack(Material.IRON_BOOTS);
		return armor;
	}

	private void attach(LivingEntity victim, Item shot) {
		if (!armorTarget(victim) || !mayControl(victim) || !validShot(shot)) return;
		MetalClips first = TARGET_TO_ABILITY.get(victim);
		if (first != null && BeifongAssault.linked(first, this)) {
			// A second lease would overwrite the first caster's saved equipment. Fuse on the
			// confirmed hit instead. The first lease refunds its stack and this ingot lands.
			Wrap mark = first.wrapped.get(victim);
			Location impact = shot.getLocation();
			if (mark != null && BeifongAssault.catchTarget(first, this, victim, () ->
					first.reachable(victim) && mayControl(victim) && first.wrapped.get(victim) == mark
					&& validShot(shot) && shot.getLocation().equals(impact))) return;
			if (first != this || !validShot(shot) || !mayControl(victim)) return;
		}
		Wrap prior = wrapped.get(victim);
		if (prior == null ? wrapped.size() >= 8 || TempArmor.hasTempArmor(victim) || TARGET_TO_ABILITY.containsKey(victim)
				: !liveMark(victim)) return;

		// One equipment lease owns the original kit for the entire stack. Refresh the
		// tick deadline on every accepted hit, including an already complete stack.
		int previous = prior == null ? 0 : prior.count();
		int count = Math.min(previous + 1, canUse4Clips ? 4 : 3);
		TempArmor lease = prior == null ? new TempArmor(victim, 120_000L, this, bands(count)) : prior.armor();
		if (prior != null && count != previous && !lease.trySetArmor(bands(count))) return;
		if (!mayControl(victim) || !validShot(shot) || wrapped.get(victim) != prior
				|| TempArmor.getVisibleTempArmor(victim) != lease
				|| TARGET_TO_ABILITY.getOrDefault(victim, this) != this) {
			if (prior == null) lease.revert();
			else if (wrapped.get(victim) == prior && TempArmor.getVisibleTempArmor(victim) == lease)
				lease.setArmor(bands(previous));
			return;
		}

		TARGET_TO_ABILITY.put(victim, this);
		ENTITY_CLIPS_COUNT.put(victim, count);
		wrapped.put(victim, new Wrap(getRunningTicks() + durationTicks(), count, lease));
		if (!isControlling && controlAt < 0 || targetEntity == victim) {
			targetEntity = victim;
			metalClipsCount = count;
			isBeingWorn = true;
			armorStartTime = System.currentTimeMillis();
		}
		if (count > previous) shot.remove();
	}

	private int durationTicks() {
		return Math.clamp((int) Math.ceil(armorTime / 50.0), 1, 1200);
	}

    private static boolean armorTarget(LivingEntity victim) {
        if (victim.getEquipment() == null) return false;
        return switch (victim.getType().name()) {
            case "PLAYER", "ZOMBIE", "HUSK", "DROWNED", "ZOMBIE_VILLAGER",
                    "SKELETON", "WITHER_SKELETON", "STRAY", "BOGGED", "MANNEQUIN" -> true;
            default -> false;
        };
    }
	public void resetArmor() {
		if (targetEntity != null) release(targetEntity);
	}

	private void release(LivingEntity victim) {
		Wrap mark = wrapped.remove(victim);
		if (mark == null) return;
		// Equipment and item spawn callbacks may synchronously install another owner's mark.
		if (TARGET_TO_ABILITY.remove(victim, this)) ENTITY_CLIPS_COUNT.remove(victim);
		if (targetEntity == victim) {
			controlAt = -1;
			targetEntity = null;
			metalClipsCount = 0;
			isBeingWorn = false;
			isControlling = false;
		}
		mark.armor().revert();
		if (mark.count() > 0) dropIngots(victim.getLocation(), mark.count());
	}

	public boolean fullyWrapped() {
		return targetEntity != null && metalClipsCount >= requiredClips();
	}

	private int requiredClips() {
		return Math.clamp(getConfig().getInt("Abilities.Earth.MetalClips.ClipsRequired", 4), 1, canUse4Clips ? 4 : 3);
	}

	private double controlRange() {
		return Math.clamp(getConfig().getDouble("Abilities.Earth.MetalClips.ControlRange", 20), 0, 48);
	}

	private boolean liveMark(LivingEntity victim) {
		Wrap mark = wrapped.get(victim);
		return mark != null && TARGET_TO_ABILITY.get(victim) == this && mayControl(victim)
				&& mark.expiry() > getRunningTicks() && mark == wrapped.get(victim)
				&& victim.getLocation().distanceSquared(player.getLocation()) <= Math.pow(controlRange() + 2, 2)
				&& TempArmor.getVisibleTempArmor(victim) == mark.armor();
	}

	public void selectForControl() {
		if (controlAt >= 0 || isControlling || isRemoved()) return;
		var eye = GeneralMethods.getBendingEye(player);
		var contact = player.getWorld().rayTraceEntities(eye, eye.getDirection(), controlRange(),
				.12, entity -> entity instanceof LivingEntity living && ENTITY_CLIPS_COUNT.getOrDefault(entity, 0) >= requiredClips()
						&& reachable(living));
		if (contact != null && contact.getHitEntity() instanceof LivingEntity victim) {
			targetEntity = victim;
			metalClipsCount = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
			controlSlot = player.getInventory().getHeldItemSlot();
			windup = Math.clamp(getConfig().getInt("Abilities.Earth.MetalClips.ControlWindupTicks", 6), 0, 60);
			isMagnetized = false;
			isControlling = windup == 0;
			if (!isControlling) {
				controlAt = getRunningTicks() + windup;
				if (getConfig().getBoolean("Properties.Earth.PlaySound"))
					castWorld.playSound(victim.getLocation(), org.bukkit.Sound.BLOCK_CHAIN_PLACE, .6f, 1.65f);
				warnControl(windup);
			}
		} else isMagnetized = !bPlayer.isOnCooldown("MetalClips Magnet");
	}

	private boolean reachable(LivingEntity victim) {
		if (!liveMark(victim) || !player.canSee(victim) || victim.isInvisible()
				|| victim.getLocation().distanceSquared(player.getLocation()) > Math.pow(controlRange(), 2)) return false;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector line = victim.getBoundingBox().getCenter().subtract(eye.toVector());
		return canPullAlong(eye, line) && player.hasLineOfSight(victim);
	}

	private void warnControl(long remaining) {
		Location center = targetEntity.getBoundingBox().getCenter().toLocation(castWorld);
		double radius = targetEntity.getWidth() * .5 + .08 + .48 * remaining / windup;
		for (int i = 0; i < 8; i++) {
			double angle = i * Math.TAU / 8 + remaining * .25;
			Location at = center.clone().add(radius * Math.cos(angle), 0, radius * Math.sin(angle));
			if (com.projectsevenhavens.interaction.CastChecks.permitted(this, at))
				castWorld.spawnParticle(org.bukkit.Particle.ELECTRIC_SPARK, at, 1, 0, 0, 0, 0);
		}
	}

	public void cancelWindup(int slot) {
		if (slot == controlSlot && controlAt >= 0) {
			controlAt = -1;
			keepWrapTimer = true;
		}
	}

	public void launch() {
		if (controlAt >= 0 || !canThrow || !fullyWrapped() || !liveMark(targetEntity) || !bPlayer.canBendIgnoreCooldowns(this)) return;
		double strength = Math.clamp(getConfig().getDouble("Abilities.Earth.MetalClips.ThrowStrength", 1), 0, 3);
		moveMark(targetEntity, GeneralMethods.getBendingEye(player).getDirection().multiply(strength));
	}

	public void releaseControl() {
		controlAt = -1;
		if (isRemoved() || !isControlling) return;
		isControlling = false;
		launch();
	}

	private void moveMark(LivingEntity victim, Vector motion) {
		if (!Double.isFinite(motion.lengthSquared()) || motion.lengthSquared() < .0001) return;
		double limit = motion.lengthSquared();
		GeneralMethods.trySetVelocity(this, victim, motion, (affected, velocity) ->
				affected == victim && targetEntity == victim && !isRemoved() && liveMark(victim)
				&& velocity.lengthSquared() <= limit + .000001
				&& Double.isFinite(velocity.lengthSquared()) && velocity.lengthSquared() >= .0001
				&& canPullAlong(victim.getLocation().add(0, victim.getHeight() / 2, 0), velocity));
	}

	public void crush() {
		LivingEntity victim = targetEntity;
		if (!isControlling || !player.isSneaking() || !fullyWrapped() || !liveMark(victim)
				|| !bPlayer.canBendIgnoreCooldowns(this) || bPlayer.isOnCooldown("MetalClips Crush")) return;
		if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Crush")) return;
		bPlayer.addCooldown("MetalClips Crush", crushCooldown);
		if (!isControlling || targetEntity != victim || !liveMark(victim)) return;
		idleTicks = 0;
		DamageHandler.damageEntity(victim, player, crushDamage, this);
	}

	private boolean mayControl(LivingEntity victim) {
		if (closing || isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| victim == null || victim.equals(player) || victim.getWorld() != castWorld || !victim.isValid()
				|| victim.isDead() || victim.hasMetadata("BendingImmunity") || victim.hasMetadata("BendingMovementImmunity")
				|| RegionProtection.isRegionProtected(this, victim.getLocation())) return false;
		if (victim.isInvulnerable() || victim instanceof Player target && (!target.isOnline() || !player.canSee(target)
				|| target.getGameMode() == org.bukkit.GameMode.CREATIVE || target.getGameMode() == org.bukkit.GameMode.SPECTATOR
				|| !player.getWorld().getPVP() || Commands.invincible.contains(victim.getName()))) return false;
		return !BendingBoardManager.isTeammate(player, victim) && !isRemoved() && victim.getWorld() == castWorld
				&& player.getWorld() == castWorld && victim.isValid() && !victim.isDead();
	}

	private void attractLooseIngots(final boolean extendedMagnet) {
		int radius = Math.clamp(this.magnetRange, 0, 32);
		double speed = Math.min(2, this.magnetSpeed);
		if (radius == 0 || !Double.isFinite(speed) || speed <= 0) return;

		final Location destination = this.player.getLocation().add(0, .6, 0);
		final Set<Item> inFlight = new HashSet<>();
		for (MetalClips cast : getAbilities(MetalClips.class)) inFlight.addAll(cast.trackedIngots);
		final var bendableEntity = GeneralMethods.getEntityFilter();
		int checked = 0;
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(destination, radius, candidate ->
				candidate instanceof Item && bendableEntity.test(candidate))) {
			if (!(entity instanceof Item ingot) || inFlight.contains(ingot)) continue;
			Material material = ingot.getItemStack().getType();
			if (material != Material.IRON_INGOT && !(extendedMagnet && Arrays.asList(METAL_ITEMS).contains(material))) continue;
			Location from = ingot.getLocation();
			if (from.getWorld() != destination.getWorld()) continue;
			Vector delta = destination.toVector().subtract(from.toVector());
			double distanceSquared = delta.lengthSquared();
			if (distanceSquared > radius * radius || distanceSquared < 1e-8) continue;
			if (++checked > 128) break;
			if (!this.canPullAlong(from, delta) || !this.commit()) continue;
			double distance = Math.sqrt(distanceSquared);
			GeneralMethods.trySetVelocity(this, ingot, delta.multiply(Math.min(speed / distance, 1)),
					(affected, velocity) -> affected == ingot && !isRemoved() && ingot.isValid() && ingot.getWorld() == castWorld
							&& velocity.lengthSquared() <= speed * speed + .000001 && canPullAlong(ingot.getLocation(), velocity));
		}
	}

	private boolean canPullAlong(final Location from, final Vector delta) {
		var world = from.getWorld();
		if (isRemoved() || world == null || world != castWorld || world != this.player.getWorld()) return false;
		double distance = delta.length();
		if (!Double.isFinite(distance) || distance < .00001 || distance > 64) return false;
		int steps = Math.max(1, (int) Math.ceil(distance / .2));
		final Location at = from.clone();
		for (int i = 0; i <= steps; i++) {
			double fraction = (double) i / steps;
			at.setX(from.getX() + delta.getX() * fraction);
			at.setY(from.getY() + delta.getY() * fraction);
			at.setZ(from.getZ() + delta.getZ() * fraction);
			if (at.getY() - .1 < world.getMinHeight() || at.getY() + .1 >= world.getMaxHeight()) return false;
			int minX = Location.locToBlock(at.getX() - .1) >> 4;
			int maxX = Location.locToBlock(at.getX() + .1) >> 4;
			int minZ = Location.locToBlock(at.getZ() - .1) >> 4;
			int maxZ = Location.locToBlock(at.getZ() + .1) >> 4;
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) if (!world.isChunkLoaded(x, z)) return false;
			}
			if (!world.getWorldBorder().isInside(at) || RegionProtection.isRegionProtected(this, at) || !at.getBlock().isPassable()) return false;
		}
		return world.rayTraceBlocks(from, delta.clone().normalize(), distance, FluidCollisionMode.NEVER, true) == null;
	}

	@Override
	public void progress() {
		boolean selected = "MetalClips".equalsIgnoreCase(bPlayer.getBoundAbilityName());
		if (player.getWorld() != castWorld || getRunningTicks() > 2400
				|| !(selected ? bPlayer.canBendIgnoreCooldowns(this)
						: keepWrapTimer && bPlayer.canBendIgnoreBindsCooldowns(this))) {
			this.remove();
			return;
		}

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) {
			if (!liveMark(victim)) release(victim);
			if (isRemoved()) return;
		}
		if (!selected) {
			// A cancelled lock leaves the paid wraps on their original clocks. It grants no off-slot controls.
			flights.clear();
			trackedIngots.forEach(PhysicalObjects::release);
			trackedIngots.clear();
			if (wrapped.isEmpty()) remove();
			return;
		}
		keepWrapTimer = false;
		if (!player.isSneaking()) {
			releaseControl();
			if (isMagnetized && wrapped.isEmpty() && trackedIngots.isEmpty()) { remove(); return; }
			isMagnetized = false;
		} else if (controlAt >= 0) {
			// Only the next accepted Sneak press can start a new acquisition.
			if (player.getInventory().getHeldItemSlot() != controlSlot || !fullyWrapped() || !reachable(targetEntity)) {
				controlAt = -1;
			} else if (controlAt >= 0 && getRunningTicks() >= controlAt) {
				controlAt = -1;
				isControlling = true;
			} else if (controlAt >= 0) warnControl(controlAt - getRunningTicks());
		}
		if (wrapped.isEmpty() && trackedIngots.isEmpty() && !player.isSneaking()
				&& ++idleTicks > Math.max(20, durationTicks())) { remove(); return; }
		if (this.isMagnetized) {
			boolean extended = namedMagnet();
			attractLooseIngots(extended);
			if (isRemoved()) return;
			if (extended && magnetRange > 0) {
				for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, player.getLocation(), magnetRange)) {
					if (isRemoved() || !namedMagnet()) return;
					if (entity instanceof LivingEntity living) lootMetal(living);
				}
			}
		}

		LivingEntity controlled = targetEntity;
		if (isControlling && player.isSneaking() && fullyWrapped() && liveMark(controlled) && player.hasLineOfSight(controlled)
				&& com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "ControlTick")) {
			Location eye = GeneralMethods.getBendingEye(player);
			Location center = controlled.getLocation().add(0, controlled.getHeight() / 2, 0);
			double speed = Math.clamp(getConfig().getDouble("Abilities.Earth.MetalClips.ControlSpeed", .6), 0, 2);
			Location aim = eye.clone().add(eye.getDirection().multiply(Math.min(6, controlRange())));
			Vector motion = aim.toVector().subtract(center.toVector());
			if (motion.lengthSquared() > .001 && canPullAlong(center, motion)) {
				if (motion.lengthSquared() > speed * speed) motion.normalize().multiply(speed);
				moveMark(controlled, motion);
			}
			if (isControlling && targetEntity == controlled && liveMark(controlled)) {
				if (metalClipsCount >= 3) controlled.setFallDistance(0);
				if (controlled instanceof Player victim && !actionBarMessage.isEmpty())
					ChatUtil.sendActionBar(Element.METAL.getColor() + actionBarMessage, victim);
			}
		}

		for (Item item : new ArrayList<>(trackedIngots)) {
			if (isRemoved()) return;
			Flight flight = flights.remove(item);
			if (flight == null) continue;
			try {
				tickShot(item, flight);
			} finally {
				if (!flights.containsKey(item)) {
					PhysicalObjects.release(item);
					trackedIngots.remove(item);
				}
			}
		}
	}

	/** Sweep the actual flight from the previous tick, stopping at the first contact.
	 * A miss or veto leaves the original paid ingot in the world. */
	private void tickShot(Item shot, Flight flight) {
		if (!validShot(shot)) return;
		Location from = flight.last();
		Location to = shot.getLocation();
		Vector travel = to.toVector().subtract(from.toVector());
		double distance = travel.length();
		if (!Double.isFinite(distance) || distance > 4.1) return;
		if (distance < .00001) {
			if (!shot.isOnGround() && shot.getTicksLived() < 3) flights.put(shot, flight);
			return;
		}
		double reach = Math.min(flight.remaining(), distance);
		travel.multiply(reach / distance);
		if (!canPullAlong(from, travel)) return;
		var contact = castWorld.rayTraceEntities(from, travel, reach, .25, candidate ->
				candidate instanceof LivingEntity victim && mayControl(victim)
				&& (TARGET_TO_ABILITY.getOrDefault(victim, this) == this
					|| BeifongAssault.linked(TARGET_TO_ABILITY.get(victim), this)));
		Vector segment = contact == null ? travel : contact.getHitPosition().clone().subtract(from.toVector());
		if (reactAlong(from, segment) || !validShot(shot)) return;
		if (contact != null && contact.getHitEntity() instanceof LivingEntity victim) {
			Vector center = victim.getBoundingBox().getCenter().subtract(from.toVector());
			if (center.lengthSquared() > .0001 && !canPullAlong(from, center)) return;
			if (!mayControl(victim) || !validShot(shot) || !shot.getLocation().equals(to)) return;
			if (DamageHandler.damageEntityConfirmed(victim, damage, this) && validShot(shot)
					&& shot.getLocation().equals(to) && victim.getWorld() == castWorld
					&& victim.getBoundingBox().expand(.251).contains(contact.getHitPosition())
					&& canPullAlong(from, travel)) attach(victim, shot);
			return;
		}
		if (shot.isOnGround() || distance >= flight.remaining() || !validShot(shot)) return;
		// Reapply the accepted direction without disabling gravity on a recoverable item.
		if (propel(shot, flight.motion().clone()) && validShot(shot) && shot.getLocation().equals(to))
			flights.put(shot, new Flight(to, shot.getVelocity(), flight.remaining() - distance));
	}

	private boolean validShot(Item item) {
		return !isRemoved() && !closing && item.isValid() && !item.isDead() && item.getWorld() == castWorld
				&& player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& trackedIngots.contains(item) && item.getItemStack().equals(new ItemStack(Material.IRON_INGOT));
	}

	public void dropIngots(final Location loc) {
		this.dropIngots(loc, this.metalClipsCount == 0 ? 1 : this.metalClipsCount);
	}

	public void dropIngots(final Location loc, final int amount) {
		if (amount <= 0) return;
		ItemStack refund = new ItemStack(Material.IRON_INGOT, amount);
		if (loc.getWorld() == castWorld && castWorld.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)
				&& loc.getY() >= castWorld.getMinHeight() && loc.getY() < castWorld.getMaxHeight()
				&& !RegionProtection.isRegionProtected(this, loc)) {
			Item returned = castWorld.dropItem(loc, refund.clone(), item -> item.setPickupDelay(61));
			if (returned.isValid() && !returned.isDead()) return;
		}
		// Pair the balance with the player's saved inventory. Do not retry a vetoed world drop.
		var owner = org.bukkit.Bukkit.getPlayer(player.getUniqueId());
		if (owner == null) owner = player;
		var data = owner.getPersistentDataContainer();
		var number = org.bukkit.persistence.PersistentDataType.LONG;
		long due = Math.max(0, data.getOrDefault(PENDING_IRON, number, 0L));
		data.set(PENDING_IRON, number, Math.min(due, Long.MAX_VALUE - amount) + amount);
		returnPendingIron(owner);
	}

	/** Retry at most one stack per second, including after death, reconnect or reload. */
	public static void returnPendingIron(Player owner) {
		if (!owner.isOnline() || owner.isDead() || owner.getGameMode() == org.bukkit.GameMode.SPECTATOR
				|| inventoryFenced(owner)) return;
		var data = owner.getPersistentDataContainer();
		var number = org.bukkit.persistence.PersistentDataType.LONG;
		long due = data.getOrDefault(PENDING_IRON, number, 0L);
		if (due <= 0) return;
		int attempt = (int) Math.min(due, Material.IRON_INGOT.getMaxStackSize());
		var remainder = owner.getInventory().addItem(new ItemStack(Material.IRON_INGOT, attempt));
		int delivered = attempt - remainder.values().stream().mapToInt(ItemStack::getAmount).sum();
		if (delivered <= 0) return;
		if (due == delivered) data.remove(PENDING_IRON);
		else data.set(PENDING_IRON, number, due - delivered);
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
		closing = true;
		super.remove();

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) release(victim);
		if (paid && isMagnetized && !fired) bPlayer.addCooldown("MetalClips Magnet", magnetCooldown);
		else if (paid) bPlayer.addCooldown(this);
		flights.clear();
		trackedIngots.forEach(PhysicalObjects::release);
		this.trackedIngots.clear();
		this.metalClipsCount = 0;

		this.targetEntity = null;
	}

	/** Includes partial wraps for inventory guards, death and disconnect cleanup. */
	public static boolean isControlled(final LivingEntity player) {
		return TARGET_TO_ABILITY.containsKey(player);
	}

	/** A single iron band does not prevent the wearer from bending. */
	public static boolean isActivelyControlled(final LivingEntity victim) {
		MetalClips cast = TARGET_TO_ABILITY.get(victim);
		if (cast == null || cast.closing || cast.isRemoved() || cast.targetEntity != victim
				|| !cast.isControlling || !cast.player.isSneaking() || !cast.fullyWrapped()) return false;
		Wrap mark = cast.wrapped.get(victim);
		return mark != null && mark.expiry() > cast.getRunningTicks()
				&& TempArmor.getVisibleTempArmor(victim) == mark.armor();
	}

	public static boolean isControllingEntity(final Player player) {
		final MetalClips clips = getAbility(player, MetalClips.class);
		return clips != null && player.isSneaking() && clips.isControlling && clips.targetEntity != null;
	}

	public static Map<Entity, Integer> getEntityClipsCount() {
		return ENTITY_CLIPS_COUNT;
	}

	public static Map<Entity, MetalClips> getTargetToAbility() {
		return TARGET_TO_ABILITY;
	}

	public static boolean removeControlledEnitity(final LivingEntity entity) {
		if (entity == null) {
			return false;
		}
		for (final MetalClips metalclips : CoreAbility.getAbilities(MetalClips.class)) {
			if (metalclips.wrapped.containsKey(entity)) {
				metalclips.release(entity);
				return true;
			}
		}
		return false;
	}

	@Override
	public String getName() {
		return "MetalClips";
	}

	@Override
	public Location getLocation() {
		if (this.targetEntity != null) {
			return this.targetEntity.getLocation();
		} else if (this.player != null) {
			return this.player.getLocation();
		}
		return null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public long getShootCooldown() {
		return this.shootCooldown;
	}

	public long getCrushCooldown() {
		return this.crushCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public boolean isBeingWorn() {
		return this.isBeingWorn;
	}

	public void setBeingWorn(final boolean isBeingWorn) {
		this.isBeingWorn = isBeingWorn;
	}

	public boolean isControlling() {
		return this.isControlling;
	}

	public void setControlling(final boolean isControlling) {
		this.isControlling = isControlling;
	}

	public boolean isCanThrow() {
		return this.canThrow;
	}

	public void setCanThrow(final boolean canThrow) {
		this.canThrow = canThrow;
	}

	public boolean isMagnetized() {
		return this.isMagnetized;
	}

	public void setMagnetized(final boolean isMagnetized) {
		this.isMagnetized = isMagnetized;
	}

	public boolean isCanUse4Clips() {
		return this.canUse4Clips;
	}

	public void setCanUse4Clips(final boolean canUse4Clips) {
		this.canUse4Clips = canUse4Clips;
	}

	public boolean isCanLoot() {
		return this.canLoot;
	}

	public void setCanLoot(final boolean canLoot) {
		this.canLoot = canLoot;
	}

	public int getMetalClipsCount() {
		return this.metalClipsCount;
	}

	public void setMetalClipsCount(final int metalClipsCount) {
		this.metalClipsCount = metalClipsCount;
	}

	public int getAbilityType() {
		return this.abilityType;
	}

	public void setAbilityType(final int abilityType) {
		this.abilityType = abilityType;
	}

	public int getArmorTime() {
		return this.armorTime;
	}

	public void setArmorTime(final int armorTime) {
		this.armorTime = armorTime;
	}

	public double getCrushDamage() {
		return this.crushDamage;
	}

	public void setCrushDamage(final double crushDamage) {
		this.crushDamage = crushDamage;
	}

	public int getMagnetRange() {
		return this.magnetRange;
	}

	public void setMagnetRange(final int magnetRange) {
		this.magnetRange = magnetRange;
	}

	public long getArmorStartTime() {
		return this.armorStartTime;
	}

	public void setArmorStartTime(final long armorStartTime) {
		this.armorStartTime = armorStartTime;
	}

	public double getMagnetSpeed() {
		return this.magnetSpeed;
	}

	public void setMagnetSpeed(final double magnetSpeed) {
		this.magnetSpeed = magnetSpeed;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public LivingEntity getTargetEntity() {
		return this.targetEntity;
	}

	public void setTargetEntity(final LivingEntity targetEntity) {
		this.targetEntity = targetEntity;
	}

	public List<Item> getTrackedIngots() {
		return this.trackedIngots;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return trackedIngots.isEmpty() ? ElementalPart.NONE : ElementalPart.METAL_SHOT;
    }
}
