package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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

	private static final long DISSIPATE_REMOVE_TIME = BloodTuning.Constant_BlazeArc_DISSIPATE_REMOVE_TIME;
	private static final class Ignition {
		static final int[] STEPS = new int[3];
		static final int CHECKS = BloodRules.heatwave_arc(STEPS);
	}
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
	private final long[] timing = new long[2];
	private final double[] advancePlan = new double[4];

	public BlazeArc(final Player player, final Location location, final Vector direction, final double range) {
		this(player, location, direction, range, null);
	}

	BlazeArc(final Player player, final Location location, final Vector direction, final double range, final BlazeCast cast) {
		super(player);
		this.cast = cast;
		this.range = range;
		this.speed = getConfig().getDouble("Abilities.Fire.Blaze.Speed");
		double[] heading = new double[3];
		this.interval = BloodRules.finalburning_arc(this.speed, direction.getX(), direction.getZ(), heading, timing);
		this.origin = location.clone();
		this.direction = direction.clone().setX(heading[0]).setY(heading[1]).setZ(heading[2]);
		this.location = this.origin.clone().add(this.direction);

		this.time = System.currentTimeMillis();
		this.start(false);
	}

	private boolean ignite(final Block block) {
		if (isFire(block.getType())) return true;
		long duration = Math.max(timing[1], getConfig().getLong("Abilities.Fire.Blaze.FireDuration", DISSIPATE_REMOVE_TIME));
		var gate1147 = BloodGate.BlazeArc_ignite_gate1.observe(canFireGrief());
		if (gate1147.probe == 2) gate1147 = gate1147.observe(isPlant(block));
		if (gate1147.probe == 3) gate1147 = gate1147.observe(isSnow(block));
		if (gate1147.accept()) {
			return PlantRegrowth.burn(this, block, cell -> !cell.equals(block) || canIgnite(cell),
					() -> createTempFire(block.getLocation(), duration));
		}
		var gate1148 = BloodGate.BlazeArc_ignite_gate2.observe(canIgnite(block));
		if (gate1148.probe == 2) gate1148 = gate1148.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
		if (gate1148.accept()) return false;
		createTempFire(block.getLocation(), duration);
		var decision638 = BloodGate.BlazeArc_ignite_decision1.observe(isFire(block.getType()));
		if (decision638.probe == 2) decision638 = decision638.observe(TempBlock.isTempBlock(block));
		return decision638.accept();
	}

	@Override
	public void progress() {
		var gate1149 = BloodGate.BlazeArc_progress_gate1.observe(isStarted());
		if (gate1149.probe == 2) gate1149 = gate1149.observe(isRemoved());
		if (gate1149.probe == 3) gate1149 = gate1149.observe(advancing);
		if (gate1149.probe == 4) gate1149 = gate1149.observe(cast != null);
		if (gate1149.probe == 5) gate1149 = gate1149.observe(cast.ready());
		if (gate1149.accept()) return;
		advancing = true;
		try {
			advance();
		} finally {
			advancing = false;
		}
	}

	private boolean active() {
		var policy = BloodGate.BlazeArc_active;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> this.player.isOnline();
		        case 3 -> this.player.isDead();
		        case 4 -> this.player.getWorld() == this.origin.getWorld();
		        case 5 -> bPlayer != null;
		        case 6 -> BendingPlayer.getBendingPlayer(player) == bPlayer;
		        case 7 -> bPlayer.canBendIgnoreBindsCooldowns(this);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void advance() {
		var gate1150 = BloodGate.BlazeArc_advance_gate1.observe(getRunningTicks() > timing[0]);
		if (gate1150.probe == 2) gate1150 = gate1150.observe(active());
		if (gate1150.probe == 3) gate1150 = gate1150.observe(isRemoved());
		if (gate1150.accept()) {
			this.remove();
			return;
		}
		int action = BloodRules.finalburning_branch(getRunningTicks(), lastStep, interval,
				location.getX(), location.getY(), location.getZ(), direction.getX(), direction.getY(), direction.getZ(), range,
				origin == null ? 0 : origin.getX(), origin == null ? 0 : origin.getY(), origin == null ? 0 : origin.getZ(), advancePlan);
		if (action < 0) { remove(); return; }
		if (action == 0) return;
		lastStep = getRunningTicks();
		final Location next = this.location.clone();
		next.setX(advancePlan[0]);
		next.setY(advancePlan[1]);
		next.setZ(advancePlan[2]);
		this.time = System.currentTimeMillis();
		var effectGate200 = BloodGate.BlazeArc_advance_effect1.observe(action != 2);
		if (effectGate200.probe == 2) effectGate200 = effectGate200.observe(origin == null);
		if (effectGate200.probe == 3) effectGate200 = effectGate200.observe(next.getWorld() == null);
		if (effectGate200.probe == 4) effectGate200 = effectGate200.observe(next.getWorld() != origin.getWorld());
		if (effectGate200.accept()) next.distanceSquared(origin);
		var gate1151 = BloodGate.BlazeArc_advance_gate2.observe(action >= 2);
		if (gate1151.probe == 2) gate1151 = gate1151.observe(isLoaded(next));
		if (gate1151.accept()) {
			this.remove();
			return;
		}

		Block ignitable = getIgnitable(next.getBlock());
		var liveBranch407 = BloodGate.BlazeArc_advance_branch1.observe(ignitable == null);
		if (liveBranch407.probe == 2) liveBranch407 = liveBranch407.observe(isRemoved());
		if (liveBranch407.accept()) {
			this.remove();
			return;
		}
		if (cast != null) {
			var gate1152 = BloodGate.BlazeArc_advance_gate3.observe(cast.commit(this));
			if (gate1152.probe == 2) gate1152 = gate1152.observe(active());
			if (gate1152.probe == 3) gate1152 = gate1152.observe(isRemoved());
			if (gate1152.probe == 4) gate1152 = gate1152.observe(isLoaded(next));
			if (gate1152.accept()) {
				this.remove();
				return;
			}
			// A cooldown or parent end listener can edit the terrain or its protection.
			ignitable = getIgnitable(next.getBlock());
		}
		var gate1153 = BloodGate.BlazeArc_advance_gate4.observe(ignitable == null);
		if (gate1153.probe == 2) gate1153 = gate1153.observe(isRemoved());
		if (gate1153.probe == 3) gate1153 = gate1153.observe(reactAt(ignitable.getLocation().add(.5,.5,.5)));
		if (gate1153.probe == 4) gate1153 = gate1153.observe(this.ignite(ignitable));
		if (gate1153.accept()) {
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
		var gate1154 = BloodGate.BlazeArc_findIgnitable_gate1.observe(isLoaded(block.getLocation()));
		if (gate1154.probe == 2) gate1154 = gate1154.observe(GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation()));
		if (gate1154.accept()) return null;
		if (isFire(block.getType())) return block;
		for (final int step : Ignition.STEPS) {
			final Block cell = block.getRelative(0, step, 0);
			var gate1155 = BloodGate.BlazeArc_findIgnitable_gate2.observe(isLoaded(cell.getLocation()));
			if (gate1155.probe == 2) gate1155 = gate1155.observe(GeneralMethods.isRegionProtectedFromBuild(ability, cell.getLocation()));
			if (gate1155.accept()) continue;
			var gate1156 = BloodGate.BlazeArc_findIgnitable_gate3.observe(isFire(cell.getType()));
			if (gate1156.probe == 2) gate1156 = gate1156.observe(canIgnite(cell));
			if (gate1156.accept()) return cell;
		}
		return null;
	}

	private static boolean canIgnite(final Block block) {
		final Block support = block.getRelative(BlockFace.DOWN);
		for (int checks = Ignition.CHECKS; checks != 0; checks >>>= 4) {
			switch (checks & 15) {
				case BloodRules.HEATWAVE_OP_LOADED -> { if (!isLoaded(block.getLocation())) return false; }
				case BloodRules.HEATWAVE_OP_SUPPORT -> { if (!isLoaded(support.getLocation())) return false; }
				case BloodRules.HEATWAVE_OP_TEMPORARY -> { if (TempBlock.isTempBlock(block)) return false; }
				case BloodRules.HEATWAVE_OP_PASSABLE -> { if (!block.isPassable()) return false; }
				case BloodRules.HEATWAVE_OP_TILE -> { if (block.getState() instanceof TileState) return false; }
				case BloodRules.HEATWAVE_OP_SOLID -> { if (!support.getType().isSolid()) return false; }
				case BloodRules.HEATWAVE_OP_FUEL -> {
					final Location floor = support.getLocation();
					final var box = support.getBoundingBox();
					int sides = BloodRules.heatwave_fuel(floor.getX(), floor.getY(), floor.getZ(),
							box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
					for (; sides != 0; sides >>>= 4) {
						BlockFace side = IGNITION_NEIGHBORS[(sides & 15) - 1];
						if (!isLoaded(block.getRelative(side).getLocation())) return false;
					}
				}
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
				if (stream.location.getWorld() != location.getWorld()) stream.location.distanceSquared(location);
				if (BloodRules.combustionflight_near(stream.location.getX(), stream.location.getY(), stream.location.getZ(),
						location.getX(), location.getY(), location.getZ(), radius)) {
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
		return com.projectsevenhavens.util.BloodCatalog.BlazeArc.getCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.BlazeArc.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.BlazeArc.isHarmlessAbility;
	}

	@Override
	public boolean consumesSustainedStamina() {
		return com.projectsevenhavens.util.BloodCatalog.BlazeArc.consumesSustainedStamina; // The fan or ring pays once, independently of its branch count.
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
		lastStep = BloodRules.blazejet_clock(getRunningTicks(), System.currentTimeMillis(), time);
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
