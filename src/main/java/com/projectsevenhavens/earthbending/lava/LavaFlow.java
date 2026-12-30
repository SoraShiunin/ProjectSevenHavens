package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

public class LavaFlow extends LavaAbility {

	public static enum AbilityType {
		SHIFT, CLICK
	}

	private static final Map<Block, TempBlock> TEMP_LAVA_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> TEMP_LAND_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> TEMP_AIR_BLOCKS = new ConcurrentHashMap<>();

	private final java.util.Map<java.util.UUID, Long> lastContact = new java.util.HashMap<>();
    private boolean removing;
    private final int[] flowCells = new int[41 * 41];
    private final double[] flowState = new double[2];
    private final int[] probe = new int[4];
    private final double[] chance = new double[1];
    private final int[] downward = new int[16], upward = new int[8], links = new int[8];
    private final int[] dryCell = new int[15], lavaCell = new int[15];
    private final int[] bed = new int[8];
    private final int coverDepth = BloodRules.hotstone_profile(downward, upward, links, dryCell, lavaCell, bed);
	private boolean makeLava;
	private boolean paid;
	private int naturalCells;
	private boolean clickIsFinished;
	private boolean shiftIsFinished;
	private boolean allowNaturalFlow;
	private int shiftCounter;
	private int upwardFlow;
	private int downwardFlow;
	private long time;
	private long ageTicks;
	private long clickLavaDelay;
	private long clickLandDelay;
	@Attribute("Click" + Attribute.COOLDOWN)
	private long clickLavaCooldown;
	private long clickLandCooldown;
	@Attribute("Shift" + Attribute.COOLDOWN)
	private long shiftCooldown;
	private long clickLavaCleanupDelay;
	private long clickLandCleanupDelay;
	private double particleDensity;
	private double particleOffset;
	private double currentRadius;
	private double shiftPlatformRadius;
	@Attribute("Shift" + Attribute.RADIUS)
	private double shiftMaxRadius;
	@Attribute("Shift" + Attribute.SPEED)
	private double shiftFlowSpeed;
	private double shiftRemoveSpeed;
	private double shiftRemoveDelay;
	@Attribute(Attribute.RANGE)
	private double clickRange;
	@Attribute("Click" + Attribute.RADIUS)
	private double clickLavaRadius;
	private double clickLandRadius;
	@Attribute("ClickLava" + Attribute.SPEED)
	private double lavaCreateSpeed;
	@Attribute("ClickLand" + Attribute.SPEED)
	private double landCreateSpeed;
	private AbilityType type;
	private Location origin;
	private ArrayList<TempBlock> affectedBlocks;
	private ArrayList<BukkitRunnable> tasks;
	private Material revertMaterial;
	private World world;

