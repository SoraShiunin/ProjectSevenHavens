package checks;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.configuration.ConfigType;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.ability.ElementalAbility;
import org.bukkit.Material;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class OwnerSettingsCheck extends JavaPlugin {
    private static final String SETTING = "Properties.MaxPresets";
    private static final String OVERRIDE = "ServerOverrides." + SETTING;
    private static final int CUSTOM = 23;
    private static final java.util.List<String> CUSTOM_WATER = java.util.List.of("Torrent", "WaterManipulation");
    private static final String SPHERE = "Abilities.Earth.EarthSphere.Combination";
    private static final String SPHERE_HELP = "Abilities.Earth.Combo.EarthSphere.Instructions";
    private static final String SPHERE_VERSION = "ConfigVersion.EarthSphere";
    private static final String COMBUSTION = "Abilities.Fire.Combustion.Speed";
    private static final String SPEED_VERSION = "ConfigVersion.CombustionSpeed";
    private static final List<String> OLD_SPHERE = List.of("EarthFold:SNEAK_DOWN", "EarthFold:LEFT_CLICK",
            "EarthFold:SNEAK_UP", "EarthSurf:SNEAK_DOWN", "EarthSurf:SNEAK_UP");
    private static final String OLD_HELP = "On EarthFold, hold Sneak and punch level earth. Release Sneak and wait for the wall to settle. Switch to EarthSurf and tap Sneak. Sneak again to exit.";

    @Override public void onEnable() {
        Bukkit.getScheduler().runTask(this, () -> {
            try {
                check();
            } catch (Throwable failure) {
                getLogger().log(java.util.logging.Level.SEVERE, "OWNER_SETTINGS FAILED", failure);
            } finally {
                Bukkit.shutdown();
            }
        });
    }

    private void check() throws IOException {
        var bending = Bukkit.getPluginManager().getPlugin("ProjectSevenHavens");
        require(bending != null && bending.isEnabled(), "ProjectSevenHavens enabled");
        var main = new File(bending.getDataFolder(), "config.yml");
        require(main.isFile(), "generated unified config.yml exists");
        var values = YamlConfiguration.loadConfiguration(main);
        require(values.isInt(SETTING), "config.yml contains Properties.MaxPresets");
        require(values.isConfigurationSection("AvatarState"), "avatar config is generated in config.yml");
        require(values.isConfigurationSection("Stamina"), "stamina config is generated in config.yml");
        require(values.isConfigurationSection("Spirits"), "spirits config is generated in config.yml");
        for (String legacy : new String[]{"server-owner.yml", "avatarstate.yml", "stamina.yml", "spirits.yml"}) {
            require(!new File(bending.getDataFolder(), legacy).exists(), "no legacy YAML generated: " + legacy);
        }

        Player op = (Player) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isOp" -> true;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        Path phase = Path.of("owner-phase.txt");
        boolean restarting = Files.exists(phase);
        File presets = new File(bending.getDataFolder(), "presets.yml");
        verifyPresets(presets, restarting);
        String plants = "Properties.Water.PlantBlocks";
        String plantVersion = "ConfigVersion.PlantSources";
        File language = new File(bending.getDataFolder(),"language.yml");
        String fold = "Abilities.Earth.EarthFold.Instructions";
        String stream = "Abilities.Fire.LightningStream.Instructions";
        String blast = "Abilities.Earth.EarthBlast.Instructions";
        String surf = "Abilities.Earth.EarthSurf.Instructions";
        String shared = "Abilities.Earth.EarthBlast.MatchWaterSpeed";
        String speed = "Abilities.Earth.EarthBlast.Speed";
        var text = YamlConfiguration.loadConfiguration(language);
        String controls = text.getString(SPHERE_HELP, "");
        require(controls.contains("bendable earth") && controls.contains("EarthSurf")
                && controls.contains("EarthArmor") && !controls.contains("EarthFold"), "stock EarthSphere controls");
        verifySphereAndSpeed(values, text, List.of("EarthSurf:SNEAK_DOWN", "EarthArmor:SNEAK_UP"),
                controls, 31.36, restarting ? "upgraded" : "fresh");
        require(!values.contains("Properties.UpdateChecker") && !values.contains("ServerOverrides.Properties.UpdateChecker")
                && !text.contains("Commands.Check"), "retired settings in " + (restarting ? "upgraded" : "new") + " files");
        String hydro = "Abilities.Water.Passive.HydroSink.Enabled";
        String legacyHydro = "Abilities.Water.Passive.Hydrosink.Enabled";
        String plantSound = "Properties.Water.PlantSound.";
        if (!restarting) {
            require(values.getBoolean(hydro) && !values.contains(legacyHydro)
                    && CoreAbility.getAbility("HydroSink") != null && CoreAbility.getAbility("HydroSink").isEnabled(),
                    "fresh HydroSink is enabled under its registered name");
            require(values.getDouble(plantSound + "Volume") == 1 && values.getDouble(plantSound + "Pitch") == 1
                    && values.getDouble("Properties.Water.IceSound.Volume") == 1
                    && values.getDouble("Properties.Water.IceSound.Pitch") == 1,
                    "fresh plant and ice sounds have independent volume and pitch");
            require(GeneralMethods.getMaxPresets(op) == values.getInt(SETTING), "fresh runtime cap agrees with generated config");
            require(values.getInt(SETTING) != CUSTOM, "sentinel override differs from generated value");
            require(values.getInt("ConfigVersion.StaminaDefaults") == 1, "stamina schema generated");
            require(values.getBoolean("Abilities.Earth.EarthBlast.DirectLaunch")
                    && !values.getBoolean(shared) && values.getInt(speed)==5 && values.getInt("Abilities.Water.WaterManipulation.Speed")==20
                    && values.getBoolean("Properties.Earth.DynamicSourcing") && values.getBoolean("Properties.Water.DynamicSourcing")
                    && values.getInt("Abilities.Fire.LightningStream.ChargeTime")==3000
                    && values.getInt("Abilities.Fire.Lightning.ChargeTime")==2200
                    && values.getInt("Abilities.Water.FrostBreath.ChargeTime")==1500
                    && values.getInt("Abilities.Water.FrostBreath.Ice.HoldTicks")==20
                    && values.getDouble("Stamina.Abilities.Bloodbending.AddTarget")==120
                    && values.getDouble("Stamina.Abilities.Bloodbending.PerSecond")==80
                    && values.getInt("Abilities.Fire.Backdraft.ChargeTime")==250, "cast controls and timings");
            require(text.getString(fold,"").contains("Hold sneak and left-click") &&
                    text.getString(stream,"").contains("left-click to start")
                    && text.getString(blast,"").contains("full block") && text.getString(surf,"").contains("1.5 blocks") && text.getString(surf,"").contains("Sprint on earth"),
                    "fresh controls");
            require(values.getInt("ConfigVersion.TwisterDefaults") == 1
                    && values.getStringList("Abilities.Air.Twister.Combination").equals(java.util.List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "Tornado:LEFT_CLICK"))
                    && values.getStringList("Abilities.Air.Twister.AlternateCombination").equals(java.util.List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "AirBlast:LEFT_CLICK")),
                    "fresh Twister primary and alternate recipes");
            require(values.getDouble("Stamina.Abilities.LightForm.Activation") == 32, "LightForm stock activation");
            for (String link : java.util.List.of("SpiritTether", "DarkTether", "LightTether", "PrimalLightTether", "PrimalDarkTether")) {
                String key = "Stamina.Abilities." + link + ".";
                boolean areaDark = link.equals("PrimalDarkTether");
                require(values.getDouble(key + "Activation") == (areaDark ? 80 : 60)
                        && values.getDouble(key + "PerSecond") == (areaDark ? 4 : 3), link + " launch and maintenance");
            }
            require(values.getDouble("Stamina.Abilities.SelfScale.Synergize") == 20, "SelfScale stock upkeep");
            require(values.getInt("Properties.Elements.RemindersPerSession") == 3, "element reminder budget");
            require(values.getBoolean("Abilities.Earth.Tremorsense.SenseWaves"), "Tremorsense waves");
            require(values.getLong("Abilities.Earth.RaiseEarth.Duration") == 120000
                    && values.getLong("Abilities.Earth.EarthDome.Duration") == 120000
                    && values.getLong("Abilities.Earth.Collapse.Duration") == 120000, "column recovery delay");
            require(values.getLong("Properties.Terrain.RecoveryTime")==120000
                    && values.getLong("Abilities.Water.Plantbending.RegrowTime")==120000
                    && values.getLong("Abilities.Water.IceBridge.SectionLifetime")==120000
                    && values.getInt("Abilities.Air.AirBlast.CoolingTicks")==2400
                    && values.getLong("Abilities.Earth.Passive.Duration")==120000
                    && values.getInt("Abilities.Fire.Combustion.RevertTicks")==2400,"terrain recovery defaults");
            require(!values.getBoolean("Abilities.Earth.EarthPillars.MoveTerrain", true)
                    && !values.getBoolean("Abilities.Earth.Shockwave.MoveTerrain", true), "display terrain defaults");
        require(values.getDouble("Abilities.Earth.Push.Speed") == .9
                && values.getDouble("Abilities.Earth.Pull.Speed") == 1.1
                && values.getDouble("Abilities.Earth.MetalClips.Shoot.Speed") == .9
                && values.getInt("Abilities.Earth.EarthSmash.Shoot.AnimationInterval") == 67
                && values.getInt("Abilities.Earth.EarthSmash.LiftAnimationInterval") == 50
                && values.getDouble("Abilities.Earth.EarthSurf.Speed") == .72
                && values.getDouble("Abilities.Earth.Catapult.Speed") == 1, "earth attack or travel speed");
            require(values.getInt("Abilities.Water.WaterArms.Whip.Speed") == 1
                    && values.getDouble("Abilities.Water.WaterArms.Whip.Punch.Push") == 0.15, "Whip tuning");
            require(values.getInt("Spirits.Abilities.Spirits.Neutral.Calling.Duration") == 16000
                    && values.getInt("Spirits.Abilities.Spirits.Neutral.Calling.AttackYRadius") == 22,
                    "Calling stock lifetime and vertical range");
            var stock = values.getStringList(plants);
            require(stock.containsAll(java.util.List.of("GRASS_BLOCK", "#logs")) && values.getInt(plantVersion) == 1
                    && ElementalAbility.isPlantSource(Material.GRASS_BLOCK) && ElementalAbility.isPlantSource(Material.OAK_LOG)
                    && !ElementalAbility.isPlantSource(Material.STRIPPED_OAK_LOG)
                    && !ElementalAbility.isPlant(Material.GRASS_BLOCK) && !ElementalAbility.isPlant(Material.OAK_LOG),
                    "solid water sources excluded from breakable foliage");
            var oldPlants = new java.util.ArrayList<>(stock);
            oldPlants.removeAll(java.util.List.of("GRASS_BLOCK", "#logs"));
            values.set(plants, java.util.List.of("FERN"));
            values.save(main);
            var custom = YamlConfiguration.loadConfiguration(presets);
            custom.set("default_water", CUSTOM_WATER);
            custom.save(presets);
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "simulate custom plant list");
            verifyPresets(presets, true);
            require(YamlConfiguration.loadConfiguration(main).getStringList(plants).equals(java.util.List.of("FERN"))
                    && ElementalAbility.isPlantSource(Material.FERN) && !ElementalAbility.isPlantSource(Material.GRASS_BLOCK),
                    "custom source restrictions honored");
            values.set(plants, oldPlants);
            // Owner values can deliberately match the previous stock settings after migration.
            values.set("Abilities.Air.Twister.AlternateCombination", values.getStringList("Abilities.Air.Twister.Combination"));
            values.set("Stamina.Abilities.LightForm.Activation", 8.0);
            values.set("Spirits.Abilities.Spirits.Neutral.Calling.Duration", 8000);
            values.set("ServerOverrides.Properties.Elements.RemindersPerSession", 0);
            for (Reaction rule : Reaction.values()) {
                require(values.isBoolean(rule.path()) && rule.enabled(), "interaction default " + rule);
            }
            values.set(Reaction.HEAT_THAWS_ICE.path(), false);
            values.set("ServerOverrides." + Reaction.FIRE_ABSORPTION.path(), false);
            values.set(OVERRIDE, CUSTOM);
            values.save(main);
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "runtime preset cap observes owner override after /b reload");
            require(YamlConfiguration.loadConfiguration(main).getInt(OVERRIDE) == CUSTOM, "override persists in config.yml after reload");
            verifyTuning(main);
            // /b reload re-reads owner edits. Schema upgrades run only at plugin startup.
            var prior = YamlConfiguration.loadConfiguration(main);
            prior.set(hydro, null);
            prior.set(legacyHydro, false);
            prior.set(plantSound + "Volume", 0.0);
            prior.set(plantSound + "Pitch", 0.75);
            prior.set(plantVersion, null);
            prior.set(SPHERE_VERSION, null);
            prior.set(SPHERE, OLD_SPHERE);
            prior.set(SPEED_VERSION, null);
            prior.set(COMBUSTION, 50.0);
            text.set(SPHERE_VERSION, null);
            text.set(SPHERE_HELP, OLD_HELP);
            prior.set("Properties.UpdateChecker", true);
            prior.set("ServerOverrides.Properties.UpdateChecker", false);
            text.set("Commands.Check.NewVersionAvailable", "Obsolete notice");
            require(text.getInt("ConfigVersion.TextColors") == 1 && "#70ED99".equals(text.getString("Chat.Colors.Plant")),
                    "new language palette");
            text.set("ConfigVersion.TextColors", null);
            text.set("Chat.Colors.Plant", "#008048");
            text.set("Chat.Colors.Water", "#ABCDEF");
            text.set("Chat.Colors.DarkSpiritSub", "DARK_GRAY");
            text.set("Board.Prefix.SelectedColor", "white");
            text.set("Board.Title", "&5Owner title");
            // Simulate an existing server with the old stock card and an owner-written card.
            prior.set("Abilities.Earth.EarthBlast.DirectLaunch",null);
            prior.set(shared,null);
            prior.set(speed,13);
            prior.set("Abilities.Earth.Push.Speed",1.2);
            text.set("Abilities.Earth.Push.Instructions","Left-click exposed earth or a settled RaiseEarth pillar to throw a patch forward. On flat ground, punch the air to lift a row. Punch with Push while holding a Pull patch to launch those stones.");
            text.set("Abilities.Water.HealingWaters.Instructions","Custom healing controls");
            text.set(blast,"Tap sneak to mark an earth block. Aim and left-click to lift and fire it directly. Keep aiming and punch again when ready to draw nearby earth. Punch during cooldown to steer. Sneak at an incoming EarthBlast to intercept it.");
            text.set(surf,"Hold sneak on earth and steer with your view. Release to dismount with momentum.");
            prior.set("ConfigVersion.ChargedAttacks", null);
            prior.set("ConfigVersion.BloodCosts", null);
            prior.set("Abilities.Fire.LightningStream.ChargeTime",300);
            prior.set("Abilities.Fire.Lightning.ChargeTime",1900);
            prior.set("Abilities.Water.FrostBreath.BreathDuration",2000);
            prior.set("Abilities.Water.FrostBreath.ChargeTime",1750);
            prior.set("Stamina.Abilities.Bloodbending.AddTarget",24.0);
            prior.set("Stamina.Abilities.Bloodbending.PerSecond",23.5);
            prior.set("Abilities.Fire.Backdraft.ChargeTime",400);
            text.set(fold,"Left-click the ground in front of you. Leave space above the far edge for the wall to rise.");
            text.set(stream,"Owner lightning instructions");
            text.save(language);
            prior.save(main);
            // Simulate an older server missing a starter alongside its customized hotbar.
            var older = YamlConfiguration.loadConfiguration(presets);
            older.set("default_fire", null);
            older.save(presets);
            Files.writeString(phase, "restart");
            getLogger().info("OWNER_SETTINGS GENERATION_AND_RELOAD_PASS");
        } else {
            var sink = CoreAbility.getAbility("HydroSink");
            require(Boolean.FALSE.equals(values.get(hydro)) && !values.contains(legacyHydro)
                    && (sink == null || !sink.isEnabled()), "legacy HydroSink off switch was lost");
            require(values.getDouble(plantSound + "Volume", -1) == 0 && values.getDouble(plantSound + "Pitch") == .75,
                    "owner mute and custom plant pitch were lost");
            values.set(legacyHydro, true);
            require(text.getInt("ConfigVersion.TextColors") == 1
                    && "#70ED99".equals(text.getString("Chat.Colors.Plant"))
                    && "#ABCDEF".equals(text.getString("Chat.Colors.Water"))
                    && "#CEB6E9".equals(text.getString("Chat.Colors.DarkSpiritSub"))
                    && "#FFD477".equals(text.getString("Board.Prefix.SelectedColor"))
                    && "&5Owner title".equals(text.getString("Board.Title")), "stock palette upgrade or owner color preservation");
            getLogger().info("OWNER_SETTINGS TEXT_COLORS_PASS");
            require(text.getString(fold,"").contains("Hold sneak and left-click")
                    && text.getString(stream,"").equals("Owner lightning instructions")
                    && text.getString(blast,"").contains("full block") && text.getString(surf,"").contains("1.5 blocks") && text.getString(surf,"").contains("Sprint on earth"),
                    "stock help migration retained custom text");
            require(values.getInt("ConfigVersion.EarthAttacks")==1 && values.getDouble("Abilities.Earth.Push.Speed")==1.2,
                    "migrated owner could not choose the previous projectile speed");
            require(text.getString("Abilities.Earth.Push.Instructions","").contains("mark a row")
                    && text.getString("Abilities.Water.HealingWaters.Instructions","").equals("Custom healing controls"),
                    "source help did not preserve the custom card or migrate the stock card");
            require(values.isBoolean(shared) && !values.getBoolean(shared) && values.getInt(speed)==13,
                    "custom EarthBlast speed retained on upgrade");
            require(values.getBoolean("Abilities.Earth.EarthBlast.DirectLaunch")
                    && values.getInt("Abilities.Fire.LightningStream.ChargeTime")==3000
                    && values.getInt("Abilities.Fire.Lightning.ChargeTime")==2200
                    && values.getInt("Abilities.Water.FrostBreath.BreathDuration")==600
                    && values.getInt("Abilities.Water.FrostBreath.ChargeTime")==1750
                    && values.getDouble("Stamina.Abilities.Bloodbending.AddTarget")==120
                    && values.getDouble("Stamina.Abilities.Bloodbending.PerSecond")==23.5
                    && values.getInt("Abilities.Fire.Backdraft.ChargeTime")==400, "old server defaults and custom charge time");
            var upgraded = values.getStringList(plants);
            require(values.getInt(plantVersion) == 1 && upgraded.containsAll(java.util.List.of("GRASS_BLOCK", "#logs"))
                    && ElementalAbility.isPlantSource(Material.GRASS_BLOCK) && ElementalAbility.isPlantSource(Material.OAK_LOG),
                    "previous stock sources upgraded on startup");
            upgraded.removeAll(java.util.List.of("GRASS_BLOCK", "#logs"));
            values.set(plants, upgraded);
            values.save(main);
            require(values.getInt(OVERRIDE) == CUSTOM, "stored owner override survives restart");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "restart loads the custom runtime preset cap");
            verifyReactions();
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload after restart");
            require(Boolean.FALSE.equals(ConfigManager.getConfig().get(hydro)),
                    "a legacy override took priority over the canonical HydroSink switch");
            getLogger().info("OWNER_SETTINGS HYDROSINK_AND_PLANT_SOUND_PASS");
            verifyPresets(presets, true);
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "override remains effective after restart and reload");
            verifyTuning(main);
            verifyOwnerChoices(main, language);
            verifySpeedMigration(main, null, 42.5, 31.36);
            verifySpeedMigration(main, 1, 42.5, 31.36);
            verifySpeedMigration(main, 1, 50.0, 50.0);
            verifySpeedMigration(main, 1, 37.25, 37.25);
            verifySpeedMigration(main, 2, 42.5, 42.5);
            getLogger().info("OWNER_SETTINGS RESTART_AND_RELOAD_PASS");
        }
    }

    private void verifySphereAndSpeed(YamlConfiguration config, YamlConfiguration language, List<String> steps,
            String instructions, double speed, String stage) {
        require(config.getInt(SPHERE_VERSION) == 1 && language.getInt(SPHERE_VERSION) == 1
                && config.getInt(SPEED_VERSION) == 2, stage + " EarthSphere and Combustion version markers");
        // The combo registry refreshes one tick after reload. Read the loaded move in this same tick.
        var sphere = CoreAbility.getAbility("EarthSphere");
        require(steps.equals(config.get(SPHERE)) && sphere instanceof ComboAbility combo
                && steps.equals(combo.getCombination().stream().map(step -> step.getAbilityName() + ":"
                        + step.getClickType().name().replace("SHIFT_", "SNEAK_")).toList()), stage + " EarthSphere recipe");
        require(instructions.equals(language.getString(SPHERE_HELP))
                && instructions.equals(sphere.getInstructions()), stage + " EarthSphere help");
        require(config.getDouble(COMBUSTION) == speed && ConfigManager.getConfig().getDouble(COMBUSTION) == speed,
                stage + " Combustion speed");
    }

    private void verifySpeedMigration(File main, Integer version, double before, double expected) {
        var config = ConfigManager.getConfig();
        config.set(SPEED_VERSION, version);
        config.set(COMBUSTION, before);
        ConfigManager.configCheck(ConfigType.DEFAULT);
        var stored = YamlConfiguration.loadConfiguration(main);
        require(config.getInt(SPEED_VERSION) == 2 && stored.getInt(SPEED_VERSION) == 2
                && config.getDouble(COMBUSTION) == expected && stored.getDouble(COMBUSTION) == expected,
                "Combustion migration from version " + version + " speed " + before + " to " + expected);
    }

    private void verifyOwnerChoices(File main, File language) throws IOException {
        // Exercise the same startup checks with custom files, then restore exact former stock after migration.
        for (boolean restore : new boolean[]{false, true}) {
            var config = YamlConfiguration.loadConfiguration(main);
            var text = YamlConfiguration.loadConfiguration(language);
            if (!restore) {
                config.set(SPHERE_VERSION, null);
                config.set(SPEED_VERSION, null);
                text.set(SPHERE_VERSION, null);
            }
            var steps = restore ? OLD_SPHERE : List.of("EarthBlast:SNEAK_DOWN", "EarthArmor:SNEAK_UP");
            String instructions = restore ? OLD_HELP : "Custom shell controls";
            double speed = restore ? 50.0 : 37.25;
            config.set(SPHERE, steps);
            config.set(COMBUSTION, speed);
            text.set(SPHERE_HELP, instructions);
            config.save(main);
            text.save(language);
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "reload owner choices");
            ConfigManager.configCheck(ConfigType.DEFAULT);
            ConfigManager.configCheck(ConfigType.LANGUAGE);
            verifySphereAndSpeed(YamlConfiguration.loadConfiguration(main), YamlConfiguration.loadConfiguration(language),
                    steps, instructions, speed, restore ? "restored old stock" : "custom");
        }
    }

    private void verifyPresets(File file, boolean customized) {
        var stored = YamlConfiguration.loadConfiguration(file);
        for (String element : java.util.List.of("air", "water", "earth", "fire", "chi", "spirit", "light", "dark")) {
            String name = "default_" + element;
            var moves = stored.getStringList(name);
            boolean expected = customized && element.equals("water") ? moves.equals(CUSTOM_WATER) : moves.size() == 9;
            require(expected && moves.equals(Preset.externalPresets.get(name)), name + " on disk and in memory");
        }
    }

    private void verifyReactions() {
        for (Reaction rule : Reaction.values()) {
            require(rule.enabled() == (rule != Reaction.HEAT_THAWS_ICE && rule != Reaction.FIRE_ABSORPTION),
                    "independent reaction setting " + rule);
        }
        getLogger().info("OWNER_SETTINGS REACTIONS_PASS");
    }

    private void verifyTuning(File main) {
        verifyReactions();
        var stored = YamlConfiguration.loadConfiguration(main);
        require(stored.getStringList("Properties.Water.PlantBlocks").contains("SHORT_GRASS")
                && !stored.getStringList("Properties.Water.PlantBlocks").contains("#logs")
                && !ElementalAbility.isPlantSource(Material.OAK_LOG) && !ElementalAbility.isPlantSource(Material.GRASS_BLOCK),
                "owner plant choices survive reload");
        require(stored.getStringList("Abilities.Air.Twister.AlternateCombination").equals(java.util.List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "Tornado:LEFT_CLICK")),
                "one-time migration rewrote a later deliberate duplicate");
        require(stored.getInt("Spirits.Abilities.Spirits.Neutral.Calling.Duration") == 8000,
                "Calling preserves deliberate prior value");
        require(ConfigManager.staminaConfig.get().getDouble("Abilities.LightForm.Activation") == 8,
                "stamina preserves deliberate prior value");
        require(ConfigManager.ownerSettings().getInt("Properties.Elements.RemindersPerSession", -1) == 0,
                "server can disable element reminders");
    }

    private void require(boolean passed, String check) {
        if (!passed) throw new AssertionError(check);
        getLogger().info("PASS " + check);
    }
}
