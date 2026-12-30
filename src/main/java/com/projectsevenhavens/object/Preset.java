package com.projectsevenhavens.object;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Base64;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.storage.DBConnection;
import com.projectsevenhavens.storage.PlayerProfile;
import com.projectsevenhavens.command.PresetCommand;
import com.projectsevenhavens.util.ChatUtil;

/**
 * A savable association of abilities and hotbar slots, stored per player.
 *
 * @author kingbirdy
 *
 */
public class Preset {
    public static final String OFFHAND_SWAP = "offhand_swap";

	/**
	 * ConcurrentHashMap that stores a list of every Player's {@link Preset
	 * presets}, keyed to their UUID
	 */
	public static Map<UUID, List<Preset>> presets = new ConcurrentHashMap<>();
	public static FileConfiguration config = ConfigManager.presetConfig.get();
	public static HashMap<String, ArrayList<String>> externalPresets = new HashMap<>();
	static String loadQuery = "SELECT * FROM psh_presets WHERE uuid = ?";
	static String deleteQuery = "DELETE FROM psh_presets WHERE uuid = ? AND name = ?";
	static String insertQuery = "INSERT INTO psh_presets (uuid, name, slot1, slot2, slot3, slot4, slot5, slot6, slot7, " +
			"slot8, slot9) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

	private final UUID uuid;
	private final HashMap<Integer, String> abilities;
	private final String name;

	/**
	 * Creates a new {@link Preset}
	 *
	 * @param uuid The UUID of the Player who the Preset belongs to
	 * @param name The name of the Preset
	 * @param abilities A HashMap of the abilities to be saved in the Preset,
	 *            keyed to the slot they're bound to
	 */
	public Preset(final UUID uuid, final String name, final HashMap<Integer, String> abilities) {
		this.uuid = uuid;
		this.name = name;
		this.abilities = abilities;
		if (!presets.containsKey(uuid)) {
			presets.put(uuid, new ArrayList<>());
		}
		presets.get(uuid).add(this);
	}

	/**
	 * Unload a Player's Presets from those stored in memory.
	 *
	 * @param player The Player who's Presets should be unloaded
	 */
	public static void unloadPreset(final Player player) {
		final UUID uuid = player.getUniqueId();
		loading.remove(uuid);
		presets.remove(uuid);
	}

	private static final Map<UUID, CompletableFuture<Map<String, HashMap<Integer, String>>>> loading = new HashMap<>();

