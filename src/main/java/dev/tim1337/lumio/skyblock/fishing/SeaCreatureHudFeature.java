package dev.tim1337.lumio.skyblock.fishing;

import dev.tim1337.lumio.api.experimental.ui.ResetNumbers;
import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.hud.HudEditor;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.hud.PanelEntrance;
import dev.tim1337.lumio.skyblock.hud.PlainFit;
import dev.tim1337.lumio.skyblock.hud.RarityText;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.motion.Spring;
import dev.tim1337.lumio.api.experimental.ui.UiSounds;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.skyblock.SkyBlockSimulation;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.fishing.SeaCreatures.Creature;
import dev.tim1337.lumio.skyblock.data.Activity;
import dev.tim1337.lumio.skyblock.data.DayClock;
import dev.tim1337.lumio.skyblock.data.FishingRods;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.data.SavedValue;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.hud.InventoryHover;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.util.StringDecomposer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.ObjLongConsumer;

/**
 * Hypixel SkyBlock sea creature tracker, counting like SkyHanni's: every creature has its own chat message when it surfaces, and a double hook is
 * announced in the message before it. Counts are kept for the session, today and all time, each with its share of all catches, the number of
 * double hooks, and the catches per hour of fishing.
 */
public class SeaCreatureHudFeature extends AddonPanel {
	public enum Sort {
		COUNT("Most caught"),
		RARITY("Rarest first");

		private final String title;

		Sort(String title) {
			this.title = title;
		}

		public Component displayName() {
			return Component.literal(title);
		}
	}

	/** Every sea creature, from the list shared with the fishing alerts. */
	private static final Creature[] CREATURES = SeaCreatures.all().toArray(new Creature[0]);

	private static final Map<String, Creature> BY_NAME = new HashMap<>();

	static {
		for (Creature creature : CREATURES) {
			BY_NAME.put(creature.name(), creature);
		}
	}

	/** Catches within one time range. */
	static final class Bucket {
		final Map<String, Long> counts = new LinkedHashMap<>();
		/** Per rare creature caught: the catches since it was last caught. */
		final Map<String, Long> since = new HashMap<>();
		/** Per creature caught: when it was last caught (epoch milliseconds). */
		final Map<String, Long> lastAt = new HashMap<>();
		long catches;
		long doubleHooks;
		long activeMillis;
		String day = "";

		void clear() {
			counts.clear();
			since.clear();
			lastAt.clear();
			catches = 0;
			doubleHooks = 0;
			activeMillis = 0;
		}

		JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.addProperty("catches", catches);
			json.addProperty("double_hooks", doubleHooks);
			json.addProperty("active_ms", activeMillis);
			json.addProperty("day", day);
			JsonObject list = new JsonObject();
			counts.forEach(list::addProperty);
			json.add("creatures", list);
			JsonObject sinceList = new JsonObject();
			since.forEach(sinceList::addProperty);
			json.add("since", sinceList);
			JsonObject lastList = new JsonObject();
			lastAt.forEach(lastList::addProperty);
			json.add("last_at", lastList);
			return json;
		}

		/** Takes saved catches in place of its own. A broken entry is left out, and everything else is kept. */
		void fromJson(JsonObject json) {
			clear();
			catches = SavedValue.read(json, "catches", JsonElement::getAsLong, 0L);
			doubleHooks = SavedValue.read(json, "double_hooks", JsonElement::getAsLong, 0L);
			activeMillis = SavedValue.read(json, "active_ms", JsonElement::getAsLong, 0L);
			day = SavedValue.read(json, "day", JsonElement::getAsString, "");
			// a creature that was renamed is counted on under its name of today, with what was counted under the old one
			each(json, "creatures", (name, count) -> counts.merge(SeaCreatures.nameNow(name), count, Long::sum));
			each(json, "since", (name, count) -> {
				if (BY_NAME.containsKey(name)) {
					since.merge(SeaCreatures.nameNow(name), Math.max(0L, count), Math::min);
				}
			});
			each(json, "last_at", (name, at) -> {
				if (BY_NAME.containsKey(SeaCreatures.nameNow(name))) {
					lastAt.merge(SeaCreatures.nameNow(name), Math.max(0L, at), Math::max);
				}
			});
		}

