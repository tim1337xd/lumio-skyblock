package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.TextScale;

/**
 * How a row of stat tiles ({@link PanelKit#stat}) shares a panel's width: evenly in Lumio's font. In the Minecraft font, whose labels reached into the
 * next tile (2026-12-03), each tile is as wide as its own texts and what is left over is shared evenly. One per panel; used for every frame, so
 * nothing is made anew.
 */
public final class StatTiles {
	public static final float GAP = 4f;
	/** What a stat tile keeps beside its texts: before them and after them. */
	private static final float SIDES = 8f;

	private float[] needs = new float[0];
	private int count;
	private float sum;

	/** Before a row's tiles are told. */
	public void begin(int tiles) {
		if (needs.length < tiles) {
			needs = new float[tiles];
		}
		count = 0;
		sum = 0f;
	}

	/** The next tile's texts. */
	public void add(Canvas ui, String label, String value) {
		add(Math.max(ui.widthScaled(label, PanelKit.SMALL), ui.boldWidthScaled(value, TextScale.BODY)) + SIDES);
	}

	void add(float need) {
		needs[count++] = need;
		sum += need;
	}

	/** @return what the whole row needs, with its gaps */
	public float need() {
		return sum + Math.max(0, count - 1) * GAP;
	}

	/** @return a tile's width in a row of this width */
	public float width(int tile, float room) {
		return width(tile, room, Draw.pixelFont());
	}

	float width(int tile, float room, boolean byText) {
		float tiles = room - (count - 1) * GAP;
		// before the panel has grown for them there is less room than they need: evenly then
		return !byText || sum > tiles ? tiles / count : needs[tile] + (tiles - sum) / count;
	}
}
