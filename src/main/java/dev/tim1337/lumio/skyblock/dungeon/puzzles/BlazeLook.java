package dev.tim1337.lumio.skyblock.dungeon.puzzles;

/**
 * How Higher or Lower marks its blazes: a thick outline in the step's color (Lumio's own, only where the blaze is seen), a faint fill of the blaze's
 * box in the same color, strongest on the next one, and a thinner, slightly see-through line from each marked blaze to the one after it, each piece
 * in the color of the blaze it leads to. Sizes are screen pixels at 1080 lines, so outline and line keep their ratio at every resolution. The
 * outline (4 px and a soft 2 px beyond) has about the weight of the game's glowing outline, which NoammAddons uses for its blazes. Plain logic,
 * tested without the game.
 */
public final class BlazeLook {
	/** Sizes are given for a screen this many lines high. */
	public static final float REFERENCE_LINES = 1080f;
	/** The outline around a marked blaze, and the soft glow beyond it, in pixels at 1080 lines. */
	public static final float OUTLINE_PIXELS = 4f;
	public static final float OUTLINE_GLOW_PIXELS = 2f;
	/** The line between two marked blazes: thinner than the outline and a little see-through, so it leads the eye without covering the blazes. */
	public static final float LINE_PIXELS = 2f;
	public static final float LINE_OPACITY = 0.7f;
	/** How strongly each step's box is filled: the next one most, so it stands out against its own fire and smoke; never enough to hide the blaze. */
	private static final float[] FILL_OPACITY = {0.25f, 0.15f, 0.10f};
	/**
	 * The line's look: false (the default) a solid color per piece, the color of the blaze it leads to; true a gradient from the color of the blaze it
	 * starts at to the color of the one it leads to. Not a setting: the scene BlazeQuizGameTest flips it for its side by side picture
	 * (blazequiz_line_compare), and the default is changed here.
	 */
	static boolean gradientLine = false;

	private BlazeLook() {
	}

	/** @return whether the line is drawn as a gradient (see {@link #gradientLine}) */
	public static boolean gradientLine() {
		return gradientLine;
	}

	/** @return how strongly a step's box is filled (0 for the next blaze, see {@link BlazeOrder#step}), from 0 to 1; 0 for a blaze that is not marked */
	public static float fillOpacity(int step) {
		return step >= 0 && step < FILL_OPACITY.length ? FILL_OPACITY[step] : 0f;
	}

	/**
	 * The color at the start of the piece of line that leads to a marked blaze. It always ends in that blaze's color ({@link BlazeOrder#color}).
	 *
	 * @param toStep   the step of the blaze the piece leads to: 1 for the piece from the next blaze to the one after it, 2 for the piece on to the third
	 * @param gradient whether the line is a gradient: then the color of the blaze the piece starts at, else the color of the one it leads to
	 * @return the color as 0xRRGGBB, or -1 when no piece leads to that step (the next blaze has none)
	 */
	public static int pieceStartRgb(int toStep, boolean gradient, int next, int after, int third) {
		if (toStep < 1) {
			return -1;
		}
		return BlazeOrder.color(gradient ? toStep - 1 : toStep, next, after, third);
	}

	/** @return a size given in pixels at 1080 lines, in real pixels of a screen this many lines high */
	public static float screenPixels(float pixels, int screenLines) {
		return screenLines <= 0 ? pixels : pixels * screenLines / REFERENCE_LINES;
	}
}
