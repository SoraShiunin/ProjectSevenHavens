package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.util.ProjectileContact;

import java.util.ArrayList;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;

public class EarthBlast extends EarthAbility {
	private final DisplayMotion displayMotion = new DisplayMotion();
	private boolean isProgressing;
	final int castSlot;
	private boolean isAtDestination;
	private boolean isSettingUp;
	private boolean canHitSelf;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute("DeflectRange")
	private double deflectRange;
	private double collisionRadius;
	private Material sourceType;
	private Location location;
	private Location destination;
	private Location firstDestination;
	private Block sourceBlock;
	// Direct flight leases one real block. Only the optional pull-to-hand style uses a display.
	private static final double BLOCK_RADIUS = BloodTuning.Constant_EarthBlast_BLOCK_RADIUS;
	private static final double DISPLAY_RADIUS = BloodTuning.Constant_EarthBlast_DISPLAY_RADIUS;
	private final ArrayList<TempBlock> flight = new ArrayList<>(1);
	private org.bukkit.block.data.BlockData stone;
	private long lastFrame;
	private WaterPace.Cadence waterCadence;
	private boolean managed, direct, ready, queued;
	private DynamicSources.FollowUp automaticMark;
	private double travelled;
	private org.bukkit.entity.BlockDisplay display;
	private org.bukkit.block.data.BlockData appearance;
	private TempBlock selectedLayer;
	private TempBlock borrowed;
	private EarthLayers.SnowCover selectedCover;
	private final ArrayList<TempBlock> snowLayers = new ArrayList<>(1);
	private static final java.util.Set<java.util.UUID> SELECTING = new java.util.HashSet<>();
	private boolean redirecting;
	private org.bukkit.block.data.BlockData legacyCell;

	private enum Press { IGNORE, DIRECT, AUTO, QUEUE, HAND, LEGACY }
	private enum Lease { ABORT, ROLLBACK, RETIRE, COVER, BORROW, VALIDATE, PAY, STONE, DISPLAY, PARTICLES }
	private enum Stage { REMOVE, WAIT, MARK, HEAD, FIRST, HAND, FLIGHT, LIFT, FIRE, FOCUS }
	private static final Press[] PRESSES = Press.values();
	private static final Lease[] LEASES = Lease.values();
	private static final Stage[] STAGES = Stage.values();

	public EarthBlast(final Player player) {
		this(player, false);
	}

	private EarthBlast(Player player, boolean repeat) {
		super(player);
		this.castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;

		this.isProgressing = false;
		this.isAtDestination = false;
		this.isSettingUp = true;
		this.deflectRange = getConfig().getDouble("Abilities.Earth.EarthBlast.DeflectRange");
		this.collisionRadius = getConfig().getDouble("Abilities.Earth.EarthBlast.CollisionRadius");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthBlast.Cooldown");
		this.canHitSelf = getConfig().getBoolean("Abilities.Earth.EarthBlast.CanHitSelf");
		this.range = getConfig().getDouble("Abilities.Earth.EarthBlast.Range");
		this.damage = getConfig().getDouble("Abilities.Earth.EarthBlast.Damage");
		this.pushFactor = getConfig().getDouble("Abilities.Earth.EarthBlast.Push");
		this.selectRange = getConfig().getDouble("Abilities.Earth.EarthBlast.SelectRange");
		this.time = System.currentTimeMillis();

		managed = getConfig().getBoolean("Abilities.Earth.EarthBlast.HoveringSource", BloodTuning.Read_Earth_EarthBlast_HoveringSource);
		var decision376 = BloodGate.EarthBlast_EarthBlast_decision1.observe(managed);
		if (decision376.probe == 2) decision376 = decision376.observe(getConfig().getBoolean("Abilities.Earth.EarthBlast.DirectLaunch", BloodTuning.Read_Earth_EarthBlast_DirectLaunch));
		direct = decision376.accept();
		var effectGate96 = BloodGate.EarthBlast_EarthBlast_effect1.observe(direct);
		if (effectGate96.probe == 2) effectGate96 = effectGate96.observe(getConfig().getBoolean("Abilities.Earth.EarthBlast.MatchWaterSpeed", BloodTuning.Read_Earth_EarthBlast_MatchWaterSpeed));
		if (effectGate96.accept()) waterCadence = new WaterPace.Cadence();
		this.speed = waterCadence != null
				? getConfig().getDouble("Abilities.Water.WaterManipulation.Speed", BloodTuning.Read_Water_WaterManipulation_Speed)
				: getConfig().getDouble("Abilities.Earth.EarthBlast.Speed", BloodTuning.Read_Earth_EarthBlast_Speed);
		long[] delay = new long[1];
		int[] policy = new int[3];
		int opening = BloodRules.boulder_open(managed, direct, repeat, speed, delay, policy);
		this.interval = delay[0];
		if (opening == 0) return;
		var gate592 = BloodGate.EarthBlast_EarthBlast_gate1.observe(this.bPlayer == null);
		if (gate592.probe == 2) gate592 = gate592.observe(getAbilities(EarthBlast.class).size() + SELECTING.size() >= policy[2]);
		if (gate592.probe == 3) gate592 = gate592.observe(SELECTING.add(player.getUniqueId()));
		if (gate592.accept()) return;
		try {
			if (policy[0] != 0) {
				if (!bPlayer.canBend(this)) return;
			} else if (!bPlayer.canBendIgnoreCooldowns(this)) return;
			for (var shot : java.util.List.copyOf(getAbilities(player, EarthBlast.class))) {
				switch (BloodRules.deflection_existing(shot.isRemoved(), shot.isProgressing,
						policy[1] != 0, shot.direct, shot.redirecting)) {
					case 1 -> { return; }
					case 2 -> shot.remove();
				}
			}
			var gate593 = BloodGate.EarthBlast_EarthBlast_gate2.observe(policy[1] != 0);
			if (gate593.probe == 2) gate593 = gate593.observe(deflectIncoming());
			if (gate593.accept()) {
				DynamicSources.forget(player);
				return;
			}
			boolean prepared = switch (opening & 15) {
				case BloodRules.BOULDER_OP_FOLLOW -> prepare(followUp());
				case BloodRules.BOULDER_OP_MARK -> markSource();
				default -> throw new IllegalStateException("Unknown EarthBlast source request");
			};
			if (!prepared) return;
			start(((opening >>> 4) & 15) == BloodRules.BOULDER_OP_LEGACY_START);
			var release = BloodGate.EarthBlast_after_start.observe(managed);
			if (release.probe == 2) release = release.observe(isStarted());
			if (release.probe == 3) release = release.observe(isRemoved());
			if (release.accept()) switch (opening >>> 8) {
				case BloodRules.BOULDER_OP_EXTRACT -> extractSource();
				case BloodRules.BOULDER_OP_FIRE -> fireMark();
				case BloodRules.BOULDER_OP_FOCUS -> SourceFocus.earth(player, sourceBlock, appearance);
				default -> throw new IllegalStateException("Unknown EarthBlast activation");
			}
			this.time = System.currentTimeMillis();
		} finally {
			SELECTING.remove(player.getUniqueId());
		}
	}

	private boolean mayHit(LivingEntity target) {
		var gate594 = BloodGate.EarthBlast_mayHit_gate1.observe(target.isValid());
		if (gate594.probe == 2) gate594 = gate594.observe(target.isDead());
		if (gate594.probe == 3) gate594 = gate594.observe(target.getWorld() != player.getWorld());
		if (gate594.probe == 4) gate594 = gate594.observe(target.hasMetadata("BendingImmunity"));
		if (gate594.probe == 5) gate594 = gate594.observe(target.isInvulnerable());
		if (gate594.probe == 6) gate594 = gate594.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
		if (gate594.accept()) return false;
		boolean owner = target.equals(player);
		Player other = !owner && target instanceof Player p ? p : null;
		boolean online = other != null && other.isOnline();
		var decision377 = BloodGate.EarthBlast_mayHit_decision1.observe(online);
		if (decision377.probe == 2) decision377 = decision377.observe(player.getWorld().getPVP());
		boolean pvp = decision377.accept();
		var decision378 = BloodGate.EarthBlast_mayHit_decision2.observe(pvp);
		if (decision378.probe == 2) decision378 = decision378.observe(player.canSee(other));
		boolean visible = decision378.accept();
		var decision379 = BloodGate.EarthBlast_mayHit_decision3.observe(visible);
		if (decision379.probe == 2) decision379 = decision379.observe(other.getGameMode() == org.bukkit.GameMode.CREATIVE);
		if (decision379.probe == 3) decision379 = decision379.observe(other.getGameMode() == org.bukkit.GameMode.SPECTATOR);
		if (decision379.probe == 4) decision379 = decision379.observe(Commands.invincible.contains(other.getName()));
		boolean exempt = decision379.accept();
		return switch (BloodRules.boulder_victim(owner, canHitSelf, other != null, online, pvp, visible, exempt)) {
			case 1 -> true;
			case 2 -> !BendingBoardManager.isTeammate(player, target);
			default -> false;
		};
	}

	private boolean canTake(EarthBlast shot, Location eye, double limit) {
		int gates = BloodRules.intercept_eligible(shot.isProgressing, shot.direct, shot.isSettingUp,
				shot.isProgressing && shot.direct && !shot.isSettingUp && shot.holdsHead(),
				shot.isRemoved(), player.equals(shot.player),
				shot.location != null && shot.location.getWorld() == eye.getWorld(), shot.sourceType != null);
		if (gates == 0) return false;
		for (; gates != 0; gates >>>= 4) {
			boolean allowed = switch (gates & 15) {
				case BloodRules.INTERCEPT_OP_LAVA -> !isLava(shot.sourceType);
				case BloodRules.INTERCEPT_OP_METAL -> !isMetal(shot.sourceType) || bPlayer.canMetalbend();
				case BloodRules.INTERCEPT_OP_SAND -> !isSand(shot.sourceType) || bPlayer.canSandbend();
				default -> throw new IllegalStateException("Unknown intercept permission");
			};
			if (!allowed) return false;
		}
		double[] ray = new double[7];
		double distance = BloodRules.deflection_ray(eye.getX(), eye.getY(), eye.getZ(),
				shot.location.getX(), shot.location.getY(), shot.location.getZ(), ray);
		Vector look = eye.getDirection();
		var decision380 = BloodGate.EarthBlast_canTake_decision1.observe(BloodRules.rock_deflect(ray[0], ray[1], ray[2], look.getX(), look.getY(), look.getZ(), distance, limit, deflectRange));
		if (decision380.probe == 2) decision380 = decision380.observe(mayHit(shot.player));
		if (decision380.probe == 3) decision380 = decision380.observe(GeneralMethods.isRegionProtectedFromBuild(this, shot.location));
		if (decision380.probe == 4) decision380 = decision380.observe(GeneralMethods.isRegionProtectedFromBuild(shot, shot.location));
		if (decision380.accept()) return false;
		double[] path = new double[128 * 3];
		for (long step = 0;;) {
			int end = com.projectsevenhavens.util.BloodRules.lands_sweep(3, eye.getX(), eye.getY(), eye.getZ(),
					ray[0], ray[1], ray[2], step, path);
			if (end < 0) return false;
			for (int p = 0; p < end; p += 3) {
				Location sample = eye.clone();
				sample.setX(path[p]);
				sample.setY(path[p+1]);
				sample.setZ(path[p+2]);
				if (!EarthAim.loaded(sample)) return false;
			}
			if (end < path.length) break;
			step += end / 3;
		}
		var obstruction = eye.getWorld().rayTraceBlocks(eye, new Vector(ray[4], ray[5], ray[6]), ray[3],
				org.bukkit.FluidCollisionMode.NEVER, true);
		int cases = BloodRules.intercept_sight(shot.isRemoved(), obstruction != null, shot.direct, shot.managed);
		for (; cases != 0; cases >>>= 4) {
			boolean open = switch (cases & 15) {
				case BloodRules.INTERCEPT_OP_CLEAR -> true;
				case BloodRules.INTERCEPT_OP_LEASED -> shot.holdsHead()
						&& shot.head().getBlock().equals(obstruction.getHitBlock());
				case BloodRules.INTERCEPT_OP_LEGACY -> shot.ownsLegacyCell()
						&& shot.sourceBlock.equals(obstruction.getHitBlock());
				default -> throw new IllegalStateException("Unknown intercept obstruction");
			};
			if (open) return true;
		}
		return false;
	}

