package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.MainSettings;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.skyblock.hud.RarityText;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * The Diana overview (2026-11-28): a window with the range (this event, the session, all time, or a past event), four totals, and every drop in
 * one table: how many the player got, from which mob, the kills of that mob, the player's rate, the chance now, the kills since the last one and
 * a luck mark. A click on a row explains it below: the chance per kill with its base chance and Magic Find (per Griffin rarity where it differs),
 * how many were to be expected, the dry streak with the share of players still waiting, the best Magic Find, and the rate's likely range. A chance
 * shows only where the base chance is confirmed after the Magic Find rework; elsewhere the player's own rate does. A range is reset in the panels' heads (2026-12-04), not
 * here. Esc closes it.
 */
final class DianaOverviewScreen extends Screen {
	private static final int WIDTH = 600;
	private static final int PAD = 12;
	private static final int ROW = 13;
	private static final int TOTAL_HEIGHT = 30;
	private static final int CHIP_HEIGHT = 14;
	private static final int DETAIL_HEIGHT = 96;
	private static final int MOST_ROWS = 19;
	/** The table's columns: where each starts, from the window's left, and its title; numbers stand right-aligned in theirs. */
	private static final int[] COLUMN = {PAD + 6, 160, 196, 302, 346, 412, 480, 536};
	private static final int[] COLUMN_END = {150, 184, 296, 340, 404, 472, 528, WIDTH - PAD - 4};
	private static final String[] TITLES = {"Drop", "Got", "From", "Kills", "Your rate", "Chance now", "Since last", "Luck"};
	private static final boolean[] RIGHT = {false, true, false, true, true, true, true, false};
	private static final String[] RANGES = {"This event", "Session", "All time"};
	private static final DianaStats.Scope[] SCOPES = {DianaStats.Scope.EVENT, DianaStats.Scope.SESSION, DianaStats.Scope.LIFETIME};
	/** The columns whose texts are names in their own colors. */
	private static final int NAME = 0;
	private static final int FROM = 2;
	/** The flat surface under the table and the details: how much white, and how far it reaches over and under the table. */
	private static final float SURFACE = 0.05f;
	private static final int TABLE_PAD = 2;
	private static final int SELECTED_DARK = 0x66000000;
	private static final int SELECTED_LIGHT = 0xB0FFFFFF;
	private static final float LIGHT_TEXT = 0.5f;
	private static final int LUCKY_RGB = SystemColors.GREEN_RGB;
	private static final int DRY_RGB = SystemColors.ORANGE_RGB;
	private static final int CHIP_PAD = 6;
	/** The names' colors as this window shows them. */
	private static final NameShades SHADES = new NameShades();

	private final Screen back;
	private final DianaStats stats;
	private final Function<DianaStats.Scope, String> profit;
	private final IntSupplier rarity;
	private final IntSupplier magicFind;
	private final java.util.function.LongSupplier magicFindAt;
	/** The range shown: 0 to 2 for the ranges, or 3 and more for the past events, newest first. */
	private int range;
	private DianaDrop selected;
	private final List<DianaDrop> rows = new ArrayList<>();
	private int left;
	private int top;
	private int tableTop;
	/** How wide the range chips are, measured as they are drawn, once a frame. */
	private final float[] chipWidths = new float[SCOPES.length + 1];

	DianaOverviewScreen(Screen back, DianaStats stats, Function<DianaStats.Scope, String> profit, IntSupplier rarity, IntSupplier magicFind,
		java.util.function.LongSupplier magicFindAt) {
		super(Component.literal("Diana overview"));
		this.back = back;
		this.stats = stats;
		this.profit = profit;
		this.rarity = rarity;
		this.magicFind = magicFind;
		this.magicFindAt = magicFindAt;
	}

	private DianaCounts counts() {
		if (range < SCOPES.length) {
			return stats.counts(SCOPES[range]);
		}
		List<DianaCounts> past = stats.past();
		int index = range - SCOPES.length;
		return index < past.size() ? past.get(index) : stats.counts(DianaStats.Scope.EVENT);
	}

	private void measure(Canvas ui) {
		for (int i = 0; i < chipWidths.length; i++) {
			chipWidths[i] = ui.widthScaled(chipText(i), TextScale.SMALL) + 2 * CHIP_PAD;
		}
	}

