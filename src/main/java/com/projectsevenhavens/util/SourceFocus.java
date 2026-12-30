package com.projectsevenhavens.util;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;

/** Private selection cues. The cast owns source validation and the refresh interval. */
public final class SourceFocus {
	private SourceFocus() {}

	private static final Map<UUID, Marker> MARKERS = new HashMap<>();
	private static boolean clearing;
	private static final BlockFace[] FACES = { BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
			BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST };
	private static final class Marker {
		final Block source;
		final Material material;
		final BlockData selected;
		final BlockDisplay[] moons;
		final Orbit orbit;
		final long[] clock;

		Marker(Block source, Material material, BlockData selected, BlockDisplay[] moons, long[] clock, Orbit orbit) {
			this.source = source;
			this.material = material;
			this.selected = selected;
			this.moons = moons;
			this.orbit = orbit;
			this.clock = clock;
			BloodRules.visual_marker(CoreAbility.getCurrentTick(), 0, true, clock);
		}

		boolean valid() {
			var policy = BloodGate.SourceFocus_valid;
			while (policy.probe > 0) {
			    policy = policy.observe(switch (policy.probe) {
			        case 1 -> moons[0].isValid();
			        case 2 -> moons[1].isValid();
			        default -> throw new IllegalStateException("Unknown cast observation");
			    });
			}
			return policy.accept();
		}

		void remove() {
			for (BlockDisplay moon : moons) moon.remove();
		}

		void animate(int frame) {
			for (int i = 0; i < moons.length; i++) {
				orbit.pose(moons[i], moons[i].getTransformation(), i == 0 ? frame : (int)clock[3]);
				moons[i].setInterpolationDelay(0);
			}
		}
	}

	// Both paths pass through the front and back of the block, centered on its midpoint.
	private record Orbit(BlockFace front, double[] path) {
		private static final double[] TRIG = new double[32];
		static {
			int[] degrees = new int[16];
			BloodRules.moving_phases(degrees);
			for (int i = 0; i < degrees.length; i++) {
				double phase = Math.toRadians(degrees[i]);
				TRIG[2 * i] = Math.cos(phase);
				TRIG[2 * i + 1] = Math.sin(phase);
			}
		}

		static Orbit around(Location center, Vector eye) {
			int[] faces = new int[FACES.length];
			for (int i = 0; i < faces.length; i++) {
				Location at = center.clone().add(FACES[i].getDirection());
				if (!BlockSource.loaded(at)) continue;
				Block cell = at.getBlock();
				faces[i] = (cell.isPassable() ? 1 : 0) | (cell.isLiquid() ? 2 : 0);
			}
			double[] path = new double[26];
			int face = BloodRules.visual_orbit(eye.getX(), eye.getY(), eye.getZ(), faces, TRIG, path);
			BlockFace front = FACES[face];
			return new Orbit(front, path);
		}

		void pose(BlockDisplay part, Transformation transform, int frame) {
			var offset = transform.getTranslation().set(transform.getScale()).mul(-.5f);
			transform.getLeftRotation().transform(offset);
			int i = frame * 3;
			offset.add((float) path[i], (float) path[i + 1], (float) path[i + 2]);
			part.setTransformation(transform);
		}
	}

	public static void water(Player viewer, Block source, Material material) {
		water(viewer, source, material, 8);
	}

	/** Refreshing the same selection preserves its animation phase. */
	public static void water(Player viewer, Block source, Material material, int ticks) {
		show(viewer, source, material, ticks, null);
	}

	public static void earth(Player viewer, Block source, Material material) {
		earth(viewer, source, material.createBlockData());
	}

	public static void earth(Player viewer, Block source, BlockData selected) {
		if (selected != null) show(viewer, source, selected.getMaterial(), 8, selected);
	}

