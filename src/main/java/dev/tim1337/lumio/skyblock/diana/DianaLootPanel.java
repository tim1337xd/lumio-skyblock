package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.hud.RarityText;
import dev.tim1337.lumio.skyblock.profit.ProfitHudFeature;

import com.google.gson.JsonObject;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Diana loot (2026-11-28, DianaPanels4.png): every drop and item of the hunt on a row of its own, in blocks of one color, in the order of
 * SBO's loot list, and by value inside a block (2026-12-04); each name in its color, then how many, the drop rate where it means something (a
 * rare drop of one mob) and what the pile is worth. Loot-shared Chimeras have a row of their own. At the foot the burrows with their rate, the
 * coins and the profit with its rate per hour; the head shows the active time with the profit trackers' dot, or "Paused" (2026-12-01, in place of
 * the Playtime row). Every count, value and time comes from the Diana profit tracker, which counts while this panel is on, so the rows add up to the
 * Profit and the Profit over the head's time is its rate (2026-12-02: the drops' counts and the time came from the Diana counters, the Profit from the
 * tracker, and the two could differ); only the drop rates and what was a loot share come from the counters. The tracker's price type and shard
 * counting are rows of this sheet (2026-12-01).
 */
public final class DianaLootPanel extends DianaPanel {
	/** A row: what hiding it is kept under, its name and color, the count, the rate ("" where it means nothing), the value ("" for none), and a loot share's mark. */
	record Row(String key, String name, int rgb, long count, String rate, String value, boolean lootShare, int block, double worth) {
	}

	private static final int[] TILE = {0xFFFFD34D, 0xFFE8A33C};
	/** The gap between the columns: at least 12 panel pixels in both styles (2026-11-29: rate and value touched). */
	private static final float COLUMN_GAP = dev.tim1337.lumio.skyblock.hud.PlainFit.COLUMN_GAP;
	private static final int PROFIT_RGB = 0xFFFFD34D;
	private static final String OTHER = "Other";
	private static final String OTHER_KEY = "OTHER";
	/** What a drop's loot shares are hidden under, after its own key. */
	static final String SHARE_KEY = "_LS";
	/**
	 * The Diana drops that come as a book, by the book's item id as recorded (his files: the Chimera on 2026-12-01, Looting VII on
	 * 2026-12-04). An id beats the name, which falls back to "Ultimate Chimera I" while the item data is not loaded.
	 */
	private static final java.util.Map<String, DianaDrop> BOOKS = java.util.Map.of("ENCHANTMENT_ULTIMATE_CHIMERA_1", DianaDrop.CHIMERA,
		"ENCHANTMENT_LOOTING_NEW_7", DianaDrop.LOOTING_VII);
	/** The burrows' treasure that is no Diana drop of the data, by item id (the gold shows as "Enchanted Gold Ingot"). */
	static final java.util.Set<String> TREASURE = java.util.Set.of("ANCIENT_CLAW", "ENCHANTED_ANCIENT_CLAW", "ENCHANTED_GOLD", "ENCHANTED_IRON");
	/** The foot: a line and three rows (the playtime went into the head, 2026-12-01). */
	private static final float FOOT_ROWS = 3;
	private static final float LINE = 7f;
	private static final String PER_HOUR = " / h";

	private final ProfitHudFeature profit;

	/**
	 * The rows of the former Diana profit sheet on the Profit page that act on this panel (2026-12-01): the price type and shard counting of the
	 * Diana profit tracker, whose values this panel shows. Taken from that sheet once, where this panel has none stored yet.
	 */
	static final String PRICE_KEY = "price_mode";
	static final String SHARDS_KEY = "count_shards";
	private final Choice<SkyBlockPrices.Mode> priceMode = add(make().choice(PRICE_KEY, Component.literal("Price type"), SkyBlockPrices.Mode.BUY_ORDER,
		SkyBlockPrices.Mode::displayName, Choice.Style.SEGMENTED), GENERAL);
	private final Toggle countShards = add(make().toggle(SHARDS_KEY, Component.literal("Count shards"), true), GENERAL);
	/**
	 * Whether this panel has no price type or shard counting stored yet: they come from the Diana profit tracker's own rows when the settings load
	 * (by this panel, or by the Diana core where this panel had no section at all).
	 */
	private boolean takePrice = true;
	private boolean takeShards = true;

