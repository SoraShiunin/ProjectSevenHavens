package com.projectsevenhavens.airbending.flight;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FlightAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.airbending.AirScooter;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.waterbending.WaterSpout;

public class FlightMultiAbility extends FlightAbility implements MultiAbility {

	public static final String ID = "FlightMultiAbility";
	public static Map<UUID, UUID> requestedMap = new HashMap<>();
	public static Map<UUID, Long> requestTime = new HashMap<>();

	private static Set<UUID> flying = new HashSet<>();
	private boolean hadGlide;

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

		if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		final FlightMultiAbility f = getAbility(player, FlightMultiAbility.class);
		if (f != null) {
			if (player.isSneaking()) {
				player.eject();
				return;
			}

			switch (player.getInventory().getHeldItemSlot()) {
				case 0:
					f.manageSoarSpeed();
					break;
				case 3:
					f.remove();
					break;
			}
			return;
		}

		if (player.isInsideVehicle() || !bPlayer.canBend(this)) {
			return;
		}

		if (isWater(player.getEyeLocation().getBlock())) {
			return;
		}

		if (player.isOnGround()) {
			return;
		}

		CoreAbility abil = null;
		if (hasAbility(player, AirSpout.class)) {
			abil = getAbility(player, AirSpout.class);
		} else if (hasAbility(player, WaterSpout.class)) {
			abil = getAbility(player, WaterSpout.class);
		} else if (hasAbility(player, FireJet.class)) {
			abil = getAbility(player, FireJet.class);
		} else if (hasAbility(player, AirScooter.class)) {
			abil = getAbility(player, AirScooter.class);
		}

		this.hadGlide = player.isGliding();

		this.originalFlySpeed = player.getFlySpeed();
		this.duration = getConfig().getLong("Abilities.Air.Flight.Duration");
		this.cooldown = getConfig().getLong("Abilities.Air.Flight.Cooldown");
		this.baseSpeed = getConfig().getDouble("Abilities.Air.Flight.BaseSpeed");

		this.speedLevels = Math.max(1, Math.min(5, getConfig().getInt("Abilities.Air.Flight.SpeedLevels", 3)));
		this.speedStep = getConfig().getDouble("Abilities.Air.Flight.SpeedStep", .35);
		this.glideSpeed = getConfig().getDouble("Abilities.Air.Flight.GlideSpeed", .55);
		this.levitateSpeed = (float) Math.max(.01, Math.min(1, getConfig().getDouble("Abilities.Air.Flight.LevitateSpeed", .45) * .1));
		this.contactDamage = getConfig().getDouble("Abilities.Air.Flight.ContactDamage", 2);
		this.start();
        if (!isStarted() || isRemoved()) return;
        if (abil != null) abil.remove();
        MultiAbilityManager.bindMultiAbility(player, "Flight");
        flightHandler.createInstance(player, ID);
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

