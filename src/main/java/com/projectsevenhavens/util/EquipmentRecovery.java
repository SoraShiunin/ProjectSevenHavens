package com.projectsevenhavens.util;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ProjectSevenHavens;

/** The receipt and equipped item travel in the same native player save. No separate journal or forced save. */
final class EquipmentRecovery {
	private static final int VERSION = 1;
	private static final int ITEM_LIMIT = 32 * 1024;
	private static final int RECORD_LIMIT = 2 * ITEM_LIMIT + 128;
	private static final int HASH_SIZE = 32;
	private static final NamespacedKey ORIGINAL = new NamespacedKey(ProjectSevenHavens.plugin, "borrowed-armor-original");
	private static final NamespacedKey[] KEYS = new NamespacedKey[4];
	static {
		for (int i = 0; i < KEYS.length; i++) KEYS[i] = new NamespacedKey(ProjectSevenHavens.plugin, "armor-recovery-" + i);
	}

	private EquipmentRecovery() {}

	private record Proof(ItemStack original, ItemStack installed) {}

	// Only Spigot item components are parsed. No object stream, YAML tags or plugin class lookup.
	private static void writeItem(ByteBuffer data, ItemStack item) {
		if (item == null) {
			data.putInt(0);
			return;
		}
		String components = item.getType().getKey().toString() + item.getItemMeta().getAsComponentString();
		if (components.length() > ITEM_LIMIT || item.getAmount() < 1 || item.getAmount() > item.getMaxStackSize())
			throw new IllegalArgumentException("Unrepresentable armor");
		byte[] encoded = components.getBytes(StandardCharsets.UTF_8);
		if (encoded.length > ITEM_LIMIT) throw new IllegalArgumentException("Armor components too large");
		data.putInt(encoded.length).putInt(item.getAmount()).put(encoded);
	}

	private static ItemStack readItem(ByteBuffer data) {
		int length = data.getInt();
		if (length == 0) return null;
		if (length < 0 || length > ITEM_LIMIT || length > data.remaining() - 4)
			throw new IllegalArgumentException("Invalid armor components");
		int amount = data.getInt();
		byte[] encoded = new byte[length];
		data.get(encoded);
		String input = new String(encoded, StandardCharsets.UTF_8);
		if (!Arrays.equals(encoded, input.getBytes(StandardCharsets.UTF_8))) throw new IllegalArgumentException("Invalid armor text");
		var item = Bukkit.getItemFactory().createItemStack(input);
		if (item.getType().isAir() || amount < 1 || amount > item.getMaxStackSize())
			throw new IllegalArgumentException("Invalid armor amount");
		item.setAmount(amount);
		return item;
	}

	private static byte[] hash(byte[] bytes, int length) {
		try {
			var digest = MessageDigest.getInstance("SHA-256");
			digest.update(bytes, 0, length);
			return digest.digest();
		} catch (NoSuchAlgorithmException unavailable) {
			throw new IllegalStateException(unavailable);
		}
	}

	/** Refuse an unsupported original before any slot changes. The installed piece also identifies its displaced item. */
	static byte[] prepare(Player player, int slot, ItemStack original, ItemStack installed) {
		try {
			var data = ByteBuffer.allocate(RECORD_LIMIT);
			UUID id = player.getUniqueId();
			UUID token = UUID.fromString(TempArmor.tag(installed));
			data.put((byte) VERSION).put((byte) slot).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
			data.putLong(token.getMostSignificantBits()).putLong(token.getLeastSignificantBits());
			writeItem(data, original);
			var meta = installed.getItemMeta();
			meta.getPersistentDataContainer().set(ORIGINAL, PersistentDataType.BYTE_ARRAY, hash(data.array(), data.position()));
			if (!installed.setItemMeta(meta)) return null;
			writeItem(data, installed);
			data.put(hash(data.array(), data.position()));
			byte[] record = Arrays.copyOf(data.array(), data.position());
			var proof = decode(player, slot, record);
			return proof != null && Objects.equals(original, proof.original()) && installed.equals(proof.installed()) ? record : null;
		} catch (RuntimeException unsupported) {
			return null;
		}
	}

