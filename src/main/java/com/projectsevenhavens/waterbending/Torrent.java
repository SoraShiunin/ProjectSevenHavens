package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.apache.commons.lang3.tuple.Pair;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterReturn;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class Torrent extends WaterAbility {

	private static final double CLEANUP_RANGE = BloodTuning.Constant_Torrent_CLEANUP_RANGE;
	private static final Map<TempBlock, Pair<Player, Integer>> FROZEN_BLOCKS = new ConcurrentHashMap<>();

	private boolean sourceSelected;
	private boolean settingUp;
	private boolean forming;
	private boolean formed;
	private boolean launch;
	private boolean launching;
	private boolean crosshairOnly;
	private boolean freeze;
    private boolean portable;
    private boolean returnableWater;
    private boolean supplied;
    private boolean recoverOnEnd;
    private long frozenAt;
    private final Set<Block> frozenOnce = new HashSet<>();
    private Location gatheringPoint;
	private WaterSourceVolume.Selection selected;
	private int ownerSlot;
	private final long[] ringClock = new long[3];

	private final double[] settings = new double[7];

	private int control() {
		return BloodRules.surgecrest_control(frozenAt != 0, forming, formed, launch, launching);
	}

	// Snapshot at the transition, after any hooks that may have changed the cast.
	private boolean transition(int event, boolean flag) {
		int[] state = {
			sourceSelected ? 1 : 0,
			settingUp ? 1 : 0,
			forming ? 1 : 0,
			formed ? 1 : 0,
			launch ? 1 : 0,
			launching ? 1 : 0,
			crosshairOnly ? 1 : 0,
			freeze ? 1 : 0,
			returnableWater ? 1 : 0,
			recoverOnEnd ? 1 : 0,
		};
		boolean credit = BloodRules.surgecrest_transition(event, flag, state);
		sourceSelected = state[0] != 0;
		settingUp = state[1] != 0;
		forming = state[2] != 0;
		formed = state[3] != 0;
		launch = state[4] != 0;
		launching = state[5] != 0;
		crosshairOnly = state[6] != 0;
		freeze = state[7] != 0;
		returnableWater = state[8] != 0;
		recoverOnEnd = state[9] != 0;
		return credit;
	}

	int ownerSlot() {
		return ownerSlot;
	}

	boolean followsSlot() {
		var policy = BloodGate.Torrent_followsSlot;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> (control() & 1) != 0;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}
	private boolean revert;
	private int layer;
	@Attribute("FreezeRadius")
	private int maxLayer;
	private int maxHits;
	private int hits = 1;
	private long time;
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long chargeTimeout;
	private long revertTime;
	private double startAngle;
	private double angle;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute("Successive" + Attribute.DAMAGE) @DayNightFactor
	private double successiveDamage;
	@Attribute("Deflect" + Attribute.DAMAGE) @DayNightFactor
	private double deflectDamage;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	private Block sourceBlock;
	private TempBlock source;
	private Location location;
	private ArrayList<TempBlock> blocks;
	private ArrayList<TempBlock> launchedBlocks;
	// Physical samples and displayed cells are different quantities. Several samples can occupy
	// the same cell in a bend, and a clipped arc still carries its entire path into the throw.
	private final ArrayList<Location> stream = new ArrayList<>(11);
	private ArrayList<Entity> hurtEntities;
    private record TorrentHit(long time, int count) {}
    private final Map<java.util.UUID, TorrentHit> trainHits = new HashMap<>();

	public Torrent(final Player player) {
		super(player);
		ownerSlot = player.getInventory().getHeldItemSlot() + 1;

		this.layer = 0;
		this.startAngle = 0;
		this.maxLayer = BloodRules.finalingress_setup(getConfig().getInt("Abilities.Water.Torrent.MaxLayer"), settings, ringClock);
		this.knockback = getConfig().getDouble("Abilities.Water.Torrent.Knockback");
		this.angle = getConfig().getDouble("Abilities.Water.Torrent.Angle");
		this.radius = getConfig().getDouble("Abilities.Water.Torrent.Radius");
		this.knockup = getConfig().getDouble("Abilities.Water.Torrent.Knockup");
		this.interval = getConfig().getLong("Abilities.Water.Torrent.Interval");
		this.damage = getConfig().getDouble("Abilities.Water.Torrent.InitialDamage");
		this.successiveDamage = getConfig().getDouble("Abilities.Water.Torrent.SuccessiveDamage");
		this.maxHits = getConfig().getInt("Abilities.Water.Torrent.MaxHits");
		this.deflectDamage = getConfig().getDouble("Abilities.Water.Torrent.DeflectDamage");
		this.range = getConfig().getDouble("Abilities.Water.Torrent.Range");
		this.selectRange = getConfig().getDouble("Abilities.Water.Torrent.SelectRange");
		this.cooldown = getConfig().getLong("Abilities.Water.Torrent.Cooldown");
		this.chargeTimeout = getConfig().getLong("Abilities.Water.Torrent.ChargeTimeout");
		this.revert = getConfig().getBoolean("Abilities.Water.Torrent.Revert");
		this.revertTime = getConfig().getLong("Abilities.Water.Torrent.RevertTime");
		this.blocks = new ArrayList<>();
		this.launchedBlocks = new ArrayList<>();
		this.hurtEntities = new ArrayList<>();
        final Torrent oldTorrent = getAbilities(player, Torrent.class).stream().filter(cast -> cast.frozenAt == 0).findFirst().orElse(null);
		if (oldTorrent != null) {
			int input = BloodRules.whirl_input(false, oldTorrent.sourceSelected, oldTorrent.settingUp,
					oldTorrent.formed, oldTorrent.launch, oldTorrent.launching);
			if (input == 1) {
				oldTorrent.use();
				this.bPlayer.addCooldown("Torrent", oldTorrent.cooldown);
			}
			if (input != -1) return;
			oldTorrent.remove();
		}

		if (this.bPlayer.isOnCooldown("Torrent")) {
			return;
		}


		this.time = System.currentTimeMillis();
		this.recalculateAttributes(); // Recalculate attributes to account for night factor
		this.sourceBlock = WaterSourceVolume.followUp(this,
				BlockSource.getWaterSourceBlock(player, selectRange, ClickType.LEFT_CLICK, true, true, bPlayer.canPlantbend()), selectRange, WaterSourceVolume.RING_UNITS);
        var gate2516 = BloodGate.Torrent_Torrent_gate1.observe(sourceBlock != null);
        if (gate2516.probe == 2) gate2516 = gate2516.observe(WaterSourceVolume.hasRecovered(this));
        if (gate2516.accept()) {
            if (!WaterSourceVolume.canSelect(this, sourceBlock, WaterSourceVolume.RING_UNITS)) return;
			selected = WaterSourceVolume.Selection.capture(sourceBlock);
			gatheringPoint = sourceBlock.getLocation().add(settings[0], settings[1], settings[2]);
        } else if (WaterSourceVolume.selectPortable(this)) {
            sourceBlock = null;
            portable = true;
            gatheringPoint = GeneralMethods.pointAhead(player, settings[3]);
        } else {
            WaterSourceVolume.explainPlantAccess(this, selectRange);
            return;
        }
        transition(BloodRules.SURGECREST_OP_FOCUS, false);
        start(false);
    }

    private boolean sourceAvailable() {
        var decision1200 = BloodGate.Torrent_sourceAvailable_decision1.observe(supplied);
        if (decision1200.probe == 2) decision1200 = decision1200.observe(portable);
        if (decision1200.probe == 3) decision1200 = decision1200.observe(sourceBlock != null);
        if (decision1200.probe == 4) decision1200 = decision1200.observe(sourceBlock.getWorld().equals(player.getWorld()));
        if (decision1200.probe == 5) decision1200 = decision1200.observe(sourceBlock.getWorld().isChunkLoaded(sourceBlock.getX() >> 4, sourceBlock.getZ() >> 4));
        if (decision1200.probe == 6) decision1200 = decision1200.observe(selected != null);
        if (decision1200.probe == 7) decision1200 = decision1200.observe(selected.matches(sourceBlock));
        boolean present = decision1200.accept();
        return switch (BloodRules.surgecrest_source(supplied, portable, present,
                present ? sourceBlock.getLocation().distanceSquared(player.getLocation()) : 0, selectRange, settingUp)) {
            case BloodRules.SURGECREST_OP_PAID -> true;
            case BloodRules.SURGECREST_OP_RESTORE -> WaterSourceVolume.available(this);
            case BloodRules.SURGECREST_OP_GATHER -> isSource(player, sourceBlock) && CastChecks.permitted(this, sourceBlock.getLocation());
            case BloodRules.SURGECREST_OP_FOCUS -> WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.RING_UNITS);
            default -> false;
        };
    }

    private boolean startRing(Location entry) {
        var gate2517 = BloodGate.Torrent_startRing_gate1.observe(isRemoved());
        if (gate2517.probe == 2) gate2517 = gate2517.observe(sourceAvailable());
        if (gate2517.accept()) { remove(); return false; }
        supplied = portable
                ? WaterSourceVolume.usePortable(this, () -> Stamina.spend(this, false))
                : WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.RING_UNITS,
                    () -> bPlayer.canBend(this) && CastChecks.permitted(this, entry) && CastChecks.active(this)
                        && player.isSneaking() && player.getInventory().getHeldItemSlot() + 1 == ownerSlot
                        && Stamina.spend(this, false));
        var gate2518 = BloodGate.Torrent_startRing_gate2.observe(supplied);
        if (gate2518.probe == 2) gate2518 = gate2518.observe(isRemoved());
        if (gate2518.accept()) { remove(); return false; }
        transition(BloodRules.SURGECREST_OP_PAID, portable);
        return true;
    }

    private void gather() {
        Location eye = player.getEyeLocation();
        double bearing = Math.atan2(sourceBlock.getZ() + settings[2] - eye.getZ(), sourceBlock.getX() + settings[0] - eye.getX());
        double[] rim = new double[3];
        if (BloodRules.tentacle_intake(gatheringPoint.getX(), gatheringPoint.getY(), gatheringPoint.getZ(),
                eye.getX(), eye.getY(), eye.getZ(), radius, Math.cos(bearing), Math.sin(bearing), range, false, rim) < 0) {
            remove();
            return;
        }
        Location entry = eye;
        entry.setX(rim[0]);
        entry.setY(rim[1]);
        entry.setZ(rim[2]);
        switch (WaterIntake.step(this, sourceBlock, entry)) {
            case BLOCKED -> remove();
            case MOVING -> location = gatheringPoint = WaterIntake.head(this);
            case ARRIVED -> {
                if (!startRing(entry)) return;
                // Keep the arrival cell visible even while the paid patch finishes drying.
                location = gatheringPoint = entry;
                startAngle = Math.toDegrees(bearing);
                stream.add(entry);
                displayStream(blocks);
            }
        }
    }

    private void growFreeze() {
        if (isRemoved()) return;
        double[] frame = new double[3];
        if (!BloodRules.surgecrest_freeze(layer, maxLayer, WaterSourceVolume.RING_UNITS, frame)) return;
        int radius = layer = (int) frame[0];
        for (Block block : ImpactIce.nearestFirst(location, radius)) {
            // Each radius revisits the interior. Never replace ice already drawn from this freeze.
            var liveBranch799 = BloodGate.Torrent_growFreeze_branch1.observe(frozenOnce.contains(block));
            if (liveBranch799.probe == 2) liveBranch799 = liveBranch799.observe(loaded(block.getLocation()));
            if (liveBranch799.probe == 3) liveBranch799 = liveBranch799.observe(block.getType() == Material.ICE);
            if (liveBranch799.probe == 4) liveBranch799 = liveBranch799.observe(TempBlock.isTempBlock(block));
            if (liveBranch799.probe == 5) liveBranch799 = liveBranch799.observe(block.isPassable());
            if (liveBranch799.probe == 6) liveBranch799 = liveBranch799.observe(block.getState() instanceof org.bukkit.block.TileState);
            if (liveBranch799.probe == 7) liveBranch799 = liveBranch799.observe(block.getLocation().add(settings[0], settings[0], settings[2]).distanceSquared(player.getLocation()) < frame[1]);
            if (liveBranch799.probe == 8) liveBranch799 = liveBranch799.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
            // A protection hook may have ended the cast or changed this cell.
            if (isRemoved()) return;
            if (liveBranch799.accept() || !loaded(block.getLocation()) || TempBlock.isTempBlock(block)
                    || !block.isPassable() || block.getState() instanceof org.bukkit.block.TileState) continue;
            Location center = block.getLocation().add(settings[0], settings[0], settings[2]);
            if (!center.getWorld().getNearbyEntities(center, .5, .5, .5,
                    entity -> entity instanceof LivingEntity).isEmpty()) continue;
            TempBlock ice = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
                .surface(ElementalPart.ICE, Torrent::thaw);
            if (isRemoved() || !ice.isExposed()) {
                WaterSourceVolume.releaseLayer(ice);
                if (isRemoved()) return;
                continue;
            }
            frozenOnce.add(block);
            FROZEN_BLOCKS.put(ice, Pair.of(player, getId()));
            ice.setRevertTask(() -> FROZEN_BLOCKS.remove(ice));
            // Count every successful placement for the entire cast, even if it has since thawed.
            if (frozenOnce.size() >= frame[2]) {
                layer = maxLayer;
                break;
            }
        }
    }

    private boolean detachFreeze(Location impact) {
        var phase = getAbility("PhaseChange");
        var gate2519 = BloodGate.Torrent_detachFreeze_gate1.observe(phase == null);
        if (gate2519.probe == 2) gate2519 = gate2519.observe(bPlayer.canBendIgnoreBindsCooldowns(phase));
        if (gate2519.accept()) return false;
		launchedBlocks.forEach(WaterSourceVolume::releaseLayer);
        launchedBlocks.clear();
        clearRing();
        transition(BloodRules.SURGECREST_OP_DETACH, false);
        location = impact;
		frozenAt = BloodRules.surgecrest_detach(getRunningTicks());
        growFreeze();
        playIcebendingSound(impact);
        return true;
    }

    boolean reservesInput() {
        var policy = BloodGate.Torrent_reservesInput;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> (control() & 2) != 0;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static void release(Player player) {
        for (Torrent cast : java.util.List.copyOf(getAbilities(player, Torrent.class))) {
			if (!cast.reservesInput()) continue;
			int input = BloodRules.whirl_input(true, cast.sourceSelected, cast.settingUp,
					cast.formed, cast.launch, cast.launching);
			if (input == -1) cast.remove();
			else if (input == 2) cast.releaseArc();
        }
    }

    private void releaseArc() {
        var gate2520 = BloodGate.Torrent_releaseArc_gate1.observe((control() & 64) != 0);
        if (gate2520.probe == 2) gate2520 = gate2520.observe(bPlayer.canBendIgnoreCooldowns(this));
        if (gate2520.probe == 3) gate2520 = gate2520.observe(location != null);
        if (gate2520.probe == 4) gate2520 = gate2520.observe(loaded(location));
        if (gate2520.probe == 5) gate2520 = gate2520.observe(isRemoved());
        if (gate2520.probe == 6) gate2520 = gate2520.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getEyeLocation()));
        if (gate2520.accept() && !isRemoved() && loaded(location)) {
            // Transfer before firing child start hooks. A nested parent removal cannot also return this draw.
            boolean handoff = transition(BloodRules.SURGECREST_OP_HANDOFF, false);
            TorrentWave wave = new TorrentWave(player, player.getEyeLocation(), radius, handoff);
            var effectGate477 = BloodGate.Torrent_releaseArc_effect1.observe(wave.isStarted());
            if (effectGate477.probe == 2) effectGate477 = effectGate477.observe(isRemoved());
            if (effectGate477.accept()) transition(BloodRules.SURGECREST_OP_RESTORE, handoff);
        }
        remove();
    }

    @Override
    public boolean consumesSustainedStamina() { return BloodGate.Torrent_consumesSustainedStamina.observe((control() & 4) != 0).accept();
    }

    @Override
    public void progress() {
        boolean frozen = frozenAt != 0;
        boolean allowed = frozen
                ? loaded(location) && bPlayer.canBendIgnoreBindsCooldowns(this) && loaded(location)
                : sameWorld(gatheringPoint)
                    && (launch || launching ? bPlayer.canBendIgnoreBindsCooldowns(this) : bPlayer.canBendIgnoreCooldowns(this));
        int action = BloodRules.finalingress_pulse(allowed, frozen, getRunningTicks(), frozenAt, revert, revertTime, chargeTimeout,
                layer, maxLayer, settingUp, portable, launch || launching, interval,
                sourceSelected, ringClock);
        if (ringClock[2] != 0) time = System.currentTimeMillis();
        while (action != 0) {
            switch (action) {
                case 1, 2 -> {
                    if (action == 2) growFreeze();
                    FROZEN_BLOCKS.entrySet().stream().filter(entry -> entry.getValue().getRight() == getId()
                            && GeneralMethods.isRegionProtectedFromBuild(this, entry.getKey().getLocation()))
                            .map(Map.Entry::getKey).toList().forEach(Torrent::thaw);
                    if (layer == maxLayer && FROZEN_BLOCKS.values().stream().noneMatch(entry -> entry.getRight() == getId())) remove();
                    return;
                }
                case 3 -> {
                    action = ringAction(action, sourceAvailable() && bPlayer.getBoundAbilityName().equalsIgnoreCase(getName()));
                    if (action == 4) {
                        transition(BloodRules.SURGECREST_OP_GATHER, false);
                        location = gatheringPoint;
                    }
                }
                case 4 -> action = ringAction(action, player.isSneaking() && sourceAvailable()
                        && sameWorld(gatheringPoint));
                case 5 -> action = ringAction(action, true);
                case 6 -> {
                    drawArc();
                    action = ringAction(action, !blocks.isEmpty());
                }
                case 7 -> { releaseArc(); return; }
                case 8 -> action = ringAction(action, beginThrow());
                case 9 -> { if (!advanceThrow()) remove(); return; }
                case 10 -> { if (sourceBlock != null) playFocusWaterEffect(player, selected); return; }
                case 11 -> { gatherPortable(); return; }
                case 12 -> { gather(); return; }
                case 13 -> { location = player.getEyeLocation().add(radius, 0, 0); remove(); return; }
                default -> { remove(); return; }
            }
        }
    }

    private int ringAction(int stage, boolean valid) {
        return BloodRules.tentacle_ring(stage, valid, valid && (stage == 4 || player.isSneaking()),
                portable, forming, formed, launch, launching);
    }

    private void gatherPortable() {
        Location eye = GeneralMethods.getBendingEye(player);
        double angle = eye.getDirection().angle(new Vector(1, 0, 0));
        double[] sweep = new double[40];
        int end = BloodRules.tentacle_intake(gatheringPoint.getX(), gatheringPoint.getY(), gatheringPoint.getZ(),
                eye.getX(), eye.getY(), eye.getZ(), radius, Math.cos(angle), Math.sin(angle), range, true, sweep);
        if (end < 0) { remove(); return; }
        Location next = gatheringPoint.clone();
        next.setX(sweep[0]);
        next.setY(sweep[1]);
        next.setZ(sweep[2]);
        for (int i = 4; i < end; i += 3) {
            Location point = gatheringPoint.clone();
            point.setX(sweep[i]);
            point.setY(sweep[i + 1]);
            point.setZ(sweep[i + 2]);
            var gate2521 = BloodGate.Torrent_gatherPortable_gate1.observe(loaded(point));
            if (gate2521.probe == 2) gate2521 = gate2521.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
            if (gate2521.probe == 3) gate2521 = gate2521.observe(point.getBlock().isPassable());
            if (gate2521.accept()) {
                remove();
                return;
            }
        }
        gatheringPoint = next;
        location = next;
        next.getWorld().spawnParticle(Particle.SPLASH, next, 4, .16, .16, .16, 0);
        if (sweep[3] != 0) startRing(next);
    }

    private double[] arcOffsets(double[] bearings, int count, double currentRadius) {
        double[] pairs = new double[2 * count];
        for (int i = 0; i < count; i++) {
            double phi = Math.toRadians(bearings[i]);
            pairs[2*i] = Math.cos(phi);
            pairs[2*i+1] = Math.sin(phi);
        }
        if (count > 0) BloodRules.tentacle_path(currentRadius, pairs);
        return pairs;
    }

    private void drawArc() {
		if ((new Random()).nextInt((int) settings[6]) == 0) {
			playWaterbendingSound(this.location);
		}
		double[] bearings = new double[19];
		for (double at = startAngle; at < angle + startAngle; at = bearings[bearings.length-1]) {
			int count = BloodRules.tentacle_arc(at, angle + startAngle, settings[5], bearings);
			double planned = radius;
			double[] offsets = arcOffsets(bearings, count, planned);
			for (int i = 0; i < count && bearings[i] < angle + startAngle; i++) {
				Location loc = player.getEyeLocation();
				if (Double.compare(radius, planned) != 0) {
					planned = radius;
					offsets = arcOffsets(bearings, count, planned);
				}
				loc.add(offsets[2*i], 0, offsets[2*i+1]);
				var gate2522 = BloodGate.Torrent_drawArc_gate1.observe(loaded(loc));
				if (gate2522.probe == 2) gate2522 = gate2522.observe(isWater(loc.getBlock()));
				if (gate2522.probe == 3) gate2522 = gate2522.observe(GeneralMethods.isAdjacentToThreeOrMoreSources(loc.getBlock()));
				if (gate2522.accept()) {
					loc.getWorld().spawnParticle(Particle.BUBBLE, loc.getBlock().getLocation().clone().add(settings[0], settings[0], settings[2]),
							5, Math.random(), Math.random(), Math.random(), 0, null, true);
				}
			}
		}
		this.formRing();
    }

	private boolean beginThrow() {
		// Transfer the last visible frame. Rebuilding the ring here used to truncate everything
		// after the first solid cell, even when the rest of the ring had already formed.
		if (stream.isEmpty() || blocks.isEmpty()) return false;
		for (Location point : stream) {
			if (!loaded(point)) continue;
			TempBlock layer = TempBlock.get(point.getBlock());
			var gate2523 = BloodGate.Torrent_beginThrow_gate1.observe(layer == null);
			if (gate2523.probe == 2) gate2523 = gate2523.observe(blocks.contains(layer));
			if (gate2523.probe == 3) gate2523 = gate2523.observe(layer.isExposed());
			if (gate2523.accept()) continue;
			boolean blocked = GeneralMethods.isRegionProtectedFromBuild(this, point);
			if (isRemoved()) return false;
			var gate2524 = BloodGate.Torrent_beginThrow_gate2.observe(blocked);
			if (gate2524.probe == 2) gate2524 = gate2524.observe(loaded(point));
			if (gate2524.probe == 3) gate2524 = gate2524.observe(layer.isExposed());
			if (gate2524.accept()) continue;
			location = point.clone();
			launchedBlocks.addAll(blocks);
			blocks.clear();
			transition(BloodRules.SURGECREST_OP_THROW, false);
			if (crosshairOnly) {
				// Keep the entire cue inside the visible, permitted head cell.
				Location center = layer.getBlock().getLocation().add(settings[0], settings[0], settings[2]);
				Vector look = GeneralMethods.getBendingEye(player).getDirection();
				double[] cue = new double[15];
				int end = BloodRules.surgecrest_cue(look.getX(), look.getY(), look.getZ(), cue);
				for (int i = 0; i < end; i += 3)
					center.getWorld().spawnParticle(Particle.BUBBLE, center.clone().add(cue[i], cue[i+1], cue[i+2]), 2, .02, .02, .02, 0);
			}
			return true;
		}
		return false;
	}

	private Location throwAim() {
		int mode = BloodRules.surgecrest_guide(range, crosshairOnly);
		if (mode == 0) return null;
		if (mode == 1) return crosshairAim();
		Location eye = GeneralMethods.getBendingEye(player);
		if (!BlockSource.loaded(eye)) return null;
		Vector look = eye.getDirection();
		double[] distance = new double[1];
		double reach = BloodRules.surgecrest_reach(range, true, distance);
		double closest = distance[0];
		LivingEntity target = null;
		for (Entity candidate : GeneralMethods.getEntitiesAroundPoint(this, eye, reach)) {
			if (!(candidate instanceof LivingEntity living)) continue;
			var liveBranch800 = BloodGate.Torrent_throwAim_branch1.observe(living == player);
			if (liveBranch800.probe == 2) liveBranch800 = liveBranch800.observe(hurtEntities.contains(living));
			if (liveBranch800.accept()) continue;
			Vector delta = living.getBoundingBox().getCenter().subtract(eye.toVector());
			var decision1201 = BloodGate.Torrent_throwAim_decision1.observe(BloodRules.surgecrest_candidate(delta.getX(), delta.getY(), delta.getZ(), look.getX(), look.getY(), look.getZ(), closest, distance));
			if (decision1201.probe == 2) decision1201 = decision1201.observe(opponent(living));
			if (decision1201.probe == 3) decision1201 = decision1201.observe(player.hasLineOfSight(living));
			if (decision1201.accept()) continue;
			target = living;
			closest = distance[0];
		}
		return target != null ? target.getLocation() : crosshairAim();
	}

	private Location crosshairAim() {
		return BlockSource.projectileBlockAim(player, range,
				layer -> layer.getBlock().getType() == Material.WATER && launchedBlocks.contains(layer));
	}

	private boolean advanceThrow() {
		if (stream.isEmpty() || !loaded(location)) return false;
		Location aim = throwAim();
		var gate2525 = BloodGate.Torrent_advanceThrow_gate1.observe(isRemoved());
		if (gate2525.probe == 2) gate2525 = gate2525.observe(aim == null);
		if (gate2525.probe == 3) gate2525 = gate2525.observe(aim.getWorld() != location.getWorld());
		if (gate2525.accept()) return false;
		double[] travel = new double[6];
		if (!BloodRules.tide_throw(location.getX(), location.getY(), location.getZ(),
				aim.getX(), aim.getY(), aim.getZ(), travel)) return false;
		Vector step = new Vector(travel[0], travel[1], travel[2]);
		Location next = location.clone();
		next.setX(travel[3]);
		next.setY(travel[4]);
		next.setZ(travel[5]);
		var gate2526 = BloodGate.Torrent_advanceThrow_gate2.observe(loaded(next));
		if (gate2526.probe == 2) gate2526 = gate2526.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
		if (gate2526.probe == 3) gate2526 = gate2526.observe(AirShield.blocksAttack(this, location, next));
		if (gate2526.probe == 4) gate2526 = gate2526.observe(isRemoved());
		if (gate2526.accept()) return false;
		Location caster = player.getLocation();
		var decision1202 = BloodGate.Torrent_advanceThrow_decision1.observe(BloodRules.tide_impact(location.getX() - caster.getX(), location.getY() - caster.getY(), location.getZ() - caster.getZ(), location.getX() - aim.getX(), location.getY() - aim.getY(), location.getZ() - aim.getZ(), range));
		if (decision1202.probe == 2) decision1202 = decision1202.observe(WaterSpout.clearTravelPath(location, step, .1));
		boolean impact = decision1202.accept();
		var decision1203 = BloodGate.Torrent_advanceThrow_decision2.observe(impact);
		if (decision1203.probe == 2) decision1203 = decision1203.observe(reactAt(next, step));
		boolean consumed = decision1203.accept();
		var decision1204 = BloodGate.Torrent_advanceThrow_decision3.observe(impact);
		if (decision1204.probe == 2) decision1204 = decision1204.observe(freeze);
		if (decision1204.probe == 3) decision1204 = decision1204.observe(detachFreeze(location));
		boolean detached = decision1204.accept();
		int motion = BloodRules.surgecrest_flight(impact, consumed, detached, isRemoved(), stream.size(), supplied, getRunningTicks(), travel);
		if (motion == -1) remove();
		if (motion <= 1) return motion == 1;
		if (motion == 2) {
			location = next;
			stream.addFirst(next.clone());
		}
		stream.removeLast();
		if (motion >= 4) {
			transition(BloodRules.SURGECREST_OP_REFUND, travel[1] != 0);
			return false;
		}
		if (!displayStream(launchedBlocks)) return false;
		if (travel[0] != 0) playWaterbendingSound(location);
		double[] directions = new double[3 * stream.size()];
		for (int i = 0; i < stream.size(); i++) {
			Location sample = stream.get(i);
			directions[3 * i] = sample.getX();
			directions[3 * i + 1] = sample.getY();
			directions[3 * i + 2] = sample.getZ();
		}
		if (!BloodRules.whirl_train(step.getX(), step.getY(), step.getZ(), directions)) return false;
		var touched = new java.util.HashSet<java.util.UUID>();
		for (int i = 0; i < stream.size(); i++) {
			Location point = stream.get(i);
			if (!loaded(point)) continue;
			TempBlock segment = TempBlock.get(point.getBlock());
			var gate2527 = BloodGate.Torrent_advanceThrow_gate3.observe(segment == null);
			if (gate2527.probe == 2) gate2527 = gate2527.observe(launchedBlocks.contains(segment));
			if (gate2527.probe == 3) gate2527 = gate2527.observe(segment.isExposed());
			if (gate2527.accept()) continue;
			var effectGate478 = BloodGate.Torrent_advanceThrow_effect1.observe(supplied);
			if (effectGate478.probe == 2) effectGate478 = effectGate478.observe(segment.getAbility().orElse(null) == this);
			if (effectGate478.accept()) TeamContact.sample(this, point);
			Vector direction = new Vector(directions[3 * i], directions[3 * i + 1], directions[3 * i + 2]);
			for (Entity entity : point.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(segment.getBlock()), GeneralMethods.getLivingEntityFilter())) {
				if (!(entity instanceof LivingEntity living)) continue;
				var liveBranch801 = BloodGate.Torrent_advanceThrow_branch1.observe(touched.contains(entity.getUniqueId()));
				if (liveBranch801.probe == 2) liveBranch801 = liveBranch801.observe(living.getWorld() != point.getWorld());
				if (liveBranch801.probe == 3) liveBranch801 = liveBranch801.observe(opponent(living));
				if (liveBranch801.probe == 4) liveBranch801 = liveBranch801.observe(WaterSpout.clearTravelPath(point, living.getBoundingBox().getCenter().subtract(point.toVector()), .1));
				if (liveBranch801.accept()) continue;
				touched.add(entity.getUniqueId());
				affect(entity, direction.clone());
				if (isRemoved()) return false;
			}
		}
		return true;
	}

	private static final int[] STREAM = new int[7];
	private static final int THAW_ORDER = BloodRules.spouting_stream(STREAM);

	/** Reuse the exact visible leases and skip blocked samples individually. Never borrow another cast's trail. */
	private boolean displayStream(ArrayList<TempBlock> visible) {
		Map<Block, TempBlock> previous = new HashMap<>();
		for (TempBlock layer : visible) previous.put(layer.getBlock(), layer);
		var frame = new java.util.LinkedHashMap<Block, TempBlock>();
		samples: for (Location point : stream) {
			if (!loaded(point)) continue;
			Block cell = point.getBlock();
			if (frame.containsKey(cell)) continue;
			boolean protectedCell = GeneralMethods.isRegionProtectedFromBuild(this, point);
			if (isRemoved()) return false;
			var gate2528 = BloodGate.Torrent_displayStream_gate1.observe(protectedCell);
			if (gate2528.probe == 2) gate2528 = gate2528.observe(loaded(point));
			if (gate2528.accept()) continue;
			TempBlock installed = previous.get(cell);
			for (int plan = STREAM[installed == null ? 0 : 1]; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.SPOUTING_OP_EXPOSED -> { if (!installed.isExposed()) continue samples; }
					case BloodRules.SPOUTING_OP_WET -> { if (cell.getType() != Material.WATER) continue samples; }
					case BloodRules.SPOUTING_OP_KEEP -> {
						previous.remove(cell);
						frame.put(cell, installed);
					}
					case BloodRules.SPOUTING_OP_TOUCH -> { if (!contactWater(cell)) continue samples; }
					case BloodRules.SPOUTING_OP_UNCLAIMED -> { if (TempBlock.isTempBlock(cell)) continue samples; }
					case BloodRules.SPOUTING_OP_RECOVERY -> { if (TempBlock.hasRecoveryRecord(cell)) continue samples; }
					case BloodRules.SPOUTING_OP_PASSAGE -> { if (!cell.isPassable()) continue samples; }
					case BloodRules.SPOUTING_OP_LAVA -> { if (cell.getType() == Material.LAVA) continue samples; }
					case BloodRules.SPOUTING_OP_TILE -> { if (cell.getState() instanceof org.bukkit.block.TileState) continue samples; }
					case BloodRules.SPOUTING_OP_CREATE -> {
						TempBlock water = new TempBlock(cell, Material.WATER.createBlockData(), this).setBendableSource(false);
						var gate2529 = BloodGate.Torrent_displayStream_gate2.observe(isRemoved());
						if (gate2529.probe == 2) gate2529 = gate2529.observe(water.isExposed());
						if (gate2529.accept()) {
							WaterSourceVolume.releaseLayer(water);
							if (isRemoved()) return false;
							continue samples;
						}
						// Register before the next protection callback can remove the cast.
						visible.add(water);
						frame.put(cell, water);
					}
					default -> throw new IllegalStateException("Unknown Torrent sample operation");
				}
			}
		}
		visible.clear();
		visible.addAll(frame.values());
		previous.values().forEach(WaterSourceVolume::releaseLayer);
		var decision1205 = BloodGate.Torrent_displayStream_decision1.observe(isRemoved());
		if (decision1205.probe == 2) decision1205 = decision1205.observe(visible.isEmpty());
		return decision1205.accept();
	}

	private boolean sameWorld(Location point) {
		return point != null && point.isWorldLoaded() && point.getWorld() == player.getWorld();
	}

	private boolean loaded(Location point) {
		if (!sameWorld(point)) return false;
		var world = player.getWorld();
		return point.getBlockY() >= world.getMinHeight()
				&& point.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private boolean opponent(LivingEntity victim) {
		var gate2530 = BloodGate.Torrent_opponent_gate1.observe(isRemoved());
		if (gate2530.probe == 2) gate2530 = gate2530.observe(victim == player);
		if (gate2530.probe == 3) gate2530 = gate2530.observe(victim.isValid());
		if (gate2530.probe == 4) gate2530 = gate2530.observe(victim.isDead());
		if (gate2530.probe == 5) gate2530 = gate2530.observe(victim.isInvulnerable());
		if (gate2530.probe == 6) gate2530 = gate2530.observe(victim instanceof org.bukkit.entity.ArmorStand);
		if (gate2530.probe == 7) gate2530 = gate2530.observe(victim.hasMetadata("BendingImmunity"));
		if (gate2530.probe == 8) gate2530 = gate2530.observe(BendingBoardManager.isTeammate(player, victim));
		if (gate2530.probe == 9) gate2530 = gate2530.observe(loaded(victim.getLocation()));
		if (gate2530.probe == 10) gate2530 = gate2530.observe(GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation()));
		if (gate2530.accept()) return false;
        if (!(victim instanceof Player target)) return true;
		var decision1206 = BloodGate.Torrent_opponent_decision1.observe(target.isOnline());
		if (decision1206.probe == 2) decision1206 = decision1206.observe(player.canSee(target));
		if (decision1206.probe == 3) decision1206 = decision1206.observe(target.getGameMode() != org.bukkit.GameMode.CREATIVE);
		if (decision1206.probe == 4) decision1206 = decision1206.observe(target.getGameMode() != org.bukkit.GameMode.SPECTATOR);
		if (decision1206.probe == 5) decision1206 = decision1206.observe(player.getWorld().getPVP());
		if (decision1206.probe == 6) decision1206 = decision1206.observe(Commands.invincible.contains(target.getName()));
		return decision1206.accept();
    }

    private void formRing() {
		double[] arc = new double[14];
		boolean complete = BloodRules.surgecrest_spin(startAngle, angle, arc);
		startAngle = arc[13];
		if (complete) transition(BloodRules.SURGECREST_OP_READY, false);
		angle = arc[0];
		Location eye = player.getEyeLocation();
		stream.clear();
		double[] pairs = new double[2 * (int) arc[1]];
		for (int i = 0; i < pairs.length; i += 2) {
			double phi = Math.toRadians(arc[2 + i / 2]);
			pairs[i] = Math.cos(phi);
			pairs[i+1] = Math.sin(phi);
		}
		if (pairs.length > 0) BloodRules.tentacle_path(radius, pairs);
		for (int i = 0; i < pairs.length; i += 2) stream.add(eye.clone().add(pairs[i], 0, pairs[i+1]));
		if (!displayStream(blocks)) return;
		var affected = new java.util.HashSet<java.util.UUID>();
		var entities = GeneralMethods.getEntitiesAroundPoint(this, eye, BloodRules.surgecrest_reach(radius, false, arc));
		for (Location point : stream) {
			if (!loaded(point)) continue;
			TempBlock layer = TempBlock.get(point.getBlock());
			var gate2531 = BloodGate.Torrent_formRing_gate1.observe(layer == null);
			if (gate2531.probe == 2) gate2531 = gate2531.observe(blocks.contains(layer));
			if (gate2531.probe == 3) gate2531 = gate2531.observe(layer.isExposed());
			if (gate2531.accept()) continue;
			var effectGate479 = BloodGate.Torrent_formRing_effect1.observe(formed);
			if (effectGate479.probe == 2) effectGate479 = effectGate479.observe(supplied);
			if (effectGate479.probe == 3) effectGate479 = effectGate479.observe(layer.getAbility().orElse(null) == this);
			if (effectGate479.accept()) TeamContact.sample(this, point);
			for (Entity entity : entities) {
				if (!(entity instanceof LivingEntity living)) continue;
				var liveBranch802 = BloodGate.Torrent_formRing_branch1.observe(entity.getWorld() != point.getWorld());
				if (liveBranch802.probe == 2) liveBranch802 = liveBranch802.observe(affected.contains(entity.getUniqueId()));
				if (liveBranch802.probe == 3) liveBranch802 = liveBranch802.observe(entity.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(layer.getBlock())));
				if (liveBranch802.probe == 4) liveBranch802 = liveBranch802.observe(WaterSpout.clearTravelPath(point, living.getBoundingBox().getCenter().subtract(point.toVector()), .1));
				if (liveBranch802.accept()) continue;
				affected.add(entity.getUniqueId());
				deflect(entity);
				if (isRemoved()) return;
			}
		}
	}

	private void clearRing() {
		stream.clear();
		for (final TempBlock block : this.blocks) {
			WaterSourceVolume.releaseLayer(block);
		}
		this.blocks.clear();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		WaterSourceVolume.releasePortable(this);
		super.remove();
		this.clearRing();
		for (final TempBlock block : this.launchedBlocks) {
			WaterSourceVolume.releaseLayer(block);
		}

		this.launchedBlocks.clear();
		if (this.source != null) {
			this.source.revertBlock();
		}

		if (frozenAt != 0) {
            FROZEN_BLOCKS.entrySet().stream().filter(entry -> entry.getValue().getRight() == getId())
                    .map(Map.Entry::getKey).toList().forEach(Torrent::thaw);
        }
        if (recoverOnEnd) returnWater(location);
    }

    private void returnWater(final Location location) {
        var gate2532 = BloodGate.Torrent_returnWater_gate1.observe(returnableWater);
        if (gate2532.probe == 2) gate2532 = gate2532.observe(location == null);
        if (gate2532.probe == 3) gate2532 = gate2532.observe(loaded(location));
        if (gate2532.probe == 4) gate2532 = gate2532.observe(GeneralMethods.isRegionProtectedFromBuild(this, location.clone()));
        // End and permission callbacks can move the caster or unload the return cell.
        if (gate2532.accept() || !loaded(location)) return;
        if (BloodRules.tentacle_refund(false, WaterReturn.canRefill(player), false, false) == 2) {
            transition(BloodRules.SURGECREST_OP_SURRENDER, false);
            new WaterReturn(player, location.getBlock());
        } else {
            WaterSourceVolume.recover(this, () -> loaded(location) && transition(BloodRules.SURGECREST_OP_SURRENDER, false));
        }
    }

    public static void create(final Player player) {
        var liveBranch803 = BloodGate.Torrent_create_branch1.observe(hasAbility(player, Torrent.class));
        if (liveBranch803.probe == 2) liveBranch803 = liveBranch803.observe(WaterReturn.hasPortableWater(player));
        if (liveBranch803.accept()) new Torrent(player);
    }

    private void use() {
		var decision1207 = BloodGate.Torrent_use_decision1.observe(launching);
		if (decision1207.probe == 2) decision1207 = decision1207.observe(launch);
		boolean thrown = decision1207.accept();
		int action = BloodRules.tentacle_use(launching, launch, thrown && bPlayer.canIcebend(),
				!thrown && player.getCurrentInput().isBackward());
		if (action == 1) transition(BloodRules.SURGECREST_OP_FREEZE, false);
		if (action >= 2) transition(BloodRules.SURGECREST_OP_QUEUE, action == 3);
	}

	private void deflect(final Entity entity) {
		if (!(entity instanceof LivingEntity living) || !opponent(living)) return;
		var gate2533 = BloodGate.Torrent_deflect_gate1.observe(DamageHandler.damageEntityConfirmed(living, this.deflectDamage, this));
		if (gate2533.probe == 2) gate2533 = gate2533.observe(opponent(living));
		if (gate2533.accept()) return;

		var delta = living.getLocation().toVector().subtract(this.player.getLocation().toVector()).setY(0);
		double angle = Math.toRadians(settings[4]);
		double[] push = new double[2];
		if (BloodRules.torrent_push(delta.getX(), delta.getZ(), Math.cos(angle), Math.sin(angle), knockback, true, push)) {
			Vector motion = living.getVelocity().setX(push[0]).setZ(push[1]);
			if (moveTarget(living, motion)) living.setFallDistance(0);
		}
		AirAbility.breakBreathbendingHold(living);
	}

	private boolean moveTarget(LivingEntity victim, Vector motion) {
		return GeneralMethods.trySetVelocity(this, victim, motion, (target, actual) ->
				target == victim && opponent(victim) && Double.isFinite(actual.lengthSquared())
				&& loaded(victim.getLocation().add(actual))
				&& !GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation().add(actual)));
	}

	private void affect(final Entity entity, final Vector direction) {
		if (entity.getEntityId() == this.player.getEntityId()) {
			return;
		}
		var gate2534 = BloodGate.Torrent_affect_gate1.observe(GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()));
		if (gate2534.probe == 2) gate2534 = gate2534.observe(entity instanceof Player);
		if (gate2534.probe == 3) gate2534 = gate2534.observe(Commands.invincible.contains(((Player) entity).getName()));
		if (gate2534.accept()) {
			return;
		}
		double cap = this.knockup;
		if (!(entity instanceof LivingEntity living) || !opponent(living)) return;
		double[] push = new double[3];
		if (BloodRules.tide_force(freeze, direction.getX(), direction.getY(), direction.getZ(), cap, knockback, push)) {
			moveTarget(living, new Vector(push[0], push[1], push[2]));
			if (!opponent(living)) return;
		}
        long now = getRunningTicks();
        TorrentHit previous = trainHits.get(entity.getUniqueId());
        int count = previous == null ? 0 : previous.count();
        int nextCount = BloodRules.surgecrest_hit(now, previous == null ? now : previous.time(), count, maxHits,
                getConfig().getLong("Abilities.Water.Torrent.HitInterval", BloodTuning.Read_Water_Torrent_HitInterval),
                this.damage, this.successiveDamage, push);
        if (nextCount == 0) return;
		boolean confirmed = DamageHandler.rapidDamage(living, push[0], this);
		var gate2535 = BloodGate.Torrent_affect_gate2.observe(confirmed);
		if (gate2535.probe == 2) gate2535 = gate2535.observe(isRemoved());
		if (gate2535.accept()) return;
        trainHits.put(entity.getUniqueId(), new TorrentHit(now, nextCount));
        AirAbility.breakBreathbendingHold(entity);
    }

	public static void progressAllCleanup() {
		for (final TempBlock block : FROZEN_BLOCKS.keySet()) {
			final Player player = FROZEN_BLOCKS.get(block).getLeft();
			final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			var decision1208 = BloodGate.Torrent_progressAllCleanup_decision1.observe(bPlayer != null);
			if (decision1208.probe == 2) decision1208 = decision1208.observe(block.isExposed());
			if (decision1208.probe == 3) decision1208 = decision1208.observe(block.getBlock().getType() == Material.ICE);
			if (decision1208.probe == 4) decision1208 = decision1208.observe(player.isOnline());
			if (decision1208.probe == 5) decision1208 = decision1208.observe(block.getBlock().getWorld() == player.getWorld());
			boolean valid = decision1208.accept();
			var liveBranch804 = BloodGate.Torrent_progressAllCleanup_branch1.observe(BloodRules.surgecrest_cleanup(valid, valid ? block.getLocation().distanceSquared(player.getLocation()) : 0, CLEANUP_RANGE));
			if (liveBranch804.probe == 2) liveBranch804 = liveBranch804.observe(bPlayer.canBendIgnoreBindsCooldowns(getAbility("Torrent")));
			if (liveBranch804.accept()) thaw(block);
		}
	}

	public static void thaw(final Block block) {
		if (TempBlock.isTempBlock(block)) {
			final TempBlock tblock = TempBlock.get(block);
			if (FROZEN_BLOCKS.containsKey(tblock)) {
				thaw(tblock);
			}
		}
	}

	public static void thaw(final TempBlock block) {
		if (FROZEN_BLOCKS.remove(block) != null) WaterSourceVolume.releaseLayer(block);
	}

	/**
	 * Thaws the entire mass of ice created by a torrent that the given block is
	 * part of
	 *
	 * @param origin part of the ice mass created by a torrent
	 */
	public static void massThaw(final TempBlock origin) {
		if (FROZEN_BLOCKS.containsKey(origin)) {
			final Player creator = FROZEN_BLOCKS.get(origin).getLeft();
			final int id = FROZEN_BLOCKS.get(origin).getRight();

			for (int plan = THAW_ORDER; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.SPOUTING_OP_MASS -> {
						for (TempBlock tb : FROZEN_BLOCKS.keySet()) {
							if (tb.equals(origin)) continue;
							Player check = FROZEN_BLOCKS.get(tb).getLeft();
							int id2 = FROZEN_BLOCKS.get(tb).getRight();
							int match = (creator.equals(check) ? 1 : 0) | (id == id2 ? 2 : 0);
							if (STREAM[3 + match] != 0) thaw(tb);
						}
					}
					case BloodRules.SPOUTING_OP_ORIGIN -> thaw(origin);
					default -> throw new IllegalStateException("Unknown Torrent thaw operation");
				}
			}
		}
	}

	public static boolean canThaw(final Block block) {
		if (TempBlock.isTempBlock(block)) {
			final TempBlock tblock = TempBlock.get(block);
			return !FROZEN_BLOCKS.containsKey(tblock);
		}
		return true;
	}

	public static void removeCleanup() {
		for (final TempBlock block : FROZEN_BLOCKS.keySet()) {
			thaw(block);
		}
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final Torrent torrent = getAbility(player, Torrent.class);
		if (torrent != null) {
			if (torrent.sourceBlock == null) {
				return false;
			}
			if (torrent.sourceBlock.equals(block)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public String getName() {
		return "Torrent";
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
		return com.projectsevenhavens.util.BloodCatalog.Torrent.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Torrent.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return (control() & 8) != 0;
	}

	@Override
	public boolean allowBreakPlants() {
		return com.projectsevenhavens.util.BloodCatalog.Torrent.allowBreakPlants;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (int plan = STREAM[2]; plan != 0; plan >>>= 4) {
			var layers = switch (plan & 15) {
				case BloodRules.SPOUTING_OP_RING -> blocks;
				case BloodRules.SPOUTING_OP_TRAIL -> launchedBlocks;
				default -> throw new IllegalStateException("Unknown Torrent collision source");
			};
			for (TempBlock layer : layers) if (layer.isExposed()) locations.add(layer.getLocation());
		}
		return locations;
	}

	public boolean isSourceSelected() {
		return this.sourceSelected;
	}

	public void setSourceSelected(final boolean sourceSelected) {
		this.sourceSelected = sourceSelected;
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

	public boolean isFormed() {
		return this.formed;
	}

	public void setFormed(final boolean formed) {
		this.formed = formed;
	}

	public boolean isLaunch() {
		return this.launch;
	}

	public void setLaunch(final boolean launch) {
		this.launch = launch;
	}

	public boolean isLaunching() {
		return this.launching;
	}

	public void setLaunching(final boolean launching) {
		this.launching = launching;
	}

	public boolean isFreeze() {
		return this.freeze;
	}

	public void setFreeze(final boolean freeze) {
		this.freeze = freeze;
	}

	public int getLayer() {
		return this.layer;
	}

	public void setLayer(final int layer) {
		this.layer = layer;
	}

	public int getMaxLayer() {
		return this.maxLayer;
	}

	public void setMaxLayer(final int maxLayer) {
		this.maxLayer = maxLayer;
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

	public double getStartAngle() {
		return this.startAngle;
	}

	public void setStartAngle(final double startAngle) {
		this.startAngle = startAngle;
	}

	public double getAngle() {
		return this.angle;
	}

	public void setAngle(final double angle) {
		this.angle = angle;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getPush() {
		return this.knockback;
	}

	public void setPush(final double push) {
		this.knockback = push;
	}

	public double getMaxUpwardForce() {
		return this.knockup;
	}

	public void setMaxUpwardForce(final double maxUpwardForce) {
		this.knockup = maxUpwardForce;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getDeflectDamage() {
		return this.deflectDamage;
	}

	public void setDeflectDamage(final double deflectDamage) {
		this.deflectDamage = deflectDamage;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public TempBlock getSource() {
		return this.source;
	}

	public void setSource(final TempBlock source) {
		this.source = source;
	}

	public ArrayList<TempBlock> getBlocks() {
		return this.blocks;
	}

	public void setBlocks(final ArrayList<TempBlock> blocks) {
		this.blocks = blocks;
	}

	public static double getCleanupRange() {
		return CLEANUP_RANGE;
	}

	public static boolean ownsFrozen(TempBlock layer) {
		var policy = BloodGate.Torrent_ownsFrozen;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> layer != null;
		        case 2 -> FROZEN_BLOCKS.containsKey(layer);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static Map<TempBlock, Player> getFrozenBlocks() {
		final Map<TempBlock, Player> blocks = new HashMap<>();
		for (final TempBlock tb : FROZEN_BLOCKS.keySet()) {
			blocks.put(tb, FROZEN_BLOCKS.get(tb).getLeft());
		}
		return blocks;
	}

	public ArrayList<TempBlock> getLaunchedBlocks() {
		return this.launchedBlocks;
	}

	public ArrayList<Entity> getHurtEntities() {
		return this.hurtEntities;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return switch ((control() >>> 4) & 3) {
            case 1 -> ElementalPart.WATER_SHOT;
            case 2 -> ElementalPart.ICE;
            case 3 -> ElementalPart.WATER;
            default -> ElementalPart.NONE;
        };
    }
}
