package com.projectsevenhavens.firebending;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

public class BlazeArc extends FireAbility {

	private static final long DISSIPATE_REMOVE_TIME = 400;
	private static final int[] TERRAIN_STEPS = {1, 0, -1};
	private static final BlockFace[] IGNITION_NEIGHBORS = {
			BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP
	};

	private long time;
	private long interval;
	private long lastStep;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	private Location origin;
	private Location location;
	private Vector direction;
	private BlazeCast cast;
	private boolean advancing;

	public BlazeArc(final Player player, final Location location, final Vector direction, final double range) {
		this(player, location, direction, range, null);
	}

	BlazeArc(final Player player, final Location location, final Vector direction, final double range, final BlazeCast cast) {
		super(player);
		this.cast = cast;
		this.range = range;
		this.speed = getConfig().getDouble("Abilities.Fire.Blaze.Speed");
		this.interval = (long) Math.max(50, Math.ceil(1000.0 / Math.clamp(this.speed, .1, 200)));

		this.origin = location.clone();
		this.location = this.origin.clone();

		this.direction = direction.clone();
		this.direction.setY(0);
		this.direction = this.direction.clone().normalize();
		this.location = this.location.clone().add(this.direction);

		this.time = System.currentTimeMillis();
		this.start(false);
	}

	private boolean ignite(final Block block) {
		if (isFire(block.getType())) return true;
		long duration = Math.max(1L, getConfig().getLong("Abilities.Fire.Blaze.FireDuration", DISSIPATE_REMOVE_TIME));
		if (canFireGrief() && (isPlant(block) || isSnow(block))) {
			return PlantRegrowth.burn(this, block, cell -> !cell.equals(block) || canIgnite(cell),
					() -> createTempFire(block.getLocation(), duration));
		}
		if (!canIgnite(block) || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
		createTempFire(block.getLocation(), duration);
		return isFire(block.getType()) && TempBlock.isTempBlock(block);
	}

	@Override
	public void progress() {
		if (!isStarted() || isRemoved() || advancing || cast != null && !cast.ready()) return;
		advancing = true;
		try {
			advance();
		} finally {
			advancing = false;
		}
	}

	private boolean active() {
		return !isRemoved() && this.player.isOnline() && !this.player.isDead() && this.player.getWorld() == this.origin.getWorld()
				&& bPlayer != null && BendingPlayer.getBendingPlayer(player) == bPlayer && bPlayer.canBendIgnoreBindsCooldowns(this);
	}

	private void advance() {
		if (getRunningTicks() > 1200 || !active() || isRemoved()) {
			this.remove();
			return;
		}
		if (getRunningTicks() - lastStep < Math.clamp(Math.ceil(interval / 50.0), 1, 400)) return;
		lastStep = getRunningTicks();

		final Location next = this.location.clone().add(this.direction);
		this.time = System.currentTimeMillis();
		if (!(this.range > 0) || next.distanceSquared(this.origin) > this.range * this.range || !isLoaded(next)) {
			this.remove();
			return;
		}

		Block ignitable = getIgnitable(next.getBlock());
		if (ignitable == null || isRemoved()) {
			this.remove();
			return;
		}
		if (cast != null) {
			if (!cast.commit(this) || !active() || isRemoved() || !isLoaded(next)) {
				this.remove();
				return;
			}
			// A cooldown or parent end listener can edit the terrain or its protection.
			ignitable = getIgnitable(next.getBlock());
		}
		if (ignitable == null || isRemoved() || reactAt(ignitable.getLocation().add(.5,.5,.5)) || !this.ignite(ignitable)) {
			this.remove();
			return;
		}
		next.setY(ignitable.getY());
		this.location = next;
	}

	public Block getIgnitable(final Block block) {
		return findIgnitable(block, this);
	}

	void detach() {
		cast = null;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		BlazeCast parent = cast;
		detach();
		super.remove();
		if (parent != null) parent.discard(this);
	}

	private static Block findIgnitable(final Block block, final FireAbility ability) {
		if (!isLoaded(block.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation())) return null;
		if (isFire(block.getType())) return block;
		for (final int step : TERRAIN_STEPS) {
			final Block cell = block.getRelative(0, step, 0);
			if (!isLoaded(cell.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(ability, cell.getLocation())) continue;
			if (isFire(cell.getType()) || canIgnite(cell)) return cell;
		}
		return null;
	}

	private static boolean canIgnite(final Block block) {
		final Block support = block.getRelative(BlockFace.DOWN);
		if (!isLoaded(block.getLocation()) || !isLoaded(support.getLocation()) || TempBlock.isTempBlock(block)
				|| !block.isPassable() || block.getState() instanceof TileState || !support.getType().isSolid()) return false;
		// The legacy fire helper may inspect adjacent fuel when the floor surface is too low.
		final Location floor = support.getLocation();
		if (!support.getBoundingBox().overlaps(floor.clone().add(0, .8, 0).toVector(), floor.add(1, 1, 1).toVector())) {
			for (final BlockFace side : IGNITION_NEIGHBORS) {
				if (!isLoaded(block.getRelative(side).getLocation())) return false;
			}
		}
		return isIgnitable(block);
	}

	private static boolean isLoaded(final Location location) {
		final var world = location.getWorld();
		return world != null && location.getBlockY() >= world.getMinHeight() && location.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
	}

	public static void removeAroundPoint(final Location location, final double radius) {
		for (final BlazeArc stream : getAbilities(BlazeArc.class)) {
			if (stream.location.getWorld().equals(location.getWorld())) {
				if (stream.location.distanceSquared(location) <= radius * radius) {
					stream.remove();
				}
			}
		}
	}

	@Override
	public String getName() {
		return "Blaze";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		}
		return this.origin;
	}

	@Override
	public long getCooldown() {
		return 0;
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
	public boolean consumesSustainedStamina() {
		return false; // The fan or ring pays once, independently of its branch count.
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
		lastStep = getRunningTicks() - (System.currentTimeMillis() - Math.max(0L, time)) / 50;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public static long getDissipateRemoveTime() {
		return DISSIPATE_REMOVE_TIME;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FIRE_SHOT;
    }
}
