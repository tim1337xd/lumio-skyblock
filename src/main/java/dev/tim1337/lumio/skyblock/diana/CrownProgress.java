package dev.tim1337.lumio.skyblock.diana;

/**
 * The crown tracker's numbers (2026-12-01, CrownTracker.png, "bar first, time left"): the crown's next step, how far it is there, the coins per hour
 * and the time left to that step. The steps are the crown's own: each digit of the coins it consumed gives it more (Magic Find against Mythological
 * mobs and damage), so the next step is the next power of ten, up to the full crown at one billion. Plain logic, unit tested.
 */
final class CrownProgress {
	/** No rate of a range before it has this much of the crown's own time ("-"); so the time left goes by the event's until the session has it. */
	static final long MIN_RATE_MILLIS = 5 * 60_000L;
	private static final long MILLIS_PER_MINUTE = 60_000L;
	private static final double MILLIS_PER_HOUR = 3_600_000.0;
	private static final long MINUTES_PER_HOUR = 60L;
	/** From this many hours on the time left shows whole hours; below it, hours with one decimal. */
	private static final double WHOLE_HOURS = 10.0;
	private static final long TEN = 10L;
	private static final int PERCENT = 100;

	private CrownProgress() {
	}

	/** @return the next step above an amount (the next power of ten: 620M gives 1B), or -1 for a full crown, which has none */
	static long nextStep(long coins) {
		if (coins >= CrownReading.FULL) {
			return -1L;
		}
		long step = 1L;
		while (step <= coins) {
			step *= TEN;
		}
		return step;
	}

	/** @return how far an amount is to its step, 0 to 1 */
	static float fraction(long coins, long step) {
		return step <= 0 ? 1f : (float) Math.min(1.0, Math.max(0.0, (double) coins / step));
	}

	/** @return the whole percent of the way to the step, rounded down so it never shows 100 before the step is reached */
	static int percent(long coins, long step) {
		return step <= 0 ? PERCENT : (int) Math.min(PERCENT - 1, Math.max(0L, coins * (long) PERCENT / step));
	}

	/**
	 * @param timedCoins  the coins gained in the crown's own time, without those from before it was counted
	 * @param crownMillis the crown's own time
	 * @return the coins per hour of the crown's own time, or -1 when there is no rate yet (too little time, nothing gained)
	 */
	static double perHour(long timedCoins, long crownMillis) {
		if (crownMillis < MIN_RATE_MILLIS || timedCoins <= 0) {
			return -1;
		}
		return timedCoins / (crownMillis / MILLIS_PER_HOUR);
	}

	/**
	 * The time left to the next step: what is missing over the coins per hour of the crown's own time, the session's once it has five minutes of
	 * it, otherwise the event's.
	 *
	 * @param missing the coins still missing to the step, or less than 1 without a step
	 * @param paused  whether the hunt's time stands: no estimate then
	 * @return the time left in milliseconds, or -1 for none (paused, no rate yet, no step)
	 */
	static long timeLeftMillis(long missing, long sessionCoins, long sessionMillis, long eventCoins, long eventMillis, boolean paused) {
		if (paused || missing <= 0) {
			return -1L;
		}
		double rate = sessionMillis >= MIN_RATE_MILLIS ? perHour(sessionCoins, sessionMillis) : perHour(eventCoins, eventMillis);
		if (rate <= 0) {
			return -1L;
		}
		return Math.round(missing / rate * MILLIS_PER_HOUR);
	}

	/**
	 * The time left, worded coarsely: whole minutes below an hour, rounded up so it never says 0 ("about 40 m left"); then hours with one decimal
	 * ("about 2.5 h left"); from ten hours whole hours ("about 18 h left").
	 *
	 * @return the words, or "" for no estimate
	 */
	static String timeLeftText(long millis) {
		if (millis < 0) {
			return "";
		}
		long minutes = Math.max(1L, (millis + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE);
		if (minutes < MINUTES_PER_HOUR) {
			return "about " + minutes + " m left";
		}
		double hours = millis / MILLIS_PER_HOUR;
		if (hours >= WHOLE_HOURS) {
			return "about " + Math.round(hours) + " h left";
		}
		long tenths = Math.round(hours * TEN);
		return "about " + (tenths % TEN == 0 ? String.valueOf(tenths / TEN) : tenths / TEN + "." + tenths % TEN) + " h left";
	}
}