	DianaLootPanel(DianaStats stats, DianaStats sample, BooleanSupplier wanted, Supplier<DianaStats.Scope> former, DianaPanelsFeature panels,
		ProfitHudFeature profit) {
		super("diana_loot", "Diana loot", "Count, drop rate and value of the Diana loot.", LOOT_PLACE, stats, sample, wanted, former, panels);
		defaultPlaceOn(Screen.MEDIUM, Anchor.RIGHT, false, 86f, 190f, 0.75f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, false, 124f, 46f, 0.6f);
		summary("Diana loot with its value");
		// found under its former name too: it was the Profit page's Diana profit
		searchWords("diana profit coins price");
		this.profit = profit;
		sharedRows();
		profit.settingsFrom(new ProfitHudFeature.Settings() {
			@Override
			public SkyBlockPrices.Mode priceMode() {
				return priceMode.get();
			}

			@Override
			public boolean countShards() {
				return countShards.get();
			}
		});
	}

	/** Notes which rows this panel has not stored yet; the Diana profit tracker's section is read before this one ({@link #takeFromProfit}). */
	@Override
	public void load(JsonObject json) {
		takePrice = !json.has(PRICE_KEY);
		takeShards = !json.has(SHARDS_KEY);
		super.load(json);
		takeFromProfit();
	}

	/**
	 * Carries the former Diana profit sheet's price type and shard counting over, once, where this panel had none stored (2026-12-01); a value
	 * stored here is never replaced. The tracker's own rows stay saved as they were.
	 */
	void takeFromProfit() {
		if (takePrice) {
			priceMode.set(profit.ownPriceMode());
		}
		if (takeShards) {
			countShards.set(profit.ownCountShards());
		}
		takePrice = false;
		takeShards = false;
	}

	/** As wide as its rows need, the item names in full (2026-12-01). */
	@Override
	boolean hugs() {
		return true;
	}

	@Override
	int[] tile() {
		return TILE;
	}

	/** @return the loot's values: the Diana profit tracker's, or its sample while the HUD editor simulates Diana and nothing was tracked yet */
	private ProfitTracker.Bucket bucket() {
		ProfitTracker.Bucket real = profit.tracker().bucket(DianaFeature.rangeOf(scope()));
		return simulated() && real.items.isEmpty() && real.coins == 0 ? profit.sampleTracker().bucket(ProfitTracker.Range.SESSION) : real;
	}

	/**
	 * @return the rows drawn now, in blocks of one color ({@link DianaRarity#block}), the more valuable pile first in each, then the larger count, then the
	 *         name; the loot-shared Chimeras right under the Chimeras. Without the hidden ones while playing: they stay in every total, which are the
	 *         tracker's own, and none of them moves into "Other"
	 */
	private List<Row> rows(DianaCounts counts) {
		List<Row> rows = rows(counts, bucket(), profit.priceMode(), onlyMine());
		rows.removeIf(row -> !drawsRow(row.key()));
		return rows;
	}

	@Override
	String sampleHidden() {
		return DianaDrop.GRIFFIN_FEATHER.name();
	}

	/** The price in the head is the sheet's "Price type" itself: a click on one shows in the other at once, and is saved. */
	@Override
	SkyBlockPrices.Mode priceShown() {
		return priceMode.get();
	}

	@Override
	void switchPrice(int step) {
		priceMode.set(HeadPrice.next(priceMode.get(), step));
	}

