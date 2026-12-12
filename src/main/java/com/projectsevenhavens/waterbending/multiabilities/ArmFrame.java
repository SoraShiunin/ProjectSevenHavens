package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Reuse only exposed cells owned by this frame. Shots clear their frame before tracing. */
final class ArmFrame {
	private final Map<Block, TempBlock> held = new HashMap<>();
	private final Map<Block, BlockData> next = new HashMap<>();

	void line(WaterArms owner, CoreAbility source, Location from, Location to, Material type) {
		var delta = to.toVector().subtract(from.toVector());
		int steps = Math.clamp((int) Math.ceil(delta.length() * 2), 1, 128);
		var data = type.createBlockData();
		for (int i = 0; i <= steps; i++) {
			Location at = from.clone().add(delta.clone().multiply(i / (double) steps));
			if (!owner.loaded(at) || GeneralMethods.isRegionProtectedFromBuild(source, at)
					|| owner.isRemoved() || source.isRemoved()) break;
			Block block = at.getBlock();
			// A passable plant or existing water occupies only its own cell. Leave
			// it intact and continue the visible line on the other side.
			if (!block.isEmpty() && !contains(block)) {
				if (block.getType() == Material.WATER || block.isPassable()) continue;
				break;
			}
			add(owner, block, data);
		}
	}

	void add(WaterArms owner, Block block, BlockData data) {
		var feet = owner.getPlayer().getLocation();
		if (next.size() < 128 && !BoundingBox.of(block).overlaps(BoundingBox.of(feet, .35, 0, .35).expand(0, 0, 0, 0, 1.9, 0)))
			next.put(block, data);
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
