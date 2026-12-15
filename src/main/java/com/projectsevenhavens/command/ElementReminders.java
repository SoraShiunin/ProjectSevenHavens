package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.scheduler.BukkitTask;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;

/** A bounded round-robin sweep. No profile loads, per-player tasks or persisted reminder state. */
final class ElementReminders {
	private static final class Session {
		long due;
		int sent;
		boolean removing;

		Session(long due) {
			this.due = due;
		}
	}

	private final Map<UUID, Session> sessions = new HashMap<>();
	private final ArrayDeque<UUID> queue = new ArrayDeque<>();
	private BukkitTask task;
	private long seconds;
	private int delay;
	private int interval;
	private int maximum;

	void start(ProjectSevenHavens plugin) {
		var config = ConfigManager.ownerSettings();
		delay = Math.clamp(config.getInt("Properties.Elements.ReminderDelaySeconds"), 10, 300);
		interval = Math.clamp(config.getInt("Properties.Elements.ReminderIntervalSeconds"), 60, 3600);
		maximum = Math.clamp(config.getInt("Properties.Elements.RemindersPerSession"), 0, 10);
		// During /b reload the scheduler and listeners are replaced, but a login's cap still applies.
		sessions.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
		queue.clear();
		queue.addAll(sessions.keySet());
		for (Player player : Bukkit.getOnlinePlayers()) join(player);
		for (Session session : sessions.values()) session.due = seconds + (session.sent == 0 ? delay : interval);
		if (maximum > 0) task = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 20L, 20L);
	}

	void stop() {
		if (task != null) task.cancel();
		task = null;
	}

	void join(Player player) {
		UUID id = player.getUniqueId();
		if (sessions.putIfAbsent(id, new Session(seconds + delay)) == null) queue.addLast(id);
	}

	void leave(Player player) {
		UUID id = player.getUniqueId();
		sessions.remove(id);
		queue.remove(id);
	}

	void removing(UUID id) {
		Session session = sessions.get(id);
		if (session != null) session.removing = true;
	}

	private void sweep() {
		seconds++;
		int remaining = Math.min(32, queue.size());
		while (remaining-- > 0 && !queue.isEmpty()) {
			UUID id = queue.removeFirst();
			Session session = sessions.get(id);
			Player player = Bukkit.getPlayer(id);
			if (player == null || !player.isOnline()) {
				sessions.remove(id);
				continue;
			}
			queue.addLast(id);
			if (seconds < session.due) continue;
			session.due = seconds + interval;
			BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
			if (profile == null || profile.getPlayer() != player || profile.isPermaRemoved()) continue;
			// The event precedes the edit. Reset only after the last permanent element actually disappeared.
			if (session.removing) {
				if (profile.getElements().isEmpty()) session.sent = 0;
				session.removing = false;
			}
			if (session.sent >= maximum || !profile.getElements().isEmpty() || profile.hasTempElements() || !profile.canBendInWorld()
					|| player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING
					|| profile.isOnCooldown("ChooseElement") && !ChooseCommand.exempt(player)
					|| !ElementMenu.available(player) || ElementMenu.busy(player)) continue;
			TextComponent reminder = new TextComponent(TextComponent.fromLegacyText(
					UiColors.LINK + ElementMenu.text("Reminder", "Choose your element with /elements.")));
			reminder.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/elements"));
			session.sent++;
			ChatUtil.sendBrandingMessage(player, reminder);
		}
	}
}
