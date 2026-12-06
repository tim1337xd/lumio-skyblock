package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.Radius;

/**
 * A list of the item window that does not fit its room: the ingredients, a mob's drops, an NPC's shop, what the item is used in, the market's rows.
 * It scrolls with the wheel, shows a thin scrollbar while it does not fit, and its rows fade softly where the room cuts them. The window keeps one,
 * started anew with every item and tab. The numbers are plain, so they are unit tested; the drawing is in {@link #bar}.
 */
final class ItemWindowScroll {
	/** How far one notch of the wheel moves the list, in GUI units: a list row. */
	static final int STEP = 18;
	/** How far in from a cut edge a row fades, in GUI units. */
	static final float FADE = 12f;
	static final int BAR_WIDTH = 2;
	/** The room a scrollbar takes at the list's right, with its gap. */
	static final int BAR_ROOM = 5;
	private static final float TRACK_OPACITY = 0.06f;
	private static final float THUMB_OPACITY = 0.3f;
	private static final int LEAST_THUMB = 8;

	private int offset;
	private int content;
	private int view;
	/** The list's room as drawn last, for the wheel. */
	private final int[] room = new int[4];

	/** Starts at the top again: another item or tab. */
	void reset() {
		offset = 0;
		content = 0;
		view = 0;
		room[2] = 0;
	}

	/**
	 * Notes the list's room and how tall its content is, as it is drawn; the offset is kept within it.
	 *
	 * @return the offset to draw at
	 */
	int lay(int x, int y, int width, int height, int contentHeight) {
		room[0] = x;
		room[1] = y;
		room[2] = width;
		room[3] = height;
		view = Math.max(0, height);
		content = Math.max(0, contentHeight);
		offset = clamp(offset, content, view);
		return offset;
	}

	/** @return whether the content is taller than its room */
	boolean scrolls() {
		return content > view;
	}

	int offset() {
		return offset;
	}

	/**
	 * The wheel over the window.
	 *
	 * @param amount the wheel's turn, positive up
	 * @return whether the point is on the list's room (the wheel is then used, even at an end)
	 */
	boolean scroll(double x, double y, double amount) {
		if (room[2] <= 0 || x < room[0] || x >= room[0] + room[2] || y < room[1] || y >= room[1] + room[3]) {
			return false;
		}
		offset = clamp(offset - (int) Math.round(amount * STEP), content, view);
		return true;
	}

	/** @return an offset within a content and its room: never above the top, never past the end */
	static int clamp(int offset, int content, int view) {
		return Math.clamp(offset, 0, Math.max(0, content - view));
	}

	/**
	 * @param top    a row's top on the screen
	 * @param bottom its bottom
	 * @return how strongly a row shows: fully inside the room 1, fading toward an edge the room cuts, 0 outside it
	 */
	static float alpha(float top, float bottom, float viewTop, float viewBottom) {
		if (bottom <= viewTop || top >= viewBottom) {
			return 0f;
		}
		float fromTop = top < viewTop ? (bottom - viewTop) / FADE : 1f;
		float fromBottom = bottom > viewBottom ? (viewBottom - top) / FADE : 1f;
		return Math.clamp(Math.min(fromTop, fromBottom), 0f, 1f);
	}

	/** The thin scrollbar at the room's right, while the list does not fit. */
	void bar(Canvas ui) {
		if (!scrolls() || room[3] <= 0) {
			return;
		}
		int x = room[0] + room[2] - BAR_WIDTH;
		int thumb = Math.max(LEAST_THUMB, room[3] * view / Math.max(1, content));
		int thumbY = room[1] + (room[3] - thumb) * offset / Math.max(1, content - view);
		ui.rounded(x, room[1], BAR_WIDTH, room[3], Radius.XXS, Draw.withOpacity(HudTheme.text(), TRACK_OPACITY));
		ui.rounded(x, thumbY, BAR_WIDTH, thumb, Radius.XXS, Draw.withOpacity(HudTheme.text(), THUMB_OPACITY));
	}
}
