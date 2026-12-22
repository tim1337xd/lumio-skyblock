package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

/**
 * The texts of the profit panel's drop and breakdown rows, kept between frames: a value ("34.2k") and a count ("×1.2k") are made once and found
 * again while they stay, instead of twice per row and frame (measured, then drawn). A few slots, each holding the last text made for the numbers
 * that fall into it, so it stays small; a number that comes back after its slot was taken is simply made again. Plain logic, tested without the
 * game.
 */
final class DropTexts {
	/** How many texts are kept per kind: more than the rows a panel shows. */
	private static final int SLOTS = 32;

	private final long[] valueKeys = new long[SLOTS];
	private final String[] values = new String[SLOTS];
	private final long[] countKeys = new long[SLOTS];
	private final String[] counts = new String[SLOTS];

	/** @return {@code PanelKit.compact(value)}; a float value is widened as the call would widen it */
	String value(double value) {
		long bits = Double.doubleToRawLongBits(value);
		int slot = slot(Long.hashCode(bits));
		if (values[slot] == null || valueKeys[slot] != bits) {
			valueKeys[slot] = bits;
			values[slot] = PanelKit.compact(value);
		}
		return values[slot];
	}

	/** @return the text of a row's worth: "no price" for NaN, a book without a price */
	String worth(double value) {
		return Double.isNaN(value) ? SkyBlockPrices.NO_PRICE : value(value);
	}

	/** @return {@code "×" + ProfitText.count(count)} */
	String count(long count) {
		int slot = slot(Long.hashCode(count));
		if (counts[slot] == null || countKeys[slot] != count) {
			countKeys[slot] = count;
			counts[slot] = "×" + ProfitText.count(count);
		}
		return counts[slot];
	}

	private static int slot(int hash) {
		int mixed = hash ^ (hash >>> 16);
		return (mixed * 0x9E3779B1 >>> 16) & (SLOTS - 1);
	}
}
