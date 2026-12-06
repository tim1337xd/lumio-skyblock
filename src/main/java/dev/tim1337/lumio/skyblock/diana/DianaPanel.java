package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.hud.HudEditor;
import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.TextInput;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.hud.PanelClicks;
import dev.tim1337.lumio.skyblock.hud.PlainFit;

import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A Diana tracker panel in the look of the other trackers: the glass card, the family header with its range, and rows below (2026-11-28,
 * DianaPanels4.png): one thing per row, rarest first, in its rarity's color. Each panel counts its own range
 * and, with "Only what I have" (on at first), shows a thing once it occurred in that range. With the inventory, a menu or the chat open the head's
 * range becomes a switch (the foot's switch for the rest went, 2026-12-02: "Only what I have" is a row of the sheet, and the panel keeps its size
 * whether a screen is open or not); since 2026-12-04 (DianaHide.png) the head holds the range and Reset as buttons then, which clears the range for all
 * Diana trackers on its second click, and between them on a panel that shows values its price (2026-12-05, in place of how many rows were hidden); a click
 * on a row hides it, or brings it back: a hidden row is left out while playing, and with a screen open too unless the pointer is over that panel
 * (2026-12-06): then it shows dimmed with a crossed-out eye, so the panel keeps its size until the player points at it; it counts everywhere as before. A hovered panel is outlined; a click on it never reaches
 * the screen behind ({@link PanelClicks}). It shows while Diana is active, and in the HUD editor with sample numbers.
 */
abstract class DianaPanel extends AddonPanel implements PanelClicks.Target {
	/** The status as the profit trackers word it while the time stands, with the dot before the range; and its gap to the title and the range. */
	private static final String STATUS_PAUSED = "Paused";
	private static final String PAUSED = STATUS_PAUSED + " · ";
	private static final float STATUS_GAP = 6f;
	/** The status dot as the profit trackers draw theirs ({@link PanelKit#headerStatus}): its size, glow, and the text this far after its middle. */
	private static final float DOT_SIZE = 3.5f;
	private static final float DOT_GLOW_RADIUS = 4f;
	private static final float DOT_GLOW = 0.5f;
	private static final float DOT_TO_TEXT = 5f;
	/** The text's lift above the head's middle, as the API's header draws it. */
	private static final float TEXT_LIFT = 3.4f;
	private static final long MILLIS_PER_MINUTE = 60_000L;
	private static final long MINUTES_PER_HOUR = 60L;
	/** A row of the list. */
	static final int ROW = 11;
	/** What is not had yet, shown dimmed. */
	static final float DIM = 0.4f;
	private static final DianaStats.Scope[] SCOPES = {DianaStats.Scope.EVENT, DianaStats.Scope.SESSION, DianaStats.Scope.LIFETIME};
	private static final float OUTLINE_OPACITY = 0.55f;
	/** The height of the head's small texts. */
	private static final float RANGE_TEXT = 7f;
	private static final float HEAD_TEXT_Y = PanelKit.TOP + (PanelKit.TILE - RANGE_TEXT) / 2f + 0.5f;
	/** The buttons in the head while a screen is open: height, sides, how strong their fill and outline are; and the eye in front of the hidden rows. */
	private static final int BUTTON = 12;
	private static final int BUTTON_Y = PanelKit.TOP + (PanelKit.TILE - BUTTON) / 2;
	private static final int BUTTON_PAD = 4;
	/** How far the backing of the buttons' own row reaches around them, where the head is switched off. */
	private static final int ROW_BACKING = 2;
	/** The bar on a Plain panel: dark under light text (its channels summing past this), light under dark text. */
	private static final int LIGHT_TEXT_SUM = 3 * 128;
	private static final int DARK_BAR = 0xFF1C1C1E;
	private static final int LIGHT_BAR = 0xFFF2F2F7;
	private static final float BUTTON_FILL = 0.08f;
	private static final float BUTTON_OVER = 0.2f;
	private static final float BUTTON_LINE = 0.35f;
	private static final int EYE = 8;
	private static final int EYE_GAP = 2;
	private static final String EYE_ICON = "eye_off";
	private static final String RESET = "Reset";
	private static final String SHORT_EVENT = "Event";
	/** A hovered row's box: how far it reaches past the rows' sides, and its opacity. */
	private static final float ROW_OVER_REACH = 3f;
	private static final float ROW_OVER = 0.12f;
	/** What a click will do, in a tag beside the panel: its gap, sides, height and colors, which are the same on every theme. */
	private static final int TAG_GAP = 6;
	private static final int TAG_PAD = 5;
	private static final int TAG_HEIGHT = 13;
	private static final int TAG_FILL = 0xF0120F22;
	private static final int TAG_TEXT = 0xFFFFFFFF;
	/** Where the pointer is while it is not on the panel. */
	private static final float AWAY = -1000f;
	/** The names' colors on the panels, which have the HUD's theme. */
	private static final NameShades SHADES = new NameShades();
	/** The gap between a foot value and its note, and how small the "LS" mark is beside a name. */
	private static final float FOOT_GAP = 5f;
	private static final float MARK_SCALE = 0.85f;
	/** The sheet's line about hiding rows, on the panels that have rows to hide. */
	static final String HIDING_LINE = "Point at the panel to see hidden rows";
	/** The group of a panel's own rows in its sheet. */
	static final String GENERAL = "General";

