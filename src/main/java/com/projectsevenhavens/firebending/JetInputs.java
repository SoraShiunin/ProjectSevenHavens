package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        int kind = switch (name) {
            case "Jets" -> 1;
            case "JetsCombustion" -> 2;
            case "ChargeBolt" -> 3;
            case "Electrify" -> 4;
            default -> 0;
        };
        if (kind == 0) return false;
        boolean down = action == Action.SNEAK_DOWN, up = action == Action.SNEAK_UP, punch = action == Action.PUNCH;
        Jets jets = kind == 1 && up ? CoreAbility.getAbility(player, Jets.class) : null;
        JetsCombustion dash = kind == 2 && (down || up) ? CoreAbility.getAbility(player, JetsCombustion.class) : null;
        ChargeBolt volley = kind == 3 && (punch || up) ? CoreAbility.getAbility(player, ChargeBolt.class) : null;
        switch (BloodRules.heat_jet_input(kind, down, up, punch, jets != null || dash != null || volley != null,
                volley == null ? 0 : volley.remaining())) {
            case 1 -> new Jets(player);
            case 2 -> jets.remove();
            case 3 -> new JetsCombustion(player);
            case 4 -> dash.arm();
            case 5 -> dash.boost();
            case 6 -> new ChargeBolt(player);
            case 7 -> volley.fire(false);
            case 8 -> volley.fire(true);
            case 9 -> new Electrify(player);
            default -> { return false; }
        }
        return true;
    }

    @Override public void leave(Player player) {
        stop(player, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to == null) return;
        Location from = event.getFrom();
        boolean crossed = from.getWorld() != to.getWorld();
        if (BloodRules.binds_displacement(true, crossed, crossed ? 0 : from.distanceSquared(to))) stop(event.getPlayer(), true);
    }

    private void stop(Player player, boolean teleport) {
        for (long plan = BloodRules.binds_cleanup(4, teleport); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> {
                    var jets = CoreAbility.getAbility(player, Jets.class);
                    if (jets != null) jets.remove();
                }
                case 2 -> {
                    var dash = CoreAbility.getAbility(player, JetsCombustion.class);
                    if (dash != null) dash.remove();
                }
                case 3 -> {
                    var hop = CoreAbility.getAbility(player, TurboJet.class);
                    if (hop != null) hop.remove();
                }
                case 4 -> {
                    for (var field : List.copyOf(CoreAbility.getAbilities(player, Electrify.class))) field.remove();
                }
                case 5 -> {
                    var volley = CoreAbility.getAbility(player, ChargeBolt.class);
                    if (volley != null) volley.remove();
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() || !(event.getEntity() instanceof Player player)) return;
        Jets jets = CoreAbility.getAbility(player, Jets.class);
        var liveBranch466 = BloodGate.JetInputs_onGlide_branch1.observe(jets != null);
        if (liveBranch466.probe == 2) liveBranch466 = liveBranch466.observe(jets.ownsGlide());
        if (liveBranch466.accept()) event.setCancelled(true);
    }

    /** No persistent flight permission or post-release fall immunity. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)
                || GeneralMethods.isFakeEvent(event)) return;
        Jets jets = CoreAbility.getAbility(player, Jets.class);
        JetsCombustion dash = CoreAbility.getAbility(player, JetsCombustion.class);
        for (long checks = BloodRules.binds_fall(jets != null, dash != null); checks != 0; checks >>>= 4) {
            if ((checks & 15) == 1 ? jets.powered() : dash.powered()) {
                Shockwave.forgetLanding(player);
                event.setCancelled(true);
                return;
            }
        }
    }

    public static boolean available(FireAbility cast) {
        Player player = cast.getPlayer();
        int kind = cast instanceof Jets ? 1 : cast instanceof JetsCombustion ? 2 : cast instanceof TurboJet ? 3 : 0;
        return BloodRules.heat_can_thrust(kind, CoreAbility.hasAbility(player, FireJet.class),
                CoreAbility.hasAbility(player, FireSki.class), CoreAbility.hasAbility(player, Jets.class),
                CoreAbility.hasAbility(player, JetsCombustion.class), CoreAbility.hasAbility(player, TurboJet.class));
    }

    /** Only an accepted impulse can commit the cost, including a listener-modified route. */
    public static boolean thrust(FireAbility cast, Vector motion, BooleanSupplier commit) {
        return thrust(cast, motion, actual -> commit.getAsBoolean());
    }

    public static boolean thrust(FireAbility cast, Vector motion, java.util.function.Predicate<Vector> commit) {
        Player player = cast.getPlayer();
        Location origin = player.getLocation();
        var decision722 = BloodGate.JetInputs_thrust_decision1.observe(available(cast));
        if (decision722.probe == 2) decision722 = decision722.observe(BloodRules.binds_impulse(motion.lengthSquared(), false) == 0);
        if (decision722.probe == 3) decision722 = decision722.observe(CastChecks.canMove(cast, player, motion));
        if (decision722.accept()) return false;
        return GeneralMethods.tryDirectMotion(cast, player, motion, (entity, actual) -> {
            if (entity != player) return false;
            long plan = BloodRules.binds_impulse(actual.lengthSquared(), true);
            if (plan == 0) return false;
            for (; plan != 0; plan >>>= 4) {
                boolean valid = switch ((int) (plan & 15)) {
                    case 1 -> CastChecks.active(cast);
                    case 2 -> {
                        boolean crossed = player.getWorld() != origin.getWorld();
                        yield BloodRules.binds_displacement(false, crossed, crossed ? 0 : player.getLocation().distanceSquared(origin));
                    }
                    case 3 -> available(cast);
                    case 4 -> CastChecks.canMove(cast, player, actual);
                    case 5 -> commit.test(actual);
                    default -> throw new IllegalStateException("Unknown jet commitment check");
                };
                if (!valid) return false;
            }
            return true;
        });
    }
}
