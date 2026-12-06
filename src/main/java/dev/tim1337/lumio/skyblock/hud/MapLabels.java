package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.experimental.draw.Draw;

/**
 * Where the names on a map stand, so none lies over a count, a mark or another name (2026-12-03): what is drawn is told box by box, and a name takes
 * the first of its places that is free, moved along a little where that helps, else the one that covers least. A name whose usual place is free stays
 * there. All in panel pixels; used for every frame, so nothing is made anew.
 */
public final class MapLabels {
	private static final int MOST = 128;
	private static final int SIDES = 4;
	/** Boxes may touch by this much. */
	private static final float TOUCH = 0.5f;
	/** A name moves along in steps of this. */
	private static final float STEP = 2f;
	/** The letters' height without a line's room, in font pixels. */
	private static final float LETTERS = 7f;

	private final float[] boxes = new float[MOST * SIDES];
	private int count;
	private float left;
	private float right;
	private float bestX;
	private float bestY;
	private float bestCover;

	/** Before a map's marks are told; names that move stay between these sides. */
	public void begin(float leftSide, float rightSide) {
		count = 0;
		left = leftSide;
		right = rightSide;
	}

	/** Something drawn on the map. */
	public void add(float x, float y, float width, float height) {
		if (count < MOST) {
			int at = count++ * SIDES;
			boxes[at] = x;
			boxes[at + 1] = y;
			boxes[at + 2] = x + width;
			boxes[at + 3] = y + height;
		}
	}

	/** Before a name's places are told. */
	public void name() {
		bestCover = Float.MAX_VALUE;
	}

	/**
	 * A place a name may take, the best first, brought inside the sides: it is kept when it is free, or covers less than the ones before; then the places beside it up to
	 * {@code slide} to either side.
	 *
	 * @return whether a free place was found, so no further one is asked for
	 */
	public boolean place(float wantedX, float y, float width, float height, float slide) {
		// a name at the map's edge stays inside
		float x = Math.max(left, Math.min(right - width, wantedX));
		if (tryAt(x, y, width, height)) {
			return true;
		}
		for (float moved = STEP; moved <= slide; moved += STEP) {
			if (x - moved >= left && tryAt(x - moved, y, width, height) || x + moved + width <= right && tryAt(x + moved, y, width, height)) {
				return true;
			}
		}
		return false;
	}

	private boolean tryAt(float x, float y, float width, float height) {
		if (bestCover <= 0f) {
			return true;
		}
		float cover = covered(x, y, width, height);
		if (cover < bestCover) {
			bestCover = cover;
			bestX = x;
			bestY = y;
		}
		return cover <= 0f;
	}

	private float covered(float x, float y, float width, float height) {
		float cover = 0f;
		for (int i = 0; i < count * SIDES; i += SIDES) {
			float across = Math.min(x + width, boxes[i + 2]) - Math.max(x, boxes[i]);
			float down = Math.min(y + height, boxes[i + 3]) - Math.max(y, boxes[i + 1]);
			if (across > TOUCH && down > TOUCH) {
				cover += across * down;
			}
		}
		return cover;
	}

	/** @return where the name goes */
	public float x() {
		return bestX;
	}

	public float y() {
		return bestY;
	}

	/** @return how tall the letters asked at a scale are drawn: the Minecraft font is never drawn as small as a map's names are asked */
	public static float letters(float scale) {
		return LETTERS * (Draw.pixelFont() ? Draw.pixelFontPixel(scale) : scale);
	}
}
