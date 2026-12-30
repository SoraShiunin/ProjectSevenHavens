package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reuse only exposed cells owned by this frame. Shots clear their frame before tracing. */
final class ArmFrame {
	private final double[] points = new double[129 * 3];
	private final Map<Block, TempBlock> held = new HashMap<>();
	private final Map<Block, BlockData> next = new HashMap<>();

	void line(WaterArms owner, CoreAbility source, Location from, Location to, Material type) {
		line(owner, source, from, to, type, null);
	}

	void line(WaterArms owner, CoreAbility source, Location from, Location to, Material type, List<Block> cells) {
		int count = BloodRules.river_arm(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), points);
		var data = type.createBlockData();
		for (int i = 0; i < count; i += 3) {
			Location at = from.clone();
			at.setX(points[i]);
			at.setY(points[i + 1]);
			at.setZ(points[i + 2]);
			var gate2918 = BloodGate.ArmFrame_line_gate1.observe(owner.loaded(at));
			if (gate2918.probe == 2) gate2918 = gate2918.observe(GeneralMethods.isRegionProtectedFromBuild(source, at));
			if (gate2918.probe == 3) gate2918 = gate2918.observe(owner.isRemoved());
			if (gate2918.probe == 4) gate2918 = gate2918.observe(source.isRemoved());
			if (gate2918.accept()) break;
			Block block = at.getBlock();
			var gate2919 = BloodGate.ArmFrame_line_gate2.observe(type == Material.WATER);
			if (gate2919.probe == 2) gate2919 = gate2919.observe(source == owner);
			if (gate2919.probe == 3) gate2919 = gate2919.observe(next.containsKey(block));
			if (gate2919.probe == 4) gate2919 = gate2919.observe(source.reactAt(at));
			if (gate2919.accept()) break;
			// A passable plant or existing water occupies only its own cell. Leave
			// it intact and continue the visible line on the other side.
			boolean occupied = !block.isEmpty() && !contains(block);
			int action = stage(owner, block, data, occupied, occupied && (block.getType() == Material.WATER || block.isPassable()));
			if (action < 0) break;
			if (action == 0) continue;
			var effectGate547 = BloodGate.ArmFrame_line_effect1.observe(cells != null);
			if (effectGate547.probe == 2) effectGate547 = effectGate547.observe(next.containsKey(block));
			if (effectGate547.probe == 3) effectGate547 = effectGate547.observe(cells.isEmpty());
			if (effectGate547.probe == 4) effectGate547 = effectGate547.observe(cells.getLast().equals(block));
			if (effectGate547.accept()) cells.add(block);
		}
	}

	void add(WaterArms owner, Block block, BlockData data) {
		stage(owner, block, data, false, false);
	}

	private int stage(WaterArms owner, Block block, BlockData data, boolean occupied, boolean open) {
		Location feet = occupied ? null : owner.getPlayer().getLocation();
		int action = BloodRules.armswing_cell(occupied, open, next.size(), block.getX(), block.getY(), block.getZ(),
				occupied ? 0 : feet.getX(), occupied ? 0 : feet.getY(), occupied ? 0 : feet.getZ());
		if (action == 1) next.put(block, data);
		return action;
	}

	// Cap only a cell reached by this arm. Never freeze terrain or a living occupant.
	void freezeTip(Block block) {
		BlockData water = next.get(block);
		var gate2920 = BloodGate.ArmFrame_freezeTip_gate1.observe(water == null);
		if (gate2920.probe == 2) gate2920 = gate2920.observe(water.getMaterial() != Material.WATER);
		if (gate2920.accept()) return;
		var ice = Material.ICE.createBlockData();
		if (!TempBlock.occupied(block, ice)) next.put(block, ice);
	}

	void thawTips() {
		for (Block block : Set.copyOf(held.keySet())) {
			TempBlock layer = held.get(block);
			var effectGate548 = BloodGate.ArmFrame_thawTips_effect1.observe(layer != null);
			if (effectGate548.probe == 2) effectGate548 = effectGate548.observe(layer.getBlockData().getMaterial() == Material.ICE);
			if (effectGate548.probe == 3) effectGate548 = effectGate548.observe(held.remove(block, layer));
			if (effectGate548.accept())
				layer.revertBlock();
		}
	}

	void flush(WaterArms owner, CoreAbility source) {
		for (Block block : Set.copyOf(held.keySet())) {
			TempBlock layer = held.get(block);
			var gate2921 = BloodGate.ArmFrame_flush_gate1.observe(layer != null);
			if (gate2921.probe == 2) gate2921 = gate2921.observe(next.containsKey(block));
			if (gate2921.probe == 3) gate2921 = gate2921.observe(layer.isExposed());
			if (gate2921.probe == 4) gate2921 = gate2921.observe(block.getBlockData().equals(next.get(block)));
			if (gate2921.probe == 5) gate2921 = gate2921.observe(GeneralMethods.isRegionProtectedFromBuild(source, block.getLocation()));
			if (gate2921.accept()) {
				held.remove(block, layer);
				layer.revertBlock();
			}
		}
		var pending = Map.copyOf(next);
		next.clear();
		for (var entry : pending.entrySet()) {
			Block block = entry.getKey();
			var gate2922 = BloodGate.ArmFrame_flush_gate2.observe(held.containsKey(block));
			if (gate2922.probe == 2) gate2922 = gate2922.observe(owner.loaded(block.getLocation()));
			if (gate2922.probe == 3) gate2922 = gate2922.observe(GeneralMethods.isRegionProtectedFromBuild(source, block.getLocation()));
			if (gate2922.probe == 4) gate2922 = gate2922.observe(block.isEmpty());
			if (gate2922.probe == 5) gate2922 = gate2922.observe(TempBlock.isTempBlock(block));
			if (gate2922.probe == 6) gate2922 = gate2922.observe(source.isRemoved());
			if (gate2922.probe == 7) gate2922 = gate2922.observe(owner.isRemoved());
			if (gate2922.accept()) continue;
			TempBlock layer = new TempBlock(block, entry.getValue(), source).setCanSuffocate(false);
			if (entry.getValue().getMaterial() == Material.ICE) layer.surface(ElementalPart.ICE, null);
			var effectGate549 = BloodGate.ArmFrame_flush_effect1.observe(source.isRemoved());
			if (effectGate549.probe == 2) effectGate549 = effectGate549.observe(owner.isRemoved());
			if (effectGate549.probe == 3) effectGate549 = effectGate549.observe(layer.isExposed());
			if (effectGate549.accept()) layer.revertBlock();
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
