package com.projectsevenhavens.earthbending;

import java.util.List;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;

/** Unscheduled terrain layers for moving earth. Callers authorize the cell and supply the rollback list. */
public final class EarthLayers {
	private EarthLayers() {}

	public static void settled(TempBlock layer) {
		layer.surface(ElementalPart.earth(layer.getBlockData().getMaterial(), ElementalPart.State.SETTLED), null);
	}

    public static boolean settledSource(Block cell) {
        TempBlock current = TempBlock.get(cell);
        if (current == null || !Reaction.EARTH_REUSE.enabled()) return false;
        ElementalPart part = current.surface();
        return part.state() == ElementalPart.State.SETTLED && part.solidEarth() && part.canSupplyEarth();
    }

    record Source(BlockData data, TempBlock prior) {
        Source(Block cell) { this(cell.getBlockData(), TempBlock.get(cell)); }
        boolean matches(Block cell) {
            return TempBlock.get(cell) == prior && data.equals(cell.getBlockData());
        }
        boolean take(EarthAbility owner, Block cell, List<TempBlock> changes) {
            return borrow(owner, cell, data, prior, changes);
        }
    }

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
		return install(owner, block, data, changes, previous);
	}

	/** A borrowed mass receives its own layer even where both columns contain identical stone. */
	public static boolean shift(EarthAbility owner, Block cell, BlockData data, List<TempBlock> changes, TempBlock expected) {
	    if (TempBlock.get(cell) != expected) return false;
	    if (expected == null || expected.getAbility().orElse(null) == owner) return place(owner, cell, data, changes);
	    return !owner.isRemoved() && cell.getWorld() == owner.getPlayer().getWorld() && settledSource(cell)
	            && EarthAbility.isEarthRevertOn() && install(owner, cell, data, changes, expected);
	}

	/** Only an exposed source selected by the requesting ability may be borrowed. */
	static boolean borrow(EarthAbility owner, Block block, BlockData source, TempBlock expected, List<TempBlock> changes) {
		if (!EarthPatch.canSelect(owner.getPlayer(), owner.getName(), block) || owner.isRemoved() || TempBlock.get(block) != expected
				|| !source.equals(block.getBlockData())) return false;
		return install(owner, block, Material.AIR.createBlockData(), changes, expected);
	}

	private static boolean install(EarthAbility owner, Block block, BlockData data, List<TempBlock> changes, TempBlock previous) {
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

    /** Released terrain stays excavated. Flight cells and failed transactions still roll back immediately. */
    static void recoverSources(List<TempBlock> changes) {
        long delay = Math.clamp(EarthAbility.getConfig().getLong("Properties.Terrain.RecoveryTime", 120000L), 0L, 600000L);
        while (!changes.isEmpty()) {
            TempBlock layer = changes.removeLast();
            if (layer.isReverted()) continue;
            var stack = TempBlock.getAll(layer.getBlock());
            // A temporary wall can expire before its stone lands. Don't reserve empty sky.
            if (delay == 0 || !layer.isExposed() || stack != null && stack.size() == 1
                    && layer.getState().getBlockData().equals(layer.getBlockData())) {
                retire(layer);
            } else {
                layer.setRevertTime(delay);
            }
        }
    }

	public static void rollback(List<TempBlock> changes) {
		while (!changes.isEmpty()) retire(changes.removeLast());
	}
}
