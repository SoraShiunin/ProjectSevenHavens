package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
	private static final Map<Block, Pulse> PULSES = new HashMap<>();

	private record Pulse(BlockData original, BlockData powered, Set<LightningAbility> owners) {}

	private LightningRodPulses() {}

	static boolean acquire(LightningAbility owner, Block block) {
		var gate1505 = BloodGate.LightningRodPulses_acquire_gate1.observe(loaded(block));
		if (gate1505.probe == 2) gate1505 = gate1505.observe(TempBlock.isTempBlock(block));
		if (gate1505.probe == 3) gate1505 = gate1505.observe(owner.allowed(center(block)));
		if (gate1505.accept()) return false;
		BlockData current = block.getBlockData();
		if (!(current instanceof LightningRod rod)) return false;
		Pulse pulse = PULSES.get(block);
		int decision = BloodRules.heat_rod(pulse != null, pulse != null && pulse.powered().equals(current),
				rod.isPowered(), PULSES.size(), pulse == null ? 0 : pulse.owners().size(),
				pulse != null && pulse.owners().contains(owner));
		if ((decision & 4) != 0) PULSES.remove(block);
		if ((decision & 3) == 0) return false;
		if ((decision & 1) != 0) {
			BlockRedstoneEvent event = new BlockRedstoneEvent(block, 0, 15);
			Bukkit.getPluginManager().callEvent(event);
			var gate1506 = BloodGate.LightningRodPulses_acquire_gate2.observe(event.getNewCurrent() != 15);
			if (gate1506.probe == 2) gate1506 = gate1506.observe(loaded(block));
			if (gate1506.probe == 3) gate1506 = gate1506.observe(current.equals(block.getBlockData()));
			if (gate1506.probe == 4) gate1506 = gate1506.observe(owner.allowed(center(block)));
			if (gate1506.probe == 5) gate1506 = gate1506.observe(TempBlock.isTempBlock(block));
			if (gate1506.accept()) return false;
			LightningRod powered = (LightningRod) rod.clone();
			powered.setPowered(true);
			block.setBlockData(powered, true);
			if (!powered.equals(block.getBlockData())) return false;
			pulse = new Pulse(current, powered, new HashSet<>());
			PULSES.put(block, pulse);
		}
		pulse.owners().add(owner);
		return true;
	}

	static void release(LightningAbility owner, Block block) {
		Pulse pulse = PULSES.get(block);
		var effectGate259 = BloodGate.LightningRodPulses_release_effect1.observe(pulse != null);
		if (effectGate259.probe == 2) effectGate259 = effectGate259.observe(pulse.owners().remove(owner));
		if (effectGate259.probe == 3) effectGate259 = effectGate259.observe(pulse.owners().isEmpty());
		if (effectGate259.accept()) finish(block, pulse);
	}

	static void unload(Chunk chunk) {
		if (PULSES.isEmpty()) return;
		List<Block> leases = List.copyOf(PULSES.keySet());
		int[] positions = new int[3 * leases.size()];
		for (int i = 0; i < leases.size(); i++) {
			Block block = leases.get(i);
			if (block.getWorld() != chunk.getWorld()) continue;
			positions[3*i] = 1;
			positions[3*i+1] = block.getX();
			positions[3*i+2] = block.getZ();
		}
		int count = BloodRules.charge_unload(chunk.getX(), chunk.getZ(), positions);
		for (int i = 0; i < count; i++) {
			Block block = leases.get(positions[i]);
			finish(block, PULSES.get(block));
		}
	}

	private static void finish(Block block, Pulse pulse) {
		var gate1507 = BloodGate.LightningRodPulses_finish_gate1.observe(pulse == null);
		if (gate1507.probe == 2) gate1507 = gate1507.observe(PULSES.remove(block, pulse));
		if (gate1507.probe == 3) gate1507 = gate1507.observe(loaded(block));
		if (gate1507.probe == 4) gate1507 = gate1507.observe(pulse.powered().equals(block.getBlockData()));
		if (gate1507.accept()) return;
		BlockRedstoneEvent event = new BlockRedstoneEvent(block, 15, 0);
		Bukkit.getPluginManager().callEvent(event);
		var gate1508 = BloodGate.LightningRodPulses_finish_gate2.observe(event.getNewCurrent() == 0);
		if (gate1508.probe == 2) gate1508 = gate1508.observe(loaded(block));
		if (gate1508.probe == 3) gate1508 = gate1508.observe(pulse.powered().equals(block.getBlockData()));
		if (gate1508.accept()) {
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
