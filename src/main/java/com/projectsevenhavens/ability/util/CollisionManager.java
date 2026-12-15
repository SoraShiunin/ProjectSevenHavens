package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.Torrent;

/**
 * A CollisionManager is used to monitor possible collisions between all
 * CoreAbilities. Use {@link #addCollision(Collision)} to begin monitoring for
 * collision between two abilities, as shown in {@link CollisionInitializer}.
 * <p>
 * Addon developers should use:<br>
 * ProjectSevenHavens.getCollisionInitializer().addCollision(myCoreAbility)
 * ProjectSevenHavens.getCollisionInitializer().addSmallAbility(myCoreAbility)
 * <p>
 * For a CoreAbility to collide properly, the {@link CoreAbility#isCollidable}
 * , {@link CoreAbility#getCollisionRadius},
 * {@link CoreAbility#getLocations}, and {@link CoreAbility#handleCollision}
 * should be overridden if necessary.
 * <p>
 * During a Collision the {@link AbilityCollisionEvent} is called, then if not
 * cancelled, abilityFirst.handleCollision, and finally
 * abilitySecond.handleCollision.
 */
public class CollisionManager {

	/*
	 * A surviving instance, such as a shield, may intercept multiple attacks in one tick.
	 */
	private boolean removeMultipleInstances;

	/*
	 * The amount of ticks in between checking for collisions. Higher values
	 * reduce lag but are less accurate in detection.
	 */
	private long detectionDelay;

	/*
	 * Used for efficiency. The distance that we can guarantee that two
	 * abilities will not collide so that we can stop comparing locations early.
	 * For example, two Torrents that are thousands of blocks apart should not
	 * be fully checked.
	 */
	private double certainNoCollisionDistance;

	private ArrayList<Collision> collisions;
	private final Set<Collision> defaults = Collections.newSetFromMap(new IdentityHashMap<>());
	private final CollisionEffects effects = new CollisionEffects();
	private BukkitRunnable detectionRunnable;

	public CollisionManager() {
		this.removeMultipleInstances = true;
		this.detectionDelay = 1;
		this.certainNoCollisionDistance = 100;
		this.collisions = new ArrayList<>();
	}

	private record Contact(Collision rule, CoreAbility first, CoreAbility second, Player caster, Player opponent,
			Location left, Location right, double distanceSquared) {
		Collision eventView() {
			return new Collision(first, second, rule.isRemovingFirst(), rule.isRemovingSecond(), left.clone(), right.clone());
		}
	}

	// Burst children can number in the hundreds. Index only busy projectile families.
	// Two radii of at most eight can overlap only within adjacent 16-block cells.
	private record Cell(org.bukkit.World world, int x, int y, int z) {}
	private static final class Nearby {
		private final Map<Cell, BitSet> cells = new HashMap<>();
		private final BitSet oversized = new BitSet();

		Nearby(List<CoreAbility> group, Collision rule, Map<CoreAbility, List<Location>> locations) {
			for (int i = 0; i < group.size(); i++) {
				CoreAbility shot = group.get(i);
				if (!live(shot)) continue;
				if (shot.getCollisionRadius() > 8) {
					oversized.set(i);
					continue;
				}
				for (Location point : points(shot, rule, locations)) {
					if (!loaded(point, shot.getPlayer())) continue;
					Cell key = new Cell(point.getWorld(), point.getBlockX() >> 4, point.getBlockY() >> 4, point.getBlockZ() >> 4);
					cells.computeIfAbsent(key, ignored -> new BitSet()).set(i);
				}
			}
		}

		BitSet candidates(CoreAbility shot, Collision rule, Map<CoreAbility, List<Location>> locations) {
			if (shot.getCollisionRadius() > 8) return null;
			BitSet result = (BitSet) oversized.clone();
			for (Location point : points(shot, rule, locations)) {
				if (!loaded(point, shot.getPlayer())) continue;
				int cx = point.getBlockX() >> 4, cy = point.getBlockY() >> 4, cz = point.getBlockZ() >> 4;
				for (int x = cx - 1; x <= cx + 1; x++) for (int y = cy - 1; y <= cy + 1; y++) {
					for (int z = cz - 1; z <= cz + 1; z++) {
						BitSet bucket = cells.get(new Cell(point.getWorld(), x, y, z));
						if (bucket != null) result.or(bucket);
					}
				}
			}
			return result;
		}
	}