	public static void loadPresets(final Player player) {
		UUID uuid = player.getUniqueId();
		var db = DBConnection.sql;
		var read = db.submit(connection -> {
			Map<String, HashMap<Integer, String>> saved = new java.util.LinkedHashMap<>();
			try (PreparedStatement ps = connection.prepareStatement(loadQuery)) {
				ps.setString(1, uuid.toString());
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						HashMap<Integer, String> moves = new HashMap<>();
						PlayerProfile.readSlots(rs, moves);
						saved.put(rs.getString("name"), moves);
					}
				}
			}
			return saved;
		});
		loading.put(uuid, read);
		read.whenComplete((rows, failure) -> {
			if (!ProjectSevenHavens.plugin.isEnabled()) return;
			org.bukkit.Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
				if (DBConnection.sql == db && loading.get(uuid) == read) ready(player);
			});
		});
	}

	/** Serialize a command arriving in the same tick as a login with the pending SQL read. */
	public static boolean ready(Player player) {
		UUID id = player.getUniqueId();
		var read = loading.get(id);
		if (read == null) return player.isOnline() && BendingPlayer.getBendingPlayer(player) != null;
		if (!read.isDone()) DBConnection.sql.flush();
		if (!player.isOnline() || !read.isDone() || read.isCompletedExceptionally()) return false;
		if (loading.remove(id, read)) {
			presets.remove(id);
			read.join().forEach((name, moves) -> new Preset(id, name, moves));
		}
		return true;
	}

	/** Personal presets can retain eligible operator binds. Shared presets keep the public roster. */
	public static boolean selectable(Player player, CoreAbility ability) {
		var policy = BloodGate.Preset_selectable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> selectable(ability);
		        case 2 -> com.projectsevenhavens.ability.util.ComboManager.canDebugBind(player, ability);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean selectable(CoreAbility ability) {
		if (ability == null) return false;
		boolean enabled = ability.isEnabled();
		return com.projectsevenhavens.util.BloodRules.profile_selectable(enabled, enabled && ability.isHiddenAbility(),
				ability instanceof com.projectsevenhavens.ability.PassiveAbility,
				ability instanceof com.projectsevenhavens.ability.ComboAbility);
	}

	/**
	 * Reload a Player's Presets from those stored in memory.
	 *
	 * @param player The Player who's Presets should be unloaded
	 */
	public static void reloadPreset(final Player player) {
		unloadPreset(player);
		loadPresets(player);
	}

	/** The offhand set occupies the first position even before the first successful exchange. */
	public static List<String> orderedNames(Player player) {
		List<String> names = new ArrayList<>();
		for (Preset preset : presets.getOrDefault(player.getUniqueId(), List.of())) {
			if (!OFFHAND_SWAP.equalsIgnoreCase(preset.name)) names.add(preset.name);
		}
		names.sort(String.CASE_INSENSITIVE_ORDER.thenComparing(java.util.Comparator.naturalOrder()));
		names.addFirst(OFFHAND_SWAP);
		return names;
	}

	public static boolean withinLimit(Player player, String name) {
		int limit = com.projectsevenhavens.GeneralMethods.getMaxPresets(player);
		return orderedNames(player).stream().limit(Math.max(0, limit)).anyMatch(name::equalsIgnoreCase);
	}

	public static boolean editingMode(Player player) {
		var policy = BloodGate.Preset_editingMode;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> MultiAbilityManager.hasMultiAbilityBound(player);
		        case 2 -> com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player);
		        case 3 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean current(Player player, BendingPlayer profile) {
		var policy = BloodGate.Preset_current;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> profile != null;
		        case 2 -> player.isOnline();
		        case 3 -> profile.getPlayer() == player;
		        case 4 -> profile == BendingPlayer.getBendingPlayer(player);
		        case 5 -> profile.isPermaRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** A missing move or a reentrant permission callback cannot leave a partial preset behind. */
	private static HashMap<Integer, String> validated(BendingPlayer profile, Map<Integer, String> slots) {
		HashMap<Integer, String> result = new HashMap<>();
		for (int slot = 1; slot <= 9; slot++) {
			String name = slots.get(slot);
			if (name == null || name.isBlank() || "null".equalsIgnoreCase(name)) continue;
			CoreAbility ability = CoreAbility.getAbility(name);
			if (!selectable(profile.getPlayer(), ability) || !profile.canBind(ability)) return null;
			result.put(slot, ability.getName());
		}
		return result;
	}

	public static boolean canSave(Player player, BendingPlayer profile, Map<Integer, String> slots) {
		var policy = BloodGate.Preset_canSave;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> current(player, profile);
		        case 2 -> editingMode(player);
		        case 3 -> validated(profile, slots) != null;
		        case 4 -> current(player, profile);
		        case 5 -> editingMode(player);
		        case 6 -> slots.equals(profile.savedBinds());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean equip(Player player, Map<Integer, String> slots, Preset source) {
		var profile = BendingPlayer.getBendingPlayer(player);
		if (!current(player, profile) || editingMode(player)) return false;
		var before = profile.savedBinds();
		var incoming = validated(profile, slots);
		if (incoming == null) return false;
		boolean live = current(player, profile);
		boolean editing = live && editingMode(player);
		if (!BloodRules.shared_equip(live, editing, live && !editing && before.equals(profile.savedBinds()),
				source != null, source == null || getPreset(player, source.name) == source,
				source == null || slots.equals(source.abilities))) return false;
		if (source != null && !withinLimit(player, source.name)) return false;
		profile.setAbilities(incoming);
		if (!current(player, profile)) return false;
		BendingBoardManager.updateAllSlots(player);
		return incoming.equals(profile.savedBinds());
	}

	/** Named presets are checked and equipped as a complete set. */
	public static boolean bindPreset(final Player player, final Preset preset) {
		var policy = BloodGate.Preset_bindPreset;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> preset != null;
		        case 2 -> withinLimit(player, preset.name);
		        case 3 -> equip(player, new HashMap<>(preset.abilities), preset);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/**
	 * Checks if a Preset with a certain name exists for a given Player.
	 *
	 * @param player The player who's Presets should be checked
	 * @param name The name of the Preset to look for
	 * @return true if the Preset exists, false otherwise
	 */
	public static boolean presetExists(final Player player, final String name) {
		if (!presets.containsKey(player.getUniqueId())) {
			return false;
		}
		boolean exists = false;
		for (final Preset preset : presets.get(player.getUniqueId())) {
			if (preset.name.equalsIgnoreCase(name)) {
				exists = true;
			}
		}
		return exists;
	}

	/**
	 * Gets a Preset for the specified Player.
	 *
	 * @param player The Player who's Preset should be gotten
	 * @param name The name of the Preset to get
	 * @return The Preset, if it exists, or null otherwise
	 */
	public static Preset getPreset(final Player player, final String name) {
		if (!presets.containsKey(player.getUniqueId())) {
			return null;
		}
		for (final Preset preset : presets.get(player.getUniqueId())) {
			if (preset.name.equalsIgnoreCase(name)) {
				return preset;
			}
		}
		return null;
	}

	public boolean replaceBindings(Map<Integer, String> bindings) {
		DBConnection.sql.flush();
        String update = "UPDATE psh_presets SET slot1=?, slot2=?, slot3=?, slot4=?, slot5=?, "
                + "slot6=?, slot7=?, slot8=?, slot9=? WHERE uuid=? AND name=?";
        try (var connection = DBConnection.sql.openTransactionConnection();
             var statement = connection.prepareStatement(update)) {
            for (int slot = 1; slot <= 9; slot++) statement.setString(slot, bindings.get(slot));
            statement.setString(10, uuid.toString());
            statement.setString(11, name);
            if (statement.executeUpdate() != 1) return false;
        } catch (SQLException failure) {
            ProjectSevenHavens.log.warning("Could not save preset for " + uuid + ": " + failure.getMessage());
            return false;
        }
        abilities.clear();
        abilities.putAll(bindings);
        return true;
    }

	private static final java.util.Set<UUID> swapping = new java.util.HashSet<>();

	public static boolean swapOffhand(Player player, BendingPlayer bender) {
		if (!org.bukkit.Bukkit.isPrimaryThread() || !current(player, bender)
				|| !BloodRules.shared_swap_ready(player.isDead(), bender.spiritSwitch().active(), bender.isToggled(),
						bender.getElements().size(), false, false, true, true, true)
				|| !player.hasPermission("bending.command.preset.bind") || !ready(player)
				|| !swapping.add(player.getUniqueId())) return false;
		try {
			return exchange(player, bender);
		} finally {
			swapping.remove(player.getUniqueId());
		}
	}

	private static boolean exchange(Player player, BendingPlayer bender) {
		String overlay = MultiAbilityManager.getBoundMultiAbility(player);
		if (overlay != null && !BloodRules.shared_overlay(overlay.chars().toArray())) return false;
		var overlayBinds = MultiAbilityManager.playerAbilities.get(player);
		var outgoing = bender.savedBinds();
		Preset cached = getPreset(player, OFFHAND_SWAP);
		Map<Integer, String> stored = cached == null ? Map.of() : new HashMap<>(cached.abilities);
		// Permission hooks can edit bindings. Run them before opening a SQL transaction.
		var incoming = validated(bender, stored);
		if (incoming == null || !current(player, bender)) return false;
		boolean switching = bender.spiritSwitch().active();
		if (!BloodRules.shared_swap_ready(player.isDead(), switching, bender.isToggled(), bender.getElements().size(),
				true, BendingPlayer.isWorldDisabled(player.getWorld()),
				overlayBinds == MultiAbilityManager.playerAbilities.get(player), outgoing.equals(bender.savedBinds()),
				cached == getPreset(player, OFFHAND_SWAP) && (cached == null || stored.equals(cached.abilities)))
				|| !player.hasPermission("bending.command.preset.bind") || !withinLimit(player, OFFHAND_SWAP)) return false;

		var db = DBConnection.sql;
		db.flush();
		String id = player.getUniqueId().toString();
		String storedName = cached == null ? OFFHAND_SWAP : cached.name;
		try (var connection = db.openTransactionConnection()) {
			connection.setAutoCommit(false);
			boolean committed = false;
			try {
				// Do not overwrite disabled or unknown addon binds omitted by the live registry.
				try (var read = connection.prepareStatement("SELECT * FROM psh_players WHERE uuid = ?")) {
					read.setString(1, id);
					try (var row = read.executeQuery()) {
						if (!row.next() || !matches(row, outgoing)) return false;
					}
				}
				boolean found = false;
				try (var read = connection.prepareStatement(loadQuery)) {
					read.setString(1, id);
					try (var rows = read.executeQuery()) {
						while (rows.next()) {
							if (!OFFHAND_SWAP.equalsIgnoreCase(rows.getString("name"))) continue;
							if (found || cached == null || !matches(rows, stored)) return false;
							found = true;
						}
					}
				}
				if (found != (cached != null)) return false;
				if (found) {
					try (var remove = connection.prepareStatement(deleteQuery)) {
						remove.setString(1, id);
						remove.setString(2, storedName);
						if (remove.executeUpdate() != 1) return false;
					}
				}
				try (var store = connection.prepareStatement(insertQuery);
					 var active = connection.prepareStatement("UPDATE psh_players SET slot1=?, slot2=?, slot3=?, slot4=?, slot5=?, slot6=?, slot7=?, slot8=?, slot9=? WHERE uuid=?")) {
					store.setString(1, id);
					store.setString(2, storedName);
					for (int slot = 1; slot <= 9; slot++) {
						store.setString(slot + 2, outgoing.get(slot));
						active.setString(slot, incoming.getOrDefault(slot, "null"));
					}
					active.setString(10, id);
					if (store.executeUpdate() != 1 || active.executeUpdate() != 1) return false;
				}
				connection.commit();
				committed = true;
			} finally {
				if (!committed) connection.rollback();
			}
		} catch (SQLException failure) {
			ProjectSevenHavens.log.warning("Could not exchange bending presets for " + id + ": " + failure.getMessage());
			return false;
		}
		if (cached == null) new Preset(player.getUniqueId(), storedName, outgoing);
		else {
			cached.abilities.clear();
			cached.abilities.putAll(outgoing);
		}
		bender.applyOffhandBinds(incoming);
		if (current(player, bender)) BendingBoardManager.updateAllSlots(player);
		return true;
	}

	private static boolean matches(ResultSet row, Map<Integer, String> expected) throws SQLException {
		for (int slot = 1; slot <= 9; slot++) {
			String move = PlayerProfile.savedAbilityName(row.getString("slot" + slot));
			if (move == null || move.isBlank() || "null".equalsIgnoreCase(move)) {
				if (expected.containsKey(slot)) return false;
			} else if (!move.equalsIgnoreCase(expected.get(slot))) return false;
		}
		return true;
	}

    public static void loadExternalPresets() {
        config = ConfigManager.presetConfig.get();
		final HashMap<String, ArrayList<String>> presets = new HashMap<String, ArrayList<String>>();
		for (String name : config.getKeys(false)) {
			String key = name.toLowerCase(java.util.Locale.ROOT);
			var slots = config.getStringList(name);
			if (slots.isEmpty() || slots.size() > 9) continue;
			if (ConfigManager.STARTER_PRESETS.containsKey(key)
					&& PlayerProfile.occupiedSlots(slots.toArray(String[]::new), true) == null) continue;
			var moves = new ArrayList<>(slots);
			moves.replaceAll(PlayerProfile::savedAbilityName);
			presets.put(key, moves);
		}
		externalPresets = presets;
	}

	public static boolean externalPresetExists(final String name) {
		for (final String preset : externalPresets.keySet()) {
			if (name.equalsIgnoreCase(preset)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Gets the contents of a Preset for the specified Player.
	 *
	 * @param player The Player who's Preset should be gotten
	 * @param name The name of the Preset who's contents should be gotten
	 * @return HashMap of ability names keyed to hotbar slots, if the Preset
	 *         exists, or null otherwise
	 */
	public static HashMap<Integer, String> getPresetContents(final Player player, final String name) {
		if (!presets.containsKey(player.getUniqueId())) {
			return null;
		}
		for (final Preset preset : presets.get(player.getUniqueId())) {
			if (preset.name.equalsIgnoreCase(name)) {
				return preset.abilities;
			}
		}
		return null;
	}

	public static boolean bindExternalPreset(final Player player, final String name) {
		if (name == null) return false;
		List<String> preset = externalPresets.get(name.toLowerCase(java.util.Locale.ROOT));
		if (preset == null || preset.size() > 9) return false;
		var incoming = new HashMap<Integer, String>();
		for (int i = 0; i < preset.size(); i++) incoming.put(i + 1, preset.get(i));
		return equip(player, incoming, null);
	}

	/**
	 * Deletes the Preset from the database.
	 */
	public CompletableFuture<Boolean> delete() {
		return persist(true);
	}

	private CompletableFuture<Boolean> persist(boolean delete) {
		final var db = DBConnection.sql;
		final var bindings = new HashMap<>(abilities);
		final var result = new CompletableFuture<Boolean>();
		db.submit(connection -> {
			try (PreparedStatement statement = connection.prepareStatement(delete ? deleteQuery : insertQuery)) {
				statement.setString(1, uuid.toString());
				statement.setString(2, name);
				if (!delete) {
					for (int slot = 1; slot <= 9; slot++) statement.setString(2 + slot, bindings.get(slot));
				}
				return statement.executeUpdate() == 1;
			}
		}).whenComplete((ok, failure) -> {
			if (!ProjectSevenHavens.plugin.isEnabled()) {
				result.cancel(false);
				return;
			}
			org.bukkit.Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
				if (DBConnection.sql != db) {
					result.cancel(false);
					return;
				}
				boolean success = failure == null && Boolean.TRUE.equals(ok);
				List<Preset> cached = presets.get(uuid);
				if (cached != null && delete == success) cached.remove(this);
				result.complete(success);
			});
		});
		return result;
	}

	/**
	 * Gets the name of the preset.
	 *
	 * @return The name of the preset
	 */
	public String getName() {
		return this.name;
	}

	/**
	 * Saves the Preset to the database async
	 */
	public CompletableFuture<Boolean> save(final Player player) {
		return persist(false);
	}

	/**
	 * Converts a preset to an encoded string that can be shared and imported
	 * @return Base64 encoded string representation of the preset
	 */
	public String exportToString() {
		StringBuilder data = new StringBuilder(name).append(":");

		for (int i = 1; i <= 9; i++) {
			if (abilities.containsKey(i) && abilities.get(i) != null) {
				data.append(i).append(",").append(abilities.get(i)).append(";");
			}
		}

		try (
				ByteArrayOutputStream bos = new ByteArrayOutputStream();
				DeflaterOutputStream dos = new DeflaterOutputStream(bos)
		) {
			dos.write(data.toString().getBytes(StandardCharsets.UTF_8));
			dos.close();
			return Base64.getEncoder().encodeToString(bos.toByteArray());
		} catch (IOException e) {
			e.printStackTrace();
			return null;
		}
	}

	/**
	 * Creates a preset from an encoded string
	 * @param player The player who will own this preset
	 * @param encodedString The encoded preset data
	 * @return The created Preset or null if invalid
	 */
	public static Preset importFromString(Player player, String encodedString) {
		if (encodedString == null || encodedString.length() > 16384) return null;
		try (
				ByteArrayInputStream bis = new ByteArrayInputStream(Base64.getDecoder().decode(encodedString));
				InflaterInputStream iis = new InflaterInputStream(bis);
				ByteArrayOutputStream bos = new ByteArrayOutputStream()
		) {
			byte[] buffer = new byte[1024];
			int len;
			while ((len = iis.read(buffer)) != -1) {
				if (bos.size() + len > 8192) return null;
				bos.write(buffer, 0, len);
			}

			String decodedString = bos.toString(StandardCharsets.UTF_8);
			String[] parts = decodedString.split(":", 2);
			if (parts.length != 2) {
				return null;
			}
			String presetName = parts[0];
			if (Preset.presetExists(player, presetName)) {
				ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Preset.ImportExists"));
				return null;
			}
			if (!PresetCommand.validName(presetName)) {
				return null;
			}

			HashMap<Integer, String> abilities = new HashMap<>();
			String bindings = parts[1];
			int[] units = new int[bindings.length() + 1];
			for (int i = 0; i < bindings.length(); i++) {
				char unit = bindings.charAt(i);
				int digit = Character.digit(unit, 10);
				units[i] = digit < 0 ? unit : '0' + digit;
			}
			units[bindings.length()] = ';';
			int length = com.projectsevenhavens.util.BloodRules.profile_import(units);
			for (int i = 0; i < length; i += 3) {
				int slot = units[i];
				String move = bindings.substring(units[i + 1], units[i + 2]);
				try {
					final CoreAbility coreAbil = CoreAbility.getAbility(PlayerProfile.savedAbilityName(move));
					if (!selectable(player, coreAbil)) {
						ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Preset.ImportAbilityNotFound").replace("{ability}", move));
						continue;
					}
					abilities.put(slot, coreAbil.getName());
				} catch (NumberFormatException ignored) {
					// Preserve per-entry failure handling for addon callbacks.
				}
			}
			if (abilities.isEmpty()) {
				return null;
			}
			return new Preset(player.getUniqueId(), presetName, abilities);
		} catch (IllegalArgumentException | IOException e) {
			return null;
		}
	}

	public HashMap<Integer, String> getAbilities() {
		return abilities;
	}

	public UUID getUUID() {
		return uuid;
	}
}
