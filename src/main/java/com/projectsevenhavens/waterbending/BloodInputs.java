package com.projectsevenhavens.waterbending;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.blood.BloodControl;
import com.projectsevenhavens.waterbending.blood.BloodRip;
import com.projectsevenhavens.waterbending.blood.Siphon;
import com.projectsevenhavens.wilds.Wilds;
import com.projectsevenhavens.wilds.WildsInput;

public final class BloodInputs implements WildsInput {
    private record Collapse(World world, long until) {}
    private static final Map<Player, Collapse> COLLAPSED = new IdentityHashMap<>();
    private final Set<EntityDamageByEntityEvent> suppressed = Collections.newSetFromMap(new WeakHashMap<>());

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if ("BloodControl".equalsIgnoreCase(name)) {
            var control = CoreAbility.getAbility(player, BloodControl.class);
            if (control == null) {
                if (action != Action.SNEAK_DOWN) return false;
                new BloodControl(player);
            } else if (action == Action.PUNCH) control.punch();
            else if (action != Action.SNEAK_DOWN && action != Action.SNEAK_UP) return false;
            return true;
        }
        if ("BloodRip".equalsIgnoreCase(name)) {
            if (action == Action.SNEAK_DOWN) new BloodRip(player);
            else if (action == Action.SNEAK_UP) {
                var cast = CoreAbility.getAbility(player, BloodRip.class);
                if (cast != null) cast.release();
            } else return false;
            return true;
        }
        return false;
    }

    /** Called before the normal bending restrictions, even when the victim has an empty hotbar. */
    public static boolean resist(Player player) { return BloodControl.resist(player); }

    public static boolean held(Entity body) {
        return BloodControl.held(body) || body instanceof Player player && COLLAPSED.containsKey(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void swing(PlayerAnimationEvent event) {
        if (event.getAnimationType() == PlayerAnimationType.ARM_SWING) resist(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        var control = CoreAbility.getAbility(event.getPlayer(), BloodControl.class);
        if (control != null) control.switched(event.getNewSlot());
        var rip = CoreAbility.getAbility(event.getPlayer(), BloodRip.class);
        if (rip != null) rip.switched(event.getNewSlot());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void died(EntityDeathEvent event) { BloodControl.releaseBody(event.getEntity()); }

    /** Capture ownership before Exit can restore the caster's ordinary bindings during this same attack. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void markMelee(EntityDamageByEntityEvent event) {
        if (event.getCause() != DamageCause.ENTITY_ATTACK && event.getCause() != DamageCause.ENTITY_SWEEP_ATTACK
                || !(event.getDamager() instanceof LivingEntity source)) return;
        if (event.getEntity() instanceof LivingEntity target
                && (DamageHandler.isReceivingDamage(target) || BloodControl.compelled(source, target))) return;
        if (held(source)) suppressed.add(event);
        else if (source instanceof Player player) {
            var control = CoreAbility.getAbility(player, BloodControl.class);
            if (control != null && Wilds.flag(control, "suppresses-melee", true)) suppressed.add(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void suppressMelee(EntityDamageByEntityEvent event) {
        if (suppressed.remove(event)) event.setCancelled(true);
    }

    public static void collapse(BloodControl cast, int ticks) {
        if (!CastChecks.active(cast)) return;
        Player player = cast.getPlayer();
        CastChecks.move(cast, player, new Vector());
        if (!CastChecks.active(cast) || COLLAPSED.containsKey(player)) return;
        COLLAPSED.put(player, new Collapse(player.getWorld(), CoreAbility.getCurrentTick() + ticks));
        ChatUtil.sendActionBar(UiColors.NEGATIVE + "BloodControl · Collapsed from hunger", player);
    }

    private static void recover(Player player) {
        var state = COLLAPSED.remove(player);
        if (state == null) return;
        SpiritBuffs.release(player, state, PotionEffectType.SLOWNESS);
        SpiritBuffs.release(player, state, PotionEffectType.MINING_FATIGUE);
    }

    @Override public void tick() {
        if (COLLAPSED.isEmpty()) return;
        for (Player player : List.copyOf(COLLAPSED.keySet())) {
            var state = COLLAPSED.get(player);
            if (state == null) continue;
            if (CoreAbility.getCurrentTick() >= state.until() || !player.isOnline()
                    || player.isDead() || player.getWorld() != state.world()) {
                recover(player);
                continue;
            }
            SpiritBuffs.maintain(player, state, PotionEffectType.SLOWNESS, 9);
            if (COLLAPSED.get(player) == state) SpiritBuffs.maintain(player, state, PotionEffectType.MINING_FATIGUE, 9);
        }
    }

    @Override public void leave(Player player) {
        BloodControl.releaseBody(player);
        recover(player);
        for (var type : List.of(BloodControl.class, BloodRip.class, Siphon.class)) {
            for (var cast : List.copyOf(CoreAbility.getAbilities(player, type))) {
                if (cast.getPlayer() == player) cast.remove();
            }
        }
    }

    @Override public void clear() {
        for (var type : List.of(BloodControl.class, BloodRip.class, Siphon.class)) {
            for (var cast : List.copyOf(CoreAbility.getAbilities(type))) cast.remove();
        }
        for (var player : List.copyOf(COLLAPSED.keySet())) recover(player);
        suppressed.clear();
    }
}
