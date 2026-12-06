package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.function.BooleanSupplier;

/**
 * The Crown of Avarice tracker (2026-12-01, CrownTracker.png, "bar first, time left"): a module of its own on the Diana page, off at first. The bar
 * leads: the coins in the worn crown large, the next step and the percentage beside it, a thick bar, under it what is missing and about how long that
 * takes at the hunt's pace. Below, smaller, one range at a time (2026-12-02), switched in the head as in the other Diana panels: the coins the crown
 * took in, per hour, the kills and the time. The time is the crown's own (2026-12-03): the hunt's active time while the crown was followed and took
 * coins in ({@link DianaStats#crownFills}), and the rate is the coins gained in it over it. The head has the trackers' dot and that time, or "Paused".
 * The crown is read from the helmet slot whenever the server sends it anew ({@link CrownReading}); its gains count in the Diana ranges
 * ({@link DianaStats#crown}). The panel is as wide as its content needs. It shows while Diana is active, and in the HUD editor with sample numbers.
 */
public final class DianaCrownPanel extends DianaPanel {
	private static final int[] TILE = {0xFFFFD34D, 0xFFE8A33C};
	private static final int GOLD = 0xFFFFD34D;
	/** A crown's custom data key of the coins it consumed. */
	private static final String COLLECTED = "collected_coins";
	/** The default place: at the top right, under the info bar's height, above the scoreboard. */
	private static final Place CROWN_PLACE = new Place(Anchor.RIGHT, false, 8f, 36f);
	/** The amount's line, the bar's gap above and its thickness, and the line under the bar, in panel pixels. */
	private static final float HERO_ROW = 16f;
	private static final float BAR_GAP = 3f;
	private static final float BAR_HEIGHT = 5f;
	private static final float UNDER_BAR = 12f;
	/** The step after the amount sits this much lower than the amount, on its baseline; the gap between them. */
	private static final float STEP_DROP = 4f;
	private static final float STEP_GAP = 3f;
	/** The line between the crown and the range's rows. */
	private static final float LINE_HEIGHT = 7f;
	/** The range's rows, as {@link #rows} gives their values. */
	static final String[] LABELS = {"Coins", "Per hour", "Kills", "Time"};
	private static final String NO_CROWN = "Put on the crown to read it";
	private static final long MILLIS_PER_MINUTE = 60_000L;
	/** The sample in the HUD editor: a crown on its way to a billion, as the mockup. */
	private static final CrownReading SAMPLE = new CrownReading("", 620_000_000L);

	private final DianaStats stats;
	private final DianaStats sample;
	private final CrownCounter counter = new CrownCounter();
	/** The helmet stack of the last look: the server sends a new one when the crown changes, so the same one needs no second read. */
	private ItemStack lastHead = ItemStack.EMPTY;
	/** What that stack read as: null when it is no crown. */
	private CrownReading worn;
	/** The texts shown, made again only when what they show changes. */
	private long shownKey = Long.MIN_VALUE;
	private DianaStats.Scope shownScope;
	private Texts texts;

	/** What the panel writes, made once per change. */
	private record Texts(String amount, String step, String percent, float fraction, String missing, String timeLeft, String[] rows) {
	}

	DianaCrownPanel(DianaStats stats, DianaStats sample, BooleanSupplier wanted, DianaPanelsFeature panels) {
		super("diana_crown", "Crown of Avarice", "The crown's coins and the time to its next step.", CROWN_PLACE, stats, sample, wanted, null, panels);
		defaultPlaceOn(Screen.MEDIUM, Anchor.CENTER, false, 0f, 46f, 0.75f);
		defaultPlaceOn(Screen.SMALL, Anchor.RIGHT, false, 101f, 46f, 0.6f);
		summary("Coins in the crown, time to the next step");
		iconName("crown");
		searchWords("crown avarice coins consumed next step time left magic find");
		this.stats = stats;
		this.sample = sample;
		sharedRows();
	}