	private int windowHeight() {
		return PAD + 22 + TOTAL_HEIGHT + 10 + ROW * (rows.size() + 1) + 8 + DETAIL_HEIGHT + PAD;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
		DianaCounts counts = counts();
		rows.clear();
		for (DianaDrop drop : DianaDrop.all()) {
			if (rows.size() < MOST_ROWS && (counts.kills(drop) > 0 || counts.count(drop) > 0 || counts.lootShares(drop) > 0)) {
				rows.add(drop);
			}
		}
		if (selected == null && !rows.isEmpty()) {
			selected = rows.getFirst();
		}
		Canvas ui = Draw.hudCanvas(graphics, 0xFF000000 | MainSettings.accentRgb(), 0f, true);
		measure(ui);
		int height = windowHeight();
		left = (width - WIDTH) / 2;
		top = (this.height - height) / 2;
		HudTheme.panel(ui, left, top, WIDTH, height, Radius.SM, Math.max(0.92f, HudTheme.opacity()));
		ui.textAtScaledBold("Diana overview", left + PAD, top + PAD, TextScale.TITLE, HudTheme.text());
		drawRanges(ui, mouseX, mouseY);
		int y = top + PAD + 22;
		drawTotals(ui, counts, y);
		tableTop = y + TOTAL_HEIGHT + 10;
		drawTable(ui, counts, mouseX, mouseY);
		drawDetail(ui, counts, tableTop + ROW * (rows.size() + 1) + 8);
	}

	// ------------------------------------------------------------------------------------------------ top

	private float chipX(int index) {
		float x = left + WIDTH - PAD - chipsWidth();
		for (int i = 0; i < index; i++) {
			x += chipWidth(i) + 4;
		}
		return x;
	}

	private float chipWidth(int index) {
		return chipWidths[index];
	}

	private float chipsWidth() {
		float total = 0;
		for (int i = 0; i <= SCOPES.length; i++) {
			total += chipWidth(i) + 4;
		}
		return total - 4;
	}

	/** @return a chip's text: a range, or the past events' chip with the one shown */
	private String chipText(int index) {
		if (index < SCOPES.length) {
			return RANGES[index];
		}
		if (range >= SCOPES.length) {
			DianaCounts past = counts();
			return "Past: " + (past.key.isEmpty() ? "event" : "event " + past.key);
		}
		return stats.past().isEmpty() ? "No past events" : "Past events";
	}

	private void drawRanges(Canvas ui, int mouseX, int mouseY) {
		for (int i = 0; i <= SCOPES.length; i++) {
			float x = chipX(i);
			float w = chipWidth(i);
			int y = top + PAD - 2;
			boolean on = i < SCOPES.length ? range == i : range >= SCOPES.length;
			boolean over = inside(mouseX, mouseY, x, y, w, CHIP_HEIGHT);
			ui.roundedSmooth(x, y, w, CHIP_HEIGHT, Radius.XS, on ? Draw.withOpacity(ui.accent(), 0.3f) : Draw.withOpacity(0xFFFFFFFF, over ? 0.12f : 0.06f));
			ui.textAtScaled(chipText(i), x + CHIP_PAD, y + 4, TextScale.SMALL, on ? HudTheme.text() : HudTheme.secondary());
		}
	}

	private void drawTotals(Canvas ui, DianaCounts counts, int y) {
		String profitText = range < SCOPES.length ? profit.apply(SCOPES[range]) : null;
		String[] labels = {"BURROWS", "MOBS", "PLAYTIME", "PROFIT"};
		String[] values = {PanelKit.grouped(counts.burrows), PanelKit.grouped(counts.mobs()), DianaCommand.hours(counts.activeMillis),
			profitText == null ? "–" : profitText};
		float boxWidth = (WIDTH - 2 * PAD - 3 * 8) / 4f;
		for (int i = 0; i < labels.length; i++) {
			float x = left + PAD + i * (boxWidth + 8);
			ui.roundedSmooth(x, y, boxWidth, TOTAL_HEIGHT, Radius.XS, Draw.withOpacity(0xFFFFFFFF, 0.06f));
			ui.textAtScaled(labels[i], x + 6, y + 4, TextScale.SMALL, HudTheme.secondary());
			ui.textAtScaledBold(values[i], x + 6, y + 15, TextScale.BODY, HudTheme.text());
		}
	}

