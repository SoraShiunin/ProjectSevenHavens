package com.projectsevenhavens.util;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.airbending.passive.AirSaturation;
import com.projectsevenhavens.chiblocking.passive.ChiSaturation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;

public class PassiveHandler {
	private static final Map<Player, Float> FOOD = new ConcurrentHashMap<>();

	public static float getExhaustion(final Player player, float level, final double factor) {
		Float previous = FOOD.get(player);
		float next = BloodRules.records_exhaustion(previous != null, previous == null ? 0f : previous, level, factor);
		FOOD.put(player, next);
		return next;
	}

	public static double hungerFactor(Player player) {
		return saturation(player, true);
	}

	public static void checkExhaustionPassives(final Player player) {
		saturation(player, false);
	}

	private static double saturation(Player player, boolean hunger) {
		BendingPlayer bp = null;
		CoreAbility air = null, chi = null;
		boolean useAir = false, useChi = false;
		double airFactor = 0, chiFactor = 0;
		for (int plan = BloodRules.fatigue_saturation(hunger); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.FATIGUE_OP_PROFILE -> {
					bp = BendingPlayer.getBendingPlayer(player);
					if (bp == null) return 1;
				}
				case BloodRules.FATIGUE_OP_AIR_LIVE -> {
					air = CoreAbility.getAbility(AirSaturation.class);
					var decision1120 = BloodGate.PassiveHandler_saturation_decision1.observe(PassiveManager.hasPassive(player, air));
					if (decision1120.probe == 2) decision1120 = decision1120.observe(bp.canUsePassive(air));
					useAir = decision1120.accept();
					if (useAir) airFactor = AirSaturation.getExhaustionFactor();
				}
				case BloodRules.FATIGUE_OP_CHI_LIVE -> {
					chi = CoreAbility.getAbility(ChiSaturation.class);
					var decision1121 = BloodGate.PassiveHandler_saturation_decision2.observe(PassiveManager.hasPassive(player, chi));
					if (decision1121.probe == 2) decision1121 = decision1121.observe(bp.canUsePassive(chi));
					useChi = decision1121.accept();
					if (useChi) chiFactor = ChiSaturation.getExhaustionFactor();
				}
				case BloodRules.FATIGUE_OP_PROTOTYPES -> {
					air = CoreAbility.getAbility(AirSaturation.class);
					chi = CoreAbility.getAbility(ChiSaturation.class);
					var gate2345 = BloodGate.PassiveHandler_saturation_gate1.observe(air == null);
					if (gate2345.probe == 2) gate2345 = gate2345.observe(air.isEnabled());
					if (gate2345.probe == 3) gate2345 = gate2345.observe(chi == null);
					if (gate2345.probe == 4) gate2345 = gate2345.observe(chi.isEnabled());
					if (gate2345.accept()) return 0;
				}
				case BloodRules.FATIGUE_OP_FACTORS -> {
					airFactor = AirSaturation.getExhaustionFactor();
					chiFactor = ChiSaturation.getExhaustionFactor();
				}
				case BloodRules.FATIGUE_OP_WORLD -> {
					boolean disabled = ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds")
							.contains(player.getWorld().getName());
					var decision1122 = BloodGate.PassiveHandler_saturation_decision3.observe(disabled);
					if (decision1122.probe == 2) decision1122 = decision1122.observe(Commands.isToggledForAll);
					boolean toggled = decision1122.accept();
					if (!BloodRules.records_passives(disabled, toggled,
							toggled && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"))) return 0;
				}
				case BloodRules.FATIGUE_OP_ELIGIBLE -> {
					useAir = PassiveManager.hasPassive(player, air);
					useChi = PassiveManager.hasPassive(player, chi);
				}
				case BloodRules.FATIGUE_OP_HUNGER, BloodRules.FATIGUE_OP_FOOD -> {
					double factor = BloodRules.records_factor(hunger, useAir, useChi, airFactor, chiFactor);
					var decision1123 = BloodGate.PassiveHandler_saturation_decision4.observe((plan & 15) == BloodRules.FATIGUE_OP_FOOD);
					if (decision1123.probe == 2) decision1123 = decision1123.observe(factor != 0);
					if (decision1123.accept()) {
						player.setExhaustion(getExhaustion(player, player.getExhaustion(), factor));
					}
					return factor;
				}
				default -> throw new IllegalStateException("Unknown saturation operation");
			}
		}
		throw new IllegalStateException("Missing saturation result");
	}
}
