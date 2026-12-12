package com.projectsevenhavens.command;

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
		super("stats", "/b stats <get/leaderboard> <ability/element/all> <statistic> [player/page]", ConfigManager.languageConfig.get().getString("Commands.Stats.Description"), new String[] { "statistics", "stats" });

		this.invalidLookup = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidLookup");
		this.invalidSearchType = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidSearchType");
		this.invalidStatistic = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidStatistic");
		this.invalidPlayer = ConfigManager.languageConfig.get().getString("Commands.Stats.InvalidPlayer");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!hasPermission(sender)) return;
        if (!ProjectSevenHavens.isStatisticsEnabled()) {
            ChatUtil.sendBrandingMessage(sender, ChatColor.RED + "Statistics are disabled on this server.");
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
			ChatUtil.sendBrandingMessage(sender, this.invalidLookup);
			return;
		} else if (object == null && !args.get(1).equalsIgnoreCase("all")) {
			ChatUtil.sendBrandingMessage(sender, this.invalidSearchType);
			return;
		} else if (statistic == null) {
			ChatUtil.sendBrandingMessage(sender, this.invalidStatistic);
			return;
		}
		if (containsGet) {
			Player target = null;
			if (args.size() == 4) {
				target = ProjectSevenHavens.plugin.getServer().getPlayer(args.get(3));
				if (target == null) {
					ChatUtil.sendBrandingMessage(sender, this.invalidPlayer.replace("%player%", args.get(3)));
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
			int page = 1;
			try {
				page = Integer.parseInt(args.get(3));
			} catch (IndexOutOfBoundsException | NumberFormatException e) {}
			final Object scope = object;
            final int requested = page;
            var db = DBConnection.sql;
            var plugin = ProjectSevenHavens.plugin;
            Manager.getManager(StatisticsManager.class).leaderboard(statistic, scope).whenComplete((ranking, error) -> {
                if (!plugin.isEnabled() || DBConnection.sql != db) return;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (DBConnection.sql != db || instances.get("stats") != this
                            || !visibleTo(sender) || sender instanceof Player p && !p.isOnline()) return;
                    if (error != null) {
                        ChatUtil.sendBrandingMessage(sender, ChatColor.RED + "Could not load statistics.");
                        return;
                    }
                    for (String line : render(sender, scope, statistic, requested, ranking)) {
                        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', line));
                    }
                });
            });
		}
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
		String message = "&8- &f%object% " + statistic.getDisplayName() + " &e%player%: " + "&f%value%";
		long value = 0;
		if (object == null) {
			value = StatisticsMethods.getStatisticTotal(target.getUniqueId(), statistic);
		} else {
			value = StatisticsMethods.getStatistic(target.getUniqueId(), object, statistic);
		}
		if (object instanceof CoreAbility) {
			final CoreAbility ability = (CoreAbility) object;
			message = message.replace("%object%", ability.getName()).replace("%player%", target.getName()).replace("%value%", String.valueOf(value));
		} else if (object instanceof Element) {
			final Element element = (Element) object;
			message = message.replace("%object%", element.getName()).replace("%player%", target.getName()).replace("%value%", String.valueOf(value));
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
        int current = Math.clamp(page, 1, pages);
        String label = object instanceof CoreAbility ability ? ability.getName()
                : object instanceof Element element ? element.getName() : "Total";
        String title = label + " " + statistic.getDisplayName() + " Leaderboard";
        ChatUtil.sendBrandingMessage(sender, ChatColor.translateAlternateColorCodes('&',
                "&8- &f" + title + " &8- [&7" + current + "/" + pages + "&8]"));
        List<String> messages = new ArrayList<>();
        if (scores.isEmpty()) messages.add("&7No statistics found.");
        int first = (current - 1) * 10;
        for (int index = first; index < Math.min(first + 10, scores.size()); index++) {
            Score score = scores.get(index);
            String name = Bukkit.getOfflinePlayer(score.uuid()).getName();
            messages.add("&7" + (index + 1) + ") &e" + (name == null ? score.uuid() : name) + " &f" + score.value());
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
