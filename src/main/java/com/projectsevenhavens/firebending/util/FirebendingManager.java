package com.projectsevenhavens.firebending.util;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.FireBreath;
import com.projectsevenhavens.firebending.FireBurst;
import com.projectsevenhavens.firebending.FireManipulation;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.FireShots;
import com.projectsevenhavens.firebending.HeatControl;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.lightning.Lightning;
import org.bukkit.entity.Player;

public class FirebendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public FirebendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	/** Only held inputs reserve gestures. Released projectiles never claim the next bind. */
	public static boolean reserves(Player player, String boundName) {
		if (CoreAbility.hasAbility(player, FireBreath.class)) return true;
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		if (charge != null && charge.isPreparing() && !"Combustion".equalsIgnoreCase(boundName)) return true;
		FireBurst burst = CoreAbility.getAbility(player, FireBurst.class);
		if (burst != null && burst.isPreparing() && !"FireBurst".equalsIgnoreCase(boundName)) return true;
		FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
		if (draw != null && draw.isPreparing() && !"FireManipulation".equalsIgnoreCase(boundName)) return true;
		return !"Lightning".equalsIgnoreCase(boundName) && CoreAbility.getAbilities(player, Lightning.class)
				.stream().anyMatch(bolt -> bolt.getState() == Lightning.State.START);
	}

	/** For combo routing before the accepted release reaches MONITOR. */
	public static boolean reservesRelease(Player player, String boundName) {
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		return charge != null && charge.waitsAfterRelease() && !"Combustion".equalsIgnoreCase(boundName);
	}

	public static void release(Player player) {
		HeatControl heat = CoreAbility.getAbility(player, HeatControl.class);
		if (heat != null) heat.remove();
		Lightning.release(player);
		FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
		if (draw != null) draw.release();
		FireBlastCharged.release(player);
		FireShield shield = CoreAbility.getAbility(player, FireShield.class);
		if (shield != null && shield.isShield()) shield.remove();
		FireBreath breath = CoreAbility.getAbility(player, FireBreath.class);
		if (breath != null) breath.remove();
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		if (charge != null) charge.release();
		FireBurst.releaseCharge(player);
	}

	public static void slotChanged(Player player, int newSlot) {
		FireShots.slotChanged(player, newSlot);
		FireBlastCharged.slotChanged(player, newSlot);
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		if (charge != null) charge.slotChanged(newSlot);
		FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
		if (draw != null) draw.slotChanged(newSlot);
	}

	public static void bindingChanged(Player player, int oneBasedSlot, String replacement) {
		FireShots.bindingChanged(player, oneBasedSlot, replacement);
		if (oneBasedSlot == player.getInventory().getHeldItemSlot() + 1) {
			if (!"FireBlast".equalsIgnoreCase(replacement)) FireBlastCharged.slotChanged(player, -1);
			FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
			if (draw != null && !"FireManipulation".equalsIgnoreCase(replacement)) draw.remove();
		}
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		if (charge != null) charge.bindingChanged(oneBasedSlot, replacement);
	}

	@Override
	public void run() {
		FireDamageTimer.handleFlames();
	}
}