	/**
	 * Every tick while Diana is active and the module is on: the helmet is read again only when the server sent a new stack, and what the crown
	 * gained since the last reading counts in every range, with its own time.
	 */
	void tick(Player player, long now) {
		if (!isEnabled() || player == null) {
			away(now);
			return;
		}
		ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
		if (head != lastHead) {
			lastHead = head;
			worn = read(head);
		}
		counter.look(worn, stats, now);
	}

	/** Every tick while Diana is not active: the crown is not followed, so its time stands. */
	void away(long now) {
		counter.away(stats, now);
	}

	/** @return the crown's reading, or null when the helmet is no Crown of Avarice */
	private static CrownReading read(ItemStack head) {
		String id = ItemGains.idOf(head);
		if (!CrownReading.isCrown(id)) {
			return null;
		}
		CustomData data = head.get(DataComponents.CUSTOM_DATA);
		long collected = data == null ? -1L : data.copyTag().getLongOr(COLLECTED, -1L);
		return CrownReading.of(id, ItemGains.uuidOf(head), collected, ItemGains.loreLines(head));
	}

	@Override
	int[] tile() {
		return TILE;
	}

	@Override
	String icon() {
		return "crown";
	}

	/** As wide as its content needs, in both styles (2026-12-02). */
	@Override
	boolean hugs() {
		return true;
	}

	@Override
	boolean hasOnlyMine() {
		return false;
	}

	@Override
	boolean showsStatus() {
		return true;
	}

	/** @return the crown's own time in the range shown, as the Time row */
	@Override
	long statusMillis() {
		return shownCounts().crownMillis;
	}

	/** @return the range shown: the real one, or the sample's (which has a session and an event) */
	private DianaCounts shownCounts() {
		if (useSample()) {
			return sample.counts(scope() == DianaStats.Scope.SESSION ? DianaStats.Scope.SESSION : DianaStats.Scope.EVENT);
		}
		return stats.counts(scope());
	}

	/** @return whether the HUD editor shows the sample: while no crown was read and it took in nothing yet */
	private boolean useSample() {
		return simulated() && counter.latest() == null && stats.counts(DianaStats.Scope.EVENT).crownCoins == 0;
	}

	@Override
	float bodyHeight() {
		Texts shown = texts();
		float hero = HERO_ROW + (shown.step().isEmpty() ? 0f : BAR_GAP + BAR_HEIGHT + UNDER_BAR);
		return hero + LINE_HEIGHT + LABELS.length * ROW;
	}

	@Override
	void drawRows(Canvas ui, float top) {
		Texts shown = texts();
		float right = panelWidth() - PanelKit.PAD;
		float y = top;
		// the amount large, the next step after it, the percentage at the right
		int amountColor = shown.amount().equals(NO_CROWN) ? HudTheme.secondary() : 0xFF000000 | GOLD;
		float amountScale = shown.amount().equals(NO_CROWN) ? PanelKit.META : PanelKit.HERO_MEDIUM;
		float amountY = shown.amount().equals(NO_CROWN) ? y + STEP_DROP : y;
		ui.textAtScaledBold(shown.amount(), PanelKit.PAD, amountY, amountScale, amountColor);
		float amountWidth = ui.boldWidthScaled(shown.amount(), amountScale);
		float stepWidth = 0f;
		float percentWidth = 0f;
		if (!shown.step().isEmpty()) {
			ui.textAtScaled(shown.step(), PanelKit.PAD + amountWidth + STEP_GAP, y + STEP_DROP, PanelKit.META, HudTheme.secondary());
			stepWidth = STEP_GAP + ui.widthScaled(shown.step(), PanelKit.META);
			percentWidth = ui.boldWidthScaled(shown.percent(), PanelKit.TITLE);
			ui.textAtScaledBold(shown.percent(), right - percentWidth, y + STEP_DROP - 1f, PanelKit.TITLE, HudTheme.text());
		}
		fit.row(PanelKit.PAD + amountWidth + stepWidth, percentWidth);
		y += HERO_ROW;
		if (!shown.step().isEmpty()) {
			// the thick bar, then what is missing and the time it takes; no estimate while paused or without a pace
			y += BAR_GAP;
			PanelKit.bar(ui, PanelKit.PAD, y, right - PanelKit.PAD, BAR_HEIGHT, shown.fraction(), 0xFF000000 | GOLD);
			y += BAR_HEIGHT + 2f;
			ui.textAtScaled(shown.missing(), PanelKit.PAD, y + 1f, PanelKit.SMALL, HudTheme.secondary());
			float leftWidth = 0f;
			if (!shown.timeLeft().isEmpty()) {
				leftWidth = ui.boldWidthScaled(shown.timeLeft(), PanelKit.SMALL);
				ui.textAtScaledBold(shown.timeLeft(), right - leftWidth, y + 1f, PanelKit.SMALL, HudTheme.text());
			}
			fit.row(PanelKit.PAD + ui.widthScaled(shown.missing(), PanelKit.SMALL), leftWidth);
			y += UNDER_BAR;
		}
		y += line(ui, panelWidth(), y);
		for (int i = 0; i < LABELS.length; i++) {
			y += footRow(ui, y, LABELS[i], shown.rows()[i], i == 0 ? 0xFF000000 | GOLD : HudTheme.text(), "");
		}
	}

