package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;

public class AirSwipe extends AirAbility {

	// Shared across the entire fan for a single update. Vetoes do not spend a push.
	private static final int MAX_AFFECTABLE_ENTITIES = BloodTuning.Constant_AirSwipe_MAX_AFFECTABLE_ENTITIES;

    private record Contact(Entity target, Vector direction, Location from, Location head,
                           double entrySquared, double angle) {
        void writePriority(long[] keys) {
            keys[0] = orderedDouble(entrySquared);
            keys[1] = orderedDouble(angle);
            keys[2] = target.getEntityId();
            keys[3] = orderedDouble(direction.getX());
            keys[4] = orderedDouble(direction.getY());
            keys[5] = orderedDouble(direction.getZ());
        }
    }

	private int preparedSlots;
	private long chargeWindow;
	private int scanLimit;
	private final java.util.Set<Block> touched = new java.util.HashSet<>();
	private final java.util.Set<Block> scanned = new java.util.HashSet<>();
	private boolean charging;
	private World chargeWorld;
	@Attribute("Arc")
	private int arc;
	private int particles;
	@Attribute("ArcIncrement")
	private int arcIncrement;
	@Attribute(Attribute.CHARGE_DURATION)
	private long maxChargeTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.RADIUS)
	private double radius;
	private double maxChargeFactor;
	private Location origin;
	private Random random;
	private Map<Vector, Location> streams;
	private ArrayList<Entity> affectedEntities;

	public AirSwipe(final Player player) {
		this(player, false);
	}

	public AirSwipe(final Player player, final boolean charging) {
		super(player);

		if (CoreAbility.hasAbility(player, AirSwipe.class)) {
			for (final AirSwipe ability : CoreAbility.getAbilities(player, AirSwipe.class)) {
				if (ability.charging) {
					if (BloodRules.cyclone_open(true, charging, 0) == CYCLONE_OP_FINISH) ability.finishCharge();
					return;
				}
			}
		}

		if (bPlayer == null) return;
		int opening = BloodRules.cyclone_open(false, charging, getAbilities(AirSwipe.class).size());
		if (opening == CYCLONE_OP_SKIP) return;
		this.preparedSlots = AirInput.slots(this);
		this.charging = charging;
		this.chargeWorld = player.getWorld();
		this.origin = GeneralMethods.getMainHandLocation(player);
		this.particles = getConfig().getInt("Abilities.Air.AirSwipe.Particles");
		this.arc = getConfig().getInt("Abilities.Air.AirSwipe.Arc");
		this.arcIncrement = getConfig().getInt("Abilities.Air.AirSwipe.StepSize");
		this.maxChargeTime = getConfig().getLong("Abilities.Air.AirSwipe.MaxChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Air.AirSwipe.Cooldown");
		this.damage = getConfig().getDouble("Abilities.Air.AirSwipe.Damage");
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirSwipe.Push");
		this.speed = getConfig().getDouble("Abilities.Air.AirSwipe.Speed");
        double[] limits = {getConfig().getDouble("Abilities.Air.AirSwipe.Range"), getConfig().getDouble("Abilities.Air.AirSwipe.Radius"), speed, 0, 0};
        arcIncrement = BloodRules.finalfunnel_swipe(arcIncrement, limits);
        chargeWindow = (long) limits[3];
        scanLimit = (int) limits[4];
        speed = limits[2];
        range = limits[0];
        radius = limits[1];
		this.maxChargeFactor = getConfig().getDouble("Abilities.Air.AirSwipe.ChargeFactor");
		this.random = new Random();
		this.streams = new ConcurrentHashMap<>();
		this.affectedEntities = new ArrayList<>();

		var gate238 = BloodGate.AirSwipe_AirSwipe_gate1.observe(this.bPlayer == null);
		if (gate238.probe == 2) gate238 = gate238.observe(this.bPlayer.isOnCooldown(this));
		if (gate238.probe == 3) gate238 = gate238.observe(player.getEyeLocation().getBlock().isLiquid());
		if (gate238.accept()) {
			this.remove();
			return;
		}

		if (!this.bPlayer.canBend(this)) {
			this.remove();
			return;
		}

		this.start(opening == CYCLONE_OP_LAUNCH);
		var effectGate25 = BloodGate.AirSwipe_AirSwipe_effect1.observe(opening == CYCLONE_OP_LAUNCH);
		if (effectGate25.probe == 2) effectGate25 = effectGate25.observe(isStarted());
		if (effectGate25.probe == 3) effectGate25 = effectGate25.observe(isRemoved());
		if (effectGate25.accept()) this.launch();
	}

	private long chargeTicks() {
		return BloodRules.gale_duration(maxChargeTime);
	}

	private void finishCharge() {
        double[] effects = new double[2];
        int phase = BloodRules.gale_charge(player.isSneaking(), chargeWorld.equals(player.getWorld()),
                getRunningTicks(), false, false, maxChargeTime, maxChargeFactor, effects);
        var gate239 = BloodGate.AirSwipe_finishCharge_gate1.observe(phase != GALE_OP_PAY);
        if (gate239.probe == 2) gate239 = gate239.observe(AirInput.retains(this, preparedSlots));
        if (gate239.probe == 3) gate239 = gate239.observe(bPlayer.canBend(this));
        if (gate239.probe == 4) gate239 = gate239.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        if (gate239.accept()) {
            remove();
            return;
        }
        effects[0] = pushFactor;
        effects[1] = damage;
        phase = BloodRules.gale_charge(false, false, getRunningTicks(), true, !isRemoved(),
                maxChargeTime, maxChargeFactor, effects);
        if (phase != GALE_OP_FLY) { remove(); return; }
        pushFactor = effects[0];
        damage = effects[1];
        charging = false;
        this.launch();
	}

	public static void releaseCharge(final Player player) {
		for (final AirSwipe ability : List.copyOf(getAbilities(player, AirSwipe.class))) {
			var effectGate26 = BloodGate.AirSwipe_releaseCharge_effect1.observe(ability.charging);
			if (effectGate26.probe == 2) effectGate26 = effectGate26.observe(ability.isRemoved());
			if (effectGate26.accept()) ability.remove();
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeSwipesAroundPoint(final Location loc, final double radius) {
		boolean removed = false;
		for (final AirSwipe aswipe : getAbilities(AirSwipe.class)) {
			if (!aswipe.isCollidable()) continue;
			var entries = new ArrayList<>(aswipe.streams.entrySet());
			double[] distances = new double[entries.size()];
			java.util.Arrays.fill(distances, Double.NaN);
			try {
				for (int i = 0; i < entries.size(); i++) {
					Location head = entries.get(i).getValue();
					if (head.getWorld() == loc.getWorld()) distances[i] = head.distanceSquared(loc);
				}
			} finally {
				// Retire the measured prefix even if a later Bukkit world was unloaded.
				int[] retired = new int[distances.length];
				int count = BloodRules.cyclone_disperse(radius, distances, retired);
				for (int i = 0; i < count; i++) {
					var entry = entries.get(retired[i]);
					if (aswipe.streams.remove(entry.getKey(), entry.getValue())) removed = true;
				}
			}
			if (aswipe.streams.isEmpty()) aswipe.remove();
		}
		return removed;
	}

	private void advanceSwipe() {
        this.affectedEntities.clear();
        scanned.clear();
        Map<Integer, Contact> contacts = new HashMap<>();
        Vector forward = this.origin.getDirection();
        double[] path = new double[4 + 40 * 3];
        for (final var entry : this.streams.entrySet()) {
            final Vector direction = entry.getKey();
            Location from = entry.getValue();
			Location location = from.clone();
            double dx = direction.getX(), dy = direction.getY(), dz = direction.getZ();
            int samples = BloodRules.cyclone_stream(location.getX(), location.getY(), location.getZ(),
                    dx, dy, dz, speed, range, location.distanceSquared(origin), path);
            if (samples == 0) {
                this.streams.remove(direction);
                continue;
            }
            boolean allowed = true;
            for (int i = 0, k = 4; i < samples; i++, k += 3) {
                var gate240 = BloodGate.AirSwipe_advanceSwipe_gate1.observe(i > 0);
                if (gate240.probe == 2) gate240 = gate240.observe(location.getX() != path[k-3]);
                if (gate240.probe == 3) gate240 = gate240.observe(location.getY() != path[k-2]);
                if (gate240.probe == 4) gate240 = gate240.observe(location.getZ() != path[k-1]);
                if (gate240.probe == 5) gate240 = gate240.observe(dx != direction.getX());
                if (gate240.probe == 6) gate240 = gate240.observe(dy != direction.getY());
                if (gate240.probe == 7) gate240 = gate240.observe(dz != direction.getZ());
                if (gate240.accept()) {
                    dx = direction.getX();
                    dy = direction.getY();
                    dz = direction.getZ();
                    BloodRules.sky_stream(location.getX(), location.getY(), location.getZ(),
                            dx, dy, dz, 0, 0, true, samples, i, path);
                    k = 4;
                }
                Location previous = location.clone();
                Vector increment = new Vector(path[1], path[2], path[3]);
                location.setX(path[k]);
                location.setY(path[k+1]);
                location.setZ(path[k+2]);
				var gate241 = BloodGate.AirSwipe_advanceSwipe_gate2.observe(AirMovementRoute.loaded(location));
				if (gate241.probe == 2) gate241 = gate241.observe(AirShield.blocksAttack(this, previous, location));
				if (gate241.probe == 3) gate241 = gate241.observe(AirMovementRoute.clearGust(this, previous, increment, .01));
				if (gate241.probe == 4) gate241 = gate241.observe(ContactFields.intercept(this, location, elementAt(location), direction));
				if (gate241.probe == 5) gate241 = gate241.observe(checkLocation(location.getBlock(), direction));
				if (gate241.probe == 6) gate241 = gate241.observe(isRemoved());
				if (gate241.accept()) {
                    allowed = false;
                    break;
                }
				if (TeamContact.sample(this, location)) {
					remove();
					return;
				}
				if (isRemoved()) return;
            }
            if (!allowed) {
                this.streams.remove(direction);
                continue;
            }
            if (!this.streams.replace(direction, from, location)) continue;
            playAirbendingParticles(location, this.particles, .2F, .2F, 0);
            if (this.random.nextInt(4) == 0) playAirbendingSound(location);
            affectPeople(from, location, direction, forward, contacts);
			if (isRemoved()) return;
        }
        if (!contacts.isEmpty()) pushContacts(contacts);
        var effectGate27 = BloodGate.AirSwipe_advanceSwipe_effect1.observe(isRemoved());
        if (effectGate27.probe == 2) effectGate27 = effectGate27.observe(this.streams.isEmpty());
        if (effectGate27.accept()) this.remove();
    }

    @Override
    public void remove() {
        super.remove();
        if (this.streams != null) this.streams.clear();
    }

    public boolean checkLocation(Block block, Vector direction) {
        if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
        boolean lava = isLava(block);
        var decision146 = BloodGate.AirSwipe_checkLocation_decision1.observe(lava);
        if (decision146.probe == 2) decision146 = decision146.observe(block.isPassable());
        boolean passable = decision146.accept();
        var decision147 = BloodGate.AirSwipe_checkLocation_decision2.observe(passable);
        if (decision147.probe == 2) decision147 = decision147.observe(block.isLiquid());
        boolean liquid = decision147.accept();
        double[] scan = new double[2];
        int action = BloodRules.gale_swipe_cell(lava, passable, liquid, liquid && block.getType() == Material.WATER,
                touched.size(), scanned.size(), radius, scan);
        if (action == GALE_OP_REMOVE) return false;
        if (action == GALE_OP_COOL) {
            if (!touched.add(block)) return false;
            if (LavaFlow.isLavaFlowBlock(block)) LavaFlow.removeBlock(block);
            else {
                var liveBranch42 = BloodGate.AirSwipe_checkLocation_branch1.observe(block.getBlockData() instanceof Levelled);
                if (liveBranch42.probe == 2) liveBranch42 = liveBranch42.observe(AirMechanisms.mayBreak(this, block));
                if (liveBranch42.accept())
                AirMechanisms.harden(this, block);
            }
            return false;
        }
        var gate242 = BloodGate.AirSwipe_checkLocation_gate1.observe(action == GALE_OP_SCAN);
        if (gate242.probe == 2) gate242 = gate242.observe(scanned.add(block));
        if (gate242.accept()) {
			double extent = scan[1];
			int[] points = com.projectsevenhavens.util.BloodGeometry.sphere(block.getLocation(), extent, false);
            for (int i = 0; i < points.length; i += 3) {
                Location at = new Location(block.getWorld(), points[i], points[i+1], points[i+2]);
                if (!AirMovementRoute.loaded(at)) continue;
				Block nearby = at.getBlock();
				var gate243 = BloodGate.AirSwipe_checkLocation_gate2.observe(FireAbility.isFire(nearby.getType()));
				if (gate243.probe == 2) gate243 = gate243.observe(touched.add(nearby));
				if (gate243.accept()) continue;
				AirMechanisms.extinguish(this, nearby);
				if (isRemoved()) return false;
				if (touched.size() >= scan[0]) return true;
			}
		}
		var gate244 = BloodGate.AirSwipe_checkLocation_gate3.observe(block.getType() != Material.WATER);
		if (gate244.probe == 2) gate244 = gate244.observe(isPlant(block.getType()));
		if (gate244.probe == 3) gate244 = gate244.observe(touched.size() < scan[0]);
		if (gate244.probe == 4) gate244 = gate244.observe(touched.add(block));
		if (gate244.probe == 5) gate244 = gate244.observe(AirMechanisms.mayHarvest(this, block));
		if (gate244.accept()) {
			return !block.breakNaturally();
        }
        return true;
    }

    private void affectPeople(Location from, Location location, Vector direction, Vector forward, Map<Integer, Contact> contacts) {
        double width = ProjectileContact.radius(radius, .4);
        final List<Entity> targets = ProjectileContact.between(this, from, location, width).stream()
                .filter(entity -> entity != this.player && !entity.isDead() && (entity instanceof LivingEntity
                        || entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock))
                .filter(entity -> !(entity instanceof LivingEntity living) || AirWallImpact.allowed(this, living))
                .filter(entity -> !GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()))
                .filter(entity -> !(entity instanceof Player target) || !Commands.invincible.contains(target.getName()))
                .filter(entity -> clearContact(location, entity))
                .limit(scanLimit).toList();
        if (targets.isEmpty()) return;
        double angle = forward.angle(direction);
        long[] keys = new long[6];
        for (Entity target : targets) {
            if (isRemoved()) return;
            double entry = ProjectileContact.entryDistanceSquared(from, location, width, target.getBoundingBox());
            if (!Double.isFinite(entry)) continue;
            int id = target.getEntityId();
            Contact prior = contacts.get(id);
            if (prior != null) prior.writePriority(keys);
            boolean living = target instanceof LivingEntity;
            int action = BloodRules.cyclone_hit(prior == null, living, living && affectedEntities.contains(target),
                    damage, orderedDouble(entry), orderedDouble(angle), id, orderedDouble(direction.getX()),
                    orderedDouble(direction.getY()), orderedDouble(direction.getZ()), keys);
            if ((action & GALE_OP_REPLACE) != 0) contacts.put(id, new Contact(target, direction, from, location, entry, angle));
            if ((action & GALE_OP_RECORD) != 0 && target instanceof LivingEntity victim) {
                this.affectedEntities.add(target);
                if ((action & GALE_OP_HURT) != 0) DamageHandler.damageEntity(target, damage, this);
                if (isRemoved()) return;
                if (AirWallImpact.allowed(this, victim)) breakBreathbendingHold(target);
            }
        }
    }

    // Canonicalize NaNs at the JVM boundary. Blood orders these bit patterns.
    private static long orderedDouble(double value) {
        return Double.doubleToLongBits(value);
    }

    private void pushContacts(Map<Integer, Contact> contacts) {
        var hits = new ArrayList<>(contacts.values());
        long[] keys = new long[hits.size() * 3];
        int[] order = new int[hits.size() * 2];
        int[] living = new int[hits.size()];
        for (int i = 0; i < hits.size(); i++) {
            Contact hit = hits.get(i);
            living[i] = hit.target instanceof LivingEntity ? 1 : 0;
            keys[i * 3] = orderedDouble(hit.entrySquared);
            keys[i * 3 + 1] = orderedDouble(hit.angle);
            keys[i * 3 + 2] = hit.target.getEntityId();
        }
        int start = BloodRules.cyclone_pushes(keys, living, MAX_AFFECTABLE_ENTITIES, order);
        int pushed = 0;
        for (int i = 0; i < hits.size();) {
            if (isRemoved()) return;
            int bypass = order[hits.size() - start + i];
            var gate245 = BloodGate.AirSwipe_pushContacts_gate1.observe(bypass >= 0);
            if (gate245.probe == 2) gate245 = gate245.observe(pushed >= MAX_AFFECTABLE_ENTITIES);
            if (gate245.accept()) {
                i = bypass;
                continue;
            }
            var liveBranch43 = BloodGate.AirSwipe_pushContacts_branch1.observe(push(hits.get(order[start+i])));
            if (liveBranch43.probe == 2) liveBranch43 = liveBranch43.observe(bypass >= 0);
            if (liveBranch43.accept()) pushed++;
            i++;
        }
    }

    private boolean clearContact(Location head, Entity target) {
        Vector center = target.getBoundingBox().getCenter();
        double[] path = new double[3];
        var decision148 = BloodGate.AirSwipe_clearContact_decision1.observe(BloodRules.cyclone_sight(head.getX(), head.getY(), head.getZ(), center.getX(), center.getY(), center.getZ(), path));
        if (decision148.probe == 2) decision148 = decision148.observe(AirMovementRoute.clear(this, head, new Vector(path[0], path[1], path[2]), .01));
        return decision148.accept();
    }

    // Damage and velocity listeners can move a target or retire the ray before the push.
    private boolean stillInContact(Contact hit) {
        Entity target = hit.target;
        return !isRemoved() && streams.get(hit.direction) == hit.head && target.isValid() && !target.isDead()
                && !target.hasMetadata("BendingImmunity") && player.getWorld() == chargeWorld && target.getWorld() == chargeWorld
                && (!(target instanceof LivingEntity living) || AirWallImpact.allowed(this, living))
                && ProjectileContact.touches(hit.from, hit.head, ProjectileContact.radius(radius, .4), target.getBoundingBox())
                && clearContact(hit.head, target);
    }

    private boolean push(Contact hit) {
        Entity target = hit.target;
        double[] velocity = new double[3];
        Vector ray = hit.direction;
        if (!BloodRules.gust_swipe_push(ray.getX(), ray.getY(), ray.getZ(), pushFactor,
                target instanceof LivingEntity, velocity) || !stillInContact(hit)) return false;
        Vector impulse = new Vector(velocity[0], velocity[1], velocity[2]);
        return GeneralMethods.trySetVelocity(this, target, impulse, (affected, actual) ->
                affected == target && stillInContact(hit) && AirMovementRoute.permitsImpulse(this, target, actual)
                && (target instanceof LivingEntity || AirMovementRoute.loose(this, target, actual)));
    }

    private static final double[] FAN_TRIG = new double[181 * 2];
    static {
        for (int offset = -90; offset <= 90; offset++) {
            double angle = Math.toRadians(offset);
            FAN_TRIG[(offset + 90) * 2] = Math.cos(angle);
            FAN_TRIG[(offset + 90) * 2 + 1] = Math.sin(angle);
        }
    }

    private void launch() {
		this.bPlayer.addCooldown("AirSwipe", this.cooldown);
		this.origin = GeneralMethods.getBendingEye(this.player);
		Vector forward = origin.getDirection();
        double[] rays = new double[64 * 3];
        int count = BloodRules.flight_fan(forward.getX(), forward.getY(), forward.getZ(), arc, arcIncrement, FAN_TRIG, rays);
        for (int i = 0; i < count && BloodTuning.Quota_AirSwipe_streams.admit(streams.size()); i++) {
            int n = 3 * i;
            streams.put(new Vector(rays[n], rays[n + 1], rays[n + 2]), origin);
        }
    }

    @Override
	public void progress() {
		var gate246 = BloodGate.AirSwipe_progress_gate1.observe(player.getWorld() != chargeWorld);
		if (gate246.probe == 2) gate246 = gate246.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate246.accept()) {
			remove();
			return;
		}
		long age = getRunningTicks();
		long[] timing = new long[1];
		boolean retained = switch (BloodRules.vaporair_retention(charging, age, chargeWindow)) {
            case GALE_OP_HOLD -> AirInput.retains(this, preparedSlots);
            case GALE_OP_FLY -> true;
            case GALE_OP_REMOVE -> false;
            default -> throw new IllegalStateException("Unknown swipe retention step");
        };
		int phase = BloodRules.gale_swipe_tick(charging, age, maxChargeTime, retained, player.isOnline(), player.isDead(),
				charging && player.isSneaking(), chargeWorld.equals(player.getWorld()), streams.isEmpty(), timing);
		switch (phase) {
			case 0 -> remove();
			case 1 -> advanceSwipe();
			default -> ChargeParticles.gather(GeneralMethods.pointAhead(player, 1).subtract(0, .35, 0),
					age, timing[0], phase == 3, particles, at -> playAirbendingParticles(at, 1, .02, .02, .02));
		}
	}

	@Override
	public String getName() {
		return "AirSwipe";
	}

	@Override
	public Location getLocation() {
		return this.streams.size() != 0 ? this.streams.values().iterator().next() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirSwipe.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirSwipe.isHarmlessAbility;
	}

	/** A collision only retires the contacted ray. Other parts of the arc keep travelling. */
	@Override
	public void handleCollision(Collision collision) {
		var gate247 = BloodGate.AirSwipe_handleCollision_gate1.observe(collision.isRemovingFirst());
		if (gate247.probe == 2) gate247 = gate247.observe(isCollidable());
		if (gate247.accept()) return;
		Location hit = collision.getLocationFirst();
		if (hit == null) return;
        var entries = new ArrayList<>(streams.entrySet());
        double[] heads = new double[3 * entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            Location head = entries.get(i).getValue();
            heads[3*i] = head.getWorld() == hit.getWorld() ? head.getX() : Double.NaN;
            heads[3*i+1] = head.getY();
            heads[3*i+2] = head.getZ();
        }
        int index = BloodRules.gale_collision(hit.getX(), hit.getY(), hit.getZ(), heads);
        if (index >= 0) {
            var entry = entries.get(index);
            streams.remove(entry.getKey(), entry.getValue());
        }
		if (streams.isEmpty()) super.handleCollision(collision);
	}

	@Override
	public boolean isCollidable() {
		return BloodRules.cyclone_flying(charging, isRemoved(), streams == null || streams.isEmpty());
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final Location swipeLoc : this.streams.values()) {
			locations.add(swipeLoc);
		}
		return locations;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public boolean isCharging() {
		return this.charging;
	}

	public void setCharging(final boolean charging) {
		this.charging = charging;
	}

	public int getArc() {
		return this.arc;
	}

	public void setArc(final int arc) {
		this.arc = arc;
	}

	public int getParticles() {
		return this.particles;
	}

	public void setParticles(final int particles) {
		this.particles = particles;
	}

	public static int getMaxAffectableEntities() {
		return MAX_AFFECTABLE_ENTITIES;
	}

	public long getMaxChargeTime() {
		return this.maxChargeTime;
	}

	public void setMaxChargeTime(final long maxChargeTime) {
		this.maxChargeTime = maxChargeTime;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getMaxChargeFactor() {
		return this.maxChargeFactor;
	}

	public void setMaxChargeFactor(final double maxChargeFactor) {
		this.maxChargeFactor = maxChargeFactor;
	}

	public Map<Vector, Location> getElements() {
		return this.streams;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public int getArcIncrement() {
		return this.arcIncrement;
	}

	public void setArcIncrement(final int arcIncrement) {
		this.arcIncrement = arcIncrement;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isCollidable() ? ElementalPart.AIR_SHOT : ElementalPart.NONE;
    }
}
