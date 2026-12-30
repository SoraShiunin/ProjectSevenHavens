package com.projectsevenhavens.util;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.earthbending.EarthGrab;

/**
 * An object to control how an entity moves. <br>
 * Current functions include <b>stopping</b>.
 *
 * @author Simplicitee
 *
 */
public class MovementHandler {

	public static Set<MovementHandler> handlers = new HashSet<>();

	private final LivingEntity entity;
	private final World world;
	private BukkitRunnable ticker;
	private ResetTask reset = null;
	private boolean disabledAI, blocksPunch;
	private final CoreAbility ability;

	public MovementHandler(final LivingEntity entity, final CoreAbility ability) {
		this.entity = entity;
		this.world = entity.getWorld();
		this.ability = ability;
		handlers.add(this);
	}

	/**
	 * This stops the movement of the entity once they land on the ground,
	 * acting as a "paralyze" with a duration for how long they should be
	 * stopped
	 *
	 * @param duration how long the entity should be stopped for <b>(in
	 *            ticks)</b>.
	 * @param message the message to send to the stopped entity if they are a
	 *            player
	 */
	public void stopWithDuration(final long duration, final String message) {
		begin(duration, message);
	}

	/**
	 * This stops the movement of the entity once they land on the ground,
	 * acting as a "paralyze"
	 *
	 * @param message the message to send to the stopped entity if they are a
	 *            player
	 */
	public void stop(final String message) {
		begin(0, message, false);
	}

	private void begin(long duration, String message) {
		begin(duration, message, true);
	}

	private void begin(long duration, String message, boolean timed) {
		long[] restraint = new long[2];
		int policy = BloodRules.motion_stop(handlers.contains(this), ticker != null, timed, duration,
				ability instanceof EarthGrab, restraint);
		if (policy == 0) return;
		blocksPunch = policy == 2;
		ticker = new BukkitRunnable() {
			@Override
			public void run() {
				boolean allowed = canMaintain();
				boolean playerTarget = entity instanceof Player;
				if (allowed && entity instanceof Player player) ChatUtil.sendActionBar(message, player);
				int action = BloodRules.vest_tick(allowed, playerTarget,
						allowed && !playerTarget && restraint[1] == 0 && entity.isOnGround(), restraint);
				var gate2340 = BloodGate.MovementHandler_run_gate1.observe(action == 1);
				if (gate2340.probe == 2) gate2340 = gate2340.observe(entity.hasAI());
				if (gate2340.accept()) {
					entity.setAI(false);
					disabledAI = true;
				} else if (action == 2) reset();
			}
		};
		ticker.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
		entity.setMetadata("movement:stop", new FixedMetadataValue(ProjectSevenHavens.plugin, ability));
	}

	private boolean canMaintain() {
		var gate2341 = BloodGate.MovementHandler_canMaintain_gate1.observe(world != entity.getWorld());
		if (gate2341.probe == 2) gate2341 = gate2341.observe(FootRestraint.valid(entity));
		if (gate2341.accept()) return false;
		// The optional EarthGrab trap also checks the floor and region in its own progress method.
		return !(ability instanceof EarthGrab) || FootRestraint.ownerAllowed(ability, ability.getPlayer(), entity, world, true);
	}

	/**
	 * Resets any stopped movements and runs the {@link ResetTask} if able.
	 */
	public void reset() {
		if (!handlers.remove(this)) return;
		if (ticker != null) {
			ticker.cancel();
			ticker = null;
			MovementHandler remaining = null;
			for (MovementHandler handler : handlers) {
				var gate2342 = BloodGate.MovementHandler_reset_gate1.observe(handler.entity.equals(entity));
				if (gate2342.probe == 2) gate2342 = gate2342.observe(handler.ticker != null);
				if (gate2342.accept()) {
					remaining = handler;
					break;
				}
			}
			// A second restraint may have landed while this one already owned the AI suspension.
			int handoff = BloodRules.vest_detach(remaining != null, disabledAI, remaining != null && remaining.disabledAI);
			if ((handoff & 1) != 0) {
				entity.removeMetadata("movement:stop", ProjectSevenHavens.plugin);
				var effectGate448 = BloodGate.MovementHandler_reset_effect1.observe((handoff & 2) != 0);
				if (effectGate448.probe == 2) effectGate448 = effectGate448.observe(entity.isValid());
				if (effectGate448.accept()) entity.setAI(true);
			} else {
				remaining.disabledAI = (handoff & 4) != 0;
				entity.setMetadata("movement:stop", new FixedMetadataValue(ProjectSevenHavens.plugin, remaining.ability));
			}
		}
		if (reset != null) reset.run();
	}

	public CoreAbility getAbility() {
		return this.ability;
	}

	public LivingEntity getEntity() {
		return this.entity;
	}

	public void setResetTask(final ResetTask reset) {
		this.reset = reset;
	}

	/**
	 * Functional interface, called when the entity is allowed to move again,
	 * therefore "reseting" it's AI
	 *
	 * @author Simplicitee
	 *
	 */
	public interface ResetTask {
		public void run();
	}

	/**
	 * Checks if the entity is stopped by an instance of MovementHandler
	 *
	 * @param entity the entity in question of being stopped
	 * @return false if not stopped by an instance of MovementHandler
	 */
	public static boolean isStopped(final Entity entity) {
		return entity.hasMetadata("movement:stop") && entity.getMetadata("movement:stop").stream()
				.anyMatch(value -> value.getOwningPlugin() == ProjectSevenHavens.plugin);
	}

	/** EarthGrab permits punches. An overlapping full stop still blocks them. */
	public static boolean blocksAttacks(Entity entity) {
		if (!isStopped(entity)) return false;
		for (MovementHandler handler : handlers) {
			var gate2343 = BloodGate.MovementHandler_blocksAttacks_gate1.observe(handler.ticker != null);
			if (gate2343.probe == 2) gate2343 = gate2343.observe(handler.entity.equals(entity));
			if (gate2343.probe == 3) gate2343 = gate2343.observe(handler.blocksPunch);
			if (gate2343.accept()) return true;
		}
		return false;
	}

	public static void release(Entity target) {
		if (handlers.isEmpty()) return;
		for (MovementHandler handler : Set.copyOf(handlers)) {
			if (handler.entity.equals(target)) handler.reset();
		}
	}

	/**
	 * Resets all instances of MovementHandler
	 */
	public static void resetAll() {
		for (final MovementHandler handler : new HashSet<>(handlers)) {
			handler.reset();
		}
	}

	/**
	 * Using an entity and ability, the MovementHandler associated with both
	 * will be found.
	 *
	 * @param entity the entity in question of being stopped
	 * @param ability the ability in question of doing the stopping
	 * @return null if no MovementHandler instance with entity and ability
	 *         found.
	 */
	public static MovementHandler getFromEntityAndAbility(final Entity entity, final CoreAbility ability) {
		for (final MovementHandler handler : handlers) {
			var gate2344 = BloodGate.MovementHandler_getFromEntityAndAbility_gate1.observe(handler.getEntity().getEntityId() == entity.getEntityId());
			if (gate2344.probe == 2) gate2344 = gate2344.observe(handler.getAbility().equals(ability));
			if (gate2344.accept()) {
				return handler;
			}
		}

		return null;
	}
}
