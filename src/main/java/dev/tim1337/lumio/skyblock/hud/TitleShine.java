package dev.tim1337.lumio.skyblock.hud;

/**
 * The light of a title's effect over time, without the game ({@link TitleEffect}, drawn by {@link TitleEffects}): how bright the shimmer's band is
 * at a place of the word and the glow behind it, how far the gradient leans to its light tone, where each star is and how bright, how large each
 * letter is while the letters pop in, and the title's fade as the game computes it. A place across the word is a fraction, 0 at its left edge and 1
 * at its right; time is in seconds since the title showed.
 * <p>
 * Made clearly stronger on 2026-12-02 (the first version was hardly seen): a wide, near white band, two tones far apart, larger stars with a burst.
 * Nothing flashes faster than three times a second: the band passes each place once, the gradient's wave takes more than a second, and each star
 * twinkles once in more than a second. Plain logic, unit tested.
 */
public final class TitleShine {
	/** The most times a second any place may light up and go dark again. */
	public static final int MOST_FLASHES_PER_SECOND = 3;

	/** The band waits for the fade in (for the rarest until the letters have popped in), then glides across the word once, and rests. */
	static final float SHIMMER_START_SECONDS = 0.25f;
	static final float SHIMMER_START_STRONG_SECONDS = 0.7f;
	static final float SHIMMER_GLIDE_SECONDS = 1.1f;
	static final float SHIMMER_GLIDE_STRONG_SECONDS = 1.2f;
	/** Half of the band's full bright middle, as a share of the word (about a fifth of it in all), and the soft edge at each side of it. */
	static final float BAND_CORE = 0.1f;
	static final float BAND_CORE_STRONG = 0.12f;
	static final float BAND_EDGE = 0.08f;
	/** How far toward white the band's middle goes. */
	static final float SHIMMER_PEAK = 0.95f;
	static final float SHIMMER_PEAK_STRONG = 1f;

	/** The gradient's wave: one round in this long, this much of it over the word; it comes in over the first moment. */
	static final float GRADIENT_PERIOD_SECONDS = 1.4f;
	static final float GRADIENT_SPAN = 1f;
	static final float GRADIENT_IN_SECONDS = 0.3f;
	/** How far toward white the gradient's light tone goes, and how far toward black its deep one, for the rarest. */
	static final float GRADIENT_LIGHT = 0.8f;
	static final float GRADIENT_LIGHT_STRONG = 0.88f;
	static final float GRADIENT_DEEP_STRONG = 0.18f;

	/** The letters' pop-in (the rarest): each starts this long after the one before it, all within the spread, and takes this long. */
	static final float POP_STEP_SECONDS = 0.035f;
	static final float POP_SPREAD_SECONDS = 0.4f;
	static final float POP_SECONDS = 0.28f;
	/** How far a letter grows over its size before it settles (the strength of the ease's overshoot). */
	private static final float POP_OVERSHOOT = 2.6f;

	/**
	 * The stars that keep twinkling around the word: where each stands (the share of the word across, then pixels beside it and below the top of
	 * the letters, at the game's title size), how long one twinkle takes and when it starts. Above the word and at its sides only, so none ever
	 * touches the second line.
	 */
	private static final float[] SPARK_ACROSS = {0f, 1f, 0.22f, 0.78f, 1f, 0f, 0.5f, 0.92f, 0.08f, 0.64f};
	private static final int[] SPARK_BESIDE_PX = {-20, 20, 0, 0, 34, -36, 0, 0, 0, 0};
	private static final int[] SPARK_BELOW_TOP_PX = {4, 0, -15, -20, 22, 24, -26, -13, -22, -14};
	private static final float[] SPARK_PERIOD_SECONDS = {1.5f, 1.8f, 1.3f, 2.0f, 1.6f, 1.4f, 1.9f, 1.7f, 1.45f, 1.65f};
	private static final float[] SPARK_DELAY_SECONDS = {0.4f, 0.6f, 0.35f, 0.9f, 0.5f, 1.1f, 0.5f, 0.75f, 0.8f, 1.0f};
	/** How large each is, as a share of the largest. */
	private static final float[] SPARK_SIZE = {1f, 0.85f, 0.7f, 1f, 0.65f, 0.7f, 0.8f, 0.6f, 0.75f, 0.6f};
	/** How many twinkle: the Sparks effect, then the rarest's; with the other effects only the rarest get a few. */
	static final int SPARKS = 8;
	static final int SPARKS_STRONG = 10;
	static final int SPARKS_ADDED_STRONG = 5;

