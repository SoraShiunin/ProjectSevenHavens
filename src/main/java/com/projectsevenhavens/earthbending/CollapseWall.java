package com.projectsevenhavens.earthbending;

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

	public CollapseWall(final Player player) {
		super(player);

		if (!this.bPlayer.canBend(this) || this.bPlayer.isOnCooldown("CollapseWall")) {
			return;
		}

		this.selectRange = getConfig().getInt("Abilities.Earth.Collapse.SelectRange");
		this.height = getConfig().getInt("Abilities.Earth.Collapse.Wall.Height");
		this.radius = getConfig().getDouble("Abilities.Earth.Collapse.Radius");
		this.cooldown = getConfig().getLong("Abilities.Earth.Collapse.Wall.Cooldown");
		this.recalculateAttributes();
		if (!Double.isFinite(radius) || radius <= 0) return;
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

		int extent = (int) Math.clamp(Math.ceil(radius), 1, 8);
		int columnHeight = Math.clamp(getConfig().getInt("Abilities.Earth.Collapse.Column.Height"), 0, 16);
		for (int x = -extent; x <= extent && baseBlocks.size() < 128; x++) {
			for (int y = 0; y <= extent && baseBlocks.size() < 128; y++) {
				for (int z = -extent; z <= extent && baseBlocks.size() < 128; z++) {
					if (x * x + y * y + z * z > radius * radius) continue;
					Block block = source.getRelative(x, y, z);
					if (!blocks.containsKey(block) && EarthColumnGuard.canCaptureDrySource(this, block)) {
						getAffectedBlocks(block);
					}
				}
			}
		}

		baseBlocks.keySet().removeIf(base -> !EarthColumnGuard.canCollapse(this, base,
				EarthColumnGuard.collapseDepth(this, base, columnHeight)));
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

		for (int i = 1; i <= Math.min(this.height, 8); i++) {
			final Block blocki = block.getRelative(BlockFace.DOWN, i);
			if (EarthColumnGuard.canCaptureDrySource(this, blocki)) {
				baseBlock = blocki;
				bendableBlocks.add(blocki);
				tall++;
			} else {
				break;
			}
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
