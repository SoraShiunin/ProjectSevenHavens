package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;

public class Collapse extends EarthAbility {

	private boolean independent = true;
	private boolean precision;

	@Override
	public boolean consumesSustainedStamina() { return independent && shift != null && shift.paid(); }

	private int distance;
	@Attribute(Attribute.HEIGHT)
	private int height;
	private long time;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.SPEED)
	private double speed;
	private Location origin;
	private Location location;
	private Vector direction;
	private Block block;
	private Map<Block, Block> affectedBlocks;
	private EarthColumnShift shift;

	public Collapse(final Player player) {
		super(player);
		precision = player.getCurrentInput().isBackward();
		this.setFields();

		if (!this.bPlayer.canBend(this) || this.bPlayer.isOnCooldown("CollapsePillar")) {
			return;
		}

		this.recalculateAttributes();
		this.block = EarthColumnGuard.target(this, this.selectRange, this.height, false);
		if (this.block == null) {
			return;
		}

		this.origin = this.block.getLocation();
		this.location = this.origin.clone();
		begin(new EarthColumnShift.Cast("CollapsePillar", cooldown, false));
	}

	public Collapse(final Player player, final Location origin) {
		this(player, origin, true);
	}

	Collapse(Player player, Location origin, boolean chargeActivation) {
		this(player, origin, chargeActivation, new EarthColumnShift.Cast(null, 0, !chargeActivation));
	}

	Collapse(Player player, Location origin, boolean chargeActivation, EarthColumnShift.Cast cast) {
		super(player);
		this.independent = chargeActivation;
		this.setFields();
		this.origin = origin;
		this.player = player;
		this.block = origin.getBlock();
		this.location = origin.clone();
		this.recalculateAttributes();
		begin(cast);
	}

	private void begin(EarthColumnShift.Cast cast) {
		this.distance = EarthColumnGuard.collapseDepth(this, this.block, Math.clamp(this.height, 0, 16));
		if (EarthColumnGuard.canCollapse(this, this.block, this.distance)) {
			shift = new EarthColumnShift(this, block, BlockFace.DOWN, distance, cast);
			this.loadAffectedBlocks();
			this.start(false);
			if (!isStarted()) shift.close();
			this.time = -(long) Math.ceil(1000.0 / Math.max(.1, speed));
		} else {
			this.remove();
		}
	}

	private void setFields() {
		this.height = getConfig().getInt("Abilities.Earth.Collapse.Column.Height");
		this.selectRange = getConfig().getInt("Abilities.Earth.Collapse.SelectRange");
		this.speed = getConfig().getDouble("Abilities.Earth.Collapse.Speed");
		this.cooldown = getConfig().getLong("Abilities.Earth.Collapse.Column.Cooldown");
		this.direction = new Vector(0, -1, 0);
		this.affectedBlocks = new ConcurrentHashMap<>();
	}

	private void loadAffectedBlocks() {
		this.affectedBlocks.clear();
		Block thisBlock;

		for (int i = 0; i < this.distance; i++) {
			thisBlock = this.block.getWorld().getBlockAt(this.location.clone().add(this.direction.clone().multiply(-i)));
			this.affectedBlocks.put(thisBlock, thisBlock);
		}
	}

	public static boolean blockInAllAffectedBlocks(final Block block) {
		for (final Collapse collapse : getAbilities(Collapse.class)) {
			if (collapse.affectedBlocks.containsKey(block)) {
				return true;
			}
		}
		return false;
	}

	public static void revert(final Block block) {
		for (final Collapse collapse : getAbilities(Collapse.class)) {
			collapse.affectedBlocks.remove(block);
		}
	}

	@Override
	public void progress() {
		if (getRunningTicks() * 50L - this.time >= 1000.0 / Math.max(.1, speed)) {
			this.time = getRunningTicks() * 50L;
			var result = shift.advance();
			if (isRemoved() || result == EarthColumnShift.Result.WAIT) return;
			if (result != EarthColumnShift.Result.MOVED) { remove(); return; }
			this.location.add(0, -1, 0);
			// Limit travel only after shifting the full column. Wall children never use this input.
			if (precision) {
				try {
					settleDust();
				} finally {
					remove();
				}
				return;
			}
			this.loadAffectedBlocks();
			if (shift.complete()) remove();
		}
	}

	private void settleDust() {
		Location top = location.clone().add(.5, distance - 1, .5);
		if (!CastChecks.permitted(this, top)) return;
		var data = top.getBlock().getBlockData();
		top.add(0, 1.04, 0);
		if (!CastChecks.permitted(this, top)) return;
		for (int i = 0; i < 10; i++) {
			double angle = i * Math.PI / 5;
			top.getWorld().spawnParticle(Particle.BLOCK, top.clone().add(.39 * Math.cos(angle), 0, .39 * Math.sin(angle)),
					1, .02, .02, .02, .01, data);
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

	// The selected construction can carry the builder standing on its surface.
	@Override public boolean allowsSelfContact() { return true; }

	@Override
	public String getName() {
		return "Collapse";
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

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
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

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public Map<Block, Block> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}
}