	// ------------------------------------------------------------------------------------------------ table

	private void drawTable(Canvas ui, DianaCounts counts, int mouseX, int mouseY) {
		// the same flat surface as the details below
		ui.roundedSmooth(left + PAD, tableTop - TABLE_PAD, WIDTH - 2 * PAD, ROW * (rows.size() + 1) + 2 * TABLE_PAD, Radius.XS, Draw.withOpacity(0xFFFFFFFF, SURFACE));
		for (int c = 0; c < TITLES.length; c++) {
			text(ui, TITLES[c], c, tableTop + 2, HudTheme.secondary());
		}
		if (rows.isEmpty()) {
			ui.textAtScaled("No Diana mob or burrow in this range yet.", left + PAD + 6, tableTop + ROW + 3, TextScale.SMALL, HudTheme.secondary());
			return;
		}
		int y = tableTop + ROW;
		boolean lightText = Draw.luminance(HudTheme.text()) > LIGHT_TEXT;
		for (DianaDrop drop : rows) {
			boolean over = inside(mouseX, mouseY, left + PAD, y, WIDTH - 2 * PAD, ROW);
			if (drop == selected) {
				ui.roundedSmooth(left + PAD, y, WIDTH - 2 * PAD, ROW, Radius.XXS, selectedFill(lightText));
				ui.ring(left + PAD, y, WIDTH - 2 * PAD, ROW, Radius.XXS, 1, ui.accent());
			} else if (over) {
				ui.roundedSmooth(left + PAD, y, WIDTH - 2 * PAD, ROW, Radius.XXS, Draw.withOpacity(0xFFFFFFFF, 0.06f));
			}
			String[] cells = cells(counts, drop);
			for (int c = 0; c < cells.length; c++) {
				if (c == NAME || c == FROM && fromColor(drop) != 0) {
					name(ui, cells[c], left + COLUMN[c], y + 3, TextScale.SMALL, c == NAME ? dropColor(drop) : fromColor(drop), c == NAME && drop.rare());
					continue;
				}
				text(ui, cells[c], c, y + 3, c == cells.length - 1 ? luckColor(cells[c]) : HudTheme.text());
			}
			y += ROW;
		}
	}

	private int luckColor(String luck) {
		return luck.equals(DropOdds.Luck.LUCKY.title) ? 0xFF000000 | LUCKY_RGB : luck.equals(DropOdds.Luck.DRY.title) ? 0xFF000000 | DRY_RGB
			: HudTheme.secondary();
	}

	/** @return the cells of a drop's row */
	private String[] cells(DianaCounts counts, DianaDrop drop) {
		long got = counts.count(drop);
		long kills = counts.kills(drop);
		DropOdds.Chance chance = DropTexts.chanceNow(drop, rarity.getAsInt(), magicFind.getAsInt());
		DropOdds.Luck luck = chance == null ? null : DropOdds.luck(got, kills, chance.once());
		String rate = got == 0 ? DropTexts.NONE_YET : DropTexts.percent((double) got / Math.max(1, kills));
		return new String[] {drop.title(), PanelKit.grouped(got), from(drop), PanelKit.grouped(kills), rate,
			chance != null ? DropTexts.chance(chance) : rangeOrDash(drop), DropTexts.since(counts.sinceDrop(drop), drop), luck == null ? "" : luck.title};
	}

	/** @return the chance over the Griffin's rarities while its own is not known, else a dash */
	private String rangeOrDash(DianaDrop drop) {
		DropOdds.Chance[] range = rarity.getAsInt() < 0 ? DropTexts.chanceRange(drop, magicFind.getAsInt()) : null;
		return range == null ? "–" : DropTexts.chanceRange(range);
	}

	private static String from(DianaDrop drop) {
		return switch (drop.source()) {
			case MOB -> drop.mob() == null ? "?" : drop.mob().title();
			case ANY_MOB -> "Any mob";
			case BURROW -> "Any burrow";
		};
	}

	/** @return a drop's name color: the loot panel's, the titles' and the chat lines' */
	static int dropColor(DianaDrop drop) {
		return DianaRarity.drop(drop);
	}

