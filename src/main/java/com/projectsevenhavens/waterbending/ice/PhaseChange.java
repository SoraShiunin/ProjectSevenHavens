package com.projectsevenhavens.waterbending.ice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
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
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.SurgeWall;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsSpear;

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
	private final Random r = new Random();
	private final World castWorld;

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
	private int age;
	@Attribute("Melt" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long meltCooldown = 7000;
	private int meltRadius;
	@Attribute("Melt" + Attribute.RADIUS) @DayNightFactor
	private double meltMaxRadius = 7;
	@Attribute("Melt" + Attribute.SPEED) @DayNightFactor
	private double meltSpeed = 8;
	private double meltTicks = 0;
	private boolean meltChanged;
	private boolean allowMeltFlow;
	private final CopyOnWriteArrayList<Block> melted_blocks = new CopyOnWriteArrayList<>();

	public PhaseChange(final Player player, final PhaseChangeType type) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();
		this.startNewType(type);
		this.start();
	}

	@Override
	public void progress() {
		if (++age > 2400 || !this.player.isOnline() || this.player.isDead() || this.player.getWorld() != this.castWorld) {
			this.remove();
			return;
		}

		if (this.active_types.contains(PhaseChangeType.FREEZE)) {
			if (this.blocks.isEmpty()) {
				this.active_types.remove(PhaseChangeType.FREEZE);
				return;
			}

			for (final TempBlock tb : this.blocks) {
				if (tb.getLocation().getWorld() != this.player.getWorld()) {
					tb.revertBlock();
					this.blocks.remove(tb);
					PLAYER_BY_BLOCK.remove(tb);
					BLOCKS.remove(tb.getBlock());
				} else if (tb.getLocation().distanceSquared(this.player.getLocation()) > (this.controlRadius * this.controlRadius)) {
					tb.revertBlock();
					this.blocks.remove(tb);
					PLAYER_BY_BLOCK.remove(tb);
					BLOCKS.remove(tb.getBlock());
				}
			}
		}

		if (this.active_types.contains(PhaseChangeType.MELT)) {
			if (!this.player.isSneaking() || !this.bPlayer.canBend(this)) {
				this.finishMelt();
				return;
			}
			if (this.meltRadius > this.meltMaxRadius) {
				this.meltRadius = 1;
			}
			final Block aimed = aimedBlock();
			if (this.loadedMeltCell(aimed) && (isIce(aimed) || isSnow(aimed))) this.resetMeltLocation(aimed.getLocation());
			if (this.meltLoc != null) this.meltArea(this.meltLoc, this.meltRadius);
		}

		if (this.active_types.contains(PhaseChangeType.CUSTOM)) {
			for (final TempBlock tb : this.blocks) {
				if (tb.getLocation().getWorld() != this.player.getWorld()) {
					tb.revertBlock();
					this.blocks.remove(tb);
					PLAYER_BY_BLOCK.remove(tb);
					BLOCKS.remove(tb.getBlock());
				} else if (tb.getLocation().distanceSquared(this.player.getLocation()) > (this.controlRadius * this.controlRadius)) {
					tb.revertBlock();
					this.blocks.remove(tb);
					PLAYER_BY_BLOCK.remove(tb);
					BLOCKS.remove(tb.getBlock());
				}
			}
		}

		ownedMelt.entrySet().removeIf(entry -> {
			if (TempBlock.get(entry.getKey()) == entry.getValue()) return false;
			melted_blocks.remove(entry.getKey());
			return true;
		});
		if (this.active_types.isEmpty() && ownedMelt.isEmpty()) {
			this.remove();
		}
	}

	public void startNewType(final PhaseChangeType type) {
		if (this.player == null || this.player.getWorld() != this.castWorld) return;
		if (type == PhaseChangeType.MELT) {
			if (this.active_types.contains(PhaseChangeType.MELT) || this.bPlayer.isOnCooldown("PhaseChangeMelt")) {
				return;
			}
		}

		this.active_types.add(type);
		this.setFields(type);
	}

	public void setFields(final PhaseChangeType type) {
		this.sourceRange = getConfig().getDouble("Abilities.Water.PhaseChange.Range", 7);
		switch (type) {
			case FREEZE:
				this.depth = (int) getConfig().getInt("Abilities.Water.PhaseChange.Freeze.Depth");
				this.controlRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Freeze.ControlRadius");
				this.freezeCooldown = getConfig().getLong("Abilities.Water.PhaseChange.Freeze.Cooldown");
				this.freezeRadius = getConfig().getInt("Abilities.Water.PhaseChange.Freeze.Radius");

				this.recalculateAttributes();
				Block aimed = aimedBlock();
				if (aimed != null) this.freezeArea(aimed.getLocation());
				return;
			case MELT:
				this.meltChanged = false;
				this.meltRadius = 1;
				this.meltTicks = 1;
				this.meltLoc = null;
				this.meltShell.clear();
				this.meltCooldown = getConfig().getLong("Abilities.Water.PhaseChange.Melt.Cooldown");
				this.meltSpeed = getConfig().getDouble("Abilities.Water.PhaseChange.Melt.Speed");
				this.meltMaxRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Melt.Radius");
				this.allowMeltFlow = getConfig().getBoolean("Abilities.Water.PhaseChange.Melt.AllowFlow");
				return;
			case CUSTOM:
				this.depth = (int) getConfig().getInt("Abilities.Water.PhaseChange.Freeze.Depth");
				this.controlRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Freeze.ControlRadius");
				this.freezeCooldown = getConfig().getLong("Abilities.Water.PhaseChange.Freeze.Cooldown");
				this.freezeRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Freeze.Radius");

				this.meltRadius = 1;
				this.meltTicks = 1;
				this.meltLoc = null;
				this.meltShell.clear();
				this.meltCooldown = getConfig().getLong("Abilities.Water.PhaseChange.Melt.Cooldown");
				this.meltSpeed = getConfig().getDouble("Abilities.Water.PhaseChange.Melt.Speed");
				this.meltMaxRadius = getConfig().getDouble("Abilities.Water.PhaseChange.Melt.Radius");
				this.allowMeltFlow = getConfig().getBoolean("Abilities.Water.PhaseChange.Melt.AllowFlow");
		}
	}

	private Block aimedBlock() {
		return player.getTargetBlockExact((int) Math.ceil(Math.clamp(sourceRange, 0, 128)), org.bukkit.FluidCollisionMode.ALWAYS);
	}

	public void resetMeltLocation(final Location loc) {
		if (this.meltLoc == null) {
			this.meltLoc = loc;
			return;
		}

		if (this.meltLoc.getWorld().equals(loc.getWorld()) && this.meltLoc.distance(loc) < 1) {
			return;
		}

		if (!loc.equals(this.meltLoc)) {
			this.meltLoc = loc;
			this.meltShell.clear();
			this.meltRadius = 1;
		}
	}

	public ArrayList<BlockFace> getBlockFacesTowardsPlayer(final Location center) {
		final ArrayList<BlockFace> faces = new ArrayList<>();
		final Vector toPlayer = GeneralMethods.getDirection(center, this.player.getEyeLocation());
		final double[] vars = { toPlayer.getX(), toPlayer.getY(), toPlayer.getZ() };
		for (int i = 0; i < 3; i++) {
			if (vars[i] != 0) {
				faces.add(GeneralMethods.getBlockFaceFromValue(i, vars[i]));
			} else {
				continue;
			}
		}
		return faces;
	}

	public ArrayList<Block> getBlocksToFreeze(final Location center, final double radius) {
		final ArrayList<Block> blocks = new ArrayList<>();
		final int r = Math.clamp((int) radius, 1, 16);
		Block aimed = center.getBlock();
		int depth = Math.clamp(this.depth, 1, 2);
		Block base = aimed.getRelative(0, 1 - depth, 0);
		BlockFace[] faces = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -r; y < r; y++) {
			if (x*x + y*y + z*z >= r*r) continue;
			Block cell = base.getRelative(x,y,z);
			if ((!isWater(cell) && cell.getType() != Material.BUBBLE_COLUMN) || TempBlock.isTempBlock(cell) && TempBlock.get(cell) != ownedMelt.get(cell)) continue;
			boolean exposed = cell.equals(aimed);
			for (BlockFace face : faces) {
				if (exposed) break;
				for (int i = 1; i <= depth; i++) {
					Block neighbor = cell.getRelative(face, i);
					if (neighbor.getType().isAir()) { exposed = true; break; }
					if (!isWater(neighbor) && neighbor.getType() != Material.BUBBLE_COLUMN && !BLOCKS.contains(neighbor)) break;
				}
			}
			if (exposed) blocks.add(cell);
		}
        for (int layer = depth - 1; layer >= 0; layer--) {
            Block priority = aimed.getRelative(0, -layer, 0);
            if (blocks.remove(priority)) blocks.addFirst(priority);
        }
		return blocks;
	}

	public void freezeArea(final Location center, final double radius, final PhaseChangeType type) {
		if (type == PhaseChangeType.FREEZE) {
			if (this.bPlayer.isOnCooldown("PhaseChangeFreeze")) {
				return;
			}
		}

		int before = this.blocks.size();

		final ArrayList<Block> toFreeze = this.getBlocksToFreeze(center, radius);
		for (final Block b : toFreeze) {
			this.freeze(b);
		}

		if (this.blocks.size() > before) {
			if (type == PhaseChangeType.FREEZE) {
				this.bPlayer.addCooldown("PhaseChangeFreeze", this.freezeCooldown);
			}
		}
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
		if (b.getWorld() != this.player.getWorld()) {
			return;
		}

		if (b.getLocation().distanceSquared(this.player.getLocation()) > this.controlRadius * this.controlRadius) {
			return;
		}

		if (RegionProtection.isRegionProtected(this.player, b.getLocation(), this)) {
			return;
		}

		if ((!isWater(b) && b.getType() != Material.BUBBLE_COLUMN) || !b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5), .5,.5,.5,
				entity -> entity instanceof org.bukkit.entity.LivingEntity).isEmpty()) {
			return;
		}

		TempBlock existing = TempBlock.get(b);
		if (existing != null) {
			if (existing != ownedMelt.get(b)) return;
			ownedMelt.remove(b);
			melted_blocks.remove(b);
			existing.revertBlock();
			if (!isWater(b)) return;
		}
		TempBlock tb = new TempBlock(b, Material.ICE);
		tb.setCanSuffocate(false);
		this.blocks.add(tb);
		PLAYER_BY_BLOCK.put(tb, this.player);
		BLOCKS.add(tb.getBlock());
		playIcebendingSound(b.getLocation());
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
		if (!this.active_types.remove(PhaseChangeType.MELT)) return;
		final boolean changed = this.meltChanged;
		this.meltChanged = false;
		this.meltLoc = null;
		this.meltShell.clear();
		this.meltRadius = 1;
		this.meltTicks = 0;
		if (changed) this.bPlayer.addCooldown("PhaseChangeMelt", this.meltCooldown);
	}

	private boolean loadedMeltCell(final Block block) {
		return block != null && this.castWorld != null && block.getWorld() == this.castWorld
				&& this.player.getWorld() == this.castWorld && block.getY() >= this.castWorld.getMinHeight()
				&& block.getY() < this.castWorld.getMaxHeight() && this.castWorld.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	public void meltArea(final Location center, final int radius) {
		if (center == null || center.getWorld() != this.castWorld || !this.loadedMeltCell(center.getBlock())) return;
		int r = Math.clamp(radius, 1, 12);
		if (meltShell.isEmpty()) {
			var cells = new ArrayList<Block>();
			for (int x = -r; x <= r; x++) for (int y = -r; y < r; y++) for (int z = -r; z <= r; z++) {
				int distance = x*x + y*y + z*z;
				if (distance < r*r && distance >= (r-1)*(r-1)) cells.add(center.getBlock().getRelative(x,y,z));
			}
			java.util.Collections.shuffle(cells);
			meltShell.addAll(cells);
		}
		meltTicks = Math.min(8, meltTicks + Math.clamp(meltSpeed, .01, 128) / 20);
		for (int inspected = 0; inspected < 32 && meltTicks >= 1 && !meltShell.isEmpty(); inspected++) {
			Block cell = meltShell.removeFirst();
			if (!this.loadedMeltCell(cell) || (!isIce(cell) && !isSnow(cell))) continue;
			final TempBlock beforeLayer = TempBlock.get(cell);
			final var beforeData = cell.getBlockData();
			melt(cell);
			if (TempBlock.get(cell) != beforeLayer || !beforeData.equals(cell.getBlockData())) {
				if (this.active_types.contains(PhaseChangeType.MELT)) this.meltChanged = true;
				meltTicks--;
			}
		}
		if (meltShell.isEmpty()) meltRadius = r >= Math.min(12, meltMaxRadius) ? 1 : r + 1;
	}

	public void meltArea(final Location center) {
		this.meltArea(center, this.meltRadius);
	}

	public void melt(final Block b) {
		if (!this.loadedMeltCell(b)) {
			return;
		}
		if (b.getLocation().distanceSquared(this.player.getLocation()) > this.controlRadius * this.controlRadius) {
			return;
		}
		if (RegionProtection.isRegionProtected(this.player, b.getLocation(), this)) {
			return;
		}
		if (SurgeWall.getWallBlocks().containsKey(b)) {
			return;
		}
		if (SurgeWave.isBlockWave(b)) {
			return;
		}
		if (!SurgeWave.canThaw(b)) {
			SurgeWave.thaw(b);
			return;
		}
		if (!Torrent.canThaw(b)) {
			Torrent.thaw(b);
			return;
		}
		if (WaterArmsSpear.canThaw(b)) {
			WaterArmsSpear.thaw(b);
			return;
		}
		if (WaterSpoutWave.canThaw(b)) {
			WaterSpoutWave.thaw(b);
			return;
		}
		TempBlock existing = TempBlock.get(b);
		if (existing != null && PLAYER_BY_BLOCK.containsKey(existing)) {
			thaw(existing);
			return;
		}
		if (existing != null && existing != ownedMelt.get(b)) return;
		boolean layers = b.getBlockData() instanceof Snow;
		org.bukkit.block.data.BlockData next;
		if (layers) {
			Snow snow = (Snow) b.getBlockData();
			if (snow.getLayers() == snow.getMinimumLayers()) next = Material.AIR.createBlockData();
			else { snow.setLayers(snow.getLayers() - 1); next = snow; }
		} else if (isIce(b) || b.getType() == Material.SNOW_BLOCK) {
			next = (b.getWorld().getEnvironment() == World.Environment.NETHER ? Material.AIR : Material.WATER).createBlockData();
		} else return;

		if (!layers && allowMeltFlow) {
			b.setBlockData(next);
		} else {
			if (existing != null) existing.revertBlock();
			if (ownedMelt.size() >= 4096 && !ownedMelt.containsKey(b)) return;
			TempBlock change = new TempBlock(b, next, layers ? 120000L : 0L, this);
			ownedMelt.put(b, change);
			melted_blocks.addIfAbsent(b);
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
		if (!PLAYER_BY_BLOCK.containsKey(tb)) {
			return false;
		} else {
			final Player p = PLAYER_BY_BLOCK.get(tb);
			final PhaseChange pc = getAbility(p, PhaseChange.class);
			if (pc == null) {
				return false;
			}
			PLAYER_BY_BLOCK.remove(tb);
			BLOCKS.remove(tb.getBlock());
			if (pc.getFrozenBlocks() != null) {
				pc.getFrozenBlocks().remove(tb);
				tb.revertBlock();
				return true;
			}
			return false;
		}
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
		if (this.active_types.contains(PhaseChangeType.FREEZE) || this.active_types.contains(PhaseChangeType.CUSTOM)) {
			for (final TempBlock tb : this.blocks) {
				PLAYER_BY_BLOCK.remove(tb);
				BLOCKS.remove(tb.getBlock());
				tb.revertBlock();
			}
			this.blocks.clear();
		}
	}

	public void revertMeltedBlocks() {
		for (var change : ownedMelt.entrySet()) {
			if (TempBlock.get(change.getKey()) == change.getValue()) change.getValue().revertBlock();
		}
		ownedMelt.clear();
		melted_blocks.clear();
	}

	@Override
	public void remove() {
		if (this.isRemoved()) return;
		if (this.isStarted()) this.finishMelt();
		super.remove();
		this.revertFrozenBlocks();
		this.revertMeltedBlocks();
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public String getName() {
		return "PhaseChange";
	}

	@Override
	public Location getLocation() {
		return null;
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
