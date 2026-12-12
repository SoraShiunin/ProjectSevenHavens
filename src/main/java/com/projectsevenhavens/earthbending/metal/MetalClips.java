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
import com.projectsevenhavens.region.RegionProtection;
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
	private boolean hasSnuck;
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
	private record Wrap(long expiry, int count) {}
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
				fired = true;
				idleTicks = 0;
				bPlayer.addCooldown("MetalClips Shoot", shootCooldown);
			}
			return;
		}
	}

	private boolean launch(Item item) {
		Entity target = GeneralMethods.getTargetedEntity(player, range, new ArrayList<Entity>());
		Location aim = target == null ? GeneralMethods.getTargetedLocation(player, range) : target.getLocation();
		if (aim == null || aim.getWorld() != castWorld || !Double.isFinite(shootSpeed) || shootSpeed <= 0) return false;
		Vector vector = GeneralMethods.getDirection(player.getLocation(), aim);
		return vector.lengthSquared() > .0001 && GeneralMethods.trySetVelocity(this, item, vector.normalize().multiply(shootSpeed),
				(affected, velocity) -> affected == item && !isRemoved() && item.isValid() && item.getWorld() == castWorld
						&& velocity.lengthSquared() > .0001 && Double.isFinite(velocity.lengthSquared()));
	}

	private boolean namedMagnet() {
		ItemStack held = player.getInventory().getItemInMainHand();
		return canLoot && player.hasPermission("bending.ability.MetalClips.loot")
				&& held.getType() == Material.IRON_INGOT && held.hasItemMeta()
				&& "Magnet".equalsIgnoreCase(held.getItemMeta().getDisplayName());
	}

	private boolean mayTransfer(LivingEntity owner, boolean shot) {
		if (closing || isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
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
		if (transferring || source == null || !Arrays.asList(METAL_ITEMS).contains(source.before().getType())) return null;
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
			Location at = owner.getLocation().add(0, shot ? 1 : 0, 0);
			if (at.getWorld() != castWorld || RegionProtection.isRegionProtected(this, at)) return null;
			ItemStack expected = before.clone();
			if (shot) expected.setAmount(1);
			item = castWorld.dropItem(at, expected.clone(), drop -> {
				if (shot) drop.setPickupDelay(61);
			});
			if (!validDrop(item, expected, at) || shot && !launch(item)) return null;
			if (!mayTransfer(owner, shot) || !validDrop(item, expected, at) || !source.matches(before)
					|| !commit() || shot && fired && !com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot")) return null;
			if (!mayTransfer(owner, shot) || !validDrop(item, expected, at) || !source.matches(before)
					|| owner.getWorld() != castWorld || owner.getLocation().add(0, shot ? 1 : 0, 0).distanceSquared(at) > .000001) return null;
			attempted = true;
			source.write().accept(remainder == null ? null : remainder.clone());
			if (!validDrop(item, expected, at) || !source.matches(remainder)) return null;
			complete = true;
			return item;
		} finally {
			try {
				if (!complete) {
					if (item != null && item.isValid()) item.remove();
					if (attempted && source.matches(remainder)) source.write().accept(before.clone());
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

    public void formArmor() {
        formArmor(null);
    }

    private void formArmor(Item shot) {
        final LivingEntity victim = targetEntity;
        if (victim == null || !armorTarget(victim) || !mayControl(victim) || isRemoved() || targetEntity != victim
                || TARGET_TO_ABILITY.containsKey(victim) && TARGET_TO_ABILITY.get(victim) != this
                || metalClipsCount >= (canUse4Clips ? 4 : 3)) return;
        ItemStack[] armor = new ItemStack[4];
        armor[2] = new ItemStack(Material.IRON_CHESTPLATE);
        if (metalClipsCount >= 1) armor[0] = new ItemStack(Material.IRON_BOOTS);
        if (metalClipsCount >= 2) armor[1] = new ItemStack(Material.IRON_LEGGINGS);
        if (metalClipsCount >= 3) armor[3] = new ItemStack(Material.IRON_HELMET);
        TempArmor layer = new TempArmor(victim, armorTime, this, armor);
        if (isRemoved() || targetEntity != victim || !mayControl(victim)
                || TARGET_TO_ABILITY.containsKey(victim) && TARGET_TO_ABILITY.get(victim) != this
                || shot != null && !validShot(shot)) {
            if (TempArmor.getTempArmorList(victim).contains(layer)) layer.revert();
            return;
        }
        ENTITY_CLIPS_COUNT.put(victim, ++metalClipsCount);
        armorStartTime = System.currentTimeMillis();
        isBeingWorn = true;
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
			targetEntity = null;
			metalClipsCount = 0;
			isBeingWorn = false;
			isControlling = false;
		}
		for (TempArmor armor : TempArmor.getTempArmorList(victim)) {
			if (armor.getAbility() == this && TempArmor.getTempArmorList(victim).contains(armor)) armor.revert();
		}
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
				&& mark.expiry() > System.currentTimeMillis() && mark == wrapped.get(victim)
				&& victim.getLocation().distanceSquared(player.getLocation()) <= Math.pow(controlRange() + 2, 2)
				&& TempArmor.getTempArmorList(victim).stream().anyMatch(armor -> armor.getAbility() == this);
	}

	public void selectForControl() {
		var eye = player.getEyeLocation();
		var contact = player.getWorld().rayTraceEntities(eye, eye.getDirection(), controlRange(),
				.12, entity -> entity instanceof LivingEntity living && ENTITY_CLIPS_COUNT.getOrDefault(entity, 0) >= requiredClips()
						&& liveMark(living) && player.hasLineOfSight(entity));
		if (contact != null && contact.getHitEntity() instanceof LivingEntity victim) {
			targetEntity = victim;
			metalClipsCount = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
			isControlling = mayControl(victim);
		} else isControlling = false;
		isMagnetized = !isControlling && !bPlayer.isOnCooldown("MetalClips Magnet");
	}

	public void launch() {
		if (!canThrow || !fullyWrapped() || !liveMark(targetEntity) || !bPlayer.canBendIgnoreCooldowns(this)) return;
		double strength = Math.clamp(getConfig().getDouble("Abilities.Earth.MetalClips.ThrowStrength", 1), 0, 3);
		moveMark(targetEntity, player.getEyeLocation().getDirection().multiply(strength));
	}

	public void releaseControl() {
		if (isRemoved() || !isControlling) return;
		isControlling = false;
		launch();
	}

	private void moveMark(LivingEntity victim, Vector motion) {
		if (!Double.isFinite(motion.lengthSquared()) || motion.lengthSquared() < .0001) return;
		GeneralMethods.trySetVelocity(this, victim, motion, (affected, velocity) ->
				affected == victim && !isRemoved() && liveMark(victim)
				&& Double.isFinite(velocity.lengthSquared()) && velocity.lengthSquared() >= .0001
				&& canPullAlong(victim.getLocation().add(0, victim.getHeight() / 2, 0), velocity));
	}

	public void crush() {
		if (!isControlling || !fullyWrapped() || !liveMark(targetEntity) || this.bPlayer.isOnCooldown("MetalClips Crush")) {
			return;
		}
		if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Crush")) return;
		this.bPlayer.addCooldown("MetalClips Crush", this.crushCooldown);
		DamageHandler.damageEntity(this.targetEntity, this.player, this.crushDamage, this);
	}

	private boolean mayControl(LivingEntity victim) {
		if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| victim == null || victim.equals(player) || victim.getWorld() != castWorld || !victim.isValid()
				|| victim.isDead() || victim.hasMetadata("BendingImmunity")
				|| RegionProtection.isRegionProtected(this, victim.getLocation())) return false;
		if (victim.isInvulnerable() || victim instanceof Player target && (!target.isOnline() || !player.canSee(target)
				|| target.getGameMode() == org.bukkit.GameMode.CREATIVE || target.getGameMode() == org.bukkit.GameMode.SPECTATOR
				|| !player.getWorld().getPVP() || Commands.invincible.contains(victim.getName()))) return false;
		return !BendingBoardManager.isTeammate(player, victim);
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
		if (player.getWorld() != castWorld || getRunningTicks() > 2400 || !this.bPlayer.canBendIgnoreCooldowns(this) || !"MetalClips".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
			this.remove();
			return;
		}

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) {
			if (!liveMark(victim)) release(victim);
			if (isRemoved()) return;
		}
		if (!player.isSneaking()) {
			releaseControl();
			if (isMagnetized && wrapped.isEmpty() && trackedIngots.isEmpty()) { remove(); return; }
			isMagnetized = false;
		} else if (!isControlling && !wrapped.isEmpty()) selectForControl();
		if (wrapped.isEmpty() && trackedIngots.isEmpty() && !player.isSneaking() && ++idleTicks > Math.max(20, armorTime/50)) { remove(); return; }
		if (this.isMagnetized) {
			boolean extended = namedMagnet();
			attractLooseIngots(extended);
			if (isRemoved()) return;
			if (extended && magnetRange > 0) {
				for (Entity entity : GeneralMethods.getEntitiesAroundPoint(player.getLocation(), magnetRange)) {
					if (isRemoved() || !namedMagnet()) return;
					if (entity instanceof LivingEntity living) lootMetal(living);
				}
			}
		}

		if (isControlling && player.isSneaking() && fullyWrapped() && liveMark(targetEntity) && player.hasLineOfSight(targetEntity) && com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "ControlTick")) {
			Location eye = player.getEyeLocation();
			Location center = targetEntity.getLocation().add(0, targetEntity.getHeight() / 2, 0);
			double speed = Math.clamp(getConfig().getDouble("Abilities.Earth.MetalClips.ControlSpeed", .6), 0, 2);
			Location aim = eye.clone().add(eye.getDirection().multiply(Math.min(6, controlRange())));
			Vector motion = aim.toVector().subtract(center.toVector());
			if (motion.lengthSquared() > .001 && canPullAlong(center, motion)) {
				if (motion.lengthSquared() > speed * speed) motion.normalize().multiply(speed);
				moveMark(targetEntity, motion);
			}
			if (metalClipsCount >= 3 && targetEntity != null) targetEntity.setFallDistance(0);
			if (targetEntity instanceof Player victim && !actionBarMessage.isEmpty()) ChatUtil.sendActionBar(Element.METAL.getColor() + actionBarMessage, victim);
		}

		for (Item ii : new ArrayList<>(trackedIngots)) {
			if (isRemoved()) return;
			if (!validShot(ii)) {
				trackedIngots.remove(ii);
				continue;
			}
			if (ii.getLocation().getBlock().getType().isSolid() || RegionProtection.isRegionProtected(this, ii.getLocation())) {
				trackedIngots.remove(ii);
				continue;
			}
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(ii.getLocation(), 1.8)) {
				if (!(entity instanceof LivingEntity victim) || !mayControl(victim) || !player.hasLineOfSight(victim)
						|| TARGET_TO_ABILITY.containsKey(victim) && TARGET_TO_ABILITY.get(victim) != this) continue;
				trackedIngots.remove(ii);
				if (!DamageHandler.damageEntityConfirmed(victim, damage, this) || isRemoved() || !validShot(ii)
						|| victim.getWorld() != castWorld || victim.getLocation().distanceSquared(ii.getLocation()) > 1.8 * 1.8
						|| !player.hasLineOfSight(victim) || RegionProtection.isRegionProtected(this, ii.getLocation())
						|| !mayControl(victim) || !armorTarget(victim) || wrapped.size() >= 8 && !wrapped.containsKey(victim)
						|| TARGET_TO_ABILITY.containsKey(victim) && TARGET_TO_ABILITY.get(victim) != this) break;
				final LivingEntity previous = targetEntity;
				targetEntity = victim;
				metalClipsCount = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
				int prior = metalClipsCount;
				formArmor(ii);
				if (isRemoved()) return;
				if (targetEntity == victim && metalClipsCount > prior) {
					TARGET_TO_ABILITY.put(victim, this);
					wrapped.put(victim, new Wrap(System.currentTimeMillis() + armorTime, metalClipsCount));
					ii.remove();
				}
				if (isControlling && previous != victim || !wrapped.containsKey(victim)) {
					targetEntity = previous;
					metalClipsCount = previous == null ? 0 : ENTITY_CLIPS_COUNT.getOrDefault(previous, 0);
				}
				break;
			}
		}
	}

	private boolean validShot(Item item) {
		return item.isValid() && !item.isOnGround() && item.getWorld() == castWorld && player.getWorld() == castWorld
				&& item.getItemStack().equals(new ItemStack(Material.IRON_INGOT))
				&& item.getLocation().distanceSquared(player.getLocation()) <= range * range;
	}

	public void dropIngots(final Location loc) {
		this.dropIngots(loc, this.metalClipsCount == 0 ? 1 : this.metalClipsCount);
	}

	public void dropIngots(final Location loc, final int amount) {
		if (amount <= 0) return;
		ItemStack refund = new ItemStack(Material.IRON_INGOT, amount);
		Item returned = loc.getWorld().dropItem(loc, refund.clone(), item -> item.setPickupDelay(61));
		if (returned.isValid() && !returned.isDead()) return;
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
		if (!owner.isOnline() || owner.isDead() || owner.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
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
		if (paid && isMagnetized) bPlayer.addCooldown("MetalClips Magnet", magnetCooldown);
        else if (paid) bPlayer.addCooldown(this);
		this.trackedIngots.clear();
		this.metalClipsCount = 0;

		this.targetEntity = null;
	}

	public static boolean isControlled(final LivingEntity player) {
		return TARGET_TO_ABILITY.containsKey(player);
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

}