	private boolean deflectIncoming() {
		if (bPlayer.isOnCooldown(this)) return false;
		double limit = BloodRules.boulder_search(selectRange, deflectRange);
		if (limit < 0) return false;
		Location eye = GeneralMethods.getBendingEye(player);
		EarthBlast nearest = null;
		double nearestDistance = limit;
		for (EarthBlast shot : getAbilities(EarthBlast.class)) {
			var gate595 = BloodGate.EarthBlast_deflectIncoming_gate1.observe(shot.redirecting);
			if (gate595.probe == 2) gate595 = gate595.observe(canTake(shot, eye, nearestDistance));
			if (gate595.accept()) continue;
			nearest = shot;
			nearestDistance = eye.distanceSquared(shot.location);
		}
		if (nearest == null) return false;
		final Player sender = nearest.player;
		int actions = BloodRules.deflection_transfer(nearest.managed);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.DEFLECTION_OP_PAY -> {
					if (!Stamina.spend(this, false)) return true;
				}
				case BloodRules.DEFLECTION_OP_REASSIGN -> nearest.setPlayer(player);
				case BloodRules.DEFLECTION_OP_STEER -> nearest.redirect(player, nearest.getTargetLocation());
				case BloodRules.DEFLECTION_OP_COPY -> {
					managed = true;
					direct = nearest.direct;
					stone = nearest.stone;
					sourceType = nearest.sourceType;
					sourceBlock = nearest.sourceBlock;
					appearance = nearest.appearance;
					location = nearest.location.clone();
					applyPower(isMetal(sourceType), false);
					isProgressing = true;
					isSettingUp = false;
				}
				case BloodRules.DEFLECTION_OP_TARGET -> {
					destination = getTargetLocation(nearest, false);
					if (destination == null) return true;
				}
				case BloodRules.DEFLECTION_OP_HANDOFF -> {
					if (!acquireHead(nearest, sender, limit)) return true;
				}
				case BloodRules.DEFLECTION_OP_ANNOUNCE -> {
					if (isRemoved()) return true;
					launchSound();
					com.projectsevenhavens.util.ChatUtil.castStarted(this);
				}
				case BloodRules.DEFLECTION_OP_COOLDOWN -> bPlayer.addCooldown(this);
				default -> throw new IllegalStateException("Unknown EarthBlast transfer");
			}
		}
		return true;
	}

	// A handled but unsuccessful transfer still consumes the deflection gesture.
	private boolean acquireHead(EarthBlast nearest, Player sender, double limit) {
		// Neither projectile can be taken from a nested cast during start or protection callbacks.
		redirecting = nearest.redirecting = true;
		try {
			start(false);
			var decision381 = BloodGate.EarthBlast_acquireHead_decision1.observe(isStarted());
			if (decision381.probe == 2) decision381 = decision381.observe(isRemoved());
			if (decision381.probe == 3) decision381 = decision381.observe(bPlayer.canBend(this));
			if (decision381.probe == 4) decision381 = decision381.observe(nearest.player == sender);
			if (decision381.probe == 5) decision381 = decision381.observe(canTake(nearest, GeneralMethods.getBendingEye(player), limit));
			if (decision381.probe == 6) decision381 = decision381.observe(location.equals(nearest.location));
			if (decision381.probe == 7) decision381 = decision381.observe(isRemoved());
			boolean valid = decision381.accept();
			var decision382 = BloodGate.EarthBlast_acquireHead_decision2.observe(valid);
			if (decision382.probe == 2) decision382 = decision382.observe(Stamina.spend(this, false));
			boolean paid = decision382.accept();
			var decision383 = BloodGate.EarthBlast_acquireHead_decision3.observe(paid);
			if (decision383.probe == 2) decision383 = decision383.observe(direct);
			if (decision383.probe == 3) decision383 = decision383.observe(nearest.holdsHead());
			boolean held = decision383.accept();
			switch (BloodRules.boulder_handoff(valid, paid, isStarted(), isRemoved(), direct, held)) {
				case 1 -> { remove(); return false; }
				case 2 -> {
					display = nearest.display;
					nearest.display = null;
				}
				case 3 -> {
					flight.add(nearest.flight.removeLast().setAbility(this));
					lastFrame = nearest.lastFrame;
					waterCadence = nearest.waterCadence;
				}
				default -> { return false; }
			}
			nearest.remove();
		} finally {
			redirecting = nearest.redirecting = false;
		}
		return true;
	}

	private void applyPower(boolean metal, boolean selecting) {
		boolean lava = sourceType == Material.LAVA;
		double factor = metal
				? getConfig().getDouble("Abilities.Earth.EarthBlast.MetalDamageMultiplier", BloodTuning.Read_Earth_EarthBlast_MetalDamageMultiplier)
				: selecting && lava
				? getConfig().getDouble("Abilities.Earth.EarthBlast.LavaDamageMultiplier", BloodTuning.Read_Earth_EarthBlast_LavaDamageMultiplier)
				: 1;
		damage = BloodRules.deflection_power(damage, metal, lava, selecting, factor);
	}

	private void focusBlock() {
		if (DensityShift.isPassiveSand(this.sourceBlock)) {
			DensityShift.revertSand(this.sourceBlock);
		}
		Material current = sourceBlock.getType();
		// The focus marker replaces metal with stone, so resolve power on the original cell.
		this.damage = applyMetalPowerFactor(this.damage, this.sourceBlock);
		switch (BloodRules.deflection_focus(current == Material.SAND, current == Material.RED_SAND, current == Material.STONE)) {
			case 1 -> {
				sourceType = Material.SAND;
				sourceBlock.setType(Material.SANDSTONE);
			}
			case 2 -> {
				sourceType = Material.RED_SAND;
				sourceBlock.setType(Material.RED_SANDSTONE);
			}
			case 3 -> {
				sourceBlock.setType(Material.COBBLESTONE);
				sourceType = Material.STONE;
			}
			default -> {
				sourceType = current;
				sourceBlock.setType(Material.STONE);
			}
		}

		this.location = this.sourceBlock.getLocation();
	}

	private Location getTargetLocation() {
		return getTargetLocation(null, false);
	}

	private Location getTargetLocation(EarthBlast donor, boolean release) {
		int actions = BloodRules.intercept_aim(direct, managed, release);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.INTERCEPT_OP_DIRECT -> {
					return directTarget(donor == null ? null : donor.head());
				}
				case BloodRules.INTERCEPT_OP_HAND -> {
					double[] options = new double[3];
					Location origin = location.clone();
					Vector aim = GeneralMethods.getBendingEye(player).getDirection();
					BloodRules.boulder_target(false, range, aim.getX(), aim.getY(), aim.getZ(), options);
					return origin.add(options[0], options[1], options[2]);
				}
				case BloodRules.INTERCEPT_OP_BODY -> {
					Entity target = GeneralMethods.getTargetedEntity(player, range, new ArrayList<Entity>());
					if (target != null) return target.getLocation();
				}
				case BloodRules.INTERCEPT_OP_EYES -> {
					Entity target = GeneralMethods.getTargetedEntity(player, range, new ArrayList<Entity>());
					if (target != null) return ((LivingEntity) target).getEyeLocation();
				}
				case BloodRules.INTERCEPT_OP_TERRAIN -> { return terrainTarget(); }
				default -> throw new IllegalStateException("Unknown EarthBlast aim");
			}
		}
		throw new IllegalStateException("Missing EarthBlast aim");
	}

	private Location terrainTarget() {
		// Both accessors return copies. Take one snapshot of each per legacy aim.
		final Material[] transparent = getTransparentMaterials();
		final var earth = getEarthbendableBlocks();
		final Material[] trans = java.util.Arrays.copyOf(transparent, transparent.length + earth.size());
		int i = transparent.length;
		for (String name : earth) {
			try {
				trans[i] = Material.valueOf(name);
				i++;
			} catch (final IllegalArgumentException ignored) {
				// A configured material may be unavailable on this server.
			}
		}
		return GeneralMethods.getTargetedLocation(this.player, this.range, true, trans);
	}

	private boolean markSource() {
		var decision384 = BloodGate.EarthBlast_markSource_decision1.observe(direct);
		if (decision384.probe == 2) decision384 = decision384.observe(DynamicSources.armed(player, getName()));
		boolean armed = decision384.accept();
		Block hit = armed ? BlockSource.aimed(player, selectRange) : null;
		int choice = BloodRules.boulder_mark_source(armed, hit != null, hit != null && ownHead(TempBlock.get(hit)));
		if (choice == 1) {
			automaticMark = new DynamicSources.FollowUp();
			return prepare(followUp());
		}
		DynamicSources.forget(player);
		return choice == 2 ? prepare(BlockSource.earthGround(player, hit, selectRange)) : prepare();
	}

	public boolean prepare() {
		// An explicit mark must come from this gesture, not a punch ray left by another move.
		return prepare(managed ? EarthAim.target(player, selectRange)
				: BlockSource.getEarthSourceBlock(this.player, this.selectRange, ClickType.SHIFT_DOWN));
	}

	private boolean prepare(Block block) {
		var gate596 = BloodGate.EarthBlast_prepare_gate1.observe(block == null);
		if (gate596.probe == 2) gate596 = gate596.observe(isEarthbendable(block));
		if (gate596.accept()) return false;
		int gates = BloodRules.deflection_selection(direct, managed);
		for (; gates != 0; gates >>>= 4) {
			boolean valid = switch (gates & 15) {
				case BloodRules.DEFLECTION_OP_DRY -> !isWater(block.getBlockData());
				case BloodRules.DEFLECTION_OP_SOLID -> !block.isLiquid();
				case BloodRules.DEFLECTION_OP_LAVA -> !block.isLiquid() || isLavabendable(block);
				case BloodRules.DEFLECTION_OP_PATCH -> !TempBlock.isTempBlock(block) || DensityShift.isPassiveSand(block)
						|| EarthPatch.canSelect(player, getName(), block);
				case BloodRules.DEFLECTION_OP_LEGACY_LAYER -> !TempBlock.isTempBlock(block) || DensityShift.isPassiveSand(block)
						|| EarthAbility.isBendableEarthTempBlock(block);
				default -> throw new IllegalStateException("Unknown EarthBlast source permission");
			};
			if (!valid) return false;
		}

		boolean selectedABlockInUse = false;
		for (final EarthBlast blast : getAbilities(this.player, EarthBlast.class)) {
			if (!blast.isProgressing) {
				blast.remove();
			} else if (blast.ownsSource(block)) {
				selectedABlockInUse = true;
			}
		}

		var decision385 = BloodGate.EarthBlast_prepare_decision1.observe(selectedABlockInUse);
		if (decision385.probe == 2) decision385 = decision385.observe(getMovedEarth().containsKey(block));
		if (decision385.probe == 3) decision385 = decision385.observe(RaiseEarth.blockInAllAffectedBlocks(block));
		if (decision385.probe == 4) decision385 = decision385.observe(Collapse.blockInAllAffectedBlocks(block));
		boolean moving = decision385.accept();
		var distanceCheck = BloodGate.EarthBlast_needs_distance.observe(selectedABlockInUse);
		if (distanceCheck.probe == 2) distanceCheck = distanceCheck.observe(moving);
		if (distanceCheck.probe == 3) distanceCheck = distanceCheck.observe(managed);
		double distance = distanceCheck.accept()
				? block.getLocation().distanceSquared(player.getLocation()) : 0;
		if (!BloodRules.boulder_source(selectedABlockInUse, moving, managed, distance, selectRange)) return false;

		var gate597 = BloodGate.EarthBlast_prepare_gate2.observe(block.getState() instanceof org.bukkit.block.TileState);
		if (gate597.probe == 2) gate597 = gate597.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
		if (gate597.accept()) return false;
		selectedCover = EarthLayers.snowOver(this, block);
		if (selectedCover == null) return false;
		this.sourceBlock = block;
		appearance = block.getBlockData();
		if (managed) {
			selectedLayer = TempBlock.get(block);
			sourceType = block.getType();
			location = block.getLocation().add(.5, .5, .5);
			applyPower(isMetalbendable(sourceType), true);
		} else {
			if (TempBlock.isTempBlock(block)) return false;
			focusBlock();
			legacyCell = block.getBlockData();
		}
		return true;
	}

	private boolean markIntact() {
		var decision386 = BloodGate.EarthBlast_markIntact_decision1.observe(isRemoved());
		if (decision386.probe == 2) decision386 = decision386.observe(sourceBlock != null);
		if (decision386.probe == 3) decision386 = decision386.observe(loadedHoverCell(sourceBlock.getLocation()));
		if (decision386.probe == 4) decision386 = decision386.observe(player.getWorld() == sourceBlock.getWorld());
		if (decision386.probe == 5) decision386 = decision386.observe(castSlot == bPlayer.getCurrentSlot() + 1);
		if (decision386.probe == 6) decision386 = decision386.observe(getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()));
		if (decision386.probe == 7) decision386 = decision386.observe(BloodRules.deflection_range(location.distanceSquared(player.getEyeLocation()), selectRange));
		if (decision386.probe == 8) decision386 = decision386.observe(selectedLayer == TempBlock.get(sourceBlock));
		if (decision386.probe == 9) decision386 = decision386.observe(appearance.equals(sourceBlock.getBlockData()));
		if (decision386.probe == 10) decision386 = decision386.observe(selectedCover.matches(this));
		if (decision386.probe == 11) decision386 = decision386.observe(isEarthbendable(sourceBlock));
		if (decision386.probe == 12) decision386 = decision386.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
		if (decision386.probe == 13) decision386 = decision386.observe(isRemoved());
		return decision386.accept();
	}

	private Location lift(Block block, EarthLayers.SnowCover cover, Location aim) {
		Block snow = cover.before() == null ? null : cover.cell();
		Location exit = SourceExit.lift(this, block, snow, aim, BLOCK_RADIUS, BLOCK_RADIUS);
		if (exit == null) return null;
		// Check the actual cells before payment, including soft cover, claims and passable builds.
		Location center = block.getLocation().add(.5,.5,.5);
		double[] firstStep = new double[3];
		BloodRules.deflection_first(center.getX(), center.getY(), center.getZ(),
				exit.getX(), exit.getY(), exit.getZ(), firstStep);
		Block first = center.add(firstStep[0], firstStep[1], firstStep[2]).getBlock();
		var gate598 = BloodGate.EarthBlast_lift_gate1.observe(first.equals(snow));
		if (gate598.probe == 2) gate598 = gate598.observe(canOccupy(first));
		if (gate598.accept()) return null;
		Block last = exit.getBlock();
		var gate599 = BloodGate.EarthBlast_lift_gate2.observe(first.equals(last));
		if (gate599.probe == 2) gate599 = gate599.observe(canOccupy(last));
		if (gate599.accept()) return null;
		return last.getLocation().add(.5,.5,.5);
	}

	private Block followUp() {
		Location aim = getTargetLocation();
		return DynamicSources.next(this, selectRange, block -> {
			if (!EarthPatch.canSelect(player, getName(), block)) return false;
			var cover = EarthLayers.snowOver(this, block);
			var decision387 = BloodGate.EarthBlast_followUp_decision1.observe(cover != null);
			if (decision387.probe == 2) decision387 = decision387.observe(lift(block, cover, aim) != null);
			return decision387.accept();
		});
	}

	private Press press() {
		return PRESSES[BloodRules.boulder_press(direct, managed, ready, isProgressing, redirecting, isStarted(), automaticMark != null)];
	}

	private void fireMark() { fireMark(press()); }

	private void fireMark(Press press) {
		int gates = BloodRules.intercept_mark(press == Press.IGNORE, press == Press.AUTO);
		if (gates == 0) return;
		for (; gates != 0; gates >>>= 4) {
			switch (gates & 15) {
				case BloodRules.INTERCEPT_OP_VALIDATE -> { if (!automaticMark.valid(this)) { remove(); return; } }
				case BloodRules.INTERCEPT_OP_PRESS -> { if (!automaticMark.press(this)) return; }
				case BloodRules.INTERCEPT_OP_COOLDOWN -> { if (bPlayer.isOnCooldown(this)) return; }
				default -> throw new IllegalStateException("Unknown EarthBlast mark gate");
			}
		}
		redirecting = true;
		try {
			int launch = BloodRules.boulder_launch(0, markIntact() && bPlayer.canBend(this), range);
			while (launch != 3) {
				switch (launch) {
					case 1 -> {
						destination = getTargetLocation();
						firstDestination = lift(sourceBlock, selectedCover, destination);
						boolean intact = firstDestination != null && markIntact();
						launch = BloodRules.boulder_launch(1, intact,
								intact ? destination.distanceSquared(firstDestination) : 0);
					}
					case 2 -> {
						if (!DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), sourceBlock, selectRange)) {
							remove();
							return;
						}
						extractSource();
						launch = BloodRules.boulder_launch(2, !isRemoved() && borrowed != null
								&& borrowed.isExposed() && coverHeld(), 0);
					}
					default -> { remove(); return; }
				}
			}
			isProgressing = true;
			isSettingUp = true;
			DynamicSources.remember(this, sourceBlock, sourceType);
			launchSound();
		} finally {
			redirecting = false;
		}
	}

	private boolean extractionReady() {
		org.bukkit.block.data.BlockData underSand = null;
		long plan = BloodRules.starpush_extract(false);
		while (plan != 0) {
			int op = (int) (plan & 15);
			plan >>>= 4;
			switch (op) {
				case 1 -> { if (sourceBlock.getWorld() != player.getWorld()) return false; }
				case 2 -> { if (!loadedHoverCell(sourceBlock.getLocation())) return false; }
				case 3 -> { if (!sourceBlock.getBlockData().equals(appearance)) return false; }
				case 4 -> { if (!isEarthbendable(sourceBlock)) return false; }
				case 5 -> { if (castSlot != bPlayer.getCurrentSlot() + 1) return false; }
				case 6 -> { if (!bPlayer.canBend(this)) return false; }
				case 7 -> { if (GeneralMethods.isRegionProtectedFromBuild(this, location)) return false; }
				case 8 -> { if (TempBlock.get(sourceBlock) != selectedLayer) return false; }
				case 9 -> { if (isRemoved()) return false; }
				case 10 -> { if (!sourceBlock.getBlockData().equals(underSand)) return false; }
				case 11 -> { if (sourceBlock.isLiquid()) return false; }
				case 12 -> { if (sourceBlock.getState() instanceof org.bukkit.block.TileState) return false; }
				case 13 -> {
					sourceType = sourceBlock.getType();
					appearance = sourceBlock.getBlockData();
					applyPower(isMetalbendable(sourceType), false);
				}
				case 14 -> {
					if (!DensityShift.isPassiveSand(sourceBlock)) return true;
					underSand = selectedLayer.getState().getBlockData();
					DensityShift.revertSand(sourceBlock);
					selectedLayer = null;
					plan = BloodRules.starpush_extract(true);
				}
				default -> { return false; }
			}
		}
		return true;
	}

	private boolean takeCover() {
		var policy = BloodGate.EarthBlast_takeCover;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> TempBlock.get(sourceBlock) == selectedLayer;
		        case 2 -> selectedLayer == null;
		        case 3 -> EarthPatch.canSelect(player, getName(), sourceBlock);
		        case 4 -> selectedCover.matches(this);
		        case 5 -> appearance.equals(sourceBlock.getBlockData());
		        case 6 -> isRemoved();
		        case 7 -> selectedCover.borrow(this, snowLayers);
		        case 8 -> loadedHoverCell(sourceBlock.getLocation());
		        case 9 -> GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation());
		        case 10 -> TempBlock.get(sourceBlock) == selectedLayer;
		        case 11 -> appearance.equals(sourceBlock.getBlockData());
		        case 12 -> isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void extractSource() {
		Lease action = LEASES[BloodRules.boulder_lease(0, extractionReady(), direct, false)];
		extract: while (true) {
			switch (action) {
				case ABORT -> { remove(); return; }
				case ROLLBACK, RETIRE -> {
					if (action == Lease.ROLLBACK) EarthLayers.rollback(snowLayers);
					else EarthLayers.retire(borrowed);
					if (!isRemoved()) remove();
					return;
				}
				case COVER -> action = LEASES[BloodRules.boulder_lease(1, takeCover(), direct, false)];
				case BORROW -> {
					selectedLayer = null;
					borrowed = new TempBlock(sourceBlock, Material.AIR.createBlockData(), this);
					action = LEASES[BloodRules.boulder_lease(2, !isRemoved() && borrowed.isExposed(), direct, false)];
				}
				case VALIDATE -> action = LEASES[BloodRules.boulder_lease(3,
						bPlayer.canBend(this) && borrowed.isExposed() && coverHeld() && !isRemoved(), direct, false)];
				case PAY -> {
					var decision388 = BloodGate.EarthBlast_extractSource_decision1.observe(Stamina.spend(this, false));
					if (decision388.probe == 2) decision388 = decision388.observe(isRemoved());
					boolean paid = decision388.accept();
					action = LEASES[BloodRules.boulder_lease(4, paid, direct,
							paid && !direct && getConfig().getBoolean("Abilities.Earth.EarthBlast.BlockDisplays", BloodTuning.Read_Earth_EarthBlast_BlockDisplays))];
				}
				case STONE, DISPLAY, PARTICLES -> { break extract; }
			}
		}
		if (action == Lease.STONE) {
			stone = stoneData();
		} else if (action == Lease.DISPLAY) {
			display = DisplaySpawn.pending(location.clone().subtract(DISPLAY_RADIUS, DISPLAY_RADIUS, DISPLAY_RADIUS));
			var gate600 = BloodGate.EarthBlast_extractSource_gate1.observe(isRemoved());
			if (gate600.probe == 2) gate600 = gate600.observe(display.isValid());
			if (gate600.accept()) { display.remove(); remove(); return; }
			display.setPersistent(false);
			display.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
			display.setTeleportDuration(DisplayMotion.TICKS);
			display.setBlock(sourceType == Material.LAVA ? Material.MAGMA_BLOCK.createBlockData() : appearance);
			var transform = display.getTransformation();
			transform.getScale().set((float) (2 * DISPLAY_RADIUS));
			display.setTransformation(transform);
		}
		if (direct) SourceFocus.release(player, sourceBlock);
		else SourceFocus.earth(player, sourceBlock, appearance);
		com.projectsevenhavens.util.ChatUtil.castStarted(this);
		bPlayer.addCooldown(this);
	}

	private void launchSound() {
		var sound = isMetal(sourceType) ? org.bukkit.Sound.BLOCK_ANVIL_HIT
				: isLava(sourceType) ? org.bukkit.Sound.ITEM_BUCKET_EMPTY_LAVA : org.bukkit.Sound.BLOCK_STONE_BREAK;
		location.getWorld().playSound(location, sound, .55F, 1F);
	}

	/** The moving cell is distinct from the hole kept at the original source. */
	private TempBlock head() {
		return flight.isEmpty() ? null : flight.getLast();
	}

	private boolean holdsHead() {
		TempBlock cell = head();
		var decision389 = BloodGate.EarthBlast_holdsHead_decision1.observe(cell != null);
		if (decision389.probe == 2) decision389 = decision389.observe(cell.getAbility().orElse(null) == this);
		if (decision389.probe == 3) decision389 = decision389.observe(cell.isExposed());
		if (decision389.probe == 4) decision389 = decision389.observe(cell.getBlock().equals(location.getBlock()));
		return decision389.accept();
	}

	private boolean ownHead(TempBlock layer) {
		return layer != null && layer.getAbility().orElse(null) instanceof EarthBlast shot
				&& shot.player == player && !shot.isRemoved() && shot.head() == layer;
	}

	private Location directTarget(TempBlock intercepted) {
		double[] options = new double[3];
		double reach = BloodRules.intercept_direct(range, options);
		return BlockSource.projectileAim(player, reach, options[0],
				target -> target != player && mayHit(target), layer -> layer == intercepted || ownHead(layer));
	}

	// A full cube in flight, even when the selected block was a slab or stair.
	// Keep the true source data for restoration and the original element for impacts.
	private org.bukkit.block.data.BlockData stoneData() {
		int model = BloodRules.blast_material(sourceType == Material.LAVA,
				appearance instanceof org.bukkit.block.data.type.Slab, sourceType.isOccluding(),
				isMetal(sourceType), isSand(sourceType));
		return switch (model) {
			case 1 -> Material.MAGMA_BLOCK.createBlockData();
			case 2 -> {
				var full = (org.bukkit.block.data.type.Slab) appearance.clone();
				full.setWaterlogged(false);
				full.setType(org.bukkit.block.data.type.Slab.Type.DOUBLE);
				yield full;
			}
			case 3 -> appearance;
			case 4 -> Material.IRON_BLOCK.createBlockData();
			case 5 -> Material.SANDSTONE.createBlockData();
			default -> Material.STONE.createBlockData();
		};
	}

	private boolean canOccupy(Block cell) {
		if (!EarthColumnGuard.canReadDryCell(this, cell)) return false;
		TempBlock prior = TempBlock.get(cell);
		if (prior != null) {
			var decision390 = BloodGate.EarthBlast_canOccupy_decision1.observe(prior == borrowed);
			if (decision390.probe == 2) decision390 = decision390.observe(snowLayers.contains(prior));
			if (decision390.probe == 3) decision390 = decision390.observe(prior.isExposed());
			if (decision390.probe == 4) decision390 = decision390.observe(cell.getType().isAir());
			return decision390.accept();
		}
		var decision391 = BloodGate.EarthBlast_canOccupy_decision2.observe(EarthColumnGuard.unclaimed(cell));
		if (decision391.probe == 2) decision391 = decision391.observe(cell.getType().isAir());
		if (decision391.probe == 3) decision391 = decision391.observe(BlockSource.groundCover(cell.getType()));
		if (decision391.probe == 4) decision391 = decision391.observe(cell.isPassable());
		return decision391.accept();
	}

	private boolean advanceStone(Block next) {
		boolean present = head() != null;
		var decision392 = BloodGate.EarthBlast_advanceStone_decision1.observe(present);
		if (decision392.probe == 2) decision392 = decision392.observe(holdsHead());
		boolean held = decision392.accept();
		switch (BloodRules.boulder_cell(present, held, held && head().getBlock().equals(next))) {
			case 0 -> { return false; }
			case 1 -> { return true; }
			case 3 -> EarthLayers.rollback(flight);
		}
		var gate601 = BloodGate.EarthBlast_advanceStone_gate1.observe(canOccupy(next));
		if (gate601.probe == 2) gate601 = gate601.observe(EarthLayers.place(this, next, stone, flight));
		if (gate601.accept()) return false;
		head().setBendableSource(false).setCanSuffocate(false).surface(elementAt(next.getLocation()), null);
		return true;
	}

	private boolean hitManaged(Location end, Vector direction) {
		double[] effects = new double[4];
		var contacts = switch (BloodRules.intercept_body(direct, collisionRadius, DISPLAY_RADIUS, effects)) {
			case BloodRules.INTERCEPT_OP_GRID -> ProjectileContact.inBlock(this, end.getBlock(), effects[0]);
			case BloodRules.INTERCEPT_OP_SEGMENT -> ProjectileContact.between(this, location, end, effects[0]);
			default -> throw new IllegalStateException("Unknown EarthBlast body shape");
		};
		for (Entity entity : contacts) {
			if (isRemoved()) return true;
			if (!(entity instanceof LivingEntity victim)) continue;
			var liveBranch290 = BloodGate.EarthBlast_hitManaged_branch1.observe(mayHit(victim));
			if (liveBranch290.probe == 2) liveBranch290 = liveBranch290.observe(isRemoved());
			if (liveBranch290.accept()) continue;
			final Player attacker = player;
			final Location struckAt = victim.getLocation();
			double before = victim.getHealth() + victim.getAbsorptionAmount();
			final boolean confirmed = DamageHandler.damageEntityConfirmed(victim, damage, this);
			double[] impulse = new double[3];
			boolean push = BloodRules.boulder_impact(confirmed, before, victim.getHealth(), victim.getAbsorptionAmount(),
					direction.getX(), direction.getY(), direction.getZ(), pushFactor, impulse);
			if (push) deliverImpulse(attacker, victim, struckAt, new Vector(impulse[0], impulse[1], impulse[2]));
			int actions = BloodRules.intercept_after_hit(sourceType == Material.LAVA, push, isRemoved());
			for (; actions != 0; actions >>>= 4) {
				switch (actions & 15) {
					case BloodRules.INTERCEPT_OP_IGNITE -> {
						var effectGate97 = BloodGate.EarthBlast_hitManaged_effect1.observe(mayHit(victim));
						if (effectGate97.probe == 2) effectGate97 = effectGate97.observe(isRemoved());
						if (effectGate97.accept())
							victim.setFireTicks(BloodRules.boulder_burn(victim.getFireTicks(),
									getConfig().getInt("Abilities.Earth.EarthBlast.LavaBurnTicks", BloodTuning.Read_Earth_EarthBlast_LavaBurnTicks)));
					}
					case BloodRules.INTERCEPT_OP_BURST -> end.getWorld().spawnParticle(org.bukkit.Particle.BLOCK,
							direct ? end.getBlock().getLocation().add(effects[3], effects[3], effects[3]) : end,
							(int) effects[1], effects[2], effects[2], effects[2], 0, appearance);
					case BloodRules.INTERCEPT_OP_RETIRE -> remove();
					default -> throw new IllegalStateException("Unknown EarthBlast hit response");
				}
			}
			return true;
		}
		return isRemoved();
	}

	// Header, distances, then XYZ/vertical offsets for the endpoint and 40 samples.
	private final double[] blastPlan = new double[47 + 4 * 41];
	private final double[] presentation = new double[3];

	private Location plannedPoint(int index, boolean vertical) {
		int p = 47 + index * 4;
		return vertical ? location.clone().add(0, blastPlan[p + 3], 0)
				: location.clone().add(blastPlan[p], blastPlan[p + 1], blastPlan[p + 2]);
	}

	private void managedProgress() {
		var gate602 = BloodGate.EarthBlast_managedProgress_gate1.observe(location == null);
		if (gate602.probe == 2) gate602 = gate602.observe(player.getWorld().equals(location.getWorld()));
		if (gate602.probe == 3) gate602 = gate602.observe(loadedHoverCell(location));
		if (gate602.probe == 4) gate602 = gate602.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate602.accept()) { remove(); return; }
		int held = isProgressing ? castSlot : bPlayer.getCurrentSlot() + 1;
		Stage stage = STAGES[BloodRules.boulder_stage(direct, isProgressing, castSlot, held,
				!isProgressing && held == castSlot && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()), head() != null)];
		switch (stage) {
			case REMOVE -> { remove(); return; }
			case MARK -> {
				boolean intact = markIntact();
				var decision393 = BloodGate.EarthBlast_managedProgress_decision1.observe(intact);
				if (decision393.probe == 2) decision393 = decision393.observe(automaticMark == null);
				if (decision393.probe == 3) decision393 = decision393.observe(automaticMark.valid(this));
				boolean valid = decision393.accept();
				var decision394 = BloodGate.EarthBlast_managedProgress_decision2.observe(valid);
				if (decision394.probe == 2) decision394 = decision394.observe(automaticMark != null);
				if (decision394.probe == 3) decision394 = decision394.observe(automaticMark.due(this));
				boolean due = decision394.accept();
				switch (STAGES[BloodRules.boulder_mark(intact, automaticMark != null, valid, due, getRunningTicks())]) {
					case REMOVE -> remove();
					case FIRE -> fireMark();
					case FOCUS -> SourceFocus.earth(player, sourceBlock, appearance);
					default -> {}
				}
				return;
			}
			case HEAD -> {
				var gate603 = BloodGate.EarthBlast_managedProgress_gate2.observe(holdsHead());
				if (gate603.probe == 2) gate603 = gate603.observe(GeneralMethods.isRegionProtectedFromBuild(this, location));
				if (gate603.probe == 3) gate603 = gate603.observe(AirShield.blocksAttack(this, location));
				if (gate603.probe == 4) gate603 = gate603.observe(isRemoved());
				if (gate603.accept()) { remove(); return; }
				Vector exit = isSettingUp && firstDestination != null
						? GeneralMethods.getDirection(location, firstDestination) : null;
				Vector aim = destination != null && destination.getWorld() == location.getWorld()
						? GeneralMethods.getDirection(location, destination) : null;
				if (!BloodRules.boulder_heading(isSettingUp, exit != null,
						exit == null ? 0 : exit.getX(), exit == null ? 0 : exit.getY(), exit == null ? 0 : exit.getZ(),
						aim != null, aim == null ? 0 : aim.getX(), aim == null ? 0 : aim.getY(),
						aim == null ? 0 : aim.getZ(), blastPlan)) { remove(); return; }
				if (hitManaged(location, new Vector(blastPlan[0], blastPlan[1], blastPlan[2]))) return;
			}
			case FIRST -> {
				if (waterCadence != null) waterCadence.due(getCurrentTick(), 50, WaterPace.ATTACK);
			}
			default -> {}
		}
		if (direct) {
			long tick = getCurrentTick();
			boolean matched = waterCadence != null;
			var decision395 = BloodGate.EarthBlast_managedProgress_decision3.observe(stage == Stage.HEAD);
			if (decision395.probe == 2) decision395 = decision395.observe(matched);
			if (decision395.probe == 3) decision395 = decision395.observe(waterCadence.due(tick, interval, WaterPace.ATTACK));
			boolean due = decision395.accept();
			stage = STAGES[BloodRules.boulder_goal(direct, isSettingUp, isProgressing, stage == Stage.HEAD,
					matched, due, tick, lastFrame, interval)];
			if (stage == Stage.WAIT) return;
			lastFrame = getCurrentTick();
		}
		boolean lifting = stage == Stage.LIFT;
		Location hand = isProgressing ? null : GeneralMethods.pointAhead(player, 1);
		Location goal = switch (stage) {
			case LIFT -> firstDestination;
			case FLIGHT -> destination;
			default -> hand;
		};
		if (goal == null || goal.getWorld() != location.getWorld()) { remove(); return; }
		Vector delta = GeneralMethods.getDirection(location, goal);
		var gate604 = BloodGate.EarthBlast_managedProgress_gate3.observe(isProgressing);
		if (gate604.probe == 2) gate604 = gate604.observe(borrowed == null);
		if (gate604.probe == 3) gate604 = gate604.observe(borrowed.isExposed());
		if (gate604.probe == 4) gate604 = gate604.observe(coverHeld());
		if (gate604.probe == 5) gate604 = gate604.observe(loadedHoverCell(sourceBlock.getLocation()));
		if (gate604.probe == 6) gate604 = gate604.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
		if (gate604.probe == 7) gate604 = gate604.observe(isRemoved());
		if (gate604.accept()) {
			remove();
			return;
		}
		final int samples = BloodRules.boulder_flight(direct, isProgressing, lifting, queued,
				delta.getX(), delta.getY(), delta.getZ(), range, travelled, selectRange,
				speed, collisionRadius, BLOCK_RADIUS, getRunningTicks(), display != null, blastPlan);
		// Hold at the top for one full frame, including when matched to WaterManipulation.
		if (samples == -3) { isSettingUp = false; return; }
		if (samples < 0) {
			ready = true;
			if (blastPlan[0] != 0)
				location.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, location, 5,.15,.15,.15,0,appearance);
			if (samples == -2) throwEarth();
			return;
		}
		ready = false;
		if (samples == 0) { remove(); return; }
		double step = blastPlan[0];
		double width = blastPlan[1];
		Vector direction = new Vector(blastPlan[2], blastPlan[3], blastPlan[4]);
		var decision396 = BloodGate.EarthBlast_managedProgress_decision4.observe(isProgressing);
		if (decision396.probe == 2) decision396 = decision396.observe(location.getBlock().equals(sourceBlock));
		boolean recessed = decision396.accept();
		int probes = BloodRules.deflection_sweep(lifting, width, recessed,
				recessed ? hand.getY() : 0, recessed ? sourceBlock.getY() : 0);
		boolean vertical = false;
		if ((probes & 15) == BloodRules.DEFLECTION_OP_LIP) {
			probes >>>= 4;
			Location above = location.clone().add(0, 1, 0);
			var decision397 = BloodGate.EarthBlast_managedProgress_decision5.observe(loadedHoverCell(above));
			if (decision397.probe == 2) decision397 = decision397.observe(above.getBlock().isPassable());
			if (decision397.probe == 3) decision397 = decision397.observe(above.getBlock().isLiquid());
			vertical = decision397.accept();
			if (vertical) direction.setX(0).setY(blastPlan[5]).setZ(0);
		}
		Location next = plannedPoint(0, vertical);
		Location previous = location;
		double clearance = step;
		TempBlock moving = head();
		// Record only a real obstruction in the existing sweep. Unloaded space also fails projectileClear.
		var ignoreHead = new java.util.function.Predicate<Block>() {
			private Block obstacle;

			@Override public boolean test(Block block) {
				var gate605 = BloodGate.EarthBlast_test_gate1.observe(moving != null);
				if (gate605.probe == 2) gate605 = gate605.observe(moving.getBlock().equals(block));
				if (gate605.accept()) return true;
				obstacle = block;
				return false;
			}
		};
		sweep: for (int i = 1; i <= samples; i++) {
			Location sample = plannedPoint(i, vertical);
			for (int checks = probes; checks != 0; checks >>>= 4) {
				int probe = checks & 15;
				var decision398 = BloodGate.EarthBlast_test_decision1.observe(probe != BloodRules.DEFLECTION_OP_GUARD);
				if (decision398.probe == 2) decision398 = decision398.observe(isProgressing);
				if (decision398.accept()) continue;
				switch (probe) {
					case BloodRules.DEFLECTION_OP_GUARD -> {
						var gate606 = BloodGate.EarthBlast_test_gate2.observe(loadedHoverCell(sample));
						if (gate606.probe == 2) gate606 = gate606.observe(GeneralMethods.isRegionProtectedFromBuild(this, sample));
						if (gate606.accept()) { remove(); return; }
					}
					case BloodRules.DEFLECTION_OP_SHIELD -> {
						if (AirShield.blocksAttack(this, previous, sample)) { remove(); return; }
					}
					case BloodRules.DEFLECTION_OP_SURGE -> {
						if (TeamContact.hitSurge(this, sample)) { remove(); return; }
					}
					case BloodRules.DEFLECTION_OP_WIDTH -> {
						if (!GeneralMethods.projectileClear(location.getWorld(), sample.toVector(), width, ignoreHead)) {
							clearance = blastPlan[5 + i];
							break sweep;
						}
					}
					case BloodRules.DEFLECTION_OP_ELEMENT -> {
						if (reactAt(sample, elementAt(sample), direction)) { remove(); return; }
					}
					default -> throw new IllegalStateException("Unknown EarthBlast probe");
				}
			}
			previous = sample;
		}
		var world = location.getWorld();
		org.bukkit.util.RayTraceResult collision = null;
		switch (BloodRules.intercept_route(clearance, moving != null)) {
			case BloodRules.INTERCEPT_OP_STOP -> { stopAtWall(ignoreHead.obstacle, previous); return; }
			case BloodRules.INTERCEPT_OP_EXCLUDE -> {
				if (!BlockSource.clearAim(location, direction, clearance, layer -> layer == moving)) { remove(); return; }
			}
			case BloodRules.INTERCEPT_OP_RAY -> collision = world.rayTraceBlocks(location, direction, clearance,
					org.bukkit.FluidCollisionMode.NEVER, true);
			default -> throw new IllegalStateException("Unknown EarthBlast ray");
		}
		int contact = BloodRules.intercept_contact(direct, isProgressing, collision != null,
				collision == null ? 0 : collision.getHitPosition().distance(location.toVector()), clearance, step,
				direction.getX(), direction.getY(), direction.getZ(), blastPlan);
		Block cell = null;
		while (contact != 0) {
			int action = contact & 15;
			contact >>>= 4;
			switch (action) {
				case BloodRules.INTERCEPT_OP_SWEEP -> { if (hitManaged(next, direction)) return; }
				case BloodRules.INTERCEPT_OP_SHORT -> {
					Location end = location.clone().add(blastPlan[0], blastPlan[1], blastPlan[2]);
					if (hitManaged(end, direction)) return;
				}
				case BloodRules.INTERCEPT_OP_WALL -> {
					stopAtWall(collision.getHitBlock(), collision.getHitPosition().toLocation(world));
					return;
				}
				case BloodRules.INTERCEPT_OP_STOP -> { stopAtWall(ignoreHead.obstacle, previous); return; }
				case BloodRules.INTERCEPT_OP_STONE -> {
					cell = next.getBlock();
					contact = BloodRules.intercept_place(moving != null, moving != null && moving.getBlock().equals(cell));
				}
				case BloodRules.INTERCEPT_OP_OCCUPY -> { if (!canOccupy(cell)) { remove(); return; } }
				case BloodRules.INTERCEPT_OP_HOLD -> { if (!holdsHead()) { remove(); return; } }
				case BloodRules.INTERCEPT_OP_PLACE -> { if (!advanceStone(cell)) { remove(); return; } }
				default -> throw new IllegalStateException("Unknown EarthBlast contact");
			}
		}
		location = next;
		int publish = BloodRules.boulder_commit(isProgressing, lifting, travelled, step, display != null, direct, blastPlan);
		travelled = blastPlan[0];
		int actions = BloodRules.deflection_publish(publish, lifting, DISPLAY_RADIUS, presentation);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.DEFLECTION_OP_TELEPORT -> {
					double r = presentation[0];
					var gate607 = BloodGate.EarthBlast_test_gate3.observe(display.isValid());
					if (gate607.probe == 2) gate607 = gate607.observe(displayMotion.due());
					if (gate607.probe == 3) gate607 = gate607.observe(displayMotion.position(0, display, location));
					if (gate607.probe == 4) gate607 = gate607.observe(display.teleport(location.clone().subtract(r, r, r)));
					if (gate607.probe == 5) gate607 = gate607.observe(isRemoved());
					if (gate607.accept()) { remove(); return; }
				}
				case BloodRules.DEFLECTION_OP_PARTICLES -> world.spawnParticle(org.bukkit.Particle.BLOCK,
						location, (int) presentation[1], presentation[2], presentation[2], presentation[2], 0, appearance);
				case BloodRules.DEFLECTION_OP_SAMPLE -> {
					var gate608 = BloodGate.EarthBlast_test_gate4.observe(isProgressing);
					if (gate608.probe == 2) gate608 = gate608.observe(TeamContact.sample(this, location));
					if (gate608.accept()) { remove(); return; }
				}
				default -> throw new IllegalStateException("Unknown EarthBlast presentation");
			}
		}
		int trail = BloodRules.boulder_trail(isProgressing, sourceType == Material.LAVA, travelled, range);
		if ((trail & 1) != 0) world.spawnParticle(org.bukkit.Particle.FLAME, location, 3,.07,.07,.07,0);
		if ((trail & 2) != 0) remove();
	}

	Material debrisMaterial() {
		if (stone != null) return stone.getMaterial();
		if (sourceType == Material.LAVA) return Material.MAGMA_BLOCK;
		return sourceType != null && sourceType.isBlock() && !sourceType.isAir() ? sourceType : Material.STONE;
	}

	private void stopAtWall(Block obstacle, Location at) {
		var decision399 = BloodGate.EarthBlast_stopAtWall_decision1.observe(isProgressing);
		if (decision399.probe == 2) decision399 = decision399.observe(isSettingUp);
		if (decision399.probe == 3) decision399 = decision399.observe(obstacle != null);
		if (decision399.probe == 4) decision399 = decision399.observe(EarthColumnGuard.canReadDryCell(this, obstacle));
		if (decision399.probe == 5) decision399 = decision399.observe(obstacle.getType().isSolid());
		if (decision399.probe == 6) decision399 = decision399.observe(obstacle.isPassable());
		if (decision399.probe == 7) decision399 = decision399.observe(solidImpact(obstacle));
		if (decision399.probe == 8) decision399 = decision399.observe(AirShield.blocksAttack(this, location, obstacle.getLocation().add(.5, .5, .5)));
		if (decision399.probe == 9) decision399 = decision399.observe(isRemoved());
		boolean burst = decision399.accept();
		Material material = debrisMaterial();
		remove();
		if (burst) ExplosionDebris.burst(this, at, material);
	}

	private boolean solidImpact(Block obstacle) {
		TempBlock layer = TempBlock.get(obstacle);
		if (layer == null) return EarthColumnGuard.unclaimed(obstacle);
		return EarthLayers.settledSource(obstacle) || layer.getAbility().orElse(null) instanceof EarthBlast other
				&& other.player != player && other.isProgressing && !other.isSettingUp && !other.isRemoved()
				&& other.head() == layer && other.holdsHead();
	}

	private void applyHitImpulse(final Player attacker, final LivingEntity victim, final Location struckAt, final Vector direction) {
		double[] push = new double[3];
		BloodRules.deflection_push(direction.getX(), direction.getY(), direction.getZ(), pushFactor, push);
		deliverImpulse(attacker, victim, struckAt, new Vector(push[0], push[1], push[2]));
	}

	private void deliverImpulse(Player attacker, LivingEntity victim, Location struckAt, Vector push) {
		if (!permitsHitImpulse(attacker, victim, struckAt, push)) return;
		GeneralMethods.trySetVelocity(this, victim, push, (affected, actual) ->
				affected == victim && permitsHitImpulse(attacker, victim, struckAt, actual));
	}

	private boolean permitsHitImpulse(final Player attacker, final LivingEntity victim, final Location struckAt, final Vector velocity) {
		final var world = struckAt.getWorld();
		var decision400 = BloodGate.EarthBlast_permitsHitImpulse_decision1.observe(isRemoved());
		if (decision400.probe == 2) decision400 = decision400.observe(location == null);
		if (decision400.probe == 3) decision400 = decision400.observe(attacker != player);
		if (decision400.probe == 4) decision400 = decision400.observe(attacker.isOnline());
		if (decision400.probe == 5) decision400 = decision400.observe(attacker.isDead());
		if (decision400.probe == 6) decision400 = decision400.observe(mayHit(victim));
		if (decision400.probe == 7) decision400 = decision400.observe(attacker.getWorld() != world);
		if (decision400.probe == 8) decision400 = decision400.observe(location.getWorld() != world);
		if (decision400.probe == 9) decision400 = decision400.observe(victim.isValid());
		if (decision400.probe == 10) decision400 = decision400.observe(victim.isDead());
		if (decision400.probe == 11) decision400 = decision400.observe(victim.getWorld() != world);
		if (decision400.probe == 12) decision400 = decision400.observe(BloodRules.deflection_permit(victim.getLocation().distanceSquared(struckAt), velocity.getX(), velocity.getY(), velocity.getZ()));
		if (decision400.accept()) return false;
		// Check the projected movement after the same packet cap the velocity hook applies.
		// 4 blocks per axis, so the longest projected route has 35 subdivisions.
		double[] route = new double[36 * 3];
		int count = BloodRules.blast_knockback(struckAt.getX(), struckAt.getY(), struckAt.getZ(),
				velocity.getX(), velocity.getY(), velocity.getZ(), route);
		if (count == 0) return false;
		for (int i = 0; i < count; ++i) {
			final Location sample = struckAt.clone();
			sample.setX(route[i * 3]);
			sample.setY(route[i * 3 + 1]);
			sample.setZ(route[i * 3 + 2]);
			var gate609 = BloodGate.EarthBlast_permitsHitImpulse_gate1.observe(loadedHoverCell(sample));
			if (gate609.probe == 2) gate609 = gate609.observe(world.getWorldBorder().isInside(sample));
			if (gate609.probe == 3) gate609 = gate609.observe(GeneralMethods.isRegionProtectedFromBuild(this, sample));
			if (gate609.accept()) return false;
		}
		return true;
	}

	private static boolean loadedHoverCell(final Location at) {
		final var world = at.getWorld();
		var decision401 = BloodGate.EarthBlast_loadedHoverCell_decision1.observe(Double.isFinite(at.getX()));
		if (decision401.probe == 2) decision401 = decision401.observe(Double.isFinite(at.getY()));
		if (decision401.probe == 3) decision401 = decision401.observe(Double.isFinite(at.getZ()));
		if (decision401.probe == 4) decision401 = decision401.observe(at.getBlockY() >= world.getMinHeight());
		if (decision401.probe == 5) decision401 = decision401.observe(at.getBlockY() < world.getMaxHeight());
		if (decision401.probe == 6) decision401 = decision401.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
		return decision401.accept();
	}

	@Override
	public void progress() {
		if (managed) { managedProgress(); return; }
		var gate610 = BloodGate.EarthBlast_progress_gate1.observe(ownsLegacyCell());
		if (gate610.probe == 2) gate610 = gate610.observe(sourceBlock.getWorld() != player.getWorld());
		if (gate610.probe == 3) gate610 = gate610.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate610.probe == 4) gate610 = gate610.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
		if (gate610.accept()) {
			this.remove();
			return;
		}

		Stage update = STAGES[BloodRules.boulder_clock(System.currentTimeMillis(), time, interval, isAtDestination)];
		if (update != Stage.WAIT) {
			this.time = System.currentTimeMillis();

			if (update == Stage.REMOVE) {
				this.remove();
				return;
			} else {
				var liveBranch291 = BloodGate.EarthBlast_progress_branch1.observe(this.isEarthbendable(this.sourceBlock));
				if (liveBranch291.probe == 2) liveBranch291 = liveBranch291.observe(this.sourceBlock.getType() != Material.COBBLESTONE);
				if (liveBranch291.accept()) {
				this.remove();
				return;
			}
			}

			if (isAtDestination) { remove(); return; }
			var decision402 = BloodGate.EarthBlast_progress_decision1.observe(isProgressing);
			if (decision402.probe == 2) decision402 = decision402.observe(sourceBlock != null);
			if (decision402.probe == 3) decision402 = decision402.observe(bPlayer.getBoundAbilityName().equals(getName()));
			boolean bound = decision402.accept();
			var decision403 = BloodGate.EarthBlast_progress_decision2.observe(bound);
			if (decision403.probe == 2) decision403 = decision403.observe(player.getWorld().equals(sourceBlock.getWorld()));
			boolean sameWorld = decision403.accept();
			int state = BloodRules.lands_legacy(isProgressing, bound, sameWorld,
					sameWorld ? sourceBlock.getLocation().distanceSquared(player.getLocation()) : 0,
					selectRange, isSettingUp, isProgressing ? sourceBlock.getY() : 0,
					isProgressing ? firstDestination.getBlockY() : 0);
			var gate611 = BloodGate.EarthBlast_progress_gate2.observe(state == 0);
			if (gate611.probe == 2) gate611 = gate611.observe(isAtDestination);
			if (gate611.accept()) {
				remove();
				return;
			} else {
				if (state == 1) {
					SourceFocus.earth(player, sourceBlock, appearance);
					return;
				}

				boolean lifting = isSettingUp = state == 2;
				Location next = legacyStep(lifting ? firstDestination : destination);
				if (!loadedHoverCell(next)) { remove(); return; }
				Block block = next.getBlock();
				// A paid Surge is a liquid obstacle. Offer the contact before rejecting the cell.
				var liveBranch292 = BloodGate.EarthBlast_progress_branch2.observe(lifting);
				if (liveBranch292.probe == 2) liveBranch292 = liveBranch292.observe(block.getType() == Material.WATER);
				if (liveBranch292.probe == 3) liveBranch292 = liveBranch292.observe(GeneralMethods.crossesClosedCorner(location, next));
				if (liveBranch292.probe == 4) liveBranch292 = liveBranch292.observe(AirMovementRoute.clearFromSource(this, player, location, GeneralMethods.getDirection(location, next), .015));
				if (liveBranch292.probe == 5) liveBranch292 = liveBranch292.observe(AirShield.blocksAttack(this, location, next));
				if (liveBranch292.probe == 6) liveBranch292 = liveBranch292.observe(isRemoved());
				if (liveBranch292.probe == 7) liveBranch292 = liveBranch292.observe(ownsLegacyCell());
				if (liveBranch292.probe == 8) liveBranch292 = liveBranch292.observe(TeamContact.hitSurge(this, next));
				if (liveBranch292.accept()) { remove(); return; }
				if (isRemoved()) return;
				var decision404 = BloodGate.EarthBlast_progress_decision3.observe(block.equals(sourceBlock));
				if (decision404.probe == 2) decision404 = decision404.observe(canEnterLegacyCell(block));
				boolean obstructed = decision404.accept();
				switch (BloodRules.boulder_route(obstructed, isSettingUp, isRemoved(), false)) {
					case 2 -> { stopAtWall(block, location); return; }
					case 3 -> {
						lifting = false;
						next = legacyStep(destination);
						if (!loadedHoverCell(next)) { remove(); return; }
						block = next.getBlock();
						var decision405 = BloodGate.EarthBlast_progress_decision4.observe(block.equals(sourceBlock));
						if (decision405.probe == 2) decision405 = decision405.observe(canEnterLegacyCell(block));
						obstructed = decision405.accept();
						if (BloodRules.boulder_route(obstructed, isSettingUp, isRemoved(), true) == 0) { remove(); return; }
					}
				}
				if (reactAt(next, elementAt(next), GeneralMethods.getDirection(location, next))) { remove(); return; }
				location = next;
				moveLegacy(block, lifting);
			}
		}
	}

	private void moveLegacy(Block block, boolean lifting) {
		int actions = BloodRules.deflection_legacy(block.equals(sourceBlock), lifting);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.DEFLECTION_OP_FRACTION -> legacyArrival(false);
				case BloodRules.DEFLECTION_OP_BREAK -> GeneralMethods.breakBlock(block);
				case BloodRules.DEFLECTION_OP_HITS -> hitLegacy(block);
				case BloodRules.DEFLECTION_OP_VERIFY -> {
					var gate612 = BloodGate.EarthBlast_moveLegacy_gate1.observe(isProgressing);
					if (gate612.probe == 2) gate612 = gate612.observe(isRemoved());
					if (gate612.probe == 3) gate612 = gate612.observe(ownsLegacyCell());
					if (gate612.probe == 4) gate612 = gate612.observe(canEnterLegacyCell(block));
					if (gate612.accept()) { remove(); return; }
				}
				case BloodRules.DEFLECTION_OP_MOVE -> moveMaterial(block);
				case BloodRules.DEFLECTION_OP_SETTLE -> {
					sourceBlock = block;
					legacyArrival(true);
					legacyCell = sourceBlock.getBlockData();
				}
				case BloodRules.DEFLECTION_OP_TEAM -> {
					if (TeamContact.sample(this, sourceBlock.getLocation().add(.5, .5, .5))) remove();
				}
				default -> throw new IllegalStateException("Unknown EarthBlast movement");
			}
		}
	}

	private void hitLegacy(Block block) {
		for (Entity entity : ProjectileContact.inBlock(this, block, collisionRadius)) {
			if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) continue;
			if (!(entity instanceof LivingEntity victim)) continue;
			var liveBranch293 = BloodGate.EarthBlast_hitLegacy_branch1.observe(mayHit(victim));
			if (liveBranch293.probe == 2) liveBranch293 = liveBranch293.observe(isRemoved());
			if (liveBranch293.accept()) continue;
			AirAbility.breakBreathbendingHold(entity);
			Player attacker = player;
			Location struckAt = victim.getLocation();
			Vector aim = GeneralMethods.getBendingEye(attacker).getDirection();
			double power = damage;
			boolean metal = isMetal(sourceBlock);
			boolean hit = false;
			long plan = BloodRules.starpush_impact(metal, metal && bPlayer.canMetalbend());
			for (; plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case 1 -> power = getMetalAugment(power);
					case 2 -> hit = DamageHandler.damageEntityConfirmed(victim, power, this);
					case 3 -> { if (hit) applyHitImpulse(attacker, victim, struckAt, aim); }
					case 4 -> isProgressing = false;
				}
			}
		}
	}

	private void moveMaterial(Block block) {
		int actions = BloodRules.deflection_shift(isEarthRevertOn());
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.DEFLECTION_OP_RESTORE -> sourceBlock.setType(sourceType);
				case BloodRules.DEFLECTION_OP_SHIFT -> moveEarthBlock(sourceBlock, block);
				case BloodRules.DEFLECTION_OP_FORGET -> {
					getMovedEarth().remove(sourceBlock);
					getMovedEarth().remove(block);
				}
				case BloodRules.DEFLECTION_OP_FIX_SAND -> {
					if (block.getType() == Material.SAND) block.setType(Material.SANDSTONE);
				}
				case BloodRules.DEFLECTION_OP_FIX_GRAVEL -> {
					if (block.getType() == Material.GRAVEL) block.setType(Material.STONE);
				}
				case BloodRules.DEFLECTION_OP_REPLACE -> block.setType(sourceType);
				case BloodRules.DEFLECTION_OP_CLEAR -> sourceBlock.setType(Material.AIR);
				default -> throw new IllegalStateException("Unknown EarthBlast terrain action");
			}
		}
	}

	private void legacyArrival(boolean moved) {
		int arrival = BloodRules.boulder_arrival(location.distanceSquared(destination), moved,
				sourceType == Material.SAND, sourceType == Material.GRAVEL);
		if (arrival == 0) return;
		if (arrival == 2) {
			isProgressing = false;
			if (sourceBlock.getType() == Material.RED_SANDSTONE) sourceType = Material.SAND;
			sourceBlock.setType(sourceType);
		}
		isAtDestination = true;
		isProgressing = false;
	}

	private boolean coverHeld() {
		if (snowLayers.isEmpty()) return true;
		TempBlock cover = snowLayers.getFirst();
		var decision406 = BloodGate.EarthBlast_coverHeld_decision1.observe(cover.isExposed());
		if (decision406.probe == 2) decision406 = decision406.observe(GeneralMethods.isRegionProtectedFromBuild(this, cover.getBlock().getLocation()));
		if (decision406.probe == 3) decision406 = decision406.observe(cover.isExposed());
		return decision406.accept();
	}

	private boolean ownsLegacyCell() {
		var policy = BloodGate.EarthBlast_ownsLegacyCell;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> legacyCell != null;
		        case 2 -> sourceBlock != null;
		        case 3 -> loadedHoverCell(sourceBlock.getLocation());
		        case 4 -> TempBlock.isTempBlock(sourceBlock);
		        case 5 -> sourceBlock.getBlockData().equals(legacyCell);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Only a launched legacy head that remove() will actually clear can be handed off. */
	public boolean liveLegacyStone(Block cell) {
		var decision407 = BloodGate.EarthBlast_liveLegacyStone_decision1.observe(BloodRules.intercept_legacy(managed, isStarted(), isRemoved(), isProgressing, isSettingUp, isAtDestination, destination != null));
		if (decision407.probe == 2) decision407 = decision407.observe(cell != null);
		if (decision407.probe == 3) decision407 = decision407.observe(cell.equals(sourceBlock));
		if (decision407.probe == 4) decision407 = decision407.observe(ownsLegacyCell());
		if (decision407.probe == 5) decision407 = decision407.observe(location != null);
		if (decision407.probe == 6) decision407 = decision407.observe(location.getBlock().equals(cell));
		return decision407.accept();
	}

	private Location legacyStep(Location target) {
		double[] point = new double[6];
		BloodRules.blast_motion(location.getX(), location.getY(), location.getZ(),
				target.getX(), target.getY(), target.getZ(), false, false, point);
		Location next = location.clone();
		next.setX(point[0]);
		next.setY(point[1]);
		next.setZ(point[2]);
		return next;
	}

	private boolean canEnterLegacyCell(Block block) {
		var policy = BloodGate.EarthBlast_canEnterLegacyCell;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block.equals(sourceBlock);
		        case 2 -> block.isLiquid();
		        case 3 -> TempBlock.isTempBlock(block);
		        case 4 -> block.getState() instanceof org.bukkit.block.TileState;
		        case 5 -> isTransparent(block);
		        case 6 -> GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
		        case 7 -> isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void redirect(final Player player, final Location targetlocation) {
		var decision408 = BloodGate.EarthBlast_redirect_decision1.observe(isProgressing);
		if (decision408.probe == 2) decision408 = decision408.observe(targetlocation != null);
		if (decision408.probe == 3) decision408 = decision408.observe(targetlocation.getWorld() == location.getWorld());
		boolean eligible = decision408.accept();
		int steer = BloodRules.boulder_redirect(isProgressing, eligible,
				eligible ? location.distanceSquared(player.getLocation()) : 0, range, direct);
		if (steer == 0) return;
		if (steer == 2) isSettingUp = false;
		destination = targetlocation;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		if (managed) {
			if (display != null) display.remove();
			EarthLayers.rollback(flight);
			int action = BloodRules.blast_release(true, isProgressing, destination != null, appearance != null, borrowed != null);
			if ((action & 8) != 0) {
				snowLayers.add(borrowed);
				borrowed = null;
			}
			if ((action & 7) == 4) EarthLayers.recoverSources(snowLayers);
			else EarthLayers.rollback(snowLayers);
			return;
		}
		if (!ownsLegacyCell()) return;
		switch (BloodRules.blast_release(false, isProgressing, destination != null, appearance != null, false)) {
			case 1 -> sourceBlock.setType(Material.AIR);
			case 2 -> sourceBlock.setBlockData(appearance, false);
		}
	}

	public void throwEarth() {
		Press press = press();
		switch (press) {
			case IGNORE -> { return; }
			case DIRECT, AUTO -> { fireMark(press); return; }
			case QUEUE -> { queued = true; return; }
			default -> {}
		}
		if (press == Press.HAND) {
			var gate613 = BloodGate.EarthBlast_throwEarth_gate1.observe(bPlayer.canBendIgnoreCooldowns(this));
			if (gate613.probe == 2) gate613 = gate613.observe(castSlot != bPlayer.getCurrentSlot() + 1);
			if (gate613.probe == 3) gate613 = gate613.observe(isRemoved());
			if (gate613.probe == 4) gate613 = gate613.observe(isProgressing);
			if (gate613.probe == 5) gate613 = gate613.observe(borrowed == null);
			if (gate613.probe == 6) gate613 = gate613.observe(borrowed.isExposed());
			if (gate613.probe == 7) gate613 = gate613.observe(coverHeld());
			if (gate613.probe == 8) gate613 = gate613.observe(loadedHoverCell(location));
			if (gate613.probe == 9) gate613 = gate613.observe(GeneralMethods.isRegionProtectedFromBuild(this, location));
			if (gate613.probe == 10) gate613 = gate613.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
			if (gate613.probe == 11) gate613 = gate613.observe(isRemoved());
			if (gate613.accept()) { remove(); return; }
			destination = getTargetLocation();
			isProgressing = true;
			isSettingUp = false;
			launchSound();
			return;
		}
		var gate614 = BloodGate.EarthBlast_throwEarth_gate2.observe(ownsLegacyCell());
		if (gate614.probe == 2) gate614 = gate614.observe(sourceBlock.getWorld().equals(player.getWorld()));
		if (gate614.probe == 3) gate614 = gate614.observe(GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation()));
		if (gate614.probe == 4) gate614 = gate614.observe(isRemoved());
		if (gate614.accept()) {
			return;
		}

		// prevents duplication
		boolean moved = getMovedEarth().containsKey(this.sourceBlock);
		if (moved) {
			var gate615 = BloodGate.EarthBlast_throwEarth_gate3.observe(RaiseEarth.blockInAllAffectedBlocks(this.sourceBlock));
			if (gate615.probe == 2) gate615 = gate615.observe(Collapse.blockInAllAffectedBlocks(this.sourceBlock));
			if (gate615.accept()) {
				return;
			}
		}

		// remove() treats a destination as a launched stone. Keep rejected aims local.
		Location target = getTargetLocation(null, true);

		if (this.sourceBlock == null) {
			return;
		}
		this.location = this.sourceBlock.getLocation();
		int actions = BloodRules.deflection_launch(target.distanceSquared(location));
		if (actions == 0) return;
		if (moved && !isEarthRevertOn()) removeRevertIndex(this.sourceBlock);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.DEFLECTION_OP_VALIDATE -> {
					var gate616 = BloodGate.EarthBlast_throwEarth_gate4.observe(selectedCover == null);
					if (gate616.probe == 2) gate616 = gate616.observe(selectedCover.matches(this));
					if (gate616.probe == 3) gate616 = gate616.observe(ownsLegacyCell());
					if (gate616.probe == 4) gate616 = gate616.observe(isRemoved());
					if (gate616.accept()) {
						destination = null;
						remove();
						return;
					}
				}
				case BloodRules.DEFLECTION_OP_COVER -> {
					if (selectedCover.before() != null) {
						if (isEarthRevertOn()) addTempAirBlock(selectedCover.cell());
						else selectedCover.clearPermanently(this);
						if (!selectedCover.cell().getType().isAir()) {
							destination = null;
							remove();
							return;
						}
					}
				}
				case BloodRules.DEFLECTION_OP_LAUNCH -> {
					destination = target;
					isProgressing = launchLegacy();
					if (!isProgressing) { destination = null; return; }
				}
				case BloodRules.DEFLECTION_OP_SOUND -> playEarthbendingSound(sourceBlock.getLocation());
				case BloodRules.DEFLECTION_OP_EXTRACT -> extractLegacy();
				default -> throw new IllegalStateException("Unknown EarthBlast launch");
			}
		}
	}

	private boolean launchLegacy() {
		firstDestination = location.clone();
		double[] lift = new double[3];
		boolean high = BloodRules.deflection_ceiling(location.getY(), destination.getY(), 0, false) == 0;
		double eyeHeight = high ? 0 : player.getEyeLocation().getY();
		var decision409 = BloodGate.EarthBlast_launchLegacy_decision1.observe(high);
		if (decision409.probe == 2) decision409 = decision409.observe(location.getBlock().getRelative(BlockFace.UP).isPassable());
		boolean above = decision409.accept();
		var decision410 = BloodGate.EarthBlast_launchLegacy_decision2.observe(above);
		if (decision410.probe == 2) decision410 = decision410.observe(BloodRules.deflection_ceiling(location.getY(), 0, eyeHeight, true) == 2);
		if (decision410.probe == 3) decision410 = decision410.observe(location.getBlock().getRelative(BlockFace.UP, 2).isPassable());
		boolean second = decision410.accept();
		boolean launch = BloodRules.blast_launch(location.getX(), location.getY(), location.getZ(),
				destination.getX(), destination.getY(), destination.getZ(), eyeHeight, above, second, lift);
		firstDestination.setX(lift[0]);
		firstDestination.setY(lift[1]);
		firstDestination.setZ(lift[2]);
		return launch;
	}

	private void extractLegacy() {
		Material currentType = sourceBlock.getType();
		var effectGate98 = BloodGate.EarthBlast_extractLegacy_effect1.observe(appearance != null);
		if (effectGate98.probe == 2) effectGate98 = effectGate98.observe(appearance.getMaterial() == sourceType);
		if (effectGate98.accept()) sourceBlock.setBlockData(appearance, false);
		else sourceBlock.setType(sourceType);
		if (isEarthRevertOn()) addTempAirBlock(sourceBlock);
		else sourceBlock.breakNaturally();
		sourceBlock.setType(currentType);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		boolean broke = false;
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			var gate617 = BloodGate.EarthBlast_annihilateBlasts_gate1.observe(blast.location.getWorld().equals(location.getWorld()));
			if (gate617.probe == 2) gate617 = gate617.observe(source.equals(blast.player));
			if (gate617.accept()) {
				if (BloodRules.deflection_range(blast.location.distanceSquared(location), radius)) {
					blast.remove();
					broke = true;
				}
			}
		}

		return broke;
	}

	public static ArrayList<EarthBlast> getAroundPoint(final Location location, final double radius) {
		final ArrayList<EarthBlast> list = new ArrayList<EarthBlast>();
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.location.getWorld().equals(location.getWorld())) {
				if (BloodRules.deflection_range(blast.location.distanceSquared(location), radius)) {
					list.add(blast);
				}
			}
		}

		return list;
	}

	/** Deflection keeps the material but leaves the original terrain with the sender. */
	private boolean ownsSource(Block block) {
		return !isRemoved() && block != null && block.equals(sourceBlock)
				&& (managed ? borrowed != null && borrowed.isExposed() : ownsLegacyCell());
	}

	@Override public ElementalPart elementAt(Location point) {
		return ElementalPart.earth(sourceType == null ? Material.STONE : sourceType,
				isProgressing ? ElementalPart.State.LAUNCHED
						: ElementalPart.State.HELD);
	}

	public static EarthBlast getBlastFromSource(final Block block) {
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.ownsSource(block)) {
				return blast;
			}
		}

		return null;
	}

	private static void redirectOwnedBlasts(final Player player, final ArrayList<EarthBlast> launched) {
		shots: for (EarthBlast blast : getAbilities(player, EarthBlast.class)) {
			var decision411 = BloodGate.EarthBlast_redirectOwnedBlasts_decision1.observe(blast.isProgressing);
			if (decision411.probe == 2) decision411 = decision411.observe(blast.isRemoved());
			boolean removed = decision411.accept();
			var decision412 = BloodGate.EarthBlast_redirectOwnedBlasts_decision2.observe(blast.isProgressing);
			if (decision412.probe == 2) decision412 = decision412.observe(removed);
			if (decision412.probe == 3) decision412 = decision412.observe(launched.contains(blast));
			boolean fresh = decision412.accept();
			int stages = BloodRules.intercept_punch(true, blast.isProgressing, blast.managed, removed, fresh,
					blast.location != null);
			for (; stages != 0; stages >>>= 4) {
				switch (stages & 15) {
					case BloodRules.INTERCEPT_OP_REGION -> {
						var gate618 = BloodGate.EarthBlast_redirectOwnedBlasts_gate1.observe(blast.location.getWorld() != player.getWorld());
						if (gate618.probe == 2) gate618 = gate618.observe(GeneralMethods.isRegionProtectedFromBuild(blast, blast.location));
						if (gate618.accept()) continue shots;
					}
					case BloodRules.INTERCEPT_OP_OWNER -> { var liveBranch294 = BloodGate.EarthBlast_redirectOwnedBlasts_branch1.observe(blast.player != player);
					if (liveBranch294.probe == 2) liveBranch294 = liveBranch294.observe(blast.isRemoved());
					if (liveBranch294.accept()) continue shots; }
					case BloodRules.INTERCEPT_OP_TURN -> blast.redirect(player, blast.getTargetLocation());
					default -> throw new IllegalStateException("Unknown EarthBlast recast");
				}
			}
		}
	}

	public static void removeAroundPoint(final Location location, final double radius) {
		for (final EarthBlast blast : getAbilities(EarthBlast.class)) {
			if (blast.location.getWorld().equals(location.getWorld())) {
				if (BloodRules.deflection_range(blast.location.distanceSquared(location), radius)) {
					blast.remove();
				}
			}
		}
	}

	public static void throwEarth(final Player player) {
		final ArrayList<EarthBlast> ignore = new ArrayList<EarthBlast>();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		EarthBlast earthBlast = null;

		if (bPlayer == null) {
			return;
		}

		for (final EarthBlast blast : getAbilities(player, EarthBlast.class)) {
			boolean cast = switch (BloodRules.intercept_punch(false, blast.isProgressing, blast.managed, false, false, false)) {
				case BloodRules.INTERCEPT_OP_BOUND -> bPlayer.canBendIgnoreCooldowns(blast);
				case BloodRules.INTERCEPT_OP_READY -> bPlayer.canBend(blast);
				default -> false;
			};
			if (cast) {
				blast.throwEarth();
				ignore.add(blast);
				earthBlast = blast;
			}
		}

		int actions = BloodRules.deflection_release(earthBlast != null, earthBlast != null && earthBlast.managed);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case BloodRules.DEFLECTION_OP_REPEAT -> {
					var gate619 = BloodGate.EarthBlast_throwEarth_gate5.observe(bPlayer.isOnCooldown("EarthBlast"));
					if (gate619.probe == 2) gate619 = gate619.observe(DynamicSources.armed(player, "EarthBlast"));
					if (gate619.accept()) {
						EarthBlast next = new EarthBlast(player, true);
						var effectGate99 = BloodGate.EarthBlast_throwEarth_effect1.observe(next.isProgressing);
						if (effectGate99.probe == 2) effectGate99 = effectGate99.observe(next.isRemoved());
						if (effectGate99.accept()) ignore.add(next);
					}
				}
				case BloodRules.DEFLECTION_OP_COOLDOWN -> bPlayer.addCooldown(earthBlast);
				case BloodRules.DEFLECTION_OP_REDIRECT -> redirectOwnedBlasts(player, ignore);
				default -> throw new IllegalStateException("Unknown EarthBlast release");
			}
		}
	}

	@Override
	public String getName() {
		return "EarthBlast";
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
		return com.projectsevenhavens.util.BloodCatalog.EarthBlast.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthBlast.isHarmlessAbility;
	}

	@Override public boolean consumesSustainedStamina() {
		var policy = BloodGate.EarthBlast_consumesSustainedStamina;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> direct;
		        case 2 -> isProgressing;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public boolean isCollidable() {
		return this.isProgressing;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isProgressing() {
		return this.isProgressing;
	}

	public void setProgressing(final boolean isProgressing) {
		this.isProgressing = isProgressing;
	}

	public boolean isAtDestination() {
		return this.isAtDestination;
	}

	public void setAtDestination(final boolean isAtDestination) {
		this.isAtDestination = isAtDestination;
	}

	public boolean isSettingUp() {
		return this.isSettingUp;
	}

	public void setSettingUp(final boolean isSettingUp) {
		this.isSettingUp = isSettingUp;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public Material getSourcetype() {
		return this.sourceType;
	}

	public void setSourcetype(final Material sourcetype) {
		this.sourceType = sourcetype;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}
}
