package com.projectsevenhavens.earthbending.passive;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.block.Block;

import com.projectsevenhavens.earthbending.lava.LavaSurgeWall;
import com.projectsevenhavens.earthbending.lava.LavaSurgeWave;
import com.projectsevenhavens.util.TempBlock;

public class EarthPassive {
	private static final long FLOW_PROBES = BloodRules.physics_flow(false, true);
	private static final long UPDATE_PROBES = BloodRules.physics_flow(false, false);

	public static boolean canFlowFromTo(final Block from, final Block to) {
		return allowsChange(FLOW_PROBES, from, to);
	}

	public static boolean canPhysicsChange(final Block block) {
		return allowsChange(UPDATE_PROBES, block, block);
	}

	private static boolean allowsChange(long probes, Block from, Block to) {
		for (; probes != 0; probes >>>= 4) {
			Block cell = (probes & BloodRules.PHYSICS_OP_ORIGIN) != 0 ? from : to;
			boolean blocked = switch ((int) (probes & 7)) {
				case BloodRules.PHYSICS_OP_AFFECTED -> LavaSurgeWall.getAffectedBlocks().containsKey(cell);
				case BloodRules.PHYSICS_OP_WALL -> LavaSurgeWall.getWallBlocks().containsKey(cell);
				case BloodRules.PHYSICS_OP_WAVE -> LavaSurgeWave.isBlockWave(cell);
				case BloodRules.PHYSICS_OP_TEMPORARY -> TempBlock.isTempBlock(cell);
				default -> throw new IllegalStateException("Unknown terrain probe");
			};
			if (blocked) return false;
		}
		return true;
	}

}
