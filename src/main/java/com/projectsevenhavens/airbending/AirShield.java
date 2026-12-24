package com.projectsevenhavens.airbending;

import java.util.HashMap;
import java.util.Set;

import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.CycloneShield;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;

import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.command.Commands;

public class AirShield extends AirAbility {

	private int preparedSlots;
    private final World castWorld;
    private static final Set<String> PROJECTILES = Set.of("ARROW", "SPECTRAL_ARROW", "SNOWBALL", "EGG",
            "SMALL_FIREBALL", "FIREBALL", "DRAGON_FIREBALL", "WIND_CHARGE", "BREEZE_WIND_CHARGE", "TRIDENT");

	@Attribute(Attribute.AVATAR_STATE_TOGGLE)
	private boolean isToggledByAvatarState;
	@Attribute("Max" + Attribute.RADIUS)
	private double maxRadius;
	@Attribute("Initial" + Attribute.RADIUS)
	private double initialRadius;
	private double radius;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	private int streams;
	private int particles;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	private int fireCursor;
	private int shieldTicks;
	private double expansionSpeed;
	private HashMap<Integer, Integer> angles;
	private boolean dynamicCooldown;

	public AirShield(final Player player) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();

		this.maxRadius = Math.clamp(getConfig().getDouble("Abilities.Air.AirShield.MaxRadius"), .25, 12);
		this.initialRadius = Math.clamp(getConfig().getDouble("Abilities.Air.AirShield.InitialRadius"), .25, this.maxRadius);
		this.isToggledByAvatarState = ConfigManager.avatarStateConfig.get().getBoolean("Abilities.Air.AirShield.IsToggle");
		this.radius = this.initialRadius;
		this.cooldown = getConfig().getLong("Abilities.Air.AirShield.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.AirShield.Duration");
		this.speed = getConfig().getDouble("Abilities.Air.AirShield.Speed");
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirShield.Push");
		this.streams = Math.clamp(getConfig().getInt("Abilities.Air.AirShield.Streams"), 1, 12);
		this.particles = Math.clamp(getConfig().getInt("Abilities.Air.AirShield.Particles"), 1, 64);
		this.dynamicCooldown = getConfig().getBoolean("Abilities.Air.AirShield.DynamicCooldown"); //any unused duration from shield is removed from the cooldown
		if (this.duration == 0) {
			this.dynamicCooldown = false;
		}
		this.expansionSpeed = Math.clamp(getConfig().getDouble("Abilities.Air.AirShield.ExpansionSpeed", .3), 0, 1);
		this.angles = new HashMap<>();

		if (bPlayer == null) return;
		if (this.bPlayer.isAvatarState() && hasAbility(player, AirShield.class) && this.isToggledByAvatarState) {
			getAbility(player, AirShield.class).remove();
			return;
		}

		if (getAbilities(AirShield.class).size() >= 256 || hasAbility(player, AirShield.class) || !this.bPlayer.canBend(this)
                || player.getEyeLocation().getBlock().isLiquid()) {
			return;
		}

		int angle = 0;
		final int di = Math.max(1, (int) (this.maxRadius * 2 / this.streams));
		for (int i = -(int) this.maxRadius + di; i < (int) this.maxRadius; i += di) {
			this.angles.put(i, angle);
			angle += 90;
			if (angle == 360) {
				angle = 0;
			}
		}

