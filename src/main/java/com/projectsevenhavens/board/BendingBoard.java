package com.projectsevenhavens.board;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.configuration.ConfigManager;

import net.md_5.bungee.api.ChatColor;
import org.jetbrains.annotations.NotNull;

/**
 * Represents a player's scoreboard for bending purposes
 */
public class BendingBoard {

	protected static final char[] CHAT_CHARS = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'};
	
	public static class BoardSlot {
		
		protected Scoreboard board;
		protected Objective obj;
		public int slot;
		protected Team team;
		protected String entry;
		public Optional<BoardSlot> next = Optional.empty(), prev = Optional.empty();

		public BoardSlot(Scoreboard board, Objective obj, int slot) {
			this.board = board;
			this.obj = obj;
			this.slot = slot + 1;
			this.formTeam();
		}

		public void formTeam() {
			this.team = board.getTeam("slot" + this.slot) == null
					? board.registerNewTeam("slot" + this.slot)
					: board.getTeam("slot" + this.slot);
			this.entry = "\u00A7" + CHAT_CHARS[slot % 10] + "" + "\u00A7" + CHAT_CHARS[slot % 16];
			
			team.addEntry(entry);
		}

		public void set() {
			int s = slot;
			var score = obj.getScore(entry);
			if (!score.isScoreSet() || score.getScore() != -s) score.setScore(-s);
		}
		
		public void update(@NotNull String prefix, @NotNull String name) {
			if (!prefix.equals(team.getPrefix())) team.setPrefix(prefix);
			if (!name.equals(team.getSuffix())) team.setSuffix(name);
			set();
		}
		
		public void setSlot(int slot) {
			this.slot = slot + 1;
			set();
		}

		public void clear(boolean formNewTeam) {
			//Make sure the team hasn't already been unregistered
			if (team.getScoreboard() != null && team.getScoreboard().getTeam("slot" + this.slot) != null) {
				String prefix = team.getPrefix(), suffix = team.getSuffix();
				team.unregister();
				if (formNewTeam) {
					formTeam();
					update(prefix, suffix);
				}
			}
			board.resetScores(entry);
		}

		public void setNext(BoardSlot slot) {
			this.next = Optional.of(slot);
		}

		public void setPrev(BoardSlot slot) {
			this.prev = Optional.of(slot);
		}
	}

	protected final BoardSlot[] slots = new BoardSlot[9];
	private final Map<String, ChatColor> extraColors = new HashMap<>();
	private final BoardSlot[] status = new BoardSlot[6];

	protected final Player player;
	protected final BendingPlayer bendingPlayer;

	protected final Scoreboard bendingBoard;
	protected final Objective bendingSlots;
	protected int selectedSlot;
	private Scoreboard previousBoard;
	private String regionLine;

	void showInitially() {
		if (previousBoard == null) show();
	}

	Scoreboard gameplayScoreboard() {
		return isVisible() ? previousBoard : player.getScoreboard();
	}

	protected String prefix, emptySlot, miscSeparator;
	protected ChatColor selectedColor, altColor;

	public BendingBoard(final BendingPlayer bPlayer) {
		bendingPlayer = bPlayer;
		player = bPlayer.getPlayer();
		selectedSlot = player.getInventory().getHeldItemSlot() + 1;

		bendingBoard = Bukkit.getScoreboardManager().getNewScoreboard();
		
		String title = ChatColor.translateAlternateColorCodes('&', ConfigManager.languageConfig.get().getString("Board.Title"));
		bendingSlots = bendingBoard.registerNewObjective("Board Slots", "dummy", title);
		bendingSlots.setDisplaySlot(DisplaySlot.SIDEBAR);
		
		for (int i = 0; i < 9; ++i) {
			slots[i] = new BoardSlot(bendingBoard, bendingSlots, i);
		}
		
		prefix = ChatColor.stripColor(ConfigManager.languageConfig.get().getString("Board.Prefix.Text"));
		emptySlot = ChatColor.translateAlternateColorCodes('&', ConfigManager.languageConfig.get().getString("Board.EmptySlot"));
		miscSeparator = ChatColor.translateAlternateColorCodes('&', ConfigManager.languageConfig.get().getString("Board.MiscSeparator"));

		for (int i = 0; i < status.length; i++) {
			status[i] = new BoardSlot(bendingBoard, bendingSlots, 9 + i);
		}

		updateAll();
	}