	/** The burst when the title shows: this many stars fly out from the word and are gone after this long, each once. */
	static final int BURST = 16;
	static final int BURST_STRONG = 22;
	static final int BURST_ADDED_STRONG = 10;
	static final float BURST_SECONDS = 0.8f;
	private static final float BURST_FADE_IN = 0.12f;
	/** The burst's stars start this far off the letters and fly on, up to this much farther; every so many-th one leaves at a side of the word. */
	private static final int BURST_GAP_PX = 2;
	private static final int BURST_UP_PX = 12;
	private static final int BURST_UP_MORE_PX = 46;
	private static final int BURST_SIDE_PX = 60;
	private static final int BURST_SIDE_EVERY = 4;
	/** How far a star at a side rises at most: from the letters' middle to their top. */
	private static final int BURST_SIDE_RISE_PX = 22;
	/** Spread the burst's stars evenly without a pattern: across, up and in size each by a step of its own, so the three never go together. */
	private static final float SCATTER_ACROSS = 0.618034f;
	private static final float SCATTER_UP = 0.754878f;
	private static final float SCATTER_SIZE = 0.569840f;

	private static final int OPAQUE = 255;

	private TitleShine() {
	}

	/** @return how many stars keep twinkling around a title with this effect */
	public static int sparks(TitleEffect effect, boolean strong) {
		return switch (effect) {
			case OFF -> 0;
			case SPARKS -> strong ? SPARKS_STRONG : SPARKS;
			case SHIMMER, GRADIENT -> strong ? SPARKS_ADDED_STRONG : 0;
		};
	}

	/** @return how many stars burst out of a title with this effect as it shows */
	public static int burst(TitleEffect effect, boolean strong) {
		return switch (effect) {
			case OFF -> 0;
			case SPARKS -> strong ? BURST_STRONG : BURST;
			case SHIMMER, GRADIENT -> strong ? BURST_ADDED_STRONG : 0;
		};
	}

	/** @return how far the band is on its way, 0 to 1, or -1 before it sets off and once it rests */
	private static float glide(float seconds, boolean strong) {
		float start = strong ? SHIMMER_START_STRONG_SECONDS : SHIMMER_START_SECONDS;
		float progress = (seconds - start) / (strong ? SHIMMER_GLIDE_STRONG_SECONDS : SHIMMER_GLIDE_SECONDS);
		return progress <= 0f || progress >= 1f ? -1f : progress;
	}

	/** @return half the band's width with its soft edge, as a share of the word */
	static float bandReach(boolean strong) {
		return (strong ? BAND_CORE_STRONG : BAND_CORE) + BAND_EDGE;
	}

	/** @return where the band's middle is across the word now; it starts and ends off the word. Far off it while no band glides. */
	public static float bandMiddle(float seconds, boolean strong) {
		float progress = glide(seconds, strong);
		if (progress < 0f) {
			return -10f;
		}
		// half eased: it sets off and settles softly, and still crosses the letters at an even pace
		float eased = (progress + progress * progress * (3f - 2f * progress)) / 2f;
		float reach = bandReach(strong);
		return -reach + (1f + 2f * reach) * eased;
	}

