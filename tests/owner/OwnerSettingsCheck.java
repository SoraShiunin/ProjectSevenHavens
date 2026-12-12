package checks;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;

import com.projectsevenhavens.GeneralMethods;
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
        String plants = "Properties.Water.PlantBlocks";
        String plantVersion = "ConfigVersion.PlantSources";
        if (!restarting) {
            require(GeneralMethods.getMaxPresets(op) == values.getInt(SETTING), "fresh runtime cap agrees with generated config");
            require(values.getInt(SETTING) != CUSTOM, "sentinel override differs from generated value");
            require(values.getInt("ConfigVersion.StaminaDefaults") == 1, "stamina schema generated");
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
            require(values.getLong("Abilities.Earth.RaiseEarth.Duration") == 6000
                    && values.getLong("Abilities.Earth.EarthDome.Duration") == 6000
                    && values.getLong("Abilities.Earth.Collapse.Duration") == 6000, "column recovery delay");
            require(!values.getBoolean("Abilities.Earth.EarthPillars.MoveTerrain", true)
                    && !values.getBoolean("Abilities.Earth.Shockwave.MoveTerrain", true), "display terrain defaults");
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
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "simulate custom plant list");
            require(YamlConfiguration.loadConfiguration(main).getStringList(plants).equals(java.util.List.of("FERN"))
                    && ElementalAbility.isPlantSource(Material.FERN) && !ElementalAbility.isPlantSource(Material.GRASS_BLOCK),
                    "custom source restrictions honored");
            values.set(plants, oldPlants);
            // Owner values can deliberately match the previous stock settings after migration.
            values.set("Abilities.Air.Twister.AlternateCombination", values.getStringList("Abilities.Air.Twister.Combination"));
            values.set("Stamina.Abilities.LightForm.Activation", 8.0);
            values.set("Spirits.Abilities.Spirits.Neutral.Calling.Duration", 8000);
            values.set("ServerOverrides.Properties.Elements.RemindersPerSession", 0);
            values.set(OVERRIDE, CUSTOM);
            values.save(main);
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "runtime preset cap observes owner override after /b reload");
            require(YamlConfiguration.loadConfiguration(main).getInt(OVERRIDE) == CUSTOM, "override persists in config.yml after reload");
            verifyTuning(main);
            // /b reload re-reads owner edits. Schema upgrades run only at plugin startup.
            var prior = YamlConfiguration.loadConfiguration(main);
            prior.set(plantVersion, null);
            prior.save(main);
            Files.writeString(phase, "restart");
            getLogger().info("OWNER_SETTINGS GENERATION_AND_RELOAD_PASS");
        } else {
            var upgraded = values.getStringList(plants);
            require(values.getInt(plantVersion) == 1 && upgraded.containsAll(java.util.List.of("GRASS_BLOCK", "#logs"))
                    && ElementalAbility.isPlantSource(Material.GRASS_BLOCK) && ElementalAbility.isPlantSource(Material.OAK_LOG),
                    "previous stock sources upgraded on startup");
            upgraded.removeAll(java.util.List.of("GRASS_BLOCK", "#logs"));
            values.set(plants, upgraded);
            values.save(main);
            require(values.getInt(OVERRIDE) == CUSTOM, "stored owner override survives restart");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "restart loads the custom runtime preset cap");
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload after restart");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "override remains effective after restart and reload");
            verifyTuning(main);
            getLogger().info("OWNER_SETTINGS RESTART_AND_RELOAD_PASS");
        }
    }

    private void verifyTuning(File main) {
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
