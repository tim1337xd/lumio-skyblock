package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.skyblock.data.PlayedProfile;
import dev.tim1337.lumio.skyblock.data.SkyBlockIsland;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.hud.HudEditor;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.skyblock.hud.PanelMoment;
import dev.tim1337.lumio.skyblock.hud.PlainFit;
import dev.tim1337.lumio.api.experimental.motion.Spring;
import dev.tim1337.lumio.api.experimental.ui.Toasts;
import dev.tim1337.lumio.skyblock.SkyBlockSimulation;
import dev.tim1337.lumio.skyblock.data.Activity;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.hud.PanelLooks;

import com.google.gson.JsonObject;


import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.component.ItemLore;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Hypixel SkyBlock pickaxe ability (Mining Speed Boost, Pickobulus and others): while active, while cooling down, and when ready again. It is
 * read from three sources, most reliable first: the "Pickaxe Ability" player list widget, the chat messages on use, expiry and readiness, and the
 * cooldown in the held pickaxe's lore. Displayed as a slim bar (as wide as a hotbar slot), a horizontal bar, or a panel with name and seconds.
 */
public class MiningAbilityHudFeature extends AddonPanel {
	private static final Pattern USED = Pattern.compile("You used your (.+?) Pickaxe Ability!");
	private static final Pattern READY = Pattern.compile("^(.+?) is now available!");
	/**
	 * When it is used too early: "Your Pickaxe ability is on cooldown for 28s." (recorded 2026-12-06), which names the pickaxe, or "This ability is on
	 * cooldown for 12s.", the older form, which every item's cooldown uses.
	 */
	private static final Pattern ON_COOLDOWN = Pattern.compile("(This|Your Pickaxe) ability is on cooldown for (\\d{1,9})s");
	/** Sky Mall's buff of the day, announced when it changes. */
	private static final String SKY_MALL_COOLDOWN = "-20% Pickaxe Ability cooldowns";
	private static final String SKY_MALL_NEW_BUFF = "New buff:";
	private static final Pattern EXPIRED = Pattern.compile("Your (.+?) has expired!");
	/** A widget line: the ability name and "Available", or the remaining time as "1m 5s", "65s" or "1:05". */
	private static final Pattern WIDGET_LINE = Pattern.compile("^(.+?):\\s*(Available|AVAILABLE|READY|Ready|(?:(\\d+)\\s*m)?\\s*(?:(\\d+)\\s*s)?|(\\d+):(\\d{2}))\\b.*$");
	/** A share of white in the bar's color while the ability is active, so draining and filling look apart. */
	private static final float ACTIVE_LIGHTER = 0.4f;

	private final Choice<PanelLooks.Abilities> look = add(make().choice("look", Component.literal("Style"), PanelLooks.Abilities.RINGS,
		PanelLooks.Abilities::displayName, Choice.Style.SEGMENTED), "General");
	private final Toggle showName = add(make().toggle("show_name", Component.literal("Ability name"), true), "General");
	private final Toggle showIcon = add(make().toggle("show_icon", Component.literal("Icon"), true), "General");
	private final ColorChoice barColor = add(make().color("bar_color", Component.literal("Cooldown color"), SystemColors.ORANGE_RGB).ownColorOnly().withOpacity(1f).inRow("Colors"), "General");
	private final ColorChoice readyColor = add(make().color("ready_color", Component.literal("Ready color"), SystemColors.GREEN_RGB).ownColorOnly().withOpacity(1f).inRow("Colors"), "General");
	private final Toggle showSeconds = add(make().toggle("show_seconds", Component.literal("Time left"), true), "General");

	private final Toggle readyNotice = add(make().toggle("ready_notice", Component.literal("Ready notification"), true), "Ready alert");
	private final Toggle readySound = add(make().toggle("ready_sound", Component.literal("Sound"), true), "Ready alert");
	private final Slider readyVolume = add(make().slider("ready_volume", Component.literal("Volume"), 0.8f, 0.05f, 1f, 2).percent(), "Ready alert");
	{
		readySound.under(readyNotice);
		readyVolume.under(readySound);
	}

