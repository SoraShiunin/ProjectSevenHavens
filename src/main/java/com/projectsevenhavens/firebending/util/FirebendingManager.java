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
import com.projectsevenhavens.firebending.Backdraft;
import com.projectsevenhavens.firebending.lightning.LightningStream;
import org.bukkit.entity.Player;

public class FirebendingManager implements Runnable {

	public ProjectSevenHavens plugin;

	public FirebendingManager(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	/** Only held inputs reserve gestures. Released projectiles never claim the next bind. */
	public static boolean reserves(Player player, String boundName) {
		if (!"LightningStream".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, LightningStream.class)) return true;
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		if (draft != null && draft.absorbing() && !"Backdraft".equalsIgnoreCase(boundName)) return true;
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
		LightningStream stream = CoreAbility.getAbility(player, LightningStream.class);
		if (stream != null) stream.remove();
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		if (draft != null) draft.release();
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
		LightningStream stream = CoreAbility.getAbility(player, LightningStream.class);
		if (stream != null && stream.ownerSlot() != newSlot + 1) stream.remove();
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		if (draft != null && draft.absorbing() && draft.ownerSlot() != newSlot + 1) draft.remove();
		FireShots.slotChanged(player, newSlot);
		FireBlastCharged.slotChanged(player, newSlot);
		FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
		if (draw != null) draw.slotChanged(newSlot);
	}

	public static void bindingChanged(Player player, int oneBasedSlot, String replacement) {
		LightningStream stream = CoreAbility.getAbility(player, LightningStream.class);
		if (stream != null && stream.ownerSlot() == oneBasedSlot && !"LightningStream".equalsIgnoreCase(replacement)) stream.remove();
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		if (draft != null && draft.absorbing() && draft.ownerSlot() == oneBasedSlot && !"Backdraft".equalsIgnoreCase(replacement)) draft.remove();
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
