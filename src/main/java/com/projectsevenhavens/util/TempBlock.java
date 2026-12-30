package com.projectsevenhavens.util;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.ElementalPart;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Snowable;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;

public class TempBlock {

	/** Milliseconds to keep a terrain change after its effect ends. Moving cells use their own lifetime. */
	public static long terrainRecoveryTime() {
		return BloodRules.terrain_recovery_time(CoreAbility.getConfig().getLong("Properties.Terrain.RecoveryTime", BloodTuning.Read_Properties_Terrain_RecoveryTime));
	}

	private static final Map<Block, LinkedList<TempBlock>> instances_ = new HashMap<>();
	private record ChunkKey(UUID world, int x, int z) {
		static ChunkKey of(Block block) {
			return new ChunkKey(block.getWorld().getUID(), block.getX() >> 4, block.getZ() >> 4);
		}
	}
	private static final Map<ChunkKey, Set<Block>> BY_CHUNK = new HashMap<>();
	private static final Map<Block, BlockData> DISPLACED = new HashMap<>();
	private static final LinkedHashSet<TempBlock> RETRY = new LinkedHashSet<>();
	private static final ArrayDeque<TempBlock> UNLOAD_CALLBACKS = new ArrayDeque<>();
	/**
	 * Marked for removal. Doesn't do anything right now
	 */
	@Deprecated
	public static Map<Block, TempBlock> instances = new ConcurrentHashMap<>();
	// Tick deadlines survive server hitches. Rescheduling and cancellation are logarithmic.
	private static long nextOrder;
	private static final TreeSet<TempBlock> REVERT_QUEUE = new TreeSet<>(
			java.util.Comparator.comparingLong((TempBlock b) -> b.revertTick).thenComparingLong(b -> b.order));

	private final long order = nextOrder++;
	private Block block;
	private BlockData newData;
	private BlockState state;
	private TerrainRecovery.Proof proof;
	private Set<TempBlock> attachedTempBlocks; //Temp Block states that should be reverted as well when the temp block expires (e.g. double blocks)
	private long revertTick;
	private boolean inRevertQueue;
	private boolean pendingRestore;
	private boolean reverted;
	private Runnable revertTask = null;
	private Optional<CoreAbility> ability = Optional.empty(); // If we want this TempBlock to have an assigned ability created from it
	private boolean isBendableSource = false;
	private final boolean flowingMelt;
	private final boolean thawedWater;
	private ElementalPart surface = ElementalPart.NONE;
	private java.util.function.Consumer<TempBlock> releaseSurface;
	private boolean suffocate = true;

	public TempBlock(final Block block, final Material newtype) {
		this(block, newtype.createBlockData(), 0);
	}

	@Deprecated
	/**
	 * Deprecated. Using the newType here is pointless.
	 */
	public TempBlock(final Block block, final Material newtype, final BlockData newData) {
		this(block, newData, 0);
	}
	
	public TempBlock(final Block block, final BlockData newData) {
		this(block, newData, 0);
	}
	
	public TempBlock(final Block block, final BlockData newData, final long revertTime, final CoreAbility ability) {
		this(block, newData, revertTime, Optional.of(ability));
	}

	public TempBlock(final Block block, final BlockData newData, final CoreAbility ability) {
		this(block, newData, 0, ability);
	}

	public TempBlock(final Block block, BlockData newData, final long revertTime) {
		this(block, newData, revertTime, Optional.empty());
	}

	/** Natural ice thawed with AllowFlow can still feed a stream until the source refreezes. */
	public static TempBlock flowingMelt(Block ice) {
		return new TempBlock(ice, Material.WATER.createBlockData(), terrainRecoveryTime(), Optional.empty(), true, true)
				.setBendableSource(true);
	}

	/** Thaw provenance is independent of permission to draw water or let it flow. */
	public static TempBlock thawedWater(Block block, long duration, CoreAbility owner) {
		return new TempBlock(block, Material.WATER.createBlockData(), duration, Optional.ofNullable(owner), false, true);
	}

	public boolean isExposedThaw() {
		return thawedWater && newData.getMaterial() == Material.WATER && isExposed();
	}

