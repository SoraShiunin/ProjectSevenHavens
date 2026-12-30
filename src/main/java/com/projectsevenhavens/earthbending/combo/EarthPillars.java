package com.projectsevenhavens.earthbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;

import java.util.List;


import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.Material;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.DamageHandler;

public class EarthPillars extends EarthAbility implements ComboAbility {

	private static final int[] COLUMN_FRONT = new int[12];
	private static final int[] COLUMN_READY = new int[18];
	private static final int[] COLUMN_EDITABLE = new int[18];
	private static final int[] COLUMN_SUPPORT = new int[28];
	private static final int[] COLUMN_PLAYER = new int[12];
	private static final int[] COLUMN_LOADED = new int[10];
	private static final int[] COLUMN_LIFT = new int[28];
	private static final int[] COLUMN_GROUNDED = new int[8];
	private static final int[] COLUMN_ADMISSION = new int[8];
	private static final int[] COLUMN_STRIKE = new int[6];
	static {
		if (!BloodRules.columncast_paths(COLUMN_FRONT, COLUMN_READY, COLUMN_EDITABLE, COLUMN_SUPPORT,
				COLUMN_PLAYER, COLUMN_LOADED, COLUMN_LIFT, COLUMN_GROUNDED, COLUMN_ADMISSION, COLUMN_STRIKE))
			throw new IllegalStateException("EarthPillars path size");
	}

	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	private boolean damaging;
	private boolean moveTerrain;
	private boolean blockDisplays;
	private final int[] limits = new int[2];
	private final int[] policy = new int[9];
	private final long[] castClock = new long[5];
	private double liftLimit = 3;
	private final List<Pillar> pillars = new ArrayList<>();
	private boolean firstTime = true;
	private long nextStep;
	private long released;
	private long finishedAt = -1;
	private org.bukkit.World castWorld;
	private Location center;
	private Block support;
	private BlockData admitted;
	private TempBlock supportLayer;
	private boolean progressing;

	@Override
	public boolean consumesSustainedStamina() {
		if (castClock == null) return false; // Registry prototypes skip field initialization.
		return BloodGate.EarthPillars_consumesSustainedStamina.observe(castClock[3] != 0).accept();
	}

	private final class Pillar {
		private final DisplayMotion motion = new DisplayMotion();
		private final Block floor;
		private final LivingEntity target;
		private final BlockData cover;
		private final List<BlockData> source = new ArrayList<>();
		private final java.util.Map<Block, TempBlock> borrowed = new java.util.HashMap<>();
		private final List<TempBlock> changes = new ArrayList<>();
		private int steps;
		private int waits;
		private boolean finished;
		private long launched = -1;
		private final Location impact;
		private BlockDisplay display;
		private final double[] frame = new double[3];
		private final int[] column = new int[6];
		private final int[] kinds = new int[3], rows = new int[12];
		private int rowEnd;

		private Pillar(Block floor, LivingEntity target) {
			this.floor = floor;
			impact = floor.getLocation().add(.5, 1.08, .5);
			this.target = target;
			Block above = floor.getRelative(BlockFace.UP);
			this.cover = above.getType() == Material.SNOW ? above.getBlockData() : null;
			for (int depth = 0; depth < limits[1]; depth++) {
				Block block = floor.getRelative(0, -depth, 0);
				if (EarthLayers.settledSource(block)) borrowed.put(block, TempBlock.get(block));
				var gate1001 = BloodGate.EarthPillars_Pillar_gate1.observe(canEdit(block));
				if (gate1001.probe == 2) gate1001 = gate1001.observe(isEarthbendable(block));
				if (gate1001.accept()) break;
				BlockData data = block.getBlockData();
				kinds[depth] = materialKind(data.getMaterial());
				source.add(data);
			}
			rowEnd = BloodRules.drill_rows(steps, source.size(), cover != null, kinds, rows);
		}

		private boolean openFront(Block block) {
			int op = COLUMN_FRONT[0];
			while (op > 0) {
				boolean result = switch (op) {
					case BloodRules.COLUMNCAST_OP_COVERED -> rows[0] != 0;
					case BloodRules.COLUMNCAST_OP_ABOVE -> block.equals(floor.getRelative(BlockFace.UP));
					case BloodRules.COLUMNCAST_OP_SURFACE -> EarthLayers.openSurface(EarthPillars.this, block);
					case BloodRules.COLUMNCAST_OP_SNOW -> cover.equals(block.getBlockData());
					case BloodRules.COLUMNCAST_OP_AIR -> block.getType().isAir();
					default -> throw new IllegalStateException("Unknown pillar front query");
				};
				op = COLUMN_FRONT[2 * op + (result ? 1 : 0)];
			}
			return op == -1;
		}

