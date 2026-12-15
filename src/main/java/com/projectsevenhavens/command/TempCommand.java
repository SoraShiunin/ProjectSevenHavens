package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TimeUtil;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Executor for /b temp. Extends {@link BendingCommand}.
 *
 */
public class TempCommand extends BendingCommand {

	protected static TempCommand TEMP_COMMAND; //So the remove command can access some of the temp command methods

	private final String playerNotFound;
	private final String invalidElement;
	private final String invalidTime;
	private final String addedSuccess;
	private final String addedSuccessOther;
	private final String addedSuccessAvatar;
	private final String addedSuccessOtherAvatar;
	private final String extendSuccess;
	private final String extendSuccessOther;
	private final String reduceSuccess;
	private final String reduceSuccessOther;
	private final String reduceSuccessRemove;
	private final String reduceSuccessOtherRemove;
	private final String removeSuccess;
	private final String removeSuccessOther;
	private final String removeElementNotFound;
	private final String removeNoElements;
	private final String alreadyHasTempElement;
	private final String alreadyHasElement;
	private final String alreadyHasSubElement;
	private final String alreadyHasTempSubElement;

	private static final List<String> ACTIONS = List.of("add", "extend", "reduce", "remove");

	private static String actionName(String token) {
		return switch (token.toLowerCase(java.util.Locale.ROOT)) {
			case "add", "a" -> "add";
			case "extend", "e" -> "extend";
			case "reduce", "re" -> "reduce";
			case "remove", "r" -> "remove";
			default -> "";
		};
	}

	@Override
	public boolean visibleTo(CommandSender sender) {
		return super.visibleTo(sender) && ACTIONS.stream().anyMatch(a -> sender.hasPermission("bending.command.temp." + a));
	}

	public TempCommand() {
		super("temp", "/b temp <add|extend|reduce|remove> <player> <element|all> [time]",
				ConfigManager.languageConfig.get().getString("Commands.Temp.Description.Main"), new String[] { "temp", "te", "temporary"});

		this.playerNotFound = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.PlayerNotFound"));
		this.invalidElement = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.InvalidElement"));
		this.invalidTime = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.InvalidTime"));
		this.alreadyHasElement = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.AlreadyHasElement"));
		this.alreadyHasSubElement = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.AlreadyHasSubElement"));
		this.alreadyHasTempElement = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.AlreadyHasTempElement"));
		this.alreadyHasTempSubElement = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.AlreadyHasTempSubElement"));
		this.addedSuccess = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Add.Success"));
		this.addedSuccessAvatar = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Add.SuccessAvatar"));
		this.addedSuccessOther = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Add.SuccessOther"));
		this.addedSuccessOtherAvatar = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Add.SuccessAvatarOther"));
		this.extendSuccess = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Extend.Success"));
		this.extendSuccessOther = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Extend.SuccessOther"));
		this.reduceSuccess = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Reduce.Success"));
		this.reduceSuccessOther = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Reduce.SuccessOther"));
		this.reduceSuccessRemove = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Reduce.SuccessRemove"));
		this.reduceSuccessOtherRemove = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Reduce.SuccessOtherRemove"));
		this.removeSuccess = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Remove.Success"));
		this.removeSuccessOther = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Remove.SuccessOther"));
		this.removeElementNotFound = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Remove.ElementNotFound"));
		this.removeNoElements = ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Temp.Remove.NoElements"));

		TEMP_COMMAND = this;
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!hasPermission(sender) || !correctLength(sender, args.size(), 1, 4)) return;
		String action = actionName(args.getFirst());
		if (action.isEmpty()) {
			help(sender, true);
			return;
		}
		if (!hasPermission(sender, action)) return;
		if (args.size() != (action.equals("remove") ? 3 : 4)) {
			help(sender, Character.toUpperCase(action.charAt(0)) + action.substring(1));
			return;
		}

