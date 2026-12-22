package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.draw.SlideText;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.hud.HudEditor;
import dev.tim1337.lumio.api.experimental.motion.Spring;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.Mayor;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.hud.PanelEntrance;
import dev.tim1337.lumio.skyblock.hud.PlainFit;
import dev.tim1337.lumio.skyblock.hud.RarityText;
import dev.tim1337.lumio.skyblock.hud.StatTiles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/** How a profit panel looks: its layout, its header, the breakdown with its ring or the hero with the chart and the top drops, and the lines below. */
final class ProfitPanelDrawing {
	private final ProfitHudFeature panel;
	private final ProfitFigures figures;
	private final ProfitSample sample;

	ProfitPanelDrawing(ProfitHudFeature panel, ProfitFigures figures, ProfitSample sample) {
		this.panel = panel;
		this.figures = figures;
		this.sample = sample;
	}

	/** @return whether a place in panel pixels is on the time range's label */
	boolean onRangeLabel(float px, float py) {
		return py >= labelsTop - 2 && py < labelsTop + SECTION_ROW && px >= rangeLabel[0] - 3 && px < rangeLabel[1] + 3;
	}

	/** How long the newest corpse's total pulses. */
	private static final long PULSE_MILLIS = 700L;
	private static final float PULSE_GROWTH = 0.08f;

	/** A row of tiles under the list, null for none. */
	ProfitHudFeature.Tiles tiles;

	private void drawTiles(Canvas ui, ProfitTracker.Bucket bucket, float y) {
		String[][] row = tiles.of(bucket, panel.mode());
		float room = panel.panelWidth() - 2f * PanelKit.PAD;
		tileWidths.begin(row.length);
		for (String[] tile : row) {
			tileWidths.add(ui, tile[0], tile[1]);
		}
		float x = PanelKit.PAD;
		for (int i = 0; i < row.length; i++) {
			float each = tileWidths.width(i, room);
			PanelKit.stat(ui, x, y, each, row[i][0], row[i][1]);
			x += each + StatTiles.GAP;
		}
		float tilesNeed = 2f * PanelKit.PAD + (row.length - 1) * StatTiles.GAP;
		for (String[] tile : row) {
			tilesNeed += Math.max(ui.widthScaled(tile[0], PanelKit.SMALL), ui.boldWidthScaled(tile[1], PanelKit.META)) + TILE_SIDES;
		}
		fit.measure(tilesNeed);
		fit.grow(2f * PanelKit.PAD + tileWidths.need());
	}

	private final StatTiles tileWidths = new StatTiles();
	/** The room a stat tile keeps beside its text, for the width of a Plain panel. */
	private static final float TILE_SIDES = 10f;
	private static final int TILES_ROW = 26;

	// ------------------------------------------------------------------------------------------------ inventory interaction

	/** Positions of the two header labels in panel pixels: the time range and the price mode. */
	private final float[] rangeLabel = new float[2];
	private final float[] modeLabel = new float[2];
	/** Mouse position in panel pixels while an inventory is open; far away otherwise. */
	private float mousePanelX = -1000f;
	private float mousePanelY = -1000f;

	/**
	 * Where the mouse is in the panel while a menu with slots or the chat is open, for the labels' hover; far away otherwise. The panel is drawn
	 * above the menu's dimming by Lumio, dimmed until the mouse is over it (2026-11-28), no longer again on top of the inventory.
	 */
	private void readMouse(Minecraft client) {
		mousePanelX = -1000f;
		mousePanelY = -1000f;
		if (!dev.tim1337.lumio.skyblock.hud.PanelClicks.screenOpen()) {
			return;
		}
		double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / Math.max(1, client.getWindow().getScreenWidth());
		double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / Math.max(1, client.getWindow().getScreenHeight());
		int[] box = panel.hudBounds();
		float s = box[2] / (float) Math.max(1, panel.panelWidth());
		mousePanelX = (float) (mouseX - box[0]) / Math.max(0.01f, s);
		mousePanelY = (float) (mouseY - box[1]) / Math.max(0.01f, s);
	}

	private boolean hovered(float[] label, float top, float bottom) {
		return mousePanelX >= label[0] - 3 && mousePanelX < label[1] + 3 && mousePanelY >= top && mousePanelY < bottom;
	}

	/** What the rows need, for the width of a Plain panel and in the Minecraft font. */
	final PlainFit fit = new PlainFit();

	/** Displayed height, following the rows' height with a slight bounce. */
	final Spring shownHeight = Spring.bouncy(Spring.GENTLE);

	/** The coins per hour, which update every few seconds with the changed characters sliding. */
	private final SlideText underSlide = new SlideText();
	/** The price mode and time range the line was built for. */
	private ProfitTracker.Range underRange;
	private SkyBlockPrices.Mode underMode;

	// the layout, in panel pixels
	/** The hero's height (the total at its largest), the per hour line, a top drop's row and its tile, and a section label's row. */
	private static final int HERO_ROW = 17;
	private static final int RATE_ROW = 9;
	private static final int DROP_ROW = 20;
	private static final int DROP_TILE = 16;
	/** The room between the hero, the chart and the top drops. */
	private static final int BLOCK_GAP = 13;
	/** The same room on a Plain panel, which has no line between them (2026-11-29). */
	private static final int PLAIN_BLOCK_GAP = 6;
	private static final int SECTION_ROW = 11;
	/** The breakdown: the small ring, its thickness, the room to the total beside it, the total's largest size, and a category row of the list below. */
	private static final int DONUT = 58;
	private static final float DONUT_THICKNESS = 8f;
	private static final float DONUT_GAP = 10f;
	private static final float TOTAL_SIZE = 1.6f;
	private static final int CATEGORY_ROW = 14;
	/** Where the total's three lines stand beside the ring: the total's top and, from the ring's middle, the per hour line and the labels. */
	private static final float TOTAL_ABOVE_MIDDLE = 19f;
	private static final float RATE_BELOW_MIDDLE = 2f;
	private static final float LABELS_BELOW_MIDDLE = 13f;
	/** The Plain breakdown's numbers without the ring: the per hour line's and the labels' tops under the total, the block's height and the gap to the rows. */
	private static final float PLAIN_RATE = 16f;
	private static final float PLAIN_LABELS = 25f;
	private static final int PLAIN_SUMMARY = 34;
	private static final int PLAIN_GAP = 4;
	/** Height of the Gummy Polar Bear reminder: one quiet line at the bottom. */
	private static final int GUMMY_ROW = 12;
	/** Space above the spawn costs line, and its height including the separator. */
	private static final int COSTS_GAP = 4;
	private static final int COSTS_HEIGHT = 15;

