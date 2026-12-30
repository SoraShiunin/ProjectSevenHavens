package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;

public class EarthSmash extends EarthAbility {

	public static enum State {
		START, LIFTING, LIFTED, GRABBED, SHOT, FLYING, REMOVED
	}

	@Attribute("AllowGrab")
	private boolean allowGrab;
	@Attribute("AllowFlight")
	private boolean allowFlight;
	private int animationCounter;
	private int progressCounter;
	int castSlot;
	private boolean requestedLift;

	private static final State[] STATES = State.values();
	private static final int[] MODES = new int[STATES.length];
	private static final int[] MATERIALS;
	private static final long[] BOARDING = new long[STATES.length * 2];
	private static final double SUPPORT_DEPTH;
	private static final int SLOT = 1, SUSTAIN = 2, HELD = 4, RIDING = 8, LAUNCHED = 16, STARTING = 64, RAISING = 128;

	static {
		Material[] types = Material.values();
		MATERIALS = new int[types.length];
		for (Material type : types) MATERIALS[type.ordinal()] = materialKind(type);
		if (!BloodRules.landslide_modes(MODES, MATERIALS)) throw new IllegalStateException("Incomplete boulder policy");
		SUPPORT_DEPTH = BloodRules.hardstone_board(MODES, BOARDING);
	}

	private boolean hasMode(int flag) {
		var policy = BloodGate.EarthSmash_hasMode;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> state != null;
		        case 2 -> (MODES[state.ordinal()] & flag) != 0;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	boolean tiedToSlot() {
		return hasMode(SLOT);
	}

	void releaseInput() {
		switch (BloodRules.rocks_smash_release(state == null ? -1 : state.ordinal(), getRunningTicks(), chargeTime)) {
			case -1 -> remove();
			case 1 -> requestedLift = true;
			case 2 -> state = State.LIFTED;
		}
	}
	private int requiredBendableBlocks;
	private int maxBlocksToPassThrough;
	private long delay;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.CHARGE_DURATION)
	private long chargeTime;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute("Flight" + Attribute.DURATION)
	private long flightDuration;
	private long flightStartTime;
	private long flightStartedTick;
	private long shootAnimationInterval;
	private final long[] shotSchedule = new long[1];
	private final double[] rideHeight = new double[1];
	private long flightAnimationInterval;
	private long liftAnimationInterval;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute("GrabRange")
	private double grabRange;
	@Attribute("ShootRange")
	private double shootRange;
	@Attribute("Min" + Attribute.DAMAGE)
	private double minDamage;
	@Attribute(Attribute.DAMAGE)
	private double maxDamage;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	@Attribute(Attribute.KNOCKUP)
	private double knockup;
	private double liftKnockup;
	private double liftRange;
	@Attribute(Attribute.SPEED)
	private double flightSpeed;
	private double grabbedDistance;
	private double grabDetectionRadius;
	private double hitRadius;
	private double flightDetectionRadius;
	private State state;
	private Block origin;
	private Location location;
	private Location destination;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BlockRepresenter> currentBlocks;
	private ArrayList<TempBlock> affectedBlocks;
    private final List<TempBlock> excavated = new ArrayList<>();
    private boolean liftedSource;

	private enum CastAction {
        IGNORE, FIND_RIDE, FIND_GRAB, START, THROW, BOARD, RIDE, GRAB, PAY_RIDE, PAY_GRAB;
        static final CastAction[] PLAN = values();
    }

    private enum Frame {
        WAIT, CHARGE, READY, SELECT, LIFT, GRAB, SHOT, RIDE, RELEASE, REMOVE;
        static final Frame[] PLAN = values();
    }

