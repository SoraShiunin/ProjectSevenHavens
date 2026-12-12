package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;

import com.projectsevenhavens.ProjectSevenHavens;

public class Commands {

	private final ProjectSevenHavens plugin;

	public static Set<String> invincible = new HashSet<String>();
	public static boolean debugEnabled = false;
	public static boolean isToggledForAll = false;

	public Commands(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
		debugEnabled = ProjectSevenHavens.plugin.getConfig().getBoolean("debug");
		this.init();
	}

	// Element Aliases.
	public static String[] airaliases = { "air", "a", "airbending", "airbender" };
	public static String[] chialiases = { "chi", "c", "chiblocking", "chiblocker" };
	public static String[] earthaliases = { "earth", "e", "earthbending", "earthbender" };
	public static String[] firealiases = { "fire", "f", "firebending", "firebender" };
	public static String[] wateraliases = { "water", "w", "waterbending", "waterbender" };
	public static String[] elementaliases = { "air", "a", "airbending", "airbender", "chi", "c", "chiblocking", "chiblocker", "earth", "e", "earthbending", "earthbender", "fire", "f", "firebending", "firebender", "water", "w", "waterbending", "waterbender" };
	public static String[] avataraliases = { "avatar", "av", "avy", "aang", "korra" };

	// Combo Aliases.
	public static String[] aircomboaliases = { "aircombo", "ac", "aircombos", "airbendingcombos" };
	public static String[] chicomboaliases = { "chicombo", "cc", "chicombos", "chiblockingcombos", "chiblockercombos" };
	public static String[] earthcomboaliases = { "earthcombo", "ec", "earthcombos", "earthbendingcombos" };
	public static String[] firecomboaliases = { "firecombo", "fc", "firecombos", "firebendingcombos" };
	public static String[] watercomboaliases = { "watercombo", "wc", "watercombos", "waterbendingcombos" };

	public static String[] comboaliases = { "aircombo", "ac", "aircombos", "airbendingcombos", "chicombo", "cc", "chicombos", "chiblockingcombos", "chiblockercombos", "earthcombo", "ec", "earthcombos", "earthbendingcombos", "firecombo", "fc", "firecombos", "firebendingcombos", "watercombo", "wc", "watercombos", "waterbendingcombos" };

	// Passive Aliases.
	public static String[] passivealiases = { "airpassive", "ap", "airpassives", "airbendingpassives", "chipassive", "cp", "chipassives", "chiblockingpassives", "chiblockerpassives", "earthpassive", "ep", "earthpassives", "earthbendingpassives", "firepassive", "fp", "firepassives", "firebendingpassives", "waterpassive", "wp", "waterpassives", "waterbendingpassives" };

	// Subelement Aliases.
	public static String[] subelementaliases = { "flight", "fl", "spiritualprojection", "sp", "spiritual", "bloodbending", "bb", "healing", "heal", "icebending", "ice", "ib", "plantbending", "plant", "metalbending", "mb", "metal", "lavabending", "lb", "lava", "sandbending", "sb", "sand", "combustionbending", "combustion", "cb", "lightningbending", "lightning" };

	// Air.
	public static String[] flightaliases = { "flight", "fl" };
	public static String[] spiritualprojectionaliases = { "spiritualprojection", "sp", "spiritual" };

	// Water.
	public static String[] bloodaliases = { "bloodbending", "bb" };
	public static String[] healingaliases = { "healing", "heal" };
	public static String[] icealiases = { "icebending", "ice", "ib" };
	public static String[] plantaliases = { "plantbending", "plant" };

	// Earth.
	public static String[] metalbendingaliases = { "metalbending", "mb", "metal" };
	public static String[] lavabendingaliases = { "lavabending", "lb", "lava" };
	public static String[] sandbendingaliases = { "sandbending", "sb", "sand" };

	// Fire.
	public static String[] combustionaliases = { "combustionbending", "combustion", "cb" };
	public static String[] lightningaliases = { "lightningbending", "lightning" };

	// Miscellaneous.
	public static String[] commandaliases = { "b", "projectsevenhavens", "bending", "mtla", "tla", "bend", "psh" };

	private void init() {
		final PluginCommand sevenHavens = this.plugin.getCommand("projectsevenhavens");

		/**
		 * Set of all of the Classes which extend Command
		 */
		initializeCommands();

		final CommandExecutor exe = (s, c, label, args) -> {
			if (c == sevenHavens) {
				if (args.length > 0) {
					final List<String> sendingArgs = Arrays.asList(args).subList(1, args.length);
					for (final BendingCommand command : BendingCommand.instances.values()) {
						if (Arrays.asList(command.getAliases()).contains(args[0].toLowerCase(java.util.Locale.ROOT))) {
							command.execute(s, sendingArgs);
							return true;
						}
					}
				}

				BendingCommand.instances.get("help").execute(s, new ArrayList<String>());
				return true;
			}

			return false;
		};
		sevenHavens.setExecutor(exe);
		sevenHavens.setTabCompleter(new BendingTabComplete());

        PluginCommand paintColor = plugin.getCommand("paintcolor");
        if (paintColor != null) {
            paintColor.setExecutor((sender, command, label, args) -> {
                BendingCommand.instances.get("paintcolor").execute(sender, List.of(args));
                return true;
            });
            paintColor.setTabCompleter((sender, command, alias, args) -> args.length == 1
                    ? BendingTabComplete.getPossibleCompletions(args, BendingCommand.instances.get("paintcolor")
                            .getTabCompletion(sender, List.of())) : List.of());
        }
	}

	/**
	 * Create all the command instances. In a package level method so this can be called
	 * when the plugin is reloaded
	 */
	static void initializeCommands() {
		new AddCommand();
		new BindCommand();
		new CheckCommand();
		new BoardCommand();
		new ChooseCommand();
		new ClearCommand();
		new CopyCommand();
		new DebugCommand();
        new ExtractionCommand();
		new DisplayCommand();
		new ListCommand();
		new HelpCommand();
		new InvincibleCommand();
		new PermaremoveCommand();
		new PresetCommand();
		new ReloadCommand();
		new RemoveCommand();
		new StatsCommand();
		new StatusCommand();
		new FireColorCommand();
        new PaintColorCommand();
		new PassiveCommand();
		new ToggleCommand();
		new VersionCommand();
		new CreditsCommand();
		new WhoCommand();
		new CooldownCommand();
		new TempCommand();
	}
}
