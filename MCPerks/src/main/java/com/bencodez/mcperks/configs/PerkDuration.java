package com.bencodez.mcperks.configs;

import java.math.BigInteger;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.bencodez.simpleapi.time.ParsedDuration;

final class PerkDuration {
	// SimpleAPI falls back to leading digits for malformed input. Require complete
	// units here so a typo cannot silently turn a long cooldown into seconds.
	private static final Pattern PART = Pattern.compile(
			"(\\d+)\\s*(seconds?|secs?|s|minutes?|mins?|mo(?:nths?|ns?)?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w)\\s*",
			Pattern.CASE_INSENSITIVE);

	private PerkDuration() {
	}

	static int seconds(Object value) {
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
}
