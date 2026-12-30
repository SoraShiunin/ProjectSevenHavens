package com.projectsevenhavens.airbending.flight;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Location;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FlightAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.airbending.AirScooter;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.airbending.combo.SwiftStream;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.waterbending.WaterSpout;

public class FlightMultiAbility extends FlightAbility implements MultiAbility {

	public static final String ID = "FlightMultiAbility";
	public static Map<UUID, UUID> requestedMap = new HashMap<>();
	public static Map<UUID, Long> requestTime = new HashMap<>();

	private static final Set<UUID> flying = new HashSet<>();
	private static final Set<UUID> starting = new HashSet<>();
	private static final Map<UUID, FlightMultiAbility> offered = new HashMap<>();

	private World castWorld;
	private int castSlot;
	private boolean closing;
	private boolean acquired;
	private Player rider;
	private boolean mounted;
	private long expires;
	private PlayerInteractEntityEvent acceptance;
	private long acceptAt = -1;

	private static enum FlightMode {
		SOAR, GLIDE, LEVITATE, ENDING;
	}

	private static final FlightMode[] MODES = FlightMode.values();
	private int speedLevel;
	private int speedLevels;
	private double speedStep, glideSpeed, contactDamage;
	private float levitateSpeed, originalFlySpeed;
	private long nextContact;
	@Attribute(Attribute.SPEED)
	private double baseSpeed;
	private FlightMode mode = FlightMode.SOAR;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	

	public FlightMultiAbility(final Player player) {
		super(player);

		var gate344 = BloodGate.FlightMultiAbility_FlightMultiAbility_gate1.observe(bPlayer == null);
		if (gate344.probe == 2) gate344 = gate344.observe(this.bPlayer.isOnCooldown(this));
		if (gate344.accept()) {
			return;
		}

		final FlightMultiAbility f = getAbility(player, FlightMultiAbility.class);
		if (f != null) {
			if (!f.canContinue()) {
				f.remove();
				return;
			}

			switch (BloodRules.glide_flight_press(player.getInventory().getHeldItemSlot())) {
				case 1:
					if (player.hasPermission("bending.ability.Flight.Soar")) f.manageSoarSpeed();
					break;
				case 2:
					if (player.hasPermission("bending.ability.Flight.Ending")) f.remove();
					break;
			}
			return;
		}

		var decision242 = BloodGate.FlightMultiAbility_FlightMultiAbility_decision1.observe(BloodRules.currents_takeoff(player.isInsideVehicle(), !player.getPassengers().isEmpty(), player.isGliding(), player.isOnGround()));
		if (decision242.probe == 2) decision242 = decision242.observe(isWater(player.getEyeLocation().getBlock()));
		if (decision242.probe == 3) decision242 = decision242.observe(MultiAbilityManager.hasMultiAbilityBound(player));
		if (decision242.probe == 4) decision242 = decision242.observe(hasAbility(player, AirSpout.class));
		if (decision242.probe == 5) decision242 = decision242.observe(hasAbility(player, WaterSpout.class));
		if (decision242.probe == 6) decision242 = decision242.observe(bPlayer.canBend(this));
		if (decision242.probe == 7) decision242 = decision242.observe(player.hasPermission("bending.ability.Flight.Soar"));
		if (decision242.probe == 8) decision242 = decision242.observe(BloodRules.glide_flight_capacity(flying.size(), starting.size()));
		if (decision242.probe == 9) decision242 = decision242.observe(starting.add(player.getUniqueId()));
		if (decision242.accept()) return;
		try {
			openFlight(player);
		} finally {
			starting.remove(player.getUniqueId());
		}
	}