	/** The panel's own range, also cycled by a click on the range in its head. */
	private final Choice<DianaStats.Scope> count = add(make().choice("count", Component.literal("Time range"), DianaStats.Scope.EVENT,
		value -> Component.literal(value.title), Choice.Style.SEGMENTED), GENERAL);
	/** What the panels share: "Only what I have". */
	private final DianaPanelsFeature panels;
	private final DianaStats stats;
	private final DianaStats sample;
	private final BooleanSupplier wanted;
	/** The range another panel counted before each had its own (2026-11-28): taken once, when this panel had none stored. */
	private final Supplier<DianaStats.Scope> former;
	private boolean takeFormer;
	/** The rows the player hid on this panel. */
	private final HiddenRows hidden = new HiddenRows(hiddenSetting());
	/** Reset, asking before it clears; and what it does with a range. */
	private final AskFirst asking = new AskFirst();
	private Consumer<DianaStats.Scope> reset = scope -> {
	};
	/** The head's buttons as last drawn, left and right end in the panel's own pixels; right 0 while one did not show. */
	private final float[] rangeSpan = new float[2];
	private final float[] priceSpan = new float[2];
	private final float[] resetSpan = new float[2];
	/** The rows as last drawn while a screen was open, for the clicks. */
	private final List<RowBox> rowBoxes = new ArrayList<>();
	/** The pointer in the panel's own pixels. */
	private float mouseX = AWAY;
	private float mouseY = AWAY;
	/** What a click at the pointer does, and the height the tag says it at; null for nothing to say. */
	private String hint;
	private float hintY;

	/** A row a click hides or brings back. */
	private record RowBox(String key, float top, float bottom) {
	}

	/** What the rows need, for the width of a Plain panel. */
	final PlainFit fit = new PlainFit();

	/**
	 * A default place (2026-11-28), in GUI pixels from its anchor's edge: clear of the hotbar and its rows, the chat, the info bar, the scoreboard and
	 * each other at GUI scale 2 on a 1080p screen; each panel names its places for smaller screens itself. A place the player chose stays theirs.
	 */
	record Place(Anchor anchor, boolean fromBottom, float x, float y) {
	}

	/** Mobs at the top left, under the info bar's height. */
	static final Place MOBS_PLACE = new Place(Anchor.LEFT, false, 8f, 36f);
	/** Stats beside the chat's column, under the info bar's height. */
	static final Place STATS_PLACE = new Place(Anchor.LEFT, false, 300f, 36f);
	/** Loot at the bottom right, beside the hotbar and under the scoreboard. */
	static final Place LOOT_PLACE = new Place(Anchor.RIGHT, true, 8f, 44f);

	DianaPanel(String id, String name, String description, Place place, DianaStats stats, DianaStats sample, BooleanSupplier wanted,
		Supplier<DianaStats.Scope> former, DianaPanelsFeature panels) {
		// off at first, like every Diana part: its own switch, since the parts were split (2026-11-28)
		super(id, name, description, false, place.anchor(), place.fromBottom(), place.x(), place.y());
		this.stats = stats;
		this.sample = sample;
		this.wanted = wanted;
		this.former = former;
		this.panels = panels;
		// each panel a feature of the Diana page, in its PANELS section (2026-12-01)
		pageGroup(DianaFeature.PANELS_GROUP);
		// a panel without ranges has none to choose
		count.visibleWhen(this::showsRange);
		offerCardSize();
		offerNoBackground();
		offerHeader();
		iconName("skull");
		PanelClicks.add(this);
	}

	private TextInput hiddenSetting() {
		TextInput setting = add(make().text(HiddenRows.KEY, Component.literal("Hidden rows"), "", false));
		// no row of its own: a click on the panel's rows sets it
		setting.visibleWhen(() -> false);
		setting.hideFromRecent();
		return setting;
	}

