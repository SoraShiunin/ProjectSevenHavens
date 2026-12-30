package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ThermalPulse;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;

public class PhaseChange extends IceAbility {

	public enum PhaseChangeType {
		FREEZE, MELT, CUSTOM;

		@Override
		public String toString() {
			if (this == FREEZE) {
				return "Freeze";
			} else if (this == MELT) {
				return "Melt";
			} else if (this == CUSTOM) {
				return "Custom";
			}
			return "";
		}
	}

	private final List<PhaseChangeType> active_types = new ArrayList<>();
	private static Map<TempBlock, Player> PLAYER_BY_BLOCK = new HashMap<>();
	private static List<Block> BLOCKS = new ArrayList<>();
	private final CopyOnWriteArrayList<TempBlock> blocks = new CopyOnWriteArrayList<>();
	private final World castWorld;
	private int leaseTicks;
	private long frontierBatch;
	private record FrozenCell(WaterSourceVolume.Selection selection, double distanceSquared) {}
	private final java.util.ArrayDeque<FrozenCell> freezing = new java.util.ArrayDeque<>();
	private boolean freezeCommitted;
	private Location freezeTarget;
	private ThermalPulse frost, thaw;
	private long freezeStarted;

	@Attribute(Attribute.SELECT_RANGE)
	private double sourceRange = 7;

