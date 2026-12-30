package com.projectsevenhavens.firebending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.firebending.Illumination;

public class FirePassive {

	public static void handle(final Player player) {
		var gate1537 = BloodGate.FirePassive_handle_gate1.observe(Commands.isToggledForAll);
		if (gate1537.probe == 2) gate1537 = gate1537.observe(ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"));
		if (gate1537.accept()) {
			return;
		}
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var gate1538 = BloodGate.FirePassive_handle_gate2.observe(bPlayer != null);
		if (gate1538.probe == 2) gate1538 = gate1538.observe(bPlayer.canBendPassive(CoreAbility.getAbility(Illumination.class)));
		if (gate1538.probe == 3) gate1538 = gate1538.observe(bPlayer.canUsePassive(CoreAbility.getAbility(Illumination.class)));
		if (gate1538.accept()) {
			boolean lit = CoreAbility.hasAbility(player, Illumination.class);
			var decision791 = BloodGate.FirePassive_handle_decision1.observe(lit);
			if (decision791.probe == 2) decision791 = decision791.observe(CoreAbility.hasAbility(player, Tremorsense.class));
			boolean registered = decision791.accept();
			Tremorsense sense = registered ? CoreAbility.getAbility(player, Tremorsense.class) : null;
			var decision792 = BloodGate.FirePassive_handle_decision2.observe(BloodRules.heat_passive(lit, registered, sense != null, sense != null && sense.isGlowing()));
			if (decision792.probe == 2) decision792 = decision792.observe(bPlayer.canBendIgnoreBinds(CoreAbility.getAbility("Illumination")));
			if (decision792.probe == 3) decision792 = decision792.observe(ConfigManager.defaultConfig.get().getBoolean("Abilities.Fire.Illumination.Passive"));
			if (decision792.accept()) {
				if (bPlayer.isIlluminating()) {
					new Illumination(player);
				}
			}
		}
	}
}