	/** @return the room between the hero, the chart and the top drops */
	private int blockGap() {
		return panel.plain() ? PLAIN_BLOCK_GAP : BLOCK_GAP;
	}

	/** @return the height of the panel for what it shows, as {@link #layout} lays it out */
	int targetHeight() {
		return Math.round(layout(null, false));
	}

	void draw(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client, float shown) {
		readMouse(client);
		float alphaBefore = PanelEntrance.begin(graphics, shown, panel.panelWidth());
		try {
			int height = panel.panelHeight();
			panel.glass(ui, panel.panelWidth(), height, PanelKit.RADIUS);
			// clip what does not fit yet while the panel grows, so a new row emerges from under the bottom edge
			graphics.enableScissor(0, 0, panel.panelWidth(), height - 2);
			fit.begin();
			try {
				layout(ui, true);
			} finally {
				graphics.disableScissor();
				fit.end();
			}
		} finally {
			PanelEntrance.end(graphics, alphaBefore);
		}
	}

	/**
	 * Lays the panel out from the top and draws it when asked; measuring and drawing use the same steps, so the height always fits what is drawn.
	 *
	 * @return the panel's height
	 */
	private float layout(Canvas ui, boolean draw) {
		ProfitTracker.Bucket bucket = figures.shownTracker == null ? panel.tracker().bucket(panel.range.get()) : figures.shownTracker.bucket(figures.shownRange());
		if (draw) {
			drawHeader(ui, bucket);
		}
		float y = panel.top();
		if (panel.breakdown()) {
			int categories = Math.min(MOST_CATEGORIES, figures.rowCount());
			if (draw) {
				drawBreakdown(ui, y);
			}
			y += (panel.plain() ? PLAIN_SUMMARY + PLAIN_GAP : DONUT + PanelKit.GAP) + categories * CATEGORY_ROW;
		} else {
			if (draw) {
				drawHero(ui, bucket, y);
			}
			y += HERO_ROW + 3;
			if (panel.activity() == ProfitActivity.CORPSES || panel.values.showPerHour.get() || events() != null || HudEditor.isOpen()) {
				if (draw) {
					drawRate(ui, bucket, y);
				}
				y += RATE_ROW;
			}
			if (chartShown()) {
				y += blockGap();
				if (draw) {
					float before = Draw.alpha();
					Draw.setAlpha(before * HudEditor.partAlpha(panel.values.showChart.get()));
					chart.draw(ui, PanelKit.PAD, y, panel.panelWidth() - 2 * PanelKit.PAD, sample.is(figures.shownTracker) ? sample.history(panel.mode()) : figures.shownTracker.history());
					Draw.setAlpha(before);
					panel.editable("Chart", panel.values.showChart, PanelKit.PAD, y, panel.panelWidth() - 2 * PanelKit.PAD, ProfitChart.HEIGHT + ProfitChart.AXIS);
				}
				y += ProfitChart.HEIGHT + ProfitChart.AXIS;
			}
			if (panel.values.showDrops.get() || HudEditor.isOpen()) {
				y += blockGap();
				if (draw) {
					float before = Draw.alpha();
					Draw.setAlpha(before * HudEditor.partAlpha(panel.values.showDrops.get()));
					drawDrops(ui, bucket, y);
					Draw.setAlpha(before);
					panel.editable("Top drops", panel.values.showDrops, PanelKit.PAD, y, panel.panelWidth() - 2 * PanelKit.PAD, 6 + SECTION_ROW + figures.rowCount() * panel.lineHeight(DROP_ROW));
				}
				y += 6 + SECTION_ROW + figures.rowCount() * panel.lineHeight(DROP_ROW);
			} else {
				y += PanelKit.GAP;
				if (draw) {
					drawViewLabels(ui, y);
				}
				y += SECTION_ROW;
			}
		}
		if (tiles != null) {
			if (draw) {
				drawTiles(ui, bucket, y + 2f);
			}
			y += TILES_ROW;
		}
		// a note, such as the Gummy Polar Bear reminder: one quiet line at the bottom, so nothing above it moves when it comes and goes
		if (gummyWanted()) {
			if (draw) {
				drawGummy(ui, y + 2f, Mth.clamp(gummyShown.value(), 0f, 1f));
			}
			y += GUMMY_ROW;
		}
		if (bucket.spent > 0) {
			if (draw) {
				drawSpawnCosts(ui, Math.round(y + COSTS_GAP), bucket.spent);
			}
			y += COSTS_GAP + COSTS_HEIGHT;
		}
		return y + PanelKit.BOTTOM - 4;
	}

	/** The most categories the breakdown lists below its ring. */
	private static final int MOST_CATEGORIES = ProfitFigures.LEGEND_ROWS;

