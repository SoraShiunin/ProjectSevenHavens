package com.projectsevenhavens.waterbending;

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
        WaterControl flow = CoreAbility.getAbility(player, WaterControl.class);
        return flow != null && flow.controlling() || CoreAbility.hasAbility(player, Stream.class)
                || CoreAbility.hasAbility(player, Whip.class);
    }

    public static boolean punch(Player player) {
        WaterControl flow = CoreAbility.getAbility(player, WaterControl.class);
        if (flow == null || !flow.controlling()) return flow != null && flow.justFrozen();
        flow.freeze();
        return true;
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.PUNCH && punch(player)) return true;
        if (action == Action.SNEAK_UP && "Stream".equals(name)) {
            Stream stream = CoreAbility.getAbility(player, Stream.class);
            if (stream != null && !stream.paid) stream.remove();
            return stream != null;
        }
        if (action == Action.SNEAK_UP && "Whip".equals(name)) {
            Whip whip = CoreAbility.getAbility(player, Whip.class);
            if (whip != null) whip.finish();
            return whip != null;
        }
        if ((action == Action.SNEAK_DOWN || action == Action.SNEAK_UP) && reserves(player)) return true;
        if (action == Action.SNEAK_DOWN && ("WaterManipulation".equals(name) || "Torrent".equals(name))) {
            return markPrefix(player, name);
        }
        if (action != Action.PUNCH || !player.isSneaking()) return false;
        if ("Stream".equals(name)) new Stream(player);
        else if ("Whip".equals(name)) new Whip(player);
        else return false;
        return true;
    }

    // Only the same recipe may use a mark across slot switches. An unrelated punch,
    // a replaced source or a forgotten combo can never bring that mark back.
    private boolean markPrefix(Player player, String name) {
        var combo = ComboManager.getComboAbilities().get("WaterControl");
        if (combo == null || !(combo.getComboType() instanceof WaterControl flow)) return false;
        var profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null || profile.isOnCooldown(flow) || !profile.canBindPreview(flow)) return false;
        List<AbilityInformation> recipe = combo.getAbilities();
        if (recipe == null || recipe.size() != 6) return false;
        for (int length : new int[]{5, 3, 1}) {
            if (!name.equals(recipe.get(length - 1).getAbilityName())) continue;
            var recent = ComboManager.getRecentlyUsedAbilities(player, length);
            if (recent.size() != length) continue;
            int index = 0;
            while (index < length && recent.get(index).equalsWithoutTime(recipe.get(index))) index++;
            if (index != length) continue;
            if (length == 1) MARKS.remove(player);
            double reach = Math.clamp(Wilds.number(flow, "source-range", 14), 1, 32);
            Block source = BlockSource.aimed(player, reach);
            if (BlockSource.permitted(player, source) && WaterControl.isSource(player, source)) {
                MARKS.put(player, new Mark(recent.getFirst(), Selection.capture(source)));
            }
            // Torrent's sneak shortcut would otherwise spend the bottle before the final release.
            return length > 1 && "Torrent".equals(name) && WaterReturn.hasPortableWater(player)
                    && !CoreAbility.hasAbility(player, Torrent.class);
        }
        return false;
    }

    static Block markedSource(Player player, double reach) {
        Mark mark = MARKS.remove(player);
        if (mark == null || !CoreAbility.getConfig().getBoolean("Properties.Water.DynamicSourcing", true)) return null;
        var recent = ComboManager.getRecentlyUsedAbilities(player, 6);
        if (recent.size() != 6 || recent.getFirst() != mark.first()) return null;
        Block source = mark.source().source();
        return BlockSource.permitted(player, source) && mark.source().matches(source)
                && DynamicSources.visible(GeneralMethods.getBendingEye(player), source, reach) ? source : null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getFinalDamage() <= 0
                || GeneralMethods.isFakeEvent(event)) return;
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