	// Freeze Variables.
	@Attribute("Freeze" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long freezeCooldown = 500;
	@Attribute("Freeze" + Attribute.RADIUS) @DayNightFactor
	private double freezeRadius = 3;
	@Attribute("FreezeDepth") @DayNightFactor
	private int depth = 1;
	@Attribute("Control" + Attribute.RADIUS) @DayNightFactor
	private double controlRadius = 25;

	// Melt Variables.
	private final java.util.ArrayDeque<Block> meltShell = new java.util.ArrayDeque<>();
	private Location meltLoc;
	private final java.util.Map<Block, TempBlock> ownedMelt = new java.util.HashMap<>();
	@Attribute("Melt" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long meltCooldown = 7000;
	private int meltRadius;
	@Attribute("Melt" + Attribute.RADIUS) @DayNightFactor
	private double meltMaxRadius = 7;
	@Attribute("Melt" + Attribute.SPEED) @DayNightFactor
	private double meltSpeed = 8;
	private final long[] cadence = {19, -1};
	private double meltTicks = 0;
	private boolean meltChanged;
	private boolean allowMeltFlow;
	private final CopyOnWriteArrayList<Block> melted_blocks = new CopyOnWriteArrayList<>();

	private static final int MAX_CELLS = BloodTuning.Constant_PhaseChange_MAX_CELLS;
	private static final java.util.Set<java.util.UUID> OPENING = new java.util.HashSet<>();
	private boolean committed;
	private boolean paying;
	private boolean updating;
	private boolean closing;

	public PhaseChange(final Player player, final PhaseChangeType type) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();
		var gate2886 = BloodGate.PhaseChange_PhaseChange_gate1.observe(bPlayer == null);
		if (gate2886.probe == 2) gate2886 = gate2886.observe(type == null);
		if (gate2886.probe == 3) gate2886 = gate2886.observe(isCooling(type));
		if (gate2886.probe == 4) gate2886 = gate2886.observe(hasAbility(player, PhaseChange.class));
		if (gate2886.accept()) return;
		int[] session = new int[1];
		int admission = BloodRules.hoarfrost_admit(getAbilities(PhaseChange.class).size(), OPENING.size(),
				type == PhaseChangeType.CUSTOM, session);
		var gate2887 = BloodGate.PhaseChange_PhaseChange_gate2.observe(admission == 0);
		if (gate2887.probe == 2) gate2887 = gate2887.observe(OPENING.add(player.getUniqueId()));
		if (gate2887.accept()) return;
		leaseTicks = session[0];
		try {
			var gate2888 = BloodGate.PhaseChange_PhaseChange_gate3.observe(admission == 1);
			if (gate2888.probe == 2) gate2888 = gate2888.observe(bPlayer.canBend(this));
			if (gate2888.accept()) return;
			// Cache both lanes before CoreAbility applies day/night and other attribute modifiers.
			setFields(PhaseChangeType.CUSTOM);
			start(false);
		} finally {
			OPENING.remove(player.getUniqueId());
		}
		var gate2889 = BloodGate.PhaseChange_PhaseChange_gate4.observe(isStarted());
		if (gate2889.probe == 2) gate2889 = gate2889.observe(isRemoved());
		if (gate2889.accept()) {
			startNewType(type);
			closeIfIdle();
		}
	}

	private boolean isCooling(PhaseChangeType type) {
		var policy = BloodGate.PhaseChange_isCooling;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> type == PhaseChangeType.FREEZE;
		        case 2 -> bPlayer.isOnCooldown("PhaseChangeFreeze");
		        case 3 -> type == PhaseChangeType.MELT;
		        case 4 -> bPlayer.isOnCooldown("PhaseChangeMelt");
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean live() {
		var policy = BloodGate.PhaseChange_live;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isStarted();
		        case 2 -> isRemoved();
		        case 3 -> closing;
		        case 4 -> player.isOnline();
		        case 5 -> player.isDead();
		        case 6 -> player.getWorld() == castWorld;
		        case 7 -> getRunningTicks() <= leaseTicks;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** One activation per live terrain session. Only a validated edit may trigger it. */
	private boolean commitEdit() {
		int lease = BloodRules.sleet_lease(paying, committed, live());
		if (lease != 1) return lease == 2;
		paying = true;
		try {
			var gate2890 = BloodGate.PhaseChange_commitEdit_gate1.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
			if (gate2890.probe == 2) gate2890 = gate2890.observe(live());
			if (gate2890.accept()) return false;
			committed = Stamina.spend(this, false);
			if (!committed) remove();
			var decision1368 = BloodGate.PhaseChange_commitEdit_decision1.observe(committed);
			if (decision1368.probe == 2) decision1368 = decision1368.observe(live());
			return decision1368.accept();
		} finally {
			paying = false;
		}
	}

	@Override
	public boolean consumesSustainedStamina() { return BloodGate.PhaseChange_consumesSustainedStamina.observe(committed).accept(); }

	private void closeIfIdle() {
		int action = BloodRules.winter_idle(closing || updating || isRemoved(), frost != null, !freezing.isEmpty(),
				!blocks.isEmpty(), !ownedMelt.isEmpty(), active_types.size(), active_types.contains(PhaseChangeType.FREEZE));
		if ((action & 1) != 0) active_types.remove(PhaseChangeType.FREEZE);
		if ((action & 2) != 0) remove();
	}

	private void retireFrozen(TempBlock layer) {
		blocks.remove(layer);
		PLAYER_BY_BLOCK.remove(layer);
		BLOCKS.remove(layer.getBlock());
		WaterSourceVolume.releaseLayer(layer);
	}

	private void prune() {
		for (TempBlock layer : blocks) {
			var at = layer.getLocation();
			var effectGate542 = BloodGate.PhaseChange_prune_effect1.observe(layer.isReverted());
			if (effectGate542.probe == 2) effectGate542 = effectGate542.observe(layer.forgetIfExternallyChanged());
			if (effectGate542.probe == 3) effectGate542 = effectGate542.observe(at.getWorld() != castWorld);
			if (effectGate542.probe == 4) effectGate542 = effectGate542.observe(BloodRules.hoarfrost_control(at.add(.5, .5, .5).distanceSquared(player.getLocation()), controlRadius, true));
			if (effectGate542.accept()) retireFrozen(layer);
		}
		ownedMelt.entrySet().removeIf(entry -> {
			var layer = entry.getValue();
			var gate2891 = BloodGate.PhaseChange_prune_gate1.observe(layer.isReverted());
			if (gate2891.probe == 2) gate2891 = gate2891.observe(layer.forgetIfExternallyChanged());
			if (gate2891.accept()) return false;
			melted_blocks.remove(entry.getKey());
			return true;
		});
	}

	@Override
	public void progress() {
		var gate2892 = BloodGate.PhaseChange_progress_gate1.observe(updating);
		if (gate2892.probe == 2) gate2892 = gate2892.observe(closing);
		if (gate2892.probe == 3) gate2892 = gate2892.observe(isRemoved());
		if (gate2892.accept()) return;
		var gate2893 = BloodGate.PhaseChange_progress_gate2.observe(live());
		if (gate2893.probe == 2) gate2893 = gate2893.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2893.accept() || !live()) { remove(); return; }
		prune();
		int[] next = new int[3];
		int stage = 0;
		while (true) {
			var decision1369 = BloodGate.PhaseChange_progress_decision1.observe(stage == 6);
			if (decision1369.probe == 2) decision1369 = decision1369.observe(player.isSneaking());
			if (decision1369.probe == 3) decision1369 = decision1369.observe(bPlayer.canBend(this));
			boolean held = decision1369.accept();
			int step = BloodRules.hoarfrost_tick(stage, frost != null, !freezing.isEmpty(),
					active_types.contains(PhaseChangeType.MELT), held, thaw != null, meltRadius, meltMaxRadius, next);
			stage = next[1];
			if (step == 6) continue;
			var gate2894 = BloodGate.PhaseChange_progress_gate3.observe(step == 1);
			if (gate2894.probe == 2) gate2894 = gate2894.observe(step == 2);
			if (gate2894.accept()) {
				updating = true;
				try {
					if (step == 1) advanceFrost();
					else freezeStep();
				} finally {
					updating = false;
				}
				if (!live()) return;
				continue;
			}
			if (step == 3) finishMelt();
			var gate2895 = BloodGate.PhaseChange_progress_gate4.observe(step == 4);
			if (gate2895.probe == 2) gate2895 = gate2895.observe(step == 5);
			if (gate2895.accept()) {
				meltRadius = next[0];
				if (step == 5) thaw = new ThermalPulse(this, sourceRange);
				var result = thaw.advance(this, ElementalPart.THAW, this::commitEdit);
				var gate2896 = BloodGate.PhaseChange_progress_gate5.observe(live());
				if (gate2896.probe == 2) gate2896 = gate2896.observe(thaw == null);
				if (gate2896.accept()) return;
				int reaction = pulseAction(result, next);
				meltChanged = next[0] != 0;
				if (reaction == 3) {
					Block aimed = thaw.surface();
					var effectGate543 = BloodGate.PhaseChange_progress_effect1.observe(loadedMeltCell(aimed));
					if (effectGate543.probe == 2) effectGate543 = effectGate543.observe(isIce(aimed));
					if (effectGate543.probe == 3) effectGate543 = effectGate543.observe(isSnow(aimed));
					if (effectGate543.accept()) resetMeltLocation(aimed.getLocation());
				}
				if (next[1] != 0) thaw = null;
				if (meltLoc != null) meltArea(meltLoc, meltRadius);
			}
			break;
		}
		closeIfIdle();
	}

	public void startNewType(final PhaseChangeType type) {
		var gate2897 = BloodGate.PhaseChange_startNewType_gate1.observe(type == null);
		if (gate2897.probe == 2) gate2897 = gate2897.observe(updating);
		if (gate2897.probe == 3) gate2897 = gate2897.observe(paying);
		if (gate2897.probe == 4) gate2897 = gate2897.observe(closing);
		if (gate2897.probe == 5) gate2897 = gate2897.observe(isStarted());
		if (gate2897.probe == 6) gate2897 = gate2897.observe(isRemoved());
		if (gate2897.probe == 7) gate2897 = gate2897.observe(isCooling(type));
		if (gate2897.accept()) return;
		if (!live()) { remove(); return; }
		if (committed) {
			// A timer or foreign edit can retire the last lease between the scheduler and this input.
			prune();
			closeIfIdle();
			if (isRemoved()) {
				new PhaseChange(player, type);
				return;
			}
		}
		updating = true;
		try {
			var gate2898 = BloodGate.PhaseChange_startNewType_gate2.observe(type != PhaseChangeType.CUSTOM);
			if (gate2898.probe == 2) gate2898 = gate2898.observe(bPlayer.canBend(this));
			if (gate2898.probe == 3) gate2898 = gate2898.observe(live());
			if (gate2898.accept()) return;
			if (isCooling(type)) return;
			boolean freeze = type == PhaseChangeType.FREEZE;
			int lane = BloodRules.sleet_begin(freeze, type == PhaseChangeType.MELT, active_types.contains(type),
					!freeze || Reaction.COLD_FREEZES_WATER.enabled(), frost != null, !freezing.isEmpty());
			if (lane == 0) return;
			if (lane == 1) {
				if (ContactFields.aim(this, 0, ElementalPart.FROST, this::commitEdit)) {
					bPlayer.addCooldown("PhaseChangeFreeze", freezeCooldown);
					playIcebendingSound(player.getLocation());
					return;
				}
				frost = new ThermalPulse(this, sourceRange);
			} else {
				active_types.add(type);
				if (lane == 2) {
					meltChanged = ContactFields.aim(this, 0, ElementalPart.THAW, this::commitEdit);
					thaw = new ThermalPulse(this, sourceRange);
					changeThawLane(1, null);
				}
			}
		} finally {
			updating = false;
			closeIfIdle();
		}
	}

	/** Configuration only. No terrain changes or activation during setup. */
	public void setFields(final PhaseChangeType type) {
		this.sourceRange = getConfig().getDouble("Abilities.Water.PhaseChange.Range", BloodTuning.Read_Water_PhaseChange_Range);
		if (type != PhaseChangeType.MELT) {
			this.depth = getConfig().getInt("Abilities.Water.PhaseChange.Freeze.Depth");
			this.controlRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Freeze.ControlRadius");
			this.freezeCooldown = getConfig().getLong("Abilities.Water.PhaseChange.Freeze.Cooldown");
			this.freezeRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Freeze.Radius");
		}
		if (type != PhaseChangeType.FREEZE) {
			this.meltCooldown = getConfig().getLong("Abilities.Water.PhaseChange.Melt.Cooldown");
			this.meltSpeed = getConfig().getDouble("Abilities.Water.PhaseChange.Melt.Speed");
			this.meltMaxRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Melt.Radius");
			this.allowMeltFlow = getConfig().getBoolean("Abilities.Water.PhaseChange.Melt.AllowFlow");
		}
	}

	private int pulseAction(ThermalPulse.Result result, int[] next) {
		return BloodRules.hoarfrost_pulse(result == ThermalPulse.Result.MOVING, result == ThermalPulse.Result.CONTACT,
				result == ThermalPulse.Result.SURFACE, meltChanged, next);
	}

	private void advanceFrost() {
		var gate2899 = BloodGate.PhaseChange_advanceFrost_gate1.observe(isCooling(PhaseChangeType.FREEZE));
		if (gate2899.probe == 2) gate2899 = gate2899.observe(Reaction.COLD_FREEZES_WATER.enabled());
		if (gate2899.accept()) { frost = null; return; }
		ThermalPulse pulse = frost;
		var result = pulse.advance(this, ElementalPart.FROST, this::commitEdit);
		int route = BloodRules.icefloor_frost(result == ThermalPulse.Result.MOVING,
				result == ThermalPulse.Result.CONTACT, result == ThermalPulse.Result.SURFACE,
				meltChanged, new int[3]);
		Block aimed = null;
		for (; route != 0; route >>>= 4) {
			switch (route & 15) {
				case BloodRules.ICEFLOOR_OP_CLEAR -> frost = null;
				case BloodRules.ICEFLOOR_OP_LIVE -> { if (!live()) return; }
				case BloodRules.ICEFLOOR_OP_SURFACE -> {
					aimed = pulse.surface();
					if (!loadedMeltCell(aimed)) return;
					TempBlock held = TempBlock.get(aimed);
					var gate2900 = BloodGate.PhaseChange_advanceFrost_gate2.observe(held == null);
					if (gate2900.probe == 2) gate2900 = gate2900.observe(held.surface() != ElementalPart.HELD_WATER);
					if (gate2900.accept()) {
						freezeArea(aimed.getLocation());
						return;
					}
				}
				case BloodRules.ICEFLOOR_OP_FREEZE -> {
					var gate2901 = BloodGate.PhaseChange_advanceFrost_gate3.observe(editable(aimed));
					if (gate2901.probe == 2) gate2901 = gate2901.observe(TerrainReactions.freezeHeld(this, aimed, this::commitEdit));
					if (gate2901.accept()) return;
				}
				case BloodRules.ICEFLOOR_OP_COOL -> bPlayer.addCooldown("PhaseChangeFreeze", freezeCooldown);
				case BloodRules.ICEFLOOR_OP_CUE -> { if (live()) playIcebendingSound(pulse.head()); }
			}
		}
	}

	public void resetMeltLocation(final Location loc) {
		changeThawLane(0, loc);
	}

	// Start and release affect the clock. A change of aim only resets the shell.
	private void changeThawLane(int event, Location loc) {
		var decision1370 = BloodGate.PhaseChange_changeThawLane_decision1.observe(event == 0);
		if (decision1370.probe == 2) decision1370 = decision1370.observe(meltLoc != null);
		boolean marked = decision1370.accept();
		var decision1371 = BloodGate.PhaseChange_changeThawLane_decision2.observe(marked);
		if (decision1371.probe == 2) decision1371 = decision1371.observe(meltLoc.getWorld().equals(loc.getWorld()));
		boolean sameWorld = decision1371.accept();
		double square = sameWorld ? meltLoc.distanceSquared(loc) : 0;
		int[] plan = new int[3];
		int action = BloodRules.hoarfrost_lane(event, marked, sameWorld, square, meltChanged, plan);
		var gate2902 = BloodGate.PhaseChange_changeThawLane_gate1.observe(action == 0);
		if (gate2902.probe == 2) gate2902 = gate2902.observe(action == 2);
		if (gate2902.probe == 3) gate2902 = gate2902.observe(loc.equals(meltLoc));
		if (gate2902.accept()) return;
		if (action == 1) { meltLoc = loc; return; }
		if (action >= 3) {
			meltChanged = plan[0] != 0;
			meltTicks = plan[1];
		}
		meltLoc = loc;
		meltShell.clear();
		meltRadius = plan[2];
		if (action == 4) bPlayer.addCooldown("PhaseChangeMelt", meltCooldown);
	}

	private static final BlockFace[] AXES = {BlockFace.SELF, BlockFace.EAST, BlockFace.UP, BlockFace.SOUTH,
			BlockFace.WEST, BlockFace.DOWN, BlockFace.NORTH};

	public ArrayList<BlockFace> getBlockFacesTowardsPlayer(final Location center) {
		final ArrayList<BlockFace> faces = new ArrayList<>();
		final Location eye = player.getEyeLocation();
		double[] origin = {center.getX(), center.getY(), center.getZ()};
		int[] axes = new int[3];
		int count = BloodRules.hoarfrost_faces(eye.getX(), eye.getY(), eye.getZ(), origin, axes);
		for (int i = 0; i < count; i++) faces.add(AXES[axes[i]]);
		return faces;
	}

	// Only the relative geometry is immutable. Always read the current block states.
	private static final java.util.concurrent.ConcurrentMap<Integer, int[]> PHASE_OFFSETS =
			new java.util.concurrent.ConcurrentHashMap<>();

	private static int[] phaseOffsets(int radius, boolean thaw) {
		return PHASE_OFFSETS.computeIfAbsent(thaw ? -radius : radius, key -> {
			int[] offsets = new int[24 * radius * radius * radius];
			int end = BloodRules.frost_phase_cells(radius, thaw, offsets);
			return java.util.Arrays.copyOf(offsets, end);
		});
	}

	private boolean freezeSource(Block cell) {
		var check = BloodGate.PhaseChange_freezeSource.observe(loadedMeltCell(cell));
		if (check.probe == 2) check = check.observe(cell.getType() == Material.WATER);
		if (check.probe == 3) check = check.observe(cell.getType() == Material.BUBBLE_COLUMN);
		if (check.probe == 4) {
			TempBlock layer = TempBlock.get(cell);
			check = check.observe(layer != null);
			if (check.probe == 5) check = check.observe(layer.isExposedThaw());
		}
		return check.accept();
	}

	public ArrayList<Block> getBlocksToFreeze(final Location center, final double radius) {
		final ArrayList<Block> blocks = new ArrayList<>();
		int[] probes = new int[78];
		int r = BloodRules.hoarfrost_survey((int) radius, this.depth, probes);
		Block aimed = center.getBlock();
		Block base = aimed.getRelative(0, probes[0], 0);
		int[] offsets = phaseOffsets(r, false);
		for (int iCell = 0; iCell < offsets.length; iCell += 3) {
			Block cell = base.getRelative(offsets[iCell], offsets[iCell + 1], offsets[iCell + 2]);
			if (!freezeSource(cell)) continue;
			boolean exposed = cell.equals(aimed);
			int cursor = probes[40];
			while (!exposed && cursor >= 0) {
				Block neighbor = cell.getRelative(probes[cursor], probes[cursor + 1], probes[cursor + 2]);
				boolean transparent = false;
				if (loadedMeltCell(neighbor)) {
					if (neighbor.getType().isAir()) { exposed = true; break; }
					var decision1372 = BloodGate.PhaseChange_getBlocksToFreeze_decision1.observe(isWater(neighbor));
					if (decision1372.probe == 2) decision1372 = decision1372.observe(neighbor.getType() == Material.BUBBLE_COLUMN);
					if (decision1372.probe == 3) decision1372 = decision1372.observe(PLAYER_BY_BLOCK.get(TempBlock.get(neighbor)) == player);
					transparent = decision1372.accept();
				}
				cursor = probes[cursor + (transparent ? 41 : 40)];
			}
			if (exposed) blocks.add(cell);
		}
		for (int layer = 0; layer < probes[1]; layer++) {
			Block priority = aimed.getRelative(0, probes[38 + layer], 0);
			if (blocks.remove(priority)) blocks.addFirst(priority);
		}
		return blocks;
	}

	public void freezeArea(final Location center, final double radius, final PhaseChangeType type) {
		var gate2904 = BloodGate.PhaseChange_freezeArea_gate1.observe(live());
		if (gate2904.probe == 2) gate2904 = gate2904.observe(center == null);
		if (gate2904.probe == 3) gate2904 = gate2904.observe(!center.isWorldLoaded() || center.getWorld() != castWorld);
		if (gate2904.probe == 4) gate2904 = gate2904.observe(loadedMeltCell(center.getBlock()));
		if (gate2904.probe == 5) gate2904 = gate2904.observe(type == PhaseChangeType.FREEZE);
		if (gate2904.probe == 6) gate2904 = gate2904.observe(isCooling(type));
		if (gate2904.accept()) return;
		int[] state = new int[1];
		int mode = BloodRules.hoarfrost_area(type == PhaseChangeType.FREEZE, !freezing.isEmpty(), state);
		if (mode == 0) return;
		if (mode == 1) {
			for (Block cell : getBlocksToFreeze(center, radius)) {
				var gate2905 = BloodGate.PhaseChange_freezeArea_gate2.observe(live());
				if (gate2905.probe == 2) gate2905 = gate2905.observe(blocks.size() >= MAX_CELLS);
				if (gate2905.accept()) break;
				freezeCell(cell);
			}
			return;
		}
		freezeCommitted = state[0] != 0;
		freezeTarget = center.getBlock().getLocation().add(.5, .5, .5);
		freezeStarted = getCurrentTick();
		var cells = getBlocksToFreeze(center, radius);
		double[] coordinates = new double[cells.size() * 3];
		int[] order = new int[cells.size() * 2];
		int p = 0;
		for (Block cell : cells) {
			coordinates[p++] = cell.getX();
			coordinates[p++] = cell.getY();
			coordinates[p++] = cell.getZ();
		}
		double[] distances = new double[cells.size()];
		int count = BloodRules.hoarfrost_order(freezeTarget.getX(), freezeTarget.getY(), freezeTarget.getZ(),
				MAX_CELLS, blocks.size(), coordinates, order, distances);
		for (int i = 0; i < count; i++) {
			var selected = WaterSourceVolume.Selection.capture(cells.get(order[i]));
			freezing.addLast(new FrozenCell(selected, distances[i]));
		}
		freezeStep();
	}

	private void freezeStep() {
		double[] reach = new double[2];
		// Each snapshot is valid until a nested step consumes the queue.
		double[] distances = new double[128];
		boolean first = true;
		int inspected = 0;
		do {
			long batch = ++frontierBatch;
			int available = 0;
			for (FrozenCell entry : freezing) {
				distances[available++] = entry.distanceSquared();
				if (available == distances.length) break;
			}
			int count = BloodRules.hoarfrost_front(getCurrentTick(), freezeStarted, first, inspected, cadence,
					distances, available, reach);
			inspected = 0;
			while (inspected < count && frontierBatch == batch) {
				var gate2906 = BloodGate.PhaseChange_freezeStep_gate1.observe(freezing.isEmpty());
				if (gate2906.probe == 2) gate2906 = gate2906.observe(live());
				if (gate2906.accept()) return;
				inspected++;
				var expected = freezing.removeFirst().selection();
				freezeCell(expected, true);
			}
			var gate2907 = BloodGate.PhaseChange_freezeStep_gate2.observe(count == 0);
			if (gate2907.probe == 2) gate2907 = gate2907.observe(frontierBatch == batch);
			if (gate2907.probe == 3) gate2907 = gate2907.observe(count < available);
			if (gate2907.accept()) return;
			first = false;
		} while (reach[1] > inspected && !freezing.isEmpty());
	}

	public void freezeArea(final Location center, final double radius) {
		this.freezeArea(center, radius, PhaseChangeType.FREEZE);
	}

	public void freezeArea(final Location center, final PhaseChangeType type) {
		this.freezeArea(center, this.freezeRadius, type);
	}

	public void freezeArea(final Location center) {
		this.freezeArea(center, this.freezeRadius);
	}

	public void freeze(final Block b) {
		freezeCell(b);
	}

	private boolean editable(Block cell) {
		var decision1373 = BloodGate.PhaseChange_editable_decision1.observe(live());
		if (decision1373.probe == 2) decision1373 = decision1373.observe(loadedMeltCell(cell));
		if (decision1373.probe == 3) decision1373 = decision1373.observe(withinControl(cell));
		if (decision1373.probe == 4) decision1373 = decision1373.observe(RegionProtection.isRegionProtected(player, cell.getLocation(), this));
		// Protection hooks can synchronously cancel the cast, teleport the caster or unload a chunk.
		return decision1373.accept() && live() && loadedMeltCell(cell) && withinControl(cell);
	}

	private boolean withinControl(Block cell) {
		return BloodRules.hoarfrost_control(cell.getLocation().add(.5, .5, .5).distanceSquared(player.getLocation()),
				controlRadius, false);
	}

	private boolean freezeCell(Block b) {
		return loadedMeltCell(b) && freezeCell(WaterSourceVolume.Selection.capture(b), false);
	}

	private boolean canFreeze(WaterSourceVolume.Selection expected) {
		Block b = expected.source();
		return Reaction.COLD_FREEZES_WATER.enabled() && blocks.size() < MAX_CELLS && editable(b)
				&& live() && freezeSource(b) && expected.matches(b)
				&& b.getWorld().getNearbyEntities(b.getLocation().add(.5, .5, .5), .5, .5, .5,
						entity -> entity instanceof org.bukkit.entity.LivingEntity && !entity.isDead()).isEmpty();
	}

	private boolean freezeCell(WaterSourceVolume.Selection expected, boolean frontier) {
		boolean firstPayment = !committed;
		if (!canFreeze(expected) || !commitEdit() || (firstPayment && !canFreeze(expected))) return false;
		// Cover the exact thaw without changing its expiry or access to the original terrain.
		Block b = expected.source();
		TempBlock layer = new TempBlock(b, Material.ICE.createBlockData(), this).setCanSuffocate(false)
		    .surface(ElementalPart.ICE, PhaseChange::thaw);
		var decision1374 = BloodGate.PhaseChange_freezeCell_decision1.observe(live());
		if (decision1374.probe == 2) decision1374 = decision1374.observe(layer.isExposed());
		boolean exposed = decision1374.accept();
		int publish = BloodRules.hoarfrost_frozen(exposed, exposed && active_types.contains(PhaseChangeType.FREEZE),
				frontier, freezeCommitted);
		if (publish < 0) {
			WaterSourceVolume.releaseLayer(layer);
			return false;
		}
		if ((publish & 1) != 0) active_types.add(PhaseChangeType.FREEZE);
		blocks.add(layer);
		PLAYER_BY_BLOCK.put(layer, player);
		BLOCKS.add(b);
		if ((publish & 2) != 0) {
			freezeCommitted = true;
			bPlayer.addCooldown("PhaseChangeFreeze", freezeCooldown);
			var effectGate544 = BloodGate.PhaseChange_freezeCell_effect1.observe(live());
			if (effectGate544.probe == 2) effectGate544 = effectGate544.observe(freezeTarget.isWorldLoaded() && loadedMeltCell(freezeTarget.getBlock()));
			if (effectGate544.accept()) playIcebendingSound(freezeTarget);
		}
		return true;
	}

	public static void releaseMelt(final Player player) {
		final PhaseChange phase = getAbility(player, PhaseChange.class);
		if (phase != null) phase.finishMelt();
	}

	public static void worldChanged(final Player player) {
		final PhaseChange phase = getAbility(player, PhaseChange.class);
		if (phase != null && phase.castWorld != player.getWorld()) phase.remove();
	}

	private void finishMelt() {
		if (!active_types.remove(PhaseChangeType.MELT)) return;
		thaw = null;
		changeThawLane(2, null);
		closeIfIdle();
	}

	private boolean loadedMeltCell(final Block block) {
		var policy = BloodGate.PhaseChange_loadedMeltCell;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block != null;
		        case 2 -> this.castWorld != null;
		        case 3 -> block.getWorld() == this.castWorld;
		        case 4 -> this.player.getWorld() == this.castWorld;
		        case 5 -> block.getY() >= this.castWorld.getMinHeight();
		        case 6 -> block.getY() < this.castWorld.getMaxHeight();
		        case 7 -> this.castWorld.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public void meltArea(final Location center, final int radius) {
		var gate2908 = BloodGate.PhaseChange_meltArea_gate1.observe(live());
		if (gate2908.probe == 2) gate2908 = gate2908.observe(center == null);
		if (gate2908.probe == 3) gate2908 = gate2908.observe(!center.isWorldLoaded() || center.getWorld() != this.castWorld);
		if (gate2908.probe == 4) gate2908 = gate2908.observe(this.loadedMeltCell(center.getBlock()));
		if (gate2908.accept()) return;
		double[] budget = new double[5];
		int r = BloodRules.hoarfrost_shell(radius, meltMaxRadius, meltSpeed, meltTicks,
				meltShell.isEmpty(), meltChanged, budget);
		if (budget[4] != 0) {
			var cells = new ArrayList<Block>();
			int[] offsets = phaseOffsets(r, true);
			for (int i = 0; i < offsets.length; i += 3) {
				cells.add(center.getBlock().getRelative(offsets[i], offsets[i + 1], offsets[i + 2]));
			}
			java.util.Collections.shuffle(cells);
			meltShell.addAll(cells);
		}
		meltTicks = budget[0];
		for (int inspected = 0; live() && inspected < (int) budget[3] && !meltShell.isEmpty(); inspected++) {
			Block cell = meltShell.removeFirst();
			var gate2909 = BloodGate.PhaseChange_meltArea_gate2.observe(this.loadedMeltCell(cell));
			if (gate2909.probe == 2) gate2909 = gate2909.observe(isIce(cell));
			if (gate2909.probe == 3) gate2909 = gate2909.observe(isSnow(cell));
			if (gate2909.accept()) continue;
			final TempBlock beforeLayer = TempBlock.get(cell);
			final var beforeData = cell.getBlockData();
			melt(cell);
			if (!live() || !loadedMeltCell(cell)) return;
			var decision1375 = BloodGate.PhaseChange_meltArea_decision1.observe(TempBlock.get(cell) != beforeLayer);
			if (decision1375.probe == 2) decision1375 = decision1375.observe(beforeData.equals(cell.getBlockData()));
			boolean edited = decision1375.accept();
			// An edit hook can alter credit without replacing the inspected block.
			var liveBranch743 = BloodGate.PhaseChange_meltArea_branch1.observe(edited);
			if (liveBranch743.probe == 2) liveBranch743 = liveBranch743.observe(meltTicks == budget[0]);
			if (liveBranch743.accept()) continue;
			boolean more = BloodRules.sleet_shell(r, meltMaxRadius, meltTicks, active_types.contains(PhaseChangeType.MELT),
					meltChanged, edited, meltShell.isEmpty(), budget);
			meltTicks = budget[0];
			meltChanged = budget[1] != 0;
			if (!more) break;
		}
		if (meltShell.isEmpty()) {
			BloodRules.sleet_shell(r, meltMaxRadius, meltTicks, false, meltChanged, false, true, budget);
			meltRadius = (int) budget[2];
		}
	}

	public void meltArea(final Location center) {
		this.meltArea(center, this.meltRadius);
	}

	public void melt(final Block b) {
		if (!Reaction.HEAT_THAWS_ICE.enabled()) return;
		var gate2910 = BloodGate.PhaseChange_melt_gate1.observe(editable(b));
		if (gate2910.probe == 2) gate2910 = gate2910.observe(isIce(b));
		if (gate2910.probe == 3) gate2910 = gate2910.observe(isSnow(b));
		if (gate2910.probe == 4) gate2910 = gate2910.observe(b.getType() == Material.POWDER_SNOW_CAULDRON);
		if (gate2910.probe == 5) gate2910 = gate2910.observe(b.getState() instanceof org.bukkit.block.TileState);
		if (gate2910.accept()) return;
		TempBlock existing = TempBlock.get(b);
		var liveBranch744 = BloodGate.PhaseChange_melt_branch1.observe(existing != null);
		if (liveBranch744.probe == 2) liveBranch744 = liveBranch744.observe(existing.isExposed());
		if (liveBranch744.accept()) return;
		var liveBranch745 = BloodGate.PhaseChange_melt_branch2.observe(existing != null);
		if (liveBranch745.probe == 2) liveBranch745 = liveBranch745.observe(existing != ownedMelt.get(b));
		if (liveBranch745.accept()) {
			var liveBranch746 = BloodGate.PhaseChange_melt_branch3.observe(existing.surface().matter() == ElementalPart.Matter.ICE);
			if (liveBranch746.probe == 2) liveBranch746 = liveBranch746.observe(TerrainReactions.canChange(player, existing));
			if (liveBranch746.probe == 3) liveBranch746 = liveBranch746.observe(commitEdit());
			if (liveBranch746.probe == 4) liveBranch746 = liveBranch746.observe(editable(b));
			if (liveBranch746.probe == 5) liveBranch746 = liveBranch746.observe(TerrainReactions.canChange(player, existing));
			if (liveBranch746.accept()) TerrainReactions.releaseIce(existing);
			return;
		}
		Snow snow = b.getBlockData() instanceof Snow layer ? layer : null;
		int[] plan = new int[3];
		int transition = BloodRules.hoarfrost_thaw(snow != null, snow == null ? 0 : snow.getLayers(),
				snow == null ? 0 : snow.getMinimumLayers(), snow == null && (isIce(b) || b.getType() == Material.SNOW_BLOCK),
				b.getWorld().getEnvironment() == World.Environment.NETHER, allowMeltFlow, existing != null,
				ownedMelt.size(), MAX_CELLS, plan);
		if (transition == 0) return;
		org.bukkit.block.data.BlockData next;
		if (transition == 2) {
			snow.setLayers(plan[0]);
			next = snow;
		} else next = (transition == 3 ? Material.WATER : Material.AIR).createBlockData();

		var expected = WaterSourceVolume.Selection.capture(b);
		boolean firstPayment = !committed;
		if (!expected.matches(b) || !commitEdit()) return;
		if (firstPayment && (!editable(b) || !live() || !Reaction.HEAT_THAWS_ICE.enabled() || !expected.matches(b))) return;
		if (plan[1] != 0) {
			// A released thaw has its own recovery clock. It should not keep draining stamina.
			var liveBranch747 = BloodGate.PhaseChange_melt_branch4.observe(plan[2] != 0);
			if (liveBranch747.probe == 2) liveBranch747 = liveBranch747.observe(WaterSourceVolume.isIceMaterial(b.getType()));
			if (liveBranch747.probe == 3) liveBranch747 = liveBranch747.observe(WaterSourceVolume.reusableIce(b));
			if (liveBranch747.accept()) TempBlock.flowingMelt(b);
			else if (transition == 3) TempBlock.thawedWater(b, TempBlock.terrainRecoveryTime(), null);
			else new TempBlock(b, next, TempBlock.terrainRecoveryTime());
		} else {
			// Install the next snow layer first so retiring the previous one cannot expose the original terrain.
			TempBlock change = transition == 3 ? TempBlock.thawedWater(b, TempBlock.terrainRecoveryTime(), this)
					: new TempBlock(b, next, TempBlock.terrainRecoveryTime(), this);
			var gate2911 = BloodGate.PhaseChange_melt_gate2.observe(live());
			if (gate2911.probe == 2) gate2911 = gate2911.observe(change.isExposed());
			if (gate2911.accept()) {
				WaterSourceVolume.releaseLayer(change);
				return;
			}
			ownedMelt.put(b, change);
			melted_blocks.addIfAbsent(b);
			WaterSourceVolume.releaseLayer(existing);
		}
		playWaterbendingSound(b.getLocation());
	}

	/**
	 * Only works with PhaseChange frozen blocks!
	 *
	 * @param tb TempBlock being thawed
	 * @return true when it is thawed successfully
	 */
	public static boolean thaw(final TempBlock tb) {
		var liveBranch748 = BloodGate.PhaseChange_thaw_branch1.observe(tb == null);
		if (liveBranch748.probe == 2) liveBranch748 = liveBranch748.observe(tb.isExposed());
		if (liveBranch748.accept()) return false;
		Player owner = PLAYER_BY_BLOCK.get(tb);
		if (owner == null) return false;
		PhaseChange phase = getAbility(owner, PhaseChange.class);
		var gate2912 = BloodGate.PhaseChange_thaw_gate1.observe(phase == null);
		if (gate2912.probe == 2) gate2912 = gate2912.observe(phase.blocks.contains(tb));
		if (gate2912.accept()) return false;
		phase.retireFrozen(tb);
		phase.closeIfIdle();
		return true;
	}

	/**
	 * Only works if the block is a {@link TempBlock} and PhaseChange frozen!
	 *
	 * @param b Block being thawed
	 * @return false if not a {@link TempBlock}
	 */
	public static boolean thaw(final Block b) {
		if (!TempBlock.isTempBlock(b)) {
			return false;
		}
		final TempBlock tb = TempBlock.get(b);
		return thaw(tb);
	}

	public static Map<TempBlock, Player> getFrozenBlocksMap() {
		return PLAYER_BY_BLOCK;
	}

	public static List<Block> getFrozenBlocksAsBlock() {
		return BLOCKS;
	}

	public void revertFrozenBlocks() {
		for (TempBlock layer : blocks) retireFrozen(layer);
	}

	public void revertMeltedBlocks() {
		for (var layer : List.copyOf(ownedMelt.values())) WaterSourceVolume.releaseLayer(layer);
		ownedMelt.clear();
		melted_blocks.clear();
	}

	@Override
	public void remove() {
		var gate2913 = BloodGate.PhaseChange_remove_gate1.observe(closing);
		if (gate2913.probe == 2) gate2913 = gate2913.observe(isRemoved());
		if (gate2913.accept()) return;
		closing = true;
		try {
			freezing.clear();
			if (isStarted()) finishMelt();
		} finally {
			try {
				super.remove();
			} finally {
				try {
					revertFrozenBlocks();
				} finally {
					revertMeltedBlocks();
				}
			}
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PhaseChange.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PhaseChange.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.PhaseChange.getCooldown;
	}

	@Override
	public String getName() {
		return "PhaseChange";
	}

	@Override
	public Location getLocation() {
		return frost != null ? frost.head() : thaw != null ? thaw.head() : null;
	}

	public int getDepth() {
		return this.depth;
	}

	public void setDepth(final int value) {
		this.depth = value;
	}

	public double getSourceRange() {
		return this.sourceRange;
	}

	public void setSourceRange(final double value) {
		this.sourceRange = value;
	}

	public double getFreezeControlRadius() {
		return this.controlRadius;
	}

	public double getMeltRadius() {
		return this.meltRadius;
	}

	public void setFreezeControlRadius(final double value) {
		this.controlRadius = value;
	}

	public CopyOnWriteArrayList<TempBlock> getFrozenBlocks() {
		return this.blocks;
	}

	public CopyOnWriteArrayList<Block> getMeltedBlocks() {
		return this.melted_blocks;
	}

	public List<PhaseChangeType> getActiveTypes() {
		return this.active_types;
	}
}
