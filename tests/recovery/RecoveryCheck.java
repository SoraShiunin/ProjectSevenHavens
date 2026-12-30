package checks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Snowable;
import org.bukkit.block.data.type.Snow;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.avatar.EnergyLocks;
import com.projectsevenhavens.avatar.EnergySeal;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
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

    private static void snowSupport(Block cover, boolean replaceSupport) {
        Block ground = cover.getRelative(0, -1, 0);
        require(cover.getType().isAir() && ground.getType().isAir()
                && !TempBlock.hasRecoveryRecord(cover) && !TempBlock.hasRecoveryRecord(ground), "snow fixture occupied");
        var grass = (Snowable) Material.GRASS_BLOCK.createBlockData();
        grass.setSnowy(true);
        var snow = (Snow) Material.SNOW.createBlockData();
        snow.setLayers(5);
        ground.setBlockData(grass, false);
        cover.setBlockData(snow, false);
        var cleared = new TempBlock(cover, Material.AIR);
        try {
            require(cleared.isExposed() && cover.getType().isAir() && TempBlock.hasRecoveryRecord(cover),
                    "temporary snow clearing did not own the cover");
            require(grass.equals(ground.getBlockData()) && !TempBlock.isTempBlock(ground)
                    && !TempBlock.hasRecoveryRecord(ground), "snow clearing borrowed or changed the support");
            if (replaceSupport) ground.setType(Material.PODZOL, false);
            var support = ground.getBlockData();
            require(!replaceSupport || support instanceof Snowable changed && !changed.isSnowy(),
                    "replacement support must start without snow");
            cleared.revertBlock();
            require(snow.equals(cover.getBlockData()) && !TempBlock.isTempBlock(cover)
                    && !TempBlock.hasRecoveryRecord(cover), "snow depth or cover cleanup lost");
            require(support.equals(ground.getBlockData()) && !TempBlock.hasRecoveryRecord(ground),
                    "snow recovery changed " + (replaceSupport ? "a replacement support" : "the original grass"));
        } finally {
            cleared.revertBlock();
            cover.setType(Material.AIR, false);
            ground.setType(Material.AIR, false);
        }
    }

    private static String receipt(Block cell) {
        return cell.getChunk().getPersistentDataContainer().get(key(cell), PersistentDataType.STRING);
    }

    private record Refreeze(Block cell, TempBlock water, TempBlock ice, String waterProof, String iceProof) {
        static Refreeze start(Block cell) {
            require(cell.getType().isAir() && !TempBlock.hasRecoveryRecord(cell), "refreeze fixture occupied");
            cell.setType(Material.PACKED_ICE, false);
            var water = TempBlock.thawedWater(cell, 400L, null);
            String waterProof = receipt(cell);
            require(water.isExposedThaw() && !water.allowsOutflow() && waterProof != null, "missing timed melt");
            var ice = new TempBlock(cell, Material.ICE).surface(ElementalPart.ICE, null);
            String iceProof = receipt(cell);
            require(ice.isExposed() && !water.isExposedThaw() && !water.isReverted()
                    && iceProof != null && !waterProof.equals(iceProof), "freeze did not cover the original melt");
            return new Refreeze(cell, water, ice, waterProof, iceProof);
        }

        void exposeWater() {
            require(TerrainReactions.releaseIce(ice) && ice.isReverted() && water.isExposedThaw()
                    && !water.allowsOutflow() && cell.getType() == Material.WATER
                    && waterProof.equals(receipt(cell)), "early thaw lost the existing water layer");
        }

        void checkRestored() {
            require(water.isReverted() && ice.isReverted() && cell.getType() == Material.PACKED_ICE
                    && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell),
                    "refreeze lost original ice, retained a receipt or restarted the melt clock");
        }

        void leaveForRestart() {
            require(water.isReverted() && ice.isExposed() && cell.getType() == Material.ICE
                    && iceProof.equals(receipt(cell)), "hidden expiry disturbed the exposed ice or its receipt");
            require(TerrainReactions.releaseIce(ice), "late thaw did not release the visible ice");
            checkRestored();
            // Recreate the saved visible pair without a live layer, just as leaveTerrain does.
            cell.setType(Material.ICE, false);
            cell.getChunk().getPersistentDataContainer().set(key(cell), PersistentDataType.STRING, iceProof);
        }
    }

    private void seedLayers(Player one, Player two, Block origin) {
        snowSupport(origin.getRelative(5, 0, 0), false);
        snowSupport(origin.getRelative(5, 0, 0), true);
        var early = Refreeze.start(origin.getRelative(7, 0, 0));
        var late = Refreeze.start(origin.getRelative(9, 0, 0));
        // The real manager expires both melts at tick eight. Releasing at tick five
        // must not push the first deadline to tick thirteen or retire it immediately.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                early.exposeWater();
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    try {
                        early.checkRestored();
                        early.cell().setType(Material.AIR, false);
                        late.leaveForRestart();
                        getLogger().info("RECOVERY_CHECK SNOW_SUPPORT_AND_LAYER_EXPIRY_PASS");
                        seedEnergy(one, two, origin.getX() + 5, origin.getZ() + 5);
                    } catch (Throwable failure) {
                        getLogger().log(Level.SEVERE, "RECOVERY_CHECK FAILED", failure);
                    }
                }, 5L);
            } catch (Throwable failure) {
                getLogger().log(Level.SEVERE, "RECOVERY_CHECK FAILED", failure);
            }
        }, 5L);
    }

    private static void leaveTerrain(Block block, boolean replaced, Material displayed,
            com.projectsevenhavens.interaction.ElementalPart part) {
        var data = block.getChunk().getPersistentDataContainer();
        var key = key(block);
        require(block.getType().isAir() && !data.has(key), "expected unused disposable cell");
        block.setType(Material.POLISHED_ANDESITE, false);
        var layer = new TempBlock(block, displayed).surface(part, null);
        String proof;
        try {
            proof = data.get(key, PersistentDataType.STRING);
            require(layer.isExposed() && layer.surface() == part && proof != null, "active terrain record missing");
        } finally {
            layer.revertBlock();
        }
        require(!data.has(key) && block.getType() == Material.POLISHED_ANDESITE, "live terrain cleanup");
        block.setType(replaced ? Material.GOLD_BLOCK : displayed, false);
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

    private void seedEnergy(Player one, Player two, int x, int z) {
        var world = one.getWorld();
        var origin = new Location(world, x + .5, world.getHighestBlockYAt(x, z) + 1, z + .5);
        require(one.teleport(origin) && two.teleport(origin.clone().add(0, 0, 2)), "Energy fixture positions");
        var grant = one.addAttachment(this);
        grant.setPermission("bending.avatar", true);
        grant.setPermission("bending.avatar.energybending", true);
        grant.setPermission("bending.ability.EnergySeal", true);
        one.setSneaking(true);
        BendingPlayer.getBendingPlayer(one).applySavedBinds(java.util.Map.of(one.getInventory().getHeldItemSlot() + 1, "EnergySeal"));
        // Keep slow restarts inside the test seal. Change only this cast's in-memory settings.
        var config = CoreAbility.getConfig();
        String path = "Abilities.Avatar.EnergySeal.";
        Object charge = config.get(path + "Charge"), duration = config.get(path + "Duration");
        try {
            config.set(path + "Charge", 3);
            config.set(path + "Duration", 12000);
            var cast = new EnergySeal(one);
            require(cast.isStarted() && !cast.isRemoved() && !EnergyLocks.isLocked(two.getUniqueId()), "Energy windup");
        } finally {
            config.set(path + "Charge", charge);
            config.set(path + "Duration", duration);
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                require(EnergyLocks.isLocked(two.getUniqueId()) && !EnergyLocks.isSevered(two.getUniqueId())
                        && !BendingPlayer.getBendingPlayer(two).canBendInWorld(), "Energy seal missing before restart");
                one.setSneaking(false);
                grant.remove();
                leaveArmor(one, false);
                leaveArmor(two, true);
                Files.writeString(MARKER, world.getUID().toString(), StandardOpenOption.CREATE_NEW);
                getLogger().info("RECOVERY_CHECK SEED_PASS");
            } catch (Throwable failure) {
                getLogger().log(Level.SEVERE, "RECOVERY_CHECK FAILED", failure);
            }
        }, 7L);
    }

    private void inspectEnergy(Player one, Player two) {
        var target = BendingPlayer.getBendingPlayer(two);
        require(EnergyLocks.isLocked(two.getUniqueId()) && !EnergyLocks.isSevered(two.getUniqueId())
                && !target.canBendInWorld() && !target.isPermaRemoved(), "Energy seal lost or changed on restart");
        var grant = one.addAttachment(this, "bending.command.energy", true);
        try {
            require(!one.isOp() && Bukkit.dispatchCommand(one, "b energy restore AuditTwo")
                    && EnergyLocks.isLocked(two.getUniqueId()), "non-operator cleared Energy lock");
        } finally {
            grant.remove();
        }
        require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b energy restore AuditTwo")
                && !EnergyLocks.isLocked(two.getUniqueId()) && target.canBendInWorld(), "console Energy restoration");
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
                leaveTerrain(a, false, Material.TINTED_GLASS, com.projectsevenhavens.interaction.ElementalPart.NONE);
                leaveTerrain(b, true, Material.TINTED_GLASS, com.projectsevenhavens.interaction.ElementalPart.NONE);
                leaveTerrain(a.getRelative(2,0,0), false, Material.ICE, com.projectsevenhavens.interaction.ElementalPart.ICE);
                leaveTerrain(a.getRelative(3,0,0), true, Material.STONE,
                        com.projectsevenhavens.interaction.ElementalPart.earth(Material.STONE, com.projectsevenhavens.interaction.ElementalPart.State.SETTLED));
                seedLayers(one, two, a);
            } else {
                require(Files.readString(MARKER).equals(world.getUID().toString()), "world identity changed");
                // Accommodate a chunk that loaded only when the clients joined.
                a.getChunk();
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    try {
                        inspect(one, two, a, b);
                        inspectEnergy(one, two);
                        Block ice=a.getRelative(2,0,0), earth=a.getRelative(3,0,0);
                        require(ice.getType()==Material.POLISHED_ANDESITE && !TempBlock.hasRecoveryRecord(ice),
                                "temporary ice survives restart");
                        require(earth.getType()==Material.GOLD_BLOCK && !TempBlock.hasRecoveryRecord(earth),
                                "intervening earth change overwritten");
                        Block refrozen = a.getRelative(9, 0, 0);
                        require(refrozen.getType() == Material.PACKED_ICE && !TempBlock.isTempBlock(refrozen)
                                && !TempBlock.hasRecoveryRecord(refrozen), "restart recovered an intermediate melt");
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
