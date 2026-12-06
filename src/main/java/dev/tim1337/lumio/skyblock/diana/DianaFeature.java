package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.util.ServerParticles;
import dev.tim1337.lumio.api.experimental.util.ServerSounds;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.skyblock.data.CommandSender;
import dev.tim1337.lumio.skyblock.data.DropMessage;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.Mayor;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.hud.RareDropToast;
import dev.tim1337.lumio.skyblock.profit.ProfitHudFeature;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import dev.tim1337.lumio.api.feature.KeyPlace;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Diana (SkyBlock › Diana): what the separate Diana features share, not listed on its own. The page holds the features, each with its own switch
 * (all off at first): Burrows, Warps, Rare mobs, the panels and Chat messages; the Diana answers are a group of the Party commands. Everything works only
 * while the ritual runs and the player is in the Hub; outside of it nothing is drawn and nothing is counted. Nothing happens by itself: a warp needs the
 * player's key press, party answers only follow a party member's request, and sharing a rare mob is one party message, off at first. It keeps the id of the
 * former single module, so its counts stay where they were saved; what its settings became: {@link DianaSettingsUpgrade}.
 */
public final class DianaFeature extends AddonFeature {
	/**
	 * The Diana page's sections, in this order, none with a single entry (the user, 2026-12-05): The hunt (Burrows, Warps, Rare mobs), Panels (one
	 * feature per panel), Chat (Chat messages and the Diana commands, a link to Party commands).
	 */
	public static final String HUNT_GROUP = "The hunt";
	public static final String PANELS_GROUP = "Panels";
	public static final String CHAT_GROUP = "Chat";
	/** The mayor's or minister's perk that runs the ritual, as the election API names it; to be confirmed during a ritual. */
	static final String RITUAL_PERK = "Mythological Ritual";
	private static final String HUB = "Hub";
	private static final String GRIFFIN = "Griffin";
	/** How often the inventory is looked through for a spade, in ticks. */
	private static final int SPADE_CHECK_TICKS = 10;
	/** A test switch of the debug tools: the ritual counts as running in the Hub whatever the election data says (never in a public game). */
	private static final String RITUAL_ALWAYS = "skyblock.ritual_always";

	private final DianaGuessFeature guess;
	private final DianaNearbyFeature nearby;
	private final DianaWarpsFeature warps;
	private final DianaRareMobsFeature rareMobs;
	private final DianaRareDropsFeature rareDrops;
	private final ProfitHudFeature profit;
	private final DianaStats stats = new DianaStats();
	private final DianaStats sample = DianaSamples.stats();
	private final DianaMobsPanel mobs;
	private final DianaSincePanel since;
	private final DianaLootPanel loot;
	private final DianaCrownPanel crown;
	private final DianaLootSharePanel lootShare;
	private final DianaPanelsFeature panels;
	private final CommandSender sender = new CommandSender();
	private final DianaProbe probe = new DianaProbe();
	/** The rare mobs dying near the player, for the loot share kills; what gets each death, made once. */
	private final RareMobDeaths deaths = new RareMobDeaths();
	private final java.util.function.Consumer<DianaMob> rareMobDied = mob -> stats.rareMobDied(mob, System.currentTimeMillis());
	/** Whether the ritual runs and the player is in the Hub, as worked out in the last tick; and whether a Diana part is on as well. */
	private boolean ritualHere;
	private boolean active;
	/** Whether a spade was in the inventory at the last look; the ticks counted for it; the hurt time of the last tick, to see a new hit. */
	private boolean spadeCarried;
	private int spadeTicks;
	private int lastHurtTime;
	/** "Pause after": after how many seconds without an action everything of Diana pauses (15 to 120, in steps of 5). */
	private final Slider pauseAfter = make().slider("pause_after", Component.literal("Pause after"), 60f, 15f, 120f, 0).step(5f).unit(" s");
	/** The Diana overview: a button on the page, the command /lumio diana and a key (unbound at first); the command opens it on the next tick, after the chat closed. */
	private final dev.tim1337.lumio.api.setting.Action overviewButton = make().action("overview", Component.literal("Diana overview"), Component.literal("Open"),
		false, this::openOverview);
	private KeyMapping overviewKey;
	private boolean openSoon;
	/** The world of the last tick: a new one is another lobby or island, where no target of the old one is. */
	private Object lastLevel;
	/** The open targets (guesses and burrows seen) and their markers. */
	private final DianaTargets targets = new DianaTargets();
	/** The open guesses for the warp hint, filled again every tick. */
	private final List<double[]> targetSpots = new ArrayList<>();
	/** The one current target of the line and the warp hint, and which targets can be it (those whose marker shows). */
	private final DianaNextTarget nextTarget = new DianaNextTarget();
	private final java.util.function.Predicate<DianaTargets.Target> shown = this::markerShows;
	/** The current target of the line and the warp hint (its id), or -1 (2026-11-28). */
	private int targetId = -1;
	/** The shared rare mob the line and the warp hint lead to, or null; and its spot as the warp hint takes it, reused. */
	private SharedRareMobs.Marker lineMob;
	private final double[] sharedSpot = new double[4];
	private boolean targetLooked;
	private final DianaMarkers markers = new DianaMarkers();
	private final DianaOpenParts openParts = new DianaOpenParts();
	/** Since when the player holds a spade, or -1: the burrows' particles come only then. */
	private long spadeHeldSince = -1;
	private int savedChanges;