	/**
	 * The header: the tile, the title, and the time spent (with a green dot while running), or a quiet "Paused" in the stay time after the last
	 * action (a shown panel is never inactive: it hides once that time is over).
	 */
	private void drawHeader(Canvas ui, ProfitTracker.Bucket bucket) {
		boolean sampleShown = sample.is(figures.shownTracker);
		String meta;
		int metaColor = 0;
		boolean dot = false;
		if (!sampleShown && panel.paused() && panel.activity() != ProfitActivity.CORPSES) {
			meta = "Paused";
		} else if (panel.activity() == ProfitActivity.CORPSES) {
			meta = "";
		} else {
			long seconds = bucket.activeMillis / 1000L;
			if (seconds != shownSeconds) {
				shownSeconds = seconds;
				timeText = PanelKit.clock(seconds);
			}
			meta = timeText;
			dot = true;
		}
		panel.header(ui, panel.panelWidth(), "coins", PanelKit.TILE_PROFIT, panel.title(), meta, metaColor, dot);
		fit.header(ui, panel.title(), (meta.isEmpty() ? 0f : ui.widthScaled(meta, PanelKit.META)) + (dot ? PlainFit.HEADER_DOT : 0f));
		if (panel.activity() != ProfitActivity.CORPSES) {
			// "Paused" and the time take turns: room for either, so the width stays
			fit.grow(PanelKit.headerTitleEnd(ui, panel.title()) + PlainFit.COLUMN_GAP + PlainFit.HEADER_DOT + ui.widthScaled("Paused", PanelKit.META) + PanelKit.PAD);
		}
	}

	/** The time spent as shown in the header, made again only when the second changes. */
	private long shownSeconds = -1;
	private String timeText = "";

	/** The total as the hero: large and gold, as large as fits. */
	private void drawHero(Canvas ui, ProfitTracker.Bucket bucket, float y) {
		double value = figures.total.value();
		long whole = Math.round(value);
		if (whole != heroValue) {
			heroValue = whole;
			heroText = (whole >= 0 ? "+" : "") + PanelKit.grouped(whole);
		}
		float room = panel.panelWidth() - 2f * PanelKit.PAD;
		float scale = Math.min(PanelKit.HERO, room / Math.max(1f, ui.boldWidthScaled(heroText, 1f))) * (1f + PULSE_GROWTH * corpsePulse());
		PanelKit.hero(ui, heroText, PanelKit.PAD, y + HERO_ROW - 8f * scale, scale, value < 0 ? PanelKit.RED_TEXT : PanelKit.GOLD, value > 0 && !panel.plain());
		fit.need(2f * PanelKit.PAD + ui.boldWidthScaled(heroText, PanelKit.HERO));
	}

	/** @return how much the newest corpse's total pulses now: 1 right after it was opened, going to 0 */
	private float corpsePulse() {
		if (panel.activity() != ProfitActivity.CORPSES || panel.newestCorpseAt == 0L) {
			return 0f;
		}
		float age = (System.currentTimeMillis() - panel.newestCorpseAt) / (float) PULSE_MILLIS;
		return age >= 1f ? 0f : Mth.sin(age * Mth.PI);
	}

	private long heroValue = Long.MIN_VALUE;
	private String heroText = "";

	/** @return the corpses opened and what one was worth on average, as "12 corpses \u00B7 59.1k per corpse"; made again only when they change */
	private String perCorpse(ProfitTracker.Bucket bucket) {
		double each = perCorpseValue(bucket);
		if (bucket.events != corpseCount || each != corpseEach) {
			corpseCount = bucket.events;
			corpseEach = each;
			corpseText = ProfitTracker.count(bucket.events) + (bucket.events == 1 ? " corpse" : " corpses")
				+ (bucket.events > 0 ? " \u00B7 " + PanelKit.compact(each) + " per corpse" : "");
		}
		return corpseText;
	}

	/** @return the value of the shown view per corpse: its total (after the keys) over the corpses, or 0 without one */
	private double perCorpseValue(ProfitTracker.Bucket bucket) {
		return bucket.events > 0 ? figures.frameSum / bucket.events : 0.0;
	}

	private long corpseCount = -1;
	private double corpseEach = Double.NaN;
	private String corpseText = "";

	/** @return the round of the activity counted, with its rate ("12 bosses · 18/h"), or null for an activity without rounds */
	private String events() {
		if (panel.activity() == ProfitActivity.MINING || panel.activity() == ProfitActivity.FARMING || panel.activity() == ProfitActivity.CORPSES) {
			return null;
		}
		ProfitTracker.Bucket bucket = figures.shownTracker == null ? panel.tracker().bucket(panel.range.get()) : figures.shownTracker.bucket(figures.shownRange());
		// the rate only once there is enough data: two bosses in the first minute are not 120 per hour
		boolean known = bucket.events > 0 && bucket.activeMillis >= 60_000L;
		String noun = switch (panel.activity()) {
			case SLAYER -> bucket.events == 1 ? " boss" : " bosses";
			case CORPSES -> bucket.events == 1 ? " corpse" : " corpses";
			case EXPERIMENTS -> bucket.events == 1 ? " table" : " tables";
			case DRAGONS -> bucket.events == 1 ? " dragon" : " dragons";
			case DIANA -> bucket.events == 1 ? " burrow" : " burrows";
			default -> bucket.events == 1 ? " catch" : " catches";
		};
		long rate = known ? Math.round(bucket.eventsPerHour()) : -1;
		if (bucket.events != eventsCount || rate != eventsRate) {
			eventsCount = bucket.events;
			eventsRate = rate;
			eventsText = ProfitTracker.count(bucket.events) + noun + (rate >= 0 ? " · " + rate + "/h" : "");
		}
		return eventsText;
	}

	private long eventsCount = -1;
	private long eventsRate = -2;
	private String eventsText = "";

