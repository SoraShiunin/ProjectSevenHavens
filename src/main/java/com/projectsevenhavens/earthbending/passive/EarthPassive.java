package com.projectsevenhavens.earthbending.passive;

import org.bukkit.block.Block;

import com.projectsevenhavens.earthbending.lava.LavaSurgeWall;
import com.projectsevenhavens.earthbending.lava.LavaSurgeWave;
import com.projectsevenhavens.util.TempBlock;

public class EarthPassive {
	public static boolean canPhysicsChange(final Block block) {
		if (LavaSurgeWall.getAffectedBlocks().containsKey(block)) {
			return false;
		} else if (LavaSurgeWall.getWallBlocks().containsKey(block)) {
			return false;
		} else if (LavaSurgeWave.isBlockWave(block)) {
			return false;
		} else if (TempBlock.isTempBlock(block)) {
			return false;
		}

		return true;
	}

	public static boolean canFlowFromTo(final Block from, final Block to) {
		if (LavaSurgeWall.getAffectedBlocks().containsKey(to) || LavaSurgeWall.getAffectedBlocks().containsKey(from)) {
			return false;
		} else if (LavaSurgeWall.getWallBlocks().containsKey(to) || LavaSurgeWall.getWallBlocks().containsKey(from)) {
			return false;
		} else if (LavaSurgeWave.isBlockWave(to) || LavaSurgeWave.isBlockWave(from)) {
			return false;
		}

		return true;
	}
}