	void destroy() {
		hide();
		bendingBoard.clearSlot(DisplaySlot.SIDEBAR);
		bendingSlots.unregister();
	}
	
	private ChatColor getElementColor() {
		if (bendingPlayer.getElements().size() > 1) {
			return Element.AVATAR.getColor();
		} else if (bendingPlayer.getElements().size() == 1) {
			return bendingPlayer.getElements().get(0).getColor();
		} else {
			return ChatColor.WHITE;
		}
	}
	
	private ChatColor getColor(String from, ChatColor def) {
		if (from.equalsIgnoreCase("element")) {
			return getElementColor();
		}
		
		try {
			return ChatColor.of(from);
		} catch (Exception e) {
			ProjectSevenHavens.plugin.getLogger().warning("Couldn't parse board color from '" + from + "', using default!");
			return def;
		}
	}

	public void hide() {
		if (player.isOnline() && isVisible()) {
			player.setScoreboard(previousBoard == null ? Bukkit.getScoreboardManager().getMainScoreboard() : previousBoard);
		}
	}

	public void show() {
		if (!isVisible()) {
			previousBoard = player.getScoreboard();
			player.setScoreboard(bendingBoard);
		}
		updateAll();
	}

	public boolean isVisible() {
		return player.getScoreboard().equals(bendingBoard);
	}

	public void setVisible(boolean show) {
		if (show) {
			show();
		} else {
			hide();
		}
	}

    private record BoardTimer(String key, String owner, String lane, long remaining) {
        String label() {
            return lane.isEmpty() ? owner : owner + " · " + lane;
        }
    }

    private List<BoardTimer> readTimers() {
        long now = System.currentTimeMillis();
        return bendingPlayer.getCooldowns().entrySet().stream()
                .filter(entry -> entry.getValue().getCooldown() > now)
                .map(entry -> boardTimer(entry.getKey(), entry.getValue().getCooldown() - now))
                .toList();
    }

    public void setSlot(int slot, String ability, boolean cooldown) {
        if (isVisible()) setSlot(slot, ability, cooldown, readTimers());
    }

    private void setSlot(int slot, String ability, boolean cooldown, List<BoardTimer> timers) {
        if (slot < 1 || slot > slots.length) return;
        String suffix;
        if (ability == null || ability.isBlank()) {
            suffix = emptySlot.replace("{slot_number}", Integer.toString(slot));
        } else {
            String name = ChatColor.stripColor(ability);
            String parent = MultiAbilityManager.getBoundMultiAbility(player);
            String owner = parent == null ? name : parent;
            var slotTimers = new java.util.TreeMap<String, Long>(String.CASE_INSENSITIVE_ORDER);
            for (BoardTimer timer : timers) {
                if (owner.equalsIgnoreCase(timer.owner())
                        && (parent == null || timer.lane().isEmpty() || name.equalsIgnoreCase(timer.lane()))) {
                    slotTimers.merge(timer.lane(), timer.remaining(), Math::max);
                }
            }

            CoreAbility coreAbility = parent == null ? CoreAbility.getAbility(name) : null;
            boolean primaryCooldown = cooldown || slotTimers.containsKey("");
            if (coreAbility != null) {
                suffix = coreAbility.getMovePreviewWithoutCooldownTimer(player, primaryCooldown);
            } else if (primaryCooldown && ability.endsWith(name)) {
                suffix = ability.substring(0, ability.length() - name.length()) + ChatColor.STRIKETHROUGH + name;
            } else {
                suffix = ability;
            }
            if (!slotTimers.isEmpty()) {
                var labels = new java.util.StringJoiner(" · ");
                slotTimers.entrySet().stream().limit(2).forEach(timer -> labels.add(
                        (timer.getKey().isEmpty() ? "" : timer.getKey() + " ") + remainingTime(timer.getValue())));
                if (slotTimers.size() > 2) labels.add("+" + (slotTimers.size() - 2));
                suffix += ChatColor.RESET + "" + ChatColor.GRAY + " [" + labels + "]";
            }
        }
        String marker = slot == selectedSlot ? prefix : "  ";
        slots[slot - 1].update((slot == selectedSlot ? selectedColor : altColor) + marker
                + ChatColor.GRAY + slot + " · ", suffix);
    }

