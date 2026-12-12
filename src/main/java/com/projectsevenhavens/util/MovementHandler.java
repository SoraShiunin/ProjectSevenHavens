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
import com.projectsevenhavens.board.BendingBoardManager;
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
	private boolean disabledAI;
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
		begin(Math.max(1, duration), message);
	}

	/**
	 * This stops the movement of the entity once they land on the ground,
	 * acting as a "paralyze"
	 *
	 * @param message the message to send to the stopped entity if they are a
	 *            player
	 */
	public void stop(final String message) {
		begin(0, message);
	}

	private void begin(long duration, String message) {
		if (!handlers.contains(this) || ticker != null) return;
		ticker = new BukkitRunnable() {
			private long remaining = duration;
			private boolean landed;

			@Override
			public void run() {
				if (!canMaintain()) {
					reset();
					return;
				}
				if (entity instanceof Player player) {
					ChatUtil.sendActionBar(message, player);
				} else if (!landed) {
					if (entity.isOnGround()) {
						landed = true;
						if (entity.hasAI()) {
							entity.setAI(false);
							disabledAI = true;
						}
					}
					return;
				}
				if (remaining > 0 && --remaining == 0) reset();
			}
		};
		ticker.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
		entity.setMetadata("movement:stop", new FixedMetadataValue(ProjectSevenHavens.plugin, ability));
	}

	private boolean canMaintain() {
		if (world != entity.getWorld() || !FootRestraint.valid(entity)) return false;
		// The optional EarthGrab trap also checks the floor and region in its own progress method.
		if (!(ability instanceof EarthGrab)) return true;
		Player source = ability.getPlayer();
		return !ability.isRemoved() && source != null && source.isOnline() && !source.isDead()
				&& source.getWorld() == world && !BendingBoardManager.isTeammate(source, entity)
				&& (!(entity instanceof Player target) || world.getPVP() && source.canSee(target));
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
				if (handler.entity.equals(entity) && handler.ticker != null) {
					remaining = handler;
					break;
				}
			}
			// A second restraint may have landed while this one already owned the AI suspension.
			if (remaining == null) {
				entity.removeMetadata("movement:stop", ProjectSevenHavens.plugin);
				if (disabledAI && entity.isValid()) entity.setAI(true);
			} else {
				remaining.disabledAI |= disabledAI;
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
			if (handler.ticker != null && handler.entity.equals(entity) && !(handler.ability instanceof EarthGrab)) return true;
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
			if (handler.getEntity().getEntityId() == entity.getEntityId() && handler.getAbility().equals(ability)) {
				return handler;
			}
		}

		return null;
	}
}
