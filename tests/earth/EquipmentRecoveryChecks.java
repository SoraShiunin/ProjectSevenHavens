package checks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempEquipmentListener;

/** Recreate a native save's item and receipt on the disposable EarthCheck player. */
final class EquipmentRecoveryChecks {
    private EquipmentRecoveryChecks() {}

    private static void require(boolean passed, String message) {
        if (!passed) throw new AssertionError("Equipment recovery " + message);
    }

    private static NamespacedKey key(String name) {
        return new NamespacedKey(ProjectSevenHavens.plugin, name);
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    static void run(Player one) {
        var storage = one.getPersistentDataContainer();
        var feet = key("armor-recovery-0");
        var head = key("armor-recovery-3");
        var tag = key("borrowed-armor");
        var bytes = PersistentDataType.BYTE_ARRAY;
        var gear = one.getInventory();
        require(!TempArmor.hasTempArmor(one) && !storage.has(feet) && !storage.has(head)
                && empty(gear.getBoots()) && empty(gear.getHelmet()) && empty(gear.getLeggings())
                && empty(gear.getItem(11)), "requires fresh slots");

        var original = new ItemStack(Material.DIAMOND_BOOTS);
        var meta = original.getItemMeta();
        meta.setDisplayName("Reserved boots");
        meta.getPersistentDataContainer().set(key("earth-check-original"), PersistentDataType.STRING, "intact");
        original.setItemMeta(meta);
        var leggings = new ItemStack(Material.IRON_LEGGINGS);
        var boots = new ItemStack(Material.LEATHER_BOOTS);
        var helmet = new ItemStack(Material.IRON_HELMET);
        try {
            gear.setBoots(original);
            gear.setLeggings(leggings);
            var layer = new TempArmor(one, new ItemStack[] {boots, null, null, helmet});
            require(TempArmor.getVisibleTempArmor(one) == layer && storage.has(feet, bytes) && storage.has(head, bytes),
                    "did not capture both slots");
            var borrowed = gear.getBoots().clone();
            var borrowedHead = gear.getHelmet().clone();
            byte[] bootRecord = storage.get(feet, bytes).clone();
            byte[] headRecord = storage.get(head, bytes).clone();
            String bootId = borrowed.getItemMeta().getPersistentDataContainer().get(tag, PersistentDataType.STRING);
            String headId = borrowedHead.getItemMeta().getPersistentDataContainer().get(tag, PersistentDataType.STRING);
            require(bootId != null && headId != null && !bootId.equals(headId), "shared slot tokens");
            TempArmor.recover(one);
            require(borrowed.equals(gear.getBoots()) && borrowedHead.equals(gear.getHelmet()), "removed live pieces");
            var drops = new ArrayList<>(List.of(borrowed.clone(), borrowedHead.clone(), helmet.clone()));
            layer.revert(drops, true);
            require(original.equals(gear.getBoots()) && empty(gear.getHelmet()) && drops.equals(List.of(helmet))
                    && !storage.has(feet) && !storage.has(head), "keep-inventory settlement");

            var listener = new TempEquipmentListener();
            storage.set(feet, bytes, bootRecord);
            gear.setBoots(borrowed.clone());
            listener.join(new PlayerJoinEvent(one, null));
            require(original.equals(gear.getBoots()) && !storage.has(feet), "join deferred a valid restore");

            // Replay only the equipment handlers. Do not kill the client or invoke unrelated death effects.
            var cause = DamageSource.builder(DamageType.GENERIC).build();
            storage.set(feet, bytes, bootRecord);
            gear.setBoots(borrowed.clone());
            drops = new ArrayList<>(List.of(borrowed.clone(), helmet.clone()));
            var death = new PlayerDeathEvent(one, cause, drops, 0, null);
            listener.recoverOnDeath(death);
            listener.death(death);
            listener.recoverOnDeath(death);
            require(empty(gear.getBoots()) && !storage.has(feet) && drops.equals(List.of(helmet, original)),
                    "inactive borrowed item did not produce exactly one original drop");

            storage.set(feet, bytes, bootRecord);
            drops = new ArrayList<>(List.of(borrowed.clone(), borrowed.clone()));
            var duplicate = new PlayerDeathEvent(one, cause, drops, 0, null);
            listener.recoverOnDeath(duplicate);
            listener.death(duplicate);
            require(empty(gear.getBoots()) && storage.has(feet) && drops.isEmpty(), "duplicate drop paid an original");

            drops = new ArrayList<>(List.of(borrowed.clone()));
            var retained = new PlayerDeathEvent(one, cause, drops, 0, null);
            retained.setKeepInventory(true);
            listener.recoverOnDeath(retained);
            listener.death(retained);
            require(original.equals(gear.getBoots()) && !storage.has(feet) && drops.isEmpty(),
                    "keep-inventory death lost an inactive piece proved only by the drop");

            // Only the independently valid helmet can recover while the boot token is duplicated.
            storage.set(feet, bytes, bootRecord);
            storage.set(head, bytes, headRecord);
            gear.setBoots(borrowed.clone());
            gear.setHelmet(borrowedHead.clone());
            gear.setItem(11, borrowed.clone());
            TempArmor.recover(one);
            require(borrowed.equals(gear.getBoots()) && storage.has(feet) && empty(gear.getHelmet())
                    && !storage.has(head) && leggings.equals(gear.getLeggings()), "duplicate or partial recovery");
            gear.setItem(11, null);
            TempArmor.recover(one);
            TempArmor.recover(one);
            require(original.equals(gear.getBoots()) && !storage.has(feet)
                    && Arrays.stream(gear.getStorageContents()).noneMatch(original::equals), "metadata or repeated payout");

            // A foreign edit retaining the token must neither be overwritten nor pay out a second item.
            var editedLayer = new TempArmor(one, new ItemStack[] {boots, null, null, null});
            var intact = gear.getBoots().clone();
            var edited = intact.clone();
            var changed = edited.getItemMeta();
            changed.setDisplayName("Changed while borrowed");
            edited.setItemMeta(changed);
            gear.setBoots(edited);
            editedLayer.revert();
            TempArmor.recover(one);
            require(edited.equals(gear.getBoots()) && storage.has(feet)
                    && Arrays.stream(gear.getStorageContents()).noneMatch(original::equals), "overwrote a changed item");
            gear.setBoots(null);
            TempArmor.recover(one);
            require(empty(gear.getBoots()) && storage.has(feet), "a missing piece minted an original");
            gear.setBoots(intact);
            TempArmor.recover(one);
            require(original.equals(gear.getBoots()) && !storage.has(feet), "failed to retry intact ownership");

            // Bad records cannot be replaced by a new four-piece cast or a growth attempt.
            byte[] damaged = headRecord.clone();
            damaged[damaged.length - 1] ^= 1;
            storage.set(head, bytes, damaged);
            gear.setHelmet(borrowedHead.clone());
            TempArmor.recover(one);
            require(borrowedHead.equals(gear.getHelmet()) && Arrays.equals(damaged, storage.get(head, bytes)),
                    "damaged receipt changed");
            gear.setHelmet(null);
            new TempArmor(one, new ItemStack[] {boots, null, null, helmet});
            require(original.equals(gear.getBoots()) && !TempArmor.hasTempArmor(one) && !storage.has(feet),
                    "partially installed blocked armor");
            var partial = new TempArmor(one, new ItemStack[] {boots, null, null, null});
            require(TempArmor.getVisibleTempArmor(one) == partial && !partial.trySetArmor(new ItemStack[] {boots, null, null, helmet})
                    && TempArmor.isBorrowed(gear.getBoots()) && empty(gear.getHelmet()), "blocked extension lost prior armor");
            partial.revert();
            storage.set(head, PersistentDataType.STRING, "unsupported");
            TempArmor.recover(one);
            require("unsupported".equals(storage.get(head, PersistentDataType.STRING)) && original.equals(gear.getBoots())
                    && leggings.equals(gear.getLeggings()), "wrong-type or unrelated data changed");
        } finally {
            for (var layer : TempArmor.getTempArmorList(one)) layer.revert();
            storage.remove(feet);
            storage.remove(head);
            gear.setBoots(null);
            gear.setHelmet(null);
            gear.setLeggings(null);
            gear.setItem(11, null);
        }
    }
}
