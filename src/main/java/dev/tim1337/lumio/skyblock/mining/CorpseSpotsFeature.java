package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ModFiles;
import dev.tim1337.lumio.api.experimental.util.Sight;
import dev.tim1337.lumio.api.experimental.util.Threads;
import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockAddon;
import dev.tim1337.lumio.skyblock.data.DataFiles;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

/**
 * Corpse spots (asked for on 2026-11-29): the corpses of a Glacite Mineshaft lie on fixed spots of its layout, so every corpse the player sees is
 * remembered as a spot of its shaft's code ({@link CorpseSpotStore}, a file of its own), and on the next visit to a shaft with the same code those
 * spots show as guesses, "Corpse spot · 40 m": a corpse-sized box, one block wide and two high, faint and seen through walls in one neutral
 * color, until the "Frozen Corpses" widget says every corpse is seen or looted ({@link CorpseVisit}); a guess the player sees close enough with no
 * corpse there is dropped. A corpse the player sees becomes the same box, strong in its kind's color, "Lapis · 12 m", and goes once looted. The Vanguard shaft's single spot is certain from the start. Fair play: a corpse is marked only once the player has seen it (in view
 * and in line of sight); guesses come only from stored spots: the player's own and the list bundled with the add-on (SkyHanni-REPO's, credited,
 * {@link BundledCorpseSpots}), whose spots the player's visits confirm or find empty in the own file. Nothing is shared.
 */
public class CorpseSpotsFeature extends AddonFeature {
	private static final String FILE = "corpse_spots.json";
	private static final String KEY = SkyBlockAddon.ID + ":corpse_spot_";
	private static final int GUESS_RGB = 0xB8C4D6;
	private static final String GUESS_NAME = "Corpse spot";
	/** How often the shaft is looked at: five times a second, so a corpse that shows is marked at once and a guess settled soon. */
	private static final int LOOK_TICKS = 4;
	/** An armor stand's box in its block: a quarter block in from each side, almost two blocks high. */
	private static final double STAND_INSET = 0.25;
	private static final double STAND_HEIGHT = 1.975;
	/** A corpse counts as seen within this distance, in blocks, as for the highlight. */
	private static final double SEEN_DISTANCE = 48.0;
	/** "LAPIS CORPSE LOOT!": a corpse of that kind was opened. */
	private static final Pattern LOOT = Pattern.compile("^(\\w+) CORPSE LOOT!");
	private static final String ALREADY_LOOTED = "You've already looted this corpse!";
	/** The line: from the crosshair, thin, as wide on the screen at any distance (as the Diana line). */
	private static final float LINE_START_BLOCKS = 1f;
	private static final float LINE_PIXELS = 1.5f;
	private static final float LINE_OPACITY = 0.9f;
	private static final float REFERENCE_LINES = 1080f;
	private static final RenderType SEE_THROUGH = RenderTypes.textSeeThrough(Identifier.fromNamespaceAndPath("lumio", "textures/white.png"));
	private static final ExecutorService WRITER = Threads.daemonExecutor("Lumio corpse spots");

	private final Toggle line = add(make().toggle("line", Component.literal("Line to the nearest corpse"), false), "General",
		"From the crosshair, through walls");
	private final ColorChoice guessColor = add(make().color("guess_color", Component.literal("Guess color"), GUESS_RGB).followsMenu(), "General");

	/** The player's own spots and counts, and the list bundled with the add-on (SkyHanni-REPO's, never written): the guesses come from both. */
	private CorpseSpotStore store = new CorpseSpotStore();
	private BundledCorpseSpots bundled = BundledCorpseSpots.of("{}");
	private List<CorpseSpotSource> sources = List.of(store, bundled);
	private CorpseVisit visit;
	/** The shaft server of the open visit, and of the visit that ended last: a new one never starts on the server just left. */
	private String visitServer;
	private String leftServer;
	private Object level;
	private int tick;
	/** The lists the code, the server and the widget were last read from, and what they gave. */
	private List<String> codeSidebar;
	private MineshaftCode readCode;
	private List<String> serverTab;
	private List<String> serverSidebar;
	private String readServer;
	private List<String> corpsesTab;
	private FrozenCorpses readCorpses;
	private final Set<String> shown = new HashSet<>();
	private final Set<String> now = new HashSet<>();
	/** Where each seen corpse's body is drawn, by its stand's block (the stored spot): the block holding most of the posed body. */
	private final Map<Long, int[]> drawnAt = new HashMap<>();
	/** The line's target this frame, in blocks, or null. */
	private int[] lineTarget;
	private int lineRgb;
	private float fromX;
	private float fromY;
	private float fromZ;
	private float toX;
	private float toY;
	private float toZ;
	private float pixelAngle;

