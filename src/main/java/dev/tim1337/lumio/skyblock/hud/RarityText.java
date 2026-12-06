package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.skyblock.data.Rarity;

/**
 * Names in their rarity's color on Lumio's panels (2026-12-01): the color from the one {@link Rarity} list, and a thin shadow under the name, as
 * the counts on Lumio's item tiles have. The rarity colors are only as light as the dark glass needs; over a bright scene (snow, a red wall) the
 * see-through glass gets lighter, and the shadow keeps the name apart from it instead of a paler color. A Plain panel's letters have their own
 * dark outline and get no shadow; a light panel, whose text is dark, neither.
 */
public final class RarityText {
	/** The shadow's color, and how far down and to the right it lies, in panel pixels: one screen pixel at GUI scale 2, whole ones at every size. */
	private static final int SHADOW = 0xC0000000;
	private static final float SHADOW_OFFSET = 0.5f;
	/** The panel's text is light (a dark or glass panel) from this lightness on. */
	private static final float LIGHT_TEXT = 0.5f;

	private RarityText() {
	}

	/** @return the color a name in this game color (a rarity's or another) is shown in on the current panel */
	public static int color(int gameArgb) {
		return HudTheme.readable(Rarity.shown(gameArgb));
	}

	/** Draws a name in a color already shown ({@link #color}), with its shadow where the panel needs one. */
	public static void text(Canvas ui, String text, float x, float y, float scale, int argb) {
		if (shadowed()) {
			float offset = Draw.wholeScreenPixels(SHADOW_OFFSET);
			ui.textAtScaled(text, x + offset, y + offset, scale, shadowOf(argb));
		}
		ui.textAtScaled(text, x, y, scale, argb);
	}

	/** Same, in bold; the shadow in the face the name itself is drawn in, so every letter lies over its own ({@link BoldText}). */
	public static void bold(Canvas ui, String text, float x, float y, float scale, int argb) {
		if (shadowed()) {
			float offset = Draw.wholeScreenPixels(SHADOW_OFFSET);
			BoldText.shadow(ui, text, x + offset, y + offset, scale, shadowOf(argb), argb);
		}
		ui.textAtScaledBold(text, x, y, scale, argb);
	}

	/** @return whether names get the shadow: on a panel with a body and light text, which the world can show through */
	private static boolean shadowed() {
		return !Draw.plain() && Draw.luminance(HudTheme.text()) > LIGHT_TEXT;
	}

	/** @return the shadow, as faded as the name it lies under */
	private static int shadowOf(int argb) {
		return Draw.withOpacity(SHADOW, (argb >>> 24) / 255f);
	}
}
