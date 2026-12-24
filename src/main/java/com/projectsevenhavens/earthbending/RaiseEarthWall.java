package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.GeneralMethods;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;

public class RaiseEarthWall extends EarthAbility {

	@Attribute(Attribute.SELECT_RANGE)
	private int selectRange;
	@Attribute(Attribute.HEIGHT)
	private int height;
	@Attribute(Attribute.WIDTH)
	private int width;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Location location;

	@Override
	public boolean consumesSustainedStamina() { return false; }

	public RaiseEarthWall(final Player player) {
		super(player);
		this.selectRange = getConfig().getInt("Abilities.Earth.RaiseEarth.Wall.SelectRange");
		this.height = getConfig().getInt("Abilities.Earth.RaiseEarth.Wall.Height");
		this.width = getConfig().getInt("Abilities.Earth.RaiseEarth.Wall.Width");
		this.cooldown = getConfig().getLong("Abilities.Earth.RaiseEarth.Wall.Cooldown");

		if (!this.bPlayer.canBend(this) || this.bPlayer.isOnCooldown("RaiseEarthWall")) {
			return;
		}

		this.start(false);
	}

	private static Vector getDegreeRoundedVector(Vector vec, final double degreeIncrement) {
		if (vec == null) {
			return null;
		}
		vec = vec.normalize();
		final double[] dims = { vec.getX(), vec.getY(), vec.getZ() };

		for (int i = 0; i < dims.length; i++) {
			final double dim = dims[i];
			final int sign = dim >= 0 ? 1 : -1;
			final int dimDivIncr = (int) (dim / degreeIncrement);

			final double lowerBound = dimDivIncr * degreeIncrement;
			final double upperBound = (dimDivIncr + (1 * sign)) * degreeIncrement;

			if (Math.abs(dim - lowerBound) < Math.abs(dim - upperBound)) {
				dims[i] = lowerBound;
			} else {
				dims[i] = upperBound;
			}
		}
		return new Vector(dims[0], dims[1], dims[2]);
	}

	@Override
	public String getName() {
		return "RaiseEarth";
	}

	@Override
	public void progress() {
		if (!bPlayer.canBend(this) || bPlayer.isOnCooldown("RaiseEarthWall")) { remove(); return; }
		final Location eye = GeneralMethods.getBendingEye(player);
		eye.setPitch(0);
		final Vector direction = eye.getDirection();
		double ox, oy, oz;
		direction.setY(0);
		ox = -direction.getZ();
		oy = 0;
		oz = direction.getX();

		Vector orth = new Vector(ox, oy, oz);
		if (orth.lengthSquared() < .000001) { remove(); return; }
		orth = orth.normalize();
		orth = getDegreeRoundedVector(orth, 0.25);

		final Block sblock = BlockSource.getEarthSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN, false);

		if (sblock == null) {
			Block selected = EarthColumnGuard.target(this, selectRange, height, true);
			if (selected == null) { remove(); return; }
			this.location = selected.getLocation();
		} else {
			this.location = sblock.getLocation();
		}
		if (!EarthColumnGuard.canCaptureDrySource(this, location.getBlock())) { remove(); return; }

		var seeds = new java.util.LinkedHashSet<Block>();
		int count = Math.clamp(width, 1, 16);
		for (int i = 0; i < count; i++) {
			Block block = location.clone().add(orth.clone().multiply(i - count / 2.0)).getBlock();
			if (!EarthColumnGuard.canReadRisingCell(this, block)) continue;
			if (block.getType() == org.bukkit.Material.SNOW || block.isPassable() && isTransparent(block)) {
				for (int depth = 1; depth < Math.min(16, height); depth++) {
					final Block below = block.getRelative(BlockFace.DOWN);
					if (!EarthColumnGuard.canReadRisingCell(this, below)) break;
					block = below;
					if (EarthColumnGuard.canCaptureRisingSource(this, block)
							|| block.getType() != org.bukkit.Material.SNOW && (!block.isPassable() || !isTransparent(block))) break;
				}
			} else if (EarthColumnGuard.canCaptureRisingSource(this, block)) {
				for (int rise = 1; rise < Math.min(16, height); rise++) {
					final Block above = block.getRelative(BlockFace.UP);
					if (!EarthColumnGuard.canCaptureRisingSource(this, above)) break;
					block = above;
				}
			}
			int depth = EarthColumnGuard.risingDepth(this, block, Math.clamp(height, 1, 16));
			if (EarthColumnGuard.canShift(this, block, BlockFace.UP, depth)) seeds.add(block);
		}
		if (!seeds.isEmpty()) {
			var cast = new EarthColumnShift.Cast("RaiseEarthWall", cooldown, false);
			for (Block block : seeds) {
				if (isRemoved()) break;
				RaiseEarth column = new RaiseEarth(player, block.getLocation(), height, false,
						getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed"), cast);
				column.wallSection(cast);
				column.setNoiseReduction(Math.max(1, count / 2));
			}
		}
		this.remove();
	}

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

	public int getRange() {
		return this.selectRange;
	}

	public void setRange(final int range) {
		this.selectRange = range;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public int getWidth() {
		return this.width;
	}

	public void setWidth(final int width) {
		this.width = width;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public int getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final int selectRange) {
		this.selectRange = selectRange;
	}

}