	/** The coins per hour under the total, with a small chip of how the rate changed, and the rounds of the activity at the right. */
	private void drawRate(Canvas ui, ProfitTracker.Bucket bucket, float y) {
		float x = PanelKit.PAD;
		if (panel.activity() == ProfitActivity.CORPSES) {
			ui.textAtScaled(perCorpse(bucket), x, y, PanelKit.META, HudTheme.text());
			fit.row(x + ui.widthScaled(perCorpse(bucket), PanelKit.META), 0f);
			return;
		}
		float rateEnd = x;
		if (panel.values.showPerHour.get() || HudEditor.isOpen()) {
			float before = Draw.alpha();
			Draw.setAlpha(before * HudEditor.partAlpha(panel.values.showPerHour.get()));
			String rate = bucket.activeMillis < 10_000L ? "-" : dropTexts.value(figures.framePerHour);
			// the rate slides character by character when it changes; switching the view shows the new number immediately
			if (figures.shownRange() != underRange || panel.mode() != underMode) {
				underRange = figures.shownRange();
				underMode = panel.mode();
				underSlide.set(rate);
			} else {
				underSlide.setEvery(rate, 5_000L);
			}
			String shownRate = underSlide.text();
			underSlide.draw(ui, x, y, PanelKit.META, HudTheme.text());
			float after = x + ui.widthScaled(shownRate, PanelKit.META) + 3f;
			ui.textAtScaled("per hour", after, y, PanelKit.META, HudTheme.secondary());
			float end = after + ui.widthScaled("per hour", PanelKit.META);
			double trend = sample.is(figures.shownTracker) ? SAMPLE_TREND : figures.shownRange() == ProfitTracker.Range.SESSION ? figures.shownTracker.history().trend(bucket.activeMillis, figures.frameSum)
				: Double.NaN;
			if (!Double.isNaN(trend) && Math.abs(trend) >= 0.005) {
				long percent = Math.round(Math.abs(trend) * 100.0);
				if (percent != trendPercent || (trend > 0) != trendUp) {
					trendPercent = percent;
					trendUp = trend > 0;
					trendText = (trendUp ? "+" : "-") + percent + "%";
				}
				end += 5f + PanelKit.tag(ui, trendText, end + 5f, y - 1.5f, trendUp ? PanelKit.GREEN : PanelKit.RED);
			}
			Draw.setAlpha(before);
			panel.editable("Per hour", panel.values.showPerHour, x, y - 1f, end - x, RATE_ROW);
			rateEnd = end;
		}
		String events = events();
		float eventsWidth = 0f;
		if (events != null) {
			eventsWidth = ui.widthScaled(events, PanelKit.SMALL);
			ui.textAtScaled(events, panel.panelWidth() - PanelKit.PAD - eventsWidth, y + 0.5f, PanelKit.SMALL, HudTheme.secondary());
		}
		fit.row(rateEnd, eventsWidth);
	}

	/** The trend shown on the sample in the HUD editor. */
	private static final double SAMPLE_TREND = 0.12;
	private long trendPercent = -1;
	private boolean trendUp;
	private String trendText = "";

	/** @return whether the chart is shown: when chosen (or in the HUD editor, faded) and there is some history to draw */
	private boolean chartShown() {
		return (panel.values.showChart.get() || HudEditor.isOpen()) && (sample.is(figures.shownTracker) || figures.shownTracker.history().count() >= 2);
	}

	private final ProfitChart chart = new ProfitChart();

	/** The top drops: a section label (with the range and price type, which can be clicked over an inventory) and a row per drop. */
	private void drawDrops(Canvas ui, ProfitTracker.Bucket bucket, float top) {
		PanelKit.divider(ui, panel.panelWidth(), top);
		float y = top + 6f;
		PanelKit.sectionLabel(ui, TOP_DROPS, PanelKit.PAD, y);
		// the range and price type only over an inventory, where they can be clicked to switch: less small text over the game
		if (Minecraft.getInstance().gui.screen() != null) {
			drawViewLabels(ui, y - 2f);
		}
		// with the labels also while no screen shows them, so the panel does not widen as an inventory opens
		fit.grow(PanelKit.PAD + ui.boldWidthScaled(TOP_DROPS, PanelKit.SMALL) * LABEL_TRACKING + PlainFit.COLUMN_GAP + viewLabelsWidth(ui) + PanelKit.PAD);
		y += SECTION_ROW;
		if (figures.listed.isEmpty() && bucket.coins <= 0 && bucket.spent <= 0) {
			ui.textAtScaled("Nothing yet", PanelKit.PAD, y + 4f, PanelKit.META, HudTheme.secondary());
			return;
		}
		// fixed columns, each as wide as its widest row and right-aligned: the value at the edge, the count before it; the name takes the rest (2026-11-28)
		dropValueColumn = 0f;
		dropCountColumn = 0f;
		for (int row = 0; row < figures.valueRows(); row++) {
			if (row == figures.coinsRow) {
				Spring[] springs = figures.rows.get(ProfitFigures.COINS_KEY);
				measureDrop(ui, springs == null ? (float) bucket.coins : springs[1].value(), null);
			} else {
				ProfitTracker.Entry entry = figures.listed.get(figures.itemAt(row));
				Spring[] springs = figures.rows.get(entry.id);
				measureDrop(ui, unpriced(entry) ? Float.NaN : springs == null ? (float) entry.value(panel.mode()) : springs[1].value(), figures.rowCountText(row));
			}
		}
		if (figures.otherShown) {
			measureDrop(ui, figures.otherSpring.value(), null);
		}
		// by value, the most valuable on top; "Other" last, without a count
		for (int row = 0; row < figures.valueRows(); row++) {
			if (row == figures.coinsRow) {
				Spring[] springs = figures.rows.get(ProfitFigures.COINS_KEY);
				drawDrop(ui, y, PanelKit.GOLD, coinsIcon(), "Coins", -1, springs == null ? (float) bucket.coins : springs[1].value(),
					springs == null ? 1f : springs[2].value());
			} else {
				ProfitTracker.Entry entry = figures.listed.get(figures.itemAt(row));
				Spring[] springs = figures.rows.get(entry.id);
				ItemStack icon = ItemGains.iconOf(entry.id);
				drawDrop(ui, y, rarityColor(entry.id, icon, sliceColor(row)), icon, entry.label(), entry.count,
					unpriced(entry) ? Float.NaN : springs == null ? (float) entry.value(panel.mode()) : springs[1].value(), springs == null ? 1f : springs[2].value());
			}
			y += panel.lineHeight(DROP_ROW);
		}
		if (figures.otherShown) {
			if (figures.otherCount != otherNameCount) {
				otherNameCount = figures.otherCount;
				otherName = "Other (" + figures.otherCount + (figures.otherCount == 1 ? " kind)" : " kinds)");
			}
			drawDrop(ui, y, otherColor(), otherIcon(), otherName, -1, figures.otherSpring.value(), 1f);
		}
	}

