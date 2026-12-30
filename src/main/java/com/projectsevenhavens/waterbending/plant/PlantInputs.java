package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.wilds.WildsInput;

public final class PlantInputs implements WildsInput {
    private static final int WHIP = 2, SPROUT = 3, RESHAPE = 4;
    private static final int START = 2, PUNCH = 3, RELEASE = 4, SPREAD = 5;
    private static final Set<UUID> OPENING = new HashSet<>();

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        int technique = switch (name) {
            case "PlantWhip" -> WHIP;
            case "Sprout" -> SPROUT;
            case "Reshape" -> RESHAPE;
            default -> -1;
        };
        if (technique < 0) return false;
        PlantWhip whip = technique == WHIP ? PlantWhip.held(player) : null;
        Reshape cast = technique == RESHAPE ? CoreAbility.getAbility(player, Reshape.class) : null;
        int transition = BloodRules.pulse_input(technique, action == Action.PUNCH,
                action == Action.SNEAK_DOWN, action == Action.SNEAK_UP, whip != null || cast != null,
                technique == SPROUT && action == Action.PUNCH && player.isSneaking());
        switch (transition) {
            case START -> {
                if (technique == WHIP) new PlantWhip(player);
                else if (technique == RESHAPE) new Reshape(player);
                else if (!new Sprout(player).isStarted()) return false;
            }
            case PUNCH -> {
                if (technique == WHIP) whip.punch();
                else cast.select(false);
            }
            case SPREAD -> cast.select(true);
            case RELEASE -> {
                if (technique == WHIP) whip.release();
                else cast.release();
            }
            default -> { return false; }
        }
        var effectGate570 = BloodGate.PlantInputs_handle_effect1.observe(action == Action.PUNCH);
        if (effectGate570.probe == 2) effectGate570 = effectGate570.observe(block != null);
        if (effectGate570.accept()) BlockSource.reserveMiningClick(player, block);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleported(PlayerTeleportEvent event) {
        Reshape cast = CoreAbility.getAbility(event.getPlayer(), Reshape.class);
        var effectGate571 = BloodGate.PlantInputs_teleported_effect1.observe(cast != null);
        if (effectGate571.probe == 2) effectGate571 = effectGate571.observe(event.getTo() != null);
        if (effectGate571.accept()) cast.teleported(event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getPreviousSlot() == event.getNewSlot()) return;
        Player player = event.getPlayer();
        PlantWhip whip = PlantWhip.held(player);
        if (whip != null) whip.release();
        Reshape cast = CoreAbility.getAbility(player, Reshape.class);
        if (cast != null) cast.finish();
    }

    @Override public void leave(Player player) {
        for (var type : List.of(PlantWhip.class, Sprout.class, Reshape.class))
            for (var cast : List.copyOf(CoreAbility.getAbilities(player, type)))
                if (cast.getPlayer() == player) cast.remove();
    }

    // A previous dome or a fading root must not occupy the next cast's input slot.
    static void open(PlantAbility cast, Runnable begin) {
        Player player = cast.getPlayer();
        var decision1423 = BloodGate.PlantInputs_open_decision1.observe(player == null);
        if (decision1423.probe == 2) decision1423 = decision1423.observe(cast.getBendingPlayer() == null);
        if (decision1423.probe == 3) decision1423 = decision1423.observe(BloodTuning.Quota_PlantInputsPerPlayer.admit(CoreAbility.getAbilities(player, cast.getClass()).size()));
        if (decision1423.probe == 4) decision1423 = decision1423.observe(BloodTuning.Quota_PlantInputsCasts.admit(CoreAbility.getAbilities(cast.getClass()).size()));
        if (decision1423.probe == 5) decision1423 = decision1423.observe(OPENING.add(player.getUniqueId()));
        if (decision1423.accept()) return;
        try {
            var liveBranch776 = BloodGate.PlantInputs_open_branch1.observe(cast.getBendingPlayer().canPlantbend());
            if (liveBranch776.probe == 2) liveBranch776 = liveBranch776.observe(cast.getBendingPlayer().canBend(cast));
            if (liveBranch776.probe == 3) liveBranch776 = liveBranch776.observe(cast.isRemoved());
            if (liveBranch776.accept()) begin.run();
        } catch (RuntimeException failure) {
            if (cast.isStarted()) cast.remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    static boolean natural(PlantAbility cast, Block block) {
        var policy = BloodGate.PlantInputs_natural;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> block != null;
                case 2 -> PermanentTerrain.available(cast, block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
