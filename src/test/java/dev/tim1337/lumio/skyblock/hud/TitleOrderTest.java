package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The one queue of Lumio's titles: one at a time, several at once each shown briefly, an urgent one at once. */
class TitleOrderTest {
	private static final long LONG = 3_000;

	@Test
	void aTitleShowsAtOnceWhenNothingShows() {
		TitleOrder<String> order = new TitleOrder<>();
		TitleOrder.Showing<String> first = order.offer("Hyperion", LONG, false, 0);
		assertEquals("Hyperion", first.title());
		assertEquals(LONG, first.millis());
		// long after it is over the next one shows at once too
		assertNotNull(order.offer("Necron's Handle", LONG, false, LONG + 1));
	}

	@Test
	void severalAtOnceAreQueuedAndEachShowsBriefly() {
		TitleOrder<String> order = new TitleOrder<>();
		assertNotNull(order.offer("one", LONG, false, 0));
		assertNull(order.offer("two", LONG, false, 100), "waits instead of taking the first one's place");
		assertNull(order.offer("three", LONG, false, 200));
		assertEquals(2, order.waiting());
		// the first one stays for its brief moment, not its whole time
		assertNull(order.next(TitleOrder.BRIEF_MILLIS - 1));
		TitleOrder.Showing<String> two = order.next(TitleOrder.BRIEF_MILLIS);
		assertEquals("two", two.title());
		assertEquals(TitleOrder.BRIEF_MILLIS, two.millis(), "brief while another waits behind it");
		assertNull(order.next(2 * TitleOrder.BRIEF_MILLIS - 1));
		TitleOrder.Showing<String> three = order.next(2 * TitleOrder.BRIEF_MILLIS);
		assertEquals("three", three.title());
		assertEquals(LONG, three.millis(), "the last one keeps its whole time");
		assertNull(order.next(10 * LONG));
	}

