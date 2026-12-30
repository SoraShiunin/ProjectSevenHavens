package com.projectsevenhavens.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;

public class TempArmor {

	private static final Map<LivingEntity, List<TempArmor>> INSTANCES = Collections.synchronizedMap(new IdentityHashMap<>());
	static final EquipmentSlot[] SLOTS = { EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD };
	private static final NamespacedKey BORROWED = new NamespacedKey(ProjectSevenHavens.plugin, "borrowed-armor");
	private static long defaultDuration = 30000L;

	private LivingEntity entity;
	private long startTime;
	private long duration;
	private final long startTick = CoreAbility.getCurrentTick();
	private final byte[][] receipts = new byte[4][];
	private ItemStack[] oldArmor;
	private ItemStack[] newArmor = new ItemStack[4];
	private CoreAbility ability;
	private boolean removeAbilOnForceRevert = false;

	/**
	 * Creates a set of temporary armor on the player. This armor cannot be
	 * tinkered with, dropped, and will restore the player's old armor when the
	 * duration expires or when {@link #revert()} is called.
	 *
	 * @param entity The player
	 * @param armorItems The armor that should be set onto the player. Optional
	 *            - can be set later.
	 */
	public TempArmor(final LivingEntity entity, final ItemStack[] armorItems) {
		this(entity, defaultDuration, null, armorItems);
	}

	/**
	 * Creates a set of temporary armor on the player. This armor cannot be
	 * tinkered with, dropped, and will restore the player's old armor when the
	 * duration expires or when {@link #revert()} is called.
	 *
	 * @param entity The player
	 * @param ability The ability that is creating the armor
	 * @param armorItems The armor that should be set onto the player. Optional
	 *            - can be set later.
	 */
	public TempArmor(final LivingEntity entity, final CoreAbility ability, final ItemStack[] armorItems) {
		this(entity, defaultDuration, ability, armorItems);
	}

	/**
	 * Creates a set of temporary armor on the player. This armor cannot be
	 * tinkered with, dropped, and will restore the player's old armor when the
	 * duration expires or when {@link #revert()} is called.
	 *
	 * @param entity The player
	 * @param duration How long the armor is to last. In milliseconds.
	 * @param ability The ability that is creating the armor
	 * @param armorItems The armor that should be set onto the player. Optional
	 *            - can be set later.
	 */
	public TempArmor(final LivingEntity entity, long duration, final CoreAbility ability, final ItemStack[] armorItems) {
		duration = BloodRules.vest_lifetime(duration, defaultDuration);
		this.entity = entity;
		this.startTime = System.currentTimeMillis();
		this.duration = duration;
		this.ability = ability;
		var layers = INSTANCES.computeIfAbsent(entity, ignored -> new ArrayList<>());
		// Expiry order and display order are independent. All layers share the true originals.
		this.oldArmor = layers.isEmpty() ? new ItemStack[4] : layers.getFirst().oldArmor;
		layers.add(this);
		try {
			setArmor(armorItems);
		} catch (RuntimeException failed) {
			revert();
			throw failed;
		}
	}

	/**
	 * Filters out any TempArmor from the drop list and replaces it with the
	 * original armor. Used when the player/mob dies.
	 *
	 * @param drops The original item drop list
	 * @return The drop list with the old armor added in place of the temp armor
	 */
	public List<ItemStack> filterArmor(final List<ItemStack> drops) {
		final List<ItemStack> newDrops = new ArrayList<>(drops);
		var layers = INSTANCES.get(entity);
		var liveBranch671 = BloodGate.TempArmor_filterArmor_branch1.observe(layers == null);
		if (liveBranch671.probe == 2) liveBranch671 = liveBranch671.observe(layers.contains(this));
		if (liveBranch671.accept()) return newDrops;
		for (int i = 0; i < SLOTS.length; i++) {
			var owner = owner(layers, i);
			if (owner == null) continue;
			int count = removeBorrowedDrops(newDrops, owner.newArmor[i]);
			boolean displaced = false, valid = true, conflict = false;
			if (count == 1 && oldArmor[i] != null && entity instanceof Player player) {
				var current = clean(player.getInventory().getItem(SLOTS[i]));
				displaced = current != null && !owner.ownsItem(current, i);
				var decision1128 = BloodGate.TempArmor_filterArmor_decision1.observe(displaced);
				if (decision1128.probe == 2) decision1128 = decision1128.observe(EquipmentRecovery.matches(player, i, owner.receipts[i]));
				valid = decision1128.accept();
				var decision1129 = BloodGate.TempArmor_filterArmor_decision2.observe(valid);
				if (decision1129.probe == 2) decision1129 = decision1129.observe(EquipmentRecovery.duplicate(player, owner.newArmor[i], current != null));
				conflict = decision1129.accept();
			}
			if (!BloodRules.recover_filter_drop(count, oldArmor[i] != null, displaced, valid, conflict)) continue;
			newDrops.add(oldArmor[i].clone());
		}
		return newDrops;
	}

