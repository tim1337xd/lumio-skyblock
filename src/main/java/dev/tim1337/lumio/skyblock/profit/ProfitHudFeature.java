package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.api.setting.AddonSetting;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.hud.HudEditor;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.motion.Spring;
import dev.tim1337.lumio.api.experimental.ui.SettingRows;
import dev.tim1337.lumio.api.experimental.ui.UiSounds;
import dev.tim1337.lumio.skyblock.chat.AfterBlock;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.PlayedProfile;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitData;
import dev.tim1337.lumio.skyblock.data.ProfitStore;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.hud.PanelLooks;

import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

import java.util.List;

/**
 * Profit tracker for one Hypixel SkyBlock activity (mining, farming, slayer, fishing, corpses): the value of everything gained during the activity,
 * coins per hour, a ring chart of the most valuable items, and the items themselves. It appears when the activity starts and disappears a while
 * after it stops. There is one per activity, each with its own totals for the session, today and all time.
 */
public class ProfitHudFeature extends AddonPanel {
	private final ProfitActivity activity;
	/** "Mining profit": the title, made once, as the header asks for it twice a frame. */
	private final String profitTitle;
	private final ProfitTrackers trackers = new ProfitTrackers(activity());
	private final ProfitCounting counting = new ProfitCounting(this, trackers);
	private final ProfitSample sample = new ProfitSample(activity());
	private final ProfitFigures figures = new ProfitFigures(this, sample);
	private final ProfitPanelDrawing drawing = new ProfitPanelDrawing(this, figures, sample);
	/** The Gummy Polar Bear reminder of the slayer tracker. */
	private final GummyReminder gummy = new GummyReminder(this);

	/** @return whether the activity is not happening right now: its timer stands, and a panel still shown says "Paused" */
	boolean paused() {
		if (activity == ProfitActivity.DIANA) {
			// Diana's own pause: no action of the ritual within "Pause after" (2026-11-28)
			return dev.tim1337.lumio.skyblock.SkyBlockFeatures.DIANA.paused();
		}
		return !activity.now();
	}

	/** The time ranges: the usual three, or for a panel that follows a start of its own (Diana's event) that one, the session and all time. */
	final Choice<ProfitTracker.Range> range = add(make().choice("range", Component.literal("Time range"), ProfitTracker.Range.SESSION,
		value -> Component.literal(rangeTitle(value)), Choice.Style.SEGMENTED, offeredRanges()), "General");
	/** The price, the counting and the Compact style's rows: the ones of all profit panels, or for Diana's tracker its own. */
	final ProfitSettings values = activity == ProfitActivity.DIANA ? new ProfitSettings(this::add) : dev.tim1337.lumio.skyblock.SkyBlockFeatures.PROFIT_PANELS.values();
	private static final String LOOK_KEY = "look";
	private final Choice<PanelLooks.Profit> look = add(make().choice(LOOK_KEY, Component.literal("Style"), PanelLooks.Profit.BREAKDOWN,
		PanelLooks.Profit::displayName, Choice.Style.SEGMENTED), "General");
	/**
	 * How long this activity's panels stay after its last action (every tracker but corpses, whose Duration is that; the activity's other panels
	 * follow it). Mining keeps the key it had as "Stays after mining", so the value set there stays.
	 */
	private final Choice<ActivityStay> staysAfter = add(make().choice(activity == ProfitActivity.MINING ? "stays_after_mining" : "stays_after",
		Component.literal("Stays after activity"), ActivityStay.MINUTE_1, ActivityStay::displayName, Choice.Style.SEGMENTED), "General");
	/** How long the corpse panel shows after entering a mineshaft and after a corpse was opened (corpses only); hidden the rest of the time. */
	private final Slider showFor = add(make().slider("show_for", Component.literal("Duration"), 15f, 5f, 60f, 0).unit(" s"), "General",
		"On entering and after each corpse");
	/** When the corpse panel shows (in a mineshaft only), and when the newest corpse was opened (its total pulses once). */
	private final CorpsePanelShown corpsePanel = new CorpsePanelShown();
	long newestCorpseAt;
	/** A line in chat after every corpse's loot list with what it brought in (corpses only). */
	private final Toggle chatProfit = add(make().toggle("chat_profit", Component.literal("Corpse profit in chat"), true), "General");
	/** The way from this panel's page to what it shares with the others. */
	private final AddonSetting<Void> allPanels = add(SettingRows.link("all_panels", "Price and what shows", dev.tim1337.lumio.skyblock.SkyBlockFeatures.PROFIT_PANELS,
		activity == ProfitActivity.CORPSES), "General");

