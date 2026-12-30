package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.TSUNAMI_OP_CANCEL;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.SurgeGeometry;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class SurgeWall extends WaterAbility {

	private static final Map<Block, Block> AFFECTED_BLOCKS = new ConcurrentHashMap<>();
	private static final Map<Block, Player> WALL_BLOCKS = new ConcurrentHashMap<>();
	public static final List<TempBlock> SOURCE_BLOCKS = new ArrayList<>();

	private boolean progressing;
	private boolean settingUp;
	private boolean forming;
	private boolean frozen;
	private boolean solidifyLava;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	private long obsidianDuration;
	@Attribute("Wall" + Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute("Wall" + Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location targetDestination;
	private ArrayList<Location> locations;
	private Vector firstDirection;
	private Vector targetDirection;
	private final Map<Block, Material> phases = new HashMap<>();
	private Map<Block, TempBlock> tempBlocks = new HashMap<>();

	private boolean portable, returnableWater;
	private long activatedAt;
	private boolean gathering;

    public SurgeWall(final Player player) {
        this(player, null);
    }

    private SurgeWall(final Player player, Block portableOrigin) {
		super(player);
		ownerSlot = player.getInventory().getHeldItemSlot() + 1;

		this.interval = getConfig().getLong("Abilities.Water.Surge.Wall.Interval");
		this.cooldown = getConfig().getLong("Abilities.Water.Surge.Wall.Cooldown");
		this.duration = getConfig().getLong("Abilities.Water.Surge.Wall.Duration");
		this.range = getConfig().getDouble("Abilities.Water.Surge.Wall.Range");
		this.radius = getConfig().getDouble("Abilities.Water.Surge.Wall.Radius");
		this.selectRange = getConfig().getDouble("Abilities.Water.Surge.Wall.SelectRange");
		this.solidifyLava = getConfig().getBoolean("Abilities.Water.Surge.Wall.SolidifyLava.Enabled");
		this.obsidianDuration = getConfig().getLong("Abilities.Water.Surge.Wall.SolidifyLava.Duration");
		this.locations = new ArrayList<>();

		if (portableOrigin != null) {
            if (!WaterSourceVolume.selectPortable(this)) return;
            portable = true;
            sourceBlock = portableOrigin;
            time = System.currentTimeMillis();
            focusBlock();
            start(false);
            return;
        }

		SurgeWave wave = SurgeWave.active(player);
		final SurgeWall wall = getAbility(player, SurgeWall.class);
		boolean moving = wave != null && wave.isProgressing();
		int punch = BloodRules.surge_punch(wave != null, moving,
				wave != null && !moving && bPlayer.isOnCooldown("SurgeWave"),
				wall != null, wall != null && wall.progressing,
				wave == null && wall == null && bPlayer.isOnCooldown("SurgeWall"));
		if (punch == 1) { wave.moveWater(); return; }
		if (punch == 2) { wall.freezeThaw(); return; }
		if (punch != 3) return;
        // Punch selects a wall regardless of whether the supply is terrain or portable.
        boolean prepared = !WaterSourceVolume.hasRecovered(this) && prepare();
        int source = BloodRules.rivers_source(prepared || shortSupply, prepared, !prepared && !shortSupply
                && (WaterReturn.hasPortableWater(player) || WaterSourceVolume.hasRecovered(this)));
        switch (source) {
            case TSUNAMI_OP_CANCEL -> { return; }
            case BloodRules.TSUNAMI_OP_FOCUS -> { /* prepare has already captured the selection */ }
            case BloodRules.TSUNAMI_OP_PORTABLE -> {
                Location eye = GeneralMethods.getBendingEye(player);
                Block block = eye.clone().add(eye.getDirection()).getBlock();
                var gate2460 = BloodGate.SurgeWall_SurgeWall_gate1.observe(block.isPassable());
                if (gate2460.probe == 2) gate2460 = gate2460.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
                if (gate2460.probe == 3) gate2460 = gate2460.observe(WaterSourceVolume.selectPortable(this));
                if (gate2460.accept()) return;
                portable = true;
                sourceBlock = block;
                focusBlock();
            }
            default -> { WaterSourceVolume.missingSource(this, selectRange); return; }
        }
        start(false);
        time = System.currentTimeMillis();
    }

    private boolean shortSupply;

    private void freezeThaw() {
        var gate2461 = BloodGate.SurgeWall_freezeThaw_gate1.observe(isRemoved());
        if (gate2461.probe == 2) gate2461 = gate2461.observe(this.progressing);
        if (gate2461.probe == 3) gate2461 = gate2461.observe(this.forming);
        if (gate2461.probe == 4) gate2461 = gate2461.observe(player.isOnline());
        if (gate2461.probe == 5) gate2461 = gate2461.observe(player.isDead());
        if (gate2461.probe == 6) gate2461 = gate2461.observe(player.isSneaking());
        if (gate2461.probe == 7) gate2461 = gate2461.observe(this.location == null);
        if (gate2461.probe == 8) gate2461 = gate2461.observe(this.location.getWorld() != player.getWorld());
        if (gate2461.probe == 9) gate2461 = gate2461.observe(this.getName().equals(this.bPlayer.getBoundAbilityName()));
        if (gate2461.probe == 10) gate2461 = gate2461.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate2461.probe == 11) gate2461 = gate2461.observe(this.bPlayer.canIcebend());
        if (gate2461.accept()) return;

        for (int plan = BloodRules.rivers_toggle(frozen); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case 1 -> frozen = false;
                case 2 -> frozen = true;
                case 3 -> phases.clear();
                case 4 -> {
                    for (Block block : List.copyOf(tempBlocks.keySet())) {
                        if (isRemoved()) return;
                        updateWallMaterial(block);
                    }
                }
            }
        }
    }

    private boolean mayEditWallCell(final Block block) {
        final var world = block.getWorld();
        var decision1181 = BloodGate.SurgeWall_mayEditWallCell_decision1.observe(world == player.getWorld());
        if (decision1181.probe == 2) decision1181 = decision1181.observe(block.getY() >= world.getMinHeight());
        if (decision1181.probe == 3) decision1181 = decision1181.observe(block.getY() < world.getMaxHeight());
        if (decision1181.probe == 4) decision1181 = decision1181.observe(world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4));
        if (decision1181.probe == 5) decision1181 = decision1181.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
        return decision1181.accept();
    }

    private void updateWallMaterial(final Block block) {
        var gate2462 = BloodGate.SurgeWall_updateWallMaterial_gate1.observe(isRemoved());
        if (gate2462.probe == 2) gate2462 = gate2462.observe(WALL_BLOCKS.get(block) != this.player);
        if (gate2462.probe == 3) gate2462 = gate2462.observe(mayEditWallCell(block));
        if (gate2462.accept()) return;
        final TempBlock owned = this.tempBlocks.get(block);
        var gate2463 = BloodGate.SurgeWall_updateWallMaterial_gate2.observe(owned == null);
        if (gate2463.probe == 2) gate2463 = gate2463.observe(TempBlock.get(block) != owned);
        if (gate2463.probe == 3) gate2463 = gate2463.observe(block.getBlockData().equals(owned.getBlockData()));
        if (gate2463.accept()) return;
        final Material oldMaterial = owned.getBlockData().getMaterial();
        Material local = phases.get(block);
        int change = BloodRules.tsunami_phase(oldMaterial == Material.WATER, oldMaterial == Material.ICE,
                local == Material.WATER, local == Material.ICE, frozen);
        if (change == 0) return;
        final Material wanted = change > 0 ? Material.ICE : Material.WATER;
        var gate2464 = BloodGate.SurgeWall_updateWallMaterial_gate3.observe(wanted == Material.ICE);
        if (gate2464.probe == 2) gate2464 = gate2464.observe(occupied(block));
        if (gate2464.accept()) return;

        // Change the visible owned lease without discarding its original terrain snapshot.
        owned.setCanSuffocate(false);
        owned.setType(wanted.createBlockData());
        var gate2465 = BloodGate.SurgeWall_updateWallMaterial_gate4.observe(owned.isExposed());
        if (gate2465.probe == 2) gate2465 = gate2465.observe(block.getType() != wanted);
        if (gate2465.accept()) return;
        publishPhase(owned);
        if (wanted == Material.ICE) {
            playIcebendingSound(block.getLocation());
        }
    }

	/** A local thaw or freeze belongs to this part of the wall until it moves or its owner toggles. */
	private final int[] phasePlans = new int[2];

	private void publishPhase(TempBlock layer) {
		if (phasePlans[0] == 0) BloodRules.surgebank_phases(phasePlans);
		int plan = phasePlans[layer.getBlockData().getMaterial() == Material.ICE ? 1 : 0];
		var part = (plan & 15) == 2 ? ElementalPart.HELD_ICE : ElementalPart.HELD_WATER;
		layer.surface(part, lease -> {
			Block cell = lease.getBlock();
			var gate2466 = BloodGate.SurgeWall_publishPhase_gate1.observe(isRemoved());
			if (gate2466.probe == 2) gate2466 = gate2466.observe(tempBlocks.get(cell) != lease);
			if (gate2466.probe == 3) gate2466 = gate2466.observe(lease.isExposed());
			if (gate2466.probe == 4) gate2466 = gate2466.observe(mayEditWallCell(cell));
			if (gate2466.accept()) return;
			for (int reaction = plan >>> 4; reaction != 0; reaction >>>= 4) {
				switch (reaction & 15) {
					case 1 -> phases.put(cell, Material.WATER);
					case 2 -> phases.put(cell, Material.ICE);
					case 3 -> updateWallMaterial(cell);
					case 4 -> { if (lease.surface() == part) phases.remove(cell); }
				}
			}
		});
	}

	@Override public ElementalPart elementAt(Location point) {
		if (!progressing) return ElementalPart.NONE;
		var liveBranch793 = BloodGate.SurgeWall_elementAt_branch1.observe(point != null);
		if (liveBranch793.probe == 2) liveBranch793 = liveBranch793.observe(point.isWorldLoaded());
		if (liveBranch793.accept()) {
			var owned = tempBlocks.get(point.getBlock());
			if (owned != null) return owned.surface();
		}
		return ElementalPart.WATER;
	}

	public boolean prepare() {
		this.cancelPrevious();
		final Block block = WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(this.player,
				this.selectRange, ClickType.LEFT_CLICK, true, true, this.bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);

		int source = BloodRules.rivers_source(block != null,
				block != null && WaterSourceVolume.canSelect(this, block, WaterSourceVolume.RING_UNITS), false);
		shortSupply = source == TSUNAMI_OP_CANCEL;
		if (source == BloodRules.TSUNAMI_OP_FOCUS) {
			this.sourceBlock = block;
			this.focusBlock();
			return true;
		}
		return false;
	}

	private void cancelPrevious() {
		final SurgeWall oldWave = getAbility(this.player, SurgeWall.class);
		if (oldWave != null) {
			if (oldWave.progressing) {
				oldWave.removeWater(oldWave.sourceBlock);
			} else {
				oldWave.remove();
			}
		}
	}

	private int ownerSlot;
	private final long[] cadence = {19, -1};

	int ownerSlot() {
		return ownerSlot;
	}
	private WaterSourceVolume.Selection selected;

	private void focusBlock() {
		this.selected = WaterSourceVolume.Selection.capture(sourceBlock);
		this.location = this.sourceBlock.getLocation();
	}

	private boolean sourceAvailable() {
		var decision1182 = BloodGate.SurgeWall_sourceAvailable_decision1.observe(sourceBlock != null);
		if (decision1182.probe == 2) decision1182 = decision1182.observe(sourceBlock.getWorld() == player.getWorld());
		if (decision1182.probe == 3) decision1182 = decision1182.observe(sourceBlock.getWorld().isChunkLoaded(sourceBlock.getX() >> 4, sourceBlock.getZ() >> 4));
		if (decision1182.probe == 4) decision1182 = decision1182.observe(selected != null);
		if (decision1182.probe == 5) decision1182 = decision1182.observe(selected.matches(sourceBlock));
		boolean matched = decision1182.accept();
		int route = BloodRules.tsunami_source(matched, matched ? getRunningTicks() : 0, portable);
		var gate2467 = BloodGate.SurgeWall_sourceAvailable_gate1.observe(route == 0);
		if (gate2467.probe == 2) gate2467 = gate2467.observe(RegionProtection.isRegionProtected(this, sourceBlock.getLocation()));
		if (gate2467.accept()) return false;
		return route == BloodRules.TSUNAMI_OP_PORTABLE ? WaterSourceVolume.available(this)
				: WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.RING_UNITS);
	}

	public void moveWater() {
		var gate2468 = BloodGate.SurgeWall_moveWater_gate1.observe(isStarted());
		if (gate2468.probe == 2) gate2468 = gate2468.observe(isRemoved());
		if (gate2468.probe == 3) gate2468 = gate2468.observe(progressing);
		if (gate2468.probe == 4) gate2468 = gate2468.observe(gathering);
		if (gate2468.probe == 5) gate2468 = gate2468.observe(bPlayer.isOnCooldown("SurgeWall"));
		if (gate2468.probe == 6) gate2468 = gate2468.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2468.accept()) return;
		if (!sourceAvailable()) { remove(); return; }
		targetDestination = wallTarget();
		double[] anchor = new double[4];
		int plan = BloodRules.finalafloat_launch(true, portable, targetDestination.distanceSquared(location), anchor);
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case 10 -> {
					location = sourceBlock.getLocation().add(anchor[0], anchor[1], anchor[2]);
					firstDestination = location.clone();
					firstDestination.setY(targetDestination.getY());
					settingUp = true;
				}
				case 11 -> activate();
				case 12 -> gathering = true;
			}
		}
	}

	private Location wallTarget() {
		return GeneralMethods.getTargetedLocation(player, range, false, false, Material.WATER, Material.ICE);
	}

	private boolean activate() {
		boolean paid = portable
				? WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false))
				: WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS, () -> Stamina.spend(this, false));
		for (int plan = BloodRules.rivers_activate(paid, paid && isRemoved()); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case 1 -> { remove(); return false; }
				case 2 -> gathering = false;
				case 3 -> returnableWater = true;
				case 4 -> progressing = true;
				case 5 -> activatedAt = getCurrentTick();
				case 6 -> bPlayer.addCooldown("SurgeWall", cooldown);
			}
		}
		return !isRemoved();
	}

	/** Lift clear of the source before crossing to the current shield position. */
	private boolean gather() {
		var gate2469 = BloodGate.SurgeWall_gather_gate1.observe(player.isSneaking());
		if (gate2469.probe == 2) gate2469 = gate2469.observe(bPlayer.canCurrentlyBendWithWeapons());
		if (gate2469.probe == 3) gate2469 = gate2469.observe(bPlayer.isOnCooldown("SurgeWall"));
		if (gate2469.accept()) {
			remove();
			return false;
		}
		if (!settingUp) targetDestination = wallTarget();
		WaterIntake.Status status = WaterIntake.step(this, sourceBlock,
				settingUp ? firstDestination : targetDestination, !settingUp);
		int phase = BloodRules.surge_intake(status == WaterIntake.Status.BLOCKED, isRemoved(),
				status == WaterIntake.Status.MOVING, settingUp);
		for (int plan = BloodRules.rivers_delivery(phase); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case 1 -> remove();
				case 2 -> location = WaterIntake.head(this);
				case 3 -> {
					location = firstDestination.clone();
					settingUp = false;
				}
				case 4 -> location = targetDestination.clone();
				case 5 -> {
					var gate2470 = BloodGate.SurgeWall_gather_gate2.observe(sourceAvailable());
					if (gate2470.probe == 2) gate2470 = gate2470.observe(mayEditWallCell(location.getBlock()));
					if (gate2470.accept()) { remove(); return false; }
				}
				case 6 -> { if (!activate()) return false; }
				case 7 -> { forming = true; return true; }
			}
		}
		return false;
	}

	@Override
	public boolean consumesSustainedStamina() {
		return BloodGate.SurgeWall_consumesSustainedStamina.observe(progressing).accept();
	}

	@Override
	public boolean isCollidable() {
		// The intake can be intercepted separately, but only a formed wall can shield the player.
		var policy = BloodGate.SurgeWall_isCollidable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> progressing;
		        case 2 -> forming;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

    private Location getToEyeLevel() {
		final Location loc = this.sourceBlock.getLocation().clone();
		loc.setY(this.targetDestination.getY());
		return loc;
	}

	private Vector getDirection(final Location location, final Location destination) {
		return destination.toVector().subtract(location.toVector());
	}

	@Override
	public void progress() {
		int life = BloodRules.finalafloat_wall(bPlayer.canBendIgnoreBindsCooldowns(this), progressing,
				getCurrentTick(), activatedAt, duration);
		var decision1183 = BloodGate.SurgeWall_progress_decision1.observe(life == TSUNAMI_OP_CANCEL);
		if (decision1183.probe == 2) decision1183 = decision1183.observe(life == BloodRules.TSUNAMI_OP_FOCUS);
		if (decision1183.probe == 3) decision1183 = decision1183.observe(sourceAvailable());
		if (decision1183.accept()) {
			remove();
			return;
		}
		if (life == BloodRules.TSUNAMI_OP_RECALL) { release(); return; }

		boolean loaded = location != null && location.getWorld() == player.getWorld();
		int slot = loaded ? player.getInventory().getHeldItemSlot() : -1;
		var decision1184 = BloodGate.SurgeWall_progress_decision2.observe(loaded);
		if (decision1184.probe == 2) decision1184 = decision1184.observe(ownerSlot == slot + 1);
		if (decision1184.probe == 3) decision1184 = decision1184.observe(getName().equals(bPlayer.getBoundAbilityName()));
		boolean bound = decision1184.accept();
		int frame = BloodRules.tsunami_wall_tick(cadence, loaded, slot, ownerSlot, bound, gathering, getRunningTicks(), interval);
		if (frame == TSUNAMI_OP_CANCEL) { remove(); return; }
		if (frame == 0) return;
		// Intake bypasses cadence and hands a delivered source to the shield immediately.
		boolean delivered = frame == BloodRules.TSUNAMI_OP_GATHER;
		var gate2471 = BloodGate.SurgeWall_progress_gate1.observe(delivered);
		if (gate2471.probe == 2) gate2471 = gate2471.observe(gather());
		if (gate2471.accept()) return;
		time = System.currentTimeMillis();
		boolean sneak = player.isSneaking();
		switch (BloodRules.tsunami_wall(progressing, sneak,
				!progressing && sneak && bPlayer.canCurrentlyBendWithWeapons() && !bPlayer.isOnCooldown("SurgeWall"), forming)) {
			case BloodRules.TSUNAMI_OP_FOCUS -> playFocusWaterEffect(player, selected);
			case BloodRules.TSUNAMI_OP_LAUNCH -> moveWater();
			case BloodRules.TSUNAMI_OP_RECALL -> release();
			case BloodRules.TSUNAMI_OP_WALL -> refreshWall(delivered);
			case BloodRules.TSUNAMI_OP_FLY -> portableFrame();
		}
	}

	private void refreshWall(boolean delivered) {
		this.locations.clear();
		int[] actions = new int[5];
		int cuePeriod = BloodRules.rivers_wall_cells(actions);
		if ((new Random()).nextInt(cuePeriod) == 0) {
			playWaterbendingSound(this.location);
		}

		final ArrayList<Block> blocks = new ArrayList<Block>();
		final Location targetLoc = delivered ? targetDestination : wallTarget();
		this.location = targetLoc.clone();
		final Vector eyeDir = GeneralMethods.getBendingEye(this.player).getDirection();
		Block block;
		double[] grid = new double[88];
		int rings = BloodRules.tsunami_grid(radius, 0, 0, false, grid);
		final SurgeGeometry disk = SurgeGeometry.disk(eyeDir, grid[0]);
		for (int ring = 0; ring < rings; ring++) {
			SAMPLES: for (int angle = 0; angle < grid[2]; angle++) {
				block = disk.sample(targetLoc, eyeDir, grid[3+ring], grid[16+angle]).getBlock();

				var gate2472 = BloodGate.SurgeWall_refreshWall_gate1.observe(blocks.contains(block));
				if (gate2472.probe == 2) gate2472 = gate2472.observe(mayEditWallCell(block));
				if (gate2472.accept()) continue;
				int plan;
				if (WALL_BLOCKS.get(block) == player) {
					plan = actions[4];
				} else {
					var gate2473 = BloodGate.SurgeWall_refreshWall_gate2.observe(WALL_BLOCKS.containsKey(block));
					if (gate2473.probe == 2) gate2473 = gate2473.observe(ElementalAbility.isAir(block.getType()));
					if (gate2473.probe == 3) gate2473 = gate2473.observe(FireAbility.isFire(block.getType()));
					if (gate2473.probe == 4) gate2473 = gate2473.observe(isWaterbendable(block));
					if (gate2473.probe == 5) gate2473 = gate2473.observe(isTransparent(block));
					if (gate2473.probe == 6) gate2473 = gate2473.observe(contactWater(block));
					if (gate2473.probe == 7) gate2473 = gate2473.observe(TempBlock.isTempBlock(block));
					if (gate2473.accept()) continue;
					plan = actions[(isWater(block) ? 1 : 0) | (frozen ? 2 : 0)];
				}
				for (; plan != 0; plan >>>= 4) {
					switch (plan & 15) {
						case 1 -> { if (!addWallBlock(block)) continue SAMPLES; }
						case 2 -> WALL_BLOCKS.put(block, player);
						case 3 -> {
							var effectGate470 = BloodGate.SurgeWall_refreshWall_effect1.observe(isWater(block));
							if (effectGate470.probe == 2) effectGate470 = effectGate470.observe(frozen);
							if (effectGate470.accept())
								block.getWorld().spawnParticle(Particle.BUBBLE, block.getLocation().clone().add(.5, .5, .5), 1, ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), ThreadLocalRandom.current().nextDouble(0, 0.5), 0, null, true);
						}
						case 4 -> {
							blocks.add(block);
							locations.add(block.getLocation());
						}
						case 5 -> {
							updateWallMaterial(block);
							if (isRemoved()) return;
							TempBlock owned = tempBlocks.get(block);
							var liveBranch794 = BloodGate.SurgeWall_refreshWall_branch1.observe(owned == null);
							if (liveBranch794.probe == 2) liveBranch794 = liveBranch794.observe(owned.isExposed());
							if (liveBranch794.accept()) continue SAMPLES;
						}
					}
				}
			}
			if (grid[1] != radius) rings = BloodRules.tsunami_grid(radius, 0, 0, false, grid);
		}

		for (Block previous : List.copyOf(tempBlocks.keySet())) {
			if (!blocks.contains(previous)) finalRemoveWater(previous);
		}
		ContactFields.waterScreen(this, blocks);
		if (solidifyLava) {
			for (Block current : blocks) {
				if (isRemoved()) return;
				coolAdjacent(this, current, obsidianDuration);
			}
		}

	}

	private void portableFrame() {
		double[] delta = new double[36];
		settingUp = BloodRules.surge_wall_path(settingUp, firstDestination.getX() - location.getX(),
				firstDestination.getY() - location.getY(), firstDestination.getZ() - location.getZ(),
				targetDestination.getX() - location.getX(), targetDestination.getY() - location.getY(),
				targetDestination.getZ() - location.getZ(), delta);
		Vector step = new Vector(delta[0], delta[1], delta[2]);
		for (int i = 3; i < delta.length; i += 3) {
			Location cell = location.clone().add(delta[i], delta[i+1], delta[i+2]);
			if (!mayEditWallCell(cell.getBlock())) { remove(); return; }
			if (!cell.getBlock().isPassable()) { release(); return; }
		}
		if (reactAlong(location, step)) return;
		location = location.clone().add(step);
		forming = BloodRules.tsunami_wall_arrival(location.distanceSquared(targetDestination), forming);
	}

	static boolean occupied(Block block) {
		var bounds = org.bukkit.util.BoundingBox.of(block);
		return !block.getWorld().getNearbyEntities(bounds, entity -> entity instanceof org.bukkit.entity.LivingEntity
				&& entity.getBoundingBox().overlaps(bounds)).isEmpty();
	}

	private static final List<BlockFace> CONTACT_FACES = List.of(BlockFace.NORTH, BlockFace.SOUTH,
			BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN);

	static void coolAdjacent(WaterAbility owner, Block cell, long duration) {
		var world = cell.getWorld();
		for (BlockFace face : CONTACT_FACES) {
			var gate2474 = BloodGate.SurgeWall_coolAdjacent_gate1.observe(owner.isRemoved());
			if (gate2474.probe == 2) gate2474 = gate2474.observe(owner.getPlayer().getWorld() != world);
			if (gate2474.accept()) return;
			Block lava = cell.getRelative(face);
			TerrainReactions.cool(owner, lava, duration);
		}
	}

	private final long[] placement = new long[6];

	private boolean addWallBlock(final Block block) {
		var gate2475 = BloodGate.SurgeWall_addWallBlock_gate1.observe(isRemoved());
		if (gate2475.probe == 2) gate2475 = gate2475.observe(mayEditWallCell(block));
		if (gate2475.probe == 3) gate2475 = gate2475.observe(TempBlock.isTempBlock(block));
		if (gate2475.accept()) return false;
		Material wanted = null;
		if (placement[0] == 0) BloodRules.surgebank_cells(placement);
		TempBlock wall = null;
		for (long plan = placement[frozen ? 5 : 0]; plan != 0; plan >>>= 4) {
			switch ((int) plan & 15) {
				case BloodRules.SURGEBANK_OP_WATER -> wanted = Material.WATER;
				case BloodRules.SURGEBANK_OP_FREEZE -> wanted = Material.ICE;
				case BloodRules.SURGEBANK_OP_TILE -> { if (block.getState() instanceof org.bukkit.block.TileState) return false; }
				case BloodRules.SURGEBANK_OP_SPACE -> { var liveBranch795 = BloodGate.SurgeWall_addWallBlock_branch1.observe(frozen);
				if (liveBranch795.probe == 2) liveBranch795 = liveBranch795.observe(occupied(block));
				if (liveBranch795.accept()) return false; }
				case BloodRules.SURGEBANK_OP_CREATE -> wall = new TempBlock(block, wanted.createBlockData(), this)
						.setCanSuffocate(false).setBendableSource(false);
				case BloodRules.SURGEBANK_OP_CONFIRM -> {
					var gate2476 = BloodGate.SurgeWall_addWallBlock_gate2.observe(isRemoved());
					if (gate2476.probe == 2) gate2476 = gate2476.observe(wall.isExposed());
					if (gate2476.accept()) {
						WaterSourceVolume.releaseLayer(wall);
						return false;
					}
				}
				case BloodRules.SURGEBANK_OP_STORE -> tempBlocks.put(block, wall);
				case BloodRules.SURGEBANK_OP_PUBLISH -> { publishPhase(wall); return true; }
			}
		}
		return false;
	}

	@Override
	public void remove() {
		int plan = BloodRules.surgebank_close(false, false, isRemoved(), false);
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.SURGEBANK_OP_DISCARD -> returnableWater = false;
				case BloodRules.SURGEBANK_OP_RELEASE -> WaterSourceVolume.releasePortable(this);
				case BloodRules.SURGEBANK_OP_REMOVE -> super.remove();
				case BloodRules.SURGEBANK_OP_WALL -> {
					for (Block block : List.copyOf(tempBlocks.keySet())) finalRemoveWater(block);
				}
			}
		}
	}

	private void removeWater(final Block block) {
		if (block == null || !AFFECTED_BLOCKS.containsKey(block)) return;
		int plan = BloodRules.surgebank_close(true, false, false, GeneralMethods.isAdjacentToThreeOrMoreSources(block));
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.SURGEBANK_OP_REVERT -> {
					TempBlock layer = tempBlocks.get(block);
					if (layer != null) layer.revertBlock();
				}
				case BloodRules.SURGEBANK_OP_FORGET -> AFFECTED_BLOCKS.remove(block);
			}
		}
	}

	private void finalRemoveWater(final Block block) {
		TempBlock owned = tempBlocks.remove(block);
		if (owned == null) return;
		phases.remove(block);
		WALL_BLOCKS.remove(block, player);
		AFFECTED_BLOCKS.remove(block, block);
		WaterSourceVolume.releaseLayer(owned);
	}

	private void addWater(final Block block) {
		if (RegionProtection.isRegionProtected(this, block.getLocation())) {
			return;
		} else if (!TempBlock.isTempBlock(block)) {
			var gate2477 = BloodGate.SurgeWall_addWater_gate1.observe(contactWater(block));
			if (gate2477.probe == 2) gate2477 = gate2477.observe(TempBlock.isTempBlock(block));
			if (gate2477.accept()) return;
			tempBlocks.put(block, new TempBlock(block, Material.WATER.createBlockData(), this));
			AFFECTED_BLOCKS.put(block, block);
		}
	}

	@Override
	public boolean allowBreakPlants() {
		return com.projectsevenhavens.util.BloodCatalog.SurgeWall.allowBreakPlants;
	}

	//TODO Remove this method and use instance based methods instead of static ones
	public static void form(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

        SurgeWall wall = getAbility(player, SurgeWall.class);
        SurgeWave wave = SurgeWave.active(player);
        int action = BloodRules.flood_form(wave != null, wave != null && wave.isProgressing(),
                wave != null && wave.isFreezing(), wall != null, wall != null && wall.progressing);
        switch (action) {
            case 1 -> { if (bPlayer.canIcebend()) wave.setFreezing(true); }
            case 2 -> wall.moveWater();
            case 3 -> { if (!bPlayer.isOnCooldown("SurgeWave")) new SurgeWave(player); }
        }
	}

	public static void removeAllCleanup() {
        for (SurgeWall wall : java.util.List.copyOf(getAbilities(SurgeWall.class))) {
            for (var entry : java.util.List.copyOf(wall.tempBlocks.entrySet())) {
                WaterSourceVolume.releaseLayer(entry.getValue());
            }
            wall.tempBlocks.clear();
        }
        AFFECTED_BLOCKS.clear();
        WALL_BLOCKS.clear();
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final SurgeWall wall = getAbility(player, SurgeWall.class);
		if (wall != null) {
			if (wall.sourceBlock == null) {
				return false;
			} else if (wall.sourceBlock.equals(block)) {
				return true;
			}
		}
		return false;
	}

	/** Normal release or expiry completes one paid draw. Slot loss and cancellation only remove it. */
	public void release() {
		int action = BloodRules.flood_recall(gathering, progressing, isRemoved(), returnableWater);
		if (action == 0) return;
		try {
			if (action < 0) return;
			returnableWater = false;
			var gate2478 = BloodGate.SurgeWall_release_gate1.observe(ownerSlot == player.getInventory().getHeldItemSlot() + 1);
			if (gate2478.probe == 2) gate2478 = gate2478.observe(getName().equals(bPlayer.getBoundAbilityName()));
			if (gate2478.probe == 3) gate2478 = gate2478.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
			if (gate2478.accept()) {
				WaterSourceVolume.recallSurge(this, selected, portable, location);
			}
		} finally {
			remove();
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
		return com.projectsevenhavens.util.BloodCatalog.SurgeWall.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SurgeWall.isHarmlessAbility;
	}

	@Override
	public List<Location> getLocations() {
		return this.locations;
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

	public boolean isFrozen() {
		return this.frozen;
	}

	public void setFrozen(final boolean frozen) {
		phases.clear();
		this.frozen = frozen;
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

	@Override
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

	public static Map<Block, Block> getAffectedBlocks() {
		return AFFECTED_BLOCKS;
	}

	public static Map<Block, Player> getWallBlocks() {
		return WALL_BLOCKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