	private static final String TOP_DROPS = "TOP DROPS";
	/** About how much wider a section label's spaced capitals are than the same word in bold. */
	private static final float LABEL_TRACKING = 1.2f;
	/** The room between the price type and the time range, with the dot in its middle. */
	private static final float LABELS_GAP = 8f;

	/** @return how wide "Buy order · Session" is */
	private float viewLabelsWidth(Canvas ui) {
		return ui.widthScaled(panel.mode().title(), PanelKit.SMALL) + LABELS_GAP + ui.widthScaled(panel.rangeTitle(figures.shownRange()), PanelKit.SMALL);
	}

	/** The widths of the top drops' value and count columns, measured on their widest rows each frame. */
	private float dropValueColumn;
	private float dropCountColumn;

	private void measureDrop(Canvas ui, float value, String count) {
		dropValueColumn = Math.max(dropValueColumn, ui.boldWidthScaled(dropTexts.worth(value), PanelKit.META));
		if (count != null) {
			dropCountColumn = Math.max(dropCountColumn, ui.widthScaled(count, PanelKit.SMALL));
		}
	}

	/** The drop and breakdown rows' value and count texts, kept while they stay (see {@link DropTexts}). */
	private final DropTexts dropTexts = new DropTexts();
	private int otherNameCount = -1;
	private String otherName = "";

	/** Positions of the two view labels in panel pixels (the time range and the price mode), and their row. */
	private float labelsTop;

	/** Draws "Buy order · Session" at the right of a row; over an inventory each is a label that can be clicked to switch it. */
	private void drawViewLabels(Canvas ui, float y) {
		drawViewLabels(ui, y, Float.NaN);
	}

	/** Same, starting at a place of its own when one is given. */
	private void drawViewLabels(Canvas ui, float y, float startX) {
		labelsTop = y;
		int text = HudTheme.text();
		int secondary = HudTheme.secondary();
		String rangeText = panel.rangeTitle(figures.shownRange());
		String modeText = panel.mode().title();
		float rangeWidth = ui.widthScaled(rangeText, PanelKit.SMALL);
		float modeWidth = ui.widthScaled(modeText, PanelKit.SMALL);
		float rangeX = Float.isNaN(startX) ? panel.panelWidth() - PanelKit.PAD - rangeWidth : startX + modeWidth + 8f;
		float modeX = rangeX - 8f - modeWidth;
		rangeLabel[0] = rangeX;
		rangeLabel[1] = rangeX + rangeWidth;
		modeLabel[0] = modeX;
		modeLabel[1] = modeX + modeWidth;
		// over an inventory the hovered label is highlighted like a button; otherwise they look as over the game
		boolean overRange = mousePanelX > -999f && hovered(rangeLabel, y - 2f, y + SECTION_ROW);
		boolean overMode = mousePanelX > -999f && hovered(modeLabel, y - 2f, y + SECTION_ROW);
		if (overRange) {
			ui.roundedSmooth(rangeLabel[0] - 3f, y - 1.5f, rangeWidth + 6f, 10f, Radius.box(10f), Draw.withOpacity(panel.accent(), 0.35f));
		}
		if (overMode) {
			ui.roundedSmooth(modeLabel[0] - 3f, y - 1.5f, modeWidth + 6f, 10f, Radius.box(10f), Draw.withOpacity(panel.accent(), 0.35f));
		}
		ui.textAtScaled(modeText, modeX, y + 0.5f, PanelKit.SMALL, overMode ? text : secondary);
		ui.textAtScaled("·", rangeX - 5f, y + 0.5f, PanelKit.SMALL, secondary);
		ui.textAtScaled(rangeText, rangeX, y + 0.5f, PanelKit.SMALL, overRange ? text : secondary);
		if (Float.isNaN(startX)) {
			fit.row(PanelKit.PAD, viewLabelsWidth(ui));
		} else {
			fit.need(startX + viewLabelsWidth(ui) + PanelKit.PAD);
		}
	}

	/** @return whether a drop is a book without a price, whose row says so */
	private boolean unpriced(ProfitTracker.Entry entry) {
		return ProfitTracker.withoutPrice(entry, panel.mode());
	}

