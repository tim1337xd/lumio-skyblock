package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.TextMeasures;

/**
 * The width of a panel by what its rows need. A panel tells each row's need while it draws; the width follows from the next frame on.
 * <ul>
 * <li>Plain (2026-11-29): without a body, a fixed width left a wide empty gap between the names and the numbers, so a Plain panel is as wide as its
 * longest row needs (the name, a fixed gap, then the number columns), up to the width set for it. A glass panel keeps the width set.</li>
 * <li>The Minecraft font (2026-12-03), whose letters are wider: there a panel in either style grows past the width set for it where its rows need
 * more. Numbers, times and fixed words get all they need; a name that may be cut grows it up to {@link #MOST_FOR_NAMES} times the width set.
 * In Lumio's font nothing grows.</li>
 * </ul>
 * A grown width does not follow each number: it widens at once and narrows only when nothing needed it for {@link Held#KEPT_MILLIS}.
 */
public final class PlainFit {
	/** The gap between a row's name and its numbers, in panel pixels. */
	public static final float NAME_GAP = 16f;
	/** The least gap between two number columns, in both styles; a panel that grows keeps it between a name and its numbers too. */
	public static final float COLUMN_GAP = 12f;
	/** The room the live dot of a header takes before its value. */
	public static final float HEADER_DOT = 9f;
	/** How far names that may be cut widen a panel in the Minecraft font, as a share of the width set for it. */
	public static final float MOST_FOR_NAMES = 1.5f;

	private float measuring;
	private float needed;
	/** What the rows need of a panel that grows: the part never cut, and the names. */
	private final Held whole = new Held();
	private final Held names = new Held();
	private int measuredAt = Integer.MIN_VALUE;
	private float measuredZoom;

	/** Before the panel draws its rows. */
	public void begin() {
		measuring = 0f;
		whole.begin();
		names.begin();
	}

	/** Something never cut needs this width in all, its sides included. */
	public void need(float width) {
		measure(width);
		grow(width);
	}

	/** This width counts up to the width set only: for what gives way where it has no room (a header's status). */
	public void measure(float width) {
		measuring = Math.max(measuring, width);
	}

	/** Something never cut needs this width in all of a panel that grows; a Plain panel within the width set does not count it. */
	public void grow(float width) {
		whole.need(width);
	}

	/**
	 * A row of a name that is never cut and numbers: the name starting at a place and as wide as given, the gap, then the numbers' width and the
	 * right side.
	 *
	 * @param nameRight where the whole name ends, uncut
	 * @param numbers   how wide the number columns are together, their gaps included
	 */
	public void row(float nameRight, float numbers) {
		measure(rowWidth(nameRight, numbers, NAME_GAP));
		grow(rowWidth(nameRight, numbers, COLUMN_GAP));
	}

	/** The same for a row whose name is cut where the panel has its largest width: an item's, a player's, a list of names. */
	public void nameRow(float nameRight, float numbers) {
		measure(rowWidth(nameRight, numbers, NAME_GAP));
		growName(nameRight, numbers);
	}

	/** Such a name, for a panel that grows only. */
	public void growName(float nameRight, float numbers) {
		names.need(rowWidth(nameRight, numbers, COLUMN_GAP));
	}

	private static float rowWidth(float nameRight, float numbers, float gap) {
		return nameRight + (numbers > 0f ? gap + numbers : 0f) + PanelKit.PAD;
	}

	/** The head's row: its title, then its quiet value on the right (the range or the status), as the family header draws them. */
	public void header(Canvas ui, String title, float meta) {
		row(PanelKit.headerTitleX() + ui.boldWidthScaled(title, PanelKit.TITLE), meta);
	}

	/** After the panel drew: what its rows need is its width from now on. */
	public void end() {
		needed = measuring;
		// measured in another font or at another size: what was needed before says nothing any more
		boolean anew = measuredAt != TextMeasures.generation() || measuredZoom != Draw.zoom();
		measuredAt = TextMeasures.generation();
		measuredZoom = Draw.zoom();
		long now = System.currentTimeMillis();
		whole.end(now, anew);
		names.end(now, anew);
	}

	/** @return the width to draw at in both styles: what the rows need, never more than {@code most}; {@code most} until the rows were measured */
	public int hug(int most) {
		return needed <= 0f ? most : Math.min(most, (int) Math.ceil(needed));
	}

	/**
	 * @return the width to draw at: the width set, or in the Plain style what the rows need up to the width set; in the Minecraft font more than that
	 *         where the rows need more
	 */
	public int width(int set, boolean plain) {
		return width(set, plain, Draw.pixelFont());
	}

	int width(int set, boolean plain, boolean grows) {
		int within = !plain || needed <= 0f ? set : Math.min(set, (int) Math.ceil(needed));
		return grows ? Math.max(within, (int) Math.ceil(Math.max(whole.width(), Math.min(names.width(), set * MOST_FOR_NAMES)))) : within;
	}

	/**
	 * A width that widens at once and narrows only when nothing needed it for a while, to the most needed meanwhile: a number that goes back and forth
	 * between two lengths does not make the panel wobble.
	 */
	static final class Held {
		static final long KEPT_MILLIS = 30_000L;
		/** Not drawn for this long, the panel was gone: it comes back as wide as it needs then. */
		static final long GONE_MILLIS = 2_000L;

		private float measuring;
		private float width;
		private float since;
		private long neededAt;
		private long drawnAt = Long.MIN_VALUE / 2;

		void begin() {
			measuring = 0f;
		}

		void need(float wanted) {
			measuring = Math.max(measuring, wanted);
		}

		void end(long now, boolean anew) {
			if (anew || now - drawnAt > GONE_MILLIS || measuring >= width) {
				width = measuring;
				since = 0f;
				neededAt = now;
			} else {
				since = Math.max(since, measuring);
				if (now - neededAt > KEPT_MILLIS) {
					width = since;
					since = 0f;
					neededAt = now;
				}
			}
			drawnAt = now;
		}

		float width() {
			return width;
		}
	}
}
