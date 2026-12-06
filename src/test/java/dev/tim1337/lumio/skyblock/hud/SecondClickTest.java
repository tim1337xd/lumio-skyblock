package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Nothing is removed by one click, nor by a second one that comes too late or after another click. */
class SecondClickTest {
	private static final long NOW = 1_000_000L;

	@Test
	void onlyTheSecondClickInTimeRuns() {
		SecondClick button = new SecondClick();
		assertFalse(button.asking(NOW));
		assertFalse(button.click(NOW), "the first click only asks");
		assertTrue(button.asking(NOW + 1));
		assertTrue(button.click(NOW + SecondClick.WAIT_MILLIS - 1));
		assertFalse(button.asking(NOW + SecondClick.WAIT_MILLIS - 1), "done: the next click asks again");
		assertFalse(button.click(NOW + SecondClick.WAIT_MILLIS));
	}

	@Test
	void aLateClickAsksAgainAndAnotherClickTakesTheQuestionBack() {
		SecondClick button = new SecondClick();
		button.click(NOW);
		assertFalse(button.click(NOW + SecondClick.WAIT_MILLIS), "too late: it asks again");
		button.forget();
		assertFalse(button.asking(NOW + SecondClick.WAIT_MILLIS + 1));
		assertFalse(button.click(NOW + SecondClick.WAIT_MILLIS + 1));
	}
}