	/** Told what Reset does: it clears a range for all Diana trackers. */
	final void onReset(Consumer<DianaStats.Scope> action) {
		reset = action;
	}

	/**
	 * The rows every Diana panel's sheet ends its one group with, after the panel's own (2026-12-01): "Only what I have", one value shared by Diana mobs and
	 * Diana loot, on the panels that have it; "Place on screen"; then the Look row. Their numbers are reset in the
	 * panels' heads. Called last in each panel's constructor.
	 */
	final void sharedRows() {
		if (hasOnlyMine()) {
			add(make().derivedToggle("only_mine", Component.literal("Only what I have"), panels::onlyMine, panels::setOnlyMine), GENERAL,
				"Rows appear once you met or got them");
		}
		var place = make().action("place", Component.literal("Place on screen"), Component.literal("Edit HUD layout"), false, HudEditor::open);
		if (hidesRows()) {
			// the sheet's one line about hiding rows (2026-12-06): how a hidden one comes back
			add(place, GENERAL, HIDING_LINE);
		} else {
			add(place, GENERAL);
		}
		lookIn(GENERAL);
	}

	@Override
	public void load(JsonObject json) {
		takeFormer = former != null && !json.has("count");
		super.load(json);
	}

	/** @return the counts shown: the real ones, or the sample in the HUD editor while nothing was counted */
	final DianaCounts counts() {
		if (takeFormer) {
			takeFormer = false;
			count.set(former.get());
		}
		DianaCounts real = stats.counts(scope());
		return simulated() && real.mobs() == 0 && real.burrows == 0 ? sample.counts(DianaStats.Scope.EVENT) : real;
	}

	/** @return what the counts cover: this panel's own range */
	DianaStats.Scope scope() {
		return count.get();
	}

	/** @return whether only what occurred in the range shows */
	final boolean onlyMine() {
		return panels.onlyMine();
	}

	@Override
	public final boolean shown(Minecraft client) {
		return wanted.getAsBoolean() || simulated();
	}

	@Override
	public final boolean inEditorWhenHidden() {
		return false;
	}

	/** Used with the mouse while a menu or the chat is open: it stays as it is behind menus. */
	@Override
	public final boolean usedInMenus() {
		return true;
	}

	@Override
	public final int panelWidth() {
		// the width seen while playing, also with a screen open: the head's buttons fit into it (2026-12-06)
		return hugs() ? fit.hug(Math.round(cardWidth() * HUG_MOST)) : fit.width(cardWidth(), !hasBackground());
	}

	/** A hugging panel grows past the width set for it as far as its full names need, up to this many times that width; beyond, a name is cut. */
	static final float HUG_MOST = 1.5f;

	/**
	 * @return whether the panel is as wide as its rows need in both styles, its names in full up to {@link #HUG_MOST} times the width set (2026-12-01,
	 *         the loot panel: "Enchanted Anci…" although the panel should hug its content); the others keep the width set on glass
	 */
	boolean hugs() {
		return false;
	}

	@Override
	public final int panelHeight() {
		return contentTop() + Math.round(bodyHeight()) + PanelKit.BOTTOM;
	}

	/** @return the height of the rows and what comes under them */
	abstract float bodyHeight();

	/**
	 * Whether a menu or the chat is open, as the panel learns it: the clicks, the head's buttons and the hidden rows follow it. With nothing hidden the size
	 * stays the same (2026-12-06: the buttons fit into the width seen while playing, the title giving way); the size test asks it both ways.
	 */
	static java.util.function.BooleanSupplier screenOpen = PanelClicks::screenOpen;

	/** @return whether the panel takes clicks: a menu or the chat is open, and it is no sample in the HUD editor */
	private boolean switches() {
		return screenOpen.getAsBoolean() && !simulated();
	}

	/** @return whether the head shows its buttons */
	private boolean controls() {
		return showsRange() && switches();
	}

	@Override
	public final boolean clickable() {
		return isEnabled() && wanted.getAsBoolean() && !simulated();
	}