	/** @return the color of the mob a drop comes from, the panels'; 0 for a drop of any mob or burrow */
	static int fromColor(DianaDrop drop) {
		return drop.source() == DianaDrop.Source.MOB && drop.mob() != null ? DianaRarity.mob(drop.mob()) : 0;
	}

	/** @return what lies under the selected row, with the accent around it: away from the text, so every name reads at least as well as on the window itself */
	static int selectedFill(boolean lightText) {
		return lightText ? SELECTED_DARK : SELECTED_LIGHT;
	}

	/** Draws a name in its own color as this window shows it; the panels, titles and chat lines keep it as it is. */
	private static void name(Canvas ui, String text, float x, float y, float scale, int color, boolean bold) {
		int shown = SHADES.shown(color);
		if (bold) {
			RarityText.bold(ui, text, x, y, scale, shown);
		} else {
			RarityText.text(ui, text, x, y, scale, shown);
		}
	}

	private void text(Canvas ui, String text, int column, float y, int color) {
		ui.textAtScaled(text, RIGHT[column] ? left + COLUMN_END[column] - ui.widthScaled(text, TextScale.SMALL) : left + COLUMN[column], y, TextScale.SMALL, color);
	}

	// ------------------------------------------------------------------------------------------------ details

	private void drawDetail(Canvas ui, DianaCounts counts, int y) {
		ui.roundedSmooth(left + PAD, y, WIDTH - 2 * PAD, DETAIL_HEIGHT, Radius.XS, Draw.withOpacity(0xFFFFFFFF, SURFACE));
		if (selected == null) {
			return;
		}
		DianaDrop drop = selected;
		long got = counts.count(drop);
		long shares = counts.lootShares(drop);
		long kills = counts.kills(drop);
		String what = drop.source() == DianaDrop.Source.BURROW ? DianaCommand.word(kills, "burrow", "burrows")
			: drop.source() == DianaDrop.Source.ANY_MOB ? DianaCommand.word(kills, "mob", "mobs")
			: drop.mob() == null ? DianaCommand.word(kills, "kill", "kills") : DianaCommand.unit(drop.mob(), kills);
		name(ui, drop.title(), left + PAD + 8, y + 6, TextScale.BODY, dropColor(drop), true);
		ui.textAtScaled(PanelKit.grouped(got) + " from " + PanelKit.grouped(kills) + " " + what
			+ (shares > 0 ? " · " + PanelKit.grouped(shares) + " more from loot shares" : ""), left + PAD + 8 + ui.boldWidthScaled(drop.title(),
			TextScale.BODY) + 8, y + 7, TextScale.SMALL, HudTheme.secondary());
		int mf = magicFind.getAsInt();
		DropOdds.Chance chance = DropTexts.chanceNow(drop, rarity.getAsInt(), mf);
		float boxWidth = (WIDTH - 2 * PAD - 16 - 3 * 6) / 4f;
		float boxY = y + 22;
		String[] labels = {"CHANCE PER KILL", "EXPECTED BY NOW", "SINCE THE LAST", "BEST MAGIC FIND"};
		String[] values = new String[4];
		String[] notes = new String[4];
		if (chance != null) {
			values[0] = DropTexts.chance(chance);
			notes[0] = PanelKit.decimals(drop.baseChance(rarity.getAsInt()), 2) + " % base · " + mf + " % Magic Find";
			values[1] = PanelKit.decimals(DropOdds.expected(kills, chance), 2);
			notes[1] = "you have " + PanelKit.grouped(got);
		} else if (rarity.getAsInt() < 0 && DropTexts.chanceRange(drop, mf) != null) {
			// the Griffin's rarity is not known: the chance over the rarities its mob comes at
			DropOdds.Chance[] range = DropTexts.chanceRange(drop, mf);
			values[0] = DropTexts.chanceRange(range);
			notes[0] = "over the Griffin's rarities";
			values[1] = PanelKit.decimals(DropOdds.expected(kills, range[0]), 2) + " – " + PanelKit.decimals(DropOdds.expected(kills, range[1]), 2);
			notes[1] = "you have " + PanelKit.grouped(got);
		} else {
			values[0] = "–";
			notes[0] = !drop.confirmed() ? "No confirmed chance since the rework" : mf < 0 ? "Your Magic Find shows with your next drop"
				: "Your Griffin's rarity is not known";
			values[1] = "–";
			notes[1] = "only with a confirmed chance";
		}
		long since = counts.sinceDrop(drop);
		values[2] = DropTexts.since(since, drop);
		notes[2] = chance == null ? "" : DropTexts.percent(DropOdds.stillWaiting(since, chance.once())) + " of players would still be waiting";
		long best = counts.bestMagicFind(drop);
		values[3] = best < 0 ? "–" : best + " %";
		notes[3] = best < 0 ? "with your first own drop" : "the best of your own drops";
		for (int i = 0; i < labels.length; i++) {
			float x = left + PAD + 8 + i * (boxWidth + 6);
			ui.roundedSmooth(x, boxY, boxWidth, 40, Radius.XS, Draw.withOpacity(0xFFFFFFFF, 0.06f));
			ui.textAtScaled(labels[i], x + 5, boxY + 4, TextScale.SMALL, HudTheme.secondary());
			ui.textAtScaledBold(values[i], x + 5, boxY + 14, TextScale.BODY, HudTheme.text());
			ui.textAtScaled(notes[i], x + 5, boxY + 28, TextScale.SMALL * 0.9f, HudTheme.secondary());
		}
		ui.textAtScaled(rateLine(drop, got, kills) + byRarity(drop), left + PAD + 8, boxY + 46, TextScale.SMALL, HudTheme.secondary());
		long at = magicFindAt.getAsLong();
		String source = mf < 0 || at <= 0 ? "No Magic Find known yet: it comes with your next Diana drop."
			: "Magic Find " + mf + " % from your last Diana drop, " + DropTexts.ago(System.currentTimeMillis() - at) + ".";
		ui.textAtScaled(source + " Loot shares are counted apart.", left + PAD + 8, boxY + 58, TextScale.SMALL * 0.9f, HudTheme.secondary());
	}