		private boolean ready() {
			Block above = floor.getRelative(BlockFace.UP);
			int op = COLUMN_READY[0];
			while (op > 0) {
				boolean result = switch (op) {
					case BloodRules.COLUMNCAST_OP_DEPTH -> rows[2] != 0;
					case BloodRules.COLUMNCAST_OP_TARGET -> validTarget(target);
					case BloodRules.COLUMNCAST_OP_EDIT -> canEdit(above);
					case BloodRules.COLUMNCAST_OP_PHYSICAL -> moveTerrain;
					case BloodRules.COLUMNCAST_OP_FRONT -> openFront(above);
					case BloodRules.COLUMNCAST_OP_EXPOSED -> EarthLayers.openSurface(EarthPillars.this, above);
					case BloodRules.COLUMNCAST_OP_INTACT -> intact();
					case BloodRules.COLUMNCAST_OP_FLOOR -> atTargetFloor(target, floor);
					default -> throw new IllegalStateException("Unknown pillar ready query");
				};
				op = COLUMN_READY[2 * op + (result ? 1 : 0)];
			}
			return op == -1;
		}

		private boolean intact() {
			for (int p = 3, offset = 0; p < rowEnd; p += 3, offset++) {
				Block from = floor.getRelative(0, rows[p], 0);
				var liveBranch280 = BloodGate.EarthPillars_intact_branch1.observe(canEdit(from));
				if (liveBranch280.probe == 2) liveBranch280 = liveBranch280.observe(from.getBlockData().equals(rows[1] != 0 ? source.get(offset)
						: harden(source.get(offset), rows[p + 2])));
				if (liveBranch280.accept()) return false;
			}
			return !isRemoved();
		}

		private boolean strikeReady() {
			int op = COLUMN_STRIKE[0];
			while (op > 0) {
				boolean result = switch (op) {
					case BloodRules.COLUMNCAST_OP_SUPPORT -> supported();
					case BloodRules.COLUMNCAST_OP_READY -> ready();
					default -> throw new IllegalStateException("Unknown pillar strike query");
				};
				op = COLUMN_STRIKE[2 * op + (result ? 1 : 0)];
			}
			return op == -1;
		}

		private void launch() {
			int action = BloodRules.quake_front(firstTime, finished, launched, getRunningTicks(), released,
					impact.getX() - center.getX(), impact.getY() - center.getY(), impact.getZ() - center.getZ(), frame);
			if (action == 0) return;
			Location front = action == 2 ? impact.clone() : center.clone().add(frame[0], frame[1], frame[2]);
			var gate1002 = BloodGate.EarthPillars_launch_gate1.observe(loaded(front));
			if (gate1002.probe == 2) gate1002 = gate1002.observe(GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, front));
			if (gate1002.probe == 3) gate1002 = gate1002.observe(isRemoved());
			if (gate1002.accept()) {
				finished = true;
				return;
			}
			castWorld.spawnParticle(Particle.BLOCK, front, 4, .11, .08, .11, .015, admitted);
			if (!BloodRules.drill_contact(false, front.distanceSquared(impact))) return;
			launched = getRunningTicks();
			// A veto or a move during either event also cancels this target's physical column.
			double strike = BloodRules.quake_strike(false, strikeReady(), damaging, damage, knockup);
			var gate1003 = BloodGate.EarthPillars_launch_gate2.observe(strike < 0);
			if (gate1003.probe == 2) gate1003 = gate1003.observe(strike > 0);
			if (gate1003.probe == 3) gate1003 = gate1003.observe(DamageHandler.damageEntityConfirmed(target, damage, EarthPillars.this));
			if (gate1003.accept()) {
				finished = true;
				return;
			}
			double speed = BloodRules.quake_strike(true, strikeReady(), damaging, damage, knockup);
			var decision567 = BloodGate.EarthPillars_launch_decision1.observe(speed < 0);
			if (decision567.probe == 2) decision567 = decision567.observe(speed > 0);
			if (decision567.probe == 3) decision567 = decision567.observe(lift(target, speed, this, null));
			finished = decision567.accept();
		}

