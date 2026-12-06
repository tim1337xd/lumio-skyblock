package dev.tim1337.lumio.skyblock.diana;

/**
 * Turns the worn crown's readings into the coins it took in: the difference to the last reading of the same crown. The first reading of a crown,
 * another crown (another uuid) and an amount that went down (another copy of the crown, as on the Alpha network) only set the starting point and
 * count nothing. It also tells the numbers when the crown's own time runs ({@link DianaStats#crownFills}): while a crown that is not full is worn and
 * looked at. What a crown took in while nobody looked (the module off, Diana not active) still counts in its coins, but has no time and so never goes
 * into the rate. Plain logic, unit tested.
 */
final class CrownCounter {
	private String uuid = "";
	private long last = -1L;
	private CrownReading latest;
	/** Whether nobody looked for a while, until a worn crown was seen again: what it gained up to then has no time. */
	private boolean missed;

	/** Every tick while the crown is followed: counts what it gained, and its time runs while it can take in more. */
	void look(CrownReading worn, DianaStats stats, long now) {
		stats.crown(read(worn), !missed);
		if (worn != null) {
			missed = false;
		}
		stats.crownFills(worn != null && worn.coins() < CrownReading.FULL, now);
	}

	/** Every tick while it is not followed: its time stands. */
	void away(DianaStats stats, long now) {
		missed = true;
		stats.crownFills(false, now);
	}

	/** @return the coins gained since the last reading of the same crown, or 0 */
	long read(CrownReading reading) {
		if (reading == null) {
			return 0L;
		}
		latest = reading;
		boolean same = last >= 0 && reading.uuid().equals(uuid);
		long gained = same ? reading.coins() - last : 0L;
		uuid = reading.uuid();
		last = reading.coins();
		return Math.max(0L, gained);
	}

	/** @return the last crown read, worn now or before, or null when none was */
	CrownReading latest() {
		return latest;
	}
}