	/** @return how far toward white the shimmer's band brightens this place now, 0 where and when it is not */
	public static float shimmer(float across, float seconds, boolean strong) {
		float beyondCore = Math.abs(across - bandMiddle(seconds, strong)) - (strong ? BAND_CORE_STRONG : BAND_CORE);
		if (beyondCore >= BAND_EDGE) {
			return 0f;
		}
		float light = beyondCore <= 0f ? 1f : (float) (0.5 + 0.5 * Math.cos(Math.PI * beyondCore / BAND_EDGE));
		return light * (strong ? SHIMMER_PEAK_STRONG : SHIMMER_PEAK);
	}

	/** @return how strong the soft glow behind the word is now, 0 to 1: it rises and falls once, with the band's way across */
	public static float glow(float seconds, boolean strong) {
		float progress = glide(seconds, strong);
		return progress < 0f ? 0f : (float) Math.sin(Math.PI * progress);
	}

	/** @return how far the gradient leans to its light tone at this place now, 0 to 1 */
	public static float gradient(float across, float seconds) {
		float wave = (float) (0.5 + 0.5 * Math.sin(2 * Math.PI * (across * GRADIENT_SPAN - seconds / GRADIENT_PERIOD_SECONDS)));
		return wave * Math.clamp(seconds / GRADIENT_IN_SECONDS, 0f, 1f);
	}

	/** @return the gradient's light tone of a color */
	public static int gradientLight(int rgb, boolean strong) {
		return mix(rgb, 0xFFFFFF, strong ? GRADIENT_LIGHT_STRONG : GRADIENT_LIGHT);
	}

	/** @return the gradient's deep tone of a color: the color itself, a little deeper for the rarest */
	public static int gradientDeep(int rgb, boolean strong) {
		return strong ? mix(rgb, 0x000000, GRADIENT_DEEP_STRONG) : rgb;
	}

	/**
	 * @return how large a letter is while the letters pop in one after the other, as a share of its size: 0 before its turn, a little over 1 on its
	 *         way, then 1
	 */
	public static float pop(int letter, int letters, float seconds) {
		float step = letters < 2 ? 0f : Math.min(POP_STEP_SECONDS, POP_SPREAD_SECONDS / (letters - 1));
		float progress = (seconds - letter * step) / POP_SECONDS;
		if (progress <= 0f) {
			return 0f;
		}
		if (progress >= 1f) {
			return 1f;
		}
		float back = progress - 1f;
		return 1f + (POP_OVERSHOOT + 1f) * back * back * back + POP_OVERSHOOT * back * back;
	}

	/** @return how bright a star is now, 0 to 1: one soft twinkle per round, from its start on */
	public static float spark(int index, float seconds) {
		float since = seconds - SPARK_DELAY_SECONDS[index];
		if (since <= 0f) {
			return 0f;
		}
		float round = since / SPARK_PERIOD_SECONDS[index];
		float sine = (float) Math.sin(Math.PI * (round - Math.floor(round)));
		return sine * sine;
	}

	/** @return the shortest time one star's twinkle takes, in seconds */
	static float shortestSparkSeconds() {
		float shortest = Float.MAX_VALUE;
		for (float period : SPARK_PERIOD_SECONDS) {
			shortest = Math.min(shortest, period);
		}
		return shortest;
	}

	public static float sparkAcross(int index) {
		return SPARK_ACROSS[index];
	}

	public static int sparkBesidePx(int index) {
		return SPARK_BESIDE_PX[index];
	}

	public static int sparkBelowTopPx(int index) {
		return SPARK_BELOW_TOP_PX[index];
	}

	public static float sparkSize(int index) {
		return SPARK_SIZE[index];
	}

	/** @return how bright a star of the burst is now, 0 to 1: at once there, then fading as it flies */
	public static float burstLight(float seconds) {
		float progress = seconds / BURST_SECONDS;
		if (progress <= 0f || progress >= 1f) {
			return 0f;
		}
		return Math.min(1f, progress / BURST_FADE_IN) * (1f - progress * progress);
	}

	/** @return whether a star of the burst leaves at a side of the word, not above it */
	static boolean burstAtSide(int index) {
		return index % BURST_SIDE_EVERY == 0;
	}

