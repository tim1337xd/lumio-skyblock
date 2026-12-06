package dev.tim1337.lumio.skyblock.profit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;

import org.junit.jupiter.api.Test;

/** The kept texts of the profit panel's rows are always the texts made fresh, for floats, doubles and counts, as values move and come back. */
class DropTextsTest {
	@Test
	void valuesAreTheFreshTexts() {
		DropTexts texts = new DropTexts();
		float[] floats = {0f, -0f, 1f, 999.4f, 999.6f, 1_234.5f, 99_949f, 99_951f, 860_000f, 5_330_000f, 1.2e9f, -42_000f, Float.NaN};
		for (int round = 0; round < 3; round++) {
			for (float value : floats) {
				assertEquals(PanelKit.compact(value), texts.value(value));
			}
			// a spring moving: every frame another value
			for (float value = 0f; value < 200_000f; value += 1_337.7f) {
				assertEquals(PanelKit.compact(value), texts.value(value));
			}
			double[] doubles = {0.0, 12.5, 1_000.0, 34_200.4, 999_499.0, 999_501.0, 1.2e10, -7.0};
			for (double value : doubles) {
				assertEquals(PanelKit.compact(value), texts.value(value));
			}
		}
	}

	@Test
	void countsAreTheFreshTexts() {
		DropTexts texts = new DropTexts();
		long[] counts = {0, 1, 999, 1_000, 1_234, 99_999, 1_000_000, -5, Long.MAX_VALUE};
		for (int round = 0; round < 3; round++) {
			for (long count : counts) {
				assertEquals("×" + ProfitText.count(count), texts.count(count));
			}
			for (long count = 0; count < 100_000; count += 777) {
				assertEquals("×" + ProfitText.count(count), texts.count(count));
			}
		}
	}
}
