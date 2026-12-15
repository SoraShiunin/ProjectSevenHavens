package com.projectsevenhavens.firebending;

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
	private static final int MAX_DRY_PROBES_PER_TICK = 128;
	private final Set<Block> drySeen = new HashSet<>();
	private Vector streamSneakDirection;

	@Attribute("Shield" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long shieldCooldown;
	@Attribute("Shield" + Attribute.RANGE) @DayNightFactor
	private double shieldRange;
	@Attribute("Shield" + Attribute.DAMAGE) @DayNightFactor
	private double shieldDamage;
	private int shieldParticles;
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
		if (fireManipulationType != FireManipulationType.SHIFT || !ownsCast()
				|| getAbilities(FireManipulation.class).size() >= 128 || hasAbility(player, FireManipulation.class) || !bPlayer.canBend(this) || !ownsCast()) return;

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
			this.formTicks = FieryCalm.chargeTicks(this, getConfig().getInt("Abilities.Fire.FireManipulation.Shield.FormTicks", 30), 1, 1200);
			this.minimumDamageTicks = Math.clamp(getConfig().getInt("Abilities.Fire.FireManipulation.Shield.MinimumDamageTicks", 20), 20, 1200);
		}
	}

	private boolean ownsCast() {
		return !isRemoved() && player != null && bPlayer != null && castWorld != null
				&& player.isOnline() && !player.isDead() && player.getWorld() == castWorld
				&& player.getInventory().getHeldItemSlot() == castSlot
				&& getName().equalsIgnoreCase(bPlayer.getAbilities().get(castSlot + 1));
	}

	private boolean continueCast() {
		if (!isStarted() || isRemoved()) return false;
		if (ownsCast() && bPlayer.canBend(this) && ownsCast()) return true;
		if (!isRemoved()) remove();
		return false;
	}

	public void click() {
		if (!continueCast()) return;
		if (!committed || firing || charging || points.isEmpty() || getRunningTicks() <= formTicks) return;
		Location aim = aimedPoint(Math.clamp(shieldRange, 1, 8) * 2);
		if (aim == null) return;
		charging = true;
		focalPoint = aim;
		origin = player.getLocation();
	}

	@Override
	public void progress() {
		if (!continueCast()) return;
		if (getRunningTicks() > 1200) {
			remove();
			return;
		}
		drySeen.clear();
		if (firing) {
			progressStream();
		} else if (!player.isSneaking()) {
			remove();
		} else if (charging) {
			gather();
		} else {
			drawShield();
		}
	}

	private Location aimedPoint(double range) {
		Location eye = GeneralMethods.getBendingEye(player);
		Location previous = eye;
		Vector direction = eye.getDirection();
		for (double distance = .25; distance <= range; distance += .25) {
			Location next = eye.clone().add(direction.clone().multiply(distance));
			if (!clear(previous, next, .05)) break;
			previous = next;
		}
		return previous.distanceSquared(eye) >= .25 ? previous : null;
	}

	private void drawShield() {
		long now = getRunningTicks();
		if (now * 50L > maxDuration) {
			remove();
			return;
		}
		Location eye = player.getEyeLocation();
		points.entrySet().removeIf(entry -> now - entry.getValue() > 30
				|| !entry.getKey().getWorld().equals(eye.getWorld()) || entry.getKey().distanceSquared(eye) > 400
				|| GeneralMethods.isRegionProtectedFromBuild(this, entry.getKey()));
		Location aim = aimedPoint(Math.clamp(shieldRange, 1, 8));
		if (aim != null) {
			if (!committed && !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
				remove();
				return;
			}
			committed = true;
			if (!ownsCast()) {
				if (!isRemoved()) remove();
				return;
			}
			// A repeated aim renews the newest point and its place in the ribbon.
			if (!points.isEmpty() && points.lastEntry().getKey().distanceSquared(aim) < 1E-12) points.pollLastEntry();
			if (points.size() >= 30 && !points.containsKey(aim)) points.remove(points.keySet().iterator().next());
			points.put(aim, now);
		}
		for (Location point : points.keySet()) {
			if (reactAt(point)) { remove(); return; }
			render(point, 12, .25);
			affect(point, point, .5, 1.2, shieldDamage);
			if (isRemoved()) return;
		}
	}

	private void gather() {
		if (!focalPoint.getWorld().equals(player.getWorld()) || !FireBlast.hasLoadedPath(focalPoint, focalPoint)
				|| GeneralMethods.isRegionProtectedFromBuild(this, focalPoint)
				|| !GeneralMethods.projectileClear(castWorld, focalPoint.toVector(), .08)) { remove(); return; }
		boolean gathered = true;
		Map<Location, Long> moved = new LinkedHashMap<>();
		for (var entry : points.entrySet()) {
			Location point = entry.getKey();
			Location next = point.clone().add(focalPoint.toVector().subtract(point.toVector())
					.multiply(Math.clamp(streamSpeed / 5, .01, .8)));
			// Each strand can take a different route. Include the final snap to the common focus.
			boolean arrived = next.distanceSquared(focalPoint) <= 1;
			Location end = arrived ? focalPoint : next;
			if (!AirMovementRoute.clear(this, point, end.toVector().subtract(point.toVector()), .08)
					|| !clear(point, end, .08)) continue;
			if (isRemoved()) return;
			moved.put(next, entry.getValue());
			render(next, Math.clamp(shieldParticles, 1, 16), .25);
			gathered &= arrived;
		}
		points.clear();
		if (moved.isEmpty()) {
			remove();
		} else if (gathered) {
			shotPoint = focalPoint.clone();
			firing = true;
		} else {
			points.putAll(moved);
		}
	}

	@Override
	public void handleCollision(Collision collision) {
		if (!collision.isRemovingFirst()) return;
		if (charging && !firing && collision.getLocationFirst() != null) {
			points.remove(collision.getLocationFirst());
			if (!points.isEmpty()) return;
		}
		super.handleCollision(collision);
	}

	public boolean isPreparing() {
		return !isRemoved() && !firing;
	}

	public void slotChanged(int newSlot) {
		if (!isRemoved() && newSlot != castSlot) remove();
	}

	public void release() {
		if (isRemoved()) return;
		if (!firing || player.getWorld() != castWorld) {
			remove();
		} else if (streamSneaking) {
			streamSneaking = false;
			streamReleasedTick = getRunningTicks();
			streamSneakDirection = GeneralMethods.getBendingEye(player).getDirection();
		}
	}

	private void progressStream() {
		if (streamSneaking && !player.isSneaking()) release();
		if (isRemoved()) return;
		if (!streamSneaking && getRunningTicks() - streamReleasedTick > 20
				|| !shotPoint.getWorld().equals(player.getWorld())) {
			remove();
			return;
		}
		Vector direction = streamSneaking ? GeneralMethods.getBendingEye(player).getDirection() : streamSneakDirection;
		double speed = Math.clamp(streamSpeed, .05, 4);
		int steps = Math.max(1, (int) Math.ceil(speed / .25));
		Vector step = direction.clone().multiply(speed / steps);
		Location from = shotPoint;
		for (int i = 0; i < steps; i++) {
			Location next = shotPoint.clone().add(step);
			if (next.distanceSquared(origin) > streamRange * streamRange || !clear(shotPoint, next, .1)
					|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, next) || FireShield.isWithinShield(next, player)) {
				remove();
				return;
			}
			if (reactAt(next, direction)) { remove(); return; }
			shotPoint = next;
		}
		render(shotPoint, Math.clamp(streamParticles, 1, 100), .5);
		affect(from, shotPoint, 1, 2, streamDamage);
	}

	private void render(Location point, int count, double spread) {
		playFirebendingParticles(point, count, spread, spread, spread);
		emitFirebendingLight(point);
		if (getRunningTicks() % 8 == 0) playFirebendingSound(point);
	}

	private void affect(Location from, Location point, double halfExtent, double dryingRadius, double damage) {
		if (getRunningTicks() >= minimumDamageTicks && hits.size() < 256) {
			int checked = 0;
			for (Entity entity : ProjectileContact.between(this, from, point, halfExtent)) {
				if (++checked > 64 || hits.size() >= 256) break;
				if (!(entity instanceof LivingEntity living) || !canAffectTarget(this, living)
						|| getRunningTicks() - hits.getOrDefault(living.getUniqueId(), -10L) < 10) continue;
				Location center = living.getLocation().add(0, living.getHeight() / 2, 0);
				if (!clear(point, center, .05) || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center) || FireShield.isWithinShield(center, player)) continue;
				if (reactAt(center)) { remove(); return; }
				double healthBefore = living.getHealth() + living.getAbsorptionAmount();
				DamageHandler.damageEntity(living, damage, this);
				if (!ownsCast()) {
					if (!isRemoved()) remove();
					return;
				}
				if (living.getHealth() + living.getAbsorptionAmount() < healthBefore) hits.put(living.getUniqueId(), getRunningTicks());
			}
		}
		dryNearby(point, dryingRadius);
	}

	private void dryNearby(Location point, double radius) {
		var world = point.getWorld();
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
			int x = point.getBlockX() + dx, z = point.getBlockZ() + dz;
			if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
			for (int dy = -2; dy <= 2; dy++) {
				if (drySeen.size() >= MAX_DRY_PROBES_PER_TICK) return;
				int y = point.getBlockY() + dy;
				if (y < world.getMinHeight() || y >= world.getMaxHeight()
						|| point.distanceSquared(new Location(world, x + .5, y + .5, z + .5)) > radius * radius) continue;
				Block block = world.getBlockAt(x, y, z);
				if (drySeen.add(block) && block.getType() != org.bukkit.Material.POWDER_SNOW) dryContactedBlock(block, point, this);
			}
		}
	}

	private boolean clear(Location from, Location to, double width) {
		if (!from.getWorld().equals(to.getWorld()) || GeneralMethods.isRegionProtectedFromBuild(this, to)) return false;
		Vector delta = to.toVector().subtract(from.toVector());
		var world = from.getWorld();
		int steps = (int) Math.ceil(delta.length() / .2);
		for (int step = 1; step <= steps; step++) {
			Vector sample = from.toVector().add(delta.clone().multiply(step / (double) steps));
			if (!GeneralMethods.projectileClear(world, sample, width)) return false;
		}
		return true;
	}
	@Override
	public void remove() {
		if (committed && !isRemoved()) bPlayer.addCooldown(this, charging || firing ? Math.max(streamCooldown, shieldCooldown) : shieldCooldown);
		super.remove();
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
	public long getCooldown() {
		return 0;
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
		return 0.4;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return firing ? ElementalPart.FIRE_SHOT : ElementalPart.FLAME;
    }
}