	public CoreAbility getAbility() {
		return this.ability;
	}

	public LivingEntity getEntity() {
		return this.entity;
	}

	public long getDuration() {
		return this.duration;
	}

	public ItemStack[] getNewArmor() {
		return copy(this.newArmor);
	}

	public ItemStack[] getOldArmor() {
		return copy(this.oldArmor);
	}

	public long getStartTime() {
		return this.startTime;
	}

	private static ItemStack[] copy(ItemStack[] items) {
		ItemStack[] result = new ItemStack[4];
		for (int i = 0; i < result.length; i++) if (items[i] != null) result[i] = items[i].clone();
		return result;
	}

	static ItemStack clean(ItemStack item) {
		return item == null || item.getType().isAir() ? null : item.clone();
	}

	static String tag(ItemStack item) {
		var liveBranch672 = BloodGate.TempArmor_tag_branch1.observe(item == null);
		if (liveBranch672.probe == 2) liveBranch672 = liveBranch672.observe(item.hasItemMeta());
		if (liveBranch672.accept()) return null;
		var data = item.getItemMeta().getPersistentDataContainer();
		return data.has(BORROWED, PersistentDataType.STRING) ? data.get(BORROWED, PersistentDataType.STRING) : null;
	}

	public static boolean isBorrowed(ItemStack item) {
		var policy = BloodGate.TempArmor_isBorrowed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> item != null;
		        case 2 -> item.hasItemMeta();
		        case 3 -> item.getItemMeta().getPersistentDataContainer().has(BORROWED);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean ownsItem(ItemStack item, int slot) {
		var policy = BloodGate.TempArmor_ownsItem;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> newArmor[slot] != null;
		        case 2 -> newArmor[slot].equals(item);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Negative means a duplicate or changed token. Never use that drop as proof of displacement. */
	private static int removeBorrowedDrops(List<ItemStack> drops, ItemStack installed) {
		if (drops == null) return 0;
		String token = tag(installed);
		if (token == null) return -1;
		int matches = 0;
		for (var it = drops.iterator(); it.hasNext();) {
			var item = it.next();
			if (!token.equals(tag(item))) continue;
			int evidence = BloodRules.vest_drop(matches, installed.equals(item));
			if ((evidence & 1) != 0) it.remove();
			matches = evidence >> 1;
		}
		return matches;
	}

	/** Use identical evidence for a live layer and a saved piece whose owner has not resumed. */
	static void settlePlayerDeath(Player player, int slot, ItemStack installed, ItemStack original,
			byte[] receipt, List<ItemStack> drops, boolean keepInventory) {
		int dropped = removeBorrowedDrops(drops, installed);
		var current = clean(player.getInventory().getItem(SLOTS[slot]));
		boolean ours = installed.equals(current);
		int settlement = BloodRules.terrain_death_armor(dropped, ours, current == null, keepInventory, original != null);
		var gate2352 = BloodGate.TempArmor_settlePlayerDeath_gate1.observe(settlement == 0);
		if (gate2352.probe == 2) gate2352 = gate2352.observe(EquipmentRecovery.duplicate(player, installed, ours));
		if (gate2352.accept()) return;
		var liveBranch673 = BloodGate.TempArmor_settlePlayerDeath_branch1.observe(EquipmentRecovery.exchange(player, slot, current, settlement == 1 ? original : null, receipt, null));
		if (liveBranch673.probe == 2) liveBranch673 = liveBranch673.observe(settlement == 2);
		if (liveBranch673.accept()) drops.add(original.clone());
	}

	/** Restore only provable, inactive player slots from the native player save. */
	public static void recover(Player player) {
		EquipmentRecovery.recover(player);
	}

	private static TempArmor owner(List<TempArmor> layers, int slot) {
		var gate2353 = BloodGate.TempArmor_owner_gate1.observe(layers == null);
		if (gate2353.probe == 2) gate2353 = gate2353.observe(slot < 0);
		if (gate2353.probe == 3) gate2353 = gate2353.observe(slot >= SLOTS.length);
		if (gate2353.accept()) return null;
		int index = visibleSlots(layers)[slot];
		return index < 0 ? null : layers.get(index);
	}

	// Resolve all four slot owners before receipt preparation. Discard these
	// indices before any write, which can run a nested equipment callback.
	private static int[] visibleSlots(List<TempArmor> layers) {
		return visibleSlots(layers, null, null);
	}

	private static int[] visibleSlots(List<TempArmor> layers, TempArmor writer, ItemStack[] next) {
		int[] masks = new int[layers.size()];
		int writing = -1, incoming = 0;
		if (next != null) for (int i = 0; i < next.length; i++) if (next[i] != null) incoming |= 1 << i;
		for (int i = 0; i < masks.length; i++) {
			if (layers.get(i) == writer) writing = i;
			var items = layers.get(i).newArmor;
			for (int slot = 0; slot < SLOTS.length; slot++)
				if (items[slot] != null) masks[i] |= 1 << slot;
		}
		int[] owners = new int[SLOTS.length * 2 + masks.length];
		if (!BloodRules.vest_slots(masks, writing, incoming, owners)) throw new IllegalStateException("Invalid equipment layout");
		return owners;
	}

	public static boolean covers(LivingEntity entity, int slot) {
		return owner(INSTANCES.get(entity), slot) != null;
	}

	public void setArmor(final ItemStack[] armor) {
		var layers = INSTANCES.get(entity);
		var liveBranch674 = BloodGate.TempArmor_setArmor_branch1.observe(layers == null);
		if (liveBranch674.probe == 2) liveBranch674 = liveBranch674.observe(layers.getLast() != this);
		if (liveBranch674.accept()) return;
		if (!trySetArmor(armor)) revert();
	}

	/** A rejected extension must not consume a clip or remove already approved bands. */
	public boolean trySetArmor(final ItemStack[] armor) {
		var layers = INSTANCES.get(entity);
		var liveBranch675 = BloodGate.TempArmor_trySetArmor_branch1.observe(layers == null);
		if (liveBranch675.probe == 2) liveBranch675 = liveBranch675.observe(layers.getLast() != this);
		if (liveBranch675.accept()) return false;
		var equipment = entity.getEquipment();
		if (equipment == null || armor != null && armor.length != SLOTS.length
				|| entity instanceof Player player && (!player.isOnline() || player.isDead() || Bukkit.getPlayer(player.getUniqueId()) != player)) {
			return false;
		}
		ItemStack[] next = new ItemStack[4];
		ItemStack[] current = new ItemStack[4];
		byte[][] prepared = new byte[4][];
		int[] slots = visibleSlots(layers);
		// Preflight every requested slot before changing the first one. Uncovered
		// slots and unrelated pending records do not block a partial armor set.
		for (int i = 0; i < SLOTS.length; i++) {
			next[i] = armor == null ? null : clean(armor[i]);
			var gate2354 = BloodGate.TempArmor_trySetArmor_gate1.observe(next[i] == null);
			if (gate2354.probe == 2) gate2354 = gate2354.observe(newArmor[i] == null);
			if (gate2354.accept()) continue;
			TempArmor visible = slots[i] < 0 ? null : layers.get(slots[i]);
			current[i] = clean(equipment.getItem(SLOTS[i]));
			boolean matched = visible != null && visible.ownsItem(current[i], i);
			boolean borrowed = visible == null && isBorrowed(current[i]);
			boolean receipt = true, duplicate = false;
			if ((matched || visible == null && !borrowed) && entity instanceof Player player) {
				receipt = EquipmentRecovery.matches(player, i, visible == null ? null : visible.receipts[i]);
				var decision1130 = BloodGate.TempArmor_trySetArmor_decision1.observe(receipt);
				if (decision1130.probe == 2) decision1130 = decision1130.observe(visible != null);
				if (decision1130.probe == 3) decision1130 = decision1130.observe(EquipmentRecovery.duplicate(player, current[i], true));
				duplicate = decision1130.accept();
			}
			int plan = BloodRules.recover_preflight(visible != null, matched, borrowed, receipt, duplicate,
					next[i] != null, newArmor[i] != null);
			if (plan < 0) return false;
			if ((plan & BloodRules.RECOVER_OP_CAPTURE) != 0) oldArmor[i] = current[i];
			if ((plan & (BloodRules.RECOVER_OP_NEW_TOKEN | BloodRules.RECOVER_OP_REUSE_TOKEN)) == 0) continue;
			var meta = next[i].getItemMeta();
			meta.setUnbreakable(true);
			String token = (plan & BloodRules.RECOVER_OP_NEW_TOKEN) != 0 ? UUID.randomUUID().toString() : tag(newArmor[i]);
			meta.getPersistentDataContainer().set(BORROWED, PersistentDataType.STRING, token);
			if (!next[i].setItemMeta(meta)) return false;
			if (entity instanceof Player player) {
				prepared[i] = EquipmentRecovery.prepare(player, i, oldArmor[i], next[i]);
				if (prepared[i] == null) return false;
			}
		}

		for (int i = 0; i < SLOTS.length && INSTANCES.get(entity) == layers && layers.getLast() == this; i++) {
			if (Objects.equals(newArmor[i], next[i])) continue;
			slots = visibleSlots(layers, this, next);
			var previous = slots[i] == -1 ? null : layers.get(slots[i]);
			int source = slots[i + SLOTS.length];
			var wanted = switch (source) {
				case -2 -> next[i];
				case -1 -> oldArmor[i];
				default -> layers.get(source).newArmor[i];
			};
			if (entity instanceof Player player) {
				var after = switch (source) {
					case -2 -> prepared[i];
					case -1 -> null;
					default -> layers.get(source).receipts[i];
				};
				if (!EquipmentRecovery.exchange(player, i, current[i], wanted, previous == null ? null : previous.receipts[i], after)) {
					revert();
					return false;
				}
			} else {
				equipment.setItem(SLOTS[i], clean(wanted));
				if (!Objects.equals(clean(equipment.getItem(SLOTS[i])), wanted)) { revert(); return false; }
			}
			newArmor[i] = next[i];
			receipts[i] = prepared[i];
		}
		return getVisibleTempArmor(entity) == this;
	}

	/**
	 * Sets whether the ability that created the TempArmor should be forcefully
	 * removed if the armor is forced to be reverted. Such cases are things like
	 * on player death, etc.
	 *
	 * @param bool
	 */
	public void setRemovesAbilityOnForceRevert(final boolean bool) {
		this.removeAbilOnForceRevert = bool;
	}

	public void revert() {
		revert(null, true);
	}
	
	/**
	 * Destroys the TempArmor instance and removes it from the display queue.
	 * <br>
	 * <br>
	 * Will also restore the player's armor to the state it was before any
	 * TempArmor instance was started, if the display queue is empty.
	 * 
	 * @param drops A list of drops to filter temporary armor from when reverting, null if n/a
	 * @param keepInv Whether the keepInventory gamerule is on
	 */
	public void revert(List<ItemStack> drops, boolean keepInv) {
		var layers = INSTANCES.get(entity);
		var liveBranch676 = BloodGate.TempArmor_revert_branch1.observe(layers == null);
		if (liveBranch676.probe == 2) liveBranch676 = liveBranch676.observe(layers.contains(this));
		if (liveBranch676.accept()) return;
		// Death displaces every layer at once. Settle each actually borrowed slot once,
		// before an ability's removal callback can retire a sibling without its drop list.
		var before = List.copyOf(layers);
		if (drops != null) layers.clear();
		else layers.remove(this);
		if (layers.isEmpty()) INSTANCES.remove(entity, layers);

		var equipment = entity.getEquipment();
		for (int i = 0; i < SLOTS.length; i++) {
			TempArmor previous = owner(before, i);
			TempArmor visible = owner(layers, i);
			if (previous == visible) continue;
			ItemStack current = equipment == null ? null : clean(equipment.getItem(SLOTS[i]));
			ItemStack original = oldArmor[i];
			boolean ours = previous.ownsItem(current, i);
			boolean playerSlot = entity instanceof Player;
			int dropped = playerSlot ? 0 : removeBorrowedDrops(drops, previous.newArmor[i]);
			int action = BloodRules.recover_retire_slot(playerSlot, drops != null, keepInv, equipment != null,
					ours, current == null, dropped, original != null);
			if (action == BloodRules.RECOVER_OP_PLAYER_DEATH) {
				settlePlayerDeath((Player) entity, i, previous.newArmor[i], original, previous.receipts[i], drops, keepInv);
			} else if (action == BloodRules.RECOVER_OP_PLAYER_EXCHANGE) {
				var player = (Player) entity;
				if (!EquipmentRecovery.duplicate(player, previous.newArmor[i], true))
					EquipmentRecovery.exchange(player, i, current, visible == null ? original : visible.newArmor[i],
							previous.receipts[i], visible == null ? null : visible.receipts[i]);
			} else if (action == BloodRules.RECOVER_OP_MOB_RESTORE) {
				equipment.setItem(SLOTS[i], clean(visible == null ? original : visible.newArmor[i]));
			} else {
				if ((action & BloodRules.RECOVER_OP_MOB_DROP) != 0) drops.add(original.clone());
				if ((action & BloodRules.RECOVER_OP_MOB_CLEAR) != 0) equipment.setItem(SLOTS[i], null);
			}
		}
		for (TempArmor retired : drops == null ? List.of(this) : before) {
			var effectGate454 = BloodGate.TempArmor_revert_effect1.observe(retired.removeAbilOnForceRevert);
			if (effectGate454.probe == 2) effectGate454 = effectGate454.observe(retired.ability != null);
			if (effectGate454.probe == 3) effectGate454 = effectGate454.observe(retired.ability.isRemoved());
			if (effectGate454.accept())
				retired.ability.remove();
		}
	}

	public static void cleanup() {
		long tick = CoreAbility.getCurrentTick();
		for (LivingEntity entity : List.copyOf(INSTANCES.keySet())) {
			var layers = INSTANCES.get(entity);
			if (layers == null) continue;
			var equipment = entity.getEquipment();
			int[] slots = null;
			for (TempArmor armor : List.copyOf(layers)) {
				int inspect = -1, confirmed = 0;
				var gate2355 = BloodGate.TempArmor_cleanup_gate1.observe(equipment != null);
				if (gate2355.probe == 2) gate2355 = gate2355.observe(entity.isValid());
				if (gate2355.probe == 3) gate2355 = gate2355.observe(entity.isDead());
				if (gate2355.accept()) {
					if (slots == null) slots = visibleSlots(layers);
					int layer = 0;
					while (layer < layers.size() && layers.get(layer) != armor) layer++;
					inspect = layer == layers.size() ? 0 : slots[SLOTS.length * 2 + layer];
					for (int i = 0; i < SLOTS.length; i++) {
						if ((inspect & (1 << i)) == 0) continue;
						if (!armor.ownsItem(equipment.getItem(SLOTS[i]), i)) break;
						confirmed |= 1 << i;
					}
				}
				if (BloodRules.vest_retire(tick, armor.startTick, armor.duration, inspect, confirmed)) {
					slots = null; // Reversion may trigger a nested equipment write.
					armor.revert();
				}
			}
		}
	}

	/**
	 * Reverts all TempArmor instances. <b>Should only be used on server
	 * shutdown!</b>
	 */
	public static void revertAll() {
		for (final LivingEntity entity : List.copyOf(INSTANCES.keySet())) {
			for (TempArmor armor : getTempArmorList(entity)) armor.revert();
		}
	}

	/**
	 * Whether the player is currently wearing temporary armor
	 *
	 * @param entity The entity
	 * @return If the entity has temporary armor on
	 */
	public static boolean hasTempArmor(final LivingEntity entity) {
		var policy = BloodGate.TempArmor_hasTempArmor;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> INSTANCES.containsKey(entity);
		        case 2 -> INSTANCES.get(entity).isEmpty();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/**
	 * Returns the temporary armor the player is currently wearing
	 *
	 * @param entity The entity
	 * @return The TempArmor the entity is wearing, or <code>null</code> if they
	 *         aren't wearing any.
	 */
	public static TempArmor getVisibleTempArmor(final LivingEntity entity) {
		if (!TempArmor.hasTempArmor(entity)) {
			return null;
		}
		return INSTANCES.get(entity).getLast();
	}

	public static List<TempArmor> getTempArmorList(final LivingEntity entity) {
		if (!TempArmor.hasTempArmor(entity)) {
			return Collections.emptyList();
		}
		return new ArrayList<>(INSTANCES.get(entity));
	}

	@Override
	public String toString() {
		return ToStringBuilder.reflectionToString(this, ToStringStyle.MULTI_LINE_STYLE);
	}
}
