package com.projectsevenhavens.firebending.combustion;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CombustionAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;

public class Combustion extends CombustionAbility {

	private static final int MAX_TICKS = BloodTuning.Constant_Combustion_MAX_TICKS;
	private static final int MAX_SEGMENTS = BloodTuning.Constant_Combustion_MAX_SEGMENTS;
	private static final double TRAIL_LENGTH = BloodTuning.Constant_Combustion_TRAIL_LENGTH;
	private static final double BEAM_RADIUS = BloodTuning.Constant_Combustion_BEAM_RADIUS;
	private record Knot(Location at, double distance) {}
	private record Stride(Location from, Location to, Vector heading, double length, double end) {
	}
	private final ArrayDeque<Stride> trail = new ArrayDeque<>();
	private BeamRope rope;

	private boolean breakBlocks;
	private int ticks;
	private int preparedSlot;
	private int minimumCharge;
	private int maximumCharge;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("ExplosivePower") @DayNightFactor
	private float explosivePower;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private double speedFactor;
	private Location location;
	private Location origin;
    private Location visualOrigin;
	private Vector direction;

	private double particleAngle = Math.PI * 3;
	private double traveled;
	private static final String CONFIG = "Abilities.Fire.Combustion.";
	private static final java.util.Set<String> IMMUTABLE = java.util.Set.of("BEDROCK", "OBSIDIAN", "BARRIER",
			"REINFORCED_DEEPSLATE", "END_PORTAL_FRAME", "NETHER_PORTAL", "END_PORTAL",
			"SPAWNER", "TRIAL_SPAWNER", "VAULT", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK",
			"REPEATING_COMMAND_BLOCK", "STRUCTURE_BLOCK", "JIGSAW");
	private boolean launched;
	private boolean resolving;
	private boolean unstable;
	private final double[] chargeSpreads = new double[5];
    // Detonation tick, launch tick, pending cooldown in milliseconds.
    private final long[] fuse = {-1, 0, 0};
    private enum Phase { CHARGE, FLY, FLASH, DETONATE }
    private static final Phase[] PHASES = Phase.values();
    private Vector launchDirection;
	private double[] curve;
	private final double[] curveFrame = new double[5];
	private double curveLength;
	private double curveProgress;

	private Vector turnTowards(Vector forward, Vector aim) {
		double cosine = BloodRules.firestorm_cosine(forward.getX(), forward.getY(), forward.getZ(),
				aim.getX(), aim.getY(), aim.getZ());
		double turn = BloodRules.driving_angle(steering, Math.acos(cosine));
		double[] heading = new double[3];
		if (!BloodRules.firestorm_turn(forward.getX(), forward.getY(), forward.getZ(), aim.getX(), aim.getY(), aim.getZ(),
				cosine, turn, Math.cos(turn), Math.sin(turn), heading)) return forward.clone();
		return new Vector(heading[0], heading[1], heading[2]);
	}

	private double curveStep(double speed) {
		if (curve == null) {
			Vector aim = turnTowards(launchDirection, GeneralMethods.getBendingEye(player).getDirection());
			Location cursor = player.getEyeLocation();
            double[] sight = new double[7];
            int samples = BloodRules.boom_aim(range, aim.getX(), aim.getY(), aim.getZ(), sight);
            double limit = sight[3];
            for (int i = 0; i < samples; i++) {
                Location next = cursor.clone().add(sight[0], sight[1], sight[2]);
				if (!loaded(next)) break;
				if (next.getWorld() != origin.getWorld()) next.distance(origin);
				var decision761 = BloodGate.Combustion_curveStep_decision1.observe(BloodRules.driving_visible(next.getX(), next.getY(), next.getZ(), origin.getX(), origin.getY(), origin.getZ(), limit, false));
				if (decision761.probe == 2) decision761 = decision761.observe(RegionProtection.isRegionProtected(this, next));
				if (decision761.probe == 3) decision761 = decision761.observe(cursor.getWorld().rayTraceBlocks(cursor, aim, sight[4], org.bukkit.FluidCollisionMode.NEVER, true) != null);
				if (decision761.accept()) break;
				cursor = next;
				                LivingEntity aimTarget = null;
                for (Entity entity : cursor.getWorld().getNearbyEntities(cursor, sight[5], sight[5], sight[5])) {
                    if (!(entity instanceof LivingEntity target) || !canAffectTarget(this, target)) continue;
                    Vector center = target.getBoundingBox().getCenter();
                    if (BloodRules.driving_visible(center.getX(), center.getY(), center.getZ(),
                            cursor.getX(), cursor.getY(), cursor.getZ(), sight[6], true)) {
                        aimTarget = target;
                        break;
                    }
                }
                if (aimTarget != null) {
                    cursor = aimTarget.getBoundingBox().getCenter().toLocation(cursor.getWorld());
                    break;
                }
			}
            double minimum = getConfig().getDouble(CONFIG + "MinimumAimRange", BloodTuning.Read_Combustion_MinimumAimRange);
            curve = new double[] {location.getX(), location.getY(), location.getZ(),
                    launchDirection.getX(), launchDirection.getY(), launchDirection.getZ(),
                    cursor.getX(), cursor.getY(), cursor.getZ()};
            curveLength = BloodRules.boom_curve(origin.getX(), origin.getY(), origin.getZ(), cursor.distance(origin),
                    aim.getX(), aim.getY(), aim.getZ(), minimum, limit, curve);
			location.getWorld().spawnParticle(Particle.POOF, location, 12, .15, .15, .15, 0);
		}
		boolean redirect = BloodRules.driving_curve(curve, location.getX(), location.getY(), location.getZ(),
				curveProgress, speed, curveLength, curveFrame);
		curveProgress = curveFrame[0];
		if (redirect) direction = new Vector(curveFrame[1], curveFrame[2], curveFrame[3]);
		return curveFrame[4];
	}
	private double steering;