	// animation state
	private final Spring shownAmount = Spring.bouncy(Spring.GENTLE);

	public ProfitHudFeature(ProfitActivity activity, String id, String description, float defaultY) {
		this(activity, id, description, defaultY, true);
	}

	/** @param onAtFirst whether it starts on (the Diana one starts off, like every Diana feature) */
	public ProfitHudFeature(ProfitActivity activity, String id, String description, float defaultY, boolean onAtFirst) {
		// known before the fields are made: the time range choice depends on it
		this.activity = activity;
		profitTitle = activity.title() + " profit";
		super(id, activity.title() + " profit", description, onAtFirst, Anchor.LEFT, false, 12f, defaultY);
		// corpses show beside the mining tracker
		if (activity == ProfitActivity.CORPSES) {
			defaultPlaceOn(Screen.MEDIUM, Anchor.RIGHT, false, 86f, 111f, 0.75f);
			defaultPlaceOn(Screen.SMALL, Anchor.LEFT, true, 4f, 4f, 0.6f);
		} else {
			// mining shows the most panels at once: smaller on a medium screen too
			defaultPlaceOn(Screen.MEDIUM, Anchor.LEFT, false, 4f, 8f, activity == ProfitActivity.MINING ? 0.75f : 1f);
			defaultPlaceOn(Screen.SMALL, Anchor.LEFT, false, 4f, 4f, 0.6f);
		}
		// the Profit page is long enough for groups since Diana joined it (2026-11-28): the trackers, and the dragons' two panels
		pageGroup(activity == ProfitActivity.DRAGONS ? "Dragons" : "Trackers");
		offerCardSize();
		iconRgb(switch (activity) {
			case MINING -> SystemColors.TEAL_RGB;
			case FARMING -> SystemColors.GREEN_RGB;
			case SLAYER -> SystemColors.PINK_RGB;
			case FISHING -> SystemColors.BLUE_RGB;
			case CORPSES -> SystemColors.PURPLE_RGB;
			case EXPERIMENTS -> SystemColors.PURPLE_RGB;
			case DRAGONS -> SystemColors.ORANGE_RGB;
			case DIANA -> SystemColors.YELLOW_RGB;
		});
		iconName(switch (activity) {
			case MINING -> "pickaxe_coin";
			case FARMING -> "wheat_coin";
			case SLAYER -> "sword_coin";
			case FISHING -> "hook_coin";
			case CORPSES -> "coins";
			case EXPERIMENTS -> "gem";
			case DRAGONS -> "swoosh";
			case DIANA -> "coins";
		});
		summary(switch (activity) {
			case MINING -> "What mining brings in, as coins";
			case FARMING -> "What farming brings in, as coins";
			case SLAYER -> "What your slayers bring in, as coins";
			case FISHING -> "What fishing brings in, as coins";
			case CORPSES -> "What corpse loot is worth, less the keys";
			case EXPERIMENTS -> "What the table brings in, less the bottles";
			case DRAGONS -> "What your dragons drop, less the eyes";
			case DIANA -> "What the Diana hunt brings in";
		});
		offerNoBackground();
		offerModes(look);
		offerHeader();
		chatProfit.visibleWhen(() -> activity == ProfitActivity.CORPSES);
		showFor.visibleWhen(() -> activity == ProfitActivity.CORPSES);
		allPanels.visibleWhen(() -> activity != ProfitActivity.DIANA);
		staysAfter.visibleWhen(() -> activity != ProfitActivity.CORPSES);
		if (activity != ProfitActivity.CORPSES) {
			activity.stayAfter(() -> staysAfter.get().millis());
		}
		if (activity == ProfitActivity.CORPSES) {
			// corpse loot comes from the loot list in chat, with the key it consumed; nothing entering the inventory is attributed to it
			ItemGains.listenCorpses(counting::corpseLooted);
			ItemGains.listenChecks(counting.checks);
			ItemGains.listenCorpses(this::corpseInChat);
		} else if (activity != ProfitActivity.EXPERIMENTS && activity != ProfitActivity.DRAGONS) {
			// the table's rewards are read from its menu, and what a dragon drops goes through its tracker, which knows the fight
			ItemGains.listen(counting::gained);
			// rare drops, RNG meter drops and loot shares, also when the kill was not the player's: once, from their line and their item
			ItemGains.listenDrops(counting::dropped);
			ItemGains.listenShards(counting::shards);
			ItemGains.listenTaken((item, shown, amount, inSacks) -> counting.takenBack(item, amount));
			ItemGains.listenChecks(counting.checks);
			// crafted or compacted of its own counted items: the used ones leave, the product comes in, the total moves by the price difference only
			ItemGains.listenConversions(counting.conversions);
		}
		PlayedProfile.listen("profit counted", (before, named) -> {
			if (before != null) {
				counting.forgetCounted();
			}
		});
		if (activity == ProfitActivity.SLAYER) {
			AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
				gummy.onAttack(player);
				return InteractionResult.PASS;
			});
		}
	}

	/** Adds a switch of this panel's tracker to its settings. */
	public Toggle ownToggle(String key, String name, boolean on, String description) {
		return add(make().toggle(key, Component.literal(name), on), "General", description);
	}

	/** What a panel shows in a row of tiles under its list, from a time range's numbers: labels and values. */
	public interface Tiles {
		/** @return as many pairs of a label and a value as there are tiles */
		String[][] of(ProfitTracker.Bucket bucket, SkyBlockPrices.Mode mode);
	}

	public void showTiles(Tiles shown) {
		drawing.tiles = shown;
	}

	/** @return the profit of the slayer being done in this session, for the slayer panel's chips */
	public ProfitTracker.Bucket slayerSession() {
		return trackers.current().bucket(ProfitTracker.Range.SESSION);
	}

	/** @return the price type the panel values items at, so other panels show the same numbers */
	public SkyBlockPrices.Mode priceMode() {
		return mode();
	}

	/** @return the ranges this panel offers: Diana's has "This event" (since the event's start) and no "Today" */
	private List<ProfitTracker.Range> offeredRanges() {
		return activity == ProfitActivity.DIANA ? List.of(ProfitTracker.Range.SINCE_START, ProfitTracker.Range.SESSION, ProfitTracker.Range.LIFETIME)
			: ProfitTracker.Range.USUAL;
	}

	/** @return a range as this panel names it: the range since its start is "This event" on Diana's */
	String rangeTitle(ProfitTracker.Range value) {
		return value == ProfitTracker.Range.SINCE_START ? EVENT_TITLE : value.title();
	}

	private static final String EVENT_TITLE = "This event";

	public ProfitActivity activity() {
		return activity;
	}

	public ProfitTracker tracker() {
		return trackers.current();
	}

	/**
	 * The settings of a tracker that has no sheet of its own: Diana's, whose price type and shard counting are rows of the Diana loot sheet
	 * (2026-12-01); its own rows stay saved as they were, unshown.
	 */
	public interface Settings {
		SkyBlockPrices.Mode priceMode();

		boolean countShards();
	}

	private Settings outside;

	/** Takes the price type and the shard counting from another feature's sheet from now on. */
	public void settingsFrom(Settings settings) {
		outside = settings;
	}

	/** @return the price type of this tracker's own row as saved, whatever sheet now holds it (for carrying it over once) */
	public SkyBlockPrices.Mode ownPriceMode() {
		return values.priceMode.get();
	}

	/** @return "Count shards" of this tracker's own row as saved (for carrying it over once) */
	public boolean ownCountShards() {
		return values.countShards.get();
	}

	boolean countsShards() {
		return outside != null ? outside.countShards() : values.countShards.get();
	}

	/**
	 * Starts a range of the tracker over, from the window "Reset numbers" or the Diana overview. Its items, coins, costs, rounds and time go,
	 * here and in every file that keeps them, the backup too, so nothing of it comes back at the next start of the game; {@link
	 * ProfitTracker.Range#SINCE_START} goes on counting from the same start.
	 */
	public void startOver(ProfitTracker.Range which) {
		trackers.current().reset(which);
		ProfitData.startedOver();
		LumioApi.saveSoon();
	}

	/**
	 * "Reset all" of the window "Reset numbers": all time of this panel and of every slayer, not only the one shown, with today and the session, which
	 * would show more otherwise; written at once with its backup, for the profile played.
	 */
	public void clearAllTime() {
		trackers.clearAllTime();
		ProfitData.startedOver();
		LumioApi.saveSoon();
	}

	/** @return what a range brought in, by the price type the panel shows: the number {@link #startOver} clears */
	public double profit(ProfitTracker.Range which) {
		return trackers.current().bucket(which).total(mode());
	}

	/** @return the slayer whose numbers the slayer panel shows and starts over, as each has its own; null before one is known and on other panels */
	public String slayerTitle() {
		return activity == ProfitActivity.SLAYER && trackers.slayer != null ? trackers.slayer.title : null;
	}

	/** Every activity is told from what the player does (fishing from the cast itself), never from a list of islands, which left every new island out. */
	boolean allowedHere() {
		return SkyBlock.allowed();
	}

	/**
	 * Says in chat what a corpse brought in, right after its loot list, valued as this panel values it. A list that could not be read completely says
	 * nothing (a wrong number would be worse) and is written to the debug log.
	 */
	private void corpseInChat(ItemGains.Corpse corpse) {
		if (!chatProfit.get() || !allowedHere()) {
			return;
		}
		CorpseProfit.Result result = CorpseProfit.of(corpse, mode(), CorpseProfit.live());
		if (result == null) {
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PROFIT, "Corpse profit: the loot list of a {} corpse could not be read completely, nothing said", corpse.kind());
			}
			return;
		}
		// after the loot list's closing bar, which the game adds to the chat only after this
		AfterBlock.line(CorpseProfit.chatLine(result));
	}

	/** Handles a chat message: a slain slayer boss is one slayer round. */
	public void onMessage(Component message) {
		if (activity != ProfitActivity.SLAYER) {
			return;
		}
		String text = message.getString();
		// the Gummy Polar Bear is tracked even while the tracker is off, since its reminder can be a notification
		gummy.onMessage(text);
		if (!isEnabled()) {
			return;
		}
		counting.slayerLine(text);
	}

	/** Called every tick: activity time, coins gained passively, and saving. */
	public void tick(Minecraft client) {
		counting.tick(client);
	}

	// ------------------------------------------------------------------------------------------------ display

	/** @return whether the panel shows; a world change hides it at once, as its activity is then not engaged until it happens in the new place */
	private boolean wanted() {
		if (!allowedHere()) {
			return false;
		}
		// the shared rule: during the activity and its "Stays after activity" time after the last action, the same for every panel of the activity
		if (activity == ProfitActivity.EXPERIMENTS) {
			// the table's panel while a table menu or the rewards are open, and for the stay time after only near the table: walking off hides it
			return activity.engaged() && (activity.now() || dev.tim1337.lumio.skyblock.experiments.ExperimentProfit.nearTable(net.minecraft.client.Minecraft.getInstance()));
		}
		if (activity == ProfitActivity.DIANA) {
			// Diana's own rule (its switch, while Diana is active: the Hub, the ritual, a spade carried), without "Stays after activity"
			return dev.tim1337.lumio.skyblock.SkyBlockFeatures.DIANA.profitWanted();
		}
		if (activity == ProfitActivity.CORPSES) {
			// only in a Glacite Mineshaft, for a while after entering it and after each corpse, never sitting there in between; while the world
			// changes the place is unknown, so it is hidden at once; in the HUD editor while in the mines (elsewhere through Simulate or All panels)
			long now = System.currentTimeMillis();
			corpsePanel.at(!ProfitActivity.changingWorld() && SkyBlockArea.inMineshaft(), now, Math.round(showFor.get() * 1000f));
			return HudEditor.isOpen() && SkyBlockArea.inMines() || corpsePanel.shown(now);
		}
		return activity.engaged();
	}

	SkyBlockPrices.Mode mode() {
		return outside != null ? outside.priceMode() : values.priceMode.get();
	}

	private boolean shownNow() {
		return shownAmount.value() > 0.5f;
	}

	/** @return whether the click hit the panel: on the time label it cycles the time range, anywhere else the price, of all profit panels */
	public boolean clickInInventory(double mouseX, double mouseY, int button) {
		// inside the menu's own window the menu takes the click: it is drawn over the panel there
		if (dev.tim1337.lumio.skyblock.hud.PanelClicks.inMenu(mouseX, mouseY)) {
			return false;
		}
		if (!isEnabled() || !shownNow() || button != 0 && button != 1) {
			return false;
		}
		int[] box = hudBounds();
		if (mouseX < box[0] || mouseY < box[1] || mouseX >= box[0] + box[2] || mouseY >= box[1] + box[3]) {
			return false;
		}
		float s = box[2] / (float) Math.max(1, panelWidth());
		float px = (float) (mouseX - box[0]) / Math.max(0.01f, s);
		float py = (float) (mouseY - box[1]) / Math.max(0.01f, s);
		boolean onRange = drawing.onRangeLabel(px, py);
		int step = button == 1 ? -1 : 1;
		if (onRange) {
			range.set(ProfitTracker.Range.next(range.choices(), range.get(), step));
		} else {
			SkyBlockPrices.Mode[] all = SkyBlockPrices.Mode.values();
			values.priceMode.set(all[Math.floorMod(values.priceMode.get().ordinal() + step, all.length)]);
		}
		UiSounds.click();
		LumioApi.saveSoon();
		return true;
	}

	/** Used with the mouse while an inventory is open: it stays as it is behind menus. */
	@Override
	public boolean usedInMenus() {
		return true;
	}

	/**
	 * @return whether the tracker draws a panel of its own: every one but Diana's, whose loot shows in the Diana loot panel (2026-11-28) and which
	 *         only counts; so the HUD editor's Simulate › Diana shows the Diana panels alone, as the game does
	 */
	public boolean ownPanel() {
		return activity != ProfitActivity.DIANA;
	}

	/** @return the tracker's sample, which the HUD editor shows while it simulates the activity and nothing was tracked yet (its Session range) */
	public ProfitTracker sampleTracker() {
		return sample.tracker();
	}

	@Override
	public void prepare(Minecraft client) {
		// only during the activity: in the editor too, where it then shows its data
		// the sample while the HUD editor simulates the activity and nothing was tracked yet
		ProfitTracker real = trackers.current();
		ProfitTracker.Bucket realBucket = real.bucket(range.get());
		figures.shownTracker = simulated() && realBucket.items.isEmpty() && realBucket.coins == 0 ? sample.tracker() : real;
		shownAmount.follow(ownPanel() && (simulated() || wanted()) ? 1f : 0f);
		ProfitTracker.Bucket bucket = figures.shownTracker.bucket(figures.shownRange());
		figures.workOut(bucket);
		drawing.gummyNow = activity == ProfitActivity.SLAYER && gummy.missing(sample.is(figures.shownTracker));
		drawing.gummyShown.follow(drawing.gummyNow ? 1f : 0f);
		drawing.shownHeight.follow(drawing.targetHeight());
		figures.follow(bucket);
	}

	/**
	 * @return the tracker's state for a debug tool: its activity, whether it is paused and shown, and every item it counted this session and in all,
	 *     "session ROUGH_PERIDOT_GEM 35376"; read only, nothing reads it in a normal game
	 */
	public java.util.List<String> debugLines() {
		java.util.List<String> lines = new java.util.ArrayList<>();
		lines.add("activity " + activity.name() + " paused " + paused() + " shown " + (shownAmount.value() > 0.01f) + " enabled " + isEnabled());
		for (ProfitTracker.Range range : new ProfitTracker.Range[] {ProfitTracker.Range.SESSION, ProfitTracker.Range.LIFETIME}) {
			for (ProfitTracker.Entry entry : tracker().bucket(range).items.values()) {
				lines.add(range.name().toLowerCase(java.util.Locale.ROOT) + " " + entry.id + " " + entry.count);
			}
		}
		return lines;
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
		return drawing.fit.width(cardWidth(), plain());
	}

	@Override
	public int panelHeight() {
		// the panel height animates to its rows: a new item makes room for itself instead of making the panel jump
		return Math.round(drawing.shownHeight.value() > 0f ? drawing.shownHeight.value() : drawing.targetHeight());
	}

	/** @return whether the panel is drawn in the Plain style, without its glass */
	boolean plain() {
		return !hasBackground();
	}

	/** A corpse was opened: the panel shows for a while with the new numbers; another corpse in that time starts it again. */
	void corpseOpened(long now) {
		corpsePanel.corpse(now, Math.round(showFor.get() * 1000f));
		newestCorpseAt = now;
	}

	// what the drawing needs of the panel, which only the panel itself may call

	int lineHeight(int base) {
		return line(base);
	}

	int top() {
		return contentTop();
	}

	int accent() {
		return accentArgb();
	}

	void editable(String name, Toggle setting, float x, float y, float width, float height) {
		part(name, setting, x, y, width, height);
	}

	void glass(Canvas ui, int width, int height, float radius) {
		drawGlass(ui, width, height, radius);
	}

	void header(Canvas ui, int width, String icon, int[] tile, String title, String meta, int metaColor, boolean dot) {
		familyHeader(ui, width, icon, tile, title, meta, metaColor, dot);
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		drawing.draw(ui, graphics, client, shownAmount.value());
	}

	boolean breakdown() {
		return look.get() == PanelLooks.Profit.BREAKDOWN;
	}

	/** @return the title: the slayer being done, or the activity's profit */
	String title() {
		if (activity == ProfitActivity.EXPERIMENTS) {
			return activity.title();
		}
		return activity == ProfitActivity.SLAYER && trackers.slayer != null ? trackers.slayer.title : profitTitle;
	}

	/** @return this tracker's values for the profit store, registered when the add-on starts */
	public ProfitStore.Part stored() {
		return trackers.stored;
	}

	@Override
	public JsonObject save() {
		JsonObject json = super.save();
		// What was counted lives in the profit store, a file per profile apart from the settings. Only until the store has taken it over (the
		// profile must be known for that) it stays here too, so an old settings file never loses it on the way.
		if (!ProfitData.store().settled() && !ProfitData.store().legacyTaken()) {
			JsonObject counted = trackers.counted();
			json.add("profit", counted.get("profit"));
			if (counted.has("slayers")) {
				json.add("slayers", counted.get("slayers"));
			}
		}
		if (trackers.slayer != null) {
			json.addProperty("slayer", trackers.slayer.name());
		}
		if (gummy.activeUntil() > System.currentTimeMillis()) {
			json.addProperty("gummy_until", gummy.activeUntil());
		}
		return json;
	}

	@Override
	public void load(JsonObject json) {
		super.load(json);
		if (json.has("profit")) {
			// a copy of Beta 2 beside the store's own may have been added twice: looked at for its note
			ProfitData.store().settingsCopy(json);
		}
		// values of a settings file from before the profit store: taken once, then the store has them (and never twice)
		if (json.has("profit") && !ProfitData.store().legacyTaken() && !ProfitData.store().settled()) {
			trackers.countedFrom(json, false);
		}
		if (json.has("gummy_until")) {
			gummy.setActiveUntil(json.get("gummy_until").getAsLong());
		}
		if (json.has("slayer")) {
			try {
				trackers.slayer = Slayer.valueOf(json.get("slayer").getAsString());
			} catch (RuntimeException ignored) {
			}
		}
	}
}
