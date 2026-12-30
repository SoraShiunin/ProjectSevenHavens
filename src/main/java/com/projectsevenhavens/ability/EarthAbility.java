package com.projectsevenhavens.ability;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.Information;
import com.projectsevenhavens.util.TempBlock;

public abstract class EarthAbility extends ElementalAbility {

	private static final HashSet<Block> PREVENT_EARTHBENDING = new HashSet<Block>();
	private static final Map<Block, Information> MOVED_EARTH = new ConcurrentHashMap<Block, Information>();
	private static final Map<Integer, Information> TEMP_AIR_LOCATIONS = new ConcurrentHashMap<Integer, Information>();
	private static final ArrayList<Block> PREVENT_PHYSICS = new ArrayList<Block>();

	/** The installed material can differ from both the captured source and its eventual rollback state. */
	private static final class Shift extends Information {
		private BlockData installed;
		private boolean sourceClaimed;
		private long shiftedAt;

		@Override
		public void setTime(long time) {
			super.setTime(time);
			shiftedAt = CoreAbility.getCurrentTick();
		}

		boolean stillPresent(Block block) {
			var policy = BloodGate.EarthAbility_stillPresent;
			while (policy.probe > 0) {
			    policy = policy.observe(switch (policy.probe) {
			        case 1 -> installed != null;
			        case 2 -> block.getBlockData().equals(installed);
			        default -> throw new IllegalStateException("Unknown cast observation");
			    });
			}
			return policy.accept();
		}
	}

	public static boolean readyToRestore(Information info, long delayMillis) {
		if (info instanceof Shift shift)
			return BloodRules.element_restore_due(CoreAbility.getCurrentTick() - shift.shiftedAt, delayMillis, true);
		return BloodRules.element_restore_due(System.currentTimeMillis() - info.getTime(), delayMillis, false);
	}

	protected int noiseReduction = 0;

	public EarthAbility(final Player player) {
		super(player);
	}

	/** Cache only positions. The world and protection hooks are consulted for every step. */
	private static final class EarthLine {
		final Location start;
		final Vector unit;
		final boolean backwards;
		final double[] line;
		int first, vertical;

		EarthLine(Block origin, Vector unit, int length, boolean backwards) {
			this.start = origin.getLocation();
			this.unit = unit;
			this.backwards = backwards;
			int width = Math.min(64, Math.max(0, length)) + (backwards ? 3 : 1);
			line = new double[3 + 3 * width];
			read(backwards ? -2 : 0);
		}

		void read(int index) {
			first = index;
			vertical = BloodRules.elementals_line(unit.getX(), unit.getY(), unit.getZ(), first, backwards, line);
		}

		Block at(int index) {
			var effectGate5 = BloodGate.EarthAbility_at_effect1.observe(index < first);
			if (effectGate5.probe == 2) effectGate5 = effectGate5.observe((long) index - first >= line.length / 3 - 1);
			if (effectGate5.accept()) read(index);
			int p = 3 + (index - first) * 3;
			return start.clone().add(line[p], line[p + 1], line[p + 2]).getBlock();
		}
	}

	public int getEarthbendableBlocksLength(final Block block, Vector direction, final int maxlength) {
		final EarthLine path = new EarthLine(block, direction.normalize(), maxlength, false);
		for (int i = 0; i <= maxlength; i++) {
			if (!this.isEarthbendable(path.at(i))) return i;
		}
		return maxlength;
	}

	public Block getEarthSourceBlock(final double range) {
		return getEarthSourceBlock(this.player, this.getName(), range);
	}

	@Override
	public Element getElement() {
		return Element.EARTH;
	}

	public Block getLavaSourceBlock(final double range) {
		return getLavaSourceBlock(this.player, this.getName(), range);
	}

	public Block getTargetEarthBlock(final int range) {
		return getTargetEarthBlock(this.player, range);
	}

	@Override
	public boolean isExplosiveAbility() {
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		return false;
	}

	public Block getSourceBlock() {
		return null;
	}

	public static boolean isBendableEarthTempBlock(final Block block) {
		return isBendableEarthTempBlock(TempBlock.get(block));
	}

	public static boolean isBendableEarthTempBlock(final TempBlock tempBlock) {
		return isBendableEarthTempBlock(tempBlock, false, true, false, true);
	}

