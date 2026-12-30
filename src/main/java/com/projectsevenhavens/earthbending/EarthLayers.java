package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        var liveBranch310 = BloodGate.EarthLayers_settledSource_branch1.observe(current == null);
        if (liveBranch310.probe == 2) liveBranch310 = liveBranch310.observe(Reaction.EARTH_REUSE.enabled());
        if (liveBranch310.accept()) return false;
        ElementalPart part = current.surface();
        return BloodRules.bedrock_settled(part.state() == ElementalPart.State.SETTLED,
                part.matter() == ElementalPart.Matter.EARTH, part.matter() == ElementalPart.Matter.SAND,
                part.matter() == ElementalPart.Matter.METAL, part.has(ElementalPart.Effect.REUSE));
    }

    record Source(BlockData data, TempBlock prior) {
        Source(Block cell) { this(cell.getBlockData(), TempBlock.get(cell)); }
        boolean matches(Block cell) {
            var policy = BloodGate.EarthLayers_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> TempBlock.get(cell) == prior;
                    case 2 -> data.equals(cell.getBlockData());
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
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
        var gate684 = BloodGate.EarthLayers_clearAtFeet_gate1.observe(cell.getY() > feetY);
        if (gate684.probe == 2) gate684 = gate684.observe(openSurface(owner, cell));
        if (gate684.accept()) return false;
        var boxes = cell.getCollisionShape().getBoundingBoxes();
        double[] tops = new double[boxes.size()];
        int index = 0;
        for (var box : boxes) tops[index++] = box.getMaxY();
        return BloodRules.bedrock_feet(cell.getY(), feetY, tops);
    }

    /** Snapshot the layer before payment, including its absence. Never borrow an intervening replacement. */
    static SnowCover snowOver(EarthAbility owner, Block ground) {
        boolean loaded = TempBlock.loaded(ground);
        int action = BloodRules.starpush_cover(loaded, loaded ? ground.getY() : 0, loaded ? ground.getWorld().getMaxHeight() : 0);
        if (action == 0) return null;
        if (action == BloodRules.BEDROCK_OP_EMPTY) return new SnowCover(null, null);
        Block cell = ground.getRelative(BlockFace.UP);
        boolean snow = cell.getType() == Material.SNOW;
        BlockData data = snow ? cell.getBlockData() : null;
        var decision433 = BloodGate.EarthLayers_snowOver_decision1.observe(snow);
        if (decision433.probe == 2) decision433 = decision433.observe(openSurface(owner, cell));
        boolean readable = decision433.accept();
        int snapshot = BloodRules.bedrock_cover(false, true, snow, false, readable, readable && data.equals(cell.getBlockData()));
        return snapshot == 0 ? null : new SnowCover(cell, data);
    }

    record SnowCover(Block cell, BlockData before) {
        private int action(EarthAbility owner) {
            boolean loaded = cell != null && TempBlock.loaded(cell);
            var decision434 = BloodGate.EarthLayers_action_decision1.observe(loaded);
            if (decision434.probe == 2) decision434 = decision434.observe(before != null);
            if (decision434.probe == 3) decision434 = decision434.observe(openSurface(owner, cell));
            boolean readable = decision434.accept();
            return BloodRules.bedrock_cover(cell == null, loaded, before != null,
                    loaded && before == null && cell.getType() == Material.SNOW, readable,
                    readable && before.equals(cell.getBlockData()));
        }

        boolean matches(EarthAbility owner) {
            return action(owner) != 0;
        }

        boolean borrow(EarthAbility owner, List<TempBlock> changes) {
            return switch (action(owner)) {
                case BloodRules.BEDROCK_OP_EMPTY -> true;
                case BloodRules.BEDROCK_OP_SNOW -> place(owner, cell, Material.AIR.createBlockData(), changes);
                default -> false;
            };
        }

        boolean clearPermanently(EarthAbility owner) {
            return switch (action(owner)) {
                case BloodRules.BEDROCK_OP_EMPTY -> true;
                case BloodRules.BEDROCK_OP_SNOW -> {
                    cell.setType(Material.AIR, false);
                    yield cell.getType().isAir();
                }
                default -> false;
            };
        }
    }

	public static boolean place(EarthAbility owner, Block block, BlockData data, List<TempBlock> changes) {
		boolean active = !owner.isRemoved();
		var decision435 = BloodGate.EarthLayers_place_decision1.observe(active);
		if (decision435.probe == 2) decision435 = decision435.observe(owner.getPlayer().getWorld() == block.getWorld());
		boolean sameWorld = decision435.accept();
		var decision436 = BloodGate.EarthLayers_place_decision2.observe(sameWorld);
		if (decision436.probe == 2) decision436 = decision436.observe(EarthAim.loaded(block.getLocation()));
		boolean loaded = decision436.accept();
		TempBlock previous = loaded ? TempBlock.get(block) : null;
		var decision437 = BloodGate.EarthLayers_place_decision3.observe(previous != null);
		if (decision437.probe == 2) decision437 = decision437.observe(previous.getAbility().orElse(null) == owner);
		boolean sameCast = decision437.accept();
		if (!BloodRules.bedrock_place(active, sameWorld, loaded, previous != null, sameCast,
				sameCast && previous.isExposed())) return false;
		return install(owner, block, data, changes, previous);
	}

	/** A borrowed mass receives its own layer even where both columns contain identical stone. */
	public static boolean shift(EarthAbility owner, Block cell, BlockData data, List<TempBlock> changes, TempBlock expected) {
	    boolean current = TempBlock.get(cell) == expected;
	    var decision438 = BloodGate.EarthLayers_shift_decision1.observe(current);
	    if (decision438.probe == 2) decision438 = decision438.observe(expected != null);
	    if (decision438.probe == 3) decision438 = decision438.observe(expected.getAbility().orElse(null) == owner);
	    boolean sameCast = decision438.accept();
	    var decision439 = BloodGate.EarthLayers_shift_decision2.observe(current);
	    if (decision439.probe == 2) decision439 = decision439.observe(expected != null);
	    if (decision439.probe == 3) decision439 = decision439.observe(sameCast);
	    if (decision439.probe == 4) decision439 = decision439.observe(owner.isRemoved());
	    boolean active = decision439.accept();
	    var decision440 = BloodGate.EarthLayers_shift_decision3.observe(active);
	    if (decision440.probe == 2) decision440 = decision440.observe(cell.getWorld() == owner.getPlayer().getWorld());
	    boolean sameWorld = decision440.accept();
	    var decision441 = BloodGate.EarthLayers_shift_decision4.observe(sameWorld);
	    if (decision441.probe == 2) decision441 = decision441.observe(settledSource(cell));
	    boolean reusable = decision441.accept();
	    return switch (BloodRules.bedrock_shift(current, expected != null, sameCast, active, sameWorld,
	            reusable, reusable && EarthAbility.isEarthRevertOn())) {
	        case BloodRules.BEDROCK_OP_STACK -> place(owner, cell, data, changes);
	        case BloodRules.BEDROCK_OP_BORROW -> install(owner, cell, data, changes, expected);
	        default -> false;
	    };
	}

	/** Only an exposed source selected by the requesting ability may be borrowed. */
	static boolean borrow(EarthAbility owner, Block block, BlockData source, TempBlock expected, List<TempBlock> changes) {
		var gate685 = BloodGate.EarthLayers_borrow_gate1.observe(EarthPatch.canSelect(owner.getPlayer(), owner.getName(), block));
		if (gate685.probe == 2) gate685 = gate685.observe(owner.isRemoved());
		if (gate685.probe == 3) gate685 = gate685.observe(TempBlock.get(block) != expected);
		if (gate685.probe == 4) gate685 = gate685.observe(source.equals(block.getBlockData()));
		if (gate685.accept()) return false;
		return install(owner, block, Material.AIR.createBlockData(), changes, expected);
	}

	private static boolean install(EarthAbility owner, Block block, BlockData data, List<TempBlock> changes, TempBlock previous) {
		final TempBlock layer;
		try {
			layer = new TempBlock(block, data, owner);
		} catch (RuntimeException failure) {
			// TempBlock registers before Bukkit applies the data.
			TempBlock partial = TempBlock.get(block);
			var effectGate116 = BloodGate.EarthLayers_install_effect1.observe(partial != null);
			if (effectGate116.probe == 2) effectGate116 = effectGate116.observe(partial != previous);
			if (effectGate116.probe == 3) effectGate116 = effectGate116.observe(partial.getAbility().orElse(null) == owner);
			if (effectGate116.accept()) retire(partial);
			return false;
		}
		var gate686 = BloodGate.EarthLayers_install_gate1.observe(owner.isRemoved());
		if (gate686.probe == 2) gate686 = gate686.observe(owner.getPlayer().getWorld() != block.getWorld());
		if (gate686.probe == 3) gate686 = gate686.observe(layer.isExposed());
		if (gate686.accept()) {
			retire(layer);
			return false;
		}
		changes.add(layer);
		return true;
	}

	public static void retire(TempBlock layer) {
		var layers = TempBlock.getAll(layer.getBlock());
		var effectGate117 = BloodGate.EarthLayers_retire_effect1.observe(layers != null);
		if (effectGate117.probe == 2) effectGate117 = effectGate117.observe(layers.contains(layer));
		if (effectGate117.probe == 3) effectGate117 = effectGate117.observe(layer.forgetIfExternallyChanged());
		if (effectGate117.accept()) layer.revertBlock();
	}

    /** Released terrain stays excavated. Flight cells and failed transactions still roll back immediately. */
    static void recoverSources(List<TempBlock> changes) {
        long configured = EarthAbility.getConfig().getLong("Properties.Terrain.RecoveryTime", BloodTuning.Read_Properties_Terrain_RecoveryTime);
        while (!changes.isEmpty()) {
            TempBlock layer = changes.removeLast();
            if (layer.isReverted()) continue;
            var stack = TempBlock.getAll(layer.getBlock());
            // A temporary wall can expire before its stone lands. Don't reserve empty sky.
            boolean exposed = configured > 0 && layer.isExposed();
            var decision442 = BloodGate.EarthLayers_recoverSources_decision1.observe(exposed);
            if (decision442.probe == 2) decision442 = decision442.observe(stack != null);
            if (decision442.probe == 3) decision442 = decision442.observe(stack.size() == 1);
            boolean standalone = decision442.accept();
            long delay = BloodRules.ground_retention(configured, exposed, standalone, standalone
                    && layer.getState().getBlockData().equals(layer.getBlockData()));
            if (delay == 0) {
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
