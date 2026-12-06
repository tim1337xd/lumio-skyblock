package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The end of a title Lumio draws (2026-12-02: "at the end the title flickers briefly"): from its first weaker frame on it only grows weaker, at every
 * frame rate and whatever comes in between. Both lines are drawn with this one opacity. The title shows 60 ticks: 3 in, 54 to stay, 3 out.
 */
class TitleFadeTest {
	private static final int IN = 3;
	private static final int STAY = 54;
	private static final int OUT = 3;
	private static final int TICKS = IN + STAY + OUT;
	private static final double TICK_MILLIS = 50.0;

	@Test
	void itOnlyGrowsWeakerAtEveryFrameRate() {
		for (int rate : new int[] {10, 20, 24, 30, 59, 60, 75, 120, 144, 240, 500, 1000}) {
			for (int offset = 0; offset < 50; offset += 7) {
				TitleFade fade = new TitleFade();
				int before = -1;
				boolean out = false;
				for (int frame = 0; ; frame++) {
					double millis = offset + frame * 1000.0 / rate;
					int passed = (int) (millis / TICK_MILLIS);
					if (passed >= TICKS) {
						break;
					}
					int alpha = fade.alpha(TICKS - passed, (float) (millis / TICK_MILLIS - passed), IN, STAY, OUT, 1_000_000L + (long) millis);
					String at = rate + " fps, " + millis + " ms";
					out = fade.out();
					if (out) {
						assertTrue(before < 0 || alpha <= before, at + ": " + before + " to " + alpha);
						// no slower than the game's own fade, and no step larger than a frame's share of it (and the clocks' rounding)
						assertTrue(before - alpha <= 255.0 * 1000.0 / rate / (OUT * TICK_MILLIS) + 4, at + ": " + before + " to " + alpha);
					} else {
						assertTrue(alpha >= before, at + ": " + before + " to " + alpha + " before the fade out");
					}
					before = alpha;
				}
				assertTrue(rate < 20 || out, "the fade out was seen at " + rate + " fps");
			}
		}
	}

	@Test
	void aPartialTickPastTheLastOneIsStillNothing() {
		TitleFade fade = new TitleFade();
		fade.alpha(2, 0f, IN, STAY, OUT, 0);
		assertEquals(0, fade.alpha(1, 1f, IN, STAY, OUT, 100));
		assertEquals(0, fade.alpha(1, 1.4f, IN, STAY, OUT, 120));
		assertEquals(0, fade.alpha(0, 0f, IN, STAY, OUT, 100));
	}

	@Test
	void anotherTimeInTheFadeOutNeverBringsItBack() {
		// the server's times in the middle of the fade: the game would show it for another 20 ticks, or fade it in anew
		for (int[] times : new int[][] {{0, 20, 5}, {10, 70, 20}, {0, 1, 3}}) {
			TitleFade fade = new TitleFade();
			fade.alpha(3, 0.5f, IN, STAY, OUT, 0);
			int before = fade.alpha(2, 0.5f, IN, STAY, OUT, 50);
			assertTrue(before > 100 && before < 200, "half faded: " + before);
			int all = times[0] + times[1] + times[2];
			for (int millis = 55; millis <= 400; millis += 5) {
				int passed = (millis - 55) / 50;
				if (passed >= all) {
					break;
				}
				int alpha = fade.alpha(all - passed, (millis - 55) % 50 / 50f, times[0], times[1], times[2], millis);
				assertTrue(alpha <= before, "never stronger: " + before + " to " + alpha);
				assertTrue(millis < 125 || alpha == 0, "gone when its fade is over, not held: " + alpha);
				before = alpha;
			}
		}
	}

	@Test
	void aTitleCutBeforeItsEndAndShownAgainIsAtFullStrength() {
		TitleFade fade = new TitleFade();
		// the server's "0 0 3" while ours has a second left: a frame may fall into that fade before the title is put back
		assertTrue(fade.alpha(2, 0.5f, 0, 0, 3, 0) < 255);
		assertTrue(fade.out());
		fade.start();
		assertFalse(fade.out());
		assertEquals(255, fade.alpha(20, 0.5f, 0, 17, 3, 20));
	}

	@Test
	void aSecondTitleInTheFadeOutFadesInFromNothing() {
		TitleFade fade = new TitleFade();
		fade.alpha(2, 0.5f, IN, STAY, OUT, 0);
		fade.start();
		int before = fade.alpha(TICKS, 0f, IN, STAY, OUT, 10);
		assertEquals(0, before);
		for (int millis = 5; millis <= 160; millis += 5) {
			int alpha = fade.alpha(TICKS - millis / 50, millis % 50 / 50f, IN, STAY, OUT, 10 + millis);
			assertTrue(alpha >= before, before + " to " + alpha);
			before = alpha;
		}
		assertEquals(255, before);
	}
}
