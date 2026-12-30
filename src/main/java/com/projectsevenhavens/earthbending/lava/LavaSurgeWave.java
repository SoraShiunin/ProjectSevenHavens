package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.LinkedHashSet;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.BlockSource.BlockSourceType;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.SurgeGeometry;
import com.projectsevenhavens.util.TempBlock;

public class LavaSurgeWave extends LavaAbility {

	private boolean progressing;
	private boolean canHitSelf;
	private long time;
	private long cooldown;
	private double range;
	private double radius;
	private double maxRadius;
	private double horizontalPush;
	private double verticalPush;
	private double interval;
	private Location location;
	private Block sourceBlock;
	private Location targetDestination;
	private Vector targetDirection;
	private final ConcurrentHashMap<Block, Block> waveBlocks;
	private final ConcurrentHashMap<Block, Block> frozenBlocks;
	private final ConcurrentHashMap<Block, TempBlock> layers = new ConcurrentHashMap<>();

	public LavaSurgeWave(final Player player) {
		super(player);

		this.progressing = false;
		this.range = 20;
		this.radius = 1;
		this.interval = 30;
		this.cooldown = GeneralMethods.getGlobalCooldown();
		this.maxRadius = getConfig().getDouble("Abilities.Earth.LavaSurge.Radius");
		this.horizontalPush = getConfig().getDouble("Abilities.Earth.LavaSurge.HorizontalPush");
		this.verticalPush = getConfig().getDouble("Abilities.Earth.LavaSurge.VerticalPush");
		this.waveBlocks = new ConcurrentHashMap<Block, Block>();
		this.frozenBlocks = new ConcurrentHashMap<Block, Block>();

		if (this.bPlayer.isAvatarState()) {
			this.range = AvatarState.getValue(this.range);
			this.maxRadius = AvatarState.getValue(this.maxRadius);
			this.horizontalPush = AvatarState.getValue(this.horizontalPush);
			this.verticalPush = AvatarState.getValue(this.verticalPush);
		}

		if (this.prepare()) {
			final LavaSurgeWave wave = getAbility(player, LavaSurgeWave.class);
			if (wave != null) {
				wave.remove();
			}
			this.start();
			this.time = System.currentTimeMillis();
		}
	}

	public boolean prepare() {
		this.cancelPrevious();
		final Block block = BlockSource.getSourceBlock(this.player, this.range, BlockSourceType.LAVA, ClickType.SHIFT_DOWN);

		if (block != null) {
			this.sourceBlock = block;
			this.focusBlock();
			return true;
		}
		return false;
	}

	private void cancelPrevious() {
		final LavaSurgeWave oldWave = getAbility(this.player, LavaSurgeWave.class);
		if (oldWave != null) {
			if (BloodRules.lavabed_input(true, oldWave.progressing, false) == BloodRules.LAVABED_OP_BREAK) {
				oldWave.breakBlock();
			} else {
				oldWave.remove();
			}
		}
	}

	private void focusBlock() {
		this.location = this.sourceBlock.getLocation();
	}

