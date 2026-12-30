package com.projectsevenhavens.earthbending.metal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;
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
	private static final int[] NO_OUTPUT = new int[0];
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
		boolean duplicate = hasAbility(player, MetalClips.class);
		int opening = BloodRules.clips_begin(abilityType, duplicate ? 0 : getAbilities(MetalClips.class).size(), duplicate);
		if (opening == CLIPS_OP_STOP) return;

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

		switch (opening) {
			case CLIPS_OP_SHOOT -> {
				var gate1097 = BloodGate.MetalClips_MetalClips_gate1.observe(bPlayer.canBend(this));
				if (gate1097.probe == 2) gate1097 = gate1097.observe(player.getInventory().containsAtLeast(new ItemStack(Material.IRON_INGOT), 1));
				if (gate1097.accept()) return;
			}
			case CLIPS_OP_MAGNET -> {
				if (bPlayer.isOnCooldown("MetalClips Magnet")) return;
				isMagnetized = true;
			}
		}
		start(false);
		var effectGate195 = BloodGate.MetalClips_MetalClips_effect1.observe(opening == CLIPS_OP_SHOOT);
		if (effectGate195.probe == 2) effectGate195 = effectGate195.observe(isStarted());
		if (effectGate195.probe == 3) effectGate195 = effectGate195.observe(isRemoved());
		if (effectGate195.accept()) shootMetal();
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
		var decision614 = BloodGate.MetalClips_shootMetal_decision1.observe(transferring);
		if (decision614.probe == 2) decision614 = decision614.observe(closing);
		if (decision614.probe == 3) decision614 = decision614.observe(isRemoved());
		if (decision614.probe == 4) decision614 = decision614.observe(BloodRules.clips_transfer(true, true, false, trackedIngots.size(), false, false));
		if (decision614.probe == 5) decision614 = decision614.observe(bPlayer.isOnCooldown("MetalClips Shoot"));
		if (decision614.accept()) return;
		ItemStack plain = new ItemStack(Material.IRON_INGOT);
		int size = player.getInventory().getStorageContents().length;
		for (int index = 0; index < size; index++) {
			Source source = storage(player, index);
			var gate1098 = BloodGate.MetalClips_shootMetal_gate1.observe(source == null);
			if (gate1098.probe == 2) gate1098 = gate1098.observe(source.before().isSimilar(plain));
			if (gate1098.accept()) continue;
			Item shot = transfer(player, source, true);
			if (shot != null) {
				trackedIngots.add(shot);
				PhysicalObjects.manage(shot);
				flights.put(shot, new Flight(shot.getLocation(), shot.getVelocity(), BloodRules.bent_range(true, range)));
				fired = true;
				idleTicks = 0;
				bPlayer.addCooldown("MetalClips Shoot", shootCooldown);
			}
			return;
		}
	}

	private boolean launch(Item item) {
		Vector facing = GeneralMethods.getBendingEye(player).getDirection();
		double[] motion = new double[3];
		var decision615 = BloodGate.MetalClips_launch_decision1.observe(BloodRules.melt_launch(true, shootSpeed, range, facing.getX(), facing.getY(), facing.getZ(), motion));
		if (decision615.probe == 2) decision615 = decision615.observe(propel(item, new Vector(motion[0], motion[1], motion[2])));
		return decision615.accept();
	}

	private boolean propel(Item item, Vector motion) {
		return GeneralMethods.trySetVelocity(this, item, motion, (affected, velocity) ->
				affected == item && !isRemoved() && item.isValid() && item.getWorld() == castWorld
				&& BloodRules.clips_velocity(true, velocity.lengthSquared(), 0));
	}

	private boolean namedMagnet() {
		ItemStack held = player.getInventory().getItemInMainHand();
		var decision616 = BloodGate.MetalClips_namedMagnet_decision1.observe(canLoot);
		if (decision616.probe == 2) decision616 = decision616.observe(player.hasPermission("bending.ability.MetalClips.loot"));
		if (decision616.probe == 3) decision616 = decision616.observe(held.getType() == Material.IRON_INGOT);
		if (decision616.probe == 4) decision616 = decision616.observe(held.hasItemMeta());
		if (decision616.probe == 5) decision616 = decision616.observe("Magnet".equalsIgnoreCase(held.getItemMeta().getDisplayName()));
		return decision616.accept();
	}

	private static boolean inventoryFenced(LivingEntity owner) {
		var policy = BloodGate.MetalClips_inventoryFenced;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> owner instanceof Player;
		        case 2 -> Extraction.hasPending(owner.getUniqueId());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean mayTransfer(LivingEntity owner, boolean shot) {
		var gate1099 = BloodGate.MetalClips_mayTransfer_gate1.observe(inventoryFenced(owner));
		if (gate1099.probe == 2) gate1099 = gate1099.observe(closing);
		if (gate1099.probe == 3) gate1099 = gate1099.observe(isRemoved());
		if (gate1099.probe == 4) gate1099 = gate1099.observe(player.isOnline());
		if (gate1099.probe == 5) gate1099 = gate1099.observe(player.isDead());
		if (gate1099.probe == 6) gate1099 = gate1099.observe(player.getWorld() != castWorld);
		if (gate1099.probe == 7) gate1099 = gate1099.observe(bPlayer.canBendIgnoreCooldowns(this));
		if (gate1099.accept()) return false;
		if (!BloodRules.clips_transfer(shot, owner == player, shot && owner == player && bPlayer.isOnCooldown("MetalClips Shoot"),
				shot ? trackedIngots.size() : 0, isMagnetized, !shot && isMagnetized && player.isSneaking())) return false;
		if (shot) return true;
		var decision617 = BloodGate.MetalClips_mayTransfer_decision1.observe(namedMagnet());
		if (decision617.probe == 2) decision617 = decision617.observe(mayControl(owner));
		if (decision617.probe == 3) decision617 = decision617.observe(TempArmor.getTempArmorList(owner).isEmpty());
		if (decision617.probe == 4) decision617 = decision617.observe(player.hasLineOfSight(owner));
		if (decision617.probe == 5) decision617 = decision617.observe(BloodRules.bent_position(1, player.getLocation().distanceSquared(owner.getLocation()), magnetRange));
		return decision617.accept();
	}

	private boolean validDrop(Item item, ItemStack expected, Location at) {
		var decision618 = BloodGate.MetalClips_validDrop_decision1.observe(RegionProtection.isRegionProtected(this, at));
		if (decision618.probe == 2) decision618 = decision618.observe(isRemoved());
		if (decision618.probe == 3) decision618 = decision618.observe(closing);
		if (decision618.probe == 4) decision618 = decision618.observe(item.isValid());
		if (decision618.probe == 5) decision618 = decision618.observe(item.isDead());
		if (decision618.probe == 6) decision618 = decision618.observe(item.getWorld() == at.getWorld());
		if (decision618.probe == 7) decision618 = decision618.observe(BloodRules.bent_position(2, item.getLocation().distanceSquared(at), 0));
		if (decision618.probe == 8) decision618 = decision618.observe(item.getItemStack().equals(expected));
		return decision618.accept();
	}

	private Item transfer(LivingEntity owner, Source source, boolean shot) {
		// A quarantined borrowed piece can outlive its active layer after a restart.
		var liveBranch347 = BloodGate.MetalClips_transfer_branch1.observe(transferring);
		if (liveBranch347.probe == 2) liveBranch347 = liveBranch347.observe(source == null);
		if (liveBranch347.probe == 3) liveBranch347 = liveBranch347.observe(Arrays.asList(METAL_ITEMS).contains(source.before().getType()));
		if (liveBranch347.probe == 4) liveBranch347 = liveBranch347.observe(TempArmor.isBorrowed(source.before()));
		if (liveBranch347.accept()) return null;
		transferring = true;
		Item item = null;
		boolean attempted = false;
		boolean complete = false;
		ItemStack before = source.before();
		ItemStack remainder = null;
		int[] debit = new int[3];
		try {
			if (!BloodRules.clips_payment(shot, before.getAmount(), debit)) return null;
			if (debit[1] > 0) {
				remainder = before.clone();
				remainder.setAmount(debit[1]);
			}
			var gate1100 = BloodGate.MetalClips_transfer_gate1.observe(mayTransfer(owner, shot));
			if (gate1100.probe == 2) gate1100 = gate1100.observe(source.matches(before));
			if (gate1100.accept()) return null;
			Location at = shot ? owner.getEyeLocation() : owner.getLocation();
			var gate1101 = BloodGate.MetalClips_transfer_gate2.observe(at.getWorld() != castWorld);
			if (gate1101.probe == 2) gate1101 = gate1101.observe(RegionProtection.isRegionProtected(this, at));
			if (gate1101.accept()) return null;
			ItemStack expected = before.clone();
			if (shot) expected.setAmount(debit[0]);
			item = castWorld.dropItem(at, expected.clone(), drop -> {
				if (debit[2] != 0) drop.setPickupDelay(debit[2]);
			});
			long steps = BloodRules.bent_transfer(shot, validDrop(item, expected, at), debit);
			for (; steps != 0; steps >>>= 4) {
				switch ((int) (steps & 15)) {
					case 1 -> {
						if (!launch(item)) return null;
					}
					case 2 -> {
						int charge = BloodRules.clips_charge(shot, paid, mayTransfer(owner, shot) && validDrop(item, expected, at)
								&& source.matches(before) && !inventoryFenced(owner));
						var gate1102 = BloodGate.MetalClips_transfer_gate3.observe(charge == CLIPS_OP_STOP);
						if (gate1102.probe == 2) gate1102 = gate1102.observe(commit());
						if (gate1102.accept()) return null;
						var gate1103 = BloodGate.MetalClips_transfer_gate4.observe(charge == CLIPS_OP_SHOOT);
						if (gate1103.probe == 2) gate1103 = gate1103.observe(com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot"));
						if (gate1103.accept()) return null;
					}
					case 3 -> {
						var liveBranch348 = BloodGate.MetalClips_transfer_branch2.observe(mayTransfer(owner, shot));
						if (liveBranch348.probe == 2) liveBranch348 = liveBranch348.observe(validDrop(item, expected, at));
						if (liveBranch348.probe == 3) liveBranch348 = liveBranch348.observe(source.matches(before));
						if (liveBranch348.probe == 4) liveBranch348 = liveBranch348.observe(inventoryFenced(owner));
						if (liveBranch348.probe == 5) liveBranch348 = liveBranch348.observe(owner.getWorld() != castWorld);
						if (liveBranch348.probe == 6) liveBranch348 = liveBranch348.observe(BloodRules.bent_position(3, (shot ? owner.getEyeLocation() : owner.getLocation()).distanceSquared(at), 0));
						if (liveBranch348.accept()) return null;
						attempted = true;
						source.write().accept(remainder == null ? null : remainder.clone());
					}
					case 4 -> {
						var gate1104 = BloodGate.MetalClips_transfer_gate5.observe(validDrop(item, expected, at));
						if (gate1104.probe == 2) gate1104 = gate1104.observe(source.matches(remainder));
						if (gate1104.accept()) return null;
						complete = true;
						return item;
					}
				}
			}
			return null;
		} finally {
			try {
				if (!complete) {
					if (item != null && item.isValid()) item.remove();
					var effectGate196 = BloodGate.MetalClips_transfer_effect1.observe(attempted);
					if (effectGate196.probe == 2) effectGate196 = effectGate196.observe(inventoryFenced(owner));
					if (effectGate196.probe == 3) effectGate196 = effectGate196.observe(source.matches(remainder));
					if (effectGate196.accept()) source.write().accept(before.clone());
				}
			} finally {
				transferring = false;
			}
		}
	}

	private void lootMetal(LivingEntity owner) {
		var gate1105 = BloodGate.MetalClips_lootMetal_gate1.observe(owner instanceof Player);
		if (gate1105.probe == 2) gate1105 = gate1105.observe(owner instanceof Zombie);
		if (gate1105.probe == 3) gate1105 = gate1105.observe(owner instanceof Skeleton);
		if (gate1105.probe == 4) gate1105 = gate1105.observe(owner.getEquipment() == null);
		if (gate1105.probe == 5) gate1105 = gate1105.observe(mayTransfer(owner, false));
		if (gate1105.accept()) return;
		Player victim = owner instanceof Player p ? p : null;
		int storageCount = victim == null ? 0 : victim.getInventory().getStorageContents().length;
		EquipmentSlot[] equipment = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.HAND};
		int[] order = new int[storageCount + equipment.length];
		int count = BloodRules.bent_slots(victim != null, storageCount, order);
		List<Source> slots = new ArrayList<>(count);
		for (int n = 0; n < count; n++) {
			int index = order[n];
			if (index >= 0) {
				slots.add(storage(victim, index));
			} else {
				EquipmentSlot slot = equipment[-1 - index];
				slots.add(Source.capture(() -> owner.getEquipment().getItem(slot), value -> owner.getEquipment().setItem(slot, value)));
			}
		}
		for (Source source : slots) {
			if (isRemoved()) return;
			transfer(owner, source, false);
		}
	}

	/** Refresh existing bands without generating an unpaid clip. */
	public void formArmor() {
		Wrap mark = wrapped.get(targetEntity);
		var effectGate197 = BloodGate.MetalClips_formArmor_effect1.observe(mark != null);
		if (effectGate197.probe == 2) effectGate197 = effectGate197.observe(liveMark(targetEntity));
		if (effectGate197.accept()) mark.armor().setArmor(bands(mark.count()));
	}

	private static ItemStack[] bands(int count) {
		int[] slots = new int[4];
		BloodRules.hardstone_bands(false, false, count, true, 0, slots);
		return bands(slots);
	}

	private static final Material[] BAND_PIECES = {
			Material.IRON_BOOTS, Material.IRON_LEGGINGS, Material.IRON_CHESTPLATE, Material.IRON_HELMET
	};

	private static ItemStack[] bands(int[] slots) {
		ItemStack[] armor = new ItemStack[BAND_PIECES.length];
		for (int i = armor.length - 1; i >= 0; i--) {
			if (slots[i] != 0) armor[i] = new ItemStack(BAND_PIECES[slots[i] - 1]);
		}
		return armor;
	}

	private void attach(LivingEntity victim, Item shot) {
		var gate1106 = BloodGate.MetalClips_attach_gate1.observe(armorTarget(victim));
		if (gate1106.probe == 2) gate1106 = gate1106.observe(mayControl(victim));
		if (gate1106.probe == 3) gate1106 = gate1106.observe(validShot(shot));
		if (gate1106.accept()) return;
		MetalClips first = TARGET_TO_ABILITY.get(victim);
		var liveBranch349 = BloodGate.MetalClips_attach_branch1.observe(first != null);
		if (liveBranch349.probe == 2) liveBranch349 = liveBranch349.observe(BeifongAssault.linked(first, this));
		if (liveBranch349.accept()) {
			// A second lease would overwrite the first caster's saved equipment. Fuse on the
			// confirmed hit instead. The first lease refunds its stack and this ingot lands.
			Wrap mark = first.wrapped.get(victim);
			Location impact = shot.getLocation();
			if (mark != null && BeifongAssault.catchTarget(first, this, victim, () ->
					first.reachable(victim) && mayControl(victim) && first.wrapped.get(victim) == mark
					&& validShot(shot) && shot.getLocation().equals(impact))) return;
			var gate1107 = BloodGate.MetalClips_attach_gate2.observe(first != this);
			if (gate1107.probe == 2) gate1107 = gate1107.observe(validShot(shot));
			if (gate1107.probe == 3) gate1107 = gate1107.observe(mayControl(victim));
			if (gate1107.accept()) return;
		}
		Wrap prior = wrapped.get(victim);
		var liveBranch350 = BloodGate.MetalClips_attach_branch2.observe(prior != null);
		if (liveBranch350.probe == 2) liveBranch350 = liveBranch350.observe(liveMark(victim));
		if (liveBranch350.accept()) return;
		int previous = prior == null ? 0 : prior.count();
		int[] slots = new int[6];
		int change = BloodRules.hardstone_bands(true, prior != null, previous, canUse4Clips, wrapped.size(), slots);
		if (change == CLIPS_OP_STOP) return;
		int count = slots[4];
		TempArmor lease;
		if (change == CLIPS_OP_CREATE) {
			var gate1108 = BloodGate.MetalClips_attach_gate3.observe(TempArmor.hasTempArmor(victim));
			if (gate1108.probe == 2) gate1108 = gate1108.observe(TARGET_TO_ABILITY.containsKey(victim));
			if (gate1108.accept()) return;
			lease = new TempArmor(victim, 120_000L, this, bands(slots));
		} else {
			lease = prior.armor();
			var gate1109 = BloodGate.MetalClips_attach_gate4.observe(change == CLIPS_OP_REPLACE);
			if (gate1109.probe == 2) gate1109 = gate1109.observe(lease.trySetArmor(bands(slots)));
			if (gate1109.accept()) return;
		}
		var decision619 = BloodGate.MetalClips_attach_decision1.observe(mayControl(victim));
		if (decision619.probe == 2) decision619 = decision619.observe(validShot(shot));
		if (decision619.probe == 3) decision619 = decision619.observe(wrapped.get(victim) == prior);
		if (decision619.probe == 4) decision619 = decision619.observe(TempArmor.getVisibleTempArmor(victim) == lease);
		if (decision619.probe == 5) decision619 = decision619.observe(TARGET_TO_ABILITY.getOrDefault(victim, this) == this);
		boolean accepted = decision619.accept();
		int outcome = BloodRules.bent_lease(accepted, prior != null,
				!accepted && prior != null && wrapped.get(victim) == prior && TempArmor.getVisibleTempArmor(victim) == lease);
		if (outcome != CLIPS_OP_ACQUIRE) {
			if (outcome == CLIPS_OP_RELEASE) lease.revert();
			if (outcome == CLIPS_OP_REPLACE) lease.setArmor(bands(previous));
			return;
		}

		TARGET_TO_ABILITY.put(victim, this);
		ENTITY_CLIPS_COUNT.put(victim, count);
		long[] expiry = new long[1];
		boolean select = BloodRules.clips_confirm(getRunningTicks(), armorTime, isControlling, controlAt, targetEntity == victim, expiry);
		wrapped.put(victim, new Wrap(expiry[0], count, lease));
		if (select) {
			targetEntity = victim;
			metalClipsCount = count;
			isBeingWorn = true;
			armorStartTime = System.currentTimeMillis();
		}
		if (slots[5] != 0) shot.remove();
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
		int cleanup = BloodRules.bent_control(CLIPS_OP_RETIRE, controlAt, isControlling, false, targetEntity == victim, mark.count());
		if ((cleanup & 1) != 0) {
			controlAt = -1;
			targetEntity = null;
			metalClipsCount = 0;
			isBeingWorn = false;
			isControlling = false;
		}
		mark.armor().revert();
		if ((cleanup & 2) != 0) dropIngots(victim.getLocation(), mark.count());
	}

	public boolean fullyWrapped() {
		var policy = BloodGate.MetalClips_fullyWrapped;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> targetEntity != null;
		        case 2 -> meetsThreshold(metalClipsCount);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean meetsThreshold(int count) {
		return BloodRules.clips_full(count, getConfig().getInt("Abilities.Earth.MetalClips.ClipsRequired", BloodTuning.Read_Earth_MetalClips_ClipsRequired), canUse4Clips);
	}

	private double configuredRange() {
		return getConfig().getDouble("Abilities.Earth.MetalClips.ControlRange", BloodTuning.Read_Earth_MetalClips_ControlRange);
	}

	private double controlRange() {
		return BloodRules.bent_range(false, configuredRange());
	}

	private boolean inRange(LivingEntity victim, boolean grace) {
		double distance = victim.getLocation().distanceSquared(player.getLocation());
		return BloodRules.clips_reach(configuredRange(), grace, distance);
	}

	private boolean liveMark(LivingEntity victim) {
		Wrap mark = wrapped.get(victim);
		var decision620 = BloodGate.MetalClips_liveMark_decision1.observe(mark != null);
		if (decision620.probe == 2) decision620 = decision620.observe(TARGET_TO_ABILITY.get(victim) == this);
		if (decision620.probe == 3) decision620 = decision620.observe(mayControl(victim));
		if (decision620.probe == 4) decision620 = decision620.observe(BloodRules.bent_live(mark.expiry(), getRunningTicks(), mark == wrapped.get(victim)));
		if (decision620.probe == 5) decision620 = decision620.observe(inRange(victim, true));
		if (decision620.probe == 6) decision620 = decision620.observe(TempArmor.getVisibleTempArmor(victim) == mark.armor());
		return decision620.accept();
	}

	public void selectForControl() {
		if (BloodRules.bent_control(CLIPS_OP_SIGHT, controlAt, isControlling, isRemoved(), false, 0) != CLIPS_OP_SIGHT) return;
		var eye = GeneralMethods.getBendingEye(player);
		var contact = player.getWorld().rayTraceEntities(eye, eye.getDirection(), controlRange(),
				.12, entity -> entity instanceof LivingEntity living && meetsThreshold(ENTITY_CLIPS_COUNT.getOrDefault(entity, 0))
						&& reachable(living));
		if (contact != null && contact.getHitEntity() instanceof LivingEntity victim) {
			targetEntity = victim;
			metalClipsCount = ENTITY_CLIPS_COUNT.getOrDefault(victim, 0);
			controlSlot = player.getInventory().getHeldItemSlot();
			long[] timer = new long[2];
			int phase = BloodRules.clips_select(getConfig().getInt("Abilities.Earth.MetalClips.ControlWindupTicks", BloodTuning.Read_Earth_MetalClips_ControlWindupTicks),
					getRunningTicks(), timer);
			windup = (int) timer[1];
			isMagnetized = false;
			isControlling = phase == CLIPS_OP_ACQUIRE;
			if (phase == CLIPS_OP_WARN) {
				controlAt = timer[0];
				if (getConfig().getBoolean("Properties.Earth.PlaySound"))
					castWorld.playSound(victim.getLocation(), org.bukkit.Sound.BLOCK_CHAIN_PLACE, .6f, 1.65f);
				warnControl(windup);
			}
		} else isMagnetized = !bPlayer.isOnCooldown("MetalClips Magnet");
	}

	private boolean reachable(LivingEntity victim) {
		var gate1110 = BloodGate.MetalClips_reachable_gate1.observe(liveMark(victim));
		if (gate1110.probe == 2) gate1110 = gate1110.observe(player.canSee(victim));
		if (gate1110.probe == 3) gate1110 = gate1110.observe(victim.isInvisible());
		if (gate1110.probe == 4) gate1110 = gate1110.observe(inRange(victim, false));
		if (gate1110.accept()) return false;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector line = victim.getBoundingBox().getCenter().subtract(eye.toVector());
		var decision621 = BloodGate.MetalClips_reachable_decision1.observe(canPullAlong(eye, line));
		if (decision621.probe == 2) decision621 = decision621.observe(player.hasLineOfSight(victim));
		return decision621.accept();
	}

	private void warnControl(long remaining) {
		Location center = targetEntity.getBoundingBox().getCenter().toLocation(castWorld);
		double[] angles = new double[8];
		double radius = BloodRules.clips_warning(targetEntity.getWidth(), remaining, windup, Math.TAU, angles);
		double[] normals = new double[angles.length * 2];
		for (int i = 0; i < angles.length; i++) {
			normals[i*2] = Math.cos(angles[i]);
			normals[i*2+1] = Math.sin(angles[i]);
		}
		double[] points = new double[angles.length * 3];
		int size = BloodRules.bent_warning(center.getX(), center.getY(), center.getZ(), radius, normals, points);
		for (int i = 0; i < size; i++) {
			Location at = center.clone();
			at.setX(points[i*3]); at.setY(points[i*3+1]); at.setZ(points[i*3+2]);
			if (com.projectsevenhavens.interaction.CastChecks.permitted(this, at))
				castWorld.spawnParticle(org.bukkit.Particle.ELECTRIC_SPARK, at, 1, 0, 0, 0, 0);
		}
	}

	public void cancelWindup(int slot) {
		if (BloodRules.bent_control(CLIPS_OP_CANCEL, controlAt, isControlling, false, slot == controlSlot, 0) == CLIPS_OP_CANCEL) {
			controlAt = -1;
			keepWrapTimer = true;
		}
	}

	public void launch() {
		var decision622 = BloodGate.MetalClips_launch_decision2.observe(BloodRules.clips_input(CLIPS_OP_THROW, controlAt, canThrow, isControlling, false));
		if (decision622.probe == 2) decision622 = decision622.observe(fullyWrapped());
		if (decision622.probe == 3) decision622 = decision622.observe(liveMark(targetEntity));
		if (decision622.probe == 4) decision622 = decision622.observe(bPlayer.canBendIgnoreCooldowns(this));
		if (decision622.accept()) return;
		double strength = getConfig().getDouble("Abilities.Earth.MetalClips.ThrowStrength", BloodTuning.Read_Earth_MetalClips_ThrowStrength);
		LivingEntity victim = targetEntity;
		Vector facing = GeneralMethods.getBendingEye(player).getDirection();
		double[] motion = new double[3];
		if (BloodRules.melt_launch(false, strength, range, facing.getX(), facing.getY(), facing.getZ(), motion))
			moveMark(victim, new Vector(motion[0], motion[1], motion[2]));
	}

	public void releaseControl() {
		controlAt = -1;
		if (BloodRules.bent_control(CLIPS_OP_RELEASE, controlAt, isControlling, isRemoved(), false, 0) != CLIPS_OP_THROW) return;
		isControlling = false;
		launch();
	}

	private void moveMark(LivingEntity victim, Vector motion) {
		double limit = motion.lengthSquared();
		if (!BloodRules.clips_velocity(false, limit, limit)) return;
		GeneralMethods.trySetVelocity(this, victim, motion, (affected, velocity) ->
				affected == victim && targetEntity == victim && !isRemoved() && liveMark(victim)
				&& BloodRules.clips_velocity(false, velocity.lengthSquared(), limit)
				&& canPullAlong(victim.getLocation().add(0, victim.getHeight() / 2, 0), velocity));
	}

	public void crush() {
		LivingEntity victim = targetEntity;
		var decision623 = BloodGate.MetalClips_crush_decision1.observe(BloodRules.clips_input(CLIPS_OP_CRUSH, controlAt, canThrow, isControlling, isControlling && player.isSneaking()));
		if (decision623.probe == 2) decision623 = decision623.observe(fullyWrapped());
		if (decision623.probe == 3) decision623 = decision623.observe(liveMark(victim));
		if (decision623.probe == 4) decision623 = decision623.observe(bPlayer.canBendIgnoreCooldowns(this));
		if (decision623.probe == 5) decision623 = decision623.observe(bPlayer.isOnCooldown("MetalClips Crush"));
		if (decision623.accept()) return;
		if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Crush")) return;
		bPlayer.addCooldown("MetalClips Crush", crushCooldown);
		var gate1111 = BloodGate.MetalClips_crush_gate1.observe(isControlling);
		if (gate1111.probe == 2) gate1111 = gate1111.observe(targetEntity != victim);
		if (gate1111.probe == 3) gate1111 = gate1111.observe(liveMark(victim));
		if (gate1111.accept()) return;
		idleTicks = 0;
		DamageHandler.damageEntity(victim, player, crushDamage, this);
	}

	private boolean mayControl(LivingEntity victim) {
		var gate1112 = BloodGate.MetalClips_mayControl_gate1.observe(closing);
		if (gate1112.probe == 2) gate1112 = gate1112.observe(isRemoved());
		if (gate1112.probe == 3) gate1112 = gate1112.observe(player.isOnline());
		if (gate1112.probe == 4) gate1112 = gate1112.observe(player.isDead());
		if (gate1112.probe == 5) gate1112 = gate1112.observe(player.getWorld() != castWorld);
		if (gate1112.probe == 6) gate1112 = gate1112.observe(victim == null);
		if (gate1112.probe == 7) gate1112 = gate1112.observe(victim.equals(player));
		if (gate1112.probe == 8) gate1112 = gate1112.observe(victim.getWorld() != castWorld);
		if (gate1112.probe == 9) gate1112 = gate1112.observe(victim.isValid());
		if (gate1112.probe == 10) gate1112 = gate1112.observe(victim.isDead());
		if (gate1112.probe == 11) gate1112 = gate1112.observe(victim.hasMetadata("BendingImmunity"));
		if (gate1112.probe == 12) gate1112 = gate1112.observe(victim.hasMetadata("BendingMovementImmunity"));
		if (gate1112.probe == 13) gate1112 = gate1112.observe(RegionProtection.isRegionProtected(this, victim.getLocation()));
		if (gate1112.accept()) return false;
		boolean invulnerable = victim.isInvulnerable();
		Player target = victim instanceof Player p ? p : null;
		if (!BloodRules.melt_restraint(invulnerable, target != null, target != null && target.isOnline(),
				target != null && player.canSee(target), target != null && target.getGameMode() == org.bukkit.GameMode.CREATIVE,
				target != null && target.getGameMode() == org.bukkit.GameMode.SPECTATOR,
				target != null && player.getWorld().getPVP(), target != null && Commands.invincible.contains(target.getName()))) return false;
		var decision624 = BloodGate.MetalClips_mayControl_decision1.observe(BendingBoardManager.isTeammate(player, victim));
		if (decision624.probe == 2) decision624 = decision624.observe(isRemoved());
		if (decision624.probe == 3) decision624 = decision624.observe(victim.getWorld() == castWorld);
		if (decision624.probe == 4) decision624 = decision624.observe(player.getWorld() == castWorld);
		if (decision624.probe == 5) decision624 = decision624.observe(victim.isValid());
		if (decision624.probe == 6) decision624 = decision624.observe(victim.isDead());
		return decision624.accept();
	}

	private void attractLooseIngots(final boolean extendedMagnet) {
		double[] field = new double[2];
		int radius = BloodRules.clips_magnet(magnetRange, magnetSpeed, field);
		if (radius == 0) return;
		final Location destination = player.getLocation().add(0, field[1], 0);
		final Set<Item> inFlight = new HashSet<>();
		for (MetalClips cast : getAbilities(MetalClips.class)) inFlight.addAll(cast.trackedIngots);
		final var bendableEntity = GeneralMethods.getEntityFilter();
		int checked = 0;
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(destination, radius, candidate ->
				candidate instanceof Item && bendableEntity.test(candidate))) {
			if (!(entity instanceof Item ingot) || inFlight.contains(ingot)) continue;
			Material material = ingot.getItemStack().getType();
			var gate1113 = BloodGate.MetalClips_attractLooseIngots_gate1.observe(material != Material.IRON_INGOT);
			if (gate1113.probe == 2) gate1113 = gate1113.observe(extendedMagnet);
			if (gate1113.probe == 3) gate1113 = gate1113.observe(Arrays.asList(METAL_ITEMS).contains(material));
			if (gate1113.accept()) continue;
			Location from = ingot.getLocation();
			if (from.getWorld() != destination.getWorld()) continue;
			Vector delta = destination.toVector().subtract(from.toVector());
			double[] motion = new double[4];
			int next = BloodRules.iron_attract(delta.getX(), delta.getY(), delta.getZ(), radius, field[0], checked, motion);
			if (next < 0) break;
			if (next == 0) continue;
			checked = next;
			var gate1114 = BloodGate.MetalClips_attractLooseIngots_gate2.observe(this.canPullAlong(from, delta));
			if (gate1114.probe == 2) gate1114 = gate1114.observe(this.commit());
			if (gate1114.accept()) continue;
			GeneralMethods.trySetVelocity(this, ingot, new Vector(motion[0], motion[1], motion[2]),
					(affected, velocity) -> affected == ingot && !isRemoved() && ingot.isValid() && ingot.getWorld() == castWorld
							&& velocity.lengthSquared() <= motion[3] && canPullAlong(ingot.getLocation(), velocity));
		}
	}

	private boolean canPullAlong(final Location from, final Vector delta) {
		var world = from.getWorld();
		var gate1115 = BloodGate.MetalClips_canPullAlong_gate1.observe(isRemoved());
		if (gate1115.probe == 2) gate1115 = gate1115.observe(world == null);
		if (gate1115.probe == 3) gate1115 = gate1115.observe(world != castWorld);
		if (gate1115.probe == 4) gate1115 = gate1115.observe(world != this.player.getWorld());
		if (gate1115.accept()) return false;
		double distance = delta.length();
		// 64 blocks at 0.2-block intervals, including both endpoints.
		int capacity = Math.clamp((int) (distance * 5) + 3, BloodTuning.Rule_MetalClips_Bounds_Samples_Min, BloodTuning.Rule_MetalClips_Bounds_Samples_Max);
		double[] probes = new double[capacity * 3];
		int[] chunks = new int[capacity * 4];
		int size = BloodRules.clips_clearance(from.getX(), from.getY(), from.getZ(), delta.getX(), delta.getY(),
				delta.getZ(), distance, world.getMinHeight(), world.getMaxHeight(), probes, chunks);
		if (size == 0) return false;
		final Location at = from.clone();
		for (int i = 0; i < size; i++) {
			int p = 3 * i;
			int c = 4 * i;
			at.setX(probes[p]);
			at.setY(probes[p + 1]);
			at.setZ(probes[p + 2]);
			if (chunks[c] > chunks[c + 1]) return false;
			for (int x = chunks[c]; x <= chunks[c + 1]; x++) {
				for (int z = chunks[c + 2]; z <= chunks[c + 3]; z++) if (!world.isChunkLoaded(x, z)) return false;
			}
			var gate1116 = BloodGate.MetalClips_canPullAlong_gate2.observe(world.getWorldBorder().isInside(at));
			if (gate1116.probe == 2) gate1116 = gate1116.observe(RegionProtection.isRegionProtected(this, at));
			if (gate1116.probe == 3) gate1116 = gate1116.observe(at.getBlock().isPassable());
			if (gate1116.accept()) return false;
		}
		return world.rayTraceBlocks(from, delta.clone().normalize(), distance, FluidCollisionMode.NEVER, true) == null;
	}

	@Override
	public void progress() {
		boolean selected = "MetalClips".equalsIgnoreCase(bPlayer.getBoundAbilityName());
		int mode = BloodRules.melt_mode(player.getWorld() == castWorld, getRunningTicks(), selected, keepWrapTimer);
		var liveBranch351 = BloodGate.MetalClips_progress_branch1.observe(mode == 0);
		if (liveBranch351.probe == 2) liveBranch351 = liveBranch351.observe(mode == 2 ? bPlayer.canBendIgnoreCooldowns(this) : bPlayer.canBendIgnoreBindsCooldowns(this));
		if (liveBranch351.accept()) {
			this.remove();
			return;
		}

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) {
			if (!liveMark(victim)) release(victim);
			if (isRemoved()) return;
		}
		if (mode == 1) {
			// A cancelled lock leaves the paid wraps on their original clocks. It grants no off-slot controls.
			flights.clear();
			trackedIngots.forEach(PhysicalObjects::release);
			trackedIngots.clear();
			if (wrapped.isEmpty()) remove();
			return;
		}
		keepWrapTimer = false;
		boolean sneak = player.isSneaking();
		int held = sneak && controlAt >= 0 ? player.getInventory().getHeldItemSlot() : -1;
		var decision625 = BloodGate.MetalClips_progress_decision1.observe(sneak);
		if (decision625.probe == 2) decision625 = decision625.observe(controlAt >= 0);
		if (decision625.probe == 3) decision625 = decision625.observe(held == controlSlot);
		if (decision625.probe == 4) decision625 = decision625.observe(fullyWrapped());
		boolean full = decision625.accept();
		int lock = BloodRules.clips_lock(sneak, controlAt, held, controlSlot, full, isControlling, isRemoved());
		switch (lock) {
			case CLIPS_OP_THROW -> releaseControl();
			case CLIPS_OP_RELEASE, CLIPS_OP_CANCEL -> controlAt = -1;
			case CLIPS_OP_SIGHT -> {
				boolean clear = reachable(targetEntity);
				long[] timer = new long[1];
				switch (BloodRules.clips_resume(getRunningTicks(), controlAt, clear, timer)) {
					case CLIPS_OP_CANCEL -> controlAt = -1;
					case CLIPS_OP_ACQUIRE -> {
						controlAt = -1;
						isControlling = true;
					}
					case CLIPS_OP_WARN -> warnControl(timer[0]);
				}
			}
		}

		var decision626 = BloodGate.MetalClips_progress_decision2.observe(lock == CLIPS_OP_THROW);
		if (decision626.probe == 2) decision626 = decision626.observe(lock == CLIPS_OP_RELEASE);
		boolean released = decision626.accept();
		boolean vacant = wrapped.isEmpty() && trackedIngots.isEmpty();
		int[] state = new int[2];
		int frameMode = BloodRules.clips_frame(released, isMagnetized, vacant, vacant && !player.isSneaking(), armorTime, idleTicks, state);
		idleTicks = state[0];
		isMagnetized = state[1] != 0;
		if (frameMode == CLIPS_OP_RETIRE) { remove(); return; }
		if (frameMode == CLIPS_OP_MAGNET) {
			boolean extended = namedMagnet();
			attractLooseIngots(extended);
			if (isRemoved()) return;
			if (BloodRules.bent_control(CLIPS_OP_MAGNET, controlAt, isControlling, false, extended, magnetRange) == CLIPS_OP_MAGNET) {
				for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, player.getLocation(), magnetRange)) {
					var gate1117 = BloodGate.MetalClips_progress_gate1.observe(isRemoved());
					if (gate1117.probe == 2) gate1117 = gate1117.observe(namedMagnet());
					if (gate1117.accept()) return;
					if (entity instanceof LivingEntity living) lootMetal(living);
				}
			}
		}

		LivingEntity controlled = targetEntity;
		var decision627 = BloodGate.MetalClips_progress_decision3.observe(BloodRules.clips_input(CLIPS_OP_MOVE, controlAt, canThrow, isControlling, isControlling && player.isSneaking()));
		if (decision627.probe == 2) decision627 = decision627.observe(fullyWrapped());
		if (decision627.probe == 3) decision627 = decision627.observe(liveMark(controlled));
		if (decision627.probe == 4) decision627 = decision627.observe(player.hasLineOfSight(controlled));
		if (decision627.probe == 5) decision627 = decision627.observe(com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "ControlTick"));
		if (decision627.accept()) {
			Location eye = GeneralMethods.getBendingEye(player);
			Location center = controlled.getLocation().add(0, controlled.getHeight() / 2, 0);
			double speed = getConfig().getDouble("Abilities.Earth.MetalClips.ControlSpeed", BloodTuning.Read_Earth_MetalClips_ControlSpeed);
			Vector facing = eye.getDirection();
			double[] frame = new double[6];
			var decision628 = BloodGate.MetalClips_progress_decision4.observe(BloodRules.iron_control(eye.getX(), eye.getY(), eye.getZ(), facing.getX(), facing.getY(), facing.getZ(), center.getX(), center.getY(), center.getZ(), controlRange(), speed, frame));
			if (decision628.probe == 2) decision628 = decision628.observe(canPullAlong(center, new Vector(frame[0], frame[1], frame[2])));
			if (decision628.accept()) {
				moveMark(controlled, new Vector(frame[3], frame[4], frame[5]));
			}
			var gate1118 = BloodGate.MetalClips_progress_gate2.observe(isControlling);
			if (gate1118.probe == 2) gate1118 = gate1118.observe(targetEntity == controlled);
			if (gate1118.probe == 3) gate1118 = gate1118.observe(liveMark(controlled));
			if (gate1118.accept()) {
				int feedback = BloodRules.clips_feedback(metalClipsCount, controlled instanceof Player, !actionBarMessage.isEmpty());
				if ((feedback & 1) != 0) controlled.setFallDistance(0);
				if ((feedback & 2) != 0) ChatUtil.sendActionBar(Element.METAL.getColor() + actionBarMessage, (Player) controlled);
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
		double[] segmentPlan = new double[7];
		int phase = BloodRules.clips_flight(travel.getX(), travel.getY(), travel.getZ(), travel.length(),
				flight.remaining(), shot.getTicksLived(), segmentPlan);
		if (phase == CLIPS_OP_STOP) return;
		if (phase == CLIPS_OP_REFRESH) {
			if (!shot.isOnGround()) flights.put(shot, flight);
			return;
		}
		Vector sweep = new Vector(segmentPlan[3], segmentPlan[4], segmentPlan[5]);
		if (!canPullAlong(from, sweep)) return;
		var contact = castWorld.rayTraceEntities(from, sweep, segmentPlan[0], segmentPlan[6], candidate ->
				candidate instanceof LivingEntity victim && mayControl(victim)
				&& (TARGET_TO_ABILITY.getOrDefault(victim, this) == this
					|| BeifongAssault.linked(TARGET_TO_ABILITY.get(victim), this)));
		Vector segment = contact == null ? sweep : contact.getHitPosition().clone().subtract(from.toVector());
		var gate1119 = BloodGate.MetalClips_tickShot_gate1.observe(reactAlong(from, segment));
		if (gate1119.probe == 2) gate1119 = gate1119.observe(validShot(shot));
		if (gate1119.accept()) return;
		LivingEntity victim = contact != null && contact.getHitEntity() instanceof LivingEntity living ? living : null;
		Vector center = victim == null ? null : victim.getBoundingBox().getCenter().subtract(from.toVector());
		int impact = BloodRules.clips_impact(victim != null, center == null ? 0 : center.lengthSquared(),
				victim == null && shot.isOnGround(), phase, segmentPlan);
		if (impact == CLIPS_OP_STOP) return;
		if (impact != CLIPS_OP_MOVE) {
			var gate1120 = BloodGate.MetalClips_tickShot_gate2.observe(impact == CLIPS_OP_SIGHT);
			if (gate1120.probe == 2) gate1120 = gate1120.observe(canPullAlong(from, center));
			if (gate1120.accept()) return;
			var gate1121 = BloodGate.MetalClips_tickShot_gate3.observe(mayControl(victim));
			if (gate1121.probe == 2) gate1121 = gate1121.observe(validShot(shot));
			if (gate1121.probe == 3) gate1121 = gate1121.observe(shot.getLocation().equals(to));
			if (gate1121.accept()) return;
			var liveBranch352 = BloodGate.MetalClips_tickShot_branch1.observe(DamageHandler.damageEntityConfirmed(victim, damage, this));
			if (liveBranch352.probe == 2) liveBranch352 = liveBranch352.observe(validShot(shot));
			if (liveBranch352.probe == 3) liveBranch352 = liveBranch352.observe(shot.getLocation().equals(to));
			if (liveBranch352.probe == 4) liveBranch352 = liveBranch352.observe(victim.getWorld() == castWorld);
			if (liveBranch352.probe == 5) liveBranch352 = liveBranch352.observe(victim.getBoundingBox().expand(segmentPlan[6]).contains(contact.getHitPosition()));
			if (liveBranch352.probe == 6) liveBranch352 = liveBranch352.observe(canPullAlong(from, sweep));
			if (liveBranch352.accept()) attach(victim, shot);
			return;
		}
		if (!validShot(shot)) return;
		// Reapply the accepted direction without disabling gravity on a recoverable item.
		var liveBranch353 = BloodGate.MetalClips_tickShot_branch2.observe(propel(shot, flight.motion().clone()));
		if (liveBranch353.probe == 2) liveBranch353 = liveBranch353.observe(validShot(shot));
		if (liveBranch353.probe == 3) liveBranch353 = liveBranch353.observe(shot.getLocation().equals(to));
		if (liveBranch353.accept())
			flights.put(shot, new Flight(to, shot.getVelocity(), segmentPlan[2]));
	}

	private boolean validShot(Item item) {
		var policy = BloodGate.MetalClips_validShot;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> closing;
		        case 3 -> item.isValid();
		        case 4 -> item.isDead();
		        case 5 -> item.getWorld() == castWorld;
		        case 6 -> player.isOnline();
		        case 7 -> player.isDead();
		        case 8 -> player.getWorld() == castWorld;
		        case 9 -> trackedIngots.contains(item);
		        case 10 -> item.getItemStack().equals(new ItemStack(Material.IRON_INGOT));
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public void dropIngots(final Location loc) {
		this.dropIngots(loc, this.metalClipsCount == 0 ? 1 : this.metalClipsCount);
	}

	public void dropIngots(final Location loc, final int amount) {
		if (amount <= 0) return;
		ItemStack refund = new ItemStack(Material.IRON_INGOT, amount);
		boolean loaded = loc.getWorld() == castWorld && castWorld.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
		int delay = BloodRules.bent_refund(amount, loaded, loaded ? loc.getY() : 0,
				loaded ? castWorld.getMinHeight() : 0, loaded ? castWorld.getMaxHeight() : 0);
		var gate1122 = BloodGate.MetalClips_dropIngots_gate1.observe(delay > 0);
		if (gate1122.probe == 2) gate1122 = gate1122.observe(RegionProtection.isRegionProtected(this, loc));
		if (gate1122.accept()) {
			Item returned = castWorld.dropItem(loc, refund.clone(), item -> item.setPickupDelay(delay));
			var gate1123 = BloodGate.MetalClips_dropIngots_gate2.observe(returned.isValid());
			if (gate1123.probe == 2) gate1123 = gate1123.observe(returned.isDead());
			if (gate1123.accept()) return;
		}
		// Pair the balance with the player's saved inventory. Do not retry a vetoed world drop.
		var owner = org.bukkit.Bukkit.getPlayer(player.getUniqueId());
		if (owner == null) owner = player;
		var data = owner.getPersistentDataContainer();
		var number = org.bukkit.persistence.PersistentDataType.LONG;
		long due = data.getOrDefault(PENDING_IRON, number, 0L);
		data.set(PENDING_IRON, number, BloodRules.iron_balance(due, amount, 0, 0, NO_OUTPUT));
		returnPendingIron(owner);
	}

	/** Retry at most one stack per second, including after death, reconnect or reload. */
	public static void returnPendingIron(Player owner) {
		var gate1124 = BloodGate.MetalClips_returnPendingIron_gate1.observe(owner.isOnline());
		if (gate1124.probe == 2) gate1124 = gate1124.observe(owner.isDead());
		if (gate1124.probe == 3) gate1124 = gate1124.observe(owner.getGameMode() == org.bukkit.GameMode.SPECTATOR);
		if (gate1124.probe == 4) gate1124 = gate1124.observe(inventoryFenced(owner));
		if (gate1124.accept()) return;
		var data = owner.getPersistentDataContainer();
		var number = org.bukkit.persistence.PersistentDataType.LONG;
		long due = data.getOrDefault(PENDING_IRON, number, 0L);
		if (due <= 0) return;
		int[] plan = new int[1];
		BloodRules.iron_balance(due, 0, 0, Material.IRON_INGOT.getMaxStackSize(), plan);
		int attempt = plan[0];
		var remainder = owner.getInventory().addItem(new ItemStack(Material.IRON_INGOT, attempt));
		int[] leftovers = remainder.values().stream().mapToInt(ItemStack::getAmount).toArray();
		switch (BloodRules.bent_delivery(due, attempt, leftovers, plan)) {
			case 1 -> data.remove(PENDING_IRON);
			case 2 -> data.set(PENDING_IRON, number, BloodRules.iron_balance(due, 0, plan[0], 0, NO_OUTPUT));
		}
	}

	@Override
	public void remove() {
		var gate1125 = BloodGate.MetalClips_remove_gate1.observe(closing);
		if (gate1125.probe == 2) gate1125 = gate1125.observe(isRemoved());
		if (gate1125.accept()) return;
		closing = true;
		super.remove();

		for (LivingEntity victim : new ArrayList<>(wrapped.keySet())) release(victim);
		switch (BloodRules.clips_cooldown(paid, isMagnetized, fired)) {
			case CLIPS_OP_MAGNET -> bPlayer.addCooldown("MetalClips Magnet", magnetCooldown);
			case CLIPS_OP_RETIRE -> bPlayer.addCooldown(this);
		}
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
		var gate1126 = BloodGate.MetalClips_isActivelyControlled_gate1.observe(cast == null);
		if (gate1126.probe == 2) gate1126 = gate1126.observe(cast.closing);
		if (gate1126.probe == 3) gate1126 = gate1126.observe(cast.isRemoved());
		if (gate1126.probe == 4) gate1126 = gate1126.observe(cast.targetEntity != victim);
		if (gate1126.probe == 5) gate1126 = gate1126.observe(cast.isControlling);
		if (gate1126.probe == 6) gate1126 = gate1126.observe(cast.player.isSneaking());
		if (gate1126.probe == 7) gate1126 = gate1126.observe(cast.fullyWrapped());
		if (gate1126.accept()) return false;
		Wrap mark = cast.wrapped.get(victim);
		var decision629 = BloodGate.MetalClips_isActivelyControlled_decision1.observe(mark != null);
		if (decision629.probe == 2) decision629 = decision629.observe(BloodRules.bent_live(mark.expiry(), cast.getRunningTicks(), true));
		if (decision629.probe == 3) decision629 = decision629.observe(TempArmor.getVisibleTempArmor(victim) == mark.armor());
		return decision629.accept();
	}

	public static boolean isControllingEntity(final Player player) {
		final MetalClips clips = getAbility(player, MetalClips.class);
		var decision630 = BloodGate.MetalClips_isControllingEntity_decision1.observe(clips != null);
		if (decision630.probe == 2) decision630 = decision630.observe(player.isSneaking());
		if (decision630.probe == 3) decision630 = decision630.observe(clips.isControlling);
		if (decision630.probe == 4) decision630 = decision630.observe(clips.targetEntity != null);
		return decision630.accept();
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
		return com.projectsevenhavens.util.BloodCatalog.MetalClips.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.MetalClips.isHarmlessAbility;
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
