package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import com.projectsevenhavens.waterbending.healing.HealingWaters;
import com.projectsevenhavens.waterbending.combo.IceBullet;
import com.projectsevenhavens.waterbending.healing.Mend;
import com.projectsevenhavens.waterbending.ice.FrostBreath;
import com.projectsevenhavens.waterbending.ice.IceBlast;
import com.projectsevenhavens.waterbending.ice.IceBridge;
import com.projectsevenhavens.waterbending.plant.PlantControl;
import com.projectsevenhavens.waterbending.ice.IceSpikeBlast;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;
import org.bukkit.entity.Player;

/** Shared dispatch for water sessions. WaterSpout owns its separate IceWave gesture path. */
public final class WaterInputs {
    private WaterInputs() {}

    public static boolean reserves(Player player, String selectedName) {
        PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
        if (vine != null && vine.grappling() && !"PlantControl".equalsIgnoreCase(selectedName)) return true;
        return reservesRelease(player, selectedName)
                || !"Bloodbending".equalsIgnoreCase(selectedName) && CoreAbility.hasAbility(player, Bloodbending.class)
                || !"HealingWaters".equalsIgnoreCase(selectedName) && CoreAbility.hasAbility(player, HealingWaters.class)
                || !"Mend".equalsIgnoreCase(selectedName) && CoreAbility.hasAbility(player, Mend.class)
                || !"FrostBreath".equalsIgnoreCase(selectedName) && CoreAbility.getAbilities(player, FrostBreath.class).stream().anyMatch(FrostBreath::charging);
    }

    public static boolean reservesRelease(Player player, String selectedName) {
        return !"OctopusForm".equalsIgnoreCase(selectedName) && CoreAbility.hasAbility(player, OctopusForm.class)
                || !"Torrent".equalsIgnoreCase(selectedName) && CoreAbility.getAbilities(player, Torrent.class)
                    .stream().anyMatch(Torrent::reservesInput)
                || !"Surge".equalsIgnoreCase(selectedName) && (CoreAbility.hasAbility(player, SurgeWall.class)
                    || CoreAbility.getAbilities(player, SurgeWave.class).stream().anyMatch(wave -> !wave.isProgressing()));
    }

    public static void slotChanged(Player player, int newSlot) {
        if (newSlot != player.getInventory().getHeldItemSlot()) FrostBreath.release(player);
        IceBullet.slotChanged(player, newSlot);
        IceBlast.slotChanged(player, newSlot);
        IceSpikeBlast.slotChanged(player, newSlot);
        HealingWaters.slotChanged(player, newSlot);
		WaterArms.slotChanged(player, newSlot);
        cancelSwitchedCasts(player, newSlot + 1);
    }

    private static void cancelSwitchedCasts(Player player, int newSlot) {
        PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
        if (vine != null && vine.ownerSlot() != newSlot && (vine.selecting() || vine.grappling())) vine.remove();
        for (Torrent cast : java.util.List.copyOf(CoreAbility.getAbilities(player, Torrent.class))) {
            if (cast.followsSlot() && cast.ownerSlot() != newSlot) cast.remove();
        }
        OctopusForm.slotChanged(player, newSlot);
        WaterSpoutWave.slotChanged(player, newSlot);
        SurgeWall wall = CoreAbility.getAbility(player, SurgeWall.class);
        if (wall != null && wall.ownerSlot() != newSlot) wall.remove();
        for (SurgeWave cast : java.util.List.copyOf(CoreAbility.getAbilities(player, SurgeWave.class))) {
            if (!cast.isProgressing() && cast.ownerSlot() != newSlot) cast.remove();
        }
    }

    /** The permanent bind event uses slots 1 through 9. */
    public static void bindingChanged(Player player, int editedSlot, String replacement) {
		bindingChanged(player, editedSlot, null, replacement);
	}

	public static void bindingChanged(Player player, int editedSlot, String previous, String replacement) {
        if (editedSlot < 1 || editedSlot > 9) return;
        WaterRing ring = CoreAbility.getAbility(player, WaterRing.class);
        if (ring != null && ring.ownerSlot() == editedSlot && !"WaterRing".equalsIgnoreCase(replacement)) ring.dismiss();
        IceBridge bridge = CoreAbility.getAbility(player, IceBridge.class);
        if (bridge != null && bridge.ownerSlot() == editedSlot && !"IceBridge".equalsIgnoreCase(replacement)) bridge.remove();
        PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
        if (vine != null && vine.ownerSlot() == editedSlot && !"PlantControl".equalsIgnoreCase(replacement)) vine.remove();
        IceBullet.bindingChanged(player, editedSlot, replacement);
        if (!"IceBlast".equalsIgnoreCase(replacement)) IceBlast.bindingChanged(player, editedSlot);
        if (!"IceSpike".equalsIgnoreCase(replacement)) IceSpikeBlast.bindingChanged(player, editedSlot);
        if (!"Bloodbending".equalsIgnoreCase(replacement)) Bloodbending.bindingChanged(player, editedSlot);
        if (!"OctopusForm".equalsIgnoreCase(replacement)) OctopusForm.bindingChanged(player, editedSlot);
        if (!"Surge".equalsIgnoreCase(replacement)) {
            SurgeWall wall = CoreAbility.getAbility(player, SurgeWall.class);
            if (wall != null && wall.ownerSlot() == editedSlot) wall.remove();
            for (SurgeWave cast : java.util.List.copyOf(CoreAbility.getAbilities(player, SurgeWave.class))) {
                if (!cast.isProgressing() && cast.ownerSlot() == editedSlot) cast.remove();
            }
        }
        if (!"Torrent".equalsIgnoreCase(replacement)) {
            for (Torrent cast : java.util.List.copyOf(CoreAbility.getAbilities(player, Torrent.class))) {
                if (cast.followsSlot() && cast.ownerSlot() == editedSlot) cast.remove();
            }
        }
        if (!"WaterArms".equalsIgnoreCase(replacement)) WaterArms.bindingChanged(player, editedSlot);
        if (!"WaterSpout".equalsIgnoreCase(replacement)) {
            int removed = "WaterSpout".equalsIgnoreCase(previous) ? -1 : editedSlot;
            WaterSpout.bindingChanged(player, removed);
            WaterSpoutWave.bindingChanged(player, removed);
        }
        if (!"HealingWaters".equalsIgnoreCase(replacement)) HealingWaters.bindingChanged(player, editedSlot);
        if (!"WaterBubble".equalsIgnoreCase(replacement)) WaterBubble.bindingChanged(player, editedSlot);
        if (!"FrostBreath".equalsIgnoreCase(replacement)) FrostBreath.bindingChanged(player, editedSlot);
        if (editedSlot != player.getInventory().getHeldItemSlot() + 1) return;
        if (!"Mend".equalsIgnoreCase(replacement)) Mend.slotChanged(player, -1);
        if (!"WaterManipulation".equalsIgnoreCase(replacement)) WaterManipulation.preparationSlotChanged(player, -1);
    }

    public static void release(Player player) {
        PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
        if (vine != null && vine.grappling()) vine.remove();
        IceBullet.slotChanged(player, -1);
        FrostBreath.release(player);
        Torrent.release(player);
        OctopusForm.release(player);
        SurgeWall wall = CoreAbility.getAbility(player, SurgeWall.class);
        if (wall != null) wall.release();
        WaterBubble.release(player);
        Bloodbending held = CoreAbility.getAbility(player, Bloodbending.class);
        if (held != null) held.remove();
    }
}
