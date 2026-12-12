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
		String sign = "";
		if (time < 0) {
			sign = "-";
			time = Math.abs(time);
		}
		final long days = time / TimeUnit.DAYS.toMillis(1);
		final long hours = time % TimeUnit.DAYS.toMillis(1) / TimeUnit.HOURS.toMillis(1);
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
		if (ms > 0 && (formatted.equals("") || formatted.equals("-"))) {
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
		if (formattedTime == null || formattedTime.isBlank() || formattedTime.length() > 128) {
			throw new NumberFormatException("Missing or excessive duration");
		}
		String input = formattedTime.trim().toLowerCase(Locale.ROOT);
		boolean negative = input.startsWith("-");
		if (negative || input.startsWith("+")) input = input.substring(1);
		if (input.isEmpty()) throw new NumberFormatException("Missing duration");
		var part = DURATION_PART.matcher(input);
		long total = 0;
		long previous = Long.MAX_VALUE;
		int offset = 0;
		try {
			while (offset < input.length()) {
				if (!part.region(offset, input.length()).lookingAt()) throw new NumberFormatException("Invalid duration");
				long scale = switch (part.group(2)) {
					case "d" -> 86_400_000;
					case "h" -> 3_600_000;
					case "m" -> 60_000;
					case "s" -> 1_000;
					default -> 1;
				};
				if (scale >= previous || part.group(2).isEmpty() && part.end() != input.length()) {
					throw new NumberFormatException("Unexpected duration unit");
				}
				long amount = new java.math.BigDecimal(part.group(1)).multiply(java.math.BigDecimal.valueOf(scale)).longValueExact();
				total = Math.addExact(total, amount);
				previous = scale;
				offset = part.end();
			}
		} catch (ArithmeticException invalid) {
			throw new NumberFormatException("Duration exceeds millisecond precision or range");
		}
		return negative ? -total : total;
	}

	private static final java.util.regex.Pattern DURATION_PART =
			java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(ms|[dhms]|)\\s*");

}
