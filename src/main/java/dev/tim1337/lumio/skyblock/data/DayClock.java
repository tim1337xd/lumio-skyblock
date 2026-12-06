package dev.tim1337.lumio.skyblock.data;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.LongSupplier;

/** The player's calendar day, for what is counted "today". The panels ask every frame, so it is worked out once a second. */
public final class DayClock {
	private static final long SECOND_MILLIS = 1_000L;

	private final LongSupplier millis;
	private long second = Long.MIN_VALUE;
	private String day = "";

	/** @param millis the time now, in epoch milliseconds */
	public DayClock(LongSupplier millis) {
		this.millis = millis;
	}

	/** @return the day now as it is saved: "2026-12-03" */
	public String today() {
		long now = millis.getAsLong();
		long nowSecond = Math.floorDiv(now, SECOND_MILLIS);
		if (nowSecond != second) {
			second = nowSecond;
			day = LocalDate.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()).toString();
		}
		return day;
	}
}
