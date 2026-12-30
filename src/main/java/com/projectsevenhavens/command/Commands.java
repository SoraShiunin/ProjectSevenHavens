package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodRules;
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

	// Board and spirit options use the same single-character folding as
	// equalsIgnoreCase, unlike the root-locale command aliases.
	static int[] optionWord(List<String> args) {
		return args.size() == 1 ? args.getFirst().chars()
				.map(ch -> Character.toLowerCase(Character.toUpperCase(ch))).toArray() : new int[0];
	}

	private void init() {
		final PluginCommand sevenHavens = this.plugin.getCommand("projectsevenhavens");

		/**
		 * Set of all of the Classes which extend Command
		 */
		initializeCommands();

		final CommandExecutor exe = (s, c, label, args) -> {
			if (c != sevenHavens) return false;
			if (args.length > 0) {
				// Alias arrays are live and can be extended between invocations.
				int[] word = args[0].toLowerCase(java.util.Locale.ROOT).chars().toArray();
				var registry = BendingCommand.instances.values().toArray(BendingCommand[]::new);
				var aliases = java.util.stream.IntStream.builder();
				for (int i = 0; i < registry.length; i++) {
					for (String alias : registry[i].getAliases()) {
						if (alias == null || alias.length() != word.length) continue;
						for (int j = 0; j < alias.length(); j++) aliases.add(alias.charAt(j));
						aliases.add(-i - 1);
					}
					// Resolve pending matches before calling another plugin's alias getter.
					if (i + 1 < registry.length && registry[i + 1].getClass().getClassLoader() == Commands.class.getClassLoader()) continue;
					int match = BloodRules.admin_dispatch(word, aliases.build().toArray());
					if (match >= 0) {
						registry[match].execute(s, Arrays.asList(args).subList(1, args.length));
						return true;
					}
					if (i + 1 < registry.length) aliases = java.util.stream.IntStream.builder();
				}
			}
			BendingCommand.instances.get("help").execute(s, new ArrayList<String>());
			return true;
		};
		sevenHavens.setExecutor(exe);
		sevenHavens.setTabCompleter(new BendingTabComplete());
	}

	/**
	 * Create all the command instances. In a package level method so this can be called
	 * when the plugin is reloaded
	 */
	static void initializeCommands() {
		new AddCommand();
		new BindCommand();
		new BoardCommand();
		new ChooseCommand();
		new ClearCommand();
		new CopyCommand();
		new DebugCommand();
        new ExtractionCommand();
		new EnergyCommand();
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
		new SpiritCommand();
		new TeamComboCommand();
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
