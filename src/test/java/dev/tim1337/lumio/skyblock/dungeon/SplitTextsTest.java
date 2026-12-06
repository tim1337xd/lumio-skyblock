package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The Splits panel's remembered texts are always the texts made fresh, also when a row's value changes, comes back, or rows are added. */
class SplitTextsTest {
	@Test
	void timesAreTheFreshTexts() {
		SplitTexts texts = new SplitTexts();
		long[] values = {0, 31_400, 31_400, 72_050, 0, 3_599_990, 72_050, -5, 61_000};
		for (int frame = 0; frame < values.length; frame++) {
			for (int row = 0; row < 12; row++) {
				long millis = values[(frame + row) % values.length] + row * 10L;
				assertEquals(DungeonSplits.time(millis), texts.time(row, millis));
			}
		}
	}

	@Test
	void cellsAreTheFreshCells() {
		SplitTexts texts = new SplitTexts();
		long[] values = {0, 1_000, 40_000, 40_049, 40_100, 39_000, 120_000};
		long[] bests = {0, 40_000, 40_000, 39_000, 0};
		boolean[] flags = {false, true};
		for (int round = 0; round < 3; round++) {
			for (long value : values) {
				for (long best : bests) {
					for (boolean started : flags) {
						for (boolean done : flags) {
							for (int row = 0; row < 4; row++) {
								assertEquals(SplitBests.cell(value, best, started, done), texts.cell(row, value, best, started, done));
							}
						}
					}
				}
			}
		}
	}
}
