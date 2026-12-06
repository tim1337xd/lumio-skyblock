package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.draw.WorldLabel;
import dev.tim1337.lumio.api.experimental.util.ServerTicks;
import dev.tim1337.lumio.api.experimental.util.Sight;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.data.SkullTextures;
import dev.tim1337.lumio.skyblock.hud.PlainFit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The blood camp helper. Between the Watcher's first line and his last, the skull stands near him are followed by the positions the server sends
 * ({@link BloodCamp}) on every server tick, as its tick ping comes, so each move counts on the tick it came on; each one he throws (resting by
 * him, then flying away from him, whatever its texture) shows where it lands (a box, a line from the skull if wanted) and when (tenths of a second
 * over its landing, green, yellow, red), from its first move until its mob is there, for every such skull the client has, hidden by terrain like
 * any block marker (rule of 2026-11-30, as the legit Odin; no sight check on the skull). The countdown shows only where the player sees the spot.
 * Each mob has its own clock, started on the server tick its skull first moves. Apart from that the panel counts down to the Watcher's move: an
 * estimate per floor, learned from the player's own runs ({@link WatcherTimes}), named as one ("Watcher moves in ~"). The "Kill mobs" title, if
 * wanted, comes from the first mob's own countdown, never from that estimate. Hints only; the stands waiting by the walls and the player's own
 * Soulweaver skulls get nothing.
 */
public class DungeonBloodCampFeature extends AddonPanel {
	private static final String WATCHER_LINE = "[BOSS] The Watcher: ";
	/** The skull's box stands this far above its stand's place, where the head is. */
	private static final double BODY_LIFT = 1.5;
	/**
	 * A mob's feet appear this far above the end of its skull's way (1.71 to 1.83 blocks for all 13 throws of the run of 2026-11-30 22:49): the
	 * landing box stands on them.
	 */
	private static final double SPAWN_FEET_LIFT = 1.8;
	private static final long NANOS_PER_MILLI = 1_000_000L;
	/** The countdown stands this far above the landing box, in blocks. */
	private static final double LABEL_ABOVE_BOX = 0.5;
	/** Countdowns of markers that are gone are let go once this many have piled up. */
	private static final int MOST_STALE_COUNTDOWNS = 16;
	private static final long KILL_WARNING_TICKS = 100;
	/** The "Kill mobs" title shows once the first mob's own countdown is this short. */
	private static final long KILL_TITLE_MILLIS = 1500;
	private static final int COUNTDOWN_ORANGE = 0xFFFF9F0A;
	private static final long SAMPLE_TICKS = 240;
	private static final float REFERENCE_LINES = 1080f;
	private static final int WIDTH = 150;
	private static final int PAD = PanelKit.PAD;
	private static final int TICKS_PER_SECOND = 20;
	private static final int TITLE_FADE_IN_TICKS = 3;
	private static final int TITLE_STAY_TICKS = 30;
	private static final int TITLE_FADE_OUT_TICKS = 10;
	private static final int MOST_LOGGED = 64;
	/** The widest countdown measured for the width of a Plain panel (2026-11-29), so the width does not change as it counts down. */
	private static final String WIDEST_VALUE = "~00.00 s";
	/** What the row needs, for the width of a Plain panel. */
	private final PlainFit fit = new PlainFit();

