package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.block.Block;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.ability.AirAbility;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ElementalPart;

public class Tornado extends AirAbility {

	private static final double CEILING_GAP = BloodTuning.Constant_Tornado_CEILING_GAP;

	@Attribute(Attribute.COOLDOWN)
	private final long cooldown;
	@Attribute(Attribute.DURATION)
	private final long duration;
	private int numberOfStreams;
	private int particleCount;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.HEIGHT)
	private double maxHeight;
	@Attribute(Attribute.KNOCKBACK)
	private double playerPushFactor;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.RANGE)
	private double range;
	private double npcPushFactor;
	private double currentHeight;
	private double currentRadius;
	private Location origin;
	private EffectTravel.Flight gust;
	private boolean flightGranted;
	private int age;
	private final Map<Integer, Integer> angles;
	private int preparedSlots;
	private static final Map<String, Boolean> WIND_TARGETS = new ConcurrentHashMap<>();

    private static boolean windTarget(Projectile projectile) {
        return WIND_TARGETS.computeIfAbsent(projectile.getType().name(),
                name -> BloodRules.deepflight_projectile(name.chars().toArray()));
    }

	public Tornado(final Player player) {
		super(player);

		this.cooldown = getConfig().getLong("Abilities.Air.Tornado.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.Tornado.Duration");
		this.range = getConfig().getDouble("Abilities.Air.Tornado.Range");
		this.maxHeight = getConfig().getDouble("Abilities.Air.Tornado.Height");
		this.playerPushFactor = getConfig().getDouble("Abilities.Air.Tornado.PlayerPushFactor");
		this.radius = getConfig().getDouble("Abilities.Air.Tornado.Radius");
		this.npcPushFactor = getConfig().getDouble("Abilities.Air.Tornado.NpcPushFactor");
		this.speed = getConfig().getDouble("Abilities.Air.Tornado.Speed");
		int[] settings = new int[5];
		this.numberOfStreams = BloodRules.deepflight_defaults(settings);
		this.particleCount = settings[0];
		this.angles = new ConcurrentHashMap<>();
		for (int i = 0; i < this.numberOfStreams; i++) {
			this.angles.put(i, settings[i+2]);
		}
		var gate300 = BloodGate.Tornado_Tornado_gate1.observe(bPlayer == null);
		if (gate300.probe == 2) gate300 = gate300.observe(hasAbility(player, Tornado.class));
		if (gate300.probe == 3) gate300 = gate300.observe(getAbilities(Tornado.class).size() >= settings[1]);
		if (gate300.accept()) return;
		this.origin = ground();
		var gate301 = BloodGate.Tornado_Tornado_gate2.observe(this.origin == null);
		if (gate301.probe == 2) gate301 = gate301.observe(this.bPlayer.canBend(this));
		if (gate301.probe == 3) gate301 = gate301.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.origin));
		if (gate301.accept()) {
			return;
		}

		this.preparedSlots = AirInput.slots(this);
		this.start();
		var gate302 = BloodGate.Tornado_Tornado_gate3.observe(isStarted());
		if (gate302.probe == 2) gate302 = gate302.observe(isRemoved());
		if (gate302.accept()) return;
		gust = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), 1.6);
	}

	public static void release(Player player) {
		Tornado tornado = getAbility(player, Tornado.class);
		var liveBranch69 = BloodGate.Tornado_release_branch1.observe(tornado == null);
		if (liveBranch69.probe == 2) liveBranch69 = liveBranch69.observe(tornado.isRemoved());
		if (liveBranch69.accept()) return;
		tornado.bPlayer.addCooldown(tornado);
		tornado.remove();
	}

	@Override
	public void progress() {
		var decision197 = BloodGate.Tornado_progress_decision1.observe(this.player.getWorld().equals(this.origin.getWorld()));
		if (decision197.probe == 2) decision197 = decision197.observe(AirInput.retains(this, preparedSlots));
		if (decision197.probe == 3) decision197 = decision197.observe(canRead(player.getEyeLocation()));
		if (decision197.probe == 4) decision197 = decision197.observe(this.player.getEyeLocation().getBlock().isLiquid());
		if (decision197.probe == 5) decision197 = decision197.observe(this.player.isSneaking());
		if (decision197.probe == 6) decision197 = decision197.observe(this.bPlayer.canBendIgnoreBinds(this));
		boolean interrupted = decision197.accept();
		var decision198 = BloodGate.Tornado_progress_decision2.observe(interrupted);
		if (decision198.probe == 2) decision198 = decision198.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.origin));
		boolean veto = decision198.accept();
		int stage = BloodRules.vacuum_funnel(0, interrupted, veto, getRunningTicks(), duration,
                gust != null, false, false);
        while (true) {
            switch (stage) {
                case -2 -> { bPlayer.addCooldown(this); remove(); return; }
                case -1 -> { remove(); return; }
                case 0 -> { return; }
                case 1 -> {
                    boolean advanced = gust.advance(this, origin.clone().add(0, .22, 0));
                    stage = BloodRules.vacuum_funnel(1, false, false, 0, duration, true, advanced, false);
                }
                case 2 -> {
                    GustContact.cloud(gust.head(), 4, .12);
                    stage = BloodRules.vacuum_funnel(2, false, false, 0, duration, true, true, gust.arrived());
                }
                case 3, 4 -> {
                    if (stage == 3) {
                        gust = null;
                        flightHandler.createInstance(player, getName());
                        flightGranted = true;
                        player.setAllowFlight(true);
                    }
                    rotateTornado();
                    return;
                }
                default -> throw new IllegalStateException("Unknown Tornado phase");
            }
        }
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		if (!isStarted()) { super.remove(); return; }
		if (flightGranted) flightHandler.removeInstance(this.player, this.getName());
		super.remove();
	}

	private Location ground() {
		final double reach = BloodRules.deepflight_range(this.range);
		final Location eye = GeneralMethods.getBendingEye(player);
		final Vector direction = eye.getDirection();
		final double reached = loadedRayLength(eye, direction, reach);
		if (reached == 0) return null;

		final var hit = eye.getWorld().rayTraceBlocks(eye, direction, reached,
				org.bukkit.FluidCollisionMode.ALWAYS, false);
		final Block direct = hit == null ? null : hit.getHitBlock();
		boolean support = direct != null && isSupport(direct);
        double squared = support ? direct.getLocation().add(.5, .5, .5).distanceSquared(player.getLocation()) : 0;
        double[] scan = new double[31];
        int rows = BloodRules.vacuum_ground(reach, reached, maxHeight, support, squared,
                eye.getY(), direction.getX(), direction.getY(), direction.getZ(), scan);
        if (rows < 0) return direct.getLocation().add(.5, 1, .5);
        Location fallback = eye.clone().add(scan[0], 0, scan[1]);
        for (int offset = 0; offset < rows; offset++) {
            fallback.setY(scan[2+offset]);
            if (!canRead(fallback)) break;
			final Block floor = fallback.getBlock();
			var gate303 = BloodGate.Tornado_ground_gate1.observe(floor.isLiquid());
			if (gate303.probe == 2) gate303 = gate303.observe(floor.getType() == Material.BARRIER);
			if (gate303.accept()) break;
			if (isSupport(floor)) {
				final Block airAbove = floor.getRelative(0, 1, 0);
				var gate304 = BloodGate.Tornado_ground_gate2.observe(airAbove.getType().isSolid());
				if (gate304.probe == 2) gate304 = gate304.observe(airAbove.isLiquid());
				if (gate304.accept()) {
					return floor.getLocation().add(.5, 1, .5);
				}
			}
		}
		return null;
	}

	private static boolean isSupport(final Block floor) {
		var policy = BloodGate.Tornado_isSupport;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> floor.getY() + 1 < floor.getWorld().getMaxHeight();
		        case 2 -> floor.getType().isSolid();
		        case 3 -> floor.getType() != Material.BARRIER;
		        case 4 -> floor.isLiquid();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean canRead(final Location at) {
		final var world = at.getWorld();
		return at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private static double loadedRayLength(final Location from, final Vector direction, final double maximum) {
		var gate305 = BloodGate.Tornado_loadedRayLength_gate1.observe(Double.isFinite(maximum));
		if (gate305.probe == 2) gate305 = gate305.observe(maximum <= 0);
		if (gate305.probe == 3) gate305 = gate305.observe(canRead(from));
		if (gate305.accept()) return 0;
		final var world = from.getWorld();
		final int minY = world.getMinHeight(), maxY = world.getMaxHeight();
		double reached = 0;
        double[] probes = new double[2 + 12 * 3];
        do {
            int end = BloodRules.vortex_ray(from.getX(), from.getY(), from.getZ(),
                    direction.getX(), direction.getY(), direction.getZ(), minY, maxY, maximum, reached, probes);
            for (int i = 2; i < end; i += 3) {
                if (!world.isChunkLoaded((int) probes[i], (int) probes[i+1])) return probes[i+2];
            }
            reached = probes[0];
        } while (reached < maximum && probes[1] == 0);
        return reached;
	}

	private boolean clear(Location from, Location to) {
		double[] direction = new double[3];
		double distance = BloodRules.deepflight_ray(from.getX(), from.getY(), from.getZ(),
				to.getX(), to.getY(), to.getZ(), direction);
		var gate306 = BloodGate.Tornado_clear_gate1.observe(canRead(from));
		if (gate306.probe == 2) gate306 = gate306.observe(canRead(to));
		if (gate306.probe == 3) gate306 = gate306.observe(distance < 0);
		if (gate306.accept()) return false;
		if (distance == 0) return true;
		Vector delta = new Vector(direction[0], direction[1], direction[2]);
		var decision199 = BloodGate.Tornado_clear_decision1.observe(loadedRayLength(from, delta, distance) >= distance);
		if (decision199.probe == 2) decision199 = decision199.observe(from.getWorld().rayTraceBlocks(from, delta, distance, org.bukkit.FluidCollisionMode.NEVER, true) == null);
		return decision199.accept();
	}

	/** Find the underside of the first shape crossing the vertical core, including partial blocks. */
	private double clearCoreHeight(double desired) {
		double bottom = origin.getY();
		double clearHeight = desired;
		Location sample = origin.clone();
		double x = origin.getX() - origin.getBlockX(), z = origin.getZ() - origin.getBlockZ();
		double[] scan = new double[133];
        int y = origin.getBlockY();
        while (true) {
            int end = BloodRules.vacuum_height(bottom, y, clearHeight, CEILING_GAP, scan);
            if (end == 1) return scan[0];
            for (int row = 1; row < end; row += 2, y++) {
                sample.setY(scan[row]);
                var gate307 = BloodGate.Tornado_clearCoreHeight_gate1.observe(canRead(sample));
                if (gate307.probe == 2) gate307 = gate307.observe(GeneralMethods.isRegionProtectedFromBuild(this, sample));
                if (gate307.accept()) return scan[row+1];
                Block block = sample.getBlock();
                if (block.isPassable()) continue;
                var boxes = block.getCollisionShape().getBoundingBoxes();
                double[] bounds = new double[boxes.size()*6];
                int i = 0;
                for (BoundingBox box : boxes) {
                    bounds[i++] = box.getMinX();
                    bounds[i++] = box.getMaxX();
                    bounds[i++] = box.getMinZ();
                    bounds[i++] = box.getMaxZ();
                    bounds[i++] = box.getMinY();
                    bounds[i++] = box.getMaxY();
                }
                if (bounds.length == 0) continue;
                double clipped = BloodRules.vortex_ceiling(x, z, bottom, y, clearHeight, CEILING_GAP, bounds);
                if (clipped != clearHeight) {
                    clearHeight = clipped;
                    y++;
                    break;
                }
            }
        }
	}

	private void rotateTornado() {
        Location target = null;
        double[] shape = new double[4];
        double[] core = new double[66];
        for (int plan = BloodRules.deepflight_rotate(age); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.DEEPFLIGHT_OP_ANCHOR -> target = origin;
                case BloodRules.DEEPFLIGHT_OP_GROUND -> target = ground();
                case BloodRules.DEEPFLIGHT_OP_STEP -> {
                    var gate308 = BloodGate.Tornado_rotateTornado_gate1.observe(target == null);
                    if (gate308.probe == 2) gate308 = gate308.observe(advanceFunnel(target));
                    if (gate308.accept()) { remove(); return; }
                }
                case BloodRules.DEEPFLIGHT_OP_GROW -> {
                    age = BloodRules.finalfunnel_grow(age, maxHeight, currentHeight, shape);
                    currentHeight = clearCoreHeight(shape[3]);
                    boolean open = BloodRules.finalfunnel_clip(radius, currentHeight, shape);
                    currentRadius = shape[3];
                    var gate309 = BloodGate.Tornado_rotateTornado_gate2.observe(open);
                    if (gate309.probe == 2) gate309 = gate309.observe(isRemoved());
                    if (gate309.accept()) return;
                }
                case BloodRules.DEEPFLIGHT_OP_SAMPLE -> {
                    if (!sampleCore(shape[2], core)) { remove(); return; }
                }
                case BloodRules.DEEPFLIGHT_OP_RENDER -> renderFunnel(shape[0], core);
                case BloodRules.DEEPFLIGHT_OP_PUSH -> pushTargets(shape[0]);
                case BloodRules.DEEPFLIGHT_OP_PILOT -> liftCaster(shape[0]);
                default -> throw new IllegalStateException("Unknown Tornado operation");
            }
        }
    }

    private boolean advanceFunnel(Location target) {
		double[] planar = new double[2];
        double stepZ = BloodRules.vortex_steer(origin.getX(), origin.getY(), origin.getZ(), target.getX(),
                target.getY(), target.getZ(), speed, planar);
        Vector step = new Vector(planar[0], planar[1], stepZ);
        Location next = origin.clone().add(step);
		var gate310 = BloodGate.Tornado_advanceFunnel_gate1.observe(canRead(next));
		if (gate310.probe == 2) gate310 = gate310.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
		if (gate310.probe == 3) gate310 = gate310.observe(AirMovementRoute.clear(this, origin.clone().add(0, 1, 0), step, .1));
		if (gate310.accept()) {
            return false;
        }
        origin = next;
        return true;
    }

    // Sample the central column independently of particle density.
    private boolean sampleCore(double first, double[] core) {
        while (true) {
            double height = currentHeight;
            int end = BloodRules.vacuum_core(first, height, age, particleCount, core);
            int i = 2;
            while (i < end) {
                Location at = origin.clone().add(0, core[i++], 0);
                var gate311 = BloodGate.Tornado_sampleCore_gate1.observe(TeamContact.sample(this, at));
                if (gate311.probe == 2) gate311 = gate311.observe(reactAt(at));
                if (gate311.accept()) return false;
                if (height != currentHeight) break;
            }
            var gate312 = BloodGate.Tornado_sampleCore_gate2.observe(i == 2);
            if (gate312.probe == 2) gate312 = gate312.observe(i == end);
            if (gate312.probe == 3) gate312 = gate312.observe(end < core.length);
            if (gate312.probe == 4) gate312 = gate312.observe(height == currentHeight);
            if (gate312.accept()) break;
            first = core[i-1] + 1;
        }
        return true;
    }

    private void renderFunnel(double grownHeight, double[] core) {
        var gate313 = BloodGate.Tornado_renderFunnel_gate1.observe(core[0] != 0);
        if (gate313.probe == 2) gate313 = gate313.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
        if (gate313.accept()) {
            origin.getWorld().playSound(origin, "minecraft:entity.breeze.wind_burst", .35F, .8F);
        }
        if (core[1] != 0) {
            var particle = getAirbendingParticles();
            double[] frame = new double[181 + 60 * 2];
            double heightAtDraw = currentHeight, radiusAtDraw = currentRadius;
            int samples = BloodRules.deepflight_frame(age, grownHeight, heightAtDraw, radiusAtDraw, particleCount, frame);
            int amount = (int) frame[180];
            projectFrame(0, samples, frame);
            for (int i = 0; i < 60; i++) {
                // A protection callback can resize the funnel between two particles.
                var liveBranch70 = BloodGate.Tornado_renderFunnel_branch1.observe(heightAtDraw != currentHeight);
                if (liveBranch70.probe == 2) liveBranch70 = liveBranch70.observe(radiusAtDraw != currentRadius);
                if (liveBranch70.accept()) {
                    heightAtDraw = currentHeight;
                    radiusAtDraw = currentRadius;
                    samples = BloodRules.gusts_funnel_frame(age, grownHeight, heightAtDraw, radiusAtDraw, i, frame);
                    projectFrame(i, samples, frame);
                }
                if (i >= samples) break;
                Location point = origin.clone().add(frame[3*i], frame[3*i+1], frame[3*i+2]);
                var gate314 = BloodGate.Tornado_renderFunnel_gate2.observe(AirMovementRoute.loaded(point));
                if (gate314.probe == 2) gate314 = gate314.observe(point.getBlock().isPassable());
                if (gate314.probe == 3) gate314 = gate314.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
                if (gate314.accept()) {
                    playAirbendingParticles(particle, point, amount, .03, .03, .03, 0);
                }
            }
        }
    }

    private static void projectFrame(int first, int samples, double[] frame) {
        for (int i = first; i < samples; i++) {
            double theta = frame[3*i+1];
            frame[181+i*2] = Math.cos(theta);
            frame[182+i*2] = Math.sin(theta);
        }
        BloodRules.deepflight_project(first, samples, frame);
    }

    private void pushTargets(double grownHeight) {
        double[] route = new double[5];
        int remaining = BloodRules.deepflight_scan(currentHeight, currentRadius, route);
        Location center = origin.clone().add(0, route[0], 0);
        for (Entity entity : origin.getWorld().getNearbyEntities(center, route[2], route[1], route[2])) {
            if (remaining-- == 0) break;
            if (entity == player || !(entity instanceof LivingEntity || entity instanceof Projectile)
                    || entity instanceof Projectile projectile && (!windTarget(projectile)
                    || !AirWallImpact.opposingProjectile(this, projectile))
                    || entity.isDead() || entity.isInsideVehicle()
                    || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())
                    || entity instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) continue;
            final Location contact = entity.getLocation();
            double size = entity.getHeight();
            double x = contact.getX() - origin.getX(), z = contact.getZ() - origin.getZ();
            double horizontal = Math.hypot(x, z);
            var decision200 = BloodGate.Tornado_pushTargets_decision1.observe(BloodRules.deepflight_body(x, contact.getY(), z, size, origin.getY(), horizontal, currentHeight, currentRadius, grownHeight, route));
            if (decision200.probe == 2) decision200 = decision200.observe(clear(origin.clone().add(0, route[0], 0), origin.clone().add(x, route[4], z)));
            if (decision200.probe == 3) decision200 = decision200.observe(AirMovementRoute.clear(this, origin.clone().add(0, route[0], 0), new Vector(route[1], route[2], route[3]), .1));
            if (decision200.accept()) continue;

            double lift = BloodRules.deepflight_spin(x, z, horizontal, entity instanceof Player,
                    playerPushFactor, npcPushFactor, route);
            final Vector velocity = new Vector(route[0], lift, route[1]);
            if (canPushTarget(entity, velocity) && GeneralMethods.trySetVelocity(this, entity, velocity,
                    (affected, actual) -> affected == entity && contact.getWorld() == affected.getWorld()
                            && stayedAt(affected.getLocation(), contact)
                            && canPushTarget(affected, actual))) {
                entity.setFallDistance(0);
                breakBreathbendingHold(entity);
            }
		}
    }

    private void liftCaster(double grownHeight) {
        final Vector own = player.getLocation().toVector().subtract(origin.toVector());
        double[] motion = new double[4];
        int mode = BloodRules.vortex_caster(own.getX(), own.getY(), own.getZ(), player.getHeight() * .5,
                Math.hypot(own.getX(), own.getZ()), currentHeight, currentRadius, grownHeight, playerPushFactor, motion);
        var gate315 = BloodGate.Tornado_liftCaster_gate1.observe(mode == 1);
        if (gate315.probe == 2) gate315 = gate315.observe(mode == 2);
        if (gate315.probe == 3) gate315 = gate315.observe(clear(origin.clone().add(0, motion[3], 0), player.getLocation().add(0, player.getHeight() * .5, 0)));
        if (gate315.accept()) {
            moveCaster(new Vector(motion[0], motion[2], motion[1]));
        }
	}

    private static boolean stayedAt(Location feet, Location contact) {
        if (feet.getWorld() == null || feet.getWorld() != contact.getWorld())
            throw new IllegalArgumentException("Cannot measure distance between worlds");
        return BloodRules.responses_stationary(feet.getX(), feet.getY(), feet.getZ(),
                contact.getX(), contact.getY(), contact.getZ(), true);
    }

    private boolean canPushTarget(final Entity target, final Vector velocity) {
        final double magnitude = velocity.length();
        var decision201 = BloodGate.Tornado_canPushTarget_decision1.observe(target != player);
        if (decision201.probe == 2) decision201 = decision201.observe(isRemoved());
        if (decision201.probe == 3) decision201 = decision201.observe(origin != null);
        if (decision201.probe == 4) decision201 = decision201.observe(player.isOnline());
        if (decision201.probe == 5) decision201 = decision201.observe(player.isDead());
        boolean live = decision201.accept();
        var decision202 = BloodGate.Tornado_canPushTarget_decision2.observe(live);
        if (decision202.probe == 2) decision202 = decision202.observe(player.isSneaking());
        if (decision202.probe == 3) decision202 = decision202.observe(bPlayer.canBendIgnoreBinds(this));
        boolean held = decision202.accept();
        var decision203 = BloodGate.Tornado_canPushTarget_decision3.observe(held);
        if (decision203.probe == 2) decision203 = decision203.observe(target.isValid());
        if (decision203.probe == 3) decision203 = decision203.observe(target.isDead());
        boolean valid = decision203.accept();
        var decision204 = BloodGate.Tornado_canPushTarget_decision4.observe(valid);
        if (decision204.probe == 2) decision204 = decision204.observe(target.isInsideVehicle());
        boolean vehicle = decision204.accept();
        var decision205 = BloodGate.Tornado_canPushTarget_decision5.observe(valid);
        if (decision205.probe == 2) decision205 = decision205.observe(vehicle);
        if (decision205.probe == 3) decision205 = decision205.observe(target.getWorld() == origin.getWorld());
        if (decision205.probe == 4) decision205 = decision205.observe(player.getWorld() == origin.getWorld());
        boolean sameWorld = decision205.accept();
        if (!BloodRules.vacuum_motion(false, target == player, live, held, valid, vehicle, sameWorld, magnitude)) return false;
        if (target instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) return false;
        if (target instanceof Projectile projectile && !AirWallImpact.opposingProjectile(this, projectile)) return false;
        return AirMovementRoute.permitsImpulse(this, target, velocity);
    }

    private void moveCaster(final Vector velocity) {
        var gate316 = BloodGate.Tornado_moveCaster_gate1.observe(canMoveCaster(player, velocity));
        if (gate316.probe == 2) gate316 = gate316.observe(GeneralMethods.tryDirectMotion(this, player, velocity, this::canMoveCaster));
        if (gate316.accept()) {
            player.setFallDistance(0);
        }
    }

    private boolean canMoveCaster(final Entity affected, final Vector velocity) {
        final double magnitude = velocity.length();
        var decision206 = BloodGate.Tornado_canMoveCaster_decision1.observe(affected == player);
        if (decision206.probe == 2) decision206 = decision206.observe(isRemoved());
        if (decision206.probe == 3) decision206 = decision206.observe(origin != null);
        if (decision206.probe == 4) decision206 = decision206.observe(player.isOnline());
        if (decision206.probe == 5) decision206 = decision206.observe(player.isDead());
        boolean live = decision206.accept();
        var decision207 = BloodGate.Tornado_canMoveCaster_decision2.observe(live);
        if (decision207.probe == 2) decision207 = decision207.observe(player.isSneaking());
        boolean held = decision207.accept();
        var decision208 = BloodGate.Tornado_canMoveCaster_decision3.observe(held);
        if (decision208.probe == 2) decision208 = decision208.observe(player.isInsideVehicle());
        boolean vehicle = decision208.accept();
        var decision209 = BloodGate.Tornado_canMoveCaster_decision4.observe(held);
        if (decision209.probe == 2) decision209 = decision209.observe(vehicle);
        if (decision209.probe == 3) decision209 = decision209.observe(player.getWorld() == origin.getWorld());
        boolean sameWorld = decision209.accept();
        if (!BloodRules.vacuum_motion(true, affected == player, live, held, true, vehicle, sameWorld, magnitude)) return false;
        final var world = player.getWorld();
        final Location feet = player.getLocation();
        final Location eye = player.getEyeLocation();
        double[] path = new double[12 * 3];
        int[] cells = new int[12 * 9];
        int step = 0, steps = 0;
        while (step <= steps) {
            steps = BloodRules.vacuum_clearance(velocity.getX(), velocity.getY(), velocity.getZ(), magnitude, step,
                    feet.getX(), feet.getY(), feet.getZ(), eye.getX(), eye.getY(), eye.getZ(),
                    world.getMinHeight(), world.getMaxHeight(), path, cells);
            for (int i = 0; i < path.length && step <= steps; i += 3, step++) {
                final Vector delta = new Vector(path[i], path[i+1], path[i+2]);
                final Location footSample = feet.clone().add(delta);
                final Location eyeSample = eye.clone().add(delta);
                final BoundingBox eyeSpace = BoundingBox.of(eyeSample.toVector(), .24, .24, .24);
                int n = i * 3;
                var gate317 = BloodGate.Tornado_canMoveCaster_gate1.observe(cells[n+8] == 0);
                if (gate317.probe == 2) gate317 = gate317.observe(world.isChunkLoaded(cells[n], cells[n+1]));
                if (gate317.probe == 3) gate317 = gate317.observe(cells[n+8] != 2);
                if (gate317.probe == 4) gate317 = gate317.observe(GeneralMethods.isRegionProtectedFromBuild(this, footSample));
                if (gate317.accept()) return false;
                for (int x = cells[n+2]; x <= cells[n+3]; x++) {
                    for (int z = cells[n+4]; z <= cells[n+5]; z++) {
                        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                        if (step == 0) continue;
                        for (int y = cells[n+6]; y <= cells[n+7]; y++) {
                            final Block block = world.getBlockAt(x, y, z);
                            var gate318 = BloodGate.Tornado_canMoveCaster_gate2.observe(block.isPassable());
                            if (gate318.probe == 2) gate318 = gate318.observe(block.getBoundingBox().overlaps(eyeSpace));
                            if (gate318.accept()) return false;
                        }
                    }
                }
                if (GeneralMethods.isRegionProtectedFromBuild(this, eyeSample)) return false;
            }
        }
        return true;
    }

	@Override
	public String getName() {
		return "Tornado";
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
		return com.projectsevenhavens.util.BloodCatalog.Tornado.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Tornado.isHarmlessAbility;
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public int getNumberOfStreams() {
		return this.numberOfStreams;
	}

	public void setNumberOfStreams(final int numberOfStreams) {
		this.numberOfStreams = numberOfStreams;
	}

	public int getParticleCount() {
		return this.particleCount;
	}

	public void setParticleCount(final int particleCount) {
		this.particleCount = particleCount;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getMaxHeight() {
		return this.maxHeight;
	}

	public void setMaxHeight(final double maxHeight) {
		this.maxHeight = maxHeight;
	}

	public double getPlayerPushFactor() {
		return this.playerPushFactor;
	}

	public void setPlayerPushFactor(final double playerPushFactor) {
		this.playerPushFactor = playerPushFactor;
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

	public double getNpcPushFactor() {
		return this.npcPushFactor;
	}

	public void setNpcPushFactor(final double npcPushFactor) {
		this.npcPushFactor = npcPushFactor;
	}

	public double getCurrentHeight() {
		return this.currentHeight;
	}

	public void setCurrentHeight(final double currentHeight) {
		this.currentHeight = currentHeight;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public Map<Integer, Integer> getAngles() {
		return this.angles;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
