package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;

/** Numbers of the profit trackers that have to fit a small place. Plain text, so it is unit tested. */
final class ProfitText {
	/** From here on a total has one decimal less: "128.6M", not "128.58M". */
	private static final double ONE_DECIMAL_MILLIONS = 100_000_000.0;
	private static final double ONE_DECIMAL_BILLIONS = 100_000_000_000.0;
	private static final double MILLION = 1_000_000.0;
	private static final double BILLION = 1_000_000_000.0;

	/** One unit of a short count: thousands "k", millions "m", billions "b". */
	private static final long COUNT_STEP = 1_000L;
	private static final String[] COUNT_UNITS = {"k", "m", "b"};
	/** From here on a short count has no decimal: "13k", not "13.4k". */
	private static final long WHOLE_FROM = 10L;
	private static final long TENTHS = 10L;

	private ProfitText() {
	}

	/**
	 * @return an item count with at most three digits: 999, 1.2k, 13k, 130k, 1.3m, 13m. Cut, never rounded up, so it never shows more than there
	 *         is (1,999 is 1.9k).
	 */
	static String count(long value) {
		long count = Math.max(0L, value);
		if (count < COUNT_STEP) {
			return Long.toString(count);
		}
		long unitSize = COUNT_STEP;
		int unit = 0;
		while (unit < COUNT_UNITS.length - 1 && count / unitSize >= COUNT_STEP) {
			unitSize *= COUNT_STEP;
			unit++;
		}
		long whole = count / unitSize;
		long tenth = count % unitSize * TENTHS / unitSize;
		if (whole >= WHOLE_FROM || tenth == 0) {
			return whole + COUNT_UNITS[unit];
		}
		return whole + "." + tenth + COUNT_UNITS[unit];
	}

	/** @return a total, short enough for the large line beside the ring, with its sign */
	static String total(double value) {
		String sign = value >= 0 ? "+" : "-";
		double size = Math.abs(value);
		if (size >= ONE_DECIMAL_BILLIONS) {
			return sign + PanelKit.decimals(size / BILLION, 1) + "B";
		}
		if (size >= BILLION) {
			return sign + PanelKit.compact(size);
		}
		if (size >= ONE_DECIMAL_MILLIONS) {
			return sign + PanelKit.decimals(size / MILLION, 1) + "M";
		}
		return sign + PanelKit.compact(size);
	}
}