	/** @return the texts, made again only when a number they show changed (the times by the minute) */
	private Texts texts() {
		boolean useSample = useSample();
		DianaStats from = useSample ? sample : stats;
		CrownReading reading = useSample ? SAMPLE : counter.latest();
		DianaCounts session = from.counts(DianaStats.Scope.SESSION);
		DianaCounts event = from.counts(DianaStats.Scope.EVENT);
		DianaCounts range = shownCounts();
		boolean paused = !useSample && !simulated() && from.paused();
		long key = (reading == null ? -1L : reading.coins()) * 31 + session.crownTimedCoins;
		key = key * 31 + event.crownTimedCoins;
		key = key * 31 + session.crownMillis / MILLIS_PER_MINUTE;
		key = key * 31 + event.crownMillis / MILLIS_PER_MINUTE;
		key = key * 31 + range.crownCoins;
		key = key * 31 + range.crownTimedCoins;
		key = key * 31 + range.crownMillis / MILLIS_PER_MINUTE;
		key = key * 31 + range.mobs();
		key = key * 2 + (paused ? 1 : 0);
		if (texts == null || key != shownKey || scope() != shownScope) {
			shownKey = key;
			shownScope = scope();
			texts = make(reading, range, session, event, paused);
		}
		return texts;
	}

	/** Makes the texts: the rows of the range shown; the time left by its own rule, from the session's or the event's pace whatever range shows. */
	private static Texts make(CrownReading reading, DianaCounts range, DianaCounts session, DianaCounts event, boolean paused) {
		String[] rows = rows(range);
		if (reading == null) {
			return new Texts(NO_CROWN, "", "", 0f, "", "", rows);
		}
		long coins = reading.coins();
		long step = CrownProgress.nextStep(coins);
		if (step < 0) {
			return new Texts(ProfitTracker.coins(coins), "", "", 1f, "", "", rows);
		}
		long missing = step - coins;
		long left = CrownProgress.timeLeftMillis(missing, session.crownTimedCoins, session.crownMillis, event.crownTimedCoins, event.crownMillis, paused);
		return new Texts(ProfitTracker.coins(coins), "/ " + ProfitTracker.coins(step), CrownProgress.percent(coins, step) + " %",
			CrownProgress.fraction(coins, step), ProfitTracker.coins(missing) + " to go", CrownProgress.timeLeftText(left), rows);
	}

	/**
	 * @return a range's values: the coins taken in, per hour, the kills and the crown's own time; "-" for a rate not known yet. Coins from before that
	 *         time was counted are in the first value only
	 */
	static String[] rows(DianaCounts counts) {
		double perHour = CrownProgress.perHour(counts.crownTimedCoins, counts.crownMillis);
		return new String[] {"+" + ProfitTracker.coins(counts.crownCoins), perHour < 0 ? "-" : ProfitTracker.coins(perHour),
			PanelKit.grouped(counts.mobs()), activeTime(counts.crownMillis / MILLIS_PER_MINUTE)};
	}
}
