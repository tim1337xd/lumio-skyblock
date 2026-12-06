package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The crown's own time (2026-12-03): it runs while a crown that can take coins in is followed and the hunt goes on, its coins and its time belong
 * together, and coins from before it was counted never go into the rate.
 */
class CrownTimeTest {
	private static final long SECOND = 1_000L;
	private static final long MINUTE = 60 * SECOND;
	private static final long START = 1_000_000_000L;
	/** The event and all time as a build without the crown's own time saved them: 27.2M in 3 h 12 m of hunting. */
	private static final String OLD = "{\"event\": {\"key\": \"528\", \"started\": 5, \"active_ms\": 11520000, \"crown_coins\": 27200000},"
		+ " \"lifetime\": {\"active_ms\": 11520000, \"crown_coins\": 27200000}, \"past\": []}";

	private final DianaStats stats = new DianaStats();
	private final CrownCounter counter = new CrownCounter();
	private long now = START;
	private CrownReading worn;

	@BeforeEach
	void start() {
		stats.event("528", now);
	}

	@Test
	void itIsThePartOfTheActiveTimeWithTheCrownOn() {
		hunt(10, 0);
		worn = crown("a", 100);
		hunt(10, 1_000);
		assertTimes(20 * MINUTE, 10 * MINUTE, 10_000, 10_000);
	}

	@Test
	void takenOffAndPutOnBetweenTwoActionsCountsToTheSecond() {
		worn = crown("a", 100);
		tick();
		stats.acted(now);
		pass(10);
		worn = null;
		pass(20);
		worn = crown("a", 100);
		pass(5);
		stats.acted(now);
		assertEquals(35 * SECOND, event().activeMillis);
		// a look every second: each change is seen at the next one
		assertEquals(15 * SECOND, event().crownMillis);
	}

	@Test
	void thePauseCountsNothing() {
		worn = crown("a", 100);
		hunt(6, 1_000);
		pass(10);
		worn = null;
		pass(10);
		worn = crown("a", 6_100);
		// past "Pause after": the tail before it is gone, as in the active time
		pass(10 * 60);
		assertEquals(true, stats.paused());
		hunt(1, 1_000);
		assertTimes(7 * MINUTE, 7 * MINUTE, 7_000, 7_000);
	}

	@Test
	void anotherCrownGoesOnInTheSameTime() {
		worn = crown("a", 100);
		hunt(5, 1_000);
		worn = crown("b", 900_000_000L);
		hunt(5, 2_000);
		assertTimes(10 * MINUTE, 10 * MINUTE, 15_000, 15_000);
	}

	@Test
	void coinsGainedWhileNobodyLookedHaveNoTime() {
		worn = crown("a", 100);
		hunt(5, 1_000);
		// the module is off for a while, the crown takes in 80M, and is first put on again a while after the module is on again
		for (int i = 0; i < 600; i++) {
			now += SECOND;
			stats.tick(now, true, MINUTE);
			counter.away(stats, now);
			if (i % 10 == 0) {
				stats.acted(now);
			}
		}
		long before = event().crownMillis;
		worn = null;
		hunt(1, 0);
		assertEquals(before, event().crownMillis);
		worn = crown("a", 80_005_100L);
		hunt(5, 1_000);
		assertEquals(80_010_000L, event().crownCoins);
		assertEquals(10_000L, event().crownTimedCoins);
		assertEquals(10 * MINUTE, event().crownMillis, SECOND);
	}

	@Test
	void aFullCrownTakesNothingInSoItsTimeStands() {
		worn = crown("a", CrownReading.FULL - 1_000);
		hunt(1, 1_000);
		long filled = event().crownMillis;
		hunt(10, 0);
		assertEquals(1_000, event().crownTimedCoins);
		assertEquals(filled, event().crownMillis);
		assertEquals(11 * MINUTE, event().activeMillis);
	}

	@Test
	void anOldSaveShowsNoRateThenThatOfTheNewCoinsAlone() {
		stats.load(JsonParser.parseString(OLD).getAsJsonObject());
		stats.event("528", now);
		for (DianaStats.Scope scope : new DianaStats.Scope[] {DianaStats.Scope.EVENT, DianaStats.Scope.LIFETIME}) {
			assertArrayEquals(new String[] {"+27.2M", "-", "0", "0 m"}, DianaCrownPanel.rows(stats.counts(scope)));
		}
		worn = crown("a", 100);
		hunt(4, 200_000);
		assertEquals("-", DianaCrownPanel.rows(stats.counts(DianaStats.Scope.LIFETIME))[1]);
		hunt(2, 200_000);
		for (DianaStats.Scope scope : new DianaStats.Scope[] {DianaStats.Scope.EVENT, DianaStats.Scope.LIFETIME}) {
			assertArrayEquals(new String[] {"+28.4M", "12M", "0", "6 m"}, DianaCrownPanel.rows(stats.counts(scope)));
		}
		assertArrayEquals(new String[] {"+1.2M", "12M", "0", "6 m"}, DianaCrownPanel.rows(stats.counts(DianaStats.Scope.SESSION)));
	}

