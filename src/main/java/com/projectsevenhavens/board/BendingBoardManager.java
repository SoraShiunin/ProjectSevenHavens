package com.projectsevenhavens.board;

import com.projectsevenhavens.util.UiColors;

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
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

import net.md_5.bungee.api.ChatColor;

/**
 * Manages every individual {@link BendingBoard}
 */
public final class BendingBoardManager {
	
	private BendingBoardManager() {}
	
	private static final NamespacedKey BOARD_PREFERENCE = new NamespacedKey("projectsevenhavens", "bending_board_visible");
	private static final Set<String> disabledWorlds = new HashSet<>();
	private static final Map<String, ChatColor> trackedCooldowns = new ConcurrentHashMap<>();
	private static final Map<String, ChatColor> configuredCooldowns = new ConcurrentHashMap<>();
	private static final Set<UUID> disabledPlayers = Collections.synchronizedSet(new HashSet<>());
	private static final Map<Player, BendingBoard> scoreboardPlayers = new ConcurrentHashMap<>();

	public static Function<BendingPlayer, BendingBoard> boardSupplier = BendingBoard::new;

	private static boolean enabled;

	/** The sidebar uses a private scoreboard. Team rules still come from gameplay scoreboards. */
	public static boolean isTeammate(Player caster, Entity target) {
		return sharesTeam(caster, target, false);
	}

	public static boolean blocksFriendlyFire(Player caster, Entity target) {
		return sharesTeam(caster, target, true);
	}

	private static boolean sharesTeam(Player caster, Entity target, boolean checkFriendlyFire) {
		String entry = target instanceof Player ? target.getName() : target.getUniqueId().toString();
		Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
		if (teamed(main, caster, entry, checkFriendlyFire)) return true;
		BendingBoard sidebar = scoreboardPlayers.get(caster);
		Scoreboard personal = sidebar == null ? caster.getScoreboard() : sidebar.gameplayScoreboard();
		return personal != null && personal != main && teamed(personal, caster, entry, checkFriendlyFire);
	}

