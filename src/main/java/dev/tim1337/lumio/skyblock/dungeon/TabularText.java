package dev.tim1337.lumio.skyblock.dungeon;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.TextMeasures;

/**
 * Numbers that never move sideways: every digit sits in a cell as wide as the widest digit, and a number is aligned at its right end, so a value that
 * counts up or a clock that runs keeps every character in its place. Other characters (":", ".", "/", letters) keep their own width.
 */
public final class TabularText {
	private static final String DIGITS = "0123456789";
	/** One string per character up to 0x2FFF, made on first use, so drawing makes no new strings. */
	private static final String[] ONE = new String[0x3000];
	private static float cachedScale = Float.NaN;
	private static boolean cachedBold;
	private static float cell;
	/** The width of "0" the cell was measured with: a GUI scale or font change moves it, and the cell is measured again (2026-11-30). */
	private static float cachedZero = Float.NaN;
	/** The {@link TextMeasures} generation the cell was measured at: a font reload or a Font setting change measures it again, even where "0" kept its width. */
	private static int cachedAt = Integer.MIN_VALUE;

	private TabularText() {
	}

	/** @return the width the text takes when drawn tabular */
	public static float width(Canvas ui, String text, float scale, boolean bold) {
		return width(ui, text, scale, bold, digitCell(ui, scale, bold));
	}

	/** @return the width the text takes when drawn tabular, with digit cells of a width measured before (see {@link #measureCell}) */
	public static float width(Canvas ui, String text, float scale, boolean bold, float digit) {
		float width = 0;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			width += Character.isDigit(c) ? digit : charWidth(ui, c, scale, bold);
		}
		return width;
	}

	/** Draws the text with its right end at a place. */
	public static void drawRight(Canvas ui, String text, float right, float y, float scale, boolean bold, int color) {
		float digit = digitCell(ui, scale, bold);
		draw(ui, text, right - width(ui, text, scale, bold, digit), y, scale, bold, color, digit);
	}

	/** Draws the text with its right end at a place, with digit cells of a width measured before (see {@link #measureCell}). */
	public static void drawRight(Canvas ui, String text, float right, float y, float scale, boolean bold, int color, float digit) {
		draw(ui, text, right - width(ui, text, scale, bold, digit), y, scale, bold, color, digit);
	}

	/** Draws the text from a place on its left. */
	public static void draw(Canvas ui, String text, float left, float y, float scale, boolean bold, int color) {
		draw(ui, text, left, y, scale, bold, color, digitCell(ui, scale, bold));
	}

	/** Draws the text from a place on its left, with digit cells of a width measured before (see {@link #measureCell}). */
	public static void draw(Canvas ui, String text, float left, float y, float scale, boolean bold, int color, float digit) {
		float x = left;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			String one = one(c);
			if (Character.isDigit(c)) {
				// the digit in the middle of its cell
				float own = charWidth(ui, c, scale, bold);
				text(ui, one, x + (digit - own) / 2f, y, scale, bold, color);
				x += digit;
			} else {
				text(ui, one, x, y, scale, bold, color);
				x += charWidth(ui, c, scale, bold);
			}
		}
	}

	private static String one(char c) {
		if (c >= ONE.length) {
			return String.valueOf(c);
		}
		String made = ONE[c];
		if (made == null) {
			made = Character.toString(c);
			ONE[c] = made;
		}
		return made;
	}

	private static void text(Canvas ui, String text, float x, float y, float scale, boolean bold, int color) {
		if (bold) {
			ui.textAtScaledBold(text, x, y, scale, color);
		} else {
			ui.textAtScaled(text, x, y, scale, color);
		}
	}

	private static float charWidth(Canvas ui, char c, float scale, boolean bold) {
		String one = one(c);
		return bold ? ui.boldWidthScaled(one, scale) : ui.widthScaled(one, scale);
	}

	/** @return the width of the widest digit at a scale, worked out once per scale and weight */
	private static float digitCell(Canvas ui, float scale, boolean bold) {
		float zero = charWidth(ui, '0', scale, bold);
		int generation = TextMeasures.generation();
		if (scale != cachedScale || bold != cachedBold || zero != cachedZero || generation != cachedAt) {
			cachedAt = generation;
			cachedScale = scale;
			cachedBold = bold;
			cachedZero = zero;
			cell = measureCell(ui, scale, bold);
		}
		return cell;
	}

	/**
	 * @return the width of the widest digit at a scale, measured now. A panel that draws both weights takes it once per frame for each and hands it
	 *         to the drawing, where the one remembered cell would be measured anew at every switch of weight.
	 */
	public static float measureCell(Canvas ui, float scale, boolean bold) {
		float widest = 0;
		for (int i = 0; i < DIGITS.length(); i++) {
			widest = Math.max(widest, charWidth(ui, DIGITS.charAt(i), scale, bold));
		}
		return widest;
	}
}