		private void animate() {
			if (isRemoved()) return;
			int action = BloodRules.quake_pose(finished, launched, getRunningTicks(), blockDisplays, DisplayMotion.TICKS, frame);
			if (action == 0) return;
			if (action < 0) { finished = true; revert(); return; }
			double height = frame[0];
			Location base = floor.getLocation().add(.5, 1, .5);
			Location top = base.clone().add(0, height, 0);
			var gate1004 = BloodGate.EarthPillars_animate_gate1.observe(loaded(base));
			if (gate1004.probe == 2) gate1004 = gate1004.observe(loaded(top));
			if (gate1004.probe == 3) gate1004 = gate1004.observe(GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, base));
			if (gate1004.probe == 4) gate1004 = gate1004.observe(GeneralMethods.isRegionProtectedFromBuild(EarthPillars.this, top));
			if (gate1004.probe == 5) gate1004 = gate1004.observe(isRemoved());
			if (gate1004.accept()) {
				finished = true;
				revert();
				return;
			}
			int pose = BloodRules.drill_display(action, blockDisplays, display != null,
					blockDisplays && display != null && display.isValid(), frame);
			if (pose == 0) return;
			if (pose == 1) {
				castWorld.spawnParticle(Particle.BLOCK, top, 5, .3, .1, .3, 0, source.getFirst());
				return;
			}
			float width = (float) frame[2];
			if (pose == 2) {
				display = DisplaySpawn.pending(base.clone().subtract(width / 2, 0, width / 2));
				var gate1005 = BloodGate.EarthPillars_animate_gate2.observe(isRemoved());
				if (gate1005.probe == 2) gate1005 = gate1005.observe(display.isValid());
				if (gate1005.accept()) {
					display.remove();
					finished = true;
					return;
				}
				display.setPersistent(false);
				display.setBlock(source.getFirst());
				display.setInterpolationDuration(DisplayMotion.TICKS);
			}
			if (!display.isValid()) { finished = true; return; }
			float h = (float) frame[1];
			if (!motion.pose(0, display, base.add(0, h / 2, 0), width, h, width, null)) return;
			var transform = display.getTransformation();
			transform.getScale().set(width, h, width);
			DisplayMotion.transform(display, transform);
		}

		private void rise() {
			var gate1006 = BloodGate.EarthPillars_rise_gate1.observe(finished);
			if (gate1006.probe == 2) gate1006 = gate1006.observe(launched < 0);
			if (gate1006.accept()) return;
			if (BloodRules.quake_column(false, source.size(), steps, waits, column) == 0) return;
			Block destination = floor.getRelative(0, column[0], 0);
			var gate1007 = BloodGate.EarthPillars_rise_gate2.observe(canEdit(destination));
			if (gate1007.probe == 2) gate1007 = gate1007.observe(openFront(destination));
			if (gate1007.probe == 3) gate1007 = gate1007.observe(intact());
			if (gate1007.accept()) {
				finished = true;
				return;
			}
			var occupants = destination.getWorld().getNearbyEntities(BoundingBox.of(destination), entity -> entity instanceof LivingEntity);
			int action = BloodRules.drill_push(!occupants.isEmpty(), column[5], column, frame);
			waits = column[5];
			if (action < 0) { finished = true; return; }
			if (action == 1) {
				double push = frame[2];
				if (occupants.stream().anyMatch(entity -> !(entity instanceof LivingEntity living)
						|| !canLift(living, push))) {
					finished = true;
					return;
				}
				for (Entity entity : occupants) {
					if (!lift((LivingEntity) entity, push, this, destination)) {
						finished = true;
						break;
					}
				}
				return;
			}
			for (int p = 3, offset = 0; p < rowEnd; p += 3, offset++) {
				Block next = destination.getRelative(0, rows[p + 1], 0);
				BlockData data = harden(source.get(offset), rows[p + 2]);
				TempBlock prior = TempBlock.get(next);
				if (!canEdit(next)) {
					finished = true;
					revert();
					return;
				}
				boolean same = next.getBlockData().equals(data);
				var liveBranch281 = BloodGate.EarthPillars_rise_branch1.observe(policy[!same ? 3 : prior != null && borrowed.get(next) == prior ? 5 : 4] == 1);
				if (liveBranch281.probe == 2) liveBranch281 = liveBranch281.observe(EarthLayers.shift(EarthPillars.this, next, data, changes, prior));
				if (liveBranch281.accept()) {
					finished = true;
					revert();
					return;
				}
			}
			Block tail = floor.getRelative(0, column[1], 0);
			var gate1008 = BloodGate.EarthPillars_rise_gate3.observe(canEdit(tail));
			if (gate1008.probe == 2) gate1008 = gate1008.observe(EarthLayers.shift(EarthPillars.this, tail, Material.AIR.createBlockData(), changes, TempBlock.get(tail)));
			if (gate1008.accept()) {
				finished = true;
				revert();
				return;
			}
			destination.getWorld().spawnParticle(Particle.BLOCK, destination.getLocation().add(.5, .5, .5),
					10, .45, .1, .45, source.getFirst());
			destination.getWorld().playSound(destination.getLocation(), org.bukkit.Sound.BLOCK_GRAVEL_BREAK, 1, 1);
			steps = column[2];
			rowEnd = BloodRules.drill_rows(steps, source.size(), cover != null, kinds, rows);
			if (column[4] != 0) {
				finished = true;
				// Only expose the final solid column, never an intermediate step hidden below another lease.
				for (TempBlock layer : List.copyOf(changes)) {
					Block cell = layer.getBlock();
					var decision568 = BloodGate.EarthPillars_rise_decision1.observe(TempBlock.get(cell) != layer);
					if (decision568.probe == 2) decision568 = decision568.observe(changes.contains(TempBlock.get(cell)));
					boolean buried = decision568.accept();
					int settle = policy[buried ? 6 : cell.getY() > floor.getY() ? 8 : 7];
					if (settle == 2) {
						EarthLayers.retire(layer);
						changes.remove(layer);
					} else {
						var liveBranch282 = BloodGate.EarthPillars_rise_branch2.observe(settle == 3);
						if (liveBranch282.probe == 2) liveBranch282 = liveBranch282.observe(layer.isExposed());
						if (liveBranch282.probe == 3) liveBranch282 = liveBranch282.observe(cell.getType().isSolid());
						if (liveBranch282.accept()) {
						EarthLayers.settled(layer);
					}
					}
				}
			}
		}

		private boolean canEdit(Block block) {
			TempBlock layer = null;
			int op = COLUMN_EDITABLE[0];
			while (op > 0) {
				boolean result = switch (op) {
					case BloodRules.COLUMNCAST_OP_DRY -> dryCell(block);
					case BloodRules.COLUMNCAST_OP_LAYER -> (layer = TempBlock.get(block)) != null;
					case BloodRules.COLUMNCAST_OP_ABSENT -> borrowed.containsKey(block);
					case BloodRules.COLUMNCAST_OP_RECOVERY -> TempBlock.hasRecoveryRecord(block);
					case BloodRules.COLUMNCAST_OP_OWNED -> changes.contains(layer);
					case BloodRules.COLUMNCAST_OP_UNCOVERED -> layer.isExposed();
					case BloodRules.COLUMNCAST_OP_BORROWED -> borrowed.get(block) == layer;
					case BloodRules.COLUMNCAST_OP_SETTLED -> EarthLayers.settledSource(block);
					default -> throw new IllegalStateException("Unknown pillar editable query");
				};
				op = COLUMN_EDITABLE[2 * op + (result ? 1 : 0)];
			}
			return op == -1;
		}

		private void revert() {
			if (display != null) {
				display.remove();
				display = null;
			}
			EarthLayers.rollback(changes);
		}
	}

	public EarthPillars(final Player player, final boolean fall) {
		super(player);
		var gate1009 = BloodGate.EarthPillars_EarthPillars_gate1.observe(bPlayer == null);
		if (gate1009.probe == 2) gate1009 = gate1009.observe(bPlayer.canBendIgnoreBinds(this));
		if (gate1009.accept()) return;
		castWorld = player.getWorld();
		center = player.getLocation();
		Location below = center.clone().subtract(0, 1, 0);
		if (!loaded(below) || !loaded(center)) return;
		support = below.getBlock();
		supportLayer = TempBlock.get(support);
		admitted = support.getBlockData();
		if (!supported()) return;
		double threshold = getConfig().getDouble("Abilities.Earth.EarthPillars.FallThreshold");
		if (!BloodRules.drill_fall(fall, fall ? player.getFallDistance() : 0, threshold)) return;
		moveTerrain = getConfig().getBoolean("Abilities.Earth.EarthPillars.MoveTerrain", BloodTuning.Read_Earth_EarthPillars_MoveTerrain);
		blockDisplays = getConfig().getBoolean("Abilities.Earth.EarthPillars.BlockDisplays", BloodTuning.Read_Earth_EarthPillars_BlockDisplays);
		var decision569 = BloodGate.EarthPillars_EarthPillars_decision1.observe(fall);
		if (decision569.probe == 2) decision569 = decision569.observe(moveTerrain);
		boolean impact = decision569.accept();
		double[] plan = new double[6];
		damaging = BloodRules.finallandscape_pillars(fall, moveTerrain, impact ? player.getFallDistance() : 0f, threshold,
				impact ? 0 : getConfig().getDouble("Abilities.Earth.EarthPillars.Radius"),
				getConfig().getDouble("Abilities.Earth.EarthPillars.Damage.Value"),
				getConfig().getDouble("Abilities.Earth.EarthPillars.Knockup"),
				!impact && getConfig().getBoolean("Abilities.Earth.EarthPillars.Damage.Enabled"), plan);
		radius = plan[0];
		damage = plan[1];
		knockup = plan[2];
		liftLimit = plan[5];
		if (!moveTerrain) center = support.getLocation().add(plan[3], plan[4], plan[3]);
		start(false);
		var effectGate173 = BloodGate.EarthPillars_EarthPillars_effect1.observe(isStarted());
		if (effectGate173.probe == 2) effectGate173 = effectGate173.observe(isRemoved());
		if (effectGate173.probe == 3) effectGate173 = effectGate173.observe(supported());
		if (effectGate173.accept()) remove();
	}

	private boolean activeCaster() {
		var policy = BloodGate.EarthPillars_activeCaster;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> player.isOnline();
		        case 3 -> player.isDead();
		        case 4 -> player.getWorld() == castWorld;
		        case 5 -> bPlayer == BendingPlayer.getBendingPlayer(player);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean dryCell(Block block) {
		Location at = block.getLocation();
		var decision570 = BloodGate.EarthPillars_dryCell_decision1.observe(activeCaster());
		if (decision570.probe == 2) decision570 = decision570.observe(at.getWorld() == castWorld);
		if (decision570.probe == 3) decision570 = decision570.observe(loaded(at));
		if (decision570.probe == 4) decision570 = decision570.observe(castWorld.getWorldBorder().isInside(at.clone().add(.5, .5, .5)));
		if (decision570.probe == 5) decision570 = decision570.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
		if (decision570.probe == 6) decision570 = decision570.observe(activeCaster());
		if (decision570.probe == 7) decision570 = decision570.observe(loaded(at));
		if (decision570.probe == 8) decision570 = decision570.observe(getMovedEarth().containsKey(block));
		if (decision570.probe == 9) decision570 = decision570.observe(getPreventEarthbendingBlocks().contains(block));
		if (decision570.probe == 10) decision570 = decision570.observe(block.getState() instanceof TileState);
		if (decision570.probe == 11) decision570 = decision570.observe(block.isLiquid());
		if (decision570.probe == 12) decision570 = decision570.observe(isWater(block.getBlockData()));
		return decision570.accept();
	}

	// Input, start listeners and the first progress tick can all observe different terrain.
	private boolean supported() {
		var gate1010 = BloodGate.EarthPillars_supported_gate1.observe(activeCaster());
		if (gate1010.probe == 2) gate1010 = gate1010.observe(loaded(center));
		if (gate1010.probe == 3) gate1010 = gate1010.observe(dryCell(support));
		if (gate1010.probe == 4) gate1010 = gate1010.observe(isEarthbendable(support));
		if (gate1010.accept()) return false;
		var decision571 = BloodGate.EarthPillars_supported_decision1.observe(dryCell(support.getRelative(BlockFace.UP)));
		if (decision571.probe == 2) decision571 = decision571.observe(sameSupport());
		return decision571.accept();
	}

	private boolean sameSupport() {
		var gate1011 = BloodGate.EarthPillars_sameSupport_gate1.observe(activeCaster());
		if (gate1011.probe == 2) gate1011 = gate1011.observe(loaded(center));
		if (gate1011.accept()) return false;
		Block above = support.getRelative(BlockFace.UP);
		int op = COLUMN_SUPPORT[0];
		while (op > 0) {
			boolean result = switch (op) {
				case BloodRules.COLUMNCAST_OP_OPEN -> EarthLayers.openSurface(this, above);
				case BloodRules.COLUMNCAST_OP_LIQUID -> above.isLiquid();
				case BloodRules.COLUMNCAST_OP_WATER -> isWater(above.getBlockData());
				case BloodRules.COLUMNCAST_OP_TEMPORARY -> TempBlock.isTempBlock(above);
				case BloodRules.COLUMNCAST_OP_PENDING -> TempBlock.hasRecoveryRecord(above);
				case BloodRules.COLUMNCAST_OP_LEASE -> supportLayer != null;
				case BloodRules.COLUMNCAST_OP_CHANGED -> TempBlock.isTempBlock(support);
				case BloodRules.COLUMNCAST_OP_RECORD -> TempBlock.hasRecoveryRecord(support);
				case BloodRules.COLUMNCAST_OP_MATCHES -> TempBlock.get(support) == supportLayer;
				case BloodRules.COLUMNCAST_OP_STABLE -> EarthLayers.settledSource(support);
				case BloodRules.COLUMNCAST_OP_ADMITTED -> admitted.equals(support.getBlockData());
				case BloodRules.COLUMNCAST_OP_INITIAL -> firstTime;
				case BloodRules.COLUMNCAST_OP_STANDING -> player.getLocation().getBlock().equals(above);
				default -> throw new IllegalStateException("Unknown pillar support query");
			};
			op = COLUMN_SUPPORT[2 * op + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private boolean atTargetFloor(LivingEntity target, Block floor) {
		Location feet = target.getLocation();
		double sampled = radius;
		var decision572 = BloodGate.EarthPillars_atTargetFloor_decision1.observe(activeCaster());
		if (decision572.probe == 2) decision572 = decision572.observe(feet.getWorld() == castWorld);
		if (decision572.probe == 3) decision572 = decision572.observe(loaded(feet));
		if (decision572.probe == 4) decision572 = decision572.observe(target.isOnGround());
		if (decision572.probe == 5) decision572 = decision572.observe(BloodRules.quake_target(sampled, moveTerrain, feet.distanceSquared(center)));
		if (decision572.probe == 6) decision572 = decision572.observe(feet.getBlock().getRelative(BlockFace.DOWN).equals(floor));
		return decision572.accept();
	}

	private boolean validTarget(LivingEntity target) {
		var gate1012 = BloodGate.EarthPillars_validTarget_gate1.observe(activeCaster());
		if (gate1012.probe == 2) gate1012 = gate1012.observe(target == player);
		if (gate1012.probe == 3) gate1012 = gate1012.observe(target.isValid());
		if (gate1012.probe == 4) gate1012 = gate1012.observe(target.isDead());
		if (gate1012.probe == 5) gate1012 = gate1012.observe(target.isInvulnerable());
		if (gate1012.probe == 6) gate1012 = gate1012.observe(target.hasMetadata("BendingImmunity"));
		if (gate1012.probe == 7) gate1012 = gate1012.observe(target.getWorld() != castWorld);
		if (gate1012.probe == 8) gate1012 = gate1012.observe(loaded(target.getLocation()));
		if (gate1012.probe == 9) gate1012 = gate1012.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
		if (gate1012.accept()) return false;
		if (target instanceof Player other) {
			int op = COLUMN_PLAYER[0];
			while (op > 0) {
				boolean result = switch (op) {
					case BloodRules.COLUMNCAST_OP_VISIBLE -> player.canSee(other);
					case BloodRules.COLUMNCAST_OP_CREATIVE -> other.getGameMode() == GameMode.CREATIVE;
					case BloodRules.COLUMNCAST_OP_SPECTATOR -> other.getGameMode() == GameMode.SPECTATOR;
					case BloodRules.COLUMNCAST_OP_PVP -> target.getWorld().getPVP();
					case BloodRules.COLUMNCAST_OP_IMMUNE -> Commands.invincible.contains(target.getName());
					default -> throw new IllegalStateException("Unknown pillar player query");
				};
				op = COLUMN_PLAYER[2 * op + (result ? 1 : 0)];
			}
			if (op != -1) return false;
		}
		var decision573 = BloodGate.EarthPillars_validTarget_decision1.observe(activeCaster());
		if (decision573.probe == 2) decision573 = decision573.observe(target.getWorld() == castWorld);
		if (decision573.probe == 3) decision573 = decision573.observe(BendingBoardManager.isTeammate(player, target));
		return decision573.accept();
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		int op = COLUMN_LOADED[0];
		while (op > 0) {
			boolean result = switch (op) {
				case BloodRules.COLUMNCAST_OP_WORLD -> world != null;
				case BloodRules.COLUMNCAST_OP_LOWER -> at.getBlockY() >= world.getMinHeight();
				case BloodRules.COLUMNCAST_OP_UPPER -> at.getBlockY() < world.getMaxHeight();
				case BloodRules.COLUMNCAST_OP_CHUNK -> world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
				default -> throw new IllegalStateException("Unknown pillar loaded query");
			};
			op = COLUMN_LOADED[2 * op + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private boolean canLift(final LivingEntity target, final double lift) {
		var decision574 = BloodGate.EarthPillars_canLift_decision1.observe(BloodRules.quake_lift(0, lift, 0, liftLimit));
		if (decision574.probe == 2) decision574 = decision574.observe(validTarget(target));
		if (decision574.probe == 3) decision574 = decision574.observe(target.isInsideVehicle());
		if (decision574.probe == 4) decision574 = decision574.observe(target.hasMetadata("BendingMovementImmunity"));
		if (decision574.probe == 5) decision574 = decision574.observe(MovementHandler.isStopped(target));
		if (decision574.accept()) return false;
		// Check the whole rider, including headroom and the far side of a chunk boundary.
		var box = target.getBoundingBox();
		int[] cells = new int[2 + 9 * 9 * 2];
		int end = BloodRules.quake_rider(lift, box.getMinX(), box.getMinY(), box.getMinZ(),
				box.getMaxX(), box.getMaxY(), box.getMaxZ(), castWorld.getMinHeight(), castWorld.getMaxHeight(), cells);
		if (end == 0) return false;
		for (int i = 2; i < end; i += 2) {
			int x = cells[i], z = cells[i + 1];
			if (!castWorld.isChunkLoaded(x >> 4, z >> 4)) return false;
			for (int y = cells[0]; y <= cells[1]; y++) {
				Block cell = castWorld.getBlockAt(x, y, z);
				var gate1013 = BloodGate.EarthPillars_canLift_gate1.observe(EarthLayers.clearAtFeet(this, cell, box.getMinY()));
				if (gate1013.probe == 2) gate1013 = gate1013.observe(castWorld.getWorldBorder().isInside(cell.getLocation().add(.5, .5, .5)));
				if (gate1013.probe == 3) gate1013 = gate1013.observe(GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation()));
				if (gate1013.accept()) return false;
			}
		}
		var decision575 = BloodGate.EarthPillars_canLift_decision2.observe(activeCaster());
		if (decision575.probe == 2) decision575 = decision575.observe(target.getWorld() == castWorld);
		if (decision575.probe == 3) decision575 = decision575.observe(target.getBoundingBox().equals(box));
		return decision575.accept();
	}

	public void affect(final LivingEntity target) {
		for (Pillar pillar : List.copyOf(pillars)) if (pillar.target == target) pillar.launch();
	}

	private boolean lift(LivingEntity target, double speed, Pillar pillar, Block destination) {
		if (!canLift(target, speed)) return false;
		Location from = target.getLocation();
		return GeneralMethods.trySetVelocity(this, target, new Vector(0, speed, 0), (affected, velocity) -> {
			int op = COLUMN_LIFT[0];
			while (op > 0) {
				boolean result = switch (op) {
					case BloodRules.COLUMNCAST_OP_IDENTITY -> affected == target;
					case BloodRules.COLUMNCAST_OP_VERTICAL -> BloodRules.quake_lift(velocity.getX(), velocity.getY(), velocity.getZ(), speed);
					case BloodRules.COLUMNCAST_OP_RIDER -> canLift(target, velocity.getY());
					case BloodRules.COLUMNCAST_OP_LAUNCH -> destination == null;
					case BloodRules.COLUMNCAST_OP_SUPPORTED -> supported();
					case BloodRules.COLUMNCAST_OP_PREPARED -> pillar.ready();
					case BloodRules.COLUMNCAST_OP_SOLID -> pillar.intact();
					case BloodRules.COLUMNCAST_OP_ALLOWED -> pillar.canEdit(destination);
					case BloodRules.COLUMNCAST_OP_CLEAR -> pillar.openFront(destination);
					case BloodRules.COLUMNCAST_OP_OVERLAP -> target.getBoundingBox().overlaps(BoundingBox.of(destination));
					case BloodRules.COLUMNCAST_OP_ACTIVE -> activeCaster();
					case BloodRules.COLUMNCAST_OP_SAMEWORLD -> target.getWorld() == castWorld;
					case BloodRules.COLUMNCAST_OP_CONTACT -> BloodRules.drill_contact(true, from.distanceSquared(target.getLocation()));
					default -> throw new IllegalStateException("Unknown pillar lift query");
				};
				op = COLUMN_LIFT[2 * op + (result ? 1 : 0)];
			}
			return op == -1;
		});
	}

	private static BlockData harden(BlockData source, int kind) {
		return switch (kind) {
			case 1 -> Material.SANDSTONE.createBlockData();
			case 2 -> Material.RED_SANDSTONE.createBlockData();
			case 3 -> Material.STONE.createBlockData();
			case 4 -> {
				String name = source.getMaterial().name();
				Material concrete = name.endsWith("_CONCRETE_POWDER") ? Material.getMaterial(name.replace("_POWDER", "")) : null;
				yield concrete != null ? concrete.createBlockData() : source;
			}
			default -> source;
		};
	}

	@Override
	public void progress() {
		var gate1014 = BloodGate.EarthPillars_progress_gate1.observe(progressing);
		if (gate1014.probe == 2) gate1014 = gate1014.observe(isStarted());
		if (gate1014.probe == 3) gate1014 = gate1014.observe(isRemoved());
		if (gate1014.accept()) return;
		progressing = true;
		try {
			advance();
		} finally {
			progressing = false;
		}
	}

	private boolean groundedCandidate(Entity entity) {
		int op = COLUMN_GROUNDED[0];
		while (op > 0) {
			boolean result = switch (op) {
				case BloodRules.COLUMNCAST_OP_LIVING -> entity instanceof LivingEntity;
				case BloodRules.COLUMNCAST_OP_GROUNDED -> ((LivingEntity) entity).isOnGround();
				case BloodRules.COLUMNCAST_OP_VALID -> validTarget((LivingEntity) entity);
				default -> throw new IllegalStateException("Unknown pillar grounded query");
			};
			op = COLUMN_GROUNDED[2 * op + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private boolean admittedColumns() {
		int op = COLUMN_ADMISSION[0];
		while (op > 0) {
			boolean result = switch (op) {
				case BloodRules.COLUMNCAST_OP_MINIMUM -> pillars.size() >= policy[1];
				case BloodRules.COLUMNCAST_OP_PERMITTED -> bPlayer.canBendIgnoreBinds(this);
				case BloodRules.COLUMNCAST_OP_BASE -> supported();
				default -> throw new IllegalStateException("Unknown pillar admission query");
			};
			op = COLUMN_ADMISSION[2 * op + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private void advance() {
		var decision576 = BloodGate.EarthPillars_advance_decision1.observe(activeCaster());
		if (decision576.probe == 2) decision576 = decision576.observe(castClock[2] != 0);
		if (decision576.probe == 3) decision576 = decision576.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean active = decision576.accept();
		int action = BloodRules.finallandscape_clock(0, active, pillars.size(), firstTime, moveTerrain, finishedAt,
				active ? getRunningTicks() : 0, castClock);
		if (action < 0) { remove(); return; }
		long now = castClock[0];
		if (action == 1) {
			double reach = supported() ? BloodRules.quake_area(radius, moveTerrain, limits) : -1;
			var decision577 = BloodGate.EarthPillars_advance_decision2.observe(reach < 0);
			if (decision577.probe == 2) decision577 = decision577.observe(BloodRules.drill_admission(moveTerrain, limits[0], policy) == 0);
			if (decision577.accept()) { remove(); return; }
			var columns = new java.util.HashSet<Block>();
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, center, reach)) {
				if (!groundedCandidate(entity)) continue;
				LivingEntity target = (LivingEntity) entity;
				Block floor = target.getLocation().getBlock().getRelative(BlockFace.DOWN);
				var gate1015 = BloodGate.EarthPillars_advance_gate1.observe(atTargetFloor(target, floor));
				if (gate1015.probe == 2) gate1015 = gate1015.observe(policy[0] != 0);
				if (gate1015.probe == 3) gate1015 = gate1015.observe(columns.contains(floor));
				if (gate1015.accept()) continue;
				Pillar pillar = new Pillar(floor, target);
				if (pillar.ready()) {
					pillars.add(pillar);
					columns.add(floor);
				}
				if (pillars.size() >= policy[2]) break;
			}
			// Bend and region hooks can change either end of the cast during candidate selection.
			if (!admittedColumns()) { remove(); return; }
			for (Pillar pillar : List.copyOf(pillars)) if (!pillar.ready()) pillars.remove(pillar);
			int count = pillars.size();
			var decision578 = BloodGate.EarthPillars_advance_decision3.observe(count >= policy[1]);
			if (decision578.probe == 2) decision578 = decision578.observe(sameSupport());
			if (decision578.probe == 3) decision578 = decision578.observe(bPlayer.isOnCooldown(this));
			if (decision578.probe == 4) decision578 = decision578.observe(Stamina.spend(this, false));
			boolean paid = decision578.accept();
			action = BloodRules.finallandscape_clock(1, paid, count, firstTime, moveTerrain, finishedAt, paid ? getRunningTicks() : 0, castClock);
			if (action < 0) { remove(); return; }
			released = castClock[1];
			firstTime = false;
			if (action == 2) {
				finishedAt = now;
				bPlayer.addCooldown(this);
				if (!supported()) { remove(); return; }
				castWorld.playSound(center, org.bukkit.Sound.BLOCK_STONE_BREAK, .8f, .7f);
				castWorld.spawnParticle(Particle.BLOCK, center, 12, .4, .4, .4, 0, admitted);
			}
			// A vetoed hit must never be followed by the physical pillar's displacement.
		}
		var gate1016 = BloodGate.EarthPillars_advance_gate2.observe(action == 2);
		if (gate1016.probe == 2) gate1016 = gate1016.observe(action == 3);
		if (gate1016.accept()) {
			for (Pillar pillar : List.copyOf(pillars)) {
				if (isRemoved()) return;
				pillar.launch();
			}
		}
		long duration = castClock[4] != 0
				? getConfig().getLong("Abilities.Earth.EarthPillars.Duration", BloodTuning.Read_Earth_EarthPillars_Duration) : 0;
		int phase = BloodRules.sand_columns(moveTerrain, now, finishedAt, nextStep, duration);
		if (phase < 0) { remove(); return; }
		if (phase == 0) return;
		if (phase == 1) {
			for (Pillar pillar : List.copyOf(pillars)) pillar.animate();
			finishColumns(now);
			return;
		}
		nextStep = BloodRules.sand_next_step(now, getConfig().getDouble("Abilities.Earth.RaiseEarth.Speed", BloodTuning.Read_Earth_RaiseEarth_Speed));
		for (Pillar pillar : List.copyOf(pillars)) {
			pillar.rise();
			if (isRemoved()) return;
		}
		finishColumns(now);
	}

	private void finishColumns(long now) {
		if (!pillars.stream().allMatch(pillar -> pillar.finished)) return;
		int action = BloodRules.finallandscape_clock(2, true, pillars.size(), firstTime, moveTerrain, finishedAt, 0, castClock);
		if (action < 0) remove();
		else {
			finishedAt = now;
			bPlayer.addCooldown(this);
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		while (!pillars.isEmpty()) pillars.removeLast().revert();
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthPillars.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthPillars.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return getConfig().getLong("Abilities.Earth.EarthPillars.Cooldown");
	}

	@Override
	public String getName() {
		return "EarthPillars";
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new EarthPillars(player, false);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Earth.EarthPillars.Combination"));
	}
}