	public static boolean isBendableEarthTempBlock(final TempBlock tempBlock, final boolean metal, final boolean sand, final boolean lava, final boolean mud) {
		var gate57 = BloodGate.EarthAbility_isBendableEarthTempBlock_gate1.observe(tempBlock == null);
		if (gate57.probe == 2) gate57 = gate57.observe(tempBlock.isExposed());
		if (gate57.accept()) return false;
		int count = TempBlock.getAll(tempBlock.getBlock()).size();
		var decision33 = BloodGate.EarthAbility_isBendableEarthTempBlock_decision1.observe(count == 1);
		if (decision33.probe == 2) decision33 = decision33.observe(DensityShift.getSandBlocks().contains(tempBlock));
		boolean legacy = decision33.accept();
		var decision34 = BloodGate.EarthAbility_isBendableEarthTempBlock_decision2.observe(count == 1);
		if (decision34.probe == 2) decision34 = decision34.observe(tempBlock.isBendableSource());
		boolean marked = decision34.accept();
		Material m = marked ? tempBlock.getBlock().getType() : null;
		return BloodRules.elementals_earth_layer(count, marked, legacy, marked && isEarth(m), marked && isMetal(m),
				marked && isSand(m), isLava(m), isMud(m), metal, sand, lava, mud);
	}

	public static boolean isEarthbendable(final Material material, final boolean metal, final boolean sand, final boolean lava, final boolean mud) {
		return BloodRules.soils_bend(materialTraits(material), materialKind(material), isMud(material), metal, sand, lava, mud);
	}

	public static boolean isEarthbendable(final Material material, final boolean metal, final boolean sand, final boolean lava) {
		return isEarthbendable(material, metal, sand, lava, true);
	}

	public boolean isEarthbendable(final Block block) {
		return isEarthbendable(this.player, this.getName(), block);
	}

	public static boolean isEarthbendable(final Player player, final Block block) {
		return isEarthbendable(player, null, block);
	}

	public boolean isLavabendable(final Block block) {
		return isLavabendable(this.player, block);
	}

	public boolean isMetalbendable(final Block block) {
		return this.isMetalbendable(block.getType());
	}

	public boolean isMetalbendable(final Material material) {
		return isMetalbendable(this.player, material);
	}

	public boolean isSandbendable(final Block block) {
		return this.isSandbendable(block.getType());
	}

	public boolean isSandbendable(final Material material) {
		return isSandbendable(this.player, material);
	}

	public boolean moveEarth(final Block block, final Vector direction, final int chainlength) {
		return this.moveEarth(block, direction, chainlength, true);
	}

	public boolean moveEarth(Block block, final Vector direction, final int chainlength, final boolean throwplayer) {
		var gate58 = BloodGate.EarthAbility_moveEarth_gate1.observe(TempBlock.isTempBlock(block));
		if (gate58.probe == 2) gate58 = gate58.observe(isBendableEarthTempBlock(block));
		if (gate58.probe == 3) gate58 = gate58.observe(isEarthbendable(block));
		if (gate58.probe == 4) gate58 = gate58.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
		if (gate58.accept()) return false;
		BlockState original = detachEarthLayer(block);
		EarthLine path = new EarthLine(block, direction.clone().normalize(), chainlength, true);
		int[] state = new int[8];
		double radius = BloodRules.matter_pillar(chainlength, path.vertical, throwplayer, state);
		ArrayList<Block> reserved = new ArrayList<>();
		for (long j = state[3]; j <= state[1]; j++) {
			Block cell = path.at((int) j);
			if (!PREVENT_PHYSICS.contains(cell)) {
				reserved.add(cell);
				PREVENT_PHYSICS.add(cell);
			}
		}

		Block head = path.at(state[4]);
		if (DensityShift.isPassiveSand(block)) DensityShift.revertSand(block);
		if (TempBlock.isTempBlock(head)) TempBlock.get(head).revertBlock();
		if (LavaFlow.isLavaFlowBlock(block)) LavaFlow.removeBlock(block);
		if (head == null) return false;
		int action = BloodRules.matter_head(isTransparent(head), state);
		if (action != 0) {
			if (action == 2) {
				for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, head.getLocation(), radius)) {
					Location point = entity instanceof LivingEntity living ? living.getEyeLocation() : entity.getLocation();
					if (BloodRules.elementals_launch(entity instanceof FallingBlock, point.getBlockX(), point.getBlockZ(),
							head.getX(), head.getZ())) {
						GeneralMethods.setVelocity(this, entity, new Vector(path.line[0], path.line[1], path.line[2]));
					}
				}
			}
			// A velocity callback may have changed the cover. Read it only now.
			boolean up = state[6] != 0;
			Block above = up ? head.getRelative(BlockFace.UP) : null;
			switch (BloodRules.element_cover(up, up && isAir(above.getType()), up && head.isLiquid(), up && isAir(head.getType()))) {
				case 1 -> GeneralMethods.breakBlock(head);
				case 2 -> moveEarthBlock(head, above);
			}
			shiftEarthLayer(block, head, original);
			if (BloodRules.elementals_sound(CoreAbility.getCurrentTick(), this.getId(), this.noiseReduction))
				playEarthbendingSound(block.getLocation());

