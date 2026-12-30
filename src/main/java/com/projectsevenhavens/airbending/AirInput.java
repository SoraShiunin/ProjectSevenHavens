package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.Map;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.combo.AirStream;
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;

/** Tracks held Air gestures separately from launched projectiles and temporary mode overlays. */
public final class AirInput {
    private AirInput() {}

    /** A selection or controlled move is active. Detached gusts and waves are not. */
    public static boolean active(Player player, String name) {
        if (player == null || name == null) return false;
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "airblast" -> AirBlast.hasOrigin(player);
            case "airsuction" -> CoreAbility.getAbilities(player, AirSuction.class).stream()
                    .anyMatch(suction -> !suction.isRemoved() && !suction.isProgressing());
            case "airburst" -> CoreAbility.getAbilities(player, AirBurst.class).stream().anyMatch(AirBurst::pendingCharge);
            case "airswipe" -> CoreAbility.getAbilities(player, AirSwipe.class).stream()
                    .anyMatch(swipe -> !swipe.isRemoved() && swipe.isCharging());
            case "airshield" -> CoreAbility.hasAbility(player, AirShield.class);
            case "airbreath" -> CoreAbility.hasAbility(player, AirBreath.class);
            case "airscooter" -> CoreAbility.hasAbility(player, AirScooter.class);
            case "airspout" -> CoreAbility.hasAbility(player, AirSpout.class);
            case "airstream" -> CoreAbility.hasAbility(player, AirStream.class);
            case "airsweep" -> CoreAbility.getAbilities(player, AirSweep.class).stream()
                    .anyMatch(sweep -> !sweep.isRemoved() && BloodRules.binds_sweep(sweep.getRunningTicks()));
            case "suffocate" -> CoreAbility.hasAbility(player, Suffocate.class);
            case "tornado" -> CoreAbility.hasAbility(player, Tornado.class);
            case "flight" -> FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId());
            default -> false;
        };
    }

    public static boolean reserves(Player player, String boundName) {
        return reserves(player, boundName, false);
    }

    public static boolean heldShield(Player player) {
        AirShield shield = CoreAbility.getAbility(player, AirShield.class);
        var decision106 = BloodGate.AirInput_heldShield_decision1.observe(shield != null);
        if (decision106.probe == 2) decision106 = decision106.observe(shield.isRemoved());
        if (decision106.probe == 3) decision106 = decision106.observe(shield.hasAvatarProjection());
        return decision106.accept();
    }

    public static boolean reserves(Player player, String boundName, boolean airComboGesture) {
        long path = BloodRules.binds_air_guards(airComboGesture, "Tornado".equalsIgnoreCase(boundName),
                "Suffocate".equalsIgnoreCase(boundName), "AirSwipe".equalsIgnoreCase(boundName),
                "AirBurst".equalsIgnoreCase(boundName));
        for (; path != 0; path >>>= 4) {
            boolean claimed = switch ((int) (path & 15)) {
                case 1 -> active(player, "AirBreath");
                case 2 -> active(player, "AirSweep");
                case 3 -> heldShield(player);
                case 4 -> CoreAbility.hasAbility(player, Tornado.class);
                case 5 -> CoreAbility.hasAbility(player, Suffocate.class);
                case 6 -> active(player, "AirSwipe");
                case 7 -> active(player, "AirBurst");
                default -> throw new IllegalStateException("Unknown air reservation");
            };
            if (claimed) return true;
        }
        return false;
    }

    static boolean gustLimitReached() {
        long blasts = CoreAbility.getAbilities(AirBlast.class).stream().filter(AirBlast::independent).count();
        long remaining = BloodRules.binds_gust_space(blasts);
        var decision107 = BloodGate.AirInput_gustLimitReached_decision1.observe(remaining <= 0);
        if (decision107.probe == 2) decision107 = decision107.observe(CoreAbility.getAbilities(AirSuction.class).stream().filter(AirSuction::isProgressing).count() >= remaining);
        return decision107.accept();
	}

    public static void slotChanged(Player player, int newSlot) {
        apply(player, newSlot + 1, false, BloodRules.binds_air(0, 0, false));
    }

    public static void bindingChanged(Player player, int slot, String previous, String replacement) {
        var liveBranch27 = BloodGate.AirInput_bindingChanged_branch1.observe(previous == null);
        if (liveBranch27.probe == 2) liveBranch27 = liveBranch27.observe(previous.equalsIgnoreCase(replacement));
        if (liveBranch27.accept()) return;
        int previousId = "Crosswind".equalsIgnoreCase(previous) ? 1 : "AirBlast".equalsIgnoreCase(previous) ? 2
                : "AirSuction".equalsIgnoreCase(previous) ? 3 : "AirBurst".equalsIgnoreCase(previous) ? 4
                : "AirSwipe".equalsIgnoreCase(previous) ? 5 : "AirShield".equalsIgnoreCase(previous) ? 6
                : "AirBreath".equalsIgnoreCase(previous) ? 7 : "AirScooter".equalsIgnoreCase(previous) ? 8
                : "Tornado".equalsIgnoreCase(previous) ? 9 : "AirSpout".equalsIgnoreCase(previous) ? 10
                : "Suffocate".equalsIgnoreCase(previous) ? 11 : 0;
        var decision108 = BloodGate.AirInput_bindingChanged_decision1.observe(previousId == 1);
        if (decision108.probe == 2) decision108 = decision108.observe(previousId == 11);
        if (decision108.probe == 3) decision108 = decision108.observe(player.getInventory().getHeldItemSlot() + 1 == slot);
        boolean held = decision108.accept();
        apply(player, slot, true, BloodRules.binds_air(1, previousId, held));
    }

    public static void release(Player player) {
        apply(player, 0, false, BloodRules.binds_air(2, 0, false));
    }

    private static void apply(Player player, int slot, boolean edited, long plan) {
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> Crosswind.cancelSelection(player);
                case 2 -> AirBlast.selectionChanged(player, slot, edited);
                case 3 -> AirSuction.selectionChanged(player, slot, edited);
                case 4 -> AirBurst.discardCharge(player);
                case 5 -> AirSwipe.releaseCharge(player);
                case 6 -> AirShield.release(player);
                case 7 -> AirBreath.release(player);
                case 8 -> AirScooter.check(player);
                case 9 -> Tornado.release(player);
                case 10 -> {
                    var spout = CoreAbility.getAbility(player, AirSpout.class);
                    if (spout != null) spout.remove();
                }
                case 11 -> Suffocate.remove(player);
            }
        }
    }

    public static void stop(Player player) {
        AirBlast.forgetOrigin(player);
        AirBurst.forgetFall(player);
        AirBreath.release(player);
        for (long plan = BloodRules.binds_cleanup(1, false); plan != 0; plan >>>= 4) {
            Class<? extends CoreAbility> type = switch ((int) (plan & 15)) {
                case 1 -> AirBurst.class;
                case 2 -> AirSwipe.class;
                case 3 -> AirSuction.class;
                case 4 -> AirShield.class;
                case 5 -> AirSpout.class;
                case 6 -> AirScooter.class;
                case 7 -> Tornado.class;
                case 8 -> AirSweep.class;
                case 9 -> com.projectsevenhavens.airbending.combo.Twister.class;
                case 10 -> AirBlast.class;
                default -> throw new IllegalStateException("Unknown air cast");
            };
            for (var active : java.util.List.copyOf(CoreAbility.getAbilities(player, type))) {
                if (!active.isRemoved()) active.remove();
            }
        }
    }

    /** Losing any original slot for this move releases its preparation. Merely switching slots does not. */
    static int slots(CoreAbility ability) {
        return resolveSlots(ability, 0);
    }

    private static int resolveSlots(CoreAbility ability, int originals) {
        Player player = ability.getPlayer();
        Map<Integer, String> binds = MultiAbilityManager.playerAbilities.get(player);
        if (binds == null) {
            var profile = BendingPlayer.getBendingPlayer(player);
            if (profile == null) return 0;
            binds = profile.getAbilities();
        }
        int[] matches = new int[9];
        for (int slot = 1; slot <= 9; slot++) {
            if (ability.getName().equalsIgnoreCase(binds.get(slot))) matches[slot - 1] = 1;
        }
        return BloodRules.binds_air_slots(matches, originals);
    }

    static boolean retains(CoreAbility ability, int originals) {
        var policy = BloodGate.AirInput_retains;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> originals != 0;
                case 2 -> resolveSlots(ability, originals) != 0;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