	@Override
	public void progress() {
		if (!this.player.isOnline() || this.player.isDead() || !this.bPlayer.canBendIgnoreBinds(this)) {
			this.remove();
			return;
		}

		if (this.duration > 0) {
			if (System.currentTimeMillis() >= this.duration + this.getStartTime()) {
				this.remove();
				return;
			}
		}

		if (requestedMap.containsKey(this.player.getUniqueId())) {
			final Player p2 = Bukkit.getPlayer(requestedMap.get(this.player.getUniqueId()));
			if (p2 == null) {
				requestedMap.remove(this.player.getUniqueId());
				requestTime.remove(this.player.getUniqueId());
				this.player.sendMessage(ChatColor.RED + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.RequestedPlayerNoLongerFound"));
			} else {
				if (requestTime.get(this.player.getUniqueId()) + 15000 > System.currentTimeMillis()) {
					final long start = System.currentTimeMillis();
					if (getRunningTicks() % 5 == 0) {
                        ChatUtil.sendActionBar(ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.PlayerRequest")
                                .replace("{target}", ChatColor.WHITE + player.getName() + ChatColor.GREEN), p2);
                    }
				} else {
					requestedMap.remove(this.player.getUniqueId());
					requestTime.remove(this.player.getUniqueId());
				}
			}
		}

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

		if (!bPlayer.getPlayer().hasPermission("bending.ability.Flight." + mode.name().toLowerCase())) {
			this.mode = oldMode;
		}

		if (oldMode == FlightMode.LEVITATE && this.mode != oldMode) player.setFlySpeed(originalFlySpeed);
		if (mode == FlightMode.ENDING) {
			remove();
			return;
		}
		if (mode == FlightMode.LEVITATE) {
			player.setGliding(false);
			player.setAllowFlight(true);
			player.setFlying(true);
			player.setFlySpeed(levitateSpeed);
			if (oldMode != FlightMode.LEVITATE) {
				final Location start = player.getLocation();
				// Stop inherited Soar/Glide momentum once; don't overwrite controlled flight each tick.
				GeneralMethods.trySetVelocity(this, player, new Vector(),
						(affected, actual) -> actual.lengthSquared() == 0
								&& acceptsSteering(affected, actual, start, FlightMode.LEVITATE));
				if (isRemoved()) return;
			}
		} else {
			player.setGliding(true);
			player.setFlying(false);
			player.setAllowFlight(false);
			Vector motion = player.getEyeLocation().getDirection();
			if (mode == FlightMode.GLIDE) motion.setY(Math.min(-.04, motion.getY())).normalize();
			motion.multiply(Math.max(0, Math.min(4, mode == FlightMode.GLIDE ? glideSpeed : baseSpeed + speedLevel * speedStep)));
			if (!hasSteeringRoute(motion)) motion.zero();
			final Location start = player.getLocation();
			final FlightMode steeringMode = mode;
			if (GeneralMethods.trySetVelocity(this, player, motion,
					(affected, actual) -> acceptsSteering(affected, actual, start, steeringMode))) {
				final Vector applied = player.getVelocity();
				particles();
				if (steeringMode == FlightMode.SOAR && applied.lengthSquared() > .75 * .75
						&& player.getTicksLived() >= nextContact) {
					strike(applied);
				}
			}
		}

		if (isWater(this.player.getEyeLocation().clone().getBlock().getType())) {
			this.remove();
		}

		if (this.player.isOnGround()) {
			this.remove();
			return;
		}
	}

    private boolean hasSteeringRoute(final Vector motion) {
        final double length = motion.lengthSquared();
        if (!Double.isFinite(length) || length > 25 || !clearMotion(player, motion)) return false;
        for (final Entity passenger : player.getPassengers()) {
            if (!clearMotion(passenger, motion)) return false;
        }
        return true;
    }

    private boolean acceptsSteering(final Entity affected, final Vector actual, final Location start,
                                    final FlightMode steeringMode) {
        return affected == player && !isRemoved() && mode == steeringMode && player.isOnline() && !player.isDead()
                && !player.isInsideVehicle() && player.getWorld() == start.getWorld()
                && player.getLocation().distanceSquared(start) < .000001 && bPlayer.canBendIgnoreBinds(this)
                && hasSteeringRoute(actual);
    }

    private void strike(final Vector applied) {
        final Location center = player.getLocation().add(0, 1, 0);
        final Vector centerPoint = center.toVector();
        for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(center, 1.3)) {
            if (!(entity instanceof LivingEntity living) || living == player || player.getPassengers().contains(entity)
                    || living.getBoundingBox().getCenter().distanceSquared(centerPoint) > 1.3 * 1.3
                    || !AirWallImpact.allowed(this, living) || living.hasMetadata("BendingImmunity")
                    || AirShield.blocksAttack(this, living.getEyeLocation())
                    || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())
                    || !player.hasLineOfSight(entity)) continue;
            final double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            if (contactDamage <= 0) continue;
            DamageHandler.damageEntity(entity, contactDamage, this);
            if (living.isDead() || living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
            final Vector push = applied.clone();
            if (push.lengthSquared() > 4) push.normalize().multiply(2);
            GeneralMethods.setVelocity(this, entity, push);
            nextContact = player.getTicksLived() + 10;
            break;
        }
    }

	private void particles() {
		this.player.getWorld().spawnParticle(Particle.CLOUD, GeneralMethods.getRightSide(this.player.getLocation(), 0.55).add(this.player.getVelocity().clone()), 1, 0, 0, 0, 0, null, true);
		this.player.getWorld().spawnParticle(Particle.CLOUD, GeneralMethods.getLeftSide(this.player.getLocation(), 0.55).add(this.player.getVelocity().clone()), 1, 0, 0, 0, 0, null, true);
	}

    /** Native levitation moves the client without passing through the velocity steering path. */
    public static boolean permitsLevitationMove(Player player, Location from, Location to) {
        FlightMultiAbility flight = getAbility(player, FlightMultiAbility.class);
        if (flight == null || flight.mode != FlightMode.LEVITATE || from.getWorld() != to.getWorld()) return true;
        Vector movement = to.toVector().subtract(from.toVector());
        if (!flight.clearMotion(player, from, movement)) return false;
        for (Entity passenger : player.getPassengers()) {
            if (!flight.clearMotion(passenger, movement)) return false;
        }
        return true;
    }

