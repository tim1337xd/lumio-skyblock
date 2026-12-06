package dev.tim1337.lumio.skyblock.profit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Totals beside the ring stay short. */
class ProfitTextTest {
	@Test
	void largeTotalsLoseADecimal() {
		assertEquals("+128.6M", ProfitText.total(128_580_000));
		assertEquals("+999.9M", ProfitText.total(999_900_000));
		assertEquals("+128.6B", ProfitText.total(128_580_000_000.0));
	}

	@Test
	void smallerTotalsStayAsTheyAre() {
		assertEquals("+1.43M", ProfitText.total(1_430_000));
		assertEquals("+78.0k", ProfitText.total(78_000));
		assertEquals("+12", ProfitText.total(12));
	}

	@Test
	void lossesKeepTheirSign() {
		assertEquals("-128.6M", ProfitText.total(-128_580_000));
	}

	@Test
	void countsShowAtMostThreeDigits() {
		assertEquals("0", ProfitText.count(0));
		assertEquals("999", ProfitText.count(999));
		assertEquals("1k", ProfitText.count(1_000));
		assertEquals("1.2k", ProfitText.count(1_234));
		assertEquals("1.9k", ProfitText.count(1_999), "cut, never more than there is");
		assertEquals("13k", ProfitText.count(13_456));
		assertEquals("130k", ProfitText.count(130_999));
		assertEquals("999k", ProfitText.count(999_999));
		assertEquals("1m", ProfitText.count(1_000_000));
		assertEquals("1.8m", ProfitText.count(1_850_000));
		assertEquals("13m", ProfitText.count(13_400_000));
		assertEquals("1.3b", ProfitText.count(1_300_000_000L));
		for (long value = 1; value < 999_000_000_000L; value = value * 7 / 3 + 1) {
			String text = ProfitText.count(value);
			assertTrue(text.chars().filter(Character::isDigit).count() <= 3, text);
		}
	}

	@Test
	void noTotalIsLongerThanSevenCharacters() {
		for (double value = 1; value < 9e11; value *= 3.7) {
			assertTrue(ProfitText.total(value).length() <= 7, ProfitText.total(value));
		}
	}
}