	/**
	 * Creates a new LavaFlow ability and initializes all of the variables and
	 * cooldowns. The ability is not guaranteed to continue, it may be the case
	 * that the player doesn't have the correct permissions to bend this
	 * ability.
	 *
	 * @param player the player that bended the ability
	 * @param type either shift or sneak
	 */
	public LavaFlow(final Player player, final AbilityType type) {
		super(player);
		var gate1036 = BloodGate.LavaFlow_LavaFlow_gate1.observe(this.bPlayer == null);
		if (gate1036.probe == 2) gate1036 = gate1036.observe(this.bPlayer.canLavabend());
		if (gate1036.accept()) {
			return;
		}

		this.world = player.getWorld();
		this.time = System.currentTimeMillis();
		this.type = type;
		this.shiftCounter = 0;
		this.currentRadius = 0;
		this.particleOffset = 3;
		this.removing = false;
		this.makeLava = true;
		this.clickIsFinished = false;
		this.affectedBlocks = new ArrayList<TempBlock>();
		this.tasks = new ArrayList<BukkitRunnable>();
		this.revertMaterial = Material.matchMaterial(getConfig().getString("Abilities.Earth.LavaFlow.RevertMaterial", "COAL_ORE"));
		var effectGate177 = BloodGate.LavaFlow_LavaFlow_effect1.observe(revertMaterial == null);
		if (effectGate177.probe == 2) effectGate177 = effectGate177.observe(revertMaterial.isBlock());
		if (effectGate177.accept()) revertMaterial = Material.COAL_ORE;

		this.shiftCooldown = getConfig().getLong("Abilities.Earth.LavaFlow.ShiftCooldown");
		this.shiftPlatformRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftPlatformRadius");
		this.shiftMaxRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftRadius");
		this.shiftFlowSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftFlowSpeed");
		this.shiftRemoveSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ShiftRemoveSpeed");
		this.shiftRemoveDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ShiftCleanupDelay");
		this.particleDensity = getConfig().getDouble("Abilities.Earth.LavaFlow.ParticleDensity");
		this.clickRange = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickRange");
		this.clickLavaRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickRadius");
		this.clickLandRadius = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickRadius");
		this.clickLavaDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLavaStartDelay");
		this.clickLandDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLandStartDelay");
		this.clickLavaCooldown = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLavaCooldown");
		this.clickLandCooldown = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLandCooldown");
		this.clickLavaCleanupDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLavaCleanupDelay");
		this.clickLandCleanupDelay = getConfig().getLong("Abilities.Earth.LavaFlow.ClickLandCleanupDelay");
		this.lavaCreateSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickLavaCreateSpeed");
		this.landCreateSpeed = getConfig().getDouble("Abilities.Earth.LavaFlow.ClickLandCreateSpeed");
		this.upwardFlow = getConfig().getInt("Abilities.Earth.LavaFlow.UpwardFlow");
		this.downwardFlow = getConfig().getInt("Abilities.Earth.LavaFlow.DownwardFlow");
		this.allowNaturalFlow = getConfig().getBoolean("Abilities.Earth.LavaFlow.AllowNaturalFlow");

		// A second Sneak press retires the held/released pool, even during recovery.
		for (LavaFlow flow : getAbilities(player, LavaFlow.class)) {
			if (flow.isRemoved()) continue;
			int input = BloodRules.melt_flow_input(flow.type == AbilityType.SHIFT, flow.removing,
					flow.ageTicks, flow.paid, type == AbilityType.SHIFT);
			if (input == 2) flow.removeSlowly();
			if (input != 0) return;
		}
		if (this.bPlayer.isOnCooldown("LavaFlow")) return;

		final Block source;
		TempBlock passive = null;
		if (type == AbilityType.SHIFT) {
			source = loadedBlock(player.getLocation().subtract(0, 1, 0));
			var gate1037 = BloodGate.LavaFlow_LavaFlow_gate2.observe(source == null);
			if (gate1037.probe == 2) gate1037 = gate1037.observe(TempBlock.isTempBlock(source));
			if (gate1037.accept()) return;
		} else {
			this.recalculateAttributes();
			source = BlockSource.earthTarget(player, this.clickRange);
			var gate1038 = BloodGate.LavaFlow_LavaFlow_gate3.observe(source == null);
			if (gate1038.probe == 2) gate1038 = gate1038.observe(BlockSource.permitted(player, source));
			if (gate1038.accept()) return;
			if (DensityShift.isPassiveSand(source)) passive = TempBlock.get(source);
			this.makeLava = !isLava(source);
			var decision583 = BloodGate.LavaFlow_LavaFlow_decision1.observe(passive == null);
			if (decision583.probe == 2) decision583 = decision583.observe(TempBlock.isTempBlock(source));
			boolean temporary = decision583.accept();
			var decision584 = BloodGate.LavaFlow_LavaFlow_decision2.observe(temporary);
			if (decision584.probe == 2) decision584 = decision584.observe(this.makeLava);
			if (decision584.probe == 3) decision584 = decision584.observe(isLavaFlowBlock(TEMP_LAVA_BLOCKS, source));
			boolean owned = decision584.accept();
			if (!BloodRules.molten_source(passive != null, temporary, !this.makeLava, owned)) return;
		}
		var gate1039 = BloodGate.LavaFlow_LavaFlow_gate4.observe(passive == null);
		if (gate1039.probe == 2) gate1039 = gate1039.observe(this.isEarthbendable(source));
		if (gate1039.probe == 3) gate1039 = gate1039.observe(source.getState() instanceof org.bukkit.block.TileState);
		if (gate1039.probe == 4) gate1039 = gate1039.observe(GeneralMethods.isRegionProtectedFromBuild(this, source.getLocation()));
		if (gate1039.accept()) return;
		this.origin = source.getLocation();
		this.start(false);
		var gate1040 = BloodGate.LavaFlow_LavaFlow_gate5.observe(passive != null);
		if (gate1040.probe == 2) gate1040 = gate1040.observe(isStarted());
		if (gate1040.probe == 3) gate1040 = gate1040.observe(isRemoved());
		if (gate1040.accept()) {
			// Start listeners can veto the cast or replace the selected layer.
			var original = passive.getState().getBlockData();
			var gate1041 = BloodGate.LavaFlow_LavaFlow_gate6.observe(BlockSource.permitted(player, source));
			if (gate1041.probe == 2) gate1041 = gate1041.observe(isRemoved());
			if (gate1041.probe == 3) gate1041 = gate1041.observe(TempBlock.get(source) != passive);
			if (gate1041.probe == 4) gate1041 = gate1041.observe(DensityShift.isPassiveSand(source));
			if (gate1041.accept()) {
				remove();
				return;
			}
			DensityShift.revertSand(source);
			var liveBranch329 = BloodGate.LavaFlow_open_branch1.observe(BlockSource.loaded(source.getLocation()));
			if (liveBranch329.probe == 2) liveBranch329 = liveBranch329.observe(TempBlock.isTempBlock(source));
			if (liveBranch329.probe == 3) liveBranch329 = liveBranch329.observe(source.getBlockData().equals(original));
			if (liveBranch329.probe == 4) liveBranch329 = liveBranch329.observe(isEarthbendable(source));
			if (liveBranch329.accept()) remove();
		}
	}

