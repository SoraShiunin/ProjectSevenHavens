package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        var decision332 = BloodGate.ToolsInputs_openVolley_decision1.observe(player == null);
        if (decision332.probe == 2) decision332 = decision332.observe(cast.getBendingPlayer() == null);
        if (decision332.probe == 3) decision332 = decision332.observe(BloodRules.tools_volley_capacity(CoreAbility.getAbilities(cast.getClass()).size(), CoreAbility.getAbilities(player, cast.getClass()).size()));
        if (decision332.accept()) return;
        Opening key = new Opening(player, cast.getClass());
        if (!OPENING.add(key)) return;
        try {
            var effectGate82 = BloodGate.ToolsInputs_openVolley_effect1.observe(cast.getBendingPlayer().canBend(cast));
            if (effectGate82.probe == 2) effectGate82 = effectGate82.observe(cast.isRemoved());
            if (effectGate82.accept()) launch.run();
        } catch (RuntimeException error) {
            if (cast.isStarted()) cast.remove();
            throw error;
        } finally {
            OPENING.remove(key);
        }
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        switch (action.weapons(name)) {
            case BOLA -> Bola.punch(player);
            case DAGGER -> DaggerThrow.punch(player);
            case CYCLE -> DaggerThrow.cycle(player);
            case CATCH -> new QuickHands(player, false);
            case CRAFT -> new QuickHands(player, true);
            case STOP_CRAFT -> {
                QuickHands craft = CoreAbility.getAbility(player, QuickHands.class);
                var liveBranch127 = BloodGate.ToolsInputs_handle_branch1.observe(craft == null);
                if (liveBranch127.probe == 2) liveBranch127 = liveBranch127.observe(craft.crafting());
                if (liveBranch127.accept()) return false;
                craft.remove();
            }
            default -> { return false; }
        }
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
        var decision333 = BloodGate.ToolsInputs_temporaryFire_decision1.observe(layer != null);
        if (decision333.probe == 2) decision333 = decision333.observe(layer.getAbility().orElse(null) instanceof DaggerThrow);
        return decision333.accept();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void spread(BlockIgniteEvent event) {
        var effectGate83 = BloodGate.ToolsInputs_spread_effect1.observe(DaggerThrow.head(event.getIgnitingEntity()));
        if (effectGate83.probe == 2) effectGate83 = effectGate83.observe(temporaryFire(event.getIgnitingBlock()));
        if (effectGate83.accept()) event.setCancelled(true);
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
