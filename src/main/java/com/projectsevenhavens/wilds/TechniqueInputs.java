package com.projectsevenhavens.wilds;

import java.util.Map;
import java.util.IdentityHashMap;
import java.util.function.Function;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerVelocityEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.waterbending.SweatLash;
import com.projectsevenhavens.waterbending.UndertowRescue;
import com.projectsevenhavens.airbending.EchoCast;
import com.projectsevenhavens.airbending.LandingDraft;
import com.projectsevenhavens.airbending.SlipstreamStep;
import com.projectsevenhavens.firebending.EmberTrace;
import com.projectsevenhavens.firebending.TwinCrescents;
import com.projectsevenhavens.firebending.lightning.LightningSpan;
import com.projectsevenhavens.waterbending.ice.IceShelf;
import com.projectsevenhavens.waterbending.plant.VineSwing;

/** Routes accepted Sneak and Punch gestures. No extra input polling or pending-player map. */
final class TechniqueInputs implements WildsInput {
    private record Landing(LandingDraft draft, double before) {}
    private final Map<EntityDamageEvent, Landing> landings = new IdentityHashMap<>();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void land(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player recipient)
                || !(event.getFinalDamage() > 0) || !(event.getDamage() > 0) || GeneralMethods.isFakeEvent(event)) return;
        for (LandingDraft draft : CoreAbility.getAbilities(LandingDraft.class)) {
            double reduction = draft.reserve(recipient, event.getDamage());
            if (reduction <= 0) continue;
            landings.put(event, new Landing(draft, event.getFinalDamage()));
            event.setDamage(event.getDamage() - reduction);
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void settle(EntityDamageEvent event) {
        if (landings.isEmpty()) return;
        Landing landing = landings.remove(event);
        if (landing != null) landing.draft().settle(!event.isCancelled() && event.getFinalDamage() > 0
                && event.getFinalDamage() < landing.before());
    }

    @Override public void clear() { landings.clear(); TeamComboManager.clear(); }
    @Override public void tick() { TeamComboManager.tick(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onImpulse(PlayerVelocityEvent event) {
        SlipstreamStep step = CoreAbility.getAbility(event.getPlayer(), SlipstreamStep.class);
        if (step != null) step.externalMotion(event.getVelocity());
    }

    private record Gesture(Class<? extends CoreAbility> type, Action start, Function<Player, HeldTechnique> create) {
        HeldTechnique current(Player player) { return (HeldTechnique) CoreAbility.getAbility(player, type); }
    }

    private static final Map<String, Gesture> GESTURES = Map.of(
            "EchoCast", new Gesture(EchoCast.class, Action.PUNCH, EchoCast::new),
            "LandingDraft", new Gesture(LandingDraft.class, Action.PUNCH, LandingDraft::new),
            "SlipstreamStep", new Gesture(SlipstreamStep.class, Action.PUNCH, SlipstreamStep::new),
            "EmberTrace", new Gesture(EmberTrace.class, Action.SNEAK_DOWN, EmberTrace::new),
            "TwinCrescents", new Gesture(TwinCrescents.class, Action.PUNCH, TwinCrescents::new),
            "LightningSpan", new Gesture(LightningSpan.class, Action.PUNCH, LightningSpan::new),
            "IceShelf", new Gesture(IceShelf.class, Action.SNEAK_DOWN, IceShelf::new),
            "SweatLash", new Gesture(SweatLash.class, Action.SNEAK_DOWN, SweatLash::new),
            "UndertowRescue", new Gesture(UndertowRescue.class, Action.SNEAK_DOWN, UndertowRescue::new),
            "VineSwing", new Gesture(VineSwing.class, Action.SNEAK_DOWN, VineSwing::new));

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        Gesture gesture = GESTURES.get(name);
        if (gesture == null || action == Action.USE || action == Action.JUMP) return false;
        HeldTechnique cast = gesture.current(player);
        if (action == Action.SNEAK_UP) {
            if (cast == null || !cast.holding()) return false;
            cast.release();
            return true;
        }
        if (action == Action.PUNCH && gesture.type() == LandingDraft.class && !player.isSneaking()) return false;
        if (cast == null && gesture.start() == action) gesture.create().apply(player);
        else if (action == Action.PUNCH && cast != null && cast.holding()) cast.punch();
        else return false;
        return true;
    }

    static void interrupt(Player player, String name) {
        if ("Tremorsense".equalsIgnoreCase(name)) Tremorsense.interruptListen(player);
        Gesture gesture = GESTURES.get(name);
        HeldTechnique cast = gesture == null ? null : gesture.current(player);
        if (cast != null && cast.holding()) cast.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedSlot(PlayerItemHeldEvent event) {
        if (event.getNewSlot() == event.getPreviousSlot()) return;
        Tremorsense.interruptListen(event.getPlayer());
        var profile = BendingPlayer.getBendingPlayer(event.getPlayer());
        if (profile != null) {
            String name = profile.getAbilities().get(event.getPreviousSlot() + 1);
            if (name != null) interrupt(event.getPlayer(), name);
        }
    }

    @Override public void leave(Player player) {
        TeamComboManager.leave(player);
        Tremorsense.interruptListen(player);
        for (Gesture gesture : GESTURES.values()) {
            var cast = gesture.current(player);
            if (cast != null) cast.remove();
        }
    }
}
