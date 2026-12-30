package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.waterbending.util.WaterReturn;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;
import com.projectsevenhavens.wilds.Wilds;
import com.projectsevenhavens.wilds.WildsInput;

public final class RiverInputs implements WildsInput {
    private record Mark(AbilityInformation first, Selection source) {}
    private static final Map<Player, Mark> MARKS = new WeakHashMap<>();

    public static boolean reserves(Player player) {
        return handAction(player, -1, false, false, false) == 3;
    }

    public static boolean punch(Player player) {
        return handAction(player, 0, false, false, true) == 3;
    }

    private static int handAction(Player player, int kind, boolean down, boolean up, boolean punch) {
        var decision1177 = BloodGate.RiverInputs_handAction_decision1.observe(kind == -1);
        if (decision1177.probe == 2) decision1177 = decision1177.observe(down);
        if (decision1177.probe == 3) decision1177 = decision1177.observe(up);
        boolean reserve = decision1177.accept();
        WaterControl flow = punch || reserve ? CoreAbility.getAbility(player, WaterControl.class) : null;
        int decision = BloodRules.tide_hands(kind, down, up, punch, punch && player.isSneaking(),
                flow != null && flow.controlling(), flow != null && flow.justFrozen(),
                reserve && CoreAbility.hasAbility(player, Stream.class), reserve && CoreAbility.hasAbility(player, Whip.class));
        if (decision == 7) {
            flow.freeze();
            return 3;
        }
        return decision;
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        boolean down = action == Action.SNEAK_DOWN, up = action == Action.SNEAK_UP, punch = action == Action.PUNCH;
        var decision1178 = BloodGate.RiverInputs_handle_decision1.observe(down);
        if (decision1178.probe == 2) decision1178 = decision1178.observe(up);
        boolean reserve = decision1178.accept();
        WaterControl flow = punch || reserve ? CoreAbility.getAbility(player, WaterControl.class) : null;
        int[] key = name == null || name.length() > 17 ? new int[0] : name.chars().toArray();
        int plan = BloodRules.healingtide_gesture(key, down, up, punch, punch && player.isSneaking(),
                flow != null && flow.controlling(), flow != null && flow.justFrozen(),
                reserve && CoreAbility.hasAbility(player, Stream.class), reserve && CoreAbility.hasAbility(player, Whip.class));
        Stream stream = null;
        Whip whip = null;
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.HEALINGTIDE_OP_STREAM -> {
                    stream = CoreAbility.getAbility(player, Stream.class);
                    if (stream == null) return false;
                }
                case BloodRules.HEALINGTIDE_OP_WHIP -> {
                    whip = CoreAbility.getAbility(player, Whip.class);
                    if (whip == null) return false;
                }
                case BloodRules.HEALINGTIDE_OP_UNPAID -> { if (!stream.paid) stream.remove(); }
                case BloodRules.HEALINGTIDE_OP_FINISH -> whip.finish();
                case BloodRules.HEALINGTIDE_OP_CONSUME -> { return true; }
                case BloodRules.HEALINGTIDE_OP_PREFIX -> { return markPrefix(player, name); }
                case BloodRules.HEALINGTIDE_OP_CAST_STREAM -> new Stream(player);
                case BloodRules.HEALINGTIDE_OP_CAST_WHIP -> new Whip(player);
                case BloodRules.HEALINGTIDE_OP_FREEZE -> flow.freeze();
                default -> throw new IllegalStateException("Unknown river gesture");
            }
        }
        return false;
    }

    // Only the same recipe may use a mark across slot switches. An unrelated punch,
    // a replaced source or a forgotten combo can never bring that mark back.
    private boolean markPrefix(Player player, String name) {
        var combo = ComboManager.getComboAbilities().get("WaterControl");
        if (combo == null || !(combo.getComboType() instanceof WaterControl flow)) return false;
        var profile = BendingPlayer.getBendingPlayer(player);
        var gate2454 = BloodGate.RiverInputs_markPrefix_gate1.observe(profile == null);
        if (gate2454.probe == 2) gate2454 = gate2454.observe(profile.isOnCooldown(flow));
        if (gate2454.probe == 3) gate2454 = gate2454.observe(profile.canBindPreview(flow));
        if (gate2454.accept()) return false;
        List<AbilityInformation> recipe = combo.getAbilities();
        var liveBranch791 = BloodGate.RiverInputs_markPrefix_branch1.observe(recipe == null);
        if (liveBranch791.probe == 2) liveBranch791 = liveBranch791.observe(recipe.size() != BloodTuning.Rule_RiverInputs_RecipeLength);
        if (liveBranch791.accept()) return false;
        int prefix = recipe.size() - 1;
        var recent = ComboManager.getRecentlyUsedAbilities(player, prefix);
        if (recent.isEmpty()) return false;
        int[] matrix = new int[recipe.size() * prefix];
        for (int i = 0; i < prefix; i++) {
            var expected = recipe.get(i);
            matrix[i] = name.equals(expected.getAbilityName()) ? 1 : 0;
            for (int j = 0; j < recent.size(); j++) {
                matrix[prefix * (j + 1) + i] = recent.get(j).equalsWithoutTime(expected) ? 1 : 0;
            }
        }
        int operation = BloodRules.river_mark(matrix, recent.size(), "Torrent".equals(name));
        int length = operation >>> 2;
        if (length == 0) return false;
        if ((operation & BloodRules.RIVER_OP_FORGET_MARK) != 0) MARKS.remove(player);
        double reach = Math.clamp(Wilds.number(flow, "source-range", BloodTuning.Wilds_RiverInputs_SourceRange), BloodTuning.Rule_RiverInputs_Bounds_source_range_Min, BloodTuning.Rule_RiverInputs_Bounds_source_range_Max);
        Block source = BlockSource.aimed(player, reach);
        var gate2455 = BloodGate.RiverInputs_markPrefix_gate2.observe(BlockSource.permitted(player, source));
        if (gate2455.probe == 2) gate2455 = gate2455.observe(WaterControl.isSource(player, source));
        if (gate2455.accept()) {
            MARKS.put(player, new Mark(recent.get(recent.size() - length), Selection.capture(source)));
        }
        // Torrent's sneak shortcut would otherwise spend the bottle before the final release.
        return (operation & BloodRules.RIVER_OP_BOTTLE) != 0 && WaterReturn.hasPortableWater(player)
                && !CoreAbility.hasAbility(player, Torrent.class);
    }

    static Block markedSource(Player player, double reach) {
        Mark mark = MARKS.remove(player);
        var decision1179 = BloodGate.RiverInputs_markedSource_decision1.observe(mark == null);
        if (decision1179.probe == 2) decision1179 = decision1179.observe(CoreAbility.getConfig().getBoolean("Properties.Water.DynamicSourcing", BloodTuning.Read_Properties_Water_DynamicSourcing));
        if (decision1179.accept()) return null;
        var recent = ComboManager.getRecentlyUsedAbilities(player, BloodTuning.Rule_RiverInputs_RecipeLength);
        var decision1180 = BloodGate.RiverInputs_markedSource_decision2.observe(recent.size() != BloodTuning.Rule_RiverInputs_RecipeLength);
        if (decision1180.probe == 2) decision1180 = decision1180.observe(recent.getFirst() != mark.first());
        if (decision1180.accept()) return null;
        Block source = mark.source().source();
        return BlockSource.permitted(player, source) && mark.source().matches(source)
                && DynamicSources.visible(GeneralMethods.getBendingEye(player), source, reach) ? source : null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        var liveBranch792 = BloodGate.RiverInputs_onDamage_branch1.observe(event.getFinalDamage() <= 0);
        if (liveBranch792.probe == 2) liveBranch792 = liveBranch792.observe(GeneralMethods.isFakeEvent(event));
        if (liveBranch792.accept()) return;
        WaterControl flow = CoreAbility.getAbility(player, WaterControl.class);
        if (flow != null) flow.hurt();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlot(PlayerItemHeldEvent event) {
        if (event.getPreviousSlot() != event.getNewSlot()) releaseHands(event.getPlayer());
    }

    private static void releaseHands(Player player) {
        Stream stream = CoreAbility.getAbility(player, Stream.class);
        if (stream != null) stream.remove();
        Whip whip = CoreAbility.getAbility(player, Whip.class);
        if (whip != null) whip.remove();
    }

    @Override public void leave(Player player) {
        MARKS.remove(player);
        releaseHands(player);
        WaterControl flow = CoreAbility.getAbility(player, WaterControl.class);
        if (flow != null) flow.remove();
    }

    @Override public void clear() {
        MARKS.clear();
        List.copyOf(CoreAbility.getAbilities(Stream.class)).forEach(CoreAbility::remove);
        List.copyOf(CoreAbility.getAbilities(Whip.class)).forEach(CoreAbility::remove);
        List.copyOf(CoreAbility.getAbilities(WaterControl.class)).forEach(CoreAbility::remove);
    }
}