	private static Proof decode(Player player, int slot, byte[] record) {
		int end = record.length - HASH_SIZE;
		if (end < 42 || record.length > RECORD_LIMIT
				|| !MessageDigest.isEqual(hash(record, end), Arrays.copyOfRange(record, end, record.length))) return null;
		var data = ByteBuffer.wrap(record, 0, end);
		if (data.get() != VERSION || data.get() != slot
				|| !player.getUniqueId().equals(new UUID(data.getLong(), data.getLong()))) return null;
		String token = new UUID(data.getLong(), data.getLong()).toString();
		var original = readItem(data);
		byte[] reserved = hash(record, data.position());
		var installed = readItem(data);
		if (data.hasRemaining() || TempArmor.isBorrowed(original) || !token.equals(TempArmor.tag(installed))
				|| !Arrays.equals(reserved, installed.getItemMeta().getPersistentDataContainer().get(ORIGINAL, PersistentDataType.BYTE_ARRAY)))
			return null;
		return new Proof(original, installed);
	}

	static boolean matches(Player player, int slot, byte[] expected) {
		var data = player.getPersistentDataContainer();
		if (expected == null) return !data.has(KEYS[slot]);
		return data.has(KEYS[slot], PersistentDataType.BYTE_ARRAY)
				&& Arrays.equals(expected, data.get(KEYS[slot], PersistentDataType.BYTE_ARRAY));
	}

	/** A matching token elsewhere is a conflict, even if its item type or metadata has changed. */
	static boolean duplicate(Player player, ItemStack installed, boolean equipped) {
		String token = TempArmor.tag(installed);
		if (token == null || token.equals(TempArmor.tag(player.getItemOnCursor()))) return true;
		int allowed = equipped ? 1 : 0;
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getSize(); i++) {
			if (token.equals(TempArmor.tag(inventory.getItem(i))) && --allowed < 0) return true;
		}
		for (var item : player.getEnderChest().getContents()) if (token.equals(TempArmor.tag(item))) return true;
		var top = player.getOpenInventory().getTopInventory();
		if (!top.equals(inventory)) for (var item : top.getContents()) if (token.equals(TempArmor.tag(item))) return true;
		return allowed != 0;
	}

	/** The caller has already checked exact item ownership. Only replace the expected receipt. */
	static boolean exchange(Player player, int slot, ItemStack current, ItemStack wanted, byte[] before, byte[] after) {
		var gear = player.getInventory();
		var position = TempArmor.SLOTS[slot];
		if (!matches(player, slot, before) || !Objects.equals(current, TempArmor.clean(gear.getItem(position)))) return false;
		var data = player.getPersistentDataContainer();
		if (after != null) {
			// A covered layer may be revealed again only if its token has not escaped.
			if (before != null && !Objects.equals(TempArmor.tag(current), TempArmor.tag(wanted))
					&& duplicate(player, wanted, false)) return false;
			data.set(KEYS[slot], PersistentDataType.BYTE_ARRAY, after.clone());
		}
		try {
			gear.setItem(position, TempArmor.clean(wanted));
			if (!Objects.equals(wanted, TempArmor.clean(gear.getItem(position)))
					|| !matches(player, slot, after == null ? before : after)) return false;
			if (after == null) data.remove(KEYS[slot]);
			return true;
		} finally {
			// A refused equip that left the old piece in place must leave its proof in place too.
			if (after != null && matches(player, slot, after) && Objects.equals(current, TempArmor.clean(gear.getItem(position)))) {
				if (before == null) data.remove(KEYS[slot]);
				else data.set(KEYS[slot], PersistentDataType.BYTE_ARRAY, before.clone());
			}
		}
	}

	static void recover(Player player) {
		recover(player, null, true);
	}

	static void recover(Player player, List<ItemStack> drops, boolean keepInventory) {
		if (!player.isOnline() || drops == null && player.isDead() || Bukkit.getPlayer(player.getUniqueId()) != player) return;
		var data = player.getPersistentDataContainer();
		for (int i = 0; i < KEYS.length; i++) {
			if (TempArmor.covers(player, i) || !data.has(KEYS[i], PersistentDataType.BYTE_ARRAY)) continue;
			try {
				byte[] record = data.get(KEYS[i], PersistentDataType.BYTE_ARRAY);
				var proof = decode(player, i, record);
				if (proof == null) continue;
				if (drops != null) {
					TempArmor.settlePlayerDeath(player, i, proof.installed(), proof.original(), record, drops, keepInventory);
					continue;
				}
				var current = TempArmor.clean(player.getInventory().getItem(TempArmor.SLOTS[i]));
				boolean ours = proof.installed().equals(current);
				if (duplicate(player, proof.installed(), ours)) continue;
				if (ours) exchange(player, i, current, proof.original(), record, null);
				else if (Objects.equals(current, proof.original()) && matches(player, i, record)) data.remove(KEYS[i]);
			} catch (RuntimeException invalid) {
				// Keep malformed or no-longer-supported data fenced. Other slots remain independent.
			}
		}
	}
}
