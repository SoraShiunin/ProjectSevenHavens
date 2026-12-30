package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        return reserved(player, selectedName, false);
    }

    public static boolean reservesRelease(Player player, String selectedName) {
        return reserved(player, selectedName, true);
    }

    private static int selected(String name) {
        if ("OctopusForm".equalsIgnoreCase(name)) return 1;
        if ("Torrent".equalsIgnoreCase(name)) return 2;
        if ("Surge".equalsIgnoreCase(name)) return 3;
        if ("PlantControl".equalsIgnoreCase(name)) return 4;
        if ("Bloodbending".equalsIgnoreCase(name)) return 5;
        if ("HealingWaters".equalsIgnoreCase(name)) return 6;
        if ("Mend".equalsIgnoreCase(name)) return 7;
        if ("FrostBreath".equalsIgnoreCase(name)) return 8;
        if ("WaterRing".equalsIgnoreCase(name)) return 9;
        if ("IceBridge".equalsIgnoreCase(name)) return 10;
        if ("IceBlast".equalsIgnoreCase(name)) return 11;
        if ("IceSpike".equalsIgnoreCase(name)) return 12;
        if ("WaterArms".equalsIgnoreCase(name)) return 13;
        if ("WaterSpout".equalsIgnoreCase(name)) return 14;
        if ("WaterBubble".equalsIgnoreCase(name)) return 15;
        if ("WaterManipulation".equalsIgnoreCase(name)) return 16;
        return 0;
    }

    private static boolean reserved(Player player, String selectedName, boolean releaseOnly) {
        PlantControl vine = releaseOnly ? null : CoreAbility.getAbility(player, PlantControl.class);
        return BloodRules.river_reserved(selected(selectedName), releaseOnly,
                CoreAbility.hasAbility(player, OctopusForm.class),
                CoreAbility.getAbilities(player, Torrent.class).stream().anyMatch(Torrent::reservesInput),
                CoreAbility.hasAbility(player, SurgeWall.class)
                    || CoreAbility.getAbilities(player, SurgeWave.class).stream().anyMatch(wave -> !wave.isProgressing()),
                vine != null && vine.grappling(),
                !releaseOnly && CoreAbility.hasAbility(player, Bloodbending.class),
                !releaseOnly && CoreAbility.hasAbility(player, HealingWaters.class),
                !releaseOnly && CoreAbility.hasAbility(player, Mend.class),
                !releaseOnly && CoreAbility.getAbilities(player, FrostBreath.class).stream().anyMatch(FrostBreath::charging));
    }

    public static void slotChanged(Player player, int newSlot) {
        long plan = BloodRules.binds_water_switch(newSlot, player.getInventory().getHeldItemSlot());
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> FrostBreath.release(player);
                case 2 -> IceBullet.slotChanged(player, newSlot);
                case 3 -> IceBlast.slotChanged(player, newSlot);
                case 4 -> IceSpikeBlast.slotChanged(player, newSlot);
                case 5 -> HealingWaters.slotChanged(player, newSlot);
                case 6 -> WaterArms.slotChanged(player, newSlot);
                case 7 -> cancelSwitchedCasts(player, newSlot + 1);
            }
        }
    }

    private static void cancelSwitchedCasts(Player player, int newSlot) {
        PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
        var effectGate484 = BloodGate.WaterInputs_cancelSwitchedCasts_effect1.observe(vine != null);
        if (effectGate484.probe == 2) effectGate484 = effectGate484.observe(vine.ownerSlot() != newSlot);
        if (effectGate484.probe == 3) effectGate484 = effectGate484.observe(vine.selecting());
        if (effectGate484.probe == 4) effectGate484 = effectGate484.observe(vine.grappling());
        if (effectGate484.accept()) vine.remove();
        clearTorrent(player, newSlot, false);
        OctopusForm.slotChanged(player, newSlot);
        WaterSpoutWave.slotChanged(player, newSlot);
        clearSurge(player, newSlot, false);
    }

    private static void clearTorrent(Player player, int slot, boolean edit) {
        for (Torrent cast : java.util.List.copyOf(CoreAbility.getAbilities(player, Torrent.class))) {
            var effectGate485 = BloodGate.WaterInputs_clearTorrent_effect1.observe(cast.followsSlot());
            if (effectGate485.probe == 2) effectGate485 = effectGate485.observe((cast.ownerSlot() == slot) == edit);
            if (effectGate485.accept()) cast.remove();
        }
    }

    private static void clearSurge(Player player, int slot, boolean edit) {
        SurgeWall wall = CoreAbility.getAbility(player, SurgeWall.class);
        var effectGate486 = BloodGate.WaterInputs_clearSurge_effect1.observe(wall != null);
        if (effectGate486.probe == 2) effectGate486 = effectGate486.observe((wall.ownerSlot() == slot) == edit);
        if (effectGate486.accept()) wall.remove();
        for (SurgeWave cast : java.util.List.copyOf(CoreAbility.getAbilities(player, SurgeWave.class))) {
            var effectGate487 = BloodGate.WaterInputs_clearSurge_effect2.observe(cast.isProgressing());
            if (effectGate487.probe == 2) effectGate487 = effectGate487.observe((cast.ownerSlot() == slot) == edit);
            if (effectGate487.accept()) cast.remove();
        }
    }

    /** The permanent bind event uses slots 1 through 9. */
    public static void bindingChanged(Player player, int editedSlot, String replacement) {
		bindingChanged(player, editedSlot, null, replacement);
	}

	public static void bindingChanged(Player player, int editedSlot, String previous, String replacement) {
        int[] cancel = new int[17];
        int[] order = new int[18];
        int count = BloodRules.binds_water_edit(editedSlot, selected(previous), selected(replacement), cancel, order);
        for (int i = 0; i < count; i++) {
            switch (order[i]) {
                case 9 -> {
                    WaterRing ring = CoreAbility.getAbility(player, WaterRing.class);
                    var effectGate488 = BloodGate.WaterInputs_bindingChanged_effect1.observe(ring != null);
                    if (effectGate488.probe == 2) effectGate488 = effectGate488.observe(ring.ownerSlot() == editedSlot);
                    if (effectGate488.probe == 3) effectGate488 = effectGate488.observe(cancel[9] != 0);
                    if (effectGate488.accept()) ring.dismiss();
                }
                case 10 -> {
                    IceBridge bridge = CoreAbility.getAbility(player, IceBridge.class);
                    var effectGate489 = BloodGate.WaterInputs_bindingChanged_effect2.observe(bridge != null);
                    if (effectGate489.probe == 2) effectGate489 = effectGate489.observe(bridge.ownerSlot() == editedSlot);
                    if (effectGate489.probe == 3) effectGate489 = effectGate489.observe(cancel[10] != 0);
                    if (effectGate489.accept()) bridge.remove();
                }
                case 4 -> {
                    PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
                    var effectGate490 = BloodGate.WaterInputs_bindingChanged_effect3.observe(vine != null);
                    if (effectGate490.probe == 2) effectGate490 = effectGate490.observe(vine.ownerSlot() == editedSlot);
                    if (effectGate490.probe == 3) effectGate490 = effectGate490.observe(cancel[4] != 0);
                    if (effectGate490.accept()) vine.remove();
                }
                case 17 -> IceBullet.bindingChanged(player, editedSlot, replacement);
                case 11 -> IceBlast.bindingChanged(player, editedSlot);
                case 12 -> IceSpikeBlast.bindingChanged(player, editedSlot);
                case 5 -> Bloodbending.bindingChanged(player, editedSlot);
                case 1 -> OctopusForm.bindingChanged(player, editedSlot);
                case 3 -> clearSurge(player, editedSlot, true);
                case 2 -> clearTorrent(player, editedSlot, true);
                case 13 -> WaterArms.bindingChanged(player, editedSlot);
                case 14 -> {
                    WaterSpout.bindingChanged(player, cancel[14]);
                    WaterSpoutWave.bindingChanged(player, cancel[14]);
                }
                case 6 -> HealingWaters.bindingChanged(player, editedSlot);
                case 15 -> WaterBubble.bindingChanged(player, editedSlot);
                case 8 -> FrostBreath.bindingChanged(player, editedSlot);
                case 18 -> { if (editedSlot != player.getInventory().getHeldItemSlot() + 1) return; }
                case 7 -> Mend.slotChanged(player, -1);
                case 16 -> WaterManipulation.preparationSlotChanged(player, -1);
            }
        }
    }

    public static void release(Player player) {
        for (long plan = BloodRules.binds_water_release(); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 4 -> {
                    PlantControl vine = CoreAbility.getAbility(player, PlantControl.class);
                    var liveBranch824 = BloodGate.WaterInputs_release_branch1.observe(vine != null);
                    if (liveBranch824.probe == 2) liveBranch824 = liveBranch824.observe(vine.grappling());
                    if (liveBranch824.accept()) vine.remove();
                }
                case 11 -> IceBullet.slotChanged(player, -1);
                case 8 -> FrostBreath.release(player);
                case 2 -> Torrent.release(player);
                case 1 -> OctopusForm.release(player);
                case 3 -> {
                    SurgeWall wall = CoreAbility.getAbility(player, SurgeWall.class);
                    if (wall != null) wall.release();
                }
                case 15 -> WaterBubble.release(player);
                case 5 -> {
                    Bloodbending held = CoreAbility.getAbility(player, Bloodbending.class);
                    if (held != null) held.remove();
                }
            }
        }
    }
}
