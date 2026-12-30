package com.projectsevenhavens.util;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class TimeUtil {

	/**
	 * Get the given time in a formatted String.
	 *
	 * @param time Time to be formatting (milliseconds)
	 * @return Formatted time
	 */
	public static String formatTime(long time) {
		return formatTime(time, false);
	}

	/**
	 * Get the given time in a formatted String.
	 *
	 * @param time Time to be formatting (milliseconds)
	 * @param longFormat Whether to use long format (days, hours, minutes, seconds) or short format (d, h, m, s)
	 * @return Formatted time
	 */
	public static String formatTime(long time, boolean longFormat) {
		String sign = time < 0 ? "-" : "";
		// Split before taking the magnitude so Long.MIN_VALUE also formats correctly.
		final long days = Math.abs(time / TimeUnit.DAYS.toMillis(1));
		time = Math.abs(time % TimeUnit.DAYS.toMillis(1));
		final long hours = time / TimeUnit.HOURS.toMillis(1);
		final long minutes = time % TimeUnit.HOURS.toMillis(1) / TimeUnit.MINUTES.toMillis(1);
		final long seconds = time % TimeUnit.MINUTES.toMillis(1) / TimeUnit.SECONDS.toMillis(1);
		final long ms = time % 1000;
		String formatted = sign;
		if (days > 0) {
			formatted += String.valueOf(days) + (longFormat ? " day(s) " : "d ");
		}
		if (hours > 0) {
			formatted += String.valueOf(hours) + (longFormat ? " hour(s) " : "h ");
		}
		if (minutes > 0) {
			formatted += String.valueOf(minutes) + (longFormat ? " minute(s) " : "m ");
		}
		if (seconds > 0) {
			formatted += String.valueOf(seconds) + (longFormat ? " second(s) " : "s");
		}
		var gate2390 = BloodGate.TimeUtil_formatTime_gate1.observe(ms > 0);
		if (gate2390.probe == 2) gate2390 = gate2390.observe(formatted.equals(""));
		if (gate2390.probe == 3) gate2390 = gate2390.observe(formatted.equals("-"));
		if (gate2390.accept()) {
			String fraction = String.format(Locale.ROOT, "%03d", ms).replaceFirst("0+$", "");
			formatted += "0." + fraction + (longFormat ? " second(s) " : "s");
		}
		if (formatted.isEmpty()) return longFormat ? "0 seconds" : "0s";
		return formatted.trim();
	}

	/**
	 * Get a formatted time String and convert it back into Milliseconds
	 *
	 * @param formattedTime Time to be formatting
	 * @return Formatted time in milliseconds
	 */
	public static long unformatTime(String formattedTime) {
		var gate2391 = BloodGate.TimeUtil_unformatTime_gate1.observe(formattedTime == null);
		if (gate2391.probe == 2) gate2391 = gate2391.observe(formattedTime.isBlank());
		if (gate2391.probe == 3) gate2391 = gate2391.observe(formattedTime.length() > 128);
		if (gate2391.accept()) {
			throw new NumberFormatException("Missing or excessive duration");
		}
		String input = formattedTime.trim().toLowerCase(Locale.ROOT);
		boolean negative = input.startsWith("-");
		var effectGate461 = BloodGate.TimeUtil_unformatTime_effect1.observe(negative);
		if (effectGate461.probe == 2) effectGate461 = effectGate461.observe(input.startsWith("+"));
		if (effectGate461.accept()) input = input.substring(1);
		if (input.isEmpty()) throw new NumberFormatException("Missing duration");
		long total = BloodRules.terrain_duration(input.chars().toArray());
		if (total == -1) throw new NumberFormatException("Invalid duration");
		if (total == -2) throw new NumberFormatException("Unexpected duration unit");
		if (total < 0) throw new NumberFormatException("Duration exceeds millisecond precision or range");
		return negative ? -total : total;
	}
}
