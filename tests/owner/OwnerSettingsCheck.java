package checks;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;

import com.projectsevenhavens.GeneralMethods;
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
        if (!restarting) {
            require(GeneralMethods.getMaxPresets(op) == values.getInt(SETTING), "fresh runtime cap agrees with generated config");
            require(values.getInt(SETTING) != CUSTOM, "sentinel override differs from generated value");
            values.set(OVERRIDE, CUSTOM);
            values.save(main);
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "runtime preset cap observes owner override after /b reload");
            require(YamlConfiguration.loadConfiguration(main).getInt(OVERRIDE) == CUSTOM, "override persists in config.yml after reload");
            Files.writeString(phase, "restart");
            getLogger().info("OWNER_SETTINGS GENERATION_AND_RELOAD_PASS");
        } else {
            require(values.getInt(OVERRIDE) == CUSTOM, "stored owner override survives restart");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "restart loads the custom runtime preset cap");
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload after restart");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "override remains effective after restart and reload");
            getLogger().info("OWNER_SETTINGS RESTART_AND_RELOAD_PASS");
        }
    }

    private void require(boolean passed, String check) {
        if (!passed) throw new AssertionError(check);
        getLogger().info("PASS " + check);
    }
}
