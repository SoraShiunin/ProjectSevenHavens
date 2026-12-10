package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;

public class EarthDome extends EarthAbility {

	private Location center;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.HEIGHT)
	private int height;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Set<Block> checked;
	private boolean projected;

	public EarthDome(final Player player, final Location center) {
		this(player, center, false);
	}

	public EarthDome(Player player, Location center, boolean projected) {
		super(player);
		this.projected = projected;

		if (center == null || player == null || bPlayer == null || (!projected && this.bPlayer.isOnCooldown("EarthDome"))) {
			return;
		}

		this.center = center;
		this.radius = getConfig().getDouble("Abilities.Earth.EarthDome.Radius");
		this.height = getConfig().getInt("Abilities.Earth.EarthDome.Height");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthDome.Cooldown");
		this.checked = new HashSet<>();

		this.start(false);
	}

	public EarthDome(final Player player) {
		this(player, player.getLocation().clone().subtract(0, 1, 0));
	}

	private Block getAppropriateBlock(final Location sample) {
		final var world = sample.getWorld();
		final int x = sample.getBlockX(), y = sample.getBlockY(), z = sample.getBlockZ();
		if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;
		for (int offset : new int[]{0, 1, 2, -1, -2, -3, -4}) {
			final int floorY = y + offset;
			if (floorY < world.getMinHeight() || floorY + 1 >= world.getMaxHeight()) continue;
			final Block floor = world.getBlockAt(x, floorY, z);
			final Block above = floor.getRelative(BlockFace.UP);
			if (floor.getType().isSolid() && above.isPassable() && !above.isLiquid()
					&& !com.projectsevenhavens.util.TempBlock.isTempBlock(above) && isEarthbendable(floor)
					&& !GeneralMethods.isRegionProtectedFromBuild(this, floor.getLocation())) return floor;
		}
		return null;
	}

	private List<Location> getCircle(final Location center, final double radius, double interval) {
		final List<Location> result = new ArrayList<>();
		interval = Math.toRadians(Math.abs(interval));
		for (double theta = 0; theta < 2 * Math.PI; theta += interval) {
			final double x = Math.cos(theta) * (radius + (Math.random() / 3.1));
			final double z = Math.sin(theta) * (radius + (Math.random() / 3.1));
			result.add(center.clone().add(x, 0, z));
		}
		return result;
	}

	@Override
	public void progress() {
		boolean forming = false;
		for (int i = 0; i < 2; i++) {
			for (final Location check : this.getCircle(this.center, Math.clamp(this.radius, 1, 6) + i, 10)) {
				final Block currBlock = this.getAppropriateBlock(check);
				if (currBlock == null || !checked.add(currBlock)) {
					continue;
				}

				int columnHeight = Math.clamp(height - i, 1, 12);
				final var world = currBlock.getWorld();
				final int safeDepth = Math.min(columnHeight,
						Math.min(currBlock.getY() - world.getMinHeight() + 1, world.getMaxHeight() - currBlock.getY() - 1));
				if (safeDepth <= 0) continue;
				int depth = getEarthbendableBlocksLength(currBlock, new org.bukkit.util.Vector(0, -1, 0), safeDepth);
				if (!EarthColumnGuard.canShift(this, currBlock, BlockFace.UP, depth)) continue;
				if (!forming && !projected && !com.projectsevenhavens.ability.util.Stamina.spendCombo(player, "EarthDome")) {
					remove();
					return;
				}
				forming = true;
				new RaiseEarth(player, currBlock.getLocation(), safeDepth, false, getConfig().getDouble("Abilities.Earth.EarthDome.Speed", 10));
			}

		}

		if (forming && !projected) this.bPlayer.addCooldown("EarthDome", this.getCooldown());
		this.remove();
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "EarthDomeHidden";
	}

	@Override
	public Location getLocation() {
		return this.center;
	}

	@Override
	public boolean isHiddenAbility() {
		return true;
	}

}
