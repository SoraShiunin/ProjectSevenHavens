package com.projectsevenhavens.chiblocking;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.chiblocking.passive.Dodging;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.WildsInput;

public final class ToolsInputs implements WildsInput {
    private record Opening(Player player, Class<?> type) { }
    private static final Set<Opening> OPENING = new HashSet<>();

    /** A paid, detached volley can outlive its cooldown. Do not lose its ropes, arrows or restraints. */
    static void openVolley(CoreAbility cast, Runnable launch) {
        Player player = cast.getPlayer();
        if (player == null || cast.getBendingPlayer() == null || CoreAbility.getAbilities(cast.getClass()).size() >= 128
                || CoreAbility.getAbilities(player, cast.getClass()).size() >= 4) return;
        Opening key = new Opening(player, cast.getClass());
        if (!OPENING.add(key)) return;
        try {
            if (cast.getBendingPlayer().canBend(cast) && !cast.isRemoved()) launch.run();
        } catch (RuntimeException error) {
            if (cast.isStarted()) cast.remove();
            throw error;
        } finally {
            OPENING.remove(key);
        }
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.PUNCH) {
            switch (name) {
                case "Bola" -> Bola.punch(player);
                case "DaggerThrow" -> DaggerThrow.punch(player);
                case "QuickHands" -> new QuickHands(player, false);
                default -> { return false; }
            }
        } else if (action == Action.SNEAK_DOWN && "DaggerThrow".equals(name)) {
            DaggerThrow.cycle(player);
        } else if (action == Action.SNEAK_DOWN && "QuickHands".equals(name)) {
            new QuickHands(player, true);
        } else if (action == Action.SNEAK_UP) {
            QuickHands craft = CoreAbility.getAbility(player, QuickHands.class);
            if (craft == null || !craft.crafting()) return false;
            craft.remove();
        } else return false;
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void dodge(EntityDamageByEntityEvent event) {
        Dodging.defend(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void impact(ProjectileHitEvent event) {
        if (DaggerThrow.head(event.getEntity())) DaggerThrow.hit(event);
    }

    // An arrow is strictly a physical flight body. Damage, ammunition effects and fire are cast-owned.
    @EventHandler(priority = EventPriority.LOWEST)
    public void nativeHit(EntityDamageByEntityEvent event) {
        if (DaggerThrow.head(event.getDamager())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void nativeFire(EntityCombustByEntityEvent event) {
        if (DaggerThrow.head(event.getCombuster())) event.setCancelled(true);
    }

    private static boolean temporaryFire(Block block) {
        TempBlock layer = block == null ? null : TempBlock.get(block);
        return layer != null && layer.getAbility().orElse(null) instanceof DaggerThrow;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void spread(BlockIgniteEvent event) {
        if (DaggerThrow.head(event.getIgnitingEntity()) || temporaryFire(event.getIgnitingBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void burn(BlockBurnEvent event) {
        if (temporaryFire(event.getIgnitingBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void nativeDrop(EntityDropItemEvent event) {
        if (DaggerThrow.head(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void pickup(PlayerPickupArrowEvent event) {
        if (DaggerThrow.head(event.getArrow())) event.setCancelled(true);
    }

    @Override public void leave(Player player) {
        DaggerThrow.forget(player);
        for (var type : List.of(Bola.class, DaggerThrow.class, QuickHands.class))
            for (var cast : List.copyOf(CoreAbility.getAbilities(player, type))) cast.remove();
    }

    @Override public void clear() {
        DaggerThrow.clearModes();
        for (var type : List.of(Bola.class, DaggerThrow.class, QuickHands.class))
            for (var cast : List.copyOf(CoreAbility.getAbilities(type))) cast.remove();
    }
}
