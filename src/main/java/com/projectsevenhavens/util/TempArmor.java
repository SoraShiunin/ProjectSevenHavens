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
		if (duration <= 0) {
			duration = defaultDuration;
		}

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
		if (layers == null || !layers.contains(this)) return newDrops;
		for (int i = 0; i < SLOTS.length; i++) {
			var owner = owner(layers, i);
			if (owner == null) continue;
			int count = removeBorrowedDrops(newDrops, owner.newArmor[i]);
			if (count != 1 || oldArmor[i] == null) continue;
			if (entity instanceof Player player) {
				var current = clean(player.getInventory().getItem(SLOTS[i]));
				if (current != null && !owner.ownsItem(current, i) || !EquipmentRecovery.matches(player, i, owner.receipts[i])
						|| EquipmentRecovery.duplicate(player, owner.newArmor[i], current != null)) continue;
			}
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
		if (item == null || !item.hasItemMeta()) return null;
		var data = item.getItemMeta().getPersistentDataContainer();
		return data.has(BORROWED, PersistentDataType.STRING) ? data.get(BORROWED, PersistentDataType.STRING) : null;
	}

	public static boolean isBorrowed(ItemStack item) {
		return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(BORROWED);
	}

	private boolean ownsItem(ItemStack item, int slot) {
		return newArmor[slot] != null && newArmor[slot].equals(item);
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
			if (installed.equals(item)) {
				it.remove();
				matches = matches == 0 ? 1 : -1;
			} else matches = -1;
		}
		return matches;
	}

	/** Use identical evidence for a live layer and a saved piece whose owner has not resumed. */
	static void settlePlayerDeath(Player player, int slot, ItemStack installed, ItemStack original,
			byte[] receipt, List<ItemStack> drops, boolean keepInventory) {
		int dropped = removeBorrowedDrops(drops, installed);
		var current = clean(player.getInventory().getItem(SLOTS[slot]));
		boolean ours = installed.equals(current);
		if (dropped < 0 || !ours && (current != null || dropped != 1)
				|| EquipmentRecovery.duplicate(player, installed, ours)) return;
		if (EquipmentRecovery.exchange(player, slot, current, keepInventory ? original : null, receipt, null)
				&& !keepInventory && original != null) drops.add(original.clone());
	}

	/** Restore only provable, inactive player slots from the native player save. */
	public static void recover(Player player) {
		EquipmentRecovery.recover(player);
	}

	private static TempArmor owner(List<TempArmor> layers, int slot) {
		if (layers == null || slot < 0 || slot >= SLOTS.length) return null;
		for (int i = layers.size() - 1; i >= 0; i--) {
			TempArmor layer = layers.get(i);
			if (layer.newArmor[slot] != null) return layer;
		}
		return null;
	}

	public static boolean covers(LivingEntity entity, int slot) {
		return owner(INSTANCES.get(entity), slot) != null;
	}

	public void setArmor(final ItemStack[] armor) {
		var layers = INSTANCES.get(entity);
		if (layers == null || layers.getLast() != this) return;
		if (!trySetArmor(armor)) revert();
	}

	/** A rejected extension must not consume a clip or remove already approved bands. */
	public boolean trySetArmor(final ItemStack[] armor) {
		var layers = INSTANCES.get(entity);
		if (layers == null || layers.getLast() != this) return false;
		var equipment = entity.getEquipment();
		if (equipment == null || armor != null && armor.length != SLOTS.length
				|| entity instanceof Player player && (!player.isOnline() || player.isDead() || Bukkit.getPlayer(player.getUniqueId()) != player)) {
			return false;
		}
		ItemStack[] next = new ItemStack[4];
		ItemStack[] current = new ItemStack[4];
		byte[][] prepared = new byte[4][];
		// Preflight every requested slot before changing the first one. Uncovered
		// slots and unrelated pending records do not block a partial armor set.
		for (int i = 0; i < SLOTS.length; i++) {
			next[i] = armor == null ? null : clean(armor[i]);
			if (next[i] == null && newArmor[i] == null) continue;
			TempArmor visible = owner(layers, i);
			current[i] = clean(equipment.getItem(SLOTS[i]));
			if (visible != null && !visible.ownsItem(current[i], i)
					|| visible == null && isBorrowed(current[i])
					|| entity instanceof Player player && (!EquipmentRecovery.matches(player, i, visible == null ? null : visible.receipts[i])
							|| visible != null && EquipmentRecovery.duplicate(player, current[i], true))) {
				return false;
			}
			if (visible == null) oldArmor[i] = current[i];
			if (next[i] == null) continue;
			var meta = next[i].getItemMeta();
			meta.setUnbreakable(true);
			String token = newArmor[i] == null ? UUID.randomUUID().toString() : tag(newArmor[i]);
			meta.getPersistentDataContainer().set(BORROWED, PersistentDataType.STRING, token);
			if (!next[i].setItemMeta(meta)) return false;
			if (entity instanceof Player player) {
				prepared[i] = EquipmentRecovery.prepare(player, i, oldArmor[i], next[i]);
				if (prepared[i] == null) return false;
			}
		}

		for (int i = 0; i < SLOTS.length && INSTANCES.get(entity) == layers && layers.getLast() == this; i++) {
			if (Objects.equals(newArmor[i], next[i])) continue;
			var previous = owner(layers, i);
			var beneath = owner(layers.subList(0, layers.size() - 1), i);
			var wanted = next[i] != null ? next[i] : beneath == null ? oldArmor[i] : beneath.newArmor[i];
			if (entity instanceof Player player) {
				var after = next[i] != null ? prepared[i] : beneath == null ? null : beneath.receipts[i];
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
		if (layers == null || !layers.contains(this)) return;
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
			if (entity instanceof Player player) {
				if (drops != null) {
					settlePlayerDeath(player, i, previous.newArmor[i], original, previous.receipts[i], drops, keepInv);
				} else if (ours && !EquipmentRecovery.duplicate(player, previous.newArmor[i], true)) {
					EquipmentRecovery.exchange(player, i, current, visible == null ? original : visible.newArmor[i],
							previous.receipts[i], visible == null ? null : visible.receipts[i]);
				}
			} else {
				int dropped = removeBorrowedDrops(drops, previous.newArmor[i]);
				if (drops != null && !keepInv) {
					if (dropped == 1 && original != null) drops.add(original.clone());
					if (ours) equipment.setItem(SLOTS[i], null);
				} else if (equipment != null && (ours || current == null)) {
					equipment.setItem(SLOTS[i], clean(visible == null ? original : visible.newArmor[i]));
				}
			}
		}
		for (TempArmor retired : drops == null ? List.of(this) : before) {
			if (retired.removeAbilOnForceRevert && retired.ability != null && !retired.ability.isRemoved())
				retired.ability.remove();
		}
	}

	public static void cleanup() {
		long tick = CoreAbility.getCurrentTick();
		for (LivingEntity entity : List.copyOf(INSTANCES.keySet())) {
			var layers = INSTANCES.get(entity);
			if (layers == null) continue;
			var equipment = entity.getEquipment();
			for (TempArmor armor : List.copyOf(layers)) {
				boolean lost = equipment == null || !entity.isValid() || entity.isDead();
				for (int i = 0; !lost && i < SLOTS.length; i++)
					lost = owner(layers, i) == armor && !armor.ownsItem(equipment.getItem(SLOTS[i]), i);
				if (lost || tick - armor.startTick > (armor.duration - 1L) / 50L) armor.revert();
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
		return INSTANCES.containsKey(entity) && !INSTANCES.get(entity).isEmpty();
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
