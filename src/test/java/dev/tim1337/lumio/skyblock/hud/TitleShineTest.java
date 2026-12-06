package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * The titles' effects (2026-12-01): nothing flashes faster than three times a second, the band glides across once and rests, the rarest get the
 * stronger light and sparks, and the effect fades with the title as the game fades it.
 */
class TitleShineTest {
	/** Sampled every 5 ms over a long title. */
	private static final double STEP_SECONDS = 0.005;
	private static final double LONG_TITLE_SECONDS = 10;
	/** A flash: the light rises above the high mark from below the low one. */
	private static final double LOW = 0.15;
	private static final double HIGH = 0.4;

	/** @return the times (seconds) a light rises into a flash */
	private static List<Double> flashes(DoubleUnaryOperator light, double peak) {
		List<Double> at = new ArrayList<>();
		boolean low = true;
		for (double t = 0; t <= LONG_TITLE_SECONDS; t += STEP_SECONDS) {
			double value = light.applyAsDouble(t) / peak;
			if (low && value >= HIGH) {
				at.add(t);
				low = false;
			} else if (!low && value <= LOW) {
				low = true;
			}
		}
		return at;
	}

	/** @return the most flashes within any one second */
	private static int mostInASecond(List<Double> at) {
		int most = 0;
		for (int i = 0; i < at.size(); i++) {
			int within = 0;
			for (int j = i; j < at.size() && at.get(j) - at.get(i) < 1.0; j++) {
				within++;
			}
			most = Math.max(most, within);
		}
		return most;
	}

	@Test
	void nothingFlashesFasterThanThreeTimesASecond() {
		for (boolean strong : new boolean[] {false, true}) {
			for (float across = 0f; across <= 1f; across += 0.05f) {
				float place = across;
				List<Double> shimmer = flashes(t -> TitleShine.shimmer(place, (float) t, strong), strong ? TitleShine.SHIMMER_PEAK_STRONG : TitleShine.SHIMMER_PEAK);
				assertTrue(shimmer.size() <= 1, "the band passes each place once: " + shimmer);
				List<Double> gradient = flashes(t -> TitleShine.gradient(place, (float) t), 1);
				assertTrue(mostInASecond(gradient) <= TitleShine.MOST_FLASHES_PER_SECOND, "gradient at " + place + ": " + gradient);
			}
			for (int spark = 0; spark < TitleShine.sparks(TitleEffect.SPARKS, true); spark++) {
				int index = spark;
				List<Double> twinkles = flashes(t -> TitleShine.spark(index, (float) t), 1);
				assertTrue(mostInASecond(twinkles) <= TitleShine.MOST_FLASHES_PER_SECOND, "spark " + spark + ": " + twinkles);
				assertTrue(twinkles.size() > 1, "a spark twinkles on");
			}
		}
		assertTrue(1f / TitleShine.shortestSparkSeconds() <= TitleShine.MOST_FLASHES_PER_SECOND);
		assertTrue(1f / TitleShine.GRADIENT_PERIOD_SECONDS <= TitleShine.MOST_FLASHES_PER_SECOND);
	}

	@Test
	void theBandGlidesAcrossOnceThenRests() {
		assertEquals(0f, TitleShine.shimmer(0.5f, 0f, false), "it waits for the fade in");
		for (boolean strong : new boolean[] {false, true}) {
			float start = strong ? TitleShine.SHIMMER_START_STRONG_SECONDS : TitleShine.SHIMMER_START_SECONDS;
			float glide = strong ? TitleShine.SHIMMER_GLIDE_STRONG_SECONDS : TitleShine.SHIMMER_GLIDE_SECONDS;
			float middle = start + glide / 2;
			assertTrue(TitleShine.shimmer(0.5f, middle, strong) >= 0.95f, "halfway the word's middle is near white");
			assertEquals(0f, TitleShine.shimmer(0.1f, middle, strong), "and the far left is not lit");
			assertEquals(1f, TitleShine.glow(middle, strong), 0.01f, "the glow behind the word is at its strongest with it");
			for (float t = start + glide; t < LONG_TITLE_SECONDS; t += 0.1f) {
				assertEquals(0f, TitleShine.glow(t, strong), "the glow goes with the band");
				for (float across = 0f; across <= 1f; across += 0.1f) {
					assertEquals(0f, TitleShine.shimmer(across, t, strong), "rests after its one pass");
				}
			}
		}
		assertTrue(firstLit(0.1f) < firstLit(0.9f), "left before right");
	}

	@Test
	void theBandsBrightMiddleIsAFifthOfTheWord() {
		float middle = TitleShine.SHIMMER_START_SECONDS + TitleShine.SHIMMER_GLIDE_SECONDS / 2;
		int bright = 0;
		int places = 1000;
		for (int i = 0; i < places; i++) {
			if (TitleShine.shimmer(i / (float) places, middle, false) >= 0.9f) {
				bright++;
			}
		}
		assertTrue(bright >= places * 0.19 && bright <= places * 0.27, "near white over about a fifth: " + bright);
	}

	@Test
	void theRarestLettersPopInOneAfterTheOtherThenStand() {
		int letters = 15;
		assertEquals(0f, TitleShine.pop(0, letters, 0f), "nothing at first");
		assertTrue(TitleShine.pop(0, letters, 0.1f) > TitleShine.pop(4, letters, 0.1f), "the first before the later ones");
		float largest = 0f;
		for (float t = 0f; t < 1f; t += 0.005f) {
			largest = Math.max(largest, TitleShine.pop(0, letters, t));
		}
		assertTrue(largest > 1.05f && largest < 1.35f, "a little over its size on the way: " + largest);
		for (int count : new int[] {1, 2, letters, 40}) {
			for (int i = 0; i < count; i++) {
				assertEquals(1f, TitleShine.pop(i, count, TitleShine.SHIMMER_START_STRONG_SECONDS), "all stand before the band sets off");
			}
		}
	}