	private final ColorChoice landingColor = add(make().color("landing_color", Component.literal("Landing color"), SystemColors.RED_RGB), "General");
	private final ColorChoice flyingColor = add(make().color("flying_color", Component.literal("Mob color"), SystemColors.GREEN_RGB), "General");
	private final Slider boxSize = add(make().slider("box_size", Component.literal("Box size"), 0.8f, 0.3f, 1f, 1), "General");
	private final Toggle showCountdown = add(make().toggle("show_countdown", Component.literal("Countdown"), true), "General");
	private final Toggle line = add(make().toggle("line", Component.literal("Line to the landing spot"), true), "General");
	private final Toggle pingAhead = add(make().toggle("ping_ahead", Component.literal("Mob box ahead by your ping"), true), "General",
		"Where the server has the mob now");
	private final Toggle killTitle = add(make().toggle("kill_title", Component.literal("\"Kill mobs\" title"), true), "Watcher",
		"When the first mob is about to spawn");
	private final Slider spawnTick = add(make().slider("spawn_tick", Component.literal("Spawn tick"), BloodCamp.SPAWN_TICK, BloodCamp.LEAST_SPAWN_TICK,
		BloodCamp.MOST_SPAWN_TICK, 0), "Advanced", "Ticks from first move to landing");
	/** A new key: the old one kept everyone's 40 ms default, which made every countdown end late; a value the player set moves over (keepOwnOffset). */
	private final Slider offsetMillis = add(make().slider(OFFSET_KEY, Component.literal("Timer offset"),
		BloodCamp.Settings.DEFAULT.offsetMillis(), -100f, 100f, 0).unit(" ms"), "Advanced");
	static final String OFFSET_KEY = "timer_offset_millis";
	/** The key of before, whose default of 40 ms made every countdown end late. */
	static final String OLD_OFFSET_KEY = "offset_millis";
	static final int OLD_DEFAULT_OFFSET_MILLIS = 40;
	private final Toggle pingOffset = add(make().toggle("ping_offset", Component.literal("Ping offset"), false), "Advanced",
		"Shifts the countdown by your ping");

	private final BloodCamp camp = new BloodCamp();
	private final WatcherTimes watcherTimes = new WatcherTimes();
	private final IntOpenHashSet seenMobs = new IntOpenHashSet();
	/** Each head's texture hash by entity id, and the head it was worked out from: a stand can get another head for a later mob. */
	private final Int2ObjectOpenHashMap<String> hashes = new Int2ObjectOpenHashMap<>();
	private final Int2ObjectOpenHashMap<ItemStack> heads = new Int2ObjectOpenHashMap<>();
	private int watcherId = -1;
	private boolean titleShown;
	private BloodCamp.Settings settings = BloodCamp.Settings.DEFAULT;
	private List<BloodCamp.Landing> landings = List.of();
	private final float[] place = new float[WorldLabel.PLACE_VALUES];
	private Vec3 camera = Vec3.ZERO;
	private float pixelAngle;
	private double pingTicks;
	private final SubmitNodeCollector.CustomGeometryRenderer drawCamp = this::drawLandings;
	/** Drawn like any block marker, hidden by terrain (rule of 2026-11-30, as the legit Odin draws it). */
	private static final RenderType DEPTH_TESTED = RenderTypes.debugQuads();
	/**
	 * The landings whose box the player sees part of this tick (the corpses' sight check on the box): the countdown is screen text, so it is left
	 * out where terrain hides the spot; the box itself is drawn always, hidden by terrain.
	 */
	private final IntOpenHashSet labelInSight = new IntOpenHashSet();
	/** The countdown shown per stand, frame by frame, and the flight it belongs to. */
	private final Int2ObjectOpenHashMap<ShownCountdown> shownCountdowns = new Int2ObjectOpenHashMap<>();
	private final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap shownFlights = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
	/** When the last server tick came ({@link System#nanoTime()}): the countdown runs on between ticks. */
	private long lastServerTickNanos;
	/** For the debug view only: per stand, the frames since the last look, those with its box drawn and those with its countdown. */
	private final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap boxFrames = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
	private final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap labelFrames = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
	private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<String> labelShown = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
	private int frames;
	/** For the debug view only: the flights that ended since its last look. */
	private final List<BloodCamp.Ending> endedForView = new java.util.ArrayList<>();
	private static final int MOST_ENDED_FOR_VIEW = 32;

