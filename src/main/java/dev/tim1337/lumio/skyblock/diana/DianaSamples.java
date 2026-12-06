package dev.tim1337.lumio.skyblock.diana;

/** Sample numbers for the HUD editor, shown while nothing was counted yet: an event of a few hours, as in the mockup. */
final class DianaSamples {
	private static final long[] MOBS = {412, 208, 171, 96, 41, 120, 88, 64, 6, 3, 2, 1};
	private static final long BURROWS = 1284;
	private static final long HOURS_MILLIS = 3 * 3_600_000L + 60_000L;
	private static final long EVENT_CROWN_COINS = 41_600_000L;
	private static final long SESSION_CROWN_COINS = 12_300_000L;
	private static final long SESSION_MILLIS = 35 * 60_000L;
	private static final long SESSION_MOBS = 612L;

	private DianaSamples() {
	}

	static DianaStats stats() {
		DianaStats stats = new DianaStats();
		DianaCounts event = stats.counts(DianaStats.Scope.EVENT);
		DianaMob[] all = DianaMob.all();
		for (int i = 0; i < all.length; i++) {
			event.mobs.put(all[i], MOBS[i]);
		}
		event.burrows = BURROWS;
		event.activeMillis = HOURS_MILLIS;
		event.since.put(DianaCounts.Since.MOBS_SINCE_INQUISITOR, 87L);
		event.since.put(DianaCounts.Since.MOBS_SINCE_SPHINX, 140L);
		event.since.put(DianaCounts.Since.MOBS_SINCE_MANTICORE, 260L);
		event.since.put(DianaCounts.Since.MOBS_SINCE_KING, 310L);
		event.sinceDrop.put(DianaDrop.CHIMERA, 4L);
		event.sinceDrop.put(DianaDrop.DAEDALUS_STICK, 112L);
		event.sinceDrop.put(DianaDrop.MINOS_RELIC, 23L);
		event.sinceDrop.put(DianaDrop.BRAIN_FOOD, 2L);
		event.sinceDrop.put(DianaDrop.LOOTING_VII, 3L);
		event.sinceDrop.put(DianaDrop.MANTI_CORE, 2L);
		event.sinceDrop.put(DianaDrop.FATEFUL_STINGER, 1L);
		event.sinceDrop.put(DianaDrop.SHIMMERING_WOOL, 1L);
		// the drops of the mockup
		event.drops.put(DianaDrop.CHIMERA, 2L);
		event.drops.put(DianaDrop.DAEDALUS_STICK, 3L);
		event.drops.put(DianaDrop.MINOS_RELIC, 1L);
		event.drops.put(DianaDrop.DWARF_TURTLE_SHELMET, 2L);
		event.drops.put(DianaDrop.GRIFFIN_FEATHER, 212L);
		event.lootShares.put(DianaDrop.CHIMERA, 1L);
		// loot share kills apart from the own ones: the Stats panel's "Chimera LS" reads its own number
		event.lootShareKills.put(DianaMob.MINOS_INQUISITOR, 5L);
		event.sinceShare.put(DianaDrop.CHIMERA, 2L);
		event.bestMagicFind.put(DianaDrop.CHIMERA, 412L);
		// the crown tracker's: the event's coins, and a session of 35 minutes (CrownTracker.png)
		event.crownCoins = EVENT_CROWN_COINS;
		event.crownTimedCoins = EVENT_CROWN_COINS;
		event.crownMillis = HOURS_MILLIS;
		DianaCounts session = stats.counts(DianaStats.Scope.SESSION);
		session.crownCoins = SESSION_CROWN_COINS;
		session.crownTimedCoins = SESSION_CROWN_COINS;
		session.activeMillis = SESSION_MILLIS;
		session.crownMillis = SESSION_MILLIS;
		session.mobs.put(all[0], SESSION_MOBS);
		return stats;
	}
}
