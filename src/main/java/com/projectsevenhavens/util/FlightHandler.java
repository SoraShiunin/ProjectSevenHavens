package com.projectsevenhavens.util;

import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ProjectSevenHavens;

public class FlightHandler extends Manager {

	/**
	 * A Map containing all Flight instances.
	 */
	private final Map<UUID, Flight> INSTANCES = new HashMap<>();
	/**
	 * A PriorityQueue containing all Flight instances which have a specified
	 * duration. This is used to reduce the number of iterations when cleaning
	 * up dead instances.
	 */
	private final PriorityQueue<FlightAbility> CLEANUP = new PriorityQueue<>(100, java.util.Comparator.comparingLong(FlightAbility::expiry));

	private FlightHandler() {}

	@Override
	public void onActivate() {
		this.startCleanup();
	}

	/**
	 * Create a new Flight instance for the provided player with an unlimited
	 * duration. Call {@link FlightHandler#removeInstance(Player, String)} to remove
	 * this instance when necessary.
	 *
	 * @param player The flying player
	 * @param identifier The ability using Flight
	 */
	public void createInstance(final Player player, final String identifier) {
		this.createInstance(player, Flight.PERMANENT, identifier);
	}

	/**
	 * Create a new Flight instance for the provided player with an unlimited
	 * duration. This method will set the source for this Flight instance to the
	 * second provided player argument. Call
	 * {@link FlightHandler#removeInstance(Player, String)} to remove this instance when
	 * necessary.
	 *
	 * @param player The flying player
	 * @param source The source player
	 * @param identifier The ability using Flight
	 */
	public void createInstance(final Player player, final Player source, final String identifier) {
		this.createInstance(player, source, Flight.PERMANENT, identifier);
	}

	/**
	 * Create a new Flight instance with the specified duration. This instance
	 * will automatically be removed with the set delay.
	 *
	 * @param player The flying player
	 * @param duration Flight duration
	 * @param identifier The ability using Flight
	 */
	public void createInstance(final Player player, final long duration, final String identifier) {
		this.createInstance(player, null, duration, identifier);
	}

	/**
	 * Create a new Flight instance with the specified duration. This method
	 * will set the source for this Flight instance to the second provided
	 * player argument. This instance will automatically be removed with the set
	 * delay.
	 *
	 * @param player The flying player
	 * @param source The source player
	 * @param duration Flight duration
	 * @param identifier The ability using Flight
	 */
	public void createInstance(final Player player, final Player source, final long duration, final String identifier) {
		// A reconnect has a new Player and its own pre-cast flight state.
		Flight previousSession = INSTANCES.get(player.getUniqueId());
		if (previousSession != null && previousSession.player != player) {
			if (org.bukkit.Bukkit.getPlayer(player.getUniqueId()) != player) return;
			forget(previousSession);
		}
		Flight flight = INSTANCES.computeIfAbsent(player.getUniqueId(), id -> new Flight(player, source));
		FlightAbility ability = new FlightAbility(player, identifier, duration, flight.abilities.containsKey(identifier));
		FlightAbility previous = flight.abilities.put(identifier, ability);
		if ((ability.queue & 1) != 0) CLEANUP.remove(previous);
		if ((ability.queue & 2) != 0) CLEANUP.add(ability);
	}

	/**
	 * Remove a player's Flight status with the provided identifier. If this is
	 * the last ability using Flight, then their Flight instance shall be
	 * reverted to its initial state. This method does not need to be called for
	 * instances with a defined duration, however can be used in this case if
	 * necessary.
	 *
	 * @param player The flying player
	 * @param identifier The ability using Flight
	 */
	public void removeInstance(final Player player, final String identifier) {
		Flight flight = INSTANCES.get(player.getUniqueId());
		if (flight == null || flight.player != player) return;
		int action = BloodRules.motion_flight_end(false, 0, 0, flight.abilities.size(),
				flight.abilities.containsKey(identifier));
		detach(player, identifier, flight, action);
	}

	private void detach(Player player, String identifier, Flight flight, int action) {
		if ((action & 1) != 0) CLEANUP.remove(flight.abilities.remove(identifier));
		if ((action & 2) != 0) wipeInstance(player);
	}

