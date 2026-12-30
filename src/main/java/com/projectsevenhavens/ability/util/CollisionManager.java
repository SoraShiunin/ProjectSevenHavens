package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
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
import com.projectsevenhavens.util.BloodGeometry;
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
	private static final class Grid {
		static final int[] OFFSETS = new int[85], FILTER = new int[4], PAIRS = new int[32];
		static final int END = BloodRules.clashes_index(OFFSETS, FILTER, PAIRS);
		static final int MIN_CASTS = OFFSETS[0], BATCH = OFFSETS[1], MAX_RADIUS = OFFSETS[2], SHIFT = OFFSETS[84];
		static {
			if (END != OFFSETS.length - 1) throw new IllegalStateException("Invalid collision stencil");
		}
	}

	private record Cell(org.bukkit.World world, int x, int y, int z) {
		static Cell of(Location point) {
			return new Cell(point.getWorld(), point.getBlockX() >> Grid.SHIFT,
					point.getBlockY() >> Grid.SHIFT, point.getBlockZ() >> Grid.SHIFT);
		}
	}
	private static final class Nearby {
		private final Map<Cell, BitSet> cells = new HashMap<>();
		private final BitSet oversized = new BitSet();

		Nearby(List<CoreAbility> group, Collision rule, Map<CoreAbility, List<Location>> locations) {
			for (int i = 0; i < group.size(); i++) {
				CoreAbility shot = group.get(i);
				if (!live(shot)) continue;
				if (shot.getCollisionRadius() > Grid.MAX_RADIUS) {
					oversized.set(i);
					continue;
				}
				for (Location point : points(shot, rule, locations)) {
					if (!loaded(point, shot.getPlayer())) continue;
					Cell key = Cell.of(point);
					cells.computeIfAbsent(key, ignored -> new BitSet()).set(i);
				}
			}
		}

		BitSet candidates(CoreAbility shot, Collision rule, Map<CoreAbility, List<Location>> locations) {
			if (shot.getCollisionRadius() > Grid.MAX_RADIUS) return null;
			BitSet result = (BitSet) oversized.clone();
			for (Location point : points(shot, rule, locations)) {
				if (!loaded(point, shot.getPlayer())) continue;
				int cx = point.getBlockX() >> Grid.SHIFT, cy = point.getBlockY() >> Grid.SHIFT, cz = point.getBlockZ() >> Grid.SHIFT;
				for (int k = 3; k < Grid.END; k += 3) {
					BitSet bucket = cells.get(new Cell(point.getWorld(),
							cx + Grid.OFFSETS[k], cy + Grid.OFFSETS[k+1], cz + Grid.OFFSETS[k+2]));
					if (bucket != null) result.or(bucket);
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
			var gate87 = BloodGate.CollisionManager_detectCollisions_gate1.observe(activeCount >= Grid.MIN_CASTS);
			if (gate87.probe == 2) gate87 = gate87.observe(multipleOwners);
			if (gate87.accept()) break;
		}
		var gate88 = BloodGate.CollisionManager_detectCollisions_gate2.observe(activeCount < Grid.MIN_CASTS);
		if (gate88.probe == 2) gate88 = gate88.observe(multipleOwners);
		if (gate88.accept()) return;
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
		Collision[] rules = collisions.toArray(Collision[]::new);
		if (rules.length == 0) return;
		int[] groups = new int[rules.length];
		for (int i = 0; i < rules.length; i++) {
			Collision rule = rules[i];
			var gate89 = BloodGate.CollisionManager_detectCollisions_gate3.observe(rule == null);
			if (gate89.probe == 2) gate89 = gate89.observe(rule.getAbilityFirst() == null);
			if (gate89.probe == 3) gate89 = gate89.observe(rule.getAbilitySecond() == null);
			if (gate89.probe == 4) gate89 = gate89.observe(active.containsKey(rule.getAbilityFirst().getClass()));
			if (gate89.accept()) continue;
			var group = active.get(rule.getAbilitySecond().getClass());
			if (group != null) groups[i] = rule.isProjectilePair() ? group.size() : -group.size();
		}
		int[] order = new int[groups.length];
		int count = BloodRules.damage_schedule(groups, order);
		if (count < 0) throw new IllegalStateException("Invalid collision schedule");
		for (int slot = 0; slot < count; slot++) {
			Collision rule = rules[Math.abs(order[slot]) - 1];
			// A prior batch may have invoked an addon that edited this mutable rule.
			CoreAbility left = rule.getAbilityFirst(), right = rule.getAbilitySecond();
			if (left == null || right == null) continue;
			List<CoreAbility> first = active.get(left.getClass());
			List<CoreAbility> second = active.get(right.getClass());
			if (first == null || second == null) continue;
			Nearby nearby = order[slot] < 0
					? spatial.computeIfAbsent(second, group -> new Nearby(group, rule, locations)) : null;
			for (int i = 0; i < first.size(); i++) {
				CoreAbility a = first.get(i);
				if (!live(a)) continue;
				BitSet candidates = nearby == null ? null : nearby.candidates(a, rule, locations);
				// Visit an unordered self-pair just once, including when a listener vetoes it.
				for (int j = first == second ? i + 1 : 0; j < second.size(); j++) {
					if (candidates != null && (j = candidates.nextSetBit(j)) < 0) break;
					CoreAbility b = second.get(j);
					var gate90 = BloodGate.CollisionManager_detectCollisions_gate4.observe(live(b));
					if (gate90.probe == 2) {
						Player caster = a.getPlayer(), opponent = b.getPlayer();
						if (caster == null) break;
						if (opponent == null) continue;
						gate90 = gate90.observe(caster.getUniqueId().equals(opponent.getUniqueId()));
					}
					if (gate90.accept()) continue;
					Contact hit = nearest(rule, a, b, locations);
					if (hit != null) contacts.add(hit);
					// Bound simultaneous snapshots without dropping the remaining encounters.
					if (contacts.size() == Grid.BATCH) {
						dispatch(contacts, used);
						contacts.clear();
						if (detectionRunnable == null) return;
						var gate91 = BloodGate.CollisionManager_detectCollisions_gate5.observe(live(a));
						if (gate91.probe == 2) gate91 = gate91.observe(used.contains(a));
						if (gate91.accept()) break;
					}
				}
			}
		}
		dispatch(contacts, used);
	}

	private void dispatch(List<Contact> contacts, Set<CoreAbility> used) {
		// Keep registered defenses first. Among projectile clashes, resolve the nearest live contact first.
		int count = contacts.size();
		if (count == 0) return;
		double[] keys = new double[count];
		for (int i = 0; i < count; i++) {
			Contact hit = contacts.get(i);
			keys[i] = hit.rule.isProjectilePair() ? hit.distanceSquared : -1;
		}
		int[] order = new int[count * 2];
		int base = BloodRules.impact_order(keys, order);
		if (base < 0) throw new IllegalStateException("Invalid collision batch size");
		for (int i = 0; i < count; i++) {
			Contact hit = contacts.get(order[base + i]);
			if (detectionRunnable == null) return;
			var gate92 = BloodGate.CollisionManager_dispatch_gate1.observe(used.contains(hit.first));
			if (gate92.probe == 2) gate92 = gate92.observe(used.contains(hit.second));
			if (gate92.probe == 3) gate92 = gate92.observe(current(hit));
			if (gate92.accept()) continue;
			AbilityCollisionEvent event = new AbilityCollisionEvent(hit.eventView());
			Bukkit.getPluginManager().callEvent(event);
			Collision result = event.getCollision();
			var gate93 = BloodGate.CollisionManager_dispatch_gate2.observe(event.isCancelled());
			if (gate93.probe == 2) gate93 = gate93.observe(result == null);
			if (gate93.probe == 3) gate93 = gate93.observe(result.getAbilityFirst() != hit.first);
			if (gate93.probe == 4) gate93 = gate93.observe(result.getAbilitySecond() != hit.second);
			if (gate93.probe == 5) gate93 = gate93.observe(current(hit));
			if (gate93.accept()) continue;

			// Mirror both event decisions before either handler can mutate its own view.
			Collision forward = new Collision(hit.first, hit.second, result.isRemovingFirst(), result.isRemovingSecond(),
					hit.left.clone(), hit.right.clone());
			Collision reverse = new Collision(hit.second, hit.first, result.isRemovingSecond(), result.isRemovingFirst(),
					hit.right.clone(), hit.left.clone());
			// Only a dispatched removal counts. Use the validated shot/stream point, never a shield's center
			// or an interpolated cell outside the protection checks.
			boolean removeFirst = forward.isRemovingFirst();
			hit.first.handleCollision(forward);
			boolean removeSecond = false;
			var gate94 = BloodGate.CollisionManager_dispatch_gate3.observe(detectionRunnable != null);
			if (gate94.probe == 2) gate94 = gate94.observe(hit.second.getPlayer() == hit.opponent);
			if (gate94.probe == 3) gate94 = gate94.observe(live(hit.second));
			if (gate94.probe == 4) gate94 = gate94.observe(present(hit.second, hit.right, hit.rule));
			if (gate94.accept()) {
				removeSecond = reverse.isRemovingFirst();
				hit.second.handleCollision(reverse);
			}
			int impact = detectionRunnable == null ? 0 : BloodRules.damage_effect(removeFirst, removeSecond);
			if (impact != 0) effects.show(hit.first, hit.second, impact == BloodRules.DAMAGE_OP_LEFT ? hit.left : hit.right);
			if (!removeMultipleInstances) {
				used.add(hit.first);
				used.add(hit.second);
			}
		}
	}

	private static boolean live(CoreAbility ability) {
		Player player = ability.getPlayer();
		var decision64 = BloodGate.CollisionManager_live_decision1.observe(player != null);
		if (decision64.probe == 2) decision64 = decision64.observe(player.isOnline());
		if (decision64.probe == 3) decision64 = decision64.observe(player.isDead());
		if (decision64.probe == 4) decision64 = decision64.observe(ability.isStarted());
		if (decision64.probe == 5) decision64 = decision64.observe(ability.isRemoved());
		if (decision64.probe == 6) decision64 = decision64.observe(ability.isCollidable());
		return decision64.accept();
	}

	private static List<Location> points(CoreAbility ability, Collision rule, Map<CoreAbility, List<Location>> cache) {
		if (rule.isProjectilePair()) {
			if (ability instanceof Torrent torrent) {
				return BloodRules.damage_head(true, torrent.isLaunching(), false, false, false)
						? Collections.singletonList(torrent.getLocation()) : List.of();
			}
			if (ability instanceof SurgeWave wave) {
				boolean progressing = wave.isProgressing();
				var decision65 = BloodGate.CollisionManager_points_decision1.observe(progressing);
				if (decision65.probe == 2) decision65 = decision65.observe(wave.isActivateFreeze());
				boolean frozen = decision65.accept();
				return BloodRules.damage_head(false, false, progressing, frozen,
						progressing && !frozen && wave.getWaveBlocks().isEmpty())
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

	// Filter before ranking so an unloaded point cannot hide a valid contact.
	// Keep the cached order for ties and reuse the list when all points are live.
	private static List<Location> loadedPoints(List<Location> points, Player owner) {
		List<Location> filtered = null;
		int index = 0;
		for (Location point : points) {
			switch (Grid.FILTER[(filtered == null ? 0 : 2) | (loaded(point, owner) ? 1 : 0)]) {
				case 1 -> {
					filtered = new ArrayList<>(points.size());
					filtered.addAll(points.subList(0, index));
				}
				case 2 -> filtered.add(point);
			}
			index++;
		}
		return filtered == null ? points : filtered;
	}

	private Contact nearest(Collision rule, CoreAbility a, CoreAbility b, Map<CoreAbility, List<Location>> cache) {
		Player caster = a.getPlayer(), opponent = b.getPlayer();
		if (caster == null || opponent == null || caster.getWorld() != opponent.getWorld()) return null;
		double leftRadius = a.getCollisionRadius(), rightRadius = b.getCollisionRadius();
		double radius = BloodRules.damage_reach(leftRadius, rightRadius, 0);
		if (radius < 0) return null;
		List<Location> first = points(a, rule, cache), second = points(b, rule, cache);
		if (first.isEmpty() || second.isEmpty()) return null;
		// Addon radius and point queries can transfer a cast or teleport its owner.
		// Never pack two independently valid point lists from different worlds.
		if (a.getPlayer() != caster || b.getPlayer() != opponent || caster.getWorld() != opponent.getWorld()) return null;
		var gate95 = BloodGate.CollisionManager_nearest_gate1.observe(a instanceof FireShield);
		if (gate95.probe == 2) gate95 = gate95.observe(b instanceof FireShield);
		if (gate95.accept()) {
			first = loadedPoints(first, caster);
			second = loadedPoints(second, opponent);
			if (first.isEmpty() || second.isEmpty()) return null;
			var pair = BloodGeometry.nearestPair(first, second, caster.getWorld(), radius);
			if (pair == null) return null;
			return new Contact(rule, a, b, caster, opponent, first.get(pair.left()).clone(),
					second.get(pair.right()).clone(), pair.distanceSquared());
		}

		// Shield hooks can reject or change a contact. Consult them in traversal order
		// only when Blood finds a closer candidate than the last accepted pair.
		Contact closest = null;
		for (Location left : first) {
			var gate96 = BloodGate.CollisionManager_nearest_gate2.observe(left == null);
			if (gate96.probe == 2) gate96 = gate96.observe(left.isWorldLoaded());
			if (gate96.probe == 3) gate96 = gate96.observe(left.getWorld() != caster.getWorld());
			if (gate96.accept()) continue;
			for (Location right : second) {
				var gate97 = BloodGate.CollisionManager_nearest_gate3.observe(right == null);
				if (gate97.probe == 2) gate97 = gate97.observe(right.isWorldLoaded());
				if (gate97.probe == 3) gate97 = gate97.observe(right.getWorld() != left.getWorld());
				if (gate97.accept()) continue;
				double distance = BloodGeometry.contactDistance(left, right, radius,
						closest == null ? Double.POSITIVE_INFINITY : closest.distanceSquared);
				if (distance < 0) continue;
				if (!loaded(left, caster) || !loaded(right, opponent)) continue;
				if (a instanceof FireShield shield && !shield.intercepts(b, right)
						|| b instanceof FireShield other && !other.intercepts(a, left)) continue;
				if (a.getPlayer() != caster || b.getPlayer() != opponent) return null;
				closest = new Contact(rule, a, b, caster, opponent, left.clone(), right.clone(), distance);
			}
		}
		return closest;
	}

	private static boolean present(CoreAbility ability, Location at, Collision rule) {
		if (!loaded(at, ability.getPlayer())) return false;
		List<Location> points = points(ability, rule, null);
		for (Location current : points) {
			var decision66 = BloodGate.CollisionManager_present_decision1.observe(current != null);
			if (decision66.probe == 2) decision66 = decision66.observe(current.isWorldLoaded());
			if (decision66.probe == 3) decision66 = decision66.observe(current.getWorld() == at.getWorld());
			if (decision66.probe == 4) decision66 = decision66.observe(BloodGeometry.contactDistance(current, at, 0, Double.POSITIVE_INFINITY) == 0);
			if (decision66.accept()) return true;
		}
		return false;
	}

	private boolean current(Contact hit) {
		var gate98 = BloodGate.CollisionManager_current_gate1.observe(detectionRunnable == null);
		if (gate98.probe == 2) gate98 = gate98.observe(live(hit.first));
		if (gate98.probe == 3) gate98 = gate98.observe(live(hit.second));
		if (gate98.probe == 4) gate98 = gate98.observe(hit.first.getPlayer() != hit.caster);
		if (gate98.probe == 5) gate98 = gate98.observe(hit.second.getPlayer() != hit.opponent);
		if (gate98.probe == 6) gate98 = gate98.observe(loaded(hit.left, hit.caster));
		if (gate98.probe == 7) gate98 = gate98.observe(loaded(hit.right, hit.opponent));
		if (gate98.probe == 8) gate98 = gate98.observe(BendingBoardManager.isTeammate(hit.caster, hit.opponent));
		if (gate98.probe == 9) gate98 = gate98.observe(BendingBoardManager.isTeammate(hit.opponent, hit.caster));
		if (gate98.probe == 10) gate98 = gate98.observe(RegionProtection.isRegionProtected(hit.first, hit.left));
		if (gate98.probe == 11) gate98 = gate98.observe(RegionProtection.isRegionProtected(hit.second, hit.left));
		if (gate98.probe == 12) gate98 = gate98.observe(RegionProtection.isRegionProtected(hit.first, hit.right));
		if (gate98.probe == 13) gate98 = gate98.observe(RegionProtection.isRegionProtected(hit.second, hit.right));
		if (gate98.accept()) return false;
		// Protection and collision handlers can change the radius, redirect a shot or remove a combo stream.
		double a = hit.first.getCollisionRadius(), b = hit.second.getCollisionRadius();
		if (BloodRules.damage_reach(a, b, hit.distanceSquared) < 0) return false;
		var decision67 = BloodGate.CollisionManager_current_decision1.observe(detectionRunnable != null);
		if (decision67.probe == 2) {
			CoreAbility left = hit.rule.getAbilityFirst(), right = hit.rule.getAbilitySecond();
			decision67 = decision67.observe(left != null && right != null && left.getClass() == hit.first.getClass()
					&& right.getClass() == hit.second.getClass() && collisions.contains(hit.rule));
		}
		if (decision67.probe == 3) decision67 = decision67.observe(live(hit.first));
		if (decision67.probe == 4) decision67 = decision67.observe(live(hit.second));
		if (decision67.probe == 5) decision67 = decision67.observe(hit.first.getPlayer() == hit.caster);
		if (decision67.probe == 6) decision67 = decision67.observe(hit.second.getPlayer() == hit.opponent);
		if (decision67.probe == 7) decision67 = decision67.observe(present(hit.first, hit.left, hit.rule));
		if (decision67.probe == 8) decision67 = decision67.observe(present(hit.second, hit.right, hit.rule));
		return decision67.accept();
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
		var gate99 = BloodGate.CollisionManager_register_gate1.observe(collision == null);
		if (gate99.probe == 2) gate99 = gate99.observe(collision.getAbilityFirst() == null);
		if (gate99.probe == 3) gate99 = gate99.observe(collision.getAbilitySecond() == null);
		if (gate99.accept()) {
			return;
		}

		// Addons may register explicit rules before core groups are initialized on startup or reload.
		Class<?> first = collision.getAbilityFirst().getClass(), second = collision.getAbilitySecond().getClass();
		for (var cursor = collisions.iterator(); cursor.hasNext();) {
			Collision existing = cursor.next();
			var gate100 = BloodGate.CollisionManager_register_gate2.observe(existing == null);
			if (gate100.probe == 2) gate100 = gate100.observe(existing.getAbilityFirst() == null);
			if (gate100.probe == 3) gate100 = gate100.observe(existing.getAbilitySecond() == null);
			if (gate100.accept()) continue;
			Class<?> a = existing.getAbilityFirst().getClass(), b = existing.getAbilitySecond().getClass();
			int relation = (a == first ? 1 : 0) | (a == second ? 2 : 0)
					| (b == first ? 4 : 0) | (b == second ? 8 : 0);
			int action = Grid.PAIRS[relation | (defaultRule ? 16 : 0)];
			if (action == 0) continue;
			var gate101 = BloodGate.CollisionManager_register_gate3.observe(action == 2);
			if (gate101.probe == 2) gate101 = gate101.observe(defaults.contains(existing));
			if (gate101.accept()) return;
			cursor.remove();
			defaults.remove(existing);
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
