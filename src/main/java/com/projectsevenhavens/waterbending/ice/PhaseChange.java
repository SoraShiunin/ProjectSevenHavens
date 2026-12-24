package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.waterbending.WaterPace;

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
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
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
	private final java.util.ArrayDeque<WaterSourceVolume.Selection> freezing = new java.util.ArrayDeque<>();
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
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
	private double meltTicks = 0;
	private boolean meltChanged;
	private boolean allowMeltFlow;
	private final CopyOnWriteArrayList<Block> melted_blocks = new CopyOnWriteArrayList<>();

	private static final int MAX_CELLS = 4096;
	private static final java.util.Set<java.util.UUID> OPENING = new java.util.HashSet<>();
	private boolean committed;
	private boolean paying;
	private boolean updating;
	private boolean closing;

	public PhaseChange(final Player player, final PhaseChangeType type) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();
		if (bPlayer == null || type == null || isCooling(type) || hasAbility(player, PhaseChange.class)
				|| getAbilities(PhaseChange.class).size() + OPENING.size() >= 256 || !OPENING.add(player.getUniqueId())) return;
		try {
			if (type != PhaseChangeType.CUSTOM && !bPlayer.canBend(this)) return;
			// Cache both lanes before CoreAbility applies day/night and other attribute modifiers.
			setFields(PhaseChangeType.CUSTOM);
			start(false);
		} finally {
			OPENING.remove(player.getUniqueId());
		}
		if (isStarted() && !isRemoved()) {
			startNewType(type);
			closeIfIdle();
		}
	}

	private boolean isCooling(PhaseChangeType type) {
		return type == PhaseChangeType.FREEZE && bPlayer.isOnCooldown("PhaseChangeFreeze")
				|| type == PhaseChangeType.MELT && bPlayer.isOnCooldown("PhaseChangeMelt");
	}

	private boolean live() {
		return isStarted() && !isRemoved() && !closing && player.isOnline() && !player.isDead()
				&& player.getWorld() == castWorld && getRunningTicks() <= 2400;
	}

	/** One activation per live terrain session. Only a validated edit may trigger it. */
	private boolean commitEdit() {
		if (!live() || paying) return false;
		if (committed) return true;
		paying = true;
		try {
			if (!bPlayer.canBendIgnoreBindsCooldowns(this) || !live()) return false;
			committed = Stamina.spend(this, false);
			if (!committed) remove();
			return committed && live();
		} finally {
			paying = false;
		}
	}

	@Override
	public boolean consumesSustainedStamina() { return committed; }

	private void closeIfIdle() {
		if (closing || updating || isRemoved()) return;
		if (frost != null || !freezing.isEmpty()) return;
		if (blocks.isEmpty()) active_types.remove(PhaseChangeType.FREEZE);
		if (active_types.isEmpty() && ownedMelt.isEmpty()) remove();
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
			if (layer.isReverted() || layer.forgetIfExternallyChanged() || at.getWorld() != castWorld
					|| at.add(.5, .5, .5).distanceSquared(player.getLocation()) > controlRadius * controlRadius) retireFrozen(layer);
		}
		ownedMelt.entrySet().removeIf(entry -> {
			var layer = entry.getValue();
			if (!layer.isReverted() && !layer.forgetIfExternallyChanged()) return false;
			melted_blocks.remove(entry.getKey());
			return true;
		});
	}

	@Override
	public void progress() {
		if (updating || closing || isRemoved()) return;
		if (!live() || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
		prune();
		if (frost != null || !freezing.isEmpty()) {
			updating = true;
			try {
				if (frost != null) advanceFrost();
				else freezeStep();
			} finally {
				updating = false;
			}
			if (!live()) return;
		}
		if (active_types.contains(PhaseChangeType.MELT)) {
			if (!player.isSneaking() || !bPlayer.canBend(this)) {
				finishMelt();
			} else {
				if (meltRadius > meltMaxRadius) meltRadius = 1;
				if (thaw == null) thaw = new ThermalPulse(this, sourceRange);
				var result = thaw.advance(this, ElementalPart.THAW, this::commitEdit);
				if (!live() || thaw == null) return;
				if (result == ThermalPulse.Result.CONTACT) meltChanged = true;
				if (result == ThermalPulse.Result.SURFACE) {
					Block aimed = thaw.surface();
					if (loadedMeltCell(aimed) && (isIce(aimed) || isSnow(aimed))) resetMeltLocation(aimed.getLocation());
				}
				if (result != ThermalPulse.Result.MOVING) thaw = null;
				if (meltLoc != null) meltArea(meltLoc, meltRadius);
			}
		}
		closeIfIdle();
	}

	public void startNewType(final PhaseChangeType type) {
		if (type == null || updating || paying || closing || !isStarted() || isRemoved() || isCooling(type)) return;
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
			if (type != PhaseChangeType.CUSTOM && (!bPlayer.canBend(this) || !live())) return;
			if (isCooling(type)) return;
			if (type == PhaseChangeType.FREEZE) {
				if (!Reaction.COLD_FREEZES_WATER.enabled() || frost != null || !freezing.isEmpty()) return;
				if (ContactFields.aim(this, 0, ElementalPart.FROST, this::commitEdit)) {
					bPlayer.addCooldown("PhaseChangeFreeze", freezeCooldown);
					playIcebendingSound(player.getLocation());
					return;
				}
				frost = new ThermalPulse(this, sourceRange);
			} else if (!active_types.contains(type)) {
				active_types.add(type);
				if (type == PhaseChangeType.MELT) {
					meltChanged = ContactFields.aim(this, 0, ElementalPart.THAW, this::commitEdit);
					thaw = new ThermalPulse(this, sourceRange);
					meltRadius = 1;
					meltTicks = 1;
					meltLoc = null;
					meltShell.clear();
				}
			}
		} finally {
			updating = false;
			closeIfIdle();
		}
	}

	/** Configuration only. No terrain changes or activation during setup. */
	public void setFields(final PhaseChangeType type) {
		this.sourceRange = getConfig().getDouble("Abilities.Water.PhaseChange.Range", 7);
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

	private void advanceFrost() {
		if (isCooling(PhaseChangeType.FREEZE) || !Reaction.COLD_FREEZES_WATER.enabled()) { frost = null; return; }
		ThermalPulse pulse = frost;
		var result = pulse.advance(this, ElementalPart.FROST, this::commitEdit);
		if (result == ThermalPulse.Result.MOVING) return;
		frost = null;
		if (!live()) return;
		if (result == ThermalPulse.Result.SURFACE) {
			Block aimed = pulse.surface();
			if (!loadedMeltCell(aimed)) return;
			TempBlock held = TempBlock.get(aimed);
			if (held == null || held.surface() != ElementalPart.HELD_WATER) {
				freezeArea(aimed.getLocation());
				return;
			}
			// A refused change to held water must never fall through into the terrain behind it.
			if (!editable(aimed) || !TerrainReactions.freezeHeld(this, aimed, this::commitEdit)) return;
		} else if (result != ThermalPulse.Result.CONTACT) return;
		bPlayer.addCooldown("PhaseChangeFreeze", freezeCooldown);
		if (live()) playIcebendingSound(pulse.head());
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
			if (!loadedMeltCell(cell) || TempBlock.isTempBlock(cell)
					|| cell.getType() != Material.WATER && cell.getType() != Material.BUBBLE_COLUMN) continue;
			boolean exposed = cell.equals(aimed);
			for (BlockFace face : faces) {
				if (exposed) break;
				for (int i = 1; i <= depth; i++) {
					Block neighbor = cell.getRelative(face, i);
					if (!loadedMeltCell(neighbor)) break;
					if (neighbor.getType().isAir()) { exposed = true; break; }
					if (!isWater(neighbor) && neighbor.getType() != Material.BUBBLE_COLUMN
							&& PLAYER_BY_BLOCK.get(TempBlock.get(neighbor)) != player) break;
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
		if (!live() || center == null || center.getWorld() != castWorld || !loadedMeltCell(center.getBlock())
				|| type == PhaseChangeType.FREEZE && isCooling(type)) return;
		if (type != PhaseChangeType.FREEZE) {
			for (Block cell : getBlocksToFreeze(center, radius)) {
				if (!live() || blocks.size() >= MAX_CELLS) break;
				freezeCell(cell);
			}
			return;
		}
		if (!freezing.isEmpty()) return;
		freezeCommitted = false;
		freezeTarget = center.getBlock().getLocation().add(.5, .5, .5);
		freezeStarted = getCurrentTick();
		var cells = getBlocksToFreeze(center, radius);
		cells.sort(java.util.Comparator.comparingDouble(this::freezeDistanceSquared));
		for (Block cell : cells) {
			if (freezing.size() + blocks.size() >= MAX_CELLS) break;
			freezing.addLast(WaterSourceVolume.Selection.capture(cell));
		}
		freezeStep();
	}

	private double freezeDistanceSquared(Block cell) {
		double x = cell.getX() - freezeTarget.getBlockX(), y = cell.getY() - freezeTarget.getBlockY(), z = cell.getZ() - freezeTarget.getBlockZ();
		return x*x + y*y + z*z;
	}

	private void freezeStep() {
		double spread = EffectTravel.reach(getCurrentTick() - freezeStarted, WaterPace.UTILITY.scale(1.0), 32);
		int budget = cadence.budget(128, WaterPace.UTILITY);
		for (int inspected = 0; inspected < budget && !freezing.isEmpty() && live(); inspected++) {
			if (freezeDistanceSquared(freezing.getFirst().source()) > spread * spread) break;
			var expected = freezing.removeFirst();
			if (!expected.matches(expected.source()) || !freezeCell(expected.source())) continue;
			if (freezeCommitted) continue;
			freezeCommitted = true;
			bPlayer.addCooldown("PhaseChangeFreeze", freezeCooldown);
			if (live() && loadedMeltCell(freezeTarget.getBlock())) playIcebendingSound(freezeTarget);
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
		freezeCell(b);
	}

	private boolean editable(Block cell) {
		return live() && loadedMeltCell(cell)
				&& cell.getLocation().add(.5, .5, .5).distanceSquared(player.getLocation()) <= controlRadius * controlRadius
				&& !RegionProtection.isRegionProtected(player, cell.getLocation(), this);
	}

	private boolean freezeCell(Block b) {
		if (!Reaction.COLD_FREEZES_WATER.enabled()) return false;
		if (blocks.size() >= MAX_CELLS || !editable(b) || TempBlock.isTempBlock(b)
				|| b.getType() != Material.WATER && b.getType() != Material.BUBBLE_COLUMN
				|| !b.getWorld().getNearbyEntities(b.getLocation().add(.5, .5, .5), .5, .5, .5,
						entity -> entity instanceof org.bukkit.entity.LivingEntity && !entity.isDead()).isEmpty()
				|| !commitEdit()) return false;
		TempBlock layer = new TempBlock(b, Material.ICE.createBlockData(), this).setCanSuffocate(false)
		    .surface(ElementalPart.ICE, PhaseChange::thaw);
		if (!live() || !layer.isExposed()) {
			WaterSourceVolume.releaseLayer(layer);
			return false;
		}
		if (!active_types.contains(PhaseChangeType.FREEZE)) active_types.add(PhaseChangeType.FREEZE);
		blocks.add(layer);
		PLAYER_BY_BLOCK.put(layer, player);
		BLOCKS.add(b);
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
		final boolean changed = this.meltChanged;
		this.meltChanged = false;
		this.meltLoc = null;
		this.meltShell.clear();
		this.meltRadius = 1;
		this.meltTicks = 0;
		if (changed) this.bPlayer.addCooldown("PhaseChangeMelt", this.meltCooldown);
		closeIfIdle();
	}

	private boolean loadedMeltCell(final Block block) {
		return block != null && this.castWorld != null && block.getWorld() == this.castWorld
				&& this.player.getWorld() == this.castWorld && block.getY() >= this.castWorld.getMinHeight()
				&& block.getY() < this.castWorld.getMaxHeight() && this.castWorld.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	public void meltArea(final Location center, final int radius) {
		if (!live() || center == null || center.getWorld() != this.castWorld || !this.loadedMeltCell(center.getBlock())) return;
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
		meltTicks = Math.min(8, meltTicks + WaterPace.UTILITY.scale(Math.clamp(meltSpeed, .01, 128)) / 20);
		for (int inspected = 0; live() && inspected < 32 && meltTicks >= 1 && !meltShell.isEmpty(); inspected++) {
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
		if (!Reaction.HEAT_THAWS_ICE.enabled()) return;
		if (!editable(b) || !isIce(b) && !isSnow(b) || b.getType() == Material.POWDER_SNOW_CAULDRON
				|| b.getState() instanceof org.bukkit.block.TileState) return;
		TempBlock existing = TempBlock.get(b);
		if (existing != null && !existing.isExposed()) return;
		if (existing != null && existing != ownedMelt.get(b)) {
			if (existing.surface().matter() == ElementalPart.Matter.ICE && TerrainReactions.canChange(player, existing)
					&& commitEdit() && editable(b) && TerrainReactions.canChange(player, existing)) TerrainReactions.releaseIce(existing);
			return;
		}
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
			if (existing != null || !commitEdit()) return;
			// A released thaw has its own recovery clock. It should not keep draining stamina.
			if (next.getMaterial() == Material.WATER && (!WaterSourceVolume.isIceMaterial(b.getType())
					|| WaterSourceVolume.reusableIce(b))) TempBlock.flowingMelt(b);
			else new TempBlock(b, next, TempBlock.terrainRecoveryTime());
		} else {
			if ((ownedMelt.size() >= MAX_CELLS && existing == null) || !commitEdit()) return;
			// Install the next snow layer first so retiring the previous one cannot expose the original terrain.
			TempBlock change = new TempBlock(b, next, TempBlock.terrainRecoveryTime(), this);
			if (!live() || !change.isExposed()) {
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
		if (tb == null || !tb.isExposed()) return false;
		Player owner = PLAYER_BY_BLOCK.get(tb);
		if (owner == null) return false;
		PhaseChange phase = getAbility(owner, PhaseChange.class);
		if (phase == null || !phase.blocks.contains(tb)) return false;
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
		if (closing || isRemoved()) return;
		closing = true;
		try {
			freezing.clear();
			if (isStarted()) finishMelt();
		} finally {
			super.remove();
			revertFrozenBlocks();
			revertMeltedBlocks();
		}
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
