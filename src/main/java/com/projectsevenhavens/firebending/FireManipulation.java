package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.World;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;

public class FireManipulation extends FireAbility {

	public enum FireManipulationType {
		SHIFT, CLICK;
	}

	// Configurable variables.
	@Attribute("Stream" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long streamCooldown;
	@Attribute("Stream" + Attribute.RANGE) @DayNightFactor
	private double streamRange;
	@Attribute("Stream" + Attribute.DAMAGE) @DayNightFactor
	private double streamDamage;
	@Attribute("Stream" + Attribute.SPEED) @DayNightFactor
	private double streamSpeed;
	private int streamParticles;
	private boolean streamSneaking = true;
	private long streamReleasedTick;
	private static final int MAX_DRY_PROBES_PER_TICK = BloodTuning.Constant_FireManipulation_MAX_DRY_PROBES_PER_TICK;
	private final Set<Block> drySeen = new HashSet<>();
	private Vector streamSneakDirection;

	@Attribute("Shield" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long shieldCooldown;
	@Attribute("Shield" + Attribute.RANGE) @DayNightFactor
	private double shieldRange;
	@Attribute("Shield" + Attribute.DAMAGE) @DayNightFactor
	private double shieldDamage;
	private int shieldParticles;
	private final int[] shieldPlan = new int[3]; // spark count, hit cap and initial contact tick
	@Attribute("Shield" + Attribute.DURATION) @DayNightFactor
	private long maxDuration;
    private int formTicks;
    private int minimumDamageTicks;

	// Instance related variables.
	private FireManipulationType fireManipulationType;
	private final World castWorld;
	private final int castSlot;

	private boolean firing;
	private boolean charging;
	private final LinkedHashMap<Location, Long> points = new LinkedHashMap<>();
	private final Map<UUID, Long> hits = new HashMap<>();
	private boolean committed;
	private Location shotPoint;
	private Location origin;
	private Location focalPoint;

	public FireManipulation(final Player player, final FireManipulationType fireManipulationType) {
		super(player);
		this.castWorld = this.player == null ? null : this.player.getWorld();
		this.castSlot = this.player == null ? -1 : this.player.getInventory().getHeldItemSlot();
		var decision680 = BloodGate.FireManipulation_FireManipulation_decision1.observe(fireManipulationType != FireManipulationType.SHIFT);
		if (decision680.probe == 2) decision680 = decision680.observe(ownsCast());
		if (decision680.probe == 3) decision680 = decision680.observe(BloodRules.flamefront_open(false, getAbilities(FireManipulation.class).size()));
		if (decision680.probe == 4) decision680 = decision680.observe(hasAbility(player, FireManipulation.class));
		if (decision680.probe == 5) decision680 = decision680.observe(bPlayer.canBend(this));
		if (decision680.probe == 6) decision680 = decision680.observe(ownsCast());
		if (decision680.accept()) return;

		this.fireManipulationType = fireManipulationType;
		this.setFields();
		this.start(false);
		continueCast();
	}

	public void setFields() {
		if (this.fireManipulationType == FireManipulationType.SHIFT) {
			this.streamCooldown = getConfig().getLong("Abilities.Fire.FireManipulation.Stream.Cooldown");
			this.streamRange = getConfig().getDouble("Abilities.Fire.FireManipulation.Stream.Range");
			this.streamDamage = getConfig().getDouble("Abilities.Fire.FireManipulation.Stream.Damage");
			this.streamSpeed = getConfig().getDouble("Abilities.Fire.FireManipulation.Stream.Speed");
			this.streamParticles = getConfig().getInt("Abilities.Fire.FireManipulation.Stream.Particles");

			this.shieldCooldown = getConfig().getLong("Abilities.Fire.FireManipulation.Shield.Cooldown");
			this.shieldRange = getConfig().getDouble("Abilities.Fire.FireManipulation.Shield.Range");
			this.shieldDamage = getConfig().getDouble("Abilities.Fire.FireManipulation.Shield.Damage");
			this.shieldParticles = getConfig().getInt("Abilities.Fire.FireManipulation.Shield.Particles");
			this.maxDuration = getConfig().getLong("Abilities.Fire.FireManipulation.Shield.MaxDuration");
			this.formTicks = FieryCalm.chargeTicks(this, getConfig().getInt("Abilities.Fire.FireManipulation.Shield.FormTicks", BloodTuning.Read_Fire_FireManipulation_Shield_FormTicks), 1, 1200);
			this.minimumDamageTicks = BloodRules.flamefront_settings(shieldParticles,
					getConfig().getInt("Abilities.Fire.FireManipulation.Shield.MinimumDamageTicks", BloodTuning.Read_Fire_FireManipulation_Shield_MinimumDamageTicks), shieldPlan);
			this.shieldParticles = shieldPlan[0];
		}
	}

	private boolean ownsCast() {
		var policy = BloodGate.FireManipulation_ownsCast;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> player != null;
		        case 3 -> bPlayer != null;
		        case 4 -> castWorld != null;
		        case 5 -> player.isOnline();
		        case 6 -> player.isDead();
		        case 7 -> player.getWorld() == castWorld;
		        case 8 -> player.getInventory().getHeldItemSlot() == castSlot;
		        case 9 -> getName().equalsIgnoreCase(bPlayer.getAbilities().get(castSlot + 1));
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean continueCast() {
		var gate1234 = BloodGate.FireManipulation_continueCast_gate1.observe(isStarted());
		if (gate1234.probe == 2) gate1234 = gate1234.observe(isRemoved());
		if (gate1234.accept()) return false;
		var gate1235 = BloodGate.FireManipulation_continueCast_gate2.observe(ownsCast());
		if (gate1235.probe == 2) gate1235 = gate1235.observe(bPlayer.canBend(this));
		if (gate1235.probe == 3) gate1235 = gate1235.observe(ownsCast());
		if (gate1235.accept()) return true;
		if (!isRemoved()) remove();
		return false;
	}

	public void click() {
		if (!continueCast()) return;
		double reach = BloodRules.torch_aim(committed, firing, charging, points.size(), getRunningTicks(), formTicks, shieldRange);
		if (reach < 0) return;
		Location aim = aimedPoint(reach);
		if (aim == null) return;
		charging = true;
		focalPoint = aim;
		origin = player.getLocation();
	}

	@Override
	public void progress() {
		if (!continueCast()) return;
		int phase = BloodRules.fire_manipulation(getRunningTicks(), firing, charging, !firing && player.isSneaking());
		if (phase == 0) { remove(); return; }
		drySeen.clear();
		switch (phase) {
			case 1 -> drawShield();
			case 2 -> gather();
			case 3 -> progressStream();
			default -> remove();
		}
	}

	private Location aimedPoint(double range) {
		Location eye = GeneralMethods.getBendingEye(player);
		Location previous = eye;
		Vector direction = eye.getDirection();
		double[] ray = new double[64 * 3];
		int end = BloodRules.embers_path(direction.getX(), direction.getY(), direction.getZ(), range, .25, 0, ray);
		for (int k = 0; k < end; k += 3) {
			Location next = eye.clone().add(ray[k], ray[k + 1], ray[k + 2]);
			if (!clear(previous, next, .05)) break;
			previous = next;
		}
		return BloodRules.flamefront_aim(previous.distanceSquared(eye)) ? previous : null;
	}

	private void drawShield() {
		long now = getRunningTicks();
		double reach = BloodRules.torch_drawing(now, maxDuration, shieldRange);
		if (reach < 0) {
			remove();
			return;
		}
		Location eye = player.getEyeLocation();
		if (!points.isEmpty()) {
			long[] born = new long[points.size()];
			double[] distances = new double[points.size()];
			int i = 0;
			for (var entry : points.entrySet()) {
				Location point = entry.getKey();
				born[i] = entry.getValue();
				distances[i++] = point.getWorld().equals(eye.getWorld()) ? point.distanceSquared(eye) : Double.POSITIVE_INFINITY;
			}
			BloodRules.torch_strands(now, born, distances);
			i = 0;
			for (var it = points.keySet().iterator(); it.hasNext();) {
				Location point = it.next();
				var liveBranch442 = BloodGate.FireManipulation_drawShield_branch1.observe(distances[i++] < 0);
				if (liveBranch442.probe == 2) liveBranch442 = liveBranch442.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
				if (liveBranch442.accept()) it.remove();
			}
		}
		Location aim = aimedPoint(reach);
		double[] profile = new double[4];
		int draw = BloodRules.flamefront_point(aim != null, committed, profile);
		if (draw != 0) {
			var gate1236 = BloodGate.FireManipulation_drawShield_gate1.observe(draw == 1);
			if (gate1236.probe == 2) gate1236 = gate1236.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
			if (gate1236.accept()) {
				remove();
				return;
			}
			committed = true;
			if (!ownsCast()) {
				if (!isRemoved()) remove();
				return;
			}
			// A repeated aim renews the newest point and its place in the ribbon.
			int renew = BloodRules.torch_renew(points.size(), points.isEmpty() ? 0 : points.lastEntry().getKey().distanceSquared(aim),
					points.containsKey(aim));
			if (renew == 1) points.pollLastEntry();
			if (renew == 2) points.pollFirstEntry();
			points.put(aim, now);
		}
		for (Location point : points.keySet()) {
			if (reactAt(point)) { remove(); return; }
			render(point, (int) profile[0], profile[1]);
			affect(point, point, profile[2], profile[3], shieldDamage);
			if (isRemoved()) return;
		}
	}

	private void gather() {
		var gate1237 = BloodGate.FireManipulation_gather_gate1.observe(focalPoint.getWorld().equals(player.getWorld()));
		if (gate1237.probe == 2) gate1237 = gate1237.observe(FireBlast.hasLoadedPath(focalPoint, focalPoint));
		if (gate1237.probe == 3) gate1237 = gate1237.observe(GeneralMethods.isRegionProtectedFromBuild(this, focalPoint));
		if (gate1237.probe == 4) gate1237 = gate1237.observe(GeneralMethods.projectileClear(castWorld, focalPoint.toVector(), .08));
		if (gate1237.accept()) { remove(); return; }
		int pending = 0;
		double[] strand = new double[3];
		Map<Location, Long> moved = new LinkedHashMap<>();
		for (var entry : points.entrySet()) {
			Location point = entry.getKey();
			boolean arrived = BloodRules.embers_gather(point.getX(), point.getY(), point.getZ(),
					focalPoint.getX(), focalPoint.getY(), focalPoint.getZ(), streamSpeed, strand);
			Location next = point.clone();
			next.setX(strand[0]);
			next.setY(strand[1]);
			next.setZ(strand[2]);
			Location end = arrived ? focalPoint : next;
			var gate1238 = BloodGate.FireManipulation_gather_gate2.observe(AirMovementRoute.clear(this, point, end.toVector().subtract(point.toVector()), .08));
			if (gate1238.probe == 2) gate1238 = gate1238.observe(clear(point, end, .08));
			if (gate1238.accept()) continue;
			if (isRemoved()) return;
			moved.put(next, entry.getValue());
			render(next, shieldParticles, .25);
			if (!arrived) ++pending;
		}
		points.clear();
		int transition = BloodRules.flamefront_gather(moved.size(), pending);
		if (transition < 0) {
			remove();
		} else if (transition > 0) {
			shotPoint = focalPoint.clone();
			firing = true;
		} else {
			points.putAll(moved);
		}
	}

	@Override
	public void handleCollision(Collision collision) {
		if (!collision.isRemovingFirst()) return;
		Location hit = charging && !firing ? collision.getLocationFirst() : null;
		int contact = BloodRules.flamefront_collision(charging, firing, hit != null, hit != null && points.containsKey(hit), points.size());
		if (contact != 0) points.remove(hit);
		if (contact == 2) return;
		super.handleCollision(collision);
	}

	public boolean isPreparing() {
		var policy = BloodGate.FireManipulation_isPreparing;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> firing;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public void slotChanged(int newSlot) {
		var effectGate215 = BloodGate.FireManipulation_slotChanged_effect1.observe(isRemoved());
		if (effectGate215.probe == 2) effectGate215 = effectGate215.observe(newSlot != castSlot);
		if (effectGate215.accept()) remove();
	}

	public void release() {
		if (isRemoved()) return;
		long[] clock = new long[1];
		int transition = BloodRules.torch_release(firing, firing && player.getWorld() == castWorld, streamSneaking,
				getRunningTicks(), clock);
		if (transition < 0) {
			remove();
		} else if (transition == 1) {
			streamSneaking = false;
			streamReleasedTick = clock[0];
			streamSneakDirection = GeneralMethods.getBendingEye(player).getDirection();
		}
	}

	private void progressStream() {
		var effectGate216 = BloodGate.FireManipulation_progressStream_effect1.observe(streamSneaking);
		if (effectGate216.probe == 2) effectGate216 = effectGate216.observe(player.isSneaking());
		if (effectGate216.accept()) release();
		if (isRemoved()) return;
		double[] plan = new double[6];
		int steps = BloodRules.flamefront_stream(streamSneaking, streamReleasedTick, getRunningTicks(), streamSpeed, streamParticles, plan);
		var gate1239 = BloodGate.FireManipulation_progressStream_gate1.observe(steps == 0);
		if (gate1239.probe == 2) gate1239 = gate1239.observe(shotPoint.getWorld().equals(player.getWorld()));
		if (gate1239.accept()) {
			remove();
			return;
		}
		Vector direction = streamSneaking ? GeneralMethods.getBendingEye(player).getDirection() : streamSneakDirection;
		double[] cursor = {direction.getX(), direction.getY(), direction.getZ(), plan[1], steps, 0, 0, 0, 1};
		Location from = shotPoint;
		while (true) {
			int action = BloodRules.torch_stream(shotPoint.getX(), shotPoint.getY(), shotPoint.getZ(),
					origin.getX(), origin.getY(), origin.getZ(), streamRange, cursor);
			if (action == 0) break;
			Location next = shotPoint.clone();
			next.setX(cursor[5]);
			next.setY(cursor[6]);
			next.setZ(cursor[7]);
			var gate1240 = BloodGate.FireManipulation_progressStream_gate2.observe(action < 0);
			if (gate1240.probe == 2) gate1240 = gate1240.observe(clear(shotPoint, next, plan[2]));
			if (gate1240.probe == 3) gate1240 = gate1240.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, next));
			if (gate1240.probe == 4) gate1240 = gate1240.observe(FireShield.isWithinShield(next, player));
			if (gate1240.accept()) {
				remove();
				return;
			}
			if (reactAt(next, direction)) { remove(); return; }
			shotPoint = next;
		}
		render(shotPoint, (int) plan[0], plan[3]);
		affect(from, shotPoint, plan[4], plan[5], streamDamage);
	}

	private void render(Location point, int count, double spread) {
		playFirebendingParticles(point, count, spread, spread, spread);
		emitFirebendingLight(point);
		if (BloodRules.flamefront_sound(getRunningTicks())) playFirebendingSound(point);
	}

	private void affect(Location from, Location point, double halfExtent, double dryingRadius, double damage) {
		int budget = BloodRules.flamefront_window(getRunningTicks(), minimumDamageTicks, hits.size(), shieldPlan[1]);
		if (budget > 0) {
			for (Entity entity : ProjectileContact.between(this, from, point, halfExtent)) {
				var liveBranch443 = BloodGate.FireManipulation_affect_branch1.observe(budget-- == 0);
				if (liveBranch443.probe == 2) liveBranch443 = liveBranch443.observe(hits.size() >= shieldPlan[1]);
				if (liveBranch443.accept()) break;
				if (!(entity instanceof LivingEntity living)) continue;
				var liveBranch444 = BloodGate.FireManipulation_affect_branch2.observe(canAffectTarget(this, living));
				if (liveBranch444.probe == 2) liveBranch444 = liveBranch444.observe(BloodRules.flamefront_contact(getRunningTicks(), hits.getOrDefault(living.getUniqueId(), (long) shieldPlan[2])));
				if (liveBranch444.accept()) continue;
				Location center = living.getLocation().add(0, living.getHeight() / 2, 0);
				var gate1241 = BloodGate.FireManipulation_affect_gate1.observe(clear(point, center, .05));
				if (gate1241.probe == 2) gate1241 = gate1241.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center));
				if (gate1241.probe == 3) gate1241 = gate1241.observe(FireShield.isWithinShield(center, player));
				if (gate1241.accept()) continue;
				if (reactAt(center)) { remove(); return; }
				double healthBefore = living.getHealth() + living.getAbsorptionAmount();
				boolean confirmed = DamageHandler.damageEntityConfirmed(living, damage, this);
				boolean valid = ownsCast();
				int result = BloodRules.flamefront_result(valid, !valid && isRemoved(), healthBefore,
						valid && confirmed ? living.getHealth() + living.getAbsorptionAmount() : healthBefore);
				if (result < 0) {
					if (result == -2) remove();
					return;
				}
				if (result > 0) hits.put(living.getUniqueId(), getRunningTicks());
			}
		}
		dryNearby(point, dryingRadius);
	}

