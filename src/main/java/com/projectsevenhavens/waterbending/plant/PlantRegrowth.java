package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.configuration.ConfigManager;

import java.lang.ref.WeakReference;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class PlantRegrowth extends PlantAbility {

	private BlockData data;
	private BlockData upperData;
	private long time;
	private long regrowTime;
	private Material type;
	private Block block;
	private BlockData dried;
	private boolean applied;
    private boolean physical, closing;
	private Claim claim;
	private static final Map<Block, Block> DEBITING = new java.util.HashMap<>();
	private static final java.util.Set<Block> INVALIDATED = new java.util.HashSet<>();
	private record Drying(java.util.UUID world, long until) {}
	private static final java.util.PriorityQueue<Long> PENDING = new java.util.PriorityQueue<>();
	private static final java.util.Map<CoreAbility, Drying> DRYING = new java.util.WeakHashMap<>();
	private static final java.util.Map<CoreAbility, java.util.LinkedHashMap<Cell, Claim>> EXTRACTED =
			new java.util.WeakHashMap<>();

	private record Cell(UUID world, int x, int y, int z) {
		static Cell at(Block block) {
			return new Cell(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
		}

		Block loadedBlock() {
			var level = Bukkit.getWorld(world);
			return level != null && level.isChunkLoaded(x >> 4, z >> 4)
					&& y >= level.getMinHeight() && y < level.getMaxHeight() ? level.getBlockAt(x, y, z) : null;
		}
	}

	// A live regrowth, a parked restore, or the intake itself keeps the claim alive.
	// With regrowth disabled, the index alone must never keep a spent intake around.
	private static final Map<Cell, WeakReference<Claim>> CLAIMS = new WeakHashMap<>();
	private static final LinkedHashSet<Claim> PARKED = new LinkedHashSet<>();
	private static long lastParkedTick = Long.MIN_VALUE;

	private static Claim at(Cell cell) {
		var reference = CLAIMS.get(cell);
		return reference == null ? null : reference.get();
	}

	/** Both halves belong to one physical draw. A replacement of either retires the pair. */
	private static final class Claim {
		final Cell root, upper;
		final BlockData original, upperData, dried;
		final boolean regrows, physical;
		PlantRegrowth owner;
		long due;

		Claim(PlantRegrowth draw) {
			root = Cell.at(draw.block);
			upper = draw.upperData == null ? null : Cell.at(draw.block.getRelative(BlockFace.UP));
			var previous = at(root);
			// Successive levels of the same cauldron share its pre-draw contents,
			// but the older cast must lose permission to cross the new extraction.
			original = previous != null && previous.regrows && previous.current()
					&& (draw.type == Material.WATER_CAULDRON || draw.type == Material.POWDER_SNOW_CAULDRON)
					&& previous.dried.equals(draw.data) ? previous.original : draw.data.clone();
			upperData = draw.upperData == null ? null : draw.upperData.clone();
			dried = draw.dried == null ? Material.AIR.createBlockData() : draw.dried.clone();
			regrows = draw.isStarted();
			physical = draw.physical;
			owner = regrows ? draw : null;
			register(root);
			if (upper != null) register(upper);
		}

		private void register(Cell cell) {
			Claim old = at(cell);
			if (old != null) old.forget();
			CLAIMS.remove(cell); // WeakHashMap.put would retain an older equal key.
			CLAIMS.put(cell, new WeakReference<>(this));
		}

		boolean current() {
			var policy = BloodGate.PlantRegrowth_current;
			while (policy.probe > 0) {
			    policy = policy.observe(switch (policy.probe) {
			        case 1 -> at(root) == this;
			        case 2 -> upper == null;
			        case 3 -> at(upper) == this;
			        default -> throw new IllegalStateException("Unknown cast observation");
			    });
			}
			return policy.accept();
		}

		void forget() {
			if (at(root) == this) CLAIMS.remove(root);
			var liveBranch777 = BloodGate.PlantRegrowth_forget_branch1.observe(upper != null);
			if (liveBranch777.probe == 2) liveBranch777 = liveBranch777.observe(at(upper) == this);
			if (liveBranch777.accept()) CLAIMS.remove(upper);
			PARKED.remove(this);
			owner = null;
		}

		void restore() {
			if (!current()) return;
			Block lower = root.loadedBlock();
			Block top = upper == null ? null : upper.loadedBlock();
			var gate2983 = BloodGate.PlantRegrowth_restore_gate1.observe(lower == null);
			if (gate2983.probe == 2) gate2983 = gate2983.observe(upper != null);
			if (gate2983.probe == 3) gate2983 = gate2983.observe(top == null);
			if (gate2983.probe == 4) gate2983 = gate2983.observe(DEBITING.containsKey(lower));
			if (gate2983.probe == 5) gate2983 = gate2983.observe(available(lower));
			if (gate2983.probe == 6) gate2983 = gate2983.observe(top != null);
			if (gate2983.probe == 7) gate2983 = gate2983.observe(available(top));
			if (gate2983.accept()) {
				PARKED.add(this);
				return;
			}
			if (!physical) forget();
			BlockData lowerState = lower.getBlockData();
			int action = BloodRules.roots_restore(physical, !physical && original.equals(lowerState),
					!physical && (top == null || upperData.equals(top.getBlockData())),
					dried.equals(lowerState), !physical && ElementalAbility.isAir(lower.getType()),
					!physical && (top == null || ElementalAbility.isAir(top.getType())),
					top == null || top.getType() == Material.AIR,
					physical && (original.getMaterial().isSolid() || top != null && upperData.getMaterial().isSolid()));
			var gate2984 = BloodGate.PlantRegrowth_restore_gate2.observe(action == 3);
			if (gate2984.probe == 2) gate2984 = gate2984.observe(original.getMaterial().isSolid());
			if (gate2984.probe == 3) gate2984 = gate2984.observe(livingBodyIn(lower));
			if (gate2984.probe == 4) gate2984 = gate2984.observe(top != null);
			if (gate2984.probe == 5) gate2984 = gate2984.observe(upperData.getMaterial().isSolid());
			if (gate2984.probe == 6) gate2984 = gate2984.observe(livingBodyIn(top));
			if (gate2984.accept()) {
				PARKED.add(this);
				return;
			}
			if (physical) forget();
			if (action == 0) return;
			if (action == 1) {
				GeneralMethods.dropItems(lower, GeneralMethods.getDrops(lower, original.getMaterial(), original));
				return;
			}
			lower.setBlockData(original, !physical && top == null);
			if (top != null) top.setBlockData(upperData, false);
		}
	}

	/** Grass spreading into spent soil must not refill a plant draw ahead of its timer. */
	public static boolean awaitingRegrowth(Block block) {
		Claim claim = at(Cell.at(block));
		var decision1424 = BloodGate.PlantRegrowth_awaitingRegrowth_decision1.observe(claim != null);
		if (decision1424.probe == 2) decision1424 = decision1424.observe(claim.physical);
		if (decision1424.probe == 3) decision1424 = decision1424.observe(claim.regrows);
		if (decision1424.probe == 4) decision1424 = decision1424.observe(claim.current());
		if (decision1424.probe == 5) decision1424 = decision1424.observe(claim.dried.equals(block.getBlockData()));
		return decision1424.accept();
	}

	/** Called only for accepted external edits, even if the new block data looks identical. */
	public static void edited(Block block) {
		Block root = DEBITING.get(block);
		if (root != null) INVALIDATED.add(root);
		Claim claim = at(Cell.at(block));
		if (claim == null) return;
		PlantRegrowth owner = claim.owner;
		claim.forget();
		if (owner != null) owner.remove();
	}

	/** Only a cast's own unchanged extraction can be crossed during its intake. */
	public static boolean extracted(CoreAbility ability, Block block) {
		var cells = EXTRACTED.get(ability);
		var gate2985 = BloodGate.PlantRegrowth_extracted_gate1.observe(cells == null);
		if (gate2985.probe == 2) gate2985 = gate2985.observe(ability.isRemoved());
		if (gate2985.accept()) return false;
		Cell cell = Cell.at(block);
		Claim claim = cells.get(cell);
		return claim != null && claim.current()
				&& unchanged(block, cell.equals(claim.root) ? claim.dried : Material.AIR.createBlockData());
	}

	private static void scheduleDrying(CoreAbility ability, java.util.Map<Block, BlockData> written) {
		long now = getCurrentTick();
		var cells = EXTRACTED.computeIfAbsent(ability, ignored -> new java.util.LinkedHashMap<>());
		int index = 0;
        long[] deadlines = new long[written.size()];
        int visualTicks = BloodRules.grove_schedule(now, deadlines.length, deadlines);
        if (visualTicks < 0) throw new IllegalStateException("Incomplete plant drying schedule");
		for (Block block : written.keySet()) {
			Cell cell = Cell.at(block);
			Claim claim = at(cell);
			if (claim == null) continue;
			cells.put(cell, claim);
			if (!BloodTuning.Quota_PlantRegrowth_cells.retain(cells.size())) cells.pollFirstEntry();
			long due = deadlines[index++];
			// A patch has a single visual cue. Keep the two-cells-per-tick payment timing.
			var liveBranch778 = BloodGate.PlantRegrowth_scheduleDrying_branch1.observe(index == 1);
			if (liveBranch778.probe == 2) liveBranch778 = liveBranch778.observe(ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled"));
			if (liveBranch778.probe == 3) liveBranch778 = liveBranch778.observe(ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Particles"));
			if (liveBranch778.accept()) {
				com.projectsevenhavens.util.SourceFocus.water(ability.getPlayer(), block, claim.original.getMaterial(),
						visualTicks);
			}
			Drying last = DRYING.get(ability);
			int queue = BloodRules.grove_pending(PENDING.size(), due, last != null, last == null ? 0 : last.until());
			if (queue == 0) continue;
			PENDING.add(due);
			if (queue == 2) DRYING.put(ability, new Drying(cell.world(), due));
		}
	}

	public static void progressDrying() {
		long now = getCurrentTick();
		while (!PENDING.isEmpty() && PENDING.peek() <= now) PENDING.remove();
		int budget = BloodRules.grove_parked(now, lastParkedTick, PARKED.size());
		if (budget < 0) return;
		lastParkedTick = now;
		long millis = System.currentTimeMillis();
		for (int left = budget; left > 0 && !PARKED.isEmpty(); left--) {
			Claim claim = PARKED.removeFirst();
			if (millis >= claim.due) claim.restore();
			else PARKED.add(claim);
		}
	}

	/** Checked by the shared tick loop before progression and sustained stamina. */
	public static boolean drying(CoreAbility ability) {
		Drying wave = DRYING.get(ability);
		if (wave == null) return false;
		progressDrying();
		Player owner = ability.getPlayer();
		long tick = getCurrentTick();
		long checks = BloodRules.finalpetals_drying(tick, wave.until(), owner != null);
		boolean live = checks != 0;
		while (live && checks != 0) {
			live = switch ((int) (checks & 15)) {
				case 1 -> !ability.isRemoved();
				case 2 -> owner != null;
				case 3 -> owner.isOnline();
				case 4 -> !owner.isDead();
				case 5 -> wave.world().equals(owner.getWorld().getUID());
				case 6 -> ability.getBendingPlayer() == com.projectsevenhavens.BendingPlayer.getBendingPlayer(owner);
				default -> throw new IllegalStateException("Unknown drying check");
			};
			checks >>>= 4;
		}
		if (!live) {
			DRYING.remove(ability);
			return false;
		}
		return true;
	}

	public static void clearDrying() {
		PENDING.clear();
		DRYING.clear();
		EXTRACTED.clear();
		for (Claim claim : java.util.List.copyOf(PARKED)) claim.restore();
		PARKED.clear();
		CLAIMS.clear();
		lastParkedTick = Long.MIN_VALUE;
	}

	public PlantRegrowth(final Player player, final Block block) {
		this(player, block, false, true, false);
	}

    // Separate probe lists for the source, a distinct root, the upper half
    // and the final root recheck. Region callbacks may change the next probe.
    private static final int[] DRAIN_CHECKS = new int[4];
    private static final int UPPER_OFFSET = BloodRules.growvine_drain(DRAIN_CHECKS);

    private static boolean inspectDrain(CoreAbility ability, Block block, Block root, int checks) {
        for (; checks != 0; checks >>>= 4) {
            switch (checks & 15) {
                case 1 -> { if (!available(block)) return false; }
                case 2 -> { if (RegionProtection.isRegionProtected(ability, block.getLocation())) return false; }
                case 3 -> { if (!loaded(block)) return false; }
                case 4 -> { if (WaterSourceVolume.isIceMaterial(block.getType())) return false; }
                case 5 -> {
                    if (block.getType() != root.getType() || !(block.getBlockData() instanceof Bisected other)
                            || other.getHalf() != Bisected.Half.TOP) return false;
                }
                default -> throw new IllegalStateException("Unknown plant source probe");
            }
        }
        return true;
    }

    public static boolean canDrain(CoreAbility ability, Block source) {
        if (!inspectDrain(ability, source, source, DRAIN_CHECKS[0])) return false;
        Block root = rootOf(source);
        var gate2986 = BloodGate.PlantRegrowth_canDrain_gate1.observe(root.equals(source));
        if (gate2986.probe == 2) gate2986 = gate2986.observe(inspectDrain(ability, root, root, DRAIN_CHECKS[1]));
        if (gate2986.accept()) return false;
        if (root.getBlockData() instanceof Bisected half && isDoubleHeightPlant(root.getType())) {
            var gate2987 = BloodGate.PlantRegrowth_canDrain_gate2.observe(half.getHalf() != Bisected.Half.BOTTOM);
            if (gate2987.probe == 2) gate2987 = gate2987.observe(root.getY() + UPPER_OFFSET >= root.getWorld().getMaxHeight());
            if (gate2987.accept()) return false;
            Block upper = root.getRelative(BlockFace.UP);
            if (!inspectDrain(ability, upper, root, DRAIN_CHECKS[2])) return false;
        }
        return inspectDrain(ability, root, root, DRAIN_CHECKS[3]);
    }

    public static Block rootOf(Block source) {
        if (source.getBlockData() instanceof Bisected half) {
            var liveBranch779 = BloodGate.PlantRegrowth_rootOf_branch1.observe(half.getHalf() == Bisected.Half.TOP);
            if (liveBranch779.probe == 2) liveBranch779 = liveBranch779.observe(isDoubleHeightPlant(source.getType()));
            if (liveBranch779.accept()) {
			if (source.getY() <= source.getWorld().getMinHeight()) return source;
			Block lower = source.getRelative(BlockFace.DOWN);
            if (lower.getType() == source.getType() && lower.getBlockData() instanceof Bisected other
                    && other.getHalf() == Bisected.Half.BOTTOM) return lower;
        }
        }
        return source;
    }

    public static boolean drain(CoreAbility ability, Block source, boolean physics) {
        return drainAll(ability, java.util.List.of(source), physics, () -> true);
    }

    public static boolean drainAll(CoreAbility ability, java.util.List<Block> sources, boolean physics,
            java.util.function.BooleanSupplier commit) {
        return drainAll(ability, sources, physics, commit, null);
    }

    private record Ignition(Block source, java.util.function.Predicate<Block> permitted, Runnable place) {}

    /** Snapshot the plant before clearing it. The temporary flame itself must revert to air. */
    public static boolean burn(FireAbility ability, Block source, java.util.function.Predicate<Block> permitted, Runnable place) {
        var gate2988 = BloodGate.PlantRegrowth_burn_gate1.observe(FireAbility.canFireGrief());
        if (gate2988.probe == 2) gate2988 = gate2988.observe(loaded(source));
        if (gate2988.probe == 3) gate2988 = gate2988.observe(ElementalAbility.isPlant(source));
        if (gate2988.probe == 4) gate2988 = gate2988.observe(ElementalAbility.isSnow(source));
        if (gate2988.accept()) return false;
        return drainAll(ability, java.util.List.of(source), false, () -> true, new Ignition(source, permitted, place));
    }

    private static boolean drainAll(CoreAbility ability, java.util.List<Block> sources, boolean physics,
            java.util.function.BooleanSupplier commit, Ignition ignition) {
        var gate2989 = BloodGate.PlantRegrowth_drainAll_gate1.observe(org.bukkit.Bukkit.isPrimaryThread());
        if (gate2989.probe == 2) gate2989 = gate2989.observe(sources.isEmpty());
        if (gate2989.probe == 3) gate2989 = gate2989.observe(ability.getPlayer() == null);
        if (gate2989.accept()) return false;
        var roots = new java.util.LinkedHashSet<Block>();
        var before = new java.util.LinkedHashMap<Block, BlockData>();
        var transaction = new java.util.HashMap<Block, Block>();
        for (Block source : sources) {
            if (!loaded(source) || source.getWorld() != ability.getPlayer().getWorld()) return false;
            Block root = rootOf(source);
            var gate2990 = BloodGate.PlantRegrowth_drainAll_gate2.observe(roots.add(root));
            if (gate2990.probe == 2) gate2990 = gate2990.observe(snapshot(before, root));
            if (gate2990.accept()) return false;
            transaction.put(root, root);
            if (isDoubleHeightPlant(root.getType()) && root.getBlockData() instanceof Bisected half) {
                var gate2991 = BloodGate.PlantRegrowth_drainAll_gate3.observe(half.getHalf() != Bisected.Half.BOTTOM);
                if (gate2991.probe == 2) gate2991 = gate2991.observe(root.getY() + 1 >= root.getWorld().getMaxHeight());
                if (gate2991.accept()) return false;
                Block upper = root.getRelative(BlockFace.UP);
                if (upper.getType() != root.getType() || !(upper.getBlockData() instanceof Bisected other)
                        || other.getHalf() != Bisected.Half.TOP || !snapshot(before, upper)) return false;
                transaction.put(upper, root);
            }
        }
        if (!java.util.Collections.disjoint(DEBITING.keySet(), before.keySet())) return false;
        DEBITING.putAll(transaction);
        var prepared = new java.util.ArrayList<PlantRegrowth>(roots.size());
        var written = new java.util.LinkedHashMap<Block, BlockData>();
        TempBlock flame = null;
        boolean accepted = false;
        try {
            for (Block root : roots) {
                var gate2992 = BloodGate.PlantRegrowth_drainAll_gate4.observe(canDrain(ability, root));
                if (gate2992.probe == 2) gate2992 = gate2992.observe(unchanged(root, before.get(root)));
                if (gate2992.accept()) return false;
                var staged = new PlantRegrowth(ability.getPlayer(), root, true, physics, true);
                prepared.add(staged);
                var gate2993 = BloodGate.PlantRegrowth_drainAll_gate5.observe(staged.regrowTime > 0);
                if (gate2993.probe == 2) gate2993 = gate2993.observe(staged.isStarted());
                if (gate2993.probe == 3) gate2993 = gate2993.observe(staged.isRemoved());
                if (gate2993.accept()) return false;
                staged.dried = staged.dryResult(ignition == null);
            }
            // Resolve all permission and start callbacks before touching the first physical cell.
            if (ability.isRemoved() || !prepared.stream().allMatch(draw -> draw.sourceUnchanged(ability))) return false;
            if (ignition != null && (!FireAbility.canFireGrief() || before.keySet().stream().anyMatch(cell ->
                    !loaded(cell) || !ignition.permitted().test(cell)) || ability.isRemoved())) return false;
            for (var entry : before.entrySet()) if (!unchanged(entry.getKey(), entry.getValue())) return false;
            int[] paired = new int[prepared.size()];
            for (int i = 0; i < paired.length; i++) paired[i] = prepared.get(i).upperData == null ? 0 : 1;
            int[] cells = new int[4 * paired.length + 1];
            int split = BloodRules.grove_debit(paired, ignition != null,
                    ability instanceof com.projectsevenhavens.ability.WaterAbility, cells);
            if (split < 0) return false;
            for (int i = 1; i < 2 * split - 1; i++) {
                int id = cells[i];
                PlantRegrowth draw = prepared.get(Math.abs(id) - 1);
                Block cell = id < 0 ? draw.block.getRelative(BlockFace.UP) : draw.block;
                BlockData after = id < 0 ? Material.AIR.createBlockData() : draw.dried;
                if (i < split ? occupied(cell, after) : !write(cell, after, before, written)) return false;
            }
            var gate2994 = BloodGate.PlantRegrowth_drainAll_gate6.observe(ability.isRemoved());
            if (gate2994.probe == 2) gate2994 = gate2994.observe(commit.getAsBoolean());
            if (gate2994.probe == 3) gate2994 = gate2994.observe(ability.isRemoved());
            if (gate2994.probe == 4) gate2994 = gate2994.observe(prepared.stream().anyMatch(PlantRegrowth::isRemoved));
            if (gate2994.accept()) return false;
            for (var entry : written.entrySet()) if (!unchanged(entry.getKey(), entry.getValue())) return false;
            if (cells[0] == 0) {
                ignition.place().run();
                Block source = ignition.source();
                var gate2995 = BloodGate.PlantRegrowth_drainAll_gate7.observe(loaded(source));
                if (gate2995.probe == 2) gate2995 = gate2995.observe(FireAbility.getFlameSource(source) != ability);
                if (gate2995.accept()) return false;
                flame = TempBlock.get(source);
                var gate2996 = BloodGate.PlantRegrowth_drainAll_gate8.observe(flame == null);
                if (gate2996.probe == 2) gate2996 = gate2996.observe(flame.isExposed());
                if (gate2996.probe == 3) gate2996 = gate2996.observe(flame.getState().getType() != Material.AIR);
                if (gate2996.probe == 4) gate2996 = gate2996.observe(INVALIDATED.contains(DEBITING.get(source)));
                if (gate2996.probe == 5) gate2996 = gate2996.observe(ability.isRemoved());
                if (gate2996.probe == 6) gate2996 = gate2996.observe(prepared.stream().anyMatch(PlantRegrowth::isRemoved));
                if (gate2996.accept()) return false;
                for (var entry : written.entrySet()) {
                    var gate2997 = BloodGate.PlantRegrowth_drainAll_gate9.observe(source.equals(entry.getKey()));
                    if (gate2997.probe == 2) gate2997 = gate2997.observe(unchanged(entry.getKey(), entry.getValue()));
                    if (gate2997.accept()) return false;
                }
            }
            accepted = true;
            for (PlantRegrowth draw : prepared) {
                draw.claim = new Claim(draw);
                draw.applied = true;
            }
            if (cells[0] == 1) scheduleDrying(ability, written);
            else if (cells[0] == 2) for (PlantRegrowth draw : prepared) emitDrying(draw.block);
            return true;
        } finally {
            try {
                if (!accepted) {
                    var gate2998 = BloodGate.PlantRegrowth_drainAll_gate10.observe(flame != null);
                    if (gate2998.probe == 2) gate2998 = gate2998.observe(INVALIDATED.contains(DEBITING.get(flame.getBlock())));
                    if (gate2998.probe == 3) gate2998 = gate2998.observe(flame.isExposed());
                    if (gate2998.accept()) {
                        flame.revertBlock();
                    }
                    // Undo only the exact states written here, never a later change or another TempBlock.
                    for (var entry : new java.util.ArrayList<>(written.entrySet()).reversed()) {
                        Block cell = entry.getKey();
                        if (unchanged(cell, entry.getValue())) cell.setBlockData(before.get(cell), false);
                    }
                    for (PlantRegrowth draw : prepared) {
                        var liveBranch780 = BloodGate.PlantRegrowth_drainAll_branch1.observe(draw.isStarted());
                        if (liveBranch780.probe == 2) liveBranch780 = liveBranch780.observe(draw.isRemoved());
                        if (liveBranch780.accept()) draw.remove();
                    }
                }
            } finally {
                DEBITING.keySet().removeAll(before.keySet());
                INVALIDATED.removeAll(roots);
            }
        }
    }

    private static boolean loaded(Block cell) {
        return Bukkit.getWorld(cell.getWorld().getUID()) == cell.getWorld()
                && cell.getWorld().isChunkLoaded(cell.getX() >> 4, cell.getZ() >> 4)
                && cell.getY() >= cell.getWorld().getMinHeight() && cell.getY() < cell.getWorld().getMaxHeight();
    }

    private static boolean available(Block cell) {
        var policy = BloodGate.PlantRegrowth_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> loaded(cell);
                case 2 -> TempBlock.isTempBlock(cell);
                case 3 -> TempBlock.hasRecoveryRecord(cell);
                case 4 -> INVALIDATED.contains(DEBITING.get(cell));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean snapshot(java.util.Map<Block, BlockData> before, Block cell) {
        var policy = BloodGate.PlantRegrowth_snapshot;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> available(cell);
                case 2 -> cell.getState() instanceof org.bukkit.block.TileState;
                case 3 -> before.putIfAbsent(cell, cell.getBlockData()) == null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean unchanged(Block cell, BlockData state) {
        var policy = BloodGate.PlantRegrowth_unchanged;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> available(cell);
                case 2 -> cell.getBlockData().equals(state);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean write(Block cell, BlockData after, java.util.Map<Block, BlockData> before,
            java.util.Map<Block, BlockData> written) {
        var gate2999 = BloodGate.PlantRegrowth_write_gate1.observe(unchanged(cell, before.get(cell)));
        if (gate2999.probe == 2) gate2999 = gate2999.observe(after.equals(before.get(cell)));
        if (gate2999.accept()) return false;
        written.put(cell, after);
        cell.setBlockData(after, false);
        return unchanged(cell, after);
    }

    private static boolean occupied(Block cell, BlockData after) {
        var gate3000 = BloodGate.PlantRegrowth_occupied_gate1.observe(after.getMaterial().isAir());
        if (gate3000.probe == 2) gate3000 = gate3000.observe(cell.getCollisionShape().getBoundingBoxes().isEmpty());
        if (gate3000.accept()) return false;
        return livingBodyIn(cell);
    }

    // At regrowth the spent cell may be air. Check the space the solid will reclaim.
    private static boolean livingBodyIn(Block cell) {
        var bounds = org.bukkit.util.BoundingBox.of(cell).expand(-1e-7);
        return !cell.getWorld().getNearbyEntities(bounds,
                entity -> entity instanceof org.bukkit.entity.LivingEntity && entity.isValid() && !entity.isDead()).isEmpty();
    }

    private boolean sourceUnchanged(CoreAbility ability) {
        var policy = BloodGate.PlantRegrowth_sourceUnchanged;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> block.getWorld() == ability.getPlayer().getWorld();
                case 3 -> unchanged(block, data);
                case 4 -> canDrain(ability, block);
                case 5 -> upperData == null;
                case 6 -> unchanged(block.getRelative(BlockFace.UP), upperData);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
	private PlantRegrowth(final Player player, final Block block, boolean waterSource, boolean physics, boolean staged) {
		super(player);

        this.physical = waterSource;
		this.regrowTime = getConfig().getLong("Abilities.Water.Plantbending.RegrowTime");
		int action = BloodRules.finalpetals_claim(this.regrowTime, waterSource, staged);
		if (action != 0) {
			this.block = block;
			this.type = block.getType();
			this.data = block.getBlockData();

			if (this.data instanceof Bisected half && isDoubleHeightPlant(this.type)) {
				final boolean isUpper = half.getHalf() == Bisected.Half.TOP;
				final Block other = block.getRelative(isUpper ? BlockFace.DOWN : BlockFace.UP);
				if (other.getType() == this.type && other.getBlockData() instanceof Bisected otherHalf
						&& half.getHalf() != otherHalf.getHalf()) {
					final Block upper = isUpper ? block : other;
					this.block = isUpper ? other : block;
					this.data = this.block.getBlockData();
					this.upperData = upper.getBlockData();
				}
			}

			long deadline = BloodRules.roots_deadline(System.currentTimeMillis(), regrowTime);
			if (deadline > 0) {
				this.time = deadline;
				this.start(false);
				if (!this.isStarted()) {
					return;
				}
			}
            if (action == 1) {
                var gate3001 = BloodGate.PlantRegrowth_PlantRegrowth_gate1.observe(unchanged(this.block, data));
                if (gate3001.probe == 2) gate3001 = gate3001.observe(upperData != null);
                if (gate3001.probe == 3) gate3001 = gate3001.observe(unchanged(this.block.getRelative(BlockFace.UP), upperData));
                if (gate3001.accept()) {
                    remove();
                    return;
                }
                if (upperData != null) {
                    dried = Material.AIR.createBlockData();
                    this.block.getRelative(BlockFace.UP).setBlockData(dried, false);
                    this.block.setBlockData(dried, false);
                }
                claim = new Claim(this);
                applied = true;
            }
        }
    }

    private BlockData dryResult(boolean waterSource) {
        var decision1425 = BloodGate.PlantRegrowth_dryResult_decision1.observe(waterSource);
        if (decision1425.probe == 2) decision1425 = decision1425.observe(ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled"));
        boolean showDry = decision1425.accept();
        var decision1426 = BloodGate.PlantRegrowth_dryResult_decision2.observe(type == Material.WATER_CAULDRON);
        if (decision1426.probe == 2) decision1426 = decision1426.observe(type == Material.POWDER_SNOW_CAULDRON);
        boolean cauldron = decision1426.accept();
        int level = cauldron && data instanceof org.bukkit.block.data.Levelled water ? water.getLevel() : -1;
        int result = BloodRules.plant_dry(waterSource, showDry,
                data instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged(),
                type == Material.GRASS_BLOCK, Tag.LOGS.isTagged(type), cauldron, level,
                type == Material.WET_SPONGE, type == Material.MUD, type == Material.MUDDY_MANGROVE_ROOTS);
        return switch (result) {
            case 0 -> Material.AIR.createBlockData();
            case 1 -> {
                var dry = (org.bukkit.block.data.Waterlogged) data.clone();
                dry.setWaterlogged(false);
                yield dry;
            }
            case 2 -> Material.SPONGE.createBlockData();
            case 3 -> Material.DIRT.createBlockData();
            case 4 -> Material.MANGROVE_ROOTS.createBlockData();
            case 5 -> Material.CAULDRON.createBlockData();
            case 6 -> {
                var dry = (org.bukkit.block.data.Levelled) data.clone();
                dry.setLevel(level - 1);
                yield dry;
            }
            case 7 -> dryData();
            default -> throw new IllegalStateException("Unknown plant drying result");
        };
    }

	private static void emitDrying(Block block) {
		var gate3002 = BloodGate.PlantRegrowth_emitDrying_gate1.observe(loaded(block));
		if (gate3002.probe == 2) gate3002 = gate3002.observe(ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled"));
		if (gate3002.probe == 3) gate3002 = gate3002.observe(ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Particles"));
		if (gate3002.accept()) return;
		Location at = block.getLocation().add(.5, 1.04, .5);
		block.getWorld().spawnParticle(Particle.SPLASH, at, 6, .32, .09, .32, .02);
		block.getWorld().spawnParticle(Particle.FALLING_WATER, at, 3, .35, .13, .35, 0);
	}
	private BlockData dryData() {
		org.bukkit.block.data.Orientable strippedData = null;
		if (this.data instanceof org.bukkit.block.data.Orientable wood) {
			Material stripped = Material.matchMaterial("STRIPPED_" + this.type.name());
			if (stripped != null && stripped.createBlockData() instanceof org.bukkit.block.data.Orientable dry) {
				dry.setAxis(wood.getAxis());
				strippedData = dry;
			}
		}
		boolean flower = plantKind(this.type) == 2;
		return switch (BloodRules.roots_debris(strippedData != null, Tag.LEAVES.isTagged(type),
				type == Material.GRASS_BLOCK, type == Material.MOSS_BLOCK, Tag.SAPLINGS.isTagged(type), flower)) {
			case 1 -> strippedData;
			case 2 -> Material.MANGROVE_ROOTS.createBlockData();
			case 3 -> Material.DIRT.createBlockData();
			case 4 -> Material.DEAD_BUSH.createBlockData();
			case 0 -> Material.AIR.createBlockData();
			default -> throw new IllegalStateException("Unknown dried plant form");
		};
	}

	private static final Map<Material, Integer> PLANT_KINDS = new java.util.concurrent.ConcurrentHashMap<>();

	private static int plantKind(Material type) {
		return PLANT_KINDS.computeIfAbsent(type, material ->
				BloodRules.finalpetals_kind(material.name().chars().toArray()));
	}

	private static boolean isDoubleHeightPlant(final Material type) {
		return plantKind(type) != 0;
	}

	@Override
	public void remove() {
        var gate3003 = BloodGate.PlantRegrowth_remove_gate1.observe(closing);
        if (gate3003.probe == 2) gate3003 = gate3003.observe(isRemoved());
        if (gate3003.accept()) return;
        closing = true;
		super.remove();
		var gate3004 = BloodGate.PlantRegrowth_remove_gate2.observe(this.block == null);
		if (gate3004.probe == 2) gate3004 = gate3004.observe(this.applied);
		if (gate3004.probe == 3) gate3004 = gate3004.observe(this.isStarted());
		if (gate3004.accept()) {
			return;
		}
		boolean current = claim != null && claim.current();
		int action = BloodRules.grove_claim(true, applied, current, current && loaded(block), 0, time);
		if (action == 0) return;
		claim.owner = null;
		claim.due = time;
		if (action == 1) PARKED.add(claim);
		else claim.restore();
	}

	@Override
	public void progress() {
		var decision1427 = BloodGate.PlantRegrowth_progress_decision1.observe(applied);
		if (decision1427.probe == 2) decision1427 = decision1427.observe(claim != null);
		if (decision1427.probe == 3) decision1427 = decision1427.observe(claim.current());
		boolean current = decision1427.accept();
		var decision1428 = BloodGate.PlantRegrowth_progress_decision2.observe(current);
		if (decision1428.probe == 2) decision1428 = decision1428.observe(loaded(block));
		boolean present = decision1428.accept();
		if (BloodRules.grove_claim(false, applied, current, present, present ? System.currentTimeMillis() : 0, time) < 0) remove();
	}

	@Override
	public String getName() {
		return "PlantRegrowth";
	}

	@Override
	public Location getLocation() {
		return this.block != null ? this.block.getLocation() : null;
	}

	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PlantRegrowth.isHiddenAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.PlantRegrowth.getCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PlantRegrowth.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.PlantRegrowth.isHarmlessAbility;
	}

	public BlockData getData() {
		return this.data;
	}

	public void setData(final BlockData data) {
		this.data = data;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getRegrowTime() {
		return this.regrowTime;
	}

	public void setRegrowTime(final long regrowTime) {
		this.regrowTime = regrowTime;
	}

	public Material getType() {
		return this.type;
	}

	public void setType(final Material type) {
		this.type = type;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

}
