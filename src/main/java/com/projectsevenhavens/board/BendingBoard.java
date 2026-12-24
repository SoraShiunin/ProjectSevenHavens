package com.projectsevenhavens.board;

import com.projectsevenhavens.util.UiColors;

import java.util.List;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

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
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.passive.WallRun;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.firebending.FireSki;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.spirit.ability.light.LightForm;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.ChatUtil;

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
		private String lastPrefix, lastSuffix;
		public Optional<BoardSlot> next = Optional.empty(), prev = Optional.empty();

		public BoardSlot(Scoreboard board, Objective obj, int slot) {
			this.board = board;
			this.obj = obj;
			this.slot = slot + 1;
			this.formTeam();
		}

		public void formTeam() {
			lastPrefix = lastSuffix = null;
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
			// Spigot can normalize legacy colors and resets on readback. Compare the
			// text we sent so that unchanged rows don't generate team updates.
			if (!prefix.equals(lastPrefix)) {
				team.setPrefix(prefix);
				lastPrefix = prefix;
			}
			if (!name.equals(lastSuffix)) {
				team.setSuffix(name);
				lastSuffix = name;
			}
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
	private boolean hidden;
	private boolean destroyed;
	private boolean pendingSelection;

	void refreshVisibility() {
		if (hidden || destroyed || !player.isOnline()) return;
		// An unrelated personal scoreboard may own teams even without a sidebar.
		// Wait for its owner to hand the player back to the main scoreboard.
		Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
		if (isVisible()) {
			// A vanilla sidebar can also be enabled after PSH attached. Yield
			// without changing the saved preference or an explicit hide.
			if (previousBoard == main && main.getObjective(DisplaySlot.SIDEBAR) != null) {
				player.setScoreboard(main);
			} else {
				refreshStatus();
			}
		} else if (player.getScoreboard() == main && main.getObjective(DisplaySlot.SIDEBAR) == null) {
			show();
		}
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
		
		String title = ChatUtil.color(ConfigManager.languageConfig.get().getString("Board.Title"));
		bendingSlots = bendingBoard.registerNewObjective("Board Slots", "dummy", title);
		bendingSlots.setDisplaySlot(DisplaySlot.SIDEBAR);
		
		for (int i = 0; i < 9; ++i) {
			slots[i] = new BoardSlot(bendingBoard, bendingSlots, i);
		}
		
		prefix = ChatColor.stripColor(ConfigManager.languageConfig.get().getString("Board.Prefix.Text"));
		emptySlot = ChatUtil.color(ConfigManager.languageConfig.get().getString("Board.EmptySlot"));
		miscSeparator = ChatUtil.color(ConfigManager.languageConfig.get().getString("Board.MiscSeparator"));

		for (int i = 0; i < status.length; i++) {
			status[i] = new BoardSlot(bendingBoard, bendingSlots, 9 + i);
		}

		updateAll();
	}

	void destroy() {
		if (destroyed) return;
		hide();
		destroyed = true;
		if (bendingSlots.getScoreboard() != null) bendingSlots.unregister();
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
		hidden = true;
		if (player.isOnline() && isVisible()) {
			player.setScoreboard(previousBoard == null ? Bukkit.getScoreboardManager().getMainScoreboard() : previousBoard);
		}
	}

	public void show() {
		if (destroyed || !player.isOnline() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
		hidden = false;
		if (!isVisible()) {
			previousBoard = player.getScoreboard();
			player.setScoreboard(bendingBoard);
		}
		updateAll();
	}

	public boolean isVisible() {
		return !destroyed && player.isOnline() && player.getScoreboard().equals(bendingBoard);
	}

	public void setVisible(boolean show) {
		if (show) {
			show();
		} else {
			hide();
		}
	}

    // The two inline positions prioritize timers that block the entire ability.
    private static final Comparator<String> LANE_ORDER = Comparator
            .comparingInt((String lane) -> lane.isEmpty() ? 0 : lane.equalsIgnoreCase("source") ? 1 : 2)
            .thenComparing(String.CASE_INSENSITIVE_ORDER);

    private record BoardTimer(String key, String owner, String lane, long remaining) {
        String label() {
            return lane.isEmpty() ? owner : owner + " · " + lane;
        }

        boolean matchesMode(String name) {
            return lane.isEmpty() || lane.equalsIgnoreCase("source")
                    || lane.replace(" ", "").equalsIgnoreCase(name.replace(" ", ""));
        }
    }

    // Display-only, zero-based view. Spirit forms leave the nine actual bindings in place.
    private record ModeView(String owner, IntFunction<String> label, IntPredicate toggled) {}

    private ModeView modeView() {
        String parent = MultiAbilityManager.getBoundMultiAbility(player);
        if (parent != null) {
            var flight = "Flight".equalsIgnoreCase(parent) ? CoreAbility.getAbility(player, FlightMultiAbility.class) : null;
            // MultiAbilityManager supplies per-mode colors and permission strikes, including for addons.
            IntFunction<String> labels = index -> bendingPlayer.getAbilities().get(index + 1);
            return new ModeView(parent, labels, index -> flight != null
                    && flight.getModeName().equalsIgnoreCase(ChatColor.stripColor(labels.apply(index))));
        }
        if (SelfScale.ownsModeInput(player)) {
            var scale = CoreAbility.getAbility(player, SelfScale.class);
            return new ModeView(scale.getName(), index -> modeLabel(scale, SelfScale.modeName(index)), scale::modeToggled);
        }
        if (LightForm.ownsModeInput(player)) {
            var light = CoreAbility.getAbility(player, LightForm.class);
            return new ModeView(light.getName(), index -> modeLabel(light, LightForm.modeName(index)), light::modeToggled);
        }
        return null;
    }

    private static String modeLabel(CoreAbility form, String name) {
        return name.isBlank() ? "" : form.getElement().getColor() + name;
    }

    private List<BoardTimer> readTimers() {
        long now = System.currentTimeMillis();
        return bendingPlayer.getCooldowns().entrySet().stream()
                .filter(entry -> entry.getValue().getCooldown() > now)
                .map(entry -> boardTimer(entry.getKey(), entry.getValue().getCooldown() - now))
                .filter(this::displayTimer)
                .toList();
    }

    private boolean displayTimer(BoardTimer timer) {
        // Keep explicit server/addon extras and the global WallRun input. Internal
        // passive timers and command delays don't displace ability recoveries.
        if (extraColors.containsKey(timer.key()) || BendingBoardManager.cooldownColor(timer.key(), null) != null) return true;
        CoreAbility owner = CoreAbility.getAbility(timer.owner());
        return owner != null && (!(owner instanceof PassiveAbility) || owner instanceof WallRun);
    }

    public void setSlot(int slot, String ability, boolean cooldown) {
        if (isVisible() && BendingPlayer.getBendingPlayer(player) == bendingPlayer) {
            setSlot(slot, ability, cooldown, readTimers(), modeView());
        }
    }

    private void setSlot(int slot, String ability, boolean cooldown, List<BoardTimer> timers, ModeView modes) {
        if (slot < 1 || slot > slots.length || !isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        if (modes != null) ability = modes.label().apply(slot - 1);
        String separator = UiColors.DOT;
        String suffix;
        if (ability == null || ability.isBlank()) {
            suffix = emptySlot.replace("{slot_number}", Integer.toString(slot));
        } else {
            String name = ChatColor.stripColor(ability);
            String owner = modes == null ? name : modes.owner();
            var slotTimers = new java.util.TreeMap<String, Long>(LANE_ORDER);
            for (BoardTimer timer : timers) {
                if (owner.equalsIgnoreCase(timer.owner()) && (modes == null || timer.matchesMode(name))) {
                    slotTimers.merge(timer.lane(), timer.remaining(), Math::max);
                }
            }

            CoreAbility coreAbility = modes == null ? CoreAbility.getAbility(name) : null;
            boolean primaryCooldown = (modes == null && cooldown) || slotTimers.containsKey("") || slotTimers.containsKey("source");
            if (coreAbility != null) {
                separator = " " + coreAbility.getElement().getColor() + coreAbility.getElement().getIcon() + " ";
                suffix = coreAbility.getMovePreviewWithoutCooldownTimer(player, primaryCooldown);
                if ("FireJet".equalsIgnoreCase(name)) {
                    var ski = CoreAbility.getAbility(player, FireSki.class);
                    if (ski != null && ski.isFlying()) {
                        suffix += UiColors.DOT + ski.getElement().getColor() + ChatColor.BOLD + ChatColor.UNDERLINE + ski.getName();
                    }
                }
            } else if (ability.endsWith(name)) {
                String style = ability.substring(0, ability.length() - name.length());
                if (modes != null && ("Flight".equalsIgnoreCase(owner) || "WaterArms".equalsIgnoreCase(owner))) {
                    // Permission or temporary ice access can change while this bar is open.
                    style = style.replace(ChatColor.STRIKETHROUGH.toString(), "");
                    if (ChatUtil.modeRestriction(player, bendingPlayer, owner, name) != null) style += ChatColor.STRIKETHROUGH;
                }
                if (modes != null && modes.toggled().test(slot - 1)) style += ChatColor.BOLD.toString() + ChatColor.UNDERLINE;
                if (primaryCooldown && !style.contains(ChatColor.STRIKETHROUGH.toString())) style += ChatColor.STRIKETHROUGH;
                suffix = style + name;
            } else {
                suffix = ability;
            }
            if (!slotTimers.isEmpty()) {
                var labels = new java.util.StringJoiner(" · ");
                slotTimers.entrySet().stream().limit(2).forEach(timer -> labels.add(
                        (timer.getKey().isEmpty() ? "" : timer.getKey() + " ") + remainingTime(timer.getValue())));
                if (slotTimers.size() > 2) labels.add("+" + (slotTimers.size() - 2));
                suffix += UiColors.WARNING + " [" + labels + "]";
            }
        }
        String marker = slot == selectedSlot ? prefix : "  ";
        if (!isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        slots[slot - 1].update((slot == selectedSlot ? selectedColor : altColor) + marker
                + slot + separator, suffix);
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
            case "SelfScaleJump", "SelfScaleBreak", "SelfScaleRelease" -> "SelfScale";
            case "LightFormFragment0", "LightFormFragment1", "LightFormFragment2", "LightFormFragment3" -> "LightForm";
            case "FireSki" -> "FireJet";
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
                case "SelfScaleRelease" -> "EnergyRelease";
                case "LightFormFragment0", "LightFormFragment1", "LightFormFragment2", "LightFormFragment3" ->
                        "Fragment " + (key.charAt(key.length() - 1) - '0' + 1);
                case "FireSki" -> "Ski";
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
		selectedColor = getColor(ConfigManager.languageConfig.get().getString("Board.Prefix.SelectedColor"), UiColors.TITLE);
		altColor = getColor(ConfigManager.languageConfig.get().getString("Board.Prefix.NonSelectedColor"), UiColors.MUTED);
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
		if (newSlot < 1 || newSlot > slots.length) return;
		int oldSlot = selectedSlot;
		selectedSlot = newSlot;
		if (!isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
		List<BoardTimer> timers = readTimers();
		ModeView modes = modeView();
		setSlot(oldSlot, bendingPlayer.getAbilities().get(oldSlot), false, timers, modes);
		setSlot(newSlot, bendingPlayer.getAbilities().get(newSlot), false, timers, modes);
	}

	// The held-item event runs before the inventory commits the new slot. Later
	// listeners can cancel it or switch modes. Reconcile once after a burst of input.
	void confirmSelection() {
		if (!isVisible() || pendingSelection) return;
		pendingSelection = true;
		Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
			pendingSelection = false;
			if (isVisible() && BendingPlayer.getBendingPlayer(player) == bendingPlayer) {
				BendingBoardManager.updateModeSlots(player);
			}
		});
	}

    public void setAbilityCooldown(String name, boolean cooldown) {
        if (name == null || !isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        // A child timer can expire before the next periodic refresh. Update its owning slot
        // immediately, but never strike out a whole ability for just one cooling action.
        BoardTimer changed = boardTimer(name, 0);
        List<BoardTimer> timers = readTimers();
        ModeView modes = modeView();
        for (int slot = 1; slot <= slots.length; slot++) {
            String bound = bendingPlayer.getAbilities().get(slot);
            boolean direct = name.equalsIgnoreCase(bound);
            if (modes != null ? changed.owner().equalsIgnoreCase(modes.owner()) : direct || changed.owner().equalsIgnoreCase(bound)) {
                setSlot(slot, bound, direct && cooldown, timers, modes);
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
        updateModeSlots();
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
            regionLine = ChatUtil.color(format.replace("{status}", region));
        }
        updateModeSlots();
    }

    void updateModeSlots() {
        if (!isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        selectedSlot = player.getInventory().getHeldItemSlot() + 1;
        List<BoardTimer> timers = readTimers();
        ModeView modes = modeView();
        for (int slot = 1; slot <= slots.length; slot++) {
            setSlot(slot, bendingPlayer.getAbilities().get(slot), false, timers, modes);
        }
        drawTimers(timers);
    }

    private static final String TEAM_COMBOS = UiColors.POSITIVE + "⚡ Team Combos";
    private static final String SOLO_COMBOS = TEAM_COMBOS + UiColors.DOT + UiColors.TITLE + "Solo";

    private void drawTimers(List<BoardTimer> timers) {
        if (!isVisible() || BendingPlayer.getBendingPlayer(player) != bendingPlayer) return;
        var unique = new java.util.TreeMap<String, BoardTimer>(String.CASE_INSENSITIVE_ORDER);
        for (BoardTimer timer : timers) {
            unique.merge(timer.label(), timer, (first, second) -> first.remaining() >= second.remaining() ? first : second);
        }
        var cooldowns = new java.util.ArrayList<>(unique.values());
        int row = 0;
        // Keep the link visible across timer pages, even if the partner is offline.
        var id = player.getUniqueId();
        var partner = TeamLinks.partner(id);
        if (partner != null && !partner.equals(id)) {
            status[row++].update("", TEAM_COMBOS);
        } else if (partner != null && TeamLinks.solo(player)) {
            status[row++].update("", SOLO_COMBOS);
        }
        if (!cooldowns.isEmpty()) {
            status[row++].update("", miscSeparator);
        }
        if (regionLine != null) status[row++].update("", regionLine);
        int capacity = status.length - row;
        int pages = Math.max(1, (cooldowns.size() + capacity - 1) / capacity);
        // Hold each page for six scheduled sidebar frames, including during lag.
        int start = Math.floorMod(CoreAbility.getCurrentTick() / 60L, pages) * capacity;
        for (int i = start; i < cooldowns.size() && row < status.length; i++) {
            BoardTimer timer = cooldowns.get(i);
            CoreAbility ability = CoreAbility.getAbility(timer.owner());
            ChatColor color = extraColors.getOrDefault(timer.key(), BendingBoardManager.cooldownColor(timer.key(),
                    ability == null ? UiColors.TEXT : ability.getElement().getColor()));
            status[row++].update("", color + timer.label() + UiColors.DOT + UiColors.WARNING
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
        return ChatUtil.color(format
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