	private static void show(Player viewer, Block source, Material material, int ticks, BlockData selected) {
		if (clearing) return;
		var gate2349 = BloodGate.SourceFocus_show_gate1.observe(viewer == null);
		if (gate2349.probe == 2) gate2349 = gate2349.observe(viewer.isOnline());
		if (gate2349.probe == 3) gate2349 = gate2349.observe(viewer.isDead());
		if (gate2349.probe == 4) gate2349 = gate2349.observe(source.getWorld() != viewer.getWorld());
		if (gate2349.probe == 5) gate2349 = gate2349.observe(BlockSource.loaded(source.getLocation()));
		if (gate2349.accept()) return;
		long now = CoreAbility.getCurrentTick();
		UUID id = viewer.getUniqueId();
		Marker current = MARKERS.get(id);
        var decision1124 = BloodGate.SourceFocus_show_decision1.observe(current != null);
        if (decision1124.probe == 2) decision1124 = decision1124.observe(current.source.equals(source));
        boolean same = decision1124.accept();
        var decision1125 = BloodGate.SourceFocus_show_decision2.observe(same);
        if (decision1125.probe == 2) decision1125 = decision1125.observe(current.material == material);
        boolean materialMatches = decision1125.accept();
        var decision1126 = BloodGate.SourceFocus_show_decision3.observe(materialMatches);
        if (decision1126.probe == 2) decision1126 = decision1126.observe(java.util.Objects.equals(current.selected, selected));
        boolean identical = decision1126.accept();
        var decision1127 = BloodGate.SourceFocus_show_decision4.observe(identical);
        if (decision1127.probe == 2) decision1127 = decision1127.observe(current.valid());
        boolean valid = decision1127.accept();
        long[] clock = valid ? current.clock : new long[4];
        long plan = BloodRules.found_focus(now, ticks, same, materialMatches, identical, valid, clock);
        if (plan == 0) return;
        if ((plan & 15) != BloodRules.FOUND_OP_FORGET) throw new IllegalStateException("Invalid Blood replacement plan");
        forget(viewer);
        plan >>>= 4;
		Location at = source.getLocation().add(.5, .5, .5);
		var delta = viewer.getEyeLocation().toVector().subtract(at.toVector());
		Orbit orbit = Orbit.around(at, delta);
		Location outside = at.clone().add(orbit.front().getDirection());
		Block light = BlockSource.loaded(outside) ? outside.getBlock() : source;
		boolean earth = selected != null;
		boolean lava = material == Material.LAVA;
		double[] style = new double[6];
		int modelId = BloodRules.select_model(earth, lava,
				!earth && (WaterAbility.isSnow(material) || material == Material.POWDER_SNOW_CAULDRON),
				!earth && ElementalAbility.isIce(material), material == Material.FROSTED_ICE,
				!earth && ElementalAbility.isMud(material), material == Material.WET_SPONGE,
				!earth && ElementalAbility.isPlantSource(material), lava ? 0 : light.getLightFromBlocks(),
				light.getLightFromSky(), style);
		Display.Brightness brightness = new Display.Brightness((int) style[0], (int) style[1]);
		BlockData model = switch (modelId) {
			case 0 -> selected;
			case 1 -> Material.MAGMA_BLOCK.createBlockData();
			case 2 -> Material.SNOW_BLOCK.createBlockData();
			case 3 -> Material.PACKED_ICE.createBlockData();
			case 4 -> material.createBlockData();
			case 5 -> Material.MUD.createBlockData();
			case 6 -> Material.MOSS_BLOCK.createBlockData();
			default -> Material.PRISMARINE.createBlockData();
		};
		BlockDisplay[] moons = new BlockDisplay[2];
		try {
            int moon = 0;
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.FOUND_OP_LEADING, BloodRules.FOUND_OP_TRAILING -> {
                        moon = (plan & 15) == BloodRules.FOUND_OP_LEADING ? 0 : 1;
                        moons[moon] = spawn(at, model, style, brightness, orbit, (int) orbit.path()[24 + moon]);
                    }
                    case BloodRules.FOUND_OP_VERIFY_SPAWN -> {
                        var gate2350 = BloodGate.SourceFocus_show_gate2.observe(moons[moon].isValid());
                        if (gate2350.probe == 2) gate2350 = gate2350.observe(viewer.isOnline());
                        if (gate2350.probe == 3) gate2350 = gate2350.observe(viewer.getWorld() != at.getWorld());
                        if (gate2350.probe == 4) gate2350 = gate2350.observe(MARKERS.containsKey(id));
                        if (gate2350.accept()) return;
                    }
                    case BloodRules.FOUND_OP_INSTALL -> {
                        Marker pair = new Marker(source, material, selected, moons, clock, orbit);
                        if (!pair.valid()) return;
                        MARKERS.put(id, pair);
                    }
                    case BloodRules.FOUND_OP_SHOW -> {
                        for (BlockDisplay display : moons) viewer.showEntity(ProjectSevenHavens.plugin, display);
                    }
                    default -> throw new IllegalStateException("Unknown Blood focus operation");
                }
            }
		} finally {
			Marker installed = MARKERS.get(id);
			var liveBranch669 = BloodGate.SourceFocus_show_branch1.observe(installed == null);
			if (liveBranch669.probe == 2) liveBranch669 = liveBranch669.observe(installed.moons != moons);
			if (liveBranch669.accept())
				for (BlockDisplay moon : moons) if (moon != null) moon.remove();
		}
	}

	private static BlockDisplay spawn(Location at, BlockData model, double[] style,
			Display.Brightness brightness, Orbit orbit, int frame) {
		return DisplaySpawn.block(at, part -> {
			part.setVisibleByDefault(false);
			part.setPersistent(false);
			part.setGravity(false);
			part.setInvulnerable(true);
			part.setBlock(model);
			part.setBrightness(brightness);
			var transform = part.getTransformation();
			transform.getScale().set((float) style[2], (float) style[3], (float) style[2]);
			transform.getLeftRotation().rotationY((float) style[4]).rotateZ((float) style[5]);
			part.setInterpolationDuration(DisplayMotion.QUIET_TICKS);
			orbit.pose(part, transform, frame);
		});
	}

	public static void tick() {
		if (MARKERS.isEmpty()) return;
		long now = CoreAbility.getCurrentTick();
		// Despawn hooks can release or replace a marker. Detach first, outside those callbacks.
		ArrayList<Marker> expired = null;
		for (var it = MARKERS.values().iterator(); it.hasNext();) {
			Marker marker = it.next();
			int frame = BloodRules.visual_marker(now, DisplayMotion.QUIET_TICKS,
					marker.clock[0] > now && marker.valid(), marker.clock);
			if (frame >= 0) marker.animate(frame);
			if (frame == -2) {
				it.remove();
				if (expired == null) expired = new ArrayList<>();
				expired.add(marker);
			}
		}
		if (expired != null) expired.forEach(Marker::remove);
	}

	public static void forget(Player viewer) {
		Marker old = MARKERS.remove(viewer.getUniqueId());
		if (old != null) old.remove();
	}

	public static void release(Player viewer, Block source) {
		Marker mark = MARKERS.get(viewer.getUniqueId());
		var effectGate451 = BloodGate.SourceFocus_release_effect1.observe(mark != null);
		if (effectGate451.probe == 2) effectGate451 = effectGate451.observe(mark.source.equals(source));
		if (effectGate451.accept()) forget(viewer);
	}

	static void clear() {
		if (clearing || MARKERS.isEmpty()) return;
		clearing = true;
		try {
			var pending = MARKERS.values().toArray(Marker[]::new);
			MARKERS.clear();
			for (Marker marker : pending) marker.remove();
		} finally {
			clearing = false;
		}
	}
}