	/** Draws a drop, its worth NaN for a book without a price: a tile tinted in its rarity color with the item, its name in that color, the count and the value. */
	private void drawDrop(Canvas ui, float y, int color, ItemStack icon, String name, long count, float value, float in) {
		in = Mth.clamp(in, 0f, 1f);
		if (in <= 0.01f) {
			return;
		}
		float alphaBefore = Draw.alpha();
		Draw.setAlpha(alphaBefore * in);
		float slide = (1f - in) * 6f;
		try {
			float x = PanelKit.PAD + slide;
			float tileY = y + (DROP_ROW - DROP_TILE) / 2f;
			if (!Draw.plain()) {
				// a Plain panel has no tiles: the item alone
				ui.roundedSmooth(x, tileY, DROP_TILE, DROP_TILE, 4f, Draw.withOpacity(color, 0.18f));
				ui.ring(Math.round(x), Math.round(tileY), DROP_TILE, DROP_TILE, 4f, 1, Draw.withOpacity(color, 0.35f));
			}
			if (icon != null && !icon.isEmpty()) {
				var pose = ui.graphics().pose();
				pose.pushMatrix();
				pose.translate(x + (DROP_TILE - 16f * DROP_ITEM) / 2f, tileY + (DROP_TILE - 16f * DROP_ITEM) / 2f);
				pose.scale(DROP_ITEM, DROP_ITEM);
				ui.graphics().item(icon, 0, 0);
				pose.popMatrix();
			} else {
				// an item never in the inventory has no icon: a gem in its color, as the drops are drawn on the cards
				ui.icon("gem", Math.round(x + 4f), Math.round(tileY + 4f), DROP_TILE - 8, color);
			}
			float middle = y + DROP_ROW / 2f - 3.4f;
			boolean priced = !Float.isNaN(value);
			String valueText = dropTexts.worth(value);
			float valueWidth = ui.boldWidthScaled(valueText, PanelKit.META);
			float right = panel.panelWidth() - PanelKit.PAD;
			ui.textAtScaledBold(valueText, right - valueWidth, middle, PanelKit.META, priced ? HudTheme.text() : HudTheme.secondary());
			right -= Math.max(valueWidth, dropValueColumn) + 8f;
			boolean counts = panel.values.showCounts.get() || HudEditor.isOpen();
			if (count >= 0 && counts) {
				String countText = dropTexts.count(count);
				float countWidth = ui.widthScaled(countText, PanelKit.SMALL);
				float before = Draw.alpha();
				Draw.setAlpha(before * HudEditor.partAlpha(panel.values.showCounts.get()));
				ui.textAtScaled(countText, right - countWidth, middle + 0.5f, PanelKit.SMALL, HudTheme.secondary());
				Draw.setAlpha(before);
				panel.editable("Item counts", panel.values.showCounts, right - countWidth, y, countWidth, DROP_ROW);
			}
			if (counts && dropCountColumn > 0) {
				right -= dropCountColumn + 6f;
			}
			float nameX = x + DROP_TILE + 6f;
			float nameWidth = ui.boldWidthScaled(name, PanelKit.META);
			float numbers = Math.max(valueWidth, dropValueColumn) + 8f + (counts && dropCountColumn > 0 ? dropCountColumn + 6f : 0f);
			fit.measure(nameX + nameWidth + PlainFit.NAME_GAP + numbers + PanelKit.PAD);
			// where the name stands once it has come in
			fit.growName(nameX - slide + nameWidth, numbers);
			RarityText.bold(ui, PanelKit.fitWords(ui, name, right - nameX, PanelKit.META), nameX, middle, PanelKit.META, PanelKit.readable(color));
		} finally {
			Draw.setAlpha(alphaBefore);
		}
	}

	/** How large an item is drawn on its drop tile. */
	private static final float DROP_ITEM = 0.62f;

	/** The rarity colors of items by id, read once from the name color of the item as the game shows it. */
	private final Map<String, Integer> rarityColors = new HashMap<>();
	private static final int MOST_RARITY_COLORS = 512;

	/** @return the item's rarity color (the color of its name) as Lumio's panels show it ({@link Rarity}), or the fallback when its name has none */
	private int rarityColor(String id, ItemStack icon, int fallback) {
		Integer known = rarityColors.get(id);
		if (known != null) {
			return known == 0 ? fallback : known;
		}
		TextColor color = icon == null || icon.isEmpty() ? null : nameColor(icon.getHoverName());
		int found = color == null || (color.getValue() & 0xFFFFFF) == 0xFFFFFF ? 0 : Rarity.shown(0xFF000000 | color.getValue());
		if (rarityColors.size() < MOST_RARITY_COLORS) {
			rarityColors.put(id, found);
		}
		return found == 0 ? fallback : found;
	}

	/** @return the first color in a name, its own or that of its first colored part */
	private static TextColor nameColor(Component name) {
		if (name.getStyle().getColor() != null) {
			return name.getStyle().getColor();
		}
		for (Component part : name.getSiblings()) {
			TextColor color = nameColor(part);
			if (color != null) {
				return color;
			}
		}
		return null;
	}

	/** The breakdown: the small ring of every kind's share, the total, per hour and the labels beside it, and a row per kind at full width below. */
	private void drawBreakdown(Canvas ui, float top) {
		float centerX = PanelKit.PAD + DONUT / 2f;
		float centerY = top + DONUT / 2f;
		// a Plain panel has no body for the ring: its numbers stay, at the left, stacked without the ring's height between them (2026-11-29)
		boolean ring = !Draw.plain();
		if (ring) {
			drawArcs(ui, centerX, centerY);
		}
		// the total takes the room beside the ring, and gets smaller rather than ever reaching over it or past the edge
		float textX = ring ? PanelKit.PAD + DONUT + DONUT_GAP : PanelKit.PAD;
		float textRoom = panel.panelWidth() - PanelKit.PAD - textX;
		String totalText = ProfitText.total(figures.total.value());
		float totalSize = Math.min(TOTAL_SIZE, textRoom / Math.max(1f, ui.boldWidthScaled(totalText, 1f)));
		// a loss in red; the newest corpse's total pulses once, gently
		float pulse = corpsePulse();
		ui.textAtScaledBold(totalText, textX, ring ? centerY - TOTAL_ABOVE_MIDDLE : top, totalSize * (1f + PULSE_GROWTH * pulse),
			PanelKit.readable(figures.total.value() < 0 ? PanelKit.RED_TEXT : PanelKit.GOLD));
		fit.need(textX + ui.boldWidthScaled(totalText, TOTAL_SIZE) + PanelKit.PAD);
		boolean corpses = panel.activity() == ProfitActivity.CORPSES;
		ProfitTracker.Bucket shownBucket = figures.shownTracker.bucket(figures.shownRange());
		String rate = corpses ? PanelKit.compact(perCorpseValue(shownBucket)) : PanelKit.compact(figures.framePerHour);
		float rateY = ring ? centerY + RATE_BELOW_MIDDLE : top + PLAIN_RATE;
		ui.textAtScaledBold(rate, textX, rateY, PanelKit.SMALL, HudTheme.text());
		ui.textAtScaled(ui.fitScaled(corpses ? " per corpse" : " per hour", textRoom - ui.boldWidthScaled(rate, PanelKit.SMALL), PanelKit.SMALL), textX + ui.boldWidthScaled(rate, PanelKit.SMALL), rateY,
			PanelKit.SMALL, HudTheme.secondary());
		fit.row(textX + ui.boldWidthScaled(rate, PanelKit.SMALL) + ui.widthScaled(corpses ? " per corpse" : " per hour", PanelKit.SMALL), 0f);
		drawViewLabels(ui, ring ? centerY + LABELS_BELOW_MIDDLE : top + PLAIN_LABELS, textX);
		float x = PanelKit.PAD;
		float right = panel.panelWidth() - PanelKit.PAD;
		int categories = Math.min(MOST_CATEGORIES, figures.rowCount());
		float y = top + (ring ? DONUT + PanelKit.GAP : PLAIN_SUMMARY + PLAIN_GAP);
		// two clean columns: the values right-aligned at the right edge, the item counts right-aligned before them; each as wide as its widest row,
		// so the names keep as much room as they can
		valueColumn = 0f;
		countColumn = 0f;
		int rowsShown = Math.min(figures.valueRows(), figures.otherShown ? categories - 1 : categories);
		for (int row = 0; row < rowsShown; row++) {
			measureColumns(ui, figures.shownValue(row), figures.rowCountText(row));
		}
		if (figures.otherShown) {
			measureColumns(ui, figures.otherValue, null);
		}
		for (int row = 0; row < rowsShown; row++) {
			String name = row == figures.coinsRow ? "Coins" : figures.listed.get(figures.itemAt(row)).shownName();
			category(ui, x, right, y, sliceColor(row), name, figures.rowCountText(row), figures.shownValue(row));
			y += CATEGORY_ROW;
		}
		if (figures.otherShown) {
			category(ui, x, right, y, otherColor(), "Other", null, figures.otherValue);
		}
	}

