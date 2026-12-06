package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.data.TextContrast;

import java.util.HashMap;
import java.util.Map;

/**
 * The Diana names' colors as a panel or window of the theme drawn now shows them (2026-12-04: first the overview, then the panels): each in its own hue, only
 * as much lighter as reading asks for there. Titles and chat lines keep the color as it is. One per place that draws with one theme.
 */
final class NameShades {
	/** A strong green is at least this bright (2026-12-04: the dark green had its contrast on the dark window and was still hard to read). */
	static final double GREEN_LUMINANCE = 0.44;
	/** What the contrast formula adds to both luminances. */
	private static final double FLARE = 0.05;
	private static final float LIGHT_TEXT = 0.5f;

	/** The colors shown, for the brightness behind the text they were worked out for. */
	private final Map<Integer, Integer> shown = new HashMap<>();
	private double shownFor = -1;

	/** @return a name's color in the theme drawn now */
	int shown(int color) {
		if (Draw.luminance(HudTheme.text()) <= LIGHT_TEXT) {
			// light behind it: as much darker as reading asks for
			return HudTheme.readable(color);
		}
		double behind = HudTheme.behindText();
		if (behind != shownFor) {
			shownFor = behind;
			shown.clear();
		}
		return shown.computeIfAbsent(color, each -> onDark(each, behind));
	}

	/**
	 * @param behind how bright it is behind the text ({@link HudTheme#behindText})
	 * @return a name's color on a dark theme: where it would be too dark there, lighter in the same hue, just as far as reading asks for; else as it is
	 */
	static int onDark(int color, double behind) {
		double contrast = Rarity.LEAST_CONTRAST;
		if (green(color)) {
			contrast = Math.max(contrast, (GREEN_LUMINANCE + FLARE) / (behind + FLARE));
		}
		return color & 0xFF000000 | TextContrast.lighten(color, contrast, behind);
	}

	/** @return whether a color is a strong green: red, blue and purple look brighter to the eye than they are by the contrast formula, green does not */
	static boolean green(int rgb) {
		return (rgb >> 8 & 0xFF) > 1.5 * Math.max(rgb >> 16 & 0xFF, rgb & 0xFF);
	}
}
