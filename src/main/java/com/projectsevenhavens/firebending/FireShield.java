package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Random;


import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ProjectileContact;

public class FireShield extends FireAbility {

	private boolean shield;
	private final double[] heat = new double[5];
	@Attribute("IgniteEntities")
	private boolean ignite;
	@Attribute("Disc" + Attribute.DURATION) @DayNightFactor
	private long discDuration;
	@Attribute("Shield" + Attribute.DURATION) @DayNightFactor
	private long shieldDuration;
	@Attribute("Disc" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long discCooldown;
	@Attribute("Shield" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long shieldCooldown;
	@Attribute("Shield" + Attribute.RADIUS) @DayNightFactor
	private double shieldRadius;
	@Attribute("Disc" + Attribute.RADIUS) @DayNightFactor
	private double discRadius;
	@Attribute("Disc" + Attribute.FIRE_TICK) @DayNightFactor
	private double discFireTicks;
	@Attribute("Shield" + Attribute.FIRE_TICK) @DayNightFactor
	private double shieldFireTicks;
	private Location location;
	private World castWorld;
	private Random random;
	private int increment = 20;
	private static final double[] CIRCLE = new double[36];
	static {
		for (int k = 0; k < 18; k++) {
			double angle = Math.toRadians(k * 20);
			CIRCLE[k * 2] = Math.cos(angle);
			CIRCLE[k * 2 + 1] = Math.sin(angle);
		}
	}
	private long lastInterception = Long.MIN_VALUE;

	public FireShield(final Player player) {
		this(player, false);
	}

	public FireShield(final Player player, final boolean shield) {
		super(player);

		this.shield = shield;
		this.ignite = true;
		this.discCooldown = getConfig().getLong("Abilities.Fire.FireShield.Disc.Cooldown");
		this.discDuration = getConfig().getLong("Abilities.Fire.FireShield.Disc.Duration");
		this.discRadius = getConfig().getDouble("Abilities.Fire.FireShield.Disc.Radius");
		this.discFireTicks = getConfig().getDouble("Abilities.Fire.FireShield.Disc.FireTicks");
		this.shieldCooldown = getConfig().getLong("Abilities.Fire.FireShield.Shield.Cooldown");
		this.shieldDuration = getConfig().getLong("Abilities.Fire.FireShield.Shield.Duration");
		this.shieldRadius = getConfig().getDouble("Abilities.Fire.FireShield.Shield.Radius");
		this.shieldFireTicks = getConfig().getDouble("Abilities.Fire.FireShield.Shield.FireTicks");
		double[] radii = new double[2];
		boolean payAtStart = BloodRules.fury_setup(shield, discRadius, shieldRadius, radii);
		this.discRadius = radii[0];
		this.shieldRadius = radii[1];
		this.random = new Random();

		var decision681 = BloodGate.FireShield_FireShield_decision1.observe(bPlayer == null);
		if (decision681.probe == 2) decision681 = decision681.observe(BloodTuning.Quota_FireShieldCasts.admit(getAbilities(FireShield.class).size()));
		if (decision681.probe == 3) decision681 = decision681.observe(hasAbility(player, FireShield.class));
		if (decision681.probe == 4) decision681 = decision681.observe(bPlayer.canBend(this));
		if (decision681.accept()) return;
		final Location eye = GeneralMethods.getBendingEye(player);
		this.castWorld = eye.getWorld();
		this.location = shieldCenter(eye);
		var gate1243 = BloodGate.FireShield_FireShield_gate1.observe(dryAt(eye));
		if (gate1243.probe == 2) gate1243 = gate1243.observe(allowedAt(eye));
		if (gate1243.probe == 3) gate1243 = gate1243.observe(allowedAt(this.location));
		if (gate1243.accept()) return;
		this.start();
		var effectGate218 = BloodGate.FireShield_FireShield_effect1.observe(isStarted());
		if (effectGate218.probe == 2) effectGate218 = effectGate218.observe(isRemoved());
		if (effectGate218.probe == 3) effectGate218 = effectGate218.observe(payAtStart);
		if (effectGate218.accept()) this.bPlayer.addCooldown(this);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean isWithinShield(final Location location) {
		return isWithinShield(location, null);
	}

	public static boolean isWithinShield(final Location location, final Player caster) {
		for (FireShield fireShield : getAbilities(FireShield.class)) {
			var gate1244 = BloodGate.FireShield_isWithinShield_gate1.observe(fireShield.player.equals(caster));
			if (gate1244.probe == 2) gate1244 = gate1244.observe(fireShield.covers(location));
			if (gate1244.accept()) {
				var gate1245 = BloodGate.FireShield_isWithinShield_gate2.observe(caster != null);
				if (gate1245.probe == 2) gate1245 = gate1245.observe(fireShield.lastInterception != getCurrentTick());
				if (gate1245.accept()) {
					fireShield.lastInterception = getCurrentTick();
					fireShield.playFirebendingParticles(location, 3, .1, .1, .1);
				}
				return true;
			}
		}
		return false;
	}

	private Location shieldCenter(Location eye) {
		Location center = eye.clone();
		Vector facing = this.shield ? null : eye.getDirection();
		double[] delta = new double[3];
		if (BloodRules.fury_center(this.shield, this.shieldRadius, facing == null ? 0 : facing.getX(),
				facing == null ? 0 : facing.getY(), facing == null ? 0 : facing.getZ(), delta)) {
			center.add(delta[0], delta[1], delta[2]);
		}
		return center;
	}

	private Location activeCenter() {
		var decision682 = BloodGate.FireShield_activeCenter_decision1.observe(isStarted());
		if (decision682.probe == 2) decision682 = decision682.observe(isRemoved());
		if (decision682.probe == 3) decision682 = decision682.observe(player == null);
		if (decision682.probe == 4) decision682 = decision682.observe(bPlayer == null);
		if (decision682.probe == 5) decision682 = decision682.observe(player.isOnline());
		if (decision682.probe == 6) decision682 = decision682.observe(player.isDead());
		if (decision682.probe == 7) decision682 = decision682.observe(player.getWorld() != castWorld);
		if (decision682.probe == 8) decision682 = decision682.observe(BloodRules.fire_shield_live(shield, shield && player.isSneaking(), getDuration(), getRunningTicks()));
		if (decision682.probe == 9) decision682 = decision682.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision682.accept()) return null;
		final Location eye = GeneralMethods.getBendingEye(player);
		var gate1246 = BloodGate.FireShield_activeCenter_gate1.observe(dryAt(eye));
		if (gate1246.probe == 2) gate1246 = gate1246.observe(allowedAt(eye));
		if (gate1246.accept()) return null;
		final Location center = shieldCenter(eye);
		return allowedAt(center) ? center : null;
	}

	private boolean covers(Location point) {
		final Location center = activeCenter();
		final double radius = getCollisionRadius();
		var decision683 = BloodGate.FireShield_covers_decision1.observe(point != null);
		if (decision683.probe == 2) decision683 = decision683.observe(center != null);
		if (decision683.probe == 3) decision683 = decision683.observe(center.getWorld() == point.getWorld());
		if (decision683.probe == 4) decision683 = decision683.observe(BloodRules.fury_covers(center.getX(), center.getY(), center.getZ(), point.getX(), point.getY(), point.getZ(), radius));
		if (decision683.probe == 5) decision683 = decision683.observe(allowedAt(point));
		return decision683.accept();
	}

	/** Native inter-ability collisions use the attack contact, not the combined ability radii. */
	public boolean intercepts(CoreAbility attack, Location contact) {
		var policy = BloodGate.FireShield_intercepts;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> covers(contact);
		        case 2 -> GeneralMethods.isRegionProtectedFromBuild(attack, contact);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean allowedAt(Location at) {
		var policy = BloodGate.FireShield_allowedAt;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> loaded(at);
		        case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, at);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean dryAt(Location at) {
		if (!loaded(at)) return false;
		final Block block = at.getBlock();
		return !block.isLiquid() && !(block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged());
	}

	@Override
	public void progress() {
		location = activeCenter();
		if (location == null) {
			this.remove();
			return;
		}

		boolean dome = this.shield;
		if (dome) {
			double[] shell = new double[1 + 9 * 18 * 3];
			int end = BloodRules.torch_dome(shieldRadius, increment, CIRCLE, shell);
			for (int k = 1; k < end; k += 3) {
				if (random.nextInt(4) != 0) continue;
				displayFlame(location.clone().add(shell[k], shell[k+1], shell[k+2]), 1, .1);
			}
			increment = (int) shell[0];
		} else {
			final Vector direction = this.location.getDirection();
			displayFlame(location, 3, .2);
			double[] rim = new double[18 * 6];
			int end = BloodRules.torch_disc(direction.getX(), direction.getY(), direction.getZ(), discRadius, CIRCLE, rim);
			for (int k = 0; k < end; k += 6) {
				Location point = location.clone().add(rim[k], rim[k+1], rim[k+2]).add(rim[k+3], rim[k+4], rim[k+5]);
				displayFlame(point, 2, .3);
			}
		}
		if (BloodRules.fury_heat(dome, ignite, shieldRadius, discRadius, getRunningTicks(), Math.PI, heat)) {
			igniteNearby(heat[0], dome ? shieldFireTicks : discFireTicks);
		}
		dryNearby(dome ? shieldRadius : discRadius);
	}

	@Override
	public void remove() {
		var effectGate219 = BloodGate.FireShield_remove_effect1.observe(isStarted());
		if (effectGate219.probe == 2) effectGate219 = effectGate219.observe(isRemoved());
		if (effectGate219.accept()) bPlayer.addCooldown(this);
		super.remove();
	}
	private void dryNearby(double radius) {
		final var world = location.getWorld();
		final int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
		int[] cells = new int[19 * 19 * 19];
		int[] limits = new int[4];
		int count = BloodRules.fury_dry(location.getX(), location.getY(), location.getZ(), x, y, z,
				world.getMinHeight(), world.getMaxHeight(), radius, cells, limits);
		int seen = 0;
		for (int k = 0; k < count; k++) {
			int code = cells[k];
			final Location cell = new Location(world, x + code / limits[1] - limits[3],
					y + code / limits[2] % limits[2] - limits[3], z + code % limits[2] - limits[3]);
			if (!loaded(cell)) continue;
			if (++seen > limits[0]) return;
			final Block block = cell.getBlock();
			final var type = block.getType();
			var gate1247 = BloodGate.FireShield_dryNearby_gate1.observe(isIce(type));
			if (gate1247.probe == 2) gate1247 = gate1247.observe(type != org.bukkit.Material.WET_SPONGE);
			if (gate1247.probe == 3) gate1247 = gate1247.observe(type != org.bukkit.Material.SNOW);
			if (gate1247.probe == 4) gate1247 = gate1247.observe(type != org.bukkit.Material.SNOW_BLOCK);
			if (gate1247.probe == 5) gate1247 = gate1247.observe(type != org.bukkit.Material.POWDER_SNOW);
			if (gate1247.accept()) continue;
			final Vector delta = cell.add(.5, .5, .5).toVector().subtract(location.toVector());
			if (loadedLine(location, delta)) dryContactedBlock(block, location, this);
		}
	}

	private static boolean loaded(Location at) {
		final var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private static boolean loadedLine(Location start, Vector delta) {
		double[] path = new double[64 * 3];
		int end, first = 0;
		do {
			end = BloodRules.embers_path(delta.getX(), delta.getY(), delta.getZ(), -1, .2, first, path);
			var gate1248 = BloodGate.FireShield_loadedLine_gate1.observe(first == 0);
			if (gate1248.probe == 2) gate1248 = gate1248.observe(end == 0);
			if (gate1248.accept()) return loaded(start.clone().add(delta));
			for (int k = 0; k < end; k += 3) {
				if (!loaded(start.clone().add(path[k], path[k + 1], path[k + 2]))) return false;
			}
			first += end / 3;
		} while (end == path.length);
		return true;
	}

	private void displayFlame(Location point, int count, double spread) {
		if (!allowedAt(point)) return;
		playFirebendingParticles(point, count, spread, spread, spread);
		emitFirebendingLight(point);
		if (random.nextInt(7) == 0) playFirebendingSound(point);
	}

	// Sweep three perpendicular circles with a pair of sparks each. Keep light and sound on the inner flames.
	private void displayHeatBoundary(double[] sparks) {
		for (int k = 2; k < sparks.length; k += 3)
			displaySpark(location.clone().add(sparks[k], sparks[k+1], sparks[k+2]));
	}

	private void displaySpark(Location point) {
		if (allowedAt(point)) playCuppedFlame(point);
	}

	private void igniteNearby(double radius, double seconds) {
		// Copy frame values before the first live effect can reenter this ability.
		double angle = heat[1];
		int budget = (int) heat[2];
		double corridor = heat[3], rayThreshold = heat[4];
		double[] sparks = new double[20];
		int burn = BloodRules.torch_boundary(radius, seconds, Math.cos(angle), Math.sin(angle), sparks);
		final double reach = sparks[0];
		displayHeatBoundary(sparks);
		int visited = 0;
		// Include tangencies at the search box faces. Only the exact sphere can ignite a body.
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, location, sparks[1])) {
			if (++visited > budget) break;
			if (!(entity instanceof LivingEntity living)) continue;
			final var body = living.getBoundingBox();
			var gate1249 = BloodGate.FireShield_igniteNearby_gate1.observe(ProjectileContact.overlapsSphere(location, reach, body));
			if (gate1249.probe == 2) gate1249 = gate1249.observe(canAffectTarget(this, living));
			if (gate1249.accept()) continue;
			final Vector line = body.getCenter().subtract(this.location.toVector());
			// Check a contact corridor, not just its center ray: edges can shield the target too.
			var liveBranch445 = BloodGate.FireShield_igniteNearby_branch1.observe(loadedLine(this.location, line));
			if (liveBranch445.probe == 2) liveBranch445 = liveBranch445.observe(AirMovementRoute.clear(this, this.location, line, corridor));
			if (liveBranch445.accept()) continue;
			var gate1250 = BloodGate.FireShield_igniteNearby_gate2.observe(line.lengthSquared() > rayThreshold);
			if (gate1250.probe == 2) gate1250 = gate1250.observe(this.location.getWorld().rayTraceBlocks(this.location, line.clone().normalize(), line.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null);
			if (gate1250.accept()) continue;
			FireDamageTimer.ignite(this, living, burn);
		}
	}
	@Override
	public String getName() {
		return "FireShield";
	}

	@Override
	public Location getLocation() {
		// Expose the live eye/aim position to collision broad-phase even before the next progress tick.
		return isStarted() && !isRemoved() && player != null && player.getWorld() == castWorld
				? shieldCenter(GeneralMethods.getBendingEye(player)) : this.location;
	}

	@Override
	public long getCooldown() {
		return this.shield ? this.shieldCooldown : this.discCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireShield.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireShield.isHarmlessAbility;
	}

	@Override
	public double getCollisionRadius() {
		return this.shield ? this.shieldRadius : this.discRadius;
	}

	public boolean isShield() {
		return this.shield;
	}

	public void setShield(final boolean shield) {
		this.shield = shield;
	}

	public boolean isIgnite() {
		return this.ignite;
	}

	public void setIgnite(final boolean ignite) {
		this.ignite = ignite;
	}

	public long getDuration() {
		return this.shield ? this.shieldDuration : this.discDuration;
	}

	public void setDiscDuration(final long duration) {
		this.discDuration = duration;
	}

	public void setShieldDuration(final long duration) {
		this.shieldDuration = duration;
	}

	public double getShieldRadius() {
		return this.shieldRadius;
	}

	public void setShieldRadius(final double shieldRadius) {
		this.shieldRadius = shieldRadius;
	}

	public double getDiscRadius() {
		return this.discRadius;
	}

	public void setDiscRadius(final double discRadius) {
		this.discRadius = discRadius;
	}

	public double getFireTicks(final boolean shield) {
		return shield ? this.shieldFireTicks : this.discFireTicks;
	}

	public void setFireTicks(final double fireTicks, final boolean shield) {
		if (shield) {
			this.shieldFireTicks = fireTicks;
		} else {
			this.discFireTicks = fireTicks;
		}
	}

	public void setDiscCooldown(final long cooldown) {
		this.discCooldown = cooldown;
	}

	public void setShieldCooldown(final long cooldown) {
		this.shieldCooldown = cooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
