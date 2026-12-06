package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** The range since a start (the Diana profit panel's "This event"): counted only while a start is set, begun afresh by a new start, kept with its start. */
class ProfitSinceStartTest {
	private static final long EVENT_START = 1_700_000_000_000L;

	@Test
	void countsOnlyFromItsStart() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.addCoins(100);
		assertEquals(0, tracker.bucket(ProfitTracker.Range.SINCE_START).coins);
		tracker.since(EVENT_START);
		tracker.addCoins(50);
		tracker.addEvent();
		tracker.addTime(60_000L);
		ProfitTracker.Bucket since = tracker.bucket(ProfitTracker.Range.SINCE_START);
		assertEquals(50, since.coins);
		assertEquals(1, since.events);
		assertEquals(60_000L, since.activeMillis);
		assertEquals(150, tracker.bucket(ProfitTracker.Range.LIFETIME).coins);
		// the same start goes on, a new one begins afresh
		tracker.since(EVENT_START);
		assertEquals(50, tracker.bucket(ProfitTracker.Range.SINCE_START).coins);
		tracker.since(EVENT_START + 1);
		assertTrue(tracker.bucket(ProfitTracker.Range.SINCE_START).isEmpty());
	}

	@Test
	void itIsSavedWithItsStart() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.since(EVENT_START);
		tracker.addCoins(75);
		ProfitTracker read = new ProfitTracker();
		read.replaceSaved(tracker.toJson());
		assertEquals(EVENT_START, read.sinceStart());
		assertEquals(75, read.bucket(ProfitTracker.Range.SINCE_START).coins);
		// what was counted before the profile was known, for the same start
		read.addSaved(tracker.toJson());
		assertEquals(150, read.bucket(ProfitTracker.Range.SINCE_START).coins);
		// a tracker without a start saves nothing of it
		assertTrue(!new ProfitTracker().toJson().has("since"));
	}

	@Test
	void theOtherPanelsKeepTheirThreeRanges() {
		assertEquals(List.of(ProfitTracker.Range.SESSION, ProfitTracker.Range.TODAY, ProfitTracker.Range.LIFETIME), ProfitTracker.Range.USUAL);
		assertEquals(ProfitTracker.Range.TODAY, ProfitTracker.Range.next(ProfitTracker.Range.USUAL, ProfitTracker.Range.SESSION, 1));
		assertEquals(ProfitTracker.Range.LIFETIME, ProfitTracker.Range.next(ProfitTracker.Range.USUAL, ProfitTracker.Range.SESSION, -1));
	}
}