	private void dryNearby(Location point, double radius) {
		var world = point.getWorld();
		if (drySeen.size() >= MAX_DRY_PROBES_PER_TICK) return;
		int[] cells = new int[125 * 3];
		int end = BloodRules.embers_dry(point.getX(), point.getY(), point.getZ(),
				point.getBlockX(), point.getBlockY(), point.getBlockZ(), world.getMinHeight(), world.getMaxHeight(), radius, cells);
		for (int k = 0; k < end && drySeen.size() < MAX_DRY_PROBES_PER_TICK; k += 3) {
			int x = cells[k], z = cells[k + 2];
			if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
			Block block = world.getBlockAt(x, cells[k + 1], z);
			if (drySeen.add(block)) dryContactedBlock(block, point, this);
		}
	}

	private boolean clear(Location from, Location to, double width) {
		var gate1242 = BloodGate.FireManipulation_clear_gate1.observe(from.getWorld().equals(to.getWorld()));
		if (gate1242.probe == 2) gate1242 = gate1242.observe(GeneralMethods.isRegionProtectedFromBuild(this, to));
		if (gate1242.accept()) return false;
		Vector delta = to.toVector().subtract(from.toVector());
		var world = from.getWorld();
		double[] path = new double[32 * 3];
		int end, first = 0;
		do {
			end = BloodRules.embers_path(delta.getX(), delta.getY(), delta.getZ(), -1, .2, first, path);
			for (int k = 0; k < end; k += 3) {
				Vector sample = from.toVector().add(new Vector(path[k], path[k + 1], path[k + 2]));
				if (!GeneralMethods.projectileClear(world, sample, width)) return false;
			}
			first += end / 3;
		} while (end == path.length);
		return true;
	}
	@Override
	public void remove() {
		var effectGate217 = BloodGate.FireManipulation_remove_effect1.observe(committed);
		if (effectGate217.probe == 2) effectGate217 = effectGate217.observe(isRemoved());
		if (effectGate217.accept()) bPlayer.addCooldown(this, BloodRules.torch_recovery(charging, firing, shieldCooldown, streamCooldown));
		super.remove();
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireManipulation.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireManipulation.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.FireManipulation.getCooldown;
	}

	@Override
	public String getName() {
		return "FireManipulation";
	}

	@Override
	public Location getLocation() {
		return shotPoint != null ? shotPoint : focalPoint != null ? focalPoint : player == null ? null : player.getEyeLocation();
	}

	@Override
	public List<Location> getLocations() {
		final List<Location> locations = new ArrayList<>();
		if (this.points != null) {
			locations.addAll(this.points.keySet());
            if (shotPoint != null) locations.add(shotPoint);
		}
		return locations;
	}

	public FireManipulationType getFireManipulationType() {
		return this.fireManipulationType;
	}

	@Override
	public double getCollisionRadius() {
		return com.projectsevenhavens.util.BloodCatalog.FireManipulation.getCollisionRadius;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return firing ? ElementalPart.FIRE_SHOT : ElementalPart.FLAME;
    }
}