	/**
	 * The rows of the profit tracker's items at a price type: every item is in exactly one of them, so their worth and the coins are the profit. At the NPC
	 * price a row of items no NPC buys counts 0 and shows "-" (2026-12-05).
	 *
	 * @param counts   the Diana counters of the range: the drop rates, and how many Chimeras were loot shares
	 * @param onlyMine only what the player has
	 */
	static List<Row> rows(DianaCounts counts, ProfitTracker.Bucket bucket, SkyBlockPrices.Mode mode, boolean onlyMine) {
		List<Row> rows = new ArrayList<>();
		// each Diana drop's count and worth: the profit tracker's items of it in whatever form it came ("Chimera I", the book), never a row of its own
		java.util.Map<DianaDrop, Long> tracked = new java.util.EnumMap<>(DianaDrop.class);
		java.util.Map<DianaDrop, Double> trackedWorth = new java.util.EnumMap<>(DianaDrop.class);
		for (ProfitTracker.Entry entry : bucket.items.values()) {
			DianaDrop drop = dropOf(entry);
			if (drop != null && entry.count > 0) {
				tracked.merge(drop, entry.count, Long::sum);
				trackedWorth.merge(drop, entry.value(mode), Double::sum);
			}
		}
		Row shares = null;
		for (DianaDrop drop : DianaDrop.all()) {
			long all = tracked.getOrDefault(drop, 0L);
			double unit = all > 0 ? trackedWorth.get(drop) / all : 0.0;
			// the loot-shared Chimeras have their own row; every other drop's loot shares are in its row
			long shared = drop == DianaDrop.CHIMERA ? Math.min(all, counts.lootShares(drop)) : 0L;
			long got = all - shared;
			double worth = unit * got;
			String rate = drop.rare() && drop.source() == DianaDrop.Source.MOB ? DianaMobsPanel.share(counts.count(drop), counts.kills(drop)) : "";
			int rgb = DianaRarity.drop(drop);
			if (!onlyMine || got > 0) {
				rows.add(new Row(drop.name(), drop.title(), rgb, got, rate, HeadPrice.value(mode, worth, got), false, DianaRarity.block(rgb), worth));
			}
			if (drop == DianaDrop.CHIMERA && (!onlyMine || shared > 0)) {
				// its rate among the loot share Inquisitors, as SBO's, never among the player's own; its value at the same book's price
				shares = new Row(drop.name() + SHARE_KEY, drop.title(), rgb, shared, DianaMobsPanel.share(counts.lootShares(drop), counts.lootShareKills(DianaMob.MINOS_INQUISITOR)),
					HeadPrice.value(mode, unit * shared, shared), true, DianaRarity.block(rgb), unit * shared);
			}
		}
		double other = 0;
		for (ProfitTracker.Entry entry : bucket.items.values()) {
			if (entry.count <= 0 || dropOf(entry) != null) {
				// a Diana drop is its drop's row above, whatever its name as an item
				continue;
			}
			double worth = entry.value(mode);
			if (!dianaItem(entry.id, entry.shownName())) {
				// by-catch while hunting (bones, rotten flesh, potatoes): only in "Other", still in the profit
				other += worth;
				continue;
			}
			int rgb = DianaRarity.item(entry.id, entry.shownName());
			rows.add(new Row(entry.id, entry.shownName(), rgb, entry.count, "", HeadPrice.value(mode, worth, entry.count), false, DianaRarity.block(rgb), worth));
		}
		rows.sort(Comparator.comparingInt(Row::block).thenComparing(Comparator.comparingDouble(Row::worth).reversed())
			.thenComparing(Comparator.comparingLong(Row::count).reversed()).thenComparing(Row::name));
		if (shares != null) {
			int chimera = -1;
			for (int i = 0; i < rows.size(); i++) {
				if (!rows.get(i).lootShare() && rows.get(i).name().equals(DianaDrop.CHIMERA.title())) {
					chimera = i;
				}
			}
			rows.add(chimera + 1, shares);
		}
		if (other > 0) {
			// the last row, its value without a count, only while it holds something
			rows.add(new Row(OTHER_KEY, OTHER, HudTheme.secondary(), -1, "", ProfitTracker.coins(other), false, Integer.MAX_VALUE, other));
		}
		return rows;
	}

