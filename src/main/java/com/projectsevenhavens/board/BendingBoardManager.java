package com.projectsevenhavens.board;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.storage.DBConnection;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import net.md_5.bungee.api.ChatColor;

/**
 * Manages every individual {@link BendingBoard}
 */
public final class BendingBoardManager {
	
	private BendingBoardManager() {}
	
	private static final NamespacedKey BOARD_PREFERENCE = new NamespacedKey("projectsevenhavens", "bending_board_visible");
	private static final Set<String> disabledWorlds = new HashSet<>();
	private static final Map<String, ChatColor> trackedCooldowns = new ConcurrentHashMap<>();
	private static final Set<UUID> disabledPlayers = Collections.synchronizedSet(new HashSet<>());
	private static final Map<Player, BendingBoard> scoreboardPlayers = new ConcurrentHashMap<>();

	public static Function<BendingPlayer, BendingBoard> boardSupplier = BendingBoard::new;

	private static boolean enabled;

	public static void setup() {
		loadDisabledPlayers();
		initialize();
		Bukkit.getOnlinePlayers().forEach(BendingBoardManager::changeWorld);
	}

	public static void reload() {
		scoreboardPlayers.values().forEach(BendingBoard::destroy);
		scoreboardPlayers.clear();
		initialize();
		Bukkit.getOnlinePlayers().forEach(BendingBoardManager::changeWorld);
	}

    public static void shutdown() {
        scoreboardPlayers.values().forEach(BendingBoard::destroy);
        scoreboardPlayers.clear();
    }

	public static void refreshStatus() {
		scoreboardPlayers.values().forEach(BendingBoard::refreshStatus);
	}