    private boolean clearMotion(Entity entity, Vector motion) {
        return clearMotion(entity, entity.getLocation(), motion);
    }

    private boolean clearMotion(Entity entity, Location position, Vector motion) {
        if (motion.lengthSquared() < .000001) return true;
        Location feet = position.clone().add(0, .2, 0);
        Location head = position.clone().add(0, entity instanceof LivingEntity living ? living.getEyeHeight() : entity.getHeight(), 0);
        return AirMovementRoute.clear(this, feet, motion, .3) && AirMovementRoute.clear(this, head, motion, .35);
    }

    public void requestCarry(final Player p2) {
		if (!player.getWorld().equals(p2.getWorld()) || player.getLocation().distanceSquared(p2.getLocation()) > 9
				|| !player.hasLineOfSight(p2) || GeneralMethods.isRegionProtectedFromBuild(this, p2.getLocation())) return;
		if (!this.player.getPassengers().isEmpty()) {
			this.player.sendMessage(ChatColor.RED + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.AlreadyHavePassenger"));
			return;
		}
		if (flying.contains(p2.getUniqueId())) {
			this.player.sendMessage(ChatColor.RED + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.CannotRequestAlreadyFlyingPlayer"));
			return;
		}
		if (requestedMap.containsKey(this.player.getUniqueId())) {
			if (requestedMap.get(this.player.getUniqueId()).equals(p2.getUniqueId())) {
				this.player.sendMessage(ChatColor.RED + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.CarryAlreadyRequest"));
				return;
			}
		}
		requestedMap.put(this.player.getUniqueId(), p2.getUniqueId());
		requestTime.put(this.player.getUniqueId(), System.currentTimeMillis());
		this.player.sendMessage(ChatColor.GREEN + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.PassengerRequest").replace("{target}", ChatColor.WHITE + p2.getName()));
	}

	@Override
	public void remove() {
        if (!isStarted()) { super.remove(); return; }
		super.remove();
		this.bPlayer.addCooldown(this);
		MultiAbilityManager.unbindMultiAbility(this.player);
		flying.remove(this.player.getUniqueId());
		requestedMap.remove(player.getUniqueId());
		requestTime.remove(player.getUniqueId());
		if (this.player.isOnline() && !this.player.isDead()) {
			this.player.setFlySpeed(originalFlySpeed);
			this.player.eject();
		}
		this.flightHandler.removeInstance(this.player, ID);
		this.player.setGliding(this.hadGlide);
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
		ChatUtil.sendActionBar(ChatColor.AQUA + "Flight speed: " + label + " (" + (speedLevel + 1) + "/" + speedLevels + ")", player);
	}

	public void cancel(final String reason) {
		if (!MovementHandler.isStopped(this.player) && !this.bPlayer.isChiBlocked()) {
			final long start = System.currentTimeMillis();
			new BukkitRunnable() {
				@Override
				public void run() {
					ChatUtil.sendActionBar(ChatColor.RED + ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.FlightCancelledReason").replace("{reason}", reason), FlightMultiAbility.this.player);
					if (System.currentTimeMillis() >= start + 1000) {
						this.cancel();
					}
				}
			}.runTaskTimer(ProjectSevenHavens.plugin, 0, 1);
		}

		this.remove();
	}

	public static Set<UUID> getFlyingPlayers() {
		return flying;
	}

	public static void acceptCarryRequest(final Player requested, final Player requester) {
		FlightMultiAbility flight = getAbility(requester, FlightMultiAbility.class);
        if (!requestedCarry(requested, requester) || flight == null || !flying.contains(requester.getUniqueId())
                || System.currentTimeMillis() - requestTime.getOrDefault(requester.getUniqueId(), 0L) >= 15000
                || !requester.getWorld().equals(requested.getWorld()) || requester.getLocation().distanceSquared(requested.getLocation()) > 9
                || !requester.hasLineOfSight(requested) || !requester.getPassengers().isEmpty() || requested.isInsideVehicle()
                || GeneralMethods.isRegionProtectedFromBuild(flight, requested.getLocation()) || !requester.addPassenger(requested)) {
            return;
        }
        requester.sendMessage(ConfigManager.languageConfig.get().getString("Abilities.Air.Flight.CarryRequestAccepted").replace("{target}", ChatColor.WHITE + requested.getName() + ChatColor.GREEN));
		requestedMap.remove(requester.getUniqueId());
		requestTime.remove(requester.getUniqueId());
	}

	public static boolean requestedCarry(final Player requested, final Player requester) {
		if (requestedMap.containsKey(requester.getUniqueId())) {
			return requestedMap.get(requester.getUniqueId()).equals(requested.getUniqueId());
		}
		return false;
	}
}
