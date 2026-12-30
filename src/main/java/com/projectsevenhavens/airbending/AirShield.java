package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final int[] GATES = new int[46];
    private static final int COLLISION = BloodRules.vaporair_shield(GATES);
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

		this.maxRadius = getConfig().getDouble("Abilities.Air.AirShield.MaxRadius");
		this.initialRadius = getConfig().getDouble("Abilities.Air.AirShield.InitialRadius");
		this.isToggledByAvatarState = ConfigManager.avatarStateConfig.get().getBoolean("Abilities.Air.AirShield.IsToggle");
		this.cooldown = getConfig().getLong("Abilities.Air.AirShield.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.AirShield.Duration");
		this.speed = getConfig().getDouble("Abilities.Air.AirShield.Speed");
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirShield.Push");
		int configuredStreams = getConfig().getInt("Abilities.Air.AirShield.Streams");
        int configuredParticles = getConfig().getInt("Abilities.Air.AirShield.Particles");
        boolean dynamic = getConfig().getBoolean("Abilities.Air.AirShield.DynamicCooldown");
        double[] config = {maxRadius, initialRadius, getConfig().getDouble("Abilities.Air.AirShield.ExpansionSpeed", BloodTuning.Read_Air_AirShield_ExpansionSpeed), 0, 0};
        dynamicCooldown = BloodRules.vacuum_shield_config(configuredStreams, configuredParticles, dynamic, duration, config);
        maxRadius = config[0];
        radius = initialRadius = config[1];
        expansionSpeed = config[2];
        streams = (int) config[3];
        particles = (int) config[4];
        this.angles = new HashMap<>();

		if (bPlayer == null) return;
		var gate180 = BloodGate.AirShield_AirShield_gate1.observe(this.bPlayer.isAvatarState());
		if (gate180.probe == 2) gate180 = gate180.observe(hasAbility(player, AirShield.class));
		if (gate180.probe == 3) gate180 = gate180.observe(this.isToggledByAvatarState);
		if (gate180.accept()) {
			getAbility(player, AirShield.class).remove();
			return;
		}

		var decision125 = BloodGate.AirShield_AirShield_decision1.observe(BloodTuning.Quota_AirShieldCasts.admit(getAbilities(AirShield.class).size()));
		if (decision125.probe == 2) decision125 = decision125.observe(hasAbility(player, AirShield.class));
		if (decision125.probe == 3) decision125 = decision125.observe(this.bPlayer.canBend(this));
		if (decision125.probe == 4) decision125 = decision125.observe(player.getEyeLocation().getBlock().isLiquid());
		if (decision125.accept()) {
			return;
		}

		int[] rows = new int[48];
        int end = BloodRules.vacuum_streams(maxRadius, streams, rows);
        for (int i = 0; i < end; i += 2) angles.put(rows[i], rows[i+1]);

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
            var gate181 = BloodGate.AirShield_blocksAttack_gate1.observe(shield.getPlayer() != attack.getPlayer());
            if (gate181.probe == 2) gate181 = gate181.observe(shield.contains(contact));
            if (gate181.probe == 3) gate181 = gate181.observe(RegionProtection.isRegionProtected(attack, contact));
            if (gate181.accept()) return true;
        }
        return false;
    }

    /** Segment check for streams whose head can cross a small shield in a single tick. */
    public static boolean blocksAttack(CoreAbility attack, Location from, Location to) {
        if (from.getWorld() != to.getWorld()) return false;
        if (CycloneShield.blocksAttack(attack, from, to)) return true;
        var shields = getAbilities(AirShield.class);
        if (shields.isEmpty()) return false;
        double[] delta = new double[3], point = new double[3];
        if (!BloodRules.gasp_segment(from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ(), delta)) return blocksAttack(attack, to);
        for (AirShield shield : shields) {
            var gate182 = BloodGate.AirShield_blocksAttack_gate2.observe(shield.getPlayer() == attack.getPlayer());
            if (gate182.probe == 2) gate182 = gate182.observe(shield.getPlayer().getWorld() != to.getWorld());
            if (gate182.accept()) continue;
            Location center = shield.getPlayer().getLocation();
            BloodRules.vacuum_segment(from.getX(), from.getY(), from.getZ(), delta[0], delta[1],
                    delta[2], center.getX(), center.getY(), center.getZ(), point);
            Location contact = from.clone();
            contact.setX(point[0]);
            contact.setY(point[1]);
            contact.setZ(point[2]);
            var gate183 = BloodGate.AirShield_blocksAttack_gate3.observe(shield.contains(contact));
            if (gate183.probe == 2) gate183 = gate183.observe(RegionProtection.isRegionProtected(attack, contact));
            if (gate183.accept()) return true;
        }
        return false;
    }

    public static void release(Player player) {
        AirShield shield = getAbility(player, AirShield.class);
        var effectGate21 = BloodGate.AirShield_release_effect1.observe(shield != null);
        if (effectGate21.probe == 2) effectGate21 = effectGate21.observe(shield.isRemoved());
        if (effectGate21.probe == 3) effectGate21 = effectGate21.observe(shield.hasAvatarProjection());
        if (effectGate21.accept()) shield.closeHeld();
    }

	private void closeHeld() {
		if (this.dynamicCooldown) {
			long reducedCooldown = BloodRules.gust_shield_cooldown(duration, getRunningTicks(), cooldown);
            this.bPlayer.addCooldown(this, reducedCooldown);
		} else {
			this.bPlayer.addCooldown(this);
		}
		this.remove();
	}

    boolean hasAvatarProjection() {
        var policy = BloodGate.AirShield_hasAvatarProjection;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> bPlayer != null;
                case 2 -> bPlayer.isAvatarState();
                case 3 -> this.isToggledByAvatarState;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean timedOut() {
        return BloodRules.gust_shield_expired(getRunningTicks(), duration);
    }

    private boolean loadedAt(final Location position) {
        return castWorld != null && position.getWorld() == castWorld
                && position.getBlockY() >= castWorld.getMinHeight() && position.getBlockY() < castWorld.getMaxHeight()
                && castWorld.isChunkLoaded(position.getBlockX() >> 4, position.getBlockZ() >> 4);
    }

    @Override
    public boolean isCollidable() {
        Location eye = null;
        int op = COLLISION;
        while (op > 0) {
            boolean result = switch (op) {
                case 16 -> isStarted();
                case 17 -> isRemoved();
                case 18 -> player != null;
                case 19 -> player.isOnline();
                case 1 -> !player.isDead();
                case 2 -> player.getWorld() == castWorld;
                case 3 -> hasAvatarProjection();
                case 4 -> player.isSneaking();
                case 5 -> timedOut();
                case 6 -> AirInput.retains(this, preparedSlots);
                case 20 -> loadedAt(eye = player.getEyeLocation());
                case 21 -> eye.getBlock().isLiquid();
                case 22 -> RegionProtection.isRegionProtected(this, player.getLocation());
                default -> throw new IllegalStateException("Unknown air contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        // The last protection check can remove the shield or move its owner.
        return op == -1 && !isRemoved() && player.getWorld() == castWorld;
    }

    private boolean contains(final Location location) {
        var decision126 = BloodGate.AirShield_contains_decision1.observe(location != null);
        if (decision126.probe == 2) decision126 = decision126.observe(loadedAt(location));
        if (decision126.probe == 3) decision126 = decision126.observe(isCollidable());
        if (decision126.probe == 4) decision126 = decision126.observe(BloodRules.gasp_volume(player.getLocation().distanceSquared(location), radius));
        if (decision126.probe == 5) decision126 = decision126.observe(RegionProtection.isRegionProtected(this, location));
        return decision126.accept();
    }

	@Override
	public void progress() {
		// AvatarState can use AirShield even when AirShield is not in the bound slot.
        final Location eye = player.getEyeLocation();
		var gate184 = BloodGate.AirShield_progress_gate1.observe(loadedAt(eye));
		if (gate184.probe == 2) gate184 = gate184.observe(eye.getBlock().isLiquid());
		if (gate184.probe == 3) gate184 = gate184.observe(RegionProtection.isRegionProtected(this, player.getLocation()));
		if (gate184.accept()) {
			this.remove();
			return;
        }
        boolean projected = hasAvatarProjection();
        var decision127 = BloodGate.AirShield_progress_decision1.observe(projected);
        if (decision127.probe == 2) decision127 = decision127.observe(player.isSneaking());
        if (decision127.probe == 3) decision127 = decision127.observe(AirInput.retains(this, preparedSlots));
        boolean held = decision127.accept();
        var decision128 = BloodGate.AirShield_progress_decision2.observe(projected);
        if (decision128.probe == 2) decision128 = decision128.observe(held);
        if (decision128.probe == 3) decision128 = decision128.observe(bPlayer.canBendIgnoreBinds(this));
        boolean permitted = decision128.accept();
        switch (BloodRules.sky_shield(projected, held, permitted, getRunningTicks(), duration)) {
            case 0 -> remove();
            case 1 -> closeHeld();
            case 2 -> { bPlayer.addCooldown(this); remove(); }
            default -> rotateShield();
        }
	}

    private boolean allowsRepulsion(final Location start, final Vector impulse) {
        var gate185 = BloodGate.AirShield_allowsRepulsion_gate1.observe(loadedAt(start));
        if (gate185.probe == 2) gate185 = gate185.observe(Double.isFinite(impulse.lengthSquared()));
        if (gate185.probe == 3) gate185 = gate185.observe(RegionProtection.isRegionProtected(player, start, getName()));
        if (gate185.accept()) return false;
		return AirMovementRoute.permitted(this, start, impulse);
    }

	/** A rising funnel intersects the dome even between rotating particle streams. */
	private void sampleDome(Location origin) {
        if (TeamLinks.partner(player.getUniqueId()) == null) return;
        double initial = radius;
        double measured = initial;
        double[] shape = new double[7 * 3];
        int rings = BloodRules.sky_dome(initial, measured, Math.PI, shape);
        for (int ring = 0; ring <= rings; ring++) {
            if (radius != measured) {
                measured = radius;
                BloodRules.sky_dome(initial, measured, Math.PI, shape);
            }
            double width = shape[3*ring], height = shape[3*ring+1];
            int samples = (int) shape[3*ring+2];
			for (int i = 0; i < samples; i++) {
				double angle = 2 * Math.PI * i / samples;
				Location point = origin.clone().add(width * Math.cos(angle), height, width * Math.sin(angle));
				var liveBranch34 = BloodGate.AirShield_sampleDome_branch1.observe(loadedAt(point));
				if (liveBranch34.probe == 2) liveBranch34 = liveBranch34.observe(point.getBlock().isPassable());
				if (liveBranch34.probe == 3) liveBranch34 = liveBranch34.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
				if (liveBranch34.accept()) TeamContact.sample(this, point);
			}
		}
	}

	private void rotateShield() {
		final Location origin = this.player.getLocation();
		if (origin.getWorld() != castWorld || isRemoved()) return;
		sampleDome(origin);
        double[] search = new double[4];
        int remaining = BloodRules.gasp_sweep(radius, search);
        for (final Entity entity : origin.getWorld().getNearbyEntities(origin, search[0], search[0], search[0])) {
            if (remaining-- == 0) break;
            if (entity == player) continue;
            Vector center = entity.getBoundingBox().getCenter();
            int body = BloodRules.gasp_body(center.getX(), center.getY(), center.getZ(),
                    origin.getX(), origin.getY(), origin.getZ(), radius,
                    entity instanceof org.bukkit.entity.LivingEntity, entity instanceof org.bukkit.entity.Projectile);
            var gate186 = BloodGate.AirShield_rotateShield_gate1.observe(body == 0);
            if (gate186.probe == 2) gate186 = gate186.observe(body == 2);
            if (gate186.probe == 3) gate186 = gate186.observe(PROJECTILES.contains(entity.getType().name()));
            if (gate186.accept()) continue;
			if (entity instanceof org.bukkit.entity.LivingEntity living) {
				var liveBranch35 = BloodGate.AirShield_rotateShield_branch1.observe(living instanceof org.bukkit.entity.ArmorStand);
				if (liveBranch35.probe == 2) liveBranch35 = liveBranch35.observe(living.hasMetadata("BendingImmunity"));
				if (liveBranch35.probe == 3) liveBranch35 = liveBranch35.observe(AirWallImpact.allowed(this, living));
				if (liveBranch35.accept()) continue;
			}
			if (entity instanceof org.bukkit.entity.Projectile projectile && !AirWallImpact.opposingProjectile(this, projectile)) continue;
            final Location contact = entity.getLocation();
            var gate187 = BloodGate.AirShield_rotateShield_gate2.observe(loadedAt(contact));
            if (gate187.probe == 2) gate187 = gate187.observe(entity.isValid());
            if (gate187.probe == 3) gate187 = gate187.observe(entity.isDead());
            if (gate187.accept()) continue;
			double separation = origin.distanceSquared(contact);
            boolean invincible = separation > search[1] && entity instanceof Player other
                    && Commands.invincible.contains(other.getName());
            double x = contact.getX() - origin.getX(), z = contact.getZ() - origin.getZ();
            double[] xyz = new double[3];
            if (BloodRules.vacuum_shield_contact(separation, invincible, x, z, Math.hypot(x, z),
                    Math.cos(Math.toRadians(search[3])), Math.sin(Math.toRadians(search[3])), pushFactor,
                    separation > search[1] && !invincible ? entity.getVelocity().getY() : 0, xyz)) {
                final Vector velocity = new Vector(xyz[0], xyz[1], xyz[2]);
                if (allowsRepulsion(contact, velocity) && GeneralMethods.trySetVelocity(this, entity, velocity,
                        (affected, actual) -> {
                            int op = 7;
                            while (op > 0) {
                                boolean result = switch (op) {
                                    case 7 -> affected == entity && affected.isValid() && !affected.isDead() && affected.getWorld() == castWorld;
                                    case 8 -> isCollidable();
                                    case 9 -> affected instanceof org.bukkit.entity.LivingEntity;
                                    case 10 -> AirWallImpact.allowed(this, (org.bukkit.entity.LivingEntity) affected);
                                    case 11 -> affected instanceof org.bukkit.entity.Projectile;
                                    case 12 -> AirWallImpact.opposingProjectile(this, (org.bukkit.entity.Projectile) affected);
                                    case 13 -> player.getWorld() == castWorld && player.getLocation().distanceSquared(origin) < search[2];
                                    case 14 -> affected.getWorld() == castWorld && affected.getLocation().distanceSquared(contact) < search[2];
                                    case 15 -> AirMovementRoute.permitsImpulse(this, affected, actual);
                                    default -> throw new IllegalStateException("Unknown air contact check");
                                };
                                op = GATES[op * 2 + (result ? 1 : 0)];
                            }
                            return op == -1;
                        })) {
                    entity.setFallDistance(0);
                }
			}
		}

		if (!isCollidable()) return;
		int[] cells = new int[128 * 4], inside = new int[128];
        double sampledRadius = radius;
        int[] blocks = new int[cells.length];
        int used = BloodRules.gasp_fire(fireCursor, sampledRadius, origin.getBlockX(),
                origin.getBlockY(), origin.getBlockZ(), cells, inside, blocks);
        for (int i = 0; i < used; i += 4) {
            if (sampledRadius != radius) {
                sampledRadius = radius;
                BloodRules.vacuum_filter(sampledRadius, i, used, cells, inside);
            }
            fireCursor = blocks[i+3];
            if (inside[i/4] == 0) continue;
            int bx = blocks[i], by = blocks[i+1], bz = blocks[i+2];
			var world = origin.getWorld();
			var gate188 = BloodGate.AirShield_rotateShield_gate3.observe(by < world.getMinHeight());
			if (gate188.probe == 2) gate188 = gate188.observe(by >= world.getMaxHeight());
			if (gate188.probe == 3) gate188 = gate188.observe(!world.isChunkLoaded(bx >> 4, bz >> 4));
			if (gate188.accept()) continue;
			Block block = world.getBlockAt(bx, by, bz);
			Material fire = block.getType();
            var gate189 = BloodGate.AirShield_rotateShield_gate4.observe(fire != Material.FIRE);
            if (gate189.probe == 2) gate189 = gate189.observe(fire != Material.SOUL_FIRE);
            if (gate189.accept()) continue;
            if (AirMechanisms.extinguish(this, block)) world.playEffect(block.getLocation(), Effect.EXTINGUISH, 0);
            var gate190 = BloodGate.AirShield_rotateShield_gate5.observe(isCollidable());
            if (gate190.probe == 2) gate190 = gate190.observe(player.getLocation().distanceSquared(origin) > search[2]);
            if (gate190.accept()) return;
		}

		int[] clock = new int[1];
        boolean playSound = BloodRules.gasp_pulse(shieldTicks, clock);
        shieldTicks = clock[0];
        var gate191 = BloodGate.AirShield_rotateShield_gate6.observe(playSound);
        if (gate191.probe == 2) gate191 = gate191.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
        if (gate191.accept()) {
			origin.getWorld().playSound(origin, org.bukkit.Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
		}
		double[] point = new double[3];
        for (final int i : angles.keySet()) {
            int current = angles.get(i);
            double turn = speed;
            double angle = Math.toRadians(current);
            int next = BloodRules.vacuum_stream(origin.getX(), origin.getY(), origin.getZ(), radius, maxRadius,
                    i, current, turn, Math.cos(angle), Math.sin(angle), point);
            Location effect = new Location(origin.getWorld(), point[0], point[1], point[2]);
            if (!GeneralMethods.isRegionProtectedFromBuild(this, effect)) {
				ContactFields.intercept(this, effect);
				if (isRemoved()) return;
				playAirbendingParticles(effect, this.particles);
				
			}

			int actual = angles.get(i);
            var gate192 = BloodGate.AirShield_rotateShield_gate7.observe(actual != current);
            if (gate192.probe == 2) gate192 = gate192.observe(turn != speed);
            if (gate192.accept()) {
                next = BloodRules.vacuum_stream(origin.getX(), origin.getY(), origin.getZ(), radius, maxRadius,
                        i, actual, speed, Math.cos(angle), Math.sin(angle), point);
            }
            angles.put(i, next);
		}

		radius = BloodRules.vacuum_shield_finish(radius, maxRadius, expansionSpeed);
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
		return com.projectsevenhavens.util.BloodCatalog.AirShield.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirShield.isHarmlessAbility;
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
