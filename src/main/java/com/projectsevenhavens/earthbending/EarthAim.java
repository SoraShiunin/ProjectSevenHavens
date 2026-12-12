package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BlockSource;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Clip the Bukkit ray before it can enter unloaded terrain, including diagonal chunk corners. */
final class EarthAim {
	private EarthAim() {}

	static boolean loaded(Location at) {
		return BlockSource.loaded(at);
	}

	static Block target(Player player, double range) {
		return BlockSource.earthTarget(player, range);
	}
}
