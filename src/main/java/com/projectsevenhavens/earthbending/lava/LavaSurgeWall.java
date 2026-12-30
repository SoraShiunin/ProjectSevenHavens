package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.BlockSource.BlockSourceType;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.SurgeGeometry;
import com.projectsevenhavens.util.TempBlock;

public class LavaSurgeWall extends LavaAbility {

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<Block, Block>();
	private static final Map<Block, Player> WALL_BLOCKS = new ConcurrentHashMap<Block, Player>();
	private static final Map<Block, TempBlock> LAYERS = new ConcurrentHashMap<>();
	private static final int SURGE_WAVE_RANGE = BloodTuning.Constant_LavaSurgeWall_SURGE_WAVE_RANGE;

	private boolean progressing;
	private boolean settingUp;
	private boolean forming;
	private long time;
	private long interval;
	private long cooldown;
	private double radius;
	private double range;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location targetDestination;
	private Vector firstDirection;
	private Vector targetDirection;

	public LavaSurgeWall(final Player player) {
		super(player);

		this.interval = 30;
		this.radius = getConfig().getDouble("Abilities.Water.Surge.Wall.Radius");
		this.range = getConfig().getDouble("Abilities.Water.Surge.Wall.Range");
		this.cooldown = GeneralMethods.getGlobalCooldown();

		final LavaSurgeWave wave = getAbility(player, LavaSurgeWave.class);
		var liveBranch335 = BloodGate.LavaSurgeWall_open_branch1.observe(wave != null);
		if (liveBranch335.probe == 2) liveBranch335 = liveBranch335.observe(wave.isProgressing());
		if (liveBranch335.accept()) {
			LavaSurgeWave.launch(player);
			return;
		}

		if (this.bPlayer.isAvatarState()) {
			this.radius = AvatarState.getValue(this.radius);
			this.range = AvatarState.getValue(this.range);
		}

		if (!this.bPlayer.canBend(this)) {
			return;
		}
	}

	public boolean prepare() {
		this.cancelPrevious();
		final Block block = BlockSource.getSourceBlock(this.player, this.range, BlockSourceType.LAVA, ClickType.LEFT_CLICK);
		if (block != null) {
			this.sourceBlock = block;
			this.focusBlock();
			return true;
		}
		return false;
	}

	private void cancelPrevious() {
		final LavaSurgeWall lavaWall = getAbility(this.player, LavaSurgeWall.class);
		if (lavaWall != null) {
			if (lavaWall.progressing) {
				lavaWall.removeLava(lavaWall.sourceBlock);
			} else {
				lavaWall.cancel();
			}
		}
	}

	public void cancel() {
		this.remove();
	}

	private void focusBlock() {
		this.location = this.sourceBlock.getLocation();
	}

	public void moveLava() {
		var gate1064 = BloodGate.LavaSurgeWall_moveLava_gate1.observe(isRemoved());
		if (gate1064.probe == 2) gate1064 = gate1064.observe(progressing);
		if (gate1064.probe == 3) gate1064 = gate1064.observe(this.sourceBlock != null);
		if (gate1064.accept()) {
			if (sourceBlock.getWorld() != player.getWorld()) {
				remove();
				return;
			}
			this.targetDestination = this.getTargetEarthBlock((int) this.range).getLocation();

			double gap = targetDestination.distanceSquared(location);
			Location anchor = gap <= 1 ? location : sourceBlock.getLocation();
			double[] path = new double[6];
			int action = BloodRules.volcano_launch(true, gap, anchor.getX(), anchor.getY(), anchor.getZ(),
					targetDestination.getX(), targetDestination.getY(), targetDestination.getZ(), range, path);
			if (action == BloodRules.VOLCANO_OP_HOLD) {
				progressing = false;
				targetDestination = null;
			} else {
				progressing = true;
				settingUp = action == BloodRules.VOLCANO_OP_LIFT;
				firstDestination = anchor.clone();
				firstDestination.setY(targetDestination.getY());
				firstDirection = new Vector(path[0], path[1], path[2]);
				targetDirection = new Vector(path[3], path[4], path[5]);

				var liveBranch336 = BloodGate.LavaSurgeWall_moveLava_branch1.observe(BlockSource.loaded(sourceBlock.getLocation()));
				if (liveBranch336.probe == 2) liveBranch336 = liveBranch336.observe(isLavabendable(sourceBlock));
				if (liveBranch336.probe == 3) liveBranch336 = liveBranch336.observe(addLava(sourceBlock, false));
				if (liveBranch336.accept()) remove();
			}
		}
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreCooldowns(this) || !Double.isFinite(radius)
				|| (location != null && location.getWorld() != player.getWorld())) {
			if (!this.forming) {
				this.breakBlock();
			}
			this.remove();
			return;
		}