	private static void initialize() {
		enabled = ConfigManager.ownerSettings().getBoolean("Properties.BendingBoard");
		
		disabledWorlds.clear();
		disabledWorlds.addAll(ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds"));
		
		ConfigurationSection section = ConfigManager.languageConfig.get().getConfigurationSection("Board.Extras");
		if (section != null) {

			for (String key : section.getKeys(false)) {
				try {
					trackedCooldowns.put(key, ChatColor.of(section.getString(key)));
				} catch (Exception e) {
					ProjectSevenHavens.plugin.getLogger().warning("Couldn't parse color from 'Board.Extras." + key + "', using white.");
					trackedCooldowns.put(key, ChatColor.WHITE);
				}
			}
		}
	}
	
	/**
	 * Check if the player has the BendingBoard toggled off (disabled)
	 * @param player {@link Player} to check toggled
	 * @return true if player has the BendingBoard toggled off
	 */
	public static boolean isDisabled(Player player) {
		Byte preference = player.getPersistentDataContainer().get(BOARD_PREFERENCE, PersistentDataType.BYTE);
		return preference == null ? disabledPlayers.contains(player.getUniqueId()) : preference == 0;
	}

	public static void changeWorld(Player player) {
		getBoard(player).ifPresent((b) -> b.setVisible(!disabledWorlds.contains(player.getWorld().getName())));
	}

	/**
	 * Toggles the bendingboard for the given player if the board is enabled and they are in a bending enabled world
	 * @param player Player with the bendingboard
	 * @param force True to ignore the enabled conditions and force a toggle update
	 */
	public static void toggleBoard(Player player, boolean force) {
		if (!force && (!enabled || disabledWorlds.contains(player.getWorld().getName()))) {
			ChatUtil.sendBrandingMessage(player, ChatColor.RED + ConfigManager.languageConfig.get().getString("Commands.Board.Disabled"));
			return;
		}

        boolean show = isDisabled(player);
        player.getPersistentDataContainer().set(BOARD_PREFERENCE, PersistentDataType.BYTE, (byte) (show ? 1 : 0));
        if (show) {
            changeWorld(player);
            ChatUtil.sendBrandingMessage(player, ChatColor.GREEN + ConfigManager.languageConfig.get().getString("Commands.Board.ToggledOn"));
        } else {
            var board = scoreboardPlayers.remove(player);
            if (board != null) board.destroy();
            ChatUtil.sendBrandingMessage(player, ChatColor.RED + ConfigManager.languageConfig.get().getString("Commands.Board.ToggledOff"));
        }
	}

	/**
	 * Gets the player's bendingboard if not disabled for some reason, and if it does not exist but
	 * should one will be created and stored for them
	 * @param player the player to get the bendingboard of
	 * @return empty if the board is disabled
	 */
	public static Optional<BendingBoard> getBoard(Player player) {
		if (!enabled || isDisabled(player) || !player.hasPermission("bending.command.board")) {
			return Optional.empty();
		}

		if (!player.isOnline()) {
			return Optional.empty();
		}

		if (!scoreboardPlayers.containsKey(player)) {
			BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			if (bPlayer == null) {
				return Optional.empty();
			}
			
			scoreboardPlayers.put(player, boardSupplier.apply(bPlayer));
		}

		return Optional.of(scoreboardPlayers.get(player));
	}

	/**
	 * Sets the bendingboard to match the player's current slots, update the active slot, and match cooldowns
	 * @param player Player with the bendingboard, silently ignored if board is disabled
	 */
	public static void updateAllSlots(Player player) {
		getBoard(player).ifPresent(BendingBoard::updateAll);
	}

	/**
	 * Update the player's bendingboard based on the given information.
	 * <ul>
	 * <li>If the player has a multiability bound, all slots will be updated
	 * <li>If the name is null or empty, the given slot is cleared
	 * <li>Combos or names without an ability are updated on the extras portion
	 * <li>The specific slot is updated if is in bounds [1, 9]
	 * <li>The given ability name is set to match forceCooldown
	 * </ul>
	 * <br>
	 * @param player Player with the bendingboard, silently ignored if board is disabled
	 * @param name Name of the ability being affected
	 * @param forceCooldown Force if the name is strikethroughed on the board
	 * @param slot Slot being affected, use 0 if more than one slot is involved
	 */
	public static void updateBoard(Player player, String name, boolean forceCooldown, int slot) {
		getBoard(player).ifPresent((board) -> {
			if (MultiAbilityManager.hasMultiAbilityBound(player)) {
				scoreboardPlayers.get(player).updateAll();
			}
			
			if (name == null || name.isEmpty()) {
				scoreboardPlayers.get(player).clearSlot(slot);
				return;
			}
			
			CoreAbility coreAbility = CoreAbility.getAbility(name);
			if (coreAbility instanceof ComboAbility) {
				scoreboardPlayers.get(player).updateMisc(name, coreAbility.getElement().getColor(), forceCooldown);
			} else if (coreAbility == null && trackedCooldowns.containsKey(name)) {
				scoreboardPlayers.get(player).updateMisc(name, trackedCooldowns.get(name), forceCooldown);
			} else if (coreAbility != null && slot > 0) {
				scoreboardPlayers.get(player).setSlot(slot, name, forceCooldown);
			} else {
				scoreboardPlayers.get(player).setAbilityCooldown(name, forceCooldown);
			}
		});
	}

	/**
	 * Sets the active slot on the player's bendingboard
	 * @param player Player with the bendingboad, silently ignored if board is disabled
	 * @param newSlot New slot to be set as the active one
	 */
	public static void changeActiveSlot(Player player, int newSlot) {
		getBoard(player).ifPresent((board) -> board.setActiveSlot(newSlot));
	}
	

	/**
	 * Some abilities use internal cooldowns with custom names that don't correspond to bound abilities' names.
	 * Adds the internal cooldown name and color to the map of tracked abilities so as they can appear on the bending board.
	 * @param cooldownName the internal cooldown name
	 * @param color the color to use when rendering the board entry
	 */
	public static void addCooldownToTrack(String cooldownName, ChatColor color) {
		trackedCooldowns.put(cooldownName, color);
	}

	/**
	 * Load into memory the list of players who have toggled the bending board off.
	 */
    public static void loadDisabledPlayers() {
        Set<UUID> disabled = new HashSet<>();
        try (var statement = DBConnection.sql.getConnection().prepareStatement("SELECT uuid FROM psh_board WHERE enabled = 0");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) disabled.add(UUID.fromString(rows.getString("uuid")));
        } catch (SQLException failure) {
            ProjectSevenHavens.plugin.getLogger().warning("Could not read legacy bending board preferences: " + failure.getMessage());
            return;
        }
        disabledPlayers.clear();
        disabledPlayers.addAll(disabled);
    }

    /** Releases the owned scoreboard when the player leaves. */
    public static void clean(final Player player) {
        var board = scoreboardPlayers.remove(player);
        if (board != null) board.destroy();
    }
}