package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What reaches the sacks beyond the summaries: Pristine lines, the Rough of lost windows, and the check against the sack. */
class SackLedgerTest {
	private static final String ROUGH = "ROUGH_PERIDOT_GEM";
	private static final String FLAWED = "FLAWED_PERIDOT_GEM";

	/** Counts what the ledger passes on, as one tracker would. */
	private static final class Counted implements SackLedger.Out {
		final Map<String, Long> gains = new HashMap<>();
		final Map<String, Long> corrections = new HashMap<>();

		@Override
		public void gained(String id, long count) {
			gains.merge(id, count, Long::sum);
		}

		@Override
		public void corrected(String id, long count, long since) {
			corrections.merge(id, count, Long::sum);
		}
	}

	private final Counted out = new Counted();
	private final SackLedger ledger = new SackLedger(out);

	@Test
	void aPristineLineCountsAtOnceAndItsSummaryNotAgain() {
		ledger.pristine(FLAWED, 39, 0L);
		assertEquals(39L, out.gains.get(FLAWED));
		// the summary names those 39 and 5 more (a chest's): only the 5 are new
		Map<String, Long> covered = ledger.summary(Map.of(FLAWED, 44L, ROUGH, 250L), 30_000L);
		assertEquals(39L, covered.get(FLAWED));
		assertEquals(null, covered.get(ROUGH));
	}

	@Test
	void flawedLandingInTheInventoryRightAfterItsLineCountsOnce() {
		ledger.pristine(FLAWED, 26, 0L);
		assertEquals(0L, ledger.landed(FLAWED, 26, 1_000L), "the line counted them");
		assertEquals(10L, ledger.landed(FLAWED, 10, 2_000L), "more than the line said are new");
		// and no lost window is made of them
		ledger.summary(Map.of(FLAWED, 600L, ROUGH, 3_600L), 3_000L);
		ledger.tick(60_000L);
		assertEquals(null, out.gains.get(ROUGH));
	}

	@Test
	void theRoughOfALostWindowIsEstimatedFromThePristineLines() {
		// a full window: 600 Flawed by Pristine, its summary 600 Flawed and 3,600 Rough
		ledger.pristine(FLAWED, 600, 0L);
		ledger.summary(Map.of(FLAWED, 600L, ROUGH, 3_600L), 30_000L);
		// then a window lost to a server change: 400 Flawed by Pristine and no summary of them
		ledger.pristine(FLAWED, 400, 40_000L);
		ledger.tick(70_000L);
		assertEquals(null, out.gains.get(ROUGH), "still waiting for a summary");
		ledger.tick(81_000L);
		assertEquals(2_400L, out.gains.get(ROUGH), "400 Flawed at 6 Rough each");
		assertEquals(1_000L, out.gains.get(FLAWED));
	}

	@Test
	void noPristineLinesNoEstimate() {
		ledger.summary(Map.of(FLAWED, 600L, ROUGH, 3_600L), 0L);
		ledger.tick(100_000L);
		assertTrue(out.gains.isEmpty());
	}

	@Test
	void theSackCheckCountsWhatTheSummariesMissed() {
		ledger.read(Map.of(ROUGH, 1_000L, FLAWED, 100L), 0L, true);
		ledger.summary(Map.of(ROUGH, 3_000L), 30_000L);
		ledger.read(Map.of(ROUGH, 5_000L, FLAWED, 100L), 60_000L, true);
		assertEquals(1_000L, out.corrections.get(ROUGH), "4,000 more, 3,000 of them said");
		assertEquals(null, out.corrections.get(FLAWED), "nothing missed");
	}

	@Test
	void anEstimateTooHighIsTakenBackButNoUnexplainedLoss() {
		ledger.read(Map.of(ROUGH, 1_000L), 0L, true);
		ledger.pristine(FLAWED, 600, 1_000L);
		ledger.summary(Map.of(FLAWED, 600L, ROUGH, 3_600L), 30_000L);
		ledger.pristine(FLAWED, 400, 40_000L);
		ledger.tick(81_000L);
		// believed: 1,000 read, 3,600 said and 2,400 estimated; the sack shows 6,600, 400 less than that
		ledger.read(Map.of(ROUGH, 6_600L), 90_000L, true);
		assertEquals(-400L, out.corrections.get(ROUGH), "the estimate was 400 too high");
		// a loss beyond what was estimated is not explained: nothing taken
		ledger.summary(Map.of(ROUGH, 3_000L), 120_000L);
		ledger.read(Map.of(ROUGH, 6_600L), 150_000L, true);
		assertEquals(-400L, out.corrections.get(ROUGH));
	}

	@Test
	void anItemMovedIsNotChecked() {
		ledger.read(Map.of(ROUGH, 1_000L), 0L, true);
		ledger.touched(ROUGH);
		ledger.read(Map.of(ROUGH, 9_000L), 60_000L, true);
		assertTrue(out.corrections.isEmpty(), "it moved between the inventory and the sacks");
		// read anew: the next check counts from there
		ledger.read(Map.of(ROUGH, 9_500L), 90_000L, true);
		assertEquals(500L, out.corrections.get(ROUGH));
	}