	@Test
	void noStarEverLiesOnTheLetters() {
		// the letters' box, from the middle of the name: half its height at the game's title size, for a short and a long name
		float half = 16f;
		for (float word : new float[] {60f, 160f, 320f}) {
			for (float arm : new float[] {TitleEffects.STAR_ARM, TitleEffects.STAR_ARM_STRONG}) {
				for (int i = 0; i < TitleShine.BURST_STRONG; i++) {
					float size = arm * TitleShine.burstSize(i);
					for (float t = 0f; t <= TitleShine.BURST_SECONDS; t += 0.01f) {
						float x = TitleShine.burstAcross(i) * word + TitleShine.burstBesidePx(i, t, size);
						float up = TitleShine.burstUpPx(i, t, size, half);
						assertTrue(x + size <= 0f || x - size >= word || up - size >= half, "burst star " + i + " at " + t + " s: " + x + ", " + up);
					}
				}
				for (int i = 0; i < TitleShine.SPARKS_STRONG; i++) {
					float size = arm * TitleShine.sparkSize(i);
					float x = TitleShine.sparkAcross(i) * word + TitleShine.sparkBesidePx(i);
					float below = TitleShine.sparkBelowTopPx(i);
					assertTrue(x + size <= 0f || x - size >= word || below + size <= 0f, "star " + i + ": " + x + ", " + below);
				}
			}
		}
	}

	@Test
	void theBurstComesOnceAndNeverFliesDown() {
		for (int i = 0; i < TitleShine.BURST_STRONG; i++) {
			float across = TitleShine.burstAcross(i);
			assertTrue(across >= 0f && across <= 1f);
			for (float t = 0f; t < TitleShine.BURST_SECONDS; t += 0.05f) {
				assertTrue(TitleShine.burstUpPx(i, t, TitleEffects.STAR_ARM, 16f) >= 0f, "away from the second line");
			}
		}
		assertEquals(1, flashes(t -> TitleShine.burstLight((float) t), 1).size(), "one burst");
		assertEquals(0f, TitleShine.burstLight(TitleShine.BURST_SECONDS));
		assertEquals(0, TitleShine.burst(TitleEffect.SHIMMER, false), "the plain Shimmer has no stars");
		assertTrue(TitleShine.burst(TitleEffect.SPARKS, false) > 0);
		assertTrue(TitleShine.burst(TitleEffect.SHIMMER, true) > 0, "the rarest get some with every effect");
	}

	private static float firstLit(float across) {
		for (float t = 0f; t < 2f; t += 0.01f) {
			if (TitleShine.shimmer(across, t, false) > 0.1f) {
				return t;
			}
		}
		return Float.MAX_VALUE;
	}

	@Test
	void theRarestGetSparksWithEveryEffect() {
		assertEquals(0, TitleShine.sparks(TitleEffect.OFF, true), "Off is the plain title");
		assertEquals(0, TitleShine.sparks(TitleEffect.SHIMMER, false));
		assertTrue(TitleShine.sparks(TitleEffect.SHIMMER, true) > 0);
		assertTrue(TitleShine.sparks(TitleEffect.GRADIENT, true) > 0);
		assertTrue(TitleShine.sparks(TitleEffect.SPARKS, true) > TitleShine.sparks(TitleEffect.SPARKS, false));
		for (int spark = 0; spark < TitleShine.sparks(TitleEffect.SPARKS, true); spark++) {
			assertTrue(TitleShine.sparkBelowTopPx(spark) < 36 || TitleShine.sparkAcross(spark) == 0f || TitleShine.sparkAcross(spark) == 1f,
				"below the name only at its sides, never on the second line");
		}
	}

	@Test
	void theEffectFadesAsTheGameFadesTheTitle() {
		// 3 ticks in, 54 to stay, 3 out: 60 ticks in all
		assertEquals(0, TitleShine.fadeAlpha(60, 0f, 3, 54, 3));
		assertEquals(85, TitleShine.fadeAlpha(59, 0f, 3, 54, 3));
		assertEquals(255, TitleShine.fadeAlpha(40, 0.5f, 3, 54, 3));
		assertEquals(170, TitleShine.fadeAlpha(2, 0f, 3, 54, 3));
		assertEquals(0, TitleShine.fadeAlpha(0, 0f, 3, 54, 3));
	}

	@Test
	void theStarsFadeOutWithTheLetters() {
		assertEquals(255, TitleShine.starFade(255), "no jump as the fade begins");
		assertEquals(0, TitleShine.starFade(0));
		for (int alpha = 1; alpha <= 255; alpha++) {
			assertTrue(TitleShine.starFade(alpha) >= TitleShine.starFade(alpha - 1));
			// three shapes over each other, as at a star's arms near its middle: about as strong as the letters
			double shape = TitleShine.starFade(alpha) / 255.0;
			double star = 1 - Math.pow(1 - shape, 3);
			assertTrue(star <= alpha / 255.0 + 0.2, alpha + ": " + star);
		}
	}

	@Test
	void theGradientsTwoTonesAreOfTheColor() {
		int pink = 0xFF55FF;
		int light = TitleShine.gradientLight(pink, false);
		assertTrue((light >> 8 & 0xFF) - (pink >> 8 & 0xFF) >= 100, "much lighter: toward white");
		assertEquals(pink, TitleShine.gradientDeep(pink, false));
		assertTrue((TitleShine.gradientDeep(pink, true) & 0xFF) < (pink & 0xFF), "the rarest: a little deeper too");
		assertEquals(0, TitleShine.gradient(0.3f, 0f), "it comes in softly");
	}
}
