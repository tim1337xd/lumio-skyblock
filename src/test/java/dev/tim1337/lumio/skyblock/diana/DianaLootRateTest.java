package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

/**
 * The loot panel's profit per hour in its Profit row (2026-12-01): the rule of the other profit trackers, the range's profit over its active time only;
 * a pause counts for nothing, Event and Session have their own time, All time shows a rate only with its time stored.
 */
class DianaLootRateTest {
	private static final long START = 1_000_000L;
	private static final long PAUSE_AFTER_MILLIS = 15_000L;
	private static final long STEP_MILLIS = 10_000L;
	private static final long HALF_HOUR_MILLIS = 30 * 60_000L;
	private static final long EVENT_START = 1_700_000_000_000L;
	private static final SkyBlockPrices.Mode MODE = SkyBlockPrices.Mode.BUY_ORDER;

	/** Digs every 10 s from a start for a while, as the ritual's actions; @return when the last one came */
	private static long hunt(DianaStats stats, long from, long millis) {
		long now = from;
		for (; now <= from + millis; now += STEP_MILLIS) {
			stats.tick(now, true, PAUSE_AFTER_MILLIS);
			stats.burrow(now);
		}
		return now - STEP_MILLIS;
	}

	@Test
	void aPauseLeavesTheRateAsItWas() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.since(EVENT_START);
		DianaStats stats = new DianaStats();
		// half an hour of digging, a 20 minute break, half an hour more: one hour of active time in 80 minutes
		long end = hunt(stats, START, HALF_HOUR_MILLIS);
		long back = end + 20 * 60_000L;
		stats.tick(end + PAUSE_AFTER_MILLIS + 1, true, PAUSE_AFTER_MILLIS);
		stats.tick(back - 1, true, PAUSE_AFTER_MILLIS);
		hunt(stats, back, HALF_HOUR_MILLIS);
		// the profit tracker gets the Diana time as its panel asks for it each tick
		tracker.addTime(stats.takeProfitMillis());
		tracker.addCoins(3_100_000);
		ProfitTracker.Bucket event = tracker.bucket(ProfitTracker.Range.SINCE_START);
		assertEquals(60 * 60_000L, event.activeMillis, "only the time between actions counts, never the break");
		assertEquals("3.1M / h", DianaLootPanel.rateText(event, MODE));
		assertEquals("3.1M / h", DianaLootPanel.rateText(tracker.bucket(ProfitTracker.Range.SESSION), MODE));
		// a long break and nothing gained: the rate stays where it was
		stats.tick(back + 3 * 60 * 60_000L, true, PAUSE_AFTER_MILLIS);
		tracker.addTime(stats.takeProfitMillis());
		assertEquals("3.1M / h", DianaLootPanel.rateText(event, MODE));
	}

	@Test
	void theRateReadsInTheOtherTrackersShortAmounts() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.addTime(4 * 60 * 60_000L);
		tracker.addCoins(12_400_000);
		ProfitTracker.Bucket session = tracker.bucket(ProfitTracker.Range.SESSION);
		assertEquals("12.4M", ProfitTracker.coins(session.total(MODE)));
		assertEquals("3.1M / h", DianaLootPanel.rateText(session, MODE));
		ProfitTracker big = new ProfitTracker();
		big.addTime(60 * 60_000L);
		big.addCoins(2_100_000_000);
		assertEquals("2.1B / h", DianaLootPanel.rateText(big.bucket(ProfitTracker.Range.SESSION), MODE));
		ProfitTracker small = new ProfitTracker();
		small.addTime(60 * 60_000L);
		small.addCoins(84_500);
		assertEquals("84.5k / h", DianaLootPanel.rateText(small.bucket(ProfitTracker.Range.SESSION), MODE));
	}

	@Test
	void noRateBeforeEnoughActiveTime() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.addCoins(500_000);
		assertEquals("", DianaLootPanel.rateText(tracker.bucket(ProfitTracker.Range.SESSION), MODE), "no time yet");
		tracker.addTime(5_000L);
		assertEquals("", DianaLootPanel.rateText(tracker.bucket(ProfitTracker.Range.SESSION), MODE), "too little time: the trackers show none");
		ProfitTracker nothing = new ProfitTracker();
		nothing.addTime(60 * 60_000L);
		assertEquals("", DianaLootPanel.rateText(nothing.bucket(ProfitTracker.Range.SESSION), MODE), "an hour without a gain: no \"0 / h\"");
	}

	/** The head's active time as DianaPanels4.png words it ("20 h 15 m"), in whole minutes. */
	@Test
	void theHeadWordsTheActiveTime() {
		assertEquals("20 h 15 m", DianaPanel.activeTime(20 * 60 + 15));
		assertEquals("1 h 0 m", DianaPanel.activeTime(60));
		assertEquals("42 m", DianaPanel.activeTime(42));
		assertEquals("0 m", DianaPanel.activeTime(0));
		assertEquals("0 m", DianaPanel.activeTime(-3));
	}

	/** The treasure's coins go into the tracker's Coins row and its profit. */
	@Test
	void treasureCoinsCountInTheProfit() {
		ProfitTracker tracker = new ProfitTracker();
		DianaChat.Line line = DianaChat.read("§6§lWow! §r§eYou dug out §r§650,000 coins§r§e!");
		tracker.addCoins(line.coins());
		tracker.addCoins(DianaChat.read("Wow! You dug out 10,000 coins!").coins());
		ProfitTracker.Bucket session = tracker.bucket(ProfitTracker.Range.SESSION);
		assertEquals("60k", ProfitTracker.coins(session.coins));
		assertEquals(60_000, session.total(MODE));
	}

	@Test
	void allTimeShowsARateOnlyWithItsTimeStored() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.addTime(2 * 60 * 60_000L);
		tracker.addCoins(6_000_000);
		JsonObject saved = tracker.toJson();
		ProfitTracker withTime = new ProfitTracker();
		withTime.replaceSaved(saved.deepCopy());
		assertEquals("3M / h", DianaLootPanel.rateText(withTime.bucket(ProfitTracker.Range.LIFETIME), MODE));
		// a stored all-time total without its time (kept before the time was): its rate is left out
		JsonObject withoutTime = saved.deepCopy();
		withoutTime.getAsJsonObject("lifetime").remove("active_ms");
		ProfitTracker old = new ProfitTracker();
		old.replaceSaved(withoutTime);
		assertEquals(6_000_000, old.bucket(ProfitTracker.Range.LIFETIME).total(MODE));
		assertEquals("", DianaLootPanel.rateText(old.bucket(ProfitTracker.Range.LIFETIME), MODE));
	}
}
