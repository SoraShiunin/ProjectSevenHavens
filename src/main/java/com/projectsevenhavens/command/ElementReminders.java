package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		int[] settings = {config.getInt("Properties.Elements.ReminderDelaySeconds"),
				config.getInt("Properties.Elements.ReminderIntervalSeconds"),
				config.getInt("Properties.Elements.RemindersPerSession")};
		boolean enabled = BloodRules.menu_reminder_config(settings);
		delay = settings[0];
		interval = settings[1];
		maximum = settings[2];
		// During /b reload the scheduler and listeners are replaced, but a login's cap still applies.
		sessions.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
		queue.clear();
		queue.addAll(sessions.keySet());
		for (Player player : Bukkit.getOnlinePlayers()) join(player);
		for (Session session : sessions.values()) session.due = seconds + (session.sent == 0 ? delay : interval);
		if (enabled) task = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 20L, 20L);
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
			var liveBranch193 = BloodGate.ElementReminders_sweep_branch1.observe(player == null);
			if (liveBranch193.probe == 2) liveBranch193 = liveBranch193.observe(player.isOnline());
			if (liveBranch193.accept()) {
				sessions.remove(id);
				continue;
			}
			queue.addLast(id);
			if (seconds < session.due) continue;
			session.due = seconds + interval;
			BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
			var liveBranch194 = BloodGate.ElementReminders_sweep_branch2.observe(profile == null);
			if (liveBranch194.probe == 2) liveBranch194 = liveBranch194.observe(profile.getPlayer() != player);
			if (liveBranch194.probe == 3) liveBranch194 = liveBranch194.observe(profile.isPermaRemoved());
			if (liveBranch194.accept()) continue;
			// The event precedes the edit. Reset only after the last permanent element actually disappeared.
			int used = BloodRules.menu_reminder_budget(session.sent, maximum, session.removing, profile.getElements().isEmpty());
			session.removing = false;
			if (used < 0) continue;
			session.sent = used;
			var liveBranch195 = BloodGate.ElementReminders_sweep_branch3.observe(profile.hasTempElements());
			if (liveBranch195.probe == 2) liveBranch195 = liveBranch195.observe(profile.canBendInWorld());
			if (liveBranch195.probe == 3) liveBranch195 = liveBranch195.observe(player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING);
			if (liveBranch195.probe == 4) liveBranch195 = liveBranch195.observe(profile.isOnCooldown("ChooseElement"));
			if (liveBranch195.probe == 5) liveBranch195 = liveBranch195.observe(ChooseCommand.exempt(player));
			if (liveBranch195.probe == 6) liveBranch195 = liveBranch195.observe(ElementMenu.available(player));
			if (liveBranch195.probe == 7) liveBranch195 = liveBranch195.observe(ElementMenu.busy(player));
			if (liveBranch195.accept()) continue;
			TextComponent reminder = new TextComponent(TextComponent.fromLegacyText(
					UiColors.LINK + ElementMenu.text("Reminder", "Choose your element with /elements.")));
			reminder.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/elements"));
			session.sent++;
			ChatUtil.sendBrandingMessage(player, reminder);
		}
	}
}
