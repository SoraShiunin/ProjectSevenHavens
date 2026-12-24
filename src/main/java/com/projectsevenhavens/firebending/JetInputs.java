package com.projectsevenhavens.firebending;

import java.util.List;
import java.util.function.BooleanSupplier;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.firebending.combustion.JetsCombustion;
import com.projectsevenhavens.firebending.combo.TurboJet;
import com.projectsevenhavens.firebending.lightning.ChargeBolt;
import com.projectsevenhavens.firebending.lightning.Electrify;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.wilds.WildsInput;

public final class JetInputs implements WildsInput {
    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        switch (name) {
            case "Jets" -> {
                if (action == Action.SNEAK_DOWN) new Jets(player);
                else if (action == Action.SNEAK_UP) {
                    Jets jet = CoreAbility.getAbility(player, Jets.class);
                    if (jet == null) return false;
                    jet.remove();
                } else return false;
            }
            case "JetsCombustion" -> {
                if (action != Action.SNEAK_DOWN && action != Action.SNEAK_UP) return false;
                JetsCombustion dash = CoreAbility.getAbility(player, JetsCombustion.class);
                if (action == Action.SNEAK_DOWN) {
                    if (dash == null) new JetsCombustion(player);
                    else dash.arm();
                } else {
                    if (dash == null) return false;
                    dash.boost();
                }
            }
            case "ChargeBolt" -> {
                if (action == Action.SNEAK_DOWN) new ChargeBolt(player);
                else if (action == Action.PUNCH || action == Action.SNEAK_UP) {
                    ChargeBolt bolts = CoreAbility.getAbility(player, ChargeBolt.class);
                    if (bolts == null || bolts.remaining() == 0) return false;
                    bolts.fire(action == Action.SNEAK_UP);
                } else return false;
            }
            case "Electrify" -> {
                if (action != Action.PUNCH) return false;
                new Electrify(player);
            }
            default -> { return false; }
        }
        return true;
    }

    @Override public void leave(Player player) {
        stopThrust(player);
        TurboJet hop = CoreAbility.getAbility(player, TurboJet.class);
        if (hop != null) hop.remove();
        for (var field : List.copyOf(CoreAbility.getAbilities(player, Electrify.class))) field.remove();
        ChargeBolt volley = CoreAbility.getAbility(player, ChargeBolt.class);
        if (volley != null) volley.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        // A teleport must not count towards a combustion landing or carry its fall guard.
        Location to = event.getTo();
        if (to != null && (event.getFrom().getWorld() != to.getWorld() || event.getFrom().distanceSquared(to) > .000001))
            stopThrust(event.getPlayer());
    }

    private void stopThrust(Player player) {
        Jets jets = CoreAbility.getAbility(player, Jets.class);
        if (jets != null) jets.remove();
        JetsCombustion dash = CoreAbility.getAbility(player, JetsCombustion.class);
        if (dash != null) dash.remove();
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() || !(event.getEntity() instanceof Player player)) return;
        Jets jets = CoreAbility.getAbility(player, Jets.class);
        if (jets != null && jets.ownsGlide()) event.setCancelled(true);
    }

    /** No persistent flight permission or post-release fall immunity. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)
                || GeneralMethods.isFakeEvent(event)) return;
        Jets jets = CoreAbility.getAbility(player, Jets.class);
        JetsCombustion dash = CoreAbility.getAbility(player, JetsCombustion.class);
        if (jets != null && jets.powered() || dash != null && dash.powered()) {
            Shockwave.forgetLanding(player);
            event.setCancelled(true);
        }
    }

    public static boolean available(FireAbility cast) {
        Player player = cast.getPlayer();
        return !CoreAbility.hasAbility(player, FireJet.class) && !CoreAbility.hasAbility(player, FireSki.class)
                && (cast instanceof Jets || !CoreAbility.hasAbility(player, Jets.class))
                && (cast instanceof JetsCombustion || !CoreAbility.hasAbility(player, JetsCombustion.class))
                && (cast instanceof TurboJet || !CoreAbility.hasAbility(player, TurboJet.class));
    }

    /** Only an accepted impulse can commit the cost, including a listener-modified route. */
    public static boolean thrust(FireAbility cast, Vector motion, BooleanSupplier commit) {
        return thrust(cast, motion, actual -> commit.getAsBoolean());
    }

    public static boolean thrust(FireAbility cast, Vector motion, java.util.function.Predicate<Vector> commit) {
        Player player = cast.getPlayer();
        Location origin = player.getLocation();
        return available(cast) && motion.lengthSquared() > .000001 && CastChecks.canMove(cast, player, motion)
                && GeneralMethods.tryDirectMotion(cast, player, motion, (entity, actual) ->
                    entity == player && actual.lengthSquared() > .000001 && CastChecks.active(cast)
                    && player.getWorld() == origin.getWorld() && player.getLocation().distanceSquared(origin) < .000001
                    && available(cast) && CastChecks.canMove(cast, player, actual) && CastChecks.active(cast)
                    && commit.test(actual)
                    && CastChecks.active(cast));
    }
}
