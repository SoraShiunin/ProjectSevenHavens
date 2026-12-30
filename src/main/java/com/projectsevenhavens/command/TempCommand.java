package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		var liveBranch254 = BloodGate.TempCommand_execute_branch1.observe(hasPermission(sender));
		if (liveBranch254.probe == 2) liveBranch254 = liveBranch254.observe(correctLength(sender, args.size(), 1, 4));
		if (liveBranch254.accept()) return;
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

		var liveBranch255 = BloodGate.TempCommand__execute_branch1.observe(player == null);
		if (liveBranch255.probe == 2) liveBranch255 = liveBranch255.observe(player.hasPlayedBefore());
		if (liveBranch255.probe == 3) liveBranch255 = liveBranch255.observe(player.isOnline());
		if (liveBranch255.accept()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
			return;
		}

		String action = actionName(args.getFirst());
		boolean all = args.get(2).equalsIgnoreCase("all");
		Element element = all ? null : Element.fromString(args.get(2));
		var liveBranch256 = BloodGate.TempCommand__execute_branch2.observe(element == Element.GLOBAL);
		if (liveBranch256.probe == 2) liveBranch256 = liveBranch256.observe(all);
		if (liveBranch256.probe == 3) liveBranch256 = liveBranch256.observe(element == null);
		if (liveBranch256.accept()) {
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
            var liveBranch257 = BloodGate.TempCommand_withProfile_branch1.observe(currentSender(sender));
            if (liveBranch257.probe == 2) liveBranch257 = liveBranch257.observe(failure instanceof java.util.concurrent.CancellationException);
            if (liveBranch257.probe == 3) liveBranch257 = liveBranch257.observe(hasPermission(sender));
            if (liveBranch257.probe == 4) liveBranch257 = liveBranch257.observe(hasPermission(sender, action));
            if (liveBranch257.accept()) return;
            var liveBranch258 = BloodGate.TempCommand_withProfile_branch2.observe(failure != null);
            if (liveBranch258.probe == 2) liveBranch258 = liveBranch258.observe(profile == null);
            if (liveBranch258.probe == 3) liveBranch258 = liveBranch258.observe(BendingPlayer.getCachedOffline(target) != profile);
            if (liveBranch258.accept()) {
                ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerNotFound);
                return;
            }
            var liveBranch259 = BloodGate.TempCommand_withProfile_branch3.observe(profile.isPermaRemoved());
            if (liveBranch259.probe == 2) liveBranch259 = liveBranch259.observe(action.equals("add"));
            if (liveBranch259.probe == 3) liveBranch259 = liveBranch259.observe(action.equals("extend"));
            if (liveBranch259.accept()) {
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

	// Each grant can fire a synchronous event that changes the sender's permissions or the profile.
	private boolean allowBulkEdit(CommandSender sender, OfflineBendingPlayer bPlayer, String action) {
		var gate = BloodGate.TempCommand_adjustElement_branch1.observe(currentProfile(sender, bPlayer));
		if (gate.probe == 2) gate = gate.observe(hasPermission(sender));
		if (gate.probe == 3) gate = gate.observe(hasPermission(sender, action));
		return !gate.accept();
	}

	private void addElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, long time) {
		if (element == null) {
            for (Element candidate : Element.getAllElements()) {
                var liveBranch260 = BloodGate.TempCommand_addElement_branch1.observe(candidate == Element.AVATAR);
                if (liveBranch260.probe == 2) liveBranch260 = liveBranch260.observe(candidate == Element.GLOBAL);
                if (liveBranch260.accept()) continue;
                if (!allowBulkEdit(sender, bPlayer, "add")) return;
                addElement(candidate, bPlayer, sender, time);
            }
            return;
        }
        boolean sub = element instanceof SubElement;

		boolean permanent = sub ? bPlayer.getSubElements().contains(element) : bPlayer.getElements().contains(element);
		boolean timed = !permanent && (sub ? bPlayer.getTempSubElements().containsKey(element) : bPlayer.getTempElements().containsKey(element));
		long expiry = timed ? bPlayer.getTempElementTime(element) : 0L;
		int state = BloodRules.commands_temp(true, sub, permanent, expiry, System.currentTimeMillis(), false);
		String conflict = switch (state) {
			case 1 -> this.alreadyHasElement;
			case 2 -> this.alreadyHasSubElement;
			case 3 -> this.alreadyHasTempElement;
			case 4 -> this.alreadyHasTempSubElement;
			default -> null;
		};
		if (state != 0) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + conflict.replace("{target}", bPlayer.getName()));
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
			// Snapshot deadlines too. A listener can replace a later grant under the same key.
			var grants = new java.util.LinkedHashMap<Element, Long>(bPlayer.getTempElements());
			grants.putAll(bPlayer.getTempSubElements());
			grants.values().removeIf(until -> until <= System.currentTimeMillis());
			if (grants.isEmpty()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + removeNoElements.replace("{target}", bPlayer.getName()));
			}
			for (var grant : grants.entrySet()) {
				if (!allowBulkEdit(sender, bPlayer, delta > 0 ? "extend" : "reduce")) return;
				if (bPlayer.getTempElementTime(grant.getKey()) != grant.getValue().longValue()) continue;
				adjustElement(grant.getKey(), bPlayer, sender, delta);
			}
			return;
		}
		long expiry = bPlayer.getTempElementTime(element);
		long now = System.currentTimeMillis();
		boolean linked = expiry <= now && element instanceof SubElement sub && bPlayer.hasTempSubElement(sub);
		int grantState = BloodRules.commands_temp(false, element instanceof SubElement, false, expiry, now, linked);
		if (grantState != 0) {
			if (grantState == 5) {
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
		int plan = BloodRules.profilegate_temporary(false, all, bPlayer.hasTempElement(element));
		boolean removed = false;
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.PROFILEGATE_OP_MISSING -> {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.removeElementNotFound
							.replace("{element}", element.toString())
							.replace("{bending}", element.getType().getBending())
							.replace("{bender}", element.getType().getBender())
							.replace("{bend}", element.getType().getBend())
							.replace("{target}", bPlayer.getName()));
				}
				case BloodRules.PROFILEGATE_OP_REMOVE -> {
					if (!bPlayer.removeTempElement(element, sender)) return false;
					removed = true;
				}
				case BloodRules.PROFILEGATE_OP_CONFIRM -> {
					ChatUtil.sendBrandingMessage(sender, UiColors.TEXT + this.removeSuccessOther
							.replace("{element}", element.toString())
							.replace("{bending}", element.getType().getBending())
							.replace("{bender}", element.getType().getBender())
							.replace("{bend}", element.getType().getBend())
							.replace("{target}", bPlayer.getName()));
				}
				case BloodRules.PROFILEGATE_OP_NOTIFY -> {
					if (notifyTarget(bPlayer, sender)) {
						ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), UiColors.TEXT + this.removeSuccess
								.replace("{element}", element.toString())
								.replace("{bending}", element.getType().getBending())
								.replace("{bender}", element.getType().getBender())
								.replace("{bend}", element.getType().getBend()));
					}
				}
			}
		}
		return removed;
	}

	private void removeAll(OfflineBendingPlayer bPlayer, CommandSender sender) {
		var elements = new java.util.LinkedHashMap<Element, Long>();
		boolean removed = false;
		for (int plan = BloodRules.profilegate_temporary(true, true, false); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.PROFILEGATE_OP_SNAPSHOT -> elements.putAll(bPlayer.getTempElements());
				case BloodRules.PROFILEGATE_OP_CHILDREN -> elements.putAll(bPlayer.getTempSubElements());
				case BloodRules.PROFILEGATE_OP_PRUNE -> {
					for (var grant : elements.entrySet()) {
						if (!allowBulkEdit(sender, bPlayer, "remove")) return;
						if (bPlayer.getTempElementTime(grant.getKey()) != grant.getValue().longValue()) continue;
						if (removeElement(grant.getKey(), bPlayer, sender, true)) removed = true;
					}
				}
				case BloodRules.PROFILEGATE_OP_EMPTY -> {
					if (!removed) ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE
							+ removeNoElements.replace("{target}", bPlayer.getName()));
				}
			}
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch262 = BloodGate.TempCommand_getTabCompletion_branch1.observe(args.size() >= 4);
		if (liveBranch262.probe == 2) liveBranch262 = liveBranch262.observe(sender.hasPermission("bending.command.temp"));
		if (liveBranch262.accept()) {
			return new ArrayList<>();
		}
		String action = args.isEmpty() ? "" : actionName(args.getFirst());
		var liveBranch263 = BloodGate.TempCommand_getTabCompletion_branch2.observe(args.isEmpty());
		if (liveBranch263.probe == 2) liveBranch263 = liveBranch263.observe(action.isEmpty());
		if (liveBranch263.probe == 3) liveBranch263 = liveBranch263.observe(sender.hasPermission("bending.command.temp." + action));
		if (liveBranch263.accept()) return List.of();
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
