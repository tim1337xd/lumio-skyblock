package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.draw.Draw;

/**
 * How well a text color reads, as the accessibility guidelines count it (relative luminance, contrast from 1 to 21), and lifting a color until it
 * is light enough for a dark background: toward white (the enchant colors, the Mineshaft info's names, Livid) or only in its perceptual lightness
 * ({@link #lighten}, the rarity colors of {@link Rarity}). Plain math, tested without the game.
 */
public final class TextContrast {
	/** The relative luminance of the dark glass behind the panels, which the chat's dark background over the world is about as well. */
	public static final double DARK_BACKGROUND = 0.02;
	/**
	 * What a Plain panel's text is read against (0xRRGGBB): mid grey seen through the dark outline every Plain letter has (Lumio's Plain colors:
	 * 85 % of 0x05060A over 0x808080). Darker than the glass, so a color that reads on the glass reads here too.
	 */
	public static final int PLAIN_BACKDROP = 0x17181C;
	/** How far a color at a time moves toward white while it is lifted. */
	private static final float LIFT_STEP = 0.05f;
	/** How many halvings find the least OKLCH lightness that reads: far finer than one step of 8 bits. */
	private static final int LIGHTNESS_STEPS = 20;
	private static final int WHITE = 0xFFFFFF;
	/** What the guidelines add to both luminances of a contrast, for the light the screen reflects. */
	private static final double FLARE = 0.05;

	private TextContrast() {
	}

	/** @return the relative luminance of a color (0xRRGGBB, alpha ignored), 0 black to 1 white */
	public static double luminance(int rgb) {
		return 0.2126 * linear(rgb >> 16 & 0xFF) + 0.7152 * linear(rgb >> 8 & 0xFF) + 0.0722 * linear(rgb & 0xFF);
	}

	/** @return how far apart two colors are for reading, from 1 to 21 */
	public static double contrast(int first, int second) {
		double one = luminance(first);
		double other = luminance(second);
		return (Math.max(one, other) + FLARE) / (Math.min(one, other) + FLARE);
	}

	/** @return the contrast of a color on the {@link #DARK_BACKGROUND} */
	public static double onDark(int rgb) {
		return (luminance(rgb) + FLARE) / (DARK_BACKGROUND + FLARE);
	}

	/** @return the least luminance a color needs for a contrast on the {@link #DARK_BACKGROUND} */
	public static double luminanceFor(double contrastOnDark) {
		return contrastOnDark * (DARK_BACKGROUND + FLARE) - FLARE;
	}

	/** @return the least luminance a color lighter than a background needs for a contrast on it */
	public static double luminanceFor(double contrast, int backgroundRgb) {
		return contrast * (luminance(backgroundRgb) + FLARE) - FLARE;
	}

	/**
	 * @param share          how far toward white it starts, 0 for the color as it is
	 * @param leastLuminance the luminance it needs at least
	 * @return the color (0xRRGGBB) mixed toward white from that share on, a step at a time, until it is light enough; one that already is stays
	 */
	public static int lift(int rgb, float share, double leastLuminance) {
		float toWhite = share;
		int color = Draw.mix(rgb, WHITE, toWhite) & WHITE;
		while (luminance(color) < leastLuminance && toWhite < 1f) {
			toWhite += LIFT_STEP;
			color = Draw.mix(rgb, WHITE, Math.min(1f, toWhite)) & WHITE;
		}
		return color;
	}

	/**
	 * Lifts a color only in its lightness, in the perceptual OKLCH space: its hue and chroma stay, and the chroma gives way only as far as the
	 * screen's colors force it at the new lightness. It goes just as far as the contrast asks for, so a strong color stays strong (a purple stays
	 * purple, where mixing toward white makes it pink).
	 *
	 * @param backgroundLuminance the relative luminance of what the text lies on
	 * @return the color (0xRRGGBB) just light enough for the contrast on that background; one that already has it stays as it is
	 */
	public static int lighten(int rgb, double contrast, double backgroundLuminance) {
		int color = rgb & WHITE;
		if (luminance(color) >= contrast * (backgroundLuminance + FLARE) - FLARE) {
			return color;
		}
		return lighten(color, contrast, backgroundLuminance, Oklch.of(color)[2]);
	}

	/**
	 * Lifts a color in its OKLCH lightness as {@link #lighten(int, double, double)} does, but at another hue: from the color's own lightness on,
	 * with its chroma (less only where the screen forces it), just as far as the contrast asks for. For a rarity the game gives the same hue as
	 * another one (Epic beside Mythic).
	 *
	 * @param hue                 the hue in OKLCH degrees the lifted color has
	 * @param backgroundLuminance the relative luminance of what the text lies on
	 * @return the color (0xRRGGBB) at that hue, just light enough for the contrast on that background
	 */
	public static int lighten(int rgb, double contrast, double backgroundLuminance, double hue) {
		double least = contrast * (backgroundLuminance + FLARE) - FLARE;
		double[] lch = Oklch.of(rgb & WHITE);
		double low = lch[0];
		double high = 1;
		int found = WHITE;
		for (int i = 0; i < LIGHTNESS_STEPS; i++) {
			double middle = (low + high) / 2;
			int candidate = Oklch.toRgb(middle, lch[1], hue);
			if (luminance(candidate) >= least) {
				high = middle;
				found = candidate;
			} else {
				low = middle;
			}
		}
		return found;
	}

	/** @return the color (0xRRGGBB) lifted toward white just as far as it needs for a contrast on the {@link #DARK_BACKGROUND}; one that has it stays */
	public static int readableOnDark(int rgb, double contrast) {
		return lift(rgb, 0f, luminanceFor(contrast));
	}

	private static double linear(int channel) {
		double value = channel / 255.0;
		return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
	}
}
