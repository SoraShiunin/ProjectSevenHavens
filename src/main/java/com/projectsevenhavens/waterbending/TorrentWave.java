package com.projectsevenhavens.waterbending;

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
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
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
		this.heights = new ConcurrentHashMap<>();
		this.blocks = new ArrayList<>();
		this.affectedEntities = new ArrayList<>();

		//this.knockback = this.getNightFactor(this.knockback);
		//this.maxRadius = this.getNightFactor(this.maxRadius);

		if (!Double.isFinite(radius) || !Double.isFinite(maxRadius) || !Double.isFinite(maxHeight)
				|| !Double.isFinite(growSpeed) || growSpeed <= 0 || radius < 0 || maxRadius <= 0) return;
		this.initializeHeightsMap();
		this.start(false);
		if (isStarted()) this.bPlayer.addCooldown("TorrentWave", this.cooldown);
	}

	private void initializeHeightsMap() {
		for (int i = -1; i <= Math.min(8, this.maxHeight); i++) {
			final ConcurrentHashMap<Integer, Double> angles = new ConcurrentHashMap<>();
			final double dtheta = Math.toDegrees(1 / (this.maxRadius + 2));
			int j = 0;

			for (double theta = 0; theta < 360 && j < 256; theta += dtheta) {
				angles.put(j, theta);
				j++;
			}
			this.heights.put(i, angles);
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		// Only the aimed train sustains Torrent. The expanding wave follows a paid release.
		return false;
	}

	@Override
	public void progress() {
		if (!loaded(origin) || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;

		}

		if (cadence.due(getRunningTicks(), interval, WaterPace.ATTACK)) {
			if (this.radius < this.maxRadius) {
				this.radius += this.growSpeed;
			} else {
				this.remove();
				this.returnWater();
				return;
			}
			this.formBurst();
			this.time = System.currentTimeMillis();
		}
	}

	private boolean loaded(Location point) {
		var world = point.getWorld();
		return world == player.getWorld() && point.getBlockY() >= world.getMinHeight()
				&& point.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private void formBurst() {
		Map<Block, TempBlock> previous = new java.util.HashMap<>();
		for (TempBlock lease : blocks) previous.put(lease.getBlock(), lease);
		this.affectedEntities.clear();
		final var torrentBlocks = new java.util.HashSet<Block>();
		final var indexList = origin.getWorld().getNearbyEntities(origin, radius + 2, Math.min(8, maxHeight) + 3,
				radius + 2, target -> target instanceof org.bukkit.entity.LivingEntity && target != player);

		for (final int id : this.heights.keySet()) {
			final ConcurrentHashMap<Integer, Double> angles = this.heights.get(id);
			for (final int index : angles.keySet()) {
				final double angle = angles.get(index);
				final double theta = Math.toRadians(angle);
				final double dx = Math.cos(theta) * this.radius;
				final double dy = id;
				final double dz = Math.sin(theta) * this.radius;

				final Location location = this.origin.clone().add(dx, dy, dz);
				boolean blocked = !loaded(location) || RegionProtection.isRegionProtected(this, location);
				if (isRemoved()) return;
				if (blocked || !loaded(location)) {
					angles.remove(index);
					continue;
				}
				final Block block = location.getBlock();
				// The budget applies to this frame, including reused water exactly once.
				// An overlapping ray or a full frame can separate again on the next step.
				if (torrentBlocks.contains(block) || torrentBlocks.size() >= 2048) continue;
				if (!previous.containsKey(block) && !contactWater(block)) { angles.remove(index); continue; }
				TempBlock retained = previous.get(block);
				if (retained != null && retained.isExposed() && block.getType() == Material.WATER) {
					previous.remove(block);
				} else if (block.isPassable() && block.getType() != Material.LAVA
						&& !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block)
						&& !(block.getState() instanceof org.bukkit.block.TileState)) {
					TempBlock water = new TempBlock(block, Material.WATER.createBlockData(), this).setBendableSource(false);
					if (!water.isExposed() || isRemoved()) {
						WaterSourceVolume.releaseLayer(water);
						if (isRemoved()) return;
						continue;
					}
					blocks.add(water);
				} else {
					angles.remove(index);
					continue;
				}
				torrentBlocks.add(block);

				if ((index + id + this.getStartTick()) % Math.max(1, (int)(this.radius * this.radius)) == 0) {
					playWaterbendingSound(location);
				}

				for (final Entity entity : indexList) {
					if (affectedEntities.contains(entity) || entity.getWorld() != origin.getWorld()
							|| !entity.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(block)) || !mayMove(entity)
							|| !WaterSpout.clearTravelPath(origin, entity.getBoundingBox().getCenter().subtract(origin.toVector()), .1)) continue;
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
		if (isRemoved() || entity == player || !entity.isValid() || entity.isDead() || entity.isInvulnerable()
				|| entity instanceof org.bukkit.entity.ArmorStand || entity.hasMetadata("BendingImmunity")
				|| entity.hasMetadata("BendingMovementImmunity") || entity.getWorld() != origin.getWorld()
				|| BendingBoardManager.isTeammate(player, entity) || RegionProtection.isRegionProtected(this, entity.getLocation())) return false;
		return !(entity instanceof Player target) || target.isOnline() && player.canSee(target) && player.getWorld().getPVP()
				&& target.getGameMode() != org.bukkit.GameMode.CREATIVE && target.getGameMode() != org.bukkit.GameMode.SPECTATOR
				&& !Commands.invincible.contains(target.getName());
	}

	private void affect(final Entity entity) {
		final Vector direction = GeneralMethods.getDirection(this.origin, entity.getLocation());
		direction.setY(0);
		if (direction.lengthSquared() < 1e-10) return;
		Vector push = entity.getVelocity().clone().add(direction.normalize().multiply(this.knockback));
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
		final Location location = new Location(this.origin.getWorld(), this.origin.getX() + this.radius, this.origin.getY(), this.origin.getZ());
		if (!location.getWorld().equals(this.player.getWorld())) {
			return;
		}
		final double radiusOffsetSquared = (this.maxRadius + 5) * (this.maxRadius + 5);
		if (location.distanceSquared(this.player.getLocation()) > radiusOffsetSquared) {
			return;
		}
		if (!returnableWater) return;
        if (WaterReturn.canRefill(player)) {
            returnableWater = false;
            new WaterReturn(player, location.getBlock());
        } else {
            WaterSourceVolume.recover(this, () -> {
                if (!returnableWater) return false;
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
