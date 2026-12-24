package com.projectsevenhavens.configuration;

import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Biome;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConfigManager {

	/** Public self-loads are restricted to these names. Each list follows hotbar slots 1 through 9. */
	public static final Map<String, List<String>> STARTER_PRESETS = Map.of(
			"default_air", List.of("AirBlast", "AirSwipe", "AirSuction", "AirShield", "AirBurst",
					"Crosswind", "AirStep", "AirScooter", "AirSpout"),
			"default_water", List.of("WaterManipulation", "Torrent", "Surge", "WaterRing", "OctopusForm",
					"WaterArms", "WaterSpout", "WaterBubble", "Purify"),
			"default_earth", List.of("EarthBlast", "RaiseEarth", "Push", "Pull", "EarthArmor",
					"EarthGrab", "EarthSurf", "Catapult", "Collapse"),
			"default_fire", List.of("FireBlast", "FireShots", "FireBreath", "FireShield", "FireBurst",
					"Backdraft", "FireJet", "HeatControl", "WallOfFire"),
			"default_chi", List.of("RapidPunch", "QuickStrike", "SwiftKick", "Paralyze", "Smokescreen",
					"RopeArrow", "HighJump", "AcrobatStance", "WarriorStance"),
			"default_spirit", List.of("SpiritStruck", "EnergyScreech", "SpiritTether", "Vortex", "Swap",
					"Vanish", "Agility2", "Float2", "SelfScale"),
			"default_light", List.of("Lumen", "LightAgility", "LightBeam", "LightBarrier", "Alleviate",
					"LightTether", "Shelter", "LightForm", "LightShot"),
			"default_dark", List.of("Strike", "DarkAgility", "DarkBeam", "Shackle", "Sap",
					"DarkTether", "Onslaught", "Shadow", "Intoxicate"));

	public static Config presetConfig;
	public static Config defaultConfig;
	public static Config languageConfig;
	public static Config avatarStateConfig;
	public static Config staminaConfig;
	private static FileConfiguration ownerSettings;

	/** Check all existing files before generating defaults or tearing down runtime state. */
	public static boolean preflight() {
		var plugin = com.projectsevenhavens.ProjectSevenHavens.plugin;
		for (String name : List.of("config.yml", "language.yml", "presets.yml")) {
			File file = new File(plugin.getDataFolder(), name);
			try {
				if (java.nio.file.Files.notExists(file.toPath())) continue;
				Config.read(file, new org.bukkit.configuration.file.YamlConfiguration());
			} catch (Exception error) {
				plugin.getLogger().severe("Cannot load " + name + " (" + error.getClass().getSimpleName()
						+ "). Check file access and YAML syntax. No settings were applied.");
				return false;
			}
		}
		return true;
	}

	public static FileConfiguration ownerSettings() {
		return ownerSettings == null ? defaultConfig.get() : ownerSettings;
	}

	public static void reloadOwnerSettings() {
		var plugin = com.projectsevenhavens.ProjectSevenHavens.plugin;
		try {
			var template = BundledDefaults.load("server-owner");
			Reaction.defaults(template);
			var settings = new Config(defaultConfig, "ServerOverrides").get();
			for (String key : settings.getKeys(true)) {
				if (settings.isConfigurationSection(key) && template.isConfigurationSection(key)) continue;
				Object value = settings.get(key);
				Object expected = template.get(key);
				boolean valid = expected instanceof Boolean && value instanceof Boolean
						|| expected instanceof Number && (value instanceof Integer || value instanceof Long)
							&& settings.getLong(key) >= 0 && settings.getLong(key) <= Integer.MAX_VALUE
						|| expected instanceof List<?> && value instanceof List<?> list && list.stream().allMatch(String.class::isInstance);
				if (!valid || key.equals("Properties.Combo.WindowTicks") && (settings.getLong(key) < 1 || settings.getLong(key) > 1200)) {
					throw new IllegalArgumentException("Invalid setting " + key + " in config.yml → ServerOverrides");
				}
			}
			settings.setDefaults(defaultConfig.get());
			ownerSettings = settings;
		} catch (IllegalArgumentException | IllegalStateException error) {
			plugin.getLogger().warning("Could not apply config.yml ServerOverrides. Keeping previous settings: " + error.getMessage());
		}
	}

	public ConfigManager() {
		presetConfig = new Config(new File("presets.yml"));
		defaultConfig = new Config(new File("config.yml"));
		languageConfig = new Config(new File("language.yml"));
		avatarStateConfig = new Config(defaultConfig, "AvatarState");
		setupStaminaConfig();

		configCheck(ConfigType.DEFAULT);
		configCheck(ConfigType.LANGUAGE);
		configCheck(ConfigType.PRESETS);
		configCheck(ConfigType.AVATAR_STATE);
		reloadOwnerSettings();
	}

	private static void setupStaminaConfig() {
		staminaConfig = new Config(defaultConfig, "Stamina");
		var settings = staminaConfig.get();
		var current = BundledDefaults.load("stamina");
		String version = "ConfigVersion.StaminaDefaults";
		if (defaultConfig.get().getInt(version, 0) < 1) {
			var previous = BundledDefaults.load("historical-stamina-defaults");
			for (String key : previous.getKeys(true)) {
				if (previous.isConfigurationSection(key) || !settings.contains(key, true)) continue;
				if (settings.get(key) instanceof Number saved && current.isSet(key)
						&& Double.compare(saved.doubleValue(), previous.getDouble(key)) == 0) {
					settings.set(key, current.get(key));
				}
			}
			defaultConfig.get().set(version, 1);
		}
		if (defaultConfig.get().getInt("ConfigVersion.BloodCosts", 0) < 1) {
			upgradeStock(settings, "Abilities.Bloodbending.AddTarget", 24.0, 120.0);
			upgradeStock(settings, "Abilities.Bloodbending.PerSecond", 16.0, 80.0);
			defaultConfig.get().set("ConfigVersion.BloodCosts", 1);
		}
		settings.setDefaults(current);
		staminaConfig.save();
	}

	public static void configCheck(final ConfigType type) {
		FileConfiguration config;
		if (type == ConfigType.PRESETS) {
			config = presetConfig.get();

			final ArrayList<String> abilities = new ArrayList<String>();
			abilities.add("FireBlast");
			abilities.add("AirBlast");
			abilities.add("WaterManipulation");
			abilities.add("EarthBlast");
			abilities.add("FireBurst");
			abilities.add("AirBurst");
			abilities.add("Torrent");
			abilities.add("Shockwave");
			abilities.add("AvatarState");

			config.addDefault("Example", abilities);
			config.addDefault("darkspiritcorrupt", STARTER_PRESETS.get("default_dark"));
			config.addDefault("lightspiritpurify", STARTER_PRESETS.get("default_light"));
			var existing = config.getKeys(false);
			for (String key : STARTER_PRESETS.keySet().stream().sorted().toList()) {
				if (existing.stream().noneMatch(key::equalsIgnoreCase)) config.addDefault(key, STARTER_PRESETS.get(key));
			}

			presetConfig.save();
		} else if (type == ConfigType.LANGUAGE) {
			config = languageConfig.get();

			config.addDefault("Chat.Enable", !hasChatPlugin());
			config.addDefault("Chat.Format", "<name>: <message>");
			textDefault(config, "Chat.Colors.Avatar", ChatColor.DARK_PURPLE.getName(), "#ED9DFF");
			config.addDefault("Chat.Colors.Energy", "#FFCAEF");
			config.addDefault("Chat.Colors.Global", "#E4DFCF");
			textDefault(config, "Chat.Colors.Air", ChatColor.GRAY.getName(), "#DCEAFF");
			textDefault(config, "Chat.Colors.AirSub", ChatColor.DARK_GRAY.getName(), "#AEBFDB");
			textDefault(config, "Chat.Colors.Spiritual", "#cab0ff", "#C6B3FF");
			textDefault(config, "Chat.Colors.Flight", "#dbf5ff", "#C2F3FF");
			config.addDefault("Chat.Colors.Sound", "#99E4EA");
			textDefault(config, "Chat.Colors.Water", ChatColor.AQUA.getName(), "#69B4FF");
			textDefault(config, "Chat.Colors.WaterSub", ChatColor.DARK_AQUA.getName(), "#9DCEFF");
			textDefault(config, "Chat.Colors.Blood", "#a30010", "#FF728D");
			textDefault(config, "Chat.Colors.Ice", "#99f5ff", "#A4F5FF");
			textDefault(config, "Chat.Colors.Plant", "#008048", "#70ED99");
			textDefault(config, "Chat.Colors.Healing", "#36d2e3", "#5DE2CA");
			textDefault(config, "Chat.Colors.Earth", ChatColor.GREEN.getName(), "#B5DF71");
			textDefault(config, "Chat.Colors.EarthSub", ChatColor.DARK_GREEN.getName(), "#D3EAA0");
			textDefault(config, "Chat.Colors.Lava", "#c73800", "#FF9865");
			textDefault(config, "Chat.Colors.Metal", "#c7c5c5", "#C2D3E5");
			textDefault(config, "Chat.Colors.Sand", "#ffdc82", "#FFE19A");
			textDefault(config, "Chat.Colors.Fire", ChatColor.RED.getName(), "#FF795F");
			textDefault(config, "Chat.Colors.FireSub", ChatColor.DARK_RED.getName(), "#FFAD85");
			textDefault(config, "Chat.Colors.BlueFire", "#1ac5fd", "#54DBFF");
			textDefault(config, "Chat.Colors.Combustion", "#690213", "#FF9A97");
			textDefault(config, "Chat.Colors.Lightning", "#820d0d", "#FFE66F");
			textDefault(config, "Chat.Colors.Chi", ChatColor.GOLD.getName(), "#FFBB67");
			textDefault(config, "Chat.Colors.ChiSub", ChatColor.YELLOW.getName(), "#FFDA93");
			config.addDefault("Chat.Colors.Daggers", "#FFCFAD");
			textDefault(config, "Chat.Colors.Spirit", "dark_aqua", "#8FAEFF");
			textDefault(config, "Chat.Colors.SpiritSub", "DARK_PURPLE", "#CBB1FF");
			textDefault(config, "Chat.Colors.LightSpirit", "aqua", "#FFF2A5");
			textDefault(config, "Chat.Colors.LightSpiritSub", "WHITE", "#FFF6D6");
			textDefault(config, "Chat.Colors.DarkSpirit", "blue", "#BC9BFF");
			textDefault(config, "Chat.Colors.DarkSpiritSub", "DARK_GRAY", "#CEB6E9");
			textDefault(config, "Chat.Colors.Primal", "light_purple", "#FF9ADD");
			textDefault(config, "Chat.Colors.PrimalSub", "LIGHT_PURPLE", "#FFC0E9");
			config.addDefault("Chat.Branding.JoinMessage.Enabled", true);
			textDefault(config, "Chat.Branding.Color", ChatColor.GOLD.getName(), "#FFD477");
			config.addDefault("Chat.Branding.Borders.TopBorder", "");
			config.addDefault("Chat.Branding.Borders.BottomBorder", "");
			config.addDefault("Chat.Branding.ChatPrefix.Prefix", "");
			config.addDefault("Chat.Branding.ChatPrefix.Suffix", " » ");
			config.addDefault("Chat.Branding.ChatPrefix.Main", "Project Seven Havens");
			config.addDefault("Chat.Branding.ChatPrefix.Hover", "Project Seven Havens bending.");
			config.addDefault("Chat.Branding.ChatPrefix.Click", "");

			config.addDefault("Chat.Prefixes.Air", "[Air]");
			config.addDefault("Chat.Prefixes.Earth", "[Earth]");
			config.addDefault("Chat.Prefixes.Fire", "[Fire]");
			config.addDefault("Chat.Prefixes.Water", "[Water]");
			config.addDefault("Chat.Prefixes.Chi", "[Chi]");
			config.addDefault("Chat.Prefixes.Avatar", "[Avatar]");
			config.addDefault("Chat.Prefixes.Nonbender", "[Nonbender]");

			textDefault(config, "Board.Title", "&lAbilities", "&#FFD477&lAbilities");
			config.addDefault("Stamina.Exhausted", "Not enough stamina.");
			textDefault(config, "Board.Region", "&bRegion &7· &f{status}", "&#B2BFD2Region &#919FBA· {status}");
			textDefault(config, "Board.RegionProtected", "Protected", "&#FF8989Protected");
			textDefault(config, "Board.RegionOpen", "Open", "&#7CE9B0Open");
			textDefault(config, "Board.Stamina", "&bStamina &f{current}&7/&f{maximum}", "&#B2BFD2Stamina &#7CE9B0{current}&#919FBA/&#F2F5FC{maximum}");
			config.addDefault("Board.Prefix.Text", "> ");
			textDefault(config, "Board.Prefix.SelectedColor", ChatColor.WHITE.getName(), "#FFD477");
			textDefault(config, "Board.Prefix.NonSelectedColor", ChatColor.DARK_GRAY.getName(), "#B2BFD2");
			textDefault(config, "Board.EmptySlot", "&8-- Slot {slot_number} --", "&#919FBA-- Slot {slot_number} --");
			textDefault(config, "Board.MiscSeparator", "  ----------", "&#919FBA  ----------");

			boolean newExtras = !config.contains("Board.Extras");
			if (newExtras || config.contains("Board.Extras.RaiseEarthWall", true)) {
				textDefault(config, "Board.Extras.RaiseEarthWall", "green", config.getString("Chat.Colors.Earth"));
			}
			if (newExtras || config.contains("Board.Extras.SurgeWave", true)) {
				textDefault(config, "Board.Extras.SurgeWave", "aqua", config.getString("Chat.Colors.Water"));
			}
			if (newExtras || config.contains("Board.Extras.SpoutHop", true)) {
				textDefault(config, "Board.Extras.SpoutHop", "aqua", config.getString("Chat.Colors.Water"));
			}
			if (newExtras || config.contains("Board.Extras.IceSpikeField", true)) {
				textDefault(config, "Board.Extras.IceSpikeField", "#99f5ff", config.getString("Chat.Colors.Ice"));
			}

			config.addDefault("Extras.Water.NightMessage", "Your waterbending has become empowered due to the moon rising.");
			config.addDefault("Extras.Water.DayMessage", "You feel the empowering of your waterbending subside as the moon sets.");
			config.addDefault("Extras.Fire.NightMessage", "You feel the empowering of your firebending subside as the sun sets.");
			config.addDefault("Extras.Fire.DayMessage", "You feel the strength of the rising sun empower your firebending.");

			config.addDefault("Commands.NoPermission", "You do not have permission to do that.");
			config.addDefault("Commands.MustBePlayer", "You must be a player to perform this action.");
			config.addDefault("Commands.ProperUsage", "Proper Usage: {command}");

			config.addDefault("Commands.Who.Description", "This command will tell you what element all players that are online are (If you don't specify a player) or give you information about the player that you specify.");
			config.addDefault("Commands.Passive.BendingDisabled", "Bending disabled");
		config.addDefault("Commands.Passive.AllDisabled", "All passives disabled");
		config.addDefault("Commands.Passive.ElementDisabled", "Disabled for this element");
		config.addDefault("Commands.Passive.Inactive", "Temporarily inactive");
		config.addDefault("Commands.Passive.On", "On");
		config.addDefault("Commands.Passive.Off", "Off");
		config.addDefault("Commands.Passive.TurnOn", "Turn on {ability}");
		config.addDefault("Commands.Passive.TurnOff", "Turn off {ability}");
		config.addDefault("Commands.Passive.Unavailable", "That passive is unavailable.");
		config.addDefault("Commands.Passive.SavedOn", "Saved preference on");
		config.addDefault("Commands.Passive.SavedOff", "Saved preference off");
		config.addDefault("Commands.Who.BendingOn", "Bending on");
		config.addDefault("Commands.Who.BendingOff", "Bending off");
		config.addDefault("Commands.Bind.DebugLabel", " [Debug bind]");
		config.addDefault("Commands.Bind.DebugHint", "Bind this combo and punch to start it. Normal costs, sources and prerequisites apply.");
		config.addDefault("Commands.Who.NoPlayersOnline", "There is no one online.");
			config.addDefault("Commands.Who.DatabaseOverload", "The database appears to be overloaded. Please try again later.");
			config.addDefault("Commands.Who.PlayerOffline", "{target} is currently offline. Please wait a moment...");
			config.addDefault("Commands.Who.PlayerUnknown", "{target} has not played on this server before");
            config.addDefault("Commands.Who.SubElementWithoutParentElement", "Subelements without parent elements:");
            config.addDefault("Commands.Who.Air.CanFly", "Can Fly");
            config.addDefault("Commands.Who.Air.CanUseSpiritualProjection", "Can use Spiritual Projection");
            config.addDefault("Commands.Who.Water.CanPlantbend", "Can Plantbend");
            config.addDefault("Commands.Who.Water.CanBloodbendAnytime", "Can Bloodbend anytime, on any day");
            config.addDefault("Commands.Who.Water.CanBloodbend", "Can Bloodbend");
            config.addDefault("Commands.Who.Water.CanIcebend", "Can Icebend");
            config.addDefault("Commands.Who.Water.CanHeal", "Can Heal");
            config.addDefault("Commands.Who.Earth.CanMetalbend", "Can Metalbend");
            config.addDefault("Commands.Who.Earth.CanLavabend", "Can Lavabend");
            config.addDefault("Commands.Who.Earth.CanSandbend", "Can Sandbend");
            config.addDefault("Commands.Who.Fire.CanCombustionbend", "Can Combustionbend");
            config.addDefault("Commands.Who.Fire.CanLightningbend", "Can Lightningbend");
            config.addDefault("Commands.Who.Fire.CanUseBlueFire", "Can use Blue Fire");

			config.addDefault("Commands.Credits.Description", "Show the upstream and contributor credits for Project Seven Havens.");
			config.addDefault("Commands.Credits.Message", "ProjectSevenHavens is a standalone plugin built with contributions from multiple projects. Upstream credits and license notices are included with the plugin.");
			config.addDefault("Commands.Version.Description", "Displays the installed version of Project Seven Havens.");

			refreshStockHelp(config, "Commands.Toggle.Description", "This command will toggle a player's own bending on or off. If toggled off, all abilities should stop working until it is toggled back on. Logging off will automatically toggle your Bending back on. If you run the command /bending toggle all, Bending will be turned off for all players and cannot be turned back on until the command is run again.",
					"Use /b toggle to turn your bending on or off. Your choice survives reconnects. With permission, /b toggle all changes bending for everyone.");
			refreshStockHelp(config, "Commands.Toggle.Description", "Use /b toggle to turn your bending on or off. Your choice survives reconnects. With permission, /b toggle all changes bending for everyone.",
					"Use /b toggle for yourself. It survives reconnects. Only operators can use /b toggle all to switch bending for everyone on the server.");
			config.addDefault("Commands.Toggle.ToggledOn", "You have turned your bending back on.");
			config.addDefault("Commands.Toggle.ToggledOff", "Your bending has been toggled off. You will not be able to use most abilities until you toggle it back.");
			config.addDefault("Commands.Toggle.ToggledPassivesOn", "You have turned your passives back on.");
			config.addDefault("Commands.Toggle.ToggledPassivesOff", "Your passives has been toggled off.");

			config.addDefault("Commands.Toggle.ToggleOnSingleElement", "You have toggled on your {element}.");
			config.addDefault("Commands.Toggle.ToggleOffSingleElement", "You have toggled off your {element}.");
			config.addDefault("Commands.Toggle.ToggleOnSingleElementPassive", "You have toggled on your {element} Passives.");
			config.addDefault("Commands.Toggle.ToggleOffSingleElementPassive", "You have toggled off your {element} Passives.");
			config.addDefault("Commands.Toggle.WrongElement", "You do not have that element.");
			config.addDefault("Commands.Toggle.All.ToggledOffForAll", "Bending is currently toggled off for all players.");
			config.addDefault("Commands.Toggle.All.ToggleOn", "Bending has been toggled back on for all players.");
			config.addDefault("Commands.Toggle.All.ToggleOff", "Bending has been toggled off for all players.");
			config.addDefault("Commands.Toggle.Other.ToggledOnElementConfirm", "You've toggled on {target}'s {element}");
			config.addDefault("Commands.Toggle.Other.ToggledOffElementConfirm", "You've toggled off {target}'s {element}");
			config.addDefault("Commands.Toggle.Other.ToggledOnElementByOther", "Your {element} has been toggled on by {sender}.");
			config.addDefault("Commands.Toggle.Other.ToggledOffElementByOther", "Your {element} has been toggled off by {sender}.");
			config.addDefault("Commands.Toggle.Other.PlayerNotFound", "Target is not found.");
			config.addDefault("Commands.Toggle.Other.WrongElement", "{target} doesn't have that element.");
			config.addDefault("Commands.Toggle.Reminder", "Reminder, you toggled your bending before signing off. Enable it again with /bending toggle.");

			refreshStockHelp(config, "Commands.Remove.Description", "This command will remove the element of the targeted [Player]. The player will be able to re-pick their element after this command is run on them, assuming their bending was not permaremoved.",
					"Use /b remove all for your own permanent elements. A player name alone removes all their permanent elements. Use /b remove <player> all to make the target explicit.");
			config.addDefault("Commands.Remove.Other.RemovedAllElements", "Your bending has been removed by {sender}.");
			config.addDefault("Commands.Remove.Other.RemovedAllElementsConfirm", "You've removed {target}'s bending.");
			config.addDefault("Commands.Remove.Other.RemovedElement", "Your {element} has been removed by {sender}.");
			config.addDefault("Commands.Remove.Other.RemovedElementConfirm", "You removed {target}'s {element}.");
			config.addDefault("Commands.Remove.Other.WrongElement", "{target} does not have that element.");
			config.addDefault("Commands.Remove.RemovedElement", "You've removed your {element}.");
			config.addDefault("Commands.Remove.InvalidElement", "That element is invalid!");
			config.addDefault("Commands.Remove.WrongElement", "You do not have that element.");
			config.addDefault("Commands.Remove.PlayerNotFound", "That player has not played before!");
			config.addDefault("Commands.Remove.NoElements", "You have no elements to remove!");
			config.addDefault("Commands.Remove.Other.NoElements", "{target} has no elements to remove!");
			config.addDefault("Commands.Remove.Other.NoElementsWithTemps", "{target} has no elements to remove, but they have temporary elements! Either specify the temp element to remove or use /b temp remove <player> all");

			refreshStockHelp(config, "Commands.Reload.Description", "This command will reload the bending config files.",
					"Reload the bending settings. Some upgrades only take effect when the server restarts.");
			config.addDefault("Commands.Reload.SuccessfullyReloaded", "Bending Config reloaded!");

			refreshStockHelp(config, "Commands.Preset.Description", "Use /b preset to list saved binds, /b preset save <name> to save them, /b preset load <name> to equip them, and /b preset remove <name> to delete a preset.",
					"Use /b preset save <name>, load <name> or remove <name> for saved hotbars. Use export <name> to share one and import <code> to save a shared hotbar. Viewing another player's list needs separate permission.");
            refreshStockHelp(config, "Commands.Status.Description", "Show stamina, active abilities, and remaining cooldowns.", "Show bending status, stamina and cooldowns. Use /b status feedback to toggle cast hints for this session.");
            config.addDefault("Commands.Status.Active", "{active} active");
            config.addDefault("Commands.Status.Stamina", "Stamina {current}/{maximum} · {active}");
            config.addDefault("Commands.Status.Cooldown", "{ability}: {seconds}s");
			config.addDefault("Commands.Preset.NoPresets", "You do not have any presets.");
			config.addDefault("Commands.Preset.NoPresetName", "You don't have a preset with that name.");
			config.addDefault("Commands.Preset.Created", "Created a new preset named '{name}'.");
			config.addDefault("Commands.Preset.Updated", "Saved your current binds to {name}.");
            config.addDefault("Commands.Preset.OffhandHint", "Press the swap-hands key to exchange all nine binds with this preset. It counts toward your preset limit.");
            config.addDefault("Commands.Preset.OffhandReserved", "This preset is reserved for the swap-hands key.");
            config.addDefault("Commands.Preset.Delete", "You have deleted your '{name}' preset.");
			config.addDefault("Commands.Preset.Removed", "Your bending has been permanently removed.");
			config.addDefault("Commands.Preset.RemovedConfirm", "You have permanently removed {target}'s bending.");
			config.addDefault("Commands.Preset.SuccesfullyBound", "Your binds have been set to match the '{name}' preset.");
			config.addDefault("Commands.Preset.SuccesfullyCopied", "Your binds have been set to match {target}'s binds.");
			config.addDefault("Commands.Preset.CannotEquip", "Unable to equip the whole preset. Check each bind and try again.");
			config.addDefault("Commands.Preset.FailedToBindAll", "Some abilities were not bound because you cannot bend the required element.");
			config.addDefault("Commands.Preset.DatabaseError", "An error occurred while processing the preset '{name}'");
			config.addDefault("Commands.Preset.AlreadyExists", "A preset with that name already exists.");
			config.addDefault("Commands.Preset.BendingPermanentlyRemoved", "Your bending was permanently removed.");
			config.addDefault("Commands.Preset.PlayerNotFound", "Player not found.");
			config.addDefault("Commands.Preset.InvalidName", "You must enter a valid name for your preset.");
			config.addDefault("Commands.Preset.MaxPresets", "You've reached your maximum number of presets.");
			config.addDefault("Commands.Preset.CantEditBinds", "You can't edit your binds right now!");
			config.addDefault("Commands.Preset.Other.BendingPermanentlyRemoved", "That player's bending was permanently removed.");
			config.addDefault("Commands.Preset.Other.SuccesfullyBoundConfirm", "The bound slots of {target} have been set to match the {name} preset.");
			config.addDefault("Commands.Preset.External.NoPresetName", "No external preset found with that name.");
			config.addDefault("Commands.Preset.ExportNotSpecified", "Please specify a preset name to export.");
			config.addDefault("Commands.Preset.ImportNotSpecified", "Please provide an import code.");
			config.addDefault("Commands.Preset.ExportSuccess", "Preset {name} exported. Copy this code to share: {code}");
			config.addDefault("Commands.Preset.ExportFailed", "Failed to export preset.");
			config.addDefault("Commands.Preset.ImportSuccess", "Successfully imported preset {name}");
			config.addDefault("Commands.Preset.ImportFailed", "Failed to import preset. The code may be invalid or corrupted.");
			config.addDefault("Commands.Preset.ImportExists", "A preset with that name already exists. Delete it first or use a different import code.");
			config.addDefault("Commands.Preset.ImportAbilityNotFound", "{ability} could not be found and was not imported.");
			config.addDefault("Commands.Preset.ExportCodeButton", "[ Click to Copy Code ]");
			config.addDefault("Commands.Preset.ExportCommandButton", "[ Click to Import Code ]");
			config.addDefault("Commands.Preset.HoverCommand", "Click to copy the command to import your preset to your clipboard!");
			config.addDefault("Commands.Preset.HoverCode", "Copy code to clipboard;\n Code: {code}");

			refreshStockHelp(config, "Commands.Cooldown.Description", "Set, reset or view a cooldown for a player",
					"View a player's timers or set a named timer, for example /b cooldown set Alex AirBlast 30s. Use /b cooldown reset Alex all to clear every timer.");
			config.addDefault("Commands.Cooldown.InvalidPlayer", "That player has not played before!");
			config.addDefault("Commands.Cooldown.InvalidCooldown", "Could not find an existing cooldown with the name '{cooldown}'!");
			config.addDefault("Commands.Cooldown.InvalidTime", "Could not parse {value} as a valid time! ");
			config.addDefault("Commands.Cooldown.View", "Listing {number} cooldowns for {player}");
			config.addDefault("Commands.Cooldown.ViewNone", "{player} has nothing on cooldown!");
			config.addDefault("Commands.Cooldown.ViewMax", "Listing top 10 cooldowns for {player}");
			config.addDefault("Commands.Cooldown.ResetPreview", "Click to reset {cooldown}");
			config.addDefault("Commands.Cooldown.Reset", "Cooldown '{cooldown}' reset for {player}!");
			config.addDefault("Commands.Cooldown.ResetAll", "Cleared all cooldowns for {player}");
			config.addDefault("Commands.Cooldown.SetAll", "You cannot set the value of every single cooldown to something other than 0!");
			config.addDefault("Commands.Cooldown.Set", "Set cooldown '{cooldown}' for {player} to {value}");
			config.addDefault("Commands.Cooldown.SetNoValue", "You must provide a value to set a cooldown to!");

			config.addDefault("Commands.Stats.InvalidLookup", "Invalid lookup argument.");
			config.addDefault("Commands.Stats.InvalidSearchType", "Invalid search type.");
			config.addDefault("Commands.Stats.InvalidStatistic", "Invalid statistic.");
			config.addDefault("Commands.Stats.InvalidPlayer", "Player '%player%' not found.");
			refreshStockHelp(config, "Commands.Stats.Description", "This command manages statistics. View your own, another player's statistics along with the server leaderboard.",
					"Use an exact online player name for get or a page number for leaderboard. Choose PlayerKills, PlayerDamage, TotalKills or TotalDamage.");

			refreshStockHelp(config, "Commands.PermaRemove.Description", "This command will permanently remove the bending of the targeted <Player>. Once removed, a player may only receive bending again if this command is run on them again. This command is typically reserved for administrators.",
					"Leave the player out to target yourself. The first use removes permanent elements and suspends bending. The second lifts the suspension without restoring those elements or lost binds.");
			config.addDefault("Commands.PermaRemove.InvalidPlayer", "That player could not be found.");
			config.addDefault("Commands.PermaRemove.Restored", "Your bending has been restored.");
			config.addDefault("Commands.PermaRemove.RestoredConfirm", "You have restored the bending of {target}.");
			config.addDefault("Commands.PermaRemove.Removed", "Your bending has been permanently removed.");
			config.addDefault("Commands.PermaRemove.RemovedConfirm", "You have removed the bending of {target}.");

			config.addDefault("Commands.Invincible.Description", "This command will make you immune to all bending damage. Once you use this command, you will stay invincible until you log off or use this command again.");
			config.addDefault("Commands.Invincible.ToggledOn", "You are now invincible to all bending damage and effects. Use this command again to disable this.");
			config.addDefault("Commands.Invincible.ToggledOff", "You are no longer invincible to all bending damage and effects.");

			config.addDefault("Commands.Help.Description", "This command provides information on how to use other commands in Project Seven Havens.");
			config.addDefault("Commands.Help.Required", "Required");
			config.addDefault("Commands.Help.Optional", "Optional");
			config.addDefault("Commands.Help.ProperUsage", "Proper Usage: {command1} or {command2}");
			config.addDefault("Commands.Help.Elements.LearnMore", "Learn more at our website! ");
			config.addDefault("Commands.Help.InvalidTopic", "That isn't a valid help topic. Use /bending help for more information.");
			config.addDefault("Commands.Help.Recipe", "Recipe: ");
			config.addDefault("Commands.Help.AlternateRecipe", "Alternate recipe: ");
			config.addDefault("Commands.Help.ProjectedRecipe", "Projected recipe: ");
			config.addDefault("Abilities.Earth.Combo.EarthDomeOthers.Description", "Send an earth dome along the ground toward an eligible target.");
			config.addDefault("Commands.Help.Usage", "Usage: ");
			config.addDefault("Commands.Help.EnableQuickBind", true);
			textDefault(config, "Commands.Help.BindStart", "Bind: &7&l◀", "Bind: &#919FBA&l◀");
			config.addDefault("Commands.Help.SlotFormat", " {element_color}{slot} ");
			config.addDefault("Commands.Help.BindSeparator", "&7|");
			config.addDefault("Commands.Help.BindEnd", "&7&l▶");
			config.addDefault("Commands.Help.HoverBind", "Click to bind {ability} to slot {slot}!");

			refreshStockHelp(config, "Commands.Display.Description", "This command will show you all of the elements you have bound if you do not specify an element. If you do specify an element (Air, Water, Earth, Fire, or Chi), it will show you all of the available abilities of that element installed on the server.",
					"Browse abilities by element with /b display. Use /b display binds to see your own slots.");
			refreshStockHelp(config, "Commands.Display.Description", "Browse abilities by element with /b display. Use /b display binds to see your own slots.",
					"Use /b display binds for your hotbar. With /b list access, /b display remembers your page and filters. Otherwise use /b display <element> for a basic list.");
			config.addDefault("Commands.Display.NoCombosAvailable", "There are no {element} combos available.");
			config.addDefault("Commands.Display.NoPassivesAvailable", "There are no {element} passives available.");
			config.addDefault("Commands.Display.NoAbilitiesAvailable", "There are no {element} abilities on this server.");
			config.addDefault("Commands.Display.NoCombosAccess", "You do not have access to any available {element} combos.");
			config.addDefault("Commands.Display.NoPassivesAccess", "You do not have access to any available {element} passives.");
			config.addDefault("Commands.Display.NoAbilitiesAccess", "You do not have access to any available {element} abilities.");
			config.addDefault("Commands.Display.NoElementsAccess", "You do not have access to any available elements.");
			config.addDefault("Commands.Display.InvalidArgument", "Not a valid argument.");
			config.addDefault("Commands.Display.PlayersOnly", "This command is only usable by players.");
			config.addDefault("Commands.Display.NoBinds", "You do not have any abilities bound.\nIf you would like to see a list of available abilities, please use the /bending display [Element] command. Use /bending help for more information.");
			config.addDefault("Commands.Display.Format", "{ability}");
			config.addDefault("Commands.Display.Separator", "\\n");
			config.addDefault("Commands.Display.HoverType", "Click to display {type}.");
			config.addDefault("Commands.Display.HoverAbility", "Click to view how to use {ability}.");
			config.addDefault("Commands.Display.SubHeader", "\\n");
			config.addDefault("Commands.Display.ComboPassiveHeader", "\\n");

			config.addDefault("Commands.Debug.Description", "Outputs information on the current Project Seven Havens installation to /plugins/ProjectSevenHavens/debug.txt");
			config.addDefault("Commands.Debug.SuccessfullyExported", "Debug File Created as debug.txt in the ProjectSevenHavens plugin folder.");

			refreshStockHelp(config, "Commands.Board.Description", "Toggle bending board visibility.",
					"Use /b board to toggle the bending sidebar and /b board stamina to toggle the separate stamina bar.");
			config.addDefault("Commands.Board.Disabled", "Bending board is disabled.");
			config.addDefault("Commands.Board.ToggledOn", "You have made your bending board visible again.");
			config.addDefault("Commands.Board.ToggledOff", "You have hidden your bending board.");
			config.addDefault("Commands.Board.Pending", "Bending board enabled. It will appear when the sidebar is available.");
			config.addDefault("Commands.Board.StaminaOn", "Stamina bar preference enabled.");
			config.addDefault("Commands.Board.StaminaOff", "Stamina bar hidden.");

			refreshStockHelp(config, "Commands.Copy.Description", "This command will allow the user to copy the binds of another player either for himself or assign them to <Player> if specified.",
					"Replace the destination hotbar with the usable bindings of another player. An empty source clears the hotbar.");
			config.addDefault("Commands.Copy.PlayerNotFound", "Couldn't find player.");
			config.addDefault("Commands.Copy.SuccessfullyCopied", "Your binds have been set to match {target}'s!");
			config.addDefault("Commands.Copy.FailedToBindAll", "Some moves were not bound due to insufficient permissions.");
			config.addDefault("Commands.Copy.Other.SuccessfullyCopied", "{target1}'s binds have been set to match {target2}'s.");
			config.addDefault("Commands.Copy.CantEditBinds", "You can't edit your binds right now!");
			config.addDefault("Commands.Copy.Other.CantEditBinds", "You can't edit their binds right now!");

			config.addDefault("Commands.Clear.Description", "This command will clear the bound ability from the slot you specify (if you specify one). If you choose not to specify a slot, all of your abilities will be cleared.");
			config.addDefault("Commands.Clear.CantEditBinds", "You can't edit your binds right now!");
			config.addDefault("Commands.Clear.Cleared", "Your bound abilities have been cleared.");
			config.addDefault("Commands.Clear.WrongNumber", "The slot must be an integer between 1 and 9.");
			config.addDefault("Commands.Clear.ClearedSlot", "You have cleared slot #{slot}.");
			config.addDefault("Commands.Clear.AlreadyEmpty", "That slot is already empty.");

			refreshStockHelp(config, "Commands.Choose.Description", "This command will allow the user to choose a single element for themselves or <Player> if specified. This command can only be used once per player unless they have permission to rechoose their element.",
					"Open /elements to review your choice. Your first /b choose <element> is immediate. Review replacements before losing elements or incompatible binds.");
			config.addDefault("Commands.Choose.InvalidElement", "That is not a valid element.");
			config.addDefault("Commands.Choose.Menu.Title", "Choose your element");
			config.addDefault("Commands.Choose.Menu.ConfirmTitle", "Confirm element change");
			config.addDefault("Commands.Choose.Menu.Review", "Click to review this choice.");
			config.addDefault("Commands.Choose.Menu.Warning", "This replaces your permanent elements and removes unusable binds.");
			config.addDefault("Commands.Choose.Menu.Confirm", "Choose {element}");
			config.addDefault("Commands.Choose.Menu.Cancel", "Cancel");
			config.addDefault("Commands.Choose.Menu.Close", "Close");
			config.addDefault("Commands.Choose.Menu.Busy", "Finish your current activity before choosing an element.");
			config.addDefault("Commands.Choose.Menu.Changed", "Your profile changed. Open /elements again.");
			config.addDefault("Commands.Choose.Menu.Reminder", "Choose your element with /elements");
			config.addDefault("Commands.Choose.PlayerNotFound", "Could not find player.");
			config.addDefault("Commands.Choose.OnCooldown", "You must wait %cooldown% before changing your element.");
			config.addDefault("Commands.Choose.SuccessfullyChosenCFW", "You are now a {element}.");
			config.addDefault("Commands.Choose.SuccessfullyChosenAE", "You are now an {element}.");
			config.addDefault("Commands.Choose.Other.SuccessfullyChosenCFW", "{target} is now a {element}.");
			config.addDefault("Commands.Choose.Other.SuccessfullyChosenAE", "{target} is now an {element}.");

			config.set("Commands.Check", null);

			config.addDefault("Commands.Bind.Description", "This command will bind an ability to the slot you specify (if you specify one), or the slot currently selected in your hotbar (If you do not specify a Slot #).");
			config.addDefault("Commands.Bind.AbilityDoesntExist", "{ability} is not a valid ability.");
			config.addDefault("Commands.Bind.WrongNumber", "Slot must be an integer between 1 and 9.");
			config.addDefault("Commands.Bind.ElementToggledOff", "You have that ability's element toggled off currently.");
			config.addDefault("Commands.Bind.SuccessfullyBound", "Succesfully bound {ability} to slot {slot}.");
			config.addDefault("Commands.Bind.NoElement", "You are not a {element}!");
			config.addDefault("Commands.Bind.NoElementAE", "You are not an {element}!");
			config.addDefault("Commands.Bind.NoSubElement", "You don't have access to {subelement}!");
			config.addDefault("Commands.Bind.Unbindable", "{ability} cannot be bound!");
			config.addDefault("Commands.Bind.CantEditBinds", "You can't edit your binds right now!");

			refreshStockHelp(config, "Commands.Add.Description", "This command will allow the user to add an element to the targeted <Player>, or themselves if the target is not specified. This command is typically reserved for server administrators.",
					"Add one element immediately. Avatar adds Air, Earth, Fire and Water. All includes every permitted element. Review the recipient and list before confirming either group.");
			config.addDefault("Commands.Add.SuccessfullyAddedCFW", "You are now also a {element}.");
			config.addDefault("Commands.Add.SuccessfullyAddedAE", "You are now also an {element}.");
			config.addDefault("Commands.Add.SuccessfullyAddedAll", "You now also have: ");
			config.addDefault("Commands.Add.PlayerNotFound", "That player could not be found.");
			config.addDefault("Commands.Add.InvalidElement", "You must specify a valid element.");
			config.addDefault("Commands.Add.AlreadyHasElement", "You already have that element!");
			config.addDefault("Commands.Add.AlreadyHasSubElement", "You already have that subelement!");
			config.addDefault("Commands.Add.AlreadyHasAllElements", "You already have all elements!");
			config.addDefault("Commands.Add.Other.SuccessfullyAddedCFW", "{target} is now also a {element}.");
			config.addDefault("Commands.Add.Other.SuccessfullyAddedAE", "{target} is now also an {element}.");
			config.addDefault("Commands.Add.Other.SuccessfullyAddedAll", "{target} now also has: ");
			config.addDefault("Commands.Add.Other.AlreadyHasElement", "{target} already has that element!");
			config.addDefault("Commands.Add.Other.AlreadyHasSubElement", "{target} already has that subelement!");
			config.addDefault("Commands.Add.Other.AlreadyHasAllElements", "{target} already has all elements!");

			refreshStockHelp(config, "Commands.Temp.Description.Main", "This command will allow the user to add/modify temporary elements to the targeted <Player>. This command is typically reserved for server administrators.",
					"Use add for new temporary access. Extend and reduce change existing timers only. Use remove to end a grant.");
			config.addDefault("Commands.Temp.Description.Add", "Adds a temporary element to the specified <Player>. Cannot give elements to players that already have them.");
			refreshStockHelp(config, "Commands.Temp.Description.Extend", "Extends a temporary element for the specified <Player> by the specified amount of <Time>. If the player does not have the element, they will be given it.",
					"Extend a current temporary grant. Use /b temp add for new access. Linked subelements follow their parent timer.");
			config.addDefault("Commands.Temp.Description.Reduce", "Reduces the time until the specified temporary element expires. If the time exceeds the expiry, it will be removed.");
			config.addDefault("Commands.Temp.Description.Remove", "Removes temporary elements from the specified <Player>. Can specify \"all\" to remove all temp elements.");
			config.addDefault("Commands.Temp.PlayerNotFound", "That player could not be found.");
			config.addDefault("Commands.Temp.InvalidElement", "You must specify a valid element.");
			config.addDefault("Commands.Temp.InvalidTime", "{time} is not a valid time period. Valid times are things like 60s, 30m, 4h, 2d");
			textDefault(config, "Commands.Temp.Expired", "Your {element}{bending} &ehas expired.", "Your {element}{bending} &#F2F5FChas expired.");
			textDefault(config, "Commands.Temp.ExpiredOffline", "Your {element}{bending} &eexpired while you were offline.", "Your {element}{bending} &#F2F5FCexpired while you were offline.");
			config.addDefault("Commands.Temp.ExpiredAvatar", "Your Avatar elements have expired.");
			config.addDefault("Commands.Temp.ExpiredAvatarOffline", "Your Avatar elements expired while you were offline.");
			textDefault(config, "Commands.Temp.Add.Success", "You have been given {element}{bending} &efor &c{time}&e.", "You have been given {element}{bending} &#F2F5FCfor &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Add.SuccessAvatar", "You are now the {element} for &c{time}&e.", "You are now the {element} for &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Add.SuccessOther", "{target} has been given {element}{bending} &efor &c{time}&e.", "{target} has been given {element}{bending} &#F2F5FCfor &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Add.SuccessAvatarOther", "{target} is now an {element} for &c{time}&e.", "{target} is now an {element} for &#FFB86B{time}&#F2F5FC.");
			config.addDefault("Commands.Temp.AlreadyHasElement", "{target} already has that element!");
			config.addDefault("Commands.Temp.AlreadyHasSubElement", "{target} already has that subelement!");
			config.addDefault("Commands.Temp.AlreadyHasTempElement", "{target} already has that element temporarily! Extend the time with /b temp extend <player> <element> <time>");
			config.addDefault("Commands.Temp.AlreadyHasTempSubElement", "{target} already has that subelement temporarily! Extend the time with /b temp extend <player> <element> <time>");
			textDefault(config, "Commands.Temp.Extend.SuccessOther", "{target}'s {element}{bending} &ehas been extended and will now expire in &c{time}&e.", "{target}'s {element}{bending} &#F2F5FChas been extended and will now expire in &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Extend.Success", "Your {element} &ehas been extended and will now expire in &c{time}&e.", "Your {element} &#F2F5FChas been extended and will now expire in &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Reduce.SuccessOther", "{target}'s {element} &eexpiry time has been reduced and will now expire in &c{time}&e.", "{target}'s {element} &#F2F5FCexpiry time has been reduced and will now expire in &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Reduce.Success", "Your {element}&e's expiry time has been reduced and will now expire in &c{time}&e.", "Your {element}&#F2F5FC's expiry time has been reduced and will now expire in &#FFB86B{time}&#F2F5FC.");
			textDefault(config, "Commands.Temp.Reduce.SuccessOtherRemove", "{target}'s {element}{bending} &ehas been removed due to the reduce time exceeding the expiry.", "{target}'s {element}{bending} &#F2F5FChas been removed due to the reduce time exceeding the expiry.");
			textDefault(config, "Commands.Temp.Reduce.SuccessRemove", "Your {element}{bending}&e's expiry time has been reduced and has now expired.", "Your {element}{bending}&#F2F5FC's expiry time has been reduced and has now expired.");
			textDefault(config, "Commands.Temp.Remove.SuccessOther", "{target}'s {element}{bending} &ehas been removed.", "{target}'s {element}{bending} &#F2F5FChas been removed.");
			textDefault(config, "Commands.Temp.Remove.Success", "Your {element}{bending} &ehas been removed.", "Your {element}{bending} &#F2F5FChas been removed.");
			textDefault(config, "Commands.Temp.Remove.ElementNotFound", "{target} does not have {element} &ctemporarily.", "{target} does not have {element} &#FFB86Btemporarily.");
			config.addDefault("Commands.Temp.Remove.NoElements", "{target} does not have any temporary elements.");
			config.addDefault("Commands.Temp.Remove.SuccessAll", "Your temporary elements has been removed.");

			config.addDefault("DeathMessages.Enabled", true);
			config.addDefault("DeathMessages.Default", "{victim} was slain by {attacker}'s {ability}");

			refreshStockHelp(config, "Abilities.Avatar.AvatarState.Description", "The signature ability of the Avatar, this is a toggle. Left click to activate to become " + "nearly unstoppable. While in the Avatar State, the user takes severely reduced damage from " + "all sources, regenerates health rapidly, and is granted extreme speed. Nearly all abilities " + "are incredibly amplified in this state. Additionally, AirShield and FireJet become toggle-able " + "abilities and last until you deactivate them or the Avatar State. Left click again with the Avatar " + "State selected to deactivate it.", "Left-click to activate or end Avatar State. While active, it enhances bending and applies the server's configured buffs. It ends automatically after its configured duration, then goes on cooldown.");

			config.addDefault("Commands.Help.Elements.Air", "Air is the element of freedom. Airbenders are natural pacifists and great explorers. There is nothing stopping them from scaling the tallest mountains and walls easily. They specialize in redirection, from blasting things away with gusts of winds, to forming a shield around them to prevent damage. Easy to get across flat terrains, such as oceans, there is practically no terrain off limits to Airbenders. They lack much raw damage output, but make up for it with with their ridiculous amounts of utility and speed.\nEnter /b display Air for a list of the available air abilities.");
			config.addDefault("Abilities.Air.AirBlast.Description", "AirBlast is the most fundamental bending technique of an airbender. It allows the bender to be extremely agile and possess great mobility, but also has many utility options, such as cooling lava, opening doors and flicking levers.");
			config.addDefault("Abilities.Air.AirBlast.Instructions", "\n" + "(Push) " + "Left click while aiming at an entity to push them back." + "\n" + "(Throw) " + "Tap sneak to select a location and left click in a direction to throw entities away from the selected location.");
			config.addDefault("Abilities.Air.AirBlast.DeathMessage", "{victim} was flung by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.AirBlast.HorizontalVelocityDeath", "{victim} experienced a fatal collision by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.AirBurst.Description", "AirBurst is one of the most powerful abilities in the airbender's arsenal. It allows the bender to create space between them and whoever is close to them. AirBurst is extremely useful when you're surrounded by mobs, of if you're low in health and need to escape. It can also be useful for confusing your target also.");
			config.addDefault("Abilities.Air.AirBurst.Instructions", "\n" + "(Sphere) Hold sneak until particles appear and then release shift to create air that expands outwards, pushing entities back. If you fall from great height while you are on this slot, the burst will automatically activate." + "\n" + "(Cone) While charging the move with shift, click to send the burst in a cone only going in one direction.");
			config.addDefault("Abilities.Air.AirBurst.DeathMessage", "{victim} was thrown down by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.AirBurst.HorizontalVelocityDeath", "{victim} experienced a fatal collision by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.AirScooter.Description", "AirScooter is a fast means of transportation. It can be used to escape from enemies or confuse them by using air scooter around them.");
			refreshStockHelp(config, "Abilities.Air.AirScooter.Instructions", "Sprint, jump, and left click while in the air to activate air scooter. You will then move forward in the direction you're looking.",
					"Sprint, jump and left-click in midair to ride. Look where you want to go. Left-click again or sneak to stop.");
			config.addDefault("Abilities.Air.Tornado.Description", "Tornado is one of the most powerful and advanced abilities that an Airbender knows. If the tornado meets a player or mob, it will push them around. Tornado can also be used to push back projectiles and used for mobility. Use a tornado directly under you to propel yourself upwards.");
			config.addDefault("Abilities.Air.Tornado.Instructions", "Hold sneak and a tornado will form gradually wherever you look.");
			config.addDefault("Abilities.Air.AirShield.Description", "AirShield is one of the most powerful defensive techniques in existence. This ability is mainly used when you are low health and need protection. It's also useful when you're surrounded by mobs.");
			config.addDefault("Abilities.Air.AirShield.Instructions", "Hold sneak and a shield of air will form around you, blocking projectiles and pushing entities back.");
			config.addDefault("Abilities.Air.AirBreath.Description", "An airbender can channel their breath into a powerful swirling current of air, pushing all entities caught in its path. Directing the breath downward or at a surface propels the bender skyward. Water is scattered with a splash on contact, and lava is rapidly cooled by the force of the breath.");
			config.addDefault("Abilities.Air.AirBreath.Instructions", "Hold sneak to exhale a swirling vortex of air that blows away nearby entities. Aim at the ground or a wall to launch yourself into the air. The breath scatters water on contact and rapidly cools lava.");
			config.addDefault("Abilities.Air.AirSpout.Description", "This ability gives the airbender limited sustained levitation. It allows an airbender to gain a height advantage to escape from mobs, players or just to dodge from attacks. This ability is also useful for building as it allows you to reach great heights.");
			config.addDefault("Abilities.Air.AirSpout.Instructions", "Left click to activate a spout beneath you and hold spacebar to go higher. If you wish to go lower, simply hold sneak. To disable this ability, left click once again.");
			config.addDefault("Abilities.Air.AirSuction.Description", "AirSuction is a basic ability that allows you to manipulation an entity's movement. It can be used to bring someone back to you when they're running away, or even to get yourself to great heights.");
			config.addDefault("Abilities.Air.AirSuction.Instructions", "\n" + "(Pull) Left click while aiming at a target to pull them towards you." + "\n" + "(Manipulation) Sneak to select a point and then left click at a target or yourself to send you or your target to the point that you selected.");
			config.addDefault("Abilities.Air.AirSuction.HorizontalVelocityDeath", "{victim} experienced a fatal collision by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.AirSwipe.Description", "AirSwipe is the most commonly used damage ability in an airbender's arsenal. An arc of air will flow from you towards the direction you're facing, cutting and pushing back anything in its path. This ability will extinguish fires, cool lava, and cut things like grass, mushrooms, and flowers.");
			config.addDefault("Abilities.Air.AirSwipe.Instructions", "\n" + "(Uncharged) Simply left click to send an air swipe out that will damage targets that it comes into contact with." + "\n" + "(Charged) Hold sneak until particles appear, then punch to release a stronger arc. Release sneak to cancel the charge.");
			config.addDefault("Abilities.Air.AirSwipe.DeathMessage", "{victim} was struck by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Air.Flight.Description", "Fly through the air as Zaheer and Guru Laghima did! This multiability allows for three modes of flight: soaring, gliding, and levitating. You can also right-click another player while flying to have them become your passenger! When flying at fast speeds, flying past nearby enemies will damage them for half your speed and knock them in the direction you're heading!", "Switch between Soar, Glide and Levitate. A fast pass in Soar can damage nearby enemies. Offer another player a ride and wait for them to accept.");
			refreshStockHelp(config, "Abilities.Air.Flight.Instructions", "\n- (To start flying, jump and left-click)\n- (Soar) Left-Click to change flying speeds.\n- (Glide) Normal minecraft gliding. Slowing down or speeding up in this mode will affect the Soar speed.\n- (Levitate) Basically minecraft flying, allowing players to fly around for building purposes or a more controlled 'hovering'.\n- (Ending) Being in this mode sets any gliding and flight back the the state they were before using the ability.", "Jump and left-click to fly. In Soar, left-click to change speed. Glide descends steadily. Levitate lets you hover and build. A flying pass can deal contact damage. Right-click a companion to offer a ride. They have 10 seconds to right-click you to accept. Sneak to leave the ride. Select Ending to stop flying.");
			config.addDefault("Abilities.Air.Flight.OnlyRequestLevitating", "Can only request to carry when levitating!");
			config.addDefault("Abilities.Air.Flight.AlreadyHavePassenger", "You already have a passenger!");
			config.addDefault("Abilities.Air.Flight.CannotRequestAlreadyFlyingPlayer", "Cannot request to carry an already flying player!");
			config.addDefault("Abilities.Air.Flight.CarryAlreadyRequest", "Already requested to carry that player!");
			config.addDefault("Abilities.Air.Flight.PassengerRequest", "Requested to carry {target}");
			config.addDefault("Abilities.Air.Flight.RequestedPlayerNoLongerFound", "Requested player no longer found, cancelling request!");
			refreshStockHelp(config, "Abilities.Air.Flight.PlayerRequest", "{target} has requested to carry you, right-click them to accept!",
				"{target} offered you a flight. Right-click them within 10 seconds to ride. Sneak to leave.");
			config.addDefault("Abilities.Air.Flight.CarryRequestAccepted", "{target} has accepted your carry request!");
			config.addDefault("Abilities.Air.Flight.FlightCancelledReason", "* Flight cancelled due to {reason} *");
			config.addDefault("Abilities.Air.Suffocate.Description", "This ability is one of the most dangerous abilities an Airbender possesses. Although it is difficult to perform, it's extremely deadly once the ability starts, making it difficult for enemies to escape.");
			refreshStockHelp(config, "Abilities.Air.Suffocate.Instructions", "Hold sneak while looking at a target to begin suffocating them. If the target goes out of range, you get damaged, or you release sneak, the ability will cancel.", "Aim at an eligible visible target and hold sneak to begin charging. Keep the target in range and line of sight; by default, you must also keep aiming near it. Taking damage or releasing sneak ends the channel.");
			config.addDefault("Abilities.Air.Suffocate.DeathMessage", "{victim} was asphyxiated by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.Combo.Twister.Description", "Create a cyclone of air that travels along the ground grabbing nearby entities.");
			refreshStockHelp(config, "Abilities.Air.Combo.Twister.Instructions", "AirShield (Tap Shift) > Tornado (Hold Shift) > AirBlast (Left Click)", "");
			config.addDefault("Abilities.Air.Combo.AirStream.Description", "Control a large stream of air that grabs onto enemies allowing you to direct them temporarily.");
			refreshStockHelp(config, "Abilities.Air.Combo.AirStream.Instructions", "AirShield (Hold Shift) > AirSuction (Left Click) > AirBlast (Left Click)", "");
			refreshStockHelp(config, "Abilities.Air.Combo.AirSweep.Description", "Sweep the air in front of you hitting multiple enemies, causing moderate damage and a large knockback. The radius and direction of AirSweep is controlled by moving your mouse in a sweeping motion. For example, if you want to AirSweep upward, then move your mouse upward right after you left click AirBurst", "Sweep the air in the direction you aim after triggering the combo. The staggered gusts damage and knock back eligible targets.");
			config.addDefault("Abilities.Air.Combo.AirSweep.DeathMessage", "{victim} was swept away by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Air.Combo.AirSweep.Instructions", "AirSwipe (Left Click) > AirSwipe (Left Click) > AirBurst (Hold Shift) > AirBurst (Left Click)", "After the final left-click, sweep your aim in the direction you want the gust to travel.");
			config.addDefault("Abilities.Air.Passive.AirAgility.Description", "AirAgility is a passive ability which enables airbenders to run faster and jump higher.");
			config.addDefault("Abilities.Air.Passive.AirSaturation.Description", "AirSaturation is a passive ability which causes airbenders' hunger to deplete at a slower rate.");
			config.addDefault("Abilities.Air.Passive.GracefulDescent.Description", "GracefulDescent is a passive ability which allows airbenders to make a gentle landing, negating all fall damage on any surface.");

			config.addDefault("Commands.Help.Elements.Water", "Water is the element of change. Waterbending focuses on using your opponents own force against them. Using redirection and various dodging tactics, you can be made practically untouchable by an opponent. Waterbending provides agility, along with strong offensive skills while in or near water.\nEnter /b display Water for a list of the available water abilities.");
			refreshStockHelp(config, "Abilities.Water.Bloodbending.Description", "Bloodbending is one of the most unique bending abilities that existed and it has immense power, which is why it was made illegal in the Avatar universe. People who are capable of bloodbending are immune to your technique, and you are immune to theirs.", "Control eligible living targets as a group and throw them. The default configuration requires nighttime and a full moon and protects other bloodbenders; special permissions and server settings can change these restrictions.");
			refreshStockHelp(config, "Abilities.Water.Bloodbending.Description", "Control eligible living targets as a group and throw them. The default configuration requires nighttime and a full moon and protects other bloodbenders; special permissions and server settings can change these restrictions.", "Control eligible living targets as a group. By default, you need a full moon at night and cannot take control of other bloodbenders. Server settings and permissions can change these restrictions.");
			refreshStockHelp(config, "Abilities.Water.Bloodbending.Instructions", "\n" + "(Control) Hold sneak while looking at an entity to bloodbend them. You will then be controlling the entity, making them move wherever you look." + "\n" + "(Throw) While bloodbending an entity, left click to throw that entity in the direction you're looking.", "Hold sneak to prepare, then left-click each target while aiming at it to take control. Keep holding sneak and look where you want the group to move. Left-click without aiming at a new eligible target to throw the group. Release sneak to end the hold. Avatar State can seize nearby targets automatically.");
			refreshStockHelp(config, "Abilities.Water.Bloodbending.Instructions", "Hold sneak to prepare, then left-click each target while aiming at it to take control. Keep holding sneak and look where you want the group to move. Left-click without aiming at a new eligible target to throw the group. Release sneak to end the hold. Avatar State can seize nearby targets automatically.", "Hold sneak and punch each new target to add it. Look to move the group. Punch a held target to throw the group. An empty punch keeps control. Release sneak to let go. Avatar State can grab nearby targets automatically.");
			refreshStockHelp(config, "Abilities.Water.Bloodbending.Instructions", "Hold sneak and punch each new target to add it. Look to move the group. Punch a held target to throw the group. An empty punch keeps control. Release sneak to let go. Avatar State can grab nearby targets automatically.", "Hold sneak and punch each new target to add it. Look to move the group. If throws are enabled, punch a held target to throw the group. An empty punch keeps control. Release sneak to let go. Avatar State can grab nearby targets automatically.");
			config.addDefault("Abilities.Water.Bloodbending.DeathMessage", "{victim} was destroyed by {attacker}'s {ability}");
			config.addDefault("Abilities.Water.Bloodbending.HorizontalVelocityDeath", "{victim} experienced a fatal collision from {attacker}'s {ability}");
			config.addDefault("Abilities.Water.Bloodbending.ActionBarMessage", "* Bloodbent *");
			refreshStockHelp(config, "Abilities.Water.HealingWaters.Description", "HealingWaters is an advanced waterbender skill that allows the player to heal themselves or others from the damage they've taken. If healing another player, you must continue to look at them to channel the ability.",
					"Channel water to heal yourself or someone else. Keep looking at the person you want to heal.");
			config.addDefault("Abilities.Water.HealingWaters.Instructions", "Hold sneak near water or with a water bottle to channel healing. Punch toward a recipient to heal them, or punch away to heal yourself.");
			refreshStockHelp(config, "Abilities.Water.HealingWaters.Instructions", "Hold sneak near water or with a water bottle to channel healing. Punch toward a recipient to heal them, or punch away to heal yourself.",
					"Aim at a source and hold sneak to channel healing, or use a carried water bottle. After a successful draw, hold sneak to draw nearby water again. Punch toward a recipient to heal them, or away to heal yourself.");
			refreshStockHelp(config, "Abilities.Water.HealingWaters.Instructions",
					"Aim at a source and hold sneak to channel healing, or use a carried water bottle. After a successful draw, hold sneak to draw nearby water again. Punch toward a recipient to heal them, or away to heal yourself.",
					"Aim at a source and hold sneak until the water arrives and your charge finishes. A bottle supplies water on the spot. After a successful draw, hold sneak to draw nearby water again. Punch toward someone to heal them or away to heal yourself.");
			refreshStockHelp(config, "Abilities.Water.FrostBreath.Description", "FrostBreath is an ability that lets the user to icebend through their lungs. Breathe out a cold air to freeze your enemies!",
					"Breathe a short cone of frost. Ice around an enemy's feet holds them for about a second without trapping them inside solid blocks.");
			refreshStockHelp(config, "Abilities.Water.FrostBreath.Instructions", "Hold sneak and look at your target to freeze them.",
					"Hold sneak for 1.5 seconds and aim. The burst fires automatically. Release early to cancel.");
			config.addDefault("Abilities.Water.IceBlast.Description", "IceBlast is a powerful ability that deals damage to entities it comes into contact with. Because IceBlast's travel time is pretty quick, it's incredibly useful for finishing off low health targets.");
			refreshStockHelp(config, "Abilities.Water.IceBlast.Instructions", "Tap sneak while looking at ice or snow, then punch to launch. Punch again while it is flying to steer it toward your aim.",
					"Tap sneak at ice or snow to preview a shot. Punch to launch and punch again to steer. Recovery starts when the shot ends.");
			refreshStockHelp(config, "Abilities.Water.IceBlast.Instructions",
					"Tap sneak at ice or snow to preview a shot. Punch to launch and punch again to steer. Recovery starts when the shot ends.",
					"Tap sneak at ice or snow to preview a shot. One natural ice block or two bent or placed blocks supply a shot. Punch to launch and punch again to steer. Recovery starts when the shot ends.");
			config.addDefault("Abilities.Water.IceBlast.DeathMessage", "{victim} was shattered by {attacker}'s {ability}");
			config.addDefault("Abilities.Water.IceSpike.Description", "This ability offers a powerful ice utility for Waterbenders. It can be used to fire an ice blast or raise an ice spike. If the ice blast or ice spike comes into contact with another entity, it will give them slowness and deal some damage to them..");
			refreshStockHelp(config, "Abilities.Water.IceSpike.Instructions", "\n" + "(Blast) Tap sneak on a water source and then left click in a direction to fire an ice blast in a direction. Additionally, you can left click to manipulate the ice blast while it's in the air to change the direction of the blast." + "\n" + "(Spike) While in range of ice, tap sneak to raise ice pillars from the ice. If a player is caught in these ice pillars they will be propelled into the air. You cannot be looking at ice or water or this feature will not activate. Alternatively, you can left click an ice block to raise a single pilar of ice.",
					"Tap sneak at a source to prepare a blast. Left-click to launch and steer. Aim at an incoming spike and sneak to block it or left-click to redirect it. Left-click ice to raise one pillar, or tap sneak near ice while looking away from sources to raise a field.");
		refreshStockHelp(config, "Abilities.Water.IceSpike.Instructions", "Tap sneak at a source to prepare a blast. Left-click to launch and steer. Aim at an incoming spike and sneak to block it or left-click to redirect it. Left-click ice to raise one pillar, or tap sneak near ice while looking away from sources to raise a field.",
				"Tap sneak at a source to prepare a blast. Left-click to launch or steer. A flying spike takes priority over a pillar. Aim at an incoming spike and sneak to block it or left-click to redirect it. Left-click ice to raise a pillar, or tap sneak near ice while looking away from sources to raise a field.");
			config.addDefault("Abilities.Water.IceSpike.DeathMessage", "{victim} was impaled by {attacker}'s {ability}");
//			config.addDefault("Abilities.Water.PlantTether.Description", "PlantTether is unique ability that creates a vine from some plant source to either constrict and draw in an enemy, or pull the user.");
//			config.addDefault("Abilities.Water.PlantTether.Instructions", "Tap sneak while looking at a plant source. Then tap sneak again at the source to pull yourself towards it. Or, tap sneak at a target entity to have them pulled towards the plant source.");
//			config.addDefault("Abilities.Water.PlantTether.DeathMessage", "{victim} was constricted by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.OctopusForm.Description", "OctopusForm is one of the most advanced abilities in a waterbender's arsenal. It has the possibility of doing high damage to anyone it comes into contact with.",
					"Draw water into a ring of tentacles that strike nearby targets.");
			refreshStockHelp(config, "Abilities.Water.OctopusForm.Instructions", "Left click a water source and then hold sneak to form a set of water tentacles. This ability will channel as long as you are holding sneak. Additionally, if you left click this ability will whip targets you're facing dealing damage and knockback, if they're in range.",
					"Left-click a source and hold sneak to form tentacles. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak and left-click to whip a target.");
		refreshStockHelp(config, "Abilities.Water.OctopusForm.Instructions",
				"Left-click a source and hold sneak to form tentacles. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak and left-click to whip a target.",
				"Left-click a source and hold sneak to form tentacles. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak and left-click to whip a target.");
		refreshStockHelp(config, "Abilities.Water.OctopusForm.Instructions",
				"Left-click a source and hold sneak to form tentacles. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak and left-click to whip a target.",
				"Left-click a source and hold sneak as the water travels to you. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Once the tentacles form, keep holding sneak and left-click to whip a target.");
			refreshStockHelp(config, "Abilities.Water.OctopusForm.Instructions",
				"Left-click a source and hold sneak as the water travels to you. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Once the tentacles form, keep holding sneak and left-click to whip a target.",
				"Left-click a source and hold sneak as the water travels to you. Use water, one natural ice block, or " + WaterSourceVolume.RING_UNITS + " blocks of bent ice, placed ice or plants. Once the tentacles form, keep holding sneak and left-click to whip a target.");
			config.addDefault("Abilities.Water.OctopusForm.DeathMessage", "{victim} was slapped to death by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.PhaseChange.Description", "PhaseChange is one of the most useful utility moves that a waterbender possess. This ability is better used when fighting, allowing you to create a platform on water that you can fight on and being territorial by manipulating your environment. It's also useful for travelling across seas.", "Temporarily freeze eligible water, including the sides of a water bubble, or thaw eligible ice and snow.");
			refreshStockHelp(config, "Abilities.Water.PhaseChange.Instructions", "\n" + "(Melt) To melt ice, hold sneak while looking at an ice block." + "\n" + "(Freeze) To freeze water and turn it into ice, simply left click at water. This ice will stay so long as you are in range, otherwise it will revert back to water. This only freezes the top layer of ice.", "Left-click at water to freeze nearby eligible blocks. The area and depth follow server settings, and the ice reverts outside control range. Hold sneak while aiming at ice or snow to thaw it in expanding layers. Left-click during a WaterSpout wave to turn it into IceWave if that combo is available.");
			refreshStockHelp(config, "Abilities.Water.Surge.Description", "Surge offers great utility and is one of the most important defence abilities for waterbender's. It can be used to push entities back, used to push yourself in a direction, trap entities and protect yourself with a shield.",
					"Pull water into a movable shield or launch a wave straight from the source.");
			refreshStockHelp(config, "Abilities.Water.Surge.Instructions", "\n" + "(Shield) Left click on a water source and then hold sneak while looking up to create a water shield that will move wherever you look. Additionally, you can left click to turn this shield into ice. If you let go of sneak at any point, this ability will cancel." + "\n" + "(Surge) Tap sneak at a water source and click in a direction to fire a surge of water that will knock entities back. Additionally, if you tap sneak again before the surge reaches an entity, when it hits them it will encase them in ice.",
					"Left-click a source, then hold sneak to form a shield. Aim to move it and left-click to freeze or thaw it. Release sneak to drop it. For a wave, tap sneak at a source, then left-click to launch. Tap sneak again to freeze targets on impact.");
			refreshStockHelp(config, "Abilities.Water.Surge.Instructions",
					"Left-click a source, then hold sneak to form a shield. Aim to move it and left-click to freeze or thaw it. Release sneak to drop it. For a wave, tap sneak at a source, then left-click to launch. Tap sneak again to freeze targets on impact.",
					"Left-click a source and hold sneak until the water gathers into a shield. Aim to move it and left-click to freeze or thaw it. Release sneak to drop it. For a wave, tap sneak at a source, then left-click to launch straight from it. Tap sneak again to freeze targets on impact.");
			refreshStockHelp(config, "Abilities.Water.Torrent.Description", "Torrent is one of the strongest moves in a waterbender's arsenal. It has the potential to do immense damage and to be comboed with other abilities to perform a deal a large damage burst. Torrent is fundamental for waterbender's. ",
					"Draw a ring of water to attack or push others back. Fire or cold can interrupt the incoming stream before it costs you stamina.");
			refreshStockHelp(config, "Abilities.Water.Torrent.Instructions", "\n" + "(Torrent) Left click at a water source and hold sneak to form the torrent. Then, left click and the torrent will shoot out, moving in the direction you're looking. If the torrent hits an entity, it can drag them and deal damage. Additionally, if you left click before the torrent hits a surface or entity it will freeze on impact." + "\n" + "(Wave) Left click a water source and hold sneak to form a torrent around you. Then, release sneak to send a wave of water expanding outwards every direction that will push entities back.",
					"Left-click a source and hold sneak to form a ring. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Left-click to launch, then click again to freeze on impact if you can bend ice. Release sneak with a full ring to send out a wave.");
		refreshStockHelp(config, "Abilities.Water.Torrent.Instructions",
				"Left-click a source and hold sneak to form a ring. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Left-click to launch, then click again to freeze on impact if you can bend ice. Release sneak with a full ring to send out a wave.",
				"Left-click a source and hold sneak to form a ring. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Left-click to launch, then click again to freeze on impact if you can bend ice. Release sneak with a full ring to send out a wave.");
			refreshStockHelp(config, "Abilities.Water.Torrent.Instructions",
				"Left-click a source and hold sneak to form a ring. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Left-click to launch, then click again to freeze on impact if you can bend ice. Release sneak with a full ring to send out a wave.",
				"Left-click a source and hold sneak to form a ring. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak, left-click to throw and look to steer. Click again to freeze on impact if you can bend ice. Release sneak before throwing to send out a wave.");
			refreshStockHelp(config, "Abilities.Water.Torrent.Instructions",
					"Left-click a source and hold sneak to form a ring. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak, left-click to throw and look to steer. Click again to freeze on impact if you can bend ice. Release sneak before throwing to send out a wave.",
					"Left-click a source and hold sneak until the water forms a ring around you. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak, left-click to throw and look to steer. Click again to freeze on impact if you can bend ice. Release sneak with a full ring to send out a wave.");
			config.addDefault("Abilities.Water.Torrent.DeathMessage", "{victim} was washed away by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.WaterArms.Description", "One of the most diverse moves in a Waterbender's arsenal, this move creates tendrils " + "of water from the players arms to emulate their actual arms. It has the potential to do a variety of things that can either do mass amounts of damage, or used for mobility.", "Draw water into two temporary arms and use the new hotbar to pull, punch, grapple, grab, freeze, spear, or cling.");
			refreshStockHelp(config, "Abilities.Water.WaterArms.Instructions", "To activate this ability, tap sneak at a water source. Additionally, to de-activate this ability, hold sneak and left click." + "\n" + "(Pull) Left click at a target and your arms will expand outwards, pulling entities towards you if they're in range." + "\n" + "(Punch) Left click and one arm will expand outwards, punching anyone it hits and dealing damage." + "\n" + "(Grapple) Left click to send your arms forward, pulling you to whatever surface they land on." + "\n" + "(Grab) Left click to grab an entity that's in range. They will then be controlled and moved in whatever direction you look. Tap sneak to throw the target you are holding." + "\n" + "(Freeze) Left click to rapidly fire ice blasts at a target, damaging the target and giving them slowness." + "\n" + "(Spear) Left click to send an ice spear out, damaging and freezing whoever it hits in ice blocks." + "\n" + "(Cling) Attach to a surface. Tap sneak to detach." + "\n" + "(Ending) Recall your arms and recover intact bottle water.", "Sneak or punch toward a water source to gather water and open the mode hotbar. Select a mode and left-click. Pull draws a target toward you, Punch strikes, Grapple pulls you to a surface, Grab holds and moves an entity, Freeze fires slowing ice, Spear can freeze a victim in ice, and Cling attaches to a surface. Sneak and punch once in Grab to throw. Sneak to detach Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.");
			refreshStockHelp(config, "Abilities.Water.WaterArms.Instructions", "Tap sneak while aiming at a water source to gather water and open the mode hotbar. Select a mode and left-click: Pull draws a target toward you; Punch strikes; Grapple pulls you to a surface; Grab holds and moves an entity; Freeze fires slowing ice; Spear can freeze a victim in ice; Cling attaches to a surface. Tap sneak in Grab to throw or in Cling to detach. Select Ending, or hold sneak and left-click, to recall the arms; intact bottle water can be recovered.", "Sneak or punch toward a water source to gather water and open the mode hotbar. Select a mode and left-click. Pull draws a target toward you, Punch strikes, Grapple pulls you to a surface, Grab holds and moves an entity, Freeze fires slowing ice, Spear can freeze a victim in ice, and Cling attaches to a surface. Sneak and punch once in Grab to throw. Sneak to detach Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.");
			refreshStockHelp(config, "Abilities.Water.WaterArms.Instructions", "Sneak or punch toward a water source to gather water and open the mode hotbar. Select a mode and left-click. Pull draws a target toward you, Punch strikes, Grapple pulls you to a surface, Grab holds and moves an entity, Freeze fires slowing ice, Spear can freeze a victim in ice, and Cling attaches to a surface. Sneak and punch once in Grab to throw. Sneak to detach Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.",
					"Sneak or punch at a source to gather water. Finite terrain is spent on the first pull. Select a mode and left-click. Pull draws a target closer, Punch strikes, Grapple pulls you to a surface and Grab holds a target. Sneak and punch once in Grab to throw. Freeze fires slowing ice. Spear can trap a target in ice. Sneak to release Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.");
			refreshStockHelp(config, "Abilities.Water.WaterArms.Instructions",
					"Sneak or punch at a source to gather water. Finite terrain is spent on the first pull. Select a mode and left-click. Pull draws a target closer, Punch strikes, Grapple pulls you to a surface and Grab holds a target. Sneak and punch once in Grab to throw. Freeze fires slowing ice. Spear can trap a target in ice. Sneak to release Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.",
					"Sneak or punch at a source. You spend stamina and use up plants only when the water arrives. Select a mode and left-click. Pull draws a target closer, Punch strikes, Grapple pulls you to a surface and Grab holds a target. Sneak and punch once in Grab to throw. Freeze fires slowing ice. Spear can trap a target in ice. Sneak to release Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.");
			refreshStockHelp(config, "Abilities.Water.WaterArms.Instructions",
					"Sneak or punch at a source. You spend stamina and use up plants only when the water arrives. Select a mode and left-click. Pull draws a target closer, Punch strikes, Grapple pulls you to a surface and Grab holds a target. Sneak and punch once in Grab to throw. Freeze fires slowing ice. Spear can trap a target in ice. Sneak to release Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.",
					"Sneak or punch at a source. Water or natural ice can supply both arms. Bent ice, placed ice or plants need " + WaterSourceVolume.LARGE_DRAW_UNITS + " blocks. You pay when the water arrives. Select a mode and left-click. Pull draws a target closer, Punch strikes, Grapple pulls you to a surface and Grab holds a target. Sneak and punch once in Grab to throw. Freeze fires slowing ice. Spear can trap a target in ice. Sneak to release Cling. Select Ending or sneak and punch twice within 10 ticks to recall the arms. Ending can recover intact bottle water.");
			config.addDefault("Abilities.Water.WaterArms.SneakMessage", "Active Ability:");
			config.addDefault("Abilities.Water.WaterArms.Punch.DeathMessage", "{victim} was too slow for {attacker}'s {ability}");
			config.addDefault("Abilities.Water.WaterArms.Freeze.DeathMessage", "{victim} was frozen by {attacker}'s {ability}");
			config.addDefault("Abilities.Water.WaterArms.Spear.DeathMessage", "{victim} was speared to death by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.WaterBubble.Description", "WaterBubble is a basic waterbending ability that allows the bender to create air pockets under water. This is incredibly useful for building under water.", "Creates a temporary air pocket that grows around you and follows your movement. Water returns behind you as the pocket moves or shrinks.");
			refreshStockHelp(config, "Abilities.Water.WaterBubble.Instructions", "Hold sneak when in range of water to push the water back and create a water bubble. Alternatively, you can click to create a bubble for a short amount of time.", "Hold sneak near water for a sustained bubble or left-click for a brief one. Release sneak to let the sustained bubble shrink. The bubble spends stamina when it first displaces water, then drains stamina while active.");
			config.addDefault("Abilities.Water.WaterManipulation.Description", "WaterManipulation is a fundamental ability for waterbenders. Although it is a basic move, it allows for fast damage due to its rapid fire nature, which is incredibly useful when wanting to finish off low health targets.");
			refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions", "Tap sneak while looking at a water source and left click to send a water manipulation to the point that you clicked. Additionally, you can left click again to change the direction of this move. This includes other players' WaterManipulations.",
					"Tap sneak at a water source or one bendable plant, then aim and left-click to launch. Left-click again to redirect a stream, including another player's.");
			refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions",
					"Tap sneak at a water source or one bendable plant, then aim and left-click to launch. Left-click again to redirect a stream, including another player's.",
					"Tap sneak at water or a bendable plant, then left-click to fire. Sneak again during cooldown to prepare your next shot. Left-click steers all your flying streams and fires a ready shot. When idle, left-click a source to prepare or aim at an enemy stream to intercept it.");
		refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions",
				"Tap sneak at water or a bendable plant, then left-click to fire. Sneak again during cooldown to prepare your next shot. Left-click steers all your flying streams and fires a ready shot. When idle, left-click a source to prepare or aim at an enemy stream to intercept it.",
				"Tap sneak at water, reusable ice or a bendable plant, then left-click to fire. Sneak again during cooldown to prepare your next shot. Left-click steers all your flying streams and fires a ready shot. When idle, left-click a source to prepare or aim at an enemy stream to intercept it.");
		refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions", "Tap sneak at water, reusable ice or a bendable plant, then left-click to fire. Sneak again during cooldown to prepare your next shot. Left-click steers all your flying streams and fires a ready shot. When idle, left-click a source to prepare or aim at an enemy stream to intercept it.",
				"Tap sneak at water, reusable ice or a bendable plant, then left-click to fire. Sneak during cooldown to prepare your next shot. Left-click steers all your flying streams and fires a ready shot. When idle, left-click to prepare a source or intercept an opposing stream. A bottle also requires a second click to launch.");
			refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions", "Tap sneak at water, reusable ice or a bendable plant, then left-click to fire. Sneak during cooldown to prepare your next shot. Left-click steers all your flying streams and fires a ready shot. When idle, left-click to prepare a source or intercept an opposing stream. A bottle also requires a second click to launch.",
					"Tap sneak at water, ice or a bendable plant, then aim and left-click to fire. Keep aiming and punch again when ready to draw from the same kind of source. Left-click steers all your flying streams, even during cooldown. When idle, punch to prepare a source or intercept an opposing stream. Bottles need a second click.");
			refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions", "Tap sneak at water, ice or a bendable plant, then aim and left-click to fire. Keep aiming and punch again when ready to draw from the same kind of source. Left-click steers all your flying streams, even during cooldown. When idle, punch to prepare a source or intercept an opposing stream. Bottles need a second click.",
					"Sneak at a source and punch to fire. Keep aiming and punch again when ready, or tap sneak in open air and punch early. Nearby water, plants, ice, snow and other allowed sources can supply the next shot. Left-click steers all your flying streams, even during cooldown. Punch while idle to intercept. Bottles need a second click.");
			refreshStockHelp(config, "Abilities.Water.WaterManipulation.Instructions",
					"Sneak at a source and punch to fire. Keep aiming and punch again when ready, or tap sneak in open air and punch early. Nearby water, plants, ice, snow and other allowed sources can supply the next shot. Left-click steers all your flying streams, even during cooldown. Punch while idle to intercept. Bottles need a second click.",
					"Sneak at a source and punch to fire. Keep aiming and punch again when ready, or tap sneak in open air and punch early. Each shot uses one bent or placed ice block. Natural ice is reusable. Nearby water, plants, snow and other valid sources can supply the next shot. Left-click steers all your flying streams, even during cooldown. Punch while idle to intercept. Bottles need a second click.");
			config.addDefault("Abilities.Water.WaterManipulation.DeathMessage", "{victim} was drowned by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.WaterSpout.Description", "This ability provides a Waterbender with a means of transportation. It's the most useful mobility move that a waterbender possesses and is great for chasing down targets or escaping.", "Ride a vertical water column to gain height or gather a source into a steerable ground wave.");
			refreshStockHelp(config, "Abilities.Water.WaterSpout.Instructions", "\n" + "(Spout) Left click to activate a spout beneath you and hold spacebar to go higher. If you wish to go lower, simply hold sneak. To disable this ability, left click once again." + "\n" + "(SpoutHop) While WaterSpout is active, hold sneak and left-click to jump forward!" + "\n" + "(Wave) Left click a water source and hold sneak until water has formed around you. Then, release sneak to ride a water wave that transports you in the direction you're looking. To cancel this water wave, left click with WaterSpout.", "Left-click while aiming at a valid water source to select it for Wave. Hold sneak to gather it, then release to ride in the direction you look. If no wave source is selected and a valid water, ice, or snow surface is below you, left-click instead starts a vertical spout. Use jump and sneak to raise and lower it. Left-click again to end the active mode; when Spout Hop is enabled, sneak and left-click to hop off the vertical spout.");
			refreshStockHelp(config, "Abilities.Water.WaterSpout.Instructions",
					"Left-click while aiming at a valid water source to select it for Wave. Hold sneak to gather it, then release to ride in the direction you look. If no wave source is selected and a valid water, ice, or snow surface is below you, left-click instead starts a vertical spout. Use jump and sneak to raise and lower it. Left-click again to end the active mode; when Spout Hop is enabled, sneak and left-click to hop off the vertical spout.",
					"Left-click a source for Wave. Hold sneak until the water gathers around you, then release to ride where you look. Without a selected source, left-click over water, ice or snow to raise a vertical spout. Jump to rise and sneak to descend. Left-click to stop either mode. If Spout Hop is enabled, sneak and left-click to hop off the vertical spout.");
			refreshStockHelp(config, "Abilities.Water.Combo.IceBullet.Description", "Using a large cavern of ice, you can punch ice shards at your opponent causing moderate damage. To rapid fire, you must alternate between Left clicking and right clicking with IceBlast.",
					"Draw water into an ice chamber and fire shards from inside. A blocked draw leaves your source and stamina intact.");
			config.addDefault("Abilities.Water.Combo.IceBullet.DeathMessage", "{victim}'s heart was frozen by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.Combo.IceBullet.Instructions", "WaterBubble (Tap Shift) > IceBlast (Hold Shift) > Wait for ice to Form > Then alternate between Left and Right click with IceBlast", "Wait for the ice chamber to form. Alternate left- and right-click with IceBlast to fire ice shards.");
			refreshStockHelp(config, "Abilities.Water.Combo.IceBullet.Instructions", "Wait for the ice chamber to form. Alternate left- and right-click with IceBlast to fire ice shards.",
					"Keep holding sneak until the ice chamber forms. Alternate left- and right-click with IceBlast to fire shards. Release sneak to stop.");
			refreshStockHelp(config, "Abilities.Water.Combo.IceBullet.Instructions", "Keep holding sneak until the ice chamber forms. Alternate left- and right-click with IceBlast to fire shards. Release sneak to stop.",
					"Aim at a water source for the first chamber. Hold sneak until it forms, then alternate left- and right-click with IceBlast to fire. Release sneak to stop. Repeat the combo for another draw.");
			refreshStockHelp(config, "Abilities.Water.Combo.IceBullet.Instructions",
					"Aim at a water source for the first chamber. Hold sneak until it forms, then alternate left- and right-click with IceBlast to fire. Release sneak to stop. Repeat the combo for another draw.",
					"Aim at a water source for the first chamber. Hold sneak as the water travels to you. Leave room for the ice shell. Once it forms, alternate left- and right-click with IceBlast to fire. Release sneak to stop. Repeat the combo for another draw.");
			config.addDefault("Abilities.Water.Combo.IceWave.Description", "PhaseChange your WaterWave into an IceWave that freezes and damages enemies.");
			config.addDefault("Abilities.Water.Combo.IceWave.DeathMessage", "{victim} was frozen solid by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.Combo.IceWave.Instructions", "Create a WaterSpout Wave > PhaseChange (Left Click)", "Release sneak with a charged WaterSpout wave to begin riding, then switch to PhaseChange and left-click while the wave is active.");
			refreshStockHelp(config, "Abilities.Water.Combo.IceWave.Instructions", "Release sneak with a charged WaterSpout wave to begin riding, then switch to PhaseChange and left-click while the wave is active.",
					"Release sneak after charging a WaterSpout wave. Switch to PhaseChange and left-click as the wave shrinks or during the ride. Existing ice can remain after dismount.");
			refreshStockHelp(config, "Abilities.Water.Passive.FastSwim.Description", "FastSwim is a passive ability for waterbenders allowing them to travel quickly through the water. Simple hold shift while underwater to propel yourself forward.",
					"Hold sneak underwater to swim forward. If you press again during recovery and keep holding, swimming resumes when ready. Release sneak after a duration limit.");
			refreshStockHelp(config, "Abilities.Water.Passive.HydroSink.Description", "Hydrosink is a passive ability for waterbenders enabling them to softly land on any waterbendable surface, cancelling all damage.", "Protects a waterbender from fall damage on water and eligible ice or snow. It does not apply to ordinary waterbendable plants.");

			config.addDefault("Commands.Help.Elements.Earth", "Earth is the element of substance. Earthbenders share many of the same fundamental techniques as Waterbenders, but their domain is quite different and more readily accessible. Earthbenders dominate the ground and subterranean, having abilities to pull columns of rock straight up from the earth or drill their way through the mountain. They can also launch themselves through the air using pillars of rock, and will not hurt themselves assuming they land on something they can bend. The more skilled Earthbenders can even bend metal, sand, and lava.\nEnter /b display Earth for a list of the available earth abilities.");
			config.addDefault("Abilities.Earth.Catapult.Description", "Catapult is an advanced earthbending ability that allows you to forcefully push yourself using earth, reaching great heights. This technique is best used when travelling, but it can also be used to quickly escape a battle.");
			config.addDefault("Abilities.Earth.Catapult.Instructions", "Hold sneak until you see particles and hear a sound and then release to be propelled in the direction you're looking. Additionally, you can left-click to be propelled with less power.");
			config.addDefault("Abilities.Earth.Collapse.Description", "This ability is a basic earthbending ability that allows the earthbender great utility. It allows them to control earth blocks by compressing earth. Players and mobs can be trapped and killed if earth is collapsed and they're stuck inside it, meaning this move is deadly when in cave systems.");
			config.addDefault("Abilities.Earth.Collapse.Instructions", "Left click an earthbendable block. If there's space under that block, it will be collapsed. Alternatively, you can tap sneak to collapse multiple blocks at a time.");
			config.addDefault("Abilities.Earth.Collapse.DeathMessage", "{victim} was suffocated by {attacker}'s {ability}");
			config.addDefault("Abilities.Earth.EarthArmor.Description", "This ability encases the Earthbender in armor, giving them protection. It is a fundamental earthbending technique that's used to survive longer in battles.");
			config.addDefault("Abilities.Earth.EarthArmor.Instructions", "Tap sneak while looking at an earthbendable block to bring those blocks towards you, forming earth armor. This ability will give you extra hearts and will be removed once those extra hearts are gone. Punch with EarthArmor selected to raise a temporary wall two blocks ahead. Hold sneak and punch to dismiss the armor.");
			refreshStockHelp(config, "Abilities.Earth.EarthArmor.Instructions", "Tap sneak while looking at an earthbendable block to bring those blocks towards you, forming earth armor. This ability will give you extra hearts and will be removed once those extra hearts are gone. Punch with EarthArmor selected to raise a temporary wall two blocks ahead. Hold sneak and punch to dismiss the armor.",
					"Tap sneak at a column with two bendable blocks to form armor. Tap sneak into open air after a successful cast to draw another pair nearby. Punch to raise a temporary wall or hold sneak and punch to dismiss the armor.");
			refreshStockHelp(config, "Abilities.Earth.EarthBlast.Description", "EarthBlast is a basic yet fundamental earthbending ability. It allows you to deal rapid fire damage to your target to finish low health targets off or deal burst damage to them. Although it can be used at long range, it's potential is greater in close ranged combat.",
					"Lift a block of earth and guide it toward a target for damage and knockback. By default the stone travels one block per tick like WaterManipulation.");
			refreshStockHelp(config, "Abilities.Earth.EarthBlast.Description", "Lift a block of earth and guide it toward a target for damage and knockback. By default the stone travels one block per tick like WaterManipulation.",
					"Lift a block of earth and guide it toward a target for damage and knockback. By default the stone travels at five blocks per second.");
			refreshStockHelp(config, "Abilities.Earth.EarthBlast.Instructions", "Tap sneak at an earthbendable block and then left click in a direction to send an earthblast. Additionally, you can left click again to change the direction of the earthblast. You can also redirect other earthbender's earth blast by left clicking. If the earth blast hits an entity it will deal damage and knockback.", "Tap sneak while aiming at an earthbendable block to prepare it, then left-click to fire. Click again to steer your shot. Tap sneak while aiming at a visible opposing EarthBlast in range to take it over.");
			refreshStockHelp(config, "Abilities.Earth.EarthBlast.Instructions", "Tap sneak while aiming at an earthbendable block to prepare it, then left-click to fire. Click again to steer your shot. Tap sneak while aiming at a visible opposing EarthBlast in range to take it over.",
					"Tap sneak to mark an earth block. Aim and left-click to lift and fire it directly. Keep aiming and punch again when ready to draw nearby earth. Punch during cooldown to steer. Sneak at an incoming EarthBlast to intercept it.");
			refreshStockHelp(config, "Abilities.Earth.EarthBlast.Instructions", "Tap sneak to mark an earth block. Aim and left-click to lift and fire it directly. Keep aiming and punch again when ready to draw nearby earth. Punch during cooldown to steer. Sneak at an incoming EarthBlast to intercept it.",
					"Tap sneak to mark an earth block. Aim and left-click to launch a full block from that spot. Punch during cooldown to steer, or punch when ready to draw nearby earth. Sneak at an incoming EarthBlast to intercept it.");
			refreshStockHelp(config, "Abilities.Earth.EarthBlast.Instructions", "Tap sneak to mark an earth block. Aim and left-click to launch a full block from that spot. Punch during cooldown to steer, or punch when ready to draw nearby earth. Sneak at an incoming EarthBlast to intercept it.",
					"Tap sneak to mark an earth block. Aim and left-click to launch a full block from that spot. Punch during cooldown to steer, or punch when ready to draw nearby earth. Tap sneak in open air and punch to prepare an early follow-up. Sneak at an incoming EarthBlast to intercept it.");
			config.addDefault("Abilities.Earth.EarthBlast.DeathMessage", "{victim} was shattered by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Earth.EarthGrab.Description", "EarthGrab is one of the best defence abilities in an earthbender's arsenal. It allows you to trap someone who is running away so that you can catch up to someone. It is also of great utility use to an earthbender. It can be used to drag items, arrows, and crops that are on earthbendable blocks towards you, saving you the time of running to get them.", "Sends a ground-traveling shot that slows enemies by default. Servers can enable the legacy movement trap. The drag mode pulls nearby items and arrows and can harvest eligible crops.");
			refreshStockHelp(config, "Abilities.Earth.EarthGrab.Instructions", "\n" + "(Grab) To grab an entity, left click in the direction of the target. Your power will be sent through the earth, and then it will reach up and root them in their spot upon contact. The ability can be manually be disabled by sneaking or clicking again on the EarthGrab slot." + "\n" + "(Drag) To drag items towards you, sneak" + "\n(Escaping) To escape, the trap must be destroyed or the user damaged. The trap can be destroyed by damage or the trapped entity right-clicking it a certain number of times. Additionally, forcefully moving the entity with another earth ability destroys the trap.", "Left-click to send a shot along the ground. Hold sneak to draw nearby items and arrows. When the optional movement trap is enabled, a hit can root a target instead.");
			config.addDefault("Abilities.Earth.EarthTunnel.Description", "Earth Tunnel is a completely utility ability for earthbenders. It allows you to dig a hole that lowers players down while you continue the ability, create fast escape routes or just great for making your own cave systems.");
			config.addDefault("Abilities.Earth.EarthTunnel.Instructions", "Punch for a two-by-two burst. Hold sneak to drill and punch repeatedly to accelerate. If you release sneak or look at a block that isn't earthbendable, the ability will cancel.");
			config.addDefault("Abilities.Earth.Extraction.Description", "This ability allows metalbenders to extract the minerals from ore blocks. This ability is extremely useful for gathering materials as it has a chance to extract double or triple the ores.");
			config.addDefault("Abilities.Earth.Extraction.Instructions", "Aim at iron, gold, copper, quartz ore, gilded blackstone, or an iron golem and tap sneak. Keep inventory space for the yield.");
			config.addDefault("Abilities.Earth.LavaFlow.Description", "LavaFlow is an extremely advanced, and dangerous ability. It allows the earthbender to create pools of lava around them, or to solidify existing lava. This ability can be deadly when comboed with EarthGrab.");
			refreshStockHelp(config, "Abilities.Earth.LavaFlow.Instructions", "\n" + "(Flow) Hold sneak and lava will begin expanding outwards. Once the lava has stopped expanding, you can release sneak. Additionally, if you tap sneak the lava you created will revert back to the earthbendable block." + "\n" + "(Lava Pool) Left click to slowly transform earthbendable blocks into a pool of lava." + "\n" + "(Solidify) Left click on lava to solidify it, turning it to stone.", "Hold sneak to spread lava around you, then release. Tap sneak to restore your flow. Punch earth to make a pool or punch lava to cool it temporarily. The default cooling material is coal ore.");
			config.addDefault("Abilities.Earth.LavaFlow.DeathMessage", "{victim} was caught by {attacker}'s {ability}");
			config.addDefault("Abilities.Earth.EarthSmash.Description", "EarthSmash is an advanced earthbending technique that has lots of utility. It can be comboed with abilities such as Shockwave, but also be used for mobility and to produce high damage. EarthSmash is great for escaping when at low health.");
			refreshStockHelp(config, "Abilities.Earth.EarthSmash.Instructions", "\n" + "(Smash) Hold sneak until particles appear, then release sneak while looking at an earthbendable block which will raise an earth boulder. Then, hold sneak while looking at this boulder to control it. Left click to send the bounder in the direction you're facing, damaging entities and knocking them back." + "\n" + "(Ride) After you have created an earth boulder, hold sneak and right click on the boulder to ride it. You will now ride the boulder in whatever direction you look. Additionally, you can ride the boulder by going on top of it and holding sneak. If you come into contact with an entity while riding the boulder, it will drag them along with you. If you left go of sneak, the ability will cancel.", "Hold sneak to charge. Release while aiming at earth to raise a boulder. Sneak at the boulder to grab it. Punch to throw it or right-click while holding it to ride. Steer along the ground and release sneak to dismount.");
			refreshStockHelp(config, "Abilities.Earth.EarthSmash.Instructions", "Hold sneak to charge. Release while aiming at earth to raise a boulder. Sneak at the boulder to grab it. Punch to throw it or right-click while holding it to ride. Steer along the ground and release sneak to dismount.",
					"Hold sneak to charge. Release while aiming at earth to raise a boulder. After a successful lift, release a new charge into open air to use a nearby patch. Sneak at a boulder to grab it. Punch to throw it or right-click to ride. Release sneak to dismount.");
			config.addDefault("Abilities.Earth.EarthSmash.DeathMessage", "{victim} was crushed by {attacker}'s {ability}");
			config.addDefault("Abilities.Earth.MetalClips.Description", "MetalClips is an advanced metalbending ability that allows you to take control of a fight. It gives the metalbender the ability to control an entity, create space between them and a player and even added utility.");
			refreshStockHelp(config, "Abilities.Earth.MetalClips.Instructions", "\n" + "(Clips) This ability requires iron ingots in your inventory. Left click to throw an ingot at an entity, dealing damage to them. This ingot will form into armor, wrapping itself around the entity. Once enough armor pieces are around the entity, you can then control them. To control them, hold sneak while looking at them and then they will be moved in the direction you look. Additionally, you can release sneak to throw them in the direction you're looking." + "\n" + "(Magnet) Hold sneak with this ability to pull iron ingots towards you.",
					"Left-click to throw an iron ingot. Hold sneak to draw in loose ingots or aim at a wrapped target to move them. Release to throw the target. For Crush, left-click while controlling a fully wrapped target.");
			config.addDefault("Abilities.Earth.MetalClips.DeathMessage", "{victim} was too slow for {attacker}'s {ability}");
			config.addDefault("Abilities.Earth.MetalClips.ActionBarMessage", "* MetalClipped *");
			config.addDefault("Abilities.Earth.Push.Description", "Throw a cluster of earthbendable blocks in the direction you look. The blocks leave a temporary gap in the terrain.");
			refreshStockHelp(config, "Abilities.Earth.Push.Instructions", "Left-click nearby earth or a settled RaiseEarth pillar to throw blocks along your aim. On flat ground, look straight ahead and left-click the air to lift and throw a row.",
					"Left-click exposed earth or a settled RaiseEarth pillar to throw a patch forward. On flat ground, punch the air to lift a row. Punch with Push while holding a Pull patch to launch those stones.");
			refreshStockHelp(config, "Abilities.Earth.Push.Instructions", "Left-click exposed earth or a settled RaiseEarth pillar to throw a patch forward. On flat ground, punch the air to lift a row. Punch with Push while holding a Pull patch to launch those stones.",
					"Left-click exposed earth or a settled RaiseEarth pillar. You can also tap sneak to mark a row, aim into open space and punch to throw. After a throw, punch into open space for another nearby row. Push can launch stones held by Pull.");
			config.addDefault("Abilities.Earth.Push.DeathMessage", "{victim} was struck by {attacker}'s {ability}");
			config.addDefault("Abilities.Earth.Pull.Description", "Pull up to three exposed earth blocks into a hovering group. You can move and change slots while holding them.");
			refreshStockHelp(config, "Abilities.Earth.Pull.Instructions", "Left-click earth, let it reach you, then select Push and punch to throw. Punch with Pull again to return it.",
					"Left-click earth, let it reach you, then switch to Push and punch to throw. Punch with Pull to return the blocks. When ready, punch into open space to pull nearby earth again.");
			refreshStockHelp(config, "Abilities.Earth.Pull.Instructions", "Left-click earth, let it reach you, then switch to Push and punch to throw. Punch with Pull to return the blocks. When ready, punch into open space to pull nearby earth again.",
					"Left-click earth or tap sneak to mark a row and punch into open space. Switch to Push and punch to throw, or punch with Pull to return the blocks. After a successful pull, punch into open space for another row.");
			refreshStockHelp(config, "Abilities.Earth.EarthSurf.Description", "Ride a moving crest over continuous bendable ground. Gaps, water and solid obstacles end the ride.",
					"Ride a moving crest over earth. Climb up to 1.5 blocks at a time with room overhead. Gaps, water and unbendable walls stop the ride.");
			refreshStockHelp(config, "Abilities.Earth.EarthSurf.Instructions", "Hold sneak on earth and steer with your view. Release to dismount with momentum.",
					"Hold sneak on earth and steer with your view. Ride straight onto bendable ledges up to 1.5 blocks high. Release to dismount with momentum.");
			refreshStockHelp(config, "Abilities.Earth.EarthSurf.Instructions",
					"Hold sneak on earth and steer with your view. Ride straight onto bendable ledges up to 1.5 blocks high. Release to dismount with momentum.",
					"Sprint on earth and left-click once. You can stop sprinting. Steer with your view and climb ledges up to 1.5 blocks high. Tap sneak to dismount with momentum.");
			config.addDefault("Abilities.Earth.EarthFold.Description", "Flip a strip of ground into temporary cover and lift those standing on it. Its settled stones can be bent again.");
			refreshStockHelp(config, "Abilities.Earth.EarthFold.Instructions", "Left-click the ground in front of you. Leave space above the far edge for the wall to rise.",
					"Hold sneak and left-click the ground in front of you. Leave space above the far edge for the wall to rise.");
			config.addDefault("Abilities.Earth.Shatter.Description", "Break incoming stone or open a section of a bent structure without hurting anyone.");
			config.addDefault("Abilities.Earth.Shatter.Instructions", "Left-click toward incoming earth or aim at settled bent cover. Ordinary blocks stay intact.");
			refreshStockHelp(config, "Abilities.Water.WaterRing.Description", "Four orbiting portions supply both attacks and defense. A block or shot spends one portion. Freezing the ring makes ice shards.",
					"Four water blocks guard your sides and follow you. Each interception or shot spends one portion. Freeze the ring to make ice shards.");
			refreshStockHelp(config, "Abilities.Water.WaterRing.Instructions", "Tap sneak on a water source. Left-click to fire, or change slots to keep the ring as protection. Tap sneak again with WaterRing to dismiss it.",
					"Tap sneak at water or a dense plant patch to raise four water blocks. Punch to launch one. Change slots to keep guarding. Tap sneak with WaterRing again to dismiss.");
			refreshStockHelp(config, "Abilities.Water.WaterRing.Instructions",
					"Tap sneak at water or a dense plant patch to raise four water blocks. Punch to launch one. Change slots to keep guarding. Tap sneak with WaterRing again to dismiss.",
					"Tap sneak at water or a dense plant patch. Wait for water to reach you and form four guards. Punch to launch one. Change slots to keep guarding. Tap sneak with WaterRing again to dismiss.");
			config.addDefault("Abilities.Water.WaterRing.DeathMessage", "{victim} was struck by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Water.IceBridge.Description",
					"Form a two-block-wide trail that melts behind you. You need icebending and nearby reusable water or ice.",
					"Form a two-block-wide trail that melts behind you. You need icebending and nearby reusable water or natural ice.");
			refreshStockHelp(config, "Abilities.Water.IceBridge.Instructions", "Left-click a source or punch near water to start. Walk forward, jump to climb or crouch to descend. The bridge reconnects to nearby water. Punch again to stop.",
					"Start on solid ground or the water surface. Left-click near water or ice. Walk forward, jump to climb or crouch to descend. The bridge stays level across gaps and climbs at most one block above real support. Punch again to stop.");
			refreshStockHelp(config, "Abilities.Water.IceBridge.Instructions", "Start on solid ground or the water surface. Left-click near water or ice. Walk forward, jump to climb or crouch to descend. The bridge stays level across gaps and climbs at most one block above real support. Punch again to stop.",
					"Start on solid ground or the water surface. Left-click reusable water or ice, or tap sneak to mark it first. Walk forward, jump to climb or crouch to descend. The bridge stays level over gaps and climbs at most one block above real support. Punch to stop.");
			refreshStockHelp(config, "Abilities.Water.IceBridge.Instructions",
					"Start on solid ground or the water surface. Left-click reusable water or ice, or tap sneak to mark it first. Walk forward, jump to climb or crouch to descend. The bridge stays level over gaps and climbs at most one block above real support. Punch to stop.",
					"Start on solid ground or the water surface. Left-click reusable water or ice, or tap sneak to mark it first. Wait for water to reach your feet at the start and whenever the source changes. Walk forward, jump to climb or crouch to descend. The bridge stays level over gaps and climbs at most one block above real support. Punch to stop.");
			refreshStockHelp(config, "Abilities.Water.IceBridge.Instructions",
					"Start on solid ground or the water surface. Left-click reusable water or ice, or tap sneak to mark it first. Wait for water to reach your feet at the start and whenever the source changes. Walk forward, jump to climb or crouch to descend. The bridge stays level over gaps and climbs at most one block above real support. Punch to stop.",
					"Start on solid ground or the water surface. Left-click reusable water or natural ice, or tap sneak to mark it first. Wait for water to reach your feet at the start and whenever the source changes. Walk forward, jump to climb or crouch to descend. The bridge stays level over gaps and climbs at most one block above real support. Punch to stop.");
			config.addDefault("Abilities.Water.PlantControl.Description", "Bend a vine from living vegetation to restrain an opponent or pull yourself toward the plant. Heat breaks the vine.");
			refreshStockHelp(config, "Abilities.Water.PlantControl.Instructions", "Left-click a plant, then punch toward an opponent or hold sneak to grapple toward the plant. Requires Plantbending.",
					"Left-click a plant, then punch toward an opponent or hold sneak to grapple toward the plant. When ready, punch at an opponent again to use another nearby plant. Requires Plantbending.");
			config.addDefault("Abilities.Fire.Backdraft.Description", "Draw in nearby flames and incoming fire attacks, then send the stored heat forward in a burst.");
			refreshStockHelp(config, "Abilities.Fire.Backdraft.Instructions", "Hold sneak near flames or to catch fire attacks. Aim and release to discharge before the heat fades.",
					"Hold sneak to absorb nearby flames and incoming fire immediately. Aim and release to fire the burst. If you release early, the burst waits for its brief charge to finish.");
			config.addDefault("Abilities.Fire.Backdraft.DeathMessage", "{victim} was struck by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Fire.LightningStream.Description", "Channel a continuous stream of lightning. Water and copper can conduct its pulses. Requires Lightningbending.",
					"Channel lightning through water or copper. Visible arcs mark connected water. Damage travels in pulses. Requires Lightningbending.");
			refreshStockHelp(config, "Abilities.Fire.LightningStream.Instructions", "Hold sneak and aim to channel. Release to stop. Watch your stamina and avoid conducting the current back to yourself.",
					"Hold sneak to charge. When ready, left-click to start the stream. Keep holding sneak and aim to steer. Release to stop. Water and copper can conduct the current back toward you.");
			refreshStockHelp(config, "Abilities.Fire.LightningStream.Instructions",
					"Hold sneak to charge. When ready, left-click to start the stream. Keep holding sneak and aim to steer. Release to stop. Water and copper can conduct the current back toward you.",
					"Hold sneak for 3 seconds, then left-click to start the stream. Keep holding sneak to steer. Release to stop. Water and copper can conduct the current back toward you.");
			config.addDefault("Abilities.Fire.LightningStream.DeathMessage", "{victim} was struck by {attacker}'s {ability}");
			config.addDefault("Abilities.Air.AirStep.Description", "Kick off a brief cushion of air for one extra jump per landing.");
			config.addDefault("Abilities.Air.AirStep.Instructions", "Left-click while airborne. Land on solid ground to regain the step.");
			config.addDefault("Abilities.Air.Crosswind.Description", "Place a visible current that carries physical projectiles, loose objects and empty vehicles. It leaves living beings and bending effects alone.");
			config.addDefault("Abilities.Air.Crosswind.Instructions", "Left-click two points to set the start and end. Aim at a surface or into open air. Sneak to cancel an unfinished selection.");
			config.addDefault("Abilities.Earth.RaiseEarth.Description", "RaiseEarth is a basic yet useful utility move. It has the potential to allow the earthbender to create great escape routes by raising earth underneath them to propel themselves upwards. It also offers synergy with other moves, such as shockwave. RaiseEarth is often used to block incoming abilities.");
			refreshStockHelp(config, "Abilities.Earth.RaiseEarth.Instructions", "\n" + "(Pillar) To raise a pillar of earth, left click on an earthbendable block." + "\n" + "(Wall) To raise a wall of earth, tap sneak on an earthbendable block.",
					"Left-click bendable ground for a pillar or tap sneak for a wall. You can aim at the grass, ferns or flowers growing on it.");
		refreshStockHelp(config, "Abilities.Earth.RaiseEarth.Instructions",
				"Left-click bendable ground for a pillar or tap sneak for a wall. You can aim at the grass, ferns or flowers growing on it.",
				"Left-click bendable ground for a pillar or tap sneak for a wall. You can aim at grass, ferns, flowers or snow layers on top.");
			config.addDefault("Abilities.Earth.Shockwave.Description", "Shockwave is one of the most powerful earthbending abilities. It allows the earthbender to deal mass damage to everyone around them and knock them back. It's extremely useful when fighting more than one target or if you're surrounded by mobs.");
			config.addDefault("Abilities.Earth.Shockwave.Instructions", "Hold sneak until you see particles and then release sneak to send a wave of earth outwards, damaging and knocking entities back that it collides with. Additionally, instead of releasing sneak you can send a cone of earth forwards by left clicking. If you are on the Shockwave slot and you fall from a great height, your Shockwave will automatically activate.");
			config.addDefault("Abilities.Earth.Shockwave.DeathMessage", "{victim} was blown away by {attacker}'s {ability}");
			config.addDefault("Abilities.Earth.Tremorsense.Description", "This is a pure utility ability for earthbenders. If you are in an area of low-light and are standing on top of an earthbendable block, this ability will automatically turn that block into glowstone, visible *only by you*. If you lose contact with a bendable block, the light will go out as you have lost contact with the earth and cannot 'see' until you can touch earth again. Additionally, if you click with this ability selected, smoke will appear above nearby earth with pockets of air beneath them.");
			config.addDefault("Abilities.Earth.Tremorsense.Instructions", "Simply left click while on an earthbendable block.");
			refreshStockHelp(config, "Abilities.Earth.Combo.EarthDome.Description", "EarthDome allows earthbenders to surround themselves or another entity in earth, temporarily preventing anything from entering or escaping the dome.", "Raise a temporary earth dome around yourself. Use the projected recipe to send a dome toward a target instead.");
			refreshStockHelp(config, "Abilities.Earth.Combo.EarthDome.Instructions", "\n" + "(Self) RaiseEarth (Right click) > Shockwave (Right click)" + "\n" + "(Projection) RaiseEarth (Right click) > Shockwave (Left click)", "");
			config.addDefault("Abilities.Earth.Combo.EarthPillars.Description", "Send players and entities flying into the air and possibly stunning them by raising pillars of earth under their feet, dealing damage initially as well. This combo can also be used by falling from high off the ground and landing while on the Catapult ability");
			refreshStockHelp(config, "Abilities.Earth.Combo.EarthPillars.Instructions", "Shockwave (Tap sneak) > Shockwave (Hold sneak) > Catapult (Release sneak)", "The pillars can also trigger when you land from a large fall with Catapult selected.");
			config.addDefault("Abilities.Earth.Passive.DensityShift.Description", "DensityShift is a passive ability which allows earthbenders to make a firm landing negating all fall damage on any earthbendable surface.");
			refreshStockHelp(config, "Abilities.Earth.Passive.FerroControl.Description", "FerroControl is a passive ability which allows metalbenders to simply open and close iron doors by sneaking.", "Aim at an iron door or iron trapdoor and tap sneak to toggle it, even with another ability selected. Both halves of an iron door must be accessible.");

			config.addDefault("Commands.Help.Elements.Fire", "Fire is the element of power. Firebenders focus on destruction and incineration. Their abilities are pretty straight forward: set things on fire. They do have a bit of utility however, being able to make themselves un-ignitable, extinguish large areas, cook food in their hands, extinguish large areas, small bursts of flight, and then comes the abilities to shoot fire from your hands.\nEnter /b display Fire for a list of the available fire abilities.");
			config.addDefault("Abilities.Fire.Blaze.Description", "Blaze is a basic firebending technique that can be extremely deadly if used right. It's useful to stop people from chasing you or to create space between you and other players..");
			refreshStockHelp(config, "Abilities.Fire.Blaze.Instructions", "Left click to send an arc of fire in the direction you're facing that will burn entities in its path. Additionally, you can tap sneak to send a blaze all around you.",
					"Left-click for a forward arc or tap sneak for a ring. The first advancing flame spends stamina for the whole cast.");
			config.addDefault("Abilities.Fire.Blaze.DeathMessage", "{victim} was incinerated by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Fire.Combustion.Description", "Combustion is a special firebending technique that's extremely deadly. It allows you to create a powerful blast to deal immense damage to players at long range.",
					"Guide an explosive shot at long range. Watch the bright tip for contact. The rings trace its path.");
			refreshStockHelp(config, "Abilities.Fire.Combustion.Instructions", "Hold sneak to charge and release to launch. Longer charges allow tighter steering. Taking damage during preparation can cause a misfire.", "Hold sneak to charge and release to launch. Longer charges allow tighter steering, and taking damage during preparation can cause a misfire. The shot primes on contact. A mid-flight left-click primes it only when the server enables manual detonation.");
			refreshStockHelp(config, "Abilities.Fire.Combustion.Instructions", "Hold sneak to charge and release to launch. Longer charges allow tighter steering, and taking damage during preparation can cause a misfire. The shot primes on contact. A mid-flight left-click primes it only when the server enables manual detonation.",
					"Hold sneak to charge and release to launch. Switching slots while holding sneak keeps the charge. Longer charges allow tighter steering. Taking damage during preparation can cause a misfire. The shot primes on contact or by left-click if manual detonation is enabled. Recovery starts when the shot ends.");
			config.addDefault("Abilities.Fire.Combustion.DeathMessage", "{victim} was shot down by {attacker}'s {ability}");
			config.addDefault("Abilities.Fire.FireBlast.Description", "FireBlast is the most fundamental bending technique of a firebender. It allows the firebender to create mass amounts of fire blasts to constantly keep damaging an entity. It's great for rapid fire successions to deal immense damage.");
			refreshStockHelp(config, "Abilities.Fire.FireBlast.Instructions", "\n" + "(Ball) Left click to send out a ball of fire that will deal damage and knockback entities it hits. Additionally, this ability can refuel furnace power if the blast connects with a furnace." + "\n" + "(Blast) Hold sneak until you see particles and then release sneak to send out a powerful fire blast outwards. This deals damage and knocks back anyone it hits, while exploding on impact.",
					"Left-click for a fireball. Hold sneak to charge and release for an explosive blast. Keep FireBlast selected and turn your view slightly to guide either shot. An ordinary shot can refuel a furnace.");
			config.addDefault("Abilities.Fire.FireBlast.DeathMessage", "{victim} was burnt by {attacker}'s {ability}");
			config.addDefault("Abilities.Fire.FireBurst.Description", "FireBurst is a very powerful firebending ability. " + "FireBurst is an advanced firebending technique that has a large range and the potential to deal immense damage. It's incredibly useful when surrounded by lots of mobs, to damage them all at once.");
			config.addDefault("Abilities.Fire.FireBurst.Instructions", "Hold sneak until you see particles and then release sneak to send out a sphere of fire expanding outwards, damaging anything it hits. Additionally, you can left click instead of releasing sneak to send the fire burst into one direction only.");
			config.addDefault("Abilities.Fire.FireBurst.DeathMessage", "{victim} was blown apart by {attacker}'s {ability}");
			config.addDefault("Abilities.Fire.FireJet.Description", "FireJet is a fundamental utility move for firebenders. It allows the firebender to blast fire behind them to propel them forward, which can prevent them from taking fall damage or to escape from deadly situations.");
            refreshStockHelp(config, "Abilities.Fire.FireJet.Instructions", "Left-click to start a short jet and look to steer. The jet ends if you hit an obstacle, enter water, or its duration expires. Clicking again while it is active does not restart it.", "Left-click to start FireJet and look to steer. With this slot selected, sneak and left-click while airborne with enough ground clearance to start FireSki instead. FireSki briefly holds your height and steers with your view; left-click again to cancel it. A collision, water, or the end of the move stops it.");
        config.addDefault("Abilities.Fire.FireShots.Description", "Prepare five fireballs at your hand. Each left-click fires one; launched shots follow your aim.");
        config.addDefault("Abilities.Fire.FireShots.Instructions", "Tap sneak to prepare, then left-click to fire each shot. Tap sneak while prepared to switch hands.");
        config.addDefault("Abilities.Fire.FireBreath.Description", "Breathe a short stream of fire that follows your aim. It can melt reached PhaseChange ice; other solid terrain stops it.");
        config.addDefault("Abilities.Fire.FireBreath.Instructions", "Hold sneak to breathe fire. Release sneak to stop.");
        config.addDefault("Abilities.Water.Mend.Description", "Draw moisture from the air to heal yourself. The healing is followed by a cost in hunger.");
        config.addDefault("Abilities.Water.Mend.Instructions", "Hold sneak until the charge ring closes, then release to gain Regeneration and Hunger. Releasing early or switching slots cancels without spending stamina.");
			refreshStockHelp(config, "Abilities.Fire.FireJet.Instructions", "Left click to propel yourself in the direction you are looking.", "Left-click to start FireJet and look to steer. With this slot selected, sneak and left-click while airborne with enough ground clearance to start FireSki instead. FireSki briefly holds your height and steers with your view; left-click again to cancel it. A collision, water, or the end of the move stops it.");
			config.addDefault("Abilities.Fire.FireShield.Description", "Block incoming firebending with a flame disc or a surrounding shield. Nearby enemies burn. Other elements and ordinary projectiles pass through.");
			refreshStockHelp(config, "Abilities.Fire.FireShield.Instructions", "Hold sneak to create a fire shield around you that will block projectiles and other bending abilities. Additionally, left click to create a temporary fire shield. If entities step inside this fire shield, they will be ignited.", "Hold sneak for a surrounding shield, or left-click for a temporary disc. Both block opposing firebending, not ordinary projectiles or other elements. Eligible nearby enemies can catch fire.");
			config.addDefault("Abilities.Fire.FireShield.DeathMessage", "{victim} scorched themselves on {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Fire.FireManipulation.Description", "FireManipulation is an extremely advanced and unique Firebending technique that allows the bender to create fire and manipulate it to block incoming attacks. You can also manipulate the fire you create to be used as an offence ability.", "Draw a ribbon of fire, then focus it into a sustained offensive stream. Targets caught by the fire can take damage.");
			refreshStockHelp(config, "Abilities.Fire.FireManipulation.Instructions", "Stream: Hold sneak and move your cursor around to create a fire where you look, blocking incoming attacks. Once you've created enough fire, left click to send the fire stream outwards, damaging anything it comes into contact with.",
					"Hold sneak and move your aim to draw a line of fire. Left-click to gather it and keep holding sneak until the stream forms. Look to steer. Release sneak to send the stream straight ahead.");
			config.addDefault("Abilities.Fire.FireManipulation.DeathMessage", "{victim} scorched themselves on {attacker}'s {ability}");
			config.addDefault("Abilities.Fire.HeatControl.Description", "HeatControl is a fundamental firebending technique that allows the firebender to control and manipulate heat. This ability is extremely useful for ensuring that you're protected from your own fire and fire from that of other firebenders. It's also offers utility by melting ice or cooking food.");
			config.addDefault("Abilities.Fire.HeatControl.Instructions", "\n" + "(Melt) To melt ice, simply left click while looking at ice." + "\n" + "(Solidify) To solidify lava, hold sneak while looking at lava while standing still and it will start to solidify the lava pool you're looking at." + "\n" + "(Extinguish) To extinguish nearby fire or yourself, simply tap sneak." + "\n" + "(Cook) To cook food, place the raw food on your HeatControl slot and hold sneak. The food will then begin to cook.");
			config.addDefault("Abilities.Fire.Illumination.Description", "Carry a light in a free hand. Left-click to light or extinguish it.");
			refreshStockHelp(config, "Abilities.Fire.Illumination.Instructions", "Left click to enable. Additionally, left click to disable.", "Left-click to toggle a moving light. Leave at least one hand empty; it lights nearby darkness rather than placing a permanent block.");
			config.addDefault("Abilities.Fire.Lightning.Description", "Lightning is an advanced firebending technique. It allows you to create lightning and manipulate it towards a target to deal immense damage.");
			refreshStockHelp(config, "Abilities.Fire.Lightning.Instructions", "\n" + "(Lightning) Hold sneak to create lightning until particles appear, then release sneak to send lightning in the direction you're looking. This deals damage to entities that it hits and has a chance to stun them for a short duration." + "\n" + "(Redirection) When someone has fired a lightning strike at you, you can hold sneak to absorb this lightning and then release sneak to fire it back.", "Hold sneak until charged, then release to fire. The bolt travels along its path, can chain through eligible targets or conductive materials, and can ground into a lightning rod. Hold sneak to receive and redirect an incoming bolt, then release to fire it back.");
			refreshStockHelp(config, "Abilities.Fire.Lightning.Instructions", "Hold sneak until charged, then release to fire. The bolt travels along its path, can chain through eligible targets or conductive materials, and can ground into a lightning rod. Hold sneak to receive and redirect an incoming bolt, then release to fire it back.",
					"Hold sneak until charged, then release to fire. Lightning can chain through targets and conductors. A rod next to your target can draw the strike. Hold sneak to receive an incoming bolt, then release to redirect it.");
			config.addDefault("Abilities.Fire.Lightning.DeathMessage", "{victim} was electrocuted by {attacker}'s {ability}");
			config.addDefault("Abilities.Fire.WallOfFire.Description", "WallOfFire is an advanced firebending technique that can be used aggressively or defensively. It's incredibly useful when trying to block off opponents from chasing you or to back them into corners.");
			config.addDefault("Abilities.Fire.WallOfFire.Instructions", "Punch to place a vertical wall of flame. Hold sneak and punch to lay it horizontally. Enemies crossing the wall are stopped and burned.");
			config.addDefault("Abilities.Fire.WallOfFire.DeathMessage", "{victim} ran into {attacker}'s {ability}");
			config.addDefault("Abilities.Fire.Combo.FireKick.Description", "A short ranged arc of fire launches from the player's feet dealing moderate damage to enemies.");
			config.addDefault("Abilities.Fire.Combo.FireKick.DeathMessage", "{victim} was kicked to the floor, in flames, from {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Fire.Combo.FireKick.Instructions", "FireBlast > FireBlast > (Hold sneak) > FireBlast", "");
			config.addDefault("Abilities.Fire.Combo.FireSpin.Description", "A circular array of fire that causes damage and massive knockback to nearby enemies.");
			config.addDefault("Abilities.Fire.Combo.FireSpin.DeathMessage", "{victim} was caught in {attacker}'s {ability} inferno");
			refreshStockHelp(config, "Abilities.Fire.Combo.FireSpin.Instructions", "FireBlast > FireBlast > FireShield (Left Click) > FireShield (Tap Shift)", "");
			config.addDefault("Abilities.Fire.Combo.JetBlaze.Description", "Damages and burns all enemies in the proximity of your FireJet.");
			config.addDefault("Abilities.Fire.Combo.JetBlaze.DeathMessage", "{victim} was lit ablaze by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Fire.Combo.JetBlaze.Instructions", "FireJet (Tap Shift) > FireJet (Tap Shift) > Blaze (Tap Shift) > FireJet", "");
			config.addDefault("Abilities.Fire.Combo.JetBlast.Description", "Create an explosive blast that propels your FireJet at higher speeds.");
			refreshStockHelp(config, "Abilities.Fire.Combo.JetBlast.Instructions", "FireJet (Tap Shift) > FireJet (Tap Shift) > FireShield (Tap Shift) > FireJet", "");
			config.addDefault("Abilities.Fire.Combo.FireWheel.Description", "A high-speed wheel of fire that travels along the ground for long distances dealing high damage.");
			config.addDefault("Abilities.Fire.Combo.FireWheel.DeathMessage", "{victim} was incinerated by {attacker}'s {ability}");
			refreshStockHelp(config, "Abilities.Fire.Combo.FireWheel.Instructions", "Hold sneak with FireShield selected and right-click twice. Switch to Blaze and release sneak. Hold sneak again and look to steer.", "After launch, hold sneak again and aim to steer within its steering window.");

			config.addDefault("Commands.Help.Elements.Chi", "Chiblockers focus on bare handed combat, utilizing their agility and speed to stop any bender right in their path. Although they lack the ability to bend any of the other elements, they are great in combat, and a serious threat to any bender. Chiblocking was first shown to be used by Ty Lee in Avatar: The Last Airbender, then later by members of the Equalists in The Legend of Korra.\nEnter /b display Chi for a list of the available chi abilities.");
			config.addDefault("Abilities.Chi.AcrobatStance.Description", "AcrobatStance gives a Chiblocker a higher probability of blocking a Bender's Chi while granting them a Speed and Jump Boost. It also increases the rate at which the hunger bar depletes.");
			config.addDefault("Abilities.Chi.AcrobatStance.Instructions", "To use, simply left click to activate this stance. Left click once more to deactivate it.");
			config.addDefault("Abilities.Chi.HighJump.Description", "HighJump gives the Chiblocker the ability to leap into the air. This ability is used for mobility, and is often used to dodge incoming attacks.");
			refreshStockHelp(config, "Abilities.Chi.HighJump.Instructions", "Punch to jump, sprint and punch to lunge, or sneak to evade on the ground. Sneak in the air to jump again. All maneuvers share recovery by default.",
					"Punch to jump, sprint and punch to lunge, or sneak on the ground to evade. After four ticks, sneak in the air for one extra jump. The follow-up has its own stamina cost.");
			config.addDefault("Abilities.Chi.RopeArrow.Description", "A rope follows a harmless arrow in flight and catches on solid terrain. It releases on contact with a creature or player. Pick up the arrow after you detach.");
			config.addDefault("Abilities.Chi.RopeArrow.Instructions", "Left-click to throw one arrow. Hold sneak within 20 blocks to reel yourself in, even during flight. Let go to pause. Punch again or switch slots to detach.");

			config.addDefault("Abilities.Chi.Smokescreen.Description", "Smokescreen, if used correctly, can serve as a defensive and offensive ability for Chiblockers. When used, a smoke bomb is fired which will blind anyone within a small radius of the explosion, allowing you to either get away, or move in for the kill.");
			config.addDefault("Abilities.Chi.Smokescreen.Instructions", "Left click and a smoke bomb will be fired in the direction you're looking.");
			config.addDefault("Abilities.Chi.WarriorStance.Description", "WarriorStance is an advanced chiblocker technique that gives the chiblocker increased damage but makes them a tad more vulnerable. This ability is useful when finishing off weak targets.");
			config.addDefault("Abilities.Chi.WarriorStance.Instructions", "Left click to activate the warrior stance mode. Additionally, left click to disable it.");
			config.addDefault("Abilities.Chi.Paralyze.Description", "Paralyzes the target, making them unable to do anything for a short period of time as they will be paralyzed where they're stood. ");
			refreshStockHelp(config, "Abilities.Chi.Paralyze.Instructions", "Punch a player to paralyze them.",
					"Land a melee hit on a nearby opponent to hold them in place.");
			refreshStockHelp(config, "Abilities.Chi.RapidPunch.Description", "This ability allows the chiblocker to punch rapidly in a short period. To use, simply punch. This has a short cooldown.",
					"One punch starts a burst of strikes against the same target.");
			refreshStockHelp(config, "Abilities.Chi.RapidPunch.Instructions", "Punch a player to deal massive damage.",
					"Punch a nearby target once. Stay close and keep a clear line of sight for the remaining hits. The hit counter shows how many landed.");
			config.addDefault("Abilities.Chi.RapidPunch.DeathMessage", "{victim} took all the hits from {attacker}'s {ability}");
			config.addDefault("Abilities.Chi.QuickStrike.Description", "QuickStrike enables a chiblocker to quickly strike an enemy, potentially blocking their chi.");
			refreshStockHelp(config, "Abilities.Chi.QuickStrike.Instructions", "Left click on a player to quick strike them.",
					"Left-click a nearby opponent or aim at one and punch to strike.");
			config.addDefault("Abilities.Chi.QuickStrike.DeathMessage", "{victim} was struck down by {attacker}'s {ability}");
			config.addDefault("Abilities.Chi.SwiftKick.Description", "SwiftKick allows a chiblocker to swiftly kick an enemy, potentially blocking their chi.");
			refreshStockHelp(config, "Abilities.Chi.SwiftKick.Instructions", "Jump and left click on a player to swift kick them.",
					"Jump and left-click a nearby opponent while airborne. You can also aim at them and punch.");
			config.addDefault("Abilities.Chi.SwiftKick.DeathMessage", "{victim} was kicked to the floor by {attacker}'s {ability}");
			config.addDefault("Abilities.Chi.Combo.Immobilize.Description", "Immobilizes the opponent for several seconds.");
			refreshStockHelp(config, "Abilities.Chi.Combo.Immobilize.Instructions", "QuickStrike > SwiftKick > QuickStrike > QuickStrike", "");
			config.addDefault("Abilities.Chi.Passive.ChiAgility.Description", "ChiAgility is a passive ability which enables chiblockers to run faster and jump higher.");
			config.addDefault("Abilities.Chi.Passive.ChiSaturation.Description", "ChiSaturation is a passive ability which causes chiblockers' hunger to deplete at a slower rate.");
			config.addDefault("Abilities.Chi.Passive.Acrobatics.Description", "Acrobatics reduces the damage you take when you fall.");

			config.addDefault("Commands.Help.Elements.Avatar", "Avatars are the human embodiment of light and peace created through a connection with the Avatar Spirit. It is considered an Avatar's duty to master the four elements and use that power to keep balance among the four nations as well as act as the bridge between the physical and spiritual worlds.\nEnter /b display Avatar for a list of the available avatar abilities.");

			config.addDefaults(BundledDefaults.loadBundle("language-wilds.yml"));
			updateTechniqueHelp(config);
			updateTechniqueControls(config);
			upgradeBundledStock(config, "ConfigVersion.IceWallWarning", "Abilities.Water.IceWall.Instructions",
					"Tap Sneak at the source to raise the wall. Aim at the wall and tap Sneak again to shatter it.");
			upgradeBundledStock(config, "ConfigVersion.IceWalkPath", "Abilities.Water.Combo.IceWalk.Instructions",
					"Right-click ice three times on PhaseChange. Hold Sneak and punch to end the swim.");
			upgradeBundledStock(config, "ConfigVersion.EarthShardReturn", "Abilities.Earth.EarthShard.Instructions",
					"Tap Sneak at each source. Keep the shards in sight as they rise to eye level, then aim and punch.");
			updateControlHelp(config);
			upgradeBundledStock(config, "ConfigVersion.VineSwingTravel", "Abilities.Water.VineSwing.Description",
					"Catch an overhead branch or vine and swing beneath it. You can start on the ground.");
			upgradeBundledStock(config, "ConfigVersion.SiphonTravel", "Abilities.Water.Combo.Siphon.Description",
					"A successful bloodbending strike gives you a short burst of regeneration.");
			upgradeBundledStock(config, "ConfigVersion.EarthSphere", "Abilities.Earth.Combo.EarthSphere.Instructions",
					"On EarthFold, hold Sneak and punch level earth. Release Sneak and wait for the wall to settle. Switch to EarthSurf and tap Sneak. Sneak again to exit.");
			upgradeBundledStock(config, "ConfigVersion.EnergyBeamHelp", "Abilities.Avatar.EnergyBeam.Instructions",
					"Hold Sneak to fire. Punch to cycle colors for new pulses. Release Sneak to stop.");
			upgradeBundledStock(config, "ConfigVersion.StreamHelp", "Abilities.Water.Stream.Instructions",
					"Hold Sneak and punch at water, ice or a bendable plant. Release Sneak to send it, look to steer and hold Sneak to recall it.");
			upgradeBundledStock(config, "ConfigVersion.TideParcelHelp", "Abilities.Water.TideParcel.Description",
					"Use water to carry a loose item through the air. Leave an empty bottle to recover borrowed bottle water.");
			upgradeBundledStock(config, "ConfigVersion.TideParcelTravel", "Abilities.Water.TideParcel.Description",
					"Water travels to a loose item and lifts it on arrival. A water bottle lifts it immediately. Keep an empty bottle to recover the borrowed water.");
			if (config.getInt("ConfigVersion.UndertowRescueHelp", 0) < 1) {
				var defaults = config.getDefaults();
				upgradeStock(config, "Abilities.Water.UndertowRescue.Description",
						"Offer a teammate a current back to shore. Only you spend stamina, and only if they accept.",
						defaults.get("Abilities.Water.UndertowRescue.Description"));
				upgradeStock(config, "Abilities.Water.UndertowRescue.Instructions",
						"From the bank, aim at a swimming teammate within seven blocks and hold Sneak. When the foam reaches them, they can right-click or click Accept with an empty main hand. Keep holding until they reach shore. They can sneak to leave.",
						defaults.get("Abilities.Water.UndertowRescue.Instructions"));
				config.set("ConfigVersion.UndertowRescueHelp", 1);
			}
			if (config.getInt("ConfigVersion.TextColors") < 1) config.set("ConfigVersion.TextColors", 1);
			languageConfig.save();
		} else if (type == ConfigType.DEFAULT) {
			config = defaultConfig.get();

			final List<String> earthBlocks = new ArrayList<>();

			earthBlocks.add("#base_stone_nether"); // added in 1.16.2
			earthBlocks.add("#base_stone_overworld"); // added in 1.16.2

			earthBlocks.add(Material.MUD.name());
			earthBlocks.add(Material.MUDDY_MANGROVE_ROOTS.name());
			earthBlocks.add("#terracotta");
			earthBlocks.add("#coal_ores");
			earthBlocks.add("#diamond_ores");
			earthBlocks.add("#emerald_ores");
			earthBlocks.add("#lapis_ores");
			earthBlocks.add("#redstone_ores");
			earthBlocks.add(Material.CALCITE.name());
			earthBlocks.add(Material.DRIPSTONE_BLOCK.name());
			earthBlocks.add(Material.LARGE_AMETHYST_BUD.name());
			earthBlocks.add(Material.MEDIUM_AMETHYST_BUD.name());
			earthBlocks.add(Material.SMALL_AMETHYST_BUD.name());
			earthBlocks.add(Material.DIRT_PATH.name());
			earthBlocks.add(Material.ROOTED_DIRT.name());

			earthBlocks.add(Material.ANCIENT_DEBRIS.name());
			earthBlocks.add(Material.CLAY.name());
			earthBlocks.add(Material.COARSE_DIRT.name());
			earthBlocks.add(Material.COAL_BLOCK.name());
			earthBlocks.add(Material.COBBLESTONE.name());
			earthBlocks.add(Material.COBBLESTONE_SLAB.name());
			earthBlocks.add(Material.DIRT.name());
			earthBlocks.add(Material.GRASS_BLOCK.name());
			earthBlocks.add(Material.GRAVEL.name());
			earthBlocks.add(Material.MYCELIUM.name());
			earthBlocks.add(Material.PODZOL.name());
			earthBlocks.add(Material.STONE_SLAB.name());

			final List<String> metalBlocks = new ArrayList<>();

			metalBlocks.add("#copper_ores");
			metalBlocks.add("#gold_ores");
			metalBlocks.add("#iron_ores");
			metalBlocks.add(Material.COPPER_BLOCK.name());
			metalBlocks.add(Material.CUT_COPPER.name());
			metalBlocks.add(Material.CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.CUT_COPPER_STAIRS.name());
			metalBlocks.add(Material.EXPOSED_COPPER.name());
			metalBlocks.add(Material.EXPOSED_CUT_COPPER.name());
			metalBlocks.add(Material.EXPOSED_CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.EXPOSED_CUT_COPPER_STAIRS.name());
			metalBlocks.add(Material.OXIDIZED_COPPER.name());
			metalBlocks.add(Material.OXIDIZED_CUT_COPPER.name());
			metalBlocks.add(Material.OXIDIZED_CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.OXIDIZED_CUT_COPPER_STAIRS.name());
			metalBlocks.add(Material.RAW_COPPER_BLOCK.name());
			metalBlocks.add(Material.RAW_GOLD_BLOCK.name());
			metalBlocks.add(Material.RAW_IRON_BLOCK.name());
			metalBlocks.add(Material.WAXED_COPPER_BLOCK.name());
			metalBlocks.add(Material.WAXED_CUT_COPPER.name());
			metalBlocks.add(Material.WAXED_CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.WAXED_CUT_COPPER_STAIRS.name());
			metalBlocks.add(Material.WAXED_EXPOSED_COPPER.name());
			metalBlocks.add(Material.WAXED_EXPOSED_CUT_COPPER.name());
			metalBlocks.add(Material.WAXED_EXPOSED_CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.WAXED_EXPOSED_CUT_COPPER_STAIRS.name());
			metalBlocks.add(Material.WAXED_OXIDIZED_COPPER.name());
			metalBlocks.add(Material.WAXED_OXIDIZED_CUT_COPPER.name());
			metalBlocks.add(Material.WAXED_OXIDIZED_CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.WAXED_OXIDIZED_CUT_COPPER_STAIRS.name());
			metalBlocks.add(Material.WAXED_WEATHERED_COPPER.name());
			metalBlocks.add(Material.WAXED_WEATHERED_CUT_COPPER.name());
			metalBlocks.add(Material.WAXED_WEATHERED_CUT_COPPER_SLAB.name());
			metalBlocks.add(Material.WAXED_WEATHERED_CUT_COPPER_STAIRS.name());

			metalBlocks.add(Material.IRON_CHAIN.name());
			metalBlocks.add(Material.COPPER_CHAIN.name());
			metalBlocks.add(Material.EXPOSED_COPPER_CHAIN.name());
			metalBlocks.add(Material.WEATHERED_COPPER_CHAIN.name());
			metalBlocks.add(Material.OXIDIZED_COPPER_CHAIN.name());
			metalBlocks.add(Material.WAXED_COPPER_CHAIN.name());
			metalBlocks.add(Material.WAXED_EXPOSED_COPPER_CHAIN.name());
			metalBlocks.add(Material.WAXED_WEATHERED_COPPER_CHAIN.name());
			metalBlocks.add(Material.WAXED_OXIDIZED_COPPER_CHAIN.name());
			metalBlocks.add(Material.GILDED_BLACKSTONE.name());
			metalBlocks.add(Material.GOLD_BLOCK.name());
			metalBlocks.add(Material.IRON_BLOCK.name());
			metalBlocks.add(Material.NETHERITE_BLOCK.name());
			metalBlocks.add(Material.NETHER_QUARTZ_ORE.name());
			metalBlocks.add(Material.QUARTZ_BLOCK.name());

			final List<String> sandBlocks = new ArrayList<>();
			sandBlocks.add("#sand");
			sandBlocks.add(Material.RED_SANDSTONE.name());
			sandBlocks.add(Material.RED_SANDSTONE_SLAB.name());
			sandBlocks.add(Material.SANDSTONE.name());
			sandBlocks.add(Material.SANDSTONE_SLAB.name());

			final List<String> iceBlocks = new ArrayList<>();
			iceBlocks.add("#ice");

			/* Dry biomes for FrostBreath */
			final List<String> dryBiomes = new ArrayList<>();
			Biome[] biomes = {
					Biome.DESERT, Biome.BADLANDS, Biome.ERODED_BADLANDS, Biome.WOODED_BADLANDS,
					Biome.SAVANNA, Biome.SAVANNA_PLATEAU, Biome.WINDSWEPT_SAVANNA, Biome.BASALT_DELTAS,
					Biome.CRIMSON_FOREST, Biome.WARPED_FOREST, Biome.NETHER_WASTES, Biome.SOUL_SAND_VALLEY
			};

			for (Biome biome : biomes) {
				dryBiomes.add(((org.bukkit.Keyed) biome).getKey().getKey());
			}

			final List<String> plantBlocks = new ArrayList<>();
			plantBlocks.add("#bee_growables");
			plantBlocks.add("#flowers");
			plantBlocks.add("#leaves");
			plantBlocks.add("#saplings");

			plantBlocks.add(Material.BROWN_MUSHROOM.name());
			plantBlocks.add(Material.BROWN_MUSHROOM_BLOCK.name());
			plantBlocks.add(Material.BAMBOO.name());
			plantBlocks.add(Material.BAMBOO_SAPLING.name());
			plantBlocks.add(Material.CACTUS.name());
			plantBlocks.add(Material.CRIMSON_FUNGUS.name());
			plantBlocks.add(Material.CRIMSON_ROOTS.name());
			plantBlocks.add(Material.FERN.name());
			plantBlocks.add(Material.SHORT_GRASS.name());
			plantBlocks.add(Material.LARGE_FERN.name());
			plantBlocks.add(Material.LILY_PAD.name());
			plantBlocks.add(Material.MELON.name());
			plantBlocks.add(Material.MELON_STEM.name());
			plantBlocks.add(Material.MUSHROOM_STEM.name());
			plantBlocks.add(Material.NETHER_SPROUTS.name());
			plantBlocks.add(Material.PUMPKIN.name());
			plantBlocks.add(Material.PUMPKIN_STEM.name());
			plantBlocks.add(Material.RED_MUSHROOM.name());
			plantBlocks.add(Material.RED_MUSHROOM_BLOCK.name());
			plantBlocks.add(Material.SUGAR_CANE.name());
			plantBlocks.add(Material.TALL_GRASS.name());
			plantBlocks.add(Material.TWISTING_VINES_PLANT.name());
			plantBlocks.add(Material.VINE.name());
			plantBlocks.add(Material.WARPED_FUNGUS.name());
			plantBlocks.add(Material.WARPED_ROOTS.name());
			plantBlocks.add(Material.WEEPING_VINES_PLANT.name());

			plantBlocks.add(Material.BIG_DRIPLEAF.name());
			plantBlocks.add(Material.HANGING_ROOTS.name());
			plantBlocks.add(Material.MOSS_BLOCK.name());
			plantBlocks.add(Material.MOSS_CARPET.name());
			plantBlocks.add(Material.SMALL_DRIPLEAF.name());
			plantBlocks.add(Material.SPORE_BLOSSOM.name());

			// Only upgrade the exact prior stock list. A later owner edit back to that list must stick.
			String plantKey = "Properties.Water.PlantBlocks";
			String plantVersion = "ConfigVersion.PlantSources";
			boolean upgradePlants = config.getInt(plantVersion, 0) < 1;
			boolean previousPlants = upgradePlants && config.getStringList(plantKey).equals(plantBlocks);
			plantBlocks.add(Material.GRASS_BLOCK.name());
			plantBlocks.add("#logs");
			if (previousPlants) config.set(plantKey, plantBlocks);
			if (upgradePlants) config.set(plantVersion, 1);

			final List<String> snowBlocks = new ArrayList<>();
			snowBlocks.add("#snow");

			/*
			final ArrayList<String> waterTransformableBlocks = new ArrayList<>();
			waterTransformableBlocks.add("MUD>DIRT");
			waterTransformableBlocks.add("PACKED_MUD>DIRT");
			waterTransformableBlocks.add("MUDDY_MANGROVE_ROOTS>MANGROVE_ROOTS");
			waterTransformableBlocks.add("WET_SPONGE>SPONGE");
			 */

			config.set("Properties.UpdateChecker", null);
			config.set("ServerOverrides.Properties.UpdateChecker", null);
			config.addDefault("Properties.Statistics", true);
			config.addDefault("Properties.DatabaseCooldowns", true);
			config.addDefault("Properties.BendingBoard", true);
            config.addDefault("Properties.BendingBoardShowRegion", true);
			config.addDefault("Properties.Fire.ParticleColors.FireBlast", "");
			config.addDefault("Properties.BendingPreview", true);
			config.addDefault("Properties.BendingAffectFallingSand.Normal", true);
			config.addDefault("Properties.BendingAffectFallingSand.NormalStrengthMultiplier", 1.0);
			config.addDefault("Properties.BendingAffectFallingSand.TNT", true);
			config.addDefault("Properties.BendingAffectFallingSand.TNTStrengthMultiplier", 1.0);
			config.addDefault("Properties.GlobalCooldown", 500);
			config.addDefault("Properties.PlayerDataUnloadTime", 1000 * 60 * 5);
			config.addDefault("Properties.TogglePassivesWithAllBending", true);
			config.addDefault("Properties.SeaLevel", 62);
			config.addDefault("Properties.ChooseCooldown", 0L);
			config.addDefault("Properties.Elements.ReminderDelaySeconds", 30);
			config.addDefault("Properties.Elements.ReminderIntervalSeconds", 300);
			config.addDefault("Properties.Elements.RemindersPerSession", 3);
			config.addDefault("Properties.MaxPresets", 10);
			config.addDefault("Properties.IgnoreArmorPercentage.Default", 0.5);

			config.addDefault("Properties.HorizontalCollisionPhysics.Enabled", true);
			Reaction.defaults(config);
			config.addDefault("Properties.HorizontalCollisionPhysics.DamageOnBarrierBlock", false);
			config.addDefault("Properties.HorizontalCollisionPhysics.WallDamageMinimumDistance", 5.0);
			config.addDefault("Properties.HorizontalCollisionPhysics.WallDamageCap", 5.0);

			config.addDefault("Properties.RegionProtection.AllowHarmlessAbilities", true);
			config.addDefault("Properties.RegionProtection.RespectWorldGuard", true);
			config.addDefault("Properties.RegionProtection.RespectGriefDefender", true);
			config.addDefault("Properties.RegionProtection.RespectGriefPrevention", true);
			config.addDefault("Properties.RegionProtection.RespectFactions", true);
			config.addDefault("Properties.RegionProtection.RespectTowny", true);
			config.addDefault("Properties.RegionProtection.RespectHuskTowns", true);
			config.addDefault("Properties.RegionProtection.RespectLWC", true);
			config.addDefault("Properties.RegionProtection.RespectLands", true);
			config.addDefault("Properties.RegionProtection.Residence.Flag", "bending");
			config.addDefault("Properties.RegionProtection.Residence.Respect", true);
			config.addDefault("Properties.RegionProtection.Kingdoms.Respect", true);
			config.addDefault("Properties.RegionProtection.Kingdoms.ProtectDuringInvasions", false);
			config.addDefault("Properties.RegionProtection.RespectPlotSquared", true);
			config.addDefault("Properties.RegionProtection.RespectRedProtect", true);
			config.addDefault("Properties.RegionProtection.CacheBlockTime", 5000);

			config.addDefault("Properties.Air.CanBendWithWeapons", false);
			config.addDefault("Properties.Air.Particles", Particle.EFFECT.name());
			config.addDefault("Properties.Air.PlaySound", true);
			config.addDefault("Properties.Air.Sound.Sound", ((org.bukkit.Keyed) Sound.ENTITY_CREEPER_HURT).getKey().getKey());
			config.addDefault("Properties.Air.Sound.Volume", 1);
			config.addDefault("Properties.Air.Sound.Pitch", 2);

			config.addDefault("Properties.Water.DynamicSourcing", true);
			config.addDefault("Properties.Water.FreezePlayerHead", true);
			config.addDefault("Properties.Water.FreezePlayerFeet", true);
			config.addDefault("Properties.Water.CanBendWithWeapons", true);
			config.addDefault("Properties.Water.IceBlocks", iceBlocks);
			config.addDefault(plantKey, plantBlocks);
			config.addDefault("Properties.Water.SnowBlocks", snowBlocks);
			// config.addDefault("Properties.Water.TransformableBlocks", waterTransformableBlocks);
			config.addDefault("Properties.Water.NightFactor", 1.25);
			config.addDefault("Properties.Water.PlaySound", true);
			config.addDefault("Properties.Water.WaterSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_WATER_AMBIENT).getKey().getKey());
			config.addDefault("Properties.Water.WaterSound.Volume", 1);
			config.addDefault("Properties.Water.WaterSound.Pitch", 1);
			config.addDefault("Properties.Water.IceSound.Sound", ((org.bukkit.Keyed) Sound.ITEM_FLINTANDSTEEL_USE).getKey().getKey());
			config.addDefault("Properties.Water.IceSound.Volume", 1);
			config.addDefault("Properties.Water.IceSound.Pitch", 1);
			config.addDefault("Properties.Water.PlantSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_GRASS_STEP).getKey().getKey());
			config.addDefault("Properties.Water.IceSound.Volume", 1);
			config.addDefault("Properties.Water.IceSound.Pitch", 1);
			config.addDefault("Properties.Water.MudSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_MUD_STEP).getKey().getKey());
			config.addDefault("Properties.Water.MudSound.Volume", 1);
			config.addDefault("Properties.Water.MudSound.Pitch", 1);

			config.addDefault("Properties.Earth.DynamicSourcing", true);
			config.addDefault("Properties.Terrain.RecoveryTime", 120000);
			config.addDefault("Properties.Earth.RevertEarthbending", true);
			config.addDefault("Properties.Earth.SafeRevert", true);
			config.addDefault("Properties.Earth.RevertCheckTime", 120000);
			config.addDefault("Properties.Earth.CanBendWithWeapons", true);
			config.addDefault("Properties.Earth.EarthBlocks", earthBlocks);
			config.addDefault("Properties.Earth.MetalBlocks", metalBlocks);
			config.addDefault("Properties.Earth.SandBlocks", sandBlocks);
			config.addDefault("Properties.Earth.MetalPowerFactor", 1.5);
			config.addDefault("Properties.Earth.PlaySound", true);
			config.addDefault("Properties.Earth.EarthSound.Sound", ((org.bukkit.Keyed) Sound.ENTITY_GHAST_SHOOT).getKey().getKey());
			config.addDefault("Properties.Earth.EarthSound.Volume", 1);
			config.addDefault("Properties.Earth.EarthSound.Pitch", 1);
			config.addDefault("Properties.Earth.MetalSound.Sound", ((org.bukkit.Keyed) Sound.ENTITY_IRON_GOLEM_HURT).getKey().getKey());
			config.addDefault("Properties.Earth.MetalSound.Volume", 1);
			config.addDefault("Properties.Earth.MetalSound.Pitch", 1.25);
			config.addDefault("Properties.Earth.SandSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_SAND_BREAK).getKey().getKey());
			config.addDefault("Properties.Earth.SandSound.Volume", 1);
			config.addDefault("Properties.Earth.SandSound.Pitch", 1);
			config.addDefault("Properties.Earth.LavaSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_LAVA_AMBIENT).getKey().getKey());
			config.addDefault("Properties.Earth.LavaSound.Volume", 1);
			config.addDefault("Properties.Earth.LavaSound.Pitch", 1);
			config.addDefault("Properties.Earth.MudSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_MUD_PLACE).getKey().getKey());
			config.addDefault("Properties.Earth.MudSound.Volume", 1);
			config.addDefault("Properties.Earth.MudSound.Pitch", 1);

			config.addDefault("Properties.Fire.CanBendWithWeapons", true);
			config.addDefault("Properties.Fire.DayFactor", 1.25);
			config.addDefault("Properties.Fire.PlaySound", true);
			config.addDefault("Properties.Fire.FireGriefing", false);
			config.addDefault("Properties.Fire.RevertTicks", 12000L);
			config.addDefault("Properties.Fire.FireSound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_FIRE_AMBIENT).getKey().getKey());
			config.addDefault("Properties.Fire.FireSound.Volume", 1);
			config.addDefault("Properties.Fire.FireSound.Pitch", 1);
			config.addDefault("Properties.Fire.CombustionSound.Sound", ((org.bukkit.Keyed) Sound.ENTITY_FIREWORK_ROCKET_BLAST).getKey().getKey());
			config.addDefault("Properties.Fire.CombustionSound.Volume", 1);
			config.addDefault("Properties.Fire.CombustionSound.Pitch", 0);
			config.addDefault("Properties.Fire.LightningSound.Sound", ((org.bukkit.Keyed) Sound.ENTITY_CREEPER_HURT).getKey().getKey());
			config.addDefault("Properties.Fire.LightningSound.Volume", 1);
			config.addDefault("Properties.Fire.LightningSound.Pitch", 0);
			config.addDefault("Properties.Fire.LightningCharge.Sound", ((org.bukkit.Keyed) Sound.BLOCK_BEEHIVE_WORK).getKey().getKey());
			config.addDefault("Properties.Fire.LightningCharge.Volume", 2);
			config.addDefault("Properties.Fire.LightningCharge.Pitch", .5);
			config.addDefault("Properties.Fire.LightningHit.Sound", ((org.bukkit.Keyed) Sound.ENTITY_LIGHTNING_BOLT_THUNDER).getKey().getKey());
			config.addDefault("Properties.Fire.LightningHit.Volume", 1);
			config.addDefault("Properties.Fire.LightningHit.Pitch", 2);
			config.addDefault("Properties.Fire.BlueFire.DamageFactor", 1.1);
			config.addDefault("Properties.Fire.BlueFire.CooldownFactor", .9);
			config.addDefault("Properties.Fire.BlueFire.RangeFactor", 1.2);
			config.addDefault("Properties.Fire.DynamicLight.Enabled", true);
			config.addDefault("Properties.Fire.DynamicLight.Brightness", 13);
			config.addDefault("Properties.Fire.DynamicLight.KeepAlive", 600);

			config.addDefault("Properties.Chi.CanBendWithWeapons", true);

			final ArrayList<String> disabledWorlds = new ArrayList<String>();
			disabledWorlds.add("TestWorld");
			disabledWorlds.add("TestWorld2");
			config.addDefault("Properties.DisabledWorlds", disabledWorlds);

			if (config.contains("Abilities.Avatar.AvatarState.PowerMultiplier")) { //If old values exist from the old config, migrate to the new system
				migrateAvatarState();
			}

			config.addDefault("Abilities.Air.Passive.Factor", 0.3);
			config.addDefault("Abilities.Air.Passive.AirAgility.Enabled", true);
			config.addDefault("Abilities.Air.Passive.AirAgility.JumpPower", 3);
			config.addDefault("Abilities.Air.Passive.AirAgility.SpeedPower", 2);
			config.addDefault("Abilities.Air.Passive.AirSaturation.Enabled", true);
			config.addDefault("Abilities.Air.Passive.GracefulDescent.Enabled", true);

			config.addDefault("Abilities.Air.AirBlast.WallDamageMinimumDistance", 5);
            config.addDefault("Abilities.Air.AirBlast.WallDamage", true);
            config.addDefault("Abilities.Air.AirBlast.WallDamagePerBlock", 1);
            config.addDefault("Abilities.Air.AirBlast.WallDamageCap", 90);
            config.addDefault("Abilities.Air.AirBlast.WallImpactTicks", 40);
            config.addDefault("Abilities.Air.AirBlast.WallDamageBarriers", true);
            config.addDefault("Abilities.Air.AirBlast.Damage", 0);
            config.addDefault("Abilities.Air.AirBlast.Enabled", true);
			config.addDefault("Abilities.Air.AirBlast.Speed", 14);
			config.addDefault("Abilities.Air.AirBlast.Range", 10);
			config.addDefault("Abilities.Air.AirBlast.Radius", 2);
			config.addDefault("Abilities.Air.AirBlast.SelectRange", 12);
			config.addDefault("Abilities.Air.AirBlast.SelectParticles", 1);
			config.addDefault("Abilities.Air.AirBlast.Particles", 2);
			config.addDefault("Abilities.Air.AirBlast.Cooldown", 500);
			config.addDefault("Abilities.Air.AirBlast.Push.Self", 1.6);
			config.addDefault("Abilities.Air.AirBlast.Push.Entities", 1.4);
			config.addDefault("Abilities.Air.AirBlast.CanFlickLevers", true);
			config.addDefault("Abilities.Air.AirBlast.CanOpenDoors", true);
			config.addDefault("Abilities.Air.AirBlast.CanPressButtons", true);
			config.addDefault("Abilities.Air.AirBlast.CanCoolLava", true);
			config.addDefault("Abilities.Air.AirBlast.CoolingTicks", 2400);

			config.addDefault("Abilities.Air.AirBurst.Enabled", true);
			config.addDefault("Abilities.Air.AirBurst.ExpandingWave", true);
			config.addDefault("Abilities.Air.AirBurst.WaveRadius", 8.0);
			config.addDefault("Abilities.Air.AirBurst.ExpansionSpeed", .8);
			config.addDefault("Abilities.Air.AirBurst.FallThreshold", 10);
			config.addDefault("Abilities.Air.AirBurst.PushFactor", 2.8);
			config.addDefault("Abilities.Air.AirBurst.ChargeTime", 1750);
			config.addDefault("Abilities.Air.AirBurst.Damage", 0);
			config.addDefault("Abilities.Air.AirBurst.Cooldown", 0);
			config.addDefault("Abilities.Air.AirBurst.SneakParticles", 10);
			config.addDefault("Abilities.Air.AirBurst.ParticlePercentage", 50);
			config.addDefault("Abilities.Air.AirBurst.AnglePhi", 10);
			config.addDefault("Abilities.Air.AirBurst.AngleTheta", 10);

			config.addDefault("Abilities.Air.AirScooter.Enabled", true);
			config.addDefault("Abilities.Air.AirScooter.ShowSitting", false);
			config.addDefault("Abilities.Air.AirScooter.Speed", 0.9);
			config.addDefault("Abilities.Air.AirScooter.StepLift", 0.25);
			config.addDefault("Abilities.Air.AirScooter.Interval", 100);
			config.addDefault("Abilities.Air.AirScooter.Radius", 1);
			config.addDefault("Abilities.Air.AirScooter.Cooldown", 1000);
			config.addDefault("Abilities.Air.AirScooter.Duration", 0);
			config.addDefault("Abilities.Air.AirScooter.MaxHeightFromGround", 10);

			config.addDefault("Abilities.Air.AirBreath.LaunchPower", 1.4);
            config.addDefault("Abilities.Air.AirBreath.Enabled", true);
			config.addDefault("Abilities.Air.AirBreath.PlayerDamage", 1.0);
			config.addDefault("Abilities.Air.AirBreath.MobDamage", 2.0);
			config.addDefault("Abilities.Air.AirBreath.BeamParticles", 3);
			config.addDefault("Abilities.Air.AirBreath.Cooldown", 1000);
			config.addDefault("Abilities.Air.AirBreath.Duration", 1000);
			config.addDefault("Abilities.Air.AirBreath.Range", 6);
			config.addDefault("Abilities.Air.AirBreath.Radius", 3.0);
			config.addDefault("Abilities.Air.AirBreath.Knockback", 1.5);
			config.addDefault("Abilities.Air.AirBreath.SelfPushFactor", 3.0);
			config.addDefault("Abilities.Air.AirBreath.SelfPushStrength", 0.2);
			config.addDefault("Abilities.Air.AirBreath.GrowTime", 0);
			config.addDefault("Abilities.Air.AirBreath.CanExcavateSuspiciousBlocks", false);
            config.addDefault("Abilities.Air.AirBreath.TempBlockRevertTime", 120000);
            config.addDefault("Abilities.Air.AirBreath.KnockBackFallOffRangeFactor", 0.8);
            config.addDefault("Abilities.Air.AirBreath.KnockBackVerticalLift", 0.04);
            config.addDefault("Abilities.Air.AirBreath.ExitBurstFactor", 0.4);

            config.addDefault("Abilities.Air.AirShield.Enabled", true);
			config.addDefault("Abilities.Air.AirShield.Cooldown", 0);
			config.addDefault("Abilities.Air.AirShield.Duration", 0);
			config.addDefault("Abilities.Air.AirShield.MaxRadius", 7);
			config.addDefault("Abilities.Air.AirShield.InitialRadius", 1);
			config.addDefault("Abilities.Air.AirShield.Streams", 3);
			config.addDefault("Abilities.Air.AirShield.Speed", 8);
			config.addDefault("Abilities.Air.AirShield.ExpansionSpeed", .3);
			config.addDefault("Abilities.Air.AirShield.Push", 0.5);
			config.addDefault("Abilities.Air.AirShield.Particles", 15);
			config.addDefault("Abilities.Air.AirShield.DynamicCooldown", false);

			config.addDefault("Abilities.Air.AirSpout.Enabled", true);
			config.addDefault("Abilities.Air.AirSpout.ControlledHover", true);
			config.addDefault("Abilities.Air.AirSpout.Cooldown", 0);
			config.addDefault("Abilities.Air.AirSpout.Duration", 0);
			config.addDefault("Abilities.Air.AirSpout.Height", 8);
			config.addDefault("Abilities.Air.AirSpout.Interval", 100);

			config.addDefault("Abilities.Air.AirSuction.WallDamageMinimumDistance", 5);
            config.addDefault("Abilities.Air.AirSuction.WallDamage", true);
            config.addDefault("Abilities.Air.AirSuction.WallDamageCap", 90);
            config.addDefault("Abilities.Air.AirSuction.WallDamagePerBlock", 1);
            config.addDefault("Abilities.Air.AirSuction.WallImpactTicks", 40);
            config.addDefault("Abilities.Air.AirSuction.WallDamageBarriers", true);
            config.addDefault("Abilities.Air.AirSuction.Damage", 0);
            config.addDefault("Abilities.Air.AirSuction.Enabled", true);
			config.addDefault("Abilities.Air.AirSuction.SelectParticles", 6);
			config.addDefault("Abilities.Air.AirSuction.CanOpenDoors", true);
			config.addDefault("Abilities.Air.AirSuction.Speed", 16);
			config.addDefault("Abilities.Air.AirSuction.Range", 12);
			config.addDefault("Abilities.Air.AirSuction.SelectRange", 10);
			config.addDefault("Abilities.Air.AirSuction.Radius", 2);
			config.addDefault("Abilities.Air.AirSuction.Push.Self", 1.4);
			config.addDefault("Abilities.Air.AirSuction.Push.Others", 1.2);
			config.addDefault("Abilities.Air.AirSuction.Cooldown", 500);
			config.addDefault("Abilities.Air.AirSuction.Particles", 6);
			config.addDefault("Abilities.Air.AirSuction.SelectParticles", 6);

			config.addDefault("Abilities.Air.AirSwipe.Enabled", true);
			config.addDefault("Abilities.Air.AirSwipe.Damage", 1);
			config.addDefault("Abilities.Air.AirSwipe.Range", 10);
			config.addDefault("Abilities.Air.AirSwipe.Radius", 2);
			config.addDefault("Abilities.Air.AirSwipe.Push", 0.5);
			config.addDefault("Abilities.Air.AirSwipe.Arc", 16);
			config.addDefault("Abilities.Air.AirSwipe.Speed", 25);
			config.addDefault("Abilities.Air.AirSwipe.Cooldown", 1500);
			config.addDefault("Abilities.Air.AirSwipe.ChargeFactor", 7);
			config.addDefault("Abilities.Air.AirSwipe.MaxChargeTime", 3500);
			config.addDefault("Abilities.Air.AirSwipe.Particles", 3);
			config.addDefault("Abilities.Air.AirSwipe.StepSize", 4);

			config.addDefault("Abilities.Air.Flight.Enabled", true);
			config.addDefault("Abilities.Air.Flight.Cooldown", 200);
			config.addDefault("Abilities.Air.Flight.BaseSpeed", 1.1);
			config.addDefault("Abilities.Air.Flight.SpeedLevels", 3);
			config.addDefault("Abilities.Air.Flight.SpeedStep", .35);
			config.addDefault("Abilities.Air.Flight.GlideSpeed", .55);
			config.addDefault("Abilities.Air.Flight.LevitateSpeed", .45);
			config.addDefault("Abilities.Air.Flight.ContactDamage", 2);
			config.addDefault("Abilities.Air.Flight.Duration", 30000);

			config.addDefault("Abilities.Air.Suffocate.Enabled", true);
			config.addDefault("Abilities.Air.Suffocate.InterruptedCooldown", 12000);
			config.addDefault("Abilities.Air.Suffocate.ChargeTime", 500);
			config.addDefault("Abilities.Air.Suffocate.Cooldown", 6500);
			config.addDefault("Abilities.Air.Suffocate.Range", 20);
			config.addDefault("Abilities.Air.Suffocate.Damage", 2);
			config.addDefault("Abilities.Air.Suffocate.DamageInitialDelay", 2);
			config.addDefault("Abilities.Air.Suffocate.DamageInterval", 1);
			config.addDefault("Abilities.Air.Suffocate.SlowPotency", 1);
			config.addDefault("Abilities.Air.Suffocate.SlowDelay", 0.5);
			config.addDefault("Abilities.Air.Suffocate.SlowInterval", 1.25);
			config.addDefault("Abilities.Air.Suffocate.BlindPotentcy", 30);
			config.addDefault("Abilities.Air.Suffocate.BlindDelay", 2);
			config.addDefault("Abilities.Air.Suffocate.BlindInterval", 1.5);
			config.addDefault("Abilities.Air.Suffocate.CanBeUsedOnUndeadMobs", true);
			config.addDefault("Abilities.Air.Suffocate.RequireConstantAim", true);
			config.addDefault("Abilities.Air.Suffocate.RequireConstantAimRadius", 5);
			config.addDefault("Abilities.Air.Suffocate.AnimationRadius", 2.0);
			config.addDefault("Abilities.Air.Suffocate.AnimationParticleAmount", 1);
			config.addDefault("Abilities.Air.Suffocate.AnimationSpeed", 1.0);

			config.addDefault("Abilities.Air.Tornado.Enabled", true);
			config.addDefault("Abilities.Air.Tornado.Cooldown", 0);
			config.addDefault("Abilities.Air.Tornado.Duration", 0);
			config.addDefault("Abilities.Air.Tornado.Radius", 4);
			config.addDefault("Abilities.Air.Tornado.Height", 8);
			config.addDefault("Abilities.Air.Tornado.Range", 13);
			config.addDefault("Abilities.Air.Tornado.Speed", 1);
			config.addDefault("Abilities.Air.Tornado.NpcPushFactor", 1);
			config.addDefault("Abilities.Air.Tornado.PlayerPushFactor", 1.5);

			config.addDefault("Abilities.Air.Twister.Enabled", true);
			config.addDefault("Abilities.Air.Twister.Speed", 1);
			config.addDefault("Abilities.Air.Twister.Range", 26);
			config.addDefault("Abilities.Air.Twister.Height", 3);
			config.addDefault("Abilities.Air.Twister.Radius", 4.5);
			config.addDefault("Abilities.Air.Twister.RemoveDelay", 1200);
			config.addDefault("Abilities.Air.Twister.Cooldown", 4000);
			config.addDefault("Abilities.Air.Twister.DegreesPerParticle", 7);
			config.addDefault("Abilities.Air.Twister.HeightPerParticle", 1.25);
			List<String> twister = List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "Tornado:LEFT_CLICK");
			List<String> twisterLegacy = List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "AirBlast:LEFT_CLICK");
			config.addDefault("Abilities.Air.Twister.AlternateCombination", twisterLegacy);
			config.addDefault("Abilities.Air.Twister.Combination", twister);

			config.addDefault("Abilities.Air.AirStream.Enabled", true);
			config.addDefault("Abilities.Air.AirStream.Speed", 0.9);
			config.addDefault("Abilities.Air.AirStream.Range", 40);
			config.addDefault("Abilities.Air.AirStream.CaptureRadius", 2.8);
			config.addDefault("Abilities.Air.AirStream.EntityCarry.Duration", 6000);
			config.addDefault("Abilities.Air.AirStream.EntityCarry.Height", 14);
			config.addDefault("Abilities.Air.AirStream.Cooldown", 2500);
			config.addDefault("Abilities.Air.AirStream.Combination", Arrays.asList("AirShield:SNEAK_DOWN", "AirSuction:LEFT_CLICK", "AirBlast:LEFT_CLICK"));

			config.addDefault("Abilities.Air.AirSweep.WallDamageCap", 5);
            config.addDefault("Abilities.Air.AirSweep.WallDamageMinimumDistance", 5);
            config.addDefault("Abilities.Air.AirSweep.WallDamageBarriers", false);
            config.addDefault("Abilities.Air.AirSweep.WallDamagePerBlock", 1);
            config.addDefault("Abilities.Air.AirSweep.WallImpactTicks", 600);
            config.addDefault("Abilities.Air.AirSweep.Enabled", true);
			config.addDefault("Abilities.Air.AirSweep.WallDamage", true);
			config.addDefault("Abilities.Air.AirSweep.Speed", 6.0);
			config.addDefault("Abilities.Air.AirSweep.Range", 10);
			config.addDefault("Abilities.Air.AirSweep.Damage", 6);
			config.addDefault("Abilities.Air.AirSweep.Knockback", 1.5);
			config.addDefault("Abilities.Air.AirSweep.Cooldown", 1500);
			config.addDefault("Abilities.Air.AirSweep.Radius", 2);
			config.addDefault("Abilities.Air.AirSweep.Combination", Arrays.asList("AirSwipe:LEFT_CLICK", "AirSwipe:LEFT_CLICK", "AirBurst:SNEAK_DOWN", "AirBurst:LEFT_CLICK"));

			config.addDefault("Abilities.Water.Passive.FastSwim.Enabled", true);
			config.addDefault("Abilities.Water.Passive.FastSwim.Cooldown", 0);
			config.addDefault("Abilities.Water.Passive.FastSwim.Duration", 0);
			config.addDefault("Abilities.Water.Passive.FastSwim.SpeedFactor", 0.95);
			config.addDefault("Abilities.Water.Passive.FastSwim.AllowWaterArms", true);
			config.addDefault("Abilities.Water.Passive.Hydrosink.Enabled", true);

			config.addDefault("Abilities.Water.Bloodbending.MaxTargets", 8);
			config.addDefault("Abilities.Water.Bloodbending.Enabled", true);
			config.addDefault("Abilities.Water.Bloodbending.LaunchHeldTargets", true);
			config.addDefault("Abilities.Water.Bloodbending.CanOnlyBeUsedAtNight", true);
			config.addDefault("Abilities.Water.Bloodbending.CanBeUsedOnUndeadMobs", true);
			config.addDefault("Abilities.Water.Bloodbending.Knockback", 2);
			config.addDefault("Abilities.Water.Bloodbending.Range", 10);
			config.addDefault("Abilities.Water.Bloodbending.Duration", 0);
			config.addDefault("Abilities.Water.Bloodbending.Cooldown", 3000);
			config.addDefault("Abilities.Water.Bloodbending.CanOnlyBeUsedDuringFullMoon", true);
			config.addDefault("Abilities.Water.Bloodbending.CanBloodbendOtherBloodbenders", false);

			List<String> bloodless = new ArrayList<>();
			bloodless.add(EntityType.SKELETON.name());
			bloodless.add(EntityType.IRON_GOLEM.name());
			bloodless.add(EntityType.BLAZE.name());
			bloodless.add(EntityType.MAGMA_CUBE.name());
			bloodless.add(EntityType.SHULKER.name());
			bloodless.add(EntityType.SKELETON_HORSE.name());
			bloodless.add(EntityType.WITHER_SKELETON.name());
			bloodless.add(EntityType.STRAY.name());

			config.addDefault("Abilities.Water.Bloodbending.Bloodless", bloodless);

			config.addDefault("Abilities.Water.HealingWaters.Enabled", true);
			config.addDefault("Abilities.Water.HealingWaters.Cooldown", 1000);
			config.addDefault("Abilities.Water.HealingWaters.Range", 6);
			config.addDefault("Abilities.Water.HealingWaters.Interval", 500);
			config.addDefault("Abilities.Water.HealingWaters.ChargeTime", 300);
			config.addDefault("Abilities.Water.HealingWaters.PotionPotency", 0);
			config.addDefault("Abilities.Water.HealingWaters.Duration", 5000);
			config.addDefault("Abilities.Water.HealingWaters.EnableParticles", true);
			config.addDefault("Abilities.Water.HealingWaters.DynamicLight.Enabled", true);
			config.addDefault("Abilities.Water.HealingWaters.DynamicLight.Brightness", 10);
			config.addDefault("Abilities.Water.HealingWaters.DynamicLight.KeepAlive", 350);

			config.addDefault("Abilities.Water.FrostBreath.Enabled",true);
			config.addDefault("Abilities.Water.FrostBreath.ChargeTime", 1500);
			config.addDefault("Abilities.Water.FrostBreath.BreathDuration", 600);
			config.addDefault("Abilities.Water.FrostBreath.Cooldown",2000);
			config.addDefault("Abilities.Water.FrostBreath.Range",3);
			config.addDefault("Abilities.Water.FrostBreath.Particle.ParticleCount",3);
			config.addDefault("Abilities.Water.FrostBreath.Particle.ParticleExpansion",0.5);
			config.addDefault("Abilities.Water.FrostBreath.FrostEffect.Enabled",true);
			config.addDefault("Abilities.Water.FrostBreath.FrostEffect.Damage",0);
			config.addDefault("Abilities.Water.FrostBreath.Snow.Enabled",true);
			config.addDefault("Abilities.Water.FrostBreath.Snow.IntervalTicks",32);
			config.addDefault("Abilities.Water.FrostBreath.Snow.Lasting", false);
			config.addDefault("Abilities.Water.FrostBreath.SlowTicks", 10);
			config.addDefault("Abilities.Water.FrostBreath.Snow.Bendable",true);
			config.addDefault("Abilities.Water.FrostBreath.Snow.Duration", 120000);
			config.addDefault("Abilities.Water.FrostBreath.Ice.Enabled",true);
			config.addDefault("Abilities.Water.FrostBreath.Ice.HoldTicks", 20);
			config.addDefault("Abilities.Water.FrostBreath.Ice.BreathTimeRequiredToFreeze",0);
			config.addDefault("Abilities.Water.FrostBreath.DisallowedBiomes",dryBiomes);

			config.addDefault("Abilities.Water.IceBlast.Enabled", true);
			config.addDefault("Abilities.Water.IceBlast.Damage", 9);
			config.addDefault("Abilities.Water.IceBlast.Range", 40);
			config.addDefault("Abilities.Water.IceBlast.SelectRange", 16);
			config.addDefault("Abilities.Water.IceBlast.Speed", 1.0);
			config.addDefault("Abilities.Water.IceBlast.Push", 0.1);
			config.addDefault("Abilities.Water.IceBlast.BlockDisplays", true);
			config.addDefault("Abilities.Water.IceBlast.DeflectRange", 3);
			config.addDefault("Abilities.Water.IceBlast.CollisionRadius", 1.5);
			config.addDefault("Abilities.Water.IceBlast.Interval", 50);
			config.addDefault("Abilities.Water.IceBlast.Cooldown", 800);
			config.addDefault("Abilities.Water.IceBlast.SlowCooldown", 5000);
			config.addDefault("Abilities.Water.IceBlast.AllowSnow", true);

			config.addDefault("Abilities.Water.IceSpike.Enabled", true);
			config.addDefault("Abilities.Water.IceSpike.Cooldown", 2000);
			config.addDefault("Abilities.Water.IceSpike.Damage", 2);
			config.addDefault("Abilities.Water.IceSpike.Range", 20);
			config.addDefault("Abilities.Water.IceSpike.Push", 0.7);
			config.addDefault("Abilities.Water.IceSpike.Height", 6);
			config.addDefault("Abilities.Water.IceSpike.Speed", 25);
			config.addDefault("Abilities.Water.IceSpike.SlowCooldown", 5000);
			config.addDefault("Abilities.Water.IceSpike.SlowPotency", 2);
			config.addDefault("Abilities.Water.IceSpike.SlowDuration", 70);
			config.addDefault("Abilities.Water.IceSpike.Field.Damage", 2);
			config.addDefault("Abilities.Water.IceSpike.Field.Radius", 6);
			config.addDefault("Abilities.Water.IceSpike.Field.Knockup", 1);
			config.addDefault("Abilities.Water.IceSpike.Field.Cooldown", 2000);
			config.addDefault("Abilities.Water.IceSpike.Blast.Range", 20);
			config.addDefault("Abilities.Water.IceSpike.Blast.Damage", 1);
			config.addDefault("Abilities.Water.IceSpike.Blast.CollisionRadius", 1.0);
			config.addDefault("Abilities.Water.IceSpike.Blast.DeflectRange", 3);
			config.addDefault("Abilities.Water.IceSpike.Blast.Cooldown", 500);
			config.addDefault("Abilities.Water.IceSpike.Blast.SlowCooldown", 5000);
			config.addDefault("Abilities.Water.IceSpike.Blast.SlowPotency", 2);
			config.addDefault("Abilities.Water.IceSpike.Blast.SlowDuration", 70);
			config.addDefault("Abilities.Water.IceSpike.Blast.Interval", 20);

			config.addDefault("Abilities.Water.OctopusForm.Enabled", true);
			config.addDefault("Abilities.Water.OctopusForm.Range", 10);
			config.addDefault("Abilities.Water.OctopusForm.AttackRange", 2.5);
			config.addDefault("Abilities.Water.OctopusForm.Radius", 3);
			config.addDefault("Abilities.Water.OctopusForm.Damage", 2);
			config.addDefault("Abilities.Water.OctopusForm.Knockback", 1.75);
			config.addDefault("Abilities.Water.OctopusForm.FormDelay", 40);
			config.addDefault("Abilities.Water.OctopusForm.Cooldown", 0);
			config.addDefault("Abilities.Water.OctopusForm.Duration", 0);
			config.addDefault("Abilities.Water.OctopusForm.UsageCooldown", 0);
			config.addDefault("Abilities.Water.OctopusForm.AngleIncrement", 45);

			config.addDefault("Abilities.Water.PhaseChange.Enabled", true);
			config.addDefault("Abilities.Water.PhaseChange.SourceRange", 12);
			config.addDefault("Abilities.Water.PhaseChange.Freeze.Cooldown", 100);
			config.addDefault("Abilities.Water.PhaseChange.Range", 7);
			config.addDefault("Abilities.Water.PhaseChange.Freeze.Radius", 2);
			config.addDefault("Abilities.Water.PhaseChange.Freeze.Depth", 2);
			config.addDefault("Abilities.Water.PhaseChange.Freeze.ControlRadius", 25);
			config.addDefault("Abilities.Water.PhaseChange.Melt.Cooldown", 100);
			config.addDefault("Abilities.Water.PhaseChange.Melt.Speed", 16.0);
			config.addDefault("Abilities.Water.PhaseChange.Melt.Radius", 7);
			config.addDefault("Abilities.Water.PhaseChange.Melt.AllowFlow", true);

			config.addDefault("Abilities.Water.Surge.Enabled", true);
			config.addDefault("Abilities.Water.Surge.Wave.Radius", 3);
			config.addDefault("Abilities.Water.Surge.Wave.Range", 20);
			config.addDefault("Abilities.Water.Surge.Wave.SelectRange", 12);
			config.addDefault("Abilities.Water.Surge.Wave.Knockback", 1);
			config.addDefault("Abilities.Water.Surge.Wave.Knockup", 0.2);
			config.addDefault("Abilities.Water.Surge.Wave.MaxFreezeRadius", 7);
			config.addDefault("Abilities.Water.Surge.Wave.Cooldown", 500);
			config.addDefault("Abilities.Water.Surge.Wave.Interval", 30);
			config.addDefault("Abilities.Water.Surge.Wave.SolidifyLava.Enabled", true);
			config.addDefault("Abilities.Water.Surge.Wave.SolidifyLava.Duration", 120000);
			config.addDefault("Abilities.Water.Surge.Wall.Range", 5);
			config.addDefault("Abilities.Water.Surge.Wall.SelectRange", 5);
			config.addDefault("Abilities.Water.Surge.Wall.Radius", 2);
			config.addDefault("Abilities.Water.Surge.Wall.Cooldown", 0);
			config.addDefault("Abilities.Water.Surge.Wall.Duration", 0);
			config.addDefault("Abilities.Water.Surge.Wall.Interval", 30);
			config.addDefault("Abilities.Water.Surge.Wall.SolidifyLava.Enabled", true);
			config.addDefault("Abilities.Water.Surge.Wall.SolidifyLava.Duration", 120000);
			config.addDefault("Abilities.Water.Surge.Wave.IceRevertTime", 120000);

			config.addDefault("Abilities.Water.Torrent.HitInterval", 1000);
            config.addDefault("Abilities.Water.Torrent.Enabled", true);
			config.addDefault("Abilities.Water.Torrent.Range", 25);
			config.addDefault("Abilities.Water.Torrent.SelectRange", 16);
			config.addDefault("Abilities.Water.Torrent.InitialDamage", 3);
			config.addDefault("Abilities.Water.Torrent.DeflectDamage", 1);
			config.addDefault("Abilities.Water.Torrent.SuccessiveDamage", 1);
			config.addDefault("Abilities.Water.Torrent.MaxLayer", 3);
			config.addDefault("Abilities.Water.Torrent.MaxHits", 2);
			config.addDefault("Abilities.Water.Torrent.Knockback", 1);
			config.addDefault("Abilities.Water.Torrent.Angle", 20);
			config.addDefault("Abilities.Water.Torrent.Radius", 3);
			config.addDefault("Abilities.Water.Torrent.Knockup", 0.2);
			config.addDefault("Abilities.Water.Torrent.Interval", 30);
			config.addDefault("Abilities.Water.Torrent.Cooldown", 0);
			config.addDefault("Abilities.Water.Torrent.ChargeTimeout", 0);
			config.addDefault("Abilities.Water.Torrent.Revert", true);
			config.addDefault("Abilities.Water.Torrent.RevertTime", 120000);
			config.addDefault("Abilities.Water.Torrent.Wave.Radius", 12);
			config.addDefault("Abilities.Water.Torrent.Wave.Knockback", 1.5);
			config.addDefault("Abilities.Water.Torrent.Wave.Height", 1);
			config.addDefault("Abilities.Water.Torrent.Wave.GrowSpeed", 0.5);
			config.addDefault("Abilities.Water.Torrent.Wave.Interval", 30);
			config.addDefault("Abilities.Water.Torrent.Wave.Cooldown", 0);

			config.addDefault("Abilities.Water.Plantbending.RegrowTime", 120000);
			config.addDefault("Abilities.Water.DriedBlocks.Enabled", true);
			config.addDefault("Abilities.Water.DriedBlocks.Particles", true);

			config.addDefault("Abilities.Water.WaterArms.Whip.Cling.Speed", 0.2);
            config.addDefault("Abilities.Water.WaterArms.Enabled", true);
			config.addDefault("Abilities.Water.WaterArms.DisplayBoundMsg", false);

			config.addDefault("Abilities.Water.WaterArms.Arms.InitialLength", 4);
			config.addDefault("Abilities.Water.WaterArms.Arms.SourceGrabRange", 12);
			config.addDefault("Abilities.Water.WaterArms.Arms.MaxAttacks", 10);
			config.addDefault("Abilities.Water.WaterArms.Arms.MaxAlternateUsage", 50);
			config.addDefault("Abilities.Water.WaterArms.Arms.MaxIceShots", 8);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldown", 20000);
			config.addDefault("Abilities.Water.WaterArms.Arms.AllowPlantSource", true);

			config.addDefault("Abilities.Water.WaterArms.Arms.Lightning.Enabled", true);
			config.addDefault("Abilities.Water.WaterArms.Arms.Lightning.Damage", 10.0d);
			config.addDefault("Abilities.Water.WaterArms.Arms.Lightning.KillUser", false);

			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Enabled", false);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Pull", 200);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Punch", 200);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Grapple", 200);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Grab", 200);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Freeze", 200);
			config.addDefault("Abilities.Water.WaterArms.Arms.Cooldowns.UsageCooldown.Spear", 200);

			config.addDefault("Abilities.Water.WaterArms.Whip.MaxLength", 12);
			config.addDefault("Abilities.Water.WaterArms.Whip.MaxLengthWeak", 8);

			config.addDefault("Abilities.Water.WaterArms.Whip.NightAugments.MaxLength.Normal", 16);
			config.addDefault("Abilities.Water.WaterArms.Whip.NightAugments.MaxLength.FullMoon", 20);

			config.addDefault("Abilities.Water.WaterArms.Whip.Pull.Multiplier", 0.15);
			config.addDefault("Abilities.Water.WaterArms.Whip.Speed", 1);
			config.addDefault("Abilities.Water.WaterArms.Whip.Punch.Push", 0.15);

			config.addDefault("Abilities.Water.WaterArms.Whip.Punch.Damage", 0.5);
			config.addDefault("Abilities.Water.WaterArms.Whip.Punch.MaxLength", 8);
			config.addDefault("Abilities.Water.WaterArms.Whip.Punch.NightAugments.MaxLength.Normal", 11);
			config.addDefault("Abilities.Water.WaterArms.Whip.Punch.NightAugments.MaxLength.FullMoon", 13);

			config.addDefault("Abilities.Water.WaterArms.Whip.Grapple.RespectRegions", false);

			config.addDefault("Abilities.Water.WaterArms.Whip.Grab.Duration", 3500);

			config.addDefault("Abilities.Water.WaterArms.Freeze.Range", 20);
			config.addDefault("Abilities.Water.WaterArms.Freeze.Damage", 2);
			config.addDefault("Abilities.Water.WaterArms.Freeze.Speed", 2.0);
			config.addDefault("Abilities.Water.WaterArms.Freeze.HitRadius", 2.5);
			config.addDefault("Abilities.Water.WaterArms.Freeze.SlowDurationTicks", 40);

			config.addDefault("Abilities.Water.WaterArms.Spear.Range", 30);
			config.addDefault("Abilities.Water.WaterArms.Spear.Speed", 2.0);
			config.addDefault("Abilities.Water.WaterArms.Spear.HitRadius", 2.0);
			config.addDefault("Abilities.Water.WaterArms.Spear.Damage", 3);
			config.addDefault("Abilities.Water.WaterArms.Spear.DamageEnabled", true);
			config.addDefault("Abilities.Water.WaterArms.Spear.SphereRadius", 2);
			config.addDefault("Abilities.Water.WaterArms.Spear.Duration", 4500);
			config.addDefault("Abilities.Water.WaterArms.Spear.Length", 18);

			config.addDefault("Abilities.Water.WaterArms.Spear.NightAugments.Range.Normal", 45);
			config.addDefault("Abilities.Water.WaterArms.Spear.NightAugments.Range.FullMoon", 60);
			config.addDefault("Abilities.Water.WaterArms.Spear.NightAugments.Sphere.Normal", 3);
			config.addDefault("Abilities.Water.WaterArms.Spear.NightAugments.Sphere.FullMoon", 6);
			config.addDefault("Abilities.Water.WaterArms.Spear.NightAugments.Duration.Normal", 7000);
			config.addDefault("Abilities.Water.WaterArms.Spear.NightAugments.Duration.FullMoon", 12000);

			config.addDefault("Abilities.Water.WaterBubble.Enabled", true);
			config.addDefault("Abilities.Water.WaterBubble.Cooldown.Shift", 0);
			config.addDefault("Abilities.Water.WaterBubble.Cooldown.Click", 0);
			config.addDefault("Abilities.Water.WaterBubble.Radius", 4.0);
			config.addDefault("Abilities.Water.WaterBubble.Speed", 0.5);
			config.addDefault("Abilities.Water.WaterBubble.ClickDuration", 2000L);
			config.addDefault("Abilities.Water.WaterBubble.MustStartAboveWater", false);

			config.addDefault("Abilities.Water.WaterManipulation.Enabled", true);
			config.addDefault("Abilities.Water.WaterManipulation.Damage", 3.0);
			config.addDefault("Abilities.Water.WaterManipulation.Range", 25);
			config.addDefault("Abilities.Water.WaterManipulation.SelectRange", 16);
			config.addDefault("Abilities.Water.WaterManipulation.CollisionRadius", 1.0);
			config.addDefault("Abilities.Water.WaterManipulation.DeflectRange", 3);
			config.addDefault("Abilities.Water.WaterManipulation.Speed", 35);
			config.addDefault("Abilities.Water.WaterManipulation.Knockback", 0.3);
			config.addDefault("Abilities.Water.WaterManipulation.Cooldown", 1000);

			config.addDefault("Abilities.Water.WaterSpout.Enabled", true);
			config.addDefault("Abilities.Water.WaterSpout.Cooldown", 0);
			config.addDefault("Abilities.Water.WaterSpout.Duration", 0);
			config.addDefault("Abilities.Water.WaterSpout.Height", 7);
			config.addDefault("Abilities.Water.WaterSpout.Interval", 50);
			config.addDefault("Abilities.Water.WaterSpout.BlockSpiral", true);
			config.addDefault("Abilities.Water.WaterSpout.Particles", false);
			config.addDefault("Abilities.Water.WaterSpout.SpoutHop.Enabled", true);
			config.addDefault("Abilities.Water.WaterSpout.SpoutHop.Power", 0.85);
			config.addDefault("Abilities.Water.WaterSpout.SpoutHop.Cooldown", 0);

			config.addDefault("Abilities.Water.WaterSpout.Wave.Particles", false);
			config.addDefault("Abilities.Water.WaterSpout.Wave.Enabled", true);
			config.addDefault("Abilities.Water.WaterSpout.Wave.AllowPlantSource", true);
			config.addDefault("Abilities.Water.WaterSpout.Wave.Radius", 2.0);
			config.addDefault("Abilities.Water.WaterSpout.Wave.WaveRadius", 1.0);
			config.addDefault("Abilities.Water.WaterSpout.Wave.SelectRange", 8);
			config.addDefault("Abilities.Water.WaterSpout.Wave.AnimationSpeed", 1.2);
			config.addDefault("Abilities.Water.WaterSpout.Wave.ChargeTime", 0);
			config.addDefault("Abilities.Water.WaterSpout.Wave.FlightDuration", 1200);
			config.addDefault("Abilities.Water.WaterSpout.Wave.Speed", 2.0);
			config.addDefault("Abilities.Water.WaterSpout.Wave.Cooldown", 0);
			config.addDefault("Abilities.Water.WaterSpout.Wave.TrailRevertTime", 1000);

			config.addDefault("Abilities.Water.IceWave.Enabled", true);
			config.addDefault("Abilities.Water.IceWave.Damage", 3);
			config.addDefault("Abilities.Water.IceWave.Cooldown", 6000);
			config.addDefault("Abilities.Water.IceWave.ThawRadius", 10);
			config.addDefault("Abilities.Water.IceWave.RevertSphere", true);
			config.addDefault("Abilities.Water.IceWave.IceSphereRadius", 2.5);
			config.addDefault("Abilities.Water.IceWave.RevertSphereTime", 30000L);
			config.addDefault("Abilities.Water.IceWave.Combination", Arrays.asList("WaterSpout:SHIFT_UP", "PhaseChange:LEFT_CLICK"));

			config.addDefault("Abilities.Water.IceBullet.Enabled", true);
			config.addDefault("Abilities.Water.IceBullet.SelectRange", 16.0);
			config.addDefault("Abilities.Water.IceBullet.BlockDisplays", true);
			config.addDefault("Abilities.Water.IceBullet.Damage", 2);
			config.addDefault("Abilities.Water.IceBullet.Radius", 2.5);
			config.addDefault("Abilities.Water.IceBullet.Range", 12);
			config.addDefault("Abilities.Water.IceBullet.MaxShots", 30);
			config.addDefault("Abilities.Water.IceBullet.AnimationSpeed", 1);
			config.addDefault("Abilities.Water.IceBullet.ShootTime", 10000);
			config.addDefault("Abilities.Water.IceBullet.Cooldown", 10000);
			config.addDefault("Abilities.Water.IceBullet.ShotCooldown", 500);
			config.addDefault("Abilities.Water.IceBullet.Combination", Arrays.asList("WaterBubble:SNEAK_DOWN", "WaterBubble:SNEAK_UP", "IceBlast:SNEAK_DOWN"));

//			config.addDefault("Abilities.Water.PlantTether.Enabled", true);
//			config.addDefault("Abilities.Water.PlantTether.Cooldown", 15000);
//			config.addDefault("Abilities.Water.PlantTether.Damage", 2);
//			config.addDefault("Abilities.Water.PlantTether.SelectRange", 10);

			config.addDefault("Abilities.Earth.Passive.Duration", 120000);
			config.addDefault("Abilities.Earth.Metal.Passive.FerroControl.Range", 5);
			config.addDefault("Abilities.Earth.Metal.Passive.FerroControl.Cooldown", 200);
			config.addDefault("Abilities.Earth.Passive.DensityShift.Enabled", true);
			config.addDefault("Abilities.Earth.Passive.FerroControl.Enabled", true);

			config.addDefault("Abilities.Earth.Catapult.Enabled", true);
			config.addDefault("Abilities.Earth.Catapult.Cooldown", 800);
			config.addDefault("Abilities.Earth.Catapult.StageTimeMult", 5.0);
			config.addDefault("Abilities.Earth.Catapult.Angle", 140);
			config.addDefault("Abilities.Earth.Catapult.Speed", 1.0);
			config.addDefault("Abilities.Earth.Catapult.TerrainRevert", 120000);
			config.addDefault("Abilities.Earth.Catapult.CancelWithAngle", false);

			config.addDefault("Abilities.Earth.Collapse.Enabled", true);
			config.addDefault("Abilities.Earth.Collapse.SelectRange", 20);
			config.addDefault("Abilities.Earth.Collapse.Radius", 7);
			config.addDefault("Abilities.Earth.Collapse.Speed", 8);
			config.addDefault("Abilities.Earth.Collapse.Duration", 120000);
			config.addDefault("Abilities.Earth.Collapse.Column.Height", 6);
			config.addDefault("Abilities.Earth.Collapse.Column.Cooldown", 500);
			config.addDefault("Abilities.Earth.Collapse.Wall.Height", 2);
			config.addDefault("Abilities.Earth.Collapse.Wall.Cooldown", 500);

			config.addDefault("Abilities.Earth.EarthArmor.Enabled", true);
			config.addDefault("Abilities.Earth.EarthArmor.SelectRange", 5);
			config.addDefault("Abilities.Earth.EarthArmor.GoldHearts", 4);
			config.addDefault("Abilities.Earth.EarthArmor.MetalReduction", .4);
			config.addDefault("Abilities.Earth.EarthArmor.EarthReduction", .2);
			config.addDefault("Abilities.Earth.EarthArmor.WallDuration", 120000);
			config.addDefault("Abilities.Earth.EarthArmor.FormationSpeed", .5);
			config.addDefault("Abilities.Earth.EarthArmor.WallCooldown", 1500);
			config.addDefault("Abilities.Earth.EarthArmor.Cooldown", 7000);
			config.addDefault("Abilities.Earth.EarthArmor.MaxDuration", 20500);

			config.addDefault("Abilities.Earth.EarthBlast.Enabled", true);
			config.addDefault("Abilities.Earth.EarthBlast.HoveringSource", true);
			config.addDefault("Abilities.Earth.EarthBlast.DirectLaunch", true);
			config.addDefault("Abilities.Earth.EarthBlast.MatchWaterSpeed", false);
			config.addDefault("Abilities.Earth.EarthBlast.BlockDisplays", true);
			config.addDefault("Abilities.Earth.EarthBlast.MetalDamageMultiplier", 1.25);
			config.addDefault("Abilities.Earth.EarthBlast.LavaDamageMultiplier", 1.0);
			config.addDefault("Abilities.Earth.EarthBlast.LavaBurnTicks", 40);
			config.addDefault("Abilities.Earth.EarthBlast.CanHitSelf", false);
			config.addDefault("Abilities.Earth.EarthBlast.SelectRange", 10);
			config.addDefault("Abilities.Earth.EarthBlast.Range", 30);
			config.addDefault("Abilities.Earth.EarthBlast.Speed", 5);
			config.addDefault("Abilities.Earth.EarthBlast.Revert", true);
			config.addDefault("Abilities.Earth.EarthBlast.Damage", 3.5);
			config.addDefault("Abilities.Earth.EarthBlast.Push", 0.2);
			config.addDefault("Abilities.Earth.EarthBlast.Cooldown", 500);
			config.addDefault("Abilities.Earth.EarthBlast.DeflectRange", 3);
			config.addDefault("Abilities.Earth.EarthBlast.CollisionRadius", 1);

			config.addDefault("Abilities.Earth.EarthDome.Enabled", true);
			config.addDefault("Abilities.Earth.EarthDome.Cooldown", 1500);
			config.addDefault("Abilities.Earth.EarthDome.Radius", 2);
			config.addDefault("Abilities.Earth.EarthDome.Range", 14);
			config.addDefault("Abilities.Earth.EarthDome.Height", 5);
			config.addDefault("Abilities.Earth.EarthDome.Speed", 10);
			config.addDefault("Abilities.Earth.EarthDome.Duration", 120000);
			config.addDefault("Abilities.Earth.EarthDome.Combination.Self", Arrays.asList("RaiseEarth:RIGHT_CLICK_BLOCK", "Shockwave:RIGHT_CLICK_BLOCK"));
			config.addDefault("Abilities.Earth.EarthDome.Combination.Others", Arrays.asList("RaiseEarth:RIGHT_CLICK_BLOCK", "Shockwave:LEFT_CLICK"));

			config.addDefault("Abilities.Earth.EarthGrab.Enabled", true);
			config.addDefault("Abilities.Earth.EarthGrab.UseMovementTrap", false);
			config.addDefault("Abilities.Earth.EarthGrab.TrapDurationTicks", 24);
			config.addDefault("Abilities.Earth.EarthGrab.SlowTicks", 60);
			config.addDefault("Abilities.Earth.EarthGrab.SelectRange", 7);
			config.addDefault("Abilities.Earth.EarthGrab.DragSpeed", 0.8);
			config.addDefault("Abilities.Earth.EarthGrab.Cooldown", 5000);
			config.addDefault("Abilities.Earth.EarthGrab.Range", 14);
			config.addDefault("Abilities.Earth.EarthGrab.TrapHitInterval", 400);
			config.addDefault("Abilities.Earth.EarthGrab.TrapHP", 3);
			config.addDefault("Abilities.Earth.EarthGrab.DamageThreshold", 4);

			config.addDefault("Abilities.Earth.EarthTunnel.Enabled", true);
			config.addDefault("Abilities.Earth.EarthTunnel.RevertCheckTime", 120000);
			config.addDefault("Abilities.Earth.EarthTunnel.Cooldown", 0);
			config.addDefault("Abilities.Earth.EarthTunnel.MaxRadius", 1);
			config.addDefault("Abilities.Earth.EarthTunnel.Range", 10);
			config.addDefault("Abilities.Earth.EarthTunnel.Radius", 0.25);
			config.addDefault("Abilities.Earth.EarthTunnel.Revert", true);
			config.addDefault("Abilities.Earth.EarthTunnel.DropLootIfNotRevert", false);

			final List<String> earthTunnelIgnored = new ArrayList<>();
			earthTunnelIgnored.add("#coal_ores");
			earthTunnelIgnored.add("#iron_ores");
			earthTunnelIgnored.add("#gold_ores");
			earthTunnelIgnored.add("#copper_ores");
			earthTunnelIgnored.add("#redstone_ores");
			earthTunnelIgnored.add("#lapis_ores");
			earthTunnelIgnored.add("#diamond_ores");
			earthTunnelIgnored.add("#emerald_ores");
			earthTunnelIgnored.add(Material.ANCIENT_DEBRIS.name());
			earthTunnelIgnored.add(Material.GILDED_BLACKSTONE.name());
			earthTunnelIgnored.add(Material.NETHER_QUARTZ_ORE.name());

			config.addDefault("Abilities.Earth.EarthTunnel.IgnoredBlocks", earthTunnelIgnored);

			config.addDefault("Abilities.Earth.EarthTunnel.Interval", 30);
			config.addDefault("Abilities.Earth.EarthTunnel.BlocksPerInterval", 1);
			config.addDefault("Abilities.Earth.EarthTunnel.AimGraceTicks", 6);

			config.addDefault("Abilities.Earth.Extraction.Enabled", true);
			config.addDefault("Abilities.Earth.Extraction.SelectRange", 6);
			config.addDefault("Abilities.Earth.Extraction.Cooldown", 250);
			config.addDefault("Abilities.Earth.Extraction.TripleLootChance", 80);
			config.addDefault("Abilities.Earth.Extraction.DoubleLootChance", 100);
			config.addDefault("Abilities.Earth.Extraction.IronGolem.Drops", 1);
			config.addDefault("Abilities.Earth.Extraction.IronGolem.Damage", 4);

			config.addDefault("Abilities.Earth.LavaFlow.LavaDamage", 4);
            config.addDefault("Abilities.Earth.LavaFlow.Enabled", true);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftCooldown", 10000);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLavaCooldown", 2000);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLandCooldown", 2000);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftCleanupDelay", 120000);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLavaCleanupDelay", 120000);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLandCleanupDelay", 120000);
			config.addDefault("Abilities.Earth.LavaFlow.ClickRange", 10.0);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftRadius", 15.0);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftPlatformRadius", 1.0);
			config.addDefault("Abilities.Earth.LavaFlow.ClickRadius", 3.0);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLavaCreateSpeed", 0.3);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLandCreateSpeed", 0.8);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftFlowSpeed", 0.008);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftRemoveSpeed", 0.7);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLavaStartDelay", 1500);
			config.addDefault("Abilities.Earth.LavaFlow.UpwardFlow", 2);
			config.addDefault("Abilities.Earth.LavaFlow.DownwardFlow", 4);
			config.addDefault("Abilities.Earth.LavaFlow.AllowNaturalFlow", false);
			config.addDefault("Abilities.Earth.LavaFlow.ParticleDensity", 0.01);
			config.addDefault("Abilities.Earth.LavaFlow.RevertMaterial", "COAL_ORE");
			config.addDefault("Abilities.Earth.LavaFlow.ContactDamage", 4);

			config.addDefault("Abilities.Earth.EarthSmash.Enabled", true);
			config.addDefault("Abilities.Earth.EarthSmash.Duration", 300000);
			config.addDefault("Abilities.Earth.EarthSmash.SelectRange", 12);
			config.addDefault("Abilities.Earth.EarthSmash.ChargeTime", 500);
			config.addDefault("Abilities.Earth.EarthSmash.Cooldown", 1000);
			config.addDefault("Abilities.Earth.EarthSmash.MinimumDamage", 2);
			config.addDefault("Abilities.Earth.EarthSmash.MaximumDamage", 5);
			config.addDefault("Abilities.Earth.EarthSmash.Knockback", 1.8);
			config.addDefault("Abilities.Earth.EarthSmash.Knockup", 0.15);
			config.addDefault("Abilities.Earth.EarthSmash.Lift.Knockup", 1.1);
			config.addDefault("Abilities.Earth.EarthSmash.Lift.Range", 3.5);
			config.addDefault("Abilities.Earth.EarthSmash.Flight.Enabled", true);
			config.addDefault("Abilities.Earth.EarthSmash.Flight.Speed", 1.0);
			config.addDefault("Abilities.Earth.EarthSmash.Flight.Duration", 300000);
			config.addDefault("Abilities.Earth.EarthSmash.Flight.AnimationInterval", 0);
			config.addDefault("Abilities.Earth.EarthSmash.Flight.DetectionRadius", 3.5);
			config.addDefault("Abilities.Earth.EarthSmash.Grab.Enabled", true);
			config.addDefault("Abilities.Earth.EarthSmash.Grab.Range", 20);
			config.addDefault("Abilities.Earth.EarthSmash.Grab.DetectionRadius", 1.5);
			config.addDefault("Abilities.Earth.EarthSmash.Shoot.Range", 32);
			config.addDefault("Abilities.Earth.EarthSmash.Shoot.AnimationInterval", 67);
			config.addDefault("Abilities.Earth.EarthSmash.Shoot.CollisionRadius", 2);
			config.addDefault("Abilities.Earth.EarthSmash.RequiredBendableBlocks", 8);
			config.addDefault("Abilities.Earth.EarthSmash.MaxBlocksToPassThrough", 2);
			config.addDefault("Abilities.Earth.EarthSmash.LiftAnimationInterval", 50);

			config.addDefault("Abilities.Earth.MetalClips.Enabled", true);
			config.addDefault("Abilities.Earth.MetalClips.ControlWindupTicks", 6);
			config.addDefault("Abilities.Earth.MetalClips.Damage", 2);
			config.addDefault("Abilities.Earth.MetalClips.Range", 10);
			config.addDefault("Abilities.Earth.MetalClips.Cooldown", 3500);
			config.addDefault("Abilities.Earth.MetalClips.Duration", 3000);
			config.addDefault("Abilities.Earth.MetalClips.Shoot.Cooldown", 600);
			config.addDefault("Abilities.Earth.MetalClips.Shoot.Speed", 0.9);
			config.addDefault("Abilities.Earth.MetalClips.Magnet.Range", 20);
			config.addDefault("Abilities.Earth.MetalClips.Magnet.Speed", 0.6);
			config.addDefault("Abilities.Earth.MetalClips.Magnet.Cooldown", 1000);
			config.addDefault("Abilities.Earth.MetalClips.Crush.Damage", 1);
			config.addDefault("Abilities.Earth.MetalClips.Crush.Cooldown", 2000);
			config.addDefault("Abilities.Earth.MetalClips.ThrowEnabled", true);
			config.addDefault("Abilities.Earth.MetalClips.ClipsRequired", 4);
			config.addDefault("Abilities.Earth.MetalClips.ControlRange", 20);
			config.addDefault("Abilities.Earth.MetalClips.ControlSpeed", .6);
			config.addDefault("Abilities.Earth.MetalClips.ThrowStrength", 1);

			config.addDefault("Abilities.Earth.Push.Enabled", true);

			config.addDefault("Abilities.Earth.RaiseEarth.Enabled", true);
			config.addDefault("Abilities.Earth.RaiseEarth.Speed", 10);
			config.addDefault("Abilities.Earth.RaiseEarth.Duration", 120000);
			config.addDefault("Abilities.Earth.RaiseEarth.Column.SelectRange", 20);
			config.addDefault("Abilities.Earth.RaiseEarth.Column.Height", 8);
			config.addDefault("Abilities.Earth.RaiseEarth.Column.Cooldown", 1000);
			config.addDefault("Abilities.Earth.RaiseEarth.Wall.SelectRange", 20);
			config.addDefault("Abilities.Earth.RaiseEarth.Wall.Height", 4);
			config.addDefault("Abilities.Earth.RaiseEarth.Wall.Width", 4);
			config.addDefault("Abilities.Earth.RaiseEarth.Wall.Cooldown", 1000);

			config.addDefault("Abilities.Earth.Shockwave.Enabled", true);
			config.addDefault("Abilities.Earth.Shockwave.BlockDisplays", true);
			config.addDefault("Abilities.Earth.Shockwave.MoveTerrain", false);
			config.addDefault("Abilities.Earth.Shockwave.FallThreshold", 6);
			config.addDefault("Abilities.Earth.Shockwave.ChargeTime", 800);
			config.addDefault("Abilities.Earth.Shockwave.Cooldown", 800);
			config.addDefault("Abilities.Earth.Shockwave.Damage", 4);
			config.addDefault("Abilities.Earth.Shockwave.Knockback", 0.1);
			config.addDefault("Abilities.Earth.Shockwave.Range", 8);
			config.addDefault("Abilities.Earth.Shockwave.Angle", 15);

			config.addDefault("Abilities.Earth.Tremorsense.Enabled", true);
			config.addDefault("Abilities.Earth.Tremorsense.Listening.Enabled", true);
			config.addDefault("Abilities.Earth.Tremorsense.Listening.Cooldown", 6000);
			config.addDefault("Abilities.Earth.Tremorsense.Listening.Duration", 20);
			config.addDefault("Abilities.Earth.Tremorsense.Listening.Range", 7);
			config.addDefault("Abilities.Earth.Tremorsense.SenseRange", 23);
			config.addDefault("Abilities.Earth.Tremorsense.SenseDurationTicks", 15);
			config.addDefault("Abilities.Earth.Tremorsense.SenseDelayTicks", 0);
			config.addDefault("Abilities.Earth.Tremorsense.BlindMultiplier", 5.0);
			config.addDefault("Abilities.Earth.Tremorsense.SandMultiplier", 0.4);
			config.addDefault("Abilities.Earth.Tremorsense.EarthOnly", false);
			config.addDefault("Abilities.Earth.Tremorsense.SenseWaves", true);
			config.addDefault("Abilities.Earth.Tremorsense.ImprovedWaves", true);
			config.addDefault("Abilities.Earth.Tremorsense.ShockwaveRange", 8.0);
			config.addDefault("Abilities.Earth.Tremorsense.MaxDepth", 10);
			config.addDefault("Abilities.Earth.Tremorsense.Radius", 5);
			config.addDefault("Abilities.Earth.Tremorsense.LightThreshold", 7);
			config.addDefault("Abilities.Earth.Tremorsense.Cooldown", 1000);
			config.addDefault("Abilities.Earth.Tremorsense.StickyRange", 3);

			config.addDefault("Abilities.Earth.EarthPillars.Duration", 120000);
            config.addDefault("Abilities.Earth.EarthPillars.Enabled", true);
			config.addDefault("Abilities.Earth.EarthPillars.BlockDisplays", true);
			config.addDefault("Abilities.Earth.EarthPillars.MoveTerrain", false);
			config.addDefault("Abilities.Earth.EarthPillars.Cooldown", 1500);
			config.addDefault("Abilities.Earth.EarthPillars.Radius", 9);
			config.addDefault("Abilities.Earth.EarthPillars.Knockup", 1);
			config.addDefault("Abilities.Earth.EarthPillars.Damage.Enabled", true);
			config.addDefault("Abilities.Earth.EarthPillars.Damage.Value", 4);
			config.addDefault("Abilities.Earth.EarthPillars.FallThreshold", 6);
			config.addDefault("Abilities.Earth.EarthPillars.Combination", Arrays.asList("Shockwave:SNEAK_DOWN", "Shockwave:SNEAK_UP", "Shockwave:SNEAK_DOWN", "Catapult:SNEAK_UP"));

			config.addDefault("Abilities.Fire.Blaze.Enabled", true);
			config.addDefault("Abilities.Fire.Blaze.Arc", 16);
			config.addDefault("Abilities.Fire.Blaze.ArcStep", 2.0);
			config.addDefault("Abilities.Fire.Blaze.FireDuration", 400);
			config.addDefault("Abilities.Fire.Blaze.Range", 11);
			config.addDefault("Abilities.Fire.Blaze.Speed", 50);
			config.addDefault("Abilities.Fire.Blaze.Cooldown", 500);
			config.addDefault("Abilities.Fire.Blaze.Ring.Range", 7);
			config.addDefault("Abilities.Fire.Blaze.Ring.Angle", 10);
			config.addDefault("Abilities.Fire.Blaze.Ring.Cooldown", 500);

			config.addDefault("Abilities.Fire.Combustion.Enabled", true);
			config.addDefault("Abilities.Fire.Combustion.Cooldown", 2000);
			config.addDefault("Abilities.Fire.Combustion.MinimumCharge", 10);
			config.addDefault("Abilities.Fire.Combustion.ClassicTargeting", true);
			config.addDefault("Abilities.Fire.Combustion.MinimumAimRange", 30);
			config.addDefault("Abilities.Fire.Combustion.MaximumCharge", 50);
			config.addDefault("Abilities.Fire.Combustion.MaximumTurn", 0.05);
			config.addDefault("Abilities.Fire.Combustion.SteeringDuration", 18);
			config.addDefault("Abilities.Fire.Combustion.CurveDelay", 1);
			config.addDefault("Abilities.Fire.Combustion.ForfeitCooldown", 15000);
			config.addDefault("Abilities.Fire.Combustion.ExplodeOnClick", false);
			config.addDefault("Abilities.Fire.Combustion.RingSize", 1.45);
			config.addDefault("Abilities.Fire.Combustion.WaterExtraRadius", 3.5);
			config.addDefault("Abilities.Fire.Combustion.WaterDamage", 3);
			config.addDefault("Abilities.Fire.Combustion.WaterParticles", true);
			config.addDefault("Abilities.Fire.Combustion.FireDuration", 80);
			config.addDefault("Abilities.Fire.Combustion.Push", 0);
			config.addDefault("Abilities.Fire.Combustion.MisfireDamage", 8.5);
			config.addDefault("Abilities.Fire.Combustion.Debris", true);
			config.addDefault("Abilities.Fire.Combustion.RevertTicks", 2400);
			config.addDefault("Abilities.Fire.Combustion.BreakBlocks", true);
			config.addDefault("Abilities.Fire.Combustion.ExplosivePower", 2.0);
			config.addDefault("Abilities.Fire.Combustion.Damage", 8.5);
			config.addDefault("Abilities.Fire.Combustion.Radius", 4);
			config.addDefault("Abilities.Fire.Combustion.Range", 50);
			config.addDefault("Abilities.Fire.Combustion.Speed", 31.36);

			config.addDefault("Abilities.Fire.FireBlast.Enabled", true);
			config.addDefault("Abilities.Fire.FireBlast.Speed", 20);
			config.addDefault("Abilities.Fire.FireBlast.Range", 20);
			config.addDefault("Abilities.Fire.FireBlast.CollisionRadius", 1.0);
			config.addDefault("Abilities.Fire.FireBlast.Knockback", 0.3);
			config.addDefault("Abilities.Fire.FireBlast.Damage", 3);
			config.addDefault("Abilities.Fire.FireBlast.Cooldown", 1500);
			config.addDefault("Abilities.Fire.FireBlast.Dissipate", false);
			config.addDefault("Abilities.Fire.FireBlast.FurnaceHeatTicks", 800);
			config.addDefault("Abilities.Fire.FireBurst.FurnaceHeatTicks", 800);
			config.addDefault("Abilities.Fire.FireBlast.FireTicks", 0);
			config.addDefault("Abilities.Fire.FireBlast.SmokeParticleRadius", 0.3);
			config.addDefault("Abilities.Fire.FireBlast.FlameParticleRadius", 0.275);
			config.addDefault("Abilities.Fire.FireBlast.Charged.Speed", 2);
            config.addDefault("Abilities.Fire.FireBlast.Charged.ChargeTime", 3000);
			config.addDefault("Abilities.Fire.FireBlast.Charged.Cooldown", 2000);
			config.addDefault("Abilities.Fire.FireBlast.Charged.CollisionRadius", 2);
			config.addDefault("Abilities.Fire.FireBlast.Charged.MinimumDamage", 2);
			config.addDefault("Abilities.Fire.FireBlast.Charged.MaximumDamage", 4);
			config.addDefault("Abilities.Fire.FireBlast.Charged.DamageRadius", 4);
			config.addDefault("Abilities.Fire.FireBlast.Charged.DamageBlocks", true);
			config.addDefault("Abilities.Fire.FireBlast.Charged.ExplosionRadius", 1);
			config.addDefault("Abilities.Fire.FireBlast.Charged.Range", 20);
			config.addDefault("Abilities.Fire.FireBlast.Charged.FireTicks", 0);

			config.addDefault("Abilities.Fire.FireBurst.Enabled", true);
			config.addDefault("Abilities.Fire.FireBurst.Damage", 2);
			config.addDefault("Abilities.Fire.FireBurst.Ignite", true);
			config.addDefault("Abilities.Fire.FireBurst.ChargeTime", 3500);
			config.addDefault("Abilities.Fire.FireBurst.Cooldown", 0);
			config.addDefault("Abilities.Fire.FireBurst.Range", 14);
			config.addDefault("Abilities.Fire.FireBurst.AnglePhi", 10);
			config.addDefault("Abilities.Fire.FireBurst.AngleTheta", 10);
			config.addDefault("Abilities.Fire.FireBurst.ParticlesPercentage", 5);

        config.addDefault("Abilities.Global.Passive.WallRun.Enabled", true);
        config.addDefault("Abilities.Global.Passive.WallRun.DurationTicks", 2);
        config.addDefault("Abilities.Global.Passive.WallRun.RecoveryTicks", 16);
        config.addDefault("Abilities.Global.Passive.WallRun.Speed", 1.15);
        config.addDefault("Abilities.Global.Passive.WallRun.Particles", true);
        config.addDefault("Abilities.Global.Passive.WallRun.InvalidBlocks", java.util.List.of("BARRIER"));
        config.addDefault("Abilities.Fire.FireShots.Enabled", true);
        config.addDefault("Abilities.Fire.FireShots.Shots", 5);
        config.addDefault("Abilities.Fire.FireShots.Range", 35.0);
        config.addDefault("Abilities.Fire.FireShots.Damage", 1.5);
        config.addDefault("Abilities.Fire.FireShots.Radius", 0.5);
        config.addDefault("Abilities.Fire.FireShots.FireDurationTicks", 80);
        config.addDefault("Abilities.Fire.FireShots.PreparationTicks", 2400);
        config.addDefault("Abilities.Fire.FireShots.Cooldown", 1400);
        config.addDefault("Abilities.Fire.FireBreath.Enabled", true);
        config.addDefault("Abilities.Fire.FireBreath.Range", 9.0);
        config.addDefault("Abilities.Fire.FireBreath.Damage", 1.0);
        config.addDefault("Abilities.Fire.FireBreath.MobDamage", 2.0);
        config.addDefault("Abilities.Fire.FireBreath.DurationTicks", 40);
        config.addDefault("Abilities.Fire.FireBreath.MeltIntervalTicks", 3);
        config.addDefault("Abilities.Fire.FireBreath.Cooldown", 3000);
        config.addDefault("Abilities.Water.Mend.Enabled", true);
        config.addDefault("Abilities.Water.Mend.ChargeTicks", 120);
        config.addDefault("Abilities.Water.Mend.DurationTicks", 100);
        config.addDefault("Abilities.Water.Mend.Cooldown", 2000);
        config.addDefault("Abilities.Water.Mend.HealingAmplifier", 0);
        config.addDefault("Abilities.Water.Mend.HungerAmplifier", 1);
			config.addDefault("Abilities.Fire.FireSki.Enabled", true);
        config.addDefault("Abilities.Fire.FireSki.Cooldown", 50);
        config.addDefault("Abilities.Fire.FireSki.Duration", 1000);
        config.addDefault("Abilities.Fire.FireSki.Speed", 1.0);
        config.addDefault("Abilities.Fire.FireSki.IgniteEntities", true);
        config.addDefault("Abilities.Fire.FireSki.FireTicks", 60);
        config.addDefault("Abilities.Fire.FireSki.RequiredHeight", 0.6);
        config.addDefault("Abilities.Fire.FireJet.Enabled", true);
			config.addDefault("Abilities.Fire.FireJet.Speed", 0.5);
			config.addDefault("Abilities.Fire.FireJet.Duration", 1200);
			config.addDefault("Abilities.Fire.FireJet.Cooldown", 0);
			config.addDefault("Abilities.Fire.FireJet.ShowGliding", false);

			config.addDefault("Abilities.Fire.FireManipulation.Enabled", false);

			config.addDefault("Abilities.Fire.FireManipulation.Stream.Cooldown", 12000);
			config.addDefault("Abilities.Fire.FireManipulation.Stream.Range", 50);
			config.addDefault("Abilities.Fire.FireManipulation.Stream.Damage", 2);
			config.addDefault("Abilities.Fire.FireManipulation.Stream.Speed", 0.75);
			config.addDefault("Abilities.Fire.FireManipulation.Stream.Particles", 50);

			config.addDefault("Abilities.Fire.FireManipulation.Shield.MinimumDamageTicks", 20);
            config.addDefault("Abilities.Fire.FireManipulation.Shield.FormTicks", 30);
            config.addDefault("Abilities.Fire.FireManipulation.Shield.Cooldown", 6000);
			config.addDefault("Abilities.Fire.FireManipulation.Shield.Range", 4);
			config.addDefault("Abilities.Fire.FireManipulation.Shield.Damage", 1);
			config.addDefault("Abilities.Fire.FireManipulation.Shield.MaxDuration", 5000L);
			config.addDefault("Abilities.Fire.FireManipulation.Shield.Particles", 12);

			config.addDefault("Abilities.Fire.FireShield.Enabled", true);
			config.addDefault("Abilities.Fire.FireShield.Shield.Radius", 3);
			config.addDefault("Abilities.Fire.FireShield.Shield.Duration", 1000);
			config.addDefault("Abilities.Fire.FireShield.Shield.Cooldown", 500);
			config.addDefault("Abilities.Fire.FireShield.Disc.Radius", 2);
			config.addDefault("Abilities.Fire.FireShield.Disc.Duration", 1000);
			config.addDefault("Abilities.Fire.FireShield.Disc.Cooldown", 500);
			config.addDefault("Abilities.Fire.FireShield.Shield.FireTicks", 2);
			config.addDefault("Abilities.Fire.FireShield.Disc.FireTicks", 2);

			config.addDefault("Abilities.Fire.HeatControl.Enabled", true);
			config.addDefault("Abilities.Fire.HeatControl.Cook.Interval", 1000);
			config.addDefault("Abilities.Fire.HeatControl.Extinguish.Cooldown", 5000);
			config.addDefault("Abilities.Fire.HeatControl.Extinguish.Radius", 6);
			config.addDefault("Abilities.Fire.HeatControl.Melt.Range", 15);
			config.addDefault("Abilities.Fire.HeatControl.Melt.Radius", 5);
			config.addDefault("Abilities.Fire.HeatControl.Solidify.MaxRadius", 10);
			config.addDefault("Abilities.Fire.HeatControl.Solidify.Range", 7);
			config.addDefault("Abilities.Fire.HeatControl.Solidify.Revert", true);
			config.addDefault("Abilities.Fire.HeatControl.Solidify.RevertTime", 120000);

			config.addDefault("Abilities.Fire.Illumination.Enabled", true);
			config.addDefault("Abilities.Fire.Illumination.Passive", false);
			config.addDefault("Abilities.Fire.Illumination.Range", 5);
			config.addDefault("Abilities.Fire.Illumination.Cooldown", 500);
			config.addDefault("Abilities.Fire.Illumination.LightThreshold", 12);
			config.addDefault("Abilities.Fire.Illumination.LightLevel", 15);
			config.addDefault("Abilities.Fire.Illumination.Duration", 120000);

			config.addDefault("Abilities.Fire.Lightning.Enabled", true);
			config.addDefault("Abilities.Fire.Lightning.Damage", 10.0);
			config.addDefault("Abilities.Fire.Lightning.Range", 25.0);
			config.addDefault("Abilities.Fire.Lightning.ChargeTime", 2200);
			config.addDefault("Abilities.Fire.Lightning.Cooldown", 7000);
			config.addDefault("Abilities.Fire.Lightning.StunChance", 1.0);
			config.addDefault("Abilities.Fire.Lightning.StunDuration", 20.0);
			config.addDefault("Abilities.Fire.Lightning.MaxArcAngle", 2.0);
			config.addDefault("Abilities.Fire.Lightning.SubArcChance", 0.02);
			config.addDefault("Abilities.Fire.Lightning.ChainArcRange", 4.0);
			config.addDefault("Abilities.Fire.Lightning.ChainArcChance", 1.0);
			config.addDefault("Abilities.Fire.Lightning.MaxChainArcs", 5);
			config.addDefault("Abilities.Fire.Lightning.WaterArcs", 7);
			config.addDefault("Abilities.Fire.Lightning.WaterArcRange", 7.0);
			config.addDefault("Abilities.Fire.Lightning.ConductivityRange", 12.0);
			config.addDefault("Abilities.Fire.Lightning.MaxCopperArcs", 4);
			config.addDefault("Abilities.Fire.Lightning.SelfHitWater", true);
			config.addDefault("Abilities.Fire.Lightning.SelfHitClose", true);
			config.addDefault("Abilities.Fire.Lightning.ArcOnIce", true);
			config.addDefault("Abilities.Fire.Lightning.ArcOnCopper", true);
			config.addDefault("Abilities.Fire.Lightning.AllowOnFireJet", true);
			config.addDefault("Abilities.Fire.Lightning.TransformMobs", true);
			config.addDefault("Abilities.Fire.Lightning.ChargeCreeper", true);
			config.addDefault("Abilities.Fire.Lightning.ChainLightningRods", true);

			config.addDefault("Abilities.Fire.WallOfFire.Enabled", true);
			config.addDefault("Abilities.Fire.WallOfFire.Range", 2);
			config.addDefault("Abilities.Fire.WallOfFire.Height", 1);
			config.addDefault("Abilities.Fire.WallOfFire.Width", 3);
			config.addDefault("Abilities.Fire.WallOfFire.Duration", 900);
			config.addDefault("Abilities.Fire.WallOfFire.Damage", 1);
			config.addDefault("Abilities.Fire.WallOfFire.Cooldown", 2000);
			config.addDefault("Abilities.Fire.WallOfFire.Interval", 100);
			config.addDefault("Abilities.Fire.WallOfFire.DamageInterval", 0);
			config.addDefault("Abilities.Fire.WallOfFire.FireTicks", 1);
			config.addDefault("Abilities.Fire.WallOfFire.MaxAngle", 50);

			config.addDefault("Abilities.Fire.FireKick.Enabled", true);
			config.addDefault("Abilities.Fire.FireKick.Range", 6.0);
			config.addDefault("Abilities.Fire.FireKick.Damage", 4.0);
			config.addDefault("Abilities.Fire.FireKick.Cooldown", 1000);
			config.addDefault("Abilities.Fire.FireKick.Speed", 2);
			config.addDefault("Abilities.Fire.FireKick.Combination", Arrays.asList("FireBlast:LEFT_CLICK", "FireBlast:LEFT_CLICK", "FireBlast:SNEAK_DOWN", "FireBlast:LEFT_CLICK"));

			config.addDefault("Abilities.Fire.FireSpin.Enabled", true);
			config.addDefault("Abilities.Fire.FireSpin.Range", 6);
			config.addDefault("Abilities.Fire.FireSpin.Damage", 4.0);
			config.addDefault("Abilities.Fire.FireSpin.Knockback", 1.5);
			config.addDefault("Abilities.Fire.FireSpin.Cooldown", 1800);
			config.addDefault("Abilities.Fire.FireSpin.Speed", 0.6);
			config.addDefault("Abilities.Fire.FireSpin.Combination", Arrays.asList("FireBlast:LEFT_CLICK", "FireBlast:LEFT_CLICK", "FireShield:LEFT_CLICK", "FireShield:SNEAK_DOWN", "FireShield:SNEAK_UP"));

			config.addDefault("Abilities.Fire.FireWheel.Enabled", true);
			config.addDefault("Abilities.Fire.FireWheel.Range", 30.0);
			config.addDefault("Abilities.Fire.FireWheel.Damage", 6.0);
			config.addDefault("Abilities.Fire.FireWheel.Speed", 0.6);
			config.addDefault("Abilities.Fire.FireWheel.Cooldown", 1000);
			config.addDefault("Abilities.Fire.FireWheel.FireTicks", 6);
			config.addDefault("Abilities.Fire.FireWheel.Height", 2);
			config.addDefault("Abilities.Fire.FireWheel.Combination", Arrays.asList("FireShield:SNEAK_DOWN", "FireShield:RIGHT_CLICK", "FireShield:RIGHT_CLICK", "Blaze:SNEAK_UP"));

			config.addDefault("Abilities.Fire.JetBlast.Enabled", true);
			config.addDefault("Abilities.Fire.JetBlast.Speed", 1.2);
			config.addDefault("Abilities.Fire.JetBlast.Cooldown", 0);
			config.addDefault("Abilities.Fire.JetBlast.Duration", 5000);
			config.addDefault("Abilities.Fire.JetBlast.Combination", Arrays.asList("FireJet:SNEAK_DOWN", "FireJet:SNEAK_UP", "FireJet:SNEAK_DOWN", "FireJet:SNEAK_UP", "FireShield:SNEAK_DOWN", "FireShield:SNEAK_UP", "FireJet:LEFT_CLICK"));

			config.addDefault("Abilities.Fire.JetBlaze.Enabled", true);
			config.addDefault("Abilities.Fire.JetBlaze.Speed", 1.1);
			config.addDefault("Abilities.Fire.JetBlaze.Damage", 3);
			config.addDefault("Abilities.Fire.JetBlaze.Cooldown", 0);
			config.addDefault("Abilities.Fire.JetBlaze.FireTicks", 2.5);
			config.addDefault("Abilities.Fire.JetBlaze.Duration", 5000);
			config.addDefault("Abilities.Fire.JetBlaze.Combination", Arrays.asList("FireJet:SNEAK_DOWN", "FireJet:SNEAK_UP", "FireJet:SNEAK_DOWN", "FireJet:SNEAK_UP", "Blaze:SNEAK_DOWN", "Blaze:SNEAK_UP", "FireJet:LEFT_CLICK"));

			config.addDefault("Abilities.Chi.Passive.Acrobatics.Enabled", true);
			config.addDefault("Abilities.Chi.Passive.Acrobatics.FallReductionFactor", 0.55);
			config.addDefault("Abilities.Chi.Passive.FallReductionFactor", 0.5);
			config.addDefault("Abilities.Chi.Passive.ChiAgility.Enabled", true);
			config.addDefault("Abilities.Chi.Passive.ChiAgility.JumpPower", 1);
			config.addDefault("Abilities.Chi.Passive.ChiAgility.SpeedPower", 1);
			config.addDefault("Abilities.Chi.Passive.ChiSaturation.Enabled", true);
			config.addDefault("Abilities.Chi.Passive.ChiSaturation.ExhaustionFactor", 0.3);
			config.addDefault("Abilities.Chi.Passive.BlockChi.Chance", 25);
			config.addDefault("Abilities.Chi.Passive.BlockChi.Duration", 1000);

			config.addDefault("Abilities.Chi.Immobilize.Enabled", true);
			config.addDefault("Abilities.Chi.Immobilize.ParalyzeDuration", 1500);
			config.addDefault("Abilities.Chi.Immobilize.Cooldown", 10000);
			config.addDefault("Abilities.Chi.Immobilize.Range", 5);
			config.addDefault("Abilities.Chi.Immobilize.Combination", Arrays.asList("QuickStrike:LEFT_CLICK", "SwiftKick:LEFT_CLICK", "QuickStrike:LEFT_CLICK", "QuickStrike:LEFT_CLICK_ENTITY"));

			config.addDefault("Abilities.Chi.AcrobatStance.Enabled", true);
			config.addDefault("Abilities.Chi.AcrobatStance.Cooldown", 0);
			config.addDefault("Abilities.Chi.AcrobatStance.Duration", 0);
			config.addDefault("Abilities.Chi.AcrobatStance.ChiBlockBoost", 1);
			config.addDefault("Abilities.Chi.AcrobatStance.Speed", 2);
			config.addDefault("Abilities.Chi.AcrobatStance.Jump", 3);
			config.addDefault("Abilities.Chi.AcrobatStance.LegacyPotionLevels", false);

			config.addDefault("Abilities.Chi.HighJump.Enabled", true);
			config.addDefault("Abilities.Chi.HighJump.Height", 1.0);
			config.addDefault("Abilities.Chi.HighJump.Cooldown", 2800);
			config.addDefault("Abilities.Chi.HighJump.Particles", true);
			config.addDefault("Abilities.Chi.HighJump.SharedCooldown", true);
			for (String mode : List.of("Jump", "Lunge", "Evade", "AirJump")) {
				String path = "Abilities.Chi.HighJump." + mode;
				config.addDefault(path + ".Enabled", true);
				if (!mode.equals("Jump")) {
					config.addDefault(path + ".Height", 1.0);
					config.addDefault(path + ".Cooldown", 1900);
				}
			}
			config.addDefault("Abilities.Chi.HighJump.Lunge.Distance", 1.0);
			config.addDefault("Abilities.Chi.HighJump.Evade.Distance", 1.0);

			config.addDefault("Abilities.Chi.Paralyze.Enabled", true);
			config.addDefault("Abilities.Chi.Paralyze.Cooldown", 5000);
			config.addDefault("Abilities.Chi.Paralyze.Duration", 1500);

			config.addDefault("Abilities.Chi.RapidPunch.Enabled", true);
			config.addDefault("Abilities.Chi.RapidPunch.Damage", 2);
			config.addDefault("Abilities.Chi.RapidPunch.Cooldown", 2500);
			config.addDefault("Abilities.Chi.RapidPunch.Punches", 4);
			config.addDefault("Abilities.Chi.RapidPunch.Interval", 50);
			config.addDefault("Abilities.Chi.RapidPunch.Range", 3);
			config.addDefault("Abilities.Chi.RapidPunch.ChiChance", 100);
			config.addDefault("Abilities.Chi.RapidPunch.ChiDuration", 800);
			config.addDefault("Abilities.Chi.Paralyze.Range", 3);

			config.addDefault("Abilities.Chi.Smokescreen.Enabled", true);
			config.addDefault("Abilities.Chi.Smokescreen.Cooldown", 25000);
			config.addDefault("Abilities.Chi.Smokescreen.Radius", 4);
			config.addDefault("Abilities.Chi.Smokescreen.Duration", 12);

			config.addDefault("Abilities.Chi.WarriorStance.Enabled", true);
			config.addDefault("Abilities.Chi.WarriorStance.Cooldown", 0);
			config.addDefault("Abilities.Chi.WarriorStance.Duration", 0);
			config.addDefault("Abilities.Chi.WarriorStance.UsePotionEffects", false);
			config.addDefault("Abilities.Chi.WarriorStance.ReferenceBuffsEnabled", false);
			config.addDefault("Abilities.Chi.WarriorStance.DamageMultipliersEnabled", true);
			config.addDefault("Abilities.Chi.WarriorStance.StrengthLevel", 1);
			config.addDefault("Abilities.Chi.WarriorStance.ResistanceLevel", 1);
			config.addDefault("Abilities.Chi.WarriorStance.OutgoingDamageMultiplier", 1.5);
			config.addDefault("Abilities.Chi.WarriorStance.IncomingDamageMultiplier", 1.2);
			config.addDefault("Abilities.Chi.WarriorStance.Strength", 1);
			config.addDefault("Abilities.Chi.WarriorStance.Resistance", -3);

			config.addDefault("Abilities.Chi.QuickStrike.Enabled", true);
			config.addDefault("Abilities.Chi.QuickStrike.Damage", 4);
			config.addDefault("Abilities.Chi.QuickStrike.Cooldown", 500);
			config.addDefault("Abilities.Chi.QuickStrike.ChiBlockChance", 100);
			config.addDefault("Abilities.Chi.QuickStrike.ChiDuration", 800);
			config.addDefault("Abilities.Chi.QuickStrike.Range", 3);

			config.addDefault("Abilities.Chi.SwiftKick.Enabled", true);
			config.addDefault("Abilities.Chi.SwiftKick.Damage", 6);
			config.addDefault("Abilities.Chi.SwiftKick.ChiBlockChance", 100);
			config.addDefault("Abilities.Chi.SwiftKick.ChiDuration", 800);
			config.addDefault("Abilities.Chi.SwiftKick.ExtraKnockback", false);
			config.addDefault("Abilities.Chi.SwiftKick.Range", 3);
			config.addDefault("Abilities.Chi.SwiftKick.Cooldown", 2000);

			config.addDefault("Storage.engine", "sqlite");

			config.addDefault("Storage.MySQL.host", "localhost");
			config.addDefault("Storage.MySQL.port", 3306);
			config.addDefault("Storage.MySQL.pass", "");
			config.addDefault("Storage.MySQL.db", "minecraft");
			config.addDefault("Storage.MySQL.user", "root");
			config.addDefault("Storage.MySQL.properties", "autoReconnect=true");

			config.addDefault("debug", false);
			config.addDefault("Properties.Combo.WindowTicks", 100);
			applyAbilityDefaults(config, List.of("air-avatar-defaults.yml", "earth-chi-defaults.yml", "fire-defaults.yml",
					"water-defaults.yml", "team-combo-defaults.yml"),
					"historical-ability-defaults.yml");
			upgradeTerrainDefaults(config);
			upgradeTechniqueSettings(config);
			upgradeEarthAttacks(config);
			upgradeBundledStock(config, "ConfigVersion.EarthSphere", "Abilities.Earth.EarthSphere.Combination",
					List.of("EarthFold:SNEAK_DOWN", "EarthFold:LEFT_CLICK", "EarthFold:SNEAK_UP", "EarthSurf:SNEAK_DOWN", "EarthSurf:SNEAK_UP"));
			upgradeCombustionSpeed(config);
			if (config.getInt("ConfigVersion.ChargedAttacks", 0) < 1) {
				upgradeStock(config, "Abilities.Fire.Lightning.ChargeTime", 1900, 2200);
				upgradeStock(config, "Abilities.Fire.LightningStream.ChargeTime", 300, 3000);
				upgradeStock(config, "Abilities.Water.FrostBreath.BreathDuration", 2000, 600);
				upgradeStock(config, "Abilities.Water.FrostBreath.SlowTicks", 80, 10);
				config.set("ConfigVersion.ChargedAttacks", 1);
			}
			// A stock primary migration used to leave two Tornado finishes. Repair only that pair once.
			if (config.getInt("ConfigVersion.TwisterDefaults", 0) < 1) {
				if (twister.equals(config.getStringList("Abilities.Air.Twister.Combination"))
						&& twister.equals(config.getStringList("Abilities.Air.Twister.AlternateCombination"))) {
					config.set("Abilities.Air.Twister.AlternateCombination", twisterLegacy);
				}
				config.set("ConfigVersion.TwisterDefaults", 1);
			}

			defaultConfig.save();
		} else if (type == ConfigType.AVATAR_STATE) {
			config = avatarStateConfig.get();

			config.addDefault("AvatarState.Enabled", true);
			config.addDefault("AvatarState.Cooldown", 7200000);
			config.addDefault("AvatarState.Duration", 480000);
			config.addDefault("AvatarState.ScaleCooldownByDuration", false);
			config.addDefault("AvatarState.ReferenceAttributeScaling", true);
			config.addDefault("AvatarState.PlaySound", true);
			config.addDefault("AvatarState.ShowParticles", true);
			config.addDefault("AvatarState.GlowEnabled", false);
			config.addDefault("AvatarState.Sound.Sound", ((org.bukkit.Keyed) Sound.BLOCK_BEACON_ACTIVATE).getKey().getKey());
			config.addDefault("AvatarState.Sound.Volume", 1);
			config.addDefault("AvatarState.Sound.Pitch", 1.5);
			config.addDefault("AvatarState.CanBeChiblocked", false);

			config.addDefault("LowHealth.Enabled", true);
			config.addDefault("LowHealth.Threshold", 4);
			config.addDefault("LowHealth.BoostHealth.Enabled", true);
			config.addDefault("LowHealth.BoostHealth.Amount", 2);
			config.addDefault("LowHealth.BoostHealth.YellowHearts", false);
			config.addDefault("LowHealth.PreventDeath", false);

			//Because the effects are "keys", they are always added back if removed.
			//We also check "Abilities" instead of PotionEffects in case users remove the entire section
			if (!config.contains("Abilities")) {
				config.addDefault("PotionEffects.Regeneration", 4);
				config.addDefault("PotionEffects.Speed", 3);
				config.addDefault("PotionEffects.Resistance", 3);
				config.addDefault("PotionEffects.Fire_Resistance", 3);
			}

			config.addDefault("Abilities._All.Damage", "x2.0");
			config.addDefault("Abilities._All.Cooldown", "x0.5");
			config.addDefault("Abilities._All.ChargeTime", "x0.5");
			config.addDefault("Abilities._All.Duration", "x2.0");
			config.addDefault("Abilities._All.Range", "x2.0");
			config.addDefault("Abilities._All.SelectRange", "x3.0");

			config.addDefault("Abilities.Air._All.Knockback", "x1.5");
			config.addDefault("Abilities.Air._All.Range", "x1.5");
			config.addDefault("Abilities.Air._All.Speed", "x1.2");
			config.addDefault("Abilities.Air._All.Cooldown", "x0.5");
			config.addDefault("Abilities.Air._All.SelectRange", "x3.0");
			config.addDefault("Abilities.Air.AirBlast.Knockback", "x2.5");
			config.addDefault("Abilities.Air.AirBlast.SelfPush", "x2.0");
			config.addDefault("Abilities.Air.AirBlast.Cooldown", 200);
			config.addDefault("Abilities.Air.AirSpout.Height", 40);
			config.addDefault("Abilities.Air.AirSuction.Push", 3.5);
			config.addDefault("Abilities.Air.AirSwipe.Cooldown", 1000);
			config.addDefault("Abilities.Air.AirSwipe.Damage", "x2.0");
			config.addDefault("Abilities.Air.AirSwipe.Knockback", "x2.0");
			config.addDefault("Abilities.Air.AirSwipe.Range", "x1.6");
			config.addDefault("Abilities.Air.AirSwipe.Radius", "x0.5");
			config.addDefault("Abilities.Air.AirBurst.ChargeTime", 1000);
			config.addDefault("Abilities.Air.AirBurst.Damage", 3);
			config.addDefault("Abilities.Air.AirShield.IsToggle", true);
			config.addDefault("Abilities.Air.AirShield.Knockback", 2.5);
			config.addDefault("Abilities.Air.Suffocate.Cooldown", 0);
			config.addDefault("Abilities.Air.Suffocate.ChargeTime", 1000);
			config.addDefault("Abilities.Air.Suffocate.Damage", 3);
			config.addDefault("Abilities.Air.Suffocate.Range", 16);
			config.addDefault("Abilities.Air.AirStream.Range", 60);
			config.addDefault("Abilities.Air.AirStream.EntityCarryHeight", "x1.5");
			config.addDefault("Abilities.Air.AirStream.EntityCarryDuration", 20000);
			config.addDefault("Abilities.Air.AirStream.Cooldown", 0);
			config.addDefault("Abilities.Air.AirSweep.Damage", "x2.0");
			config.addDefault("Abilities.Air.AirSweep.Cooldown", 0);
			config.addDefault("Abilities.Air.AirSweep.Range", 21);
			config.addDefault("Abilities.Air.AirSweep.Knockback", 4);
			config.addDefault("Abilities.Air.Twister.Range", "x1.5");
			config.addDefault("Abilities.Air.Twister.Height", "+6");
			config.addDefault("Abilities.Air.Twister.Cooldown", 0);

			config.addDefault("Abilities.Earth._All.Width", "x4.0");
			config.addDefault("Abilities.Earth._All.Height", "x2.0");
			config.addDefault("Abilities.Earth._All.SelectRange", "x5.0");
			config.addDefault("Abilities.Earth._All.Damage", "x2.0");
			config.addDefault("Abilities.Earth._All.Speed", "x1.5");
			config.addDefault("Abilities.Earth._All.Range", "x1.5");
			config.addDefault("Abilities.Earth.Catapult.MaxDistance", 80);
			config.addDefault("Abilities.Earth.Catapult.Cooldown", 0);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftCooldown", 1500);
			config.addDefault("Abilities.Earth.LavaFlow.ClickLavaCooldown", 1500);
			config.addDefault("Abilities.Earth.LavaFlow.ClickSpeed", "x2.5");
			config.addDefault("Abilities.Earth.LavaFlow.ShiftSpeed", "x2.0");
			config.addDefault("Abilities.Earth.LavaFlow.ClickLavaStartDelay", 500);
			config.addDefault("Abilities.Earth.LavaFlow.ClickRange", "x2.0");
			config.addDefault("Abilities.Earth.LavaFlow.ShiftPlatformRadius", 2);
			config.addDefault("Abilities.Earth.LavaFlow.ClickRadius", 12);
			config.addDefault("Abilities.Earth.LavaFlow.ShiftRadius", 20);
			config.addDefault("Abilities.Earth.MetalClips.Cooldown", 2000);
			config.addDefault("Abilities.Earth.MetalClips.Range", "x3.0");
			config.addDefault("Abilities.Earth.MetalClips.CrushDamage", "x2.5");
			config.addDefault("Abilities.Earth.RaiseEarth.Height", "x2.0");
			config.addDefault("Abilities.Earth.RaiseEarth.Width", "x4.0");
			config.addDefault("Abilities.Earth.RaiseEarth.Speed", "x0.8");
			config.addDefault("Abilities.Earth.Collapse.Height", "x2.0");
			config.addDefault("Abilities.Earth.Collapse.Speed", "x0.8");
			config.addDefault("Abilities.Earth.Collapse.Radius", 15);
			config.addDefault("Abilities.Earth.EarthArmor.Cooldown", 2000);
			config.addDefault("Abilities.Earth.EarthArmor.GoldHearts", 6);
			config.addDefault("Abilities.Earth.EarthBlast.Cooldown", 200);
			config.addDefault("Abilities.Earth.EarthBlast.Damage", "x2.0");
			config.addDefault("Abilities.Earth.EarthGrab.Cooldown", 0);
			config.addDefault("Abilities.Earth.EarthGrab.Height", 6);
			config.addDefault("Abilities.Earth.EarthGrab.Radius", 6);
			config.addDefault("Abilities.Earth.Shockwave.Range", "x1.5");
			config.addDefault("Abilities.Earth.Shockwave.Cooldown", 0);
			config.addDefault("Abilities.Earth.Shockwave.ChargeTime", 500);
			config.addDefault("Abilities.Earth.Shockwave.Damage", 5);
			config.addDefault("Abilities.Earth.Shockwave.Knockback", "x2.0");
			config.addDefault("Abilities.Earth.EarthSmash.SelectRange", 12);
			config.addDefault("Abilities.Earth.EarthSmash.GrabRange", 16);
			config.addDefault("Abilities.Earth.EarthSmash.ChargeTime", 500);
			config.addDefault("Abilities.Earth.EarthSmash.Cooldown", 0);
			config.addDefault("Abilities.Earth.EarthSmash.MinimumDamage", 3);
			config.addDefault("Abilities.Earth.EarthSmash.MaximumDamage", 7);
			config.addDefault("Abilities.Earth.EarthSmash.Knockback", "x1.5");
			config.addDefault("Abilities.Earth.EarthSmash.FlightSpeed", 1.0);
			config.addDefault("Abilities.Earth.EarthSmash.FlightTimer", "+6000");
			config.addDefault("Abilities.Earth.EarthSmash.ShootRange", 45);
			config.addDefault("Abilities.Earth.EarthTunnel.Radius", "x3.0");
			config.addDefault("Abilities.Earth.EarthTunnel.Speed", "x10.0");
			config.addDefault("Abilities.Earth.EarthTunnel.Range", "x2.0");

			config.addDefault("Abilities.Fire._All.Damage", "x2.0");
			config.addDefault("Abilities.Fire._All.Cooldown", "x0.5");
			config.addDefault("Abilities.Fire._All.ChargeTime", "x0.5");
			config.addDefault("Abilities.Fire._All.Duration", "x2.0");
			config.addDefault("Abilities.Fire._All.Range", "x2.0");
			config.addDefault("Abilities.Fire._All.Speed", "x1.5");
			config.addDefault("Abilities.Fire.FireJet.IsToggle", true);
			config.addDefault("Abilities.Fire.Blaze.Arc", "x1.8");
			config.addDefault("Abilities.Fire.FireShield.ShieldRadius", "x3.0");
			config.addDefault("Abilities.Fire.FireShield.DiscRadius", "x3.0");
			config.addDefault("Abilities.Fire.FireShield.ShieldCooldown", 0);
			config.addDefault("Abilities.Fire.FireShield.DiscCooldown", 500);
			config.addDefault("Abilities.Fire.FireShield.ShieldDuration", "x2.5");
			config.addDefault("Abilities.Fire.FireShield.DiscDuration", "x2.5");
			config.addDefault("Abilities.Fire.JetBlast.Cooldown", 0);
			config.addDefault("Abilities.Fire.JetBlast.Speed", "x1.5");
			config.addDefault("Abilities.Fire.JetBlaze.Cooldown", 0);
			config.addDefault("Abilities.Fire.JetBlaze.Speed", "x1.5");
			config.addDefault("Abilities.Fire.Lightning.ChargeTime", 500);
			config.addDefault("Abilities.Fire.Lightning.Damage", "x2.0");
			config.addDefault("Abilities.Fire.Lightning.MaxChainArcs", "x4");
			config.addDefault("Abilities.Fire.Lightning.Cooldown", 0);
			config.addDefault("Abilities.Fire.Lightning.Range", 60);
			config.addDefault("Abilities.Fire.FireBurst.ChargeTime", 100);
			config.addDefault("Abilities.Fire.FireBurst.Damage", "x1.5");
			config.addDefault("Abilities.Fire.FireBurst.Cooldown", 0);
			config.addDefault("Abilities.Fire.FireBlast.ChargeTime", "x0.25");
			config.addDefault("Abilities.Fire.FireBlast.Speed", "x2.0");
			config.addDefault("Abilities.Fire.FireKick.Damage", "x2.0");
			config.addDefault("Abilities.Fire.FireKick.Range", "x2.0");
			config.addDefault("Abilities.Fire.FireSpin.Cooldown", 0);
			config.addDefault("Abilities.Fire.FireSpin.Damage", "x1.8");
			config.addDefault("Abilities.Fire.FireSpin.Range", "x2.0");
			config.addDefault("Abilities.Fire.FireSpin.Knockback", "x1.0");
			config.addDefault("Abilities.Fire.FireWheel.Damage", 6);
			config.addDefault("Abilities.Fire.FireWheel.Range", "x2.5");
			config.addDefault("Abilities.Fire.FireWheel.Height", 3);
			config.addDefault("Abilities.Fire.FireWheel.Speed", "x1.2");
			config.addDefault("Abilities.Fire.FireWheel.FireTicks", 4);
			config.addDefault("Abilities.Fire.WallOfFire.Height", "x1.6");
			config.addDefault("Abilities.Fire.WallOfFire.Width", "x2.5");
			config.addDefault("Abilities.Fire.WallOfFire.Duration", "x1.5");
			config.addDefault("Abilities.Fire.WallOfFire.FireTicks", 2);
			config.addDefault("Abilities.Fire.WallOfFire.Cooldown", "x1.0");

			config.addDefault("Abilities.Water._All.Damage", "x1.5");
			config.addDefault("Abilities.Water._All.Cooldown", "x0.1");
			config.addDefault("Abilities.Water._All.ChargeTime", "x0.5");
			config.addDefault("Abilities.Water._All.Duration", "x2.0");
			config.addDefault("Abilities.Water._All.Range", "x2.0");
			config.addDefault("Abilities.Water._All.SelectRange", "x3.0");
			config.addDefault("Abilities.Water.OctopusForm.AttackRange", 3);
			config.addDefault("Abilities.Water.OctopusForm.Radius", "x2.0");
			config.addDefault("Abilities.Water.OctopusForm.Damage", "x2.0");
			config.addDefault("Abilities.Water.OctopusForm.Knockback", "x3.0");
			config.addDefault("Abilities.Water.Surge.WallRadius", "x2.0");
			config.addDefault("Abilities.Water.Surge.Radius", "x2.0");
			config.addDefault("Abilities.Water.Surge.WallRange", 8);
			config.addDefault("Abilities.Water.Torrent.InitialDamage", 5);
			config.addDefault("Abilities.Water.Torrent.FreezeRadius", "x2.0");
			config.addDefault("Abilities.Water.Torrent.SuccessiveDamage", "x1.5");
			config.addDefault("Abilities.Water.Torrent.MaxHits", "x1.5");
			config.addDefault("Abilities.Water.Torrent.Knockback", "x1.5");
			config.addDefault("Abilities.Water.WaterManipulation.Damage", 5);
			config.addDefault("Abilities.Water.PhaseChange.FreezeRadius", "x3.0");
			config.addDefault("Abilities.Water.PhaseChange.FreezeDepth", 2);
			config.addDefault("Abilities.Water.PhaseChange.MeltCooldown", 500);
			config.addDefault("Abilities.Water.PhaseChange.MeltRadius", "x3.0");
			config.addDefault("Abilities.Water.PhaseChange.MeltSpeed", "x5.0");
			config.addDefault("Abilities.Water.PhaseChange.SelectRange", "x3.0");
			config.addDefault("Abilities.Water.PhaseChange.ControlRadius", "x3.0");
			config.addDefault("Abilities.Water.IceBlast.Damage", 4);
			config.addDefault("Abilities.Water.IceBlast.Range", 45);
			config.addDefault("Abilities.Water.IceBlast.Cooldown", 0);
			config.addDefault("Abilities.Water.IceBullet.Cooldown", 0);
			config.addDefault("Abilities.Water.IceSpike.Damage", "x1.5");
			config.addDefault("Abilities.Water.IceSpike.Range", "x1.5");
			config.addDefault("Abilities.Water.IceSpike.Knockup", "+0.3");
			config.addDefault("Abilities.Water.IceSpike.Height", "+2");
			config.addDefault("Abilities.Water.IceSpike.NumberOfSpikes", "x5.0");
			config.addDefault("Abilities.Water.IceSpike.SlowPotency", 3);
			config.addDefault("Abilities.Water.IceSpike.SlowCooldown", 0);
			config.addDefault("Abilities.Water.IceSpike.Cooldown", 0);
			config.addDefault("Abilities.Water.IceSpike.SlowDuration", 90);
			config.addDefault("Abilities.Water.IceSpike.Radius", "x2.5");
			config.addDefault("Abilities.Water.IceBullet.Damage", 5);
			config.addDefault("Abilities.Water.IceBullet.Range", 45);
			config.addDefault("Abilities.Water.IceBullet.MaxShots", 45);
			config.addDefault("Abilities.Water.IceBullet.ShotCooldown", 100);
			config.addDefault("Abilities.Water.IceBullet.ShootTime", 15000);
			config.addDefault("Abilities.Water.IceWave.Damage", 6);
			config.addDefault("Abilities.Water.IceWave.Cooldown", 0);
			config.addDefault("Abilities.Water.WaterSpout.Height", 40);
			config.addDefault("Abilities.Water.WaterSpout.Cooldown", 0);
			config.addDefault("Abilities.Water.WaterSpout.ChargeTime", 0);
			config.addDefault("Abilities.Water.WaterSpout.FlightDuration", "x2.0");
			config.addDefault("Abilities.Water.WaterBubble.Radius", "x1.5");
			config.addDefault("Abilities.Water.WaterBubble.ClickDuration", "x10.0");
			config.addDefault("Abilities.Water.WaterBubble.Speed", "x1.5");

			applyAbilityDefaults(config, List.of("avatar-defaults.yml"), "historical-avatar-defaults.yml");
			avatarStateConfig.save();
		}

	}

	public static FileConfiguration getConfig() {
		return ConfigManager.defaultConfig.get();
	}


	private static void upgradeCombustionSpeed(FileConfiguration config) {
		String version = "ConfigVersion.CombustionSpeed";
		int previous = config.getInt(version, 0);
		if (previous >= 2) return;
		String path = "Abilities.Fire.Combustion.Speed";
		Object stock = java.util.Objects.requireNonNull(config.getDefaults().get(path), path);
		// Once v1 ran, 50 is an explicit owner choice. Unversioned servers may have either stock value.
		if (previous < 1) upgradeStock(config, path, 50.0, stock);
		upgradeStock(config, path, 42.5, stock);
		config.set(version, 2);
	}

	/** Only migrate the old stock timings once. Later explicit edits, even back to those timings, win. */
	private static void upgradeEarthAttacks(FileConfiguration config) {
		String version = "ConfigVersion.EarthAttacks";
		if (config.getInt(version, 0) >= 1) return;
		upgradeStock(config, "Abilities.Earth.Push.Speed", 1.2, 0.9);
		upgradeStock(config, "Abilities.Earth.MetalClips.Shoot.Speed", 1.2, 0.9);
		upgradeStock(config, "Abilities.Earth.EarthSmash.Shoot.AnimationInterval", 50, 67);
		config.set(version, 1);
	}

	private static void upgradeTerrainDefaults(FileConfiguration config) {
		String version = "ConfigVersion.TerrainRecovery";
		if (config.getInt(version, 0) >= 1) return;
		String speed = "Abilities.Earth.EarthBlast.Speed";
		String match = "Abilities.Earth.EarthBlast.MatchWaterSpeed";
		if (config.getDouble(speed) == 10 && (!config.contains(match, true) || config.getBoolean(match))) {
			config.set(match, false);
			config.set(speed, 5);
		}
		upgradeStock(config, "Properties.Earth.RevertCheckTime", 300000, 120000);
		upgradeStock(config, "Abilities.Air.AirBreath.TempBlockRevertTime", 2000, 120000);
        upgradeStock(config, "Abilities.Air.AirBlast.CoolingTicks", 60, 2400);
        upgradeStock(config, "Abilities.Earth.Passive.Duration", 1500, 120000);
		upgradeStock(config, "Abilities.Earth.EarthFold.Duration", 6000, 120000);
		upgradeStock(config, "Abilities.Earth.RaiseEarth.Duration", 6000, 120000);
		upgradeStock(config, "Abilities.Earth.Collapse.Duration", 6000, 120000);
		upgradeStock(config, "Abilities.Earth.EarthDome.Duration", 6000, 120000);
		upgradeStock(config, "Abilities.Earth.Catapult.TerrainRevert", 300000, 120000);
		upgradeStock(config, "Abilities.Earth.EarthArmor.WallDuration", 3000, 120000);
		upgradeStock(config, "Abilities.Earth.EarthPillars.Duration", 300000, 120000);
		upgradeStock(config, "Abilities.Earth.EarthTunnel.RevertCheckTime", 300000, 120000);
		upgradeStock(config, "Abilities.Earth.LavaFlow.ShiftCleanupDelay", 10000, 120000);
		upgradeStock(config, "Abilities.Earth.LavaFlow.ClickLavaCleanupDelay", 15500, 120000);
		upgradeStock(config, "Abilities.Earth.LavaFlow.ClickLandCleanupDelay", 5000, 120000);
		upgradeStock(config, "Abilities.Water.Plantbending.RegrowTime", 180000, 120000);
		upgradeStock(config, "Abilities.Water.IceBridge.SectionLifetime", 5000, 120000);
		upgradeStock(config, "Abilities.Water.FrostBreath.Snow.Duration", 10000, 120000);
		upgradeStock(config, "Abilities.Water.Surge.Wall.SolidifyLava.Duration", 36000, 120000);
		upgradeStock(config, "Abilities.Water.Surge.Wave.SolidifyLava.Duration", 36000, 120000);
		upgradeStock(config, "Abilities.Water.Surge.Wave.IceRevertTime", 1800, 120000);
		upgradeStock(config, "Abilities.Water.Torrent.RevertTime", 600000, 120000);
		upgradeStock(config, "Abilities.Fire.HeatControl.Melt.RevertTime", 300000, 120000);
		upgradeStock(config, "Abilities.Fire.HeatControl.Solidify.RevertTime", 12000, 120000);
		upgradeStock(config, "Abilities.Water.IceBridge.MaxSections", 16, 256);
		upgradeStock(config, "Abilities.Fire.Combustion.RevertTicks", 400, 2400);
		upgradeStock(config, "Abilities.Water.FrostBreath.Snow.Lasting", true, false);
		config.set(version, 1);
	}

	/** Use the loaded resource as the new value. Each file tracks its own one-time upgrade. */
	private static void upgradeBundledStock(FileConfiguration config, String version, String path, Object previous) {
		if (config.getInt(version, 0) >= 1) return;
		upgradeStock(config, path, previous, java.util.Objects.requireNonNull(config.getDefaults().get(path), path));
		config.set(version, 1);
	}

	private static void upgradeStock(FileConfiguration config, String path, Object previous, Object value) {
		if (!config.contains(path, true)) return;
		Object actual = config.get(path);
		if (previous instanceof Number expected && actual instanceof Number current
				? expected.doubleValue() == current.doubleValue() : previous.equals(actual)) config.set(path, value);
	}

	private static void applyAbilityDefaults(FileConfiguration config, List<String> files, String historical) {
		AbilityDefaultMigration.apply(config, files, historical);
	}

	private static boolean hasChatPlugin() {
		List<String> plugins = Arrays.asList("EssentialsChat", "VentureChat", "LPC", "ChatManager", "ChatControl", "DeluxeChat");

		return Arrays.stream(Bukkit.getPluginManager().getPlugins()).anyMatch(pl -> plugins.contains(pl.getName()));
	}

	private static void migrateAvatarState() {
		FileConfiguration config = ConfigManager.defaultConfig.get();
		FileConfiguration avatarState = ConfigManager.avatarStateConfig.get();

		if (avatarState.getKeys(false).isEmpty()) { //Don't migrate if they have an AvatarState config file already
			return;
		}

		Map<String, String> translations = new HashMap<>();
		translations.put("IsAvatarStateToggle", "IsToggle");
		translations.put("AirBlast.Push.Entities", "AirBlast.Knockback");
		translations.put("AirBlast.Push.Self", "AirBlast.SelfPush");
		translations.put("Push", "Knockback");

		//Migrate potion effects.
		if (config.getBoolean("Abilities.Avatar.AvatarState.PotionEffects.Regeneration.Enabled")) {
			avatarState.set("PotionEffects.Regeneration", config.getInt("Abilities.Avatar.AvatarState.PotionEffects.Regeneration.Power"));
		}
		if (config.getBoolean("Abilities.Avatar.AvatarState.PotionEffects.Speed.Enabled")) {
			avatarState.set("PotionEffects.Speed", config.getInt("Abilities.Avatar.AvatarState.PotionEffects.Speed.Power"));
		}
		if (config.getBoolean("Abilities.Avatar.AvatarState.PotionEffects.DamageResistance.Enabled")) {
			avatarState.set("PotionEffects.Resistance", config.getInt("Abilities.Avatar.AvatarState.PotionEffects.DamageResistance.Power"));
		}
		if (config.getBoolean("Abilities.Avatar.AvatarState.PotionEffects.FireResistance.Enabled")) {
			avatarState.set("PotionEffects.Fire_Resistance", config.getInt("Abilities.Avatar.AvatarState.PotionEffects.FireResistance.Power"));
		}

		//Migrate all other ability keys
		for (String key : config.getConfigurationSection("Abilities.Avatar.AvatarState").getKeys(true)) {
			String newkey = key;

			if (!key.startsWith("PotionEffects") && !key.startsWith("PowerMultiplier")) { //Dont migrate these two keys
				//Go through all translations and check the key doesn't need to be translated to something new
				for (String translation : translations.keySet()) {
					if (key.endsWith(translation)) {
						newkey = key.substring(0, key.length() - translation.length()) + translations.get(translation); //Replace the old part with the new part
						break;
					}
				}

				avatarState.set("Abilities." + newkey, config.get("Abilities.Avatar.AvatarState." + key)); //Migrate all other keys
				continue;
			}

			config.set("Abilities.AvatarState." + key, null); //Remove the old key from the original config

		}

		//Save both configs
		ConfigManager.defaultConfig.save();
		ConfigManager.avatarStateConfig.save();
	}
    // Refresh generated v1.0 help without overwriting server-owner edits or translations.
    // Migrate only the original palette once. Later choices can even restore an old stock color.
    private static void textDefault(FileConfiguration config, String path, String previous, String current) {
        if (config.getInt("ConfigVersion.TextColors") < 1 && config.contains(path, true)
                && previous.equals(config.getString(path))) {
            config.set(path, current);
        }
        config.addDefault(path, current);
    }

    /** Preserve owner tuning. Only retire timing keys whose previous stock value is untouched. */
    private static void upgradeTechniqueSettings(FileConfiguration config) {
        if (config.getInt("ConfigVersion.TechniqueSettings", 0) >= 1) return;
        upgradeStock(config, "Abilities.Air.EchoCast.Charge", 10, null);
        upgradeStock(config, "Abilities.Air.SlipstreamStep.Charge", 5, null);
        upgradeStock(config, "Abilities.Air.SlipstreamStep.Timeout", 20, null);
        upgradeStock(config, "Abilities.Earth.LavaDisc.Formation", 20, 12);
        upgradeStock(config, "Abilities.Earth.LavaDisc.SelectRange", 4, 6);
        upgradeStock(config, "Abilities.Fire.LightningSpan.Range", 9, 12);
        upgradeStock(config, "Abilities.Fire.LightningSpan.Length", 6, 10);
        upgradeStock(config, "Abilities.Fire.LightningSpan.Timeout", 30, 80);
        upgradeStock(config, "Abilities.Fire.LightningSpan.Warning", 14, 8);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Charge", 13, null);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Timeout", 30, null);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Range", 6, 10);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Offset", 2, 1.35);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Speed", 0.4, 0.8);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Damage", 3, 6);
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Burn", 20, 40);
        upgradeStock(config, "Abilities.Water.IceShelf.SelectRange", 6, 10);
        upgradeStock(config, "Abilities.Water.IceShelf.Range", 5, 8);
        upgradeStock(config, "Abilities.Water.IceShelf.Timeout", 40, 120);
        upgradeStock(config, "Abilities.Water.IceShelf.Preview", 8, null);
        upgradeStock(config, "Abilities.Water.VineSwing.Range", 9, 12);
        upgradeStock(config, "Abilities.Water.VineSwing.MinimumRange", 4, 2);
        upgradeStock(config, "Abilities.Water.VineSwing.Charge", 8, null);
        upgradeStock(config, "Abilities.Water.VineSwing.Duration", 30, 50);
        config.set("ConfigVersion.TechniqueSettings", 1);
    }

    private static void updateTechniqueControls(FileConfiguration config) {
        if (config.getInt("ConfigVersion.TechniqueHelp", 0) >= 2) return;
        var defaults = config.getDefaults();
        upgradeStock(config, "Abilities.Air.EchoCast.Description",
                "Send two taps to a surface. Nearby players hear them five ticks apart.", defaults.get("Abilities.Air.EchoCast.Description"));
        upgradeStock(config, "Abilities.Air.EchoCast.Instructions",
                "Hold Sneak on a solid face within 12 blocks for half a second, then release on that face. Cover stops the sound.", defaults.get("Abilities.Air.EchoCast.Instructions"));
        upgradeStock(config, "Abilities.Air.SlipstreamStep.Description",
                "Dodge sideways up to 2.5 blocks. Attacks can still hit you.", defaults.get("Abilities.Air.SlipstreamStep.Description"));
        upgradeStock(config, "Abilities.Air.SlipstreamStep.Instructions",
                "On solid ground, hold Sneak for a quarter second. Hold Left or Right and punch before one second passes.", defaults.get("Abilities.Air.SlipstreamStep.Instructions"));
        upgradeStock(config, "Abilities.Water.IceShelf.Description",
                "Form one ice step on a wall for four seconds. Cracks warn you before it disappears.", defaults.get("Abilities.Water.IceShelf.Description"));
        upgradeStock(config, "Abilities.Water.IceShelf.Instructions",
                "Hold Sneak and punch a water source or ice within 6 blocks. Punch a wall within 5 blocks and keep holding until the step forms.", defaults.get("Abilities.Water.IceShelf.Instructions"));
        upgradeStock(config, "Abilities.Water.VineSwing.Description",
                "Swing from a living plant overhead. The vine goes taut at a fixed length. You still take fall damage.", defaults.get("Abilities.Water.VineSwing.Description"));
        upgradeStock(config, "Abilities.Water.VineSwing.Instructions",
                "Jump past a plant 4 to 9 blocks away and hold Sneak on it. Carry speed into the swing. Release to let go.", defaults.get("Abilities.Water.VineSwing.Instructions"));
        upgradeStock(config, "Abilities.Earth.LavaDisc.Description",
                "Throw a molten disc that briefly turns earth into magma. You can recall it up to three times.", defaults.get("Abilities.Earth.LavaDisc.Description"));
        upgradeStock(config, "Abilities.Earth.LavaDisc.Instructions",
                "Hold Sneak at earth or lava until the disc forms. Release to throw. Hold Sneak to recall and release to rethrow. Cover stops the return flight.", defaults.get("Abilities.Earth.LavaDisc.Instructions"));
        upgradeStock(config, "Abilities.Fire.LightningSpan.Description",
                "A dotted line warns of a single lightning pulse. Only targets on the line when it flashes take damage.", defaults.get("Abilities.Fire.LightningSpan.Description"));
        upgradeStock(config, "Abilities.Fire.LightningSpan.Instructions",
                "Hold Sneak and punch two visible faces within 1.5 seconds. Pick faces within 9 blocks of you, 2 to 6 blocks apart.", defaults.get("Abilities.Fire.LightningSpan.Instructions"));
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Description",
                "Two low fire arcs sweep the flanks. The middle stays safe and each arc stops at cover.", defaults.get("Abilities.Fire.TwinCrescents.Description"));
        upgradeStock(config, "Abilities.Fire.TwinCrescents.Instructions",
                "On solid ground, hold Sneak for 0.65 seconds. Punch before 1.5 seconds to launch both arcs straight ahead.", defaults.get("Abilities.Fire.TwinCrescents.Instructions"));
        config.set("ConfigVersion.TechniqueHelp", 2);
    }

    private static void updateTechniqueHelp(FileConfiguration config) {
        refreshStockHelp(config, "Abilities.Air.AirScooter.Instructions",
                "Sprint, jump and left-click in midair to ride. Look where you want to go. Left-click again or sneak to stop.",
                "Sprint, jump and punch in midair. Steer with your view. Your ride follows stair treads and slabs. Punch again or sneak to stop.");
        refreshStockHelp(config, "Abilities.Air.AirSpout.Instructions",
                "Left click to activate a spout beneath you and hold spacebar to go higher. If you wish to go lower, simply hold sneak. To disable this ability, left click once again.",
                "Punch to raise an air column. Hold Jump to rise or Sneak to descend. The upper ring narrows when a low ceiling stops your rise. Punch again to stop.");
        refreshStockHelp(config, "Abilities.Water.HealingWaters.Description",
                "Channel water to heal yourself or someone else. Keep looking at the person you want to heal.",
                "Start by healing yourself. Punch toward someone to select them. A missed punch keeps your current recipient.");
        refreshStockHelp(config, "Abilities.Water.HealingWaters.Instructions",
                "Aim at a source and hold sneak until the water arrives and your charge finishes. A bottle supplies water on the spot. After a successful draw, hold sneak to draw nearby water again. Punch toward someone to heal them or away to heal yourself.",
                "Hold Sneak on a source or use a bottle. Punch toward a recipient to switch. A brief break in sight or range pauses healing. Start a new cast to heal yourself. After a successful draw, nearby water can supply the next cast.");
        refreshStockHelp(config, "Abilities.Water.WaterBubble.Description",
                "Creates a temporary air pocket that grows around you and follows your movement. Water returns behind you as the pocket moves or shrinks.",
                "An air pocket follows you while active. When it ends, the edges close in around the last spot you held open.");
        refreshStockHelp(config, "Abilities.Water.Passive.FastSwim.Description",
                "Hold sneak underwater to swim forward. If you press again during recovery and keep holding, swimming resumes when ready. Release sneak after a duration limit.",
                "Hold Sneak underwater to swim forward. Look level in deep water to keep your depth. Aim up or down to steer vertically. Hold through recovery to resume, or release after a duration limit.");
        refreshStockHelp(config, "Abilities.Earth.EarthTunnel.Instructions",
                "Punch for a two-by-two burst. Hold sneak to drill and punch repeatedly to accelerate. If you release sneak or look at a block that isn't earthbendable, the ability will cancel.",
                "Punch for a two-by-two burst. Hold Sneak to drill and punch to accelerate. If your aim slips, look back along the tunnel quickly to resume. Release Sneak to stop.");
        refreshStockHelp(config, "Abilities.Earth.MetalClips.Instructions",
                "Left-click to throw an iron ingot. Hold sneak to draw in loose ingots or aim at a wrapped target to move them. Release to throw the target. For Crush, left-click while controlling a fully wrapped target.",
                "Punch to throw iron. Aim at a fully wrapped target and hold Sneak through the warning ring. Keep them in sight. Once control starts, release to throw or punch to crush. Sneak away from a target to collect loose ingots.");
        refreshStockHelp(config, "Abilities.Earth.EarthSurf.Instructions",
                "Sprint on earth and left-click once. You can stop sprinting. Steer with your view and climb ledges up to 1.5 blocks high. Tap sneak to dismount with momentum.",
                "Sprint on earth and punch once. Steer with your view and climb ledges up to 1.5 blocks high. Hold Back to slow down. Release Back to regain speed. Tap Sneak to dismount.");
        refreshStockHelp(config, "Abilities.Earth.Tremorsense.Instructions",
                "Simply left click while on an earthbendable block.",
                "Stand on bendable earth and punch to find pockets below. Foot dust follows grounded targets. Heavy landings can send a pulse.");
        refreshStockHelp(config, "Abilities.Fire.FireBreath.Instructions",
                "Hold sneak to breathe fire. Release sneak to stop.",
                "Hold Sneak to breathe fire. Stand still and aim steadily for a tighter, longer stream. Moving or turning breaks the focus. Release Sneak to stop.");
        refreshStockHelp(config, "Abilities.Fire.Illumination.Instructions",
                "Left-click to toggle a moving light. Leave at least one hand empty; it lights nearby darkness rather than placing a permanent block.",
                "Leave one hand empty. Punch to toggle a moving light. Hold Sneak briefly to dim it, then stand to brighten it again.");
        if (config.getInt("ConfigVersion.TechniqueHelp", 0) >= 1) return;
        var defaults = config.getDefaults();
        upgradeStock(config, "Commands.Help.Elements.Sound",
                "Sound is an Air branch. Charge SonicBlast to disorient an opponent. Browse /b display Sound.", defaults.get("Commands.Help.Elements.Sound"));
        upgradeStock(config, "Abilities.Air.SpiritScout.Instructions",
                "Stand still and hold Sneak until you project. Release Sneak to explore. Tap it again to return.", defaults.get("Abilities.Air.SpiritScout.Instructions"));
        upgradeStock(config, "Abilities.Air.WhistleCall.Instructions",
                "Hold Sneak to whistle. Leave a clear path for the animals.", defaults.get("Abilities.Air.WhistleCall.Instructions"));
        upgradeStock(config, "Abilities.Water.Stream.Instructions",
                "Hold Sneak and punch at water, ice or a bendable plant. Wait for water to reach your hand. Release to send it, turn to steer and hold Sneak to recall it. Releasing early cancels the draw for free.", defaults.get("Abilities.Water.Stream.Instructions"));
        upgradeStock(config, "Abilities.Water.IceClaws.Instructions",
                "Hold Sneak until the claws form. Aim and punch to send all three blades forward.", defaults.get("Abilities.Water.IceClaws.Instructions"));
        upgradeStock(config, "Abilities.Water.PlantWhip.Instructions",
                "Hold Sneak at a plant. Aim and punch to launch, then punch again to arm the trap. Release Sneak to stop the vine. Break the leaves to escape a dome.", defaults.get("Abilities.Water.PlantWhip.Instructions"));
        upgradeStock(config, "Abilities.Earth.SandDome.Instructions",
                "Hold Sneak near sand. Once the dome forms, punch to harden it. Release Sneak to lower it.", defaults.get("Abilities.Earth.SandDome.Instructions"));
        upgradeStock(config, "Abilities.Earth.SandSurge.Description",
                "Lift a line of sand to damage and blind nearby enemies.", defaults.get("Abilities.Earth.SandSurge.Description"));
        upgradeStock(config, "Abilities.Earth.MetalGloves.Instructions",
                "Punch to throw. Hold Sneak before impact to pull. Tap Sneak near an enemy glove to shatter it.", defaults.get("Abilities.Earth.MetalGloves.Instructions"));
        upgradeStock(config, "Abilities.Earth.MetalStrips.Instructions",
                "Punch to wrap a head, chest, legs or loose item. Aim and hold Sneak to draw it there. Hold Sneak and punch an EarthSmash boulder, then release Sneak to shatter it.", defaults.get("Abilities.Earth.MetalStrips.Instructions"));
        upgradeStock(config, "Abilities.Earth.LavaDisc.Instructions",
                "Hold Sneak at earth or lava until the disc forms. Release Sneak to throw. Hold Sneak during flight to recall, then release to throw again.", defaults.get("Abilities.Earth.LavaDisc.Instructions"));
        upgradeStock(config, "Abilities.Earth.Combo.Toss.Description",
                "Fling nearby enemies standing on earth toward your aim. They can take damage when they land.", defaults.get("Abilities.Earth.Combo.Toss.Description"));
        upgradeStock(config, "Abilities.Fire.Combo.TurboJet.Description",
                "Leap a short distance at high speed.", defaults.get("Abilities.Fire.Combo.TurboJet.Description"));
        upgradeStock(config, "Abilities.Fire.Combo.TurboJet.Instructions",
                "Hold Sneak on HeatControl, switch to Jets and release Sneak while looking where you want to go.", defaults.get("Abilities.Fire.Combo.TurboJet.Instructions"));
        config.set("ConfigVersion.TechniqueHelp", 1);
    }

    private static void updateControlHelp(FileConfiguration config) {
        refreshStockHelp(config, "Abilities.Earth.Tremorsense.Instructions",
                "Stand on bendable earth and punch to find pockets below. Foot dust follows grounded targets. Heavy landings can send a pulse.",
                "Punch on bendable earth to find pockets below. To listen for sprinting footsteps, look down at your footing, hold Sneak and punch. Stay still for one second.");
        refreshStockHelp(config, "Abilities.Earth.Collapse.Instructions",
                "Left click an earthbendable block. If there's space under that block, it will be collapsed. Alternatively, you can tap sneak to collapse multiple blocks at a time.",
                "Punch to drop a column. Hold Back and punch to lower it just one block. Tap Sneak to drop a wall.");
        refreshStockHelp(config, "Abilities.Water.Torrent.Instructions",
                "Left-click a source and hold sneak until the water forms a ring around you. One ice block is reusable. Plantbending needs " + WaterSourceVolume.RING_UNITS + " nearby plant blocks. Keep holding sneak, left-click to throw and look to steer. Click again to freeze on impact if you can bend ice. Release sneak with a full ring to send out a wave.",
                "Punch a source and hold Sneak to form a ring. One ice block is reusable. Plants need " + WaterSourceVolume.RING_UNITS + " nearby blocks. Punch to throw and look to steer. Hold Back on that punch for crosshair-only aim. Icebenders can punch again to freeze on impact. Release Sneak with a full ring for a wave.");
        refreshStockHelp(config, "Abilities.Water.Torrent.Instructions",
                "Punch a source and hold Sneak to form a ring. One ice block is reusable. Plants need " + WaterSourceVolume.RING_UNITS + " nearby blocks. Punch to throw and look to steer. Hold Back on that punch for crosshair-only aim. Icebenders can punch again to freeze on impact. Release Sneak with a full ring for a wave.",
                "Punch a source and hold Sneak to form a ring. Use water, one natural ice block, or " + WaterSourceVolume.RING_UNITS + " blocks of bent ice, placed ice or plants. Punch to throw and look to steer. Hold Back on that punch for crosshair-only aim. Icebenders can punch again to freeze on impact. Release Sneak with a full ring for a wave.");
        refreshStockHelp(config, "Abilities.Air.AirBreath.Instructions",
                "Hold sneak to exhale a swirling vortex of air that blows away nearby entities. Aim at the ground or a wall to launch yourself into the air. The breath scatters water on contact and rapidly cools lava.",
                "Hold Sneak to blow nearby targets away. Aim steeply down at solid ground to launch once per breath. The stream scatters water and cools lava.");
    }

    private static void refreshStockHelp(FileConfiguration config, String path, String oldDefault, String newDefault) {
        if (config.contains(path, true) && oldDefault.equals(config.get(path))) {
            config.set(path, newDefault);
        }
        config.addDefault(path, newDefault);
    }

}