		double[] grid = new double[38];
		int phase = BloodRules.volcano_surge(System.currentTimeMillis(), time, true, interval, 0, progressing,
				progressing && player.isSneaking(), forming, grid);
		if (phase != BloodRules.VOLCANO_OP_HOLD) {
			this.time = System.currentTimeMillis();
			if (phase == BloodRules.VOLCANO_OP_STOP) { remove(); return; }
			if (phase == BloodRules.VOLCANO_OP_FOCUS) {
				SourceFocus.earth(player, sourceBlock, Material.LAVA);
				return;
			}
			if (phase == BloodRules.VOLCANO_OP_WALL) {
				final ArrayList<Block> blocks = new ArrayList<Block>();
				final Location loc = GeneralMethods.getTargetedLocation(this.player, (int) this.range, Material.WATER, Material.ICE);
				this.location = loc.clone();
				final Vector dir = this.player.getEyeLocation().getDirection();
				final SurgeGeometry disk = SurgeGeometry.disk(dir, this.radius);
				for (double i = 0; i <= this.radius; i += grid[0]) {
					for (int sampleIndex = 2; sampleIndex < grid.length; sampleIndex++) {
						final Location sample = disk.sample(loc, dir, i, grid[sampleIndex]);
						if (!BlockSource.loaded(sample)) continue;
						final Block block = sample.getBlock();

						if (RegionProtection.isRegionProtected(this.player, block.getLocation(), "LavaSurge")) {
							continue;
						}
						if (WALL_BLOCKS.containsKey(block)) {
							blocks.add(block);
						} else {
							var liveBranch337 = BloodGate.LavaSurgeWall_progress_branch1.observe(blocks.contains(block));
							if (liveBranch337.probe == 2) liveBranch337 = liveBranch337.observe(ElementalAbility.isAir(block.getType()));
							if (liveBranch337.probe == 3) liveBranch337 = liveBranch337.observe(block.getType() == Material.FIRE);
							if (liveBranch337.probe == 4) liveBranch337 = liveBranch337.observe(this.isLavabendable(block));
							if (liveBranch337.accept()) {
							if (!addLava(block, true)) continue;
							blocks.add(block);
							FireBlast.removeFireBlastsAroundPoint(block.getLocation(), grid[1]);
						}
						}
					}
				}

				for (final Block blocki : WALL_BLOCKS.keySet()) {
					var gate1065 = BloodGate.LavaSurgeWall_progress_gate1.observe(WALL_BLOCKS.get(blocki) == this.player);
					if (gate1065.probe == 2) gate1065 = gate1065.observe(blocks.contains(blocki));
					if (gate1065.accept()) {
						finalRemoveLava(blocki);
					}
				}

				return;
			}

			TempBlock current = LAYERS.get(sourceBlock);
			var gate1066 = BloodGate.LavaSurgeWall_progress_gate2.observe(current == null);
			if (gate1066.probe == 2) gate1066 = gate1066.observe(current.getAbility().orElse(null) != this);
			if (gate1066.probe == 3) gate1066 = gate1066.observe(current.isExposed());
			if (gate1066.probe == 4) gate1066 = gate1066.observe(RegionProtection.isRegionProtected(player, sourceBlock.getLocation(), "LavaSurge"));
			if (gate1066.accept()) {
				remove();
				return;
			}
			double gap = settingUp ? location.distanceSquared(firstDestination) : 0;
			double[] stride = new double[4];
			boolean advance = BloodRules.volcano_stride(settingUp, gap, location.getX(), location.getY(), location.getZ(),
					firstDirection == null ? 0 : firstDirection.getX(), firstDirection == null ? 0 : firstDirection.getY(),
					firstDirection == null ? 0 : firstDirection.getZ(), targetDirection == null ? 0 : targetDirection.getX(),
					targetDirection == null ? 0 : targetDirection.getY(), targetDirection == null ? 0 : targetDirection.getZ(), stride);
			settingUp = stride[3] != 0;
			if (!advance) { remove(); return; }
			Location next = location.clone();
			next.setX(stride[0]);
			next.setY(stride[1]);
			next.setZ(stride[2]);
			var gate1067 = BloodGate.LavaSurgeWall_progress_gate3.observe(BlockSource.loaded(next));
			if (gate1067.probe == 2) gate1067 = gate1067.observe(RegionProtection.isRegionProtected(player, next, "LavaSurge"));
			if (gate1067.probe == 3) gate1067 = gate1067.observe(isRemoved());
			if (gate1067.accept()) {
				remove();
				return;
			}
			Block block = next.getBlock();
			if (!block.equals(sourceBlock)) {
				var gate1068 = BloodGate.LavaSurgeWall_progress_gate4.observe(ElementalAbility.isAir(block.getType()));
				if (gate1068.probe == 2) gate1068 = gate1068.observe(addLava(block, false));
				if (gate1068.accept()) {
					remove();
					return;
				}
				removeLava(sourceBlock);
				sourceBlock = block;
			}
			location = next;
			if (BloodRules.volcano_arrive(true, progressing, location.distanceSquared(targetDestination),
					radius, 0, stride) == BloodRules.VOLCANO_OP_WALL) {
				this.removeLava(this.sourceBlock);
				this.forming = true;
			}
			return;
		}
	}

	private void breakBlock() {
		this.remove();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		for (var layer : java.util.List.copyOf(LAYERS.values()))
			if (layer.getAbility().orElse(null) == this) layer.revertBlock();
	}

	private void removeLava(final Block block) {
		if (block != null && AFFECTED_BLOCKS.containsKey(block)) finalRemoveLava(block);
	}

	private void finalRemoveLava(final Block block) {
		TempBlock layer = LAYERS.get(block);
		var effectGate180 = BloodGate.LavaSurgeWall_finalRemoveLava_effect1.observe(layer != null);
		if (effectGate180.probe == 2) effectGate180 = effectGate180.observe(layer.getAbility().orElse(null) == this);
		if (effectGate180.accept()) layer.revertBlock();
	}

	private final long installWall = BloodRules.hotstone_install(false, true);
	private final long installStream = BloodRules.hotstone_install(false, false);

	private boolean addLava(final Block block, boolean wall) {
		TempBlock staged = null;
		for (long plan = wall ? installWall : installStream; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.HOTSTONE_OP_LOADED -> { if (!BlockSource.loaded(block.getLocation())) return false; }
				case BloodRules.HOTSTONE_OP_ALLOWED -> { if (RegionProtection.isRegionProtected(player, block.getLocation(), "LavaSurge")) return false; }
				case BloodRules.HOTSTONE_OP_LIVE -> { if (isRemoved()) return false; }
				case BloodRules.HOTSTONE_OP_VACANT -> { if (TempBlock.isTempBlock(block)) return false; }
				case BloodRules.HOTSTONE_OP_UNTRACKED -> { if (LAYERS.containsKey(block)) return false; }
				case BloodRules.HOTSTONE_OP_REPLACEABLE -> {
					var gate1069 = BloodGate.LavaSurgeWall_addLava_gate1.observe(block.isEmpty());
					if (gate1069.probe == 2) gate1069 = gate1069.observe(block.getType() == Material.FIRE);
					if (gate1069.probe == 3) gate1069 = gate1069.observe(isLavabendable(block));
					if (gate1069.accept()) return false;
				}
				case BloodRules.HOTSTONE_OP_REACT -> { if (reactAt(block.getLocation().add(.5, .5, .5))) return false; }
				case BloodRules.HOTSTONE_OP_PLACE -> staged = new TempBlock(block, Material.LAVA.createBlockData(), this)
						.surface(ElementalPart.LAVA_FIELD, null);
				case BloodRules.HOTSTONE_OP_VALIDATE -> {
					var gate1070 = BloodGate.LavaSurgeWall_addLava_gate2.observe(isRemoved());
					if (gate1070.probe == 2) gate1070 = gate1070.observe(staged.isExposed());
					if (gate1070.accept()) {
						staged.revertBlock();
						return false;
					}
				}
				case BloodRules.HOTSTONE_OP_TRACK -> LAYERS.put(block, staged);
				case BloodRules.HOTSTONE_OP_WALL -> WALL_BLOCKS.put(block, player);
				case BloodRules.HOTSTONE_OP_AFFECTED -> AFFECTED_BLOCKS.put(block, block);
				default -> throw new IllegalStateException("Unknown lava placement operation");
			}
		}
		final TempBlock layer = staged;
		layer.setRevertTask((Runnable) () -> {
			if (!LAYERS.remove(block, layer)) return;
			AFFECTED_BLOCKS.remove(block);
			WALL_BLOCKS.remove(block);
		});
		return true;
	}

	public static void moveLava(final Player player) {
		final LavaSurgeWall wall = getAbility(player, LavaSurgeWall.class);
		if (wall != null) {
			wall.moveLava();
		}
	}

	public static void form(final Player player) {
		if (!hasAbility(player, LavaSurgeWall.class)) {
			new LavaSurgeWave(player);
			return;
		} else if (isLavabendable(player, player.getTargetBlock((HashSet<Material>) null, SURGE_WAVE_RANGE))) {
			new LavaSurgeWave(player);
			return;
		}
		moveLava(player);
	}

	public static void cleanup() {
		for (var layer : java.util.List.copyOf(LAYERS.values())) layer.revertBlock();
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final LavaSurgeWall wall = getAbility(player, LavaSurgeWall.class);
		if (wall != null) {
			if (wall.sourceBlock == null) {
				return false;
			} else if (wall.sourceBlock.equals(block)) {
				return true;
			}
		}
		return false;
	}

	public static Map<Block, Block> getAffectedBlocks() {
		return AFFECTED_BLOCKS;
	}

	public static Map<Block, Player> getWallBlocks() {
		return WALL_BLOCKS;
	}

	@Override
	public String getName() {
		return "LavaSurgeWall";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurgeWall.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurgeWall.isHarmlessAbility;
	}

	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurgeWall.isHiddenAbility;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isForming() {
		return this.forming;
	}

	public void setForming(final boolean forming) {
		this.forming = forming;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getTargetDestination() {
		return this.targetDestination;
	}

	public void setTargetDestination(final Location targetDestination) {
		this.targetDestination = targetDestination;
	}

	public Vector getFirstDirection() {
		return this.firstDirection;
	}

	public void setFirstDirection(final Vector firstDirection) {
		this.firstDirection = firstDirection;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.LAVA_FIELD;
    }
}
