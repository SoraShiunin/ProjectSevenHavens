package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.configuration.ConfigManager;
import org.jetbrains.annotations.NotNull;

/**
 * Abstract representation of a command executor. Implements {@link SubCommand}.
 *
 * @author kingbirdy
 *
 */
public abstract class BendingCommand implements SubCommand {

	protected String noPermissionMessage, mustBePlayerMessage;

	/**
	 * The full name of the command.
	 */
	private final String name;
	/**
	 * The proper use of the command, in the form '/b {@link BendingCommand#name
	 * name} arg1 arg2 ... '
	 */
	private final String properUse;
	/**
	 * A description of what the command does.
	 */
	private final String description;
	/**
	 * String[] of all possible aliases of the command.
	 */
	private final String[] aliases;
	/**
	 * List of all command executors which extends BendingCommand
	 */
	public static Map<String, BendingCommand> instances = new HashMap<String, BendingCommand>();

	public BendingCommand(final String name, final String properUse, final String description, final String[] aliases) {
		this.name = name;
		this.properUse = properUse;
		this.description = description;
		this.aliases = aliases;

		this.noPermissionMessage = UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.NoPermission");
		this.mustBePlayerMessage = UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.MustBePlayer");

		instances.put(name, this);
	}

	@Override
	public String getName() {
		return this.name;
	}

	@Override
	public String getProperUse() {
		return this.properUse;
	}

	@Override
	public String getDescription() {
		return this.description;
	}

	@Override
	public String[] getAliases() {
		return this.aliases;
	}

	/** Discovery must mirror the executable command without sending denial messages during completion. */
	public boolean visibleTo(CommandSender sender) {
		return switch (name) {
			case "debug", "permaremove" -> sender.hasPermission("bending.admin." + name);
			case "add" -> sender.hasPermission("bending.command.add") || sender.hasPermission("bending.command.add.others");
			case "choose" -> sender.hasPermission("bending.command.choose") || sender.hasPermission("bending.admin.choose");
			case "copy" -> sender.hasPermission("bending.command.copy") || sender.hasPermission("bending.command.copy.assign");
			case "cooldown" -> sender.hasPermission("bending.command.cooldown")
					&& java.util.stream.Stream.of("view", "set", "reset")
					.anyMatch(action -> sender.hasPermission("bending.command.cooldown." + action));
			case "preset" -> java.util.stream.Stream.of("list", "create", "bind", "delete", "import", "export")
					.anyMatch(action -> sender.hasPermission("bending.command.preset." + action));
			case "stats" -> ProjectSevenHavens.isStatisticsEnabled() && sender.hasPermission("bending.command.stats");
			default -> sender.hasPermission("bending.command." + name);
		};
	}

	@Override
	public void help(final CommandSender sender, final boolean description) {
		String message = ConfigManager.languageConfig.get().getString("Commands.ProperUsage").replace("{command}", UiColors.command(getName()) + this.properUse);
		sender.sendMessage(UiColors.TITLE + message);
		if (description) {
			sender.sendMessage(UiColors.TEXT + this.description);
		}
	}

	/**
	 * Checks if the {@link CommandSender} has permission to execute the
	 * command. The permission is in the format 'bending.command.
	 * {@link BendingCommand#name name}'. If not, they are told so.
	 *
	 * @param sender The CommandSender to check
	 * @return True if they have permission, false otherwise
	 */
	protected boolean hasPermission(final CommandSender sender) {
		if (sender.hasPermission("bending.command." + this.name)) {
			return true;
		} else {
			sender.sendMessage(this.noPermissionMessage);
			return false;
		}
	}

	/**
	 * Checks if the {@link CommandSender} has permission to execute the
	 * command. The permission is in the format 'bending.command.
	 * {@link BendingCommand#name name}.extra'. If not, they are told so.
	 *
	 * @param sender The CommandSender to check
	 * @param extra The additional node to check
	 * @return True if they have permission, false otherwise
	 */
	protected boolean hasPermission(final CommandSender sender, final String extra) {
		if (sender.hasPermission("bending.command." + this.name + "." + extra)) {
			return true;
		} else {
			ChatUtil.sendBrandingMessage(sender, this.noPermissionMessage);
			return false;
		}
	}

	/**
	 * Checks if the argument length is within certain parameters, and if not,
	 * informs the CommandSender of how to correctly use the command.
	 *
	 * @param sender The CommandSender who issued the command
	 * @param size The length of the arguments list
	 * @param min The minimum acceptable number of arguments
	 * @param max The maximum acceptable number of arguments
	 * @return True if min &lt; size &lt; max, false otherwise
	 */
	protected boolean correctLength(final CommandSender sender, final int size, final int min, final int max) {
		if (size < min || size > max) {
			this.help(sender, false);
			return false;
		} else {
			return true;
		}
	}