	private static boolean teamed(Scoreboard board, Player caster, String entry, boolean checkFriendlyFire) {
		var team = board.getEntryTeam(caster.getName());
		return team != null && team.hasEntry(entry) && (!checkFriendlyFire || !team.allowFriendlyFire());
	}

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
        ChatUtil.clearFeedback();
        scoreboardPlayers.values().forEach(BendingBoard::destroy);
        scoreboardPlayers.clear();
    }

	public static void refreshStatus() {
		if (enabled) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				if (!scoreboardPlayers.containsKey(player)) getBoard(player);
			}
		}
        scoreboardPlayers.forEach((player, board) -> {
            if (!eligible(player) || BendingPlayer.getBendingPlayer(player) != board.bendingPlayer) {
                if (scoreboardPlayers.remove(player, board)) board.destroy();
            } else {
                board.refreshVisibility();
            }
        });
	}

	private static void initialize() {
		enabled = ConfigManager.ownerSettings().getBoolean("Properties.BendingBoard");
		
		disabledWorlds.clear();
		disabledWorlds.addAll(ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds"));
		
		configuredCooldowns.clear();
		ConfigurationSection section = ConfigManager.languageConfig.get().getConfigurationSection("Board.Extras");
		if (section != null) {

			for (String key : section.getKeys(false)) {
				try {
					configuredCooldowns.put(key, ChatColor.of(section.getString(key)));
				} catch (Exception e) {
					ProjectSevenHavens.plugin.getLogger().warning("Couldn't parse color from 'Board.Extras." + key + "', using white.");
					configuredCooldowns.put(key, ChatColor.WHITE);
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
		var data = player.getPersistentDataContainer();
		if (data.has(BOARD_PREFERENCE, PersistentDataType.BYTE)) {
			byte preference = data.get(BOARD_PREFERENCE, PersistentDataType.BYTE);
			if (preference == 0 || preference == 1) return preference == 0;
		}
		return disabledPlayers.contains(player.getUniqueId());
	}

	public static void changeWorld(Player player) {
        getBoard(player).ifPresentOrElse(BendingBoard::refreshVisibility, () -> {
            // A world change can also revoke the board permission for this player.
            BendingBoard current = scoreboardPlayers.get(player);
            if (current != null && current.player == player && scoreboardPlayers.remove(player, current)) current.destroy();
        });
	}

	/**
	 * Toggles the bendingboard for the given player if the board is enabled and they are in a bending enabled world
	 * @param player Player with the bendingboard
	 * @param force True to ignore the enabled conditions and force a toggle update
	 */
	public static void toggleBoard(Player player, boolean force) {
		if (!force && (!enabled || disabledWorlds.contains(player.getWorld().getName()))) {
			ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Board.Disabled"));
			return;
		}

        boolean show = isDisabled(player);
        player.getPersistentDataContainer().set(BOARD_PREFERENCE, PersistentDataType.BYTE, (byte) (show ? 1 : 0));
        if (show) {
            changeWorld(player);
            var board = scoreboardPlayers.get(player);
            var language = ConfigManager.languageConfig.get();
            ChatUtil.sendBrandingMessage(player, UiColors.POSITIVE + (board != null && board.isVisible()
                    ? language.getString("Commands.Board.ToggledOn")
                    : language.getString("Commands.Board.Pending", "Bending board enabled. It will appear when the sidebar is available.")));
        } else {
            var board = scoreboardPlayers.remove(player);
            if (board != null) board.destroy();
            ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Board.ToggledOff"));
        }
	}

	private static boolean eligible(Player player) {
		return enabled && player.isOnline() && !disabledWorlds.contains(player.getWorld().getName())
				&& !isDisabled(player) && player.hasPermission("bending.command.board");
	}

	/**
	 * Gets the player's bendingboard if not disabled for some reason, and if it does not exist but
	 * should one will be created and stored for them
	 * @param player the player to get the bendingboard of
	 * @return empty if the board is disabled
	 */
	public static Optional<BendingBoard> getBoard(Player player) {
		if (!eligible(player)) return Optional.empty();

		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		BendingBoard current = scoreboardPlayers.get(player);
		if (current != null && current.bendingPlayer != profile && scoreboardPlayers.remove(player, current)) {
			current.destroy();
		}
		if (profile == null) return Optional.empty();
		return Optional.ofNullable(scoreboardPlayers.computeIfAbsent(player, ignored -> boardSupplier.apply(profile)));
	}

	/**
	 * Sets the bendingboard to match the player's current slots, update the active slot, and match cooldowns
	 * @param player Player with the bendingboard, silently ignored if board is disabled
	 */
	public static void updateAllSlots(Player player) {
		getBoard(player).ifPresent(BendingBoard::updateAll);
	}

	/** Repaint an existing sidebar when a form changes controls, without creating or showing a board. */
	public static void updateModeSlots(Player player) {
		BendingBoard board = scoreboardPlayers.get(player);
		if (board != null && board.player == player && eligible(player)) {
			board.updateModeSlots();
		}
	}

	/**
	 * Update the player's bendingboard based on the given information.
	 * <ul>
	 * <li>Slot edits during a multiability redraw the active controls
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
			if (slot > 0 && MultiAbilityManager.hasMultiAbilityBound(player)) {
				board.updateModeSlots();
				return;
			}
			
			if (name == null || name.isEmpty()) {
				board.clearSlot(slot);
				return;
			}
			
			CoreAbility coreAbility = CoreAbility.getAbility(name);
			ChatColor color = cooldownColor(name, null);
			if (coreAbility instanceof ComboAbility) {
				board.updateMisc(name, color == null ? coreAbility.getElement().getColor() : color, forceCooldown);
			} else if (coreAbility == null && color != null) {
				board.updateMisc(name, color, forceCooldown);
			} else if (coreAbility != null && slot > 0) {
				board.setSlot(slot, name, forceCooldown);
			} else {
				board.setAbilityCooldown(name, forceCooldown);
			}
		});
	}

	/**
	 * Sets the active slot on the player's bendingboard
	 * @param player Player with the bendingboad, silently ignored if board is disabled
	 * @param newSlot New slot to be set as the active one
	 */
	public static void changeActiveSlot(Player player, int newSlot) {
		getBoard(player).ifPresent(board -> {
			board.setActiveSlot(newSlot);
			board.confirmSelection();
		});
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

	static ChatColor cooldownColor(String key, ChatColor fallback) {
		return trackedCooldowns.getOrDefault(key, configuredCooldowns.getOrDefault(key, fallback));
	}

	/**
	 * Load into memory the list of players who have toggled the bending board off.
	 */
    public static void loadDisabledPlayers() {
        Set<UUID> disabled = new HashSet<>();
        try (var statement = DBConnection.sql.getConnection().prepareStatement("SELECT uuid FROM psh_board WHERE enabled = 0");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
				String id = rows.getString("uuid");
				if (id == null) continue;
				try { disabled.add(UUID.fromString(id)); }
				catch (IllegalArgumentException malformed) { /* Ignore malformed legacy preferences. */ }
			}
        } catch (SQLException failure) {
            ProjectSevenHavens.plugin.getLogger().warning("Could not read legacy bending board preferences: " + failure.getMessage());
            return;
        }
        disabledPlayers.clear();
        disabledPlayers.addAll(disabled);
    }

    /** Releases the owned scoreboard when the player leaves. */
    public static void clean(final Player player) {
        ChatUtil.clearFeedback(player);
        var board = scoreboardPlayers.remove(player);
        if (board != null) board.destroy();
    }
}
