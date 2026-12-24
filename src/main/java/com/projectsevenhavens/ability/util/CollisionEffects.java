package com.projectsevenhavens.ability.util;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.waterbending.ice.IceBlast;

/** One burst per accepted clash, shared by both handlers and all batches in a detection sweep. */
final class CollisionEffects {
	private record Pair(int low, int high) {}
	private record Cell(UUID world, int x, int y, int z) {}

	private Set<Pair> previous = new HashSet<>();
	private Set<Pair> current = new HashSet<>();
	private final Set<Cell> occupied = new HashSet<>();
	private boolean warned;

	void beginSweep() {
		Set<Pair> spare = previous;
		previous = current;
		current = spare;
		current.clear();
		occupied.clear();
	}

	void show(CoreAbility first, CoreAbility second, Location at) {
		try {
			// Handlers may have retired the world. Never fetch terrain to draw debris.
			if (!at.isWorldLoaded() || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
			int a = first.getId(), b = second.getId();
			Pair pair = new Pair(Math.min(a, b), Math.max(a, b));
			if (!current.add(pair) || previous.contains(pair)) return;
			// Many children of one burst can strike the same block in a single sweep.
			if (!occupied.add(new Cell(at.getWorld().getUID(), at.getBlockX(), at.getBlockY(), at.getBlockZ()))) return;

			Element left = material(first.getElement()), right = material(second.getElement());
			if (steams(left, right) || steams(right, left)) {
				at.getWorld().spawnParticle(Particle.CLOUD, at, 5, .15, .12, .15, .045);
				at.getWorld().spawnParticle(Particle.SPLASH, at, 4, .18, .08, .18, .06);
				return;
			}
			scatter(first, left, at);
			if (right != left) scatter(second, right, at);
			// Only a confirmed clash of two single blasts. Fields, shields, steam and
			// the child rays of a volley have their own effects.
			Material chips = blastMaterial(first), other = blastMaterial(second);
			if (chips != null && other != null) {
				if (second instanceof EarthBlast && !(first instanceof EarthBlast)) chips = other;
				ExplosionDebris.burst(first, at, chips);
			}
		} catch (RuntimeException failure) {
			// A broken addon palette must not abort the rest of collision detection.
			if (!warned) {
				warned = true;
				ProjectSevenHavens.log.log(Level.WARNING, "Unable to render a collision effect", failure);
			}
		}
	}

	private static Material blastMaterial(CoreAbility cast) {
		if (cast instanceof EarthBlast blast) return earthMaterial(blast);
		if (cast instanceof IceBlast) return Material.BLUE_ICE;
		if (cast instanceof FireBlast fire && !fire.isFireBurst()) return Material.MAGMA_BLOCK;
		return null;
	}

	private static Material earthMaterial(EarthBlast blast) {
		Material type = blast.getSourcetype();
		if (type == Material.LAVA) return Material.MAGMA_BLOCK;
		return type != null && type.isBlock() && type.isSolid() ? type : Material.STONE;
	}

	private static Element material(Element element) {
		if (element == Element.ICE || element == Element.LIGHTNING) return element;
		return element instanceof Element.SubElement sub ? sub.getParentElement() : element;
	}

	private static boolean steams(Element first, Element second) {
		return first == Element.FIRE && (second == Element.WATER || second == Element.ICE);
	}

	private static void scatter(CoreAbility source, Element element, Location at) {
		var world = at.getWorld();
		if (element == Element.AIR) {
			world.spawnParticle(Particle.CLOUD, at, 5, .12, .06, .12, .1);
		} else if (element == Element.EARTH) {
			Material type = source instanceof EarthBlast blast ? earthMaterial(blast) : Material.STONE;
			world.spawnParticle(Particle.BLOCK, at, 6, .16, .12, .16, .08, type.createBlockData());
		} else if (element == Element.ICE) {
			world.spawnParticle(Particle.SNOWFLAKE, at, 6, .16, .12, .16, .07);
		} else if (element == Element.WATER) {
			world.spawnParticle(Particle.SPLASH, at, 6, .16, .12, .16, .08);
		} else if (element == Element.LIGHTNING) {
			world.spawnParticle(Particle.ELECTRIC_SPARK, at, 5, .1, .1, .1, .12);
		} else if (element == Element.FIRE) {
			if (source instanceof FireAbility fire) fire.playFirebendingParticles(at, 5, .18, .15, .18);
			else world.spawnParticle(Particle.FLAME, at, 5, .15, .12, .15, .05);
		} else if (element instanceof SpiritElement spirit) {
			world.spawnParticle(SpiritPalette.particleFor(spirit), at, 6, .18, .18, .18, 0);
		} else {
			world.spawnParticle(Particle.CRIT, at, 4, .12, .12, .12, .08);
		}
	}
}