	@Test
	void aResetClearsTheTimeAndItsCoinsWithTheRange() {
		worn = crown("a", 100);
		hunt(6, 1_000);
		for (DianaStats.Scope scope : DianaStats.Scope.values()) {
			assertEquals(6 * MINUTE, stats.counts(scope).crownMillis);
			stats.reset(scope);
			assertEquals(0, stats.counts(scope).crownMillis);
			assertEquals(0, stats.counts(scope).crownTimedCoins);
			assertEquals(0, stats.counts(scope).crownCoins);
		}
		hunt(6, 1_000);
		assertTimes(6 * MINUTE, 6 * MINUTE, 6_000, 6_000);
	}

	@Test
	void theNextEventStartsAnewAndThePastOneKeepsIts() {
		worn = crown("a", 100);
		hunt(6, 1_000);
		stats.event("529", now);
		hunt(2, 1_000);
		assertEquals(2 * MINUTE, event().crownMillis);
		assertEquals(2_000, event().crownTimedCoins);
		assertEquals(6 * MINUTE, stats.past().getFirst().crownMillis);
		assertEquals(6_000, stats.past().getFirst().crownTimedCoins);
		assertEquals(8 * MINUTE, stats.counts(DianaStats.Scope.LIFETIME).crownMillis);
	}

	@Test
	void itIsSavedAndTwoPartsAdd() {
		worn = crown("a", 100);
		hunt(6, 1_000);
		JsonObject saved = stats.save();
		DianaStats loaded = new DianaStats();
		loaded.load(saved);
		assertEquals(6 * MINUTE, loaded.counts(DianaStats.Scope.EVENT).crownMillis);
		assertEquals(6_000, loaded.counts(DianaStats.Scope.EVENT).crownTimedCoins);
		// what was counted before the profile was known joins a profile's, also one from before the crown's own time
		loaded.merge(saved);
		assertEquals(12 * MINUTE, loaded.counts(DianaStats.Scope.LIFETIME).crownMillis);
		assertEquals(12_000, loaded.counts(DianaStats.Scope.EVENT).crownTimedCoins);
		loaded.load(JsonParser.parseString(OLD).getAsJsonObject());
		loaded.merge(saved);
		for (DianaStats.Scope scope : new DianaStats.Scope[] {DianaStats.Scope.EVENT, DianaStats.Scope.LIFETIME}) {
			assertEquals(27_206_000, loaded.counts(scope).crownCoins);
			assertEquals(6_000, loaded.counts(scope).crownTimedCoins);
			assertEquals(6 * MINUTE, loaded.counts(scope).crownMillis);
		}
	}

	/** A file with only one of the two keys (written by hand, or cut) starts the rate anew; a range without a crown writes neither. */
	@Test
	void onlyBothTogetherAreRead() {
		DianaCounts cut = DianaCounts.fromJson(JsonParser.parseString("{\"crown_coins\": 900, \"crown_timed_coins\": 900}").getAsJsonObject());
		assertEquals(900, cut.crownCoins);
		assertEquals(0, cut.crownTimedCoins);
		cut = DianaCounts.fromJson(JsonParser.parseString("{\"crown_coins\": 900, \"crown_ms\": 900}").getAsJsonObject());
		assertEquals(0, cut.crownMillis);
		assertFalse(cut.toJson().has("crown_ms"));
	}

	private DianaCounts event() {
		return stats.counts(DianaStats.Scope.EVENT);
	}

	private void assertTimes(long active, long crown, long coins, long timedCoins) {
		for (DianaStats.Scope scope : DianaStats.Scope.values()) {
			DianaCounts counts = stats.counts(scope);
			assertEquals(active, counts.activeMillis, scope + " active");
			assertEquals(crown, counts.crownMillis, scope + " crown");
			assertEquals(coins, counts.crownCoins, scope + " coins");
			assertEquals(timedCoins, counts.crownTimedCoins, scope + " timed coins");
		}
	}

	private static CrownReading crown(String uuid, long coins) {
		return new CrownReading(uuid, coins);
	}

	/** Hunts for minutes: an action every ten seconds, and once a minute the worn crown takes coins in. */
	private void hunt(int minutes, long coinsPerMinute) {
		tick();
		stats.acted(now);
		for (int i = 1; i <= minutes * 6; i++) {
			pass(10);
			stats.acted(now);
			if (i % 6 == 0 && coinsPerMinute > 0) {
				worn = crown(worn.uuid(), worn.coins() + coinsPerMinute);
				tick();
			}
		}
	}

	private void pass(int seconds) {
		for (int i = 0; i < seconds; i++) {
			now += SECOND;
			tick();
		}
	}

	private void tick() {
		stats.tick(now, true, MINUTE);
		counter.look(worn, stats, now);
	}
}
