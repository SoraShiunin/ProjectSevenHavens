package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.TeamContact;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.ice.FlashFreeze;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class WaterManipulation extends WaterAbility {

    private boolean returnableWater, portable;
    private static final long PREPARATION_TICKS = BloodTuning.Constant_WaterManipulation_PREPARATION_TICKS;

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> AFFECTED_LAYERS = new ConcurrentHashMap<>();

	private static final BlockData WATER_6 = GeneralMethods.getWaterData(6);
	private static final BlockData WATER_7 = GeneralMethods.getWaterData(7);
	private static final BlockData WATER = Material.WATER.createBlockData();

	private boolean progressing;
	private boolean falling;
	private boolean settingUp;
	private boolean displacing;
	private boolean prepared;
	private DynamicSources.FollowUp automaticMark;
	private WaterSourceVolume.Selection selected;
	private int preparedSlot = -1;
	private static final java.util.Set<java.util.UUID> RELEASING = new java.util.HashSet<>();
	private int dispelRange;
	private long time;
	private final long[] drawClock = new long[5];
	private static final long[] TARGETS = new long[2];
	private static final double[] FLIGHT = new double[4];
	private static final long DEFLECT = BloodRules.waterflight_routes(TARGETS, FLIGHT);
	private static final int[] PHASES = new int[68];
	private static final long INTERCEPTION = BloodRules.seas_policy(PHASES);

	private boolean allows(int operation) {
		int state = (prepared ? 1 : 0) | (progressing ? 2 : 0) | (falling ? 4 : 0)
				| (settingUp ? 8 : 0) | (displacing ? 16 : 0) | (portable ? 32 : 0);
		return (PHASES[state] & (1 << operation)) != 0;
	}
	private final int[] trailRotation = new int[2];
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long interval;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute("Deflect" + Attribute.RANGE) @DayNightFactor
	private double deflectRange;
	private double collisionRadius;
	private Block sourceBlock;
	private Location location;
	private TempBlock trail, trail2, source;
	private Block lastDisplayCell;
	private Location firstDestination;
	private Location targetDestination;
	private Vector firstDirection;
	private Vector targetDirection;
	private final double[] plan = new double[9];

	public WaterManipulation(final Player player) {
		this(player, false);
	}

	private WaterManipulation(Player player, boolean idlePunch) {
		super(player);
		setFields();
		recalculateAttributes();
		var gate2585 = BloodGate.WaterManipulation_WaterManipulation_gate1.observe(bPlayer == null);
		if (gate2585.probe == 2) gate2585 = gate2585.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2585.accept()) return;
		boolean ready = !bPlayer.isOnCooldown(this);
		int opening = PHASES[64 + (ready ? 2 : 0) + (idlePunch ? 1 : 0)];
		var gate2586 = BloodGate.WaterManipulation_WaterManipulation_gate2.observe(opening < 0);
		if (gate2586.probe == 2) gate2586 = gate2586.observe(opening == 1);
		if (gate2586.probe == 3) gate2586 = gate2586.observe(deflectIncoming());
		if (gate2586.accept()) return;

		// A fresh gesture replaces an unlaunched selection, even on a miss. Never retire a flight.
		cancelPrevious(player);
		// A paid draw arms follow-ups on this slot only. The punch ray now aims the
		// stream. Search the nearby terrain independently, without using inventory bottles.
		boolean follow = DynamicSources.armed(player, getName());
		int[] actions = new int[6];
		int count = BloodRules.spray_selection(follow, idlePunch,
				follow && !idlePunch && BlockSource.aimed(player, selectRange) != null,
				follow && idlePunch && bPlayer.canBend(this), actions);
		Block block = null;
		for (int i = 0; i < count; i++) {
			switch (actions[i]) {
				case 1 -> { if (WaterSourceVolume.hasRecovered(this)) block = portableOrigin(); }
				case 2 -> {
					if (block == null) block = BlockSource.getWaterSourceBlock(player, selectRange,
							ClickType.SHIFT_DOWN, true, true, bPlayer.canPlantbend(), true, false);
				}
				case 3 -> { if (!DynamicSources.armed(player, "WaterControl")) DynamicSources.forget(player); }
				case 4 -> { if (block == null) block = portableOrigin(); }
				case 5 -> {
					if (block == null) {
						WaterSourceVolume.missingSource(this, selectRange);
						return;
					}
				}
				case 6 -> block = nextSource();
				case 7 -> automaticMark = new DynamicSources.FollowUp();
				case 8 -> {
					if (block == null) return;
					prepare(block);
				}
				case 9 -> { if (isPreparingSource()) moveWater(); }
			}
		}
	}

	private Block nextSource() {
		double[] path = new double[7];
		return DynamicSources.next(this, selectRange, block -> {
			if (!WaterSourceVolume.canDraw(this, block, 1)) return false;
			Location from = block.getLocation();
			int end = BloodRules.seas_origin(false, from.getX(), from.getY(), from.getZ(), 0, 0, 0, path);
			from.setX(path[0]);
			from.setY(path[1]);
			from.setZ(path[2]);
			for (int i = 3; i < end; i++) {
				Location above = from.clone();
				above.setY(path[i]);
				var gate2587 = BloodGate.WaterManipulation_nextSource_gate1.observe(loaded(above));
				if (gate2587.probe == 2) gate2587 = gate2587.observe(RegionProtection.isRegionProtected(this, above));
				if (gate2587.accept()) return false;
			}
			return WaterSpout.clearProjectilePath(from, new Vector(0, path[5], 0), path[6], block::equals);
		});
	}

	private Block portableOrigin() {
		Location eye = GeneralMethods.getBendingEye(player);
		Location at = eye.clone();
		Vector facing = eye.getDirection();
		BloodRules.seas_origin(true, at.getX(), at.getY(), at.getZ(), facing.getX(), facing.getY(), facing.getZ(), plan);
		at.setX(plan[0]);
		at.setY(plan[1]);
		at.setZ(plan[2]);
		var gate2588 = BloodGate.WaterManipulation_portableOrigin_gate1.observe(loaded(at));
		if (gate2588.probe == 2) gate2588 = gate2588.observe(at.getBlock().getType().isAir());
		if (gate2588.probe == 3) gate2588 = gate2588.observe(eye.getBlock().isPassable());
		if (gate2588.probe == 4) gate2588 = gate2588.observe(TempBlock.isTempBlock(at.getBlock()));
		if (gate2588.probe == 5) gate2588 = gate2588.observe(RegionProtection.isRegionProtected(this, at));
		if (gate2588.probe == 6) gate2588 = gate2588.observe(WaterSourceVolume.selectPortable(this));
		if (gate2588.accept()) return null;
		portable = true;
		return at.getBlock();
	}

	public WaterManipulation(final Player player, final Block source) {
		super(player);
		setFields();
		if (source != null) prepare(source);
	}

	private void prepare(Block block) {
		sourceBlock = block;
		focusBlock();
		preparedSlot = player.getInventory().getHeldItemSlot();
		prepared = true;
		start(false);
		time = System.currentTimeMillis();
	}

	private void setFields() {
		this.progressing = false;
		this.falling = false;
		this.settingUp = false;
		this.displacing = false;
		this.collisionRadius = getConfig().getDouble("Abilities.Water.WaterManipulation.CollisionRadius");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterManipulation.Cooldown");
		this.selectRange = getConfig().getDouble("Abilities.Water.WaterManipulation.SelectRange");
		this.range = getConfig().getDouble("Abilities.Water.WaterManipulation.Range");
		this.knockback = getConfig().getDouble("Abilities.Water.WaterManipulation.Knockback");
		this.damage = getConfig().getDouble("Abilities.Water.WaterManipulation.Damage");
		this.speed = getConfig().getDouble("Abilities.Water.WaterManipulation.Speed");
		this.deflectRange = getConfig().getDouble("Abilities.Water.WaterManipulation.DeflectRange");

		this.interval = BloodRules.seas_interval(speed, Double.doubleToRawLongBits(speed) == Long.MIN_VALUE, drawClock);
	}

	private static void cancelPrevious(final Player player) {
		for (final WaterManipulation oldmanip : List.copyOf(getAbilities(player, WaterManipulation.class))) {
			if (oldmanip.isPreparingSource()) oldmanip.remove();
		}
	}

	public static void preparationSlotChanged(final Player player, final int newSlot) {
		for (final WaterManipulation ability : List.copyOf(getAbilities(player, WaterManipulation.class))) {
			var effectGate493 = BloodGate.WaterManipulation_preparationSlotChanged_effect1.observe(ability.isPreparingSource());
			if (effectGate493.probe == 2) effectGate493 = effectGate493.observe(ability.preparedSlot != newSlot);
			if (effectGate493.accept()) ability.remove();
		}
	}

	private boolean isPreparingSource() {
		var decision1223 = BloodGate.WaterManipulation_isPreparingSource_decision1.observe(allows(BloodRules.SEAS_OP_HELD));
		if (decision1223.probe == 2) decision1223 = decision1223.observe(this.isRemoved());
		return decision1223.accept();
	}

	private boolean canUsePreparedSource() {
		if (this.sourceBlock == null || !this.sourceBlock.getWorld().equals(this.player.getWorld())) return false;
		int mode = BloodRules.finalingress_prepare(getRunningTicks(), PREPARATION_TICKS, preparedSlot,
				player.getInventory().getHeldItemSlot(), getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()), portable, selectRange, plan);
		if (mode == 0) return false;
		final double sampledRange = selectRange;
		double reach = plan[8];
		final Location sourceLoc = this.sourceBlock.getLocation();
		var gate2589 = BloodGate.WaterManipulation_canUsePreparedSource_gate1.observe(loaded(sourceLoc));
		if (gate2589.probe == 2) gate2589 = gate2589.observe(RegionProtection.isRegionProtected(this, sourceLoc));
		if (gate2589.probe == 3) gate2589 = gate2589.observe(selected == null);
		if (gate2589.probe == 4) gate2589 = gate2589.observe(selected.matches(sourceBlock));
		if (gate2589.probe == 5) gate2589 = gate2589.observe(selected.layer() != null);
		if (gate2589.probe == 6) gate2589 = gate2589.observe(isBendableWaterTempBlock(selected.layer()));
		if (gate2589.accept()) return false;
        if (mode == 1) return WaterSourceVolume.available(this) && sourceBlock.getType().isAir()
                && !TempBlock.isTempBlock(sourceBlock);
		// Protection hooks can change selection attributes or re-enter this cast.
		if (sampledRange != selectRange) reach = BloodRules.seas_radius(selectRange, true);
		var decision1224 = BloodGate.WaterManipulation_canUsePreparedSource_decision1.observe(reach >= 0);
		if (decision1224.probe == 2) decision1224 = decision1224.observe(player.getEyeLocation().distanceSquared(sourceLoc.add(FLIGHT[2], FLIGHT[2], FLIGHT[2])) <= reach);
		if (decision1224.probe == 3) decision1224 = decision1224.observe(isSource(player, sourceBlock));
		return decision1224.accept();
	}

	private void releaseWater(TempBlock layer) {
		var gate2590 = BloodGate.WaterManipulation_releaseWater_gate1.observe(layer == null);
		if (gate2590.probe == 2) gate2590 = gate2590.observe(layer.getAbility().orElse(null) != this);
		if (gate2590.accept()) return;
		Block at = layer.getBlock();
		if (AFFECTED_LAYERS.remove(at, layer)) AFFECTED_BLOCKS.remove(at);
		WaterSourceVolume.releaseLayer(layer);
	}

	private void focusBlock() {
		this.location = this.sourceBlock.getLocation().add(FLIGHT[2], FLIGHT[2], FLIGHT[2]);
		this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
	}

	private Location getToEyeLevel() {
		Location lift = location.clone();
		lift.setY(plan[0]);
		return lift;
	}

	boolean canLiftThrough(Block block) {
		var decision1225 = BloodGate.WaterManipulation_canLiftThrough_decision1.observe(allows(BloodRules.SEAS_OP_LIFT));
		if (decision1225.probe == 2) decision1225 = decision1225.observe(isRemoved());
		if (decision1225.probe == 3) decision1225 = decision1225.observe(selected != null);
		if (decision1225.probe == 4) decision1225 = decision1225.observe(selected.matchesIce(block));
		if (decision1225.probe == 5) decision1225 = decision1225.observe(WaterSourceVolume.spentIce(this, block));
		if (decision1225.probe == 6) decision1225 = decision1225.observe(com.projectsevenhavens.waterbending.plant.PlantRegrowth.extracted(this, block));
		return decision1225.accept();
	}

	public void moveWater() {
		var decision1226 = BloodGate.WaterManipulation_moveWater_decision1.observe(isStarted());
		if (decision1226.probe == 2) decision1226 = decision1226.observe(isRemoved());
		if (decision1226.probe == 3) decision1226 = decision1226.observe(allows(BloodRules.SEAS_OP_IDLE));
		if (decision1226.accept()) return;
		boolean valid = canUsePreparedSource();
		var decision1227 = BloodGate.WaterManipulation_moveWater_decision2.observe(valid);
		if (decision1227.probe == 2) decision1227 = decision1227.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean authorized = decision1227.accept();
		for (int steps = BloodRules.flowguard_release(valid, authorized, sourceBlock != null); steps != 0; steps >>>= 4) {
			switch (steps & 15) {
				case BloodRules.FLOWGUARD_OP_REMOVE -> remove();
				case BloodRules.FLOWGUARD_OP_UNMARK -> prepared = false;
				case BloodRules.FLOWGUARD_OP_LAUNCH -> launchPrepared();
				default -> throw new IllegalStateException("Unknown prepared draw action");
			}
		}
	}

	private void launchPrepared() {
		boolean sameWorld = sourceBlock.getWorld().equals(player.getWorld());
		if (sameWorld) targetDestination = getTargetLocation(player, range);
		Location aim = sameWorld ? targetDestination : null;
		launch(BloodRules.seas_cast(sameWorld, aim != null, portable,
				aim == null ? 0 : location.getX(), aim == null ? 0 : location.getY(), aim == null ? 0 : location.getZ(),
				aim == null ? 0 : aim.getX(), aim == null ? 0 : aim.getY(), aim == null ? 0 : aim.getZ(), range, plan), null);
	}

	private void launch(long actions, WaterManipulation incoming) {
		for (; actions != 0; actions >>>= 4) {
			switch ((int) (actions & 15)) {
				case BloodRules.SEAS_OP_CLEAR -> {
					progressing = false;
					targetDestination = null;
				}
				case BloodRules.SEAS_OP_REMOVE -> { remove(); return; }
				case BloodRules.SEAS_OP_RISE -> {
					settingUp = true;
					firstDestination = getToEyeLevel();
					firstDirection = new Vector(0, plan[1], 0);
				}
				case BloodRules.SEAS_OP_AIM -> {
					targetDestination = firstDestination.clone();
					targetDestination.setX(plan[2]);
					targetDestination.setY(plan[3]);
					targetDestination.setZ(plan[4]);
					targetDirection = new Vector(plan[5], plan[6], plan[7]);
				}
				case BloodRules.SEAS_OP_CHECK -> {
					var gate2591 = BloodGate.WaterManipulation_launch_gate1.observe(canUsePreparedSource());
					if (gate2591.probe == 2) gate2591 = gate2591.observe(bPlayer.isOnCooldown(this));
					if (gate2591.accept()) { remove(); return; }
				}
				case BloodRules.SEAS_OP_PORTABLE -> {
					if (!WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false)) || isRemoved()) { remove(); return; }
				}
				case BloodRules.SEAS_OP_DRAW -> {
					if (!WaterSourceVolume.draw(this, sourceBlock, 1, () -> !isRemoved() && Stamina.spend(this, false))
							|| isRemoved()) { remove(); return; }
				}
				case BloodRules.SEAS_OP_REMEMBER -> DynamicSources.remember(this, selected.source(), selected.data().getMaterial());
				case BloodRules.SEAS_OP_CARRIED -> returnableWater = true;
				case BloodRules.SEAS_OP_NATURAL -> returnableWater = false;
				case BloodRules.SEAS_OP_TRANSFER -> {
					returnableWater = incoming.returnableWater;
					incoming.returnableWater = false;
				}
				case BloodRules.SEAS_OP_FLY -> progressing = true;
				case BloodRules.SEAS_OP_RETIRE -> {
					time = System.currentTimeMillis();
					incoming.remove();
					cancelPrevious(player);
				}
				case BloodRules.SEAS_OP_COOLDOWN -> bPlayer.addCooldown(this);
				default -> throw new IllegalStateException("Unknown launch action");
			}
		}
	}

	@Override
	public void progress() {
		var gate2592 = BloodGate.WaterManipulation_progress_gate1.observe(location == null);
		if (gate2592.probe == 2) gate2592 = gate2592.observe(location.getWorld().equals(player.getWorld()));
		if (gate2592.probe == 3) gate2592 = gate2592.observe(loaded(location));
		if (gate2592.probe == 4) gate2592 = gate2592.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2592.accept()) {
			this.remove();
			return;
		}

		boolean valid = true, release = false;
		if (allows(BloodRules.SEAS_OP_IDLE)) {
			var decision1228 = BloodGate.WaterManipulation_progress_decision1.observe(canUsePreparedSource());
			if (decision1228.probe == 2) decision1228 = decision1228.observe(automaticMark == null);
			if (decision1228.probe == 3) decision1228 = decision1228.observe(automaticMark.valid(this));
			valid = decision1228.accept();
			var decision1229 = BloodGate.WaterManipulation_progress_decision2.observe(valid);
			if (decision1229.probe == 2) decision1229 = decision1229.observe(automaticMark != null);
			if (decision1229.probe == 3) decision1229 = decision1229.observe(automaticMark.due(this));
			release = decision1229.accept();
		}
		int frame = BloodRules.waterflight_tick(valid, release, getRunningTicks(), interval, falling, progressing,
				settingUp, displacing, location == null ? 0 : location.getY(),
				firstDestination == null ? 0 : firstDestination.getY(), drawClock);
		switch (frame) {
			case -3 -> { remove(); return; }
			case -2 -> { releaseMark(); return; }
			case -1 -> { return; }
			case 0 -> { remove(); recoverWater(); return; }
			case 1 -> { playFocusWaterEffect(player, selected); return; }
		}
		time = System.currentTimeMillis();
		if (frame == 2) { settingUp = false; return; }

		int heading = (int) drawClock[3];
		int cadence = (int) drawClock[4];
		Vector direction = heading == BloodRules.WATERFLIGHT_OP_VERTICAL ? firstDirection : targetDirection;
		boolean displaced = heading == BloodRules.WATERFLIGHT_OP_DISPLACE;
		Location previous = location.clone();
		Location displacedAim = null;
		if (displaced) {
			displacedAim = BlockSource.projectileBlockAim(player, dispelRange, layer -> movingWater(player, layer));
			if (displacedAim == null) { remove(); return; }
			plan[0] = location.getX();
			plan[1] = location.getY();
			plan[2] = location.getZ();
		} else {
			var liveBranch828 = BloodGate.WaterManipulation_progress_branch1.observe(cadence > 0);
			if (liveBranch828.probe == 2) liveBranch828 = liveBranch828.observe(java.util.concurrent.ThreadLocalRandom.current().nextInt(cadence) == 0);
			if (liveBranch828.accept()) {
			playWaterbendingSound(location);
		}
		}
		// A shallow diagonal can end in the same cell. Keep its fractional movement and
		// the existing layer, instead of advancing twice and skipping a contact.
		boolean moved = BloodRules.seas_advance(previous.getX(), previous.getY(), previous.getZ(),
				displaced, displacedAim == null ? direction.getX() : displacedAim.getX(),
				displacedAim == null ? direction.getY() : displacedAim.getY(), displacedAim == null ? direction.getZ() : displacedAim.getZ(), plan);
		location = previous.clone();
		location.setX(plan[0]);
		location.setY(plan[1]);
		location.setZ(plan[2]);
		if (!loaded(location)) { remove(); return; }
		Block block = location.getBlock();

		Vector sweep = new Vector(plan[3], plan[4], plan[5]);
		var gate2593 = BloodGate.WaterManipulation_progress_gate2.observe(RegionProtection.isRegionProtected(this, this.location));
		if (gate2593.probe == 2) gate2593 = gate2593.observe(AirShield.blocksAttack(this, previous, this.location));
		if (gate2593.probe == 3) gate2593 = gate2593.observe(isRemoved());
		if (gate2593.accept()) {
			this.remove();
			return;
		}
		var liveBranch829 = BloodGate.WaterManipulation_progress_branch2.observe(moved);
		if (liveBranch829.probe == 2) liveBranch829 = liveBranch829.observe(WaterSpout.clearTravelPath(previous, sweep, FLIGHT[0], settingUp ? this : null));
		if (liveBranch829.accept()) {
			this.remove();
			if (allows(BloodRules.SEAS_OP_RECOVER)) recoverWater();
			return;
		}

		var decision1230 = BloodGate.WaterManipulation_progress_decision3.observe(allows(BloodRules.SEAS_OP_SAMPLE));
		if (decision1230.probe == 2) decision1230 = decision1230.observe(reactAlong(previous, sweep));
		if (decision1230.accept()) { remove(); return; }
		boolean lift = canLiftThrough(block);
		var decision1231 = BloodGate.WaterManipulation_progress_decision4.observe(lift);
		if (decision1231.probe == 2) decision1231 = decision1231.observe(isTransparent(player, block));
		boolean transparent = decision1231.accept();
		var decision1232 = BloodGate.WaterManipulation_progress_decision5.observe(transparent);
		if (decision1232.probe == 2) decision1232 = decision1232.observe(block.isLiquid());
		boolean liquid = decision1232.accept();
		var decision1233 = BloodGate.WaterManipulation_progress_decision6.observe(transparent);
		if (decision1233.probe == 2) decision1233 = decision1233.observe(liquid);
		if (decision1233.probe == 3) decision1233 = decision1233.observe(isPlant(block));
		boolean plant = decision1233.accept();
		var decision1234 = BloodGate.WaterManipulation_progress_decision7.observe(lift);
		if (decision1234.probe == 2) decision1234 = decision1234.observe(transparent);
		if (decision1234.probe == 3) decision1234 = decision1234.observe(liquid);
		boolean solid = decision1234.accept();
		var decision1235 = BloodGate.WaterManipulation_progress_decision8.observe(solid);
		if (decision1235.probe == 2) decision1235 = decision1235.observe(block.getType() == Material.AIR);
		boolean air = decision1235.accept();
		int terrain = BloodRules.draw_terrain(lift, transparent, liquid, plant, plant && block.isPassable(),
				air, solid && !air && isWater(block));
		if (terrain == -2) return;
		if (terrain == -1) { remove(); recoverWater(); return; }
		var gate2594 = BloodGate.WaterManipulation_progress_gate3.observe(terrain == 1);
		if (gate2594.probe == 2) gate2594 = gate2594.observe(com.projectsevenhavens.waterbending.plant.PlantRegrowth.drain(this, block, false));
		if (gate2594.probe == 3) gate2594 = gate2594.observe(isRemoved());
		if (gate2594.accept()) {
			remove();
			return;
		}

		var decision1236 = BloodGate.WaterManipulation_progress_decision9.observe(allows(BloodRules.SEAS_OP_SAMPLE));
		if (decision1236.probe == 2) decision1236 = decision1236.observe(TeamContact.sample(this, location));
		boolean transferred = decision1236.accept();
		int outcome = BloodRules.waterflight_contacts(transferred, !transferred && isRemoved(), displacing, settingUp,
				collisionRadius);
		int budget = outcome >>> 8;
		if (budget > 0) {
			final Location center = block.getLocation().add(FLIGHT[2], FLIGHT[2], FLIGHT[2]);
			contacts: for (final Entity entity : ProjectileContact.inBlock(this, block, this.collisionRadius)) {
				if (--budget < 0) break;
				if (!(entity instanceof LivingEntity living)) continue;
				var liveBranch830 = BloodGate.WaterManipulation_progress_branch3.observe(living.getWorld() != center.getWorld());
				if (liveBranch830.probe == 2) liveBranch830 = liveBranch830.observe(opponent(player, entity));
				if (liveBranch830.probe == 3) liveBranch830 = liveBranch830.observe(RegionProtection.isRegionProtected(this, entity.getLocation()));
				if (liveBranch830.accept()) continue;
				final Vector toTarget = entity.getBoundingBox().getCenter().subtract(center.toVector());
				if (!WaterSpout.clearTravelPath(center, toTarget, FLIGHT[0])) continue;
				boolean accepted = DamageHandler.damageEntityConfirmed(living, this.damage, this);
				long hits = BloodRules.seas_contact(!isRemoved() && player.getWorld() == center.getWorld(), accepted, progressing);
				for (; hits != 0; hits >>>= 4) {
					switch ((int) (hits & 15)) {
						case BloodRules.SEAS_OP_ABORT -> { return; }
						case BloodRules.SEAS_OP_CONSUME -> progressing = false;
						case BloodRules.SEAS_OP_PUSH -> {
							var gate2595 = BloodGate.WaterManipulation_progress_gate4.observe(opponent(player, living));
							if (gate2595.probe == 2) gate2595 = gate2595.observe(living.getWorld() != player.getWorld());
							if (gate2595.accept()) continue contacts;
							Vector look = GeneralMethods.getBendingEye(player).getDirection();
							BloodRules.seas_impulse(look.getX(), look.getY(), look.getZ(), knockback, plan);
							Vector push = new Vector(plan[0], plan[1], plan[2]);
							GeneralMethods.trySetVelocity(this, living, push, (target, actual) ->
									target == living && !isRemoved() && opponent(player, living)
									&& living.getWorld() == center.getWorld() && loaded(living.getLocation().add(actual))
									&& !RegionProtection.isRegionProtected(this, living.getLocation())
									&& !RegionProtection.isRegionProtected(this, living.getLocation().add(actual)));
							var gate2596 = BloodGate.WaterManipulation_progress_gate5.observe(isRemoved());
							if (gate2596.probe == 2) gate2596 = gate2596.observe(player.getWorld() != center.getWorld());
							if (gate2596.accept()) return;
						}
						case BloodRules.SEAS_OP_BREATH -> AirAbility.breakBreathbendingHold(living);
						case BloodRules.SEAS_OP_FREEZE -> FlashFreeze.acceptedHit(this, living);
						case BloodRules.SEAS_OP_LIVE -> { if (isRemoved()) return; }
						default -> throw new IllegalStateException("Unknown water contact");
					}
				}
			}
		}

		switch ((outcome >>> (progressing ? 4 : 0)) & 15) {
			case BloodRules.WATERFLIGHT_OP_ABORT -> { return; }
			case BloodRules.WATERFLIGHT_OP_TRANSFER -> { progressing = false; remove(); return; }
			case BloodRules.WATERFLIGHT_OP_RECOVER -> { remove(); recoverWater(); return; }
			case BloodRules.WATERFLIGHT_OP_TRAIL -> sourceBlock = block;
			default -> throw new IllegalStateException("Unknown water impact");
		}
		if (isRemoved()) return;
		addWater(block);

		if (BloodRules.seas_endpoint(location.getX(), location.getY(), location.getZ(),
				targetDestination.getX(), targetDestination.getY(), targetDestination.getZ(),
				firstDestination.getX(), firstDestination.getY(), firstDestination.getZ(), range)) {
			this.progressing = false;
			this.remove();
			recoverWater();
		}
	}

	private void steer(Location target) {
		if (target == null || location == null || target.getWorld() != location.getWorld()) return;
		// Looking through the head of a shot must not send it straight back into its own layer.
		boolean through = target.getBlock().equals(location.getBlock());
		if (through) target = GeneralMethods.getBendingEye(player);
		Vector look = through ? target.getDirection() : null;
		if (!BloodRules.draw_steer(location.getX(), location.getY(), location.getZ(),
				target.getX(), target.getY(), target.getZ(), through,
				through ? look.getX() : 0, through ? look.getY() : 0, through ? look.getZ() : 0, range, plan)) return;
		if (through) {
			target.setX(plan[3]);
			target.setY(plan[4]);
			target.setZ(plan[5]);
		}
		this.targetDirection = new Vector(plan[0], plan[1], plan[2]);
		this.targetDestination = target;
	}

	private TempBlock fade(TempBlock layer, BlockData data) {
		var gate2597 = BloodGate.WaterManipulation_fade_gate1.observe(layer == null);
		if (gate2597.probe == 2) gate2597 = gate2597.observe(layer.getAbility().orElse(null) != this);
		if (gate2597.accept()) return null;
		var gate2598 = BloodGate.WaterManipulation_fade_gate2.observe(isRemoved());
		if (gate2598.probe == 2) gate2598 = gate2598.observe(layer.isExposed());
		if (gate2598.probe == 3) gate2598 = gate2598.observe(RegionProtection.isRegionProtected(this, layer.getLocation()));
		if (gate2598.probe == 4) gate2598 = gate2598.observe(isRemoved());
		if (gate2598.probe == 5) gate2598 = gate2598.observe(layer.isExposed());
		if (gate2598.accept()) {
			layer.setType(data);
			var gate2599 = BloodGate.WaterManipulation_fade_gate3.observe(isRemoved());
			if (gate2599.probe == 2) gate2599 = gate2599.observe(layer.isExposed());
			if (gate2599.accept()) return layer;
		}
		releaseWater(layer);
		return null;
	}

	private void addWater(final Block block) {
		// Repeated samples in one cell do not age the trail. Real water and other casts
		// occupy a position without a lease, so old water still recedes behind a crossing.
		if (block.equals(lastDisplayCell)) return;
		lastDisplayCell = block;
		TempBlock head = TempBlock.get(block);
		var decision1237 = BloodGate.WaterManipulation_addWater_decision1.observe(head != null);
		if (decision1237.probe == 2) decision1237 = decision1237.observe(head == source);
		if (decision1237.probe == 3) decision1237 = decision1237.observe(head == trail);
		if (decision1237.probe == 4) decision1237 = decision1237.observe(head == trail2);
		if (decision1237.probe == 5) decision1237 = decision1237.observe(head.getAbility().orElse(null) == this);
		if (decision1237.probe == 6) decision1237 = decision1237.observe(head.isExposed());
		boolean owned = decision1237.accept();
		var decision1238 = BloodGate.WaterManipulation_addWater_decision2.observe(owned);
		if (decision1238.probe == 2) decision1238 = decision1238.observe(isWater(block));
		boolean water = decision1238.accept();
		var decision1239 = BloodGate.WaterManipulation_addWater_decision3.observe(water);
		if (decision1239.probe == 2) decision1239 = decision1239.observe(head == null);
		if (decision1239.probe == 3) decision1239 = decision1239.observe(block.getType().isAir());
		boolean air = decision1239.accept();
		int action = BloodRules.draw_trail(owned, head == source, head == trail, head == trail2,
				water, head == null, air, air && TempBlock.hasRecoveryRecord(block), trailRotation);
		if (action == 0) return;
		if (action == 2) {
			block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().add(FLIGHT[2], FLIGHT[2], FLIGHT[2]), (int) FLIGHT[3], Math.random(), Math.random(), Math.random(), 0, null, true);
			head = null;
		} else if (action == 3) {
			head = new TempBlock(block, WATER, this).setBendableSource(false);
			var gate2600 = BloodGate.WaterManipulation_addWater_gate1.observe(isRemoved());
			if (gate2600.probe == 2) gate2600 = gate2600.observe(head.isExposed());
			if (gate2600.accept()) {
				releaseWater(head);
				if (isRemoved()) return;
				head = null;
			} else {
				AFFECTED_LAYERS.put(block, head);
				AFFECTED_BLOCKS.put(block, block);
			}
		} else if (action == 4) head = null;

		TempBlock expired = trailRotation[1] == 1 ? trail2 : null;
		if (trailRotation[0] == 1) trail2 = trail;
		trail = source;
		source = head;
		releaseWater(expired);
		source = fade(source, WATER);
		trail = fade(trail, WATER_7);
		trail2 = fade(trail2, WATER_6);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player player) {
		double reach = BloodRules.seas_radius(radius, false);
		boolean broke = false;
		for (final WaterManipulation manip : getAbilities(WaterManipulation.class)) {
			var gate2601 = BloodGate.WaterManipulation_annihilateBlasts_gate1.observe(manip.location.getWorld().equals(location.getWorld()));
			if (gate2601.probe == 2) gate2601 = gate2601.observe(player.equals(manip.player));
			if (gate2601.probe == 3) gate2601 = gate2601.observe(manip.progressing);
			if (gate2601.accept()) {
				if (manip.location.distanceSquared(location) <= reach) {
					manip.remove();
					broke = true;
				}
			}
		}
		return broke;
	}

	private static final int BLOCK_SHOT = BloodRules.feeding_block();

	/** Blocks other water manips */
	public static void block(final Player player) {
		shots: for (final WaterManipulation manip : getAbilities(WaterManipulation.class)) {
			for (int ops = BLOCK_SHOT; ops != 0; ops >>>= 4) {
				switch (ops & 15) {
					case BloodRules.FEEDING_OP_WORLD -> { if (!manip.location.getWorld().equals(player.getWorld())) continue shots; }
					case BloodRules.FEEDING_OP_FLYING -> { if (!manip.progressing) continue shots; }
					case BloodRules.FEEDING_OP_FOREIGN -> { if (manip.getPlayer().equals(player)) continue shots; }
					case BloodRules.FEEDING_OP_UNPROTECTED -> { if (RegionProtection.isRegionProtected(manip, manip.location)) continue shots; }
					case BloodRules.FEEDING_OP_DEFLECT -> { if (!canDeflect(player, manip)) continue shots; }
					case BloodRules.FEEDING_OP_REMOVE -> manip.remove();
					default -> throw new IllegalStateException("Unknown water block check");
				}
			}
		}
	}

	public static boolean canBubbleWater(final Block block) {
		return canPhysicsChange(block);
	}

	private static final long FLOW_PROBES = BloodRules.physics_flow(true, true);
	private static final long UPDATE_PROBES = BloodRules.physics_flow(true, false);

	public static boolean canFlowFromTo(final Block from, final Block to) {
		return allowsChange(FLOW_PROBES, from, to);
	}

	public static boolean canPhysicsChange(final Block block) {
		return allowsChange(UPDATE_PROBES, block, block);
	}

	private static boolean allowsChange(long probes, Block from, Block to) {
		for (; probes != 0; probes >>>= 4) {
			Block cell = (probes & BloodRules.PHYSICS_OP_ORIGIN) != 0 ? from : to;
			boolean blocked = switch ((int) (probes & 7)) {
				case BloodRules.PHYSICS_OP_JET -> AFFECTED_BLOCKS.containsKey(cell);
				case BloodRules.PHYSICS_OP_SPOUT -> WaterSpout.getAffectedBlocks().containsKey(cell);
				case BloodRules.PHYSICS_OP_AFFECTED -> SurgeWall.getAffectedBlocks().containsKey(cell);
				case BloodRules.PHYSICS_OP_WALL -> SurgeWall.getWallBlocks().containsKey(cell);
				case BloodRules.PHYSICS_OP_WAVE -> SurgeWave.isBlockWave(cell);
				case BloodRules.PHYSICS_OP_FROZEN -> isAdjacentToFrozenBlock(cell);
				case BloodRules.PHYSICS_OP_TEMPORARY -> TempBlock.isTempBlock(cell) && BloodRules.physics_temporary(true, WaterAbility.isBendableWaterTempBlock(cell));
				default -> throw new IllegalStateException("Unknown terrain probe");
			};
			if (blocked) return false;
		}
		return true;
	}

	private static boolean movingWater(Player player, TempBlock layer) {
		return layer.getAbility().orElse(null) instanceof WaterManipulation shot
				&& shot.player == player && shot.progressing && !shot.isRemoved()
				&& (layer == shot.source || layer == shot.trail || layer == shot.trail2);
	}

	private static Location getTargetLocation(final Player player, final double range) {
		return BlockSource.projectileAim(player, range, 0, target -> opponent(player, target),
				layer -> movingWater(player, layer));
	}

	private void releaseMark() {
		if (!isPreparingSource()) return;
		boolean automatic = automaticMark != null;
		var decision1240 = BloodGate.WaterManipulation_releaseMark_decision1.observe(automatic);
		if (decision1240.probe == 2) decision1240 = decision1240.observe(automaticMark.valid(this));
		boolean valid = decision1240.accept();
		var decision1241 = BloodGate.WaterManipulation_releaseMark_decision2.observe(valid);
		if (decision1241.probe == 2) decision1241 = decision1241.observe(automaticMark.press(this));
		boolean pressed = decision1241.accept();
		var decision1242 = BloodGate.WaterManipulation_releaseMark_decision3.observe(pressed);
		if (decision1242.probe == 2) decision1242 = decision1242.observe(bPlayer.canBend(this));
		if (decision1242.probe == 3) decision1242 = decision1242.observe(DynamicSources.visible(GeneralMethods.getBendingEye(player), sourceBlock, selectRange));
		boolean visible = decision1242.accept();
		switch (BloodRules.spray_release(automatic, valid, pressed, visible, !automatic && bPlayer.isOnCooldown(this))) {
			case -1 -> remove();
			case 1 -> moveWater();
		}
	}

	/** A punch steers every detached stream first, then releases at most one prepared draw. */
	public static void moveWater(final Player player) {
		if (!RELEASING.add(player.getUniqueId())) return;
		try { releaseOrPrepare(player); }
		finally { RELEASING.remove(player.getUniqueId()); }
	}

	private static void releaseOrPrepare(Player player) {
		final BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) return;
		WaterManipulation held = null;
		boolean inFlight = false;
		Location aim = null;
		double aimRange = 0;
		streams: for (WaterManipulation shot : List.copyOf(getAbilities(player, WaterManipulation.class))) {
			var gate2602 = BloodGate.WaterManipulation_releaseOrPrepare_gate1.observe(shot.player != player);
			if (gate2602.probe == 2) gate2602 = gate2602.observe(shot.bPlayer != profile);
			if (gate2602.probe == 3) gate2602 = gate2602.observe(shot.isRemoved());
			if (gate2602.accept()) continue;
			long steps = BloodRules.flowguard_stream(shot.prepared, shot.progressing, shot.falling, shot.settingUp,
					shot.location != null && shot.location.getWorld() == player.getWorld(),
					held != null, held == null ? 0 : held.getId(), shot.getId());
			for (; steps != 0; steps >>>= 4) {
				switch ((int) (steps & 15)) {
					case BloodRules.FLOWGUARD_OP_HOLD -> held = shot;
					case BloodRules.FLOWGUARD_OP_COUNT -> inFlight = true;
					case BloodRules.FLOWGUARD_OP_LOADED -> { if (!loaded(shot.location)) continue streams; }
					case BloodRules.FLOWGUARD_OP_ALLOWED -> { if (!profile.canBendIgnoreBindsCooldowns(shot)) continue streams; }
					case BloodRules.FLOWGUARD_OP_CLEAR -> { if (RegionProtection.isRegionProtected(shot, shot.location)) continue streams; }
					case BloodRules.FLOWGUARD_OP_LIVE -> { if (shot.isRemoved()) continue streams; }
					case BloodRules.FLOWGUARD_OP_AIM -> {
						var gate2603 = BloodGate.WaterManipulation_releaseOrPrepare_gate2.observe(aim == null);
						if (gate2603.probe == 2) gate2603 = gate2603.observe(shot.range != aimRange);
						if (gate2603.accept()) {
							aimRange = shot.range;
							aim = getTargetLocation(player, aimRange);
						}
					}
					case BloodRules.FLOWGUARD_OP_PRESENT -> { if (aim == null) continue streams; }
					case BloodRules.FLOWGUARD_OP_WORLD -> { if (aim.getWorld() != shot.location.getWorld()) continue streams; }
					case BloodRules.FLOWGUARD_OP_STEER -> shot.steer(aim.clone());
					default -> throw new IllegalStateException("Unknown stream action");
				}
			}
		}
		var decision1243 = BloodGate.WaterManipulation_releaseOrPrepare_decision1.observe(held == null);
		if (decision1243.probe == 2) decision1243 = decision1243.observe(inFlight);
		if (decision1243.probe == 3) decision1243 = decision1243.observe(DynamicSources.armed(player, "WaterManipulation"));
		boolean armed = decision1243.accept();
		switch (BloodRules.spray_punch(held != null, inFlight, armed)) {
			case 1 -> held.releaseMark();
			case 2 -> new WaterManipulation(player, true);
		}
	}

	private static final long RETURN_DRAW = BloodRules.flowguard_recovery();

	private void recoverWater() {
		for (long steps = RETURN_DRAW; steps != 0; steps >>>= 4) {
			switch ((int) (steps & 15)) {
				case BloodRules.FLOWGUARD_OP_CARRIED -> { if (!returnableWater) return; }
				case BloodRules.FLOWGUARD_OP_PRESENT -> { if (sourceBlock == null) return; }
				case BloodRules.FLOWGUARD_OP_WORLD -> { if (sourceBlock.getWorld() != player.getWorld()) return; }
				case BloodRules.FLOWGUARD_OP_LOADED -> { if (!loaded(sourceBlock.getLocation())) return; }
				case BloodRules.FLOWGUARD_OP_CLEAR -> { if (RegionProtection.isRegionProtected(this, sourceBlock.getLocation())) return; }
				case BloodRules.FLOWGUARD_OP_RECOVER -> WaterSourceVolume.recover(this, () -> {
					if (!returnableWater) return false;
					returnableWater = false;
					return true;
				});
				default -> throw new IllegalStateException("Unknown water recovery action");
			}
		}
	}

	private static boolean opponent(Player caster, Entity entity) {
		Player other = entity instanceof Player p ? p : null;
		for (long checks = TARGETS[other == null ? 0 : 1]; checks != 0; checks >>>= 4) {
			boolean refuse = switch ((int) (checks & 15)) {
				case BloodRules.WATERFLIGHT_OP_SELF -> entity == caster;
				case BloodRules.WATERFLIGHT_OP_INVALID -> !entity.isValid();
				case BloodRules.WATERFLIGHT_OP_DEAD -> entity.isDead();
				case BloodRules.WATERFLIGHT_OP_STAND -> entity instanceof org.bukkit.entity.ArmorStand;
				case BloodRules.WATERFLIGHT_OP_IMMUNE -> entity.hasMetadata("BendingImmunity");
				case BloodRules.WATERFLIGHT_OP_INVULNERABLE -> entity.isInvulnerable();
				case BloodRules.WATERFLIGHT_OP_TEAMMATE -> BendingBoardManager.isTeammate(caster, entity);
				case BloodRules.WATERFLIGHT_OP_OFFLINE -> !other.isOnline();
				case BloodRules.WATERFLIGHT_OP_HIDDEN -> !caster.canSee(other);
				case BloodRules.WATERFLIGHT_OP_CREATIVE -> other.getGameMode() == org.bukkit.GameMode.CREATIVE;
				case BloodRules.WATERFLIGHT_OP_SPECTATOR -> other.getGameMode() == org.bukkit.GameMode.SPECTATOR;
				case BloodRules.WATERFLIGHT_OP_PEACEFUL -> !caster.getWorld().getPVP();
				case BloodRules.WATERFLIGHT_OP_INVINCIBLE -> Commands.invincible.contains(other.getName());
				default -> throw new IllegalStateException("Unknown water target probe");
			};
			if (refuse) return false;
		}
		return true;
	}

    private static boolean loaded(Location at) {
        final var world = at.getWorld();
        return Double.isFinite(at.getX()) && Double.isFinite(at.getY()) && Double.isFinite(at.getZ())
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private static boolean canDeflect(Player caster, WaterManipulation shot) {
		return canDeflect(caster, shot, shot.selectRange, shot.deflectRange);
	}

	private static final long DEFLECTION_CHECKS = BloodRules.flowguard_interception();

	private static boolean canDeflect(Player caster, WaterManipulation shot, double reach, double width) {
		for (long checks = DEFLECTION_CHECKS; checks != 0; checks >>>= 4) {
			boolean pass = switch ((int) (checks & 15)) {
				case BloodRules.FLOWGUARD_OP_LIVE -> !shot.isRemoved();
				case BloodRules.FLOWGUARD_OP_INTERCEPT -> shot.allows(BloodRules.SEAS_OP_INTERCEPT);
				case BloodRules.FLOWGUARD_OP_PRESENT -> shot.location != null;
				case BloodRules.FLOWGUARD_OP_LOADED -> loaded(shot.location);
				case BloodRules.FLOWGUARD_OP_WORLD -> shot.location.getWorld() == caster.getWorld();
				case BloodRules.FLOWGUARD_OP_OWNER -> shot.player.getWorld() == caster.getWorld();
				case BloodRules.FLOWGUARD_OP_OPPONENT -> opponent(caster, shot.player);
				case BloodRules.FLOWGUARD_OP_CASTER -> !RegionProtection.isRegionProtected(caster, shot.location, "WaterManipulation");
				case BloodRules.FLOWGUARD_OP_CLEAR -> !RegionProtection.isRegionProtected(shot, shot.location);
				case BloodRules.FLOWGUARD_OP_SIGHT -> {
					Location eye = GeneralMethods.getBendingEye(caster);
					Location center = shot.location;
					double[] delta = {eye.getX(), eye.getY(), eye.getZ()};
					Vector look = eye.getDirection();
					yield BloodRules.seas_deflect(look.getX(), look.getY(), look.getZ(),
							center.getX(), center.getY(), center.getZ(), reach, width, delta)
							&& WaterSpout.clearTravelPath(eye, new Vector(delta[0], delta[1], delta[2]), FLIGHT[1]);
				}
				default -> throw new IllegalStateException("Unknown interception check");
			};
			if (!pass) return false;
		}
		return true;
	}

	/** A fresh sneak or idle punch can intercept the nearest eligible stream as a new paid cast. */
	private boolean deflectIncoming() {
		Location eye = player.getEyeLocation();
		var streams = List.copyOf(getAbilities(WaterManipulation.class));
		if (streams.isEmpty()) return false;
		var eligible = new java.util.ArrayList<WaterManipulation>();
		double[] distances = new double[streams.size()];
		for (WaterManipulation shot : streams) {
			if (!canDeflect(player, shot, selectRange, deflectRange)) continue;
			distances[eligible.size()] = shot.location.distanceSquared(eye);
			eligible.add(shot);
		}
		int index = BloodRules.sea_deflect(distances, eligible.size());
		if (index < 0) return false;
		WaterManipulation incoming = eligible.get(index);
		location = incoming.location.clone();
		sourceBlock = location.getBlock();
		firstDestination = location.clone();
		start(false);
		var gate2604 = BloodGate.WaterManipulation_deflectIncoming_gate1.observe(isStarted());
		if (gate2604.probe == 2) gate2604 = gate2604.observe(isRemoved());
		if (gate2604.accept()) return true;
		for (long route = DEFLECT; route != 0; route >>>= 4) {
			boolean allowed = switch ((int) (route & 15)) {
				case BloodRules.WATERFLIGHT_OP_STEER -> {
					steer(getTargetLocation(player, range));
					yield targetDirection != null;
				}
				case BloodRules.WATERFLIGHT_OP_ELIGIBLE -> canDeflect(player, incoming, selectRange, deflectRange);
				case BloodRules.WATERFLIGHT_OP_STATIONARY -> location.equals(incoming.location);
				case BloodRules.WATERFLIGHT_OP_PERMITTED -> bPlayer.canBend(this);
				case BloodRules.WATERFLIGHT_OP_LIVE -> !isRemoved() && !incoming.isRemoved();
				case BloodRules.WATERFLIGHT_OP_DEBIT -> Stamina.spend(this, false);
				case BloodRules.WATERFLIGHT_OP_COMMIT -> {
					launch(INTERCEPTION, incoming);
					yield true;
				}
				default -> throw new IllegalStateException("Unknown water deflection");
			};
			if (!allowed) { remove(); return true; }
		}
		return true;
	}

	@Override
	public void remove() {
		if (this.isRemoved()) return;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		releaseWater(this.source);
		releaseWater(this.trail);
		releaseWater(this.trail2);
		this.source = this.trail = this.trail2 = null;
		lastDisplayCell = null;
	}

	public static void removeAroundPoint(final Location location, final double radius) {
		double reach = BloodRules.seas_radius(radius, false);
		for (final WaterManipulation manip : getAbilities(WaterManipulation.class)) {
			if (manip.location.getWorld().equals(location.getWorld())) {
				if (manip.location.distanceSquared(location) <= reach) {
					manip.remove();
				}
			}
		}
	}

	@Override
	public String getName() {
		return "WaterManipulation";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterManipulation.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterManipulation.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return this.progressing;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public boolean isFalling() {
		return this.falling;
	}

	public void setFalling(final boolean falling) {
		this.falling = falling;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isDisplacing() {
		return this.displacing;
	}

	public void setDisplacing(final boolean displacing) {
		this.displacing = displacing;
	}

	public boolean isPrepared() {
		return this.prepared;
	}

	public void setPrepared(final boolean prepared) {
		this.prepared = prepared;
	}

	public int getDispelRange() {
		return this.dispelRange;
	}

	public void setDispelRange(final int dispelRange) {
		this.dispelRange = dispelRange;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getPushFactor() {
		return this.knockback;
	}

	public void setPushFactor(final double pushFactor) {
		this.knockback = pushFactor;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public TempBlock getTrail() {
		return this.trail;
	}

	public void setTrail(final TempBlock trail) {
		this.trail = trail;
	}

	public TempBlock getTrail2() {
		return this.trail2;
	}

	public void setTrail2(final TempBlock trail2) {
		this.trail2 = trail2;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getTargetDestination() {
		return this.targetDestination;
	}

	public void setTargetDestination(final Location targetDestination) {
		this.targetDestination = targetDestination;
	}

	public Vector getFirstDirection() {
		return this.firstDirection;
	}

	public void setFirstDirection(final Vector firstDirection) {
		this.firstDirection = firstDirection;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public static Map<Block, Block> getAffectedBlocks() {
		return AFFECTED_BLOCKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return allows(BloodRules.SEAS_OP_PROJECTILE) ? ElementalPart.WATER_SHOT : ElementalPart.NONE;
    }
}
