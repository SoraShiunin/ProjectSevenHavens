package com.projectsevenhavens.util;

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
import com.projectsevenhavens.ability.EarthAbility;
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
		return Math.clamp(CoreAbility.getConfig().getLong("Properties.Terrain.RecoveryTime", 120000L), 50L, 600000L);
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
		return new TempBlock(ice, Material.WATER.createBlockData(), terrainRecoveryTime(), Optional.empty(), true)
				.setBendableSource(true);
	}

	public boolean allowsOutflow() {
		return flowingMelt && newData.getMaterial() == Material.WATER && isExposed();
	}

	private TempBlock(final Block block, BlockData newData, final long revertTime, final Optional<CoreAbility> ability) {
		this(block, newData, revertTime, ability, false);
	}

	private TempBlock(final Block block, BlockData newData, final long revertTime, final Optional<CoreAbility> ability,
			final boolean flowingMelt) {
		this.flowingMelt = flowingMelt;
		this.block = block;
		this.ability = ability;
		this.attachedTempBlocks = new HashSet<>(0);
		this.suffocate = ability.isPresent() ? !(ability.get() instanceof WaterAbility) : false;
		if (!canReadCurrentBlock()) {
			this.newData = newData.clone();
			this.reverted = true;
			return;
		}

		//Fire griefing will make the state update on its own, so we don't need to update it ourselves
		if (!FireAbility.canFireGrief() && (newData.getMaterial() == Material.FIRE || newData.getMaterial() == Material.SOUL_FIRE)) {
			newData = FireAbility.createFireState(block, newData.getMaterial() == Material.SOUL_FIRE); //Fix the blockstate looking incorrect
		}
		this.newData = newData.clone();
		final TempBlock previous = get(block);
		if (previous != null && (previous.pendingRestore || previous.externallyReplaced())) {
			// A new cast cannot adopt a pending restoration or bury an outside edit.
			this.state = previous.state;
			this.reverted = true;
			if (previous.externallyReplaced()) removeBlock(block);
			return;
		}
		this.state = previous == null ? block.getState() : previous.state;
		if (this.state instanceof Container || this.state.getType() == Material.JUKEBOX
				|| this.state instanceof TileState && this.state.getType() != newData.getMaterial()
				|| !newData.equals(block.getBlockData()) && occupied(block, newData)) {
			this.reverted = true;
			return;
		}
		// Existing same-material tile toggles (e.g. extinguishing a campfire) never
		// serialize or replace the tile. Only ordinary block data can be recovered.
		if (!(state instanceof TileState)) {
			if (newData.createBlockState() instanceof TileState) {
				reverted = true;
				return;
			}
			// A second lease for the same visible state does not change the durable obligation.
			proof = previous != null && previous.newData.equals(this.newData) ? previous.proof
					: TerrainRecovery.proof(block, state.getBlockData(), this.newData);
		}
		if (!TerrainRecovery.replace(block, previous == null ? null : previous.proof, proof)) {
			reverted = true;
			return;
		}
		// Earth casts track the supporting cell independently. An implicit neighbour write
		// would invalidate its snapshot or change a replacement during restoration.
		boolean clearsSnow = block.getType() == Material.SNOW && newData.getMaterial() == Material.AIR
				&& !(ability.orElse(null) instanceof EarthAbility);
		put(block, this);
		try {
			if (!this.newData.equals(block.getBlockData()))
				block.setBlockData(this.newData, flowingMelt || applyPhysics(newData.getMaterial()));
		} catch (RuntimeException failed) {
			// A rejected install may have left either the previous state or the new one.
			if (get(block) == this && previous != null && canReadCurrentBlock() && previous.matches(block.getBlockData())
					&& TerrainRecovery.replace(block, proof, previous.proof)) detach();
			else revertBlock();
			throw failed;
		}
		if (get(block) == this && canReadCurrentBlock() && externallyReplaced()) {
			if (previous != null && previous.matches(block.getBlockData())
					&& TerrainRecovery.replace(block, proof, previous.proof)) detach();
			else removeBlock(block);
			return;
		}
		if (clearsSnow && isExposed()) updateSnowableBlock(block.getRelative(BlockFace.DOWN), false);
		this.setRevertTime(revertTime);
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
		return !this.reverted && !this.pendingRestore && TempBlock.get(this.block) == this && this.canReadCurrentBlock() && !externallyReplaced();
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
		if (expected == ElementalPart.NONE || surface() != expected) return false;
		if (releaseSurface != null) releaseSurface.accept(this);
		else revertBlock();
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
		return before != null && owns(block, before, true);
	}

	private static boolean owns(Block block, BlockData before, boolean edit) {
		if (block == null) return false;
		TempBlock top = get(block);
		if (before != null && before.equals(DISPLACED.get(block))) return true;
		if (top == null) return TerrainRecovery.owns(block, before, edit);
		return before != null ? top.matches(before) : top.canReadCurrentBlock() && !top.externallyReplaced();
	}

	/** Check before an ability borrows an untracked cell. Includes unscanned and malformed records. */
	public static boolean hasRecoveryRecord(Block block) {
		return TerrainRecovery.hasRecord(block);
	}

	/** Bukkit delivers the pre-break data after the live cell may already have changed. */
	public static boolean owns(final Block block, final BlockData before) {
		return before != null && owns(block, before, false);
	}

	/**
	 * Forget a lone manually retired layer after an outside edit, without restoring or dropping its old state.
	 * Scheduled, attached and stacked layers still use the normal restoration lifecycle.
	 */
	public boolean forgetIfExternallyChanged() {
		final var layers = instances_.get(this.block);
		if (this.reverted || this.inRevertQueue || this.revertTask != null || !this.attachedTempBlocks.isEmpty()
				|| layers == null || layers.size() != 1 || layers.getFirst() != this
				|| !this.canReadCurrentBlock() || !this.externallyReplaced()) return false;
		removeBlock(block);
		return true;
	}

	/**
	 * Permanently replace a lone, live layer only if its saved original still matches the
	 * caller's source. Avoids a revert followed by an unguarded write or an async restore.
	 */
	public boolean commitUnscheduledReplacement(final BlockData expectedSource, final BlockData replacement) {
		final var layers = instances_.get(this.block);
		if (expectedSource == null || replacement == null || this.state == null
				|| this.inRevertQueue || this.revertTask != null || !this.attachedTempBlocks.isEmpty()
				|| layers == null || layers.size() != 1 || layers.getFirst() != this
				|| !this.state.getBlockData().equals(expectedSource) || !isExposed()) return false;
		if (state instanceof TileState || replacement.createBlockState() instanceof TileState || occupied(block, replacement)) return false;
		detach();
		try {
			block.setBlockData(replacement, true);
			return canReadCurrentBlock() && block.getBlockData().equals(replacement);
		} finally {
			if (get(block) == null && canReadCurrentBlock() && matches(block.getBlockData())
					&& !replacement.equals(newData) && TerrainRecovery.current(block, proof)) {
				reverted = false;
				put(block, this);
				revertBlock();
			} else TerrainRecovery.replace(block, proof, null);
		}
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
		final int x = block.getX(), y = block.getY(), z = block.getZ();
		final double edge = 1e-7;
		var bounds = new BoundingBox(x + edge, y + edge, z + edge, x + 1 - edge, y + 1 - edge, z + 1 - edge);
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
		return block != null && instances_.containsKey(block);
	}

	/** Retire only contiguous exposed flame layers that cover air. Callers authorize the cell first. */
	public static boolean extinguishFire(Block block) {
		TempBlock top = get(block);
		if (top == null || top.pendingRestore || !top.canReadCurrentBlock() || top.externallyReplaced()) return false;
		List<TempBlock> flames = new ArrayList<>();
		Material below = top.state.getType();
		var layers = instances_.get(block).descendingIterator();
		while (layers.hasNext()) {
			TempBlock layer = layers.next();
			Material type = layer.newData.getMaterial();
			if (type != Material.FIRE && type != Material.SOUL_FIRE) {
				below = type;
				break;
			}
			if (flames.size() >= 64 || layer.pendingRestore) return false;
			flames.add(layer);
		}
		if (flames.isEmpty() || !below.isAir()) return false;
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
			if (top.state instanceof TileState && top.canReadCurrentBlock() && top.matches(block.getBlockData())
					&& !top.state.getBlockData().equals(top.newData)) block.setBlockData(top.state.getBlockData(), false);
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
			if (block.getWorld() != chunk.getWorld()) {
				// Reloading the same world can produce new Bukkit wrappers. Never write via
				// the stale BlockState or claim a different world's coordinates.
				if (!layers.getLast().pendingRestore) continue;
				if (block.getY() < chunk.getWorld().getMinHeight() || block.getY() >= chunk.getWorld().getMaxHeight()) {
					removeBlock(block);
					continue;
				}
				Block current = chunk.getBlock(block.getX() & 15, block.getY(), block.getZ() & 15);
				if (get(current) != null && get(current) != layers.getLast()) {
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
		if (unloading && !reverted && pendingRestore && proof != null && get(block) == this
				&& instances_.get(block).size() == 1 && (!canReadCurrentBlock() || TerrainRecovery.current(block, proof))) {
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
		if (blocks != null && blocks.remove(block) && blocks.isEmpty()) BY_CHUNK.remove(key);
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
		long now = System.currentTimeMillis();
		long remaining = Math.max(0, revertTick - CoreAbility.getCurrentTick());
		return remaining > (Long.MAX_VALUE - now) / 50L ? Long.MAX_VALUE : now + remaining * 50L;
	}

	/**
	 * Make this TempBlock revert automatically after the specified amount of time
	 * @param revertTime The time it takes to revert. In milliseconds.
	 */
	public void setRevertTime(final long revertTime) {
		if (revertTime <= 0 || reverted || pendingRestore) return;
		if (inRevertQueue) REVERT_QUEUE.remove(this);
		revertTick = CoreAbility.getCurrentTick() + 1L + (revertTime - 1L) / 50L;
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
		if (reverted || layers == null || !layers.contains(this)) return;
		if (layers.getLast() == this && !canReadCurrentBlock()) {
			defer();
			return;
		}
		if (layers.getLast().canReadCurrentBlock() && layers.getLast().externallyReplaced()) {
			// A foreign edit supersedes the whole displaced stack. Revealing any lower
			// layer would overwrite it, and reverting the original could duplicate drops.
			removeBlock(block);
			return;
		}

		boolean exposed = layers.getLast() == this;
		TempBlock below = exposed && layers.size() > 1 ? layers.get(layers.size() - 2) : null;
		BlockData target = below == null ? state.getBlockData() : below.newData;
		if (exposed && !target.equals(newData) && occupied(block, target)) {
			defer();
			return;
		}
		if (below != null && !TerrainRecovery.replace(block, proof, below.proof)) {
			defer();
			return;
		}
		detach();
		if (exposed) {
			boolean restored;
			try {
				if (below == null) revertState();
				else if (!target.equals(block.getBlockData())) block.setBlockData(target, applyPhysics(target.getMaterial()));
				restored = canReadCurrentBlock() && target.equals(block.getBlockData());
			} catch (RuntimeException unavailable) {
				restored = false;
				if (!pendingRestore) ProjectSevenHavens.plugin.getLogger().log(java.util.logging.Level.WARNING,
						"Temporary block restoration interrupted", unavailable);
			}
			if (!restored && get(block) == below && (!canReadCurrentBlock() || matches(block.getBlockData()))
					&& (below == null || TerrainRecovery.replace(block, below.proof, proof))) {
				// Retry a rejected write only if no callback replaced the exposed layer.
				reverted = false;
				put(block, this);
				defer();
				return;
			}
			if (!restored && below != null && get(block) == below && canReadCurrentBlock() && below.externallyReplaced()) {
				removeBlock(block);
			}
			if (below == null) TerrainRecovery.replace(block, proof, null);
		}
		finishRevert();
	}

	private void detach() {
		reverted = true;
		remove(this);
		unschedule();
	}

	private boolean externallyReplaced() {
		return !matches(block.getBlockData()) || !TerrainRecovery.current(block, proof);
	}

	private boolean matches(BlockData data) {
		Material type = newData.getMaterial();
		// Ignore natural flame aging only. A changed attachment face is a different state.
		if (type == Material.FIRE && data.getMaterial() == type && data.clone() instanceof org.bukkit.block.data.Ageable current
				&& newData instanceof org.bukkit.block.data.Ageable installed) {
			current.setAge(installed.getAge());
			return current.equals(installed);
		}
		return data.equals(newData);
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
		if (!block.getBlockData().equals(original))
			block.setBlockData(original, flowingMelt || applyPhysics(state.getType()) && !(original instanceof Bisected));
		if (this.state.getType() == Material.SNOW && !(ability.orElse(null) instanceof EarthAbility)
				&& canReadCurrentBlock() && block.getType() == Material.SNOW) {
			updateSnowableBlock(block.getRelative(BlockFace.DOWN), true);
		}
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
		if (reverted || pendingRestore || newstate == null || !newstate.isPlaced() || !block.equals(newstate.getBlock())
				|| newstate instanceof TileState || state instanceof TileState || !isExposed() || instances_.get(block).size() != 1) return;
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
		if (isReverted() || pendingRestore || state instanceof TileState && state.getType() != data.getMaterial()) return;
		var layers = instances_.get(block);
		if (layers == null || !layers.contains(this)) return;
		if (layers.getLast() == this) {
			if (!canReadCurrentBlock()) return;
			if (externallyReplaced()) {
				revertBlock();
				return;
			}
		}
		if (newData.equals(data)) return;
		boolean exposed = layers.getLast() == this;
		if (!(state instanceof TileState) && data.createBlockState() instanceof TileState
				|| exposed && occupied(block, data)) return;
		var next = state instanceof TileState ? null : TerrainRecovery.proof(block, state.getBlockData(), data);
		if (exposed && !TerrainRecovery.replace(block, proof, next)) return;
		var prior = proof;
		BlockData old = newData;
		proof = next;
		newData = data.clone();
		if (exposed) {
			try {
				block.setBlockData(newData, applyPhysics(newData.getMaterial()));
			} finally {
				if (get(block) == this && proof == next && canReadCurrentBlock() && externallyReplaced()) {
					if (block.getBlockData().equals(old) && TerrainRecovery.replace(block, next, prior)) {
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
		return GeneralMethods.isLightEmitting(material) || (material == Material.FIRE && FireAbility.canFireGrief());
	}

	/**
	 * Update grass blocks
	 * @param b The block
	 * @param snowy If its snowy
	 */
	public void updateSnowableBlock(Block b, boolean snowy){
		if (b.getBlockData() instanceof Snowable){
			final Snowable snowable = (Snowable) b.getBlockData();
			snowable.setSnowy(snowy);
			b.setBlockData(snowable);
		}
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
			int retries = Math.min(16, RETRY.size());
			while (retries-- > 0 && !RETRY.isEmpty()) {
				TempBlock retry = RETRY.removeFirst();
				retry.closeForUnload(!retry.canReadCurrentBlock());
			}
			int budget = 1024;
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
