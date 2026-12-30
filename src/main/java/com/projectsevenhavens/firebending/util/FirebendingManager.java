package com.projectsevenhavens.firebending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
		int bound = "LightningStream".equalsIgnoreCase(boundName) ? 1
				: "Backdraft".equalsIgnoreCase(boundName) ? 2 : "Combustion".equalsIgnoreCase(boundName) ? 3
				: "FireBurst".equalsIgnoreCase(boundName) ? 4 : "FireManipulation".equalsIgnoreCase(boundName) ? 5
				: "Lightning".equalsIgnoreCase(boundName) ? 6 : 0;
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		FireBurst burst = CoreAbility.getAbility(player, FireBurst.class);
		FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
		boolean bolt = false;
		for (Lightning cast : CoreAbility.getAbilities(player, Lightning.class)) {
			if (cast.getState() == Lightning.State.START) { bolt = true; break; }
		}
		return BloodRules.heat_reserved(bound, CoreAbility.hasAbility(player, LightningStream.class),
				draft != null && draft.absorbing(), CoreAbility.hasAbility(player, FireBreath.class),
				charge != null && charge.isPreparing(), burst != null && burst.isPreparing(),
				draw != null && draw.isPreparing(), bolt);
	}

	/** For combo routing before the accepted release reaches MONITOR. */
	public static boolean reservesRelease(Player player, String boundName) {
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		var decision795 = BloodGate.FirebendingManager_reservesRelease_decision1.observe(charge != null);
		if (decision795.probe == 2) decision795 = decision795.observe(charge.waitsAfterRelease());
		if (decision795.probe == 3) decision795 = decision795.observe("Combustion".equalsIgnoreCase(boundName));
		return decision795.accept();
	}

	public static void release(Player player) {
		int[] order = new int[10];
		int count = BloodRules.heated_release(order);
		for (int i = 0; i < count; i++) {
			switch (order[i]) {
				case 1 -> {
					LightningStream stream = CoreAbility.getAbility(player, LightningStream.class);
					if (stream != null) stream.remove();
				}
				case 2 -> {
					Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
					if (draft != null) draft.release();
				}
				case 3 -> {
					Combustion charge = CoreAbility.getAbility(player, Combustion.class);
					if (charge != null) charge.release();
				}
				case 4 -> FireBurst.releaseCharge(player);
				case 5 -> {
					FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
					if (draw != null) draw.release();
				}
				case 6 -> Lightning.release(player);
				case 7 -> {
					HeatControl heat = CoreAbility.getAbility(player, HeatControl.class);
					if (heat != null) heat.remove();
				}
				case 8 -> FireBlastCharged.release(player);
				case 9 -> {
					FireShield shield = CoreAbility.getAbility(player, FireShield.class);
					var liveBranch498 = BloodGate.FirebendingManager_release_branch1.observe(shield != null);
					if (liveBranch498.probe == 2) liveBranch498 = liveBranch498.observe(shield.isShield());
					if (liveBranch498.accept()) shield.remove();
				}
				case 10 -> {
					FireBreath breath = CoreAbility.getAbility(player, FireBreath.class);
					if (breath != null) breath.remove();
				}
			}
		}
	}

	public static void slotChanged(Player player, int newSlot) {
		LightningStream stream = CoreAbility.getAbility(player, LightningStream.class);
		var effectGate263 = BloodGate.FirebendingManager_slotChanged_effect1.observe(stream != null);
		if (effectGate263.probe == 2) effectGate263 = effectGate263.observe(BloodRules.torches_owner(newSlot + 1, stream.ownerSlot(), true, false, false));
		if (effectGate263.accept()) stream.remove();
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		var effectGate264 = BloodGate.FirebendingManager_slotChanged_effect2.observe(draft != null);
		if (effectGate264.probe == 2) effectGate264 = effectGate264.observe(BloodRules.torches_owner(newSlot + 1, draft.ownerSlot(), draft.absorbing(), false, false));
		if (effectGate264.accept()) draft.remove();
		FireShots.slotChanged(player, newSlot);
		FireBlastCharged.slotChanged(player, newSlot);
		FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
		if (draw != null) draw.slotChanged(newSlot);
	}

	public static void bindingChanged(Player player, int oneBasedSlot, String replacement) {
		LightningStream stream = CoreAbility.getAbility(player, LightningStream.class);
		var effectGate265 = BloodGate.FirebendingManager_bindingChanged_effect1.observe(stream != null);
		if (effectGate265.probe == 2) effectGate265 = effectGate265.observe(BloodRules.torches_owner(oneBasedSlot, stream.ownerSlot(), true, true, "LightningStream".equalsIgnoreCase(replacement)));
		if (effectGate265.accept()) stream.remove();
		Backdraft draft = CoreAbility.getAbility(player, Backdraft.class);
		var effectGate266 = BloodGate.FirebendingManager_bindingChanged_effect2.observe(draft != null);
		if (effectGate266.probe == 2) effectGate266 = effectGate266.observe(BloodRules.torches_owner(oneBasedSlot, draft.ownerSlot(), draft.absorbing(), true, "Backdraft".equalsIgnoreCase(replacement)));
		if (effectGate266.accept()) draft.remove();
		FireShots.bindingChanged(player, oneBasedSlot, replacement);
		if (oneBasedSlot == player.getInventory().getHeldItemSlot() + 1) {
			if (!"FireBlast".equalsIgnoreCase(replacement)) FireBlastCharged.slotChanged(player, -1);
			FireManipulation draw = CoreAbility.getAbility(player, FireManipulation.class);
			var effectGate267 = BloodGate.FirebendingManager_bindingChanged_effect3.observe(draw != null);
			if (effectGate267.probe == 2) effectGate267 = effectGate267.observe("FireManipulation".equalsIgnoreCase(replacement));
			if (effectGate267.accept()) draw.remove();
		}
		Combustion charge = CoreAbility.getAbility(player, Combustion.class);
		if (charge != null) charge.bindingChanged(oneBasedSlot, replacement);
	}

	@Override
	public void run() {
		FireDamageTimer.handleFlames();
	}
}