		this.preparedSlots = AirInput.slots(this);
		this.start();
	}

    /** Compatibility entry point for callers that only need the shield volume. */
    @Deprecated
    public static boolean isWithinShield(Location location) {
        for (AirShield shield : getAbilities(AirShield.class)) {
            if (shield.contains(location)) return true;
        }
        return false;
    }

    /** Attack probes in collidable beams and contact effects respect the live shield radius. */
    public static boolean blocksAttack(CoreAbility attack, Location contact) {
        if (CycloneShield.blocksAttack(attack, contact, contact)) return true;
        for (AirShield shield : getAbilities(AirShield.class)) {
            if (shield.getPlayer() != attack.getPlayer() && shield.contains(contact)
                    && !RegionProtection.isRegionProtected(attack, contact)) return true;
        }
        return false;
    }

    /** Segment check for streams whose head can cross a small shield in a single tick. */
    public static boolean blocksAttack(CoreAbility attack, Location from, Location to) {
        if (from.getWorld() != to.getWorld()) return false;
        if (CycloneShield.blocksAttack(attack, from, to)) return true;
        var shields = getAbilities(AirShield.class);
        if (shields.isEmpty()) return false;
        Vector delta = new Vector(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
        double lengthSquared = delta.lengthSquared();
        if (lengthSquared < .000001) return blocksAttack(attack, to);
        for (AirShield shield : shields) {
            if (shield.getPlayer() == attack.getPlayer() || shield.getPlayer().getWorld() != to.getWorld()) continue;
            Vector offset = shield.getPlayer().getLocation().toVector().subtract(from.toVector());
            double t = Math.clamp(offset.dot(delta) / lengthSquared, 0, 1);
            Location contact = from.clone().add(delta.clone().multiply(t));
            if (shield.contains(contact) && !RegionProtection.isRegionProtected(attack, contact)) return true;
        }
        return false;
    }

    public static void release(Player player) {
        AirShield shield = getAbility(player, AirShield.class);
        if (shield != null && !shield.isRemoved() && !shield.hasAvatarProjection()) shield.closeHeld();
    }

	private void closeHeld() {
		if (this.dynamicCooldown) {
			long unusedDuration = Math.max(0, this.duration - getRunningTicks() * 50);
			long reducedCooldown = this.cooldown - unusedDuration;
			if (reducedCooldown < 0L) {
				reducedCooldown = 0L;
			}
			this.bPlayer.addCooldown(this, reducedCooldown);
		} else {
			this.bPlayer.addCooldown(this);
		}
		this.remove();
	}

    boolean hasAvatarProjection() {
        return bPlayer != null && bPlayer.isAvatarState() && this.isToggledByAvatarState;
    }

    private boolean timedOut() {
        return duration != 0 && getRunningTicks() >= (duration <= 0 ? 0 : 1 + (duration - 1) / 50);
    }

    private boolean loadedAt(final Location position) {
        return castWorld != null && position.getWorld() == castWorld
                && position.getBlockY() >= castWorld.getMinHeight() && position.getBlockY() < castWorld.getMaxHeight()
                && castWorld.isChunkLoaded(position.getBlockX() >> 4, position.getBlockZ() >> 4);
    }

    @Override
    public boolean isCollidable() {
        if (!isStarted() || isRemoved() || player == null || !player.isOnline() || player.isDead()
                || player.getWorld() != castWorld || !hasAvatarProjection() && (!player.isSneaking() || timedOut() || !AirInput.retains(this, preparedSlots))) {
            return false;
        }
        final Location eye = player.getEyeLocation();
        return loadedAt(eye) && !eye.getBlock().isLiquid()
                && !RegionProtection.isRegionProtected(this, player.getLocation());
    }

    private boolean contains(final Location location) {
        return location != null && loadedAt(location) && isCollidable()
                && player.getLocation().distanceSquared(location) <= radius * radius
                && !RegionProtection.isRegionProtected(this, location);
    }

	@Override
	public void progress() {
		// AvatarState can use AirShield even when AirShield is not in the bound slot.
        final Location eye = player.getEyeLocation();
		if (!loadedAt(eye) || eye.getBlock().isLiquid()
                || RegionProtection.isRegionProtected(this, player.getLocation())) {
			this.remove();
			return;
		} else if (!hasAvatarProjection()) {
			if (!this.player.isSneaking() || !AirInput.retains(this, preparedSlots) || !this.bPlayer.canBendIgnoreBinds(this)) {
				closeHeld();
				return;
			} else if (timedOut()) {
				this.bPlayer.addCooldown(this);
				this.remove();
				return;
			}

		} else if (!this.bPlayer.canBendIgnoreBinds(this)) {
			this.remove();
			return;
		}
		this.rotateShield();
	}

    private boolean allowsRepulsion(final Location start, final Vector impulse) {
        if (!loadedAt(start) || !Double.isFinite(impulse.lengthSquared())
                || RegionProtection.isRegionProtected(player, start, getName())) return false;
		return AirMovementRoute.permitted(this, start, impulse);
    }

	/** A rising funnel intersects the dome even between rotating particle streams. */
	private void sampleDome(Location origin) {
		if (TeamLinks.partner(player.getUniqueId()) == null || !(radius > 0 && radius <= 12)) return;
		// Cap the grid at 6 rings (at most 136 points) even on enlarged shields.
		double spacing = Math.max(1.4, radius / 6);
		int rings = Math.min(6, (int) Math.ceil(radius / spacing));
		for (int ring = 0; ring <= rings; ring++) {
			double width = radius * ring / rings;
			double height = Math.sqrt(Math.max(0, radius * radius - width * width));
			int samples = Math.max(1, (int) Math.ceil(2 * Math.PI * width / spacing));
			for (int i = 0; i < samples; i++) {
				double angle = 2 * Math.PI * i / samples;
				Location point = origin.clone().add(width * Math.cos(angle), height, width * Math.sin(angle));
				if (loadedAt(point) && point.getBlock().isPassable()
						&& !GeneralMethods.isRegionProtectedFromBuild(this, point)) TeamContact.sample(this, point);
			}
		}
	}

	private void rotateShield() {
		final Location origin = this.player.getLocation();
		sampleDome(origin);
		int considered = 0;
        for (final Entity entity : origin.getWorld().getNearbyEntities(origin, radius + 1, radius + 1, radius + 1)) {
            if (++considered > 128) break;
			if (entity == player || entity.getBoundingBox().getCenter().distanceSquared(origin.toVector()) > radius * radius
                    || (!(entity instanceof org.bukkit.entity.LivingEntity)
                    && (!(entity instanceof org.bukkit.entity.Projectile) || !PROJECTILES.contains(entity.getType().name())))) continue;
			if (entity instanceof org.bukkit.entity.LivingEntity living
                    && (living instanceof org.bukkit.entity.ArmorStand || living.hasMetadata("BendingImmunity")
                    || !AirWallImpact.allowed(this, living))) continue;
			if (entity instanceof org.bukkit.entity.Projectile projectile && !AirWallImpact.opposingProjectile(this, projectile)) continue;
            final Location contact = entity.getLocation();
            if (!loadedAt(contact) || !entity.isValid() || entity.isDead()) continue;
			if (origin.distanceSquared(contact) > 4) {
				double x, z, vx, vz, mag;
				double angle = 50;
				angle = Math.toRadians(angle);

				x = contact.getX() - origin.getX();
				z = contact.getZ() - origin.getZ();

				mag = Math.hypot(x, z);
				if (mag < 1e-8) continue;

				vx = (x * Math.cos(angle) - z * Math.sin(angle)) / mag;
				vz = (x * Math.sin(angle) + z * Math.cos(angle)) / mag;

				final Vector velocity = entity.getVelocity().clone();

				velocity.setX(vx);
				velocity.setZ(vz);

				if (entity instanceof Player) {
					if (Commands.invincible.contains(((Player) entity).getName())) {
						continue;
					}
				}

				velocity.multiply(Math.clamp(this.pushFactor, 0, 4));
				if (allowsRepulsion(contact, velocity) && GeneralMethods.trySetVelocity(this, entity, velocity,
                        (affected, actual) -> affected == entity && affected.isValid() && !affected.isDead()
                                && affected.getWorld() == castWorld && isCollidable()
						&& (!(affected instanceof org.bukkit.entity.LivingEntity living) || AirWallImpact.allowed(this, living))
						&& (!(affected instanceof org.bukkit.entity.Projectile projectile) || AirWallImpact.opposingProjectile(this, projectile))
                                && player.getLocation().distanceSquared(origin) < .000001
                                && affected.getLocation().distanceSquared(contact) < .000001
                                && AirMovementRoute.permitsImpulse(this, affected, actual))) {
                    entity.setFallDistance(0);
                }
			}
		}

		if (!isCollidable()) return;
		int extent = (int) Math.ceil(Math.clamp(radius, 0, 12));
		int width = 2 * extent + 1;
		int total = width * width * width;
		for (int sample = 0; sample < Math.min(total, 128); sample++) {
			int index = Math.floorMod(fireCursor++, total);
			int x = index % width - extent;
			int y = index / width % width - extent;
			int z = index / (width * width) - extent;
			if (x*x + y*y + z*z > radius * radius) continue;
			int bx = origin.getBlockX() + x, by = origin.getBlockY() + y, bz = origin.getBlockZ() + z;
			var world = origin.getWorld();
			if (by < world.getMinHeight() || by >= world.getMaxHeight() || !world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
			Block block = world.getBlockAt(bx, by, bz);
			Material fire = block.getType();
            if (fire != Material.FIRE && fire != Material.SOUL_FIRE) continue;
            if (AirMechanisms.extinguish(this, block)) world.playEffect(block.getLocation(), Effect.EXTINGUISH, 0);
            if (!isCollidable() || player.getLocation().distanceSquared(origin) > .000001) return;
		}

		if (++shieldTicks % 10 == 0 && getConfig().getBoolean("Properties.Air.PlaySound")) {
			origin.getWorld().playSound(origin, org.bukkit.Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
		}
		final Set<Integer> keys = this.angles.keySet();
		for (final int i : keys) {
			double x, y, z;
			final double factor = this.radius / this.maxRadius;
			double angle = this.angles.get(i);
			angle = Math.toRadians(angle);
			y = origin.getY() + factor * i;
			final double f = Math.sqrt(Math.max(0, 1 - (i / this.maxRadius) * (i / this.maxRadius)));

			x = origin.getX() + this.radius * Math.cos(angle) * f;
			z = origin.getZ() + this.radius * Math.sin(angle) * f;

			final Location effect = new Location(origin.getWorld(), x, y, z);
			if (!GeneralMethods.isRegionProtectedFromBuild(this, effect)) {
				ContactFields.intercept(this, effect);
				if (isRemoved()) return;
				playAirbendingParticles(effect, this.particles);
				
			}

			this.angles.put(i, this.angles.get(i) + (int) (this.speed));
		}

		if (this.radius < this.maxRadius) {
			this.radius = Math.min(this.maxRadius, this.radius + expansionSpeed);
		}
		if (this.radius > this.maxRadius) {
			this.radius = this.maxRadius;
		}
	}

	@Override
	public String getName() {
		return "AirShield";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public boolean isToggledByAvatarState() {
		return this.isToggledByAvatarState;
	}

	public void setToggledByAvatarState(final boolean isToggledByAvatarState) {
		this.isToggledByAvatarState = isToggledByAvatarState;
	}

	public double getMaxRadius() {
		return this.maxRadius;
	}

	public void setMaxRadius(final double maxRadius) {
		this.maxRadius = maxRadius;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public int getStreams() {
		return this.streams;
	}

	public void setStreams(final int streams) {
		this.streams = streams;
	}

	public int getParticles() {
		return this.particles;
	}

	public void setParticles(final int particles) {
		this.particles = particles;
	}

	public HashMap<Integer, Integer> getAngles() {
		return this.angles;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isCollidable() ? ElementalPart.WIND : ElementalPart.NONE;
    }
}