    public static String cooldownLabel(String key) {
        return boardTimer(key, 0).label();
    }

    private static BoardTimer boardTimer(String key, long remaining) {
        String owner = switch (key) {
            case "BlazeArc", "BlazeRing" -> "Blaze";
            case "PhaseChangeFreeze", "PhaseChangeMelt" -> "PhaseChange";
            case "IceSpikeBlast", "IceSpikePillar", "IceSpikePillarField", "IceSpikeField" -> "IceSpike";
            case "RaiseEarthPillar", "RaiseEarthWall" -> "RaiseEarth";
            case "CollapsePillar", "CollapseWall" -> "Collapse";
            case "HeatControlExtinguish" -> "HeatControl";
            case "SurgeWall", "SurgeWave" -> "Surge";
            case "TorrentWave" -> "Torrent";
            case "SpoutHop", "WaterSpoutWave" -> "WaterSpout";
            case "OctopusAttack" -> "OctopusForm";
            case "Dash", "Soar" -> "Agility";
            case "Agility2Dash", "Agility2Soar" -> "Agility2";
            case "DarkDash", "DarkSoar" -> "DarkAgility";
            case "LightDash", "LightSoar" -> "LightAgility";
            default -> "";
        };
        String lane;
        if (owner.isEmpty()) {
            String[] parts = key.split("[: _.]", 2);
            owner = parts[0];
            lane = parts.length > 1 ? parts[1] : "";
        } else {
            lane = switch (key) {
                case "SpoutHop" -> "Hop";
                case "OctopusAttack" -> "Attack";
                case "Dash", "LightDash", "DarkDash" -> "Dash";
                case "Soar", "LightSoar", "DarkSoar" -> "Soar";
                default -> key.substring(owner.length());
            };
        }
        CoreAbility ability = CoreAbility.getAbility(owner);
        if (ability == null) return new BoardTimer(key, key, "", remaining);
        lane = lane.trim();
        if (!lane.isEmpty()) {
            lane = lane.replace('-', ' ').replace('_', ' ').replaceAll("(?<=[a-z])(?=[A-Z])", " ");
            lane = Character.toUpperCase(lane.charAt(0)) + lane.substring(1);
        }
        return new BoardTimer(key, ability.getName(), lane, remaining);
    }
	public void updateColors() {
		selectedColor = getColor(ConfigManager.languageConfig.get().getString("Board.Prefix.SelectedColor"), ChatColor.WHITE);
		altColor = getColor(ConfigManager.languageConfig.get().getString("Board.Prefix.NonSelectedColor"), ChatColor.DARK_GRAY);
	}

	public void updateAll() {
		updateColors();
		selectedSlot = player.getInventory().getHeldItemSlot() + 1;
		refreshStatus();
	}

	public void clearSlot(int slot) {
		setSlot(slot, null, false);
	}

	public void setActiveSlot(int newSlot) {
		int oldSlot = selectedSlot;
		selectedSlot = newSlot;
		setSlot(oldSlot, bendingPlayer.getAbilities().get(oldSlot), false);
		setSlot(newSlot, bendingPlayer.getAbilities().get(newSlot), false);
	}

