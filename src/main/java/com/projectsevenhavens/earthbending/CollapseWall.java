package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;

public class CollapseWall extends EarthAbility {

	@Attribute(Attribute.SELECT_RANGE)
	private int selectRange;
	@Attribute(Attribute.HEIGHT)
	private int height;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.RADIUS)
	private double radius;
	private Location location;
	private Map<Block, Block> blocks;
	private Map<Block, Integer> baseBlocks;
	private final int[] descent = new int[8];
	private int plannedHeight, descentLength;

	public CollapseWall(final Player player) {
		super(player);

		var gate556 = BloodGate.CollapseWall_CollapseWall_gate1.observe(this.bPlayer.canBend(this));
		if (gate556.probe == 2) gate556 = gate556.observe(this.bPlayer.isOnCooldown("CollapseWall"));
		if (gate556.accept()) {
			return;
		}

		this.selectRange = getConfig().getInt("Abilities.Earth.Collapse.SelectRange");
		this.height = getConfig().getInt("Abilities.Earth.Collapse.Wall.Height");
		this.radius = getConfig().getDouble("Abilities.Earth.Collapse.Radius");
		this.cooldown = getConfig().getLong("Abilities.Earth.Collapse.Wall.Cooldown");
		this.recalculateAttributes();
		plannedHeight = height;
		descentLength = BloodRules.finalquake_descent(radius, plannedHeight, true, descent);
		if (descentLength < 0) return;
		this.blocks = new ConcurrentHashMap<>();
		this.baseBlocks = new ConcurrentHashMap<>();

		final Block sblock = BlockSource.getEarthSourceBlock(player, this.selectRange, ClickType.SHIFT_DOWN, false);
		if (sblock == null) {
			Block selected = EarthColumnGuard.target(this, selectRange,
					getConfig().getInt("Abilities.Earth.Collapse.Column.Height"), false);
			if (selected == null) return;
			this.location = selected.getLocation();
		} else {
			this.location = sblock.getLocation();
		}

		Block source = this.location.getBlock();
		if (!EarthColumnGuard.canCaptureDrySource(this, source)) return;

		int columnHeight = getConfig().getInt("Abilities.Earth.Collapse.Column.Height");
		int[] bounds = new int[2];
		int[] candidates = new int[17 * 9 * 17 * 3];
		int used = BloodRules.pillars_fan(radius, columnHeight, candidates, bounds);
		for (int p = 0; p < used && baseBlocks.size() < bounds[1]; p += 3) {
			Block block = source.getRelative(candidates[p], candidates[p + 1], candidates[p + 2]);
			var gate557 = BloodGate.CollapseWall_CollapseWall_gate2.observe(blocks.containsKey(block));
			if (gate557.probe == 2) gate557 = gate557.observe(EarthColumnGuard.canCaptureDrySource(this, block));
			if (gate557.accept()) {
				getAffectedBlocks(block);
			}
		}

		baseBlocks.keySet().removeIf(base -> !EarthColumnGuard.canCollapse(this, base,
				EarthColumnGuard.collapseDepth(this, base, bounds[0])));
		var cast = new EarthColumnShift.Cast("CollapseWall", cooldown, false);
		for (final Block block : this.baseBlocks.keySet()) {
			if (isRemoved()) break;
			new Collapse(player, block.getLocation(), false, cast);
		}
	}

	private void getAffectedBlocks(final Block block) {
		int tall = 0;
		Block baseBlock = block;
		final ArrayList<Block> bendableBlocks = new ArrayList<Block>();
		bendableBlocks.add(block);

		while (true) {
			if (plannedHeight != height) {
				plannedHeight = height;
				descentLength = BloodRules.finalquake_descent(radius, plannedHeight, false, descent);
			}
			if (tall >= descentLength) break;
			Block next = block.getRelative(BlockFace.DOWN, descent[tall]);
			if (!EarthColumnGuard.canCaptureDrySource(this, next)) break;
			baseBlock = next;
			bendableBlocks.add(next);
			tall++;
		}

		this.baseBlocks.put(baseBlock, tall);
		for (final Block blocki : bendableBlocks) {
			this.blocks.put(blocki, baseBlock);
		}
	}

	@Override
	public String getName() {
		return "Collapse";
	}

	@Override
	public void progress() {}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.CollapseWall.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.CollapseWall.isHarmlessAbility;
	}

	public int getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final int selectRange) {
		this.selectRange = selectRange;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public Map<Block, Block> getBlocks() {
		return this.blocks;
	}

	public Map<Block, Integer> getBaseBlocks() {
		return this.baseBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
