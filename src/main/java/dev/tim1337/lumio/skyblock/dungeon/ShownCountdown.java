package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The countdown as shown over one blood mob's landing, frame by frame. It follows the predicted time left, but never runs backwards and never
 * jumps: when the prediction moves later (the skull fell behind), the shown time runs at half speed until it meets it; when the prediction moves
 * sooner (a late server tick came), it runs at up to double speed. Plain logic, tested without the game.
 */
public final class ShownCountdown {
	private static final long NANOS_PER_MILLI = 1_000_000L;
	/** Running at half speed, the shown time takes back at most half of each frame's time. */
	private static final int SLOWER_DIVISOR = 2;
	/** Running at double speed, the shown time catches up at most one frame's time more per frame. */
	private static final int FASTER_FACTOR = 1;
	/** A frame longer than this (a hitch, or the marker coming back into view) is taken as this long, so one frame never moves much. */
	private static final long LONGEST_FRAME_MILLIS = 250;

	private boolean started;
	private long shownMillis;
	private long lastNanos;

	/** Starts again for a new flight: its first frame shows its prediction as it is. */
	public void reset() {
		started = false;
	}

	/**
	 * @param targetMillis the time left as predicted now
	 * @param nowNanos     the frame's time ({@link System#nanoTime()})
	 * @return the time left to show in this frame: never more than the last frame's
	 */
	public long next(long targetMillis, long nowNanos) {
		if (!started) {
			started = true;
			shownMillis = targetMillis;
			lastNanos = nowNanos;
			return shownMillis;
		}
		long whole = Math.max(0, (nowNanos - lastNanos) / NANOS_PER_MILLI);
		// only whole milliseconds are used up, so very fast frames still add up
		lastNanos = whole > LONGEST_FRAME_MILLIS ? nowNanos : lastNanos + whole * NANOS_PER_MILLI;
		long elapsed = Math.min(LONGEST_FRAME_MILLIS, whole);
		long free = shownMillis - elapsed;
		long off = targetMillis - free;
		long correction = off > 0 ? Math.min(off, elapsed / SLOWER_DIVISOR) : Math.max(off, -elapsed * FASTER_FACTOR);
		shownMillis = Math.min(shownMillis, free + correction);
		return shownMillis;
	}
}
