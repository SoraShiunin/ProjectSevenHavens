package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reuse only exposed cells owned by this frame. Shots clear their frame before tracing. */
final class ArmFrame {
	private final Map<Block, TempBlock> held = new HashMap<>();
	private final Map<Block, BlockData> next = new HashMap<>();

	void line(WaterArms owner, CoreAbility source, Location from, Location to, Material type) {
		line(owner, source, from, to, type, null);
	}

	void line(WaterArms owner, CoreAbility source, Location from, Location to, Material type, List<Block> cells) {
		var delta = to.toVector().subtract(from.toVector());
		int steps = Math.clamp((int) Math.ceil(delta.length() * 2), 1, 128);
		var data = type.createBlockData();
		for (int i = 0; i <= steps; i++) {
			Location at = from.clone().add(delta.clone().multiply(i / (double) steps));
			if (!owner.loaded(at) || GeneralMethods.isRegionProtectedFromBuild(source, at)
					|| owner.isRemoved() || source.isRemoved()) break;
			Block block = at.getBlock();
			if (type == Material.WATER && source == owner && !next.containsKey(block) && source.reactAt(at)) break;
			// A passable plant or existing water occupies only its own cell. Leave
			// it intact and continue the visible line on the other side.
			if (!block.isEmpty() && !contains(block)) {
				if (block.getType() == Material.WATER || block.isPassable()) continue;
				break;
			}
			add(owner, block, data);
			if (cells != null && next.containsKey(block) && (cells.isEmpty() || !cells.getLast().equals(block))) cells.add(block);
		}
	}

	void add(WaterArms owner, Block block, BlockData data) {
		var feet = owner.getPlayer().getLocation();
		if (next.size() < 128 && !BoundingBox.of(block).overlaps(BoundingBox.of(feet, .35, 0, .35).expand(0, 0, 0, 0, 1.9, 0)))
			next.put(block, data);
	}

	// Cap only a cell reached by this arm. Never freeze terrain or a living occupant.
	void freezeTip(Block block) {
		BlockData water = next.get(block);
		if (water == null || water.getMaterial() != Material.WATER) return;
		var ice = Material.ICE.createBlockData();
		if (!TempBlock.occupied(block, ice)) next.put(block, ice);
	}

	void thawTips() {
		for (Block block : Set.copyOf(held.keySet())) {
			TempBlock layer = held.get(block);
			if (layer != null && layer.getBlockData().getMaterial() == Material.ICE && held.remove(block, layer))
				layer.revertBlock();
		}
	}

	void flush(WaterArms owner, CoreAbility source) {
		for (Block block : Set.copyOf(held.keySet())) {
			TempBlock layer = held.get(block);
			if (layer != null && (!next.containsKey(block) || !layer.isExposed()
					|| !block.getBlockData().equals(next.get(block)) || GeneralMethods.isRegionProtectedFromBuild(source, block.getLocation()))) {
				held.remove(block, layer);
				layer.revertBlock();
			}
		}
		var pending = Map.copyOf(next);
		next.clear();
		for (var entry : pending.entrySet()) {
			Block block = entry.getKey();
			if (held.containsKey(block) || !owner.loaded(block.getLocation())
					|| GeneralMethods.isRegionProtectedFromBuild(source, block.getLocation())
					|| !block.isEmpty() || TempBlock.isTempBlock(block) || source.isRemoved() || owner.isRemoved()) continue;
			TempBlock layer = new TempBlock(block, entry.getValue(), source).setCanSuffocate(false);
			if (entry.getValue().getMaterial() == Material.ICE) layer.surface(ElementalPart.ICE, null);
			if (source.isRemoved() || owner.isRemoved() || !layer.isExposed()) layer.revertBlock();
			else held.put(block, layer);
		}
	}

	boolean contains(Block block) {
		TempBlock layer = held.get(block);
		return layer != null && layer.isExposed();
	}

	void clear() {
		next.clear();
		var retiring = Set.copyOf(held.values());
		held.clear();
		retiring.forEach(TempBlock::revertBlock);
	}
}