	public void destabilize() {
		if (isPreparing()) unstable = true;
	}

	public Combustion(final Player player) {
		super(player);

		var gate1433 = BloodGate.Combustion_Combustion_gate1.observe(this.bPlayer == null);
		if (gate1433.probe == 2) gate1433 = gate1433.observe(hasAbility(player, Combustion.class));
		if (gate1433.probe == 3) gate1433 = gate1433.observe(this.bPlayer.canBend(this));
		if (gate1433.accept()) {
			return;
		}

		this.ticks = 0;
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.minimumCharge = FieryCalm.chargeTicks(this, getConfig().getInt(CONFIG + "MinimumCharge", BloodTuning.Read_Combustion_MinimumCharge), 1, 1200);
		this.maximumCharge = FieryCalm.chargeTicks(this, getConfig().getInt(CONFIG + "MaximumCharge", BloodTuning.Read_Combustion_MaximumCharge), minimumCharge, 1200);
		this.breakBlocks = getConfig().getBoolean("Abilities.Fire.Combustion.BreakBlocks");
		this.explosivePower = (float) getConfig().getDouble("Abilities.Fire.Combustion.ExplosivePower");
		this.cooldown = getConfig().getLong("Abilities.Fire.Combustion.Cooldown");
		this.damage = getConfig().getDouble("Abilities.Fire.Combustion.Damage");
		this.radius = getConfig().getDouble("Abilities.Fire.Combustion.Radius");
		this.speed = getConfig().getDouble(CONFIG + "Speed", BloodTuning.Read_Combustion_Speed);
		this.range = getConfig().getDouble("Abilities.Fire.Combustion.Range");
		this.origin = GeneralMethods.getBendingEye(player);
		Vector initial = GeneralMethods.getBendingEye(player).getDirection();
		BloodRules.combustionflight_muzzle(false, range, initial.getX(), initial.getY(), initial.getZ(), curveFrame);
		this.direction = initial.setX(curveFrame[0]).setY(curveFrame[1]).setZ(curveFrame[2]);
		this.location = this.origin.clone();
		

		this.recalculateAttributes();

		if (RegionProtection.isRegionProtected(this, this.origin)) {
			return;
		}

		this.start(false);
	}

	public boolean isPreparing() {
		// AbilityLoader creates the registry prototype without running field initializers.
		return fuse != null && BloodRules.finalcoal_combustion(isStarted(), isRemoved(), launched, resolving, fuse[0]) == 1;
	}

	private int chargeAge() {
		return BloodRules.firestorm_age(getRunningTicks(), maximumCharge);
	}

	public boolean waitsAfterRelease() {
		if (!isPreparing()) return false;
		boolean selected = getName().equalsIgnoreCase(bPlayer.getBoundAbilityName());
		return BloodRules.firestorm_input(0, selected, 0, preparedSlot, unstable,
				selected && unstable ? chargeAge() : 0, maximumCharge) == 1;
	}

	/** Ordinary hotbar changes leave the charge active. Only an actual rebind cancels it. */
	@Deprecated
	public void slotChanged(int newSlot) {
	}

	public void bindingChanged(int oneBasedSlot, String replacement) {
		var effectGate244 = BloodGate.Combustion_bindingChanged_effect1.observe(isPreparing());
		if (effectGate244.probe == 2) effectGate244 = effectGate244.observe(BloodRules.firestorm_input(1, getName().equalsIgnoreCase(replacement), oneBasedSlot, preparedSlot, unstable, 0, maximumCharge) < 0);
		if (effectGate244.accept()) remove();
	}