	public DianaFeature(ProfitHudFeature profit, DianaGuessFeature guess, DianaNearbyFeature nearby, DianaWarpsFeature warps,
		DianaRareMobsFeature rareMobs, DianaRareDropsFeature rareDrops, DianaPanelsFeature panels) {
		super("diana", "Diana", "Only during the ritual, in the Hub.", false);
		this.profit = profit;
		this.guess = guess;
		this.nearby = nearby;
		this.warps = warps;
		this.rareMobs = rareMobs;
		this.rareDrops = rareDrops;
		this.panels = panels;
		// the tracker panels follow the Diana tracker: while hunting and its stay time after, during the ritual in the Hub
		guess.attach(this);
		mobs = new DianaMobsPanel(stats, sample, this::trackerShown, panels);
		mobs.onOldPause(seconds -> {
			pauseAfter.set((float) seconds);
			LumioApi.saveSoon();
		});
		since = new DianaSincePanel(stats, sample, this::trackerShown, mobs::scope, panels);
		loot = new DianaLootPanel(stats, sample, this::trackerShown, mobs::scope, panels, profit);
		crown = new DianaCrownPanel(stats, sample, this::trackerShown, panels);
		lootShare = new DianaLootSharePanel(stats, sample, panels, this::trackerShown, rareMobs);
		for (DianaPanel panel : new DianaPanel[] {mobs, since, loot, crown}) {
			panel.onReset(scope -> resetRange(scope, stats, profit));
		}
		// the loot share and the waypoints show one state: known for the loot share with the waypoints off too
		rareMobs.alsoShownBy(lootShare::watches);
	}

	/** @return the Mobs panel, a feature of the Diana page and an element of the HUD editor */
	public DianaMobsPanel mobsPanel() {
		return mobs;
	}

	/** @return the Diana loot panel, an element of the HUD editor */
	public DianaLootPanel lootPanel() {
		return loot;
	}

	/** @return the active Griffin's rarity, 0 (common) to 5 (mythic), or -1 when no Griffin is out or its rarity is unknown */
	static int griffinRarity() {
		dev.tim1337.lumio.skyblock.data.PetTracker.Pet pet = dev.tim1337.lumio.skyblock.data.PetTracker.current();
		return pet != null && pet.name().contains(GRIFFIN) ? DropTexts.rarityOf(pet.color()) : -1;
	}

	/** @return the Crown of Avarice tracker, a module of the Diana page and an element of the HUD editor */
	public DianaCrownPanel crownPanel() {
		return crown;
	}

	/** @return the loot share panel, a module of the Diana page and an element of the HUD editor */
	public DianaLootSharePanel lootSharePanel() {
		return lootShare;
	}

	/** @return the Since panel, a feature of the Diana page and an element of the HUD editor */
	public DianaSincePanel sincePanel() {
		return since;
	}

	/** @return what the trackers counted, kept per profile in the profit trackers' file */
	public dev.tim1337.lumio.skyblock.data.ProfitStore.Part stored() {
		return stats;
	}

	/** @return whether the Diana profit tracker's own panel shows: never, its loot shows in the Diana loot panel (2026-11-28); it still counts */
	public boolean profitWanted() {
		return false;
	}

	/** @return whether the ritual runs and the player is in the Hub, which is when anything of Diana happens */
	public boolean ritualHere() {
		return ritualHere;
	}

	/** The Diana panels show while Diana is active, with no "Stays after activity" of their own: a pause only marks them paused. */
	private boolean trackerShown() {
		return active;
	}

	/** @return whether the Diana time is paused: no action within "Pause after" */
	public boolean paused() {
		return stats.paused();
	}

	/** @return the Diana time counted since the profit panel last asked */
	public long takeProfitMillis() {
		return stats.takeProfitMillis();
	}

	/** @return "Pause after", in milliseconds */
	private long pauseMillis() {
		return Math.round(pauseAfter.get()) * 1000L;
	}

	/** @return the page's "Pause after" setting, shown at the top of the Diana page */
	public Slider pauseAfter() {
		return pauseAfter;
	}

	/** @return the button that opens the Diana overview, at the top of the Diana page */
	public dev.tim1337.lumio.api.setting.Action overviewButton() {
		return overviewButton;
	}

	/** Opens the Diana overview over what shows now; Esc goes back to it. */
	public void openOverview() {
		Minecraft client = Minecraft.getInstance();
		client.gui.setScreen(new DianaOverviewScreen(client.gui.screen(), stats, this::profitText, DianaFeature::griffinRarity, stats::lastMagicFind,
			stats::lastMagicFindAt));
	}