	/**
	 * Checks if the CommandSender is an instance of a Player. If not, it tells
	 * them they must be a Player to use the command.
	 *
	 * @param sender The CommandSender to check
	 * @return True if sender instanceof Player, false otherwise
	 */
	protected boolean isPlayer(final CommandSender sender) {
		if (sender instanceof Player) {
			return true;
		} else {
			ChatUtil.sendBrandingMessage(sender, this.mustBePlayerMessage);
			return false;
		}
	}

	/**
	 * Returns a string representation of one of the five base elements,
	 * converted from any possible alias of that element, its combos, or its
	 * subelements.
	 *
	 * @param element The string to try and determine an element for
	 * @return The element associated with the input string, if found, or null
	 *         otherwise
	 */
	public String getElement(final String element) {
		var liveBranch136 = BloodGate.BendingCommand_getElement_branch1.observe(Arrays.asList(Commands.firealiases).contains(element));
		if (liveBranch136.probe == 2) liveBranch136 = liveBranch136.observe(Arrays.asList(Commands.firecomboaliases).contains(element));
		if (liveBranch136.accept()) {
			return "fire";
		} else if (Arrays.asList(Commands.combustionaliases).contains(element)) {
			return "combustion";
		} else if (Arrays.asList(Commands.lightningaliases).contains(element)) {
			return "lightning";
		} else {
			var liveBranch137 = BloodGate.BendingCommand_getElement_branch2.observe(Arrays.asList(Commands.earthaliases).contains(element));
			if (liveBranch137.probe == 2) liveBranch137 = liveBranch137.observe(Arrays.asList(Commands.earthcomboaliases).contains(element));
			if (liveBranch137.accept()) {
			return "earth";
		} else if (Arrays.asList(Commands.metalbendingaliases).contains(element)) {
			return "metal";
		} else if (Arrays.asList(Commands.sandbendingaliases).contains(element)) {
			return "sand";
		} else if (Arrays.asList(Commands.lavabendingaliases).contains(element)) {
			return "lava";
		} else {
			var liveBranch138 = BloodGate.BendingCommand_getElement_branch3.observe(Arrays.asList(Commands.airaliases).contains(element));
			if (liveBranch138.probe == 2) liveBranch138 = liveBranch138.observe(Arrays.asList(Commands.aircomboaliases).contains(element));
			if (liveBranch138.accept()) {
			return "air";
		} else if (Arrays.asList(Commands.spiritualprojectionaliases).contains(element)) {
			return "spiritual";
		} else if (Arrays.asList(Commands.flightaliases).contains(element)) {
			return "flight";
		} else {
			var liveBranch139 = BloodGate.BendingCommand_getElement_branch4.observe(Arrays.asList(Commands.wateraliases).contains(element));
			if (liveBranch139.probe == 2) liveBranch139 = liveBranch139.observe(Arrays.asList(Commands.watercomboaliases).contains(element));
			if (liveBranch139.accept()) {
			return "water";
		} else if (Arrays.asList(Commands.healingaliases).contains(element)) {
			return "healing";
		} else if (Arrays.asList(Commands.bloodaliases).contains(element)) {
			return "blood";
		} else if (Arrays.asList(Commands.icealiases).contains(element)) {
			return "ice";
		} else if (Arrays.asList(Commands.plantaliases).contains(element)) {
			return "plant";
		} else {
			var liveBranch140 = BloodGate.BendingCommand_getElement_branch5.observe(Arrays.asList(Commands.chialiases).contains(element));
			if (liveBranch140.probe == 2) liveBranch140 = liveBranch140.observe(Arrays.asList(Commands.chicomboaliases).contains(element));
			if (liveBranch140.accept()) {
			return "chi";
		}
		}
		}
		}
		}
		return null;
	}

	/**
	 * Returns a boolean if the string provided is numerical.
	 * @param id The string to check
	 * @return boolean if the string is numerical
	 */
	protected boolean isNumeric(final String id) {
		final NumberFormat formatter = NumberFormat.getInstance();
		final ParsePosition pos = new ParsePosition(0);
		formatter.parse(id, pos);
		return id.length() == pos.getIndex();
	}

	protected record MenuPage(int page, int pages, int first, int end, boolean valid) {}

	protected static MenuPage menuPage(int size, int width, int requested) {
		int[] bounds = new int[4];
		boolean valid = BloodRules.menu_page(size, width, requested, bounds);
		return new MenuPage(bounds[0], bounds[1], bounds[2], bounds[3], valid);
	}

	/**
	 * Returns a list for of commands for a page.
	 * @param entries The list of entries to paginate
	 * @param title The title of the paginated list
	 * @param page The page number to get
	 * @return A list of strings for the page
	 */
	protected List<String> getPage(final List<String> entries, final String title, int page, final boolean sort) {
		final List<String> strings = new ArrayList<String>();
		if (sort) {
			Collections.sort(entries);
		}

		MenuPage window = menuPage(entries.size(), 8, page);
		int pages = window.pages();
		page = window.page();
		strings.add(UiColors.DIVIDER + "- [" + UiColors.TITLE + page + "/" + pages + UiColors.DIVIDER + "]");
		strings.add(title);
		for (int i = window.first(); i < window.end(); i++) {
			if (entries.get(i) != null) strings.add(entries.get(i));
		}
		return strings;
	}