	private void detectCollisions() {
		effects.beginSweep();
		// Only passives or a single cast are common between fights. Avoid building
		// all the class buckets on those ticks. Keep passives in real sweeps.
		int activeCount = 0;
		java.util.UUID owner = null;
		boolean multipleOwners = false;
		for (CoreAbility ability : CoreAbility.getAbilitiesByInstances()) {
			if (ability.isRemoved()) continue;
			if (!(ability instanceof PassiveAbility)) activeCount++;
			// The pair loop excludes casts from the same player. Include passive owners
			// in this check so they can still participate in a real multiplayer sweep.
			if (!multipleOwners) {
				Player caster = ability.getPlayer();
				if (caster != null) {
					if (owner == null) owner = caster.getUniqueId();
					else multipleOwners = !owner.equals(caster.getUniqueId());
				}
			}
			if (activeCount >= 2 && multipleOwners) break;
		}
		if (activeCount < 2 || !multipleOwners) return;
		// Freeze membership for the tick. Addons may register new pairs, start casts or reload in an event.
		Map<Class<?>, List<CoreAbility>> active = new HashMap<>();
		for (CoreAbility ability : CoreAbility.getAbilitiesByInstances()) {
			if (!ability.isRemoved()) {
				active.computeIfAbsent(ability.getClass(), ignored -> new ArrayList<>()).add(ability);
			}
		}
		Map<CoreAbility, List<Location>> locations = new IdentityHashMap<>();
		Map<List<CoreAbility>, Nearby> spatial = new IdentityHashMap<>();
		List<Contact> contacts = new ArrayList<>();
		Set<CoreAbility> used = Collections.newSetFromMap(new IdentityHashMap<>());
		List<Collision> rules = new ArrayList<>(collisions);
		rules.removeIf(rule -> rule == null || rule.getAbilityFirst() == null || rule.getAbilitySecond() == null
				|| !active.containsKey(rule.getAbilityFirst().getClass()) || !active.containsKey(rule.getAbilitySecond().getClass()));
		rules.sort(Comparator.comparing(Collision::isProjectilePair));
		for (Collision rule : rules) {
			List<CoreAbility> first = active.get(rule.getAbilityFirst().getClass());
			List<CoreAbility> second = active.get(rule.getAbilitySecond().getClass());
			if (first == null || second == null) continue;
			Nearby nearby = rule.isProjectilePair() && second.size() >= 16
					? spatial.computeIfAbsent(second, group -> new Nearby(group, rule, locations)) : null;
			for (int i = 0; i < first.size(); i++) {
				CoreAbility a = first.get(i);
				if (!live(a)) continue;
				BitSet candidates = nearby == null ? null : nearby.candidates(a, rule, locations);
				// Visit an unordered self-pair just once, including when a listener vetoes it.
				for (int j = first == second ? i + 1 : 0; j < second.size(); j++) {
					if (candidates != null && (j = candidates.nextSetBit(j)) < 0) break;
					CoreAbility b = second.get(j);
					if (!live(b) || a.getPlayer().getUniqueId().equals(b.getPlayer().getUniqueId())) continue;
					Contact hit = nearest(rule, a, b, locations);
					if (hit != null) contacts.add(hit);
					// Bound simultaneous snapshots without dropping the remaining encounters.
					if (contacts.size() == 2048) {
						dispatch(contacts, used);
						contacts.clear();
						if (detectionRunnable == null) return;
						if (!live(a) || used.contains(a)) break;
					}
				}
			}
		}
		dispatch(contacts, used);
	}

	private void dispatch(List<Contact> contacts, Set<CoreAbility> used) {
		// Keep registered defenses first. Among projectile clashes, resolve the nearest live contact first.
		contacts.sort(Comparator.comparingDouble(hit -> hit.rule.isProjectilePair() ? hit.distanceSquared : -1));
		for (Contact hit : contacts) {
			if (detectionRunnable == null) return;
			if (used.contains(hit.first) || used.contains(hit.second) || !current(hit)) continue;
			AbilityCollisionEvent event = new AbilityCollisionEvent(hit.eventView());
			Bukkit.getPluginManager().callEvent(event);
			Collision result = event.getCollision();
			if (event.isCancelled() || result == null || result.getAbilityFirst() != hit.first
					|| result.getAbilitySecond() != hit.second || !current(hit)) continue;

			// Mirror both event decisions before either handler can mutate its own view.
			Collision forward = new Collision(hit.first, hit.second, result.isRemovingFirst(), result.isRemovingSecond(),
					hit.left.clone(), hit.right.clone());
			Collision reverse = new Collision(hit.second, hit.first, result.isRemovingSecond(), result.isRemovingFirst(),
					hit.right.clone(), hit.left.clone());
			// Only a dispatched removal counts. Use the validated shot/stream point, never a shield's center
			// or an interpolated cell outside the protection checks.
			Location impact = forward.isRemovingFirst() ? hit.left : null;
			hit.first.handleCollision(forward);
			if (detectionRunnable != null && hit.second.getPlayer() == hit.opponent && live(hit.second)
					&& present(hit.second, hit.right, hit.rule)) {
				if (impact == null && reverse.isRemovingFirst()) impact = hit.right;
				hit.second.handleCollision(reverse);
			}
			if (impact != null && detectionRunnable != null) effects.show(hit.first, hit.second, impact);
			if (!removeMultipleInstances) {
				used.add(hit.first);
				used.add(hit.second);
			}
		}
	}

