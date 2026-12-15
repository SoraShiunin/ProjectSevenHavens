package com.projectsevenhavens.waterbending.plant;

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
    private static final Set<UUID> OPENING = new HashSet<>();

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        switch (name) {
            case "PlantWhip" -> {
                PlantWhip whip = PlantWhip.held(player);
                if (action == Action.SNEAK_DOWN && whip == null) new PlantWhip(player);
                else if (action == Action.PUNCH && whip != null) whip.punch();
                else if (action == Action.SNEAK_UP && whip != null) whip.release();
                else return false;
            }
            case "Sprout" -> {
                if (action != Action.PUNCH || !player.isSneaking()) return false;
                if (!new Sprout(player).isStarted()) return false;
            }
            case "Reshape" -> {
                Reshape cast = CoreAbility.getAbility(player, Reshape.class);
                if (action == Action.SNEAK_UP && cast != null) cast.release();
                else if (action == Action.PUNCH || action == Action.SNEAK_DOWN) {
                    if (cast == null) new Reshape(player);
                    else cast.select(action == Action.SNEAK_DOWN);
                } else return false;
            }
            default -> { return false; }
        }
        if (action == Action.PUNCH && block != null) BlockSource.reserveMiningClick(player, block);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleported(PlayerTeleportEvent event) {
        Reshape cast = CoreAbility.getAbility(event.getPlayer(), Reshape.class);
        if (cast != null && event.getTo() != null) cast.teleported(event.getTo());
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
        if (player == null || cast.getBendingPlayer() == null
                || CoreAbility.getAbilities(player, cast.getClass()).size() >= 10
                || CoreAbility.getAbilities(cast.getClass()).size() >= 128
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (cast.getBendingPlayer().canPlantbend() && cast.getBendingPlayer().canBend(cast)
                    && !cast.isRemoved()) begin.run();
        } catch (RuntimeException failure) {
            if (cast.isStarted()) cast.remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    static boolean natural(PlantAbility cast, Block block) {
        return block != null && PermanentTerrain.available(cast, block);
    }
}
