package dev.tim1337.lumio.skyblock.diana;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CrownProgressTest {
	private static final long MINUTE = 60_000L;
	private static final long HOUR = 60 * MINUTE;

	@Test
	void theNextStepIsTheNextDigit() {
		assertEquals(1_000_000_000L, CrownProgress.nextStep(620_000_000L));
		assertEquals(10_000_000L, CrownProgress.nextStep(3_200_000L));
		assertEquals(10_000_000L, CrownProgress.nextStep(1_000_000L));
		assertEquals(1L, CrownProgress.nextStep(0L));
		assertEquals(-1L, CrownProgress.nextStep(1_000_000_000L));
	}

	@Test
	void thePercentageIsRoundedDownAndNeverFull() {
		assertEquals(62, CrownProgress.percent(620_000_000L, 1_000_000_000L));
		assertEquals(99, CrownProgress.percent(999_999_999L, 1_000_000_000L));
		assertEquals(0, CrownProgress.percent(9_000L, 10_000_000L));
		assertEquals(0.62f, CrownProgress.fraction(620_000_000L, 1_000_000_000L), 1e-6f);
	}

	@Test
	void theSessionsRateCountsFromFiveActiveMinutes() {
		// the session: 10M in 5 minutes (120M / h); the event: 10M in an hour
		long session = CrownProgress.timeLeftMillis(120_000_000L, 10_000_000L, 5 * MINUTE, 10_000_000L, HOUR, false);
		assertEquals(HOUR, session);
		// a minute short of five: the event's pace
		long event = CrownProgress.timeLeftMillis(120_000_000L, 10_000_000L, 5 * MINUTE - 1, 10_000_000L, HOUR, false);
		assertEquals(12 * HOUR, event);
	}

	@Test
	void pausedNoRateOrNoStepGiveNoEstimate() {
		assertEquals(-1L, CrownProgress.timeLeftMillis(1_000L, 10_000L, HOUR, 10_000L, HOUR, true));
		assertEquals(-1L, CrownProgress.timeLeftMillis(1_000L, 0L, HOUR, 0L, HOUR, false));
		assertEquals(-1L, CrownProgress.timeLeftMillis(1_000L, 0L, 0L, 5_000L, 5 * MINUTE - 1, false));
		assertEquals(-1L, CrownProgress.timeLeftMillis(0L, 10_000L, HOUR, 10_000L, HOUR, false));
		assertEquals("", CrownProgress.timeLeftText(-1L));
	}

	@Test
	void theCrownsCoinsCountInEveryRangeAndAreKept() {
		DianaStats stats = new DianaStats();
		stats.crown(12_300_000L, true);
		stats.crown(-5L, true);
		for (DianaStats.Scope scope : DianaStats.Scope.values()) {
			assertEquals(12_300_000L, stats.counts(scope).crownCoins);
		}
		DianaCounts again = DianaCounts.fromJson(stats.counts(DianaStats.Scope.EVENT).toJson());
		assertEquals(12_300_000L, again.crownCoins);
		stats.reset(DianaStats.Scope.SESSION);
		assertEquals(0L, stats.counts(DianaStats.Scope.SESSION).crownCoins);
	}

	@Test
	void eachRangeHasItsOwnRows() {
		DianaStats stats = new DianaStats();
		stats.crown(12_300_000L, true);
		stats.counts(DianaStats.Scope.SESSION).crownMillis = 30 * MINUTE;
		stats.counts(DianaStats.Scope.LIFETIME).crownMillis = 3 * HOUR;
		assertArrayEquals(new String[] {"+12.3M", "24.6M", "0", "30 m"}, DianaCrownPanel.rows(stats.counts(DianaStats.Scope.SESSION)));
		assertArrayEquals(new String[] {"+12.3M", "4.1M", "0", "3 h 0 m"}, DianaCrownPanel.rows(stats.counts(DianaStats.Scope.LIFETIME)));
	}

	/** A save from before the crown tracker has no crown coins: the range's kills show, its coins and its own time start at 0, without a rate. */
	@Test
	void anOldSaveShowsNoCrownCoins() {
		DianaCounts old = DianaCounts.fromJson(com.google.gson.JsonParser.parseString(
			"{\"burrows\": 900, \"active_ms\": 7200000, \"mobs\": {\"MINOTAUR\": 400}}").getAsJsonObject());
		assertArrayEquals(new String[] {"+0", "-", "400", "0 m"}, DianaCrownPanel.rows(old));
	}

	@Test
	void theTimeLeftIsWordedCoarsely() {
		assertEquals("about 1 m left", CrownProgress.timeLeftText(5_000L));
		assertEquals("about 41 m left", CrownProgress.timeLeftText(40 * MINUTE + 1));
		assertEquals("about 1 h left", CrownProgress.timeLeftText(59 * MINUTE + 30_000L));
		assertEquals("about 2.5 h left", CrownProgress.timeLeftText(150 * MINUTE));
		assertEquals("about 9.9 h left", CrownProgress.timeLeftText(9 * HOUR + 54 * MINUTE));
		assertEquals("about 10 h left", CrownProgress.timeLeftText(9 * HOUR + 58 * MINUTE));
		// the mockup: 380M to go at 21.0M per hour
		assertEquals("about 18 h left", CrownProgress.timeLeftText(CrownProgress.timeLeftMillis(380_000_000L, 21_000_000L, HOUR, 0L, 0L, false)));
	}
}