    public void setAbilityCooldown(String name, boolean cooldown) {
        if (name == null || !isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        // A child timer can expire before the next periodic refresh. Update its owning slot
        // immediately, but never strike out a whole ability for just one cooling action.
        BoardTimer changed = boardTimer(name, 0);
        List<BoardTimer> timers = readTimers();
        for (int slot = 1; slot <= slots.length; slot++) {
            String bound = bendingPlayer.getAbilities().get(slot);
            boolean direct = name.equalsIgnoreCase(bound);
            if (direct || changed.owner().equalsIgnoreCase(bound)) {
                setSlot(slot, bound, direct && cooldown, timers);
            }
        }
        drawTimers(timers);
    }

    public void updateMisc(String name, ChatColor color, boolean cooldown) {
        if (cooldown) {
            extraColors.put(name, color);
        } else {
            extraColors.remove(name);
        }
        refreshStatus();
    }

    public void refreshStatus() {
        if (!isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) {
            return;
        }
        // A timer change alone does not require another call into third-party region hooks.
        regionLine = null;
        if (ConfigManager.ownerSettings().getBoolean("Properties.BendingBoardShowRegion", true)) {
            var language = ConfigManager.languageConfig.get();
            boolean protectedRegion = RegionProtection.isRegionProtected(player, player.getLocation());
            String region = language.getString(protectedRegion ? "Board.RegionProtected" : "Board.RegionOpen",
                    protectedRegion ? "Protected" : "Open");
            String format = language.getString("Board.Region", "&bRegion &7· &f{status}");
            regionLine = ChatColor.translateAlternateColorCodes('&', format.replace("{status}", region));
        }
        if (!isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        selectedSlot = player.getInventory().getHeldItemSlot() + 1;
        List<BoardTimer> timers = readTimers();
        for (int slot = 1; slot <= slots.length; slot++) {
            setSlot(slot, bendingPlayer.getAbilities().get(slot), false, timers);
        }
        drawTimers(timers);
    }

    private void drawTimers(List<BoardTimer> timers) {
        var unique = new java.util.TreeMap<String, BoardTimer>(String.CASE_INSENSITIVE_ORDER);
        for (BoardTimer timer : timers) {
            unique.merge(timer.label(), timer, (first, second) -> first.remaining() >= second.remaining() ? first : second);
        }
        var cooldowns = new java.util.ArrayList<>(unique.values());
        int row = 0;
        if (!cooldowns.isEmpty()) {
            status[row++].update("", miscSeparator);
        }
        if (regionLine != null) status[row++].update("", regionLine);
        long now = System.currentTimeMillis();
        int capacity = status.length - row;
        int pages = Math.max(1, (cooldowns.size() + capacity - 1) / capacity);
        int start = (int) (now / 3000 % pages) * capacity;
        for (int i = start; i < cooldowns.size() && row < status.length; i++) {
            BoardTimer timer = cooldowns.get(i);
            CoreAbility ability = CoreAbility.getAbility(timer.owner());
            ChatColor color = extraColors.getOrDefault(timer.key(), BendingBoardManager.cooldownColor(timer.key(),
                    ability == null ? ChatColor.GRAY : ability.getElement().getColor()));
            status[row++].update("", color + timer.label() + ChatColor.GRAY + " · "
                    + remainingTime(timer.remaining()));
        }
        while (row < status.length) {
            String entry = status[row++].entry;
            if (bendingSlots.getScore(entry).isScoreSet()) bendingBoard.resetScores(entry);
        }
    }

    /** Legacy formatter for addons. The built-in sidebar leaves stamina to the boss bar. */
	public static String staminaLine(Player player) {
        String format = ConfigManager.languageConfig.get().getString("Board.Stamina", "&bStamina &f{current}&7/&f{maximum}");
        return ChatColor.translateAlternateColorCodes('&', format
                .replace("{current}", Long.toString((long) Math.ceil(Stamina.remaining(player))))
                .replace("{maximum}", Long.toString((long) Math.ceil(Stamina.maximum()))));
    }

    public static String remainingTime(long millis) {
        long seconds = millis <= 0 ? 0 : 1 + (millis - 1) / 1000;
        if (seconds >= 86400) return seconds / 86400 + (seconds % 86400 == 0 ? "d" : "d+");
        if (seconds >= 3600) return seconds / 3600 + "h" + (seconds % 3600 < 60 ? "" : seconds % 3600 / 60 + "m");
        if (seconds >= 60) return seconds / 60 + "m" + (seconds % 60 == 0 ? "" : seconds % 60 + "s");
        return seconds + "s";
    }
}
