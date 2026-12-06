package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

/** The Diana trackers count per event, session and all time, keep past events, and count time only while hunting. */
class DianaStatsTest {
	private static final long NOW = 1_000_000L;

	@Test
	void sinceCountersCountUpAndGoBackToZero() {
		DianaStats stats = new DianaStats();
		stats.event("527", NOW);
		for (int i = 0; i < 5; i++) {
			stats.mob(DianaMob.MINOS_HUNTER, NOW);
		}
		stats.mob(DianaMob.MINOTAUR, NOW);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		DianaCounts event = stats.counts(DianaStats.Scope.EVENT);
		assertEquals(0, event.since(DianaCounts.Since.MOBS_SINCE_INQUISITOR));
		assertEquals(2, event.since(DianaCounts.Since.INQUISITORS_SINCE_CHIMERA));
		assertEquals(1, event.since(DianaCounts.Since.MINOTAURS_SINCE_STICK));
		stats.drop(DianaDrop.CHIMERA, false, -1, NOW);
		assertEquals(0, event.since(DianaCounts.Since.INQUISITORS_SINCE_CHIMERA));
		assertEquals(8, stats.counts(DianaStats.Scope.LIFETIME).mobs());
		assertEquals(1, stats.counts(DianaStats.Scope.SESSION).count(DianaDrop.CHIMERA));
	}

	@Test
	void aNewMayorStartsANewEventAndKeepsThePastOne() {
		DianaStats stats = new DianaStats();
		stats.event("527", NOW);
		stats.burrow(NOW);
		stats.event("527", NOW + 1);
		assertEquals(1, stats.counts(DianaStats.Scope.EVENT).burrows);
		stats.event("528", NOW + 2);
		assertEquals(0, stats.counts(DianaStats.Scope.EVENT).burrows);
		assertEquals(1, stats.past().size());
		assertEquals("527", stats.past().getFirst().key);
		// an empty event is no past event
		stats.event("529", NOW + 3);
		assertEquals(1, stats.past().size());
		assertEquals(1, stats.counts(DianaStats.Scope.LIFETIME).burrows);
	}

	@Test
	void timeCountsBetweenActionsAndAPauseLeavesTheRatesAsTheyWere() {
		long pause = 60_000;
		DianaStats stats = new DianaStats();
		stats.tick(NOW, true, pause);
		assertTrue(stats.paused(), "nothing done yet: paused");
		// an hour of digging: a burrow every 30 s
		for (int i = 0; i <= 120; i++) {
			stats.tick(NOW + i * 30_000L, true, pause);
			stats.burrow(NOW + i * 30_000L);
		}
		DianaCounts session = stats.counts(DianaStats.Scope.SESSION);
		assertEquals(3_600_000, session.activeMillis);
		long rate = session.burrowsPerHour();
		assertFalse(stats.paused());
		// standing still: past "Pause after" everything pauses, and neither those seconds nor the pause count
		long last = NOW + 120 * 30_000L;
		stats.tick(last + 59_000, true, pause);
		assertFalse(stats.paused());
		stats.tick(last + 61_000, true, pause);
		assertTrue(stats.paused());
		stats.tick(last + 900_000, true, pause);
		assertEquals(rate, session.burrowsPerHour(), "the rate is the same before and after the pause");
		assertEquals(3_600_000, session.activeMillis);
		// the first action resumes; the next one 30 s later counts again
		stats.burrow(last + 900_000);
		assertFalse(stats.paused());
		stats.burrow(last + 930_000);
		assertEquals(3_630_000, session.activeMillis);
		// leaving the ritual pauses at once
		stats.tick(last + 931_000, false, pause);
		assertTrue(stats.paused());
		stats.burrow(last + 940_000);
		assertEquals(3_630_000, session.activeMillis);
	}

	@Test
	void aSpadeAnywhereInTheInventoryKeepsDianaActive() {
		String[] slots = new String[36];
		assertFalse(DianaFeature.carriesSpade(slot -> slots[slot], slots.length));
		slots[0] = "ASPECT_OF_THE_END";
		slots[27] = "ANCESTRAL_SPADE";
		assertTrue(DianaFeature.carriesSpade(slot -> slots[slot], slots.length), "a spade in the backpack rows, not in the hand");
		slots[27] = "DEIFIC_SPADE";
		assertTrue(DianaFeature.carriesSpade(slot -> slots[slot], slots.length));
	}

	@Test
	void theFormerPauseWhenIdleCarriesOver() {
		assertEquals(60, DianaMobsPanel.pauseFromOld("ONE"));
		assertEquals(120, DianaMobsPanel.pauseFromOld("OFF"));
		assertEquals(120, DianaMobsPanel.pauseFromOld("TWO"));
		assertEquals(120, DianaMobsPanel.pauseFromOld("FIVE"));
	}

	@Test
	void theStoreKeepsEventLifetimeAndPastButNotTheSession() {
		DianaStats stats = new DianaStats();
		stats.event("527", NOW);
		stats.mob(DianaMob.SPHINX, NOW);
		stats.event("528", NOW);
		stats.burrow(NOW);
		JsonObject saved = stats.save();
		DianaStats read = new DianaStats();
		read.load(saved);
		assertEquals("528", read.counts(DianaStats.Scope.EVENT).key);
		assertEquals(1, read.counts(DianaStats.Scope.EVENT).burrows);
		assertEquals(1, read.counts(DianaStats.Scope.LIFETIME).count(DianaMob.SPHINX));
		assertEquals(1, read.past().size());
		assertTrue(read.counts(DianaStats.Scope.SESSION).empty());
		// counted before the profile was known: added to the profile's
		read.merge(saved);
		assertEquals(2, read.counts(DianaStats.Scope.EVENT).burrows);
		assertEquals(2, read.counts(DianaStats.Scope.LIFETIME).count(DianaMob.SPHINX));
	}

	@Test
	void brokenSavedValuesAreLeftOut() {
		DianaCounts counts = DianaCounts.fromJson(com.google.gson.JsonParser.parseString(
			"{\"burrows\": -4, \"mobs\": {\"MINOTAUR\": 3, \"NOT_A_MOB\": 9, \"SPHINX\": \"x\"}, \"key\": 527}").getAsJsonObject());
		assertEquals(0, counts.burrows);
		assertEquals(0, counts.mobs());
	}
}
