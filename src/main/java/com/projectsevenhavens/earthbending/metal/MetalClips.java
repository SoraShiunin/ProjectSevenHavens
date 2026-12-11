package com.projectsevenhavens.earthbending.metal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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
	private final java.util.Map<LivingEntity, Long> wrapped = new java.util.LinkedHashMap<>();
	private int idleTicks;
	private boolean fired;
    private boolean paid;
	private List<Item> trackedIngots;
	private String actionBarMessage;

	public MetalClips(final Player player, final int abilityType) {
		super(player);
		if (hasAbility(player, MetalClips.class)) {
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

    public void shootMetal() {
		if (this.bPlayer.isOnCooldown("MetalClips Shoot")) {
			return;
		}
		
		final ItemStack is = new ItemStack(Material.IRON_INGOT, 1);

		if (!this.player.getInventory().containsAtLeast(is, 1)) {
			return;
		}

		if (trackedIngots.size() >= 32 || !commit() || fired && !com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot")) return;
		fired = true;
		this.bPlayer.addCooldown("MetalClips Shoot", this.shootCooldown);
		idleTicks = 0;
		final Item item = this.player.getWorld().dropItem(this.player.getLocation().add(0, 1, 0), is, thrown -> thrown.setPickupDelay(61));
		Vector vector;

		final Entity targetedEntity = GeneralMethods.getTargetedEntity(this.player, this.range, new ArrayList<Entity>());
		if (targetedEntity != null) {
			vector = GeneralMethods.getDirection(this.player.getLocation(), targetedEntity.getLocation());
		} else {
			vector = GeneralMethods.getDirection(this.player.getLocation(), GeneralMethods.getTargetedLocation(this.player, this.range));
		}

		GeneralMethods.setVelocity(this, item, vector.normalize().multiply(this.shootSpeed));
		this.trackedIngots.add(item);
		this.player.getInventory().removeItem(is);
	}

    public void formArmor() {
        if (targetEntity == null || !armorTarget(targetEntity) || !mayControl(targetEntity)
                || metalClipsCount >= (canUse4Clips ? 4 : 3)) return;
        ItemStack[] armor = new ItemStack[4];
        armor[2] = new ItemStack(Material.IRON_CHESTPLATE);
        if (metalClipsCount >= 1) armor[0] = new ItemStack(Material.IRON_BOOTS);
        if (metalClipsCount >= 2) armor[1] = new ItemStack(Material.IRON_LEGGINGS);
        if (metalClipsCount >= 3) armor[3] = new ItemStack(Material.IRON_HELMET);
        new TempArmor(targetEntity, armorTime, this, armor);
        ENTITY_CLIPS_COUNT.put(targetEntity, ++metalClipsCount);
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
		if (wrapped.remove(victim) == null) return;
		int count = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
		for (TempArmor armor : new ArrayList<>(TempArmor.getTempArmorList(victim))) {
			if (armor.getAbility() == this) armor.revert();
		}
		if (count > 0) dropIngots(victim.getLocation(), count);
		TARGET_TO_ABILITY.remove(victim, this);
		ENTITY_CLIPS_COUNT.remove(victim);
		if (targetEntity == victim) {
			targetEntity = null;
			metalClipsCount = 0;
			isBeingWorn = false;
			isControlling = false;
		}
	}

	public boolean fullyWrapped() {
		int required = Math.clamp(getConfig().getInt("Abilities.Earth.MetalClips.ClipsRequired", 4), 1, canUse4Clips ? 4 : 3);
		return targetEntity != null && metalClipsCount >= required;
	}

	public void selectForControl() {
		var eye = player.getEyeLocation();
		var contact = player.getWorld().rayTraceEntities(eye, eye.getDirection(), getConfig().getDouble("Abilities.Earth.MetalClips.ControlRange", 20),
				.12, entity -> wrapped.containsKey(entity) && player.hasLineOfSight(entity));
		if (contact != null && contact.getHitEntity() instanceof LivingEntity victim) {
			targetEntity = victim;
			metalClipsCount = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
			isControlling = mayControl(victim);
		} else isControlling = targetEntity != null && mayControl(targetEntity) && player.hasLineOfSight(targetEntity);
		isMagnetized = !isControlling && !bPlayer.isOnCooldown("MetalClips Magnet");
	}

	public void launch() {
		if (!this.canThrow) {
			return;
		}

		if (this.targetEntity == null) {
			return;
		}

		if (!mayControl(targetEntity)) return;
		Vector away = targetEntity.getLocation().toVector().subtract(player.getLocation().toVector());
		if (away.lengthSquared() > .0001) GeneralMethods.setVelocity(this, targetEntity, away.normalize()
				.multiply(metalClipsCount / 2.0 * getConfig().getDouble("Abilities.Earth.MetalClips.ThrowStrength", 1)));
		release(targetEntity);
	}

	public void crush() {
		if (!fullyWrapped() || !mayControl(targetEntity) || this.bPlayer.isOnCooldown("MetalClips Crush")) {
			return;
		}
		if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Crush")) return;
		this.bPlayer.addCooldown("MetalClips Crush", this.crushCooldown);
		DamageHandler.damageEntity(this.targetEntity, this.player, this.crushDamage, this);
	}

	private boolean mayControl(LivingEntity victim) {
		if (victim == null || victim.equals(player) || victim.getWorld() != player.getWorld() || !victim.isValid()
				|| victim.isDead() || victim.hasMetadata("BendingImmunity")
				|| RegionProtection.isRegionProtected(this, victim.getLocation())) return false;
		if (victim instanceof Player && (!player.getWorld().getPVP() || Commands.invincible.contains(victim.getName()))) return false;
		var team = player.getScoreboard().getEntryTeam(player.getName());
		return team == null || !team.hasEntry(victim instanceof Player ? victim.getName() : victim.getUniqueId().toString());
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
			GeneralMethods.setVelocity(this, ingot, delta.multiply(Math.min(speed / distance, 1)));
		}
	}

	private boolean canPullAlong(final Location from, final Vector delta) {
		var world = from.getWorld();
		if (world == null || world != this.player.getWorld()) return false;
		double distance = delta.length();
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
			if (RegionProtection.isRegionProtected(this, at) || !at.getBlock().isPassable()) return false;
		}
		return world.rayTraceBlocks(from, delta.clone().normalize(), distance, FluidCollisionMode.NEVER, true) == null;
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreCooldowns(this) || !"MetalClips".equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
			this.remove();
			return;
		}

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) {
			if (!mayControl(victim)
					|| victim.getLocation().distanceSquared(player.getLocation()) > Math.pow(getConfig().getDouble("Abilities.Earth.MetalClips.ControlRange",20), 2)
					|| System.currentTimeMillis() >= wrapped.get(victim) || TempArmor.getTempArmorList(victim).stream()
                    .noneMatch(armor -> armor.getAbility() == this)) release(victim);
		}
		if (!player.isSneaking()) {
			if (isControlling) launch();
			isControlling = false;
			if (isMagnetized) { remove(); return; }
		}
		if (wrapped.isEmpty() && trackedIngots.isEmpty() && !player.isSneaking() && ++idleTicks > Math.max(20, armorTime/50)) { remove(); return; }
		if (this.isMagnetized) {
			final ItemStack itemInHand = this.player.getInventory().getItemInMainHand();
			final boolean namedMagnet = canLoot && itemInHand.getType() == Material.IRON_INGOT && itemInHand.hasItemMeta()
					&& "Magnet".equalsIgnoreCase(itemInHand.getItemMeta().getDisplayName());
			this.attractLooseIngots(namedMagnet);
			final List<Entity> lootTargets = namedMagnet && this.magnetRange > 0
					? GeneralMethods.getEntitiesAroundPoint(this.player.getLocation(), this.magnetRange) : List.of();
			for (final Entity entity : lootTargets) {
				if (!(entity instanceof LivingEntity living) || RegionProtection.isRegionProtected(this, living.getLocation())
						|| !player.hasLineOfSight(living)) continue;
				final boolean loot = TempArmor.getTempArmorList(living).isEmpty();

				if (entity instanceof Player target && mayControl(target) && loot) {
					final Player targetPlayer = (Player) entity;

					if (targetPlayer.getEntityId() == this.player.getEntityId()) {
						continue;
					}

					final ItemStack[] inventory = targetPlayer.getInventory().getStorageContents();

					for (final ItemStack is : inventory) {
						if (is == null) {
							continue;
						}
						if (is != null && Arrays.asList(METAL_ITEMS).contains(is.getType()) && commit()) {
							targetPlayer.getWorld().dropItem(targetPlayer.getLocation(), is);

							is.setType(Material.AIR);
							is.setAmount(0);
						}
					}

					targetPlayer.getInventory().setStorageContents(inventory);
					final ItemStack[] armor = targetPlayer.getInventory().getArmorContents();

					for (final ItemStack is : armor) {
						if (is != null && Arrays.asList(METAL_ITEMS).contains(is.getType()) && commit()) {
							targetPlayer.getWorld().dropItem(targetPlayer.getLocation(), is);
							is.setType(Material.AIR);
						}
					}

					targetPlayer.getInventory().setArmorContents(armor);

				}

				if ((entity instanceof Zombie || entity instanceof Skeleton) && mayControl((LivingEntity) entity) && loot) {
					final LivingEntity livingEntity = (LivingEntity) entity;

					final ItemStack[] armor = livingEntity.getEquipment().getArmorContents();

					for (final ItemStack istack : armor) {
						if (istack != null && Arrays.asList(METAL_ITEMS).contains(istack.getType()) && commit()) {
							livingEntity.getWorld().dropItem(livingEntity.getLocation(), istack);
							istack.setType(Material.AIR);
						}
					}

					livingEntity.getEquipment().setArmorContents(armor);

					if (Arrays.asList(METAL_ITEMS).contains(livingEntity.getEquipment().getItemInMainHand().getType()) && commit()) {
						livingEntity.getWorld().dropItem(livingEntity.getLocation(), livingEntity.getEquipment().getItemInMainHand());
						livingEntity.getEquipment().setItemInMainHand(new ItemStack(Material.AIR, 1));
					}
				}

			}
		}

		if (isControlling && player.isSneaking() && mayControl(targetEntity) && player.hasLineOfSight(targetEntity) && com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "ControlTick")) {
			Location eye = player.getEyeLocation();
			Location center = targetEntity.getLocation().add(0, targetEntity.getHeight() / 2, 0);
			Location sameRange = eye.clone().add(eye.getDirection().multiply(eye.distance(center)));
			double error = sameRange.distance(center);
			double speed = Math.clamp(getConfig().getDouble("Abilities.Earth.MetalClips.ControlSpeed", .6), 0, 2);
			Location aim = metalClipsCount == 1 ? player.getLocation() : eye.clone().add(eye.getDirection().multiply(10));
			Vector motion = aim.toVector().subtract(center.toVector());
			double stride = metalClipsCount < 3 ? Math.min(speed, .2) : Math.min(speed, .5);
			if (error <= (metalClipsCount == 1 ? .5 : 1.2)) motion.zero();
			else if (motion.lengthSquared() > stride * stride) motion.normalize().multiply(stride);
			if (motion.lengthSquared() > .001 && !RegionProtection.isRegionProtected(this, center.clone().add(motion))
					&& center.getWorld().rayTraceBlocks(center, motion.clone().normalize(), motion.length(), org.bukkit.FluidCollisionMode.NEVER, true) == null)
				GeneralMethods.setVelocity(this, targetEntity, motion);
			if (metalClipsCount >= 3) targetEntity.setFallDistance(0);
			if (targetEntity instanceof Player victim && !actionBarMessage.isEmpty()) ChatUtil.sendActionBar(Element.METAL.getColor() + actionBarMessage, victim);
		}

		final Iterator<Item> it = this.trackedIngots.iterator();
		while (it.hasNext()) {
			final Item ii = it.next();
			if (!ii.isValid() || ii.isOnGround() || ii.getWorld() != player.getWorld() || ii.getLocation().distanceSquared(player.getLocation()) > range * range) {
				it.remove();
				continue;
			}
            if (ii.getLocation().getBlock().getType().isSolid() || RegionProtection.isRegionProtected(this, ii.getLocation())) {
                it.remove();
                continue;
            }
            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(ii.getLocation(), 1.8)) {
                if (!(entity instanceof LivingEntity victim) || !mayControl(victim) || !player.hasLineOfSight(victim)
                        || TARGET_TO_ABILITY.containsKey(victim) && TARGET_TO_ABILITY.get(victim) != this) continue;
                if (!armorTarget(victim)) {
                    DamageHandler.damageEntity(victim, player, damage, this);
                    it.remove();
                    break;
                }
                if (targetEntity != null && targetEntity != victim) release(targetEntity);
                targetEntity = victim;
                metalClipsCount = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
                				int prior = metalClipsCount;
				formArmor();
				if (metalClipsCount > prior) {
					TARGET_TO_ABILITY.put(victim, this);
					wrapped.put(victim, System.currentTimeMillis() + armorTime);
					ii.remove();
				}
				it.remove();
				break;
			}
		}
	}

	public void dropIngots(final Location loc) {
		this.dropIngots(loc, this.metalClipsCount == 0 ? 1 : this.metalClipsCount);
	}

	public void dropIngots(final Location loc, final int amount) {
		final Item i = loc.getWorld().dropItem(loc, new ItemStack(Material.IRON_INGOT, amount));
		i.setPickupDelay(61);
	}

	@Override
	public void remove() {
		super.remove();

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) release(victim);
		if (paid && isMagnetized) bPlayer.addCooldown("MetalClips Magnet", magnetCooldown);
        else if (paid) bPlayer.addCooldown(this);
		this.trackedIngots.clear();
		this.metalClipsCount = 0;

		if (this.targetEntity != null) {
			ENTITY_CLIPS_COUNT.remove(this.targetEntity);
			TARGET_TO_ABILITY.remove(this.targetEntity);
		}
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
