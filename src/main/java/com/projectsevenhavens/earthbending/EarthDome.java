package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.BloodTuning;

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
	public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.EarthDome.consumesSustainedStamina; }

	public EarthDome(final Player player, final Location center) {
		this(player, center, false);
	}

	public EarthDome(Player player, Location center, boolean projected) {
		super(player);
		this.projected = projected;

		var gate631 = BloodGate.EarthDome_EarthDome_gate1.observe(center == null);
		if (gate631.probe == 2) gate631 = gate631.observe(player == null);
		if (gate631.probe == 3) gate631 = gate631.observe(bPlayer == null);
		if (gate631.probe == 4) gate631 = gate631.observe(projected);
		if (gate631.probe == 5) gate631 = gate631.observe(atCapacity());
		if (gate631.probe == 6) gate631 = gate631.observe(this.bPlayer.isOnCooldown("EarthDome"));
		if (gate631.accept()) {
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
		return !BloodTuning.Quota_EarthDomeAndOthersCasts.admit(getAbilities(EarthDome.class).size()
				+ getAbilities(com.projectsevenhavens.earthbending.combo.EarthDomeOthers.class).size());
	}

	// Both casts use the first exposed solid surface, not the first bendable layer.
	// In particular, a roof, bridge or protected platform must not select a lower floor beneath it.
	public static Block terrainSupport(EarthAbility cast, Location sample) {
		final var world = sample.getWorld();
		final int x = sample.getBlockX(), y = sample.getBlockY(), z = sample.getBlockZ();
		var gate632 = BloodGate.EarthDome_terrainSupport_gate1.observe(world == null);
		if (gate632.probe == 2) gate632 = gate632.observe(world.getWorldBorder().isInside(sample));
		if (gate632.probe == 3) gate632 = gate632.observe(!world.isChunkLoaded(x >> 4, z >> 4));
		if (gate632.accept()) return null;
		int[] heights = new int[8];
		int count = BloodRules.barrier_support(y, world.getMinHeight(), world.getMaxHeight(), heights);
		candidate: for (int index = 0; index < count; index++) {
			final int floorY = heights[index];
			final Block floor = world.getBlockAt(x, floorY, z);
			var gate633 = BloodGate.EarthDome_terrainSupport_gate2.observe(floor.getType() == org.bukkit.Material.SNOW);
			if (gate633.probe == 2) gate633 = gate633.observe(floor.getType().isSolid());
			if (gate633.accept()) continue;
			final Block above = floor.getRelative(BlockFace.UP);
			for (int probes = heights[7]; probes != 0; probes >>>= 4) {
				switch (probes & 15) {
					case BloodRules.BARRIER_OP_EXPOSURE -> {
						boolean snow = above.getType() == org.bukkit.Material.SNOW;
						var decision419 = BloodGate.EarthDome_terrainSupport_decision1.observe(snow);
						if (decision419.probe == 2) decision419 = decision419.observe(EarthLayers.openSurface(cast, above));
						boolean accepted = decision419.accept();
						var decision420 = BloodGate.EarthDome_terrainSupport_decision2.observe(accepted);
						if (decision420.probe == 2) decision420 = decision420.observe(above.getType() == org.bukkit.Material.SNOW);
						boolean stillSnow = decision420.accept();
						var decision421 = BloodGate.EarthDome_terrainSupport_decision3.observe(accepted);
						if (decision421.probe == 2) decision421 = decision421.observe(stillSnow);
						if (decision421.probe == 3) decision421 = decision421.observe(above.isPassable());
						boolean passable = decision421.accept();
						int cover = BloodRules.barrier_surface(snow, accepted, stillSnow, passable,
								(stillSnow || passable) && wet(above));
						if (cover == BloodRules.BARRIER_OP_SKIP) continue candidate;
						if (cover != BloodRules.BARRIER_OP_TEST) return null;
					}
					case BloodRules.BARRIER_OP_MATERIAL -> {
						var gate634 = BloodGate.EarthDome_terrainSupport_gate3.observe(floor.getState() instanceof TileState);
						if (gate634.probe == 2) gate634 = gate634.observe(wet(floor));
						if (gate634.accept()) return null;
					}
					case BloodRules.BARRIER_OP_LEASES -> {
						var gate635 = BloodGate.EarthDome_terrainSupport_gate4.observe(com.projectsevenhavens.util.TempBlock.isTempBlock(above));
						if (gate635.probe == 2) gate635 = gate635.observe(com.projectsevenhavens.util.TempBlock.isTempBlock(floor));
						if (gate635.probe == 3) gate635 = gate635.observe(EarthAbility.isEarthRevertOn());
						if (gate635.probe == 4) gate635 = gate635.observe(EarthLayers.settledSource(floor));
						if (gate635.accept()) return null;
					}
					case BloodRules.BARRIER_OP_BEND -> { if (!cast.isEarthbendable(floor)) return null; }
					case BloodRules.BARRIER_OP_FLOOR -> {
						if (GeneralMethods.isRegionProtectedFromBuild(cast, floor.getLocation())) return null;
					}
					case BloodRules.BARRIER_OP_ABOVE -> {
						if (GeneralMethods.isRegionProtectedFromBuild(cast, above.getLocation())) return null;
					}
					default -> throw new IllegalStateException("Unknown dome surface probe");
				}
			}
			return floor;
		}
		return null;
	}

	private static boolean wet(Block block) {
		return block.isLiquid() || block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged();
	}

	private List<Location> getCircle(final Location center, final double band, double interval) {
		double[] samples = new double[38];
		int used = BloodRules.shape_ring(this.radius, (int) band, Math.toRadians(Math.abs(interval)), 2 * Math.PI, samples);
		double[] draws = new double[4 * (used - 1)];
		int p = 0;
		for (int i = 1; i < used; i++) {
			double theta = samples[i];
			draws[p++] = Math.cos(theta);
			draws[p++] = Math.random();
			draws[p++] = Math.sin(theta);
			draws[p++] = Math.random();
		}
		double[] offsets = new double[p / 2];
		int end = BloodRules.lands_ring(samples[0], draws, offsets);
		final List<Location> result = new ArrayList<>(end / 2);
		for (int i = 0; i < end; i += 2) result.add(center.clone().add(offsets[i], 0, offsets[i+1]));
		return result;
	}

	@Override
	public void progress() {
		final CoreAbility combo = CoreAbility.getAbility(this.projected ? "EarthDomeOthers" : "EarthDome");
		var decision422 = BloodGate.EarthDome_progress_decision1.observe(this.player.isOnline());
		if (decision422.probe == 2) decision422 = decision422.observe(this.player.isDead());
		if (decision422.probe == 3) decision422 = decision422.observe(this.player.getWorld() == this.center.getWorld());
		if (decision422.probe == 4) decision422 = decision422.observe(combo != null);
		if (decision422.probe == 5) decision422 = decision422.observe(this.bPlayer.canBendIgnoreBindsCooldowns(combo));
		boolean eligible = decision422.accept();
		int[] bands = new int[4];
		int count = BloodRules.barrier_rings(projected, eligible,
				eligible && !projected && this.bPlayer.isOnCooldown("EarthDome"), bands);
		if (count == 0) { remove(); return; }
		var group = new EarthColumnShift.Cast("EarthDome", getCooldown(), bands[0] != 0, combo);
		for (int ring = 0; ring < count; ring++) {
			int i = bands[ring + 2];
			for (final Location check : this.getCircle(this.center, i, bands[1])) {
				final Block currBlock = terrainSupport(this, check);
				var gate636 = BloodGate.EarthDome_progress_gate1.observe(currBlock == null);
				if (gate636.probe == 2) gate636 = gate636.observe(checked.add(currBlock));
				if (gate636.accept()) {
					continue;
				}

				final var world = currBlock.getWorld();
				final int safeDepth = BloodRules.soil_dome(height, i, currBlock.getY(), world.getMinHeight(), world.getMaxHeight());
				if (safeDepth <= 0) continue;
				int depth = EarthColumnGuard.risingDepth(this, currBlock, safeDepth);
				if (!EarthColumnGuard.canShift(this, currBlock, BlockFace.UP, depth)) continue;
				var gate637 = BloodGate.EarthDome_progress_gate2.observe(isRemoved());
				if (gate637.probe == 2) gate637 = gate637.observe(player.getWorld() != center.getWorld());
				if (gate637.accept()) {
					remove();
					return;
				}
				new RaiseEarth(player, currBlock.getLocation(), safeDepth, false,
						getConfig().getDouble("Abilities.Earth.EarthDome.Speed", BloodTuning.Read_Earth_EarthDome_Speed), group);
			}
		}
		this.remove();
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDome.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDome.isHarmlessAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.EarthDome.isHiddenAbility;
	}

}
