package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.experimental.motion.Spring;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What a profit panel shows of its tracker: the total, the rate, the listed items with the coins and the rest among them, and the springs that move
 * each number. Worked out once for a frame, so everything drawn is of one moment.
 */
final class ProfitFigures {
	static final String COINS_KEY = "\u0000coins";

	private final ProfitHudFeature panel;
	private final ProfitSample sample;
	final Spring total = Spring.smooth(Spring.GENTLE);
	private final Spring perHour = Spring.smooth(Spring.GENTLE);
	/** Per listed item: its ring share, its value, and its entrance progress. */
	final Map<String, Spring[]> rows = new HashMap<>();
	List<ProfitTracker.Entry> listed = List.of();
	/** The tracker shown: the real one or the sample; null before the first frame. */
	ProfitTracker shownTracker;

	ProfitFigures(ProfitHudFeature panel, ProfitSample sample) {
		this.panel = panel;
		this.sample = sample;
	}

	ProfitTracker.Range shownRange() {
		return sample.is(shownTracker) ? ProfitTracker.Range.SESSION : panel.range.get();
	}

	/** @return whether an item is among the listed ones; a loop, not a stream with a lambda per row, as it runs every frame */
	private boolean listedHas(String id) {
		for (int i = 0; i < listed.size(); i++) {
			if (listed.get(i).id.equals(id)) {
				return true;
			}
		}
		return false;
	}

	/** The panel figures, recomputed only when something was gained, the view changed, or some time passed (prices change). */
	double frameSum;
	/** The gross gain before spawn costs: the base of the ring shares. */
	double frameGross;
	double framePerHour;
	private double[] listedValues = new double[0];
	/** What the list was last worked out for, compared part by part, so the check makes nothing new each frame. */
	private ProfitTracker workedOutTracker;
	private int workedOutChanges = -1;
	private ProfitTracker.Range workedOutRange;
	private SkyBlockPrices.Mode workedOutMode;
	private ProfitSettings.TopDrops workedOutTop;
	private boolean workedOutBreakdown;
	private boolean workedOutPrices;
	private long workedOutAt;

	/**
	 * Computes what is listed and its value: sorting and pricing every item each frame is too expensive (and the panel is drawn twice over an
	 * inventory), so it runs when something changed and otherwise twice per second, still more often than prices change.
	 */
	void workOut(ProfitTracker.Bucket bucket) {
		long now = System.currentTimeMillis();
		ProfitTracker.Range range = shownRange();
		SkyBlockPrices.Mode priced = panel.mode();
		ProfitSettings.TopDrops top = panel.values.topDrops.get();
		boolean split = panel.breakdown();
		boolean prices = SkyBlockPrices.ready();
		if (shownTracker == workedOutTracker && shownTracker.changes() == workedOutChanges && range == workedOutRange && priced == workedOutMode
			&& top == workedOutTop && split == workedOutBreakdown && prices == workedOutPrices && now - workedOutAt < 500L) {
			return;
		}
		workedOutTracker = shownTracker;
		workedOutChanges = shownTracker.changes();
		workedOutRange = range;
		workedOutMode = priced;
		workedOutTop = top;
		workedOutBreakdown = split;
		workedOutPrices = prices;
		workedOutAt = now;
		list(shownTracker.top(shownRange(), listedCount(bucket), panel.mode()));
		double listedSum = 0;
		for (int i = 0; i < listed.size(); i++) {
			listedSum += listedValues[i];
		}
		frameSum = bucket.total(panel.mode());
		frameGross = bucket.gross(panel.mode());
		framePerHour = bucket.perHour(panel.mode());
		// everything not listed: the gray part of the ring, which gets its own row so it is clear what it is
		otherValue = Math.max(0, frameGross - listedSum - bucket.coins);
		otherCount = Math.max(0, bucket.items.size() - listed.size());
		// the rows go by value, the most valuable on top: coins take their place among the items
		coinsRow = -1;
		if (bucket.coins > 0) {
			coinsRow = 0;
			while (coinsRow < listedValues.length && listedValues[coinsRow] >= bucket.coins) {
				coinsRow++;
			}
		}
		// "Other" is a part of the breakdown's donut and legend; the chart lists its top drops only
		otherShown = panel.breakdown() && otherCount > 0 && frameGross > 0 && otherValue / frameGross > 0.005;
	}

	/** Value of all unlisted items, how many kinds they are, and whether they have a row. */
	double otherValue;
	int otherCount;
	boolean otherShown;
	/** The row of the coins among the listed items, which go by value; -1 without coins. */
	int coinsRow = -1;

	/** @return how many rows the listed items and the coins take, "Other" not counted */
	int valueRows() {
		return listed.size() + (coinsRow >= 0 ? 1 : 0);
	}

