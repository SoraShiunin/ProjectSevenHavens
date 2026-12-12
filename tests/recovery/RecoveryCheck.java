package checks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;

/**
 * Seed a saved in-flight edit without retaining its in-memory handle. Shut down normally and
 * check the next JVM's automatic recovery. Never interrupt a running JVM or edit a save file.
 */
public final class RecoveryCheck extends JavaPlugin {
    private static final NamespacedKey BOOTS = new NamespacedKey("projectsevenhavens", "armor-recovery-0");
    private static final NamespacedKey CUSTOM = new NamespacedKey("recoverychecks", "maker");
    private static final Path MARKER = Path.of("recovery-phase.txt");
    private boolean started;

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static ItemStack original() {
        var item = new ItemStack(Material.DIAMOND_BOOTS);
        var meta = item.getItemMeta();
        meta.setDisplayName("Audit pair");
        meta.getPersistentDataContainer().set(CUSTOM, PersistentDataType.INTEGER, 174);
        require(item.setItemMeta(meta), "fixture item metadata");
        return item;
    }

    private static NamespacedKey key(Block block) {
        return new NamespacedKey("projectsevenhavens", "terrain_" + (block.getX() & 15) + "_"
                + block.getY() + "_" + (block.getZ() & 15));
    }

    private static void leaveTerrain(Block block, boolean replaced) {
        var data = block.getChunk().getPersistentDataContainer();
        var key = key(block);
        require(block.getType().isAir() && !data.has(key), "expected unused disposable cell");
        block.setType(Material.POLISHED_ANDESITE, false);
        var layer = new TempBlock(block, Material.TINTED_GLASS);
        String proof;
        try {
            proof = data.get(key, PersistentDataType.STRING);
            require(layer.isExposed() && proof != null, "active terrain record missing");
        } finally {
            layer.revertBlock();
        }
        require(!data.has(key) && block.getType() == Material.POLISHED_ANDESITE, "live terrain cleanup");
        block.setType(replaced ? Material.GOLD_BLOCK : Material.TINTED_GLASS, false);
        data.set(key, PersistentDataType.STRING, proof);
    }

    private static void leaveArmor(Player player, boolean replaced) {
        var data = player.getPersistentDataContainer();
        var gear = player.getInventory();
        require(!data.has(BOOTS) && (gear.getBoots() == null || gear.getBoots().getType().isAir()), "expected fresh player equipment");
        gear.setBoots(original());
        var layer = new TempArmor(player, 120000L, null, new ItemStack[] {
            new ItemStack(Material.IRON_BOOTS), null, null, null
        });
        ItemStack installed;
        byte[] proof;
        try {
            proof = data.get(BOOTS, PersistentDataType.BYTE_ARRAY);
            require(proof != null && TempArmor.isBorrowed(gear.getBoots()), "active equipment record missing");
            installed = gear.getBoots().clone();
        } finally {
            layer.revert();
        }
        require(!data.has(BOOTS) && original().equals(gear.getBoots()), "live armor cleanup");
        gear.setBoots(replaced ? new ItemStack(Material.GOLDEN_BOOTS) : installed);
        data.set(BOOTS, PersistentDataType.BYTE_ARRAY, proof);
    }

    private static void inspect(Player one, Player two, Block untouched, Block replaced) {
        require(original().equals(one.getInventory().getBoots())
                && !one.getPersistentDataContainer().has(BOOTS), "saved armor or custom metadata did not recover");
        require(new ItemStack(Material.GOLDEN_BOOTS).equals(two.getInventory().getBoots())
                && two.getPersistentDataContainer().has(BOOTS), "foreign armor was overwritten or its conflict lost");
        for (Player p : new Player[] {one, two}) {
            for (var item : p.getInventory().getStorageContents()) {
                require(!TempArmor.isBorrowed(item) && !original().equals(item), "duplicate equipment");
            }
        }
        var data = untouched.getChunk().getPersistentDataContainer();
        require(untouched.getType() == Material.POLISHED_ANDESITE && !data.has(key(untouched)), "saved cell recovery");
        require(replaced.getType() == Material.GOLD_BLOCK && !data.has(key(replaced)), "foreign terrain was overwritten");
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (started || sender != Bukkit.getConsoleSender() || args.length != 1 || !args[0].equals("start")) return false;
        started = true;
        try {
            require("127.0.0.1".equals(Bukkit.getIp()) && Bukkit.getOnlinePlayers().size() == 2, "loopback clients required");
            var one = Objects.requireNonNull(Bukkit.getPlayerExact("AuditOne"));
            var two = Objects.requireNonNull(Bukkit.getPlayerExact("AuditTwo"));
            var world = one.getWorld();
            require(world == two.getWorld() && "audit".equals(world.getName()), "disposable world required");
            int x = (world.getSpawnLocation().getBlockX() & ~15) + 2;
            int z = (world.getSpawnLocation().getBlockZ() & ~15) + 2;
            var a = world.getBlockAt(x, 120, z);
            var b = world.getBlockAt(x + 1, 120, z);
            if (!Files.exists(MARKER)) {
                leaveTerrain(a, false);
                leaveTerrain(b, true);
                leaveArmor(one, false);
                leaveArmor(two, true);
                Files.writeString(MARKER, world.getUID().toString(), StandardOpenOption.CREATE_NEW);
                getLogger().info("RECOVERY_CHECK SEED_PASS");
            } else {
                require(Files.readString(MARKER).equals(world.getUID().toString()), "world identity changed");
                // Accommodate a chunk that loaded only when the clients joined.
                a.getChunk();
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    try {
                        inspect(one, two, a, b);
                        getLogger().info("RECOVERY_CHECK RESTART_PASS");
                    } catch (Throwable failure) {
                        getLogger().log(Level.SEVERE, "RECOVERY_CHECK FAILED", failure);
                    }
                }, 12L);
            }
        } catch (Throwable failure) {
            getLogger().log(Level.SEVERE, "RECOVERY_CHECK FAILED", failure);
        }
        return true;
    }
}
