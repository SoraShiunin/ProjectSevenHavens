package com.projectsevenhavens.airbending.flight;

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

		if (bPlayer == null || this.bPlayer.isOnCooldown(this)) {
			return;
		}

		final FlightMultiAbility f = getAbility(player, FlightMultiAbility.class);
		if (f != null) {
			if (!f.canContinue()) {
				f.remove();
				return;
			}

			switch (player.getInventory().getHeldItemSlot()) {
				case 0:
					if (player.hasPermission("bending.ability.Flight.Soar")) f.manageSoarSpeed();
					break;
				case 3:
					if (player.hasPermission("bending.ability.Flight.Ending")) f.remove();
					break;
			}
			return;
		}

		if (player.isInsideVehicle() || !player.getPassengers().isEmpty() || player.isGliding() || player.isOnGround()
				|| isWater(player.getEyeLocation().getBlock()) || MultiAbilityManager.hasMultiAbilityBound(player)
				|| hasAbility(player, AirSpout.class) || hasAbility(player, WaterSpout.class)
				|| !bPlayer.canBend(this) || !player.hasPermission("bending.ability.Flight.Soar")
				|| flying.size() + starting.size() >= 256 || !starting.add(player.getUniqueId())) return;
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

		this.speedLevels = Math.max(1, Math.min(5, getConfig().getInt("Abilities.Air.Flight.SpeedLevels", 3)));
		this.speedStep = getConfig().getDouble("Abilities.Air.Flight.SpeedStep", .35);
		this.glideSpeed = getConfig().getDouble("Abilities.Air.Flight.GlideSpeed", .55);
		this.levitateSpeed = (float) Math.max(.01, Math.min(1, getConfig().getDouble("Abilities.Air.Flight.LevitateSpeed", .45) * .1));
		this.contactDamage = getConfig().getDouble("Abilities.Air.Flight.ContactDamage", 2);
		start(false);
		if (!isStarted() || isRemoved()) return;
		if (MultiAbilityManager.hasMultiAbilityBound(player) || !bPlayer.canBend(this)
				|| player.getWorld() != castWorld || player.getInventory().getHeldItemSlot() + 1 != castSlot) {
			remove();
			return;
		}
		MultiAbilityManager.bindMultiAbility(player, getName());
		if (isRemoved()) {
			if (ownsOverlay()) MultiAbilityManager.unbindMultiAbility(player);
			return;
		}
		if (!ownsOverlay()) {
			remove();
			return;
		}
		if (!canContinue() || player.isOnGround() || !player.hasPermission("bending.ability.Flight.Soar")
				|| player.isGliding() || !player.getPassengers().isEmpty() || isWater(player.getEyeLocation().getBlock())
				|| !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
			remove();
			return;
		}
		ChatUtil.castStarted(this);
		CoreAbility conflict = getAbility(player, FireJet.class);
		if (conflict != null) conflict.remove();
		if (isRemoved()) return;
		AirScooter.check(player);
		if (isRemoved() || !canContinue()) {
			if (!isRemoved()) remove();
			return;
		}
		flightHandler.createInstance(player, ID);
		acquired = true;
		flying.add(player.getUniqueId());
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
		return true;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	private boolean ownsOverlay() {
		return getName().equals(MultiAbilityManager.getBoundMultiAbility(player));
	}

	private boolean canContinue() {
		if (closing || isRemoved() || !player.isOnline() || player.isDead() || player.isInsideVehicle()
				|| player.getGameMode() == GameMode.SPECTATOR || !player.isValid()
				|| player.getWorld() != castWorld || !ownsOverlay() || duration > 0 && getRunningTicks() * 50L >= duration) return false;
		var original = MultiAbilityManager.playerAbilities.get(player);
		return original != null && getName().equalsIgnoreCase(original.get(castSlot)) && bPlayer.canBendIgnoreBinds(this);
	}

	@Override
	public void progress() {
		if (!canContinue() || player.isOnGround() || isWater(player.getEyeLocation().getBlock())) {
			remove();
			return;
		}
		tickPassenger();
		if (!canContinue()) {
			remove();
			return;
		}
		player.setFallDistance(0F);

		FlightMode oldMode = this.mode;

		switch (this.player.getInventory().getHeldItemSlot()) {
			case 0:
				this.mode = FlightMode.SOAR;
				break;
			case 1:
				this.mode = FlightMode.GLIDE;
				
				break;
			case 2:
				this.mode = FlightMode.LEVITATE;
				break;
			case 3:
				this.mode = FlightMode.ENDING;
				break;
		}

		if (!player.hasPermission("bending.ability.Flight." + mode.name())) {
			this.mode = oldMode;
			if (!player.hasPermission("bending.ability.Flight." + mode.name())) {
				remove();
				return;
			}
		}

		if (oldMode == FlightMode.LEVITATE && this.mode != oldMode) restoreSpeed();
		if (mode == FlightMode.ENDING) {
			remove();
			return;
		}
		// Leave the accepted SwiftStream launch intact for one tick, then resume normal steering.
		if (SwiftStream.launching(player)) return;
		if (mode == FlightMode.LEVITATE) {
			player.setGliding(false);
			if (!canContinue()) { remove(); return; }
			player.setAllowFlight(true);
			player.setFlying(true);
			player.setFlySpeed(levitateSpeed);
			if (oldMode != FlightMode.LEVITATE) {
				final Location start = player.getLocation();
				// Stop inherited Soar/Glide momentum once; don't overwrite controlled flight each tick.
				GeneralMethods.tryDirectMotion(this, player, new Vector(),
						(affected, actual) -> actual.lengthSquared() == 0
								&& acceptsSteering(affected, actual, start, FlightMode.LEVITATE));
				if (isRemoved()) return;
			}
		} else {
			player.setGliding(true);
			if (!canContinue()) { remove(); return; }
			player.setFlying(false);
			player.setAllowFlight(false);
			Vector motion = GeneralMethods.getBendingEye(player).getDirection();
			if (mode == FlightMode.GLIDE) motion.setY(Math.min(-.04, motion.getY())).normalize();
			motion.multiply(Math.max(0, Math.min(4, mode == FlightMode.GLIDE ? glideSpeed : baseSpeed + speedLevel * speedStep)));
			if (!hasSteeringRoute(motion)) motion.zero();
			final Location start = player.getLocation();
			final FlightMode steeringMode = mode;
			if (GeneralMethods.tryDirectMotion(this, player, motion,
					(affected, actual) -> acceptsSteering(affected, actual, start, steeringMode))) {
				final Vector applied = player.getVelocity();
				particles();
				if (steeringMode == FlightMode.SOAR && applied.lengthSquared() > .75 * .75
						&& getCurrentTick() >= nextContact) {
					strike(applied);
				}
			}
		}

	}

    private boolean hasSteeringRoute(final Vector motion) {
        final double length = motion.lengthSquared();
        if (!Double.isFinite(length) || length > 25 || !clearMotion(player, motion)) return false;
        for (final Entity passenger : player.getPassengers()) {
            if (passenger != rider || !mounted || !eligiblePassenger(rider) || !clearMotion(passenger, motion)) return false;
        }
        return true;
    }

    private boolean acceptsSteering(final Entity affected, final Vector actual, final Location start,
                                    final FlightMode steeringMode) {
        return affected == player && canContinue() && mode == steeringMode && player.isOnline() && !player.isDead()
                && !player.isInsideVehicle() && player.getWorld() == start.getWorld()
                && player.getLocation().distanceSquared(start) < .000001
                && hasSteeringRoute(actual);
    }

    private boolean canStrike(LivingEntity target, Location center) {
        if (target == player || !canContinue() || mode != FlightMode.SOAR
                || player.getPassengers().contains(target) || !AirWallImpact.allowed(this, target)
                || player.getLocation().add(0, 1, 0).distanceSquared(center) > .000001) return false;
        Location contact = target.getBoundingBox().getCenter().toLocation(castWorld);
        Location eye = player.getEyeLocation();
        return contact.distanceSquared(center) <= 1.3 * 1.3 && !AirShield.blocksAttack(this, contact)
                && AirMovementRoute.clear(this, eye, contact.toVector().subtract(eye.toVector()), .05);
    }

    private void strike(final Vector applied) {
        if (contactDamage <= 0) return;
        final Location center = player.getLocation().add(0, 1, 0);
        for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, center, 1.3)) {
            if (!(entity instanceof LivingEntity living) || !canStrike(living, center)) continue;
            final double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(entity, contactDamage, this);
            if (isRemoved()) return;
            if (living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
            nextContact = getCurrentTick() + 10;
            if (!canStrike(living, center)) break;
            final Vector push = applied.clone();
            if (push.lengthSquared() > 4) push.normalize().multiply(2);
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
        return flight != null && !flight.closing && flight.mode == FlightMode.LEVITATE;
    }

    /** Vanilla movement must also validate the entire carried player's path. */
    public static boolean permitsLevitationMove(Player player, Location from, Location to) {
        FlightMultiAbility flight = getAbility(player, FlightMultiAbility.class);
        if (flight == null || (flight.mode != FlightMode.LEVITATE && !flight.mounted) || from.getWorld() != to.getWorld()) return true;
        Vector movement = to.toVector().subtract(from.toVector());
        if (!flight.clearMotion(player, from, movement)) return false;
        for (Entity passenger : player.getPassengers()) {
            if (passenger != flight.rider || !flight.mounted || !flight.eligiblePassenger(flight.rider)
                    || !flight.clearMotion(passenger, movement)) return false;
        }
        return true;
    }

    private boolean clearMotion(Entity entity, Vector motion) {
        return clearMotion(entity, entity.getLocation(), motion);
    }

    private boolean clearMotion(Entity entity, Location position, Vector motion) {
        if (position.getWorld() != castWorld || !Double.isFinite(motion.lengthSquared()) || motion.lengthSquared() > 25) return false;
        if (motion.lengthSquared() < .000001) return true;
        Player passenger = entity instanceof Player target && target != player ? target : null;
        if (!AirMovementRoute.permitted(this, passenger, position, motion)) return false;
        double width = passenger == null ? .3 : Math.min(.5, entity.getWidth() / 2 + .05);
        // Keep the boarding envelope flush with the ground for a standing passenger.
        double height = Math.min(3, entity.getHeight());
        Location feet = position.clone().add(0, passenger == null ? .2 : width, 0);
        double headHeight = passenger == null ? player.getEyeHeight() : Math.max(width, height - width);
        Location head = position.clone().add(0, headHeight, 0);
        return AirMovementRoute.clear(this, passenger, feet, motion, width)
                && AirMovementRoute.clear(this, passenger, head, motion, passenger == null ? .35 : width);
    }

	private boolean eligiblePassenger(Player candidate) {
		return candidate != null && candidate != player && !closing && player.isOnline() && !player.isDead()
				&& player.getWorld() == castWorld && !player.isInsideVehicle()
				&& candidate.getWorld() == castWorld && candidate.isOnline() && candidate.isValid() && !candidate.isDead()
				&& candidate.getGameMode() != GameMode.SPECTATOR && !candidate.isSneaking()
				&& player.canSee(candidate) && candidate.canSee(player) && !flying.contains(candidate.getUniqueId())
				&& !RegionProtection.isRegionProtected(player, candidate.getLocation(), this)
				&& !RegionProtection.isRegionProtected(candidate, candidate.getLocation(), this);
	}

	/** A use gesture can miss the native interaction box while still aiming at a nearby player. */
	public void requestAimedCarry() {
		if (!canContinue() || rider != null || !player.getPassengers().isEmpty()) return;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector direction = eye.getDirection();
		Player nearest = null;
		double distance = 9;
		for (Entity body : castWorld.getNearbyEntities(eye, 3, 3, 3)) {
			if (!(body instanceof Player target) || target == player) continue;
			Vector delta = target.getBoundingBox().getCenter().subtract(eye.toVector());
			if (delta.lengthSquared() > distance) continue;
			double along = Math.clamp(delta.dot(direction), 0, 3);
			double radius = Math.max(.8, target.getWidth() / 2);
			if (delta.distanceSquared(direction.clone().multiply(along)) > radius * radius
					|| !readyPassenger(target) || !AirMovementRoute.clear(this, eye, delta, .05)) continue;
			nearest = target;
			distance = delta.lengthSquared();
		}
		if (nearest != null) requestCarry(nearest);
	}

	private boolean readyPassenger(Player candidate) {
		return eligiblePassenger(candidate) && !candidate.isInsideVehicle() && candidate.getPassengers().isEmpty()
				&& player.getPassengers().isEmpty() && candidate.getLocation().distanceSquared(player.getLocation()) <= 16
				&& clearMotion(candidate, player.getLocation().add(0, 1.5, 0).toVector().subtract(candidate.getLocation().toVector()));
	}

	public void requestCarry(final Player candidate) {
		if (!canContinue() || !flying.contains(player.getUniqueId())) return;
		if (!player.getPassengers().isEmpty()) {
			player.sendMessage(UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.AlreadyHavePassenger"));
			return;
		}
		if (flying.contains(candidate.getUniqueId())) {
			player.sendMessage(UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.CannotRequestAlreadyFlyingPlayer"));
			return;
		}
		if (rider != null || offered.containsKey(candidate.getUniqueId())) {
			player.sendMessage(UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.CarryAlreadyRequest"));
			return;
		}
		if (offered.size() >= 128 || !readyPassenger(candidate)) return;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector to = candidate.getBoundingBox().getCenter().subtract(eye.toVector());
		Vector aim = eye.getDirection();
		double along = Math.clamp(to.dot(aim), 0, 3);
		double radius = Math.max(.8, candidate.getWidth() / 2);
		if (to.lengthSquared() > 9 || to.distanceSquared(aim.multiply(along)) > radius * radius
				|| !AirMovementRoute.clear(this, eye, to, .05) || !canContinue() || rider != null
				|| offered.containsKey(candidate.getUniqueId())) return;

		rider = candidate;
		offered.put(rider.getUniqueId(), this);
		expires = getCurrentTick() + 200;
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
		if (rider == null) return;
		if (mounted) {
			if (!eligiblePassenger(rider) || rider.getVehicle() != player) releasePassenger();
			return;
		}
		if (getCurrentTick() >= expires || !readyPassenger(rider)) {
			releasePassenger();
			return;
		}
		if (acceptAt < 0 || getCurrentTick() < acceptAt) {
			return;
		}
		if (acceptance != null && acceptance.isCancelled()) {
			releasePassenger();
			return;
		}
		acceptance = null;
		acceptAt = -1;
		Player accepted = rider;
		boolean attached = player.addPassenger(accepted) && accepted.getVehicle() == player;
		if (closing || rider != accepted) {
			if (attached) detach(accepted);
			return;
		}
		mounted = attached;
		if (!mounted || !eligiblePassenger(accepted)) {
			releasePassenger();
			return;
		}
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
		if (attached && previous.getVehicle() == player) detach(previous);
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
		if (rider.getVehicle() == carrier && !offered.containsKey(rider.getUniqueId())) carrier.removePassenger(rider);
		if (rider.getVehicle() != carrier || !carrier.isOnline() || !rider.isOnline()
				|| offered.containsKey(rider.getUniqueId())) deferredDismounts.remove(rider.getUniqueId(), request);
	}

	public static void retryDismounts() {
		if (deferredDismounts.isEmpty()) return;
		for (Dismount request : java.util.List.copyOf(deferredDismounts.values())) tryDismount(request);
	}

	/** Handle even a press and release between two flight ticks, without ending the carrier's own flight. */
	public static void releaseRide(final Player player) {
		FlightMultiAbility carrier = offered.get(player.getUniqueId());
		if (carrier != null && carrier.rider == player) carrier.releasePassenger();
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
		if (closing || isRemoved()) return;
		closing = true;
		try {
			if (!isStarted()) return;
			flying.remove(player.getUniqueId());
			releasePassenger();
			if (acquired) {
				if (mode == FlightMode.LEVITATE) restoreSpeed();
				flightHandler.removeInstance(player, ID);
				if (player.isGliding()) player.setGliding(false);
				bPlayer.addCooldown(this);
			}
			if (ownsOverlay()) MultiAbilityManager.unbindMultiAbility(player);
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
		speedLevel = (speedLevel + 1) % speedLevels;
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
		if (!closing && player.isOnline() && !MovementHandler.isStopped(player) && !bPlayer.isChiBlocked()) {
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
		if (!requestedCarry(requested, requester) || flight.acceptAt >= 0 || !flight.canContinue()
				|| event != null && (event.isCancelled() || event.getPlayer() != requested || event.getRightClicked() != requester
				|| event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND)) return;
		// Defer until all listeners have had the opportunity to veto the click.
		flight.acceptance = event;
		flight.acceptAt = getCurrentTick() + 1;
	}

	public static boolean requestedCarry(final Player requested, final Player requester) {
		FlightMultiAbility flight = offered.get(requested.getUniqueId());
		return flight != null && flight.player == requester && flight.rider == requested && !flight.mounted
				&& getCurrentTick() < flight.expires;
	}
}
