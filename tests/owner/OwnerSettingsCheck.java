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
        var owner = new File(bending.getDataFolder(), "server-owner.yml");
        var main = new File(bending.getDataFolder(), "config.yml");
        require(owner.isFile(), "generated file server-owner.yml exists");
        var values = YamlConfiguration.loadConfiguration(owner);
        require(values.isInt(SETTING), "generated file contains native Properties.MaxPresets key");
        require(main.isFile(), "ordinary ability config exists");

        Player op = (Player) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isOp" -> true;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        Path phase = Path.of("owner-phase.txt");
        boolean restarting = Files.exists(phase);
        if (!restarting) {
            require(GeneralMethods.getMaxPresets(op) == values.getInt(SETTING), "fresh runtime cap agrees with generated owner file");
            require(values.getInt(SETTING) != CUSTOM, "sentinel override differs from generated value");
            values.set(SETTING, CUSTOM);
            values.save(owner);
            require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "console dispatched /b reload");
            require(GeneralMethods.getMaxPresets(op) == CUSTOM, "runtime preset cap observes owner override after /b reload");
            require(YamlConfiguration.loadConfiguration(owner).getInt(SETTING) == CUSTOM, "override persists in owner file after reload");
            Files.writeString(phase, "restart");
            getLogger().info("OWNER_SETTINGS GENERATION_AND_RELOAD_PASS");
        } else {
            require(values.getInt(SETTING) == CUSTOM, "stored owner override survives restart");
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
