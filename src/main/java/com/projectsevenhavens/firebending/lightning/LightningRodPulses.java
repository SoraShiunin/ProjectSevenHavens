package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.ability.LightningAbility;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.LightningRod;
import org.bukkit.event.block.BlockRedstoneEvent;

import com.projectsevenhavens.util.TempBlock;

/** Shares an exact block-state lease when overlapping bolts power a rod. */
final class LightningRodPulses {
	private static final int MAX_PULSES = 512;
	private static final Map<Block, Pulse> PULSES = new HashMap<>();

	private record Pulse(BlockData original, BlockData powered, Set<LightningAbility> owners) {}

	private LightningRodPulses() {}

	static boolean acquire(LightningAbility owner, Block block) {
		if (!loaded(block) || TempBlock.isTempBlock(block) || !owner.allowed(center(block))) return false;
		BlockData current = block.getBlockData();
		if (!(current instanceof LightningRod rod)) return false;
		Pulse pulse = PULSES.get(block);
		if (pulse != null && !pulse.powered().equals(current)) {
			PULSES.remove(block);
			pulse = null;
		}
		if (pulse == null) {
			if (rod.isPowered() || PULSES.size() >= MAX_PULSES) return false;
			BlockRedstoneEvent event = new BlockRedstoneEvent(block, 0, 15);
			Bukkit.getPluginManager().callEvent(event);
			if (event.getNewCurrent() != 15 || !loaded(block) || !current.equals(block.getBlockData())
					|| !owner.allowed(center(block)) || TempBlock.isTempBlock(block)) return false;
			LightningRod powered = (LightningRod) rod.clone();
			powered.setPowered(true);
			block.setBlockData(powered, true);
			if (!powered.equals(block.getBlockData())) return false;
			pulse = new Pulse(current, powered, new HashSet<>());
			PULSES.put(block, pulse);
		}
		if (pulse.owners().size() >= 32 && !pulse.owners().contains(owner)) return false;
		pulse.owners().add(owner);
		return true;
	}

	static void release(LightningAbility owner, Block block) {
		Pulse pulse = PULSES.get(block);
		if (pulse != null && pulse.owners().remove(owner) && pulse.owners().isEmpty()) finish(block, pulse);
	}

	static void unload(Chunk chunk) {
		for (Block block : List.copyOf(PULSES.keySet())) {
			if (block.getWorld() == chunk.getWorld() && (block.getX() >> 4) == chunk.getX()
					&& (block.getZ() >> 4) == chunk.getZ()) finish(block, PULSES.get(block));
		}
	}

	private static void finish(Block block, Pulse pulse) {
		if (pulse == null || !PULSES.remove(block, pulse) || !loaded(block)
				|| !pulse.powered().equals(block.getBlockData())) return;
		BlockRedstoneEvent event = new BlockRedstoneEvent(block, 15, 0);
		Bukkit.getPluginManager().callEvent(event);
		if (event.getNewCurrent() == 0 && loaded(block) && pulse.powered().equals(block.getBlockData())) {
			block.setBlockData(pulse.original(), true);
		}
	}

	private static boolean loaded(Block block) {
		return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	private static org.bukkit.Location center(Block block) {
		return block.getLocation().add(.5, .5, .5);
	}
}
