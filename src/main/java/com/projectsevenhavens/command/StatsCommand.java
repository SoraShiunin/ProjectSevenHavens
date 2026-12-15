package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.projectsevenhavens.Manager;
import com.projectsevenhavens.util.StatisticsManager;
import com.projectsevenhavens.util.StatisticsManager.Score;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.storage.DBConnection;
import com.projectsevenhavens.util.Statistic;
import com.projectsevenhavens.util.StatisticsMethods;

public class StatsCommand extends BendingCommand {

	private static final String[] getaliases = { "get", "g" };
	private static final String[] leaderboardaliases = { "leaderboard", "lb", "l" };

	private final String invalidLookup;
	private final String invalidSearchType;
	private final String invalidStatistic;
	private final String invalidPlayer;

	public StatsCommand() {
		super("stats", "/b stats <get|leaderboard> <ability|element|all> <statistic> [player|page]", ConfigManager.languageConfig.get().getString("Commands.Stats.Description"), new String[] { "statistics", "stats" });

		this.invalidLookup = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidLookup");
		this.invalidSearchType = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidSearchType");
		this.invalidStatistic = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidStatistic");
		this.invalidPlayer = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidPlayer");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!hasPermission(sender)) return;
        if (!ProjectSevenHavens.isStatisticsEnabled()) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Statistics are disabled on this server.");
            return;
        }
        if (!this.correctLength(sender, args.size(), 3, 4)) {
			return;
		}
		final CoreAbility ability = CoreAbility.getAbility(args.get(1));
		final Element element = Element.getElement(args.get(1));
		Object object = null;
		if (ability != null) {
			object = ability;
		} else if (element != null) {
			object = element;
		}
		final Statistic statistic = Statistic.getStatistic(args.get(2));