	private static boolean live(CoreAbility ability) {
		Player player = ability.getPlayer();
		return player != null && player.isOnline() && !player.isDead() && ability.isStarted()
				&& !ability.isRemoved() && ability.isCollidable();
	}

	private static List<Location> points(CoreAbility ability, Collision rule, Map<CoreAbility, List<Location>> cache) {
		if (rule.isProjectilePair()) {
			if (ability instanceof Torrent torrent) {
				return torrent.isLaunching() ? Collections.singletonList(torrent.getLocation()) : List.of();
			}
			if (ability instanceof SurgeWave wave) {
				return wave.isProgressing() && !wave.isActivateFreeze() && !wave.getWaveBlocks().isEmpty()
						? Collections.singletonList(wave.getLocation()) : List.of();
			}
		}
		List<Location> points = cache == null ? ability.getLocations() : cache.computeIfAbsent(ability, CoreAbility::getLocations);
		return points == null ? List.of() : points;
	}

	private static boolean loaded(Location at, Player owner) {
		if (at == null || !Double.isFinite(at.getX()) || !Double.isFinite(at.getY()) || !Double.isFinite(at.getZ())
				|| !at.isWorldLoaded() || at.getWorld() != owner.getWorld()) return false;
		var world = owner.getWorld();
		return at.getY() >= world.getMinHeight() && at.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private Contact nearest(Collision rule, CoreAbility a, CoreAbility b, Map<CoreAbility, List<Location>> cache) {
		if (a.getPlayer().getWorld() != b.getPlayer().getWorld()) return null;
		double leftRadius = a.getCollisionRadius(), rightRadius = b.getCollisionRadius();
		double radius = leftRadius + rightRadius;
		if (leftRadius < 0 || rightRadius < 0 || !Double.isFinite(radius)) return null;
		List<Location> first = points(a, rule, cache), second = points(b, rule, cache);
		if (first.isEmpty() || second.isEmpty()) return null;
		Contact closest = null;
		for (Location left : first) {
			if (left == null || !left.isWorldLoaded() || left.getWorld() != a.getPlayer().getWorld()) continue;
			for (Location right : second) {
				if (right == null || !right.isWorldLoaded() || right.getWorld() != left.getWorld()) continue;
				// Distant points can be skipped individually, never discard an entire multi-stream combo.
				if (Math.abs(left.getX() - right.getX()) > Math.max(radius, certainNoCollisionDistance)) continue;
				double distance = left.distanceSquared(right);
				if (!Double.isFinite(distance) || distance > radius * radius) continue;
				if (closest != null && distance >= closest.distanceSquared) continue;
				if (!loaded(left, a.getPlayer()) || !loaded(right, b.getPlayer())) continue;
				if (a instanceof FireShield shield && !shield.intercepts(b, right)
						|| b instanceof FireShield other && !other.intercepts(a, left)) continue;
				closest = new Contact(rule, a, b, a.getPlayer(), b.getPlayer(), left.clone(), right.clone(), distance);
			}
		}
		return closest;
	}

	private static boolean present(CoreAbility ability, Location at, Collision rule) {
		if (!loaded(at, ability.getPlayer())) return false;
		List<Location> points = points(ability, rule, null);
		for (Location current : points) {
			if (current != null && current.isWorldLoaded() && current.getWorld() == at.getWorld() && current.distanceSquared(at) == 0) return true;
		}
		return false;
	}

	private boolean current(Contact hit) {
		if (detectionRunnable == null || !live(hit.first) || !live(hit.second) || hit.first.getPlayer() != hit.caster || hit.second.getPlayer() != hit.opponent
				|| !loaded(hit.left, hit.caster) || !loaded(hit.right, hit.opponent)
				|| BendingBoardManager.isTeammate(hit.caster, hit.opponent) || BendingBoardManager.isTeammate(hit.opponent, hit.caster)
				|| RegionProtection.isRegionProtected(hit.first, hit.left) || RegionProtection.isRegionProtected(hit.second, hit.left)
				|| RegionProtection.isRegionProtected(hit.first, hit.right) || RegionProtection.isRegionProtected(hit.second, hit.right)) return false;
		// Protection and collision handlers can change the radius, redirect a shot or remove a combo stream.
		double a = hit.first.getCollisionRadius(), b = hit.second.getCollisionRadius();
		if (a < 0 || b < 0 || !Double.isFinite(a + b) || hit.distanceSquared > (a + b) * (a + b)) return false;
		return detectionRunnable != null && collisions.contains(hit.rule) && live(hit.first) && live(hit.second) && hit.first.getPlayer() == hit.caster
				&& hit.second.getPlayer() == hit.opponent && present(hit.first, hit.left, hit.rule) && present(hit.second, hit.right, hit.rule);
	}

	/**
	 * Adds a "fake" Collision to the CollisionManager so that two abilities can
	 * be checked for collisions. This Collision only needs to define the
	 * abilityFirst, abilitySecond, removeFirst, and removeSecond.
	 *
	 * @param collision a Collision containing two CoreAbility classes
	 */
	public void addCollision(final Collision collision) {
		register(collision, false);
	}

	void addDefaultCollision(Collision collision) {
		register(collision, true);
	}

	private void register(Collision collision, boolean defaultRule) {
		if (collision == null || collision.getAbilityFirst() == null || collision.getAbilitySecond() == null) {
			return;
		}

		// Addons may register explicit rules before core groups are initialized on startup or reload.
		Class<?> first = collision.getAbilityFirst().getClass(), second = collision.getAbilitySecond().getClass();
		for (var cursor = collisions.iterator(); cursor.hasNext();) {
			Collision existing = cursor.next();
			if (existing == null || existing.getAbilityFirst() == null || existing.getAbilitySecond() == null) continue;
			Class<?> a = existing.getAbilityFirst().getClass(), b = existing.getAbilitySecond().getClass();
			if (a == first && b == second || a == second && b == first) {
				if (defaultRule && !defaults.contains(existing)) return;
				cursor.remove();
				defaults.remove(existing);
			}
		}
		if (defaultRule) defaults.add(collision);
		this.collisions.add(collision);
	}

	/**
	 * Begins a BukkitRunnable to check for Collisions.
	 */
	public void startCollisionDetection() {
		this.stopCollisionDetection();
		this.detectionRunnable = new BukkitRunnable() {
			@Override
			public void run() {
				CollisionManager.this.detectCollisions();
			}
		};
		this.detectionRunnable.runTaskTimer(ProjectSevenHavens.plugin, 0L, this.detectionDelay);
	}

	/**
	 * Stops the collision detecting BukkitRunnable.
	 */
	public void stopCollisionDetection() {
		if (this.detectionRunnable != null) {
			this.detectionRunnable.cancel();
			this.detectionRunnable = null;
		}
	}

	public boolean isRemoveMultipleInstances() {
		return this.removeMultipleInstances;
	}

	public void setRemoveMultipleInstances(final boolean removeMultipleInstances) {
		this.removeMultipleInstances = removeMultipleInstances;
	}

	public long getDetectionDelay() {
		return this.detectionDelay;
	}

	public void setDetectionDelay(final long detectionDelay) {
		this.detectionDelay = detectionDelay;
	}

	public double getCertainNoCollisionDistance() {
		return this.certainNoCollisionDistance;
	}

	public void setCertainNoCollisionDistance(final double certainNoCollisionDistance) {
		this.certainNoCollisionDistance = certainNoCollisionDistance;
	}

	public ArrayList<Collision> getCollisions() {
		return this.collisions;
	}

	public void setCollisions(final ArrayList<Collision> collisions) {
		this.collisions = new ArrayList<>();
		defaults.clear();
		if (collisions != null) collisions.forEach(this::addCollision);
	}

	public BukkitRunnable getDetectionRunnable() {
		return this.detectionRunnable;
	}

	public void setDetectionRunnable(final BukkitRunnable detectionRunnable) {
		this.detectionRunnable = detectionRunnable;
	}

}
