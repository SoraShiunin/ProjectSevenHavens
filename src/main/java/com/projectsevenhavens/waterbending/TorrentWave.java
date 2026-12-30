package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class TorrentWave extends WaterAbility {

	private long time;
	private long interval;
	private final long[] waveClock = {19, -1};
	private final double[] waveFrame = new double[3];
	private double[] bearings;
	private double[] directions;
	private int soundStride;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double radius;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double maxRadius;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.HEIGHT)
	private double maxHeight;
	@Attribute("Grow" + Attribute.SPEED) @DayNightFactor
	private double growSpeed;
	private Location origin;
    private boolean returnableWater;
	private ArrayList<TempBlock> blocks;
	private ArrayList<Entity> affectedEntities;
	private Map<Integer, ConcurrentHashMap<Integer, Double>> heights;

	public TorrentWave(final Player player, final double radius) {
		this(player, player.getEyeLocation(), radius);
	}

	public TorrentWave(final Player player, final Location location, final double radius) {
        this(player, location, radius, false);
    }

    TorrentWave(final Player player, final Location location, final double radius, boolean returnableWater) {
		super(player);
        this.returnableWater = returnableWater;

		if (this.bPlayer.isOnCooldown("TorrentWave")) {
			return;
		}

		this.radius = radius;
		this.interval = getConfig().getLong("Abilities.Water.Torrent.Wave.Interval");
		this.maxHeight = getConfig().getDouble("Abilities.Water.Torrent.Wave.Height");
		this.maxRadius = getConfig().getDouble("Abilities.Water.Torrent.Wave.Radius");
		this.knockback = getConfig().getDouble("Abilities.Water.Torrent.Wave.Knockback");
		this.cooldown = getConfig().getLong("Abilities.Water.Torrent.Wave.Cooldown");
		this.growSpeed = getConfig().getDouble("Abilities.Water.Torrent.Wave.GrowSpeed");
		this.origin = location.clone();
		this.time = System.currentTimeMillis();
		this.blocks = new ArrayList<>();
		this.affectedEntities = new ArrayList<>();

		//this.knockback = this.getNightFactor(this.knockback);
		//this.maxRadius = this.getNightFactor(this.maxRadius);

		this.initializeHeightsMap();
		if (heights == null) { heights = new ConcurrentHashMap<>(); return; }
		this.start(false);
		if (isStarted()) this.bPlayer.addCooldown("TorrentWave", this.cooldown);
	}

	private void initializeHeightsMap() {
		double[] rays = new double[257];
		int count = BloodRules.tentacle_wave(radius, maxRadius, maxHeight, growSpeed,
				Math.toDegrees(1 / (maxRadius + 2)), rays);
		if (count < 0) return;
		bearings = java.util.Arrays.copyOf(rays, count);
		directions = new double[2 * count];
		for (int j = 0; j < count; j++) {
			double theta = Math.toRadians(rays[j]);
			directions[2*j] = Math.cos(theta);
			directions[2*j+1] = Math.sin(theta);
		}
		this.heights = new ConcurrentHashMap<>();
		for (int i = -1; i <= rays[256]; i++) {
			final ConcurrentHashMap<Integer, Double> angles = new ConcurrentHashMap<>();
			for (int j = 0; j < count; j++) angles.put(j, rays[j]);
			this.heights.put(i, angles);
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		// Only the aimed train sustains Torrent. The expanding wave follows a paid release.
		return com.projectsevenhavens.util.BloodCatalog.TorrentWave.consumesSustainedStamina;
	}

	@Override
	public void progress() {
		var decision1209 = BloodGate.TorrentWave_progress_decision1.observe(loaded(origin));
		if (decision1209.probe == 2) decision1209 = decision1209.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean allowed = decision1209.accept() && !isRemoved() && loaded(origin);
		int action = BloodRules.tentacle_burst(allowed, getRunningTicks(), interval, radius, maxRadius,
				growSpeed, maxHeight, waveClock, waveFrame);
		if (action < 0) {
			remove();
			if (action == -1) returnWater();
		} else if (action > 0) {
			radius = waveFrame[0];
			soundStride = action;
			formBurst();
			time = System.currentTimeMillis();
		}
	}

	private boolean loaded(Location point) {
		if (point == null || !point.isWorldLoaded()) return false;
		var world = point.getWorld();
		return world == player.getWorld() && point.getBlockY() >= world.getMinHeight()
				&& point.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private void formBurst() {
		Map<Block, TempBlock> previous = new java.util.HashMap<>();
		for (TempBlock lease : blocks) previous.put(lease.getBlock(), lease);
		this.affectedEntities.clear();
		final var torrentBlocks = new java.util.HashSet<Block>();
		double[] extent = waveFrame.clone();
		int soundStride = this.soundStride;
		double[] offsets = new double[directions.length];
		double plannedRadius = radius;
		BloodRules.tentacle_sweep(plannedRadius, directions, offsets);
		final var indexList = origin.getWorld().getNearbyEntities(origin, extent[1], extent[2], extent[1],
				target -> target instanceof org.bukkit.entity.LivingEntity && target != player);

		for (final int id : this.heights.keySet()) {
			final ConcurrentHashMap<Integer, Double> angles = this.heights.get(id);
			for (final int index : angles.keySet()) {
				final double angle = angles.get(index);
				if (plannedRadius != radius) BloodRules.tentacle_sweep(plannedRadius = radius, directions, offsets);
				Location location = origin.clone();
				var gate2536 = BloodGate.TorrentWave_formBurst_gate1.observe(index >= 0);
				if (gate2536.probe == 2) gate2536 = gate2536.observe(index < bearings.length);
				if (gate2536.probe == 3) gate2536 = gate2536.observe(Double.compare(angle, bearings[index]) == 0);
				if (gate2536.accept()) {
					location.add(offsets[2*index], id, offsets[2*index+1]);
				} else {
					// Plugins may replace bearings through the public heights map.
					double theta = Math.toRadians(angle);
					double[] pair = {Math.cos(theta), Math.sin(theta)};
					BloodRules.tentacle_path(radius, pair);
					location.add(pair[0], id, pair[1]);
				}
				var decision1210 = BloodGate.TorrentWave_formBurst_decision1.observe(loaded(location));
				if (decision1210.probe == 2) decision1210 = decision1210.observe(RegionProtection.isRegionProtected(this, location));
				boolean blocked = decision1210.accept();
				if (isRemoved()) return;
				var gate2537 = BloodGate.TorrentWave_formBurst_gate2.observe(blocked);
				if (gate2537.probe == 2) gate2537 = gate2537.observe(loaded(location));
				if (gate2537.accept()) {
					angles.remove(index);
					continue;
				}
				final Block block = location.getBlock();
				// The budget applies to this frame, including reused water exactly once.
				// An overlapping ray or a full frame can separate again on the next step.
				var liveBranch805 = BloodGate.TorrentWave_formBurst_branch1.observe(torrentBlocks.contains(block));
				if (liveBranch805.probe == 2) liveBranch805 = liveBranch805.observe(BloodTuning.Quota_TorrentWave_torrentBlocks.admit(torrentBlocks.size()));
				if (liveBranch805.accept()) continue;
				var gate2538 = BloodGate.TorrentWave_formBurst_gate3.observe(previous.containsKey(block));
				if (gate2538.probe == 2) gate2538 = gate2538.observe(contactWater(block));
				if (gate2538.accept()) { angles.remove(index); continue; }
				TempBlock retained = previous.get(block);
				var gate2539 = BloodGate.TorrentWave_formBurst_gate4.observe(retained != null);
				if (gate2539.probe == 2) gate2539 = gate2539.observe(retained.isExposed());
				if (gate2539.probe == 3) gate2539 = gate2539.observe(block.getType() == Material.WATER);
				if (gate2539.accept()) {
					previous.remove(block);
				} else {
					var liveBranch806 = BloodGate.TorrentWave_formBurst_branch2.observe(block.isPassable());
					if (liveBranch806.probe == 2) liveBranch806 = liveBranch806.observe(block.getType() != Material.LAVA);
					if (liveBranch806.probe == 3) liveBranch806 = liveBranch806.observe(TempBlock.isTempBlock(block));
					if (liveBranch806.probe == 4) liveBranch806 = liveBranch806.observe(TempBlock.hasRecoveryRecord(block));
					if (liveBranch806.probe == 5) liveBranch806 = liveBranch806.observe(block.getState() instanceof org.bukkit.block.TileState);
					if (liveBranch806.accept()) {
					TempBlock water = new TempBlock(block, Material.WATER.createBlockData(), this).setBendableSource(false);
					var gate2540 = BloodGate.TorrentWave_formBurst_gate5.observe(water.isExposed());
					if (gate2540.probe == 2) gate2540 = gate2540.observe(isRemoved());
					if (gate2540.accept()) {
						WaterSourceVolume.releaseLayer(water);
						if (isRemoved()) return;
						continue;
					}
					blocks.add(water);
				} else {
					angles.remove(index);
					continue;
				}
				}
				torrentBlocks.add(block);

				if (radius != extent[0]) soundStride = BloodRules.tide_wave_frame(radius, maxHeight, extent);
				if ((index + id + this.getStartTick()) % soundStride == 0) {
					playWaterbendingSound(location);
				}

				for (final Entity entity : indexList) {
					var gate2541 = BloodGate.TorrentWave_formBurst_gate6.observe(affectedEntities.contains(entity));
					if (gate2541.probe == 2) gate2541 = gate2541.observe(entity.getWorld() != origin.getWorld());
					if (gate2541.probe == 3) gate2541 = gate2541.observe(entity.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(block)));
					if (gate2541.probe == 4) gate2541 = gate2541.observe(mayMove(entity));
					if (gate2541.probe == 5) gate2541 = gate2541.observe(WaterSpout.clearTravelPath(origin, entity.getBoundingBox().getCenter().subtract(origin.toVector()), .1));
					if (gate2541.accept()) continue;
					affectedEntities.add(entity);
					affect(entity);
					if (isRemoved()) return;
				}

			}
			if (angles.isEmpty()) {
				this.heights.remove(id);
			}
		}
		for (TempBlock expired : previous.values()) WaterSourceVolume.releaseLayer(expired);
		blocks.removeIf(lease -> previous.get(lease.getBlock()) == lease);
		if (this.heights.isEmpty() || blocks.isEmpty()) {
			this.remove();
		}
	}

	private boolean mayMove(Entity entity) {
		var gate2542 = BloodGate.TorrentWave_mayMove_gate1.observe(isRemoved());
		if (gate2542.probe == 2) gate2542 = gate2542.observe(entity == player);
		if (gate2542.probe == 3) gate2542 = gate2542.observe(entity.isValid());
		if (gate2542.probe == 4) gate2542 = gate2542.observe(entity.isDead());
		if (gate2542.probe == 5) gate2542 = gate2542.observe(entity.isInvulnerable());
		if (gate2542.probe == 6) gate2542 = gate2542.observe(entity instanceof org.bukkit.entity.ArmorStand);
		if (gate2542.probe == 7) gate2542 = gate2542.observe(entity.hasMetadata("BendingImmunity"));
		if (gate2542.probe == 8) gate2542 = gate2542.observe(entity.hasMetadata("BendingMovementImmunity"));
		if (gate2542.probe == 9) gate2542 = gate2542.observe(entity.getWorld() != origin.getWorld());
		if (gate2542.probe == 10) gate2542 = gate2542.observe(BendingBoardManager.isTeammate(player, entity));
		if (gate2542.probe == 11) gate2542 = gate2542.observe(RegionProtection.isRegionProtected(this, entity.getLocation()));
		if (gate2542.accept()) return false;
		return !(entity instanceof Player target) || target.isOnline() && player.canSee(target) && player.getWorld().getPVP()
				&& target.getGameMode() != org.bukkit.GameMode.CREATIVE && target.getGameMode() != org.bukkit.GameMode.SPECTATOR
				&& !Commands.invincible.contains(target.getName());
	}

	private void affect(final Entity entity) {
		final Vector direction = GeneralMethods.getDirection(this.origin, entity.getLocation());
		double[] delta = new double[2];
		if (!BloodRules.torrent_push(direction.getX(), direction.getZ(), 1, 0, knockback, false, delta)) return;
		Vector push = entity.getVelocity().clone().add(new Vector(delta[0], 0, delta[1]));
		GeneralMethods.trySetVelocity(this, entity, push, (target, actual) ->
				target == entity && mayMove(target) && Double.isFinite(actual.lengthSquared())
				&& loaded(target.getLocation().add(actual))
				&& !RegionProtection.isRegionProtected(this, target.getLocation().add(actual)));
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		for (final TempBlock block : this.blocks) WaterSourceVolume.releaseLayer(block);
		blocks.clear();
	}

	private void returnWater() {
		if (!loaded(origin)) return;
		Location caster = player.getLocation();
		if (!BloodRules.tide_return(origin.getX(), origin.getY(), origin.getZ(), caster.getX(), caster.getY(),
				caster.getZ(), radius, maxRadius, returnableWater, waveFrame)) return;
		final Location location = new Location(origin.getWorld(), waveFrame[0], origin.getY(), origin.getZ());
		// The outer edge can be in a different chunk from the wave's origin.
		if (!loaded(location)) return;
        if (BloodRules.tentacle_refund(false, WaterReturn.canRefill(player), false, false) == 2) {
            returnableWater = false;
            new WaterReturn(player, location.getBlock());
        } else {
            WaterSourceVolume.recover(this, () -> {
                if (!returnableWater || !loaded(location)) return false;
                returnableWater = false;
                return true;
            });
        }
	}

	@Override
	public String getName() {
		return "Torrent";
	}

	@Override
	public Location getLocation() {
		return this.origin;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.TorrentWave.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.TorrentWave.isHarmlessAbility;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final TempBlock tblock : this.blocks) {
			if (tblock.isExposed()) locations.add(tblock.getLocation());
		}
		return locations;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getMaxRadius() {
		return this.maxRadius;
	}

	public void setMaxRadius(final double maxRadius) {
		this.maxRadius = maxRadius;
	}

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public double getMaxHeight() {
		return this.maxHeight;
	}

	public void setMaxHeight(final double maxHeight) {
		this.maxHeight = maxHeight;
	}

	public double getGrowSpeed() {
		return this.growSpeed;
	}

	public void setGrowSpeed(final double growSpeed) {
		this.growSpeed = growSpeed;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public ArrayList<TempBlock> getBlocks() {
		return this.blocks;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public Map<Integer, ConcurrentHashMap<Integer, Double>> getHeights() {
		return this.heights;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WATER;
    }
}
