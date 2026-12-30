package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private static final int CONTROL = 0, RIP = 1;
    private static final int CONSUME = 1, START = 2, PUNCH = 3, RELEASE = 4;
    private record Collapse(World world, long until) {}
    private static final Map<Player, Collapse> COLLAPSED = new IdentityHashMap<>();
    private final Set<EntityDamageByEntityEvent> suppressed = Collections.newSetFromMap(new WeakHashMap<>());

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        boolean controlInput = "BloodControl".equalsIgnoreCase(name);
        var decision1153 = BloodGate.BloodInputs_handle_decision1.observe(controlInput);
        if (decision1153.probe == 2) decision1153 = decision1153.observe("BloodRip".equalsIgnoreCase(name));
        if (decision1153.accept()) return false;
        BloodControl control = controlInput ? CoreAbility.getAbility(player, BloodControl.class) : null;
        int transition = BloodRules.pulse_input(controlInput ? CONTROL : RIP, action == Action.PUNCH,
                action == Action.SNEAK_DOWN, action == Action.SNEAK_UP, control != null, false);
        switch (transition) {
            case CONSUME -> { return true; }
            case START -> {
                if (controlInput) new BloodControl(player);
                else new BloodRip(player);
            }
            case PUNCH -> control.punch();
            case RELEASE -> {
                var cast = CoreAbility.getAbility(player, BloodRip.class);
                if (cast != null) cast.release();
            }
            default -> { return false; }
        }
        return true;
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
        long plan = BloodRules.binds_melee(event.getEntity() instanceof LivingEntity, source instanceof Player);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> { if (DamageHandler.isReceivingDamage((LivingEntity) event.getEntity())) return; }
                case 2 -> { if (BloodControl.compelled(source, (LivingEntity) event.getEntity())) return; }
                case 3 -> {
                    if (held(source)) {
                        suppressed.add(event);
                        return;
                    }
                }
                case 4 -> {
                    var control = CoreAbility.getAbility((Player) source, BloodControl.class);
                    var liveBranch702 = BloodGate.BloodInputs_markMelee_branch1.observe(control != null);
                    if (liveBranch702.probe == 2) liveBranch702 = liveBranch702.observe(Wilds.flag(control, "suppresses-melee", BloodTuning.Wilds_BloodInputs_SuppressesMelee));
                    if (liveBranch702.accept())
                        suppressed.add(event);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void suppressMelee(EntityDamageByEntityEvent event) {
        if (suppressed.remove(event)) event.setCancelled(true);
    }

    public static void collapse(BloodControl cast, int ticks) {
        if (!CastChecks.active(cast)) return;
        Player player = cast.getPlayer();
        CastChecks.moveSelf(cast, new Vector());
        var gate2392 = BloodGate.BloodInputs_collapse_gate1.observe(CastChecks.active(cast));
        if (gate2392.probe == 2) gate2392 = gate2392.observe(COLLAPSED.containsKey(player));
        if (gate2392.accept()) return;
        COLLAPSED.put(player, new Collapse(player.getWorld(), BloodRules.binds_deadline(CoreAbility.getCurrentTick(), ticks)));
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
            long plan = BloodRules.binds_collapse(CoreAbility.getCurrentTick(), state.until());
            for (; plan != 0; plan >>>= 4) {
                int action = (int) (plan & 15);
                var gate2393 = BloodGate.BloodInputs_tick_gate1.observe(action == 1);
                if (gate2393.probe == 2) gate2393 = gate2393.observe(action == 2);
                if (gate2393.probe == 3) gate2393 = gate2393.observe(player.isOnline());
                if (gate2393.probe == 4) gate2393 = gate2393.observe(action == 3);
                if (gate2393.probe == 5) gate2393 = gate2393.observe(player.isDead());
                if (gate2393.probe == 6) gate2393 = gate2393.observe(action == 4);
                if (gate2393.probe == 7) gate2393 = gate2393.observe(player.getWorld() != state.world());
                if (gate2393.accept()) {
                    recover(player);
                    break;
                }
                var gate2394 = BloodGate.BloodInputs_tick_gate2.observe(action == 5);
                if (gate2394.probe == 2) gate2394 = gate2394.observe(action == 6);
                if (gate2394.accept()) {
                    int amplifier = (int) ((plan >>> 4) & 15);
                    if (action == 5) SpiritBuffs.maintain(player, state, PotionEffectType.SLOWNESS, amplifier);
                    else if (COLLAPSED.get(player) == state) SpiritBuffs.maintain(player, state, PotionEffectType.MINING_FATIGUE, amplifier);
                    plan >>>= 4;
                }
            }
        }
    }

    @Override public void leave(Player player) {
        BloodControl.releaseBody(player);
        recover(player);
        removeCasts(player, false);
    }

    private static void removeCasts(Player player, boolean all) {
        for (long plan = BloodRules.binds_cleanup(6, false); plan != 0; plan >>>= 4) {
            Class<? extends CoreAbility> type = switch ((int) (plan & 15)) {
                case 1 -> BloodControl.class;
                case 2 -> BloodRip.class;
                case 3 -> Siphon.class;
                default -> throw new IllegalStateException("Unknown blood cast");
            };
            var casts = all ? CoreAbility.getAbilities(type) : CoreAbility.getAbilities(player, type);
            for (var cast : List.copyOf(casts)) {
                var effectGate462 = BloodGate.BloodInputs_removeCasts_effect1.observe(all);
                if (effectGate462.probe == 2) effectGate462 = effectGate462.observe(cast.getPlayer() == player);
                if (effectGate462.accept()) cast.remove();
            }
        }
    }

    @Override public void clear() {
        removeCasts(null, true);
        for (var player : List.copyOf(COLLAPSED.keySet())) recover(player);
        suppressed.clear();
    }
}