	public void release() {
		// Only the selected move receives the release edge. Otherwise progress observes sneak state.
		var liveBranch415 = BloodGate.Combustion_release_branch1.observe(isPreparing());
		if (liveBranch415.probe == 2) liveBranch415 = liveBranch415.observe(BloodRules.firestorm_input(2, getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()),
				0, preparedSlot, unstable, 0, maximumCharge) == 2);
		if (liveBranch415.accept()) resolveCharge(false, false);
	}

	private void resolveCharge(boolean sneaking, boolean showCharge) {
		if (!isPreparing()) return;
		final Location eye = GeneralMethods.getBendingEye(player);
		var gate1434 = BloodGate.Combustion_resolveCharge_gate1.observe(player.isOnline());
		if (gate1434.probe == 2) gate1434 = gate1434.observe(player.isDead());
		if (gate1434.probe == 3) gate1434 = gate1434.observe(eye.getWorld() != origin.getWorld());
		if (gate1434.probe == 4) gate1434 = gate1434.observe(loaded(eye));
		if (gate1434.probe == 5) gate1434 = gate1434.observe(getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot + 1)));
		if (gate1434.probe == 6) gate1434 = gate1434.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1434.probe == 7) gate1434 = gate1434.observe(RegionProtection.isRegionProtected(this, eye));
		if (gate1434.accept()) {
			remove();
			return;
		}
		direction = eye.getDirection();
		double[] point = {eye.getX(), eye.getY(), eye.getZ()};
		BloodRules.storm_forehead(direction.getX(), direction.getY(), direction.getZ(), sneaking, point);
		eye.setX(point[0]);
		eye.setY(point[1]);
		eye.setZ(point[2]);
		location = eye;
		var gate1435 = BloodGate.Combustion_resolveCharge_gate2.observe(loaded(location));
		if (gate1435.probe == 2) gate1435 = gate1435.observe(RegionProtection.isRegionProtected(this, location));
		if (gate1435.accept()) { remove(); return; }
        int effects = BloodRules.boom_charge(getRunningTicks(), minimumCharge, maximumCharge,
                showCharge, unstable, chargeSpreads);
        int age = (int) chargeSpreads[2];
		if ((effects & 1) != 0) {
			double spread = chargeSpreads[0];
			playFirebendingParticles(location, (int) chargeSpreads[3], spread, spread, spread);
		}
		if ((effects & 2) != 0) {
			double spread = chargeSpreads[1];
			location.getWorld().spawnParticle(Particle.SMOKE, location, unstable ? 3 : 1, spread, spread, spread, 0);
			com.projectsevenhavens.util.ChatUtil.sendActionBar(getElement().getColor() + "Combustion: "
                    + UiColors.TITLE + (int) chargeSpreads[4] + "%"
                    + (unstable ? UiColors.NEGATIVE + " - unstable" : ""), player);
		}
        // Re-read instability after the particle and action-bar hooks. Lock the charge
        // before spending so a nested release cannot debit the same cast.
        int decision = BloodRules.finalcoal_release(age, minimumCharge, maximumCharge, sneaking, unstable,
                isStarted(), isRemoved(), launched, resolving, fuse[0]);
        if (decision == 0) return;
        resolving = true;
        var decision762 = BloodGate.Combustion_resolveCharge_decision1.observe(decision > 0);
        if (decision762.probe == 2) decision762 = decision762.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        boolean paid = decision762.accept();
        int commit = BloodRules.finalcoal_commit(decision, paid, cooldown, fuse);
        if (commit == 2) {
            long penalty = getConfig().getLong(CONFIG + "ForfeitCooldown", BloodTuning.Read_Combustion_ForfeitCooldown);
            commit = BloodRules.driving_commit(decision, paid, cooldown, penalty, fuse);
        }
        if (commit < 0) { remove(); return; }
        if (isRemoved()) return;
        if (commit == 0) { prime(); return; }
		origin = location.clone();
        visualOrigin = DisplayOrigin.forehead(player);
		launchDirection = direction.clone();
		steering = BloodRules.volt_steering(age, minimumCharge, maximumCharge, getConfig().getDouble(CONFIG + "MaximumTurn", BloodTuning.Read_Combustion_MaximumTurn));
		launched = true;
		fuse[1] = getCurrentTick();
		rope = new BeamRope(this, MAX_SEGMENTS);
		location.getWorld().spawnParticle(Particle.FIREWORK, location, 2, 0, 0, 0, 0);
		location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_ZOMBIE_INFECT, .4F, 1.5F);
	}

	public static void explode(final Player player) {
		final Combustion combustion = getAbility(player, Combustion.class);
		var gate1436 = BloodGate.Combustion_explode_gate1.observe(combustion != null);
		if (gate1436.probe == 2) gate1436 = gate1436.observe(combustion.isCollidable());
		if (gate1436.probe == 3) gate1436 = gate1436.observe(getConfig().getBoolean("Abilities.Fire.Combustion.ExplodeOnClick"));
		if (gate1436.accept()) {
			combustion.prime();
			combustion.location.getWorld().spawnParticle(Particle.POOF, combustion.location, 3, Math.random(), Math.random(), Math.random(), 0, null, true);
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		// A paid shot owns the cast through flight and the five-tick fuse, including a misfire.
		// Consume the pending recovery before calling hooks, while the cast still prevents re-entry.
		long duration = BloodRules.driving_unwind(fuse);
		try {
			if (duration > 0) {
				long recovery = BloodRules.firestorm_recovery(duration, bPlayer.getCooldown(getName()), System.currentTimeMillis());
				if (recovery > 0) bPlayer.addCooldown(getName(), recovery);
			}
		} finally {
			try {
				trail.clear();
				if (rope != null) rope.close();
			} finally { super.remove(); }
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeAroundPoint(final Location loc, final double radius) {
		for (final Combustion combustion : getAbilities(Combustion.class)) {
			if (combustion.location.getWorld().equals(loc.getWorld())) {
				if (combustion.location.getWorld() != loc.getWorld()) combustion.location.distanceSquared(loc);
				if (BloodRules.combustionflight_near(combustion.location.getX(), combustion.location.getY(),
						combustion.location.getZ(), loc.getX(), loc.getY(), loc.getZ(), radius)) {
					explode(combustion.getPlayer());
					combustion.remove();
					return true;
				}
			}
		}
		return false;
	}

	private void prime() {
		var decision763 = BloodGate.Combustion_prime_decision1.observe(isRemoved());
		if (decision763.probe == 2) decision763 = decision763.observe(BloodRules.boom_prime(getCurrentTick(), fuse));
		if (decision763.accept()) return;
		trail.clear();
		if (rope != null) rope.clear();
		if (isRemoved()) return;
		location.getWorld().spawnParticle(Particle.FLASH, location, 1, org.bukkit.Color.WHITE);

        smallExplosion();
    }

    private void smallExplosion() {
        playFirebendingBursts(location, 5, 5, .1);
        location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1, 1.2F);
	}

    private static final double[] RING = ringAngles();
    private static double[] ringAngles() {
        double[] table = new double[40];
        for (int n = 0; n < 20; n++) {
            double angle = n * Math.PI / 10;
            table[n*2] = Math.cos(angle);
            table[n*2+1] = Math.sin(angle);
        }
        return table;
    }

	/** Sample back from the exact tip so only the tail can drop out of the display budget. */
	private List<Knot> beamPath(double[] widths) {
		var steps = List.copyOf(trail);
		var path = new ArrayList<Knot>(MAX_SEGMENTS + 1);
		path.add(new Knot(steps.getLast().to, traveled));
		double[] strides = new double[8 * steps.size()];
		int p = 0;
		for (Stride stride : steps) {
			strides[p++] = stride.from.getX();
			strides[p++] = stride.from.getY();
			strides[p++] = stride.from.getZ();
			strides[p++] = stride.heading.getX();
			strides[p++] = stride.heading.getY();
			strides[p++] = stride.heading.getZ();
			strides[p++] = stride.length;
			strides[p++] = stride.end;
		}
		double[] cuts = new double[5 * MAX_SEGMENTS];
		int count = BloodRules.boom_knots(traveled, TRAIL_LENGTH, BEAM_RADIUS, strides, cuts, widths);
		for (int n = 0; n < count; n++) {
			int q = 5 * n;
			Location at = steps.get((int) cuts[q]).from.clone();
			at.setX(cuts[q + 1]);
			at.setY(cuts[q + 2]);
			at.setZ(cuts[q + 3]);
			path.add(new Knot(at, cuts[q + 4]));
		}
		return path.reversed();
	}

	/** Preserve every turn of the swept head. The older end narrows over the last two blocks. */
	private void renderBeam(Location from, double[] frame) {
		if (!isCollidable()) return;
		// Bound the work even if an external hook relocates the head mid-frame.
        double length = from.getWorld() == location.getWorld() ? from.distance(location) : Double.NaN;
        double gap = trail.isEmpty() ? 0 : trail.getLast().to.getWorld() == from.getWorld()
                ? trail.getLast().to.distanceSquared(from) : Double.POSITIVE_INFINITY;
        double[] ends = new double[trail.size()];
        int index = 0;
        for (Stride stride : trail) ends[index++] = stride.end;
        double[] heading = new double[3];
        int drop = BloodRules.driving_trail(length, gap, traveled, TRAIL_LENGTH, MAX_SEGMENTS, ends,
                location.getX(), location.getY(), location.getZ(), from.getX(), from.getY(), from.getZ(), heading);
        if (drop < 0) {
            trail.clear();
            rope.clear();
            return;
        }
        while (drop-- > 0) trail.removeFirst();
        trail.addLast(new Stride(from.clone(), location.clone(),
                new Vector(heading[0], heading[1], heading[2]), length, traveled));
        double[] widths = new double[MAX_SEGMENTS + 1];
        var path = beamPath(widths);
        if (widths[0] != 0) path.set(0, new Knot(visualOrigin, 0));
		Material flame = getFireType();
		rope.begin(path.size() - 1, i -> path.get(i).at, i -> widths[i + 1]);
		try {
			for (int n = 1; n < path.size() && isCollidable(); n++) {
				Knot a = path.get(n - 1), b = path.get(n);
				if (!rope.segment(a.at, b.at, Material.SEA_LANTERN, Material.TUFF, flame,
						widths[n])) {
					// A newly protected or unavailable span must not leave a detached tail.
					trail.clear();
					rope.clear();
					break;
				}
			}
		} finally { rope.end(); }
		if (!isCollidable()) return;
		// A bright crown marks the wider damaging tip. The trailing rope is visual only.
		BloodRules.boom_crown(Math.cos(particleAngle), Math.sin(particleAngle), frame);
        Vector offset = new Vector(frame[6], frame[7], frame[8]);
		location.getWorld().spawnParticle(Particle.FIREWORK, location, 2, 0, 0, 0, 0);
		location.getWorld().spawnParticle(Particle.SMOKE, location.clone().add(offset), 1, 0, 0, 0, 0);
		playFirebendingParticles(location.clone().subtract(offset), 1, 0, 0, 0);
	}

    private void ring(double[] frame) {
        double size = getConfig().getDouble(CONFIG + "RingSize", BloodTuning.Read_Combustion_RingSize);
        double[] rays = new double[61];
        int count = BloodRules.boom_ring(direction.getX(), direction.getY(), direction.getZ(), size, RING, frame, rays);
        for (int i = 0; i < count * 3; i += 3)
            location.getWorld().spawnParticle(Particle.CLOUD, location, 0, rays[i], rays[i+1], rays[i+2], rays[60]);
        location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, .4F, 1);
    }

    private static boolean loaded(Location at) {
        var world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean clearBeamStep(Location next) {
        return GeneralMethods.projectileClear(next.getWorld(), next.toVector(), BEAM_RADIUS);
    }

	private void blast() {
		playFirebendingParticles(location, 45, .5, .5, .5);
		location.getWorld().spawnParticle(Particle.EXPLOSION, location, 2, .2, .2, .2);
		location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, 1, 1.2F);
		double[] blast = new double[5];
        double reach = BloodRules.boom_blast(radius, blast);
		Location impact = location.getBlock().getLocation();
		boolean wet = GeneralMethods.getBlocksAroundPoint(impact, reach).stream()
				.anyMatch(b -> loaded(b.getLocation()) && b.getType() == org.bukkit.Material.WATER);
		double outer = BloodRules.boom_water(reach, wet, wet ? getConfig().getDouble(CONFIG + "WaterExtraRadius", BloodTuning.Read_Combustion_WaterExtraRadius) : 0, blast);
		if (wet) {
			double spread = blast[1];
			if (getConfig().getBoolean(CONFIG + "WaterParticles", BloodTuning.Read_Combustion_WaterParticles)) location.getWorld().spawnParticle(Particle.SPLASH, location, 30, spread, spread, spread);
			location.getWorld().playSound(location, org.bukkit.Sound.BLOCK_FIRE_EXTINGUISH, 1, .7F);
		}
        int checked = 0;
		for (Entity entity : location.getWorld().getNearbyEntities(location, blast[2], blast[2], blast[2], LivingEntity.class::isInstance)) {
            if (++checked > blast[3]) break;
			var gate1437 = BloodGate.Combustion_blast_gate1.observe(isRemoved());
			if (gate1437.probe == 2) gate1437 = gate1437.observe(player.getWorld() != location.getWorld());
			if (gate1437.accept()) return;
            if (!(entity instanceof LivingEntity target) || !canAffectTarget(this, target)) continue;
			Location center = target.getLocation();
			double[] line = new double[6];
			BloodRules.driving_center(center.getX(), center.getY(), center.getZ(), target.getHeight(),
					location.getX(), location.getY(), location.getZ(), line);
			center.setX(line[0]);
			center.setY(line[1]);
			center.setZ(line[2]);
			var gate1438 = BloodGate.Combustion_blast_gate2.observe(RegionProtection.isRegionProtected(this, center));
			if (gate1438.probe == 2) gate1438 = gate1438.observe(AirShield.blocksAttack(this, center));
			if (gate1438.probe == 3) gate1438 = gate1438.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(center, player));
			if (gate1438.accept()) continue;
			double[] ray = new double[4];
			int probe = BloodRules.firestorm_probe(line[3], line[4], line[5], outer, target.getWidth(), ray);
			if (probe < 0) continue;
			double length = ray[3];
			var gate1439 = BloodGate.Combustion_blast_gate3.observe(probe == 1);
			if (gate1439.probe == 2) gate1439 = gate1439.observe(location.getWorld().rayTraceBlocks(location, new Vector(ray[0], ray[1], ray[2]), length, org.bukkit.FluidCollisionMode.NEVER, true) != null);
			if (gate1439.accept()) continue;
            double width = target.getWidth();
            double shock = wet && target.getLocation().getBlock().getType() == Material.WATER
                    ? getConfig().getDouble(CONFIG + "WaterDamage", BloodTuning.Read_Combustion_WaterDamage) : 0;
            int hit = BloodRules.boom_hit(length, reach, width, shock);
            if (hit < 0) continue;
            boolean direct = (hit & 1) != 0;
			double before = target.getHealth() + target.getAbsorptionAmount();
			if (direct) DamageHandler.damageEntity(target, damage, this);
			var gate1440 = BloodGate.Combustion_blast_gate4.observe(isRemoved());
			if (gate1440.probe == 2) gate1440 = gate1440.observe(player.getWorld() != location.getWorld());
			if (gate1440.accept()) return;
			double after = direct ? target.getHealth() + target.getAbsorptionAmount() : before;
			int effect = BloodRules.firestorm_effect(0, hit, before, after, false, 0, 0, 0);
			if (effect == 1) {
				var decision764 = BloodGate.Combustion_blast_decision1.observe(canAffectTarget(this, target));
				if (decision764.probe == 2) decision764 = decision764.observe(target.getWorld() == location.getWorld());
				boolean allowed = decision764.accept();
				double drift = allowed ? target.getBoundingBox().getCenter().distanceSquared(center.toVector()) : 0;
				effect = BloodRules.firestorm_effect(1, hit, 0, 0, allowed, drift, 0, 0);
			}
			if (effect == 2) {
				double[] kick = new double[4];
				int duration = BloodRules.firestorm_ignite(getConfig().getInt(CONFIG + "FireDuration",
						BloodTuning.Read_Combustion_FireDuration), kick);
				com.projectsevenhavens.firebending.util.FireDamageTimer.ignite(this, target, duration);
				if (BloodRules.storm_push(line[3], line[4], line[5], getConfig().getDouble(CONFIG + "Push"), false, kick))
					GeneralMethods.trySetVelocity(this, target, new Vector(kick[0], kick[1], kick[2]),
						(affected, velocity) -> affected == target && !isRemoved() && canAffectTarget(this, target)
								&& target.getBoundingBox().getCenter().distanceSquared(center.toVector()) < kick[3]
								&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, target, velocity));
				var gate1441 = BloodGate.Combustion_blast_gate5.observe(isRemoved());
				if (gate1441.probe == 2) gate1441 = gate1441.observe(canAffectTarget(this, target));
				if (gate1441.accept()) continue;
				AirAbility.breakBreathbendingHold(target);
				effect = BloodRules.firestorm_effect(2, hit, 0, 0, false, 0, 0, 0);
			}
			// Water shock is a separate hit. It must not authorize the direct burn or push.
			var liveBranch416 = BloodGate.Combustion_blast_branch1.observe(effect == 3);
			if (liveBranch416.probe == 2) liveBranch416 = liveBranch416.observe(isRemoved());
			if (liveBranch416.probe == 3) liveBranch416 = liveBranch416.observe(canAffectTarget(this, target));
			if (liveBranch416.probe == 4) liveBranch416 = liveBranch416.observe(target.getLocation().getBlock().getType() == org.bukkit.Material.WATER);
			if (liveBranch416.probe == 5) liveBranch416 = liveBranch416.observe(BloodRules.firestorm_effect(3, hit, 0, 0, true,
							target.getBoundingBox().getCenter().distance(location.toVector()), target.getWidth(), outer) == 4);
			if (liveBranch416.accept()) {
				DamageHandler.damageEntity(target, shock, this);
			}
		}
		boolean retired = isRemoved();
		int aftermath = BloodRules.firestorm_debris(0, unstable, breakBlocks, explosivePower,
				retired, !retired && player.getWorld() == location.getWorld());
		if (aftermath < 0) return;
		if (aftermath == 1) DamageHandler.chargeMisfire(player,
				getConfig().getDouble(CONFIG + "MisfireDamage", BloodTuning.Read_Combustion_MisfireDamage), this);
		var gate1442 = BloodGate.Combustion_blast_gate6.observe(isRemoved());
		if (gate1442.probe == 2) gate1442 = gate1442.observe(player.getWorld() != location.getWorld());
		if (gate1442.accept()) return;
		var debris = getConfig().getBoolean(CONFIG + "Debris", BloodTuning.Read_Combustion_Debris)
				? new ExplosionDebris(this, location, Material.OCHRE_FROGLIGHT) : null;
		if (BloodRules.firestorm_debris(1, unstable, breakBlocks, explosivePower, false, true) == 2) {
			long restore = BloodRules.boom_crater(getConfig().getInt(CONFIG + "RevertTicks", BloodTuning.Read_Combustion_RevertTicks), blast);
			int changed = 0;
			for (Block block : GeneralMethods.getBlocksAroundPoint(impact, blast[0])) {
				var gate1443 = BloodGate.Combustion_blast_gate7.observe(changed >= blast[4]);
				if (gate1443.probe == 2) gate1443 = gate1443.observe(isRemoved());
				if (gate1443.accept()) break;
				var gate1444 = BloodGate.Combustion_blast_gate8.observe(loaded(block.getLocation()));
				if (gate1444.probe == 2) gate1444 = gate1444.observe(isWater(block.getBlockData()));
				if (gate1444.accept()) continue;
				var gate1445 = BloodGate.Combustion_blast_gate9.observe(block.getType().isSolid());
				if (gate1445.probe == 2) gate1445 = gate1445.observe(block.isPassable());
				if (gate1445.probe == 3) gate1445 = gate1445.observe(block.isLiquid());
				if (gate1445.accept()) continue;
				boolean tile = block.getState() instanceof org.bukkit.block.TileState;
				var decision765 = BloodGate.Combustion_blast_decision2.observe(tile);
				if (decision765.probe == 2) decision765 = decision765.observe(block.getState() instanceof org.bukkit.inventory.InventoryHolder);
				boolean inventory = decision765.accept();
				var decision766 = BloodGate.Combustion_blast_decision3.observe(BloodRules.firestorm_crater(tile, inventory, !tile && !inventory && IMMUTABLE.contains(block.getType().name())));
				if (decision766.probe == 2) decision766 = decision766.observe(TempBlock.isTempBlock(block));
				if (decision766.probe == 3) decision766 = decision766.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
				if (decision766.accept()) continue;
				BlockData old = block.getBlockData();
				TempBlock hole = new TempBlock(block, Material.AIR.createBlockData(), restore, this);
				if (!hole.isExposed()) continue;
				if (debris != null) debris.changed(block, old);
				changed++;
			}
		}
		var liveBranch417 = BloodGate.Combustion_blast_branch2.observe(debris != null);
		if (liveBranch417.probe == 2) liveBranch417 = liveBranch417.observe(isRemoved());
		if (liveBranch417.probe == 3) liveBranch417 = liveBranch417.observe(player.getWorld() == location.getWorld());
		if (liveBranch417.probe == 4) liveBranch417 = liveBranch417.observe(loaded(location));
		if (liveBranch417.probe == 5) liveBranch417 = liveBranch417.observe(RegionProtection.isRegionProtected(this, location));
		if (liveBranch417.accept()) debris.emit();
		remove();
	}
	@Override
	public void progress() {
		var gate1446 = BloodGate.Combustion_progress_gate1.observe(this.player.isOnline());
		if (gate1446.probe == 2) gate1446 = gate1446.observe(this.player.isDead());
		if (gate1446.probe == 3) gate1446 = gate1446.observe(player.getWorld() != location.getWorld());
		if (gate1446.accept()) {
			this.remove();
			return;
		} else {
			var liveBranch418 = BloodGate.Combustion_progress_branch1.observe(loaded(location));
			if (liveBranch418.probe == 2) liveBranch418 = liveBranch418.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
			if (liveBranch418.probe == 3) liveBranch418 = liveBranch418.observe(RegionProtection.isRegionProtected(this, this.location));
			if (liveBranch418.accept()) {
			this.remove();
			return;
		}
		}

        int[] tick = new int[2];
        Phase phase = PHASES[BloodRules.driving_phase(getCurrentTick(), launched, ticks, fuse, tick)];
        ticks = tick[0];
        switch (phase) {
            case DETONATE -> { blast(); return; }
            case FLASH -> { playFirebendingParticles(location, tick[1], .1, .1, .1); return; }
            case CHARGE -> {
                resolveCharge(player.isSneaking(), true);
                var gate1447 = BloodGate.Combustion_progress_gate2.observe(launched);
                if (gate1447.probe == 2) gate1447 = gate1447.observe(isRemoved());
                if (gate1447.accept()) return;
            }
            case FLY -> {}
        }
        long now = getCurrentTick();
        long launchTick = fuse[1];
        long[] clock = new long[1];
		int delay = getConfig().getInt("Abilities.Fire.Combustion.CurveDelay", BloodTuning.Read_Fire_Combustion_CurveDelay);
		boolean classic = getConfig().getBoolean(CONFIG + "ClassicTargeting", BloodTuning.Read_Combustion_ClassicTargeting);
		int span = BloodRules.driving_window(now, launchTick, delay, classic, clock) ? getConfig().getInt(CONFIG + "SteeringDuration", BloodTuning.Read_Combustion_SteeringDuration) : 0;
		int motion = BloodRules.firestorm_steering(speed, now, launchTick, delay, span, classic, steering, curveFrame);
		if (motion == 1) direction = turnTowards(direction, GeneralMethods.getBendingEye(player).getDirection());
		speedFactor = curveFrame[0];
		if (motion == 2) speedFactor = curveStep(speedFactor);
        double[] frame = new double[9];
        BloodRules.boom_basis(direction.getX(), direction.getY(), direction.getZ(), frame);
        Location frameStart = location;
        double[] steps = new double[7 * 82];
        double planned = speedFactor;
        double dx = direction.getX(), dy = direction.getY(), dz = direction.getZ();
        int count = BloodRules.driving_flight(0, planned, traveled, particleAngle, Math.PI, dx, dy, dz, curveProgress, steps);
        for (int n = 0; n < count; n++) {
            int row = 7 * n;
            Location next = location.clone().add(steps[row], steps[row+1], steps[row+2]);
			var decision767 = BloodGate.Combustion_progress_decision1.observe(loaded(next));
			if (decision767.probe == 2) decision767 = decision767.observe(RegionProtection.isRegionProtected(this, next));
			if (decision767.probe == 3) decision767 = decision767.observe(AirShield.blocksAttack(this, next));
			if (decision767.probe == 4) decision767 = decision767.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(next, player));
			boolean denied = decision767.accept();
            var decision768 = BloodGate.Combustion_progress_decision2.observe(denied);
            if (decision768.probe == 2) decision768 = decision768.observe(clearBeamStep(next));
            boolean open = decision768.accept();
            int collision = BloodRules.driving_collision(denied, open, open && reactAt(next, direction), steps[row+6]);
            if (collision < 0) { remove(); return; }
            if (collision == 0) { prime(); return; }
			Location previous = location;
			location = next;
			traveled = steps[row+4];
            particleAngle = steps[row+5];
            if (collision == 2) ring(frame);
            boolean touched = false;
			for (Entity target : ProjectileContact.between(this, previous, location, .25)) {
				if (target instanceof LivingEntity living && canAffectTarget(this, living)) {
                    touched = true;
                    break;
                }
			}
			// A hook may change speedFactor or direction during a contact.
			double advanced = steps[row+3];
			int response = BloodRules.driving_contact(touched, traveled, range, speedFactor, planned, advanced, n, count,
					direction == null ? Double.NaN : direction.getX(),
					direction == null ? Double.NaN : direction.getY(),
					direction == null ? Double.NaN : direction.getZ(), dx, dy, dz, curveProgress);
			if (response == 2) { prime(); return; }
			if (response == 1) {
                planned = speedFactor;
                dx = direction.getX();
                dy = direction.getY();
                dz = direction.getZ();
                count = BloodRules.driving_flight(advanced, planned, traveled, particleAngle, Math.PI, dx, dy, dz, curveProgress, steps);
				n = -1;
			}
		}
		if (count < 0) { prime(); return; }
		renderBeam(frameStart, frame);
		int liveSpan = getConfig().getInt(CONFIG + "SteeringDuration", BloodTuning.Read_Combustion_SteeringDuration);
		var effectGate245 = BloodGate.Combustion_progress_effect1.observe(isCollidable());
		if (effectGate245.probe == 2) effectGate245 = effectGate245.observe(BloodRules.driving_marker(clock[0], delay, liveSpan));
		if (effectGate245.accept()) smallExplosion();
	}

	@Override
	public String getName() {
		return "Combustion";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		}
		return this.origin;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Combustion.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Combustion.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return fuse != null && BloodRules.finalcoal_combustion(false, isRemoved(), launched, resolving, fuse[0]) == 2;
	}

	@Override
	public double getCollisionRadius() {
		return com.projectsevenhavens.util.BloodCatalog.Combustion.getCollisionRadius;
	}

	public boolean isBreakBlocks() {
		return this.breakBlocks;
	}

	public void setBreakBlocks(final boolean breakBlocks) {
		this.breakBlocks = breakBlocks;
	}

	public int getTicks() {
		return this.ticks;
	}

	public void setTicks(final int ticks) {
		this.ticks = ticks;
	}

	public float getExplosivePower() {
		return this.explosivePower;
	}

	public void setExplosivePower(final float explosivePower) {
		this.explosivePower = explosivePower;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSpeedFactor() {
		return this.speedFactor;
	}

	public void setSpeedFactor(final double speedFactor) {
		this.speedFactor = speedFactor;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public static long getMaxTicks() {
		return MAX_TICKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return launched ? ElementalPart.COMBUSTION : ElementalPart.NONE;
    }
}