	@Override
	public final void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		int width = panelWidth();
		int height = panelHeight();
		drawGlass(ui, width, height, PanelKit.RADIUS);
		float[] mouse = switches() ? pointerIn.apply(this) : null;
		mouseX = mouse == null ? AWAY : mouse[0];
		mouseY = mouse == null ? AWAY : mouse[1];
		hint = null;
		rowBoxes.clear();
		rangeSpan[1] = 0f;
		priceSpan[1] = 0f;
		resetSpan[1] = 0f;
		fit.begin();
		boolean head = contentTop() == PanelKit.CONTENT_TOP;
		String name = nameText();
		float titleEnd = head ? PanelKit.headerTitleEnd(ui, name) : PanelKit.PAD;
		boolean controls = controls();
		if (!controls) {
			asking.forget();
		}
		if (head) {
			// what the head needs while playing: the panel keeps that width with a screen open too
			measureHead(ui, titleEnd);
		}
		if (head && controls) {
			// the title keeps its room while playing; with a screen open it gives way to the buttons where they have none beside it
			float left = drawControls(ui, width, titleEnd, false);
			familyHeader(ui, width, icon(), tile(), titleBefore(ui, name, titleEnd, left), "", 0, false);
		} else {
			familyHeader(ui, width, icon(), tile(), name, "", 0, false);
			if (head) {
				drawBesideTitle(ui, width, titleEnd);
			}
		}
		drawRows(ui, contentTop());
		if (!head && controls) {
			// without a head the buttons are a row of their own over the top of the rows, so the panel keeps its height
			drawControls(ui, width, PanelKit.PAD, true);
		}
		fit.end();
		if (mouse != null && !Draw.plain()) {
			// a Plain panel shows its bounds itself
			ui.ring(0, 0, width, height, Math.round(PanelKit.RADIUS), 1, Draw.withOpacity(HudTheme.text(), OUTLINE_OPACITY));
		}
		if (hint != null) {
			drawHint(ui, width);
		}
	}

	/** The head while playing: the range as text at its right, the status beside the title. */
	private void drawBesideTitle(Canvas ui, int width, float titleEnd) {
		float rangeWidth = showsRange() ? drawRange(ui, width, titleEnd) : 0f;
		drawStatus(ui, titleEnd, width - PanelKit.PAD - (rangeShown ? rangeWidth : 0f));
	}

	/**
	 * What the head needs while playing, the same whether a screen is open or not: the title, the range and the status beside it, as if all of it
	 * showed. A panel that hugs its rows makes room for it, with the icon tile; the buttons a screen brings never widen it.
	 */
	private void measureHead(Canvas ui, float titleEnd) {
		boolean range = showsRange();
		boolean paused = range && !showsStatus() && pausedNow();
		float rangeWidth = range ? ui.widthScaled(scope().title, PanelKit.SMALL) + (paused ? ui.widthScaled(PAUSED, PanelKit.SMALL) : 0f) : 0f;
		float beside = rangeWidth + statusWidth(ui);
		fit.measure(titleEnd + (beside > 0f ? PlainFit.NAME_GAP + beside : 0f) + PanelKit.PAD);
		// "Paused" gives way and comes and goes: in the Minecraft font a panel grows for its name and its range only
		fit.grow(titleEnd + (range ? PlainFit.COLUMN_GAP + ui.widthScaled(scope().title, PanelKit.SMALL) : 0f) + PanelKit.PAD);
	}

	/** @return the title as the head shows it: whole, or cut to end before the buttons (where it ends whole, it may run up to {@code left}) */
	private static String titleBefore(Canvas ui, String name, float titleEnd, float left) {
		if (left >= titleEnd + PanelKit.HEADER_GAP - HeadControls.ROUNDING) {
			return name;
		}
		float room = left - PanelKit.HEADER_GAP - PanelKit.headerTitleX();
		return room <= 0f ? "" : BoldText.fit(ui, name, room, PanelKit.TITLE, HudTheme.text());
	}

	/**
	 * The range as one word at the head's right, where the profit trackers show theirs (2026-11-28), and a quiet "Paused" before it while no action came
	 * within "Pause after". Beside the title they give way by {@link HeadForm}.
	 *
	 * @param titleEnd where the title ends
	 * @return how wide the range is, with the "Paused" before it, as if all of it showed
	 */
	private float drawRange(Canvas ui, int width, float titleEnd) {
		String range = scope().title;
		float rangeWidth = ui.widthScaled(range, PanelKit.SMALL);
		// never on the sample in the HUD editor; a panel with the trackers' status shows it there instead
		boolean paused = !showsStatus() && pausedNow();
		float pausedWidth = paused ? ui.widthScaled(PAUSED, PanelKit.SMALL) : 0f;
		float aloneWidth = paused ? ui.widthScaled(STATUS_PAUSED, PanelKit.SMALL) : 0f;
		float right = width - PanelKit.PAD;
		HeadForm form = HeadForm.of(right - titleEnd - PanelKit.HEADER_GAP, aloneWidth, rangeWidth, pausedWidth - aloneWidth);
		rangeShown = form.range();
		float x = right - rangeWidth;
		if (rangeShown) {
			ui.textAtScaled(range, x, HEAD_TEXT_Y, PanelKit.SMALL, HudTheme.secondary());
		}
		if (paused && form.status()) {
			String shown = rangeShown ? PAUSED : STATUS_PAUSED;
			ui.textAtScaled(shown, rangeShown ? x - pausedWidth : right - aloneWidth, HEAD_TEXT_Y, PanelKit.SMALL, HudTheme.secondary());
		}
		return rangeWidth + pausedWidth;
	}

	/**
	 * The head while a menu or the chat is open (2026-12-04, DianaHide.png): the range, the price where the panel shows values, and Reset as buttons at the
	 * right ({@link HeadControls}), the status between them and the title as far as it has room. Reset asking for its second click stands there alone.
	 * They fit into the panel's width as it is while playing (2026-12-06): shortened first, then the title gives way.
	 *
	 * @param row whether they stand in a row of their own over the top of the rows (the head is switched off), on an opaque bar of their own
	 * @return where the leftmost button starts
	 */
	private float drawControls(Canvas ui, int width, float titleEnd, boolean row) {
		float right = width - PanelKit.PAD;
		DianaStats.Scope scope = scope();
		SkyBlockPrices.Mode mode = priceShown();
		String price = mode == null ? "" : HeadPrice.title(mode);
		String shortPrice = mode == null ? "" : HeadPrice.shortTitle(mode);
		String range = scope.title;
		String shortRange = scope == DianaStats.Scope.EVENT ? SHORT_EVENT : range;
		String ask = "Clear " + scope.spoken + "?";
		HeadControls.Widths widths = new HeadControls.Widths(buttonWidth(ui, range), buttonWidth(ui, shortRange), mode == null ? 0f : buttonWidth(ui, price),
			mode == null ? 0f : buttonWidth(ui, shortPrice), buttonWidth(ui, RESET), (float) Math.ceil(ui.boldWidthScaled(ask, PanelKit.SMALL)) + 2 * BUTTON_PAD);
		boolean asks = asking.asks(scope.ordinal(), System.currentTimeMillis());
		HeadControls.Placed placed = HeadControls.place(titleEnd, right, PanelKit.HEADER_GAP, widths);
		float left = asks ? right - widths.asking() : placed.left();
		if (row) {
			// across the whole panel and opaque, so the row is a bar of its own and no row's text shows through or beside it
			float from = PanelKit.PAD - ROW_BACKING;
			ui.roundedSmooth(from, BUTTON_Y - ROW_BACKING, width - 2 * from, BUTTON + 2 * ROW_BACKING, Radius.XS, rowBar());
		}
		if (asks) {
			span(resetSpan, left, right);
			ui.roundedSmooth(left, BUTTON_Y, widths.asking(), BUTTON, Radius.XS, PanelKit.RED);
			ui.textAtScaledBold(ask, left + BUTTON_PAD, HEAD_TEXT_Y, PanelKit.SMALL, TAG_TEXT);
			if (on(resetSpan, mouseX, mouseY)) {
				say("Clears it on all Diana trackers", BUTTON_Y + BUTTON / 2f);
			}
		} else {
			HeadControls form = placed.form();
			button(ui, resetSpan, placed.reset(), widths.reset(), RESET, PanelKit.RED_TEXT, "Click to clear " + scope.spoken);
			if (widths.priceIn(form) > 0f) {
				button(ui, priceSpan, placed.price(), widths.priceIn(form), form == HeadControls.FULL ? price : shortPrice, HudTheme.text(),
					"Click to switch the price");
			}
			button(ui, rangeSpan, placed.range(), widths.rangeIn(form), form == HeadControls.SHORT_BOTH ? shortRange : range, HudTheme.text(),
				"Click to switch the range");
		}
		if (row) {
			return left;
		}
		if (showsStatus()) {
			drawStatus(ui, titleEnd, left);
		} else if (pausedNow() && titleEnd + STATUS_GAP + ui.widthScaled(STATUS_PAUSED, PanelKit.SMALL) <= left - STATUS_GAP) {
			ui.textAtScaled(STATUS_PAUSED, titleEnd + STATUS_GAP, HEAD_TEXT_Y, PanelKit.SMALL, HudTheme.secondary());
		}
		return left;
	}

	/** @return the opaque bar under the buttons' own row: the theme's slot color, or on a Plain panel (no slots) a dark or light one under its text */
	private static int rowBar() {
		int slot = HudTheme.slot();
		if (slot != 0) {
			return 0xFF000000 | slot;
		}
		int text = HudTheme.text();
		int light = (text >> 16 & 0xFF) + (text >> 8 & 0xFF) + (text & 0xFF);
		return light > LIGHT_TEXT_SUM ? DARK_BAR : LIGHT_BAR;
	}

	/** @return a button's width for its text, in whole pixels */
	private static float buttonWidth(Canvas ui, String text) {
		return (float) Math.ceil(ui.widthScaled(text, PanelKit.SMALL)) + 2 * BUTTON_PAD;
	}

	/** @param does what a click on it does, said while the pointer is on it */
	private void button(Canvas ui, float[] span, float x, float width, String text, int color, String does) {
		span(span, x, x + width);
		boolean over = on(span, mouseX, mouseY);
		ui.roundedSmooth(x, BUTTON_Y, width, BUTTON, Radius.XS, Draw.withOpacity(color, over ? BUTTON_OVER : BUTTON_FILL));
		ui.ring(Math.round(x), BUTTON_Y, Math.round(width), BUTTON, Radius.XS, 1, Draw.withOpacity(color, BUTTON_LINE));
		ui.textAtScaled(text, x + BUTTON_PAD, HEAD_TEXT_Y, PanelKit.SMALL, color);
		if (over) {
			say(does, BUTTON_Y + BUTTON / 2f);
		}
	}

	private static void span(float[] span, float left, float right) {
		span[0] = left;
		span[1] = right;
	}

	/** @return whether a point is on a button as last drawn */
	private static boolean on(float[] span, float x, float y) {
		return span[1] > 0f && x >= span[0] && x < span[1] && y >= BUTTON_Y && y < BUTTON_Y + BUTTON;
	}

	private void say(String what, float middle) {
		hint = what;
		hintY = middle;
	}

	/** What a click will do, in a small tag beside the panel: right of it where the screen has room, else left of it. */
	private void drawHint(Canvas ui, int width) {
		int[] box = hudBounds();
		float scale = box[2] / (float) Math.max(1, width);
		int tagWidth = (int) Math.ceil(ui.widthScaled(hint, PanelKit.SMALL)) + 2 * TAG_PAD;
		boolean right = box[0] + box[2] + (TAG_GAP + tagWidth) * scale <= Minecraft.getInstance().getWindow().getGuiScaledWidth();
		int x = right ? width + TAG_GAP : -TAG_GAP - tagWidth;
		int y = Math.round(hintY - TAG_HEIGHT / 2f);
		ui.roundedSmooth(x, y, tagWidth, TAG_HEIGHT, Radius.XS, TAG_FILL);
		ui.ring(x, y, tagWidth, TAG_HEIGHT, Radius.XS, 1, accentArgb());
		ui.textAtScaled(hint, x + TAG_PAD, y + (TAG_HEIGHT - RANGE_TEXT) / 2f + 0.5f, PanelKit.SMALL, TAG_TEXT);
	}

	// ------------------------------------------------------------------------------------------------ hidden rows

	/** @return whether the player hid a row; in the HUD editor's simulation the panel's sample row counts as hidden while none is */
	final boolean isHidden(String key) {
		return hidden.has(key) || simulated() && hidden.isEmpty() && key.equals(sampleHidden());
	}

	/**
	 * @return whether a row is drawn now: a hidden one only while a menu or the chat is open and the pointer is over this panel (2026-12-06; else it
	 *         stays hidden and the panel keeps its size), and in the HUD editor's simulation
	 */
	final boolean drawsRow(String key) {
		return simulated() || !isHidden(key) || pointerOver();
	}

	/** @return whether a menu or the chat is open and the pointer is over the panel as last drawn, a few pixels past it included */
	private boolean pointerOver() {
		return switches() && pointerIn.apply(this) != null;
	}

	/** Where the pointer is in a panel's own pixels while a screen is open, or null off it; a seam for the size test. */
	static java.util.function.Function<PanelClicks.Target, float[]> pointerIn = PanelClicks::mouseIn;

	/** @return whether the panel has rows a click hides */
	private boolean hidesRows() {
		return !sampleHidden().isEmpty();
	}

	/** @return the row that shows in the HUD editor's simulation how a hidden one looks; "" for a panel whose rows cannot be hidden */
	String sampleHidden() {
		return "";
	}

	/** @return how far a hidden row's name moves in for its crossed-out eye */
	static float eyeRoom(boolean gone) {
		return gone ? EYE + EYE_GAP : 0f;
	}

	/** Draws the crossed-out eye in front of a hidden row's name. */
	static void eye(Canvas ui, boolean gone, float x, float y, float height) {
		if (gone) {
			ui.icon(EYE_ICON, Math.round(x), Math.round(y + (height - EYE) / 2f - 0.5f), EYE, Draw.withOpacity(HudTheme.text(), DIM));
		}
	}

	/**
	 * Before a row's texts are drawn: keeps its place for the clicks, with its box and what a click does while the pointer is on it.
	 *
	 * @param key  what hiding it is kept under
	 * @param gone whether it is hidden
	 */
	final void row(Canvas ui, String key, float y, float height, boolean gone) {
		if (!switches()) {
			return;
		}
		rowBoxes.add(new RowBox(key, y, y + height));
		if (mouseY >= y && mouseY < y + height && onRows(mouseX)) {
			float left = PanelKit.PAD - ROW_OVER_REACH;
			ui.roundedSmooth(left, y - 0.5f, panelWidth() - 2 * left, height, Radius.XXS, Draw.withOpacity(HudTheme.text(), ROW_OVER));
			say(gone ? "Click to show" : "Click to hide", y + height / 2f);
		}
	}

	private boolean onRows(float x) {
		return x >= 0f && x < panelWidth();
	}

	/** @return a name's color as the panels show it on the HUD's theme */
	static int shade(int color) {
		return SHADES.shown(color);
	}

	/** Whether the head's range has room while playing: the status ends where it starts. */
	private boolean rangeShown;

	/** @return whether the ritual's time stands now: never on the sample in the HUD editor */
	private boolean pausedNow() {
		return !simulated() && dev.tim1337.lumio.skyblock.SkyBlockFeatures.DIANA.paused();
	}

	/**
	 * The hunt's status in the head, right after the title (2026-12-01, the loot panel, DianaPanels4.png): the profit trackers' green dot and the
	 * active time ("20 h 15 m") while hunting; a gray dot and a quiet "Paused" while the time stands. Without room for the text its dot stays, without
	 * room for the dot nothing.
	 *
	 * @param titleEnd where the title ends
	 * @param right    where the range starts: the status never reaches into it
	 * @return how wide it is with its gaps, as if all of it showed; 0 for a panel without it
	 */
	private float drawStatus(Canvas ui, float titleEnd, float right) {
		if (!showsStatus()) {
			return 0f;
		}
		boolean paused = pausedNow();
		String meta;
		if (paused) {
			meta = STATUS_PAUSED;
		} else {
			long minutes = statusMillis() / MILLIS_PER_MINUTE;
			if (minutes != statusMinutes) {
				statusMinutes = minutes;
				statusText = activeTime(minutes);
			}
			meta = statusText;
		}
		float x = titleEnd + STATUS_GAP;
		float middle = PanelKit.TOP + PanelKit.TILE / 2f;
		float dotX = x + DOT_SIZE / 2f;
		int dot = paused ? HudTheme.secondary() : PanelKit.GREEN;
		if (x + DOT_SIZE <= right) {
			if (!paused) {
				ui.softLight(dotX, middle, DOT_GLOW_RADIUS, Draw.withOpacity(PanelKit.GREEN, DOT_GLOW));
			}
			ui.discAt(dotX, middle, DOT_SIZE, dot);
		}
		float textX = dotX + DOT_TO_TEXT;
		float textWidth = paused ? ui.widthScaled(meta, PanelKit.META) : ui.boldWidthScaled(meta, PanelKit.META);
		if (textX + textWidth <= right - STATUS_GAP) {
			if (paused) {
				ui.textAtScaled(meta, textX, middle - TEXT_LIFT, PanelKit.META, HudTheme.secondary());
			} else {
				ui.textAtScaledBold(meta, textX, middle - TEXT_LIFT, PanelKit.META, HudTheme.text());
			}
		}
		return 2f * STATUS_GAP + DOT_SIZE / 2f + DOT_TO_TEXT + textWidth;
	}

	/** @return how wide the status is with its gaps, as if all of it showed, without drawing it; 0 for a panel without it */
	private float statusWidth(Canvas ui) {
		if (!showsStatus()) {
			return 0f;
		}
		boolean paused = pausedNow();
		if (!paused) {
			long minutes = statusMillis() / MILLIS_PER_MINUTE;
			if (minutes != statusMinutes) {
				statusMinutes = minutes;
				statusText = activeTime(minutes);
			}
		}
		float textWidth = paused ? ui.widthScaled(STATUS_PAUSED, PanelKit.META) : ui.boldWidthScaled(statusText, PanelKit.META);
		return 2f * STATUS_GAP + DOT_SIZE / 2f + DOT_TO_TEXT + textWidth;
	}

	/** @return the active time as the head words it: "20 h 15 m", "42 m" (whole minutes) */
	static String activeTime(long minutes) {
		long shown = Math.max(0L, minutes);
		long hours = shown / MINUTES_PER_HOUR;
		return hours > 0 ? hours + " h " + shown % MINUTES_PER_HOUR + " m" : shown + " m";
	}

	/** The active time as the head shows it, made again only when its minute changes. */
	private long statusMinutes = -1;
	private String statusText = "";

	/** @return whether the head shows the trackers' status (the dot and the active time) */
	boolean showsStatus() {
		return false;
	}

	/** @return the active time the status shows */
	long statusMillis() {
		return 0L;
	}

	abstract void drawRows(Canvas ui, float top);

	/** @return the price type the panel's values are at, shown as a button in its head; null for a panel that shows no values */
	SkyBlockPrices.Mode priceShown() {
		return null;
	}

	/** Moves the panel's price type on by a click on its button; only on a panel that shows values. @param step 1 forward, -1 back */
	void switchPrice(int step) {
	}

	/** @return whether the head shows the range as a switch: not on a panel without ranges */
	boolean showsRange() {
		return true;
	}

	/** @return the head's icon */
	String icon() {
		return "skull";
	}

	/** @return whether the panel has "Only what I have" (a row of its sheet): not on a panel that always shows every row */
	boolean hasOnlyMine() {
		return true;
	}

	/** @return the head's tile, in the panel's own color */
	abstract int[] tile();

	@Override
	public final void click(float x, float y, int button) {
		if (on(resetSpan, x, y)) {
			DianaStats.Scope range = scope();
			if (button == ScreenInput.LEFT && asking.click(range.ordinal(), System.currentTimeMillis())) {
				reset.accept(range);
			}
			return;
		}
		asking.forget();
		if (on(rangeSpan, x, y)) {
			// Event, Session, All time, then Event again; a right click goes back, as in the profit trackers
			int step = button == ScreenInput.LEFT ? 1 : -1;
			count.set(SCOPES[Math.floorMod(scope().ordinal() + step, SCOPES.length)]);
			LumioApi.saveSoon();
		} else if (on(priceSpan, x, y)) {
			// Insta sell, Insta buy, NPC, then Insta sell again; a right click goes back
			switchPrice(button == ScreenInput.LEFT ? 1 : -1);
			LumioApi.saveSoon();
		} else if (button == ScreenInput.LEFT && onRows(x)) {
			for (RowBox row : rowBoxes) {
				if (y >= row.top() && y < row.bottom()) {
					hidden.change(row.key());
					LumioApi.saveSoon();
					return;
				}
			}
		}
	}

	/** @return a color dimmed when the thing was not had yet */
	static int dimmed(int color, boolean had) {
		return had ? color : Draw.withOpacity(color, DIM);
	}

	/** Draws the foot: a line, then one row of totals ("Mobs  3,999  197 / h"); @return its height */
	final float foot(Canvas ui, float y, String label, String value, String extra) {
		float height = line(ui, panelWidth(), y);
		return height + footRow(ui, y + height, label, value, HudTheme.text(), extra);
	}

	/** Draws one row of totals: the label quiet on the left, the value bold on the right and a quiet note after it; @return its height */
	final float footRow(Canvas ui, float y, String label, String value, int valueColor, String extra) {
		float right = panelWidth() - PanelKit.PAD;
		ui.textAtScaled(label, PanelKit.PAD, y + 1f, PanelKit.META, HudTheme.secondary());
		float extraWidth = extra.isEmpty() ? 0f : ui.widthScaled(extra, PanelKit.SMALL);
		if (!extra.isEmpty()) {
			ui.textAtScaled(extra, right - extraWidth, y + 1.5f, PanelKit.SMALL, HudTheme.secondary());
		}
		float valueRight = right - (extra.isEmpty() ? 0f : extraWidth + FOOT_GAP);
		ui.textAtScaledBold(value, valueRight - ui.boldWidthScaled(value, PanelKit.META), y + 1f, PanelKit.META, valueColor);
		fit.row(PanelKit.PAD + ui.widthScaled(label, PanelKit.META), ui.boldWidthScaled(value, PanelKit.META) + (extra.isEmpty() ? 0f : extraWidth + FOOT_GAP));
		return ROW;
	}

	/** Draws a small "LS" mark after a name, and its count when there is one; @return how wide it is */
	static float lootShareMark(Canvas ui, float x, float y, long count) {
		String mark = count > 0 ? "LS " + PanelKit.grouped(count) : "LS";
		ui.textAtScaledBold(mark, x, y + 2f, PanelKit.SMALL * MARK_SCALE, HudTheme.secondary());
		return ui.boldWidthScaled(mark, PanelKit.SMALL * MARK_SCALE);
	}

	/** Draws the line between the rare and the common rows; @return its height */
	static float line(Canvas ui, int width, float y) {
		PanelKit.divider(ui, width, y + 3f);
		return 7f;
	}
}
