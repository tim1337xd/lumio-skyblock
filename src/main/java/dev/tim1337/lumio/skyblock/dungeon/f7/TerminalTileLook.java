package dev.tim1337.lumio.skyblock.dungeon.f7;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;

/**
 * How a terminal's tiles ({@link TerminalTiles}) are drawn, the same in the solver's grid and in the practice. The colors carry meaning, so they
 * are fixed and do not follow the menu's theme: they read on the glass panel and in Plain alike.
 */
final class TerminalTileLook {
	/** The solver's meaning colors: the next click, the ones after it, done or no part of the solution, and wrong. */
	static final int NEXT = SystemColors.GREEN;
	static final int THEN = 0xFF1F8A3A;
	static final int DONE = 0xFF3A3A40;
	static final int WRONG = SystemColors.RED;
	private static final float EMPTY_OPACITY = 0.35f;
	private static final float HOVER_OPACITY = 0.8f;
	private static final int MARK = 0xFFFFFFFF;

	private TerminalTileLook() {
	}

	/** @return the fill of a tile */
	static int color(TerminalTiles.State state) {
		return switch (state) {
			case NEXT -> NEXT;
			case LATER -> THEN;
			case DONE -> DONE;
			case WRONG -> WRONG;
			case EMPTY -> Draw.withOpacity(HudTheme.slot(), EMPTY_OPACITY);
		};
	}

	/**
	 * Draws one tile: its fill, its mark, and the hover frame when the mouse is on it.
	 *
	 * @param fill the fill, usually {@link #color} (the solver dims it while clicks are held back, or flashes a blocked one red)
	 */
	static void draw(Canvas ui, TerminalTiles.Tile tile, int fill, int x, int y, int size, float radius, boolean hovered) {
		ui.roundedSmooth(x, y, size, size, radius, fill);
		if (tile.mark() != null) {
			ui.textCentered(tile.mark(), x + size / 2, y + size / 2, MARK);
		}
		if (hovered && tile.state() != TerminalTiles.State.EMPTY) {
			ui.ring(x, y, size, size, radius, 1, Draw.withOpacity(MARK, HOVER_OPACITY));
		}
	}
}