	public CorpseSpotsFeature() {
		super("corpse_spots", "Corpse spots", "Where corpses lay in this shaft before.", false);
		iconRgb(0x3AF2FF);
		iconName("skull");
		summary("Marks the spots where you found corpses in this kind of shaft");
	}

	public void register() {
		WRITER.execute(() -> {
			CorpseSpotStore loaded = read(ModFiles.file(FILE));
			BundledCorpseSpots list = BundledCorpseSpots.load();
			Minecraft.getInstance().execute(() -> {
				store = loaded;
				bundled = list;
				sources = List.of(store, bundled);
			});
		});
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.of(id()).tick(this::tick));
		LevelRenderEvents.COLLECT_SUBMITS.register(FeatureGuard.of(id()).world(this::drawLine));
	}

	static CorpseSpotStore read(Path file) {
		CorpseSpotStore read = DataFiles.read(file, CorpseSpotsFeature::parse);
		return read == null ? new CorpseSpotStore() : read;
	}

	/** The store leaves out what it cannot read; a text that is no list of spots at all is a broken file. */
	private static CorpseSpotStore parse(String text) {
		if (!(JsonParser.parseString(text).getAsJsonObject().get("shafts") instanceof JsonObject)) {
			throw new IllegalArgumentException("no list of corpse spots");
		}
		return CorpseSpotStore.fromJson(text);
	}

	/** Writes the spots in the background, through a temporary file, when anything changed. */
	private void saveIfChanged() {
		if (!store.takeDirty()) {
			return;
		}
		String text = store.toJson().toString();
		WRITER.execute(() -> write(ModFiles.file(FILE), text));
	}

	static void write(Path file, String text) {
		try {
			DataFiles.write(file, text);
		} catch (IOException e) {
			Logs.warn("The corpse spots could not be written", e);
		}
	}

	private void tick(Minecraft client) {
		if (client.level != level) {
			level = client.level;
			endVisit();
		}
		if (++tick % LOOK_TICKS != 0) {
			return;
		}
		if (!isEnabled() || client.level == null || client.player == null) {
			endVisit();
			return;
		}
		List<String> sidebar = SkyBlockArea.sidebar();
		List<String> tab = SkyBlockArea.tab();
		// the sidebar names the shaft a few seconds after entering: no guesses before it is known
		MineshaftCode code = codeOf(sidebar);
		CorpseVisitGate.Look look = new CorpseVisitGate.Look(!sidebar.isEmpty() || !tab.isEmpty(), SkyBlock.inSkyBlock() && SkyBlockArea.inMineshaft(),
			serverOf(tab, sidebar), code != null);
		switch (CorpseVisitGate.step(visit == null ? null : visitServer, leftServer, look)) {
			case NONE, WAIT -> {
				return;
			}
			case END -> {
				endVisit();
				return;
			}
			case START -> {
				visit = new CorpseVisit(code, CorpseVisit.guessesFrom(code, sources));
				visitServer = look.server();
			}
			case KEEP -> {
			}
		}
		var player = client.player;
		visit.widget(corpsesOf(SkyBlockArea.tab()), player.getX(), player.getY(), player.getZ());
		List<BlockPos> corpseBlocks = new ArrayList<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand stand)) {
				continue;
			}
			String helmet = ItemGains.idOf(stand.getItemBySlot(EquipmentSlot.HEAD));
			CorpseKind kind = helmet == null ? null : CorpseKind.byHelmet(helmet);
			if (kind == null) {
				continue;
			}
			BlockPos block = stand.blockPosition();
			corpseBlocks.add(block);
			// a corpse keeps its pose: worked out once per visit
			if (!drawnAt.containsKey(block.asLong())) {
				drawnAt.put(block.asLong(), CorpseBody.block(standOf(stand)));
			}
			// only a corpse the player sees: close enough, a part of it on the screen with nothing hiding it (see-through blocks never do)
			if (player.distanceTo(stand) <= SEEN_DISTANCE && Sight.partlyVisible(client, stand.getBoundingBox())
				&& visit.corpseSeen(block.getX(), block.getY(), block.getZ(), kind)) {
				recordSeen(visit.code().id(), block.getX(), block.getY(), block.getZ(), kind);
			}
		}
		// a guess the player sees close enough, with no corpse there: empty this time
		for (CorpseVisit.Guess seenEmpty : visit.looked(net.minecraft.util.Util.getMillis(), new CorpseVisit.GuessView() {
			@Override
			public double distance(CorpseVisit.Guess guess) {
				return Math.sqrt(player.distanceToSqr(guess.x() + 0.5, guess.y() + 1.0, guess.z() + 0.5));
			}

			@Override
			public boolean corpseNear(CorpseVisit.Guess guess) {
				return anyCorpseAt(corpseBlocks, guess);
			}

			@Override
			public boolean inSight(CorpseVisit.Guess guess) {
				return Sight.partlyVisible(client, corpseBox(guess));
			}
		})) {
			recordEmpty(visit.code().id(), seenEmpty.x(), seenEmpty.y(), seenEmpty.z());
		}
		// the old rule stays as a fallback: a guess the player stands at with no corpse there
		CorpseVisit.Guess empty = visit.standingAt(player.getX(), player.getY(), player.getZ(),
			guess -> anyCorpseAt(corpseBlocks, guess));
		if (empty != null) {
			recordEmpty(visit.code().id(), empty.x(), empty.y(), empty.z());
		}
		show();
	}

	/** @return the shaft's code the sidebar names: read anew only when the sidebar was read anew (see {@link #serverOf}) */
	private MineshaftCode codeOf(List<String> sidebar) {
		if (sidebar != codeSidebar) {
			codeSidebar = sidebar;
			readCode = MineshaftCode.of(sidebar);
		}
		return readCode;
	}

	/**
	 * @return the server of the visit, from the player list or the sidebar: read anew only when either was read anew. {@link SkyBlockArea} hands
	 *         out a new list each time it reads one (at most once a second) and never changes a list it handed out, so the same lists give the
	 *         same answer; the look five times a second no longer parses them every time.
	 */
	private String serverOf(List<String> tab, List<String> sidebar) {
		if (tab != serverTab || sidebar != serverSidebar) {
			serverTab = tab;
			serverSidebar = sidebar;
			readServer = ShaftAnnouncement.serverOf(tab, sidebar);
		}
		return readServer;
	}

	/** @return the "Frozen Corpses" widget of the player list: read anew only when the list was read anew (see {@link #serverOf}) */
	private FrozenCorpses corpsesOf(List<String> tab) {
		if (tab != corpsesTab) {
			corpsesTab = tab;
			readCorpses = FrozenCorpses.of(tab);
		}
		return readCorpses;
	}

	/** @return whether a corpse (any armor stand in a corpse's armor) stands at a guess */
	private static boolean anyCorpseAt(List<BlockPos> corpseBlocks, CorpseVisit.Guess guess) {
		for (int i = 0; i < corpseBlocks.size(); i++) {
			BlockPos block = corpseBlocks.get(i);
			if (guess.near(block.getX(), block.getY(), block.getZ())) {
				return true;
			}
		}
		return false;
	}

	/** A corpse seen: counted on the bundled spot it lies on (at that spot's block), else on an own spot. */
	private void recordSeen(String code, int x, int y, int z, CorpseKind kind) {
		CorpseSpotStore.Spot listed = bundled.near(code, x, y, z);
		if (listed != null) {
			store.seen(code, listed.x(), listed.y(), listed.z(), kind, CorpseSpotStore.Source.BUNDLED);
		} else {
			store.seen(code, x, y, z, kind, CorpseSpotStore.Source.OWN);
		}
	}

	/** A guess found empty: counted on its bundled spot, else on the own one, in the own file. */
	private void recordEmpty(String code, int x, int y, int z) {
		CorpseSpotStore.Spot listed = bundled.near(code, x, y, z);
		if (listed != null) {
			store.empty(code, listed.x(), listed.y(), listed.z(), CorpseSpotStore.Source.BUNDLED);
		} else {
			store.empty(code, x, y, z, CorpseSpotStore.Source.OWN);
		}
	}

	/** A server line: a corpse opened is looted, its marker goes. */
	public void onServerLine(String text) {
		if (visit == null) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		Matcher loot = LOOT.matcher(text);
		CorpseKind kind = loot.find() ? CorpseKind.byTitle(loot.group(1)) : null;
		if (kind != null || text.startsWith(ALREADY_LOOTED)) {
			visit.looted(kind, client.player.getX(), client.player.getY(), client.player.getZ());
			show();
		}
	}

	/** Puts up the markers of the visit and takes away the ones that went. */
	private void show() {
		now.clear();
		int rgb = guessColor.argb() & 0xFFFFFF;
		List<CorpseVisit.Guess> guesses = visit.guesses();
		for (int i = 0; i < guesses.size(); i++) {
			CorpseVisit.Guess guess = guesses.get(i);
			put(KEY + "guess_" + guess.x() + "_" + guess.y() + "_" + guess.z(), guess.certain() ? CorpseKind.VANGUARD.title() : GUESS_NAME, guess.x(),
				guess.y(), guess.z(), guess.certain() ? CorpseKind.VANGUARD.rgb() : rgb, AddonWaypoints.Look.BLOCK_FAINT);
		}
		for (CorpseVisit.Corpse corpse : visit.openCorpses()) {
			int[] at = drawnAt(corpse);
			put(KEY + "corpse_" + corpse.x() + "_" + corpse.y() + "_" + corpse.z(), corpse.kind().title(), at[0], at[1], at[2], corpse.kind().rgb(),
				AddonWaypoints.Look.BLOCK_STRONG);
		}
		for (String key : shown) {
			if (!now.contains(key)) {
				AddonWaypoints.remove(key);
			}
		}
		shown.clear();
		shown.addAll(now);
	}

	/** @return the block a seen corpse is drawn at: where most of its body is, else its stand's block */
	private int[] drawnAt(CorpseVisit.Corpse corpse) {
		int[] at = drawnAt.get(BlockPos.asLong(corpse.x(), corpse.y(), corpse.z()));
		return at != null ? at : new int[] {corpse.x(), corpse.y(), corpse.z()};
	}

	private static CorpseBody.Stand standOf(ArmorStand stand) {
		return new CorpseBody.Stand(stand.getX(), stand.getY(), stand.getZ(), stand.getYRot(), stand.isSmall(), pose(stand.getHeadPose()), pose(stand.getBodyPose()),
			pose(stand.getLeftArmPose()), pose(stand.getRightArmPose()), pose(stand.getLeftLegPose()), pose(stand.getRightLegPose()));
	}

	private static CorpseBody.Pose pose(Rotations rotations) {
		return new CorpseBody.Pose(rotations.x(), rotations.y(), rotations.z());
	}

	/** @return the box a corpse standing on a guess's spot fills: an armor stand's, half a block wide and almost two high, in the middle of the block */
	private static AABB corpseBox(CorpseVisit.Guess guess) {
		return new AABB(guess.x() + STAND_INSET, guess.y(), guess.z() + STAND_INSET, guess.x() + 1 - STAND_INSET, guess.y() + STAND_HEIGHT,
			guess.z() + 1 - STAND_INSET);
	}

	private void put(String key, String name, int x, int y, int z, int rgb, AddonWaypoints.Look look) {
		AddonWaypoints.show(key, name, x, y, z, rgb, true, look);
		now.add(key);
	}

	/** Leaving the shaft (or the feature off): the markers go and what was learned is written. */
	private void endVisit() {
		for (String key : shown) {
			AddonWaypoints.remove(key);
		}
		shown.clear();
		if (visit != null) {
			leftServer = visitServer;
		}
		visit = null;
		visitServer = null;
		drawnAt.clear();
		saveIfChanged();
	}

	/** The line to the nearest open corpse, else to the most likely guess, through walls. */
	private void drawLine(LevelRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		if (!isEnabled() || !line.get() || visit == null || client.player == null) {
			return;
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		lineTarget = null;
		double best = Double.MAX_VALUE;
		for (CorpseVisit.Corpse corpse : visit.openCorpses()) {
			int[] at = drawnAt(corpse);
			double distance = camera.distanceToSqr(at[0] + 0.5, at[1] + 0.5, at[2] + 0.5);
			if (distance < best) {
				best = distance;
				lineTarget = at;
				lineRgb = corpse.kind().rgb();
			}
		}
		List<CorpseVisit.Guess> guesses = visit.guesses();
		if (lineTarget == null && !guesses.isEmpty()) {
			// most likely first; among those as likely, the nearest
			CorpseVisit.Guess chosen = guesses.getFirst();
			for (CorpseVisit.Guess guess : guesses) {
				if (guess.likelihood() == chosen.likelihood()
					&& camera.distanceToSqr(guess.x() + 0.5, guess.y(), guess.z() + 0.5) < camera.distanceToSqr(chosen.x() + 0.5, chosen.y(), chosen.z() + 0.5)) {
					chosen = guess;
				}
			}
			lineTarget = new int[] {chosen.x(), chosen.y(), chosen.z()};
			lineRgb = chosen.certain() ? CorpseKind.VANGUARD.rgb() : guessColor.argb() & 0xFFFFFF;
		}
		if (lineTarget == null) {
			return;
		}
		Vec3 look = client.player.getViewVector(client.getDeltaTracker().getGameTimeDeltaPartialTick(false)).scale(LINE_START_BLOCKS);
		fromX = (float) look.x;
		fromY = (float) look.y;
		fromZ = (float) look.z;
		toX = (float) (lineTarget[0] + 0.5 - camera.x);
		// the block's center
		toY = (float) (lineTarget[1] + 0.5 - camera.y);
		toZ = (float) (lineTarget[2] + 0.5 - camera.z);
		pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / REFERENCE_LINES;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SEE_THROUGH, this::drawLine);
	}

	private void drawLine(PoseStack.Pose pose, VertexConsumer consumer) {
		WaypointLook.line(pose, consumer, fromX, fromY, fromZ, toX, toY, toZ, lineRgb, LINE_OPACITY, pixelAngle, LINE_PIXELS);
	}

	// ------------------------------------------------------------------------------------------------ for debug tools

	/** @return the stored spots per shaft, for a debug tool: "TOPA_1: 5 spots", then each spot with how often seen and empty, and the kinds */
	public List<String> debugLines() {
		List<String> lines = new ArrayList<>();
		for (String code : store.codes()) {
			List<CorpseSpotStore.Spot> spots = store.spots(code);
			lines.add(code + ": " + spots.size() + " spot" + (spots.size() == 1 ? "" : "s"));
			for (CorpseSpotStore.Spot spot : spots) {
				lines.add("  " + spot.x() + " " + spot.y() + " " + spot.z() + "  seen " + spot.seen() + ", empty " + spot.empty() + "  " + spot.kinds() + "  "
					+ spot.source().name().toLowerCase(java.util.Locale.ROOT));
			}
		}
		Map<String, List<CorpseSpotStore.Spot>> doubtful = store.doubtful();
		if (!doubtful.isEmpty()) {
			lines.add("Doubtful bundled spots (empty " + CorpseSpotStore.DOUBTFUL_EMPTY + "+ times, no corpse ever seen there):");
			doubtful.forEach((code, spots) -> spots.forEach(spot -> lines.add("  " + code + "  " + spot.x() + " " + spot.y() + " " + spot.z() + "  empty "
				+ spot.empty())));
		}
		lines.add("Bundled: " + bundled.codes().size() + " shafts, " + bundled.codes().stream().mapToInt(code -> bundled.spots(code).size()).sum() + " spots");
		if (visit != null) {
			lines.add("In " + visit.code().id() + " now: " + visit.guesses().size() + " guesses, " + visit.openCorpses().size() + " corpses seen open, "
				+ visit.stillToFind() + " still to find");
		}
		return lines;
	}

	/** @return the stored spots as one line of JSON, for a debug tool's export */
	public List<String> debugJson() {
		return List.of(store.toJson().toString());
	}
}
