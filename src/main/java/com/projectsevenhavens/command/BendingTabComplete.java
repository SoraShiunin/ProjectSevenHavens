package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/**
 * Completes tabbing for the bending command/subcommands.
 *
 * @author StrangeOne101
 */
public class BendingTabComplete implements TabCompleter {
	private static final java.util.Set<String> SHORTCUTS = java.util.Set.of(
			"h", "b", "c", "d", "t", "p", "pa", "s", "cr", "w", "rm");

	@Override
	public List<String> onTabComplete(final CommandSender sender, final Command command, final String alias, final String[] args) {
		if (args.length == 0 || args.length == 1) {
			var completions = new java.util.TreeSet<>(getCommandsForUser(sender));
			for (BendingCommand cmd : BendingCommand.instances.values()) {
				if (!cmd.visibleTo(sender)) continue;
				for (String shortcut : cmd.getAliases()) {
					if (SHORTCUTS.contains(shortcut)) completions.add(shortcut);
				}
			}
			return getPossibleCompletions(args, new ArrayList<>(completions));
		} else {
			for (final BendingCommand cmd : BendingCommand.instances.values()) {
				if (Arrays.asList(cmd.getAliases()).contains(args[0].toLowerCase(java.util.Locale.ROOT)) && cmd.visibleTo(sender)) {
					final List<String> newargs = new ArrayList<>();
					for (int i = 1; i < args.length - 1; i++) {
						if (!(args[i].equals("") || args[i].equals(" "))) {
							newargs.add(args[i]);
						}
					}
					return getPossibleCompletions(args, cmd.getTabCompletion(sender, newargs));
				}
			}
		}

		return new ArrayList<>();
	}

	/**
	 * Breaks down the possible list and returns what is applicble depending on
	 * what the user has currently typed.
	 *
	 * @author D4rKDeagle<br>
	 *         <br>
	 *         (Found at
	 *         <a>https://bukkit.org/threads/help-with-bukkit-tab-completion
	 *         -api.166436</a>)
	 * @param args Args of the command. Provide all of them.
	 * @param possibilitiesOfCompletion List of things that can be given
	 */
	public static List<String> getPossibleCompletions(final String[] args, final List<String> possibilitiesOfCompletion) {
		final String argumentToFindCompletionFor = args.length == 0 ? "" : args[args.length - 1];

		final List<String> listOfPossibleCompletions = new ArrayList<String>();

		for (final String foundString : possibilitiesOfCompletion) {
			if (foundString.regionMatches(true, 0, argumentToFindCompletionFor, 0, argumentToFindCompletionFor.length())) {
				listOfPossibleCompletions.add(foundString);
			}
		}
		return listOfPossibleCompletions;
	}

	/** Returns a list of subcommands the sender can use. */
	public static List<String> getCommandsForUser(final CommandSender sender) {
		final List<String> list = new ArrayList<String>();
		for (final String cmd : BendingCommand.instances.keySet()) {
			if (BendingCommand.instances.get(cmd).visibleTo(sender)) {
				list.add(cmd);
			}
		}
		Collections.sort(list);
		return list;
	}
}
