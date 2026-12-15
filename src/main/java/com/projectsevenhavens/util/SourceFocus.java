package com.projectsevenhavens.util;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;

/** Private selection cues. The cast owns source validation and the refresh interval. */
public final class SourceFocus {
	private static final Particle.DustTransition WATER = tint(0x82F5FF, 0x177AD9);
	private static final Particle.DustTransition ICE = tint(0xFFFFFF, 0x9FDAFF);
	private static final Particle.DustTransition PLANT = tint(0xC6FF83, 0x25AB76);
	private static final Particle.DustTransition MUD = tint(0xE5B580, 0x835044);
	private static final Particle.DustTransition EARTH = tint(0xFFBD69, 0xA3572A);
	private static final Particle.DustTransition SAND = tint(0xFFF1B6, 0xE7AC49);
	private static final Particle.DustTransition METAL = tint(0xEFF8FF, 0x8895AC);
	private static final Particle.DustTransition LAVA = tint(0xFFDE66, 0xFF4814);

	private SourceFocus() {}

	private static Particle.DustTransition tint(int start, int end) {
		return new Particle.DustTransition(Color.fromRGB(start), Color.fromRGB(end), .85F);
	}

	public static void water(Player viewer, Block source, Material material) {
		Particle.DustTransition tint = ElementalAbility.isIce(material) || WaterAbility.isSnow(material)
				|| material == Material.POWDER_SNOW_CAULDRON ? ICE
				: ElementalAbility.isPlantSource(material) ? PLANT
				: ElementalAbility.isMud(material) ? MUD : WATER;
		show(viewer, source, tint);
	}

	public static void earth(Player viewer, Block source, Material material) {
		Particle.DustTransition tint = material == Material.LAVA ? LAVA
				: ElementalAbility.isMetal(material) ? METAL
				: ElementalAbility.isSand(material) ? SAND
				: ElementalAbility.isMud(material) ? MUD : EARTH;
		show(viewer, source, tint);
	}

	private static void show(Player viewer, Block source, Particle.DustTransition tint) {
		if (!viewer.isOnline() || viewer.getWorld() != source.getWorld() || !BlockSource.loaded(source.getLocation())) return;
		Location eye = viewer.getEyeLocation();
		double x = source.getX() + .5, y = source.getY() + .5, z = source.getZ() + .5;
		double dx = eye.getX() - x, dz = eye.getZ() - z;
		double phase = (viewer.getTicksLived() % 40) * Math.PI / 20;
		double u = .39 * Math.cos(phase), v = .39 * Math.sin(phase);

		// Two orbiting points on the cap and two on the near side keep both floors and walls
		// readable at shallow angles, without querying neighboring cells or tracing another ray.
		for (int sign = -1; sign <= 1; sign += 2) {
			point(viewer, tint, x + sign * u, y + Math.copySign(.55, eye.getY() - y), z + sign * v);
			if (Math.abs(dx) > Math.abs(dz)) {
				point(viewer, tint, x + Math.copySign(.55, dx), y + sign * v, z + sign * u);
			} else {
				point(viewer, tint, x + sign * u, y + sign * v, z + Math.copySign(.55, dz));
			}
		}
	}

	private static void point(Player viewer, Particle.DustTransition tint, double x, double y, double z) {
		viewer.spawnParticle(Particle.DUST_COLOR_TRANSITION, x, y, z, 1, 0, 0, 0, 0, tint);
	}
}