	public DungeonBloodCampFeature() {
		super("dungeon_blood_camp", "Blood camp", "Where and when the Watcher's mobs land.", false,
			Anchor.CENTER, false, 0f, 90f);
		defaultPlaceOn(Screen.MEDIUM, Anchor.CENTER, false, 0f, 134f);
		defaultPlaceOn(Screen.SMALL, Anchor.CENTER, false, -34f, 60f, 0.8f);
		iconRgb(SystemColors.RED_RGB);
		iconName("timer");
		summary("Where the mobs land");
		lookIn("Look");
		offerNoBackground();
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void serverLine(String text) {
				long now = ServerTicks.count();
				if (text.startsWith(WATCHER_LINE)) {
					camp.opened(now);
				}
				if (DungeonParse.WATCHER_MOVES.matcher(text).matches()) {
					if (camp.openedAt() >= 0 && !camp.laterWaves()) {
						watcherTimes.measured(Dungeon.floor(), (now - camp.openedAt()) / (double) TICKS_PER_SECOND);
						dev.tim1337.lumio.api.LumioApi.saveSoon();
					}
					camp.wavesStarted();
				} else if (DungeonParse.WATCHER_ENOUGH.matcher(text).matches() || DungeonParse.WATCHER_DONE.matcher(text).matches()) {
					camp.ended();
					landings = List.of();
				}
			}

			@Override
			public void left() {
				resetRun();
			}
		});
	}

	private void resetRun() {
		camp.reset();
		landings = List.of();
		shownCountdowns.clear();
		shownFlights.clear();
		endedForView.clear();
		mobsLookedAt.clear();
		hashes.clear();
		heads.clear();
		logged.clear();
		nothingSince = -1;
		watcherId = -1;
		titleShown = false;
	}

	/**
	 * The client tick: the player's settings, which countdowns the player sees, and the "Kill mobs" title. The skulls themselves are followed on
	 * the server's ticks ({@link #serverTick}).
	 */
	public void tick(Minecraft client) {
		if (!isEnabled() || !Dungeon.in() || client.level == null || client.player == null) {
			landings = List.of();
			return;
		}
		PlayerInfo own = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
		int ping = own == null ? 0 : Math.max(0, own.getLatency());
		settings = new BloodCamp.Settings(Math.round(spawnTick.get()), Math.round(offsetMillis.get()), pingOffset.get() ? ping : 0);
		pingTicks = ping / (double) BloodCamp.MILLIS_PER_TICK;
		if (!camp.active() || Dungeon.inBoss()) {
			landings = List.of();
			return;
		}
		labelInSight.clear();
		float half = boxSize.get() / 2f;
		for (BloodCamp.Landing each : landings) {
			// the countdown is screen text: only where any part of the landing box is in sight (the corpses' check, 12 points)
			double feet = each.y() + SPAWN_FEET_LIFT;
			if (Sight.partlyVisible(client, new AABB(each.x() - half, feet, each.z() - half, each.x() + half, feet + 2 * half, each.z() + half))) {
				labelInSight.add(each.id());
			}
		}
		warnToKill(client);
	}

	/**
	 * Follows the blood mobs on every server tick, as its tick ping comes (after every packet the server sent before it), only while the Watcher
	 * sends them and not in the boss room: a skull's move and a mob's arrival count on the tick they came on, not on the next client tick.
	 */
	public void serverTick() {
		Minecraft client = Minecraft.getInstance();
		lastServerTickNanos = System.nanoTime();
		if (!isEnabled() || !Dungeon.in() || client.level == null || client.player == null || !camp.active() || Dungeon.inBoss()) {
			return;
		}
		long now = ServerTicks.count();
		Entity watcher = watcher(client);
		if (watcher == null) {
			landings = List.of();
			noteNothing(now, false, 0, 0);
			return;
		}
		Vec3 watcherAt = ServerPlace.of(watcher);
		camp.watcherAt(watcherAt.x, watcherAt.z);
		seenMobs.clear();
		int stands = 0;
		int skulls = 0;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand stand)) {
				if (entity instanceof LivingEntity living && freshMob(client, living, watcher) && firstLook(living)) {
					// a mob that just appeared: the one a skull brought; its marker goes, and the debug probe gets its spawn time and place
					Vec3 at = ServerPlace.of(living);
					camp.mobAppeared(at.x, at.y, at.z, now);
				}
				continue;
			}
			if (stand.distanceToSqr(watcher) > BloodMobs.NEAR_WATCHER_BLOCKS * BloodMobs.NEAR_WATCHER_BLOCKS) {
				continue;
			}
			stands++;
			String hash = hashOf(stand);
			if (hash.isEmpty() || BloodMobs.watcher(hash) || BloodMobs.playersOwn(hash)) {
				continue;
			}
			skulls++;
			if (!stand.isAlive()) {
				camp.died(stand.getId(), now);
				continue;
			}
			// the server's own place of the stand, not the place the client smooths it to
			Vec3 server = ServerPlace.of(stand);
			camp.seen(stand.getId(), server.x, server.y, server.z, now, hash);
			seenMobs.add(stand.getId());
			if (DebugHooks.ACTIVE && Math.hypot(server.x - watcherAt.x, server.z - watcherAt.z) > BloodCamp.THROWN_FROM_BLOCKS
				&& logged.size() < MOST_LOGGED && logged.add(hash)) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Blood camp: a skull stand waits away from the Watcher: {} at {} {} {}", hash, Math.round(server.x),
					Math.round(server.y), Math.round(server.z));
			}
		}
		camp.keepOnly(seenMobs, now);
		camp.settle(now, settings);
		noteNothing(now, true, stands, skulls);
		landings = camp.landings(now, settings);
		List<BloodCamp.Ending> endings = camp.drainEndings();
		if (DebugHooks.ACTIVE) {
			for (BloodCamp.Ending ending : endings) {
				if (endedForView.size() < MOST_ENDED_FOR_VIEW) {
					endedForView.add(ending);
				}
			}
		}
		logReports(now);
	}

	/** A mob is fresh for this many client ticks after it appeared. */
	private static final int FRESH_TICKS = 2;

	/** @return whether a living entity (no stand) just appeared near the Watcher: a mob, never a real player (their profile is version 4) */
	private static boolean freshMob(Minecraft client, LivingEntity living, Entity watcher) {
		return living.tickCount <= FRESH_TICKS && living != watcher && living != client.player
			&& !(living instanceof net.minecraft.world.entity.player.Player player && player.getUUID().version() == 4)
			&& living.distanceToSqr(watcher) <= BloodMobs.NEAR_WATCHER_BLOCKS * BloodMobs.NEAR_WATCHER_BLOCKS;
	}

	/** The mobs already matched to a skull: a fresh mob is looked at on a few server ticks, and counts once. */
	private final IntOpenHashSet mobsLookedAt = new IntOpenHashSet();
	private static final int MOST_MOBS_LOOKED_AT = 256;

	/** @return whether this is the first look at a fresh mob */
	private boolean firstLook(LivingEntity living) {
		if (mobsLookedAt.size() >= MOST_MOBS_LOOKED_AT) {
			mobsLookedAt.clear();
		}
		return mobsLookedAt.add(living.getId());
	}

	/** Skull stands that wait away from the Watcher, logged once per texture and run (Debug). */
	private final Set<String> logged = new HashSet<>();
	/** While the room is open and no mob is followed for this long, the reason goes to the debug log, and again this much later. */
	private static final long NOTHING_TICKS = 200;
	private long nothingSince = -1;

	/** Fails visibly: the room is open, the Watcher sends mobs, and nothing has been followed for a while: why, for the debug log. */
	private void noteNothing(long now, boolean watcherFound, int stands, int skulls) {
		if (watcherFound && camp.tracked() > 0) {
			nothingSince = -1;
			return;
		}
		if (nothingSince < 0) {
			nothingSince = now;
			return;
		}
		if (now - nothingSince >= NOTHING_TICKS) {
			nothingSince = now;
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Blood camp: no mob followed for {} s while the room is open: {}", NOTHING_TICKS / TICKS_PER_SECOND,
					BloodMobs.whyNothing(watcherFound, stands, skulls, camp.waiting()));
			}
		}
	}

	/**
	 * The "Kill mobs" title once per run, from the first mob's own countdown: when its spawn is a moment away. Nothing is said from an estimate
	 * made when the room opened any more.
	 */
	private void warnToKill(Minecraft client) {
		if (titleShown || !killTitle.get() || landings.isEmpty()) {
			return;
		}
		if (BloodCamp.soonest(landings) <= KILL_TITLE_MILLIS) {
			titleShown = true;
			dev.tim1337.lumio.skyblock.hud.TitleQueue.show(Component.literal("§cKill mobs"), Component.empty(), TITLE_FADE_IN_TICKS, TITLE_STAY_TICKS,
				TITLE_FADE_OUT_TICKS, true);
		}
	}

	/**
	 * With the debug probe, per flight: the stand and its texture, where and when it started and how far from the Watcher, the predicted spawn tick
	 * and point, when its marker was first on screen, where its skull ended, and when and where its mob really appeared (all in server ticks).
	 */
	private void logReports(long now) {
		List<BloodCamp.Report> reports = camp.drainReports(now);
		if (!DebugHooks.ACTIVE) {
			return;
		}
		for (BloodCamp.Report report : reports) {
			String marker = report.shownTick() < 0 ? "never on screen" : "on screen from tick " + report.shownTick() + " (" + report.markerLeadTicks()
				+ " ticks before the predicted spawn)";
			String mob = report.mobSeen() ? "mob appeared at tick " + report.mobTick() + " at " + place(report.mobX(), report.mobY(), report.mobZ()) + ": "
				+ report.spawnTicksOff() + " ticks and " + tenths(report.spawnBlocksOff()) + " blocks off the prediction"
				: "no mob seen within " + (int) BloodCamp.MOB_NEAR_BLOCKS + " blocks of its end";
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Blood camp: stand {} flight {} ({}, {} wave) thrown at tick {} from {}, {} blocks from the Watcher; "
				+ "spawn predicted at tick {} at {}; marker {}; skull {} at tick {} at {} ({} ticks and {} blocks off); {}", report.id(), report.flight(),
				report.texture(), report.firstWave() ? "first" : "later", report.startTick(), place(report.startX(), report.startY(), report.startZ()),
				tenths(report.startAcross()), report.predictedTick(), place(report.predictedX(), report.predictedY(), report.predictedZ()), marker,
				report.how(), report.endTick(), place(report.endX(), report.endY(), report.endZ()), report.ticksOff(), tenths(report.blocksOff()), mob);
		}
	}

	/**
	 * @return the markers now, one line each, for a debug tool's view (which notes each change, once per client tick): per
	 *         marker where and on which server tick it lands, in how many frames since the last look its box was drawn and its countdown shown (and
	 *         as what), and why not; then each flight that ended since the last look, with why. The frame counts are reset by this call.
	 */
	public List<String> debugLines() {
		List<BloodCamp.Landing> now = landings;
		List<String> lines = new java.util.ArrayList<>(now.size() + endedForView.size());
		for (BloodCamp.Landing each : now) {
			int box = boxFrames.get(each.id());
			int label = labelFrames.get(each.id());
			String why = box < frames ? "; box missed " + (frames - box) + " frames (nothing drawn: the world was not drawn)" : "";
			if (label < frames) {
				why += "; countdown missed " + (frames - label) + " frames (" + (!showCountdown.get() ? "countdown off" : labelInSight.contains(each.id())
					? "spot behind the camera" : "spot not in sight") + ")";
			}
			lines.add("stand " + each.id() + " flight " + each.flight() + ": lands at " + place(each.x(), each.y(), each.z()) + " on server tick "
				+ tenths(each.spawnTick()) + " (" + each.millisLeft() + " ms); skull at " + place(each.nowX(), each.nowY(), each.nowZ()) + "; box in " + box
				+ " of " + frames + " frames, countdown in " + label + " (" + labelShown.getOrDefault(each.id(), "-") + ")" + why);
		}
		for (BloodCamp.Ending ending : endedForView) {
			lines.add("stand " + ending.id() + " flight " + ending.flight() + " ended on server tick " + ending.tick() + ": " + ending.how());
		}
		endedForView.clear();
		boxFrames.clear();
		labelFrames.clear();
		frames = 0;
		return lines;
	}

	private static String place(double x, double y, double z) {
		return tenths(x) + " " + tenths(y) + " " + tenths(z);
	}

	private static String tenths(double value) {
		return String.format(java.util.Locale.ROOT, "%.1f", value);
	}

	/** @return server ticks until the Watcher should start sending his mobs, 0 once it is time, -1 when not counting */
	private long watcherMovesIn(long now) {
		if (camp.openedAt() < 0 || camp.laterWaves() || !camp.active()) {
			return -1;
		}
		long due = camp.openedAt() + Math.round(watcherTimes.seconds(Dungeon.floor()) * TICKS_PER_SECOND);
		return Math.max(0, due - now);
	}

	/**
	 * @return the Watcher: the mob wearing one of his own heads (a zombie, as Odin also finds him), found again only when it is gone; a
	 *         stand wearing his head only when no mob does
	 */
	private Entity watcher(Minecraft client) {
		Entity known = watcherId < 0 ? null : client.level.getEntity(watcherId);
		if (known != null && known.isAlive()) {
			return known;
		}
		watcherId = -1;
		Entity stand = null;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof LivingEntity living && BloodMobs.watcher(hashOf(living))) {
				if (!(entity instanceof ArmorStand)) {
					return foundWatcher(entity);
				}
				stand = stand == null ? entity : stand;
			}
		}
		return stand == null ? null : foundWatcher(stand);
	}

	private Entity foundWatcher(Entity entity) {
		watcherId = entity.getId();
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Blood camp: the Watcher is entity {} ({}) at {}", entity.getId(), entity.getClass().getSimpleName(),
				place(entity.getX(), entity.getY(), entity.getZ()));
		}
		return entity;
	}

	/** @return the texture hash of an entity's head, worked out again only when the server gives it another head (a stand is used for more mobs) */
	private String hashOf(LivingEntity entity) {
		ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);
		if (heads.get(entity.getId()) == head) {
			return hashes.getOrDefault(entity.getId(), "");
		}
		String hash = head.is(Items.PLAYER_HEAD) ? SkullTextures.of(head) : "";
		heads.put(entity.getId(), head);
		hashes.put(entity.getId(), hash);
		return hash;
	}

	/**
	 * Draws where the blood mobs land, where their skulls are, and a line between, for every throw the client has until its mob is there,
	 * depth-tested like any block marker: terrain hides it, it is never drawn through walls (rule of 2026-11-30, as the legit Odin draws it).
	 */
	public void draw(LevelRenderContext context) {
		if (landings.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		long now = ServerTicks.count();
		for (BloodCamp.Landing each : landings) {
			camp.shown(each.id(), now);
			if (DebugHooks.ACTIVE) {
				boxFrames.addTo(each.id(), 1);
			}
		}
		camera = client.gameRenderer.mainCamera().position();
		pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / REFERENCE_LINES;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), DEPTH_TESTED, drawCamp);
	}

	private void drawLandings(PoseStack.Pose pose, VertexConsumer consumer) {
		Vec3 cam = camera;
		float half = boxSize.get() / 2f;
		int landing = landingColor.get() & 0xFFFFFF;
		int flying = flyingColor.get() & 0xFFFFFF;
		double ahead = pingAhead.get() ? pingTicks : 0;
		for (BloodCamp.Landing each : landings) {
			// the landing box stands on the mob's feet as it appears; the skull's box where its head is
			float lx = (float) (each.x() - cam.x);
			float ly = (float) (each.y() + SPAWN_FEET_LIFT + half - cam.y);
			float lz = (float) (each.z() - cam.z);
			float nx = (float) (each.nowX() + each.stepX() * ahead - cam.x);
			float ny = (float) (each.nowY() + each.stepY() * ahead + BODY_LIFT - cam.y);
			float nz = (float) (each.nowZ() + each.stepZ() * ahead - cam.z);
			WaypointLook.boxAt(pose, consumer, lx - half, ly - half, lz - half, lx + half, ly + half, lz + half, landing, 0.3f);
			WaypointLook.outlineAt(pose, consumer, lx - half, ly - half, lz - half, lx + half, ly + half, lz + half, landing, 0.9f, pixelAngle, 2f);
			WaypointLook.outlineAt(pose, consumer, nx - half, ny - half, nz - half, nx + half, ny + half, nz + half, flying, 0.9f, pixelAngle, 2f);
			if (line.get()) {
				WaypointLook.line(pose, consumer, nx, ny, nz, lx, ly, lz, flying, 0.7f, pixelAngle, 1.5f);
			}
		}
	}

	/**
	 * The time until each mob lands, in tenths of a second, over its landing box, only where the player sees the box. It runs on between the
	 * server's ticks, never backwards, and a corrected prediction is met smoothly ({@link ShownCountdown}).
	 */
	public void drawLabels(GuiGraphicsExtractor graphics, DeltaTracker tracker) {
		if (DebugHooks.ACTIVE) {
			frames++;
		}
		if (landings.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		long nowNanos = System.nanoTime();
		long tick = ServerTicks.count();
		long sinceTick = (nowNanos - lastServerTickNanos) / NANOS_PER_MILLI;
		float half = boxSize.get() / 2f;
		for (BloodCamp.Landing each : landings) {
			ShownCountdown countdown = shownCountdowns.get(each.id());
			if (countdown == null) {
				countdown = new ShownCountdown();
				shownCountdowns.put(each.id(), countdown);
			}
			if (shownFlights.put(each.id(), each.flight()) != each.flight()) {
				countdown.reset();
			}
			// every frame, also while it is not drawn, so it is right when it shows again
			long millis = Math.max(0, countdown.next(BloodCamp.millisLeft(each.spawnTick(), tick, sinceTick, settings), nowNanos));
			if (!showCountdown.get() || !labelInSight.contains(each.id())
				|| WorldLabel.place(client, each.x(), each.y() + SPAWN_FEET_LIFT + 2 * half + LABEL_ABOVE_BOX, each.z(), place) < WorldLabel.NEAR) {
				continue;
			}
			String text = BloodCamp.countdownText(millis);
			graphics.centeredText(client.font, text, Math.round(place[WorldLabel.X]), Math.round(place[WorldLabel.Y]) - 4, countdownColor(millis));
			if (DebugHooks.ACTIVE) {
				labelFrames.addTo(each.id(), 1);
				labelShown.put(each.id(), text);
			}
		}
		if (shownCountdowns.size() > landings.size() + MOST_STALE_COUNTDOWNS) {
			forgetGoneCountdowns();
		}
	}

	/** Lets go of the countdowns of markers that are gone. */
	private void forgetGoneCountdowns() {
		IntOpenHashSet there = new IntOpenHashSet();
		for (BloodCamp.Landing each : landings) {
			there.add(each.id());
		}
		shownCountdowns.keySet().retainAll(there);
		shownFlights.keySet().retainAll(there);
		labelShown.keySet().retainAll(there);
	}

	/** @return a countdown's color: green with time left, orange when soon, red at the spawn */
	private static int countdownColor(long millis) {
		return switch (BloodCamp.urgency(millis)) {
			case CALM -> SystemColors.GREEN;
			case SOON -> COUNTDOWN_ORANGE;
			case NOW -> SystemColors.RED;
		};
	}

	/**
	 * The panel shows the estimated time until the Watcher moves, and only that: once it is over the panel is gone. The mobs' own countdowns are
	 * over their boxes; nothing about killing them is said from this estimate.
	 */
	private boolean shownNow() {
		return isEnabled() && Dungeon.in() && camp.active() && !Dungeon.inBoss() && watcherMovesIn(ServerTicks.count()) > 0;
	}

	@Override
	public boolean shown(Minecraft client) {
		return shownNow() || simulated();
	}

	@Override
	public boolean inEditorWhenHidden() {
		return true;
	}

	@Override
	public int panelWidth() {
		return fit.width(WIDTH, !hasBackground());
	}

	@Override
	public int panelHeight() {
		return 2 * PAD + 12;
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		int width = panelWidth();
		drawGlass(ui, width, panelHeight(), PanelKit.RADIUS);
		long moves = shownNow() ? watcherMovesIn(ServerTicks.count()) : SAMPLE_TICKS;
		// an estimate (per floor, learned from the player's runs), named as one so it is not taken for the mobs' timing
		String label = "Watcher moves in";
		String value = "~" + DungeonTime.seconds(Math.max(0, moves));
		int color = moves < KILL_WARNING_TICKS ? SystemColors.RED : SystemColors.YELLOW;
		ui.textAtScaled(label, PAD, PAD + 2, TextScale.BODY, HudTheme.secondary());
		TabularText.drawRight(ui, value, width - PAD, PAD + 2, TextScale.BODY, true, color);
		fit.begin();
		float nameRight = PAD + ui.widthScaled(label, TextScale.BODY);
		fit.row(nameRight, TabularText.width(ui, value, TextScale.BODY, true));
		fit.row(nameRight, TabularText.width(ui, WIDEST_VALUE, TextScale.BODY, true));
		fit.end();
	}

	@Override
	public JsonObject save() {
		JsonObject json = super.save();
		JsonObject times = new JsonObject();
		for (Map.Entry<DungeonFloor, List<Double>> floor : watcherTimes.runs().entrySet()) {
			JsonArray seconds = new JsonArray();
			floor.getValue().forEach(seconds::add);
			times.add(floor.getKey().name(), seconds);
		}
		json.add("watcher_times", times);
		return json;
	}

	@Override
	public void load(JsonObject json) {
		keepOwnOffset(json);
		super.load(json);
		if (!(json.get("watcher_times") instanceof JsonObject times)) {
			return;
		}
		loadWatcherTimes(times);
	}

	/**
	 * A config from before the new key has only the old offset. Saved configs hold every value, so the untouched one is the old default (40 ms):
	 * it moves to the new default, 0. Any other value was set by the player and is kept under the new key; the old key goes with the next save.
	 */
	static void keepOwnOffset(JsonObject json) {
		if (json.has(OFFSET_KEY) || !(json.get(OLD_OFFSET_KEY) instanceof JsonPrimitive old) || !old.isNumber()) {
			return;
		}
		double millis = old.getAsDouble();
		if (Math.round(millis) != OLD_DEFAULT_OFFSET_MILLIS) {
			json.addProperty(OFFSET_KEY, millis);
		}
	}

	private void loadWatcherTimes(JsonObject times) {
		for (Map.Entry<String, JsonElement> entry : times.entrySet()) {
			DungeonFloor floor = DungeonFloor.of(entry.getKey());
			if (floor == null || !(entry.getValue() instanceof JsonArray array) || array.size() > WatcherTimes.KEPT) {
				continue;
			}
			List<Double> seconds = new java.util.ArrayList<>();
			for (JsonElement each : array) {
				try {
					seconds.add(each.getAsDouble());
				} catch (RuntimeException e) {
					// not a number: left out
				}
			}
			watcherTimes.load(floor, seconds);
		}
	}
}
