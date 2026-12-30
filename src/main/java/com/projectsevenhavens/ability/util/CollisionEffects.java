package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
			var liveBranch9 = BloodGate.CollisionEffects_show_branch1.observe(at.isWorldLoaded());
			if (liveBranch9.probe == 2) liveBranch9 = liveBranch9.observe(at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
			if (liveBranch9.accept()) return;
			int a = first.getId(), b = second.getId();
			Pair pair = new Pair(Math.min(a, b), Math.max(a, b));
			var gate85 = BloodGate.CollisionEffects_show_gate1.observe(current.add(pair));
			if (gate85.probe == 2) gate85 = gate85.observe(previous.contains(pair));
			if (gate85.accept()) return;
			// Many children of one burst can strike the same block in a single sweep.
			if (!occupied.add(new Cell(at.getWorld().getUID(), at.getBlockX(), at.getBlockY(), at.getBlockZ()))) return;

			Element left = material(first.getElement()), right = material(second.getElement());
			double[] plan = new double[10];
			int rows = BloodRules.clashes_burst(kind(first, left), kind(second, right), right == left, plan);
			scatter(first, left, at, plan, 0);
			if (rows != 1) scatter(second, right, at, plan, 4);
			if (rows == 0) return;
			// Only a confirmed clash of two single blasts. Fields, shields, steam and
			// the child rays of a volley have their own effects.
			Material chips = blastMaterial(first), other = blastMaterial(second);
			int debris = BloodRules.damage_debris(chips != null, other != null,
					first instanceof EarthBlast, second instanceof EarthBlast);
			if (debris != 0) ExplosionDebris.burst(first, at, debris == 2 ? other : chips);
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
		var gate86 = BloodGate.CollisionEffects_material_gate1.observe(element == Element.ICE);
		if (gate86.probe == 2) gate86 = gate86.observe(element == Element.LIGHTNING);
		if (gate86.accept()) return element;
		return element instanceof Element.SubElement sub ? sub.getParentElement() : element;
	}

	private static int kind(CoreAbility source, Element element) {
		return (element == Element.AIR ? 1 : 0) | (element == Element.EARTH ? 2 : 0)
				| (element == Element.ICE ? 4 : 0) | (element == Element.WATER ? 8 : 0)
				| (element == Element.LIGHTNING ? 16 : 0) | (element == Element.FIRE ? 32 : 0)
				| (source instanceof FireAbility ? 64 : 0) | (element instanceof SpiritElement ? 128 : 0);
	}

	private static void emit(Location at, Particle particle, double[] plan, int i) {
		at.getWorld().spawnParticle(particle, at, (int) plan[i], plan[i+1], plan[i+2], plan[i+1], plan[i+3]);
	}

	private static void scatter(CoreAbility source, Element element, Location at, double[] plan, int i) {
		int renderer = (int) plan[8 + i / 4];
		if (renderer == 2) {
			Material type = source instanceof EarthBlast blast ? earthMaterial(blast) : Material.STONE;
			at.getWorld().spawnParticle(Particle.BLOCK, at, (int) plan[i], plan[i+1], plan[i+2], plan[i+1], plan[i+3], type.createBlockData());
		} else if (renderer == 8) {
			((FireAbility) source).playFirebendingParticles(at, (int) plan[i], plan[i+1], plan[i+2], plan[i+1]);
		} else {
			Particle particle = switch (renderer) {
				case 1 -> Particle.CLOUD;
				case 3 -> Particle.SNOWFLAKE;
				case 4 -> Particle.SPLASH;
				case 5 -> Particle.ELECTRIC_SPARK;
				case 6 -> Particle.FLAME;
				case 7 -> SpiritPalette.particleFor((SpiritElement) element);
				default -> Particle.CRIT;
			};
			emit(at, particle, plan, i);
		}
	}
}
