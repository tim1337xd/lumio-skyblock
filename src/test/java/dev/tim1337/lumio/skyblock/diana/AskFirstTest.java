package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Reset in the Diana panels' heads acts on the second click only, on the same button and in time. */
class AskFirstTest {
	private final AskFirst buttons = new AskFirst();

	@Test
	void theSecondClickInTimeActsOnce() {
		assertFalse(buttons.click(0, 1_000));
		assertTrue(buttons.asks(0, 1_000));
		assertTrue(buttons.click(0, 2_000));
		assertFalse(buttons.asks(0, 2_000));
		assertFalse(buttons.click(0, 2_100), "a third click asks anew");
	}

	@Test
	void tooLateItAsksAgain() {
		assertFalse(buttons.click(1, 0));
		assertFalse(buttons.asks(1, AskFirst.WAIT_MILLIS));
		assertFalse(buttons.click(1, AskFirst.WAIT_MILLIS));
		assertTrue(buttons.click(1, AskFirst.WAIT_MILLIS + 1));
	}

	@Test
	void anotherButtonIsAskedForItself() {
		assertFalse(buttons.click(0, 0));
		assertFalse(buttons.click(2, 100));
		assertFalse(buttons.asks(0, 100));
		assertFalse(buttons.click(0, 200));
		assertTrue(buttons.click(0, 300));
	}
}
