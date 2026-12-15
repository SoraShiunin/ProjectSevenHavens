package com.projectsevenhavens.airbending;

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
                    .anyMatch(sweep -> !sweep.isRemoved() && sweep.getRunningTicks() < 8);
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
        return shield != null && !shield.isRemoved() && !shield.hasAvatarProjection();
    }

    public static boolean reserves(Player player, String boundName, boolean airComboGesture) {
        if (active(player, "AirBreath") || active(player, "AirSweep")) return true;
        if (!airComboGesture && heldShield(player)) return true;
        if (!airComboGesture && !"Tornado".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, Tornado.class)) return true;
        if (!"Suffocate".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, Suffocate.class)) return true;
        return !"AirSwipe".equalsIgnoreCase(boundName) && active(player, "AirSwipe")
                || !"AirBurst".equalsIgnoreCase(boundName) && active(player, "AirBurst");
    }

    static boolean gustLimitReached() {
		long blasts = CoreAbility.getAbilities(AirBlast.class).stream().filter(AirBlast::independent).count();
		return blasts >= 256 || blasts + CoreAbility.getAbilities(AirSuction.class).stream().filter(AirSuction::isProgressing).count() >= 256;
	}

	public static void slotChanged(Player player, int newSlot) {
		Crosswind.cancelSelection(player);
		AirBlast.selectionChanged(player, newSlot + 1, false);
		AirSuction.selectionChanged(player, newSlot + 1, false);
	}

	public static void bindingChanged(Player player, int slot, String previous, String replacement) {
		if (previous == null || previous.equalsIgnoreCase(replacement)) return;
		if ("Crosswind".equalsIgnoreCase(previous) && player.getInventory().getHeldItemSlot() + 1 == slot) Crosswind.cancelSelection(player);
		if ("AirBlast".equalsIgnoreCase(previous)) AirBlast.selectionChanged(player, slot, true);
		else if ("AirSuction".equalsIgnoreCase(previous)) AirSuction.selectionChanged(player, slot, true);
		else if ("AirBurst".equalsIgnoreCase(previous)) AirBurst.discardCharge(player);
		else if ("AirSwipe".equalsIgnoreCase(previous)) AirSwipe.releaseCharge(player);
		else if ("AirShield".equalsIgnoreCase(previous)) AirShield.release(player);
		else if ("AirBreath".equalsIgnoreCase(previous)) AirBreath.release(player);
		else if ("AirScooter".equalsIgnoreCase(previous)) AirScooter.check(player);
		else if ("Tornado".equalsIgnoreCase(previous)) Tornado.release(player);
		else if ("AirSpout".equalsIgnoreCase(previous)) {
			var spout = CoreAbility.getAbility(player, AirSpout.class);
			if (spout != null) spout.remove();
		} else if ("Suffocate".equalsIgnoreCase(previous) && player.getInventory().getHeldItemSlot() + 1 == slot) {
			Suffocate.remove(player);
		}
	}

	public static void release(Player player) {
        AirShield.release(player);
        Tornado.release(player);
    }

    public static void stop(Player player) {
        AirBlast.forgetOrigin(player);
        AirBurst.forgetFall(player);
        AirBreath.release(player);
        for (var type : java.util.List.<Class<? extends CoreAbility>>of(AirBurst.class, AirSwipe.class, AirSuction.class,
                AirShield.class, AirSpout.class, AirScooter.class, Tornado.class, AirSweep.class,
                com.projectsevenhavens.airbending.combo.Twister.class, AirBlast.class)) {
            for (var active : java.util.List.copyOf(CoreAbility.getAbilities(player, type))) {
                if (!active.isRemoved()) active.remove();
            }
        }
    }

    /** Losing any original slot for this move releases its preparation. Merely switching slots does not. */
    static int slots(CoreAbility ability) {
        Player player = ability.getPlayer();
        Map<Integer, String> binds = MultiAbilityManager.playerAbilities.get(player);
        if (binds == null) {
            var profile = BendingPlayer.getBendingPlayer(player);
            if (profile == null) return 0;
            binds = profile.getAbilities();
        }
        int mask = 0;
        for (int slot = 1; slot <= 9; slot++) {
            if (ability.getName().equalsIgnoreCase(binds.get(slot))) mask |= 1 << (slot - 1);
        }
        return mask;
    }

    static boolean retains(CoreAbility ability, int originals) {
        return originals != 0 && (slots(ability) & originals) == originals;
    }
}
