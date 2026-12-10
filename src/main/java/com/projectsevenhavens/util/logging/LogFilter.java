package com.projectsevenhavens.util.logging;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Filter;
import java.util.logging.LogRecord;

import org.bukkit.Bukkit;

import com.projectsevenhavens.ProjectSevenHavens;

/**
 * This class should only be used to set {@link BendingLogHandler}'s filter.
 *
 * @author Jacklin213
 * @version 2.1.0
 */
public class LogFilter implements Filter {

	private final List<String> loggedRecords = new ArrayList<>();

	@Override
	public boolean isLoggable(final LogRecord record) {
		if (record.getMessage() == null && record.getThrown() == null) {
			return false;
		}
		String recordString = "";
		if (record.getMessage() != null) {
			if (!record.getMessage().contains("ProjectSevenHavens")) {
				if (record.getThrown() == null) {
					return false;
				}
				if (record.getThrown().getMessage() == null) {
					return false;
				}
				if (!record.getThrown().getMessage().contains("ProjectSevenHavens")) {
					return false;
				}
				// record message does not have the plugin name but throwable does.
			}
			recordString = this.buildString(record);
		} else {
			if (record.getThrown() != null) {
				if (record.getThrown().getMessage() == null) {
					return false;
				}
				if (!record.getThrown().getMessage().contains("ProjectSevenHavens")) {
					return false;
				}
				// record message null but the throwable has the plugin name.
				recordString = this.buildString(record);
			}
		}

		if (this.loggedRecords.contains(recordString)) {
			// Logged records contains record
			return false;
		}

		if (!Bukkit.getServer().getPluginManager().isPluginEnabled(ProjectSevenHavens.plugin.getName())) {
			return false;
		}

		final String toRecord = recordString;
		Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, (Runnable) () -> LogFilter.this.loggedRecords.add(toRecord), 10);
		return true;
	}

	private String buildString(final LogRecord record) {
		final StringBuilder builder = new StringBuilder();
		if (record.getMessage() != null) {
			builder.append(record.getMessage());
		}
		if (record.getThrown() != null) {
			final StringWriter writer = new StringWriter();
			record.getThrown().printStackTrace(new PrintWriter(writer));
			builder.append(writer);
		}

		return builder.toString();
	}
}
