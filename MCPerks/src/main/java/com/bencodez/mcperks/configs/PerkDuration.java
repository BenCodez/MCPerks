package com.bencodez.mcperks.configs;

import java.math.BigInteger;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.bencodez.simpleapi.time.ParsedDuration;

public final class PerkDuration {
	// SimpleAPI falls back to leading digits for malformed input. Require complete
	// units here so a typo cannot silently turn a long cooldown into seconds.
	private static final Pattern PART = Pattern.compile(
			"(\\d+)\\s*(seconds?|secs?|s|minutes?|mins?|mo(?:nths?|ns?)?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w)\\s*",
			Pattern.CASE_INSENSITIVE);

	private PerkDuration() {
	}

	public static int seconds(Object value) {
		if (value instanceof BigInteger integer) {
			return integer.intValueExact();
		}
		if (value instanceof Number number) {
			return Math.toIntExact(number.longValue());
		}
		String raw = value.toString().trim();
		if (raw.matches("[+-]?\\d+")) {
			// Preserve numeric sentinels such as -1 (infinite).
			return Integer.parseInt(raw);
		}
		Matcher part = PART.matcher(raw);
		int total = 0;
		int pos = 0;
		while (part.find()) {
			if (part.start() != pos) {
				throw new IllegalArgumentException(raw);
			}
			// Parse each part separately because zero segments trigger SimpleAPI's fallback.
			if (Long.parseLong(part.group(1)) > 0) {
				long millis = ParsedDuration.parse(part.group(), TimeUnit.SECONDS).getMillis();
				total = Math.addExact(total, Math.toIntExact(TimeUnit.MILLISECONDS.toSeconds(millis)));
			}
			pos = part.end();
		}
		if (pos == 0 || pos != raw.length()) {
			throw new IllegalArgumentException(raw);
		}
		return total;
	}

	/** Old numeric hide delays are ticks in AdvancedCore. */
	public static int hideTicks(Object raw) {
		if (raw == null) return -1;
		if (raw instanceof Number || raw.toString().trim().matches("[+-]?[0-9]+")) return seconds(raw);
		return Math.multiplyExact(seconds(raw), 20);
	}

	/** Old numeric repair intervals are milliseconds, unlike perk lifetimes. */
	public static long repairMillis(String raw) {
		String value = raw.trim();
		long millis;
		if (value.matches("[0-9]+(?:[.][0-9]+)?")) {
			millis = new java.math.BigDecimal(value).toBigInteger().longValueExact();
		} else if (value.matches("(?i)[0-9]+ms")) {
			millis = Long.parseLong(value.substring(0, value.length() - 2));
		} else {
			millis = TimeUnit.SECONDS.toMillis(seconds(value));
		}
		if (millis <= 0 || millis > Long.MAX_VALUE / 2) throw new IllegalArgumentException(raw);
		return millis;
	}

	public static String display(long millis) {
		if (millis <= 0) return "0s";
		return ParsedDuration.formatDuration(Math.max(1000, millis));
	}

	/** Return zero for expired records. Only the stored -1 sentinel is permanent. */
	public static int remainingSeconds(long deadline, long now) {
		if (deadline == -1) return -1;
		if (deadline <= 0 || deadline <= now) return 0;
		return (int) Math.min(Integer.MAX_VALUE, 1 + (deadline - now - 1) / 1000);
	}
}
