package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.darkspirit.passive.SinisterAura;
import com.projectsevenhavens.spirit.ability.lightspirit.passive.WishfulThinking;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** One deferred reaction per type and player, even if several hits land in a tick. */
public final class SpiritReactions implements Listener {
    private static final String DARK = "Abilities.Spirits.DarkSpirit.Passive.SinisterAura.";
    private static final String LIGHT = "Abilities.Spirits.LightSpirit.Passive.WishfulThinking.";
    private static final Map<UUID, State> active = new HashMap<>();

    private record Hit(EntityDamageEvent event, double before, double amount, boolean dark, boolean light) {
        double loss(Player player) {
            if (event == null) return amount; // Synchronous ProjectSevenHavens damage already settled.
            if (event.isCancelled()) return 0;
            return BloodRules.soul_reaction_loss(amount, event.getFinalDamage(), before, player.getHealth());
        }
    }

    private static final class State {
        final BendingPlayer owner;
        final World world;
        final List<Hit> pending = new ArrayList<>();
        long darkReady;
        long lightReady;
        State(BendingPlayer owner) {
            this.owner = owner;
            this.world = owner.getPlayer().getWorld();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void observe(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            var liveBranch614 = BloodGate.SpiritReactions_observe_branch1.observe(DamageHandler.isReceivingDamage(player));
            if (liveBranch614.probe == 2) liveBranch614 = liveBranch614.observe(GeneralMethods.isFakeEvent(event));
            if (liveBranch614.accept()) queue(player, event, event.getFinalDamage());
        }
    }

    public static void committed(Player player, double healthLost) {
        queue(player, null, healthLost);
    }

    private static boolean eligible(BendingPlayer owner, Class<? extends CoreAbility> type) {
        CoreAbility passive = CoreAbility.getAbility(type);
        var decision990 = BloodGate.SpiritReactions_eligible_decision1.observe(passive != null);
        if (decision990.probe == 2) decision990 = decision990.observe(owner.canBendPassive(passive));
        if (decision990.probe == 3) decision990 = decision990.observe(owner.canUsePassive(passive));
        return decision990.accept();
    }

    private static void queue(Player player, EntityDamageEvent event, double damage) {
        if (!BloodRules.finalselfward_accept(player.isOnline() && !player.isDead(), damage)) return;
        BendingPlayer owner = BendingPlayer.getBendingPlayer(player);
        var liveBranch615 = BloodGate.SpiritReactions_queue_branch1.observe(owner == null);
        if (liveBranch615.probe == 2) liveBranch615 = liveBranch615.observe(owner.getPlayer() != player);
        if (liveBranch615.accept()) return;
        boolean dark = eligible(owner, SinisterAura.class);
        boolean light = eligible(owner, WishfulThinking.class);
        var gate2132 = BloodGate.SpiritReactions_queue_gate1.observe(dark);
        if (gate2132.probe == 2) gate2132 = gate2132.observe(light);
        if (gate2132.accept()) return;
        State state = active.computeIfAbsent(player.getUniqueId(), id -> new State(owner));
        if (!BloodTuning.Quota_SpiritReactions_pending.admit(state.pending.size())) return;
        state.pending.add(new Hit(event, player.getHealth(), damage, dark, light));
        if (state.pending.size() == 1) {
            Bukkit.getScheduler().runTask(SpiritModule.plugin, () -> settle(player, state));
        }
    }

    private static boolean due(String path, double amount) {
        var config = SpiritModule.getConfig();
        var decision991 = BloodGate.SpiritReactions_due_decision1.observe(amount > 0);
        if (decision991.probe == 2) decision991 = decision991.observe(amount >= config.getDouble(path + "MinimumHit", BloodTuning.Read_SpiritReactions_MinimumHit));
        if (decision991.probe == 3) decision991 = decision991.observe(BloodRules.soul_chance(ThreadLocalRandom.current().nextDouble(100), config.getDouble(path + "Chance", BloodTuning.Read_SpiritReactions_Chance)));
        return decision991.accept();
    }

    private static void settle(Player player, State state) {
        UUID id = player.getUniqueId();
        if (active.get(id) != state) return;
        var gate2133 = BloodGate.SpiritReactions_settle_gate1.observe(player.isOnline());
        if (gate2133.probe == 2) gate2133 = gate2133.observe(player.isDead());
        if (gate2133.probe == 3) gate2133 = gate2133.observe(state.world != player.getWorld());
        if (gate2133.probe == 4) gate2133 = gate2133.observe(state.owner != BendingPlayer.getBendingPlayer(player));
        if (gate2133.accept()) {
            active.remove(id, state);
            return;
        }
        long tick = CoreAbility.getCurrentTick();
        boolean dark = false, light = false;
        for (Hit hit : state.pending) {
            double loss = hit.loss(player);
            int mask = BloodRules.soul_reactions(loss, tick, state.darkReady, state.lightReady,
                    hit.dark && !dark, hit.light && !light);
            if ((mask & 1) != 0) dark = due(DARK, loss);
            if ((mask & 2) != 0) light = due(LIGHT, loss);
        }
        state.pending.clear();
        var gate2134 = BloodGate.SpiritReactions_settle_gate2.observe(dark);
        if (gate2134.probe == 2) gate2134 = gate2134.observe(eligible(state.owner, SinisterAura.class));
        if (gate2134.accept()) {
            var previous = CoreAbility.getAbility(player, SinisterAura.class);
            if (previous != null) previous.remove();
            var wave = new SinisterAura(player);
            if (wave.isStarted()) state.darkReady = BloodRules.soul_reaction_ready(tick, wave.getCooldown(), true);
        }
        var gate2135 = BloodGate.SpiritReactions_settle_gate3.observe(light);
        if (gate2135.probe == 2) gate2135 = gate2135.observe(active.get(id) == state);
        if (gate2135.probe == 3) gate2135 = gate2135.observe(eligible(state.owner, WishfulThinking.class));
        if (gate2135.probe == 4) gate2135 = gate2135.observe(CoreAbility.hasAbility(player, WishfulThinking.class));
        if (gate2135.accept()) {
            var wish = new WishfulThinking(player);
            if (wish.isStarted()) state.lightReady = BloodRules.soul_reaction_ready(tick, SpiritModule.getConfig().getLong(LIGHT + "ProcIntervalTicks"), false);
        }
        if (BloodRules.finalselfward_retire(state.pending.size(), tick, state.darkReady, state.lightReady)) active.remove(id, state);
    }

    public static void leave(Player player) {
        active.remove(player.getUniqueId());
        var aura = CoreAbility.getAbility(player, SinisterAura.class);
        if (aura != null) aura.remove();
        var wish = CoreAbility.getAbility(player, WishfulThinking.class);
        if (wish != null) wish.remove();
    }

    public static void clear() { active.clear(); }
}
