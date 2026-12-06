package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A remembered count's text is always the text made fresh, as the counts go up, down and back. */
class CountTextTest {
	private static final int[] COUNTS = {0, 9, 9, 39, -1, 0, 317, 9, Integer.MIN_VALUE, 99};

	@Test
	void numbersAndPrefixedNumbers() {
		CountText number = new CountText();
		CountText max = new CountText();
		for (int count : COUNTS) {
			assertEquals(String.valueOf(count), number.number(count));
			assertEquals("max " + count, max.prefixed("max ", count));
		}
		assertEquals("best 9", max.prefixed("best ", 9));
	}

	@Test
	void fractions() {
		CountText fraction = new CountText();
		for (int have : COUNTS) {
			for (int of : COUNTS) {
				assertEquals(have + "/" + (of > 0 ? String.valueOf(of) : "–"), fraction.fraction(have, of));
			}
		}
	}
}
