package com.projectsevenhavens.util;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.storage.DBConnection;

public class StatisticsMethods {

	/**
	 * Get the {@link Statistic} value of the given {@link CoreAbility} for the
	 * {@link Player} with {@link UUID} uuid.
	 *
	 * @param uuid The {@link UUID} of the {@link Player} being looked up.
	 * @param ability The {@link CoreAbility} for which the given statistic is
	 *            being looked up against.
	 * @param statistic The {@link Statistic} being searched under.
	 *
	 * @return The found value of the given statistic. If the target player is
	 *         not online this value will be pulled from the database.
	 *         Otherwise, their current value will be pulled from
	 *         {@link StatisticsManager#STATISTICS}.
	 */
	public static long getStatisticAbility(final UUID uuid, final CoreAbility ability, final Statistic statistic) {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return 0;
		}
		final int statId = getId(statistic.getStatisticName(ability));
		return Manager.getManager(StatisticsManager.class).getStatisticCurrent(uuid, statId);
	}

	/**
	 * Increment the {@link Player} with {@link UUID} uuid's {@link Statistic}
	 * for the given {@link CoreAbility} by a constant.
	 *
	 * @param uuid The {@link UUID} of the {@link Player} with the
	 *            {@link Statistic} being modified.
	 * @param ability The {@link CoreAbility} for which the given statistic is
	 *            being added to.
	 * @param statistic The {@link Statistic} being modified.
	 * @param statDelta The difference which is to be added onto the user's
	 *            current statistic value.
	 */
	public static void addStatisticAbility(final UUID uuid, final CoreAbility ability, final Statistic statistic, final long statDelta) {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return;
		}
		final int statId = getId(statistic.getStatisticName(ability));
		Manager.getManager(StatisticsManager.class).addStatistic(uuid, statId, statDelta);
	}

	/**
	 * Get the {@link Statistic} value of the given {@link Element} for the
	 * {@link Player} with {@link UUID} uuid.
	 *
	 * @param uuid The {@link UUID} of the {@link Player} being looked up.
	 * @param element The {@link Element} for which the given statistic is being
	 *            looked up against.
	 * @param statistic The {@link Statistic} being searched under.
	 * @return The found value of all statistics under this element. If the
	 *         target player is not online this value will be pulled from the
	 *         database. Otherwise, their current value will be pulled from
	 *         {@link StatisticsManager#STATISTICS}.
	 */
	public static long getStatisticElement(final UUID uuid, final Element element, final Statistic statistic) {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return 0;
		}
		var ids = Manager.getManager(StatisticsManager.class).getStatisticsMap(uuid).keySet();
		long[] values = new long[ids.size()];
		int count = 0;
		for (final int statId : ids) {
			final String abilName = getAbilityName(statId);
			final CoreAbility ability = CoreAbility.getAbility(abilName);
			if (ability == null) {
				continue;
			} else if (!ability.getElement().equals(element)) {
				continue;
			}
			// If the ID for this statistic and ability do not equal statId, then it must be a different statistic type.
			else if (getId(statistic.getStatisticName(ability)) != statId) {
				continue;
			}
			values[count++] = getStatisticAbility(uuid, ability, statistic);
		}
		return count == 0 ? 0L : BloodRules.ledger_total(values, count);
	}

	/**
	 * Get the {@link Statistic} value of the given {@link Element} for the
	 * {@link Player} with {@link UUID} uuid.
	 *
	 * @param uuid The {@link UUID} of the {@link Player} being looked up.
	 * @param statistic The {@link Statistic} being searched under.
	 * @return The found value of all statistics under this category. If the
	 *         target player is not online this value will be pulled from the
	 *         database. Otherwise, their current value will be pulled from
	 *         {@link StatisticsManager#STATISTICS}.
	 */
	public static long getStatisticTotal(final UUID uuid, final Statistic statistic) {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return 0;
		}
		var ids = Manager.getManager(StatisticsManager.class).getStatisticsMap(uuid).keySet();
		long[] values = new long[ids.size()];
		int count = 0;
		for (final int statId : ids) {
			final String abilName = getAbilityName(statId);
			final CoreAbility ability = CoreAbility.getAbility(abilName);
			if (ability == null) {
				continue;
			}
			// If the ID for this statistic and ability do not equal statId, then it must be a different statistic type.
			else if (getId(statistic.getStatisticName(ability)) != statId) {
				continue;
			}
			values[count++] = getStatisticAbility(uuid, ability, statistic);
		}
		return count == 0 ? 0L : BloodRules.ledger_total(values, count);
	}

	/**
	 * Get the {@link Statistic} value of the given {@link Object} for the
	 * {@link Player} with {@link UUID} uuid. This method will interpret as to
	 * whether the developer is trying to pull a statistic lookup on an ability
	 * or element.
	 *
	 * @param uuid The {@link UUID} of the {@link Player} being looked up.
	 * @param object This {@link Object} is used to input either a
	 *            {@link CoreAbility} or {@link Element} when using statistics
	 *            in a more general way.
	 * @param statistic The {@link Statistic} being searched under.
	 *
	 * @return The found value of the given statistic. If the target player is
	 *         not online this value will be pulled from the database.
	 *         Otherwise, their current value will be pulled from
	 *         {@link StatisticsManager#STATISTICS}.
	 *
	 * @throws IllegalArgumentException if the given object argument is not of
	 *             type {@link CoreAbility} or {@link Element}.
	 */
	public static long getStatistic(final UUID uuid, final Object object, final Statistic statistic) throws IllegalArgumentException {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return 0;
		}
		if (object instanceof CoreAbility) {
			return getStatisticAbility(uuid, (CoreAbility) object, statistic);
		} else if (object instanceof Element) {
			return getStatisticElement(uuid, (Element) object, statistic);
		} else {
			throw new IllegalArgumentException("Variable object is not a valid input type. Required: CoreAbility or Element.");
		}
	}

	/**
	 * Get the statistic ID generated by the psh_stat_keys table for the statName
	 * {@link String}.
	 *
	 * @param statName The {@link String} identified used in the psh_stat_keys
	 *            table.
	 * @return The ID associated with the provided key. If invalid statName,
	 *         return -1.
	 */
	public static int getId(final String statName) {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return 0;
		}
		if (statName == null || statName.isBlank()) return -1;
		final StatisticsManager manager = Manager.getManager(StatisticsManager.class);
		final Integer cached = manager.getKeysByName().get(statName);
		if (cached != null) return cached;

		// A previous insert can succeed even when its follow-up read fails.
		// Check first and prefer the same newest key as setupStatistics().
		for (int attempt = 0; attempt < 2; attempt++) {
			try (ResultSet rs = DBConnection.sql.readQuery("SELECT id, statName FROM psh_stat_keys WHERE statName = ? ORDER BY id DESC", statName)) {
				if (rs == null) return -1;
				if (rs.next()) {
					final int id = rs.getInt("id");
					final String stored = rs.getString("statName");
					manager.getKeysByName().put(statName, id);
					manager.getKeysById().put(id, stored);
					return id;
				}
			} catch (final SQLException e) {
				ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE, "Could not read statistic key", e);
				return -1;
			}
			if (attempt == 0) DBConnection.sql.modifyQuerySync("INSERT INTO psh_stat_keys (statName) VALUES (?)", statName);
		}
		return -1;
	}

	/**
	 * Get the unique {@link String} used by the psh_stat_keys to register new
	 * {@link Statistic} options.
	 *
	 * @param id The statistic ID associated with this statistic name.
	 * @return The unique statistic name. If invalid id, return an empty
	 *         {@link String}.
	 */
	public static String getAbilityName(final int id) {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			return "";
		}
		final String statName = Manager.getManager(StatisticsManager.class).getKeysById().get(id);
		if (statName == null) return "";
		final int separator = statName.indexOf('_');
		return separator < 0 ? "" : statName.substring(separator + 1);
	}

}
