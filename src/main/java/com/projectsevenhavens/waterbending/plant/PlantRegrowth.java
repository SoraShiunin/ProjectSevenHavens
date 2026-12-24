package com.projectsevenhavens.waterbending.plant;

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
	private static final int MAX_PENDING_CELLS = 1024;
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
			return at(root) == this && (upper == null || at(upper) == this);
		}

		void forget() {
			if (at(root) == this) CLAIMS.remove(root);
			if (upper != null && at(upper) == this) CLAIMS.remove(upper);
			PARKED.remove(this);
			owner = null;
		}

		void restore() {
			if (!current()) return;
			Block lower = root.loadedBlock();
			Block top = upper == null ? null : upper.loadedBlock();
			if (lower == null || upper != null && top == null || DEBITING.containsKey(lower)
					|| !available(lower) || top != null && !available(top)) {
				PARKED.add(this);
				return;
			}
			if (!physical) {
				// Legacy constructor callers clear the plant themselves after taking the snapshot.
				forget();
				if (original.equals(lower.getBlockData()) && (top == null || upperData.equals(top.getBlockData()))) return;
				if (!ElementalAbility.isAir(lower.getType()) && !dried.equals(lower.getBlockData())
						|| top != null && !ElementalAbility.isAir(top.getType())) {
					GeneralMethods.dropItems(lower, GeneralMethods.getDrops(lower, original.getMaterial(), original));
				} else {
					lower.setBlockData(original, top == null);
					if (top != null) top.setBlockData(upperData, false);
				}
				return;
			}
			if (!dried.equals(lower.getBlockData()) || top != null && top.getType() != Material.AIR) {
				forget();
				return;
			}
			if (original.getMaterial().isSolid() && occupied(lower, original)
					|| top != null && upperData.getMaterial().isSolid() && occupied(top, upperData)) {
				PARKED.add(this);
				return;
			}
			forget();
			lower.setBlockData(original, false);
			if (top != null) top.setBlockData(upperData, false);
		}
	}

	/** Grass spreading into spent soil must not refill a plant draw ahead of its timer. */
	public static boolean awaitingRegrowth(Block block) {
		Claim claim = at(Cell.at(block));
		return claim != null && claim.physical && claim.regrows && claim.current()
				&& claim.dried.equals(block.getBlockData());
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
		if (cells == null || ability.isRemoved()) return false;
		Cell cell = Cell.at(block);
		Claim claim = cells.get(cell);
		return claim != null && claim.current()
				&& unchanged(block, cell.equals(claim.root) ? claim.dried : Material.AIR.createBlockData());
	}

	private static void scheduleDrying(CoreAbility ability, java.util.Map<Block, BlockData> written) {
		long now = getCurrentTick();
		var cells = EXTRACTED.computeIfAbsent(ability, ignored -> new java.util.LinkedHashMap<>());
		int index = 0;
		for (Block block : written.keySet()) {
			Cell cell = Cell.at(block);
			Claim claim = at(cell);
			if (claim == null) continue;
			cells.put(cell, claim);
			if (cells.size() > 512) cells.pollFirstEntry();
			long due = now + 1 + index++ / 2;
			// A patch has a single visual cue. Keep the two-cells-per-tick payment timing.
			if (index == 1 && ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled")
					&& ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Particles")) {
				com.projectsevenhavens.util.SourceFocus.water(ability.getPlayer(), block, claim.original.getMaterial(),
						Math.max(6, Math.ceilDiv(written.size(), 2)));
			}
			if (PENDING.size() >= MAX_PENDING_CELLS) continue;
			PENDING.add(due);
			Drying last = DRYING.get(ability);
			if (last == null || last.until() < due) DRYING.put(ability, new Drying(cell.world(), due));
		}
	}

	public static void progressDrying() {
		long now = getCurrentTick();
		while (!PENDING.isEmpty() && PENDING.peek() <= now) PENDING.remove();
		if (lastParkedTick == now) return;
		lastParkedTick = now;
		long millis = System.currentTimeMillis();
		for (int left = Math.min(32, PARKED.size()); left > 0 && !PARKED.isEmpty(); left--) {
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
		if (getCurrentTick() >= wave.until() || ability.isRemoved() || owner == null || !owner.isOnline() || owner.isDead()
				|| !wave.world().equals(owner.getWorld().getUID())
				|| ability.getBendingPlayer() != com.projectsevenhavens.BendingPlayer.getBendingPlayer(owner)) {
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

    public static boolean canDrain(CoreAbility ability, Block source) {
		if (!available(source) || RegionProtection.isRegionProtected(ability, source.getLocation()) || !loaded(source)
				|| WaterSourceVolume.isIceMaterial(source.getType())) return false;
        Block root = rootOf(source);
        if (!root.equals(source) && (!available(root) || RegionProtection.isRegionProtected(ability, root.getLocation())
                || !loaded(root))) return false;
        if (root.getBlockData() instanceof Bisected half && isDoubleHeightPlant(root.getType())) {
			if (half.getHalf() != Bisected.Half.BOTTOM || root.getY() + 1 >= root.getWorld().getMaxHeight()) return false;
			Block upper = root.getRelative(BlockFace.UP);
            if (!available(upper) || upper.getType() != root.getType() || !(upper.getBlockData() instanceof Bisected other)
                    || other.getHalf() != Bisected.Half.TOP || RegionProtection.isRegionProtected(ability, upper.getLocation())
                    || !available(upper)) return false;
        }
        return available(root);
    }

    public static Block rootOf(Block source) {
        if (source.getBlockData() instanceof Bisected half && half.getHalf() == Bisected.Half.TOP
                && isDoubleHeightPlant(source.getType())) {
			if (source.getY() <= source.getWorld().getMinHeight()) return source;
			Block lower = source.getRelative(BlockFace.DOWN);
            if (lower.getType() == source.getType() && lower.getBlockData() instanceof Bisected other
                    && other.getHalf() == Bisected.Half.BOTTOM) return lower;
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
        if (!FireAbility.canFireGrief() || !loaded(source)
                || !ElementalAbility.isPlant(source) && !ElementalAbility.isSnow(source)) return false;
        return drainAll(ability, java.util.List.of(source), false, () -> true, new Ignition(source, permitted, place));
    }

    private static boolean drainAll(CoreAbility ability, java.util.List<Block> sources, boolean physics,
            java.util.function.BooleanSupplier commit, Ignition ignition) {
        if (!org.bukkit.Bukkit.isPrimaryThread() || sources.isEmpty() || ability.getPlayer() == null) return false;
        var roots = new java.util.LinkedHashSet<Block>();
        var before = new java.util.LinkedHashMap<Block, BlockData>();
        var transaction = new java.util.HashMap<Block, Block>();
        for (Block source : sources) {
            if (!loaded(source) || source.getWorld() != ability.getPlayer().getWorld()) return false;
            Block root = rootOf(source);
            if (!roots.add(root) || !snapshot(before, root)) return false;
            transaction.put(root, root);
            if (isDoubleHeightPlant(root.getType()) && root.getBlockData() instanceof Bisected half) {
                if (half.getHalf() != Bisected.Half.BOTTOM || root.getY() + 1 >= root.getWorld().getMaxHeight()) return false;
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
                if (!canDrain(ability, root) || !unchanged(root, before.get(root))) return false;
                var staged = new PlantRegrowth(ability.getPlayer(), root, true, physics, true);
                prepared.add(staged);
                if (staged.regrowTime > 0 && (!staged.isStarted() || staged.isRemoved())) return false;
                staged.dried = staged.dryResult(ignition == null);
            }
            // Resolve all permission and start callbacks before touching the first physical cell.
            if (ability.isRemoved() || !prepared.stream().allMatch(draw -> draw.sourceUnchanged(ability))) return false;
            if (ignition != null && (!FireAbility.canFireGrief() || before.keySet().stream().anyMatch(cell ->
                    !loaded(cell) || !ignition.permitted().test(cell)) || ability.isRemoved())) return false;
            for (var entry : before.entrySet()) if (!unchanged(entry.getKey(), entry.getValue())) return false;
            for (PlantRegrowth draw : prepared) {
                if (occupied(draw.block, draw.dried)) return false;
                if (draw.upperData != null && occupied(draw.block.getRelative(BlockFace.UP), Material.AIR.createBlockData())) return false;
            }
            for (PlantRegrowth draw : prepared) {
                if (draw.upperData != null && !write(draw.block.getRelative(BlockFace.UP), Material.AIR.createBlockData(), before, written)) return false;
                if (!write(draw.block, draw.dried, before, written)) return false;
            }
            if (ability.isRemoved() || !commit.getAsBoolean() || ability.isRemoved()
                    || prepared.stream().anyMatch(PlantRegrowth::isRemoved)) return false;
            for (var entry : written.entrySet()) if (!unchanged(entry.getKey(), entry.getValue())) return false;
            if (ignition != null) {
                ignition.place().run();
                Block source = ignition.source();
                if (!loaded(source) || FireAbility.getFlameSource(source) != ability) return false;
                flame = TempBlock.get(source);
                if (flame == null || !flame.isExposed() || flame.getState().getType() != Material.AIR
                        || INVALIDATED.contains(DEBITING.get(source)) || ability.isRemoved()
                        || prepared.stream().anyMatch(PlantRegrowth::isRemoved)) return false;
                for (var entry : written.entrySet()) {
                    if (!source.equals(entry.getKey()) && !unchanged(entry.getKey(), entry.getValue())) return false;
                }
            }
            accepted = true;
            for (PlantRegrowth draw : prepared) {
                draw.claim = new Claim(draw);
                draw.applied = true;
            }
            if (ignition == null) {
                if (ability instanceof com.projectsevenhavens.ability.WaterAbility) scheduleDrying(ability, written);
                else for (PlantRegrowth draw : prepared) emitDrying(draw.block);
            }
            return true;
        } finally {
            try {
                if (!accepted) {
                    if (flame != null && !INVALIDATED.contains(DEBITING.get(flame.getBlock())) && flame.isExposed()) {
                        flame.revertBlock();
                    }
                    // Undo only the exact states written here, never a later change or another TempBlock.
                    for (var entry : new java.util.ArrayList<>(written.entrySet()).reversed()) {
                        Block cell = entry.getKey();
                        if (unchanged(cell, entry.getValue())) cell.setBlockData(before.get(cell), false);
                    }
                    for (PlantRegrowth draw : prepared) if (draw.isStarted() && !draw.isRemoved()) draw.remove();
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
        return loaded(cell) && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell)
                && !INVALIDATED.contains(DEBITING.get(cell));
    }

    private static boolean snapshot(java.util.Map<Block, BlockData> before, Block cell) {
        return available(cell) && !(cell.getState() instanceof org.bukkit.block.TileState)
                && before.putIfAbsent(cell, cell.getBlockData()) == null;
    }

    private static boolean unchanged(Block cell, BlockData state) {
        return available(cell) && cell.getBlockData().equals(state);
    }

    private static boolean write(Block cell, BlockData after, java.util.Map<Block, BlockData> before,
            java.util.Map<Block, BlockData> written) {
        if (!unchanged(cell, before.get(cell)) || after.equals(before.get(cell))) return false;
        written.put(cell, after);
        cell.setBlockData(after, false);
        return unchanged(cell, after);
    }

    private static boolean occupied(Block cell, BlockData after) {
        if (after.getMaterial().isAir() && cell.getCollisionShape().getBoundingBoxes().isEmpty()) return false;
        var bounds = org.bukkit.util.BoundingBox.of(cell).expand(-1e-7);
        return !cell.getWorld().getNearbyEntities(bounds,
                entity -> entity instanceof org.bukkit.entity.LivingEntity && entity.isValid() && !entity.isDead()).isEmpty();
    }

    private boolean sourceUnchanged(CoreAbility ability) {
        return !isRemoved() && block.getWorld() == ability.getPlayer().getWorld()
                && unchanged(block, data) && canDrain(ability, block)
                && (upperData == null || unchanged(block.getRelative(BlockFace.UP), upperData));
    }
	private PlantRegrowth(final Player player, final Block block, boolean waterSource, boolean physics, boolean staged) {
		super(player);

        this.physical = waterSource;
		this.regrowTime = getConfig().getLong("Abilities.Water.Plantbending.RegrowTime");
		if (this.regrowTime > 0 || waterSource) {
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

			if (this.regrowTime > 0) {
				long now = System.currentTimeMillis();
				this.time = now + Math.min(regrowTime, Long.MAX_VALUE - now);
				this.start(false);
				if (!this.isStarted()) {
					return;
				}
			}
            if (!staged) {
                if (!unchanged(this.block, data) || upperData != null && !unchanged(this.block.getRelative(BlockFace.UP), upperData)) {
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
        boolean showDry = waterSource && ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled");
        // Disabling decorative dry blocks must never punch holes through turf or timber.
        return showDry || waterSource && (type == Material.GRASS_BLOCK || Tag.LOGS.isTagged(type)
                || type == Material.WATER_CAULDRON || type == Material.POWDER_SNOW_CAULDRON
                || data instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())
                ? dryData() : Material.AIR.createBlockData();
    }

	private static void emitDrying(Block block) {
		if (!loaded(block) || !ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Enabled")
				|| !ConfigManager.ownerSettings().getBoolean("Abilities.Water.DriedBlocks.Particles")) return;
		Location at = block.getLocation().add(.5, 1.04, .5);
		block.getWorld().spawnParticle(Particle.SPLASH, at, 6, .32, .09, .32, .02);
		block.getWorld().spawnParticle(Particle.FALLING_WATER, at, 3, .35, .13, .35, 0);
	}
	private BlockData dryData() {
		if (this.data instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()) {
			var dry = (org.bukkit.block.data.Waterlogged)wet.clone();
			dry.setWaterlogged(false);
			return dry;
		}
        if (this.type == Material.WET_SPONGE) return Material.SPONGE.createBlockData();
        if (this.type == Material.MUD) return Material.DIRT.createBlockData();
        if (this.type == Material.MUDDY_MANGROVE_ROOTS) return Material.MANGROVE_ROOTS.createBlockData();
        if ((this.type == Material.WATER_CAULDRON || this.type == Material.POWDER_SNOW_CAULDRON)
                && this.data instanceof org.bukkit.block.data.Levelled water) {
            if (water.getLevel() <= 1) return Material.CAULDRON.createBlockData();
            var dry = (org.bukkit.block.data.Levelled) water.clone();
            dry.setLevel(water.getLevel() - 1);
            return dry;
        }
		if (this.data instanceof org.bukkit.block.data.Orientable wood) {
			Material stripped = Material.matchMaterial("STRIPPED_" + this.type.name());
			if (stripped != null && stripped.createBlockData() instanceof org.bukkit.block.data.Orientable dry) {
				dry.setAxis(wood.getAxis());
				return dry;
			}
		}
		if (Tag.LEAVES.isTagged(this.type)) return Material.MANGROVE_ROOTS.createBlockData();
		if (this.type == Material.GRASS_BLOCK || this.type == Material.MOSS_BLOCK) return Material.DIRT.createBlockData();
		if (Tag.SAPLINGS.isTagged(this.type) || switch (this.type) {
			case SUNFLOWER, LILAC, ROSE_BUSH, PEONY, PITCHER_PLANT -> true;
			default -> false;
		}) {
			return Material.DEAD_BUSH.createBlockData();
		}
		return Material.AIR.createBlockData();
	}

	private static boolean isDoubleHeightPlant(final Material type) {
		return switch (type) {
			case TALL_GRASS, LARGE_FERN, SUNFLOWER, LILAC, ROSE_BUSH, PEONY, PITCHER_PLANT, SMALL_DRIPLEAF -> true;
			default -> false;
		};
	}

	@Override
	public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
		super.remove();
		if (this.block == null || !this.applied || !this.isStarted()) {
			return;
		}
		if (claim == null || !claim.current()) return;
		claim.owner = null;
		claim.due = time;
		if (!loaded(block)) PARKED.add(claim);
		else claim.restore();
	}

	@Override
	public void progress() {
		if (applied && (claim == null || !claim.current() || !loaded(block) || time <= System.currentTimeMillis())) remove();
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
		return true;
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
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
