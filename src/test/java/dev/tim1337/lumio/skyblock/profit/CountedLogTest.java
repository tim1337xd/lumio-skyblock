package dev.tim1337.lumio.skyblock.profit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** What a panel can have lost of an item: only at server changes it was counting the item before, at the rate it counted it then. */
class CountedLogTest {
	private static final String ROUGH = "ROUGH_PERIDOT_GEM";

	@Test
	void whatCanBeLostFollowsTheRateBeforeEachServerChange() {
		CountedLog log = new CountedLog();
		// 3,600 Rough every 30 s for two minutes, then a server change
		for (long at = 0; at < 120_000L; at += 30_000L) {
			log.add(null, ROUGH, 3_600L, at);
		}
		long change = 120_000L;
		// 14,400 in two minutes, over a lost window of 45 s
		assertEquals(14_400L * CountedLog.LOST_WINDOW_MILLIS / CountedLog.RATE_MILLIS, log.lostAtMost(ROUGH, new long[] {change}));
		assertEquals(0L, log.lostAtMost(ROUGH, new long[0]), "no server change: nothing lost, whatever the sack shows");
	}

	@Test
	void nothingAtAServerChangeWhileAnotherActivityWasOn() {
		CountedLog log = new CountedLog();
		log.add(null, ROUGH, 3_600L, 0L);
		// an hour later, farming, the player warps: the panel counted no Rough in the two minutes before
		assertEquals(0L, log.lostAtMost(ROUGH, new long[] {3_600_000L}));
		assertEquals(0L, log.lostAtMost("ENCHANTED_DIAMOND", new long[] {60_000L}), "an item it never counted, such as one bought");
	}
}