	@Test
	void itemsTakenOutWhileTheMenuIsOpenAreNoLossAndTheirLateSummaryNoGain() {
		ledger.read(Map.of(ROUGH, 5_000L), 0L, true);
		// the player takes 640 out in the open menu
		ledger.read(Map.of(ROUGH, 4_360L), 2_000L, false);
		assertTrue(out.corrections.isEmpty());
		// its summary comes late
		ledger.summary(Map.of(ROUGH, -640L), 30_000L);
		ledger.read(Map.of(ROUGH, 4_360L), 60_000L, true);
		assertTrue(out.corrections.isEmpty(), "not a gain of 640");
	}

	@Test
	void aCorpsesLootThatReachedTheSackUnsaidIsNotCountedAgain() {
		ledger.read(Map.of("FINE_PERIDOT_GEM", 5L), 0L, true);
		ledger.counted("FINE_PERIDOT_GEM", 1);
		ledger.read(Map.of("FINE_PERIDOT_GEM", 7L), 60_000L, true);
		assertEquals(1L, out.corrections.get("FINE_PERIDOT_GEM"), "two more, one of them the corpse's");
	}

	@Test
	void aBazaarOrderClaimedIntoTheSackIsNoGain() {
		ledger.read(Map.of(ROUGH, 1_000L, "HARD_STONE", 50L), 0L, true);
		// a buy order claimed (its summary lost at a server change), then the sack opened
		ledger.foreign(20_000L);
		ledger.read(Map.of(ROUGH, 65_000L), 60_000L, true);
		assertTrue(out.corrections.isEmpty(), "64,000 bought are no gain");
		// another sack read after it: still no check across the claim
		ledger.read(Map.of("HARD_STONE", 9_050L), 70_000L, true);
		assertTrue(out.corrections.isEmpty());
		// from these readings on the check counts again
		ledger.read(Map.of(ROUGH, 65_100L), 120_000L, true);
		assertEquals(100L, out.corrections.get(ROUGH));
	}

	@Test
	void aTradeOrAnAuctionLikewise() {
		ledger.read(Map.of(ROUGH, 1_000L), 0L, true);
		ledger.foreign(5_000L);
		ledger.read(Map.of(ROUGH, 3_000L), 60_000L, true);
		assertTrue(out.corrections.isEmpty());
	}

	@Test
	void itemsFromAChestABackpackOrTheEnderChestPassTheInventoryAndAreNotChecked() {
		ledger.read(Map.of(ROUGH, 1_000L), 0L, true);
		// taken out of the Ender Chest into the inventory, then put into the sack
		ledger.touched(ROUGH);
		ledger.read(Map.of(ROUGH, 2_000L), 60_000L, true);
		assertTrue(out.corrections.isEmpty());
	}

	@Test
	void aSackFirstOpenedAfterHoursIsOnlyReadAnew() {
		ledger.read(Map.of(ROUGH, 1_000L), 0L, true);
		ledger.read(Map.of(ROUGH, 90_000L), SackLedger.MOST_CHECKED_MILLIS + 1, true);
		assertTrue(out.corrections.isEmpty(), "too much can have come and gone");
		// and a sack never read in this game is only read
		new SackLedger(out).read(Map.of(ROUGH, 5_000L), 0L, true);
		assertTrue(out.corrections.isEmpty());
	}

	@Test
	void eachTrackerGetsNoMoreThanItCanHaveLost() {
		// mining counted 800 and could have lost 500 at its server changes; a tracker of another activity counted 200 but lost nothing there
		assertArrayEquals(new long[] {500L, 0L}, SackLedger.shares(1_000L, new long[] {800L, 200L}, new long[] {500L, 0L}));
		// in proportion while within it, what rounding leaves to the one that counted most
		assertArrayEquals(new long[] {67L, 33L}, SackLedger.shares(100L, new long[] {2L, 1L}, new long[] {1_000L, 1_000L}));
		// no one counted the item: no one's
		assertArrayEquals(new long[] {0L, 0L}, SackLedger.shares(500L, new long[] {0L, 0L}, new long[] {1_000L, 1_000L}));
		// an estimate taken back leaves the trackers in proportion
		assertArrayEquals(new long[] {-200L, -100L}, SackLedger.shares(-300L, new long[] {600L, 300L}, new long[] {0L, 0L}));
	}

	@Test
	void anotherProfileStartsAfresh() {
		ledger.read(Map.of(ROUGH, 1_000L), 0L, true);
		ledger.reset();
		ledger.read(Map.of(ROUGH, 50_000L), 60_000L, true);
		assertTrue(out.corrections.isEmpty());
	}

	@Test
	void theSackMenuShowsTiersAndStoredCounts() {
		Map<String, Long> counts = SackMenu.counts(List.of(
			new SackMenu.Item("Peridot Gemstones", List.of("Gemstones", "", " Rough: 174,636 (174,636)", " Flawed: 31,573 (2,525,840)", " Fine: 5 (32,000)", "",
				"Stored: 2,732,476/19.7M")),
			new SackMenu.Item("Hard Stone", List.of("Stored: 1,017,430/2.5M")),
			new SackMenu.Item("Gemstones Sack", List.of("Stored: 1/2")),
			new SackMenu.Item("Close", List.of())),
			name -> name.equals("Hard Stone") ? "HARD_STONE" : null);
		assertEquals(Map.of(ROUGH, 174_636L, FLAWED, 31_573L, "FINE_PERIDOT_GEM", 5L, "HARD_STONE", 1_017_430L), counts);
		assertTrue(SackMenu.is("Gemstones Sack"));
		assertTrue(SackMenu.is("Sack of Sacks"));
	}
}
