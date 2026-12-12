package com.projectsevenhavens.spirit.listeners;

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
            return Math.min(amount, Math.min(event.getFinalDamage(), before - player.getHealth()));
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
        if (event.getEntity() instanceof Player player && !DamageHandler.isReceivingDamage(player)
                && !GeneralMethods.isFakeEvent(event)) queue(player, event, event.getFinalDamage());
    }

    public static void committed(Player player, double healthLost) {
        queue(player, null, healthLost);
    }

    private static boolean eligible(BendingPlayer owner, Class<? extends CoreAbility> type) {
        CoreAbility passive = CoreAbility.getAbility(type);
        return passive != null && owner.canBendPassive(passive) && owner.canUsePassive(passive);
    }

    private static void queue(Player player, EntityDamageEvent event, double damage) {
        if (!player.isOnline() || player.isDead() || !(damage > 0) || !Double.isFinite(damage)) return;
        BendingPlayer owner = BendingPlayer.getBendingPlayer(player);
        if (owner == null || owner.getPlayer() != player) return;
        boolean dark = eligible(owner, SinisterAura.class);
        boolean light = eligible(owner, WishfulThinking.class);
        if (!dark && !light) return;
        State state = active.computeIfAbsent(player.getUniqueId(), id -> new State(owner));
        if (state.pending.size() >= 32) return;
        state.pending.add(new Hit(event, player.getHealth(), damage, dark, light));
        if (state.pending.size() == 1) {
            Bukkit.getScheduler().runTask(SpiritModule.plugin, () -> settle(player, state));
        }
    }

    private static boolean due(String path, double amount) {
        var config = SpiritModule.getConfig();
        return amount > 0 && amount >= config.getDouble(path + "MinimumHit", 1)
                && ThreadLocalRandom.current().nextDouble(100) < Math.clamp(config.getDouble(path + "Chance", 33), 0, 100);
    }

    private static void settle(Player player, State state) {
        UUID id = player.getUniqueId();
        if (active.get(id) != state) return;
        if (!player.isOnline() || player.isDead() || state.world != player.getWorld()
                || state.owner != BendingPlayer.getBendingPlayer(player)) {
            active.remove(id, state);
            return;
        }
        long tick = CoreAbility.getCurrentTick();
        boolean dark = false, light = false;
        for (Hit hit : state.pending) {
            double loss = hit.loss(player);
            if (!Double.isFinite(loss) || !(loss > 0)) continue;
            if (hit.dark && !dark && tick >= state.darkReady) dark = due(DARK, loss);
            if (hit.light && !light && tick >= state.lightReady) light = due(LIGHT, loss);
        }
        state.pending.clear();
        if (dark && eligible(state.owner, SinisterAura.class)) {
            var previous = CoreAbility.getAbility(player, SinisterAura.class);
            if (previous != null) previous.remove();
            var wave = new SinisterAura(player);
            if (wave.isStarted()) state.darkReady = tick + Math.clamp(Math.ceilDiv(wave.getCooldown(), 50L), 0L, 1200L);
        }
        if (light && active.get(id) == state && eligible(state.owner, WishfulThinking.class)
                && !CoreAbility.hasAbility(player, WishfulThinking.class)) {
            var wish = new WishfulThinking(player);
            if (wish.isStarted()) state.lightReady = tick + Math.clamp(SpiritModule.getConfig().getLong(LIGHT + "ProcIntervalTicks"), 0L, 1200L);
        }
        if (state.pending.isEmpty() && state.darkReady <= tick && state.lightReady <= tick) active.remove(id, state);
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
