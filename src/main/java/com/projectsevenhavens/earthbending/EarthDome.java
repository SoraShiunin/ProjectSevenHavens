package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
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

	@Override
	public boolean consumesSustainedStamina() { return false; }

	public EarthDome(final Player player, final Location center) {
		this(player, center, false);
	}

	public EarthDome(Player player, Location center, boolean projected) {
		super(player);
		this.projected = projected;

		if (center == null || player == null || bPlayer == null || !projected && (atCapacity() || this.bPlayer.isOnCooldown("EarthDome"))) {
			return;
		}

		this.center = center.clone();
		this.radius = getConfig().getDouble("Abilities.Earth.EarthDome.Radius");
		this.height = getConfig().getInt("Abilities.Earth.EarthDome.Height");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthDome.Cooldown");
		this.checked = new HashSet<>();

		this.start(false);
	}

	public EarthDome(final Player player) {
		this(player, player.getLocation().clone().subtract(0, 1, 0));
	}

	public static boolean atCapacity() {
		return getAbilities(EarthDome.class).size()
				+ getAbilities(com.projectsevenhavens.earthbending.combo.EarthDomeOthers.class).size() >= 96;
	}

	// Both casts use the first exposed solid surface, not the first bendable layer.
	// In particular, a roof, bridge or protected platform must not select a lower floor beneath it.
	public static Block terrainSupport(EarthAbility cast, Location sample) {
		final var world = sample.getWorld();
		final int x = sample.getBlockX(), y = sample.getBlockY(), z = sample.getBlockZ();
		if (world == null || !world.getWorldBorder().isInside(sample) || !world.isChunkLoaded(x >> 4, z >> 4)) return null;
		for (int offset = 2; offset >= -4; offset--) {
			final int floorY = y + offset;
			if (floorY < world.getMinHeight() || floorY + 1 >= world.getMaxHeight()) continue;
			final Block floor = world.getBlockAt(x, floorY, z);
			if (floor.getType() == org.bukkit.Material.SNOW || !floor.getType().isSolid()) continue;
			final Block above = floor.getRelative(BlockFace.UP);
			if (above.getType() == org.bukkit.Material.SNOW && !EarthLayers.openSurface(cast, above)) return null;
			if (above.getType() != org.bukkit.Material.SNOW && !above.isPassable() || wet(above)) continue;
			if (floor.getState() instanceof TileState || wet(floor) || com.projectsevenhavens.util.TempBlock.isTempBlock(above)
					|| com.projectsevenhavens.util.TempBlock.isTempBlock(floor)
							&& (!EarthAbility.isEarthRevertOn() || !EarthLayers.settledSource(floor))
					|| !cast.isEarthbendable(floor)
					|| GeneralMethods.isRegionProtectedFromBuild(cast, floor.getLocation())
					|| GeneralMethods.isRegionProtectedFromBuild(cast, above.getLocation())) return null;
			return floor;
		}
		return null;
	}

	private static boolean wet(Block block) {
		return block.isLiquid() || block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged();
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
		final CoreAbility combo = CoreAbility.getAbility(this.projected ? "EarthDomeOthers" : "EarthDome");
		if (!this.player.isOnline() || this.player.isDead() || this.player.getWorld() != this.center.getWorld()
				|| combo == null || !this.bPlayer.canBendIgnoreBindsCooldowns(combo)
				|| !this.projected && this.bPlayer.isOnCooldown("EarthDome")) {
			this.remove();
			return;
		}
		// Projected domes paid when the trail launched. A self dome pays once when
		// its first column is actually ready to lift terrain or a rider.
		var group = new EarthColumnShift.Cast("EarthDome", getCooldown(), projected, combo);
		for (int i = 0; i < 2; i++) {
			for (final Location check : this.getCircle(this.center, Math.clamp(this.radius, 1, 6) + i, 10)) {
				final Block currBlock = terrainSupport(this, check);
				if (currBlock == null || !checked.add(currBlock)) {
					continue;
				}

				int columnHeight = Math.clamp(height - i, 1, 12);
				final var world = currBlock.getWorld();
				final int safeDepth = Math.min(columnHeight,
						Math.min(currBlock.getY() - world.getMinHeight() + 1, world.getMaxHeight() - currBlock.getY() - 1));
				if (safeDepth <= 0) continue;
				int depth = EarthColumnGuard.risingDepth(this, currBlock, safeDepth);
				if (!EarthColumnGuard.canShift(this, currBlock, BlockFace.UP, depth)) continue;
				if (isRemoved() || player.getWorld() != center.getWorld()) {
					remove();
					return;
				}
				new RaiseEarth(player, currBlock.getLocation(), safeDepth, false,
						getConfig().getDouble("Abilities.Earth.EarthDome.Speed", 10), group);
			}
		}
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
