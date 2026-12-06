package dev.tim1337.lumio.skyblock.dungeon.partyfinder;

import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.skyblock.data.TextContrast;

/**
 * The floor on a Party Finder head ("M5", "F7"): white while the player fits the party (or a fact is not known), red when a known fact says he
 * does not, on a small dark plate. The plate covers what lies under the label, so it reads the same on a dark or a light head and in the Glass
 * or the Plain look: whatever is under it, the plate over it is at most as light as the plate over white. Plain math, tested without the game.
 */
final class FloorLabel {
	/** The label's normal color. */
	static final int NORMAL = 0xFFFFFFFF;
	/** The plate behind the label: the dimmed slots' dark, nearly opaque. */
	static final int PLATE_RGB = 0x101014;
	static final float PLATE_OPACITY = 0.85f;
	static final int PLATE = Math.round(PLATE_OPACITY * 0xFF) << 24 | PLATE_RGB;
	/** The least contrast both colors keep on the plate over white, the lightest it gets: the add-on's bar for colored text (the enchant colors). */
	static final double LEAST_CONTRAST = 4.5;
	private static final int OPAQUE = 0xFF000000;
	private static final int RGB = 0xFFFFFF;
	private static final int WHITE_RGB = 0xFFFFFF;

	private FloorLabel() {
	}

	/** @return the plate as it shows over a background (0xRRGGBB) */
	static int plateOver(int backgroundRgb) {
		return Draw.mix(OPAQUE | backgroundRgb, OPAQUE | PLATE_RGB, PLATE_OPACITY) & RGB;
	}

	/**
	 * @param chosenRgb the "can't join" color the player chose (0xRRGGBB)
	 * @return the label's red (opaque): that color, lifted toward white just as far as it needs for the least contrast on the plate over white
	 */
	static int red(int chosenRgb) {
		return OPAQUE | TextContrast.lift(chosenRgb & RGB, 0f, TextContrast.luminanceFor(LEAST_CONTRAST, plateOver(WHITE_RGB)));
	}
}
