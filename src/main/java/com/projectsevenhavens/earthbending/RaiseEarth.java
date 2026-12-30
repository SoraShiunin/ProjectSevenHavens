package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
	public boolean consumesSustainedStamina() {
		var policy = BloodGate.RaiseEarth_consumesSustainedStamina;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> independent;
		        case 2 -> shift != null;
		        case 3 -> shift.paid();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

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
	private final long[] shiftClock = new long[1];
	private final double[] displacement = new double[2];
	private EarthColumnShift.Cast construction;

	public RaiseEarth(final Player player) {
		super(player);
		this.setFields();

		var gate849 = BloodGate.RaiseEarth_RaiseEarth_gate1.observe(this.bPlayer.canBend(this));
		if (gate849.probe == 2) gate849 = gate849.observe(this.bPlayer.isOnCooldown("RaiseEarthPillar"));
		if (gate849.accept()) {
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

		this.interval = BloodRules.finalquake_raise(columnSpeed, true, displacement, shiftClock);
		this.speed = displacement[0];
		this.height = height;
		this.origin = origin;
		this.location = origin.clone();
		this.block = this.location.getBlock();
		this.recalculateAttributes(); // Recalculate attributes to get the correct height
		this.distance = EarthColumnGuard.risingDepth(this, this.block, this.height);

		begin(cast);
	}

	// Expose the shared material classification to the column transaction.
	static int pillarMaterial(org.bukkit.Material type) { return materialKind(type); }

	private void setFields() {
		this.speed = getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed");
		this.height = getConfig().getInt("Abilities.Earth.RaiseEarth.Column.Height");
		this.selectRange = getConfig().getDouble("Abilities.Earth.RaiseEarth.Column.SelectRange");
		this.cooldown = getConfig().getLong("Abilities.Earth.RaiseEarth.Column.Cooldown");
		this.direction = new Vector(0, 1, 0);
		this.interval = com.projectsevenhavens.util.BloodRules.stone_column_interval(this.speed);
		this.affectedBlocks = new ConcurrentHashMap<>();
	}

	private void begin(EarthColumnShift.Cast cast) {
		if (!EarthColumnGuard.canShift(this, block, BlockFace.UP, distance)) return;
		if (independent) construction = cast;
		shift = new EarthColumnShift(this, block, BlockFace.UP, distance, cast);
		loadAffectedBlocks();
		interval = BloodRules.finalquake_raise(speed, false, displacement, shiftClock);
		time = shiftClock[0];
		start(false);
		if (!isStarted()) shift.close();
	}

	// Walls share one construction. Other abilities that borrow columns (EarthDome) do not qualify.
	void wallSection(EarthColumnShift.Cast cast) { construction = cast; }

	public boolean sameConstruction(RaiseEarth other) {
		var policy = BloodGate.RaiseEarth_sameConstruction;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> construction != null;
		        case 2 -> other != null;
		        case 3 -> construction == other.construction;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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

	private final double[] columnCells = new double[16 * 3];

	private void loadAffectedBlocks() {
		this.affectedBlocks.clear();
		if (distance <= 0) return;
		Location cell = location.clone();
		for (int first = 0; first < distance;) {
			int count = BloodRules.cliffs_column(location.getX(), location.getY(), location.getZ(),
					direction.getX(), direction.getY(), direction.getZ(), first, distance, columnCells);
			for (int i = 0; i < count; i++) {
				cell.setX(columnCells[i * 3]);
				cell.setY(columnCells[i * 3 + 1]);
				cell.setZ(columnCells[i * 3 + 2]);
				Block current = block.getWorld().getBlockAt(cell);
				affectedBlocks.put(current, current);
			}
			first += count;
		}
	}

	@Override
	public void progress() {
		if (!BloodRules.pillars_tick(getRunningTicks(), time, interval, speed, true, shiftClock)) return;
		time = shiftClock[0];
		var result = shift.advance();
		int action = BloodRules.pillars_progress(isRemoved(), result == EarthColumnShift.Result.WAIT,
				result == EarthColumnShift.Result.MOVED, true, false, construction != null, distance, displacement);
		if (action == 0) return;
		if (action == 1) { remove(); return; }
		location.add(0, displacement[0], 0);
		loadAffectedBlocks();
		var effectGate147 = BloodGate.RaiseEarth_progress_effect1.observe(action == 4);
		if (effectGate147.probe == 2) effectGate147 = effectGate147.observe(TeamContact.sample(this, location.clone().add(.5, .5, .5)));
		if (effectGate147.probe == 3) effectGate147 = effectGate147.observe(shift.complete());
		if (effectGate147.accept()) remove();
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
	@Override public boolean allowsSelfContact() { return com.projectsevenhavens.util.BloodCatalog.RaiseEarth.allowsSelfContact; }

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
		return com.projectsevenhavens.util.BloodCatalog.RaiseEarth.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.RaiseEarth.isHarmlessAbility;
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
