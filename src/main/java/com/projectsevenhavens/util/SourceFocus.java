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
	private static final BlockFace[] FACES = { BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
			BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST };
	private static final class Marker {
		final Block source;
		final Material material;
		final BlockData selected;
		final BlockDisplay[] moons;
		final Orbit orbit;
		long nextFrame;
		int frame;
		long until;

		Marker(Block source, Material material, BlockData selected, BlockDisplay[] moons, long until, Orbit orbit) {
			this.source = source;
			this.material = material;
			this.selected = selected;
			this.moons = moons;
			this.until = until;
			this.orbit = orbit;
			this.nextFrame = CoreAbility.getCurrentTick() + 1;
		}

		boolean valid() { return moons[0].isValid() && moons[1].isValid(); }

		void remove() {
			for (BlockDisplay moon : moons) moon.remove();
		}

		void animate(long now) {
			if (now < nextFrame) return;
			nextFrame = now + DisplayMotion.QUIET_TICKS;
			frame = (frame + 1) % 8;
			for (int i = 0; i < moons.length; i++) {
				orbit.pose(moons[i], moons[i].getTransformation(), (frame + 4 * i) % 8);
				moons[i].setInterpolationDelay(0);
			}
		}
	}

	// At a shallow viewing angle the closest face can be buried in the floor or wall.
	private static BlockFace orbitFace(Location center, Vector delta) {
		BlockFace best = BlockFace.UP;
		double score = Double.NEGATIVE_INFINITY;
		for (BlockFace face : FACES) {
			double facing = delta.dot(face.getDirection());
			if (facing < 0 || facing <= score) continue;
			Location outside = center.clone().add(face.getDirection());
			if (!BlockSource.loaded(outside)) continue;
			Block neighbor = outside.getBlock();
			if (!neighbor.isPassable() && !neighbor.isLiquid()) continue;
			// Prefer the exposed surface even when looking across a pool at a shallow angle.
			if (neighbor.isLiquid()) facing -= delta.length() + 1;
			if (facing <= score) continue;
			best = face;
			score = facing;
		}
		return best;
	}

	// Both paths pass through the front and back of the block, centered on its midpoint.
	private record Orbit(BlockFace front, BlockFace side, boolean sheltered) {
		// In a floor or wall, spend more of the orbit on the exposed side. At handoff
		// both chips skim opposite edges before one dives behind the block.
		private static final int[] SHELTERED = {0, 23, 46, 113, 180, 247, 314, 337};

		static Orbit around(Location center, Vector eye) {
			BlockFace front = orbitFace(center, eye);
			BlockFace a = front.getModX() == 0 ? BlockFace.EAST : BlockFace.UP;
			BlockFace b = front.getModZ() == 0 ? BlockFace.SOUTH : BlockFace.UP;
			int openA = openings(center, a), openB = openings(center, b);
			boolean chooseA = openA == openB
					? Math.abs(eye.dot(a.getDirection())) <= Math.abs(eye.dot(b.getDirection()))
					: openA > openB;
			return new Orbit(front, chooseA ? a : b, Math.max(openA, openB) < 2);
		}

		private static int openings(Location center, BlockFace side) {
			int count = 0;
			for (int sign = -1; sign <= 1; sign += 2) {
				Location at = center.clone().add(side.getDirection().multiply(sign));
				if (BlockSource.loaded(at) && at.getBlock().isPassable()) count++;
			}
			return count;
		}

		void pose(BlockDisplay part, Transformation transform, int frame) {
			double phase = Math.toRadians(sheltered ? SHELTERED[frame] : frame * 45);
			float u = (float) (.82 * Math.cos(phase)), v = (float) (.82 * Math.sin(phase));
			var offset = transform.getTranslation().set(transform.getScale()).mul(-.5f);
			transform.getLeftRotation().transform(offset);
			offset.add(front.getModX() * u + side.getModX() * v,
					front.getModY() * u + side.getModY() * v,
					front.getModZ() * u + side.getModZ() * v);
			part.setTransformation(transform);
		}
	}

	private static Material chip(Material type) {
		if (WaterAbility.isSnow(type) || type == Material.POWDER_SNOW_CAULDRON) return Material.SNOW_BLOCK;
		if (ElementalAbility.isIce(type)) return type == Material.FROSTED_ICE ? Material.PACKED_ICE : type;
		if (ElementalAbility.isMud(type)) return Material.MUD;
		if (type == Material.WET_SPONGE) return type;
		if (ElementalAbility.isPlantSource(type)) return Material.MOSS_BLOCK;
		return Material.PRISMARINE;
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
		if (viewer == null || !viewer.isOnline() || viewer.isDead() || source.getWorld() != viewer.getWorld()
				|| !BlockSource.loaded(source.getLocation())) return;
		long until = CoreAbility.getCurrentTick() + ticks;
		UUID id = viewer.getUniqueId();
		Marker current = MARKERS.get(id);
		if (current != null && current.source.equals(source) && current.material == material
				&& java.util.Objects.equals(current.selected, selected) && current.valid()) {
			current.until = until;
			return;
		}
		forget(viewer);
		Location at = source.getLocation().add(.5, .5, .5);
		var delta = viewer.getEyeLocation().toVector().subtract(at.toVector());
		Orbit orbit = Orbit.around(at, delta);
		Location outside = at.clone().add(orbit.front().getDirection());
		Block light = BlockSource.loaded(outside) ? outside.getBlock() : source;
		Display.Brightness brightness = new Display.Brightness(
				material == Material.LAVA ? 15 : Math.max(9, light.getLightFromBlocks()),
				Math.max(8, light.getLightFromSky()));
		// Liquid lava has no display model. Match the magma used by EarthBlast.
		BlockData model = selected == null ? chip(material).createBlockData()
				: material == Material.LAVA ? Material.MAGMA_BLOCK.createBlockData() : selected;
		BlockDisplay[] moons = new BlockDisplay[2];
		try {
			for (int i = 0; i < moons.length; i++) {
				moons[i] = spawn(at, model, selected != null, brightness, orbit, i * 4);
				if (!moons[i].isValid() || !viewer.isOnline() || viewer.getWorld() != at.getWorld()
						|| MARKERS.containsKey(id)) return;
			}
			Marker pair = new Marker(source, material, selected, moons, until, orbit);
			if (!pair.valid()) return;
			MARKERS.put(id, pair);
			for (BlockDisplay moon : moons) viewer.showEntity(ProjectSevenHavens.plugin, moon);
		} finally {
			Marker installed = MARKERS.get(id);
			if (installed == null || installed.moons != moons)
				for (BlockDisplay moon : moons) if (moon != null) moon.remove();
		}
	}

	private static BlockDisplay spawn(Location at, BlockData model, boolean earth,
			Display.Brightness brightness, Orbit orbit, int frame) {
		return DisplaySpawn.block(at, part -> {
			part.setVisibleByDefault(false);
			part.setPersistent(false);
			part.setGravity(false);
			part.setInvulnerable(true);
			part.setBlock(model);
			part.setBrightness(brightness);
			float width = earth ? .235f : .20f;
			var transform = part.getTransformation();
			transform.getScale().set(width, earth ? .235f : .225f, width);
			transform.getLeftRotation().rotationY(earth ? .55f : .7854f)
					.rotateZ(earth ? .28f : .7854f);
			part.setInterpolationDuration(DisplayMotion.QUIET_TICKS);
			orbit.pose(part, transform, frame);
		});
	}

	public static void tick() {
		if (MARKERS.isEmpty()) return;
		long now = CoreAbility.getCurrentTick();
		MARKERS.values().removeIf(marker -> {
			if (marker.until > now && marker.valid()) {
				marker.animate(now);
				return false;
			}
			marker.remove();
			return true;
		});
	}

	public static void forget(Player viewer) {
		Marker old = MARKERS.remove(viewer.getUniqueId());
		if (old != null) old.remove();
	}

	public static void release(Player viewer, Block source) {
		Marker mark = MARKERS.get(viewer.getUniqueId());
		if (mark != null && mark.source.equals(source)) forget(viewer);
	}

	static void clear() {
		MARKERS.values().forEach(Marker::remove);
		MARKERS.clear();
	}
}