	/** @return "Your rate: 1.8 %, likely between 0.6 % and 4.9 %", or that there are too few kills */
	private static String rateLine(DianaDrop drop, long got, long kills) {
		DropOdds.Rate rate = DropOdds.rate(got, kills);
		if (rate == null) {
			return "Your rate: too few " + (drop.source() == DianaDrop.Source.BURROW ? "burrows" : "kills") + " to tell";
		}
		return "Your rate: " + DropTexts.percent(rate.rate()) + ", likely between " + DropTexts.percent(rate.low()) + " and " + DropTexts.percent(rate.high());
	}

	/** @return " · per Griffin: Legendary 2 %, Mythic 2.5 %" where the base chance differs by rarity, with the active one marked */
	private String byRarity(DianaDrop drop) {
		if (!drop.chanceByRarity()) {
			return "";
		}
		StringBuilder text = new StringBuilder(" · base per Griffin: ");
		boolean first = true;
		for (int i = 0; i < DianaDrop.RARITIES; i++) {
			double base = drop.baseChance(i);
			if (base < 0) {
				continue;
			}
			text.append(first ? "" : ", ").append(DropTexts.RARITY_NAMES[i]).append(' ').append(PanelKit.decimals(base, 2)).append(" %");
			if (i == rarity.getAsInt()) {
				text.append(" (yours)");
			}
			first = false;
		}
		return text.toString();
	}

	// ------------------------------------------------------------------------------------------------ input

	private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ScreenInput.button(event) != ScreenInput.LEFT) {
			return super.mouseClicked(event, doubleClick);
		}
		double mouseX = event.x();
		double mouseY = event.y();
		for (int i = 0; i <= SCOPES.length; i++) {
			if (inside(mouseX, mouseY, chipX(i), top + PAD - 2, chipWidth(i), CHIP_HEIGHT)) {
				if (i < SCOPES.length) {
					range = i;
				} else if (!stats.past().isEmpty()) {
					// the past events in turn, newest first
					range = range < SCOPES.length ? SCOPES.length : SCOPES.length + (range - SCOPES.length + 1) % stats.past().size();
				}
				selected = null;
				return true;
			}
		}
		int y = tableTop + ROW;
		for (DianaDrop drop : rows) {
			if (inside(mouseX, mouseY, left + PAD, y, WIDTH - 2 * PAD, ROW)) {
				selected = drop;
				return true;
			}
			y += ROW;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(back);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