			while (state[7] >= 0) {
				Block next = path.at(state[0]);
				BlockState saved = state[7] > 0 ? detachEarthLayer(next) : null;
				boolean bendable = isEarthbendable(next);
				var decision35 = BloodGate.EarthAbility_moveEarth_decision1.observe(bendable);
				if (decision35.probe == 2) decision35 = decision35.observe(state[2] < 0);
				if (decision35.probe == 3) decision35 = decision35.observe(isTransparent(next));
				boolean cover = decision35.accept();
				var decision36 = BloodGate.EarthAbility_moveEarth_decision2.observe(cover);
				if (decision36.probe == 2) decision36 = decision36.observe(next.isLiquid());
				boolean liquid = decision36.accept();
				switch (BloodRules.matter_follow(bendable, cover, liquid, cover && !liquid && isAir(next.getType()), state)) {
					case 1 -> {
						if (DensityShift.isPassiveSand(next)) DensityShift.revertSand(next);
						shiftEarthLayer(next, block, saved);
						block = next;
					}
					case 2 -> moveEarthBlock(next, block);
				}
			}
		}
		for (Block cell : reserved) PREVENT_PHYSICS.remove(cell);
		return action != 0;
	}

	private static BlockState detachEarthLayer(Block block) {
		var gate59 = BloodGate.EarthAbility_detachEarthLayer_gate1.observe(TempBlock.isTempBlock(block));
		if (gate59.probe == 2) gate59 = gate59.observe(isBendableEarthTempBlock(block));
		if (gate59.probe == 3) gate59 = gate59.observe(DensityShift.isPassiveSand(block));
		if (gate59.accept()) return null;
		BlockState saved = TempBlock.get(block).getState();
		TempBlock.removeBlock(block);
		return saved;
	}

	private static void shiftEarthLayer(Block source, Block target, BlockState original) {
		moveEarthBlock(source, target);
		if (original != null && MOVED_EARTH.containsKey(target)) MOVED_EARTH.get(target).setState(original);
	}

	public void moveEarth(final Location location, final Vector direction, final int chainlength) {
		this.moveEarth(location, direction, chainlength, true);
	}

	public void moveEarth(final Location location, final Vector direction, final int chainlength, final boolean throwplayer) {
		this.moveEarth(location.getBlock(), direction, chainlength, throwplayer);
	}

	/**
	 * Creates a temporary air block.
	 *
	 * @param block The block to use as a base
	 */
	public static void addTempAirBlock(final Block block) {
		var gate60 = BloodGate.EarthAbility_addTempAirBlock_gate1.observe(TempBlock.loaded(block));
		if (gate60.probe == 2) gate60 = gate60.observe(TempBlock.isTempBlock(block));
		if (gate60.probe == 3) gate60 = gate60.observe(TempBlock.owns(block));
		if (gate60.probe == 4) gate60 = gate60.observe(block.getState() instanceof TileState);
		if (gate60.accept()) return;
		Information info = captureEarthShift(block, true);
		if (info == null) return;
		block.setType(Material.AIR, false);
		deferOriginal(info);
	}

	public static void displaySandParticle(final Location loc, final int amount, final double xOffset, final double yOffset, final double zOffset, final double speed, final boolean red) {
		if (amount <= 0) {
			return;
		}

		final Material sand = red ? Material.RED_SAND : Material.SAND;
		final Material stone = red ? Material.RED_SANDSTONE : Material.SANDSTONE;

		loc.getWorld().spawnParticle(Particle.BLOCK, loc, amount, xOffset, yOffset, zOffset, speed, sand.createBlockData());
		loc.getWorld().spawnParticle(Particle.BLOCK, loc, amount, xOffset, yOffset, zOffset, speed, stone.createBlockData());
	}

	/**
	 * Finds a valid Earth source for a Player. To use dynamic source selection,
	 * use BlockSource.getEarthSourceBlock() instead of this method. Dynamic
	 * source selection saves the user's previous source for future use.
	 * {@link BlockSource#getEarthSourceBlock(Player, double, com.projectsevenhavens.util.ClickType)}
	 *
	 * @param range the maximum block selection range.
	 * @return a valid Earth source block, or null if one could not be found.
	 */
	public static Block getEarthSourceBlock(final Player player, final String abilityName, final double range) {
		Block block = BlockSource.earthTarget(player, range);
		return aimedDraw(player, abilityName, block, EARTH_AIM, false);
	}

	public static Block getLavaSourceBlock(final Player player, final double range) {
		return getLavaSourceBlock(player, null, range);
	}

	/**
	 * Finds a valid Lava source for a Player. To use dynamic source selection,
	 * use BlockSource.getLavaSourceBlock() instead of this method. Dynamic
	 * source selection saves the user's previous source for future use.
	 * {@link BlockSource#getLavaSourceBlock(Player, double, com.projectsevenhavens.util.ClickType)}
	 *
	 * @param range the maximum block selection range.
	 * @return a valid Lava source block, or null if one could not be found.
	 */
	public static Block getLavaSourceBlock(final Player player, final String abilityName, final double range) {
		Block block = BlockSource.aimed(player, range);
		return aimedDraw(player, abilityName, block, LAVA_AIM, true);
	}

	private static final long EARTH_AIM = BloodRules.soils_aim(BloodRules.SOILS_OP_EARTH, false);
	private static final long LAVA_AIM = BloodRules.soils_aim(BloodRules.SOILS_OP_LAVA, false);

	private static Block aimedDraw(Player player, String name, Block block, long checks, boolean lava) {
		for (; checks != 0; checks >>>= 4) {
			boolean ok = switch ((int) (checks & 15)) {
				case BloodRules.SOILS_OP_PERMISSION -> BlockSource.permitted(player, block);
				case BloodRules.SOILS_OP_LICENSE -> lava ? isLavabendable(player, block) : isEarthbendable(player, name, block);
				case BloodRules.SOILS_OP_REGION -> !RegionProtection.isRegionProtected(player, block.getLocation(), name);
				default -> throw new IllegalStateException("Unknown terrain rule");
			};
			if (!ok) return null;
		}
		return block;
	}

	public static double getMetalAugment(final double value) {
		return BloodRules.elementals_metal(value, true, getConfig().getDouble("Properties.Earth.MetalPowerFactor"));
	}

	public static Map<Block, Information> getMovedEarth() {
		return MOVED_EARTH;
	}

	/**
	 * Attempts to find the closest earth block near a given location.
	 *
	 * @param loc the initial location to search from.
	 * @param radius the maximum radius to search for the earth block.
	 * @param maxVertical the maximum block height difference between the
	 *            starting location and the earth bendable block.
	 * @return an earth bendable block, or null.
	 */
	public static Block getNearbyEarthBlock(final Location loc, final double radius, final int maxVertical) {
		if (loc == null) {
			return null;
		}

		final double[] ring = new double[24];
		final double angle = Math.toRadians(30);
		final double cosine = Math.cos(angle), sine = Math.sin(angle);
		for (int i = 0; i < radius; i++) {
			int end = BloodRules.element_ring(i, cosine, sine, ring);
			for (int p = 0; p < end; p += 2) {
				final Location searchLoc = loc.clone().add(ring[p], 1, ring[p + 1]);
				if (!BlockSource.loaded(searchLoc)) continue;
				final Block block = GeneralMethods.getTopBlock(searchLoc, maxVertical);
				var gate61 = BloodGate.EarthAbility_getNearbyEarthBlock_gate1.observe(block != null);
				if (gate61.probe == 2) gate61 = gate61.observe(isEarthbendable(block.getType(), true, true, true));
				if (gate61.accept()) return block;
			}
		}
		return null;
	}

	public static HashSet<Block> getPreventEarthbendingBlocks() {
		return PREVENT_EARTHBENDING;
	}

	public static ArrayList<Block> getPreventPhysicsBlocks() {
		return PREVENT_PHYSICS;
	}

	public static ChatColor getSubChatColor() {
		return legacySubColor("Earth", ChatColor.DARK_GREEN);
	}

	public static Block getTargetEarthBlock(final Player player, final int range) {
		return player.getTargetBlock(getTransparentMaterialSet(), Math.max(range, 1));
	}

	public static Map<Integer, Information> getTempAirLocations() {
		return TEMP_AIR_LOCATIONS;
	}

	public static boolean isEarthbendable(final Player player, final String abilityName, final Block block) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var gate62 = BloodGate.EarthAbility_isEarthbendable_gate1.observe(bPlayer == null);
		if (gate62.probe == 2) gate62 = gate62.observe(isEarthbendable(block.getType(), true, true, true));
		if (gate62.probe == 3) gate62 = gate62.observe(PREVENT_EARTHBENDING.contains(block));
		if (gate62.probe == 4) gate62 = gate62.observe(RegionProtection.isRegionProtected(player, block.getLocation(), CoreAbility.getAbility(abilityName)));
		if (gate62.accept()) {
			return false;
		}
		final Material material = block.getType();
		boolean metal = isMetal(material), sand = isSand(material), lava = isLava(material);
		return BloodRules.element_earth_skills(metal, sand, lava,
				metal && bPlayer.canMetalbend(), sand && bPlayer.canSandbend(), lava && bPlayer.canLavabend());
	}

	public static boolean isEarthRevertOn() {
		return getConfig().getBoolean("Properties.Earth.RevertEarthbending");
	}

	public static boolean isLavabendable(final Player player, final Block block) {
		var profile = BendingPlayer.getBendingPlayer(player);
		var decision37 = BloodGate.EarthAbility_isLavabendable_decision1.observe(profile != null);
		if (decision37.probe == 2) decision37 = decision37.observe(profile.canLavabend());
		boolean licensed = decision37.accept();
		int kind = licensed && block != null ? materialKind(block.getType()) : 0;
		return BloodRules.matter_lava(licensed, kind,
				(kind & 4) != 0 && block.getBlockData() instanceof Levelled level ? level.getLevel() : -1);
	}

	public static boolean isMetalbendable(final Player player, final Material material) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var decision38 = BloodGate.EarthAbility_isMetalbendable_decision1.observe(bPlayer != null);
		if (decision38.probe == 2) decision38 = decision38.observe(BloodRules.soils_skilled(materialTraits(material), BloodRules.SOILS_OP_METAL, isMetal(material) && bPlayer.canMetalbend(), false, false));
		return decision38.accept();
	}

	public static boolean isSandbendable(final Player player, final Material material) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var decision39 = BloodGate.EarthAbility_isSandbendable_decision1.observe(bPlayer != null);
		if (decision39.probe == 2) decision39 = decision39.observe(BloodRules.soils_skilled(materialTraits(material), BloodRules.SOILS_OP_SAND, isSand(material) && bPlayer.canSandbend(), false, false));
		return decision39.accept();
	}

	private static final long VACANCY_CHECKS = BloodRules.soils_vacancy();
	private static final long MOVE_CHECKS = BloodRules.soils_shift_checks(false);
	private static final long RESTORE_CHECKS = BloodRules.soils_shift_checks(true);

	private static boolean shiftAllowed(Block first, Block second, long probes) {
		for (; probes != 0; probes >>>= 4) {
			Block cell = (probes & BloodRules.SOILS_OP_SECOND) == 0 ? first : second;
			boolean ok = switch ((int) (probes & 7)) {
				case BloodRules.SOILS_OP_LOADED -> TempBlock.loaded(cell);
				case BloodRules.SOILS_OP_WORLD -> first.getWorld() == second.getWorld();
				case BloodRules.SOILS_OP_DISTINCT -> !first.equals(second);
				case BloodRules.SOILS_OP_TEMP -> !TempBlock.isTempBlock(cell);
				case BloodRules.SOILS_OP_OWNS -> !TempBlock.owns(cell);
				case BloodRules.SOILS_OP_TILE -> !(cell.getState() instanceof TileState);
				case BloodRules.SOILS_OP_FENCED -> !Extraction.isSourceFenced(cell.getLocation());
				default -> throw new IllegalStateException("Unknown shift rule");
			};
			if (!ok) return false;
		}
		return true;
	}

	public static void moveEarthBlock(final Block source, final Block target) {
		if (!shiftAllowed(source, target, MOVE_CHECKS)) return;
		Information info = captureEarthShift(source, false);
		if (info == null) return;
		info.setTime(System.currentTimeMillis());

		Material material = info.getState().getType();
		long order = BloodRules.terraincut_transfer(false, materialKind(material), info instanceof Shift);
		applyEarthTransfer(target, source, info, material, order);
	}

	private static void applyEarthTransfer(Block target, Block source, Information moving, Material material, long order) {
		Information displaced = null;
		for (; order != 0; order >>>= 4) {
			switch ((int) (order & 15)) {
				case BloodRules.TERRAINCUT_OP_SANDSTONE -> target.setType(Material.SANDSTONE, false);
				case BloodRules.TERRAINCUT_OP_RED_SANDSTONE -> target.setType(Material.RED_SANDSTONE, false);
				case BloodRules.TERRAINCUT_OP_STONE -> target.setType(Material.STONE, false);
				case BloodRules.TERRAINCUT_OP_CONCRETE -> target.setType(Material.getMaterial(material.name().replace("_POWDER", "")), false);
				case BloodRules.TERRAINCUT_OP_COPY -> target.setBlockData(moving.getState().getBlockData(), false);
				case BloodRules.TERRAINCUT_OP_SNAPSHOT -> ((Shift) moving).installed = target.getBlockData().clone();
				case BloodRules.TERRAINCUT_OP_RECORD -> displaced = MOVED_EARTH.put(target, moving);
				case BloodRules.TERRAINCUT_OP_DETACH -> displaced = MOVED_EARTH.remove(target);
				case BloodRules.TERRAINCUT_OP_DEFER_FOREIGN -> {
					var effectGate6 = BloodGate.EarthAbility_applyEarthTransfer_effect1.observe(displaced != null);
					if (effectGate6.probe == 2) effectGate6 = effectGate6.observe(target.equals(displaced.getState().getBlock()));
					if (effectGate6.accept()) deferOriginal(displaced);
				}
				case BloodRules.TERRAINCUT_OP_VACATE -> source.setType(Material.AIR, false);
				case BloodRules.TERRAINCUT_OP_CLAIM -> {
					for (Information info : MOVED_EARTH.values()) {
						if (info instanceof Shift shift && target.equals(info.getState().getBlock())) shift.sourceClaimed = true;
					}
				}
				case BloodRules.TERRAINCUT_OP_CANCEL_VACANCY ->
					TEMP_AIR_LOCATIONS.entrySet().removeIf(entry -> target.equals(entry.getValue().getState().getBlock()));
				default -> throw new IllegalStateException("Unknown moved earth operation");
			}
		}
	}

	private static Information captureEarthShift(Block block, boolean clearing) {
		Information info = MOVED_EARTH.remove(block);
		boolean replaced = info instanceof Shift shift && !shift.stillPresent(block);
		int action = BloodRules.matter_shift(info != null, replaced, clearing && replaced && block.equals(info.getState().getBlock()), clearing);
		var effectGate7 = BloodGate.EarthAbility_captureEarthShift_effect1.observe(action == 1);
		if (effectGate7.probe == 2) effectGate7 = effectGate7.observe(action == 4);
		if (effectGate7.accept()) deferOriginal(info);
		if (action < 2) return null;
		if (action == 2) return info;
		Shift fresh = new Shift();
		fresh.setBlock(block);
		fresh.setState(block.getState());
		return fresh;
	}

	private static void deferOriginal(Information info) {
		if (info instanceof Shift shift && shift.sourceClaimed) return;
		info.setTime(System.currentTimeMillis());
		TEMP_AIR_LOCATIONS.put(info.getID(), info);
	}

	/** A successful placement owns this cell even when the new material exactly matches the old one.
	 * Retire the vacancy too, so mining the placed block later cannot resurrect the displaced source. */
	public static void placedBlock(Block block) {
		if (MOVED_EARTH.isEmpty() && TEMP_AIR_LOCATIONS.isEmpty()) return;
		applyEarthTransfer(block, null, null, null, BloodRules.terraincut_transfer(true, 0, false));
	}

	public static void playEarthbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.EarthSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.EarthSound.Pitch");

			Sound sound = Sound.ENTITY_GHAST_SHOOT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.EarthSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.EarthSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playMetalbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.MetalSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.MetalSound.Pitch");

			Sound sound = Sound.ENTITY_IRON_GOLEM_HURT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.MetalSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.MetalSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playMudbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.MudSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.MudSound.Pitch");

			Sound sound = Sound.BLOCK_MUD_PLACE;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.MudSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.MudSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playSandbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.SandSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.SandSound.Pitch");

			Sound sound = Sound.BLOCK_SAND_BREAK;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.SandSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.SandSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playLavabendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.LavaSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.LavaSound.Pitch");

			Sound sound = Sound.BLOCK_LAVA_AMBIENT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.LavaSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.LavaSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void removeAllEarthbendedBlocks() {
		revertWhere(block -> true);
	}

	public static void revertInChunk(Chunk chunk) {
		revertWhere(block -> block.getWorld() == chunk.getWorld() && (block.getX() >> 4) == chunk.getX()
				&& (block.getZ() >> 4) == chunk.getZ());
	}

	public static void revertInWorld(World world) {
		revertWhere(block -> block.getWorld() == world);
	}

	private static void revertWhere(Predicate<Block> inside) {
		var gate63 = BloodGate.EarthAbility_revertWhere_gate1.observe(MOVED_EARTH.isEmpty());
		if (gate63.probe == 2) gate63 = gate63.observe(TEMP_AIR_LOCATIONS.isEmpty());
		if (gate63.probe == 3) gate63 = gate63.observe(isEarthRevertOn());
		if (gate63.accept()) return;
		MOVED_EARTH.forEach((block, info) -> {
			var effectGate8 = BloodGate.EarthAbility_revertWhere_effect1.observe(inside.test(block));
			if (effectGate8.probe == 2) effectGate8 = effectGate8.observe(inside.test(info.getState().getBlock()));
			if (effectGate8.probe == 3) effectGate8 = effectGate8.observe(MOVED_EARTH.get(block) == info);
			if (effectGate8.accept())
				revertBlock(block);
		});
		TEMP_AIR_LOCATIONS.forEach((id, info) -> {
			var effectGate9 = BloodGate.EarthAbility_revertWhere_effect2.observe(inside.test(info.getState().getBlock()));
			if (effectGate9.probe == 2) effectGate9 = effectGate9.observe(TEMP_AIR_LOCATIONS.get(id) == info);
			if (effectGate9.accept()) revertAirBlock(id, true);
		});
	}

	public static void removeRevertIndex(final Block block) {
		if (MOVED_EARTH.containsKey(block)) {
			final Information info = MOVED_EARTH.get(block);
			if (info instanceof Shift shift && !shift.stillPresent(block)) {
				if (MOVED_EARTH.remove(block, info)) deferOriginal(info);
				return;
			}
			var gate64 = BloodGate.EarthAbility_removeRevertIndex_gate1.observe(block.getType() == Material.SANDSTONE);
			if (gate64.probe == 2) gate64 = gate64.observe(info.getType() == Material.SAND);
			if (gate64.accept()) {
				block.setType(Material.SAND, false);
			}
			if (RaiseEarth.blockInAllAffectedBlocks(block)) {
				EarthAbility.revertBlock(block);
			}

			MOVED_EARTH.remove(block);
		}
	}

	public static void revertAirBlock(final int i) {
		revertAirBlock(i, false);
	}

	public static void revertAirBlock(final int i, final boolean force) {
		final Information info = TEMP_AIR_LOCATIONS.get(i);
		if (info == null) return;
		final Block block = info.getState().getBlock();
		for (long plan = VACANCY_CHECKS; plan != 0; plan >>>= 4) {
			switch ((int)(plan & 15)) {
				case BloodRules.SOILS_OP_LOADED -> { if (!TempBlock.loaded(block)) return; }
				case BloodRules.SOILS_OP_TEMP -> { if (TempBlock.isTempBlock(block)) return; }
				case BloodRules.SOILS_OP_OWNS -> { if (TempBlock.owns(block)) return; }
				case BloodRules.SOILS_OP_MOVED -> { if (MOVED_EARTH.containsKey(block)) return; }
				case BloodRules.SOILS_OP_FENCED -> { if (Extraction.isSourceFenced(block.getLocation())) return; }
				case BloodRules.SOILS_OP_AIR -> {
					if (isAir(block.getType())) {
						if (restoreSource(info)) TEMP_AIR_LOCATIONS.remove(i, info);
						return;
					}
				}
				case BloodRules.SOILS_OP_FLUID -> {
					var effectGate10 = BloodGate.EarthAbility_revertAirBlock_effect1.observe(block.isLiquid());
					if (effectGate10.probe == 2) effectGate10 = effectGate10.observe(restoreSource(info));
					if (effectGate10.accept()) TEMP_AIR_LOCATIONS.remove(i, info);
				}
				default -> throw new IllegalStateException("Unknown source vacancy check");
			}
		}
	}

	private static boolean restoreSource(Information info) {
		var saved = info.getState();
		Block cell = saved.getBlock();
		var decision40 = BloodGate.EarthAbility_restoreSource_decision1.observe(saved instanceof TileState);
		if (decision40.probe == 2) decision40 = decision40.observe(cell.getState() instanceof TileState);
		boolean tile = decision40.accept();
		var decision41 = BloodGate.EarthAbility_restoreSource_decision2.observe(tile);
		if (decision41.probe == 2) decision41 = decision41.observe(cell.getBlockData().equals(saved.getBlockData()));
		boolean same = decision41.accept();
		int action = BloodRules.elementals_vacancy(tile, same, !tile && !same && TempBlock.occupied(cell, saved.getBlockData()));
		if (action == 0) return false;
		if (action == 1) return true;
		if (action == 2) {
			// Hand an occupied vacancy to the same guarded retry queue as a tunnel.
			// The new lease owns only this exact vacancy, never a later occupant's edit.
			TempBlock vacancy = new TempBlock(cell, cell.getBlockData());
			if (!vacancy.isExposed()) return false;
			vacancy.setState(saved);
			boolean captured = vacancy.getState() == saved;
			vacancy.revertBlock();
			return captured;
		}
		var decision42 = BloodGate.EarthAbility_restoreSource_decision3.observe(saved.update(true, false));
		if (decision42.probe == 2) decision42 = decision42.observe(cell.getBlockData().equals(saved.getBlockData()));
		return decision42.accept();
	}

	public static boolean revertBlock(final Block block) {
		if (!isEarthRevertOn()) {
			MOVED_EARTH.remove(block);
			return false;
		}
		if (MOVED_EARTH.containsKey(block)) {
			final Information info = MOVED_EARTH.get(block);
			final Block sourceblock = info.getState().getBlock();
			if (!shiftAllowed(block, sourceblock, RESTORE_CHECKS)) return false;
			boolean present = !(info instanceof Shift shift) || shift.stillPresent(block);
			boolean same = block.equals(sourceblock);
			boolean claimed = info instanceof Shift shift && shift.sourceClaimed;
			var decision43 = BloodGate.EarthAbility_revertBlock_decision1.observe(present);
			if (decision43.probe == 2) decision43 = decision43.observe(same);
			if (decision43.probe == 3) decision43 = decision43.observe(claimed);
			boolean probe = decision43.accept();
			var decision44 = BloodGate.EarthAbility_revertBlock_decision2.observe(probe);
			if (decision44.probe == 2) decision44 = decision44.observe(MOVED_EARTH.containsKey(sourceblock));
			boolean shifted = decision44.accept();
			var decision45 = BloodGate.EarthAbility_revertBlock_decision3.observe(probe);
			if (decision45.probe == 2) decision45 = decision45.observe(shifted);
			if (decision45.probe == 3) decision45 = decision45.observe(ElementalAbility.isAir(sourceblock.getType()));
			boolean air = decision45.accept();
			int restore = BloodRules.element_restore(present, same, claimed, shifted, air,
					probe && !shifted && !air && sourceblock.isLiquid());
			switch (restore) {
				case 0 -> {
					// Leave foreign edits intact. Restore only the vacated source, when it is safe.
					var liveBranch5 = BloodGate.EarthAbility_revertBlock_branch1.observe(MOVED_EARTH.remove(block, info));
					if (liveBranch5.probe == 2) liveBranch5 = liveBranch5.observe(same);
					if (liveBranch5.accept()) deferOriginal(info);
					return true;
				}
				case 1, 2 -> {
					var gate65 = BloodGate.EarthAbility_revertBlock_gate1.observe(restore == 1);
					if (gate65.probe == 2) gate65 = gate65.observe(restoreSource(info));
					if (gate65.accept()) return false;
					if (RaiseEarth.blockInAllAffectedBlocks(block)) RaiseEarth.revertAffectedBlock(block);
					MOVED_EARTH.remove(block, info);
					return true;
				}
				case 3 -> {
					addTempAirBlock(block);
					return MOVED_EARTH.get(block) != info;
				}
				case 4 -> {
					if (!restoreSource(info)) return false;
				}
				case 5 -> { }
				default -> { return false; }
			}
			var gate66 = BloodGate.EarthAbility_revertBlock_gate2.observe(MOVED_EARTH.get(block) != info);
			if (gate66.probe == 2) gate66 = gate66.observe(TempBlock.isTempBlock(block));
			if (gate66.accept()) return false;
			boolean installed = !(info instanceof Shift shift) || shift.stillPresent(block);
			// Never open neighboring chunks for a fluid probe.
			boolean loaded = installed && TempBlock.loaded(block.getRelative(BlockFace.NORTH))
					&& TempBlock.loaded(block.getRelative(BlockFace.SOUTH)) && TempBlock.loaded(block.getRelative(BlockFace.EAST))
					&& TempBlock.loaded(block.getRelative(BlockFace.WEST));
			int level = BloodRules.matter_vacate(installed, loaded, loaded && GeneralMethods.isAdjacentToThreeOrMoreSources(block, false));
			if (level == -2) {
				MOVED_EARTH.remove(block, info);
				return true;
			}
			if (level >= 0) {
				BlockData data = Material.WATER.createBlockData();
				if (data instanceof Levelled water) water.setLevel(level);
				block.setBlockData(data, false);
			} else block.setType(Material.AIR, false);

			if (RaiseEarth.blockInAllAffectedBlocks(sourceblock)) {
				RaiseEarth.revertAffectedBlock(sourceblock);
			}
			if (RaiseEarth.blockInAllAffectedBlocks(block)) {
				RaiseEarth.revertAffectedBlock(block);
			}
			MOVED_EARTH.remove(block, info);
		}
		return true;
	}

	/**
	 * Gets the noise reduction amount for this ability. This is used to reduce the noise
	 * produced by {@link #moveEarth}. Higher values mean less noise
	 * @return the amount of noise reduction
	 */
	public int getNoiseReduction() {
		return noiseReduction;
	}

	/**
	 * Sets the noise reduction amount for this ability. This is used to reduce the noise
	 * produced by {@link #moveEarth}. Higher values mean less noise
	 * @param reduceEarthNoise the amount of noise reduction
	 */
	public void setNoiseReduction(int reduceEarthNoise) {
		this.noiseReduction = Math.max(0, reduceEarthNoise); //Don't let it be less than 0
	}

	public double applyMetalPowerFactor(double value, Block source) {
		boolean metal = isMetalbendable(source);
		return BloodRules.elementals_metal(value, metal, metal ? getConfig().getDouble("Properties.Earth.MetalPowerFactor", BloodTuning.Read_Properties_Earth_MetalPowerFactor) : 1.0);
	}

	public static void stopBending() {
		DensityShift.removeAll();

		if (isEarthRevertOn()) {
			removeAllEarthbendedBlocks();
		} else {
			// A future reload that enables restoration must not undo permanent edits.
			MOVED_EARTH.clear();
			TEMP_AIR_LOCATIONS.clear();
		}
		PREVENT_PHYSICS.clear();
	}
}
