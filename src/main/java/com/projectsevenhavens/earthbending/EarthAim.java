package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodRules;
import java.util.function.Predicate;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Clip the Bukkit ray before it can enter unloaded terrain, including diagonal chunk corners. */
final class EarthAim {
	private EarthAim() {}

	static boolean loaded(Location at) {
		return BlockSource.loaded(at);
	}

	/** A real face always owns the attempt. Only an empty ray can request a paid follow-up. */
	static Block resolve(EarthAbility owner, double range, int budget, Predicate<Block> usable) {
		Player player = owner.getPlayer();
		Block face = BlockSource.aimed(player, range);
		return switch (BloodRules.mining_aim(face != null, face == null && EarthAbility.isEarthRevertOn())) {
			case 1 -> BlockSource.earthGround(player, face, range);
			case 2 -> DynamicSources.next(owner, range, budget, usable);
			default -> null;
		};
	}

	static Block target(Player player, double range) {
		return BlockSource.earthTarget(player, range);
	}
}