	public boolean allowsOutflow() {
		var policy = BloodGate.TempBlock_allowsOutflow;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> flowingMelt;
		        case 2 -> newData.getMaterial() == Material.WATER;
		        case 3 -> isExposed();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private TempBlock(final Block block, BlockData newData, final long revertTime, final Optional<CoreAbility> ability) {
		this(block, newData, revertTime, ability, false, false);
	}

	private TempBlock(final Block block, BlockData newData, final long revertTime, final Optional<CoreAbility> ability,
			final boolean flowingMelt, final boolean thawedWater) {
		this.flowingMelt = flowingMelt;
		this.thawedWater = thawedWater;
		this.block = block;
		this.ability = ability;
		this.attachedTempBlocks = new HashSet<>(0);
		boolean readable = canReadCurrentBlock();
		int setup = BloodRules.recover_initial(ability.isPresent(), ability.orElse(null) instanceof WaterAbility,
				readable, readable && FireAbility.canFireGrief(), newData.getMaterial() == Material.FIRE,
				newData.getMaterial() == Material.SOUL_FIRE);
		this.suffocate = (setup & 1) != 0;
		if ((setup & 2) != 0) {
			this.newData = newData.clone();
			this.reverted = true;
			return;
		}

		if ((setup & 12) != 0) newData = FireAbility.createFireState(block, (setup & 8) != 0);
		this.newData = newData.clone();
		final TempBlock previous = get(block);
		var gate2356 = BloodGate.TempBlock_TempBlock_gate1.observe(previous != null);
		if (gate2356.probe == 2) gate2356 = gate2356.observe(previous.pendingRestore);
		if (gate2356.probe == 3) gate2356 = gate2356.observe(previous.externallyReplaced());
		if (gate2356.accept()) {
			// A new cast cannot adopt a pending restoration or bury an outside edit.
			this.state = previous.state;
			this.reverted = true;
			if (previous.externallyReplaced()) removeBlock(block);
			return;
		}
		this.state = previous == null ? block.getState() : previous.state;
		int lease = BloodRules.terrain_borrow(state instanceof Container, state.getType() == Material.JUKEBOX,
				state instanceof TileState, state.getType() == newData.getMaterial(),
				previous != null && previous.newData.equals(this.newData));
		var gate2357 = BloodGate.TempBlock_TempBlock_gate2.observe(lease == 0);
		if (gate2357.probe == 2) gate2357 = gate2357.observe(newData.equals(block.getBlockData()));
		if (gate2357.probe == 3) gate2357 = gate2357.observe(occupied(block, newData));
		if (gate2357.accept()) {
			reverted = true;
			return;
		}
		// Same-material tile toggles never serialize or replace the tile.
		if (lease != 3) {
			if (newData.createBlockState() instanceof TileState) {
				reverted = true;
				return;
			}
			proof = lease == 2 ? previous.proof : TerrainRecovery.proof(block, state.getBlockData(), this.newData);
		}
		if (!TerrainRecovery.replace(block, previous == null ? null : previous.proof, proof)) {
			reverted = true;
			return;
		}
		// The receipt covers this cell only. Leave the snowy flag on the support
		// untouched, including when Earth casts track it in a separate layer.
		put(block, this);
		try {
			if (!this.newData.equals(block.getBlockData()))
				block.setBlockData(this.newData, flowingMelt || applyPhysics(newData.getMaterial()));
		} catch (RuntimeException failed) {
			// A rejected install may have left either the previous state or the new one.
			boolean restored = get(block) == this && previous != null && canReadCurrentBlock()
					&& previous.matches(block.getBlockData()) && TerrainRecovery.replace(block, proof, previous.proof);
			resolveInstall(BloodRules.bedrock_install(true, false, restored));
			throw failed;
		}
		var gate2358 = BloodGate.TempBlock_TempBlock_gate3.observe(get(block) == this);
		if (gate2358.probe == 2) gate2358 = gate2358.observe(canReadCurrentBlock());
		if (gate2358.probe == 3) gate2358 = gate2358.observe(externallyReplaced());
		if (gate2358.accept()) {
			var decision1131 = BloodGate.TempBlock_TempBlock_decision1.observe(previous != null);
			if (decision1131.probe == 2) decision1131 = decision1131.observe(previous.matches(block.getBlockData()));
			if (decision1131.probe == 3) decision1131 = decision1131.observe(TerrainRecovery.replace(block, proof, previous.proof));
			boolean restored = decision1131.accept();
			resolveInstall(BloodRules.bedrock_install(false, true, restored));
			return;
		}
		this.setRevertTime(revertTime);
	}

	private void resolveInstall(int action) {
		switch (action) {
			case BloodRules.BEDROCK_OP_DETACH -> detach();
			case BloodRules.BEDROCK_OP_RETRY -> revertBlock();
			case BloodRules.BEDROCK_OP_DISPLACE -> removeBlock(block);
			default -> throw new IllegalStateException("Unknown terrain installation recovery");
		}
	}

	/**
	 * Get a TempBlock at a location
	 * @param block The block location
	 * @return The topmost TempBlock
	 */
	public static TempBlock get(final Block block) {
		if (isTempBlock(block)) {
			return instances_.get(block).getLast();
		}
		return null;
	}

	/** Returns whether this topmost layer is still visibly installed without loading a chunk. */
	public boolean isExposed() {
		var policy = BloodGate.TempBlock_isExposed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.reverted;
		        case 2 -> this.pendingRestore;
		        case 3 -> TempBlock.get(this.block) == this;
		        case 4 -> this.canReadCurrentBlock();
		        case 5 -> externallyReplaced();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Only the creating cast publishes a surface. Covered and superseded layers cannot react. */
	public TempBlock surface(ElementalPart part, java.util.function.Consumer<TempBlock> release) {
		this.surface = part;
		this.releaseSurface = release;
		return this;
	}

	public ElementalPart surface() {
		return surface != ElementalPart.NONE && isExposed() ? surface : ElementalPart.NONE;
	}

	/** Release the published material. Its creating cast may keep the handle in a new phase. */
	public boolean releaseSurface(ElementalPart expected) {
		boolean requested = expected != ElementalPart.NONE;
		switch (BloodRules.bedrock_release(requested, requested && surface() == expected, releaseSurface != null)) {
			case BloodRules.BEDROCK_OP_CALLBACK -> releaseSurface.accept(this);
			case BloodRules.BEDROCK_OP_REVERT -> revertBlock();
			default -> { return false; }
		}
		return surface() != expected;
	}

	/** Event ownership includes a closed layer awaiting a safe restore. Never load a chunk to decide. */
	public static boolean owns(final Block block) {
		return owns(block, null, false);
	}

	/** For explicit break, bucket, piston and explosion handlers outside chunk lifecycle events.
	 * Check saved cells even if the manager has not admitted this chunk for physics queries yet. */
	public static boolean ownsForEdit(final Block block) {
		return owns(block, null, true);
	}

	/** Drop events carry the pre-break data, even when the current block is already air. */
	public static boolean ownsForEdit(final Block block, final BlockData before) {
		var policy = BloodGate.TempBlock_ownsForEdit;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> before != null;
		        case 2 -> owns(block, before, true);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean owns(Block block, BlockData before, boolean edit) {
		if (block == null) return false;
		TempBlock top = get(block);
		return switch (BloodRules.bedrock_ownership(top != null, before != null,
				before != null && before.equals(DISPLACED.get(block)))) {
			case BloodRules.BEDROCK_OP_DISPLACED -> true;
			case BloodRules.BEDROCK_OP_RECORD -> TerrainRecovery.owns(block, before, edit);
			case BloodRules.BEDROCK_OP_SNAPSHOT -> top.matches(before);
			case BloodRules.BEDROCK_OP_LIVE -> top.canReadCurrentBlock() && !top.externallyReplaced();
			default -> false;
		};
	}

	/** Check before an ability borrows an untracked cell. Includes unscanned and malformed records. */
	public static boolean hasRecoveryRecord(Block block) {
		return TerrainRecovery.hasRecord(block);
	}

	/** Bukkit delivers the pre-break data after the live cell may already have changed. */
	public static boolean owns(final Block block, final BlockData before) {
		var policy = BloodGate.TempBlock_owns;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> before != null;
		        case 2 -> owns(block, before, false);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/**
	 * Forget a lone manually retired layer after an outside edit, without restoring or dropping its old state.
	 * Scheduled, attached and stacked layers still use the normal restoration lifecycle.
	 */
	public boolean forgetIfExternallyChanged() {
		final var layers = instances_.get(this.block);
		var gate2359 = BloodGate.TempBlock_forgetIfExternallyChanged_gate1.observe(manualLease(layers));
		if (gate2359.probe == 2) gate2359 = gate2359.observe(this.canReadCurrentBlock());
		if (gate2359.probe == 3) gate2359 = gate2359.observe(this.externallyReplaced());
		if (gate2359.accept()) return false;
		removeBlock(block);
		return true;
	}

	/**
	 * Permanently replace a lone, live layer only if its saved original still matches the
	 * caller's source. Avoids a revert followed by an unguarded write or an async restore.
	 */
	public boolean commitUnscheduledReplacement(final BlockData expectedSource, final BlockData replacement) {
		final var layers = instances_.get(this.block);
		var gate2360 = BloodGate.TempBlock_commitUnscheduledReplacement_gate1.observe(expectedSource == null);
		if (gate2360.probe == 2) gate2360 = gate2360.observe(replacement == null);
		if (gate2360.probe == 3) gate2360 = gate2360.observe(this.state == null);
		if (gate2360.probe == 4) gate2360 = gate2360.observe(manualLease(layers));
		if (gate2360.probe == 5) gate2360 = gate2360.observe(this.state.getBlockData().equals(expectedSource));
		if (gate2360.probe == 6) gate2360 = gate2360.observe(isExposed());
		if (gate2360.accept()) return false;
		var gate2361 = BloodGate.TempBlock_commitUnscheduledReplacement_gate2.observe(state instanceof TileState);
		if (gate2361.probe == 2) gate2361 = gate2361.observe(replacement.createBlockState() instanceof TileState);
		if (gate2361.probe == 3) gate2361 = gate2361.observe(occupied(block, replacement));
		if (gate2361.accept()) return false;
		detach();
		try {
			block.setBlockData(replacement, true);
			var decision1132 = BloodGate.TempBlock_commitUnscheduledReplacement_decision1.observe(canReadCurrentBlock());
			if (decision1132.probe == 2) decision1132 = decision1132.observe(block.getBlockData().equals(replacement));
			return decision1132.accept();
		} finally {
			var gate2362 = BloodGate.TempBlock_commitUnscheduledReplacement_gate3.observe(get(block) == null);
			if (gate2362.probe == 2) gate2362 = gate2362.observe(canReadCurrentBlock());
			if (gate2362.probe == 3) gate2362 = gate2362.observe(matches(block.getBlockData()));
			if (gate2362.probe == 4) gate2362 = gate2362.observe(replacement.equals(newData));
			if (gate2362.probe == 5) gate2362 = gate2362.observe(TerrainRecovery.current(block, proof));
			if (gate2362.accept()) {
				reverted = false;
				put(block, this);
				revertBlock();
			} else TerrainRecovery.replace(block, proof, null);
		}
	}

	private boolean manualLease(LinkedList<TempBlock> layers) {
		return BloodRules.terrain_manual_lease(reverted, inRevertQueue, revertTask != null, !attachedTempBlocks.isEmpty(),
				layers == null ? 0 : layers.size(), layers != null && !layers.isEmpty() && layers.getFirst() == this);
	}

	private boolean canReadCurrentBlock() {
		return loaded(block);
	}

	public static boolean loaded(Block block) {
		if (block == null) return false;
		World world = block.getWorld();
		return Bukkit.getWorld(world.getUID()) == world
				&& block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	/** A standing entity touching the top face alone must not prevent restoration of its floor. */
	public static boolean occupied(Block block, BlockData replacement) {
		if (!replacement.getMaterial().isSolid()) return false;
		if (!loaded(block)) return true;
		double[] box = new double[6];
		if (!BloodRules.recover_bounds(block.getX(), block.getY(), block.getZ(), box)) return true;
		var bounds = new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]);
		return !block.getWorld().getNearbyEntities(bounds,
				e -> e instanceof LivingEntity && e.isValid() && !e.isDead()).isEmpty();
	}

	/**
	 * Get all TempBlocks at the given location
	 * @param block The block location
	 * @return The list of TempBlocks
	 */
	public static LinkedList<TempBlock> getAll(Block block) {
		return instances_.get(block);
	}

	/**
	 * Place a TempBlock in the system
	 * @param block The block location
	 * @param tempBlock The TempBlock
	 */
	private static void put(Block block, TempBlock tempBlock) {
		if (!instances_.containsKey(block)) {
			instances_.put(block, new LinkedList<>());
			BY_CHUNK.computeIfAbsent(ChunkKey.of(block), ignored -> new HashSet<>()).add(block);
		}
		instances_.get(block).add(tempBlock);
	}

	public static boolean isTempBlock(final Block block) {
		var policy = BloodGate.TempBlock_isTempBlock;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block != null;
		        case 2 -> instances_.containsKey(block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Retire only contiguous exposed flame layers that cover air. Callers authorize the cell first. */
	public static boolean extinguishFire(Block block) {
		TempBlock top = get(block);
		var gate2363 = BloodGate.TempBlock_extinguishFire_gate1.observe(top == null);
		if (gate2363.probe == 2) gate2363 = gate2363.observe(top.pendingRestore);
		if (gate2363.probe == 3) gate2363 = gate2363.observe(top.canReadCurrentBlock());
		if (gate2363.probe == 4) gate2363 = gate2363.observe(top.externallyReplaced());
		if (gate2363.accept()) return false;
		var stack = instances_.get(block);
		int[] kinds = new int[Math.min(65, stack.size())];
		var layers = stack.descendingIterator();
		for (int i = 0; i < kinds.length; i++) {
			TempBlock layer = layers.next();
			Material type = layer.newData.getMaterial();
			var gate2364 = BloodGate.TempBlock_extinguishFire_gate2.observe(type != Material.FIRE);
			if (gate2364.probe == 2) gate2364 = gate2364.observe(type != Material.SOUL_FIRE);
			if (gate2364.accept()) {
				kinds[i] = type.isAir() ? 0 : 2;
				break;
			}
			kinds[i] = layer.pendingRestore ? -1 : 1;
		}
		int count = BloodRules.terrain_flame_depth(kinds, top.state.getType().isAir());
		if (count == 0) return false;
		List<TempBlock> flames = new ArrayList<>(count);
		layers = stack.descendingIterator();
		while (flames.size() < count) flames.add(layers.next());
		// Avoid intermediate flame writes. All the handles are retired before any callback can reenter.
		for (int i = 1; i < flames.size(); i++) flames.get(i).detach();
		top.revertBlock();
		for (int i = 1; i < flames.size(); i++) flames.get(i).finishRevert();
		return top.reverted;
	}

	/**
	 * Is the specified block touching a TempBlock? Used to prevent physics updates
	 * for things like Water
	 * @param block The block location
	 * @return True if there is a TempBlock beside it
	 */
	public static boolean isTouchingTempBlock(final Block block) {
		for (final BlockFace face : GeneralMethods.ADJACENT_FACES) {
			if (instances_.containsKey(block.getRelative(face))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Remove and revert all TempBlocks on the server. Done at server shutdown or plugin reload.
	 */
	public static void removeAll() {
		finishUnloads();
		revertSnapshot(null);
		TerrainRecovery.reset();
		DISPLACED.clear();
	}

	public static void removeAllInWorld(World world) {
		if (world != null) {
			finishUnloads();
			revertSnapshot(world);
			TerrainRecovery.unload(world);
		}
	}

	/** Chunk unload can also be inside the native ticket iterator. Leave durable edits paired
	 * with their existing chunk proof. Never retrieve a chunk handle or run an ability callback here. */
	public static void removeAllInChunk(Chunk chunk) {
		TerrainRecovery.unload(chunk);
		Set<Block> blocks = BY_CHUNK.remove(new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ()));
		if (blocks == null) return;
		for (Block block : blocks) {
			var layers = instances_.remove(block);
			if (layers == null) continue;
			TempBlock top = layers.getLast();
			for (TempBlock layer : layers) {
				layer.reverted = true;
				layer.unschedule();
				if (layer.revertTask != null || !layer.attachedTempBlocks.isEmpty()) UNLOAD_CALLBACKS.addLast(layer);
			}
			// Same-material tile toggles have no durable proof. Only touch the already
			// resident block, with no physics or tile inventory replacement.
			var liveBranch677 = BloodGate.TempBlock_removeAllInChunk_branch1.observe(top.state instanceof TileState);
			if (liveBranch677.probe == 2) liveBranch677 = liveBranch677.observe(top.canReadCurrentBlock());
			if (liveBranch677.probe == 3) liveBranch677 = liveBranch677.observe(top.matches(block.getBlockData()));
			if (liveBranch677.probe == 4) liveBranch677 = liveBranch677.observe(top.state.getBlockData().equals(top.newData));
			if (liveBranch677.accept()) block.setBlockData(top.state.getBlockData(), false);
		}
	}

	private static void finishUnloads() {
		int remaining = UNLOAD_CALLBACKS.size();
		while (remaining-- > 0 && !UNLOAD_CALLBACKS.isEmpty()) UNLOAD_CALLBACKS.removeFirst().finishRevert();
	}

	/** Load listeners must enqueue only. Spigot may still be updating chunk tickets. */
	public static void queueLoadedChunk(Chunk chunk) {
		TerrainRecovery.queue(chunk);
	}

	public static void retryInChunk(Chunk chunk) {
		if (Bukkit.getWorld(chunk.getWorld().getUID()) != chunk.getWorld()
				|| !chunk.getWorld().isChunkLoaded(chunk.getX(), chunk.getZ())) return;
		retryLiveLayers(chunk);
		TerrainRecovery.discover(chunk);
	}

	/** Existing chunks receive no load event when the plugin starts or reloads. */
	public static void recoverLoadedChunks() {
		for (World world : Bukkit.getWorlds())
			for (Chunk chunk : world.getLoadedChunks()) queueLoadedChunk(chunk);
	}

	private static void retryLiveLayers(Chunk chunk) {
		Set<Block> blocks = BY_CHUNK.get(new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ()));
		if (blocks == null) return;
		List<TempBlock> snapshot = new ArrayList<>();
		for (Block block : List.copyOf(blocks)) {
			var layers = instances_.get(block);
			if (layers == null) continue;
			boolean sameWorld = block.getWorld() == chunk.getWorld();
			var decision1133 = BloodGate.TempBlock_retryLiveLayers_decision1.observe(sameWorld);
			if (decision1133.probe == 2) decision1133 = decision1133.observe(layers.getLast().pendingRestore);
			boolean pending = decision1133.accept();
			int route = BloodRules.bedrock_reload(sameWorld, pending, pending ? block.getY() : 0,
					pending ? chunk.getWorld().getMinHeight() : 0, pending ? chunk.getWorld().getMaxHeight() : 0);
			if (route == 0) continue;
			if (route == BloodRules.BEDROCK_OP_DISPLACE) {
				removeBlock(block);
				continue;
			}
			if (route == BloodRules.BEDROCK_OP_REBIND) {
				// Reloading the same world can produce new Bukkit wrappers.
				Block current = chunk.getBlock(block.getX() & 15, block.getY(), block.getZ() & 15);
				var gate2365 = BloodGate.TempBlock_retryLiveLayers_gate1.observe(get(current) != null);
				if (gate2365.probe == 2) gate2365 = gate2365.observe(get(current) != layers.getLast());
				if (gate2365.accept()) {
					removeBlock(block);
					continue;
				}
				instances_.remove(block);
				blocks.remove(block);
				blocks.add(current);
				for (TempBlock layer : layers) layer.block = current;
				instances_.put(current, layers);
			}
			for (TempBlock layer : layers) {
				if (layer.pendingRestore) snapshot.add(layer);
			}
		}
		snapshot.forEach(TempBlock::revertBlock);
	}

	private void closeForUnload(boolean unloading) {
		revertBlock();
		if (!unloading) return;
		var remaining = instances_.get(block);
		var liveBranch678 = BloodGate.TempBlock_closeForUnload_branch1.observe(BloodRules.recover_handoff(unloading, reverted, pendingRestore, proof != null, get(block) == this,
				remaining == null ? 0 : remaining.size()));
		if (liveBranch678.probe == 2) liveBranch678 = liveBranch678.observe(canReadCurrentBlock());
		if (liveBranch678.probe == 3) liveBranch678 = liveBranch678.observe(TerrainRecovery.current(block, proof));
		if (liveBranch678.accept()) {
			// Its saved chunk now carries the obligation without holding a world or ability in memory.
			detach();
			finishRevert();
		}
	}

	// An attached half or a callback can already have retired the next cell in the snapshot.
	// Retire the captured objects only. Never use the material fallback on a stale key.
	private static void revertSnapshot(World world) {
		List<TempBlock> snapshot = new ArrayList<>();
		instances_.forEach((block, layers) -> {
			if (world == null || block.getWorld() == world) snapshot.addAll(layers);
		});
		snapshot.forEach(layer -> layer.closeForUnload(true));
	}

	/**
	 * Remove all TempBlocks at this location. Used for when a player places a block inside a TempBlock
	 * @param block The block location
	 */
	public static void removeBlock(final Block block) {
		var layers = instances_.remove(block);
		if (layers == null) {
			TerrainRecovery.displaced(block);
			return;
		}
		TerrainRecovery.replace(block, layers.getLast().proof, null);
		DISPLACED.put(block, layers.getLast().newData);
		unindex(block);
		for (TempBlock layer : layers) {
			layer.reverted = true;
			layer.unschedule();
		}
		// Retire every displaced handle before callbacks can install replacements.
		for (TempBlock layer : List.copyOf(layers)) layer.finishRevert();
	}

	private static void unindex(Block block) {
		ChunkKey key = ChunkKey.of(block);
		Set<Block> blocks = BY_CHUNK.get(key);
		var effectGate456 = BloodGate.TempBlock_unindex_effect1.observe(blocks != null);
		if (effectGate456.probe == 2) effectGate456 = effectGate456.observe(blocks.remove(block));
		if (effectGate456.probe == 3) effectGate456 = effectGate456.observe(blocks.isEmpty());
		if (effectGate456.accept()) BY_CHUNK.remove(key);
	}

	/**
	 * Remove this instance from the system
	 * @param tempBlock The TempBlock to remove
	 */
	private static void remove(TempBlock tempBlock) {
		if (instances_.containsKey(tempBlock.block)) {
			instances_.get(tempBlock.block).remove(tempBlock);
			if (instances_.get(tempBlock.block).size() == 0) {
				instances_.remove(tempBlock.block);
				unindex(tempBlock.block);
			}
		}
	}

	/**
	 * Revert all TempBlocks at this location
	 * @param block The block location
	 * @param defaulttype Retained for compatibility. A stale coordinate grants no ownership.
	 */
	public static void revertBlock(final Block block, final Material defaulttype) {
		if (instances_.containsKey(block)) {
			new ArrayList<>(instances_.get(block)).forEach(TempBlock::revertBlock);
		}
	}

	public Block getBlock() {
		return this.block;
	}

	public BlockData getBlockData() {
		return this.newData.clone();
	}

	public Location getLocation() {
		return this.block.getLocation();
	}

	public BlockState getState() {
		return this.state;
	}
	
	public Optional<CoreAbility> getAbility() {
		return this.ability;
	}

	public Runnable getRevertTask() {
		return this.revertTask;
	}

	public void setRevertTask(final Runnable task) {
		this.revertTask = task;
	}

	/**
	 * Use {@link #setRevertTask(Runnable)} instead
	 */
	@Deprecated
	public void setRevertTask(final RevertTask task) {
		this.revertTask = task;
	}

	public long getRevertTime() {
		if (!inRevertQueue) return 0L;
		return BloodRules.terrain_revert_time(CoreAbility.getCurrentTick(), revertTick, System.currentTimeMillis());
	}

	/**
	 * Make this TempBlock revert automatically after the specified amount of time
	 * @param revertTime The time it takes to revert. In milliseconds.
	 */
	public void setRevertTime(final long revertTime) {
		var gate2366 = BloodGate.TempBlock_setRevertTime_gate1.observe(revertTime <= 0);
		if (gate2366.probe == 2) gate2366 = gate2366.observe(reverted);
		if (gate2366.probe == 3) gate2366 = gate2366.observe(pendingRestore);
		if (gate2366.accept()) return;
		if (inRevertQueue) REVERT_QUEUE.remove(this);
		revertTick = BloodRules.terrain_revert_tick(CoreAbility.getCurrentTick(), revertTime);
		inRevertQueue = true;
		REVERT_QUEUE.add(this);
	}

	private void unschedule() {
		if (inRevertQueue) REVERT_QUEUE.remove(this);
		inRevertQueue = false;
		RETRY.remove(this);
	}

	private void defer() {
		unschedule();
		pendingRestore = true;
		RETRY.add(this);
	}

	public void revertBlock() {
		var layers = instances_.get(block);
		var gate2367 = BloodGate.TempBlock_revertBlock_gate1.observe(reverted);
		if (gate2367.probe == 2) gate2367 = gate2367.observe(layers == null);
		if (gate2367.probe == 3) gate2367 = gate2367.observe(layers.contains(this));
		if (gate2367.accept()) return;
		TempBlock top = layers.getLast();
		boolean readable = top.canReadCurrentBlock();
		int plan = BloodRules.bedrock_unwind(top == this, readable, readable && top.externallyReplaced(), layers.size());
		TempBlock below = null;
		BlockData target = null;
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.BEDROCK_OP_DEFER -> defer();
				case BloodRules.BEDROCK_OP_DISPLACE -> removeBlock(block);
				case BloodRules.BEDROCK_OP_LOWER -> below = layers.get(layers.size() - 2);
				case BloodRules.BEDROCK_OP_CLEAR -> {
					target = below == null ? state.getBlockData() : below.newData;
					var gate2368 = BloodGate.TempBlock_revertBlock_gate2.observe(target.equals(newData));
					if (gate2368.probe == 2) gate2368 = gate2368.observe(occupied(block, target));
					if (gate2368.accept()) {
						defer();
						return;
					}
				}
				case BloodRules.BEDROCK_OP_RECEIPT -> {
					if (!TerrainRecovery.replace(block, proof, below.proof)) {
						defer();
						return;
					}
				}
				case BloodRules.BEDROCK_OP_DETACH -> detach();
				case BloodRules.BEDROCK_OP_RESTORE -> restoreExposed(below, target);
				case BloodRules.BEDROCK_OP_FINISH -> finishRevert();
				default -> throw new IllegalStateException("Unknown terrain restoration step");
			}
		}
	}

	private void restoreExposed(TempBlock below, BlockData target) {
		boolean restored;
		try {
			if (below == null) revertState();
			else if (!target.equals(block.getBlockData())) block.setBlockData(target, below.flowingMelt || applyPhysics(target.getMaterial()));
			var decision1134 = BloodGate.TempBlock_restoreExposed_decision1.observe(canReadCurrentBlock());
			if (decision1134.probe == 2) decision1134 = decision1134.observe(target.equals(block.getBlockData()));
			restored = decision1134.accept();
		} catch (RuntimeException unavailable) {
			restored = false;
			if (!pendingRestore) ProjectSevenHavens.plugin.getLogger().log(java.util.logging.Level.WARNING,
					"Temporary block restoration interrupted", unavailable);
		}
		var decision1135 = BloodGate.TempBlock_restoreExposed_decision2.observe(restored);
		if (decision1135.probe == 2) decision1135 = decision1135.observe(get(block) == below);
		boolean sameHead = decision1135.accept();
		var decision1136 = BloodGate.TempBlock_restoreExposed_decision3.observe(sameHead);
		if (decision1136.probe == 2) decision1136 = decision1136.observe(canReadCurrentBlock());
		boolean loaded = decision1136.accept();
		int recovery = BloodRules.bedrock_restored(restored, below != null, sameHead, loaded,
				loaded && matches(block.getBlockData()));
		for (; recovery != 0; recovery >>>= 4) {
			switch (recovery & 15) {
				case BloodRules.RECOVER_OP_REOPEN -> {
					var gate2369 = BloodGate.TempBlock_restoreExposed_gate1.observe(below == null);
					if (gate2369.probe == 2) gate2369 = gate2369.observe(TerrainRecovery.replace(block, below.proof, proof));
					if (gate2369.accept()) {
						reverted = false;
						put(block, this);
						defer();
						return;
					}
				}
				case BloodRules.RECOVER_OP_CHECK_LOWER -> {
					var effectGate457 = BloodGate.TempBlock_restoreExposed_effect1.observe(get(block) == below);
					if (effectGate457.probe == 2) effectGate457 = effectGate457.observe(canReadCurrentBlock());
					if (effectGate457.probe == 3) effectGate457 = effectGate457.observe(below.externallyReplaced());
					if (effectGate457.accept()) removeBlock(block);
				}
				case BloodRules.RECOVER_OP_FORGET -> TerrainRecovery.replace(block, proof, null);
				case BloodRules.BEDROCK_OP_FINISH -> finishRevert();
				default -> throw new IllegalStateException("Unknown terrain recovery step");
			}
		}
	}

	private void detach() {
		reverted = true;
		remove(this);
		unschedule();
	}

	private boolean externallyReplaced() {
		var policy = BloodGate.TempBlock_externallyReplaced;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> matches(block.getBlockData());
		        case 2 -> TerrainRecovery.current(block, proof);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean matches(BlockData data) {
		return matchesInstalled(newData, data);
	}

	static boolean matchesInstalled(BlockData expected, BlockData data) {
		Material type = expected.getMaterial();
		// Ignore natural flame aging only. A changed attachment face is a different state.
		if (type == Material.FIRE && data.getMaterial() == type && data.clone() instanceof org.bukkit.block.data.Ageable current
				&& expected instanceof org.bukkit.block.data.Ageable installed) {
			current.setAge(installed.getAge());
			return current.equals(installed);
		}
		return data.equals(expected);
	}

	private void finishRevert() {
		try {
			if (revertTask != null) revertTask.run();
		} catch (RuntimeException error) {
			ProjectSevenHavens.plugin.getLogger().log(java.util.logging.Level.WARNING, "Temporary block cleanup failed", error);
		}
		for (TempBlock attached : Set.copyOf(attachedTempBlocks)) attached.revertBlock();
	}

	/**
	 * Revert the TempBlock to the proper BlockState it should be
	 */
	private void revertState() {
		// Only block data was borrowed. In particular, do not rewind an existing campfire's contents.
		BlockData original = state.getBlockData();
		boolean changed = !block.getBlockData().equals(original);
		int flags = BloodRules.recover_restore_flags(changed, flowingMelt,
				changed && !flowingMelt && applyPhysics(state.getType()), original instanceof Bisected);
		if ((flags & 1) != 0) block.setBlockData(original, (flags & 2) != 0);
	}

	/**
	 * Make the provided tempblock revert at the same time as the current tempblock
	 * @param tempBlock The tempblock to attach to the current tempblock
	 */
	public void addAttachedBlock(TempBlock tempBlock) {
		this.attachedTempBlocks.add(tempBlock);
		tempBlock.attachedTempBlocks.add(this);
	}

	/**
	 * @return The list of attached tempblocks
	 */
	public Set<TempBlock> getAttachedTempBlocks() {
		return attachedTempBlocks;
	}

	/**
	 * <b>Not yet implemented. For future use.</b>
	 * @return Can this TempBlock be used as a source block
	 */
	@Experimental
	public boolean isBendableSource() {
		return isBendableSource;
	}

	/**
	 * <b>Not yet implemented. For future use.</b>
	 * Set if the TempBlock can be used as a source block
	 * @param bool If it can be used as a source block
	 */
	@Experimental
	public TempBlock setBendableSource(boolean bool) {
		this.isBendableSource = bool;
		return this;
	}

	/**
	 * @return True if the block will suffocate entities inside it
	 */
	public boolean canSuffocate() {
		return suffocate;
	}

	/**
	 * Set if the TempBlock will suffocate entities inside of it
	 * @param suffocate True if they will suffocate, false if they won't
	 */
	public TempBlock setCanSuffocate(boolean suffocate) {
		this.suffocate = suffocate;
		return this;
	}

	public void setState(final BlockState newstate) {
		var decision1137 = BloodGate.TempBlock_setState_decision1.observe(reverted);
		if (decision1137.probe == 2) decision1137 = decision1137.observe(pendingRestore);
		if (decision1137.probe == 3) decision1137 = decision1137.observe(newstate != null);
		if (decision1137.probe == 4) decision1137 = decision1137.observe(newstate.isPlaced());
		boolean placed = decision1137.accept();
		var decision1138 = BloodGate.TempBlock_setState_decision2.observe(placed);
		if (decision1138.probe == 2) decision1138 = decision1138.observe(block.equals(newstate.getBlock()));
		boolean same = decision1138.accept();
		if (!BloodRules.bedrock_state(!reverted, pendingRestore, placed, same, newstate instanceof TileState,
				state instanceof TileState) || !isExposed() || instances_.get(block).size() != 1) return;
		var next = TerrainRecovery.proof(block, newstate.getBlockData(), newData);
		if (!TerrainRecovery.replace(block, proof, next)) return;
		proof = next;
		this.state = newstate;
	}

	public void setType(final Material material) {
		this.setType(material.createBlockData());
	}

	@Deprecated
	public void setType(final Material material, final BlockData data) {
		this.setType(data);
	}

	public void setType(final BlockData data) {
		var gate2371 = BloodGate.TempBlock_setType_gate1.observe(isReverted());
		if (gate2371.probe == 2) gate2371 = gate2371.observe(pendingRestore);
		if (gate2371.accept()) return;
		var layers = instances_.get(block);
		var liveBranch679 = BloodGate.TempBlock_setType_branch1.observe(layers == null);
		if (liveBranch679.probe == 2) liveBranch679 = liveBranch679.observe(layers.contains(this));
		if (liveBranch679.accept()) return;
		var decision1139 = BloodGate.TempBlock_setType_decision1.observe(state instanceof TileState);
		if (decision1139.probe == 2) decision1139 = decision1139.observe(state.getType() == data.getMaterial());
		boolean sameKind = decision1139.accept();
		boolean top = layers.getLast() == this;
		var decision1140 = BloodGate.TempBlock_setType_decision2.observe(top);
		if (decision1140.probe == 2) decision1140 = decision1140.observe(sameKind);
		if (decision1140.probe == 3) decision1140 = decision1140.observe(canReadCurrentBlock());
		boolean readable = decision1140.accept();
		int action = BloodRules.recover_retype(top, readable, readable && externallyReplaced(), newData.equals(data),
				state instanceof TileState, sameKind);
		if (action == 0) return;
		if (action == BloodRules.RECOVER_OP_RETIRE) {
			revertBlock();
			return;
		}
		boolean exposed = action == BloodRules.RECOVER_OP_VISIBLE;
		var gate2372 = BloodGate.TempBlock_setType_gate2.observe(state instanceof TileState);
		if (gate2372.probe == 2) gate2372 = gate2372.observe(data.createBlockState() instanceof TileState);
		if (gate2372.probe == 3) gate2372 = gate2372.observe(exposed);
		if (gate2372.probe == 4) gate2372 = gate2372.observe(occupied(block, data));
		if (gate2372.accept()) return;
		var next = state instanceof TileState ? null : TerrainRecovery.proof(block, state.getBlockData(), data);
		var gate2373 = BloodGate.TempBlock_setType_gate3.observe(exposed);
		if (gate2373.probe == 2) gate2373 = gate2373.observe(TerrainRecovery.replace(block, proof, next));
		if (gate2373.accept()) return;
		var prior = proof;
		BlockData old = newData;
		proof = next;
		newData = data.clone();
		if (exposed) {
			try {
				block.setBlockData(newData, applyPhysics(newData.getMaterial()));
			} finally {
				var gate2374 = BloodGate.TempBlock_setType_gate4.observe(get(block) == this);
				if (gate2374.probe == 2) gate2374 = gate2374.observe(proof == next);
				if (gate2374.probe == 3) gate2374 = gate2374.observe(canReadCurrentBlock());
				if (gate2374.probe == 4) gate2374 = gate2374.observe(externallyReplaced());
				if (gate2374.accept()) {
					var gate2375 = BloodGate.TempBlock_setType_gate5.observe(block.getBlockData().equals(old));
					if (gate2375.probe == 2) gate2375 = gate2375.observe(TerrainRecovery.replace(block, next, prior));
					if (gate2375.accept()) {
						proof = prior;
						newData = old;
					} else removeBlock(block);
				}
			}
		}
	}

	/**
	 * @return If the TempBlock has reverted
	 */
	public boolean isReverted() {
		return reverted;
	}

	public TempBlock setAbility(CoreAbility ability) {
		this.ability = Optional.of(ability);
		return this;
	}

	@Deprecated
	/**
	 * Will be removed in future. Exactly the same as a Runnable so no point having a unique class for it
	 */
	public interface RevertTask extends Runnable { }

	/**
	 * Whether the physics should be updated or not. Fire should be updated so it can burn and spread IF
	 * FireGrief is on
	 * @param material The material to check
	 * @return True if physics should be applied
	 */
	public static boolean applyPhysics(Material material) {
		var policy = BloodGate.TempBlock_applyPhysics;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> GeneralMethods.isLightEmitting(material);
		        case 2 -> material == Material.FIRE;
		        case 3 -> FireAbility.canFireGrief();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/**
	 * Update a snowable support through its own exposed layer and recovery receipt.
	 * @param b The block held by this layer
	 * @param snowy Whether to display snow
	 */
	public void updateSnowableBlock(Block b, boolean snowy) {
		if (b == null || !b.equals(block) || !isExposed() || !(getBlockData() instanceof Snowable snowable)) return;
		snowable.setSnowy(snowy);
		setType(snowable);
	}

	@Override
	public String toString() {
		return "TempBlock{" +
				"block=[" + block.getX() + "," + block.getY() + "," + block.getZ() + "]" +
				", newData=" + newData.getAsString() +
				", attachedTempBlocks=" + attachedTempBlocks.size() +
				", revertTime=" + (!inRevertQueue ? "N/A" : (getRevertTime() - System.currentTimeMillis()) + "ms") +
				", reverted=" + reverted +
				", revertTask=" + (revertTask != null) +
				", ability=" + (ability.isPresent() ? ability.get().getClass() : "null") +
				", isBendableSource=" + isBendableSource +
				", suffocate=" + suffocate +
				'}';
	}

	public static class TempBlockRevertTask implements Runnable {
		@Override
		public void run() {
			DISPLACED.clear();
			finishUnloads();
			TerrainRecovery.tick();
			final long tick = CoreAbility.getCurrentTick();
			int retries = RETRY.isEmpty() ? 0 : BloodRules.recover_budget(BloodRules.RECOVER_OP_RETRY, RETRY.size(), true, tick, 0);
			while (retries-- > 0 && !RETRY.isEmpty()) {
				TempBlock retry = RETRY.removeFirst();
				retry.closeForUnload(!retry.canReadCurrentBlock());
			}
			if (REVERT_QUEUE.isEmpty()) return;
			int budget = BloodRules.recover_budget(BloodRules.RECOVER_OP_DEADLINES, REVERT_QUEUE.size(), true,
					tick, REVERT_QUEUE.first().revertTick);
			while (budget-- > 0 && !REVERT_QUEUE.isEmpty()) {
				final TempBlock tempBlock = REVERT_QUEUE.first();
				if (tick >= tempBlock.revertTick) {
					REVERT_QUEUE.pollFirst();
					tempBlock.inRevertQueue = false;
					tempBlock.revertBlock();
				} else {
					break;
				}
			}
		}
	}
}