		final boolean containsGet = this.contains(args.get(0), Arrays.asList(getaliases));
		final boolean containsLeaderboard = this.contains(args.get(0), Arrays.asList(leaderboardaliases));
		if (!containsGet && !containsLeaderboard) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidLookup);
			return;
		} else if (object == null && !args.get(1).equalsIgnoreCase("all")) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidSearchType);
			return;
		} else if (statistic == null) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidStatistic);
			return;
		}
		if (containsGet) {
			Player target = null;
			if (args.size() == 4) {
				target = Bukkit.getPlayerExact(args.get(3));
				if (target == null || target.hasMetadata("NPC") || sender instanceof Player viewer && !viewer.canSee(target)) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.invalidPlayer.replace("%player%", args.get(3)));
					return;
				}
			} else {
				if (this.isPlayer(sender)) {
					target = (Player) sender;
				} else {
					return;
				}
			}
			final String message = this.getTarget(object, statistic, target);
			ChatUtil.sendBrandingMessage(sender, ChatColor.translateAlternateColorCodes('&', message));
		} else if (containsLeaderboard) {
			final int requested;
			try {
				requested = args.size() == 4 ? Integer.parseInt(args.get(3)) : 1;
				if (requested < 1) throw new NumberFormatException();
			} catch (NumberFormatException invalid) {
				sender.sendMessage(UiColors.NEGATIVE + "Use a whole page number starting at 1.");
				return;
			}
			final Object scope = object;
            var db = DBConnection.sql;
            var plugin = ProjectSevenHavens.plugin;
            Manager.getManager(StatisticsManager.class).leaderboard(statistic, scope).whenComplete((ranking, error) -> {
                if (!plugin.isEnabled() || DBConnection.sql != db) return;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (DBConnection.sql != db || instances.get("stats") != this
                            || !visibleTo(sender) || sender instanceof Player p && !p.isOnline()) return;
                    if (error != null) {
                        ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Could not load statistics.");
                        return;
                    }
                    for (String line : render(sender, scope, statistic, requested, ranking)) {
                        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', line));
                    }
                });
            });
		}
	}

	@Override
	protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
		if (!visibleTo(sender)) return List.of();
		if (args.isEmpty()) return List.of("get", "leaderboard");
		boolean get = contains(args.getFirst(), Arrays.asList(getaliases));
		if (!get && !contains(args.getFirst(), Arrays.asList(leaderboardaliases))) return List.of();
		if (args.size() == 1) {
			var choices = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
			choices.add("all");
			for (Element element : Element.getAllElements()) choices.add(element.getName());
			for (Element sub : Element.getAllSubElements()) choices.add(sub.getName());
			for (CoreAbility ability : CoreAbility.getAbilitiesByName()) {
				if (ability.isEnabled() && !ability.isHiddenAbility()) choices.add(ability.getName());
			}
			return new ArrayList<>(choices);
		}
		if (args.size() == 2) return Arrays.stream(Statistic.values()).map(Statistic::getName).toList();
		if (args.size() != 3 || Statistic.getStatistic(args.get(2)) == null) return List.of();
		return get ? getOnlinePlayers(sender).stream().filter(p -> !p.hasMetadata("NPC")).map(Player::getName).toList()
				: List.of("1");
	}

	public boolean contains(final String s, final List<String> l) {
		for (final String string : l) {
			if (string.equalsIgnoreCase(s)) {
				return true;
			}
		}
		return false;
	}

	public String getTarget(final Object object, final Statistic statistic, final Player target) {
		String message = UiColors.TITLE + "%object% " + UiColors.MUTED + statistic.getDisplayName()
                + " " + UiColors.LINK + "%player%" + UiColors.DIVIDER + ": " + UiColors.POSITIVE + "%value%";
		long value = 0;
		if (object == null) {
			value = StatisticsMethods.getStatisticTotal(target.getUniqueId(), statistic);
		} else {
			value = StatisticsMethods.getStatistic(target.getUniqueId(), object, statistic);
		}
		if (object instanceof CoreAbility) {
			final CoreAbility ability = (CoreAbility) object;
			message = message.replace("%object%", ability.getElement().getColor() + ability.getName()).replace("%player%", target.getName()).replace("%value%", String.valueOf(value));
		} else if (object instanceof Element) {
			final Element element = (Element) object;
			message = message.replace("%object%", element.getColor() + element.getDisplayName()).replace("%player%", target.getName()).replace("%value%", String.valueOf(value));
		} else {
			message = message.replace("%object%", "Total").replace("%player%", target.getName()).replace("%value%", String.valueOf(value));
		}
		return message;
	}

	public List<String> getLeaderboard(final CommandSender sender, final Object object, final Statistic statistic, final int page) {
        return render(sender, object, statistic, page, ranking(statistic, object));
    }

    private List<String> render(CommandSender sender, Object object, Statistic statistic, int page, List<Score> scores) {
        int pages = Math.max(1, (scores.size() + 9) / 10);
        if (page < 1 || page > pages) {
            sender.sendMessage(UiColors.NEGATIVE + (pages == 1 ? "Only page 1 is available." : "Choose a page between 1 and " + pages + "."));
            return List.of();
        }
        String label = object instanceof CoreAbility ability ? ability.getName()
                : object instanceof Element element ? element.getDisplayName() : "Total";
        String title = label + " " + statistic.getDisplayName() + " Leaderboard";
        ChatUtil.sendBrandingMessage(sender, UiColors.TITLE + title + UiColors.DOT + UiColors.MUTED + page + "/" + pages);
        ChatUtil.sectionBreak(sender);
        List<String> messages = new ArrayList<>();
        if (scores.isEmpty()) messages.add(UiColors.MUTED + "No statistics found.");
        int first = (page - 1) * 10;
        for (int index = first; index < Math.min(first + 10, scores.size()); index++) {
            Score score = scores.get(index);
            String name = Bukkit.getOfflinePlayer(score.uuid()).getName();
            messages.add(UiColors.MUTED.toString() + (index + 1) + ") " + UiColors.TEXT
                    + (name == null ? score.uuid() : name) + UiColors.DOT + UiColors.POSITIVE + score.value());
        }
        return messages;
    }

    // Synchronous API compatibility. The command itself uses the nonblocking path above.
    private List<Score> ranking(Statistic statistic, Object object) {
        var db = DBConnection.sql;
        var result = Manager.getManager(StatisticsManager.class).leaderboard(statistic, object);
        if (!result.isDone()) db.flush();
        return result.join();
    }

    public List<UUID> pullUUIDs(final Statistic statistic) {
        return this.pullUUIDs(statistic, null);
    }

    public List<UUID> pullUUIDs(final Statistic statistic, final Object object) {
        var ids = new ArrayList<UUID>();
        for (Score score : ranking(statistic, object)) ids.add(score.uuid());
        return ids;
    }
}
