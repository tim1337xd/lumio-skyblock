package dev.tim1337.lumio.skyblock.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The item window's own place and size, once for the window: not per item and not per kind of inventory, so switching items, going back or opening
 * another item keeps it exactly where it is, also after a restart. Nothing is kept until the player moves or pulls the window; until then (and after
 * a double click on its header) it opens beside what was clicked ({@link ItemWindowPlace}). The place is kept as a {@link PanelPlace}, so it
 * survives other window sizes and GUI scales, and on any screen it is kept on the screen and never under the least size. Plain numbers, so it is
 * unit tested.
 */
final class ItemWindowFrame {
	static final int LEAST_WIDTH = ItemListLayout.DETAIL_LEAST_WIDTH;

	private PanelPlace place;

	/** @return whether the player put the window somewhere */
	boolean saved() {
		return place != null;
	}

	/**
	 * @param leastHeight the window's least height: everything still fits, with two rows of a list
	 * @return the kept box on this screen, on the screen and at least the least size; null while none is kept
	 */
	int[] box(int screenWidth, int screenHeight, int[] gui, int leastHeight) {
		return place == null ? null : fitted(place.box(screenWidth, screenHeight, gui), screenWidth, screenHeight, LEAST_WIDTH, leastHeight);
	}

	/** Keeps a box: where the player let the window go, or pulled it to. */
	void put(int[] box, int screenWidth, int screenHeight, int[] gui) {
		place = PanelPlace.of(box, screenWidth, screenHeight, gui);
	}

	/** Forgets the kept box: the window opens beside what was clicked again, at its usual size. */
	void clear() {
		place = null;
	}

	/**
	 * @return a box on the screen (inside its margin) and at least the least size; on a screen too small for that, as large as the screen allows
	 */
	static int[] fitted(int[] box, int screenWidth, int screenHeight, int leastWidth, int leastHeight) {
		int margin = ItemPanelLayout.MARGIN;
		int roomWidth = Math.max(1, screenWidth - 2 * margin);
		int roomHeight = Math.max(1, screenHeight - 2 * margin);
		int width = Math.min(Math.max(box[2], leastWidth), roomWidth);
		int height = Math.min(Math.max(box[3], leastHeight), roomHeight);
		int x = Math.clamp(box[0], margin, Math.max(margin, screenWidth - margin - width));
		int y = Math.clamp(box[1], margin, Math.max(margin, screenHeight - margin - height));
		return new int[]{x, y, width, height};
	}

	/**
	 * The window pulled by its bottom right corner: its top left stays, the corner follows the mouse, never under the least size and never off the
	 * screen.
	 *
	 * @param start the box when the corner was taken
	 * @param dx    how far the mouse went across since then
	 * @param dy    how far it went down
	 */
	static int[] pulled(int[] start, int dx, int dy, int leastWidth, int leastHeight, int screenWidth, int screenHeight) {
		int margin = ItemPanelLayout.MARGIN;
		int width = Math.max(leastWidth, Math.min(start[2] + dx, screenWidth - margin - start[0]));
		int height = Math.max(leastHeight, Math.min(start[3] + dy, screenHeight - margin - start[1]));
		return new int[]{start[0], start[1], width, height};
	}

	/** @return what is kept, for the settings file; null while nothing is */
	JsonObject toJson() {
		return place == null ? null : place.toJson();
	}

	/** Reads what was kept; a missing or broken entry keeps nothing. */
	void load(JsonElement json) {
		place = json != null && json.isJsonObject() ? PanelPlace.fromJson(json.getAsJsonObject()) : null;
	}
}