	private final Spring shownAmount = Spring.bouncy(Spring.GENTLE);
	private final Spring fill = Spring.smooth(Spring.DEFAULT);
	private String ability = "";
	/** Where and with what in hand the ability is shown, and when its end is announced. */
	private final AbilityRule rule = new AbilityRule();
	/** The connection of the last frame: the same one across warps, another one after leaving the server. */
	private WeakReference<Connection> session = new WeakReference<>(null);
	/** The cooldown's clock: when it is ready, how long this use's is, its base, and what the server said. */
	private final AbilityClock clock = new AbilityClock(text -> DebugHooks.log(SkyBlockDebug.MINING, "Pickaxe ability: {}", text));
	/** Whether Sky Mall's "-20% Pickaxe Ability cooldowns" is the buff now, from the chat when it changes. */
	private boolean skyMallCooldown;
	/** The profile the cooldown belongs to. */
	private String cooldownProfile;

	/** @return whether the pickaxe ability can be used right now, as far as known */
	public boolean abilityReady() {
		return clock.readyAt == 0 || System.currentTimeMillis() >= clock.readyAt;
	}
	/** How long the ability is active after a use, from the lore; 0 when unknown. */
	private long activeMillis;
	/** Whether the ability is currently active (between use and expiry). */
	private boolean active;
	private long activeSince;
	private boolean knownFromWidget;

	public MiningAbilityHudFeature() {
		super("mining_ability", "Abilities", "Your pickaxe ability's cooldown.", true,
			Anchor.RIGHT, true, 12f, 60f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, false, 130f, 46f, 0.6f);
		pageGroup("Panels");
		iconRgb(SystemColors.ORANGE_RGB);
		iconName("pickaxe");
		summary("The cooldown of your pickaxe ability");
		offerNoBackground();
		offerCardSize();
		offerModes(look);
		offerHeader();
		showIcon.visibleWhen(this::simple);
	}

	/** @return whether Sky Mall's shorter cooldown counts for a use here: its buff is the cooldown's, and it only works in the Dwarven Mines (with the Glacite
	 *         Tunnels) and the Crystal Hollows, not in a Glacite Mineshaft */
	private boolean skyMallHere() {
		if (!skyMallCooldown) {
			return false;
		}
		SkyBlockIsland island = SkyBlockIsland.ofArea(SkyBlockArea.island());
		return island == SkyBlockIsland.DWARVEN_MINES || island == SkyBlockIsland.CRYSTAL_HOLLOWS;
	}

	private boolean allowedHere() {
		return SkyBlock.allowed();
	}

	/** @return whether the ability may be shown now: a pickaxe, drill or gauntlet in hand, on a mining island */
	private boolean showsNow(Minecraft client) {
		readHeld(client);
		return AbilityRule.shows(held, SkyBlockArea.onMiningIsland());
	}