	/** The widths of the breakdown's two columns, measured on their widest rows each frame. */
	private float valueColumn;
	private float countColumn;

	/** Widens the breakdown's columns to a row's value and item count. */
	private void measureColumns(Canvas ui, double value, String count) {
		valueColumn = Math.max(valueColumn, ui.boldWidthScaled(dropTexts.worth(value), PanelKit.SMALL));
		if (count != null) {
			countColumn = Math.max(countColumn, ui.widthScaled(count, PanelKit.SMALL));
		}
	}
	/** The room between the name, the count and the value columns. */
	private static final float COLUMN_GAP = 5f;

	/**
	 * Draws a kind of the breakdown: its color mark, its full name, and its item count (none for coins and "Other") and value (NaN for a book without a
	 * price) in their columns.
	 */
	private void category(Canvas ui, float x, float right, float y, int color, String name, String count, double value) {
		float middle = y + CATEGORY_ROW / 2f;
		// the color mark belongs to the ring: none on a Plain panel, where there is no ring
		boolean mark = !Draw.plain();
		if (mark) {
			ui.roundedSmooth(x, middle - 2.5f, 5f, 5f, 1.5f, color);
		}
		String valueText = dropTexts.worth(value);
		ui.textAtScaledBold(valueText, right - ui.boldWidthScaled(valueText, PanelKit.SMALL), middle - 3f, PanelKit.SMALL, Double.isNaN(value) ? HudTheme.secondary() : HudTheme.text());
		float countRight = right - valueColumn - COLUMN_GAP;
		if (count != null) {
			ui.textAtScaled(count, countRight - ui.widthScaled(count, PanelKit.SMALL), middle - 3f, PanelKit.SMALL, HudTheme.secondary());
		}
		float nameX = mark ? x + 9f : x;
		float room = countRight - countColumn - COLUMN_GAP - nameX;
		fit.nameRow(nameX + ui.boldWidthScaled(name, PanelKit.SMALL), countColumn + COLUMN_GAP + valueColumn);
		ui.textAtScaledBold(PanelKit.fitWords(ui, name, room, PanelKit.SMALL), nameX, middle - 3f, PanelKit.SMALL, HudTheme.text());
	}

	/**
	 * Draws the donut as smooth arcs: a slice per listed item in its color, one for coins, and a muted one for the rest, with equal small gaps
	 * between them. A slice covering the whole ring is drawn as a full ring without a gap.
	 */
	private void drawArcs(Canvas ui, float centerX, float centerY) {
		var graphics = ui.graphics();
		float radius = DONUT / 2f;
		if (figures.frameGross <= 0) {
			ui.arc(centerX, centerY, radius, DONUT_THICKNESS, 0f, 1f, Draw.faded(Draw.withOpacity(HudTheme.text(), 0.08f)));
			return;
		}
		// the slices in the order of the rows, each in its row's color
		int count = 0;
		for (int row = 0; row < figures.valueRows(); row++) {
			Spring[] springs = figures.rows.get(row == figures.coinsRow ? ProfitFigures.COINS_KEY : figures.listed.get(figures.itemAt(row)).id);
			float share = springs == null ? 0f : Mth.clamp(springs[0].value(), 0f, 1f);
			if (share > 0.002f && count < SLICES) {
				sliceShares[count] = share;
				sliceColors[count++] = sliceColor(row);
			}
		}
		float listedShare = 0f;
		for (int i = 0; i < count; i++) {
			listedShare += sliceShares[i];
		}
		if (listedShare < 0.995f && count < SLICES) {
			sliceShares[count] = 1f - listedShare;
			sliceColors[count++] = otherColor();
		}
		float start = 0f;
		for (int i = 0; i < count; i++) {
			if (count == 1) {
				ui.arc(centerX, centerY, radius, DONUT_THICKNESS, 0f, 1f, Draw.faded(sliceColors[i]));
			} else if (sliceShares[i] > 0.002f) {
				ui.arcSegment(centerX, centerY, radius, DONUT_THICKNESS, start, start + sliceShares[i], Draw.faded(sliceColors[i]));
			}
			start += sliceShares[i];
		}
	}