	@Override
	public void progress() {
		var gate1042 = BloodGate.LavaFlow_progress_gate1.observe(isRemoved());
		if (gate1042.probe == 2) gate1042 = gate1042.observe(removing);
		if (gate1042.accept()) return;
		final boolean radial = type == AbilityType.SHIFT;
		long[] clock = new long[2];
		boolean running = BloodRules.melt_flow_clock(radial, makeLava, ageTicks, shiftCounter,
				shiftRemoveDelay, clickLavaCleanupDelay, clickLandCleanupDelay, clock);
		final long age = ageTicks = clock[0];
		var gate1043 = BloodGate.LavaFlow_progress_gate2.observe(running);
		if (gate1043.probe == 2) gate1043 = gate1043.observe(player.isOnline());
		if (gate1043.probe == 3) gate1043 = gate1043.observe(player.isDead());
		if (gate1043.probe == 4) gate1043 = gate1043.observe(player.getWorld() != world);
		if (gate1043.probe == 5) gate1043 = gate1043.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1043.accept()) {
			removeSlowly();
			return;
		}
		int end = BloodRules.melt_spread(radial, radial && player.isSneaking(), clickIsFinished, makeLava, age,
				clickLavaDelay, clickLandDelay, currentRadius, clickLavaRadius, clickLandRadius, shiftMaxRadius,
				shiftFlowSpeed, flowCells, flowState);
		if (end == -2) { releaseRadial(); return; }
		if (end == -3) return;
		if (end < 0) throw new IllegalStateException("LavaFlow grid overflow");
		if (radial) {
			currentRadius = flowState[0];
			shiftIsFinished = flowState[1] != 0;
		}
		final var random = java.util.concurrent.ThreadLocalRandom.current();
		boolean pending = false;
		for (int i = 0; i < end; i++) {
			var gate1044 = BloodGate.LavaFlow_progress_gate3.observe(isRemoved());
			if (gate1044.probe == 2) gate1044 = gate1044.observe(removing);
			if (gate1044.accept()) return;
			int packed = flowCells[i];
			if (!BloodRules.molten_probe(radial, packed, shiftPlatformRadius, downwardFlow, upwardFlow, probe)) continue;
			Block cell = loadedSurface(origin.clone().add(probe[0], 0, probe[1]));
			var gate1045 = BloodGate.LavaFlow_progress_gate4.observe(cell == null);
			if (gate1045.probe == 2) gate1045 = gate1045.observe(GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation()));
			if (gate1045.accept()) continue;
			int action = BloodRules.molten_cell(radial, packed, shiftPlatformRadius, makeLava,
					particleDensity, lavaCreateSpeed, landCreateSpeed, chance);
			int policy = (action == BloodRules.MOLTEN_OP_SPARK || !isLava(cell) ? dryCell : lavaCell)[action];
			if (policy == BloodRules.LAVABED_OP_IGNORE) continue;
			if (policy == BloodRules.LAVABED_OP_ROLL) {
				pending = true;
				action = BloodRules.lavabed_draw(action, random.nextDouble(), chance[0]);
			}
			switch (action) {
				case BloodRules.MOLTEN_OP_SEED -> createLava(cell);
				case BloodRules.MOLTEN_OP_EXTEND -> { if (connected(cell)) createLava(cell); }
				case BloodRules.MOLTEN_OP_SPARK ->
					world.spawnParticle(Particle.LAVA, cell.getLocation().add(.5, 1, .5), 1, .3, .3, .3, 0);
				case BloodRules.MOLTEN_OP_COOL -> removeLava(cell);
			}
		}
		if (!radial) clickIsFinished = !pending;
	}

	private boolean connected(Block cell) {
		for (int i = 0; i < links.length; i += 2) {
			Block neighbor = loadedBlock(cell.getLocation().add(links[i], 0, links[i+1]));
			var gate1046 = BloodGate.LavaFlow_connected_gate1.observe(neighbor != null);
			if (gate1046.probe == 2) gate1046 = gate1046.observe(isLava(neighbor));
			if (gate1046.accept()) return true;
		}
		return false;
	}
	private static long ticks(double milliseconds) {
		return BloodRules.molten_ticks(milliseconds);
	}

	private static Block loadedBlock(Location point) {
		return BlockSource.loaded(point) ? point.getBlock() : null;
	}

	private Block loadedSurface(Location point) {
		Block top = loadedBlock(point);
		if (top == null) return null;
		final int row = top.getType().isAir() ? 4 : 0;
		final int[] offsets = bed[row+1] < 0 ? downward : upward;
		final int limit = probe[bed[row]] * bed[row+1];
		for (int index = 0; index < limit; index++) {
			final Block next = loadedBlock(point.clone().add(0, offsets[index], 0));
			if (next == null) return null;
			final int step = bed[row + (next.getType().isAir() ? 3 : 2)];
			if (step == BloodRules.HOTSTONE_OP_LEAVE) break;
			top = next;
			if (step == BloodRules.HOTSTONE_OP_TAKE) break;
		}
		for (int n = 0; n < coverDepth && (isPlant(top) || top.getType() == Material.SNOW); n++) {
			top = loadedBlock(top.getLocation().subtract(0, 1, 0));
			if (top == null) return null;
		}
		return top.getType().isSolid() || top.isLiquid() ? top : null;
	}

	private boolean commitChange() {
		if (paid) return true;
		paid = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
		long[] timer = new long[1];
		switch (BloodRules.molten_payment(paid, type == AbilityType.CLICK, makeLava, clickLavaCooldown, clickLandCooldown, timer)) {
			case BloodRules.MOLTEN_OP_DELAY -> bPlayer.addCooldown("LavaFlow", timer[0]);
			case BloodRules.MOLTEN_OP_STOP -> removeSlowly();
		}
		var decision585 = BloodGate.LavaFlow_commitChange_decision1.observe(paid);
		if (decision585.probe == 2) decision585 = decision585.observe(isRemoved());
		if (decision585.probe == 3) decision585 = decision585.observe(removing);
		return decision585.accept();
	}

	private boolean editable(Block cell) {
		var policy = BloodGate.LavaFlow_editable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> cell != null;
		        case 2 -> cell.getWorld() == world;
		        case 3 -> loadedBlock(cell.getLocation()) != null;
		        case 4 -> TempBlock.isTempBlock(cell);
		        case 5 -> EarthAbility.getMovedEarth().containsKey(cell);
		        case 6 -> cell.getState() instanceof org.bukkit.block.TileState;
		        case 7 -> GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation());
		        case 8 -> isRemoved();
		        case 9 -> removing;
		        case 10 -> player.isOnline();
		        case 11 -> player.isDead();
		        case 12 -> player.getWorld() == world;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void track(TempBlock layer, Map<Block, TempBlock> index) {
		Block cell = layer.getBlock();
		index.put(cell, layer);
		affectedBlocks.add(layer);
		layer.setRevertTask((Runnable) () -> {
			index.remove(cell, layer);
			affectedBlocks.remove(layer);
		});
	}

	public void createLava(final Block block) {
		var decision586 = BloodGate.LavaFlow_createLava_decision1.observe(BloodRules.molten_terrain_limit(false, naturalCells));
		if (decision586.probe == 2) decision586 = decision586.observe(editable(block));
		if (decision586.probe == 3) decision586 = decision586.observe(block.getType().isSolid());
		if (decision586.probe == 4) decision586 = decision586.observe(isEarth(block));
		if (decision586.probe == 5) decision586 = decision586.observe(isSand(block));
		if (decision586.probe == 6) decision586 = decision586.observe(isMetal(block));
		if (decision586.accept()) return;

		// Payment and protection hooks may replace the floor or its cover before the first write.
		List<org.bukkit.block.BlockState> before = new ArrayList<>(3);
		before.add(block.getState());
		Block above = loadedBlock(block.getLocation().add(0, 1, 0));
		if (above == null) return;
		var gate1047 = BloodGate.LavaFlow_createLava_gate1.observe(isPlant(above));
		if (gate1047.probe == 2) gate1047 = gate1047.observe(above.getType() == Material.SNOW);
		if (gate1047.accept()) {
			if (!editable(above)) return;
			before.add(above.getState());
			Block upper = loadedBlock(above.getLocation().add(0, 1, 0));
			var gate1048 = BloodGate.LavaFlow_createLava_gate2.observe(upper != null);
			if (gate1048.probe == 2) gate1048 = gate1048.observe(isPlant(upper));
			if (gate1048.accept()) {
				if (!editable(upper)) return;
				before.add(upper.getState());
			}
		}
		int[] order = new int[3];
		int count = BloodRules.molten_column(affectedBlocks.size(), before.size(), order);
		int[] temporary = new int[3], natural = new int[3];
		var decision587 = BloodGate.LavaFlow_createLava_decision2.observe(BloodRules.lavabed_install(count, order, temporary, natural));
		if (decision587.probe == 2) decision587 = decision587.observe(commitChange());
		if (decision587.accept()) return;
		for (var state : before) {
			var gate1049 = BloodGate.LavaFlow_createLava_gate3.observe(editable(state.getBlock()));
			if (gate1049.probe == 2) gate1049 = gate1049.observe(state.getBlock().getBlockData().equals(state.getBlockData()));
			if (gate1049.accept()) return;
		}

		List<TempBlock> changes = new ArrayList<>(before.size());
		boolean installed = false;
		try {
			for (int n = 0; n < count; n++) {
				int index = order[n];
				var state = before.get(index);
				Block cell = state.getBlock();
				if (!editable(cell)) return;
				var expected = state.getBlockData();
				if (!cell.getBlockData().equals(expected)) return;
				int action = (allowNaturalFlow ? natural : temporary)[n];
				if (action == BloodRules.LAVABED_OP_NATURAL) {
					block.setBlockData(GeneralMethods.getLavaData(0), true);
					// Physics callbacks may retire the cast before the cover is tracked.
					if (isRemoved() || removing || block.getType() != Material.LAVA) return;
					naturalCells++;
				} else {
					TempBlock change = new TempBlock(cell, action == BloodRules.LAVABED_OP_LAVA ? GeneralMethods.getLavaData(0) : Material.AIR.createBlockData(), this);
					if (action == BloodRules.LAVABED_OP_LAVA) change.surface(ElementalPart.LAVA, null);
					changes.add(change);
					var gate1050 = BloodGate.LavaFlow_createLava_gate4.observe(isRemoved());
					if (gate1050.probe == 2) gate1050 = gate1050.observe(removing);
					if (gate1050.probe == 3) gate1050 = gate1050.observe(change.isExposed());
					if (gate1050.accept()) return;
				}
			}
			// Oldest cells retire first. Within a column restore the floor before its cover.
			for (TempBlock change : changes.reversed())
				track(change, change.getBlock().equals(block) ? TEMP_LAVA_BLOCKS : TEMP_AIR_BLOCKS);
			installed = true;
		} finally {
			if (!installed) for (TempBlock change : changes.reversed()) change.revertBlock();
		}
	}

	/**
	 * Removes a lava block if it is inside of our ArrayList of TempBlocks.
	 *
	 * @param testBlock the block to attempt to remove
	 */
	public void removeLava(final Block testBlock) {
		var decision588 = BloodGate.LavaFlow_removeLava_decision1.observe(canSolidify(testBlock));
		if (decision588.probe == 2) decision588 = decision588.observe(BloodRules.molten_terrain_limit(false, affectedBlocks.size()));
		if (decision588.accept()) return;

		final TempBlock exposed = TempBlock.get(testBlock);
		final var observed = testBlock.getBlockData();
		final LavaFlow original;
		if (exposed == null) {
			if (isLavaFlowBlock(testBlock)) return;
			original = null;
		} else {
			if (TEMP_LAVA_BLOCKS.get(testBlock) != exposed || !exposed.isExposed() || !observed.equals(exposed.getBlockData())
					|| !(exposed.getAbility().orElse(null) instanceof LavaFlow flow)
					|| !flow.affectedBlocks.contains(exposed)) return;
			original = flow;
		}

		// Adding the click cooldown can call other plugins before the terrain changes.
		var liveBranch330 = BloodGate.LavaFlow_removeLava_branch1.observe(commitChange());
		if (liveBranch330.probe == 2) liveBranch330 = liveBranch330.observe(canSolidify(testBlock));
		if (liveBranch330.probe == 3) liveBranch330 = liveBranch330.observe(TempBlock.get(testBlock) != exposed);
		if (liveBranch330.probe == 4) liveBranch330 = liveBranch330.observe(testBlock.getBlockData().equals(observed));
		if (liveBranch330.accept()) return;
		var decision589 = BloodGate.LavaFlow_removeLava_decision2.observe(original != null);
		if (decision589.probe == 2) decision589 = decision589.observe(TEMP_LAVA_BLOCKS.get(testBlock) == exposed);
		boolean indexed = decision589.accept();
		var decision590 = BloodGate.LavaFlow_removeLava_decision3.observe(indexed);
		if (decision590.probe == 2) decision590 = decision590.observe(exposed.isExposed());
		boolean current = decision590.accept();
		int action = BloodRules.lavabed_cool(original != null, indexed, current,
				current && original.affectedBlocks.contains(exposed), original == null && isLavaFlowBlock(testBlock));
		if (action == BloodRules.LAVABED_OP_RESTORE) original.restore(exposed);
		if (action != BloodRules.LAVABED_OP_SOLID) return;
		final TempBlock cooled = new TempBlock(testBlock, this.revertMaterial.createBlockData(), this);
		cooled.surface(ElementalPart.earth(revertMaterial,
				ElementalPart.State.SETTLED), null);
		var gate1051 = BloodGate.LavaFlow_removeLava_gate1.observe(isRemoved());
		if (gate1051.probe == 2) gate1051 = gate1051.observe(removing);
		if (gate1051.probe == 3) gate1051 = gate1051.observe(cooled.isExposed());
		if (gate1051.accept()) {
			cooled.revertBlock();
			return;
		}
		track(cooled, TEMP_LAND_BLOCKS);
	}

	private boolean canSolidify(final Block block) {
		var policy = BloodGate.LavaFlow_canSolidify;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> this.removing;
		        case 3 -> block != null;
		        case 4 -> block.getWorld() == this.world;
		        case 5 -> player.isOnline();
		        case 6 -> player.isDead();
		        case 7 -> player.getWorld() == this.world;
		        case 8 -> bPlayer.canBendIgnoreBindsCooldowns(this);
		        case 9 -> loadedBlock(block.getLocation()) != null;
		        case 10 -> GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
		        case 11 -> isRemoved();
		        case 12 -> removing;
		        case 13 -> EarthAbility.getMovedEarth().containsKey(block);
		        case 14 -> isLava(block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean isLavaFlowBlock(final Block block) {
		var policy = BloodGate.LavaFlow_isLavaFlowBlock;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isLavaFlowBlock(TEMP_AIR_BLOCKS, block);
		        case 2 -> isLavaFlowBlock(TEMP_LAND_BLOCKS, block);
		        case 3 -> isLavaFlowBlock(TEMP_LAVA_BLOCKS, block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

    /** Resolve native lava contact against the owned cells at the victim's hitbox. */
    public static boolean handleOwnedContact(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.LivingEntity victim)) return false;
        var box = victim.getBoundingBox();
        LavaFlow owner = null;
        int[] bounds = new int[9];
        if (!BloodRules.melt_body(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(),
                box.getMaxZ(), victim.getWorld().getMinHeight(), victim.getWorld().getMaxHeight(), bounds)) return false;
        int[] cells = new int[80];
        int used = BloodRules.lavabed_voxels(true, bounds, cells);
        while (used > 0) {
            for (int i = 0; i < used; i += 5) {
                if (!victim.getWorld().isChunkLoaded(cells[i+3], cells[i+4])) continue;
                Block cell = victim.getWorld().getBlockAt(cells[i], cells[i+1], cells[i+2]);
                TempBlock lease = TEMP_LAVA_BLOCKS.get(cell);
                if (lease != null && lease.isExposed() && cell.getType() == Material.LAVA
                        && lease.getAbility().orElse(null) instanceof LavaFlow flow) {
                    owner = flow;
                    break;
                }
            }
            var liveBranch331 = BloodGate.LavaFlow_handleOwnedContact_branch1.observe(owner != null);
            if (liveBranch331.probe == 2) liveBranch331 = liveBranch331.observe(used < cells.length);
            if (liveBranch331.accept()) break;
            used = BloodRules.lavabed_voxels(false, bounds, cells);
        }
        if (owner == null) return false;
        owner.applyOwnedContact(event, victim);
        return true;
    }

    private void applyOwnedContact(org.bukkit.event.entity.EntityDamageEvent event, org.bukkit.entity.LivingEntity victim) {
        if (victim.equals(player) || victim.isInvulnerable() || victim.hasMetadata("BendingImmunity")
                || GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())
                || victim instanceof Player target && (!target.getWorld().getPVP() || !target.isOnline() || !player.canSee(target)
                || target.getGameMode() == org.bukkit.GameMode.CREATIVE || target.getGameMode() == org.bukkit.GameMode.SPECTATOR
                || com.projectsevenhavens.command.Commands.invincible.contains(target.getName()))) {
            event.setCancelled(true);
            return;
        }
        if (BendingBoardManager.isTeammate(player, victim)) {
            event.setCancelled(true);
            return;
        }
        long now = getCurrentTick();
        var id = victim.getUniqueId();
        long[] ticks = new long[lastContact.size()];
        int targetIndex = -1;
        int n = 0;
        for (var entry : lastContact.entrySet()) {
            if (entry.getKey().equals(id)) targetIndex = n;
            ticks[n++] = entry.getValue();
        }
        boolean allow = BloodRules.molten_contacts(now, targetIndex, ticks);
        n = 0;
        for (var it = lastContact.entrySet().iterator(); it.hasNext();) {
            it.next();
            if (ticks[n++] != 0) it.remove();
        }
        if (!allow) {
            event.setCancelled(true);
            return;
        }
        lastContact.put(id, now);
        event.setDamage(BloodRules.lavabed_damage(getConfig().getDouble("Abilities.Earth.LavaFlow.LavaDamage", BloodTuning.Read_Earth_LavaFlow_LavaDamage)));
        new com.projectsevenhavens.firebending.util.FireDamageTimer(victim, player, this, true);
    }
	private static boolean isLavaFlowBlock(final Map<Block, TempBlock> map, final Block block) {
		TempBlock layer = map.get(block);
		return layer != null && layer.isExposed();
	}

	public static boolean removeBlock(final Block block) {
		TempBlock exposed = TempBlock.get(block);
		if (exposed == null || !exposed.isExposed() || !(exposed.getAbility().orElse(null) instanceof LavaFlow owner)
				|| !owner.affectedBlocks.contains(exposed)) return false;
		owner.restore(exposed);
		return true;
	}

	/**
	 * Causes this instance of LavaFlow to remove() after a specified amount of
	 * time. This is useful for causing the Shift version of the ability to
	 * automatically clean up over time.
	 */
	public void removeOnDelay() {
		final BukkitRunnable br = new BukkitRunnable() {
			@Override
			public void run() {
				LavaFlow.this.removeSlowly();
			}
		};
		br.runTaskLater(ProjectSevenHavens.plugin, BloodRules.molten_delay(ticks(this.shiftRemoveDelay), ageTicks));
		this.tasks.add(br);
	}

	public void releaseRadial() {
		int action = BloodRules.molten_release(type == AbilityType.SHIFT, isRemoved(), removing,
				affectedBlocks == null || affectedBlocks.isEmpty(), naturalCells);
		if (action == BloodRules.MOLTEN_OP_STOP) { removeSlowly(); return; }
		if (action != BloodRules.MOLTEN_OP_DELAY) return;
		removing = true;
		removeOnDelay();
		if (paid) bPlayer.addCooldown("LavaFlow", shiftCooldown);
	}

	/**
	 * Removes this instance of LavaFlow, cleans up any blocks that are
	 * remaining in TEMP_LAVA_BLOCKS, and cancels any remaining tasks.
	 *
	 * This version of remove will create tasks that remove each lava block with
	 * an animation.
	 */
	public void removeSlowly() {
		if (isRemoved()) return;
		super.remove();
		for (BukkitRunnable task : tasks) task.cancel();
		tasks.clear();
        if (BloodRules.molten_retirement(paid, type == AbilityType.SHIFT, removing)) bPlayer.addCooldown("LavaFlow", shiftCooldown);
        if (affectedBlocks.isEmpty()) return;
        double speed = shiftRemoveSpeed;
        new BukkitRunnable() {
            private final double[] cleanupCredit = new double[1];

            @Override
            public void run() {
                int count = BloodRules.melt_retire(speed, cleanupCredit);
                while (count-- > 0 && !affectedBlocks.isEmpty()) {
                    TempBlock cell = affectedBlocks.getFirst();
                    restore(cell);
                    cell.getBlock().getWorld().spawnParticle(Particle.SMOKE, cell.getLocation().add(.5, 1, .5), 1, .15, .15, .15, 0);
                }
                if (affectedBlocks.isEmpty()) cancel();
            }
        }.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
    }
	private void restore(TempBlock temporary) {
		Block block = temporary.getBlock();
		boolean owned = TEMP_LAVA_BLOCKS.remove(block, temporary) | TEMP_LAND_BLOCKS.remove(block, temporary) | TEMP_AIR_BLOCKS.remove(block, temporary);
		affectedBlocks.remove(temporary);
		if (owned) temporary.revertBlock();
	}

	@Override
	public void remove() {
		super.remove();
		if (affectedBlocks != null) for (TempBlock temporary : new ArrayList<>(affectedBlocks)) restore(temporary);
		if (tasks != null) for (BukkitRunnable task : tasks) task.cancel();
	}

	public ArrayList<Block> getAdjacentLavaBlocks(final Location loc) {
		final ArrayList<Block> list = getAdjacentBlocks(loc);
		for (int i = 0; i < list.size(); i++) {
			final Block block = list.get(i);
			var gate1052 = BloodGate.LavaFlow_getAdjacentLavaBlocks_gate1.observe(loadedBlock(block.getLocation()) == null);
			if (gate1052.probe == 2) gate1052 = gate1052.observe(isLava(block));
			if (gate1052.accept()) {
				list.remove(i);
				i--;
			}
		}
		return list;
	}

	/**
	 * Returns an ArrayList of all the surrounding blocks for loc, but it
	 * excludes the block that is contained at Loc.
	 *
	 * @param loc the middle block location
	 * @return a list of adjacent blocks
	 */
	public static ArrayList<Block> getAdjacentBlocks(final Location loc) {
		final ArrayList<Block> list = new ArrayList<Block>();
		final Block block = loc.getBlock();

		int[] offsets = new int[105];
		int size = BloodRules.melt_neighbors(offsets);
		for (int i = 0; i < size; i += 3) {
			list.add(block.getLocation().add(offsets[i], offsets[i+1], offsets[i+2]).getBlock());
		}
		return list;
	}

	/**
	 * Gets the distance between 2 locations but ignores their Y values. This
	 * was useful in allowing the flow of lava to look more natural and not be
	 * substantially shortened by the Y distance if it is flowing upward or
	 * downward.
	 *
	 * @param l1 the first location
	 * @param l2 the second location
	 * @return the distance squared between l1 and l2
	 */
	public static double distanceSquaredXZ(final Location l1, final Location l2) {
		final Location temp1 = l1.clone();
		final Location temp2 = l2.clone();
		// Delegate invalid world pairs to Bukkit for the original exception.
		if (temp1.getWorld() == null || temp1.getWorld() != temp2.getWorld()) {
			temp1.setY(0);
			temp2.setY(0);
			return temp1.distanceSquared(temp2);
		}
		return BloodRules.lavabed_distance(temp1.getX(), temp1.getZ(), temp2.getX(), temp2.getZ());
	}

	/**
	 * Returns all of the LavaFlows created by a specific player but filters the
	 * abilities based on shift or click.
	 *
	 * @param player the player that created the ability instance
	 * @param type the specific type of ability we are looking for
	 * @return a list of all the LavaFlow instances
	 */
	public static ArrayList<LavaFlow> getLavaFlow(final Player player, final AbilityType type) {
		final ArrayList<LavaFlow> list = new ArrayList<LavaFlow>();
		for (final LavaFlow lf : getAbilities(LavaFlow.class)) {
			var gate1053 = BloodGate.LavaFlow_getLavaFlow_gate1.observe(lf.player != null);
			if (gate1053.probe == 2) gate1053 = gate1053.observe(lf.player == player);
			if (gate1053.probe == 3) gate1053 = gate1053.observe(lf.type != null);
			if (gate1053.probe == 4) gate1053 = gate1053.observe(lf.type == type);
			if (gate1053.accept()) {
				list.add(lf);
			}
		}
		return list;
	}

	public static Material getRevertMaterial() {
		Material m = Material.STONE;
		final LavaFlow lf = (LavaFlow) CoreAbility.getAbility("LavaFlow");
		m = lf.revertMaterial;
		return m;
	}

	public static Map<Block, TempBlock> getTempLandBlocks() {
		return TEMP_LAND_BLOCKS;
	}

	public static Map<Block, TempBlock> getTempLavaBlocks() {
		return TEMP_LAVA_BLOCKS;
	}

	@Override
	public String getName() {
		return "LavaFlow";
	}

	@Override
	public Location getLocation() {
		if (this.origin != null) {
			return this.origin;
		} else if (this.player != null) {
			return this.player.getLocation();
		}
		return null;
	}

	@Override
	public long getCooldown() {
		return this.type == AbilityType.CLICK ? (this.makeLava ? this.clickLavaCooldown : this.clickLandCooldown) : this.shiftCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaFlow.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaFlow.isHarmlessAbility;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final TempBlock tblock : this.affectedBlocks) {
			locations.add(tblock.getLocation());
		}
		return locations;
	}

	public boolean isRemoving() {
		return this.removing;
	}

	public void setRemoving(final boolean removing) {
		this.removing = removing;
	}

	public boolean isMakeLava() {
		return this.makeLava;
	}

	public void setMakeLava(final boolean makeLava) {
		this.makeLava = makeLava;
	}

	public boolean isClickIsFinished() {
		return this.clickIsFinished;
	}

	public void setClickIsFinished(final boolean clickIsFinished) {
		this.clickIsFinished = clickIsFinished;
	}

	public boolean isShiftIsFinished() {
		return this.shiftIsFinished;
	}

	public void setShiftIsFinished(final boolean shiftIsFinished) {
		this.shiftIsFinished = shiftIsFinished;
	}

	public boolean isAllowNaturalFlow() {
		return this.allowNaturalFlow;
	}

	public void setAllowNaturalFlow(final boolean allowNaturalFlow) {
		this.allowNaturalFlow = allowNaturalFlow;
	}

	public int getShiftCounter() {
		return this.shiftCounter;
	}

	public void setShiftCounter(final int shiftCounter) {
		this.shiftCounter = shiftCounter;
	}

	public int getUpwardFlow() {
		return this.upwardFlow;
	}

	public void setUpwardFlow(final int upwardFlow) {
		this.upwardFlow = upwardFlow;
	}

	public int getDownwardFlow() {
		return this.downwardFlow;
	}

	public void setDownwardFlow(final int downwardFlow) {
		this.downwardFlow = downwardFlow;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getClickLavaDelay() {
		return this.clickLavaDelay;
	}

	public void setClickLavaDelay(final long clickLavaDelay) {
		this.clickLavaDelay = clickLavaDelay;
	}

	public long getClickLandDelay() {
		return this.clickLandDelay;
	}

	public void setClickLandDelay(final long clickLandDelay) {
		this.clickLandDelay = clickLandDelay;
	}

	public long getClickLavaCooldown() {
		return this.clickLavaCooldown;
	}

	public void setClickLavaCooldown(final long clickLavaCooldown) {
		this.clickLavaCooldown = clickLavaCooldown;
	}

	public long getClickLandCooldown() {
		return this.clickLandCooldown;
	}

	public void setClickLandCooldown(final long clickLandCooldown) {
		this.clickLandCooldown = clickLandCooldown;
	}

	public long getShiftCooldown() {
		return this.shiftCooldown;
	}

	public void setShiftCooldown(final long shiftCooldown) {
		this.shiftCooldown = shiftCooldown;
	}

	public long getClickLavaCleanupDelay() {
		return this.clickLavaCleanupDelay;
	}

	public void setClickLavaCleanupDelay(final long clickLavaCleanupDelay) {
		this.clickLavaCleanupDelay = clickLavaCleanupDelay;
	}

	public long getClickLandCleanupDelay() {
		return this.clickLandCleanupDelay;
	}

	public void setClickLandCleanupDelay(final long clickLandCleanupDelay) {
		this.clickLandCleanupDelay = clickLandCleanupDelay;
	}

	public double getParticleDensity() {
		return this.particleDensity;
	}

	public void setParticleDensity(final double particleDensity) {
		this.particleDensity = particleDensity;
	}

	public double getParticleOffset() {
		return this.particleOffset;
	}

	public void setParticleOffset(final double particleOffset) {
		this.particleOffset = particleOffset;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public double getShiftPlatformRadius() {
		return this.shiftPlatformRadius;
	}

	public void setShiftPlatformRadius(final double shiftPlatformRadius) {
		this.shiftPlatformRadius = shiftPlatformRadius;
	}

	public double getShiftMaxRadius() {
		return this.shiftMaxRadius;
	}

	public void setShiftMaxRadius(final double shiftMaxRadius) {
		this.shiftMaxRadius = shiftMaxRadius;
	}

	public double getShiftFlowSpeed() {
		return this.shiftFlowSpeed;
	}

	public void setShiftFlowSpeed(final double shiftFlowSpeed) {
		this.shiftFlowSpeed = shiftFlowSpeed;
	}

	public double getShiftRemoveSpeed() {
		return this.shiftRemoveSpeed;
	}

	public void setShiftRemoveSpeed(final double shiftRemoveSpeed) {
		this.shiftRemoveSpeed = shiftRemoveSpeed;
	}

	public double getShiftRemoveDelay() {
		return this.shiftRemoveDelay;
	}

	public void setShiftRemoveDelay(final double shiftRemoveDelay) {
		this.shiftRemoveDelay = shiftRemoveDelay;
	}

	public double getClickRange() {
		return this.clickRange;
	}

	public void setClickRange(final double clickRange) {
		this.clickRange = clickRange;
	}

	public double getClickLavaRadius() {
		return this.clickLavaRadius;
	}

	public void setClickLavaRadius(final double clickLavaRadius) {
		this.clickLavaRadius = clickLavaRadius;
	}

	public double getClickLandRadius() {
		return this.clickLandRadius;
	}

	public void setClickLandRadius(final double clickLandRadius) {
		this.clickLandRadius = clickLandRadius;
	}

	public double getLavaCreateSpeed() {
		return this.lavaCreateSpeed;
	}

	public void setLavaCreateSpeed(final double lavaCreateSpeed) {
		this.lavaCreateSpeed = lavaCreateSpeed;
	}

	public double getLandCreateSpeed() {
		return this.landCreateSpeed;
	}

	public void setLandCreateSpeed(final double landCreateSpeed) {
		this.landCreateSpeed = landCreateSpeed;
	}

	public AbilityType getType() {
		return this.type;
	}

	public void setType(final AbilityType type) {
		this.type = type;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public ArrayList<TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

}