	/**
	 * Reset in a panel's head: clears a range for all Diana trackers, in both places the panels read it from (2026-12-02: the loot panel's resets left its counts, burrows and time, which are the
	 * counters'): the Diana counters, and the items and coins of the profit tracker, which also has the store written.
	 */
	static void resetRange(DianaStats.Scope scope, DianaStats stats, ProfitHudFeature profit) {
		stats.reset(scope);
		profit.startOver(rangeOf(scope));
	}

	/** @return the profit tracker's range of the same time as a Diana one */
	static ProfitTracker.Range rangeOf(DianaStats.Scope scope) {
		return switch (scope) {
			case EVENT -> ProfitTracker.Range.SINCE_START;
			case SESSION -> ProfitTracker.Range.SESSION;
			case LIFETIME -> ProfitTracker.Range.LIFETIME;
		};
	}

	/** @return the Diana profit of a range as the overview shows it, or null without the profit panel */
	private String profitText(DianaStats.Scope scope) {
		if (!profit.isEnabled()) {
			return null;
		}
		ProfitTracker.Bucket bucket = profit.tracker().bucket(rangeOf(scope));
		return ProfitTracker.coins(bucket.total(profit.priceMode()));
	}

	/** An attack of the player's on a mob during the ritual: an action of the ritual. */
	public void attacked(net.minecraft.world.entity.Entity target) {
		if (active) {
			// also a mob the server sends as a player, such as the Inquisitor
			lootShare.attacked(target);
		}
		if (active && target instanceof net.minecraft.world.entity.LivingEntity && !(target instanceof net.minecraft.world.entity.player.Player)) {
			stats.acted(System.currentTimeMillis());
		}
	}

	/** @return whether the player carries an Ancestral, Archaic or Deific spade anywhere in the inventory */
	private static boolean carriesSpade(net.minecraft.world.entity.player.Player player) {
		if (player == null) {
			return false;
		}
		var inventory = player.getInventory();
		return carriesSpade(slot -> ItemGains.idOf(inventory.getItem(slot)), inventory.getContainerSize());
	}

	/** @return whether any slot holds a spade: in the hand or not, it keeps Diana active */
	static boolean carriesSpade(java.util.function.IntFunction<String> idAt, int slots) {
		for (int slot = 0; slot < slots; slot++) {
			if (DianaNames.spade(idAt.apply(slot))) {
				return true;
			}
		}
		return false;
	}

	/** @return the ritual's state, for the debug tools */
	public List<String> debugLines() {
		List<String> lines = new ArrayList<>(List.of("Election data: " + Mayor.describe(), "Ritual here: " + ritualHere + " (test switch "
			+ DebugHooks.flag(RITUAL_ALWAYS) + "), active: " + active + ", island \"" + SkyBlockArea.island() + "\"", "Targets: " + targets.all().size(),
			"Griffin rarity: " + griffinRarity() + ", last Magic Find: " + stats.lastMagicFind(),
			"Bugged spade music: " + (SpadeMusic.muting() ? "muted" : "not muted") + ", left out " + SpadeMusic.muted() + " (last \""
				+ SpadeMusic.lastMuted() + "\")"));
		lines.addAll(DropCheck.disagreements(stats.counts(DianaStats.Scope.LIFETIME), griffinRarity(), stats.lastMagicFind()));
		return lines;
	}

	/** @return whether a Diana feature is on and the ritual runs here */
	public boolean active() {
		return active;
	}

	private boolean anyOn() {
		return guess.isEnabled() || warps.isEnabled() || rareMobs.isEnabled() || mobs.isEnabled() || loot.isEnabled() || since.isEnabled()
			|| rareDrops.isEnabled() || crown.isEnabled() || lootShare.isEnabled();
	}

	/** This section is read last, after every feature read its own. */
	@Override
	public void load(JsonObject json) {
		// the price type and shard counting of the former Diana profit sheet, where the loot panel had no section to take them in
		loot.takeFromProfit();
		followLoot();
		super.load(json);
	}

	/**
	 * The Diana profit tracker counts exactly while the Diana loot panel is on, whose values it gives (2026-12-01): it has no switch of its own on any
	 * page since the panel's sheet took over its rows.
	 */
	private void followLoot() {
		if (profit.isEnabled() != loot.isEnabled()) {
			profit.setEnabled(loot.isEnabled());
		}
	}

