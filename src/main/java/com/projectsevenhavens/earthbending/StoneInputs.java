package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;
import com.projectsevenhavens.earthbending.EarthInput.Intent;

/** Select and release only the prepared cast. Detached volleys keep their original trajectories. */
public final class StoneInputs implements WildsInput {
    private static final List<Class<? extends StoneCast>> TYPES = List.of(
            EarthKick.class, EarthLaunch.class, EarthLine.class, EarthShard.class, Toss.class);

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        var route = new EarthInput.Route(EarthInput.Family.STONE, name, action);
        switch (route.technique()) {
            case EarthKick -> {
                if (route.intent(false, false) != Intent.START) return false;
                new EarthKick(player);
            }
            case EarthLaunch -> {
                EarthLaunch charge = (route.queries() & 15) == BloodRules.ROCKCAST_OP_EXISTING
                        ? pending(player, EarthLaunch.class) : null;
                switch (route.intent(charge != null, false)) {
                    case START -> new EarthLaunch(player);
                    case RELEASE -> charge.release();
                    case REMOVE -> charge.remove();
                    default -> { return false; }
                }
            }
            case EarthLine -> {
                EarthLine line = (route.queries() & 15) == BloodRules.ROCKCAST_OP_EXISTING
                        ? pending(player, EarthLine.class) : null;
                var decision532 = BloodGate.StoneInputs_handle_decision1.observe((route.queries() >>> 4) == BloodRules.ROCKCAST_OP_STEER);
                if (decision532.probe == 2) decision532 = decision532.observe(line == null);
                if (decision532.probe == 3) decision532 = decision532.observe(CoreAbility.getAbilities(player, EarthLine.class).stream().anyMatch(EarthLine::continues));
                boolean steering = decision532.accept();
                switch (route.intent(line != null, steering)) {
                    case START -> new EarthLine(player);
                    case RELEASE -> line.release();
                    case CONSUME -> { return true; }
                    default -> { return false; }
                }
            }
            case EarthShard -> {
                EarthShard volley = (route.queries() & 15) == BloodRules.ROCKCAST_OP_EXISTING
                        ? pending(player, EarthShard.class) : null;
                var decision533 = BloodGate.StoneInputs_handle_decision2.observe((route.queries() >>> 4) == BloodRules.ROCKCAST_OP_BACKWARD);
                if (decision533.probe == 2) decision533 = decision533.observe(player.getCurrentInput().isBackward());
                boolean backward = decision533.accept();
                switch (route.intent(volley != null, backward)) {
                    case START -> new EarthShard(player);
                    case ADD_SOURCE -> volley.addSource();
                    case RETURN_SHARD -> volley.returnShard();
                    case RELEASE -> volley.release();
                    case CONSUME -> { return true; }
                    default -> { return false; }
                }
            }
            case null, default -> { return false; }
        }
        return true;
    }

    private static <T extends StoneCast> T pending(Player player, Class<T> type) {
        for (T cast : CoreAbility.getAbilities(player, type))
            {
                var liveBranch387 = BloodGate.StoneInputs_pending_branch1.observe(cast.isRemoved());
                if (liveBranch387.probe == 2) liveBranch387 = liveBranch387.observe(cast.committed);
                if (liveBranch387.accept()) return cast;
            }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void slotChanged(PlayerItemHeldEvent event) {
        for (var type : TYPES) {
            StoneCast cast = pending(event.getPlayer(), type);
            var effectGate165 = BloodGate.StoneInputs_slotChanged_effect1.observe(cast != null);
            if (effectGate165.probe == 2) effectGate165 = effectGate165.observe(BloodRules.mining_slot(2, cast.slot, event.getNewSlot()));
            if (effectGate165.accept()) cast.remove();
        }
    }

    @Override public void leave(Player player) {
        for (var type : TYPES) for (StoneCast cast : List.copyOf(CoreAbility.getAbilities(player, type))) cast.remove();
    }
}