	private void openFlight(Player player) {
		this.castWorld = player.getWorld();
		this.castSlot = player.getInventory().getHeldItemSlot() + 1;
		this.originalFlySpeed = player.getFlySpeed();
		this.duration = getConfig().getLong("Abilities.Air.Flight.Duration");
		this.cooldown = getConfig().getLong("Abilities.Air.Flight.Cooldown");
		this.baseSpeed = getConfig().getDouble("Abilities.Air.Flight.BaseSpeed");

		int levels = getConfig().getInt("Abilities.Air.Flight.SpeedLevels", BloodTuning.Read_Air_Flight_SpeedLevels);
		this.speedStep = getConfig().getDouble("Abilities.Air.Flight.SpeedStep", BloodTuning.Read_Air_Flight_SpeedStep);
		this.glideSpeed = getConfig().getDouble("Abilities.Air.Flight.GlideSpeed", BloodTuning.Read_Air_Flight_GlideSpeed);
		double[] hover = {getConfig().getDouble("Abilities.Air.Flight.LevitateSpeed", BloodTuning.Read_Air_Flight_LevitateSpeed)};
		this.speedLevels = BloodRules.currents_flight_settings(levels, hover);
		this.levitateSpeed = (float) hover[0];
		this.contactDamage = getConfig().getDouble("Abilities.Air.Flight.ContactDamage", BloodTuning.Read_Air_Flight_ContactDamage);
		start(false);
		var gate345 = BloodGate.FlightMultiAbility_openFlight_gate1.observe(isStarted());
		if (gate345.probe == 2) gate345 = gate345.observe(isRemoved());
		if (gate345.accept()) return;
		boolean free = !MultiAbilityManager.hasMultiAbilityBound(player);
		var decision243 = BloodGate.FlightMultiAbility_openFlight_decision1.observe(free);
		if (decision243.probe == 2) decision243 = decision243.observe(bPlayer.canBend(this));
		boolean bend = decision243.accept();
		var decision244 = BloodGate.FlightMultiAbility_openFlight_decision2.observe(bend);
		if (decision244.probe == 2) decision244 = decision244.observe(player.getWorld() == castWorld);
		boolean world = decision244.accept();
		if (!BloodRules.glide_flight_bind(free, bend, world, world ? player.getInventory().getHeldItemSlot() : -1, castSlot)) {
			remove();
			return;
		}
		MultiAbilityManager.bindMultiAbility(player, getName());
		switch (BloodRules.glide_flight_bound(isRemoved(), ownsOverlay())) {
			case 2: MultiAbilityManager.unbindMultiAbility(player); return;
			case 0: return;
			case 1: break;
			default: remove(); return;
		}
		boolean live = canContinue();
		var decision245 = BloodGate.FlightMultiAbility_openFlight_decision3.observe(live);
		if (decision245.probe == 2) decision245 = decision245.observe(player.isOnGround());
		boolean grounded = decision245.accept();
		var decision246 = BloodGate.FlightMultiAbility_openFlight_decision4.observe(live);
		if (decision246.probe == 2) decision246 = decision246.observe(grounded);
		if (decision246.probe == 3) decision246 = decision246.observe(player.hasPermission("bending.ability.Flight.Soar"));
		boolean allowed = decision246.accept();
		var decision247 = BloodGate.FlightMultiAbility_openFlight_decision5.observe(allowed);
		if (decision247.probe == 2) decision247 = decision247.observe(player.isGliding());
		boolean gliding = decision247.accept();
		var decision248 = BloodGate.FlightMultiAbility_openFlight_decision6.observe(allowed);
		if (decision248.probe == 2) decision248 = decision248.observe(gliding);
		if (decision248.probe == 3) decision248 = decision248.observe(player.getPassengers().isEmpty());
		boolean occupied = decision248.accept();
		var decision249 = BloodGate.FlightMultiAbility_openFlight_decision7.observe(allowed);
		if (decision249.probe == 2) decision249 = decision249.observe(gliding);
		if (decision249.probe == 3) decision249 = decision249.observe(occupied);
		if (decision249.probe == 4) decision249 = decision249.observe(isWater(player.getEyeLocation().getBlock()));
		boolean water = decision249.accept();
		int[] actions = new int[5];
		int count = BloodRules.glide_flight_launch(live, grounded, allowed, gliding, occupied, water, actions);
		if (count == 0) { remove(); return; }
		for (int i = 0; i < count; i++) {
			switch (actions[i]) {
				case 1 -> {
					if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
				}
				case 2 -> ChatUtil.castStarted(this);
				case 3 -> {
					CoreAbility conflict = getAbility(player, FireJet.class);
					if (conflict != null) conflict.remove();
					if (isRemoved()) return;
				}
				case 4 -> {
					AirScooter.check(player);
					var gate346 = BloodGate.FlightMultiAbility_openFlight_gate2.observe(isRemoved());
					if (gate346.probe == 2) gate346 = gate346.observe(canContinue());
					if (gate346.accept()) {
						if (!isRemoved()) remove();
						return;
					}
				}
				case 5 -> {
					flightHandler.createInstance(player, ID);
					acquired = true;
					flying.add(player.getUniqueId());
				}
			}
		}
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public Location getLocation() {
		return this.player == null ? null : this.player.getLocation();
	}

	@Override
	public String getName() {
		return "Flight";
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FlightMultiAbility.isHarmlessAbility;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FlightMultiAbility.isSneakAbility;
	}

	private boolean ownsOverlay() {
		return getName().equals(MultiAbilityManager.getBoundMultiAbility(player));
	}

	private boolean canContinue() {
		var gate347 = BloodGate.FlightMultiAbility_canContinue_gate1.observe(closing);
		if (gate347.probe == 2) gate347 = gate347.observe(isRemoved());
		if (gate347.probe == 3) gate347 = gate347.observe(player.isOnline());
		if (gate347.probe == 4) gate347 = gate347.observe(player.isDead());
		if (gate347.accept()) return false;
		if (!BloodRules.flight_active(player.isValid(), player.isInsideVehicle(), player.getGameMode() == GameMode.SPECTATOR,
				player.getWorld() == castWorld, ownsOverlay(), getRunningTicks(), duration)) return false;
		var original = MultiAbilityManager.playerAbilities.get(player);
		var decision250 = BloodGate.FlightMultiAbility_canContinue_decision1.observe(original != null);
		if (decision250.probe == 2) decision250 = decision250.observe(getName().equalsIgnoreCase(original.get(castSlot)));
		if (decision250.probe == 3) decision250 = decision250.observe(bPlayer.canBendIgnoreBinds(this));
		return decision250.accept();
	}

	@Override
	public void progress() {
		int plan = BloodRules.deepflight_prepare();
		while (plan != 0) {
			int action = plan & 15;
			plan >>>= 4;
			switch (action) {
				case BloodRules.DEEPFLIGHT_OP_LIVE -> { if (!canContinue()) { remove(); return; } }
				case BloodRules.DEEPFLIGHT_OP_AIRBORNE -> { if (player.isOnGround()) { remove(); return; } }
				case BloodRules.DEEPFLIGHT_OP_DRY -> { if (isWater(player.getEyeLocation().getBlock())) { remove(); return; } }
				case BloodRules.DEEPFLIGHT_OP_PASSENGER -> tickPassenger();
				case BloodRules.DEEPFLIGHT_OP_FALL -> player.setFallDistance(0F);
				case BloodRules.DEEPFLIGHT_OP_MODE -> plan = selectMode();
				case BloodRules.DEEPFLIGHT_OP_RESTORE -> restoreSpeed();
				case BloodRules.DEEPFLIGHT_OP_STOP -> { remove(); return; }
				case BloodRules.DEEPFLIGHT_OP_SWIFT -> { if (SwiftStream.launching(player)) return; }
				case BloodRules.DEEPFLIGHT_OP_GLIDING -> player.setGliding(true);
				case BloodRules.DEEPFLIGHT_OP_UPRIGHT -> player.setGliding(false);
				case BloodRules.DEEPFLIGHT_OP_HOVER -> {
					player.setAllowFlight(true);
					player.setFlying(true);
					player.setFlySpeed(levitateSpeed);
				}
				case BloodRules.DEEPFLIGHT_OP_BRAKE -> {
					final Location start = player.getLocation();
					GeneralMethods.tryDirectMotion(this, player, new Vector(),
							(affected, actual) -> actual.lengthSquared() == 0
									&& acceptsSteering(affected, actual, start, FlightMode.LEVITATE));
					if (isRemoved()) return;
				}
				case BloodRules.DEEPFLIGHT_OP_STEER -> steer();
				default -> throw new IllegalStateException("Unknown flight operation");
			}
		}
	}

	private int selectMode() {
		FlightMode oldMode = this.mode;

		int slot = player.getInventory().getHeldItemSlot();
		mode = MODES[BloodRules.glide_flight_slot(mode.ordinal(), slot)];
		int requested = mode.ordinal();
		boolean allowed = player.hasPermission("bending.ability.Flight." + mode.name());
		if (!allowed) mode = oldMode;
		int transition = BloodRules.glide_transition(oldMode.ordinal(), requested, allowed,
				allowed || player.hasPermission("bending.ability.Flight." + oldMode.name()));
		if (transition >= 0) mode = MODES[transition & 3];
		return BloodRules.deepflight_actions(transition);
	}

	private void steer() {
		player.setFlying(false);
		player.setAllowFlight(false);
		Vector look = GeneralMethods.getBendingEye(player).getDirection();
		double[] steering = {look.getX(), look.getY(), look.getZ()};
		BloodRules.wind_flight(mode == FlightMode.GLIDE, glideSpeed, baseSpeed, speedLevel, speedStep, steering);
		Vector motion = new Vector(steering[0], steering[1], steering[2]);
		if (!hasSteeringRoute(motion)) motion.zero();
		final Location start = player.getLocation();
		final FlightMode steeringMode = mode;
		if (GeneralMethods.tryDirectMotion(this, player, motion,
				(affected, actual) -> acceptsSteering(affected, actual, start, steeringMode))) {
			final Vector applied = player.getVelocity();
			particles();
			if (BloodRules.deepflight_contact(steeringMode.ordinal(), applied.getX(), applied.getY(), applied.getZ(),
					getCurrentTick(), nextContact, contactDamage)) {
				strike(applied);
			}
		}
	}

    private boolean hasSteeringRoute(final Vector motion) {
        if (!clearMotion(player, motion)) return false;
        for (final Entity passenger : player.getPassengers()) {
            var gate348 = BloodGate.FlightMultiAbility_hasSteeringRoute_gate1.observe(passenger != rider);
            if (gate348.probe == 2) gate348 = gate348.observe(mounted);
            if (gate348.probe == 3) gate348 = gate348.observe(eligiblePassenger(rider));
            if (gate348.probe == 4) gate348 = gate348.observe(clearMotion(passenger, motion));
            if (gate348.accept()) return false;
        }
        return true;
    }

    private boolean acceptsSteering(final Entity affected, final Vector actual, final Location start,
                                    final FlightMode steeringMode) {
        var decision251 = BloodGate.FlightMultiAbility_acceptsSteering_decision1.observe(affected == player);
        if (decision251.probe == 2) decision251 = decision251.observe(canContinue());
        if (decision251.probe == 3) decision251 = decision251.observe(player.getWorld() == start.getWorld());
        if (decision251.probe == 4) decision251 = decision251.observe(BloodRules.flight_steering(mode == steeringMode, player.isOnline(), player.isDead(), player.isInsideVehicle(), player.getLocation().distanceSquared(start), actual.lengthSquared()));
        if (decision251.probe == 5) decision251 = decision251.observe(hasSteeringRoute(actual));
        return decision251.accept();
    }

    private boolean canStrike(LivingEntity target, Location center) {
        var gate349 = BloodGate.FlightMultiAbility_canStrike_gate1.observe(target == player);
        if (gate349.probe == 2) gate349 = gate349.observe(canContinue());
        if (gate349.probe == 3) gate349 = gate349.observe(mode != FlightMode.SOAR);
        if (gate349.probe == 4) gate349 = gate349.observe(player.getPassengers().contains(target));
        if (gate349.probe == 5) gate349 = gate349.observe(AirWallImpact.allowed(this, target));
        if (gate349.accept()) return false;
        Location feet = player.getLocation();
		// Protection hooks can move either participant before contact is sampled.
		if (castWorld == null || feet.getWorld() != castWorld || target.getWorld() != castWorld
				|| center.getWorld() != castWorld) return false;
        Location contact = target.getBoundingBox().getCenter().toLocation(castWorld);
        Location eye = player.getEyeLocation();
        var decision252 = BloodGate.FlightMultiAbility_canStrike_decision1.observe(BloodRules.deepflight_hit(feet.getX(), feet.getY(), feet.getZ(), center.getX(), center.getY(), center.getZ(), contact.getX(), contact.getY(), contact.getZ()));
        if (decision252.probe == 2) decision252 = decision252.observe(AirShield.blocksAttack(this, contact));
        if (decision252.probe == 3) decision252 = decision252.observe(AirMovementRoute.clear(this, eye, contact.toVector().subtract(eye.toVector()), .05));
        return decision252.accept();
    }

    private void strike(final Vector applied) {
        final Location center = player.getLocation().add(0, 1, 0);
        for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, center, 1.3)) {
            if (!(entity instanceof LivingEntity living) || !canStrike(living, center)) continue;
            final double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(entity, contactDamage, this);
            if (isRemoved()) return;
            long now = getCurrentTick();
            double[] motion = { applied.getX(), applied.getY(), applied.getZ() };
            long next = BloodRules.flight_impact(healthBefore, living.getHealth(), living.getAbsorptionAmount(), now, motion);
            if (next == now) continue;
            nextContact = next;
            if (!canStrike(living, center)) break;
            final Vector push = new Vector(motion[0], motion[1], motion[2]);
            GeneralMethods.trySetVelocity(this, living, push, (affected, actual) ->
                    affected == living && canStrike(living, center)
                            && AirMovementRoute.permitsImpulse(this, living, actual));
            break;
        }
    }

	private void particles() {
		this.player.getWorld().spawnParticle(Particle.CLOUD, GeneralMethods.getRightSide(this.player.getLocation(), 0.55).add(this.player.getVelocity().clone()), 1, 0, 0, 0, 0, null, true);
		this.player.getWorld().spawnParticle(Particle.CLOUD, GeneralMethods.getLeftSide(this.player.getLocation(), 0.55).add(this.player.getVelocity().clone()), 1, 0, 0, 0, 0, null, true);
	}

    public static boolean isLevitating(Player player) {
        FlightMultiAbility flight = getAbility(player, FlightMultiAbility.class);
        var decision253 = BloodGate.FlightMultiAbility_isLevitating_decision1.observe(flight != null);
        if (decision253.probe == 2) decision253 = decision253.observe(flight.closing);
        if (decision253.probe == 3) decision253 = decision253.observe(flight.mode == FlightMode.LEVITATE);
        return decision253.accept();
    }

    /** Vanilla movement must also validate the entire carried player's path. */
    public static boolean permitsLevitationMove(Player player, Location from, Location to) {
        FlightMultiAbility flight = getAbility(player, FlightMultiAbility.class);
        if (flight == null) return true;
        double[] delta = {to.getX(), to.getY(), to.getZ()};
        if (!BloodRules.glide_passenger_move(flight.mode.ordinal(), flight.mounted, from.getWorld() == to.getWorld(),
                from.getX(), from.getY(), from.getZ(), delta)) return true;
        Vector movement = new Vector(delta[0], delta[1], delta[2]);
        if (!flight.clearMotion(player, from, movement)) return false;
        for (Entity passenger : player.getPassengers()) {
            var gate350 = BloodGate.FlightMultiAbility_permitsLevitationMove_gate1.observe(passenger != flight.rider);
            if (gate350.probe == 2) gate350 = gate350.observe(flight.mounted);
            if (gate350.probe == 3) gate350 = gate350.observe(flight.eligiblePassenger(flight.rider));
            if (gate350.probe == 4) gate350 = gate350.observe(flight.clearMotion(passenger, movement));
            if (gate350.accept()) return false;
        }
        return true;
    }

    private boolean clearMotion(Entity entity, Vector motion) {
        return clearMotion(entity, entity.getLocation(), motion);
    }

    private boolean clearMotion(Entity entity, Location position, Vector motion) {
        int route = BloodRules.currents_route(position.getWorld() == castWorld, motion.lengthSquared());
        if (route <= 0) return route == 0;
        Player passenger = entity instanceof Player target && target != player ? target : null;
        if (!AirMovementRoute.permitted(this, passenger, position, motion)) return false;
        double[] sweep = new double[3];
        double width = BloodRules.flight_envelope(passenger != null, passenger == null ? 0 : entity.getWidth(),
                entity.getHeight(), passenger == null ? player.getEyeHeight() : 0, sweep);
        Location feet = position.clone().add(0, sweep[0], 0);
        Location head = position.clone().add(0, sweep[1], 0);
        var decision254 = BloodGate.FlightMultiAbility_clearMotion_decision1.observe(AirMovementRoute.clear(this, passenger, feet, motion, width));
        if (decision254.probe == 2) decision254 = decision254.observe(AirMovementRoute.clear(this, passenger, head, motion, sweep[2]));
        return decision254.accept();
    }

	private boolean eligiblePassenger(Player candidate) {
		var decision255 = BloodGate.FlightMultiAbility_eligiblePassenger_decision1.observe(candidate != null);
		if (decision255.probe == 2) decision255 = decision255.observe(candidate != player);
		if (decision255.probe == 3) decision255 = decision255.observe(closing);
		if (decision255.probe == 4) decision255 = decision255.observe(BloodRules.currents_passenger(player.isOnline(), player.isDead(), player.getWorld() == castWorld, player.isInsideVehicle(), candidate.getWorld() == castWorld, candidate.isOnline(), candidate.isValid(), candidate.isDead(), candidate.getGameMode() == GameMode.SPECTATOR, candidate.isSneaking(), flying.contains(candidate.getUniqueId())));
		if (decision255.probe == 5) decision255 = decision255.observe(player.canSee(candidate));
		if (decision255.probe == 6) decision255 = decision255.observe(candidate.canSee(player));
		if (decision255.probe == 7) decision255 = decision255.observe(RegionProtection.isRegionProtected(player, candidate.getLocation(), this));
		if (decision255.probe == 8) decision255 = decision255.observe(RegionProtection.isRegionProtected(candidate, candidate.getLocation(), this));
		return decision255.accept();
	}

	/** A use gesture can miss the native interaction box while still aiming at a nearby player. */
	public void requestAimedCarry() {
		var gate351 = BloodGate.FlightMultiAbility_requestAimedCarry_gate1.observe(canContinue());
		if (gate351.probe == 2) gate351 = gate351.observe(rider != null);
		if (gate351.probe == 3) gate351 = gate351.observe(player.getPassengers().isEmpty());
		if (gate351.accept()) return;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector direction = eye.getDirection();
		Player nearest = null;
		double distance = 9;
		double[] ray = new double[4];
		for (Entity body : castWorld.getNearbyEntities(eye, 3, 3, 3)) {
			if (!(body instanceof Player target) || target == player) continue;
			Vector center = target.getBoundingBox().getCenter();
			var decision256 = BloodGate.FlightMultiAbility_requestAimedCarry_decision1.observe(BloodRules.deepflight_aim(center.getX(), center.getY(), center.getZ(), eye.getX(), eye.getY(), eye.getZ(), direction.getX(), direction.getY(), direction.getZ(), target.getWidth(), distance, ray));
			if (decision256.probe == 2) decision256 = decision256.observe(readyPassenger(target));
			if (decision256.probe == 3) decision256 = decision256.observe(AirMovementRoute.clear(this, eye, new Vector(ray[0], ray[1], ray[2]), .05));
			if (decision256.accept()) continue;
			nearest = target;
			distance = ray[3];
		}
		if (nearest != null) requestCarry(nearest);
	}

	private boolean readyPassenger(Player candidate) {
		var decision257 = BloodGate.FlightMultiAbility_readyPassenger_decision1.observe(eligiblePassenger(candidate));
		if (decision257.probe == 2) decision257 = decision257.observe(BloodRules.glide_passenger_free(candidate.isInsideVehicle(), !candidate.getPassengers().isEmpty(), !player.getPassengers().isEmpty()));
		if (decision257.accept()) return false;
		Location from = candidate.getLocation(), to = player.getLocation();
		if (from.getWorld() != castWorld || to.getWorld() != castWorld) return false;
		double[] lift = new double[3];
		var decision258 = BloodGate.FlightMultiAbility_readyPassenger_decision2.observe(BloodRules.currents_mount(from.distanceSquared(to), from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), lift));
		if (decision258.probe == 2) decision258 = decision258.observe(clearMotion(candidate, new Vector(lift[0], lift[1], lift[2])));
		return decision258.accept();
	}

	public void requestCarry(final Player candidate) {
		var gate352 = BloodGate.FlightMultiAbility_requestCarry_gate1.observe(canContinue());
		if (gate352.probe == 2) gate352 = gate352.observe(flying.contains(player.getUniqueId()));
		if (gate352.accept()) return;
		int offer = BloodRules.flight_offer(!player.getPassengers().isEmpty(),
				candidate != null && flying.contains(candidate.getUniqueId()), rider != null,
				candidate != null && offered.containsKey(candidate.getUniqueId()), offered.size());
		if (offer < 0) return;
		if (offer != 0) {
			String reason = switch (offer) {
				case 1 -> "AlreadyHavePassenger";
				case 2 -> "CannotRequestAlreadyFlyingPlayer";
				default -> "CarryAlreadyRequest";
			};
			player.sendMessage(UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight." + reason));
			return;
		}
		if (!readyPassenger(candidate)) return;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector center = candidate.getBoundingBox().getCenter();
		Vector aim = eye.getDirection();
		double[] ray = new double[4];
		var decision259 = BloodGate.FlightMultiAbility_requestCarry_decision1.observe(BloodRules.deepflight_aim(center.getX(), center.getY(), center.getZ(), eye.getX(), eye.getY(), eye.getZ(), aim.getX(), aim.getY(), aim.getZ(), candidate.getWidth(), 9, ray));
		if (decision259.probe == 2) decision259 = decision259.observe(AirMovementRoute.clear(this, eye, new Vector(ray[0], ray[1], ray[2]), .05));
		if (decision259.accept()) return;
		boolean live = canContinue();
		long deadline = BloodRules.glide_invite(getCurrentTick(), live, rider != null,
				live && rider == null && offered.containsKey(candidate.getUniqueId()));
		if (deadline < 0) return;

		rider = candidate;
		offered.put(rider.getUniqueId(), this);
		expires = deadline;
		requestedMap.put(player.getUniqueId(), rider.getUniqueId());
		requestTime.put(player.getUniqueId(), System.currentTimeMillis()); // Legacy API timestamp only.
		player.sendMessage(UiColors.POSITIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.PassengerRequest")
				.replace("{target}", UiColors.LINK + rider.getName() + UiColors.POSITIVE));
		rider.sendMessage(UiColors.LINK + invitation());
	}

	private String invitation() {
		return ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.PlayerRequest",
				"{target} offered you a flight. Right-click them within 10 seconds to ride. Sneak to leave.")
				.replace("{target}", player.getName());
	}

	private void tickPassenger() {
		int probe = BloodRules.glide_passenger_probe(rider != null, mounted, getCurrentTick(), expires);
		if (probe == 0) return;
		boolean valid = switch (probe) {
			case 2 -> eligiblePassenger(rider);
			case 1 -> readyPassenger(rider);
			default -> false;
		};
		int action = BloodRules.flight_ride(mounted, valid, valid && mounted && rider.getVehicle() == player,
				getCurrentTick(), expires, acceptAt, acceptance != null && acceptance.isCancelled());
		if (action < 0) releasePassenger();
		if (action <= 0) return;
		acceptance = null;
		acceptAt = -1;
		Player accepted = rider;
		var decision260 = BloodGate.FlightMultiAbility_tickPassenger_decision1.observe(player.addPassenger(accepted));
		if (decision260.probe == 2) decision260 = decision260.observe(accepted.getVehicle() == player);
		boolean attached = decision260.accept();
		for (int plan = BloodRules.deepflight_attachment(closing, rider == accepted, attached); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.DEEPFLIGHT_OP_DETACH -> detach(accepted);
				case BloodRules.DEEPFLIGHT_OP_RELEASE -> { mounted = false; releasePassenger(); }
				case BloodRules.DEEPFLIGHT_OP_MOUNTED -> mounted = true;
				case BloodRules.DEEPFLIGHT_OP_ELIGIBLE -> {
					if (!eligiblePassenger(accepted)) { releasePassenger(); return; }
				}
				case BloodRules.DEEPFLIGHT_OP_ACCEPT -> announcePassenger(accepted);
				default -> throw new IllegalStateException("Unknown passenger transition");
			}
		}
	}

	private void announcePassenger(Player accepted) {
		requestedMap.remove(player.getUniqueId());
		requestTime.remove(player.getUniqueId());
		player.sendMessage(UiColors.POSITIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.CarryRequestAccepted")
				.replace("{target}", UiColors.LINK + accepted.getName() + UiColors.POSITIVE));
	}

	private void releasePassenger() {
		Player previous = rider;
		if (previous == null) return;
		boolean attached = mounted;
		rider = null;
		mounted = false;
		acceptance = null;
		acceptAt = -1;
		offered.remove(previous.getUniqueId(), this);
		requestedMap.remove(player.getUniqueId());
		requestTime.remove(player.getUniqueId());
		var effectGate49 = BloodGate.FlightMultiAbility_releasePassenger_effect1.observe(attached);
		if (effectGate49.probe == 2) effectGate49 = effectGate49.observe(previous.getVehicle() == player);
		if (effectGate49.accept()) detach(previous);
	}

	// A plugin may cancel the initial dismount. Retry only this carrier/passenger pair.
	private record Dismount(Player carrier, Player rider) {}
	private static final Map<UUID, Dismount> deferredDismounts = new HashMap<>();

	private void detach(Player previous) {
		Dismount request = new Dismount(player, previous);
		deferredDismounts.put(previous.getUniqueId(), request);
		tryDismount(request);
	}

	private static void tryDismount(Dismount request) {
		Player rider = request.rider();
		Player carrier = request.carrier();
		var effectGate50 = BloodGate.FlightMultiAbility_tryDismount_effect1.observe(rider.getVehicle() == carrier);
		if (effectGate50.probe == 2) effectGate50 = effectGate50.observe(offered.containsKey(rider.getUniqueId()));
		if (effectGate50.accept()) carrier.removePassenger(rider);
		if (!BloodRules.currents_dismount_pending(rider.getVehicle() == carrier, carrier.isOnline(), rider.isOnline(),
				offered.containsKey(rider.getUniqueId()))) deferredDismounts.remove(rider.getUniqueId(), request);
	}

	public static void retryDismounts() {
		if (deferredDismounts.isEmpty()) return;
		for (Dismount request : java.util.List.copyOf(deferredDismounts.values())) tryDismount(request);
	}

	/** Handle even a press and release between two flight ticks, without ending the carrier's own flight. */
	public static void releaseRide(final Player player) {
		FlightMultiAbility carrier = offered.get(player.getUniqueId());
		var liveBranch51 = BloodGate.FlightMultiAbility_releaseRide_branch1.observe(carrier != null);
		if (liveBranch51.probe == 2) liveBranch51 = liveBranch51.observe(carrier.rider == player);
		if (liveBranch51.accept()) carrier.releasePassenger();
	}

	public static void stopFor(final Player player) {
		releaseRide(player);
		FlightMultiAbility flight = getAbility(player, FlightMultiAbility.class);
		if (flight != null) flight.remove();
	}

	private void restoreSpeed() {
		if (Float.compare(player.getFlySpeed(), levitateSpeed) == 0) player.setFlySpeed(originalFlySpeed);
	}

	@Override
	public void remove() {
		var gate353 = BloodGate.FlightMultiAbility_remove_gate1.observe(closing);
		if (gate353.probe == 2) gate353 = gate353.observe(isRemoved());
		if (gate353.accept()) return;
		closing = true;
		try {
			if (!isStarted()) return;
			flying.remove(player.getUniqueId());
			releasePassenger();
			for (int plan = BloodRules.deepflight_close(acquired, mode.ordinal()); plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.DEEPFLIGHT_OP_RESTORE -> restoreSpeed();
					case BloodRules.DEEPFLIGHT_OP_REVOKE -> flightHandler.removeInstance(player, ID);
					case BloodRules.DEEPFLIGHT_OP_FOLD -> { if (player.isGliding()) player.setGliding(false); }
					case BloodRules.DEEPFLIGHT_OP_COOLDOWN -> bPlayer.addCooldown(this);
					case BloodRules.DEEPFLIGHT_OP_UNBIND -> { if (ownsOverlay()) MultiAbilityManager.unbindMultiAbility(player); }
					default -> throw new IllegalStateException("Unknown flight cleanup");
				}
			}
		} finally {
			super.remove();
		}
	}

	@Override
	public ArrayList<MultiAbilityInfoSub> getMultiAbilities() {
		final ArrayList<MultiAbilityInfoSub> abils = new ArrayList<>();
		abils.add(new MultiAbilityInfoSub("Soar", Element.FLIGHT));
		abils.add(new MultiAbilityInfoSub("Glide", Element.FLIGHT));
		abils.add(new MultiAbilityInfoSub("Levitate", Element.FLIGHT));
		abils.add(new MultiAbilityInfoSub("Ending", Element.FLIGHT));
		return abils;
	}

	public void manageSoarSpeed() {
		int next = BloodRules.currents_cycle(speedLevel, speedLevels);
		if (next < 0) return;
		speedLevel = next;
		String label = speedLevels == 3 ? new String[]{"Slow", "Normal", "Fast"}[speedLevel] : Integer.toString(speedLevel + 1);
		ChatUtil.sendActionBar(getElement().getColor() + "Flight speed: " + UiColors.TITLE + label + UiColors.MUTED + " (" + (speedLevel + 1) + "/" + speedLevels + ")", player);
	}

	public String getModeName() {
		return switch (mode) {
			case SOAR -> "Soar";
			case GLIDE -> "Glide";
			case LEVITATE -> "Levitate";
			case ENDING -> "Ending";
		};
	}

	/** One-based, as displayed when cycling Soar speed. */
	public int getSpeedLevel() {
		return speedLevel + 1;
	}

	public void cancel(final String reason) {
		var gate354 = BloodGate.FlightMultiAbility_cancel_gate1.observe(closing);
		if (gate354.probe == 2) gate354 = gate354.observe(player.isOnline());
		if (gate354.probe == 3) gate354 = gate354.observe(MovementHandler.isStopped(player));
		if (gate354.probe == 4) gate354 = gate354.observe(bPlayer.isChiBlocked());
		if (gate354.accept()) {
			ChatUtil.sendActionBar(UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.FlightCancelledReason")
					.replace("{reason}", reason), player);
		}
		remove();
	}

	public static Set<UUID> getFlyingPlayers() {
		return flying;
	}

	public static void acceptCarryRequest(final Player requested, final Player requester) {
		acceptCarryRequest(requested, requester, null);
	}

	public static void acceptCarryRequest(Player requested, Player requester, PlayerInteractEntityEvent event) {
		FlightMultiAbility flight = offered.get(requested.getUniqueId());
		var gate355 = BloodGate.FlightMultiAbility_acceptCarryRequest_gate1.observe(requestedCarry(requested, requester));
		if (gate355.probe == 2) gate355 = gate355.observe(flight.acceptAt >= 0);
		if (gate355.probe == 3) gate355 = gate355.observe(flight.canContinue());
		if (gate355.accept()) return;
		long acceptedAt = BloodRules.currents_accept(getCurrentTick(), event == null, event != null && event.isCancelled(),
				event != null && event.getPlayer() == requested, event != null && event.getRightClicked() == requester,
				event != null && event.getHand() == org.bukkit.inventory.EquipmentSlot.HAND);
		if (acceptedAt < 0) return;
		// Defer until all listeners have had the opportunity to veto the click.
		flight.acceptance = event;
		flight.acceptAt = acceptedAt;
	}

	public static boolean requestedCarry(final Player requested, final Player requester) {
		FlightMultiAbility flight = offered.get(requested.getUniqueId());
		var decision261 = BloodGate.FlightMultiAbility_requestedCarry_decision1.observe(flight != null);
		if (decision261.probe == 2) decision261 = decision261.observe(BloodRules.currents_requested(flight.player == requester, flight.rider == requested, flight.mounted, getCurrentTick(), flight.expires));
		return decision261.accept();
	}
}