	/** @return the place across the word a star of the burst starts from: a side star's end of it, left and right in turn */
	public static float burstAcross(int index) {
		return burstAtSide(index) ? index / BURST_SIDE_EVERY % 2 : scatter(index, SCATTER_ACROSS);
	}

	/**
	 * @param reach how far the star's arms go, in pixels: a side star starts that far off the word's end, so it never lies on a letter
	 * @return how far a star of the burst is to the side of its start by now, in pixels: outward, away from the word's middle
	 */
	public static float burstBesidePx(int index, float seconds, float reach) {
		if (burstAtSide(index)) {
			float out = reach + BURST_GAP_PX + BURST_SIDE_PX * (0.4f + 0.6f * scatter(index, SCATTER_UP)) * flown(seconds);
			return burstAcross(index) < 0.5f ? -out : out;
		}
		return (burstAcross(index) - 0.5f) * 2f * BURST_SIDE_PX * flown(seconds);
	}

	/**
	 * @param reach how far the star's arms go, in pixels
	 * @param half  half the letters' height: a star above the word starts over their top with its arms, so it never lies on a letter
	 * @return how far a star of the burst is above the middle of the letters by now, in pixels; never below it, where the second line is
	 */
	public static float burstUpPx(int index, float seconds, float reach, float half) {
		if (burstAtSide(index)) {
			return BURST_SIDE_RISE_PX * scatter(index, SCATTER_SIZE) * flown(seconds);
		}
		return half + reach + BURST_GAP_PX + (BURST_UP_PX + BURST_UP_MORE_PX * scatter(index, SCATTER_UP)) * flown(seconds);
	}

	/** @return how large a star of the burst is, as a share of the largest */
	public static float burstSize(int index) {
		return 0.45f + 0.55f * scatter(index, SCATTER_SIZE);
	}

	/** Fast at first, then slowing down. */
	private static float flown(float seconds) {
		float left = 1f - Math.clamp(seconds / BURST_SECONDS, 0f, 1f);
		return 1f - left * left * left;
	}

	private static float scatter(int index, float step) {
		float at = (index + 0.5f) * step;
		return at - (float) Math.floor(at);
	}

	/**
	 * @return the title's opacity this frame, 0 to 255, as the game fades it: in over its first ticks, out over its last
	 * @param titleTime the ticks the game has left for it
	 * @param partial   the part of the tick passed
	 */
	public static int fadeAlpha(int titleTime, float partial, int fadeIn, int stay, int fadeOut) {
		float left = titleTime - partial;
		int alpha = OPAQUE;
		if (titleTime > fadeOut + stay && fadeIn > 0) {
			alpha = (int) ((fadeIn + stay + fadeOut - left) * OPAQUE / fadeIn);
		}
		if (titleTime <= fadeOut && fadeOut > 0) {
			alpha = (int) (left * OPAQUE / fadeOut);
		}
		return Math.clamp(alpha, 0, OPAQUE);
	}

	/**
	 * A star is several shapes over each other, so half see-through it looks far stronger than a letter of the same opacity: while the title fades out
	 * its shapes fade faster, and the whole star goes with the letters.
	 *
	 * @param alpha the letters' opacity, 0 to 255
	 * @return the opacity of each of a star's shapes
	 */
	public static int starFade(int alpha) {
		return alpha * alpha / OPAQUE;
	}

	/** @return two colors mixed, 0xRRGGBB: {@code share} of the second */
	public static int mix(int from, int to, float share) {
		float keep = 1f - share;
		int r = Math.round(((from >> 16) & 0xFF) * keep + ((to >> 16) & 0xFF) * share);
		int g = Math.round(((from >> 8) & 0xFF) * keep + ((to >> 8) & 0xFF) * share);
		int b = Math.round((from & 0xFF) * keep + (to & 0xFF) * share);
		return r << 16 | g << 8 | b;
	}
}
