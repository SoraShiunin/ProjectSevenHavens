package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.wilds.WildsInput;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;

public final class LandInputs implements WildsInput {
    @Override
    public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        boolean up = action == Action.SNEAK_UP;
        var gate2422 = BloodGate.LandInputs_handle_gate1.observe(up);
        if (gate2422.probe == 2) gate2422 = gate2422.observe(action != Action.SNEAK_DOWN);
        if (gate2422.accept()) return false;
        LandConversion active = up ? LandConversion.current(player) : null;
        boolean purity = "LandPurity".equalsIgnoreCase(name), corruption = "LandCorruption".equalsIgnoreCase(name);
        int operation = BloodRules.river_land(up, active != null, active != null && active.getName().equalsIgnoreCase(name),
                purity, corruption, !up && (purity || corruption) && player.isOp());
        switch (operation) {
            case -1 -> { active.remove(); return false; }
            case 1 -> active.release();
            case 2 -> { return true; }
            case 3 -> new LandPurity(player);
            case 4 -> new LandCorruption(player);
            default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlotChange(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) leave(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBindChange(PlayerBindChangeEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        LandConversion active = LandConversion.current(player);
        var liveBranch751 = BloodGate.LandInputs_onBindChange_branch1.observe(active != null);
        if (liveBranch751.probe == 2) liveBranch751 = liveBranch751.observe(event.isMultiAbility());
        if (liveBranch751.probe == 3) liveBranch751 = liveBranch751.observe(event.getSlot() == active.slot());
        if (liveBranch751.probe == 4) liveBranch751 = liveBranch751.observe(event.isBinding());
        if (liveBranch751.probe == 5) liveBranch751 = liveBranch751.observe(active.getName().equalsIgnoreCase(event.getAbility()));
        if (liveBranch751.accept()) active.remove();
    }

    @Override public void leave(Player player) {
        LandConversion active = LandConversion.current(player);
        if (active != null) active.remove();
    }

    @Override public void clear() {
        CoreAbility.getAbilities(LandPurity.class).forEach(CoreAbility::remove);
        CoreAbility.getAbilities(LandCorruption.class).forEach(CoreAbility::remove);
    }
}
