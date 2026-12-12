package com.projectsevenhavens.command;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TimeUtil;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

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

	private final String[] addAliases = {"add", "a"};
	private final String[] extendAliases = {"extend", "e"};
	private final String[] reduceAliases = {"reduce", "re"};
	private final String[] removeAliases = {"remove", "r"};

	public TempCommand() {
		super("temp", "/b temp <Add/Extend/Reduce/Remove> <Player> [Element] [Time]",
				ConfigManager.languageConfig.get().getString("Commands.Temp.Description.Main"), new String[] { "temp", "te", "temporary", "tempadd", "addtemp"});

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
		if (!this.correctLength(sender, args.size(), 1, 4)) {
			return;
		} else if (args.size() < 3 || (args.size() == 3 && !Arrays.asList(removeAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT)))) {
			if (!this.hasPermission(sender)) {
				return;
			}

			if (Arrays.asList(addAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
				help(sender, "Add");
			} else if (Arrays.asList(extendAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
				help(sender, "Extend");
			} else if (Arrays.asList(reduceAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
				help(sender, "Reduce");
			} else if (Arrays.asList(removeAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
				help(sender, "Remove");
			} else {
				help(sender, true);
			}
			return;
		}

		var database = com.projectsevenhavens.storage.DBConnection.sql;
        getPlayer(args.get(1)).thenAccept(p -> {
            if (database == com.projectsevenhavens.storage.DBConnection.sql && currentSender(sender)) _execute(p, sender, args);
        });

	}

	public void _execute(OfflinePlayer player, final CommandSender sender, final List<String> args) {

		if (player == null || !player.hasPlayedBefore() && !player.isOnline()) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerNotFound);
			return;
		}

		if (Arrays.asList(removeAliases).contains(args.getFirst().toLowerCase(java.util.Locale.ROOT))) {
            if (!hasPermission(sender, "remove")) return;
            if (args.size() != 3) { help(sender, "Remove"); return; }
            boolean all = args.get(2).equalsIgnoreCase("all");
            Element element = all ? null : Element.fromString(args.get(2));
            if (!all && element == null) {
                ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.invalidElement);
                return;
            }
            withProfile(player, sender, "remove", profile -> {
                if (all) removeAll(profile, sender);
                else removeElement(element, profile, sender, false);
            });
            return;
        }

        Element element = args.get(2).equalsIgnoreCase("all") ? null : Element.fromString(args.get(2));

		if (element == Element.GLOBAL || element == null && !args.get(2).equalsIgnoreCase("all")) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.invalidElement);
			return;
		}

		final long time;

		try {
			time = TimeUtil.unformatTime(args.get(3));

			if (time <= 0) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.invalidTime);
				return;
			}
		} catch (NumberFormatException e) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.invalidTime);
			return;
		}

		if (Arrays.asList(addAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
			if (!hasPermission(sender, "add")) return;
			withProfile(player, sender, "add", profile -> addElement(element, profile, sender, time));
		} else if (Arrays.asList(extendAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
			if (!hasPermission(sender, "extend")) return;
			withProfile(player, sender, "extend", profile -> extendElement(element, profile, sender, time));
		} else if (Arrays.asList(reduceAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))) {
			if (!hasPermission(sender, "reduce")) return;
			withProfile(player, sender, "reduce", profile -> reduceElement(element, profile, sender, time, false));
		}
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
            if (!currentSender(sender) || failure instanceof java.util.concurrent.CancellationException || !hasPermission(sender, action)) return;
            if (failure != null || profile == null || BendingPlayer.getCachedOffline(target) != profile) {
                ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerNotFound);
                return;
            }
            if (profile.isPermaRemoved() && (action.equals("add") || action.equals("extend"))) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + ConfigManager.languageConfig.get().getString("Commands.Preset.Other.BendingPermanentlyRemoved"));
				return;
			}
			operation.accept(profile);
        });
    }

	private void help(CommandSender sender, String type) {
		if (!hasPermission(sender, type.toLowerCase(java.util.Locale.ROOT))) return;

		String cmd = "/b temp " + type.toLowerCase(java.util.Locale.ROOT) + " <player> <element> <time>";
		if (type.equalsIgnoreCase("remove")) cmd = "/b temp remove <player> <element>";

		sender.sendMessage(ChatUtil.color(ChatColor.GOLD + ConfigManager.languageConfig.get().getString("Commands.ProperUsage")
				.replace("{command}", ChatColor.DARK_AQUA + cmd)));
		sender.sendMessage(ChatUtil.color(ChatColor.YELLOW + ConfigManager.languageConfig.get().getString("Commands.Temp.Description." + type)));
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
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.alreadyHasElement.replace("{target}", bPlayer.getName()));
			return;
		} else if (sub && bPlayer.getSubElements().contains(element)) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.alreadyHasSubElement.replace("{target}", bPlayer.getName()));
			return;
		} else if (!sub && bPlayer.getTempElements().containsKey(element) && bPlayer.getTempElementTime(element) > System.currentTimeMillis()) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.alreadyHasTempElement.replace("{target}", bPlayer.getName()));
			return;
		} else if (sub && bPlayer.getTempSubElements().containsKey(element) && bPlayer.getTempElementTime(element) > System.currentTimeMillis()) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.alreadyHasTempSubElement.replace("{target}", bPlayer.getName()));
			return;
		}

		if (!bPlayer.addTempElement(element, sender, time)) return;

		String message = element == Element.AVATAR ? addedSuccessAvatar : addedSuccess;
		String messageOther = element == Element.AVATAR ? addedSuccessOtherAvatar : addedSuccessOther;

		String newExpiryString = TimeUtil.formatTime(time, true);


		ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + messageOther
				.replace("{element}", element.getColor() + element.getName() + ChatColor.YELLOW)
				.replace("{bending}", element.getColor() + element.getType().getBending()+ ChatColor.YELLOW)
				.replace("{bender}", element.getColor() + element.getType().getBender()+ ChatColor.YELLOW)
				.replace("{bend}", element.getColor() + element.getType().getBend() + ChatColor.YELLOW)
				.replace("{target}", bPlayer.getName())
				.replace("{time}", newExpiryString));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), ChatColor.YELLOW + message
					.replace("{element}", element.getColor() + element.getName() + ChatColor.YELLOW)
					.replace("{bending}", element.getColor() + element.getType().getBending() + ChatColor.YELLOW)
					.replace("{bender}", element.getColor() + element.getType().getBender() + ChatColor.YELLOW)
					.replace("{bend}", element.getColor() + element.getType().getBend() + ChatColor.YELLOW)
					.replace("{time}", newExpiryString));
		}
	}

	private void extendElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, long time) {
		if (element == null) { //All elements
			for (Element e1 : Element.getAllElements()) {
                if (e1 == Element.GLOBAL) continue;
                if (BendingPlayer.getCachedOffline(bPlayer.getPlayer()) != bPlayer) return;
				extendElement(e1, bPlayer, sender, time);
			}
			for (Element e1 : Element.getAllSubElements()) {
                if (BendingPlayer.getCachedOffline(bPlayer.getPlayer()) != bPlayer) return;
				extendElement(e1, bPlayer, sender, time);
			}
			return;
		}

		boolean add;
		long oldTime;

		if (element instanceof SubElement) {
			//If they don't have it, or they do but it has already expired
			add = !bPlayer.getTempSubElements().containsKey(element) || (bPlayer.getTempSubElements().get(element) != -1 && bPlayer.getTempSubElements().get(element) < System.currentTimeMillis());

			oldTime = bPlayer.getTempSubElementRelativeTime((SubElement) element);
		} else {
			//If they don't have it, or they do but it has already expired
			add = !bPlayer.getTempElements().containsKey(element) || bPlayer.getTempElements().get(element) < System.currentTimeMillis();

			oldTime = bPlayer.getTempElementRelativeTime(element);
		}

		if (element instanceof SubElement && bPlayer.getTempSubElements().getOrDefault(element, 0L) == -1L) return;
		long newExpiry = Math.min(time, Long.MAX_VALUE - oldTime) + oldTime;
		String newExpiryString = TimeUtil.formatTime(newExpiry);

		String message = add ? (element == Element.AVATAR ? this.addedSuccessAvatar : this.addedSuccess) : this.extendSuccess;
		String messageOther = add ? (element == Element.AVATAR ? this.addedSuccessOtherAvatar : this.addedSuccessOther) : this.extendSuccessOther;

		if (!bPlayer.setTempElement(element, sender, newExpiry)) return;

		ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + messageOther
				.replace("{element}", element.getColor() + element.getName())
				.replace("{bending}", element.getType().getBending())
				.replace("{bender}", element.getType().getBender())
				.replace("{bend}", element.getType().getBend())
				.replace("{target}", bPlayer.getName())
				.replace("{time}", newExpiryString));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), ChatColor.YELLOW + message
					.replace("{element}", element.getColor() + element.getName())
					.replace("{bending}", element.getType().getBending())
					.replace("{bender}", element.getType().getBender())
					.replace("{bend}", element.getType().getBend())
					.replace("{time}", newExpiryString));
		}
	}

	private void reduceElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, long time, boolean all) {
		if (element == null) { //All elements
			for (Element e1 : Element.getAllElements()) {
                if (e1 == Element.GLOBAL) continue;
                if (BendingPlayer.getCachedOffline(bPlayer.getPlayer()) != bPlayer) return;
				reduceElement(e1, bPlayer, sender, time, true);
			}
			for (Element e1 : Element.getAllSubElements()) {
                if (BendingPlayer.getCachedOffline(bPlayer.getPlayer()) != bPlayer) return;
				reduceElement(e1, bPlayer, sender, time, true);
			}
			return;
		}

		if (element instanceof SubElement && bPlayer.getTempSubElements().containsKey(element) && bPlayer.getTempSubElements().get(element) == -1L) {
			return; //Skip elements tied to parent elements
		}

		boolean elementCheck = !bPlayer.getTempElements().containsKey(element) || bPlayer.getTempElements().get(element) < System.currentTimeMillis();
		boolean subElementCheck = !bPlayer.getTempSubElements().containsKey(element) || (bPlayer.getTempSubElements().get(element) < System.currentTimeMillis() && bPlayer.getTempSubElements().get(element) != -1L);

		//If they don't have it, or they do but it has already expired
		if (element instanceof SubElement ? subElementCheck : elementCheck) { //or it has already expired
			if (!all) { //Don't bother the player if we are doing it for all elements
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.removeElementNotFound
						.replace("{element}", element.getColor() + element.getName())
						.replace("{bending}", element.getType().getBending())
						.replace("{bender}", element.getType().getBender())
						.replace("{bend}", element.getType().getBend())
						.replace("{target}", bPlayer.getName()));
			}

			return;
		}

		boolean remove;
		long newExpiry;

		if (element instanceof SubElement) {
			remove = bPlayer.getTempSubElements().get(element) - time < System.currentTimeMillis() && bPlayer.getTempSubElements().get(element) != -1L;
			newExpiry = remove ? 0 : bPlayer.getTempSubElementRelativeTime((SubElement) element) - time;
		} else {
			remove = bPlayer.getTempElements().get(element) - time < System.currentTimeMillis();
			newExpiry = remove ? 0 : bPlayer.getTempElementRelativeTime(element) - time;
		}

		if (newExpiry <= 0L) {
			remove = true;
			newExpiry = 0L;
		}
		String newExpiraryString = TimeUtil.formatTime(newExpiry);

		String message = remove ? this.reduceSuccessRemove : this.reduceSuccess;
		String messageOther = remove ? this.reduceSuccessOtherRemove : this.reduceSuccessOther;

		if (!bPlayer.setTempElement(element, sender, newExpiry)) return;

		ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + messageOther
				.replace("{element}", element.getColor() + element.getName())
				.replace("{bending}", element.getType().getBending())
				.replace("{bender}", element.getType().getBender())
				.replace("{bend}", element.getType().getBend())
				.replace("{target}", bPlayer.getName())
				.replace("{time}", newExpiraryString));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), ChatColor.YELLOW + message
					.replace("{element}", element.getColor() + element.getName())
					.replace("{bending}", element.getType().getBending())
					.replace("{bender}", element.getType().getBender())
					.replace("{bend}", element.getType().getBend())
					.replace("{time}", newExpiraryString));
		}
	}

	public boolean removeElement(Element element, OfflineBendingPlayer bPlayer, CommandSender sender, boolean all) {
		//If they don't have it, or they do but it has already expired

		if (!bPlayer.hasTempElement(element)) { //or it has already expired
			if (!all) { //Don't bother the player if we are doing it for all elements
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.removeElementNotFound
						.replace("{element}", element.getColor() + element.getName())
						.replace("{bending}", element.getType().getBending())
						.replace("{bender}", element.getType().getBender())
						.replace("{bend}", element.getType().getBend())
						.replace("{target}", bPlayer.getName()));
			}
			return false;
		}

		if (!bPlayer.removeTempElement(element, sender)) return false;

		ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + this.removeSuccessOther
				.replace("{element}", element.getColor() + element.getName())
				.replace("{bending}", element.getType().getBending())
				.replace("{bender}", element.getType().getBender())
				.replace("{bend}", element.getType().getBend())
				.replace("{target}", bPlayer.getName()));

		if (notifyTarget(bPlayer, sender)) {
			ChatUtil.sendBrandingMessage(bPlayer.getPlayer().getPlayer(), ChatColor.YELLOW + this.removeSuccess
					.replace("{element}", element.getColor() + element.getName())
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
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.removeNoElements.replace("{target}", bPlayer.getName()));
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 4 || !sender.hasPermission("bending.command.temp")) {
			return new ArrayList<>();
		}
		final List<String> l = new ArrayList<String>();
		if (args.size() == 0) {
			for (String cmd : new String[]{"add", "extend", "reduce", "remove"}) {
				if (sender.hasPermission("bending.command.temp." + cmd)) l.add(cmd);
			}
		} else if (args.size() == 1) {
			return getOnlinePlayerNames(sender);
		} else if (args.size() == 2) {
			l.addAll(Arrays.stream(Element.getAllElements()).filter(e -> e != Element.GLOBAL).map(Element::getName).collect(Collectors.toList()));
			l.addAll(Arrays.stream(Element.getAllSubElements()).map(Element::getName).collect(Collectors.toList()));

			l.add("all");
		} else if (!Arrays.asList(removeAliases).contains(args.get(0).toLowerCase(java.util.Locale.ROOT))){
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