    public EarthSmash(final Player player, final ClickType type) {
		super(player);

		this.state = State.START;
		this.requiredBendableBlocks = getConfig().getInt("Abilities.Earth.EarthSmash.RequiredBendableBlocks");
		this.maxBlocksToPassThrough = getConfig().getInt("Abilities.Earth.EarthSmash.MaxBlocksToPassThrough");
		this.setFields();
		this.affectedEntities = new ArrayList<>();
		this.currentBlocks = new ArrayList<>();
		this.affectedBlocks = new ArrayList<>();

		var decision453 = BloodGate.EarthSmash_EarthSmash_decision1.observe(type == ClickType.SHIFT_UP);
		if (decision453.probe == 2) decision453 = decision453.observe(type == ClickType.LEFT_CLICK);
		if (decision453.probe == 3) decision453 = decision453.observe(type == ClickType.RIGHT_CLICK);
		if (decision453.probe == 4) decision453 = decision453.observe(player.isSneaking());
		boolean sneaking = decision453.accept();
        int[] transfer = new int[3];
        CastAction action = CastAction.PLAN[BloodRules.landslide_input(type == null ? -1 : type.ordinal(), sneaking, 0, false, false, transfer)];
        EarthSmash target = null;
        while (action == CastAction.FIND_RIDE || action == CastAction.FIND_GRAB) {
            boolean feet = action == CastAction.FIND_RIDE;
            target = feet ? flyingInSmashCheck(player) : aimingAtSmashCheck(player);
            var decision454 = BloodGate.EarthSmash_EarthSmash_decision2.observe(target != null);
            if (decision454.probe == 2) decision454 = decision454.observe(bPlayer.canBendIgnoreCooldowns(this));
            if (decision454.probe == 3) decision454 = decision454.observe(canTake(target));
            boolean eligible = decision454.accept();
            action = CastAction.PLAN[BloodRules.landslide_input(0, false, feet ? 1 : 2, eligible,
                    eligible && target.player == player, transfer)];
        }
        var gate726 = BloodGate.EarthSmash_EarthSmash_gate1.observe(transfer[0] != 0);
        if (gate726.probe == 2) gate726 = gate726.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        if (gate726.accept()) return;
        switch (action) {
            case RIDE, PAY_RIDE, GRAB, PAY_GRAB -> {
                boolean grab = transfer[2] != 0;
                if (grab) target.affectedEntities.clear();
                target.state = STATES[transfer[1]];
                if (grab) {
                    target.grabbedDistance = 0;
                    if (target.location.getWorld().equals(player.getWorld())) {
                        Location at = target.location, eye = player.getEyeLocation();
                        target.grabbedDistance = BloodRules.landslide_range(at.getX(), at.getY(), at.getZ(), eye.getX(), eye.getY(), eye.getZ());
                    }
                }
                target.setPlayer(player);
                target.setFields();
                if (!grab) target.setFlightStartTime(System.currentTimeMillis());
            }
            case START -> { if (bPlayer.canBend(this)) start(false); }
            case THROW -> {
                for (EarthSmash held : getAbilities(EarthSmash.class)) {
                    var gate727 = BloodGate.EarthSmash_EarthSmash_gate2.observe(held.hasMode(HELD));
                    if (gate727.probe == 2) gate727 = gate727.observe(held.player != player);
                    if (gate727.accept()) continue;
                    if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(held, "Throw")) return;
                    held.state = STATES[transfer[1]];
                    int radius = BloodRules.landslide_throw(held.getRunningTicks(), held.shotSchedule);
                    held.delay = held.shotSchedule[0];
                    held.destination = GeneralMethods.pointAhead(player, held.shootRange);
                    held.location.getWorld().playEffect(held.location, Effect.GHAST_SHOOT, 0, radius);
                }
            }
            case BOARD -> {
                for (EarthSmash held : getAbilities(player, EarthSmash.class)) {
                    var gate728 = BloodGate.EarthSmash_EarthSmash_gate3.observe(held.hasMode(HELD));
                    if (gate728.probe == 2) gate728 = gate728.observe(held.allowFlight);
                    if (gate728.accept()) continue;
                    held.board();
                    return;
                }
            }
            default -> {}
        }
    }

    public void setFields() {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(this.player);
		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		this.shootAnimationInterval = getConfig().getLong("Abilities.Earth.EarthSmash.Shoot.AnimationInterval");
		this.flightAnimationInterval = getConfig().getLong("Abilities.Earth.EarthSmash.Flight.AnimationInterval");
		this.liftAnimationInterval = getConfig().getLong("Abilities.Earth.EarthSmash.LiftAnimationInterval");
		this.grabDetectionRadius = getConfig().getDouble("Abilities.Earth.EarthSmash.Grab.DetectionRadius");
		this.flightDetectionRadius = getConfig().getDouble("Abilities.Earth.EarthSmash.Flight.DetectionRadius");
		this.hitRadius = getConfig().getDouble("Abilities.Earth.EarthSmash.Shoot.CollisionRadius");
		this.allowGrab = getConfig().getBoolean("Abilities.Earth.EarthSmash.Grab.Enabled");
		this.allowFlight = getConfig().getBoolean("Abilities.Earth.EarthSmash.Flight.Enabled");
		this.selectRange = getConfig().getDouble("Abilities.Earth.EarthSmash.SelectRange");
		this.grabRange = getConfig().getDouble("Abilities.Earth.EarthSmash.Grab.Range");
		this.shootRange = getConfig().getDouble("Abilities.Earth.EarthSmash.Shoot.Range");
		this.minDamage = getConfig().getDouble("Abilities.Earth.EarthSmash.MinimumDamage");
		this.maxDamage = getConfig().getDouble("Abilities.Earth.EarthSmash.MaximumDamage");
		this.knockback = getConfig().getDouble("Abilities.Earth.EarthSmash.Knockback");
		this.knockup = getConfig().getDouble("Abilities.Earth.EarthSmash.Knockup");
		this.liftKnockup = getConfig().getDouble("Abilities.Earth.EarthSmash.Lift.Knockup");
		this.liftRange = getConfig().getDouble("Abilities.Earth.EarthSmash.Lift.Range");
		this.flightSpeed = getConfig().getDouble("Abilities.Earth.EarthSmash.Flight.Speed");
		this.chargeTime = getConfig().getLong("Abilities.Earth.EarthSmash.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthSmash.Cooldown");
		this.flightDuration = getConfig().getLong("Abilities.Earth.EarthSmash.Flight.Duration");
		this.duration = getConfig().getLong("Abilities.Earth.EarthSmash.Duration");
	}

	@Override
    public boolean consumesSustainedStamina() { return BloodGate.EarthSmash_consumesSustainedStamina.observe(hasMode(SUSTAIN)).accept();
    }

    @Override
	public void progress() {
		this.progressCounter++;
		int phase = BloodRules.rocks_smash_phase(state == null ? -1 : state.ordinal(), getRunningTicks(), duration);
		if (phase < 0) { remove(); return; }

        boolean preparing = phase == 1;
        boolean steering = phase == 2;
        var gate729 = BloodGate.EarthSmash_progress_gate1.observe(phase > 0);
        if (gate729.probe == 2) gate729 = gate729.observe(castSlot != bPlayer.getCurrentSlot() + 1);
        if (gate729.probe == 3) gate729 = gate729.observe(preparing);
        if (gate729.probe == 4) gate729 = gate729.observe(bPlayer.canBend(this));
        if (gate729.probe == 5) gate729 = gate729.observe(steering);
        if (gate729.probe == 6) gate729 = gate729.observe(bPlayer.canBendIgnoreCooldowns(this));
        if (gate729.probe == 7) gate729 = gate729.observe(hasMode(RIDING));
        if (gate729.probe == 8) gate729 = gate729.observe(EarthInput.bound(player, castSlot, getName()));
        if (gate729.probe == 9) gate729 = gate729.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate729.probe == 10) gate729 = gate729.observe(location != null);
        if (gate729.probe == 11) gate729 = gate729.observe(location.getWorld() != player.getWorld());
        if (gate729.probe == 12) gate729 = gate729.observe(EarthAim.loaded(location));
        if (gate729.probe == 13) gate729 = gate729.observe(GeneralMethods.isRegionProtectedFromBuild(this, location));
        if (gate729.accept()) {
            remove();
            return;
        }
		long age = getRunningTicks();
        var decision455 = BloodGate.EarthSmash_progress_decision1.observe(hasMode(HELD | RIDING));
        if (decision455.probe == 2) decision455 = decision455.observe(hasMode(STARTING));
        if (decision455.probe == 3) decision455 = decision455.observe(progressCounter > StoneCast.CHARGE_GRACE);
        if (decision455.probe == 4) decision455 = decision455.observe(requestedLift);
        if (decision455.probe == 5) decision455 = decision455.observe(player.isSneaking());
        boolean sneak = decision455.accept();
        Frame action = Frame.PLAN[BloodRules.smash_frame(state == null ? -1 : state.ordinal(),
                progressCounter, requestedLift, sneak, age, chargeTime, animationCounter, delay,
                liftAnimationInterval, shootAnimationInterval, flightStartedTick, flightDuration,
                flightAnimationInterval, shotSchedule)];
        switch (action) {
            case WAIT -> {}
            case REMOVE -> remove();
            case RELEASE -> state = State.LIFTED;
            case CHARGE, READY -> ChargeParticles.gather(GeneralMethods.pointAhead(player, 1.2).subtract(0, .35, 0),
                    age, CastTiming.ticksFromMillis(chargeTime), action == Frame.READY, 5,
                    at -> at.getWorld().spawnParticle(Particle.SMOKE, at, 1, .01, .01, .01, 0, null, true));
            case SELECT -> {
                origin = EarthAim.resolve(this, selectRange, StoneCast.QUARRY_CANDIDATES, this::canLiftNearby);
                var gate730 = BloodGate.EarthSmash_progress_gate2.observe(origin == null);
                if (gate730.probe == 2) gate730 = gate730.observe(eligibleSource(origin));
                if (gate730.accept()) { remove(); return; }
                location = origin.getLocation();
                state = State.LIFTING;
                minDamage = applyMetalPowerFactor(minDamage, origin);
                maxDamage = applyMetalPowerFactor(maxDamage, origin);
            }
            case LIFT -> { delay = shotSchedule[0]; animateLift(); }
            case GRAB -> moveHeld();
            case SHOT -> { delay = shotSchedule[0]; advanceShot(); }
            case RIDE -> { delay = shotSchedule[0]; advanceRide(); }
        }
    }

    private void moveHeld() {
        final Location oldLoc = this.location.clone();
        Location aim = GeneralMethods.pointAhead(player, grabbedDistance);
        double[] point = new double[6];
        BloodRules.landslide_grab(location.getX(), location.getY(), location.getZ(), aim.getX(), aim.getY(), aim.getZ(),
                oldLoc.getX(), oldLoc.getY(), oldLoc.getZ(), point);
        Location next = oldLoc.clone();
        next.setX(point[0]);
        next.setY(point[1]);
        next.setZ(point[2]);
        if (oldLoc.getBlock().equals(next.getBlock())) {
            checkRemainingBlocks();
            if (currentBlocks.isEmpty()) remove();
            else location = next;
            return;
        }
        revert();
        if (canFit(next)) location = next;
        this.draw();
        return;
    }

    private void advanceShot() {
        if (GeneralMethods.isRegionProtectedFromBuild(this, this.location)) {
            this.remove();
            return;
        }

        this.revert();
        double[] point = new double[6];
        boolean travelling = BloodRules.blast_motion(location.getX(), location.getY(), location.getZ(),
                destination.getX(), destination.getY(), destination.getZ(), false, true, point);
        Vector motion = new Vector(point[3], point[4], point[5]);
        location.setX(point[0]);
        location.setY(point[1]);
        location.setZ(point[2]);
        if (!travelling) {
            this.remove();
            return;
        }

        final List<Block> shotPieces = currentBlocks.stream().map(this::shotPieceCell).toList();
        final EarthSmash clash = overlappingSmash(shotPieces);
        final var footprint = new HashSet<>(getBlocks());
        footprint.addAll(shotPieces);
        if (footprint.stream().anyMatch(cell -> !loadedShotCell(cell.getLocation())
                || GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())
                || cell.getState() instanceof org.bukkit.block.TileState)) {
            remove();
            return;
        }
        // Only a surviving thrown piece can hit a pillar. Check before foreign terrain stops the shot.
        if (TeamLinks.partner(player.getUniqueId()) != null) {
            for (Block cell : shotPieces) {
                var gate731 = BloodGate.EarthSmash_advanceShot_gate1.observe(cell.getType().isSolid());
                if (gate731.probe == 2) gate731 = gate731.observe(TeamContact.sample(this, cell.getLocation().add(.5, .5, .5)));
                if (gate731.accept()) {
                    remove();
                    return;
                }
            }
        }
        if (footprint.stream().anyMatch(cell -> foreignTemporary(cell) && (clash == null || !shotPieces.contains(cell)
                        || !clash.occupiesBoulderCell(cell)))) {
            remove();
            return;
        }
        int[] contacts = new int[Math.max(1, currentBlocks.size())];
        int index = 0;
        for (BlockRepresenter piece : currentBlocks) {
            Block cell = shotPieceCell(piece);
            var effectGate125 = BloodGate.EarthSmash_advanceShot_effect1.observe(clash == null);
            if (effectGate125.probe == 2) effectGate125 = effectGate125.observe(clash.occupiesBoulderCell(cell));
            if (effectGate125.probe == 3) effectGate125 = effectGate125.observe(cell.isPassable());
            if (effectGate125.probe == 4) effectGate125 = effectGate125.observe(cell.isLiquid());
            if (effectGate125.accept())
                contacts[index] = 1;
            index++;
        }
        int[] report = new int[1];
        int impact = BloodRules.landslide_impact(maxBlocksToPassThrough, currentBlocks.size(), clash != null, contacts, report);
        var obstructed = new ArrayList<BlockRepresenter>(report[0]);
        for (int i = 0; i < report[0]; i++) obstructed.add(currentBlocks.get(contacts[i]));
        if (impact != 0) currentBlocks.removeAll(obstructed);
        var gate732 = BloodGate.EarthSmash_advanceShot_gate2.observe(impact < 2);
        if (gate732.probe == 2) gate732 = gate732.observe(currentBlocks.isEmpty());
        if (gate732.accept()) {
            stopOnObstruction(obstructed, motion);
            return;
        }
        if (ContactFields.intercept(this, location, elementAt(location), motion)) { remove(); return; }
        this.shootingCollisionDetection();
        if (impact == 3) {
            if (!isRemoved() && canClashWith(clash) && currentBlocks.stream()
                    .map(this::shotPieceCell).anyMatch(cell -> loadedShotCell(cell.getLocation())
                            && !GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())
                            && clash.occupiesBoulderCell(cell))) {
                breakAgainst(clash);
                return;
            }
            if (!isRemoved()) remove();
            return;
        }
        this.draw();
        if (!isRemoved()) this.smashToSmashCollisionDetection();
    }

    private void advanceRide() {
        revert();
        Location next = groundStep();
        var effectGate126 = BloodGate.EarthSmash_advanceRide_effect1.observe(canFit(next));
        if (effectGate126.probe == 2) effectGate126 = effectGate126.observe(clearSeat(next));
        if (effectGate126.accept()) location = next;
        draw();
        if (isRemoved()) return;
        Location at = location, feet = player.getLocation();
        double[] seatMotion = new double[3];
        if (BloodRules.landslide_follow(at.getX(), at.getBlockY(), at.getZ(), feet.getX(), feet.getY(), feet.getZ(), seatMotion))
            applyBoulderImpulse(player, new Vector(seatMotion[0], seatMotion[1], seatMotion[2]));
    }

    private static Location boulderPoint(Location center, double[] coordinates, int offset) {
        Location point = center.clone();
        point.setX(coordinates[offset]);
        point.setY(coordinates[offset + 1]);
        point.setZ(coordinates[offset + 2]);
        return point;
    }

    private static Location seat(Location center) {
        double[] probes = new double[27];
        BloodRules.landslide_seat(center.getX(), center.getBlockY(), center.getZ(), probes);
        return boulderPoint(center, probes, 24);
    }

    private boolean clearSeat(Location center) {
        double[] probes = new double[27];
        Location original = center.clone();
        int end = BloodRules.landslide_seat(center.getX(), center.getBlockY(), center.getZ(), probes);
        for (int i = 0; i < end; i += 3) {
            Location point = boulderPoint(original, probes, i);
            var gate733 = BloodGate.EarthSmash_clearSeat_gate1.observe(EarthAim.loaded(point));
            if (gate733.probe == 2) gate733 = gate733.observe(point.getWorld().getWorldBorder().isInside(point));
            if (gate733.probe == 3) gate733 = gate733.observe(point.getBlock().isPassable());
            if (gate733.probe == 4) gate733 = gate733.observe(point.getBlock().isLiquid());
            if (gate733.probe == 5) gate733 = gate733.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
            if (gate733.accept()) return false;
        }
        return !isRemoved();
	}

	private void board() {
		var gate734 = BloodGate.EarthSmash_board_gate1.observe(bPlayer.canBendIgnoreCooldowns(this));
		if (gate734.probe == 2) gate734 = gate734.observe(castSlot != bPlayer.getCurrentSlot() + 1);
		if (gate734.probe == 3) gate734 = gate734.observe(location == null);
		if (gate734.probe == 4) gate734 = gate734.observe(location.getWorld() != player.getWorld());
		if (gate734.probe == 5) gate734 = gate734.observe(clearSeat(location));
		if (gate734.accept()) return;
		Location target = seat(location);
		target.setDirection(GeneralMethods.getBendingEye(player).getDirection());
		var gate735 = BloodGate.EarthSmash_board_gate2.observe(player.teleport(target));
		if (gate735.probe == 2) gate735 = gate735.observe(hasMode(HELD));
		if (gate735.probe == 3) gate735 = gate735.observe(isRemoved());
		if (gate735.probe == 4) gate735 = gate735.observe(player.getWorld() != target.getWorld());
		if (gate735.probe == 5) gate735 = gate735.observe(player.getLocation().distanceSquared(target) > StoneCast.ANCHOR_DRIFT_SQ);
		if (gate735.probe == 6) gate735 = gate735.observe(player.isSneaking());
		if (gate735.probe == 7) gate735 = gate735.observe(clearSeat(location));
		if (gate735.accept()) return;
		state = State.FLYING;
		setFlightStartTime(System.currentTimeMillis());
	}

	private boolean canFit(Location center) {
		for (BlockRepresenter piece : currentBlocks) {
			Location at = center.clone().add(piece.x, piece.y, piece.z);
			var gate736 = BloodGate.EarthSmash_canFit_gate1.observe(EarthAim.loaded(at));
			if (gate736.probe == 2) gate736 = gate736.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
			if (gate736.accept()) return false;
			Block cell = at.getBlock();
			var gate737 = BloodGate.EarthSmash_canFit_gate2.observe(cell.isPassable());
			if (gate737.probe == 2) gate737 = gate737.observe(cell.isLiquid());
			if (gate737.probe == 3) gate737 = gate737.observe(isWater(cell.getBlockData()));
			if (gate737.probe == 4) gate737 = gate737.observe(foreignTemporary(cell));
			if (gate737.probe == 5) gate737 = gate737.observe(cell.getState() instanceof org.bukkit.block.TileState);
			if (gate737.probe == 6) gate737 = gate737.observe(getPreventEarthbendingBlocks().contains(cell));
			if (gate737.accept()) return false;
		}
		var decision456 = BloodGate.EarthSmash_canFit_decision1.observe(isRemoved());
		if (decision456.probe == 2) decision456 = decision456.observe(currentBlocks.isEmpty());
		return decision456.accept();
	}

	// Use only the lowest surviving piece per column. A hollow pit must not pull the rim through intact terrain.
	private double supportHeight(Location center, BlockRepresenter[] feet) {
		int[] contacts = new int[feet.length * 2];
		double[] scan = new double[66];
		int used = 0;
		for (BlockRepresenter foot : feet) {
			if (foot == null) continue;
			Location sample = center.clone();
			int end = BloodRules.landslide_support(center.getX(), center.getY(), center.getZ(),
					foot.x, foot.y, foot.z, center.getWorld().getMinHeight(), scan);
			sample.setX(scan[0]);
			sample.setZ(scan[1]);
			for (int p = 2; p < end; p++) {
				sample.setY(scan[p]);
				if (!EarthAim.loaded(sample)) return Double.NaN;
				Block below = sample.getBlock();
				var gate738 = BloodGate.EarthSmash_supportHeight_gate1.observe(below.getType().isSolid());
				if (gate738.probe == 2) gate738 = gate738.observe(below.isPassable());
				if (gate738.probe == 3) gate738 = gate738.observe(below.isLiquid());
				if (gate738.accept()) continue;
				if (GeneralMethods.isRegionProtectedFromBuild(this, sample)) return Double.NaN;
				contacts[used++] = below.getY();
                contacts[used++] = foot.y;
				break;
			}
		}
		return BloodRules.smash_altitude(center.getY(), contacts, used);
	}

	private Location groundStep() {
		int[] pieces = new int[currentBlocks.size() * 3];
		int cursor = 0;
		for (BlockRepresenter piece : currentBlocks) {
			pieces[cursor++] = piece.x;
			pieces[cursor++] = piece.y;
			pieces[cursor++] = piece.z;
		}
		int[] columns = new int[9];
		double[] target = new double[2];
		Location eye = GeneralMethods.getBendingEye(player);
		Vector look = eye.getDirection();
		if (!BloodRules.blast_steer(pieces, eye.getX(), eye.getZ(), look.getX(), look.getZ(),
				location.getX(), location.getZ(), flightSpeed, columns, target)) return location;
		BlockRepresenter[] feet = new BlockRepresenter[9];
		for (int i = 0; i < columns.length; ++i) {
			if (columns[i] >= 0) feet[i] = currentBlocks.get(columns[i]);
		}
		Location next = location.clone();
		next.setX(target[0]);
		next.setZ(target[1]);
		int action = BloodRules.rock_ground(supportHeight(location, feet), supportHeight(next, feet),
				location.getY(), rideHeight);
		if (action == 0) return location;
		if (action == 1) return location.clone().add(0, rideHeight[0], 0);
		next.setY(rideHeight[0]);
		return next;
	}

	private record Quarry(java.util.Map<Block, EarthLayers.SnowCover> covers,
			java.util.Map<Block, EarthLayers.Source> selected) {}

	private boolean canLiftNearby(Block center) {
		var feet = player.getLocation();
		// Inferred boulders must not take the caster's footing.
		return BloodRules.landslide_footing(center.getX(), center.getZ(), feet.getBlockX(), feet.getBlockZ())
				&& quarry(center) != null;
	}

	/** Plan the same footprint and vertical clearance for search and for the actual lift. */
	private Quarry quarry(Block center) {
		if (!eligibleSource(center)) return null;
		int[] offsets = new int[54];
		int end = BloodRules.rocks_quarry(center.getY(), center.getWorld().getMinHeight(), center.getWorld().getMaxHeight(), offsets);
		if (end == 0) return null;
		var covers = new java.util.LinkedHashMap<Block, EarthLayers.SnowCover>();
		var selected = new java.util.LinkedHashMap<Block, EarthLayers.Source>();
		for (int i = 0; i < end; i += 3) {
			Location at = center.getLocation().add(offsets[i], offsets[i + 1], offsets[i + 2]);
			var gate739 = BloodGate.EarthSmash_quarry_gate1.observe(EarthAim.loaded(at));
			if (gate739.probe == 2) gate739 = gate739.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
			if (gate739.accept()) return null;
			Block block = at.getBlock();
			if (!eligibleSource(block)) continue;
			var cover = EarthLayers.snowOver(this, block);
			if (cover == null) return null;
			covers.put(block, cover);
			selected.put(block, new EarthLayers.Source(block));
		}
		int height = BloodRules.landslide_clearance(selected.size(), requiredBendableBlocks, selected.containsKey(center), offsets);
		if (height == 0) return null;
		for (int i = 0; i < height; i++) {
			Block above = center.getRelative(0, Math.abs(offsets[i]), 0);
			var liveBranch315 = BloodGate.EarthSmash_quarry_branch1.observe(EarthAim.loaded(above.getLocation()));
			if (liveBranch315.probe == 2) liveBranch315 = liveBranch315.observe(offsets[i] < 0 ? !EarthLayers.openSurface(this, above) : !above.isPassable());
			if (liveBranch315.probe == 3) liveBranch315 = liveBranch315.observe(above.isLiquid());
			if (liveBranch315.probe == 4) liveBranch315 = liveBranch315.observe(TempBlock.isTempBlock(above));
			if (liveBranch315.probe == 5) liveBranch315 = liveBranch315.observe(GeneralMethods.isRegionProtectedFromBuild(this, above.getLocation()));
			if (liveBranch315.accept()) return null;
		}
		return isRemoved() ? null : new Quarry(covers, selected);
	}

	/**
	 * Begins animating the EarthSmash from the ground. The lift animation
	 * consists of 3 steps, and each one has to design the shape in the ground
	 * that removes the Earthbendable material. We also need to make sure that
	 * there is a clear path for the EarthSmash to rise, and that there is
	 * enough Earthbendable material for it to be created.
	 */
	public void animateLift() {
		int[] body = new int[39], dig = new int[39], lift = new int[5];
        int step = animationCounter;
        int frame = BloodRules.landslide_lift(step, body, dig, lift);
        if (frame < 0) { remove(); return; }
        if (frame != 0) {
			this.revert();
			this.location.add(0, lift[0], 0);
			// Remove the blocks underneath the rising smash.
			if (animationCounter != step) frame = BloodRules.landslide_lift(animationCounter, body, dig, lift);
            if (lift[4] != 0) {
				Quarry plan = quarry(origin);
				if (plan == null) { remove(); return; }
				var covers = plan.covers();
				var selected = plan.selected();
				if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
					remove();
					return;
				}
				bPlayer.addCooldown(this);
				var gate740 = BloodGate.EarthSmash_animateLift_gate1.observe(isRemoved());
				if (gate740.probe == 2) gate740 = gate740.observe(hasMode(RAISING));
				if (gate740.probe == 3) gate740 = gate740.observe(location.getWorld() != player.getWorld());
				if (gate740.accept()) return;
				// Clear each captured layer before taking its support, including off-centre pieces.
				for (var entry : covers.entrySet()) {
					var gate741 = BloodGate.EarthSmash_animateLift_gate2.observe(eligibleSource(entry.getKey()));
					if (gate741.probe == 2) gate741 = gate741.observe(selected.get(entry.getKey()).matches(entry.getKey()));
					if (gate741.probe == 3) gate741 = gate741.observe(entry.getValue().borrow(this, excavated));
					if (gate741.accept()) { remove(); return; }
				}

				// Design what this EarthSmash looks like by using BlockRepresenters.
				final Location tempLoc = this.location.clone().add(0, lift[1], 0);
				int[] offsets = body;
				int count = frame;
				for (int i = 0; i < count; i++) {
					int x = offsets[i * 3], y = offsets[i * 3 + 1], z = offsets[i * 3 + 2];
					final Block block = tempLoc.clone().add(x, y, z).getBlock();
					boolean captured = eligibleSource(block);
					Material material = selectMaterial(captured ? block.getType() : origin.getType());
					currentBlocks.add(new BlockRepresenter(x, y, z, material,
							captured && block.getType() == material ? block.getBlockData() : material.createBlockData()));
				}

				offsets = dig;
				for (int i = 0; i < count; i++) {
					final Block block = location.clone().add(offsets[i * 3], offsets[i * 3 + 1], offsets[i * 3 + 2]).getBlock();
					var gate742 = BloodGate.EarthSmash_animateLift_gate3.observe(covers.containsKey(block));
					if (gate742.probe == 2) gate742 = gate742.observe(eligibleSource(block));
					if (gate742.probe == 3) gate742 = gate742.observe(selected.get(block).take(this, block, excavated));
					if (gate742.accept()) {
						remove();
						return;
					}
				}

				liftedSource = true;
				DynamicSources.remember(this, origin, selected.get(origin).data().getMaterial());
				/*
				 * We needed to calculate all of the blocks based on the
				 * location being 1 above the initial bending block, however we
				 * want to animate it starting from the original bending block.
				 * We must readjust the location back to what it originally was.
				 */
				this.location.add(0, lift[2], 0);

				// Move any entities that are above the rock.
				final List<Entity> entities = GeneralMethods.getEntitiesAroundPoint(this, this.location, this.liftRange);
				for (final Entity entity : entities) {
                    if (entity instanceof LivingEntity living) {
                        applyBoulderImpulse(living, living.getVelocity().add(new Vector(0, liftKnockup, 0)));
                    }
				}
			}

			this.location.getWorld().playEffect(this.location, Effect.GHAST_SHOOT, 0, lift[3]);
			this.draw();
		} else {
			this.state = State.LIFTED;
		}
		this.animationCounter++;
	}

	/**
	 * Redraws the blocks for this instance of EarthSmash.
	 */
    private boolean eligibleSource(Block block) {
        var policy = BloodGate.EarthSmash_eligibleSource;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> EarthAim.loaded(block.getLocation());
                case 2 -> block.getType().isSolid();
                case 3 -> block.isLiquid();
                case 4 -> isWater(block.getBlockData());
                case 5 -> EarthColumnGuard.unclaimed(block);
                case 6 -> EarthLayers.settledSource(block);
                case 7 -> block.getState() instanceof org.bukkit.block.TileState;
                case 8 -> GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
                case 9 -> isEarthbendable(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean foreignTemporary(Block block) {
        TempBlock lease = TempBlock.get(block);
        var decision457 = BloodGate.EarthSmash_foreignTemporary_decision1.observe(lease != null);
        if (decision457.probe == 2) decision457 = decision457.observe(excavated.contains(lease));
        if (decision457.probe == 3) decision457 = decision457.observe(lease.isExposed());
        return decision457.accept();
    }

    private Block shotPieceCell(final BlockRepresenter piece) {
        return location.clone().add(piece.getX(), piece.getY(), piece.getZ()).getBlock();
    }

    private static boolean loadedShotCell(final Location at) {
        final var world = at.getWorld();
        var decision458 = BloodGate.EarthSmash_loadedShotCell_decision1.observe(at.getBlockY() >= world.getMinHeight());
        if (decision458.probe == 2) decision458 = decision458.observe(at.getBlockY() < world.getMaxHeight());
        if (decision458.probe == 3) decision458 = decision458.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        return decision458.accept();
    }

    private boolean occupiesBoulderCell(final Block cell) {
        final TempBlock lease = TempBlock.get(cell);
        var decision459 = BloodGate.EarthSmash_occupiesBoulderCell_decision1.observe(lease != null);
        if (decision459.probe == 2) decision459 = decision459.observe(lease.getAbility().orElse(null) == this);
        if (decision459.probe == 3) decision459 = decision459.observe(affectedBlocks.contains(lease));
        if (decision459.probe == 4) decision459 = decision459.observe(lease.isExposed());
        return decision459.accept();
    }

    Material debrisMaterial() {
        return currentBlocks.isEmpty() ? Material.STONE : currentBlocks.getFirst().getType();
    }

    private void stopOnObstruction(List<BlockRepresenter> blocked, Vector motion) {
        // A liquid can end a shot as well. Only a solid impact breaks the boulder into chips.
        BlockRepresenter impact = blocked.stream().filter(piece -> shotPieceCell(piece).getType().isSolid())
                .findFirst().orElse(null);
        Location center = location.clone();
        boolean inside = !center.getBlock().isPassable();
        double[] point = new double[3];
        boolean chips = BloodRules.landslide_break(false, impact != null, false, impact != null && isRemoved(), inside,
                center.getX(), center.getY(), center.getZ(), motion.getX(), motion.getY(), motion.getZ(), point);
        Location at = boulderPoint(center, point, 0);
        var decision460 = BloodGate.EarthSmash_stopOnObstruction_decision1.observe(chips);
        if (decision460.probe == 2) decision460 = decision460.observe(AirShield.blocksAttack(this, at));
        boolean burst = decision460.accept();
        remove();
        if (burst) ExplosionDebris.burst(this, at, impact.getType());
    }

    private void breakAgainst(EarthSmash other) {
        Location center = location.clone(), second = other.location;
        if (second == null || center.getWorld() != second.getWorld())
            throw new IllegalArgumentException("Cannot add Locations of differing worlds");
        Material material = debrisMaterial();
        double[] point = new double[3];
        boolean chips = BloodRules.landslide_break(true, true, hasMode(LAUNCHED), hasMode(LAUNCHED) && isRemoved(), false,
                center.getX(), center.getY(), center.getZ(), second.getX(), second.getY(), second.getZ(), point);
        Location at = boulderPoint(center, point, 0);
        var decision461 = BloodGate.EarthSmash_breakAgainst_decision1.observe(chips);
        if (decision461.probe == 2) decision461 = decision461.observe(AirShield.blocksAttack(this, at));
        boolean burst = decision461.accept();
        other.remove();
        if (!isRemoved()) remove();
        if (burst) ExplosionDebris.burst(this, at, material);
    }

    private boolean canClashWith(final EarthSmash other) {
        var gate743 = BloodGate.EarthSmash_canClashWith_gate1.observe(other == this);
        if (gate743.probe == 2) gate743 = gate743.observe(other.isStarted());
        if (gate743.probe == 3) gate743 = gate743.observe(other.isRemoved());
        if (gate743.probe == 4) gate743 = gate743.observe(other.state == State.REMOVED);
        if (gate743.probe == 5) gate743 = gate743.observe(location == null);
        if (gate743.probe == 6) gate743 = gate743.observe(other.location == null);
        if (gate743.probe == 7) gate743 = gate743.observe(location.getWorld() != other.location.getWorld());
        if (gate743.probe == 8) gate743 = gate743.observe(loadedShotCell(other.location));
        if (gate743.probe == 9) gate743 = gate743.observe(other.currentBlocks.isEmpty());
        if (gate743.accept()) return false;
        var decision462 = BloodGate.EarthSmash_canClashWith_decision1.observe(nearBoulder(false, other.location, location, flightDetectionRadius));
        if (decision462.probe == 2) decision462 = decision462.observe(GeneralMethods.isRegionProtectedFromBuild(this, other.location));
        return decision462.accept();
    }

    private static boolean nearBoulder(boolean ride, Location center, Location target, double radius) {
        return BloodRules.landslide_near(ride, radius, center.getX(), center.getY(), center.getZ(),
                target.getX(), target.getY(), target.getZ());
    }

    private EarthSmash overlappingSmash(final List<Block> pieces) {
        EarthSmash nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (final EarthSmash other : getAbilities(EarthSmash.class)) {
            if (!canClashWith(other)) continue;
            final double distance = other.location.distanceSquared(location);
            var gate744 = BloodGate.EarthSmash_overlappingSmash_gate1.observe(distance < best);
            if (gate744.probe == 2) gate744 = gate744.observe(pieces.stream().anyMatch(other::occupiesBoulderCell));
            if (gate744.accept()) {
                nearest = other;
                best = distance;
            }
        }
        return nearest;
    }

    private boolean canTake(EarthSmash smash) {
        var gate745 = BloodGate.EarthSmash_canTake_gate1.observe(smash.isRemoved());
        if (gate745.probe == 2) gate745 = gate745.observe(smash.location == null);
        if (gate745.probe == 3) gate745 = gate745.observe(EarthAim.loaded(smash.location));
        if (gate745.probe == 4) gate745 = gate745.observe(GeneralMethods.isRegionProtectedFromBuild(this, smash.location));
        if (gate745.probe == 5) gate745 = gate745.observe(smash.player != player);
        if (gate745.probe == 6) gate745 = gate745.observe(mayAffect(smash.player));
        if (gate745.accept()) return false;
        smash.checkRemainingBlocks();
        for (BlockRepresenter piece : List.copyOf(smash.currentBlocks)) {
            Block cell = smash.shotPieceCell(piece);
            var gate746 = BloodGate.EarthSmash_canTake_gate2.observe(EarthAim.loaded(cell.getLocation()));
            if (gate746.probe == 2) gate746 = gate746.observe(smash.occupiesBoulderCell(cell));
            if (gate746.probe == 3) gate746 = gate746.observe(cell.getType() != piece.getType());
            if (gate746.probe == 4) gate746 = gate746.observe(EarthAbility.isEarthbendable( piece.getType(), bPlayer.canMetalbend(), bPlayer.canSandbend(), bPlayer.canLavabend()));
            if (gate746.probe == 5) gate746 = gate746.observe(GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation()));
            if (gate746.accept()) return false;
        }
        var decision463 = BloodGate.EarthSmash_canTake_decision1.observe(smash.currentBlocks.isEmpty());
        if (decision463.probe == 2) decision463 = decision463.observe(smash.isRemoved());
        return decision463.accept();
    }

    private boolean mayAffect(Entity target) {
        if (target.hasMetadata("BendingImmunity") || !target.isValid() || target.isDead() || target.isInvulnerable()
                || target.getWorld() != player.getWorld()
                || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())
                || target instanceof Player other && (!player.getWorld().getPVP() || !player.canSee(other)
                || other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR
                || Commands.invincible.contains(other.getName()))) return false;
        return !BendingBoardManager.isTeammate(player, target);
    }
    private void applyBoulderImpulse(final LivingEntity target, final Vector requested) {
        // Check the normal velocity cap before dispatch; validate the event's actual result independently.
        double[] capped = new double[3];
        if (!BloodRules.landslide_impulse(requested.getX(), requested.getY(), requested.getZ(), capped)) return;
        final Vector bounded = requested.clone().setX(capped[0]).setY(capped[1]).setZ(capped[2]);
        if (permitsBoulderImpulse(target, bounded)) {
            GeneralMethods.tryDirectMotion(this, target, requested,
                    (affected, motion) -> affected == target && permitsBoulderImpulse(target, motion));
        }
    }

    private boolean permitsBoulderImpulse(final LivingEntity target, final Vector motion) {
        final double distance = motion.length();
        var gate747 = BloodGate.EarthSmash_permitsBoulderImpulse_gate1.observe(isRemoved());
        if (gate747.probe == 2) gate747 = gate747.observe(location == null);
        if (gate747.probe == 3) gate747 = gate747.observe(player.isOnline());
        if (gate747.probe == 4) gate747 = gate747.observe(player.isDead());
        if (gate747.probe == 5) gate747 = gate747.observe(target.isValid());
        if (gate747.probe == 6) gate747 = gate747.observe(target.isDead());
        if (gate747.probe == 7) gate747 = gate747.observe(Double.isFinite(distance));
        if (gate747.probe == 8) gate747 = gate747.observe(distance < StoneCast.MIN_SWEEP);
        if (gate747.probe == 9) gate747 = gate747.observe(target.getWorld() != location.getWorld());
        if (gate747.probe == 10) gate747 = gate747.observe(player.getWorld() != target.getWorld());
        if (gate747.accept()) return false;
        boolean protectedMode = target != player && target instanceof Player other
                && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR);
        double[] fractions = new double[40], path = new double[120];
        int offset = 0;
        int count = BloodRules.landslide_sweep(distance, target == player, hasMode(RIDING), protectedMode, offset,
                motion.getX(), motion.getY(), motion.getZ(), fractions, path);
        if (count == 0) return false;
        final Location start = target.getLocation();
        final var world = target.getWorld();
        while (count != 0) {
            for (int i = 0; i < count; i++) {
                Location point = start.clone().add(path[3*i], path[3*i+1], path[3*i+2]);
                var gate748 = BloodGate.EarthSmash_permitsBoulderImpulse_gate2.observe(point.getBlockY() < world.getMinHeight());
                if (gate748.probe == 2) gate748 = gate748.observe(point.getBlockY() >= world.getMaxHeight());
                if (gate748.probe == 3) gate748 = gate748.observe(!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
                if (gate748.probe == 4) gate748 = gate748.observe(world.getWorldBorder().isInside(point));
                if (gate748.probe == 5) gate748 = gate748.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
                if (gate748.accept()) return false;
            }
            if (count < fractions.length) break;
            offset += count;
            count = BloodRules.landslide_sweep(distance, false, false, false, offset,
                    motion.getX(), motion.getY(), motion.getZ(), fractions, path);
        }
        var decision464 = BloodGate.EarthSmash_permitsBoulderImpulse_decision1.observe(target == player);
        if (decision464.probe == 2) decision464 = decision464.observe(mayAffect(target));
        return decision464.accept();
    }

	public void draw() {
		if (isRemoved()) return;
		if (this.currentBlocks.size() == 0) {
			this.remove();
			return;
		}
		for (final BlockRepresenter blockRep : List.copyOf(this.currentBlocks)) {
			if (isRemoved()) return;
			final Block block = this.location.clone().add(blockRep.getX(), blockRep.getY(), blockRep.getZ()).getBlock();
			if (!EarthAim.loaded(block.getLocation()) || block.getWorld() != this.player.getWorld()) {
				remove();
				return;
			}
			if (block.isPassable() && !block.isLiquid() && !isWater(block.getBlockData()) && !(block.getState() instanceof org.bukkit.block.TileState)
					&& !foreignTemporary(block) && !getPreventEarthbendingBlocks().contains(block) && !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())
					&& block.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(block), e -> e instanceof LivingEntity).isEmpty()) {
				if (!EarthLayers.place(this, block, blockRep.getData(), this.affectedBlocks)) {
					remove();
					return;
				}
				getPreventEarthbendingBlocks().add(block);
			}
		}
	}

	public void revert() {
		this.checkRemainingBlocks();
		while (!this.affectedBlocks.isEmpty()) {
			final TempBlock tblock = this.affectedBlocks.removeLast();
			getPreventEarthbendingBlocks().remove(tblock.getBlock());
			EarthLayers.retire(tblock);
		}
	}

	/**
	 * Checks to see which of the blocks are still attached to the EarthSmash,
	 * remember that blocks can be broken or used in other abilities so we need
	 * to double check and remove any that are not still attached.
	 *
	 * Also when we remove the blocks from instances, movedearth, or tempair we
	 * should do it on a delay because tempair takes a couple seconds before the
	 * block shows up in that map.
	 */
	public void checkRemainingBlocks() {
        int[] matches = null, removals = null;
        for (TempBlock lease : affectedBlocks) {
            Block block = lease.getBlock();
            var gate749 = BloodGate.EarthSmash_checkRemainingBlocks_gate1.observe(lease.isExposed());
            if (gate749.probe == 2) gate749 = gate749.observe(currentBlocks.isEmpty());
            if (gate749.accept()) continue;
            var gate750 = BloodGate.EarthSmash_checkRemainingBlocks_gate2.observe(matches == null);
            if (gate750.probe == 2) gate750 = gate750.observe(matches.length < currentBlocks.size());
            if (gate750.accept()) {
                matches = new int[currentBlocks.size()];
                removals = new int[matches.length];
            }
            int size = 0;
            for (BlockRepresenter piece : currentBlocks) {
                Block occupied = location.clone().add(piece.getX(), piece.getY(), piece.getZ()).getBlock();
                matches[size++] = occupied.equals(block) ? 1 : 0;
            }
            int count = BloodRules.hardstone_prune(size, matches, removals);
            for (int n = 0; n < count; n++) currentBlocks.remove(removals[n]);
        }
    }

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		this.state = State.REMOVED;
        this.revert();
        if (liftedSource) EarthLayers.recoverSources(excavated);
        else EarthLayers.rollback(excavated);
	}

	/**
	 * Gets the blocks surrounding the EarthSmash's loc. This method ignores the
	 * blocks that should be Air, and only returns the ones that are dirt.
	 */
	public List<Block> getBlocks() {
		return blastBlocks(false);
	}

	private List<Block> blastBlocks(boolean full) {
		final List<Block> blocks = new ArrayList<Block>();
		if (location == null) return blocks;
		int[] offsets = new int[81];
		int count = BloodRules.blast_shape(full, false, offsets);
		for (int i = 0; i < count; i++) {
			blocks.add(location.getWorld().getBlockAt(location.clone().add(offsets[i * 3], offsets[i * 3 + 1], offsets[i * 3 + 2])));
		}
		return blocks;
	}

	/**
	 * Gets the blocks surrounding the EarthSmash's loc. This method returns all
	 * the blocks surrounding the loc, including dirt and air.
	 */
	public List<Block> getBlocksIncludingInner() {
		return blastBlocks(true);
	}

	/**
	 * Switches the Sand Material and Gravel to SandStone and stone
	 * respectively, since gravel and sand cannot be bent due to gravity.
	 */
	public static Material selectMaterial(final Material mat) {
		if (mat == null) return null;
		return switch (MATERIALS[mat.ordinal()]) {
			case 1 -> Material.SANDSTONE;
			case 2 -> Material.STONE;
			default -> mat;
		};
	}

	public Material selectMaterialForRepresenter(final Material mat) {
		Material material = selectMaterial(mat);
		Random random = new Random();
		boolean earth = isEarthbendable(material, true, true, true);
		int selection = BloodRules.landslide_material(earth, !earth && isMetalbendable(material), currentBlocks.size());
		if (selection < 0) return material;
		return selection == 0 ? Material.DIRT : currentBlocks.get(random.nextInt(selection)).getType();
	}

	/**
	 * Determines if a player is trying to grab an EarthSmash. A player is
	 * trying to grab an EarthSmash if they are staring at it and holding shift.
	 */
	private EarthSmash aimingAtSmashCheck(final Player player) {
		if (!this.allowGrab) {
			return null;
		}

        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        EarthSmash nearest = null;
        double nearestDistance = grabRange;
        for (EarthSmash smash : getAbilities(EarthSmash.class)) {
            if (smash.location == null || smash.location.getWorld() != eye.getWorld()) continue;
            double along = BloodRules.smash_target(smash.state == null ? -1 : smash.state.ordinal(),
                    smash.location.getX(), smash.location.getY(), smash.location.getZ(), eye.getX(), eye.getY(), eye.getZ(),
                    aim.getX(), aim.getY(), aim.getZ(), nearestDistance, grabDetectionRadius);
            var gate751 = BloodGate.EarthSmash_aimingAtSmashCheck_gate1.observe(along < 0);
            if (gate751.probe == 2) gate751 = gate751.observe(canTake(smash));
            if (gate751.accept()) continue;
            nearest = smash;
            nearestDistance = along;
        }
        return nearest;
	}

	/**
	 * This method handles any collision between an EarthSmash and the
	 * surrounding entities, the method only applies to earthsmashes that have
	 * already been shot.
	 */
	public void shootingCollisionDetection() {
		final List<Entity> entities = GeneralMethods.getEntitiesAroundPoint(this, this.location, this.hitRadius);
		if (entities.isEmpty()) return;
		int[] pieces = new int[3 * currentBlocks.size()];
        int cursor = 0;
        for (BlockRepresenter piece : currentBlocks) {
            Block cell = shotPieceCell(piece);
            pieces[cursor++] = cell.getX();
            pieces[cursor++] = cell.getY();
            pieces[cursor++] = cell.getZ();
        }
		double[] receipt = new double[1];
		for (final Entity entity : entities) {
			var gate752 = BloodGate.EarthSmash_shootingCollisionDetection_gate1.observe(entity instanceof LivingEntity);
			if (gate752.probe == 2) gate752 = gate752.observe(entity != this.player);
			if (gate752.probe == 3) gate752 = gate752.observe(this.affectedEntities.contains(entity));
			if (gate752.accept()) {
                var box = entity.getBoundingBox();
                var decision465 = BloodGate.EarthSmash_shootingCollisionDetection_decision1.observe(pieces.length == 0);
                if (decision465.probe == 2) decision465 = decision465.observe(BloodRules.smash_contact(pieces, box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()));
                if (decision465.accept()) continue;
                var gate753 = BloodGate.EarthSmash_shootingCollisionDetection_gate2.observe(mayAffect(entity));
                if (gate753.probe == 2) gate753 = gate753.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack( this, entity.getLocation().add(0, entity.getHeight() / 2, 0)));
                if (gate753.accept()) continue;
				this.affectedEntities.add(entity);
				LivingEntity victim = (LivingEntity) entity;
				double damage = BloodRules.finalquake_strike(currentBlocks.size(), minDamage, maxDamage,
						victim.getHealth(), victim.getAbsorptionAmount(), receipt);
				var gate754 = BloodGate.EarthSmash_shootingCollisionDetection_gate3.observe(DamageHandler.damageEntityConfirmed(victim, damage, this));
				if (gate754.probe == 2) gate754 = gate754.observe(victim.getHealth() + victim.getAbsorptionAmount() >= receipt[0]);
				if (gate754.probe == 3) gate754 = gate754.observe(isRemoved());
				if (gate754.probe == 4) gate754 = gate754.observe(mayAffect(victim));
				if (gate754.accept()) continue;
				final Vector travelVec = GeneralMethods.getDirection(this.location, entity.getLocation());
				double[] impulse = new double[3];
				if (BloodRules.rocks_knock(travelVec.getX(), knockup, travelVec.getZ(), knockback, false, impulse))
					applyBoulderImpulse(victim, new Vector(impulse[0], impulse[1], impulse[2]));
			}
		}
	}

	/**
	 * EarthSmash to EarthSmash collision can only happen when one of the
	 * Smashes have been shot by a player. If we find out that one of them have
	 * collided then we want to return since a smash can only remove 1 at a
	 * time.
	 */
	public void smashToSmashCollisionDetection() {
		for (final EarthSmash smash : getAbilities(EarthSmash.class)) {
			if (canClashWith(smash)) {
				breakAgainst(smash);
				return;
			}
		}
	}

	/**
	 * Determines whether or not a player is trying to fly ontop of an
	 * EarthSmash. A player is considered "flying" if they are standing ontop of
	 * the earthsmash and holding shift.
	 */
	private static EarthSmash flyingInSmashCheck(final Player player) {
		candidates: for (final EarthSmash smash : getAbilities(EarthSmash.class)) {
			if (smash.state == null) continue;
			int key = smash.state.ordinal() + (smash.allowFlight ? STATES.length : 0);
			long plan = BOARDING[key];
			if (plan == 0) continue;
			for (; plan != 0; plan >>>= 4) {
				boolean ready = switch ((int) (plan & 15)) {
					case BloodRules.HARDSTONE_OP_WORLD -> smash.location.getWorld().equals(player.getWorld());
					case BloodRules.HARDSTONE_OP_GROUND -> player.isOnGround();
					case BloodRules.HARDSTONE_OP_SUPPORT -> smash.occupiesBoulderCell(
							player.getLocation().subtract(0, SUPPORT_DEPTH, 0).getBlock());
					case BloodRules.HARDSTONE_OP_PROXIMITY -> nearBoulder(
							true, smash.location, player.getLocation(), smash.flightDetectionRadius);
					default -> false;
				};
				if (!ready) continue candidates;
			}
			return smash;
		}
		return null;
	}

	/**
	 * A BlockRepresenter is used to keep track of each of the individual types
	 * of blocks that are attached to an EarthSmash. Without the representer
	 * then an EarthSmash can only be made up of 1 material at a time. For
	 * example, an ESmash that is entirely dirt, coalore, or sandstone. Using
	 * the representer will allow all the materials to be mixed together.
	 */
	public class BlockRepresenter {
		private int x, y, z;
		private Material type;
		private BlockData data;

		public BlockRepresenter(final int x, final int y, final int z, final Material type, final BlockData data) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.type = type;
			this.data = data;
		}

		public int getX() {
			return this.x;
		}

		public int getY() {
			return this.y;
		}

		public int getZ() {
			return this.z;
		}

		public Material getType() {
			return this.type;
		}

		public BlockData getData() {
			return this.data;
		}

		public void setX(final int x) {
			this.x = x;
		}

		public void setY(final int y) {
			this.y = y;
		}

		public void setZ(final int z) {
			this.z = z;
		}

		public void setType(final Material type) {
			this.type = type;
		}

		public void setData(final BlockData data) {
			this.data = data;
		}

		@Override
		public String toString() {
			return this.x + ", " + this.y + ", " + this.z + ", " + this.type.toString();
		}
	}

	public class Pair<F, S> {
		private F first; // first member of pair.
		private S second; // second member of pair.

		public Pair(final F first, final S second) {
			this.first = first;
			this.second = second;
		}

		public void setFirst(final F first) {
			this.first = first;
		}

		public void setSecond(final S second) {
			this.second = second;
		}

		public F getFirst() {
			return this.first;
		}

		public S getSecond() {
			return this.second;
		}
	}

	@Override
	public String getName() {
		return "EarthSmash";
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
		return com.projectsevenhavens.util.BloodCatalog.EarthSmash.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthSmash.isHarmlessAbility;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final TempBlock tblock : this.affectedBlocks) {
			locations.add(tblock.getLocation());
		}
		return locations;
	}

	public boolean isAllowGrab() {
		return this.allowGrab;
	}

	public void setAllowGrab(final boolean allowGrab) {
		this.allowGrab = allowGrab;
	}

	public boolean isAllowFlight() {
		return this.allowFlight;
	}

	public void setAllowFlight(final boolean allowFlight) {
		this.allowFlight = allowFlight;
	}

	public int getAnimationCounter() {
		return this.animationCounter;
	}

	public void setAnimationCounter(final int animationCounter) {
		this.animationCounter = animationCounter;
	}

	public int getProgressCounter() {
		return this.progressCounter;
	}

	public void setProgressCounter(final int progressCounter) {
		this.progressCounter = progressCounter;
	}

	public int getRequiredBendableBlocks() {
		return this.requiredBendableBlocks;
	}

	public void setRequiredBendableBlocks(final int requiredBendableBlocks) {
		this.requiredBendableBlocks = requiredBendableBlocks;
	}

	public int getMaxBlocksToPassThrough() {
		return this.maxBlocksToPassThrough;
	}

	public void setMaxBlocksToPassThrough(final int maxBlocksToPassThrough) {
		this.maxBlocksToPassThrough = maxBlocksToPassThrough;
	}

	public long getDelay() {
		return this.delay;
	}

	public void setDelay(final long delay) {
		this.delay = delay;
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public long getFlightDuration() {
		return this.flightDuration;
	}

	public void setFlightDuration(final long flightDuration) {
		this.flightDuration = flightDuration;
	}

	public long getFlightStartTime() {
		return this.flightStartTime;
	}

	public void setFlightStartTime(final long flightStartTime) {
		this.flightStartTime = flightStartTime;
		this.flightStartedTick = this.getRunningTicks();
	}

	public long getShootAnimationInterval() {
		return this.shootAnimationInterval;
	}

	public void setShootAnimationInterval(final long shootAnimationInterval) {
		this.shootAnimationInterval = shootAnimationInterval;
	}

	public long getFlightAnimationInterval() {
		return this.flightAnimationInterval;
	}

	public void setFlightAnimationInterval(final long flightAnimationInterval) {
		this.flightAnimationInterval = flightAnimationInterval;
	}

	public long getLiftAnimationInterval() {
		return this.liftAnimationInterval;
	}

	public void setLiftAnimationInterval(final long liftAnimationInterval) {
		this.liftAnimationInterval = liftAnimationInterval;
	}

	public double getGrabRange() {
		return this.grabRange;
	}

	public void setGrabRange(final double grabRange) {
		this.grabRange = grabRange;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getShootRange() {
		return this.shootRange;
	}

	public void setShootRange(final double shootRange) {
		this.shootRange = shootRange;
	}

	public double getMaxDamage() {
		return this.maxDamage;
	}

	public void setMaxDamage(final double maxDamage) {
		this.maxDamage = maxDamage;
	}

	public double getMinDamage() {
		return this.minDamage;
	}

	public void setMinDamage(final double minDamage) {
		this.minDamage = minDamage;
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

	public double getFlightSpeed() {
		return this.flightSpeed;
	}

	public void setFlightSpeed(final double flightSpeed) {
		this.flightSpeed = flightSpeed;
	}

	public double getGrabbedDistance() {
		return this.grabbedDistance;
	}

	public void setGrabbedDistance(final double grabbedDistance) {
		this.grabbedDistance = grabbedDistance;
	}

	public double getGrabDetectionRadius() {
		return this.grabDetectionRadius;
	}

	public void setGrabDetectionRadius(final double grabDetectionRadius) {
		this.grabDetectionRadius = grabDetectionRadius;
	}

	public double getFlightDetectionRadius() {
		return this.flightDetectionRadius;
	}

	public void setFlightDetectionRadius(final double flightDetectionRadius) {
		this.flightDetectionRadius = flightDetectionRadius;
	}

	@Override public ElementalPart elementAt(Location point) {
		return ElementalPart.earth(Material.STONE, hasMode(LAUNCHED)
				? ElementalPart.State.LAUNCHED
				: ElementalPart.State.HELD);
	}

	public State getState() {
		return this.state;
	}

	public void setState(final State state) {
		this.state = state;
	}

	public Block getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Block origin) {
		this.origin = origin;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BlockRepresenter> getCurrentBlocks() {
		return this.currentBlocks;
	}

	public ArrayList<TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
