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
		if (!FOOD.keySet().contains(player)) {
			FOOD.put(player, level);
			return level;
		} else {
			final float oldlevel = FOOD.get(player);
			if (level < oldlevel) {
				level = 0;
			} else {
				level = (float) ((level - oldlevel) * factor + oldlevel);
			}

			FOOD.put(player, level);
			return level;
		}
	}

	public static double hungerFactor(Player player) {
		final BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
		if (bp == null) return 1;
		double factor = 1;
		CoreAbility air = CoreAbility.getAbility(AirSaturation.class);
		if (PassiveManager.hasPassive(player, air) && bp.canUsePassive(air)) {
			factor = Math.min(factor, AirSaturation.getExhaustionFactor());
		}
		CoreAbility chi = CoreAbility.getAbility(ChiSaturation.class);
		if (PassiveManager.hasPassive(player, chi) && bp.canUsePassive(chi)) {
			factor = Math.min(factor, ChiSaturation.getExhaustionFactor());
		}
		return Double.isFinite(factor) ? Math.clamp(factor, 0, 1) : 1;
	}

	public static void checkExhaustionPassives(final Player player) {
		CoreAbility airsat = CoreAbility.getAbility(AirSaturation.class);
		CoreAbility chisat = CoreAbility.getAbility(ChiSaturation.class);
		
		if ((airsat == null || !airsat.isEnabled()) && (chisat == null || !chisat.isEnabled())) {
			return;
		}

		double air = AirSaturation.getExhaustionFactor();
		double chi = ChiSaturation.getExhaustionFactor();

		if (ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds").contains(player.getWorld().getName())) {
			return;
		}

		if (Commands.isToggledForAll && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending")) {
			return;
		}

		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

		if (bPlayer == null) {
			return;
		}

		if (!PassiveManager.hasPassive(player, airsat)) {
			air = 0;
		}

		if (!PassiveManager.hasPassive(player, chisat)) {
			chi = 0;
		}

		final double max = Math.max(air, chi);
		if (max == 0) {
			return;
		} else {
			player.setExhaustion(getExhaustion(player, player.getExhaustion(), max));
		}
	}
}
