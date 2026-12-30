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
		var effectGate442 = BloodGate.EquipmentRecovery_writeItem_effect1.observe(components.length() > ITEM_LIMIT);
		if (effectGate442.probe == 2) effectGate442 = effectGate442.observe(item.getAmount() < 1);
		if (effectGate442.probe == 3) effectGate442 = effectGate442.observe(item.getAmount() > item.getMaxStackSize());
		if (effectGate442.accept())
			throw new IllegalArgumentException("Unrepresentable armor");
		byte[] encoded = components.getBytes(StandardCharsets.UTF_8);
		if (encoded.length > ITEM_LIMIT) throw new IllegalArgumentException("Armor components too large");
		data.putInt(encoded.length).putInt(item.getAmount()).put(encoded);
	}

	private static ItemStack readItem(ByteBuffer data) {
		int length = data.getInt();
		if (length == 0) return null;
		var effectGate443 = BloodGate.EquipmentRecovery_readItem_effect1.observe(length < 0);
		if (effectGate443.probe == 2) effectGate443 = effectGate443.observe(length > ITEM_LIMIT);
		if (effectGate443.probe == 3) effectGate443 = effectGate443.observe(length > data.remaining() - 4);
		if (effectGate443.accept())
			throw new IllegalArgumentException("Invalid armor components");
		int amount = data.getInt();
		byte[] encoded = new byte[length];
		data.get(encoded);
		String input = new String(encoded, StandardCharsets.UTF_8);
		if (!Arrays.equals(encoded, input.getBytes(StandardCharsets.UTF_8))) throw new IllegalArgumentException("Invalid armor text");
		var item = Bukkit.getItemFactory().createItemStack(input);
		var effectGate444 = BloodGate.EquipmentRecovery_readItem_effect2.observe(item.getType().isAir());
		if (effectGate444.probe == 2) effectGate444 = effectGate444.observe(amount < 1);
		if (effectGate444.probe == 3) effectGate444 = effectGate444.observe(amount > item.getMaxStackSize());
		if (effectGate444.accept())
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
		var gate2329 = BloodGate.EquipmentRecovery_decode_gate1.observe(end < 42);
		if (gate2329.probe == 2) gate2329 = gate2329.observe(record.length > RECORD_LIMIT);
		if (gate2329.probe == 3) gate2329 = gate2329.observe(MessageDigest.isEqual(hash(record, end), Arrays.copyOfRange(record, end, record.length)));
		if (gate2329.accept()) return null;
		var data = ByteBuffer.wrap(record, 0, end);
		var gate2330 = BloodGate.EquipmentRecovery_decode_gate2.observe(data.get() != VERSION);
		if (gate2330.probe == 2) gate2330 = gate2330.observe(data.get() != slot);
		if (gate2330.probe == 3) gate2330 = gate2330.observe(player.getUniqueId().equals(new UUID(data.getLong(), data.getLong())));
		if (gate2330.accept()) return null;
		String token = new UUID(data.getLong(), data.getLong()).toString();
		var original = readItem(data);
		byte[] reserved = hash(record, data.position());
		var installed = readItem(data);
		var liveBranch663 = BloodGate.EquipmentRecovery_decode_branch1.observe(data.hasRemaining());
		if (liveBranch663.probe == 2) liveBranch663 = liveBranch663.observe(TempArmor.isBorrowed(original));
		if (liveBranch663.probe == 3) liveBranch663 = liveBranch663.observe(token.equals(TempArmor.tag(installed)));
		if (liveBranch663.probe == 4) liveBranch663 = liveBranch663.observe(Arrays.equals(reserved, installed.getItemMeta().getPersistentDataContainer().get(ORIGINAL, PersistentDataType.BYTE_ARRAY)));
		if (liveBranch663.accept())
			return null;
		return new Proof(original, installed);
	}

	static boolean matches(Player player, int slot, byte[] expected) {
		var data = player.getPersistentDataContainer();
		if (expected == null) return !data.has(KEYS[slot]);
		var decision1110 = BloodGate.EquipmentRecovery_matches_decision1.observe(data.has(KEYS[slot], PersistentDataType.BYTE_ARRAY));
		if (decision1110.probe == 2) decision1110 = decision1110.observe(Arrays.equals(expected, data.get(KEYS[slot], PersistentDataType.BYTE_ARRAY)));
		return decision1110.accept();
	}

	/** A matching token elsewhere is a conflict, even if its item type or metadata has changed. */
	static boolean duplicate(Player player, ItemStack installed, boolean equipped) {
		String token = TempArmor.tag(installed);
		var gate2331 = BloodGate.EquipmentRecovery_duplicate_gate1.observe(token == null);
		if (gate2331.probe == 2) gate2331 = gate2331.observe(token.equals(TempArmor.tag(player.getItemOnCursor())));
		if (gate2331.accept()) return true;
		int allowed = equipped ? 1 : 0;
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getSize(); i++) {
			var liveBranch664 = BloodGate.EquipmentRecovery_duplicate_branch1.observe(token.equals(TempArmor.tag(inventory.getItem(i))));
			if (liveBranch664.probe == 2) liveBranch664 = liveBranch664.observe(--allowed < 0);
			if (liveBranch664.accept()) return true;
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
		var gate2332 = BloodGate.EquipmentRecovery_exchange_gate1.observe(matches(player, slot, before));
		if (gate2332.probe == 2) gate2332 = gate2332.observe(Objects.equals(current, TempArmor.clean(gear.getItem(position))));
		if (gate2332.accept()) return false;
		var data = player.getPersistentDataContainer();
		if (after != null) {
			// A covered layer may be revealed again only if its token has not escaped.
			var liveBranch665 = BloodGate.EquipmentRecovery_exchange_branch1.observe(before != null);
			if (liveBranch665.probe == 2) liveBranch665 = liveBranch665.observe(Objects.equals(TempArmor.tag(current), TempArmor.tag(wanted)));
			if (liveBranch665.probe == 3) liveBranch665 = liveBranch665.observe(duplicate(player, wanted, false));
			if (liveBranch665.accept()) return false;
			data.set(KEYS[slot], PersistentDataType.BYTE_ARRAY, after.clone());
		}
		try {
			gear.setItem(position, TempArmor.clean(wanted));
			boolean equipped = Objects.equals(wanted, TempArmor.clean(gear.getItem(position)));
			boolean verified = equipped && matches(player, slot, after == null ? before : after);
			if (after != null) return verified;
			int outcome = BloodRules.recover_exchange(before != null, false, verified, false, equipped);
			if (outcome != 1) return false;
			data.remove(KEYS[slot]);
			return true;
		} finally {
			// A refused equip that left the old piece in place must leave its proof in place too.
			if (after != null) {
				boolean proofMatches = matches(player, slot, after);
				var decision1111 = BloodGate.EquipmentRecovery_exchange_decision1.observe(proofMatches);
				if (decision1111.probe == 2) decision1111 = decision1111.observe(Objects.equals(current, TempArmor.clean(gear.getItem(position))));
				boolean unchanged = decision1111.accept();
				switch (BloodRules.recover_exchange(before != null, true, proofMatches, unchanged, false)) {
					case 1 -> data.remove(KEYS[slot]);
					case 2 -> data.set(KEYS[slot], PersistentDataType.BYTE_ARRAY, before.clone());
				}
			}
		}
	}

	static void recover(Player player) {
		recover(player, null, true);
	}

	static void recover(Player player, List<ItemStack> drops, boolean keepInventory) {
		if (!BloodRules.recover_session(player.isOnline(), Bukkit.getPlayer(player.getUniqueId()) == player,
				player.isDead(), drops != null)) return;
		var data = player.getPersistentDataContainer();
		for (int i = 0; i < KEYS.length; i++) {
			var gate2333 = BloodGate.EquipmentRecovery_recover_gate1.observe(TempArmor.covers(player, i));
			if (gate2333.probe == 2) gate2333 = gate2333.observe(data.has(KEYS[i], PersistentDataType.BYTE_ARRAY));
			if (gate2333.accept()) continue;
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
				boolean conflict = duplicate(player, proof.installed(), ours);
				var decision1112 = BloodGate.EquipmentRecovery_recover_decision1.observe(conflict);
				if (decision1112.probe == 2) decision1112 = decision1112.observe(ours);
				if (decision1112.probe == 3) decision1112 = decision1112.observe(Objects.equals(current, proof.original()));
				boolean restored = decision1112.accept();
				var decision1113 = BloodGate.EquipmentRecovery_recover_decision2.observe(restored);
				if (decision1113.probe == 2) decision1113 = decision1113.observe(matches(player, i, record));
				boolean unchanged = decision1113.accept();
				switch (BloodRules.ledger_recover(conflict, ours, restored, unchanged)) {
					case 1 -> exchange(player, i, current, proof.original(), record, null);
					case 2 -> data.remove(KEYS[i]);
				}
			} catch (RuntimeException invalid) {
				// Keep malformed or no-longer-supported data fenced. Other slots remain independent.
			}
		}
	}
}
