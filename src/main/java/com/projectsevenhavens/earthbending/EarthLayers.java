package com.projectsevenhavens.earthbending;

import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.util.TempBlock;

/** Unscheduled terrain layers for moving earth. Callers authorize the cell and supply the rollback list. */
public final class EarthLayers {
	private EarthLayers() {}

	public static boolean place(EarthAbility owner, Block block, BlockData data, List<TempBlock> changes) {
		if (owner.isRemoved() || owner.getPlayer().getWorld() != block.getWorld() || !EarthAim.loaded(block.getLocation())) return false;
		TempBlock previous = TempBlock.get(block);
		if (previous != null && (previous.getAbility().orElse(null) != owner || !previous.isExposed())) return false;
		final TempBlock layer;
		try {
			layer = new TempBlock(block, data, owner);
		} catch (RuntimeException failure) {
			// TempBlock registers before Bukkit applies the data.
			TempBlock partial = TempBlock.get(block);
			if (partial != null && partial != previous && partial.getAbility().orElse(null) == owner) retire(partial);
			return false;
		}
		if (owner.isRemoved() || owner.getPlayer().getWorld() != block.getWorld() || !layer.isExposed()) {
			retire(layer);
			return false;
		}
		changes.add(layer);
		return true;
	}

	public static void retire(TempBlock layer) {
		var layers = TempBlock.getAll(layer.getBlock());
		if (layers != null && layers.contains(layer) && !layer.forgetIfExternallyChanged()) layer.revertBlock();
	}

	public static void rollback(List<TempBlock> changes) {
		while (!changes.isEmpty()) retire(changes.removeLast());
	}
}