	/** The donut's slices, reused every frame. */
	private static final int SLICES = 16;
	private final float[] sliceShares = new float[SLICES];
	private final int[] sliceColors = new int[SLICES];

	/**
	 * @return the color of the item at a list position, for its slice and dot
	 */
	private int sliceColor(int index) {
		// Clearly distinct colors, like Apple's charts: shades of one hue next to the accent were too similar to tell apart. The list starts with the
		// color closest to the accent, so the most valuable item keeps the panel color.
		int accent = panel.accent();
		if (accent != colorsFor) {
			colorsFor = accent;
			firstColor = nearestColor(accent);
		}
		return 0xFF000000 | CHART_COLORS[(firstColor + index) % CHART_COLORS.length];
	}

	/** The accent the starting color was computed for, and that color; recomputed only when the accent changes. */
	private int colorsFor;
	private int firstColor;

	private static int nearestColor(int accent) {
		float accentHue = Color.RGBtoHSB(accent >> 16 & 0xFF, accent >> 8 & 0xFF, accent & 0xFF, null)[0];
		int first = 0;
		float nearest = 2f;
		for (int i = 0; i < CHART_COLORS.length; i++) {
			int c = CHART_COLORS[i];
			float hue = Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null)[0];
			float distance = Math.min(Math.abs(hue - accentHue), 1f - Math.abs(hue - accentHue));
			if (distance < nearest) {
				nearest = distance;
				first = i;
			}
		}
		return first;
	}

	/** Blue, green, orange, pink, purple, yellow, cyan, red, indigo, mint: adjacent colors are always far apart. */
	private static final int[] CHART_COLORS = {SystemColors.BLUE_RGB, SystemColors.GREEN_RGB, SystemColors.ORANGE_RGB, SystemColors.PINK_RGB, SystemColors.PURPLE_RGB, SystemColors.YELLOW_RGB, SystemColors.TEAL_RGB, SystemColors.RED_RGB, SystemColors.INDIGO_RGB, 0x66D4CF};

	/** Visibility of the Gummy Polar Bear reminder from 0 to 1: its row opens and closes. */
	final Spring gummyShown = Spring.smooth(Spring.GENTLE);

	/** Whether the Gummy Polar Bear reminder shows now, as worked out for this frame. */
	boolean gummyNow;

	private boolean gummyWanted() {
		return gummyNow;
	}

	/** Draws the Gummy Polar Bear reminder as one quiet line: a small red dot and the note, fading in. */
	private void drawGummy(Canvas ui, float y, float shown) {
		float before = Draw.alpha();
		Draw.setAlpha(before * shown);
		float centerY = y + GUMMY_ROW / 2f - 1f;
		ui.discAt(PanelKit.PAD + 2.5f, centerY, 4f, SystemColors.RED_TEXT);
		ui.textAtScaled(GUMMY_NOTE, PanelKit.PAD + 8f, centerY - 3f, PanelKit.SMALL, HudTheme.secondary());
		fit.row(PanelKit.PAD + 8f + ui.widthScaled(GUMMY_NOTE, PanelKit.SMALL), 0f);
		Draw.setAlpha(before);
	}

	private static final String GUMMY_NOTE = "No Gummy Polar Bear active";

	/**
	 * Draws the quest costs deducted from the total: not a drop (it is neither a gain nor part of the donut) but a quiet line of its own below a
	 * line: the label in gray, the amount in a soft red.
	 */
	private void drawSpawnCosts(Canvas ui, int y, double spent) {
		PanelKit.divider(ui, panel.panelWidth(), y);
		float textY = y + 5f;
		String label = switch (panel.activity()) {
			case CORPSES -> "Keys used";
			case EXPERIMENTS -> "XP bottles used";
			case DRAGONS -> "Summoning Eyes placed";
			default -> "Spawn costs";
		};
		ui.textAtScaled(label, PanelKit.PAD, textY, PanelKit.META, HudTheme.secondary());
		// with the mayor perk that halves them, a fainter note after the label
		if (panel.activity() == ProfitActivity.SLAYER && Mayor.hasPerk("Slashed Pricing")) {
			ui.textAtScaled("· halved", PanelKit.PAD + ui.widthScaled(label, PanelKit.META) + 4f, textY, PanelKit.META,
				Draw.withOpacity(HudTheme.secondary(), 0.6f));
		}
		String value = "-" + PanelKit.compact(spent);
		if (panel.activity() == ProfitActivity.SLAYER && Mayor.hasPerk("Slashed Pricing")) {
			fit.grow(PanelKit.PAD + ui.widthScaled(label, PanelKit.META) + 4f + ui.widthScaled("· halved", PanelKit.META) + PlainFit.COLUMN_GAP
				+ ui.boldWidthScaled(value, PanelKit.META) + PanelKit.PAD);
		}
		ui.textAtScaledBold(value, panel.panelWidth() - PanelKit.PAD - ui.boldWidthScaled(value, PanelKit.META), textY, PanelKit.META,
			Draw.mix(HudTheme.text(), SystemColors.RED, 0.65f));
		fit.row(PanelKit.PAD + ui.widthScaled(label, PanelKit.META), ui.boldWidthScaled(value, PanelKit.META));
	}

	/** @return the color of the unlisted items, in the donut and in their row */
	private static int otherColor() {
		return Draw.withOpacity(HudTheme.secondary(), 0.55f);
	}

	private static ItemStack coinsIcon;

	private static ItemStack otherIcon;

	private static ItemStack otherIcon() {
		if (otherIcon == null) {
			otherIcon = new ItemStack(Items.BUNDLE);
		}
		return otherIcon;
	}

	private static ItemStack coinsIcon() {
		if (coinsIcon == null) {
			coinsIcon = new ItemStack(Items.GOLD_NUGGET);
		}
		return coinsIcon;
	}
}
