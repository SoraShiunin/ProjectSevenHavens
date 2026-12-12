package com.projectsevenhavens.earthbending;

import java.util.List;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.util.TempBlock;

/** Unscheduled terrain layers for moving earth. Callers authorize the cell and supply the rollback list. */
public final class EarthLayers {
	private EarthLayers() {}

    /** A layer may cover a ground source. This does not make snow transparent to projectiles or bodies. */
    public static boolean openSurface(EarthAbility owner, Block above) {
        return above.getType() == Material.SNOW
                ? EarthColumnGuard.canReadRisingCell(owner, above) && above.getType() == Material.SNOW
                : above.isPassable();
    }

    /** Only the collision shape below the rider's feet is exempt from the swept headroom check. */
    public static boolean clearAtFeet(EarthAbility owner, Block cell, double feetY) {
        if (cell.getType() != Material.SNOW) return cell.isPassable();
        if (cell.getY() > feetY || !openSurface(owner, cell)) return false;
        for (var box : cell.getCollisionShape().getBoundingBoxes())
            if (cell.getY() + box.getMaxY() > feetY + 1e-6) return false;
        return true;
    }

    /** Snapshot the layer before payment, including its absence. Never borrow an intervening replacement. */
    static SnowCover snowOver(EarthAbility owner, Block ground) {
        if (!TempBlock.loaded(ground)) return null;
        if (ground.getY() + 1 >= ground.getWorld().getMaxHeight()) return new SnowCover(null, null);
        Block cell = ground.getRelative(BlockFace.UP);
        if (cell.getType() != Material.SNOW) return new SnowCover(cell, null);
        BlockData data = cell.getBlockData();
        return openSurface(owner, cell) && data.equals(cell.getBlockData()) ? new SnowCover(cell, data) : null;
    }

    record SnowCover(Block cell, BlockData before) {
        boolean matches(EarthAbility owner) {
            if (cell == null) return true;
            if (!TempBlock.loaded(cell)) return false;
            if (before == null) return cell.getType() != Material.SNOW;
            return openSurface(owner, cell) && before.equals(cell.getBlockData());
        }

        boolean borrow(EarthAbility owner, List<TempBlock> changes) {
            return matches(owner) && (before == null || place(owner, cell, Material.AIR.createBlockData(), changes));
        }

        boolean clearPermanently(EarthAbility owner) {
            if (!matches(owner)) return false;
            if (before != null) cell.setType(Material.AIR, false);
            return before == null || cell.getType().isAir();
        }
    }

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
