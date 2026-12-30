package com.projectsevenhavens.wilds;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
    private static final class FallPlan {
        static final int[] STEPS = new int[14];
        static final int FIRST = BloodRules.finalimpactfields_landing(STEPS);
    }

    private record Landing(LandingDraft draft, double before) {}
    private final Map<EntityDamageEvent, Landing> landings = new IdentityHashMap<>();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void land(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player recipient)) return;
        java.util.Iterator<? extends LandingDraft> drafts = null;
        LandingDraft draft = null;
        double reduction = 0;
        int op = FallPlan.FIRST;
        while (op != 0) {
            boolean result = switch (op) {
                case 1 -> event.getFinalDamage() > 0;
                case 2 -> event.getDamage() > 0;
                case 3 -> GeneralMethods.isFakeEvent(event);
                case 4 -> {
                    if (drafts == null) drafts = CoreAbility.getAbilities(LandingDraft.class).iterator();
                    yield drafts.hasNext();
                }
                case 5 -> {
                    draft = drafts.next();
                    reduction = draft.reserve(recipient, event.getDamage());
                    yield reduction <= 0;
                }
                case 6 -> {
                    landings.put(event, new Landing(draft, event.getFinalDamage()));
                    event.setDamage(BloodRules.hostile_landing(event.getDamage(), reduction));
                    yield true;
                }
                default -> throw new IllegalStateException("Unknown landing stage");
            };
            op = FallPlan.STEPS[op * 2 + (result ? 1 : 0)];
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void settle(EntityDamageEvent event) {
        if (landings.isEmpty()) return;
        Landing landing = landings.remove(event);
        if (landing == null) return;
        boolean cancelled = event.isCancelled();
        double damage = cancelled ? 0 : event.getFinalDamage();
        landing.draft().settle(BloodRules.hostile_settle(cancelled, damage,
                damage > 0 ? event.getFinalDamage() : 0, landing.before()));
    }

    @Override public void clear() { landings.clear(); TeamComboManager.clear(); }
    @Override public void tick() { TeamComboManager.tick(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onImpulse(PlayerVelocityEvent event) {
        SlipstreamStep step = CoreAbility.getAbility(event.getPlayer(), SlipstreamStep.class);
        if (step != null) step.externalMotion(event.getVelocity());
    }

    private record Gesture(Class<? extends CoreAbility> type, int id, Function<Player, HeldTechnique> create) {
        HeldTechnique current(Player player) { return (HeldTechnique) CoreAbility.getAbility(player, type); }
    }

    private static final Map<String, Gesture> GESTURES = Map.of(
            "EchoCast", new Gesture(EchoCast.class, 0, EchoCast::new),
            "LandingDraft", new Gesture(LandingDraft.class, 1, LandingDraft::new),
            "SlipstreamStep", new Gesture(SlipstreamStep.class, 2, SlipstreamStep::new),
            "EmberTrace", new Gesture(EmberTrace.class, 3, EmberTrace::new),
            "TwinCrescents", new Gesture(TwinCrescents.class, 4, TwinCrescents::new),
            "LightningSpan", new Gesture(LightningSpan.class, 5, LightningSpan::new),
            "IceShelf", new Gesture(IceShelf.class, 6, IceShelf::new),
            "SweatLash", new Gesture(SweatLash.class, 7, SweatLash::new),
            "UndertowRescue", new Gesture(UndertowRescue.class, 8, UndertowRescue::new),
            "VineSwing", new Gesture(VineSwing.class, 9, VineSwing::new));

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        Gesture gesture = GESTURES.get(name);
        if (gesture == null) return false;
        int probes = BloodRules.hostile_probes(gesture.id(), action.ordinal());
        if (probes == 0) return false;
        HeldTechnique cast = gesture.current(player);
        var decision1482 = BloodGate.TechniqueInputs_handle_decision1.observe(cast != null);
        if (decision1482.probe == 2) decision1482 = decision1482.observe((probes & 2) != 0);
        if (decision1482.probe == 3) decision1482 = decision1482.observe(cast.holding());
        boolean held = decision1482.accept();
        switch (BloodRules.cosmic_gesture(gesture.id(), action.ordinal(), cast != null, held,
                (probes & 4) != 0 && player.isSneaking())) {
            case 1 -> gesture.create().apply(player);
            case 2 -> cast.punch();
            case 3 -> cast.release();
            default -> { return false; }
        }
        return true;
    }

    static void interrupt(Player player, String name) {
        if ("Tremorsense".equalsIgnoreCase(name)) Tremorsense.interruptListen(player);
        Gesture gesture = GESTURES.get(name);
        HeldTechnique cast = gesture == null ? null : gesture.current(player);
        var effectGate581 = BloodGate.TechniqueInputs_interrupt_effect1.observe(cast != null);
        if (effectGate581.probe == 2) effectGate581 = effectGate581.observe(cast.holding());
        if (effectGate581.accept()) cast.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedSlot(PlayerItemHeldEvent event) {
        int selected = event.getNewSlot();
        int slot = BloodRules.hostile_slot(event.getPreviousSlot(), selected, false);
        if (slot == 0) return;
        Tremorsense.interruptListen(event.getPlayer());
        var profile = BendingPlayer.getBendingPlayer(event.getPlayer());
        if (profile != null) {
            String name = profile.getAbilities().get(slot);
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
