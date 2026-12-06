package dev.tim1337.lumio.skyblock.diana;

/**
 * The color of a rare Diana mob's outline or glow, from its name tag: a steady light red while "Red until Shuriken" is on and no Shuriken is on the mob,
 * else the player's color. The red is fixed, as it carries a meaning. The signal is the one SBO uses (values, no code): the Shuriken's mark in the name
 * tag, for every rare mob. Plain logic, tested without the game.
 */
final class RareMobHighlight {
	/**
	 * A clear, light red without blue in it, so it reads as red and not as pink: lighter than the deep red of before (its lightness is 56, D40000's
	 * 44), and 20.7 (CIEDE2000) from the outline's default orange FF8A3D.
	 */
	static final int LIGHT_RED = 0xFF3838;
	/** A chosen color nearer to the red than this (CIEDE2000) is too close to tell from it: the setting's line says so. */
	static final double TOO_CLOSE = 15.0;
	/** The Shuriken's marks in a name tag, as SBO knows them (values): the resource pack's glyph since the Magic Find rework, or the star of before. */
	private static final char GLYPH = '';
	private static final char STAR = '✯';
	private static final int RGB = 0xFFFFFF;

	/**
	 * A name tag's text as the highlight needs it, read once per name the game gives the tag.
	 *
	 * @param dead whether it shows no health left
	 */
	record Tag(boolean shuriken, boolean dead) {
		static Tag read(String text) {
			return new Tag(text.indexOf(GLYPH) >= 0 || text.indexOf(STAR) >= 0, LootShareRule.deadTag(text));
		}
	}

	private RareMobHighlight() {
	}

	/**
	 * @param tag the mob's name tag as it is now, or null when it has none
	 * @return the outline's color as 0xRRGGBB
	 */
	static int rgb(Tag tag, boolean redUntilShuriken, int chosenRgb) {
		return redUntilShuriken && tag != null && !tag.dead() && !tag.shuriken() ? LIGHT_RED : chosenRgb & RGB;
	}

	/** @return whether a chosen color is too close to the red to tell the two states apart */
	static boolean closeToRed(int chosenRgb) {
		return ColorDifference.ciede2000(chosenRgb & RGB, LIGHT_RED) < TOO_CLOSE;
	}
}
