package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.TSUNAMI_OP_CANCEL;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.SurgeGeometry;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class SurgeWave extends WaterAbility {

	private boolean freezing;
	private boolean activateFreeze;
	private boolean progressing;
	private boolean canHitSelf;
	private boolean solidifyLava;
	private long time;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long interval;
	@Attribute("IceRevertTime")
	private long iceRevertTime;
	private long obsidianDuration;
	private double currentRadius;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double maxRadius;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SELECT_RANGE) @DayNightFactor
	private double selectRange;
	@Attribute(Attribute.KNOCKBACK) @DayNightFactor
	private double knockback;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	@Attribute("Freeze" + Attribute.RADIUS) @DayNightFactor
	private double maxFreezeRadius;
	private Block sourceBlock;
	private int ownerSlot;
	private final long[] cadence = {19, -1};
	private final double[] lift = new double[4];

	int ownerSlot() {
		return ownerSlot;
	}
	private WaterSourceVolume.Selection selected;
	private final Map<Block, TempBlock> waterLeases = new ConcurrentHashMap<>();
	private final Map<Block, TempBlock> iceLeases = new ConcurrentHashMap<>();
	private Location location;
	private Location targetDestination;
    private Location sourceSurface, launchAim;
	private Location frozenLocation;
	private Vector targetDirection;
	private Map<Block, Block> waveBlocks;
	private Map<Block, Material> frozenBlocks;

	private boolean portable, returnableWater;

	/** Frozen terrain keeps its own cleanup timer but no longer receives the caster's inputs. */
	public static SurgeWave active(Player player) {
		for (SurgeWave wave : getAbilities(player, SurgeWave.class)) {
			var gate2479 = BloodGate.SurgeWave_active_gate1.observe(wave.isRemoved());
			if (gate2479.probe == 2) gate2479 = gate2479.observe(wave.activateFreeze);
			if (gate2479.accept()) return wave;
		}
		return null;
	}

    public SurgeWave(final Player player) {
        this(player, null);
    }

    SurgeWave(final Player player, Block portableOrigin) {
		super(player);
		ownerSlot = player.getInventory().getHeldItemSlot() + 1;

		SurgeWave wave = active(player);
		int opening = BloodRules.rivers_open_wave(portableOrigin != null, wave != null && wave.progressing,
				wave != null && wave.freezing);
		if (opening == 1) {
			wave.freezing = true;
			return;
		}

		this.canHitSelf = false;
		this.currentRadius = 1;
		this.cooldown = getConfig().getLong("Abilities.Water.Surge.Wave.Cooldown");
		this.interval = getConfig().getLong("Abilities.Water.Surge.Wave.Interval");
		this.maxRadius = getConfig().getDouble("Abilities.Water.Surge.Wave.Radius");
		this.knockback = getConfig().getDouble("Abilities.Water.Surge.Wave.Knockback");
		this.knockup = getConfig().getDouble("Abilities.Water.Surge.Wave.Knockup");
		this.maxFreezeRadius = getConfig().getDouble("Abilities.Water.Surge.Wave.MaxFreezeRadius");
		this.iceRevertTime = getConfig().getLong("Abilities.Water.Surge.Wave.IceRevertTime");
		this.range = getConfig().getDouble("Abilities.Water.Surge.Wave.Range");
		this.selectRange = getConfig().getDouble("Abilities.Water.Surge.Wave.SelectRange");
		this.solidifyLava = getConfig().getBoolean("Abilities.Water.Surge.Wave.SolidifyLava.Enabled");
		this.obsidianDuration = getConfig().getLong("Abilities.Water.Surge.Wave.SolidifyLava.Duration");
		this.waveBlocks = new ConcurrentHashMap<>();
		this.frozenBlocks = new ConcurrentHashMap<>();

		for (; opening != 0; opening >>>= 4) {
			switch (opening & 15) {
				case 2 -> {
					if (!WaterSourceVolume.selectPortable(this)) return;
					portable = true;
					sourceBlock = portableOrigin;
					focusBlock();
				}
				case 3 -> { if (!prepare()) return; }
				case 4 -> wave = active(player);
				case 5 -> { if (wave != null) wave.remove(); }
				case 6 -> start(false);
				case 7 -> time = System.currentTimeMillis();
			}
		}
	}

	private final long[] placement = new long[6];

	private void addWater(final Block block) {
		if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return;
		if (placement[0] == 0) BloodRules.surgebank_cells(placement);
		TempBlock water = null;
		for (long plan = placement[1]; plan != 0; plan >>>= 4) {
			switch ((int) plan & 15) {
				case BloodRules.SURGEBANK_OP_CONTACT -> { if (!contactWater(block)) return; }
				case BloodRules.SURGEBANK_OP_UNCLAIMED -> { if (TempBlock.isTempBlock(block)) return; }
				case BloodRules.SURGEBANK_OP_TILE -> { if (block.getState() instanceof org.bukkit.block.TileState) return; }
				case BloodRules.SURGEBANK_OP_ACTIVE -> { if (isRemoved()) return; }
				case BloodRules.SURGEBANK_OP_CREATE -> water = new TempBlock(block, Material.WATER.createBlockData(), this)
						.setBendableSource(false);
				case BloodRules.SURGEBANK_OP_CONFIRM -> {
					var gate2480 = BloodGate.SurgeWave_addWater_gate1.observe(isRemoved());
					if (gate2480.probe == 2) gate2480 = gate2480.observe(water.isExposed());
					if (gate2480.accept()) {
						WaterSourceVolume.releaseLayer(water);
						return;
					}
				}
				case BloodRules.SURGEBANK_OP_STORE -> {
					TempBlock owned = water;
					waterLeases.put(block, owned);
					owned.setRevertTask(() -> {
						if (waterLeases.remove(block, owned)) waveBlocks.remove(block);
					});
				}
				case BloodRules.SURGEBANK_OP_PUBLISH -> waveBlocks.put(block, block);
			}
		}
	}

	/** The first lifted cell belongs to the wave itself so the first disc can reuse or retire it. */
	private boolean liftWater(Block cell) {
		TempBlock water = waterLeases.get(cell);
		if (water != null) return water.isExposed();
		var gate2481 = BloodGate.SurgeWave_liftWater_gate1.observe(TempBlock.isTempBlock(cell));
		if (gate2481.probe == 2) gate2481 = gate2481.observe(TempBlock.hasRecoveryRecord(cell));
		if (gate2481.accept()) return false;
		// Pass through existing water or passable vegetation without claiming the cell.
		var liveBranch796 = BloodGate.SurgeWave_liftWater_branch1.observe(isAir(cell.getType()));
		if (liveBranch796.probe == 2) liveBranch796 = liveBranch796.observe(isFire(cell));
		if (liveBranch796.accept()) return cell.getType() != Material.LAVA;
		addWater(cell);
		return waveBlocks.containsKey(cell);
	}

	private void cancelPrevious() {
		final SurgeWave oldWave = active(this.player);
		if (oldWave != null) {
			oldWave.remove();
		}
	}

	private void clearWave() {
		ContactFields.forget(this);
		for (final Block block : this.waveBlocks.keySet()) {
			finalRemoveWater(block);
		}
		this.waveBlocks.clear();
	}

	private void finalRemoveWater(final Block block) {
		if (this.waveBlocks.containsKey(block)) {
			TempBlock owned = waterLeases.remove(block);
			WaterSourceVolume.releaseLayer(owned);
			this.waveBlocks.remove(block);
		}
	}

	private void focusBlock() {
		this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
		this.location = this.sourceBlock.getLocation();
	}

	private boolean sourceAvailable() {
		var decision1185 = BloodGate.SurgeWave_sourceAvailable_decision1.observe(sourceBlock != null);
		if (decision1185.probe == 2) decision1185 = decision1185.observe(sourceBlock.getWorld() == player.getWorld());
		if (decision1185.probe == 3) decision1185 = decision1185.observe(sourceBlock.getWorld().isChunkLoaded(sourceBlock.getX() >> 4, sourceBlock.getZ() >> 4));
		if (decision1185.probe == 4) decision1185 = decision1185.observe(selected != null);
		if (decision1185.probe == 5) decision1185 = decision1185.observe(selected.matches(sourceBlock));
		boolean matched = decision1185.accept();
		int route = BloodRules.tsunami_source(matched, matched ? getRunningTicks() : 0, portable);
		var gate2482 = BloodGate.SurgeWave_sourceAvailable_gate1.observe(route == 0);
		if (gate2482.probe == 2) gate2482 = gate2482.observe(RegionProtection.isRegionProtected(this, sourceBlock.getLocation()));
		if (gate2482.accept()) return false;
		return route == BloodRules.TSUNAMI_OP_PORTABLE ? WaterSourceVolume.available(this)
				: WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.RING_UNITS);
	}

	private void freeze() {
		this.clearWave();
		if (!this.bPlayer.canIcebend()) {
			return;
		}

		long[] budget = new long[3];
		double freezeradius = BloodRules.finalafloat_ice(currentRadius, maxFreezeRadius, WaterSourceVolume.RING_UNITS, budget);
		final List<Entity> trapped = GeneralMethods.getEntitiesAroundPoint(this.frozenLocation, freezeradius);
		ICE_SETTING: for (final Block block : ImpactIce.nearestFirst(this.frozenLocation, freezeradius)) {
			if (!allowedWavePoint(block.getLocation())) {
				continue;
			} else if (TempBlock.isTempBlock(block)) {
				continue;
			}

			for (final Entity entity : trapped) {
				if (entity instanceof Player) {
					if (Commands.invincible.contains(((Player) entity).getName())) {
						return;
					}
					var gate2483 = BloodGate.SurgeWave_freeze_gate1.observe(getConfig().getBoolean("Properties.Water.FreezePlayerHead"));
					if (gate2483.probe == 2) gate2483 = gate2483.observe(GeneralMethods.playerHeadIsInBlock((Player) entity, block));
					if (gate2483.accept()) {
						continue ICE_SETTING;
					}
					var gate2484 = BloodGate.SurgeWave_freeze_gate2.observe(getConfig().getBoolean("Properties.Water.FreezePlayerFeet"));
					if (gate2484.probe == 2) gate2484 = gate2484.observe(GeneralMethods.playerFeetIsInBlock((Player) entity, block));
					if (gate2484.accept()) {
						continue ICE_SETTING;
					}
				}
			}

			if (isRemoved()) return;
			var gate2485 = BloodGate.SurgeWave_freeze_gate3.observe(block.getState() instanceof org.bukkit.block.TileState);
			if (gate2485.probe == 2) gate2485 = gate2485.observe(SurgeWall.occupied(block));
			if (gate2485.accept()) continue;
			final Material oldType = block.getType();
			var gate2486 = BloodGate.SurgeWave_freeze_gate4.observe(isAir(block.getType()));
			if (gate2486.probe == 2) gate2486 = gate2486.observe(block.getType() != Material.SNOW);
			if (gate2486.probe == 3) gate2486 = gate2486.observe(isWater(block));
			if (gate2486.probe == 4) gate2486 = gate2486.observe(isPlant(block));
			if (gate2486.accept()) {
				continue;
			}

			final TempBlock tblock = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
			    .surface(ElementalPart.ICE, entry -> thawOwned(entry.getBlock()));

			var gate2487 = BloodGate.SurgeWave_freeze_gate5.observe(isRemoved());
			if (gate2487.probe == 2) gate2487 = gate2487.observe(tblock.isExposed());
			if (gate2487.accept()) {
				WaterSourceVolume.releaseLayer(tblock);
				continue;
			}
			iceLeases.put(block, tblock);
			tblock.setRevertTask(() -> {
				if (iceLeases.remove(block, tblock)) frozenBlocks.remove(block);
			});

			tblock.setRevertTime(BloodRules.rivers_ice(iceRevertTime, ThreadLocalRandom.current().nextInt((int) budget[1]), budget));
			this.frozenBlocks.put(block, oldType);

			if (ThreadLocalRandom.current().nextInt((int) budget[2]) == 0) playWaterbendingSound(block.getLocation());
			if (budget[0] == 0) break;
		}
	}

	private Vector getDirection(final Location location, final Location destination) {
		return destination.toVector().subtract(location.toVector());
	}

	public void moveWater() {
		var gate2488 = BloodGate.SurgeWave_moveWater_gate1.observe(isStarted());
		if (gate2488.probe == 2) gate2488 = gate2488.observe(isRemoved());
		if (gate2488.probe == 3) gate2488 = gate2488.observe(progressing);
		if (gate2488.probe == 4) gate2488 = gate2488.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2488.probe == 5) gate2488 = gate2488.observe(this.bPlayer.isOnCooldown("SurgeWave"));
		if (gate2488.accept()) {
			return;
		}


		if (this.sourceBlock != null) {
			if (!sourceAvailable()) { remove(); return; }
			if (!this.sourceBlock.getWorld().equals(this.player.getWorld())) {
				return;
			}

			final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range);
			if (target instanceof LivingEntity living && player.hasLineOfSight(living)
                    && !RegionProtection.isRegionProtected(this, living.getLocation())) {
                this.targetDestination = living.getEyeLocation();
            } else {
                this.targetDestination = GeneralMethods.getTargetedLocation(player, range);
            }

			double[] anchor = new double[4];
			int plan = BloodRules.finalafloat_launch(false, portable, targetDestination.distanceSquared(location), anchor);
			for (; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case 1 -> { progressing = false; targetDestination = null; }
					case 2 -> {
						if (RegionProtection.isRegionProtected(this, sourceBlock.getLocation())) { remove(); return; }
					}
					case 3, 4 -> {
						boolean paid = (plan & 15) == 3
								? WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false))
								: WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS, () -> Stamina.spend(this, false));
						var gate2489 = BloodGate.SurgeWave_moveWater_gate2.observe(paid);
						if (gate2489.probe == 2) gate2489 = gate2489.observe(isRemoved());
						if (gate2489.accept()) { if (!isRemoved()) remove(); return; }
					}
					case 5 -> progressing = true;
					case 6 -> {
						bPlayer.addCooldown("SurgeWave", cooldown);
						if (isRemoved()) return;
					}
					case 7 -> {
						returnableWater = true;
						launchAim = targetDestination.clone();
						location = sourceBlock.getLocation().add(anchor[0], anchor[1], anchor[2]);
					}
					case 8 -> { if (!resolveLaunch()) { remove(); return; } }
					case 9 -> sourceSurface = sourceBlock.getLocation().add(anchor[0], anchor[3], anchor[2]);
				}
			}
		}
	}

	private boolean resolveLaunch() {
		double[] aim = new double[6];
		if (!BloodRules.torrent_surge_launch(launchAim.getX() - location.getX(),
				launchAim.getY() - location.getY(), launchAim.getZ() - location.getZ(), range, aim)) return false;
		targetDirection = new Vector(aim[0], aim[1], aim[2]);
		targetDestination = location.clone().add(aim[3], aim[4], aim[5]);
		return true;
	}

	public boolean prepare() {
		this.cancelPrevious();
		boolean recovered = WaterSourceVolume.hasRecovered(this);
		final Block block = recovered ? null : WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(this.player,
				this.selectRange, ClickType.SHIFT_DOWN, true, true, this.bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);
		int source = BloodRules.rivers_source(block != null,
				block != null && WaterSourceVolume.canSelect(this, block, WaterSourceVolume.RING_UNITS),
				block == null && (recovered || WaterReturn.hasPortableWater(player)));
		switch (source) {
			case TSUNAMI_OP_CANCEL -> { return false; }
			case BloodRules.TSUNAMI_OP_FOCUS -> sourceBlock = block;
			case BloodRules.TSUNAMI_OP_PORTABLE -> {
				Location eye = GeneralMethods.getBendingEye(player);
				Location at = eye.clone().add(eye.getDirection());
				var gate2490 = BloodGate.SurgeWave_prepare_gate1.observe(allowedWavePoint(at));
				if (gate2490.probe == 2) gate2490 = gate2490.observe(at.getBlock().isPassable());
				if (gate2490.probe == 3) gate2490 = gate2490.observe(WaterSourceVolume.selectPortable(this));
				if (gate2490.accept()) return false;
				portable = true;
				canHitSelf = false;
				sourceBlock = at.getBlock();
			}
			default -> {
				WaterSourceVolume.missingSource(this, selectRange);
				return false;
			}
		}
		this.focusBlock();
		return true;
	}

	@Override
	public void progress() {
		var gate2491 = BloodGate.SurgeWave_progress_gate1.observe(location == null);
		if (gate2491.probe == 2) gate2491 = gate2491.observe(location.getWorld() != player.getWorld());
		if (gate2491.probe == 3) gate2491 = gate2491.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2491.accept()) {
			this.remove();
			return;
		} else {
			var liveBranch797 = BloodGate.SurgeWave_progress_branch1.observe(this.progressing);
			if (liveBranch797.probe == 2) liveBranch797 = liveBranch797.observe(sourceAvailable());
			if (liveBranch797.accept()) {
			this.remove();
			return;
		}
		}

		if (sourceSurface != null) {
			lift[0] = location.getY();
			lift[1] = sourceSurface.getY();
			lift[2] = location.getX() - sourceSurface.getX();
			lift[3] = location.getZ() - sourceSurface.getZ();
		}
		int phase = BloodRules.tsunami_wave(cadence, getRunningTicks(), interval, progressing,
				sourceSurface != null, activateFreeze, iceLeases.isEmpty(),
				activateFreeze && sourceSurface == null && !iceLeases.isEmpty()
						? location.distanceSquared(player.getLocation()) : 0, range, lift);
		if (phase == 0) return;
		time = System.currentTimeMillis();
		switch (phase) {
			case TSUNAMI_OP_CANCEL -> remove();
			case BloodRules.TSUNAMI_OP_RECALL -> returnWater();
			case BloodRules.TSUNAMI_OP_FOCUS -> {
				if (!bPlayer.getBoundAbilityName().equals(getName())) remove();
				else playFocusWaterEffect(player, selected);
			}
			case BloodRules.TSUNAMI_OP_LIFT, BloodRules.TSUNAMI_OP_CREST -> liftFrame(phase);
			case BloodRules.TSUNAMI_OP_FLY -> flyFrame(targetDirection);
			case BloodRules.TSUNAMI_OP_WALL -> { /* Frozen leases expire independently. */ }
		}
	}

	private void liftFrame(int phase) {
		Location step = location.clone();
		step.setY(lift[0]);
		if (!allowedWavePoint(step)) { remove(); return; }
		Block cell = step.getBlock();
		var decision1186 = BloodGate.SurgeWave_liftFrame_decision1.observe(isAir(cell.getType()));
		if (decision1186.probe == 2) decision1186 = decision1186.observe(PlantRegrowth.extracted(this, cell));
		boolean dry = decision1186.accept();
		int crossing = BloodRules.tsunami_cross(true, dry, !dry && cell.isPassable(), false);
		if (crossing == BloodRules.TSUNAMI_OP_RECALL) { returnWater(); return; }
		var decision1187 = BloodGate.SurgeWave_liftFrame_decision2.observe(crossing == BloodRules.TSUNAMI_OP_FLY);
		if (decision1187.probe == 2) decision1187 = decision1187.observe(liftWater(cell));
		if (decision1187.accept()) { remove(); return; }
		location = step;
		if (phase == BloodRules.TSUNAMI_OP_CREST) {
			sourceSurface = null;
			if (!resolveLaunch()) returnWater();
		}
	}

	private void flyFrame(Vector direction) {
		Location next = location.clone().add(direction);
		boolean allowed = allowedWavePoint(next);
		var decision1188 = BloodGate.SurgeWave_flyFrame_decision1.observe(allowed);
		if (decision1188.probe == 2) decision1188 = decision1188.observe(WaterSpout.clearTravelPath(location, direction, .01));
		if (decision1188.probe == 3) decision1188 = decision1188.observe(AirShield.blocksAttack(this, location, next));
		boolean clear = decision1188.accept();
		int crossing = BloodRules.tsunami_cross(allowed, false, clear, clear && reactAt(next, direction));
		if (crossing == TSUNAMI_OP_CANCEL) { remove(); return; }
		if (crossing == BloodRules.TSUNAMI_OP_RECALL) { returnWater(); return; }
		location = next;
		final Block blockl = this.location.getBlock();
		final ArrayList<Block> blocks = new ArrayList<Block>();
		int[] layers = new int[6];
		int bubblePeriod = BloodRules.rivers_layers(solidifyLava, layers);
                var gate2492 = BloodGate.SurgeWave_flyFrame_gate1.observe(RegionProtection.isRegionProtected(this, this.location));
                if (gate2492.probe == 2) gate2492 = gate2492.observe(isAir(blockl.getType()));
                if (gate2492.probe == 3) gate2492 = gate2492.observe(isFire(blockl));
                if (gate2492.probe == 4) gate2492 = gate2492.observe(isPlant(blockl));
                if (gate2492.probe == 5) gate2492 = gate2492.observe(isWater(blockl));
                if (gate2492.probe == 6) gate2492 = gate2492.observe(this.isWaterbendable(this.player, blockl));
                if (gate2492.accept()) {
			double[] grid = new double[88];
			int rings = BloodRules.tsunami_grid(currentRadius, getStartTick(), getRunningTicks(), true, grid);
			final SurgeGeometry disk = SurgeGeometry.disk(targetDirection, grid[0]);
			for (int ring = 0; ring < rings; ring++) {
				for (int index = 0; index < grid[2]; index++) {
					final Block block = disk.sample(location, targetDirection, grid[3+ring], grid[16+index]).getBlock();

					// The wave's own water is deliberately unavailable as a fresh bending source.
					// Keep overlapping disk cells in place instead of removing them every other frame.
					TempBlock owned = waterLeases.get(block);
					var gate2493 = BloodGate.SurgeWave_flyFrame_gate2.observe(blocks.contains(block));
					if (gate2493.probe == 2) gate2493 = gate2493.observe(allowedWavePoint(block.getLocation()));
					if (gate2493.probe == 3) gate2493 = gate2493.observe(selected == null);
					if (gate2493.probe == 4) gate2493 = gate2493.observe(selected.matchesIce(block));
					if (gate2493.probe == 5) gate2493 = gate2493.observe(owned != null);
					if (gate2493.probe == 6) gate2493 = gate2493.observe(owned.isExposed());
					if (gate2493.probe == 7) gate2493 = gate2493.observe(isAir(block.getType()));
					if (gate2493.probe == 8) gate2493 = gate2493.observe(isFire(block.getType()));
					if (gate2493.probe == 9) gate2493 = gate2493.observe(this.isWaterbendable(block));
					if (gate2493.accept()) {
						if (isWater(block)) {
							if (ThreadLocalRandom.current().nextInt(bubblePeriod) == 0) {
								block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().clone().add(.5, .5, .5), 1, ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), 0, null, true);
							}
						}
						blocks.add(block);

						if (grid[1] != currentRadius)
							rings = BloodRules.tsunami_grid(currentRadius, getStartTick(), getRunningTicks(), true, grid);
						if (grid[52+index] != 0) {
							playWaterbendingSound(block.getLocation());
						}
					}

				}
				// An event may have changed the public radius during this ring.
				if (grid[1] != currentRadius)
					rings = BloodRules.tsunami_grid(currentRadius, getStartTick(), getRunningTicks(), true, grid);
			}
		}

		for (final Block block : this.waveBlocks.keySet()) {
			TempBlock water = waterLeases.get(block);
			boolean sampled = blocks.contains(block);
			var decision1189 = BloodGate.SurgeWave_flyFrame_decision2.observe(sampled);
			if (decision1189.probe == 2) decision1189 = decision1189.observe(water != null);
			if (decision1189.probe == 3) decision1189 = decision1189.observe(water.isExposed());
			boolean exposed = decision1189.accept();
			if (layers[(sampled ? 2 : 0) | (exposed ? 1 : 0)] == 0) finalRemoveWater(block);
		}
		for (final Block block : blocks) {
			for (int commands = layers[waveBlocks.containsKey(block) ? 5 : 4]; commands != 0; commands >>>= 4) {
				switch (commands & 15) {
					case 1 -> addWater(block);
					case 2 -> { if (isRemoved()) return; }
					case 3 -> {
						if (waveBlocks.containsKey(block)) SurgeWall.coolAdjacent(this, block, obsidianDuration);
					}
				}
			}
		}

		boolean empty = waveBlocks.isEmpty();
		int plan = BloodRules.rivers_wave(empty, !empty && com.projectsevenhavens.team.TeamLinks.partner(player.getUniqueId()) != null);
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case 1 -> location = location.subtract(direction);
				case 2 -> returnWater();
				case 3 -> {
					for (Block cell : waveBlocks.keySet())
						com.projectsevenhavens.team.TeamContact.sample(this, cell.getLocation().add(.5, .5, .5), direction);
				}
				case 4 -> ContactFields.waterScreen(this, waveBlocks.keySet());
				case 5 -> { if (!visitContacts(direction)) return; }
				case 6 -> advanceFrame();
			}
		}
	}

	private boolean visitContacts(Vector direction) {
		BODIES:
		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, this.location, BloodRules.tsunami_radius(currentRadius, maxFreezeRadius, false))) {
			if (!(entity instanceof LivingEntity target) || !canContact(target)) continue;
			final Location feet = target.getLocation();
			boolean touchingWater = false;
			for (final Block cell : this.waveBlocks.keySet()) {
				final Location at = cell.getLocation();
				TempBlock water = waterLeases.get(cell);
				var gate2494 = BloodGate.SurgeWave_visitContacts_gate1.observe(water != null);
				if (gate2494.probe == 2) gate2494 = gate2494.observe(water.isExposed());
				if (gate2494.probe == 3) gate2494 = gate2494.observe(target.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(cell)));
				if (gate2494.probe == 4) gate2494 = gate2494.observe(allowedWavePoint(at));
				if (gate2494.probe == 5) gate2494 = gate2494.observe(isWater(cell));
				if (gate2494.accept()) {
					touchingWater = true;
					break;
				}
			}
			if (!touchingWater) continue;

			final boolean controlImmune = target.hasMetadata("BendingImmunity");
			double[] impulse = new double[3];
			int contact = BloodRules.torrent_surge_contact(target != player, freezing,
					target != player && freezing && bPlayer.canIcebend(), controlImmune, direction.getX(),
					direction.getY(), direction.getZ(), knockup, knockback, impulse);
			Vector velocity = contact == 2 ? null : target.getVelocity().clone();
			int effects = BloodRules.rivers_impact(contact, velocity == null ? 0 : velocity.getX(),
					velocity == null ? 0 : velocity.getY(), velocity == null ? 0 : velocity.getZ(), impulse);
			for (; effects != 0; effects >>>= 4) {
				switch (effects & 15) {
					case 1 -> {
						activateFreeze = true;
						frozenLocation = feet;
						freeze();
						return false;
					}
					case 2 -> {
						Vector proposed = new Vector(impulse[0], impulse[1], impulse[2]);
						if (!allowedImpulse(feet, proposed)) continue;
						boolean moved = GeneralMethods.trySetVelocity(this, target, proposed, (affected, actual) ->
								affected == target && !isRemoved() && canContact(target) && allowedImpulse(target.getLocation(), actual));
						if (isRemoved()) return false;
						var gate2495 = BloodGate.SurgeWave_visitContacts_gate2.observe(target.isValid());
						if (gate2495.probe == 2) gate2495 = gate2495.observe(target.isDead());
						if (gate2495.probe == 3) gate2495 = gate2495.observe(allowedWavePoint(target.getLocation()));
						if (gate2495.accept()) continue BODIES;
						if (moved) target.setFallDistance(0);
					}
					case 3 -> {
						if (target.getFireTicks() > 0) target.getWorld().playEffect(target.getLocation(), Effect.EXTINGUISH, 0);
						target.setFireTicks(0);
					}
					case 4 -> {
						AirAbility.breakBreathbendingHold(target);
						if (isRemoved()) return false;
					}
				}
			}
		}
		return true;
	}

	private void advanceFrame() {
		double[] frame = new double[1];
		switch (BloodRules.tsunami_advance(progressing, progressing ? location.distanceSquared(targetDestination) : 0,
				currentRadius, maxRadius, frame)) {
			case TSUNAMI_OP_CANCEL -> remove();
			case BloodRules.TSUNAMI_OP_RECALL -> returnWater();
			case BloodRules.TSUNAMI_OP_FLY -> currentRadius = frame[0];
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		returnableWater = false;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		this.thaw();
		
		if (this.waveBlocks != null) {
			for (final Block block : this.waveBlocks.keySet()) {
				this.finalRemoveWater(block);
			}
		}
	}

	private boolean canContact(final LivingEntity target) {
		var decision1190 = BloodGate.SurgeWave_canContact_decision1.observe(target.isValid());
		if (decision1190.probe == 2) decision1190 = decision1190.observe(target.isDead());
		if (decision1190.probe == 3) decision1190 = decision1190.observe(target instanceof org.bukkit.entity.ArmorStand);
		if (decision1190.probe == 4) decision1190 = decision1190.observe(!BloodRules.flood_target(target == player, canHitSelf, target.hasMetadata("BendingImmunity"), target.isInvulnerable(), target.getWorld() == this.location.getWorld()));
		if (decision1190.accept()) return false;
		var gate2496 = BloodGate.SurgeWave_canContact_gate1.observe(target != player);
		if (gate2496.probe == 2) gate2496 = gate2496.observe(BendingBoardManager.isTeammate(player, target));
		if (gate2496.probe == 3) gate2496 = gate2496.observe(allowedWavePoint(target.getLocation()));
		if (gate2496.accept()) return false;
		if (target instanceof Player other) {
			var gate2497 = BloodGate.SurgeWave_canContact_gate2.observe(Commands.invincible.contains(other.getName()));
			if (gate2497.probe == 2) gate2497 = gate2497.observe(other.getGameMode() == GameMode.CREATIVE);
			if (gate2497.probe == 3) gate2497 = gate2497.observe(other.getGameMode() == GameMode.SPECTATOR);
			if (gate2497.accept()) return false;
			if (other != player) {
				var gate2498 = BloodGate.SurgeWave_canContact_gate3.observe(player.getWorld().getPVP());
				if (gate2498.probe == 2) gate2498 = gate2498.observe(other.isOnline());
				if (gate2498.probe == 3) gate2498 = gate2498.observe(player.canSee(other));
				if (gate2498.accept()) return false;
			}
		}

		final Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
		final Vector route = center.toVector().subtract(this.location.toVector());
		var decision1191 = BloodGate.SurgeWave_canContact_decision2.observe(allowedWaveSegment(this.location, route));
		if (decision1191.probe == 2) decision1191 = decision1191.observe(WaterSpout.clearTravelPath(this.location, route, .1));
		if (decision1191.probe == 3) decision1191 = decision1191.observe(AirShield.blocksAttack(this, this.location, center));
		return decision1191.accept();
	}

	private boolean allowedWavePoint(final Location at) {
		final World world = at.getWorld();
		var decision1192 = BloodGate.SurgeWave_allowedWavePoint_decision1.observe(world == player.getWorld());
		if (decision1192.probe == 2) decision1192 = decision1192.observe(at.getBlockY() >= world.getMinHeight());
		if (decision1192.probe == 3) decision1192 = decision1192.observe(at.getBlockY() < world.getMaxHeight());
		if (decision1192.probe == 4) decision1192 = decision1192.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
		if (decision1192.probe == 5) decision1192 = decision1192.observe(RegionProtection.isRegionProtected(this, at));
		return decision1192.accept();
	}

	private boolean allowedWaveSegment(final Location from, final Vector travel) {
		return allowedRoute(from, travel, false);
	}

	private boolean allowedImpulse(final Location from, final Vector proposed) {
		return allowedRoute(from, proposed, true);
	}

	private boolean allowedRoute(Location from, Vector motion, boolean impulse) {
		double[] points = new double[36 * 3];
		long first = 0, count;
		do {
			count = BloodRules.surge_segment(motion.getX(), motion.getY(), motion.getZ(), impulse, first, points);
			if (count < 0) return false;
			for (int p = 0; p < points.length && first < count; p += 3, first++) {
				if (!allowedWavePoint(from.clone().add(points[p], points[p+1], points[p+2]))) return false;
			}
		} while (first < count);
		return true;
	}

	/** Complete once while the final water cell is still visible. Interrupted waves only remove. */
	public void returnWater() {
		int action = BloodRules.flood_recall(false, progressing, isRemoved(), returnableWater);
		if (action == 0) return;
		try {
			if (action < 0) return;
			returnableWater = false;
			WaterSourceVolume.recallSurge(this, selected, portable, location);
		} finally {
			progressing = false;
			remove();
		}
	}

    @Override
    public boolean consumesSustainedStamina() {
        var policy = BloodGate.SurgeWave_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> progressing;
                case 2 -> activateFreeze;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void thaw() {
		for (Block block : iceLeases.keySet()) thawOwned(block);
	}

	private void thawOwned(Block block) {
		TempBlock owned = iceLeases.remove(block);
		frozenBlocks.remove(block);
		WaterSourceVolume.releaseLayer(owned);
	}

	public static boolean canThaw(final Block block) {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			if (surgeWave.frozenBlocks.containsKey(block)) {
				return false;
			}
		}
		return true;
	}

	public static void removeAllCleanup() {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			surgeWave.clearWave();
			surgeWave.thaw();
		}
	}

	public static boolean isBlockWave(final Block block) {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			if (surgeWave.waveBlocks.containsKey(block)) {
				return true;
			}
		}
		return false;
	}

	public static void thaw(final Block block) {
		for (final SurgeWave surgeWave : getAbilities(SurgeWave.class)) {
			surgeWave.thawOwned(block);
		}
	}

	@Override
	public String getName() {
		return "Surge";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SurgeWave.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SurgeWave.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		var policy = BloodGate.SurgeWave_isCollidable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.progressing;
		        case 2 -> this.activateFreeze;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final Block block : this.waveBlocks.keySet()) {
			locations.add(block.getLocation());
		}
		for (final Block block : this.frozenBlocks.keySet()) {
			locations.add(block.getLocation());
		}
		return locations;
	}

	public boolean isFreezing() {
		return this.freezing;
	}

	public void setFreezing(final boolean freezing) {
		this.freezing = freezing;
	}

	public boolean isActivateFreeze() {
		return this.activateFreeze;
	}

	public void setActivateFreeze(final boolean activateFreeze) {
		this.activateFreeze = activateFreeze;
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

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public double getMaxRadius() {
		return this.maxRadius;
	}

	public void setMaxRadius(final double maxRadius) {
		this.maxRadius = maxRadius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public double getKnockup() {
		return this.knockup;
	}

	public void setKnockup(final double knockup) {
		this.knockup = knockup;
	}

	public double getMaxFreezeRadius() {
		return this.maxFreezeRadius;
	}

	public void setMaxFreezeRadius(final double maxFreezeRadius) {
		this.maxFreezeRadius = maxFreezeRadius;
	}

	@Override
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

	public Location getFrozenLocation() {
		return this.frozenLocation;
	}

	public void setFrozenLocation(final Location frozenLocation) {
		this.frozenLocation = frozenLocation;
	}

	public Vector getTargetDirection() {
		return this.targetDirection;
	}

	public void setTargetDirection(final Vector targetDirection) {
		this.targetDirection = targetDirection;
	}

	public Map<Block, Block> getWaveBlocks() {
		return this.waveBlocks;
	}

	public Map<Block, Material> getFrozenBlocks() {
		return this.frozenBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing && !isActivateFreeze() ? ElementalPart.WATER_SHOT : isActivateFreeze() ? ElementalPart.FROST : ElementalPart.NONE;
    }
}