		var database = com.projectsevenhavens.storage.DBConnection.sql;
        getPlayer(args.get(1)).thenAccept(p -> {
            if (database == com.projectsevenhavens.storage.DBConnection.sql && currentSender(sender)) _execute(p, sender, args);
        });

	}

	public void _execute(OfflinePlayer player, final CommandSender sender, final List<String> args) {

		if (player == null || !player.hasPlayedBefore() && !player.isOnline()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
			return;
		}

		String action = actionName(args.getFirst());
		boolean all = args.get(2).equalsIgnoreCase("all");
		Element element = all ? null : Element.fromString(args.get(2));
		if (element == Element.GLOBAL || !all && element == null) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidElement);
			return;
		}
		if (action.equals("remove")) {
			withProfile(player, sender, action, profile -> {
				if (all) removeAll(profile, sender);
				else removeElement(element, profile, sender, false);
			});
			return;
		}

		final long time;

		try {
			time = TimeUtil.unformatTime(args.get(3));

			if (time <= 0) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidTime);
				return;
			}
		} catch (NumberFormatException e) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidTime);
			return;
		}

		withProfile(player, sender, action, profile -> {
			switch (action) {
				case "add" -> addElement(element, profile, sender, time);
				case "extend" -> adjustElement(element, profile, sender, time);
				case "reduce" -> adjustElement(element, profile, sender, -time);
			}
		});
	}

    private static boolean notifyTarget(OfflineBendingPlayer profile, CommandSender sender) {
        return profile instanceof BendingPlayer active && active.getPlayer().isOnline()
                && BendingPlayer.getBendingPlayer(active.getPlayer()) == active
                && (!(sender instanceof Player p) || !p.getUniqueId().equals(profile.getUUID()));
    }

    private boolean currentSender(CommandSender sender) {
        return instances.get("temp") == this && (!(sender instanceof Player p) || p.isOnline());
    }

    private void withProfile(OfflinePlayer target, CommandSender sender, String action,
                             java.util.function.Consumer<OfflineBendingPlayer> operation) {
        // Profile completion already runs on the primary thread. Do not retain a stale login for another tick.
        BendingPlayer.getOrLoadOfflineAsync(target).whenComplete((profile, failure) -> {
            if (!currentSender(sender) || failure instanceof java.util.concurrent.CancellationException
                    || !hasPermission(sender) || !hasPermission(sender, action)) return;
            if (failure != null || profile == null || BendingPlayer.getCachedOffline(target) != profile) {
                ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
                return;
            }
            if (profile.isPermaRemoved() && (action.equals("add") || action.equals("extend"))) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Preset.Other.BendingPermanentlyRemoved"));
				return;
			}
			operation.accept(profile);
        });
    }

	private void help(CommandSender sender, String type) {
		if (!hasPermission(sender, type.toLowerCase(java.util.Locale.ROOT))) return;

		String cmd = "/b temp " + type.toLowerCase(java.util.Locale.ROOT) + " <player> <element|all> <time>";
		if (type.equalsIgnoreCase("remove")) cmd = "/b temp remove <player> <element|all>";

		sender.sendMessage(ChatUtil.color(UiColors.TITLE + ConfigManager.languageConfig.get().getString("Commands.ProperUsage")
				.replace("{command}", UiColors.LINK + cmd)));
		sender.sendMessage(ChatUtil.color(UiColors.TEXT + ConfigManager.languageConfig.get().getString("Commands.Temp.Description." + type)));
	}

	private void addElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, long time) {
		if (element == null) {
            for (Element candidate : Element.getAllElements()) {
                if (candidate == Element.AVATAR || candidate == Element.GLOBAL) continue;
                if (BendingPlayer.getCachedOffline(bPlayer.getPlayer()) != bPlayer) return;
                addElement(candidate, bPlayer, sender, time);
            }
            return;
        }
        boolean sub = element instanceof SubElement;

		if (!sub && bPlayer.getElements().contains(element)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.alreadyHasElement.replace("{target}", bPlayer.getName()));
			return;
		} else if (sub && bPlayer.getSubElements().contains(element)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.alreadyHasSubElement.replace("{target}", bPlayer.getName()));
			return;
		} else if (!sub && bPlayer.getTempElements().containsKey(element) && bPlayer.getTempElementTime(element) > System.currentTimeMillis()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.alreadyHasTempElement.replace("{target}", bPlayer.getName()));
			return;
		} else if (sub && bPlayer.getTempSubElements().containsKey(element) && bPlayer.getTempElementTime(element) > System.currentTimeMillis()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.alreadyHasTempSubElement.replace("{target}", bPlayer.getName()));
			return;
		}

		if (!bPlayer.addTempElement(element, sender, time)) return;

		String message = element == Element.AVATAR ? addedSuccessAvatar : addedSuccess;
		String messageOther = element == Element.AVATAR ? addedSuccessOtherAvatar : addedSuccessOther;

		String newExpiryString = TimeUtil.formatTime(time, true);


		ChatUtil.sendBrandingMessage(sender, UiColors.TEXT + messageOther
				.replace("{element}", element.toString() + UiColors.TEXT)
				.replace("{bending}", element.getColor() + element.getType().getBending()+ UiColors.TEXT)
				.replace("{bender}", element.getColor() + element.getType().getBender()+ UiColors.TEXT)
				.replace("{bend}", element.getColor() + element.getType().getBend() + UiColors.TEXT)
				.replace("{target}", bPlayer.getName())
				.replace("{time}", newExpiryString));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), UiColors.TEXT + message
					.replace("{element}", element.toString() + UiColors.TEXT)
					.replace("{bending}", element.getColor() + element.getType().getBending() + UiColors.TEXT)
					.replace("{bender}", element.getColor() + element.getType().getBender() + UiColors.TEXT)
					.replace("{bend}", element.getColor() + element.getType().getBend() + UiColors.TEXT)
					.replace("{time}", newExpiryString));
		}
	}

	private void adjustElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, long delta) {
		if (element == null) {
			// Snapshot only the grants present at the start. Recalculation can remove linked children.
			List<Element> grants = new ArrayList<>(bPlayer.getTempElements().keySet());
			grants.addAll(bPlayer.getTempSubElements().keySet());
			grants.removeIf(e -> bPlayer.getTempElementTime(e) <= System.currentTimeMillis());
			if (grants.isEmpty()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + removeNoElements.replace("{target}", bPlayer.getName()));
			}
			for (Element grant : grants) {
				if (!currentProfile(sender, bPlayer) || !hasPermission(sender)
						|| !hasPermission(sender, delta > 0 ? "extend" : "reduce")) return;
				adjustElement(grant, bPlayer, sender, delta);
			}
			return;
		}
		long expiry = bPlayer.getTempElementTime(element);
		if (expiry <= System.currentTimeMillis()) {
			if (element instanceof SubElement sub && bPlayer.hasTempSubElement(sub)) {
				sender.sendMessage(UiColors.WARNING + "This grant follows its parent. Change the parent timer instead.");
			} else {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + removeElementNotFound
						.replace("{element}", element.toString()).replace("{target}", bPlayer.getName())
						.replace("{bending}", element.getType().getBending()).replace("{bender}", element.getType().getBender())
						.replace("{bend}", element.getType().getBend()));
			}
			return;
		}
		if (!bPlayer.adjustTempElement(element, sender, delta)) return;
		long remaining = bPlayer.getTempElementRelativeTime(element);
		String newExpiryString = TimeUtil.formatTime(remaining);
		String message = delta > 0 ? extendSuccess : remaining == 0 ? reduceSuccessRemove : reduceSuccess;
		String messageOther = delta > 0 ? extendSuccessOther : remaining == 0 ? reduceSuccessOtherRemove : reduceSuccessOther;

		ChatUtil.sendBrandingMessage(sender, UiColors.TEXT + messageOther
				.replace("{element}", element.toString())
				.replace("{bending}", element.getType().getBending())
				.replace("{bender}", element.getType().getBender())
				.replace("{bend}", element.getType().getBend())
				.replace("{target}", bPlayer.getName())
				.replace("{time}", newExpiryString));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), UiColors.TEXT + message
					.replace("{element}", element.toString())
					.replace("{bending}", element.getType().getBending())
					.replace("{bender}", element.getType().getBender())
					.replace("{bend}", element.getType().getBend())
					.replace("{time}", newExpiryString));
		}
	}

	public boolean removeElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, boolean all) {
		//If they don't have it, or they do but it has already expired

		if (!bPlayer.hasTempElement(element)) { //or it has already expired
			if (!all) { //Don't bother the player if we are doing it for all elements
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.removeElementNotFound
						.replace("{element}", element.toString())
						.replace("{bending}", element.getType().getBending())
						.replace("{bender}", element.getType().getBender())
						.replace("{bend}", element.getType().getBend())
						.replace("{target}", bPlayer.getName()));
			}
			return false;
		}

		if (!bPlayer.removeTempElement(element, sender)) return false;

		ChatUtil.sendBrandingMessage(sender, UiColors.TEXT + this.removeSuccessOther
				.replace("{element}", element.toString())
				.replace("{bending}", element.getType().getBending())
				.replace("{bender}", element.getType().getBender())
				.replace("{bend}", element.getType().getBend())
				.replace("{target}", bPlayer.getName()));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), UiColors.TEXT + this.removeSuccess
					.replace("{element}", element.toString())
					.replace("{bending}", element.getType().getBending())
					.replace("{bender}", element.getType().getBender())
					.replace("{bend}", element.getType().getBend()));
		}

		return true;
	}

	private void removeAll(OfflineBendingPlayer bPlayer, CommandSender sender) {
		List<Element> elements = new ArrayList<>(bPlayer.getTempElements().keySet()); //Clone the keyset so we don't get concurrent modifications
		elements.addAll(bPlayer.getTempSubElements().keySet());
		boolean removed = false;

		for (Element e : elements) {
            if (BendingPlayer.getCachedOffline(bPlayer.getPlayer()) != bPlayer) return;
			if (removeElement(e, bPlayer, sender, true)) removed = true;
		}

		if (!removed) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.removeNoElements.replace("{target}", bPlayer.getName()));
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 4 || !sender.hasPermission("bending.command.temp")) {
			return new ArrayList<>();
		}
		String action = args.isEmpty() ? "" : actionName(args.getFirst());
		if (!args.isEmpty() && (action.isEmpty() || !sender.hasPermission("bending.command.temp." + action))) return List.of();
		final List<String> l = new ArrayList<String>();
		if (args.size() == 0) {
			for (String cmd : ACTIONS) {
				if (sender.hasPermission("bending.command.temp." + cmd)) l.add(cmd);
			}
		} else if (args.size() == 1) {
			return getOnlinePlayerNames(sender);
		} else if (args.size() == 2) {
			l.addAll(Arrays.stream(Element.getAllElements()).filter(e -> e != Element.GLOBAL).map(Element::getName).toList());
			l.addAll(Arrays.stream(Element.getAllSubElements()).map(Element::getName).toList());

			l.add("all");
		} else if (!action.equals("remove")){
			l.add("30m");
			l.add("30d");
			l.add("1h");
			l.add("1d");
			l.add("6h");
			l.add("24h");
			l.add("7d");
		}

		return l;
	}
}