	/**
	 * @return whether an item is Diana's own and listed by name: a Diana drop of the data, a Diana mob's shard, or the burrows' treasure (the claws,
	 *         enchanted gold and iron); everything else picked up while hunting goes into "Other" (2026-11-28)
	 */
	static boolean dianaItem(String id, String name) {
		if (name == null) {
			return false;
		}
		return DianaDrop.of(name) != null || TREASURE.contains(id) || DianaRarity.shardOf(name) != null;
	}

	/**
	 * @return the Diana drop a profit tracker item is, in whatever form it came: by the name it is shown with ("Chimera I", the Chimera book, also when
	 *         saved as "Enchanted Book"; "Looting VII"), or null for any other item. Its count and value belong to that drop's one row.
	 */
	static DianaDrop dropOf(ProfitTracker.Entry entry) {
		DianaDrop byId = BOOKS.get(entry.id);
		if (byId != null) {
			return byId;
		}
		for (DianaDrop drop : DianaDrop.all()) {
			if (drop.name().equals(entry.id)) {
				return drop;
			}
		}
		String name = entry.shownName();
		return name == null || name.isBlank() ? null : DianaDrop.of(name);
	}

	/** @return how rare a drop is: its lowest confirmed base chance over the Griffin's rarities; an unconfirmed rare one counts as rarest */
	static double rareness(DianaDrop drop) {
		double lowest = Double.MAX_VALUE;
		for (int rarity = 0; rarity < DianaDrop.RARITIES; rarity++) {
			double base = drop.baseChance(rarity);
			if (base >= 0) {
				lowest = Math.min(lowest, base);
			}
		}
		return lowest == Double.MAX_VALUE ? (drop.rare() ? 0 : Double.MAX_VALUE / 2) : lowest;
	}


	@Override
	float bodyHeight() {
		return rows(counts()).size() * ROW + LINE + FOOT_ROWS * ROW;
	}

	@Override
	void drawRows(Canvas ui, float top) {
		DianaCounts counts = counts();
		float right = panelWidth() - PanelKit.PAD;
		float y = top;
		List<Row> rows = rows(counts);
		// fixed columns, each as wide as its widest text and right-aligned: value, rate, count; the name takes what is left, cut with "…"
		float valueWidth = 0;
		float rateWidth = 0;
		float countWidth = 0;
		for (Row row : rows) {
			valueWidth = Math.max(valueWidth, ui.widthScaled(row.value(), PanelKit.SMALL));
			rateWidth = Math.max(rateWidth, ui.widthScaled(row.rate(), PanelKit.SMALL));
			countWidth = Math.max(countWidth, row.count() < 0 ? 0 : ui.boldWidthScaled(ProfitTracker.count(row.count()), PanelKit.META));
		}
		float rateRight = right - (valueWidth > 0 ? valueWidth + COLUMN_GAP : 0);
		float countRight = rateRight - (rateWidth > 0 ? rateWidth + COLUMN_GAP : 0);
		float nameRight = countRight - countWidth - COLUMN_GAP;
		float numbers = countWidth + (rateWidth > 0 ? COLUMN_GAP + rateWidth : 0) + (valueWidth > 0 ? COLUMN_GAP + valueWidth : 0);
		for (Row row : rows) {
			float mark = row.lootShare() ? ui.boldWidthScaled("LS", PanelKit.SMALL) + 4f : 0f;
			fit.row(PanelKit.PAD + eyeRoom(isHidden(row.key())) + ui.widthScaled(row.name(), PanelKit.META) + mark, numbers);
		}
		for (Row row : rows) {
			boolean gone = isHidden(row.key());
			boolean had = row.count() != 0 && !gone;
			row(ui, row.key(), y, ROW, gone);
			eye(ui, gone, PanelKit.PAD, y, ROW);
			float nameX = PanelKit.PAD + eyeRoom(gone);
			float markWidth = row.lootShare() ? ui.boldWidthScaled("LS", PanelKit.SMALL) + 4f : 0f;
			String name = ui.fitScaled(row.name(), nameRight - nameX - markWidth, PanelKit.META);
			RarityText.text(ui, name, nameX, y + 1f, PanelKit.META, dimmed(row.key().equals(OTHER_KEY) ? row.rgb() : shade(row.rgb()), had));
			if (row.lootShare()) {
				lootShareMark(ui, nameX + ui.widthScaled(name, PanelKit.META) + 4f, y, 0);
			}
			if (!row.value().isEmpty()) {
				ui.textAtScaled(row.value(), right - ui.widthScaled(row.value(), PanelKit.SMALL), y + 1.5f, PanelKit.SMALL,
					dimmed(0xFF000000 | PROFIT_RGB, had));
			}
			if (!row.rate().isEmpty()) {
				ui.textAtScaled(row.rate(), rateRight - ui.widthScaled(row.rate(), PanelKit.SMALL), y + 1.5f, PanelKit.SMALL, dimmed(HudTheme.secondary(), had));
			}
			if (row.count() >= 0) {
				String number = ProfitTracker.count(row.count());
				int numberColor = dimmed(HudTheme.text(), had);
				ui.textAtScaledBold(number, countRight - BoldText.width(ui, number, PanelKit.META, numberColor), y + 1f, PanelKit.META, numberColor);
			}
			y += ROW;
		}
		ProfitTracker.Bucket bucket = bucket();
		SkyBlockPrices.Mode mode = profit.priceMode();
		y += line(ui, panelWidth(), y);
		y += footRow(ui, y, "Burrows", PanelKit.grouped(bucket.events), HudTheme.text(), DianaMobsPanel.perHour(bucket.events, bucket.activeMillis));
		y += footRow(ui, y, "Coins", ProfitTracker.coins(bucket.coins), HudTheme.text(), "");
		footRow(ui, y, "Profit", ProfitTracker.coins(bucket.total(mode)), 0xFF000000 | PROFIT_RGB, profitRate(bucket, mode));
	}

