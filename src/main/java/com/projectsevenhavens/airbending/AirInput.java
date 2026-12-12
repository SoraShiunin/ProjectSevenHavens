package com.projectsevenhavens.airbending;

import java.util.Map;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.combo.AirSweep;

/** Tracks held Air gestures separately from launched projectiles and temporary mode overlays. */
public final class AirInput {
    private AirInput() {}

    public static boolean reserves(Player player, String boundName) {
        return reserves(player, boundName, false);
    }

    public static boolean reserves(Player player, String boundName, boolean twisterFinish) {
        if (CoreAbility.hasAbility(player, AirBreath.class)) return true;
        for (var sweep : CoreAbility.getAbilities(player, AirSweep.class)) {
            if (!sweep.isRemoved() && sweep.getRunningTicks() < 8) return true;
        }
        if (!twisterFinish && !"Tornado".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, Tornado.class)) return true;
        if (!"Suffocate".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, Suffocate.class)) return true;
        if (!"AirSwipe".equalsIgnoreCase(boundName)) {
            for (var swipe : CoreAbility.getAbilities(player, AirSwipe.class)) {
                if (swipe.isCharging() && !swipe.isRemoved()) return true;
            }
        }
        if (!"AirBurst".equalsIgnoreCase(boundName)) {
            for (var burst : CoreAbility.getAbilities(player, AirBurst.class)) {
                if (burst.pendingCharge()) return true;
            }
        }
        return false;
    }

    static boolean gustLimitReached() {
		long blasts = CoreAbility.getAbilities(AirBlast.class).stream().filter(AirBlast::independent).count();
		return blasts >= 256 || blasts + CoreAbility.getAbilities(AirSuction.class).stream().filter(AirSuction::isProgressing).count() >= 256;
	}

	public static void slotChanged(Player player, int newSlot) {
		AirBlast.selectionChanged(player, newSlot + 1, false);
		AirSuction.selectionChanged(player, newSlot + 1, false);
	}

	public static void bindingChanged(Player player, int slot, String previous, String replacement) {
		if (previous == null || previous.equalsIgnoreCase(replacement)) return;
		if ("AirBlast".equalsIgnoreCase(previous)) AirBlast.selectionChanged(player, slot, true);
		else if ("AirSuction".equalsIgnoreCase(previous)) AirSuction.selectionChanged(player, slot, true);
		else if ("AirBurst".equalsIgnoreCase(previous)) AirBurst.discardCharge(player);
		else if ("AirSwipe".equalsIgnoreCase(previous)) AirSwipe.releaseCharge(player);
		else if ("AirShield".equalsIgnoreCase(previous)) AirShield.release(player);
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