	/**
	 * Gets a list of valid arguments that can be used in tabbing.
	 * @param sender The sender of the command
	 * */
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		return new ArrayList<String>();
	}

	/**
	 * Create all command instances again. We do this so all commands pull their stuff from
	 * configs again
	 */
	public static void reloadCommands() {
		// The scheduler has dropped pending hints. Release their old profiles and end the session opt-in.
		ChatUtil.clearFeedback();
		instances.clear();
		Commands.initializeCommands();
	}

	/**
	 * Get a list of online players that the sender can see
	 * @param sender Who is sending the command
	 * @return A list of online players that the sender can see
	 */
	public List<Player> getOnlinePlayers(final CommandSender sender) {
		return Bukkit.getOnlinePlayers().stream().filter(p -> !(sender instanceof Player) || ((Player) sender).canSee(p)).collect(Collectors.toList());
	}

	/**
	 * Get a list of online player names that the sender can see
	 * @param sender Who is sending the command
	 * @return A list of online player names that the sender can see
	 */
	public List<String> getOnlinePlayerNames(final CommandSender sender) {
		return Bukkit.getOnlinePlayers().stream().filter(p -> !(sender instanceof Player) || ((Player) sender).canSee(p)).map(Player::getName).collect(Collectors.toList());
	}

	/** Only act on a profile from this command's current registration, connection and login. */
	protected final boolean currentProfile(CommandSender sender, OfflineBendingPlayer profile) {
		return instances.get(name) == this && (!(sender instanceof Player p) || p.isOnline())
				&& profile != null && BendingPlayer.getCachedOffline(profile.getPlayer()) == profile
				&& (!(profile instanceof BendingPlayer online) || online.getPlayer().isOnline());
	}

	protected final void editProfile(CommandSender sender, String target, String notFound,
			java.util.function.Consumer<OfflineBendingPlayer> apply) {
		var database = com.projectsevenhavens.storage.DBConnection.sql;
		int[] steps = new int[3];
		getPlayer(target).thenCompose(player -> {
			int count = BloodRules.registergate_profile(false, instances.get(name) == this,
					database == com.projectsevenhavens.storage.DBConnection.sql, false, steps);
			var liveBranch141 = BloodGate.BendingCommand_editProfile_branch1.observe(count > 0);
			if (liveBranch141.probe == 2) liveBranch141 = liveBranch141.observe(steps[0] == BloodRules.REGISTERGATE_OP_HISTORY);
			if (liveBranch141.probe == 3) liveBranch141 = liveBranch141.observe(player != null);
			if (liveBranch141.probe == 4) liveBranch141 = liveBranch141.observe(player.isOnline());
			if (liveBranch141.probe == 5) liveBranch141 = liveBranch141.observe(player.hasPlayedBefore());
			if (liveBranch141.accept()) return BendingPlayer.getOrLoadOfflineAsync(player);
			return CompletableFuture.<OfflineBendingPlayer>completedFuture(null);
		}).whenComplete((profile, failure) -> {
			int count = BloodRules.registergate_profile(true, instances.get(name) == this,
					database == com.projectsevenhavens.storage.DBConnection.sql, failure != null, steps);
			for (int i = 0; i < count; i++) {
				switch (steps[i]) {
					case BloodRules.REGISTERGATE_OP_SENDER -> { if (sender instanceof Player p && !p.isOnline()) return; }
					case BloodRules.REGISTERGATE_OP_REJECT, BloodRules.REGISTERGATE_OP_CURRENT -> {
						if (steps[i] == BloodRules.REGISTERGATE_OP_CURRENT && currentProfile(sender, profile)) continue;
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + notFound);
						return;
					}
					case BloodRules.REGISTERGATE_OP_APPLY -> apply.accept(profile);
				}
			}
		}).exceptionally(error -> {
			if (!(error.getCause() instanceof java.util.concurrent.CancellationException)) {
				ProjectSevenHavens.log.log(java.util.logging.Level.WARNING, "Could not finish /b " + name, error);
			}
			return null;
		});
	}

	/**
	 * Get an offline player by name. Runs in an async thread so the main thread doesn't stall.
	 * @param name The name of the player to get
	 * @return A CompletableFuture that will complete with the player
	 */
	@NotNull
	public CompletableFuture<OfflinePlayer> getPlayer(String name) {
		// A partial online name must never redirect a command intended for an offline player.
		Player online = Bukkit.getPlayerExact(name);
		if (online != null) return CompletableFuture.completedFuture(online);
		CompletableFuture<OfflinePlayer> future = new CompletableFuture<>();
		var plugin = ProjectSevenHavens.plugin;
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			try {
				OfflinePlayer resolved = Bukkit.getOfflinePlayer(name);
				Bukkit.getScheduler().runTask(plugin, () -> future.complete(resolved));
			} catch (RuntimeException error) {
				if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> future.completeExceptionally(error));
			}
		});
		return future;
	}
}