	/**
	 * Completely wipe all Flight data for the player. Should only be used if it
	 * is guaranteed they have a Flight instance.
	 *
	 * @param player
	 */
	private void wipeInstance(final Player player) {
		final Flight flight = this.INSTANCES.get(player.getUniqueId());

		GameMode mode = player.getGameMode();
		int flags = BloodRules.terrain_flight(mode == GameMode.SPECTATOR, mode == GameMode.CREATIVE,
				flight.initialMode == GameMode.SPECTATOR, flight.initialMode == GameMode.CREATIVE,
				flight.couldFly, flight.wasFlying);
		player.setAllowFlight((flags & 1) != 0);
		player.setFlying((flags & 2) != 0);

		forget(flight);
	}

	private void forget(Flight flight) {
		flight.abilities.values().forEach(ability -> this.CLEANUP.remove(ability));
		this.INSTANCES.remove(flight.player.getUniqueId(), flight);
	}

	/**
	 * Get the provided player's Flight instance.
	 *
	 * @param player The flying player
	 * @return Flight instance
	 */
	public Flight getInstance(final Player player) {
		Flight flight = INSTANCES.get(player.getUniqueId());
		return flight != null && flight.player == player ? flight : null;
	}

	public void release(Player player) {
		Flight flight = INSTANCES.get(player.getUniqueId());
		var effectGate445 = BloodGate.FlightHandler_release_effect1.observe(flight != null);
		if (effectGate445.probe == 2) effectGate445 = effectGate445.observe(flight.player == player);
		if (effectGate445.accept()) wipeInstance(player);
	}

	public void releaseAll() {
		for (Flight flight : java.util.List.copyOf(INSTANCES.values())) wipeInstance(flight.player);
		CLEANUP.clear();
	}

	@Override public void onDeactivate() { releaseAll(); }

	public void startCleanup() {
		new BukkitRunnable() {
			@Override
			public void run() {
				final long currentTime = System.currentTimeMillis();
				while (!FlightHandler.this.CLEANUP.isEmpty()) {
					final FlightAbility ability = FlightHandler.this.CLEANUP.peek();
					Flight flight = getInstance(ability.player);
					int action = BloodRules.motion_flight_end(true, currentTime, ability.expiry(),
							flight == null ? 0 : flight.abilities.size(),
							flight != null && flight.abilities.get(ability.identifier) == ability);
					if (action < 0) break;
					FlightHandler.this.CLEANUP.poll();
					if (flight != null) detach(ability.player, ability.identifier, flight, action);
				}
			}
		}.runTaskTimer(ProjectSevenHavens.plugin, 0, 1);
	}

	public static class Flight {

		public static final int PERMANENT = -1;

		private final Player player;
		private final Player source;
		private final GameMode initialMode;
		private final boolean couldFly;
		private final boolean wasFlying;
		private final Map<String, FlightAbility> abilities;

		public Flight(final Player player, final Player source) {
			this.player = player;
			this.source = source;
			this.initialMode = player.getGameMode();
			this.couldFly = player.getAllowFlight();
			this.wasFlying = player.isFlying();
			this.abilities = new HashMap<>();
		}

		public Player getPlayer() {
			return this.player;
		}

		public Player getSource() {
			return this.source;
		}

		@Override
		public String toString() {
			return "Flight{player=" + this.player.getName() + ",source=" + (this.source != null ? this.source.getName() : "null") + ",couldFly=" + this.couldFly + ",wasFlying=" + this.wasFlying + ",abilities=" + this.abilities + "}";
		}
	}

	public static class FlightAbility {

		private final Player player;
		private final String identifier;
		private final long duration;
		private final long startTime;
		private final long deadline;
		private final int queue;

		private long expiry() {
			return deadline;
		}

		public FlightAbility(final Player player, final String identifier, final long duration) {
			this(player, identifier, duration, false);
		}

		private FlightAbility(Player player, String identifier, long duration, boolean replacing) {
			this.player = player;
			this.identifier = identifier;
			this.duration = duration;
			this.startTime = System.currentTimeMillis();
			long[] scheduled = new long[1];
			this.queue = BloodRules.vest_flight(startTime, duration, Flight.PERMANENT, replacing, scheduled);
			this.deadline = scheduled[0];
		}

		@Override
		public String toString() {
			return "FlightAbility{player=" + this.player.getName() + ",identifier=" + this.identifier + ",duration=" + this.duration + ",startTime=" + this.startTime + "}";
		}
	}

}