	/** Handles a chat message: the ability was used, expired, or is ready. */
	public void onMessage(Component message) {
		String text = message.getString().strip();
		long now = System.currentTimeMillis();
		Matcher matcher = USED.matcher(text);
		if (matcher.find()) {
			// the held item's own cooldown, read now, as the use starts the timer at once
			readHeld(Minecraft.getInstance());
			ability = matcher.group(1).strip();
			active = true;
			activeSince = now;
			clock.used(now, skyMallHere());
			rule.used();
			ProfitActivity.pickaxeAbilityUsed();
			return;
		}
		matcher = ON_COOLDOWN.matcher(text);
		if (matcher.find() && matcher.group(2).length() <= 4) {
			// the older form words every item's cooldown like this: the Diana spade's "Echo" says it in the Hub (recorded 2026-12-02), so it counts
			// only with a tool in hand; the newer form names the pickaxe ability itself
			if (matcher.group(1).equals("This")) {
				readHeld(Minecraft.getInstance());
				if (!held.usesAbility()) {
					return;
				}
			}
			clock.onCooldownFor(now, Long.parseLong(matcher.group(2)));
			return;
		}
		if (text.contains(SKY_MALL_COOLDOWN)) {
			skyMallCooldown = true;
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.MINING, "Pickaxe ability: Sky Mall buff is -20% cooldowns");
			}
			return;
		}
		if (text.startsWith(SKY_MALL_NEW_BUFF)) {
			// another buff of the day
			skyMallCooldown = false;
			return;
		}
		matcher = EXPIRED.matcher(text);
		if (matcher.find() && (ability.isEmpty() || matcher.group(1).strip().equalsIgnoreCase(ability))) {
			active = false;
			return;
		}
		matcher = READY.matcher(text);
		if (matcher.find() && (!ability.isEmpty() && matcher.group(1).strip().equalsIgnoreCase(ability) || text.contains("Mining Speed Boost") || text.contains("Pickobulus"))) {
			ability = matcher.group(1).strip();
			// the time from use to this message is the base cooldown, without the reduction of then: remembered for next time
			clock.available(now);
			if (clock.learned) {
				LumioApi.saveSoon();
			}
			active = false;
		}
	}

	/** The lore {@link #readHeld} parsed last, and what it says. */
	private ItemLore heldLoreRead;
	private PickaxeTool held = PickaxeTool.NONE;

	/** Reads the held item, and from a tool whose lore names its pickaxe ability that name and cooldown. */
	private void readHeld(Minecraft client) {
		if (client == null || client.player == null) {
			return;
		}
		ItemLore lore = client.player.getMainHandItem().get(DataComponents.LORE);
		// same lore, same result: only parse when the held item changes (this runs every frame, and a lore has dozens of lines)
		if (lore == heldLoreRead) {
			return;
		}
		heldLoreRead = lore;
		held = lore == null ? PickaxeTool.NONE : PickaxeTool.of(lore.lines().stream().map(Component::getString).toList());
		if (held.ability().isEmpty()) {
			return;
		}
		if (ability.isEmpty()) {
			ability = held.ability();
		}
		if (held.cooldownMillis() > 0L) {
			clock.lore(held.cooldownMillis());
			activeMillis = held.activeMillis();
		}
	}

	/** The player list read last; the same list is not parsed again (it refreshes once per second, while this runs every frame). */
	private List<String> readTab;

	/** Parses the player list widget, which stays correct after cooldown reductions: "Pickaxe Ability:" followed by "Name: 1m 5s" or "Name: Available". */
	private void readWidget() {
		List<String> tab = SkyBlockArea.tab();
		long now = System.currentTimeMillis();
		// right after a use, and while the ability is active, the list still shows a time from before (such as a few seconds): it is read only
		// after that, to correct the running timer, and never starts one; the list is not marked read meanwhile
		if (tab == readTab) {
			return;
		}
		readTab = tab;
		boolean inBox = false;
		for (String line : tab) {
			String plain = line.strip();
			if (plain.toLowerCase(Locale.ROOT).startsWith("pickaxe ability")) {
				inBox = true;
				continue;
			}
			if (!inBox) {
				continue;
			}
			Matcher matcher = WIDGET_LINE.matcher(plain);
			if (matcher.find()) {
				knownFromWidget = true;
				ability = matcher.group(1).strip();
				String status = matcher.group(2).strip();
				if (status.equalsIgnoreCase("Available") || status.equalsIgnoreCase("Ready")) {
					clock.tab(now, -1L, inActivePhase(now));
				} else if (matcher.group(3) != null || matcher.group(4) != null || matcher.group(5) != null) {
					long minutes = number(matcher.group(5) != null ? matcher.group(5) : matcher.group(3));
					long seconds = number(matcher.group(6) != null ? matcher.group(6) : matcher.group(4));
					clock.tab(now, (minutes * 60 + seconds) * 1000L, inActivePhase(now));
				}
			}
			return;
		}
	}

	/**
	 * @return whether the panel shows: with the mining tracker, while mining and its stay time after, and only while {@link AbilityRule} allows it; a
	 *         pickaxe in hand alone never shows it (2026-11-28)
	 */
	private boolean wanted(Minecraft client) {
		return allowedHere() && ProfitActivity.MINING.engaged() && showsNow(client);
	}

	/** @return an ARGB color with a share of white in it, its alpha kept */
	private static int lighter(int argb) {
		int r = argb >> 16 & 0xFF;
		int g = argb >> 8 & 0xFF;
		int b = argb & 0xFF;
		r += Math.round((255 - r) * ACTIVE_LIGHTER);
		g += Math.round((255 - g) * ACTIVE_LIGHTER);
		b += Math.round((255 - b) * ACTIVE_LIGHTER);
		return argb & 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** @return whether the ability is in its active phase now: from the use for as long as its lore says, or until it expires when that is unknown */
	private boolean inActivePhase(long now) {
		return active && (activeMillis <= 0L || now < activeSince + activeMillis);
	}

	/** @return a number from the player list, bounded: a long one is not a time */
	private static long number(String digits) {
		return digits == null || digits.length() > 4 ? 0L : Long.parseLong(digits);
	}

	/** @return how full the bar is: while active it drains over the active phase, then it fills over the whole cooldown of this use */
	private float fraction(long now) {
		if (clock.readyAt == 0 || now >= clock.readyAt) {
			return 1f;
		}
		if (activeMillis > 0L && inActivePhase(now)) {
			return Mth.clamp(1f - (now - activeSince) / (float) activeMillis, 0f, 1f);
		}
		return Mth.clamp(1f - (clock.readyAt - now) / (float) Math.max(1000L, clock.totalMillis), 0f, 1f);
	}

	@Override
	public void prepare(Minecraft client) {
		if (allowedHere() && client.level != null) {
			// the cooldown belongs to a profile: another one starts without it. A server switch keeps it.
			String profile = PlayedProfile.id();
			if (profile != null && !profile.equals(cooldownProfile)) {
				if (cooldownProfile != null) {
					clock.reset("another profile");
					rule.forget();
				}
				cooldownProfile = profile;
			}
			Connection connection = client.getConnection() == null ? null : client.getConnection().getConnection();
			if (connection != null && connection != session.get()) {
				session = new WeakReference<>(connection);
				rule.forget();
			}
			readWidget();
			readHeld(client);
		}
		long now = System.currentTimeMillis();
		boolean editing = HudEditor.isOpen();
		// in the editor it only counts as shown while it is simulated; asked for in the list, the main mod draws it anyway
		shownAmount.follow(simulated() || wanted(client) ? 1f : 0f);
		boolean ready = clock.readyAt == 0 || now >= clock.readyAt;
		if (rule.step(ready, allowedHere() && showsNow(client))) {
			readyMoment.start();
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.MINING, "Pickaxe ability: {} is ready, announced {}", ability, readyNotice.get());
			}
			if (readyNotice.get()) {
				Toasts.info("Pickaxe ability", (ability.isEmpty() ? "Your pickaxe ability" : ability) + " is ready");
				if (readySound.get()) {
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, readyVolume.get()));
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f, readyVolume.get() * 0.7f));
				}
			}
		}
		// the ability lasts at most 20 seconds: an expiry message may have been missed
		if (active && now - activeSince > 25_000L) {
			active = false;
		}
		// a simulated mining activity in the editor shows the ability ready or on cooldown, as chosen
		Activity simulated = SkyBlockSimulation.active() ? SkyBlockSimulation.activity() : null;
		if (simulated != null && simulated.isMining()) {
			fill.follow(SkyBlockSimulation.option() == Activity.ABILITY_READY ? 1f : SIMULATED_COOLDOWN);
		} else {
			fill.follow(editing && clock.readyAt == 0 ? 0.62f : fraction(now));
		}
	}

	/** How full the bar is for a simulated ability on cooldown in the HUD editor. */
	private static final float SIMULATED_COOLDOWN = 0.35f;
	/** The seconds left of a simulated ability on cooldown in the HUD editor. */
	private static final long SIMULATED_SECONDS = 12L;

	@Override
	public boolean shown(Minecraft client) {
		return shownAmount.value() > 0.01f;
	}

	/** The ability's ring, the plate in it, the icon on the plate, and the gap to the text beside it. */
	private static final int RING = 33;
	private static final float RING_THICKNESS = 2f;
	private static final float PLATE = 24f;
	private static final int ICON = 11;
	private static final int BESIDE = 7;
	/** The state's text size beside the ring, and the seconds' size in the ring. */
	private static final float STATE = 1.05f;
	private static final float SECONDS = 1.05f;
	/** The ready moment: the ring closes, the icon pops to 108 % and back, and one soft green pulse goes out. */
	private static final long READY_MILLIS = 600L;
	private static final float POP_PEAK = 120f;
	private static final float POP_END = 260f;
	private static final float POP = 0.08f;
	private static final float PULSE_START = 100f;
	private static final float PULSE_REACH = 14f;
	private final PanelMoment readyMoment = new PanelMoment(READY_MILLIS);
	/** The seconds shown in the ring, made again only when they change. */
	private long shownSeconds = -1;
	private String secondsText = "";

	private boolean simple() {
		return look.get() == PanelLooks.Abilities.SIMPLE;
	}

	/** The width the content wanted when it was last drawn, as the panel is sized without a canvas; 0 before that. */
	private int contentWidth;

	/** @return the width the player set for the panel, or 0 while it is the usual one, when it grows to its content */
	private int setWidth() {
		return cardWidth() == USUAL_CARD_WIDTH ? 0 : cardWidth();
	}

	@Override
	public int panelWidth() {
		return contentWidth > 0 ? contentWidth : cardWidth();
	}

	@Override
	public int panelHeight() {
		return simple() ? PanelKit.SIMPLE_ROW : contentTop() + RING + PanelKit.BOTTOM;
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		float amount = HudEditor.isOpen() ? 1f : Mth.clamp(shownAmount.value(), 0f, 1f);
		float alphaBefore = Draw.alpha();
		Draw.setAlpha(alphaBefore * amount);
		try {
			long now = System.currentTimeMillis();
			float value = Mth.clamp(fill.value(), 0f, 1f);
			Activity simulated = SkyBlockSimulation.active() ? SkyBlockSimulation.activity() : null;
			boolean ready = simulated != null && simulated.isMining() ? SkyBlockSimulation.option() == Activity.ABILITY_READY : clock.readyAt == 0 || now >= clock.readyAt;
			// while active the bar drains over the active phase in a lighter shade, and the seconds are those of the active phase
			boolean draining = !ready && simulated == null && activeMillis > 0L && inActivePhase(now);
			long until = draining ? activeSince + activeMillis : clock.readyAt;
			long left = ready ? 0 : simulated != null ? SIMULATED_SECONDS : (long) Math.ceil((until - now) / 1000.0);
			if (left != shownSeconds) {
				shownSeconds = left;
				secondsText = left + "s";
			}
			String name = ability.isEmpty() ? "Pickaxe ability" : ability;
			int color = ready ? readyColor.argb() : draining ? lighter(barColor.argb()) : barColor.argb();
			if (simple()) {
				drawSimple(ui, name, ready, value, color);
				return;
			}
			// the name is never cut where the panel may grow; with a width of the player's it shrinks a little first
			float nameWidth = ui.boldWidthScaled(name, TextScale.BODY);
			float nameX = PanelKit.PAD + RING + BESIDE;
			int needed = (int) Math.ceil(nameX + nameWidth + PanelKit.PAD);
			contentWidth = setWidth() > 0 || !showName.get() ? cardWidth() : Math.max(cardWidth(), needed);
			if (!hasBackground()) {
				// a Plain card (2026-11-29) is only as wide as its header, its name and its state need; the header's "Active" and both states are
				// always measured, so the width does not jump when the ability starts or ends
				float state = Math.max(ui.boldWidthScaled("Ready", STATE), ui.widthScaled("Cooldown", PanelKit.META));
				float plain = Math.max(nameX + state, PanelKit.PAD + ui.boldWidthScaled("Abilities", PanelKit.TITLE) + PlainFit.NAME_GAP + PlainFit.HEADER_DOT
					+ ui.widthScaled("Active", PanelKit.META));
				if (showName.get()) {
					plain = Math.max(plain, nameX + nameWidth);
				}
				contentWidth = Math.min(contentWidth, (int) Math.ceil(plain + PanelKit.PAD));
			}
			int width = contentWidth;
			drawGlass(ui, width, panelHeight(), PanelKit.RADIUS);
			familyHeader(ui, width, "pickaxe", PanelKit.TILE_ABILITY, "Abilities", active ? "Active" : null, PanelKit.GREEN_TEXT, active);
			drawRing(ui, graphics, ready, value, color);
			float x = PanelKit.PAD + RING + BESIDE;
			float middle = contentTop() + RING / 2f;
			float before = Draw.alpha();
			boolean editing = HudEditor.isOpen();
			if (showName.get() || editing) {
				Draw.setAlpha(before * HudEditor.partAlpha(showName.get()));
				float room = width - PanelKit.PAD - x;
				float scale = nameWidth > room ? Math.max(AbilityRow.LEAST_SCALE, room / nameWidth) : 1f;
				ui.textAtScaledBold(BoldText.fit(ui, name, room, TextScale.BODY * scale, HudTheme.text()), x, middle - 9f + (1f - scale) * NAME_MIDDLE, TextScale.BODY * scale, HudTheme.text());
				Draw.setAlpha(before);
				part("Ability name", showName, x, middle - 10f, width - PanelKit.PAD - x, 10f);
			}
			float stateY = showName.get() || editing ? middle + 2f : middle - 3.5f;
			if (ready) {
				ui.textAtScaledBold("Ready", x, stateY, STATE, PanelKit.readable(PanelKit.GREEN_TEXT));
			} else {
				ui.textAtScaled(active ? "Active" : "Cooldown", x, stateY + 0.5f, PanelKit.META, HudTheme.secondary());
			}
		} finally {
			Draw.setAlpha(alphaBefore);
		}
	}

	/** The simple row: the icon and the name as they are asked for, the bar, and the status right-aligned in a slot of its own, which does not move when it changes. */
	private void drawSimple(Canvas ui, String name, boolean ready, float value, int color) {
		float digit = ui.boldWidthScaled("0", PanelKit.META);
		float slot = Math.max(ui.boldWidthScaled(READY_TEXT, PanelKit.META), STATUS_DIGITS * digit + ui.boldWidthScaled(SECONDS_UNIT, PanelKit.META));
		boolean named = showName.get();
		AbilityRow row = AbilityRow.of(named ? ui.boldWidthScaled(name, PanelKit.META) : 0f, slot, showIcon.get(), setWidth());
		contentWidth = row.width();
		drawGlass(ui, row.width(), PanelKit.SIMPLE_ROW, PanelKit.SIMPLE_RADIUS);
		float textY = PanelKit.SIMPLE_ROW / 2f - TEXT_MIDDLE;
		if (showIcon.get()) {
			int[] tile = ready ? PanelKit.TILE_ABILITY : PanelKit.TILE_COMMISSIONS;
			int tileY = (PanelKit.SIMPLE_ROW - AbilityRow.TILE) / 2;
			int tileX = Math.round(AbilityRow.TILE_LEFT);
			ui.roundedGradient(tileX, tileY, AbilityRow.TILE, AbilityRow.TILE, TILE_RADIUS, tile[0], tile[1]);
			ui.icon("pickaxe", tileX + TILE_INSET, tileY + TILE_INSET, AbilityRow.TILE - 2 * TILE_INSET, 0xFFFFFFFF);
		}
		if (named) {
			float scale = PanelKit.META * row.nameScale();
			String shown = row.cut() ? BoldText.fit(ui, name, row.nameRoom(), scale, HudTheme.text()) : name;
			ui.textAtScaledBold(shown, row.nameX(), textY + (1f - row.nameScale()) * TEXT_MIDDLE, scale, HudTheme.text());
		}
		if (row.barWidth() > LEAST_BAR_DRAWN) {
			PanelKit.bar(ui, row.barX(), PanelKit.SIMPLE_ROW / 2f - PanelKit.BAR / 2f, row.barWidth(), PanelKit.BAR, ready ? 1f : value, color);
		}
		if (ready) {
			ui.textAtScaledBold(READY_TEXT, row.statusEnd() - ui.boldWidthScaled(READY_TEXT, PanelKit.META), textY, PanelKit.META, PanelKit.readable(PanelKit.GREEN_TEXT));
		} else if (showSeconds.get()) {
			drawTabular(ui, secondsText, row.statusEnd(), textY, digit);
		}
	}

	/** Draws a text that ends at a place with its digits in equal cells, so that it does not jitter as they change. */
	private static void drawTabular(Canvas ui, String text, float end, float y, float digit) {
		float x = end;
		for (int i = text.length() - 1; i >= 0; i--) {
			char letter = text.charAt(i);
			String one = Character.isDigit(letter) ? DIGITS[letter - '0'] : String.valueOf(letter);
			float width = ui.boldWidthScaled(one, PanelKit.META);
			float cell = Character.isDigit(letter) ? digit : width;
			x -= cell;
			ui.textAtScaledBold(one, x + (cell - width) / 2f, y, PanelKit.META, 0xFFFFFFFF);
		}
	}

	/** What a panel is wide while its width was not touched. */
	private static final int USUAL_CARD_WIDTH = 200;
	private static final String READY_TEXT = "Ready";
	private static final String SECONDS_UNIT = "s";
	private static final String[] DIGITS = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};
	/** How many digits the status makes room for, and what a bar is too small to draw below. */
	private static final int STATUS_DIGITS = 3;
	private static final float LEAST_BAR_DRAWN = 6f;
	private static final float TEXT_MIDDLE = 3.2f;
	private static final float NAME_MIDDLE = 4.5f;
	private static final float TILE_RADIUS = 3f;
	private static final int TILE_INSET = 2;

	/** Plays the ready moment once, for the HUD editor's simulation of the moments. */
	public void playReady() {
		readyMoment.start();
	}

	/** Draws the ring: green and full with the icon when ready; otherwise filling as the cooldown runs, with the seconds left in the middle. */
	private void drawRing(Canvas ui, GuiGraphicsExtractor graphics, boolean ready, float value, int color) {
		float centerX = PanelKit.PAD + RING / 2f;
		float centerY = contentTop() + RING / 2f;
		float millis = readyMoment.millis();
		PanelKit.ring(graphics, ui, centerX, centerY, RING, RING_THICKNESS, ready ? 1f : value, color, ready ? 0.7f : 0f);
		if (millis >= 0f) {
			// one soft pulse ring going out and fading
			float pulse = PanelMoment.stage(millis, PULSE_START, READY_MILLIS);
			ui.ringAt(centerX, centerY, RING + PULSE_REACH * pulse, 1.5f, Draw.withOpacity(color, 0.5f * (1f - pulse)));
		}
		if (!ready) {
			if (showSeconds.get() || HudEditor.isOpen()) {
				float before = Draw.alpha();
				Draw.setAlpha(before * HudEditor.partAlpha(showSeconds.get()));
				float width = ui.boldWidthScaled(secondsText, SECONDS);
				ui.textAtScaledBold(secondsText, centerX - width / 2f, centerY - 3.6f * SECONDS, SECONDS, HudTheme.text());
				Draw.setAlpha(before);
				part("Time left", showSeconds, centerX - RING / 2f, centerY - RING / 2f, RING, RING);
			}
			return;
		}
		ui.discAt(centerX, centerY, PLATE, Draw.withOpacity(Draw.mix(color, 0xFF000000, 0.72f), 0.95f));
		// the icon pops to 108 % and back as the ring closes
		float pop = millis < 0f ? 0f : millis < POP_PEAK ? PanelMoment.stage(millis, 0f, POP_PEAK) : 1f - PanelMoment.stage(millis, POP_PEAK, POP_END);
		float size = ICON * (1f + POP * pop);
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(centerX - size / 2f, centerY - size / 2f);
		pose.scale(size / ICON, size / ICON);
		ui.icon("pickaxe", 0, 0, ICON, Draw.mix(color, 0xFFFFFFFF, 0.55f));
		pose.popMatrix();
	}

	@Override
	public JsonObject save() {
		JsonObject json = super.save();
		if (clock.learned) {
			json.addProperty("learned_cooldown_ms", clock.baseMillis);
		}
		return json;
	}

	@Override
	public void load(JsonObject json) {
		super.load(json);
		if (json.has("learned_cooldown_ms")) {
			try {
				clock.baseMillis = Math.max(1000L, json.get("learned_cooldown_ms").getAsLong());
				clock.learned = true;
			} catch (RuntimeException ignored) {
			}
		}
	}
}
