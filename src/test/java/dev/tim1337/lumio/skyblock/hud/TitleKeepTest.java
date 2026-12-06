package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * A rare mob's title against what the server does to the game's title slot: its times packet (the game recomputes the time of the title that
 * shows from it) and its clear packet cut ours short, and ours shows again; a title text of the server's own is never covered.
 */
class TitleKeepTest {
	/** The player's own rare mob title shows three seconds (60 ticks). */
	private static final long OWN_MILLIS = 3_000L;
	/** Its fade out takes three ticks. */
	private static final long FADE_MILLIS = 150L;

	@Test
	void aTitleRunningItsCourseIsLeftAlone() {
		for (int tick = 0; tick < 60; tick++) {
			long left = OWN_MILLIS - tick * 50L;
			assertEquals(TitleKeep.Action.NOTHING, TitleKeep.decide(true, false, 60 - tick, left, FADE_MILLIS), "tick " + tick);
		}
	}

	@Test
	void aTimesPacketOfZeroCutsItAndItShowsAgain() {
		// the server's "0 0 0" right after the dig line: the game's time of our title is now 0, ours has nearly all of its three seconds left
		assertEquals(TitleKeep.Action.RESTORE, TitleKeep.decide(true, true, 0, OWN_MILLIS - 50L, FADE_MILLIS));
		// a shorter time than ours, not zero
		assertEquals(TitleKeep.Action.RESTORE, TitleKeep.decide(true, false, 10, OWN_MILLIS - 50L, FADE_MILLIS));
	}

	@Test
	void aClearPacketEmptiesTheSlotAndItShowsAgain() {
		assertEquals(TitleKeep.Action.RESTORE, TitleKeep.decide(false, true, 0, 1_500L, FADE_MILLIS));
	}

	@Test
	void aTitleOfTheServersOwnWins() {
		assertEquals(TitleKeep.Action.GIVE_UP, TitleKeep.decide(false, false, 70, 2_000L, FADE_MILLIS));
	}

	@Test
	void aTickOfRoundingIsNoCut() {
		assertEquals(TitleKeep.Action.NOTHING, TitleKeep.decide(true, false, 57, OWN_MILLIS, FADE_MILLIS));
	}

	@Test
	void aTitleThatSimplyEndedDoesNotFlashUpAgain() {
		// put between two ticks: the game's last tick comes up to a tick before the three seconds are over, and the slot is empty
		for (long early = 0; early <= 50L; early++) {
			for (int tick = 0; tick <= 60; tick++) {
				long left = OWN_MILLIS - tick * 50L + early;
				assertEquals(TitleKeep.Action.NOTHING, TitleKeep.decide(tick < 60, tick == 60, 60 - tick, left, FADE_MILLIS), tick + " ticks, " + early + " ms early");
			}
		}
	}

	@Test
	void aTitleInItsFadeOutIsNotShownAgain() {
		for (long left = 1; left <= FADE_MILLIS; left++) {
			assertEquals(TitleKeep.Action.NOTHING, TitleKeep.decide(true, true, 0, left, FADE_MILLIS), "the server's 0 0 0, " + left + " ms left");
			assertEquals(TitleKeep.Action.NOTHING, TitleKeep.decide(false, true, 0, left, FADE_MILLIS), "a clear packet, " + left + " ms left");
		}
		// before it, all of it still shows again
		assertEquals(TitleKeep.Action.RESTORE, TitleKeep.decide(true, true, 0, FADE_MILLIS + 51L, FADE_MILLIS));
		// the server's own title wins in the fade out as well
		assertEquals(TitleKeep.Action.GIVE_UP, TitleKeep.decide(false, false, 70, 100L, FADE_MILLIS));
	}
}
