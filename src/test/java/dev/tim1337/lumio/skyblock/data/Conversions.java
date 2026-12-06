package dev.tim1337.lumio.skyblock.data;

import java.util.Map;

/** A conversion applied to a test's own count of items, as a tracker applies it (by count): the used items leave as far as counted, the product comes in for that part. */
final class Conversions {
	private Conversions() {
	}

	static void apply(Map<String, Long> counts, Map<String, Long> used, String product, long made) {
		long all = 0;
		long given = 0;
		for (Map.Entry<String, Long> item : used.entrySet()) {
			all += item.getValue();
			long out = Math.min(Math.max(0L, counts.getOrDefault(item.getKey(), 0L)), item.getValue());
			counts.merge(item.getKey(), -out, Long::sum);
			given += out;
		}
		long counted = all > 0 ? made * given / all : 0;
		if (counted > 0) {
			counts.merge(product, counted, Long::sum);
		}
	}
}
