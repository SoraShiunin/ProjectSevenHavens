package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.TempBlock;

public class RaiseEarth extends EarthAbility {

	private boolean independent = true;

	@Override
	public boolean consumesSustainedStamina() { return independent && shift != null && shift.paid(); }

	private int distance;
	@Attribute(Attribute.HEIGHT)
	private int height;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.SPEED)
	private double speed;
	private Block block;
	private Vector direction;
	private Location origin;
	private Location location;
	private ConcurrentHashMap<Block, Block> affectedBlocks;
	private EarthColumnShift shift;
	private EarthColumnShift.Cast construction;

	public RaiseEarth(final Player player) {
		super(player);
		this.setFields();

		if (!this.bPlayer.canBend(this) || this.bPlayer.isOnCooldown("RaiseEarthPillar")) {
			return;
		}

		try {
			this.recalculateAttributes();
			this.block = EarthColumnGuard.target(this, this.selectRange, this.height, true);
			if (this.block == null) {
				return;
			}

			this.origin = this.block.getLocation();
			this.location = this.origin.clone();
			this.distance = EarthColumnGuard.risingDepth(this, this.block, this.height);
		} catch (final IllegalStateException e) {
			return;
		}

		begin(new EarthColumnShift.Cast("RaiseEarthPillar", cooldown, false));
	}

	public RaiseEarth(final Player player, final Location origin) {
		super(player);
		this.setFields();

		this.origin = origin;
		this.location = origin.clone();
		this.block = this.location.getBlock();
		this.recalculateAttributes(); // Recalculate attributes to get the correct height
		this.distance = EarthColumnGuard.risingDepth(this, this.block, this.height);

		begin(new EarthColumnShift.Cast(null, 0, false));
	}

	public RaiseEarth(final Player player, final Location origin, final int height) {
		this(player, origin, height, true, getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed"));
	}

	RaiseEarth(Player player, Location origin, int height, boolean chargeActivation, double columnSpeed) {
		this(player, origin, height, chargeActivation, columnSpeed, new EarthColumnShift.Cast(null, 0, !chargeActivation));
	}

	RaiseEarth(Player player, Location origin, int height, boolean chargeActivation, double columnSpeed, EarthColumnShift.Cast cast) {
		super(player);
		this.independent = chargeActivation;
		this.setFields();

		this.speed = Math.max(.1, columnSpeed);
		this.interval = (long) Math.ceil(1000 / this.speed);
		this.height = height;
		this.origin = origin;
		this.location = origin.clone();
		this.block = this.location.getBlock();
		this.recalculateAttributes(); // Recalculate attributes to get the correct height
		this.distance = EarthColumnGuard.risingDepth(this, this.block, this.height);

		begin(cast);
	}

	private void setFields() {
		this.speed = getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed");
		this.height = getConfig().getInt("Abilities.Earth.RaiseEarth.Column.Height");
		this.selectRange = getConfig().getDouble("Abilities.Earth.RaiseEarth.Column.SelectRange");
		this.cooldown = getConfig().getLong("Abilities.Earth.RaiseEarth.Column.Cooldown");
		this.direction = new Vector(0, 1, 0);
		this.interval = (long) Math.ceil(1000.0 / Math.max(.1, this.speed));
		this.affectedBlocks = new ConcurrentHashMap<>();
	}

	private void begin(EarthColumnShift.Cast cast) {
		if (!EarthColumnGuard.canShift(this, block, BlockFace.UP, distance)) return;
		if (independent) construction = cast;
		shift = new EarthColumnShift(this, block, BlockFace.UP, distance, cast);
		loadAffectedBlocks();
		interval = (long) Math.ceil(1000.0 / Math.max(.1, speed));
		time = -interval;
		start(false);
		if (!isStarted()) shift.close();
	}

	// Walls share one construction. Other abilities that borrow columns (EarthDome) do not qualify.
	void wallSection(EarthColumnShift.Cast cast) { construction = cast; }

	public boolean sameConstruction(RaiseEarth other) {
		return construction != null && other != null && construction == other.construction;
	}

	public boolean liveRaisedCell(Block cell) {
		return raisedColumn(cell) != null;
	}

	public RaiseEarth raisedColumn(Block cell) {
		if (construction == null || cell == null || !TempBlock.loaded(cell)) return null;
		TempBlock layer = TempBlock.get(cell);
		if (layer == null) return construction.permanentColumn(cell);
		return layer.getAbility().orElse(null) instanceof RaiseEarth column
				&& sameConstruction(column) && cell.getY() > column.origin.getBlockY()
				&& layer.isExposed() && cell.getType().isSolid() ? column : null;
	}

	private void loadAffectedBlocks() {
		this.affectedBlocks.clear();
		Block thisBlock;
		for (int i = 0; i < this.distance; i++) {
			thisBlock = this.block.getWorld().getBlockAt(this.location.clone().add(this.direction.clone().multiply(-i)));
			this.affectedBlocks.put(thisBlock, thisBlock);
		}
	}

	@Override
	public void progress() {
		if (getRunningTicks() * 50L - this.time >= this.interval) {
			this.time = getRunningTicks() * 50L;
			var result = shift.advance();
			if (result == EarthColumnShift.Result.WAIT || isRemoved()) return;
			if (result == EarthColumnShift.Result.STOP) { remove(); return; }
			this.location.add(0, 1, 0);
			this.loadAffectedBlocks();
			if (construction != null && TeamContact.sample(this, location.clone().add(.5, .5, .5))) {
				remove();
				return;
			}
			if (shift.complete()) remove();
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		try {
			super.remove();
		} finally {
			if (shift != null) shift.close();
		}
	}

	public static boolean blockInAllAffectedBlocks(final Block block) {
		for (RaiseEarth raiseEarth : getAbilities(RaiseEarth.class)) {
			if (raiseEarth.affectedBlocks.containsKey(block)) {
				return true;
			}
		}
		return false;
	}

	public static void revertAffectedBlock(final Block block) {
		for (final RaiseEarth raiseEarth : getAbilities(RaiseEarth.class)) {
			raiseEarth.affectedBlocks.remove(block);
		}
	}

	// The selected construction can carry the builder standing on its surface.
	@Override public boolean allowsSelfContact() { return true; }

	@Override
	public String getName() {
		return "RaiseEarth";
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

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final Block block : this.affectedBlocks.values()) {
			locations.add(block.getLocation());
		}
		return locations;
	}

	public int getDistance() {
		return this.distance;
	}

	public void setDistance(final int distance) {
		this.distance = distance;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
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

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public ConcurrentHashMap<Block, Block> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

}
