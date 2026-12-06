package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.Test;

/** Kept number texts are always the formatter's own text, whatever numbers share a slot; the profit and clock formatters read the same through it. */
class NumberTextsTest {
	@Test
	void alwaysTheFormattersText() {
		NumberTexts texts = new NumberTexts(value -> String.format(Locale.ROOT, "%,d", value));
		for (int round = 0; round < 3; round++) {
			// far more numbers than slots, so slots are shared and taken over
			for (long value = -5_000; value < 5_000; value += 37) {
				assertEquals(String.format(Locale.ROOT, "%,d", value), texts.of(value));
			}
			assertEquals(String.format(Locale.ROOT, "%,d", Long.MIN_VALUE), texts.of(Long.MIN_VALUE));
			assertEquals(String.format(Locale.ROOT, "%,d", Long.MAX_VALUE), texts.of(Long.MAX_VALUE));
		}
	}

	@Test
	void profitFormattersAsBefore() {
		for (int round = 0; round < 2; round++) {
			assertEquals("0s", ProfitTracker.time(0));
			assertEquals("0s", ProfitTracker.time(999));
			assertEquals("-1s", ProfitTracker.time(-1_500));
			assertEquals("1m 05s", ProfitTracker.time(65_000));
			assertEquals("1m 05s", ProfitTracker.time(65_999));
			assertEquals("1m 06s", ProfitTracker.time(66_000));
			assertEquals("1h 05m 09s", ProfitTracker.time(3_909_000));
			assertEquals("2d 1h", ProfitTracker.time(49L * 3_600_000L));
			assertEquals("1,234", ProfitTracker.coins(1_234.4));
			assertEquals("-12.3k", ProfitTracker.coins(-12_345));
			assertEquals("1.24M", ProfitTracker.coins(1_240_000));
			assertEquals("0", ProfitTracker.coins(-0.0));
			assertEquals("0", ProfitTracker.coins(Double.NaN));
			assertEquals("840/h", ProfitTracker.rate(840));
			assertEquals("84.5k/h", ProfitTracker.rate(84_500));
			assertEquals("1,240", ProfitTracker.count(1_240));
			assertEquals("125k", ProfitTracker.count(125_000));
			assertEquals("0:00", SkyBlockTime.clock(0));
			assertEquals("0:00", SkyBlockTime.clock(-5_000));
			assertEquals("0:01", SkyBlockTime.clock(1));
			assertEquals("0:01", SkyBlockTime.clock(1_000));
			assertEquals("0:02", SkyBlockTime.clock(1_001));
			assertEquals("4:07", SkyBlockTime.clock(247_000));
			assertEquals("1:05:20", SkyBlockTime.clock(3_920_000));
		}
	}
}