	public void moveLava() {
		// A repeated launch must not re-acquire the source under the moving wave.
		var liveBranch338 = BloodGate.LavaSurgeWave_moveLava_branch1.observe(BloodRules.lavabed_input(false, progressing, isRemoved()) != BloodRules.LAVABED_OP_LAUNCH);
		if (liveBranch338.probe == 2) liveBranch338 = liveBranch338.observe(this.bPlayer.isOnCooldown(this));
		if (liveBranch338.accept()) {
			return;
		}

		this.bPlayer.addCooldown(this);
		if (isRemoved()) return;
		if (this.sourceBlock != null) {
			if (!this.sourceBlock.getWorld().equals(this.player.getWorld())) {
				remove();
				return;
			}

			final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range);
			if (target == null) {
				this.targetDestination = this.getTargetEarthBlock((int) this.range).getLocation();
			} else {
				this.targetDestination = ((LivingEntity) target).getEyeLocation();
			}

			double gap = targetDestination.distanceSquared(location);
			Location anchor = BloodRules.lavabed_focus(gap) ? location : sourceBlock.getLocation();
			double[] path = new double[6];
			int action = BloodRules.finalstratum_wave(gap, anchor.getX(), anchor.getY(), anchor.getZ(),
					targetDestination.getX(), targetDestination.getY(), targetDestination.getZ(), range,
					location.getX(), location.getY(), location.getZ(), path);
			if (action == BloodRules.VOLCANO_OP_HOLD) {
				progressing = false;
				targetDestination = null;
			} else {
				progressing = true;
				if (action == BloodRules.VOLCANO_OP_STOP) throw new IllegalStateException("Missing wave trajectory");
				targetDirection = new Vector(path[0], path[1], path[2]);
				targetDestination = location.clone();
				targetDestination.setX(path[3]);
				targetDestination.setY(path[4]);
				targetDestination.setZ(path[5]);

				var gate1071 = BloodGate.LavaSurgeWave_moveLava_gate1.observe(BlockSource.loaded(sourceBlock.getLocation()));
				if (gate1071.probe == 2) gate1071 = gate1071.observe(isLavabendable(sourceBlock));
				if (gate1071.probe == 3) gate1071 = gate1071.observe(TempBlock.isTempBlock(sourceBlock));
				if (gate1071.accept()) {
					remove();
					return;
				}
				this.addLava(this.sourceBlock);
				// Protection and reaction hooks can reject the source after selection.
				if (!layers.containsKey(sourceBlock)) remove();
			}
		}
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreCooldowns(this) || !Double.isFinite(radius)
				|| (location != null && location.getWorld() != player.getWorld())) {
			this.breakBlock();
			return;
		}

		double[] grid = new double[38];
		int phase = BloodRules.volcano_surge(System.currentTimeMillis(), time, false, 0, interval, progressing, false, false, grid);
		if (phase != BloodRules.VOLCANO_OP_HOLD) {
			this.time = System.currentTimeMillis();
			if (phase == BloodRules.VOLCANO_OP_FOCUS) {
				SourceFocus.earth(player, sourceBlock, Material.LAVA);
				return;
			}

			final Vector direction = this.targetDirection;
			double[] position = new double[3];
			int[] center = new int[6], rim = new int[6];
			Location moved = this.location.clone();
			if (!BloodRules.lavabed_wave(moved.getX(), moved.getY(), moved.getZ(),
					direction.getX(), direction.getY(), direction.getZ(), position, center, rim))
				throw new IllegalStateException("Missing surge frame");
			moved.setX(position[0]);
			moved.setY(position[1]);
			moved.setZ(position[2]);
			this.location = moved;
			if (!BlockSource.loaded(location)) { remove(); return; }
			final Block blockl = this.location.getBlock();
			final var blocks = new LinkedHashSet<Block>();
			var decision597 = BloodGate.LavaSurgeWave_progress_decision1.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.location));
			if (decision597.probe == 2) decision597 = decision597.observe(center[centerMaterial(blockl)] == BloodRules.LAVABED_OP_SCAN);
			if (decision597.accept()) {
				sampleCrest(blocks, grid, rim);
			}

			for (final Block block : this.waveBlocks.keySet()) {
				if (!blocks.contains(block)) {
					this.finalRemoveLava(block);
				}
			}
			for (final Block block : blocks) {
				if (!this.waveBlocks.containsKey(block)) {
					this.addLava(block);
				}
				if (isRemoved()) return;
				TempBlock layer = layers.get(block);
				var liveBranch339 = BloodGate.LavaSurgeWave_progress_branch1.observe(layer != null);
				if (liveBranch339.probe == 2) liveBranch339 = liveBranch339.observe(layer.isExposed());
				if (liveBranch339.accept()) FireBlast.removeFireBlastsAroundPoint(block.getLocation(), grid[1]);
			}
			double[] next = new double[1];
			if (BloodRules.lavabed_crest(this.waveBlocks.isEmpty(), radius, grid[1], next) == BloodRules.LAVABED_OP_BREAK) {
				this.breakBlock();
				this.progressing = false;
				return;
			}

			int[] cells = new int[waveBlocks.size() * 3];
			for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, this.location, next[0])) {
				int used = 0;
				for (final Block block : waveBlocks.keySet()) {
					TempBlock layer = layers.get(block);
					var liveBranch340 = BloodGate.LavaSurgeWave_progress_branch2.observe(layer == null);
					if (liveBranch340.probe == 2) liveBranch340 = liveBranch340.observe(layer.isExposed());
					if (liveBranch340.accept()) continue;
					if (used + 3 > cells.length) cells = java.util.Arrays.copyOf(cells, used + 24);
					cells[used++] = block.getX();
					cells[used++] = block.getY();
					cells[used++] = block.getZ();
				}
				if (used == 0) continue;
				var bounds = entity.getBoundingBox();
				if (BloodRules.melt_wave_body(entity.getEntityId() == player.getEntityId(), canHitSelf,
						bounds.getMinX(), bounds.getMinY(), bounds.getMinZ(),
						bounds.getMaxX(), bounds.getMaxY(), bounds.getMaxZ(), cells, used)) {
					Vector velocity = entity.getVelocity();
					double[] push = new double[5];
					if (!BloodRules.volcano_push(direction.getX(), direction.getY(), direction.getZ(),
							horizontalPush, verticalPush, velocity.getX(), velocity.getY(), velocity.getZ(), push))
						throw new IllegalStateException("Invalid surge push");
					GeneralMethods.setVelocity(this, entity, new Vector(push[0], push[1], push[2]));
					entity.setFallDistance((float) push[3]);

					if (entity.getFireTicks() > 0) {
						entity.getWorld().playEffect(entity.getLocation(), Effect.EXTINGUISH, 0);
					}
					entity.setFireTicks((int) push[4]);
				}
			}

			if (BloodRules.volcano_arrive(false, progressing, progressing ? location.distanceSquared(targetDestination) : 0,
					radius, maxRadius, next) == BloodRules.VOLCANO_OP_STOP) {
				progressing = false;
				breakBlock();
				return;
			}
			radius = next[0];
			return;
		}

		return;
	}

	private int centerMaterial(Block block) {
		if (ElementalAbility.isAir(block.getType())) return 1;
		if (block.getType() == Material.FIRE) return 2;
		if (ElementalAbility.isPlant(block)) return 3;
		return isLava(block) ? 4 : 0;
	}

	private final long rimOrder = BloodRules.hotstone_rim();

	private int rimMaterial(Block block) {
		for (long plan = rimOrder; plan != 0; plan >>>= 4) {
			int kind = (int) (plan & 15);
			switch (kind) {
				case BloodRules.HOTSTONE_OP_EXISTING -> {
					TempBlock layer = layers.get(block);
					if (layer != null) return layer.isExposed() ? kind : 0;
				}
				case BloodRules.HOTSTONE_OP_FOREIGN -> { if (TempBlock.isTempBlock(block)) return 0; }
				case BloodRules.HOTSTONE_OP_AIR -> { if (ElementalAbility.isAir(block.getType())) return kind; }
				case BloodRules.HOTSTONE_OP_FIRE -> { if (block.getType() == Material.FIRE) return kind; }
				case BloodRules.HOTSTONE_OP_BENDABLE -> { if (isLavabendable(block)) return kind; }
				default -> throw new IllegalStateException("Unknown lava rim classifier");
			}
		}
		return 0;
	}

	private void sampleCrest(LinkedHashSet<Block> blocks, double[] grid, int[] rim) {
		final SurgeGeometry disk = SurgeGeometry.disk(this.targetDirection, this.radius);
		final double[] rings = new double[33];
		double start = 0;
		while (true) {
			double limit = radius;
			int count = BloodRules.lavabed_rings(start, limit, grid[0], rings);
			if (count == 0) return;
			for (int ring = 0; ring < count; ring++) {
				for (int i = 2; i < grid.length; i++) {
					Location sample = disk.sample(this.location, this.targetDirection, rings[ring], grid[i]);
					if (!BlockSource.loaded(sample)) continue;
					final Block block = sample.getBlock();
					var gate1072 = BloodGate.LavaSurgeWave_sampleCrest_gate1.observe(blocks.contains(block));
					if (gate1072.probe == 2) gate1072 = gate1072.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
					if (gate1072.accept()) continue;
					switch (rim[rimMaterial(block)]) {
						case BloodRules.LAVABED_OP_KEEP, BloodRules.LAVABED_OP_CLAIM -> blocks.add(block);
					}
				}
				start = rings[ring+1];
				if (radius != limit) break;
			}
			var gate1073 = BloodGate.LavaSurgeWave_sampleCrest_gate2.observe(radius == limit);
			if (gate1073.probe == 2) gate1073 = gate1073.observe(count < rings.length - 1);
			if (gate1073.accept()) return;
		}
	}

	private void breakBlock() {
		this.remove();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		for (var block : java.util.List.copyOf(layers.keySet())) finalRemoveLava(block);
	}

	private void finalRemoveLava(final Block block) {
		TempBlock layer = layers.remove(block);
		waveBlocks.remove(block);
		if (layer != null) layer.revertBlock();
	}

	private final long installWave = BloodRules.hotstone_install(true, false);

	private void addLava(final Block block) {
		TempBlock staged = null;
		for (long plan = installWave; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.HOTSTONE_OP_LOADED -> { if (!BlockSource.loaded(block.getLocation())) return; }
				case BloodRules.HOTSTONE_OP_ALLOWED -> { if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return; }
				case BloodRules.HOTSTONE_OP_LIVE -> { if (isRemoved()) return; }
				case BloodRules.HOTSTONE_OP_VACANT -> { if (TempBlock.isTempBlock(block)) return; }
				case BloodRules.HOTSTONE_OP_UNTRACKED -> { if (layers.containsKey(block)) return; }
				case BloodRules.HOTSTONE_OP_REPLACEABLE -> {
					var gate1074 = BloodGate.LavaSurgeWave_addLava_gate1.observe(block.isEmpty());
					if (gate1074.probe == 2) gate1074 = gate1074.observe(block.getType() == Material.FIRE);
					if (gate1074.probe == 3) gate1074 = gate1074.observe(isLavabendable(block));
					if (gate1074.accept()) return;
				}
				case BloodRules.HOTSTONE_OP_REACT -> { if (reactAt(block.getLocation().add(.5, .5, .5))) return; }
				case BloodRules.HOTSTONE_OP_PLACE -> staged = new TempBlock(block, Material.LAVA.createBlockData(), this)
						.surface(ElementalPart.LAVA_FIELD, null);
				case BloodRules.HOTSTONE_OP_VALIDATE -> {
					var gate1075 = BloodGate.LavaSurgeWave_addLava_gate2.observe(isRemoved());
					if (gate1075.probe == 2) gate1075 = gate1075.observe(staged.isExposed());
					if (gate1075.accept()) {
						staged.revertBlock();
						return;
					}
				}
				case BloodRules.HOTSTONE_OP_TRACK -> layers.put(block, staged);
				case BloodRules.HOTSTONE_OP_WAVE -> waveBlocks.put(block, block);
				default -> throw new IllegalStateException("Unknown lava placement operation");
			}
		}
		final TempBlock layer = staged;
		layer.setRevertTask((Runnable) () -> {
			if (layers.remove(block, layer)) waveBlocks.remove(block);
		});
	}

	public static boolean isBlockInWave(final Block block) {
		for (final LavaSurgeWave lavaWave : getAbilities(LavaSurgeWave.class)) {
			var decision598 = BloodGate.LavaSurgeWave_isBlockInWave_decision1.observe(block.getWorld().equals(lavaWave.location.getWorld()));
			if (decision598.probe == 2) decision598 = decision598.observe(BloodRules.lavabed_contains(block.getLocation().distance(lavaWave.location), lavaWave.radius));
			if (decision598.accept()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isBlockWave(final Block block) {
		for (final LavaSurgeWave lavaWave : getAbilities(LavaSurgeWave.class)) {
			if (lavaWave.waveBlocks.containsKey(block)) {
				return true;
			}
		}
		return false;
	}

	public static void launch(final Player player) {
		final LavaSurgeWave lavaWave = getAbility(player, LavaSurgeWave.class);
		if (lavaWave != null) {
			lavaWave.moveLava();
		}
	}

	public static void cleanup() {
		for (var wave : java.util.List.copyOf(getAbilities(LavaSurgeWave.class))) wave.remove();
	}

	@Override
	public String getName() {
		return "LavaSurgeWave";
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
		return com.projectsevenhavens.util.BloodCatalog.LavaSurgeWave.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurgeWave.isHarmlessAbility;
	}

	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurgeWave.isHiddenAbility;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	@Override public boolean allowsSelfContact() { return canHitSelf; }

	public boolean isCanHitSelf() {
		return this.canHitSelf;
	}

	public void setCanHitSelf(final boolean canHitSelf) {
		this.canHitSelf = canHitSelf;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getMaxRadius() {
		return this.maxRadius;
	}

	public void setMaxRadius(final double maxRadius) {
		this.maxRadius = maxRadius;
	}

	public double getHorizontalPush() {
		return this.horizontalPush;
	}

	public void setHorizontalPush(final double horizontalPush) {
		this.horizontalPush = horizontalPush;
	}

	public double getVerticalPush() {
		return this.verticalPush;
	}

	public void setVerticalPush(final double verticalPush) {
		this.verticalPush = verticalPush;
	}

	public double getInterval() {
		return this.interval;
	}

	public void setInterval(final double interval) {
		this.interval = interval;
	}

	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getTargetDestination() {
		return this.targetDestination;
	}

	public void setTargetDestination(final Location targetDestination) {
		this.targetDestination = targetDestination;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public ConcurrentHashMap<Block, Block> getWaveBlocks() {
		return this.waveBlocks;
	}

	public ConcurrentHashMap<Block, Block> getFrozenBlocks() {
		return this.frozenBlocks;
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