		private static void each(JsonObject json, String key, ObjLongConsumer<String> entry) {
			if (json.get(key) instanceof JsonObject list) {
				for (String name : list.keySet()) {
					Long value = SavedValue.read(list, name, JsonElement::getAsLong, null);
					if (value != null) {
						entry.accept(name, value);
					}
				}
			}
		}
	}

	private final DayClock clock;
	private final Bucket session = new Bucket();
	private final Bucket today = new Bucket();
	private final Bucket lifetime = new Bucket();

	private final Choice<ProfitTracker.Range> range = add(make().choice("range", Component.literal("Time range"), ProfitTracker.Range.SESSION, ProfitTracker.Range::displayName, Choice.Style.SEGMENTED,
		ProfitTracker.Range.USUAL), "General");
	private final Toggle percentages = add(make().toggle("percentages", Component.literal("Percentages"), true), "General");
	private final Toggle doubleAsTwo = add(make().toggle("double_as_two", Component.literal("Count double hooks twice"), true), "General");
	private final Toggle showDoubleHooks = add(make().toggle("show_double_hooks", Component.literal("Double hook rate"), true), "General");
	private final Toggle showPerHour = add(make().toggle("show_per_hour", Component.literal("Per hour"), true), "General");
	private final Toggle rarityColors = add(make().toggle("rarity_colors", Component.literal("Rarity colors"), true), "General");
	private final Toggle showRare = add(make().toggle("show_rare", Component.literal("Rare creatures on hover"), true), "General");
	private final Toggle showList = add(make().toggle("show_list", Component.literal("Creature list"), true), "General");
	private final Choice<Sort> sort = add(make().choice("sort", Component.literal("Sort by"), Sort.COUNT, Sort::displayName, Choice.Style.SEGMENTED), "General");
	private final Slider rowsShown = add(make().slider("rows", Component.literal("Rows"), 8f, 1f, 20f, 0), "General");

	{
		add(ResetNumbers.link("Counted numbers"), "");
	}

	private final Spring shownAmount = Spring.bouncy(Spring.GENTLE);
	private final Spring shownHeight = Spring.bouncy(Spring.GENTLE);
	private final Spring total = Spring.smooth(Spring.GENTLE);
	/** When the double hook message arrived: the next creature counts twice. */
	private long doubleHookAt;
	private long lastTick;
	private int changes;
	private int savedChanges;
	private List<Map.Entry<String, Long>> listed = List.of();

	public SeaCreatureHudFeature() {
		this(System::currentTimeMillis);
	}

	/** @param millis the time now in epoch milliseconds, which tells the day */
	SeaCreatureHudFeature(LongSupplier millis) {
		super("sea_creatures", "Sea creatures", "Sea creatures you fish up, with rates.",
			true, Anchor.LEFT, false, 12f, 220f);
		defaultPlaceOn(Screen.MEDIUM, Anchor.RIGHT, false, 86f, 48f);
		defaultPlaceOn(Screen.SMALL, Anchor.RIGHT, false, 83f, 46f, 0.6f);
		clock = new DayClock(millis);
		offerCardSize();
		offerNoBackground();
		iconRgb(SystemColors.BLUE_RGB);
		iconName("fish");
		summary("Sea creatures you catch, per hour");
		sort.visibleWhen(showList::get);
		rowsShown.visibleWhen(showList::get);
		percentages.visibleWhen(showList::get);
		// the tooltip comes with "Rare creatures on hover", or over a line of the list
		rarityColors.visibleWhen(() -> showList.get() || showRare.get());
		showDoubleHooks.visibleWhen(() -> showList.get() || showRare.get());
		offerHeader();
	}

	/** Starts a range of the count over, from the window "Reset numbers". */
	public void startOver(ProfitTracker.Range which) {
		Bucket bucket = bucket(which);
		bucket.clear();
		if (bucket == today) {
			today.day = clock.today();
		}
		changes++;
		LumioApi.saveSoon();
	}

	/** @return the sea creatures caught in a range: the number {@link #startOver} clears */
	public long caught(ProfitTracker.Range which) {
		return bucket(which).catches;
	}

	/** Sample catches shown while the HUD editor simulates fishing and nothing was caught yet, for water or for lava; built when needed. */
	private Bucket sample;
	private Activity sampleFor;

	/** @return the catches shown: the real ones, or the sample while fishing is simulated in the editor with nothing caught */
	private Bucket shownBucket() {
		Bucket real = bucket(range.get());
		if (!simulated() || real.catches > 0) {
			return real;
		}
		Activity activity = SkyBlockSimulation.activity();
		if (sample == null || sampleFor != activity) {
			sample = new Bucket();
			sampleFor = activity;
			String[] names = activity == Activity.LAVA_FISHING ? new String[]{"Magma Slug", "Moogma", "Lava Leech", "Pyroclastic Worm", "Fire Eel", "Taurus"}
				: new String[]{"Squid", "Sea Walker", "Night Squid", "Sea Guardian", "Sea Archer", "Catfish"};
			long[] counts = {64, 41, 27, 12, 6, 2};
			for (int i = 0; i < names.length; i++) {
				sample.counts.put(names[i], counts[i]);
				sample.catches += counts[i];
			}
			sample.doubleHooks = 9;
			sample.since.put(names[5], 41L);
			sample.since.put(names[4], 7L);
			// when each was last caught, so the tooltip shows its "ago" too
			long now = System.currentTimeMillis();
			for (int i = 0; i < names.length; i++) {
				sample.lastAt.put(names[i], now - (i + 1) * 95_000L);
			}
			sample.activeMillis = 48 * 60_000L;
		}
		return sample;
	}

	/** @return a range's catches; "today" is that of now, also when nothing was caught since midnight */
	Bucket bucket(ProfitTracker.Range which) {
		if (which == ProfitTracker.Range.TODAY && !today.day.isEmpty()) {
			rollDay();
		}
		return switch (which) {
			case SESSION -> session;
			case TODAY -> today;
			case LIFETIME -> lifetime;
			// not offered here: the panel has no start of its own
			case SINCE_START -> session;
		};
	}

	private void rollDay() {
		String key = clock.today();
		if (!today.day.equals(key)) {
			today.clear();
			today.day = key;
			changes++;
		}
	}

	/** Handles a chat message: a double hook, or a sea creature surfacing. */
	public void onMessage(Component message) {
		if (!isEnabled() || !SkyBlock.allowed()) {
			return;
		}
		// strip color codes, which Hypixel may put in the middle of a message
		String text = TextColors.noColors(message.getString()).strip();
		if (text.contains(SeaCreatures.DOUBLE_HOOK)) {
			doubleHookAt = System.currentTimeMillis();
			return;
		}
		for (Creature creature : CREATURES) {
			if (text.contains(creature.message())) {
				caught(creature);
				return;
			}
		}
		// a creature the list does not know yet (a new island's): counted by the name its line gives, not dropped
		String unknown = UnknownCatch.of(text, catchGreen(message), hookOutAt == 0 ? -1 : System.currentTimeMillis() - hookOutAt);
		if (unknown != null) {
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.FISHING, "A sea creature the list does not know, counted as \"{}\": {}", unknown, text);
			}
			caught(new Creature(unknown, 0, text, SeaCreatures.Place.WATER, false));
		}
	}

	/** When the player's own bobber was last out, for telling a catch line of a creature the list does not know. */
	private long hookOutAt;

	/** @return whether every letter of a line is in the plain green the server writes its catch lines in */
	private static boolean catchGreen(Component message) {
		boolean[] green = {true};
		boolean[] any = {false};
		StringDecomposer.iterateFormatted(message, Style.EMPTY, (position, style, codePoint) -> {
			if (!Character.isWhitespace(codePoint)) {
				any[0] = true;
				green[0] &= style.getColor() != null && style.getColor().getValue() == CATCH_GREEN && !style.isBold();
			}
			return green[0];
		});
		return green[0] && any[0];
	}

	private static final int CATCH_GREEN = 0x55FF55;

	private void caught(Creature creature) {
		boolean doubled = System.currentTimeMillis() - doubleHookAt < 3000L;
		doubleHookAt = 0;
		int amount = doubled && doubleAsTwo.get() ? 2 : 1;
		rollDay();
		for (Bucket bucket : new Bucket[]{session, today, lifetime}) {
			// the catches since each rare creature was last caught: all go up, the one caught starts over
			bucket.since.replaceAll((name, count) -> count + amount);
			if (creature.rarity() >= RARE_FROM) {
				bucket.since.put(creature.name(), 0L);
			}
			bucket.counts.merge(creature.name(), (long) amount, Long::sum);
			bucket.lastAt.put(creature.name(), System.currentTimeMillis());
			bucket.catches += amount;
			if (doubled) {
				bucket.doubleHooks++;
			}
		}
		changes++;
	}

	public void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		long dt = lastTick == 0 ? 0 : Math.min(1000, now - lastTick);
		lastTick = now;
		if (!isEnabled() || client.player == null) {
			return;
		}
		if (client.player.fishing != null && FishingRods.holding(client.player.getMainHandItem())) {
			hookOutAt = now;
		}
		// fishing is told from the cast itself, on whatever island: a list of islands left every new one out
		if (ProfitActivity.FISHING.now()) {
			rollDay();
			session.activeMillis += dt;
			today.activeMillis += dt;
			lifetime.activeMillis += dt;
		}
		if (changes != savedChanges) {
			savedChanges = changes;
			LumioApi.saveSoon();
		}
	}

	// ------------------------------------------------------------------------------------------------ display

	/** @return whether the panel shows; a world change hides it at once, with its activity (2026-11-28) */
	private boolean wanted() {
		if (!SkyBlock.allowed()) {
			return false;
		}
		// auto-detected, as the fishing tracker: while fishing, on whatever island, and afterwards as long as the player stays where they fished
		return ProfitActivity.FISHING.engaged();
	}

	@Override
	public void prepare(Minecraft client) {
		shownAmount.follow(simulated() || wanted() ? 1f : 0f);
		Bucket bucket = shownBucket();
		total.follow(bucket.catches);
		shownHeight.follow(targetHeight());
		// only re-sort when a creature was caught or the view settings changed, not every frame
		int most = Math.round(rowsShown.get());
		boolean fromSample = bucket == sample;
		Activity sampleKey = fromSample ? sampleFor : null;
		if (listedMade && changes == listedChanges && range.get() == listedRange && sort.get() == listedSort && most == listedMost
			&& fromSample == listedFromSample && sampleKey == listedSampleFor) {
			return;
		}
		listedMade = true;
		listedChanges = changes;
		listedRange = range.get();
		listedSort = sort.get();
		listedMost = most;
		listedFromSample = fromSample;
		listedSampleFor = sampleKey;
		List<Map.Entry<String, Long>> all = new ArrayList<>();
		bucket.counts.forEach((name, count) -> all.add(Map.entry(name, count)));
		all.sort((a, b) -> {
			if (sort.get() == Sort.RARITY) {
				int rarity = Integer.compare(rarityOf(b.getKey()), rarityOf(a.getKey()));
				if (rarity != 0) {
					return rarity;
				}
			}
			int count = Long.compare(b.getValue(), a.getValue());
			return count != 0 ? count : a.getKey().compareToIgnoreCase(b.getKey());
		});
		listed = all.size() > most ? new ArrayList<>(all.subList(0, most)) : all;
		shownHeight.follow(targetHeight());
	}

	/** What the list was sorted for last: the catches' change count, the view settings, and the sample's activity when the sample is shown. */
	private boolean listedMade;
	private int listedChanges;
	private ProfitTracker.Range listedRange;
	private Sort listedSort;
	private int listedMost;
	private boolean listedFromSample;
	private Activity listedSampleFor;

	/** Draws the panel again on top of an open inventory while the mouse is over it, so it can be clicked there; otherwise it stays under the dimming like the others. */
	public void renderInInventory(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (!isEnabled() || shownAmount.value() <= 0.5f) {
			return;
		}
		int[] box = hudBounds();
		float lit = inventoryHover.lit(box, mouseX, mouseY);
		if (!InventoryHover.drawn(lit)) {
			return;
		}
		hoveredInInventory = InventoryHover.over(box, mouseX, mouseY);
		float alphaBefore = Draw.alpha();
		Draw.setAlpha(alphaBefore * lit);
		try {
			render(graphics, null);
		} finally {
			Draw.setAlpha(alphaBefore);
			hoveredInInventory = false;
		}
	}

	private final InventoryHover inventoryHover = new InventoryHover();

	/** Whether the mouse is over the panel in an inventory, where it is highlighted like a button. */
	private boolean hoveredInInventory;

	/** @return whether the click hit the panel, which then switches to the next time range (right click: the previous one) */
	public boolean clickInInventory(double mouseX, double mouseY, int button) {
		if (!isEnabled() || shownAmount.value() <= 0.5f || button != 0 && button != 1) {
			return false;
		}
		int[] box = hudBounds();
		if (mouseX < box[0] || mouseY < box[1] || mouseX >= box[0] + box[2] || mouseY >= box[1] + box[3]) {
			return false;
		}
		range.set(ProfitTracker.Range.next(range.choices(), range.get(), button == 1 ? -1 : 1));
		UiSounds.click();
		LumioApi.saveSoon();
		return true;
	}

	/** Used with the mouse while an inventory is open: it stays as it is behind menus. */
	@Override
	public boolean usedInMenus() {
		return true;
	}

	private static int rarityOf(String name) {
		Creature creature = BY_NAME.get(name);
		return creature == null ? 0 : creature.rarity();
	}

	@Override
	public boolean shown(Minecraft client) {
		return shownAmount.value() > 0.01f;
	}

	@Override
	public boolean inEditorWhenHidden() {
		return false;
	}

	@Override
	public int panelWidth() {
		return fit.width(cardWidth(), !hasBackground());
	}

	@Override
	public int panelHeight() {
		return Math.round(shownHeight.value() > 0f ? shownHeight.value() : targetHeight());
	}

	/** What the rows need, for the width of a Plain panel. */
	private final PlainFit fit = new PlainFit();

	/** The hero block (the count with its rate), a creature's row, and the list's label row. */
	private static final int HERO_BLOCK = 24;
	private static final int ROW_BASE = 13;
	private static final int LIST_TOP = 6;
	/** The least rarity a creature needs to be the rare one the panel follows (rare and up). */
	private static final int RARE_FROM = 2;

	/** @return the room between the count and the list: a line between them on glass, a small gap on a Plain panel, which draws no line (2026-11-29) */
	private int listGap() {
		return hasBackground() ? PanelKit.GAP + LIST_TOP : PLAIN_LIST_GAP;
	}

	private static final int PLAIN_LIST_GAP = 3;

	private boolean listShown() {
		return showList.get() || HudEditor.isOpen();
	}

	private int targetHeight() {
		float height = contentTop() + HERO_BLOCK;
		if (listShown()) {
			height += listGap() + Math.max(1, listed.size()) * line(ROW_BASE);
		}
		return Math.round(height + PanelKit.BOTTOM);
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		float alphaBefore = PanelEntrance.begin(graphics, shownAmount.value(), panelWidth());
		try {
			int height = panelHeight();
			mouseFree = mouseOver(client);
			drawGlass(ui, panelWidth(), height, PanelKit.RADIUS);
			graphics.enableScissor(0, 0, panelWidth(), height - 2);
			fit.begin();
			try {
				drawContent(ui);
			} finally {
				graphics.disableScissor();
				fit.end();
			}
			// outside the panel's clip, over it and beside it
			if (mouseFree && (showRare.get() || hoveredCreature != null)) {
				drawTooltip(ui, shownBucket(), client);
			}
		} finally {
			PanelEntrance.end(graphics, alphaBefore);
		}
	}

	/** The count of the hero and its line, made again only when they change. */
	private long heroCount = -1;
	private String heroText = "";
	private long rateShown = -2;
	private String rateText = "";

	private void drawContent(Canvas ui) {
		Bucket bucket = shownBucket();
		int width = panelWidth();
		// the area where the creatures are caught, or the time range over an inventory, where a click switches it
		String area = SkyBlockArea.island();
		String meta = hoveredInInventory || area.isEmpty() ? range.get().title() : area;
		familyHeader(ui, width, "fish", PanelKit.TILE_SEA, "Sea creatures", meta, hoveredInInventory ? accentArgb() : 0, false);
		fit.header(ui, "Sea creatures", ui.widthScaled(meta, PanelKit.META));
		float top = contentTop();
		long count = Math.round(total.value());
		if (count != heroCount) {
			heroCount = count;
			heroText = PanelKit.grouped(count);
		}
		long rate = bucket.activeMillis < 30_000L ? -1 : Math.round(bucket.catches / (bucket.activeMillis / 3_600_000.0));
		if (rate != rateShown) {
			rateShown = rate;
			rateText = "caught · " + (rate < 0 ? "-" : String.valueOf(rate)) + " / h";
		}
		PanelKit.hero(ui, heroText, PanelKit.PAD, top, PanelKit.HERO_MEDIUM, HudTheme.text(), false);
		fit.need(2f * PanelKit.PAD + ui.boldWidthScaled(heroText, PanelKit.HERO_MEDIUM));
		fit.row(PanelKit.PAD + ui.widthScaled(rateText, PanelKit.SMALL), 0f);
		float before = Draw.alpha();
		Draw.setAlpha(before * HudEditor.partAlpha(showPerHour.get()));
		ui.textAtScaled(showPerHour.get() || HudEditor.isOpen() ? rateText : "caught", PanelKit.PAD, top + 15f, PanelKit.SMALL, HudTheme.secondary());
		Draw.setAlpha(before);
		part("Per hour", showPerHour, PanelKit.PAD, top + 14f, ui.widthScaled(rateText, PanelKit.SMALL), 8f);
		hoveredCreature = null;
		if (!listShown()) {
			return;
		}
		float y = top + HERO_BLOCK;
		Draw.setAlpha(before * HudEditor.partAlpha(showList.get()));
		if (hasBackground()) {
			PanelKit.divider(ui, width, y + PanelKit.GAP);
		}
		y += listGap();
		if (listed.isEmpty()) {
			ui.textAtScaled("Nothing caught yet", PanelKit.PAD, y + 2f, PanelKit.META, HudTheme.secondary());
			fit.row(PanelKit.PAD + ui.widthScaled("Nothing caught yet", PanelKit.META), 0f);
		}
		for (Map.Entry<String, Long> entry : listed) {
			drawCreature(ui, bucket, entry, y);
			// the creature line under the mouse: the tooltip then shows that creature alone
			if (mouseFree && mouseY >= y && mouseY < y + line(ROW_BASE)) {
				hoveredCreature = entry.getKey();
			}
			y += line(ROW_BASE);
		}
		Draw.setAlpha(before);
		part("Creature list", showList, PanelKit.PAD, top + HERO_BLOCK, width - 2 * PanelKit.PAD,
			listGap() + Math.max(1, listed.size()) * line(ROW_BASE));
	}

	/** Whether the mouse is free and over the panel this frame, where it is in the panel's units, and the creature line it is over. */
	private boolean mouseFree;
	private float mouseX;
	private float mouseY;
	private String hoveredCreature;

	/**
	 * @return whether the mouse is free and over the panel as the HUD shows it: with the chat open, in a menu with slots (where the panel is drawn
	 *         over it) or in the HUD editor; never in the settings, where the panel is a preview elsewhere
	 */
	private boolean mouseOver(Minecraft client) {
		var screen = client.gui.screen();
		if (!(screen instanceof ChatScreen) && !(screen instanceof AbstractContainerScreen<?>) && !HudEditor.isOpen()) {
			return false;
		}
		int[] box = hudBounds();
		if (box == null || box[2] <= 0 || box[3] <= 0) {
			return false;
		}
		double x = client.mouseHandler.getScaledXPos(client.getWindow());
		double y = client.mouseHandler.getScaledYPos(client.getWindow());
		if (x < box[0] || y < box[1] || x >= box[0] + box[2] || y >= box[1] + box[3]) {
			return false;
		}
		mouseX = (float) ((x - box[0]) * panelWidth() / box[2]);
		mouseY = (float) ((y - box[1]) * panelHeight() / box[3]);
		return true;
	}

	/**
	 * The tooltip: the rare creatures followed (rare and up, caught in the time range), one line each with the catches since the last one, the
	 * average and how long ago; over a creature's line, that creature alone. The double hook rate stands under the title.
	 */
	private void drawTooltip(Canvas ui, Bucket bucket, Minecraft client) {
		long now = System.currentTimeMillis();
		List<SeaCreatureTooltip.Line> lines = new ArrayList<>();
		String title;
		if (hoveredCreature != null) {
			title = range.get().title();
			lines.add(lineOf(bucket, hoveredCreature, now));
		} else {
			title = "Rare sea creatures";
			List<String> rare = new ArrayList<>();
			for (String name : bucket.counts.keySet()) {
				if (rarityOf(name) >= RARE_FROM) {
					rare.add(name);
				}
			}
			// the rarest first
			rare.sort((a, b) -> Integer.compare(rarityOf(b), rarityOf(a)));
			for (String name : rare) {
				lines.add(lineOf(bucket, name, now));
			}
		}
		String note = null;
		if (showDoubleHooks.get() && bucket.catches > 0) {
			long hooks = Math.max(1, bucket.catches - (doubleAsTwo.get() ? bucket.doubleHooks : 0));
			note = "Double hooks " + bucket.doubleHooks + (bucket.doubleHooks > 0 ? " · " + percent(bucket.doubleHooks / (double) hooks) : "");
		}
		if (HudEditor.isOpen()) {
			// the editor draws its selection outline over the panels: the tooltip goes over it, at the mouse in GUI pixels
			double screenX = client.mouseHandler.getScaledXPos(client.getWindow());
			double screenY = client.mouseHandler.getScaledYPos(client.getWindow());
			boolean left = screenX > client.getWindow().getGuiScaledWidth() / 2.0;
			String shownNote = note;
			HudEditor.drawOnTop(canvas -> SeaCreatureTooltip.draw(canvas, title, shownNote, lines, "No rare creature yet", (float) screenX, (float) screenY, left));
			return;
		}
		SeaCreatureTooltip.draw(ui, title, note, lines, "No rare creature yet", mouseX, mouseY, mouseX > panelWidth() / 2f);
	}

	/** @return a creature's tooltip line: catches since the last one (rare ones only), the average, and how long ago */
	private SeaCreatureTooltip.Line lineOf(Bucket bucket, String name, long now) {
		long caught = bucket.counts.getOrDefault(name, 0L);
		Long since = bucket.since.get(name);
		Long last = bucket.lastAt.get(name);
		long average = caught <= 0 ? 0 : Math.max(1, bucket.catches / caught);
		return new SeaCreatureTooltip.Line(name, colorOf(name) & 0xFFFFFF, new String[] {
			since == null ? "" : PanelKit.grouped(since) + " since last",
			average <= 0 ? "" : "1 in " + PanelKit.grouped(average),
			last == null ? "" : SeaCreatureTooltip.ago(now - last)});
	}

	private int colorOf(String creature) {
		return rarityColors.get() ? Rarity.ofPlace(Mth.clamp(rarityOf(creature), 0, Rarity.MYTHIC.place())).shown() : HudTheme.text();
	}

	/** A creature of the list: a dot and its name in its rarity color, its count and its share. */
	private void drawCreature(Canvas ui, Bucket bucket, Map.Entry<String, Long> entry, float y) {
		int color = colorOf(entry.getKey());
		double share = bucket.catches <= 0 ? 0 : entry.getValue() / (double) bucket.catches;
		float right = panelWidth() - PanelKit.PAD;
		// the dot is the row's color mark: none on a Plain panel, whose names carry the color
		boolean dot = hasBackground();
		if (dot) {
			ui.discAt(PanelKit.PAD + 2.5f, y + ROW_BASE / 2f - 1f, 4f, Draw.withOpacity(color, 0.95f));
		}
		float numbers = 0f;
		if (percentages.get()) {
			String percent = percent(share);
			float percentWidth = ui.widthScaled(percent, PanelKit.SMALL);
			ui.textAtScaled(percent, right - percentWidth, y + 1.5f, PanelKit.SMALL, HudTheme.secondary());
			right -= Math.max(percentWidth, PERCENT_COLUMN) + 6f;
			numbers += Math.max(percentWidth, PERCENT_COLUMN) + 6f;
		}
		String count = PanelKit.grouped(entry.getValue());
		float countWidth = ui.boldWidthScaled(count, PanelKit.META);
		ui.textAtScaledBold(count, right - countWidth, y + 1f, PanelKit.META, HudTheme.text());
		float nameX = dot ? PanelKit.PAD + 9f : PanelKit.PAD;
		fit.nameRow(nameX + ui.widthScaled(entry.getKey(), PanelKit.META), numbers + countWidth);
		RarityText.text(ui, ui.fitScaled(entry.getKey(), right - countWidth - 6f - nameX, PanelKit.META), nameX, y + 1f, PanelKit.META,
			PanelKit.readable(color));
	}

	/** The width the share column keeps, so the counts stand in one column. */
	private static final float PERCENT_COLUMN = 18f;

	private static String percent(double share) {
		double value = share * 100.0;
		return value >= 10 || value == 0 ? Math.round(value) + "%" : PanelKit.decimals(value, 1) + "%";
	}

	// ------------------------------------------------------------------------------------------------ persistence

	@Override
	public JsonObject save() {
		JsonObject json = super.save();
		rollDay();
		JsonObject counts = new JsonObject();
		counts.add("today", today.toJson());
		counts.add("lifetime", lifetime.toJson());
		json.add("total", counts);
		return json;
	}

	@Override
	public void load(JsonObject json) {
		super.load(json);
		if (json.has("total") && json.get("total").isJsonObject()) {
			JsonObject counts = json.getAsJsonObject("total");
			if (counts.has("today") && counts.get("today").isJsonObject()) {
				today.fromJson(counts.getAsJsonObject("today"));
			}
			if (counts.has("lifetime") && counts.get("lifetime").isJsonObject()) {
				lifetime.fromJson(counts.getAsJsonObject("lifetime"));
			}
			rollDay();
		}
	}
}