	@Test
	void aTitleThatWasSeenLongEnoughGivesWayAtOnce() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("one", LONG, false, 0);
		assertNull(order.offer("two", LONG, false, 2_000));
		assertEquals("two", order.next(2_000).title());
	}

	@Test
	void anUrgentTitleShowsAtOnceAndWhatWaitsFollowsIt() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("drop", LONG, false, 0);
		assertNull(order.offer("another drop", LONG, false, 100));
		TitleOrder.Showing<String> urgent = order.offer("Use your ultimate now", 1_500, true, 200);
		assertEquals("Use your ultimate now", urgent.title());
		assertEquals(1_500, urgent.millis());
		assertNull(order.next(1_000), "the urgent one is not cut short by what waits");
		assertEquals("another drop", order.next(1_700).title());
	}

	@Test
	void aRareMobTitleShowsAtOnceOverALowerOne() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("Chimera", LONG, false, 0);
		assertNull(order.offer("Daedalus Stick", LONG, false, 100));
		TitleOrder.Showing<String> mob = order.offer("Minos Inquisitor", LONG, true, TitleOrder.Rank.OWN_RARE_MOB, 200);
		assertEquals("Minos Inquisitor", mob.title());
		assertEquals(LONG, mob.millis(), "its whole time: what waits is lower");
		assertNull(order.next(200 + LONG - 1));
		assertEquals("Daedalus Stick", order.next(200 + LONG).title());
		// a hint showing gives way to a higher title at once, urgent or not
		order.clear();
		order.offer("Warp Castle", LONG, true, TitleOrder.Rank.HINT, 0);
		assertEquals("Chimera", order.offer("Chimera", LONG, false, 100).title());
	}

	@Test
	void aLaterLowerTitleNeverWipesARareMobTitle() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("Sphinx", LONG, true, TitleOrder.Rank.OWN_RARE_MOB, 0);
		// a rare drop, an urgent warp hint and a dungeon-style urgent alert all wait, and none cuts it short
		assertNull(order.offer("Chimera", LONG, false, 100));
		assertNull(order.offer("Warp Castle", LONG, true, TitleOrder.Rank.HINT, 200));
		assertNull(order.offer("Alert", LONG, true, 300));
		assertNull(order.offer("King Minos from Friend", LONG, true, TitleOrder.Rank.SHARED_RARE_MOB, 400));
		assertEquals(4, order.waiting());
		assertNull(order.next(LONG - 1), "the rare mob keeps its whole time");
		// then the rest, highest rank first, the same rank in the order it came, each briefly while one of its rank waits
		TitleOrder.Showing<String> shared = order.next(LONG);
		assertEquals("King Minos from Friend", shared.title());
		assertEquals(LONG, shared.millis(), "only lower ones wait behind it");
		TitleOrder.Showing<String> chimera = order.next(2 * LONG);
		assertEquals("Chimera", chimera.title());
		assertEquals(TitleOrder.BRIEF_MILLIS, chimera.millis());
		assertEquals("Alert", order.next(2 * LONG + TitleOrder.BRIEF_MILLIS).title());
		assertEquals("Warp Castle", order.next(4 * LONG).title());
	}

	@Test
	void theOwnRareMobTakesThePlaceOfASharedOneButNotTheOtherWay() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("Manticore from Friend", LONG, true, TitleOrder.Rank.SHARED_RARE_MOB, 0);
		assertEquals("Minos Inquisitor", order.offer("Minos Inquisitor", LONG, true, TitleOrder.Rank.OWN_RARE_MOB, 100).title());
		assertNull(order.offer("Sphinx from Other", LONG, true, TitleOrder.Rank.SHARED_RARE_MOB, 200));
		assertNull(order.next(100 + LONG - 1));
		assertEquals("Sphinx from Other", order.next(100 + LONG).title());
		// two of the same rank: the newer shows at once, as urgent titles always did
		order.clear();
		order.offer("Sphinx", LONG, true, TitleOrder.Rank.OWN_RARE_MOB, 0);
		assertEquals("Manticore", order.offer("Manticore", LONG, true, TitleOrder.Rank.OWN_RARE_MOB, 100).title());
	}

	@Test
	void aFullQueueDropsItsLowestFirst() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("Sphinx", LONG, true, TitleOrder.Rank.OWN_RARE_MOB, 0);
		for (int i = 0; i < TitleOrder.MOST_WAITING; i++) {
			order.offer("hint " + i, LONG, false, TitleOrder.Rank.HINT, 1 + i);
		}
		assertNull(order.offer("Chimera", LONG, false, 100));
		assertEquals(TitleOrder.MOST_WAITING, order.waiting());
		assertEquals("Chimera", order.next(LONG).title(), "the drop kept its place, the oldest hint gave way");
		assertEquals("hint 1", order.next(10 * LONG).title());
	}

	@Test
	void theSameTitleWaitsOnlyOnceAndTheQueueIsBounded() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("showing", LONG, false, 0);
		order.offer("same", LONG, false, 1);
		order.offer("same", LONG, false, 2);
		assertEquals(1, order.waiting());
		for (int i = 0; i < 20; i++) {
			order.offer("drop " + i, LONG, false, 3 + i);
		}
		assertEquals(TitleOrder.MOST_WAITING, order.waiting());
		order.clear();
		assertEquals(0, order.waiting());
		assertNotNull(order.offer("after another world", LONG, false, 30));
	}

	/** The Diana warp title (2026-12-01): it stands while its advice does, gives way to every other title and never waits behind one. */
	@Test
	void aStandingHintGivesWayToEveryOtherTitleAndComesBack() {
		TitleOrder<String> order = new TitleOrder<>();
		long brief = 1_000;
		assertNotNull(order.standing("Warp Castle", brief, 0), "shows when nothing else does");
		assertTrue(order.shows("Warp Castle", 500));
		assertTrue(order.hintShows(500));
		// offered again, it stays
		assertNotNull(order.standing("Warp Castle", brief, 900));
		assertTrue(order.shows("Warp Castle", 1_800));
		// a usual title (a drop) takes its place at once; the hint does not wait behind it
		assertNotNull(order.offer("Daedalus Stick", LONG, false, 1_000));
		assertFalse(order.shows("Warp Castle", 1_100));
		assertNull(order.standing("Warp Castle", brief, 1_100));
		assertEquals(0, order.waiting());
		// once that one is over, it comes back
		assertNotNull(order.standing("Warp Castle", brief, 1_000 + LONG));
		// a rare mob's title as well
		assertNotNull(order.offer("Inquisitor", LONG, false, TitleOrder.Rank.OWN_RARE_MOB, 4_100));
		assertNull(order.standing("Warp Castle", brief, 4_200));
		// another warp's hint takes the place of the first one at once
		order.clear();
		order.standing("Warp Castle", brief, 0);
		assertNotNull(order.standing("Warp Hub", brief, 50));
		assertFalse(order.shows("Warp Castle", 60));
	}

	@Test
	void aStandingHintMakesRoomWhenItsAdviceIsGone() {
		TitleOrder<String> order = new TitleOrder<>();
		order.standing("Warp Castle", 1_000, 0);
		assertFalse(order.end("Warp Hub", 150, 100), "only the hint that shows");
		assertTrue(order.end("Warp Castle", 150, 100));
		assertTrue(order.shows("Warp Castle", 200), "fading");
		assertFalse(order.shows("Warp Castle", 250));
		assertNotNull(order.offer("Daedalus Stick", LONG, false, 260), "the next title shows at once");
	}

	@Test
	void aStandingHintNeverJumpsTheQueue() {
		TitleOrder<String> order = new TitleOrder<>();
		order.offer("one", LONG, false, 0);
		order.offer("two", LONG, false, 100);
		assertNull(order.standing("Warp Castle", 1_000, LONG + 1), "titles wait: they come first");
		assertEquals("two", order.next(LONG + 1).title());
	}
}