	/** The head: the profit trackers' dot and active time, or their "Paused", in place of the Playtime row (2026-12-01). */
	@Override
	boolean showsStatus() {
		return true;
	}

	/** @return the time the Profit's rate divides by: the ritual's active time in the panel's range, only between its actions, never a pause */
	@Override
	long statusMillis() {
		return bucket().activeMillis;
	}

	/** The rate after the Profit row's amount, made again only when its amount's text changes (the short amounts are kept by their numbers). */
	private String shownRateCoins = "";
	private String shownRate = "";

	/** @return the profit per hour in the Burrows row's form, "72.1M / h", or "" for none; see {@link #rateText(ProfitTracker.Bucket, SkyBlockPrices.Mode)} */
	private String profitRate(ProfitTracker.Bucket bucket, SkyBlockPrices.Mode mode) {
		String coins = rateCoins(bucket, mode);
		if (!coins.equals(shownRateCoins)) {
			shownRateCoins = coins;
			shownRate = coins.isEmpty() ? "" : coins + PER_HOUR;
		}
		return shownRate;
	}

	/** @return the rate's amount, "72.1M", or "" for none */
	private static String rateCoins(ProfitTracker.Bucket bucket, SkyBlockPrices.Mode mode) {
		return bucket.isEmpty() || !bucket.rateKnown() ? "" : ProfitTracker.coins(bucket.perHour(mode));
	}

	/**
	 * The profit per hour by the rule of the other profit trackers ({@link ProfitTracker.Bucket#perHour}): the range's profit over its active time,
	 * which counts only the time between the ritual's actions, never a pause. Event and Session have their own time; All time has it only where its
	 * time was stored with it. No rate before enough active time is stored (the other trackers show "-" then), nor for All time without stored time,
	 * nor before anything was gained.
	 *
	 * @return "72.1M / h", or "" for none
	 */
	static String rateText(ProfitTracker.Bucket bucket, SkyBlockPrices.Mode mode) {
		String coins = rateCoins(bucket, mode);
		return coins.isEmpty() ? "" : coins + PER_HOUR;
	}
}