	public void register() {
		warps.register();
		targets.onClose(probe::closed);
		rareMobs.sphinx().register();
		// the overview: its key (no default) and /lumio diana; both only open the window, nothing is sent
		overviewKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + dev.tim1337.lumio.skyblock.SkyBlockAddon.ID + ".diana_overview",
			InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), DianaWarpsFeature.CATEGORY));
		// beside the overview's button, at the top of the page
		overviewButton.key(overviewKey, KeyPlace.WORLD);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(ClientCommands.literal("lumio")
			.then(ClientCommands.literal("diana").executes(context -> {
				openSoon = true;
				return 1;
			}))));
		ServerParticles.listenInDetail(this::particle);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			if (active) {
				guess.chunkLoaded(chunk.getPos().x(), chunk.getPos().z());
			}
		});
		ServerSounds.listen((id, x, y, z, volume, pitch) -> {
			if (active) {
				guess.sound(id, x, y, z, pitch, System.currentTimeMillis());
			}
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(FeatureGuard.of(id()).world(context -> {
			if (active) {
				markers.draw(context);
				openParts.draw(context);
				SharedRareMobs.Marker mob = lineMob;
				if (mob != null) {
					// to the shared mob in its color, from 8 blocks on (SBO's "Rare Mob Line")
					guess.drawLineTo(context, mob.x + 0.5, mob.y, mob.z + 0.5, DianaRarity.mob(mob.mob), SharedRareMobs.LINE_FROM_BLOCKS);
				} else {
					DianaTargets.Target next = targets.byId(targetId);
					guess.drawLine(context, next, next == null ? 0 : guess.rgb(next.kind));
				}
			}
		}));
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.of(id()).letGo(this::letGo).tick(this::tick));
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(LumioApi.MOD_ID, "diana_mobs_hud"),
			mobs::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(LumioApi.MOD_ID, "diana_since_hud"),
			since::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(LumioApi.MOD_ID, "diana_loot_hud"),
			loot::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(LumioApi.MOD_ID, "diana_crown_hud"),
			crown::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(LumioApi.MOD_ID, "diana_lootshare_hud"),
			lootShare::render);
		lootShare.register();
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(LumioApi.MOD_ID, "diana_line_labels"),
			FeatureGuard.of(id()).hud((graphics, tracker) -> {
				if (active) {
					markers.drawLabels(graphics, tracker);
				}
			}));
	}

	// ------------------------------------------------------------------------------------------------------------ state

	/** The tick failed: nothing stays drawn, and the sounds and the trackers are as outside the ritual. */
	private void letGo() {
		active = false;
		lineMob = null;
		SpadeMusic.muting(false);
		ProfitActivity.diana(false);
		leave(true);
	}

	private void tick(Minecraft client) {
		followLoot();
		rareMobs.sounds().tick(client);
		boolean pressed = false;
		while (overviewKey != null && overviewKey.consumeClick()) {
			pressed = true;
		}
		if (openSoon || pressed && client.gui.screen() == null && client.player != null) {
			openSoon = false;
			openOverview();
		}
		boolean was = active;
		ritualHere = client.player != null && SkyBlock.allowed() && (Mayor.hasPerk(RITUAL_PERK) || DebugHooks.flag(RITUAL_ALWAYS))
			&& HUB.equals(SkyBlockArea.island());
		// active while all three hold: the Hub, the ritual, and a spade anywhere in the inventory (2026-11-28)
		if (++spadeTicks % SPADE_CHECK_TICKS == 0 || !ritualHere) {
			spadeCarried = ritualHere && carriesSpade(client.player);
		}
		active = ritualHere && anyOn() && spadeCarried;
		// the bugged spade music is left out only while Diana is active (SBO: the Hub and a spade), with Burrows and its switch on
		SpadeMusic.muting(active && guess.isEnabled() && guess.muteSpadeMusic());
		long now = System.currentTimeMillis();
		stats.tick(now, active, pauseMillis());
		boolean newWorld = client.level != lastLevel;
		lastLevel = client.level;
		// the ritual ended, the Hub left, or another lobby: nothing stays drawn; the targets stay (the burrows are the player's own in every lobby,
		// as SBO and SkyHanni keep theirs) until the game's 30 minutes are up, unless Diana was turned off
		if (was && (!active || newWorld)) {
			leave(anyOn());
		}
		// the rare mobs party members share: in the Hub during the ritual, a spade or not (2026-12-01)
		rareMobs.sharedTick(client, now, ritualHere, newWorld);
		// the line goes to the nearest shown target, guesses and burrows alike, as SBO and SkyHanni (2026-12-01), every tick; the warp hint
		// is for that same target (2026-12-04)
		WarpHint.Pick pick = WarpHint.Pick.NONE;
		int next = -1;
		int index = -1;
		if (active) {
			double[] feet = playerFeet();
			next = nextTarget.update(targets, shown, warps.guessLeads() ? targets.chainGuess() : -1, feet, now);
			index = nextTarget.spots(targetSpots);
			lineMob = guess.linesToShared() ? rareMobs.sharedTarget() : null;
			if (lineMob != null) {
				// a rare mob another player shared leads before every burrow while its marker shows, as SBO's "Rare Mob Line" and its warp key that
				// takes the newest rare mob before a guess (2026-12-02); its warp, as SBO's, minds only the mob's distance (2026-12-05)
				next = DianaNextTarget.SHARED_ID;
				sharedSpot[0] = lineMob.x + 0.5;
				sharedSpot[1] = lineMob.z + 0.5;
				sharedSpot[2] = lineMob.y;
				sharedSpot[3] = DianaNextTarget.SHARED_ID;
				index = targetSpots.size();
				targetSpots.add(sharedSpot);
			}
			pick = warps.way(client, targetSpots, index);
		} else {
			lineMob = null;
			nextTarget.clear();
			targetSpots.clear();
		}
		if (next != targetId || pick.looked() != targetLooked) {
			targetId = next;
			targetLooked = pick.looked();
			probe.pick(next, pick, targetSpots);
		}
		// the target's label goes first and always keeps its text (LabelRoom), and the hint under it
		markers.target(lineMob != null ? -1 : nextTarget.current());
		markers.shared(lineMob == null ? null : rareMobs.sharedKey(lineMob));
		if (warps.tick(client, active, targetSpots, index, lineMob == null && (guess.trailArriving(now) || targets.nextGuessComing(now)), now, sender,
			markers)) {
			stats.acted(now);
		}
		probe.hint(warps, targets.byId(next), next, targets.byId(targets.chainGuess()), now);
		if (!active) {
			crown.away(now);
			ProfitActivity.diana(false);
			sender.clear();
			return;
		}
		int year = Mayor.year();
		stats.event(year < 0 ? "" : String.valueOf(year), now);
		// the profit panel's "This event": counted from the event's start
		profit.tracker().since(stats.counts(DianaStats.Scope.EVENT).startedAt);
		// the crown tracker reads the worn crown again when the server sent it anew; what it took in counts in this event
		crown.tick(client.player, now);
		ProfitActivity.diana(true);
		if (!profit.isEnabled()) {
			// no profit panel takes the time: it is let go, so it never comes in all at once when the panel is switched on
			stats.takeProfitMillis();
		}
		if (client.player.hurtTime > lastHurtTime) {
			// a hit from a mob: an action of the ritual
			stats.acted(now);
		}
		lastHurtTime = client.player.hurtTime;
		if (stats.changes() != savedChanges) {
			savedChanges = stats.changes();
			LumioApi.saveSoon();
		}
		if (client.getConnection() != null) {
			sender.poll(client.getConnection()::sendCommand);
		}
		guess.tick(client, now);
		if (!guess.isEnabled()) {
			targets.clearGuesses();
		}
		boolean holding = client.player != null && DianaNames.spade(ItemGains.idOf(client.player.getMainHandItem()));
		spadeHeldSince = holding ? (spadeHeldSince < 0 ? now : spadeHeldSince) : -1;
		targets.tick(playerFeet(), now, spadeHeldSince < 0 ? -1 : now - spadeHeldSince);
		markers.sync(targets, guess, playerFeet());
		if (guess.showsOpenParts()) {
			openParts.tick(client, markers.shown());
		} else {
			openParts.clear();
		}
		markers.dim(openParts);
		rareMobs.tick(client, now, sender);
		deaths.tick(client, rareMobDied);
		lootShare.tick(client, now, rareMobs.sharedMobs());
	}

	/** Leaving the ritual, the Hub or the lobby: nothing of Diana stays drawn or waiting; the targets only stay when asked. */
	private void leave(boolean keepTargets) {
		sender.clear();
		probe.clear();
		rareMobs.leave();
		deaths.clear();
		lootShare.leave();
		stats.leave();
		rareMobs.sphinx().leave();
		guess.leave();
		if (!keepTargets) {
			targets.clear();
		}
		markers.clear();
		openParts.clear();
	}

	/**
	 * The player used an item: the Ancestral Spade counts as hunting, for the idle pause and the profit tracker. Only looked at. The guess notes the use also
	 * just after a lobby change, before the area is known: its trail comes a moment later (2026-12-02: two uses right after a warp showed nothing).
	 */
	public void onUse(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack held) {
		if (!DianaNames.spade(ItemGains.idOf(held))) {
			return;
		}
		if (active) {
			stats.acted(System.currentTimeMillis());
		}
		guess.spadeUsed(player.getEyePosition(), player.getLookAngle());
	}

	/** A packet of particles from the server: during the ritual, the trail, the burrows and the arrow. Only read. */
	private void particle(net.minecraft.core.particles.ParticleOptions particle, double x, double y, double z, float spreadX, float spreadY, float spreadZ,
		float speed, int count) {
		if (!active) {
			return;
		}
		String kind = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(particle.getType()));
		long now = System.currentTimeMillis();
		DianaBurrow burrow = DianaParticles.burrow(kind, count, speed, spreadX, spreadY, spreadZ);
		if (burrow != null) {
			int[] block = DianaParticles.burrowBlock(x, y, z);
			// a burrow's pattern over a block no burrow can be on (outside the region, a head or gift on it) is something else's
			if (DianaParticles.onBurrowGround(block, guess.ground())) {
				probe.seen(block, burrow, now);
				if (guess.isEnabled()) {
					targets.seen(block, burrow, now);
				}
			}
			return;
		}
		if (DianaParticles.smoke(kind, speed, spreadX, spreadY, spreadZ)) {
			// a spade click found no burrow on that block
			targets.gone(DianaParticles.burrowBlock(x, y, z), now);
			return;
		}
		guess.particle(kind, x, y, z, spreadX, spreadY, spreadZ, speed, count, now);
	}

	/** A burrow was dug: counted in every range, and in the profit tracker's rounds. */
	void burrowDug() {
		if (!active) {
			return;
		}
		stats.burrow(System.currentTimeMillis());
		if (profit.isEnabled()) {
			profit.tracker().addEvent();
		}
	}

	/**
	 * A burrow's treasure gave coins ("Wow! You dug out 10,000 coins!"): they go into the Diana profit tracker, the loot panel's Coins row. Only this
	 * line counts (the user's decision, 2026-12-01): no guess from the purse, whose rises also come from mob kills, menus and trades.
	 */
	void treasureCoins(long coins) {
		if (!active) {
			return;
		}
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(dev.tim1337.lumio.skyblock.SkyBlockDebug.DIANA, "Diana treasure coins " + coins);
		}
		if (profit.isEnabled()) {
			profit.tracker().addCoins(coins);
		}
	}

	/** A mob came out of one of the player's burrows. */
	void mobDug(DianaMob mob) {
		if (active) {
			stats.mob(mob, System.currentTimeMillis());
		}
	}

	/** @return the open targets: guesses and burrows seen */
	DianaTargets targets() {
		return targets;
	}

	private boolean markerShows(DianaTargets.Target target) {
		return guess.shows(target);
	}

	/** @return the current target of the line and the warp hint, with the targets it is chosen from */
	DianaNextTarget nextTarget() {
		return nextTarget;
	}

	/** The player clicked a block (either button): with a spade during the ritual, a dig line that follows means this block. Only looked at. */
	public void onBlockClick(net.minecraft.world.item.ItemStack held, net.minecraft.core.BlockPos pos) {
		if (active && DianaNames.spade(ItemGains.idOf(held))) {
			int[] block = {pos.getX(), pos.getY(), pos.getZ()};
			long now = System.currentTimeMillis();
			targets.clicked(block, now);
			guess.blockClicked(block, now);
		}
	}

	/**
	 * A right-click on a block with the spade (2026-12-01): the game uses the spade then too and draws its trail, as SBO takes it, so it is a spade use
	 * as well as a click on that block (a click that goes on as a use of the item is the same use: the reader takes a second one within 300 ms as one).
	 */
	public void onBlockUse(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack held, net.minecraft.core.BlockPos pos) {
		onBlockClick(held, pos);
		onUse(player, held);
	}

	/** @return the debug tools' probe of the guesses and digs */
	DianaProbe probe() {
		return probe;
	}

	/** @return the player's feet, or the origin outside a world */
	static double[] playerFeet() {
		net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? new double[3] : new double[] {player.getX(), player.getY(), player.getZ()};
	}

	// ------------------------------------------------------------------------------------------------------------ chat

	/** A server message: the player's own rare drops and loot shares. */
	public void onServerMessage(Component message) {
		if (!active) {
			return;
		}
		rareMobs.sphinx().onServerMessage(message, System.currentTimeMillis());
		String plain = dev.tim1337.lumio.api.experimental.util.TextColors.noColors(message.getString());
		DianaChat.Line line = DianaChat.read(plain);
		if (line != null) {
			long now = System.currentTimeMillis();
			if (DebugHooks.ACTIVE && line.kind() != DianaChat.Kind.DEFENDERS && line.kind() != DianaChat.Kind.COINS) {
				probe.dug(line.kind().name().toLowerCase(java.util.Locale.ROOT), line.mob() == null ? null : line.mob().name(), playerFeet(), now);
			}
			switch (line.kind()) {
				case BURROW, CHAIN_DONE -> {
					// the marker the player last clicked with the spade goes in this tick
					probe.dugBurrow(targets.line(line.kind(), playerFeet(), now), false);
					// its place in the chain: the next guess is the step after it (a treasure that ends the chain needs one dig)
					int[] step = DianaChat.chainStep(plain);
					if (step != null) {
						targets.chainDug(step[0], step[1], now);
					}
					burrowDug();
					guess.dug(now, line.kind() == DianaChat.Kind.CHAIN_DONE);
				}
				case MOB -> {
					// the mob burrow stays until its mob is beaten and it is dug again
					probe.dugBurrow(targets.line(line.kind(), playerFeet(), now), true);
					// the mobs since the last of its kind, read before this one sets the counter back
					long mobsSince = stats.counts(DianaStats.Scope.LIFETIME).mobsSince(line.mob());
					mobDug(line.mob());
					long inRow = stats.streak(line.mob());
					if (line.mob().rare() && mobsSince >= 0 && rareDrops.statsMessage()) {
						dev.tim1337.lumio.skyblock.chat.AfterBlock.line(Component.literal(DianaRareDropsFeature.statsLine(line.mob().title(), mobsSince))
							.withColor(DianaRarity.mob(line.mob()) & 0xFFFFFF));
					}
					rareMobs.dugOut(line.mob(), now, inRow, mobsSince);
					backToBack(line.mob().title(), DianaRarity.mob(line.mob()), inRow, false, false);
				}
				case DIED -> targets.line(line.kind(), playerFeet(), now);
				case CLEARED -> targets.cleared();
				case TREASURE -> targets.line(line.kind(), playerFeet(), now);
				case COINS -> {
					treasureCoins(line.coins());
					targets.line(DianaChat.Kind.TREASURE, playerFeet(), now);
				}
				case DEFENDERS -> {
				}
			}
			if (line.kind() != DianaChat.Kind.TREASURE) {
				return;
			}
		}
		if (LootShareRule.sign(plain)) {
			// "LOOT SHARE You received loot for assisting …!": a rare mob dying now and the drop lines right after it are loot shares
			stats.lootShareLine(System.currentTimeMillis());
			rareMobs.lootShare(LootShareRule.assisted(plain));
			return;
		}
		DropMessage drop = DropMessage.parse(message.getString());
		if (drop != null) {
			DianaDrop diana = DianaDrop.of(drop.name());
			if (diana != null) {
				// the player's own or a loot share, counted as that one kind; its streak is that kind's
				boolean lootShare = stats.dropLine(diana, drop.magicFind(), System.currentTimeMillis());
				long inRow = stats.streak(diana, lootShare);
				if (diana.rare()) {
					rareDrop(diana, drop.name(), RareDropToast.valueOf(drop, message), drop.magicFind(), lootShare, inRow);
				}
				backToBack(diana.title(), DianaRarity.drop(diana), inRow, lootShare, told(diana));
			}
			return;
		}
		DropMessage.LootShare share = DropMessage.lootShare(message.getString());
		if (share != null && share.named()) {
			DianaDrop diana = DianaDrop.of(share.name());
			if (diana != null) {
				stats.drop(diana, true, -1, System.currentTimeMillis());
				long inRow = stats.streak(diana, true);
				if (diana.rare()) {
					rareDrop(diana, share.name(), 0, -1, true, inRow);
				}
				backToBack(diana.title(), DianaRarity.drop(diana), inRow, true, told(diana));
			}
		}
	}

	/** @return whether a rare drop went to the party as its own message ("Tell the party" of Chat messages): then its streak sends no second one */
	private boolean told(DianaDrop drop) {
		return rareDrops.tells(drop, dev.tim1337.lumio.skyblock.data.PartyList.INSTANCE.withOthers());
	}

	/** A rare drop of the player's, counted already: its alert (Rare mobs), and its messages (Chat messages), each where the player switched that on. */
	private void rareDrop(DianaDrop drop, String item, double value, int magicFind, boolean lootShare, long inRow) {
		DianaCounts event = stats.counts(DianaStats.Scope.EVENT);
		OwnDropText.Facts facts = new OwnDropText.Facts(drop.title(), drop.mob() == null ? "" : drop.mob().title(), stats.lastDropSince(), magicFind,
			BackToBack.titleWord(inRow, lootShare), value,
			event.drops.getOrDefault(drop, 0L) + event.lootShares.getOrDefault(drop, 0L), drop.mob() == null ? 0L : event.mobs.getOrDefault(drop.mob(), 0L),
			lootShare);
		rareMobs.dropAlert(drop, item, value, magicFind, lootShare, stats.lastDropSince(), inRow, rareDrops.titleText(drop, facts));
		rareDrops.tell(drop, facts, RareDropLine.sinceLast(stats.counts(DianaStats.Scope.LIFETIME), drop, lootShare), inRow, sender);
	}

	/**
	 * A rare mob or drop that came again in a row ("Back to back" of Chat messages): one local chat line in its rarity color, after the game's line it came
	 * with ("b2b Chimera! (2 in a row)"), only added, nothing sent; and one party message per step of the player's own streak, off at first, only in a
	 * party, through the send queue.
	 */
	private void backToBack(String name, int rgb, long inRow, boolean lootShare, boolean told) {
		if (inRow < BackToBack.LEAST) {
			return;
		}
		if (rareDrops.backToBackChat()) {
			dev.tim1337.lumio.skyblock.chat.AfterBlock.line(Component.literal(BackToBack.chatLine(name, inRow, lootShare)).withColor(rgb & 0xFFFFFF));
		}
		if (!told && !lootShare && rareDrops.backToBackParty() && dev.tim1337.lumio.skyblock.data.PartyList.INSTANCE.withOthers()) {
			sender.send("pc " + BackToBack.partyLine(name, inRow));
		}
	}

	/** @return whether Diana shows the title for this drop itself, so the drop alerts leave out theirs */
	public boolean titlesItself(String item) {
		DianaDrop drop = DianaDrop.of(item);
		return active && rareMobs.showsDropTitles() && drop != null && drop.rare();
	}

	/** @return whether this drop's alert is Diana's, so the drop alerts' pop-up for it stays silent: one sound per drop */
	public boolean soundsItself(String item) {
		DianaDrop drop = DianaDrop.of(item);
		return active && drop != null && rareMobs.soundsDrop(drop);
	}

	/** A party member's line: a rare mob shared with its place becomes a marker until it died, its spot is empty, or 30 s passed. */
	public void onPlayerLine(Component message) {
		// read in the Hub during the ritual, also without a spade in the inventory (2026-12-01): the marker is the place a party member posted
		if (ritualHere) {
			rareMobs.onPlayerLine(message);
			String line = dev.tim1337.lumio.api.experimental.util.TextColors.noColors(message.getString()).strip();
			if (dev.tim1337.lumio.skyblock.data.ChatGuard.fromParty(line)) {
				lootShare.onPartyLine(line, System.currentTimeMillis());
			}
		}
	}

	/** The player left-clicked in the world, at whatever: only looked at (a shared mob's marker he takes away). */
	public void leftClicked(Minecraft client) {
		if (ritualHere) {
			rareMobs.clicked(client);
		}
	}

	/**
	 * The player clicked "+ Waypoint" on a chat line (any channel, public chat too): in the Hub during the ritual, a line that names a rare mob
	 * becomes that mob's marker, as a party member's share does by itself.
	 *
	 * @return whether the marker shows it (Lumio then makes no waypoint of its own)
	 */
	public boolean pickedFromChat(String sender, String message, int x, int y, int z) {
		return ritualHere && rareMobs.picked(sender, message, x, y, z);
	}

	/**
	 * The Diana answer of the party commands to a word a party member said after the prefix in party chat; the Party commands module decides
	 * whether it is switched on.
	 *
	 * @param argument what was said after the word: "!since" needs one
	 * @return the one line of party chat, without the command; null when Diana does not answer it
	 */
	public String answer(String word, String argument, java.util.function.Predicate<DianaCommand> switchedOn) {
		DianaCommand command = DianaCommand.of(word);
		if (command == null || !switchedOn.test(command)) {
			return null;
		}
		if (command == DianaCommand.SINCE) {
			SinceAnswer asked = SinceAnswer.of(argument);
			return asked == null ? null : asked.answer(stats.counts(SinceAnswer.RANGE));
		}
		return command.answer(stats.counts(mobs.scope()), profitShown());
	}

	private DianaCommand.Profit profitShown() {
		if (!profit.isEnabled()) {
			return null;
		}
		ProfitTracker.Bucket bucket = profit.tracker().bucket(switch (mobs.scope()) {
			case EVENT -> ProfitTracker.Range.SINCE_START;
			case SESSION -> ProfitTracker.Range.SESSION;
			case LIFETIME -> ProfitTracker.Range.LIFETIME;
		});
		double perHour = bucket.perHour(profit.priceMode());
		return new DianaCommand.Profit(ProfitTracker.coins(bucket.total(profit.priceMode())), perHour > 0 ? ProfitTracker.coins(perHour) : "");
	}

	// ------------------------------------------------------------------------------------------------------------ past events

	/** "Past events › Show": the events kept, the newest first, as lines in chat. */
	private void listPastEvents() {
		List<DianaCounts> list = new ArrayList<>();
		DianaCounts now = stats.counts(DianaStats.Scope.EVENT);
		if (!now.empty()) {
			list.add(now);
		}
		list.addAll(stats.past());
		if (list.isEmpty()) {
			LumioChat.info(Component.literal("Diana: no events counted yet"));
			return;
		}
		LumioChat.info(Component.literal("Diana events, the newest first:"));
		for (DianaCounts event : list) {
			LumioChat.info(Component.literal(eventLine(event, event == now)));
		}
	}

	/** @return "Year 527 (now) · 1,284 burrows · 1,040 mobs · 6 Inquisitors · 2 Chimeras · 3:01 h" */
	static String eventLine(DianaCounts event, boolean current) {
		return (event.key.isEmpty() ? "An event" : "Year " + event.key) + (current ? " (now)" : "") + " · " + DianaCommand.counted(event.burrows, "burrow", "burrows")
			+ " · " + DianaCommand.counted(event.mobs(), "mob", "mobs") + " · " + DianaCommand.counted(event.count(DianaMob.MINOS_INQUISITOR), DianaMob.MINOS_INQUISITOR)
			+ " · " + DianaCommand.counted(event.count(DianaDrop.CHIMERA), "Chimera", "Chimeras") + " · " + DianaCommand.hours(event.activeMillis);
	}
}