	/** @return the index in {@link #listed} of the item at a row (by value); not for the coins' row */
	int itemAt(int row) {
		return coinsRow >= 0 && row > coinsRow ? row - 1 : row;
	}
	final Spring otherSpring = Spring.smooth(Spring.GENTLE);

	/**
	 * @return how many items are listed: the chart's top drops (coins taking one of their rows), or the breakdown's legend of at most five rows
	 *         (coins one, and one kept for the rest as "Other")
	 */
	private int listedCount(ProfitTracker.Bucket bucket) {
		int rows = panel.breakdown() ? LEGEND_ROWS : panel.values.topDrops.get().rows;
		int room = rows - (bucket.coins > 0 ? 1 : 0);
		if (panel.breakdown() && bucket.items.size() > room) {
			room--;
		}
		return Math.max(1, room);
	}

	/** The most rows of the breakdown's legend. */
	static final int LEGEND_ROWS = 5;

	int rowCount() {
		int count = listed.size();
		if (shownTracker != null && shownTracker.bucket(shownRange()).coins > 0) {
			count++;
		}
		if (otherShown) {
			count++;
		}
		return Math.max(1, count);
	}

	/** @return the value of a row of the breakdown, as its spring shows it */
	double rowValue(int row) {
		if (row == coinsRow) {
			Spring[] springs = rows.get(COINS_KEY);
			return springs == null ? shownTracker.bucket(shownRange()).coins : springs[1].value();
		}
		int index = itemAt(row);
		Spring[] springs = rows.get(listed.get(index).id);
		return springs == null ? listedValues[index] : springs[1].value();
	}

	/** @return what a row shows: its value, or NaN for a book without a price, whose row says so */
	double shownValue(int row) {
		return row != coinsRow && ProfitTracker.withoutPrice(listed.get(itemAt(row)), panel.mode()) ? Double.NaN : rowValue(row);
	}

	/** The listed items and their values. */
	void list(List<ProfitTracker.Entry> items) {
		listed = items;
		listedValues = new double[items.size()];
		for (int i = 0; i < items.size(); i++) {
			listedValues[i] = items.get(i).value(panel.mode());
		}
	}

	/** @return how many of a row's item there are, as short text ("×1.2k"); null for the coins, which are no items */
	String rowCountText(int row) {
		if (row == coinsRow) {
			return null;
		}
		ProfitTracker.Entry entry = listed.get(itemAt(row));
		if (entry.count != countTextOf.getOrDefault(entry.id, -1L)) {
			countTextOf.put(entry.id, entry.count);
			countTexts.put(entry.id, "×" + ProfitText.count(entry.count));
		}
		return countTexts.get(entry.id);
	}

	/** Each listed item's count as text, made again only when the count changes (bounded by the listed items, cleared with their springs). */
	private final Map<String, Long> countTextOf = new HashMap<>();
	private final Map<String, String> countTexts = new HashMap<>();

	/** Moves the numbers shown towards what was worked out. */
	void follow(ProfitTracker.Bucket bucket) {
		// ring shares are of the gross gain; the total is the profit after spawn costs
		double sum = frameGross;
		total.follow((float) frameSum);
		perHour.follow((float) framePerHour);
		// every listed item has its springs; unlisted ones are dropped
		for (int i = 0; i < listed.size(); i++) {
			ProfitTracker.Entry entry = listed.get(i);
			Spring[] springs = rows.computeIfAbsent(entry.id, key -> new Spring[]{Spring.smooth(Spring.GENTLE), Spring.smooth(Spring.GENTLE), Spring.bouncy(Spring.GENTLE)});
			springs[0].follow(sum <= 0 ? 0f : (float) (listedValues[i] / sum));
			springs[1].follow((float) listedValues[i]);
			springs[2].follow(1f);
		}
		otherSpring.follow((float) otherValue);
		if (bucket.coins > 0) {
			Spring[] springs = rows.computeIfAbsent(COINS_KEY, key -> new Spring[]{Spring.smooth(Spring.GENTLE), Spring.smooth(Spring.GENTLE), Spring.bouncy(Spring.GENTLE)});
			springs[0].follow(sum <= 0 ? 0f : (float) (bucket.coins / sum));
			springs[1].follow((float) bucket.coins);
			springs[2].follow(1f);
		}
		Iterator<Map.Entry<String, Spring[]>> iterator = rows.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<String, Spring[]> row = iterator.next();
			boolean kept = row.getKey().equals(COINS_KEY) ? bucket.coins > 0 : listedHas(row.getKey());
			if (!kept) {
				row.getValue()[2].follow(0f);
				if (row.getValue()[2].value() < 0.02f) {
					countTextOf.remove(row.getKey());
					countTexts.remove(row.getKey());
					iterator.remove();
				}
			}
		}
	}
}
