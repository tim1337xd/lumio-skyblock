package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Toggle;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Diana › Burrows: where the next burrows lie and those around the player. From the spade's trail ({@link SpadeCurve}): every point of it counts, also
 * through terrain, as the game sends them all; and after a dig from the arrow toward the next burrow ({@link ArrowShape}). Each guess is a marker on the
 * burrow's block with its distance, seen through walls; while a trail allows several places, a line over the stretch where it can be and the marker in its
 * middle. The guesses stay side by side in the targets' list ({@link DianaTargets}) until dug or proven empty. A click with the spade only notes where the
 * player looks: the curve starts with the first point of a new trail one block ahead of the eyes, so a click while a trail still comes neither restarts nor
 * moves anything (2026-11-28: such clicks spoiled six of the Alpha uses). Both lines have their switch here: to the next guess or burrow, and to the newest
 * rare mob of the party, which leads before it. Only from the player's own spade use and dig; nothing is clicked or sent. Off at first.
 */
public final class DianaGuessFeature extends AddonFeature implements DianaMarkerPlan.Style {
	/** Where a guess came from, also for the debug tools. */
	static final String SPADE = "spade";
	static final String ARROW = "arrow";
	static final int GUESS_RGB = 0xFFD34D;
	/** A spade guess this recent stands for the one an arrow could not give. */
	private static final long ARROW_MILLIS = 1_500L;
	/**
	 * The arrow's blocks start this far from the middle of the burrow just dug, so that one never counts. The next may be near: of 706 the nearest lay 2.8
	 * and 3.7 blocks away (2026-12-02).
	 */
	static final double ARROW_FROM = 1.0;
	/** At most this many guesses wait as a line for their terrain; they are tried again this often, in ticks. */
	private static final int MOST_UNPLACED = 8;
	private static final int RETRY_TICKS = 20;
	/** The warp hint waits while a trail still has fewer points than this (about 0.6 s of trail, as SkyHanni holds it). */
	private static final int WARP_HOLD_POINTS = 6;
	/** The Hub's burrow list: the heights read again, how many loaded chunks wait at most, how often a changed list is written. */
	private static final int BURROW_LOWEST = 51;
	private static final int BURROW_HIGHEST = 110;
	private static final int MOST_CHUNKS_WAITING = 512;
	private static final int HUB_SAVE_TICKS = 6000;
	/** The harp note that comes at each point of a trail, a moment before the point ({@link SpadeTrailReader#note}). */
	private static final String HARP = "minecraft:block.note_block.harp";
	/** The saved key of "Mute bugged spade sounds". */
	static final String MUTE_SPADE_MUSIC_KEY = "mute_spade_music";
	/** The line: it leaves this far in front of the eye, so it starts at the crosshair; thin, and as wide on the screen at any distance. */
	private static final float LINE_START_BLOCKS = 1f;
	private static final float LINE_PIXELS = 1.5f;
	private static final float LINE_OPACITY = 0.9f;
	private static final float REFERENCE_LINES = 1080f;
	/** The preview of the four markers: its height, the block's side, the label's height, padding and text size, in menu pixels. */
	private static final int PREVIEW_HEIGHT = 64;
	private static final float PREVIEW_BLOCK = 18f;
	private static final float PREVIEW_LABEL = 13f;
	private static final float PREVIEW_PAD = 4f;
	private static final float PREVIEW_TEXT = dev.tim1337.lumio.api.experimental.draw.TextScale.SMALL;
	private static final float PREVIEW_CORNER = 3f;
	private static final float PREVIEW_GAP = 6f;
	private static final int PREVIEW_LABEL_BACK = 0xCC000000;
	private static final float PREVIEW_TINT = 0.35f;
	private static final RenderType SEE_THROUGH = RenderTypes.textSeeThrough(Identifier.fromNamespaceAndPath("lumio", "textures/white.png"));

	/** The sections of the sheet, in this order. */
	private static final String MARKERS = "Markers";
	private static final String LINES = "Lines";
	private static final String SPADE_GROUP = "Spade";

	private final Toggle beam = add(make().toggle("beam", Component.literal("Beam"), false), MARKERS, "On the guess, seen from far");
	private final ColorChoice guessColor = add(make().color("guess_color", Component.literal("Guess color"), GUESS_RGB).followsMenu(), MARKERS);
	// the burrows' own colors: what they look like at first carries their meaning, so they never follow the menu theme (any color can be picked)
	private final ColorChoice startColor = add(make().color("start_color", Component.literal("Start color"), DianaNearbyFeature.START_RGB).ownColorOnly(),
		MARKERS);
	private final ColorChoice mobColor = add(make().color("mob_color", Component.literal("Mob color"), DianaNearbyFeature.MOB_RGB).ownColorOnly(), MARKERS);
	private final ColorChoice treasureColor = add(make().color("treasure_color", Component.literal("Treasure color"), DianaNearbyFeature.TREASURE_RGB)
		.ownColorOnly(), MARKERS);
	/**
	 * SBO's "Avoid Dead Mob Hitbox" (2026-12-02, {@link DianaOpenParts}): drawing only, a click still hits what the game says. Off at first.
	 */
	private final Toggle openParts = make().toggle("open_parts", Component.literal("Show what you can hit"), false);
	private final Toggle line = make().toggle("line", Component.literal("Line to the next guess"), false);
	/**
	 * SBO's "Rare Mob Line" (on there): while a shared mob's marker shows, the line and the warp hint lead to the newest one (2026-12-02). It stands with
	 * the other line, but follows the marker (Rare mobs, "Show shared"), so it also shows with Burrows off, as before it stood here.
	 */
	private final Toggle sharedLine = make().toggle(DianaSettingsMove.SHARED_LINE, Component.literal("Line to shared mobs"), true);
	/**
	 * SBO's "Mute Bugged Spade Sounds" (2026-12-02, {@link SpadeMusic}): the music a bugged spade use starts at its trail is not played. Off at
	 * first, as every new switch (SBO has it on).
	 */
	private final Toggle muteSpadeMusic = make().toggle(MUTE_SPADE_MUSIC_KEY, Component.literal("Mute bugged spade sounds"), false);

	/** The spade's trail read into its guess, with the world as the client knows it; the arrows after the digs, numbered. */
	private final SpadeTrailReader spade = new SpadeTrailReader(new ClientWorld(), new SpadeGuesses());
	/** The world under burrow particles, for {@link DianaParticles#onBurrowGround}. */
	private final DianaParticles.Ground ground = new SeenGround();
	private final ArrowReader arrowReader = new ArrowReader();
	private long arrows;
	/** Guesses whose terrain was not loaded (shown as a line): tried again now and then until it loads, the newest few. */
	private final List<Unplaced> unplaced = new ArrayList<>();
	/** The Hub's burrow list (empty until read, or when none ships), and the chunks loaded since, to read again. */
	private HubBurrows hub = new HubBurrows();
	private boolean hubAsked;
	private final java.util.ArrayDeque<Long> chunksLoaded = new java.util.ArrayDeque<>();
	private int hubSaveTicks;
	private int retryTicks;
	/** "Use the spade again": where its label stands (ahead of the player, where the trail or the arrow began), and since when; null for none. */
	private double[] againAt;
	private long againSince;
	private long guessedAt;
	private static final long AGAIN_MILLIS = 8_000L;
	/** The arrow's label stands this far along it. */
	private static final double AGAIN_AHEAD = 3.0;
	/** A chunk came since the last tick: a guess whose column was not loaded may stand on its ground now. */
	private boolean terrainCame;
	private boolean arrowTerrainCame;
	private DianaFeature core;
	private final SubmitNodeCollector.CustomGeometryRenderer drawLine = this::drawLine;
	private float lineFromX;
	private float lineFromY;
	private float lineFromZ;
	private float lineToX;
	private float lineToY;
	private float lineToZ;
	private int lineRgb;
	private float pixelAngle;

	public DianaGuessFeature() {
		super(DianaSettingsMove.GUESS, "Burrows", "Guesses and the burrows around you", false);
		pageGroup(DianaFeature.HUNT_GROUP);
		iconRgb(SystemColors.YELLOW_RGB);
		iconName("map");
		summary("Guesses and the burrows around you");
		openParts.setTooltip("Only shows which part of a burrow you can hit while a dying mob is in the way, and dims its marker when there is none: "
			+ "it changes no click.");
		searchWords("mute music sound spade bugged dead dying mob hitbox arrow guess counter near line rare shared");
		// the four markers in their colors, as they stand in the world
		add(make().preview("how_it_looks", Component.literal("How it looks"), PREVIEW_HEIGHT, this::paintPreview), MARKERS);
		add(openParts, MARKERS, "Past a dying mob; clicks still hit the mob");
		add(line, LINES, "In the color of what it leads to");
		add(sharedLine, LINES, "The newest first; the warp hint too");
		add(muteSpadeMusic, SPADE_GROUP, "Music a spade use starts that never ends");
	}

	/** Draws the preview: Guess, Start, Mob and Treasure, each a label over its block, in the colors they have now. */
	private void paintPreview(dev.tim1337.lumio.api.draw.Canvas ui, int x, int y, int width, int height) {
		DianaTargets.Kind[] kinds = {DianaTargets.Kind.GUESS, DianaTargets.Kind.START, DianaTargets.Kind.MOB, DianaTargets.Kind.TREASURE};
		int[] distances = {214, 18, 31, 27};
		String[] counts = {null, null, "1/2", "0/2"};
		float slot = width / (float) kinds.length;
		for (int i = 0; i < kinds.length; i++) {
			int rgb = 0xFF000000 | rgb(kinds[i]);
			// as in the world: the metres only farther than SBO's 50 blocks, so the burrows near you show their name and counter alone
			String label = DianaMarkerPlan.label(kinds[i]) + (counts[i] != null ? DianaMarkerPlan.SEPARATOR + counts[i] : "")
				+ (DianaMarkerPlan.metres(true, distances[i]) ? DianaMarkerPlan.SEPARATOR + distances[i] + " m" : "");
			float middle = x + slot * i + slot / 2f;
			// each label keeps to its quarter of the row: smaller where the sheet is narrow
			float textScale = Math.min(PREVIEW_TEXT, PREVIEW_TEXT * (slot - PREVIEW_GAP - 2 * PREVIEW_PAD) / ui.widthScaled(label, PREVIEW_TEXT));
			if (ui.widthScaled(label, textScale) > slot - PREVIEW_GAP - 2 * PREVIEW_PAD + 0.5f) {
				// the Minecraft font only shrinks by whole pixels: the kind alone where the rest does not fit
				label = DianaMarkerPlan.label(kinds[i]);
				textScale = PREVIEW_TEXT;
			}
			float labelWidth = ui.widthScaled(label, textScale) + 2 * PREVIEW_PAD;
			float labelY = y + height / 2f - PREVIEW_BLOCK / 2f - PREVIEW_LABEL - 4f;
			int labelX = Math.round(middle - labelWidth / 2f);
			ui.roundedSmooth(labelX, labelY, labelWidth, PREVIEW_LABEL, PREVIEW_CORNER, PREVIEW_LABEL_BACK);
			ui.ring(labelX, Math.round(labelY), Math.round(labelWidth), Math.round(PREVIEW_LABEL), PREVIEW_CORNER, 1, rgb);
			ui.textAtScaled(label, labelX + PREVIEW_PAD, labelY + (PREVIEW_LABEL - 8f * textScale) / 2f, textScale, 0xFFFFFFFF);
			int blockX = Math.round(middle - PREVIEW_BLOCK / 2f);
			int blockY = Math.round(y + height / 2f - PREVIEW_BLOCK / 2f + 2f);
			ui.roundedSmooth(blockX, blockY, PREVIEW_BLOCK, PREVIEW_BLOCK, 1f, dev.tim1337.lumio.api.experimental.draw.Draw.withOpacity(rgb, PREVIEW_TINT));
			ui.ring(blockX, blockY, Math.round(PREVIEW_BLOCK), Math.round(PREVIEW_BLOCK), 1f, 2, rgb);
		}
	}

	void attach(DianaFeature core) {
		this.core = core;
	}

	/** @return a marker's color, its kind's color setting: the beam, the block's outline and fill, the label's accent and the line to it all take it */
	@Override
	public int rgb(DianaTargets.Kind kind) {
		return switch (kind) {
			case GUESS -> guessColor.argb();
			case START -> startColor.argb();
			case MOB -> mobColor.argb();
			case TREASURE -> treasureColor.argb();
		} & 0xFFFFFF;
	}

	/** @return whether the markers show: guesses and the burrows seen, while Burrows is on */
	@Override
	public boolean shows(DianaTargets.Target target) {
		return isEnabled();
	}

	/** @return whether a trail is still coming with fewer points than make a sure guess: the warp hint waits for it, so no use is wasted */
	boolean trailArriving(long now) {
		SpadeCurve curve = spade.curve();
		return curve != null && curve.size() < WARP_HOLD_POINTS && now - spade.curveLast() < SpadeTrailReader.TRAIL_GAP_MILLIS;
	}

	/** @return whether the main guess marker has a beam */
	@Override
	public boolean beam() {
		return beam.get();
	}

	/** A guess shown as a line while its terrain is not loaded: the trail or the arrow it comes from, to place it once the terrain loads. */
	private record Unplaced(String source, long use, SpadeCurve curve, int firstNote, int secondNote, ArrowShape.Ray ray, int points) {
	}

	/**
	 * A sound from the server during the ritual: the harp note that comes at each point of a trail, a moment before the point, is kept a while. A
	 * bugged use sends the same note, at the same place and pitch, under a music id ({@link SpadeMusic}); it counts as the note, muted or not (the
	 * muting leaves out only its playing, after this).
	 */
	void sound(String id, double x, double y, double z, float pitch, long now) {
		if (!isEnabled() || !HARP.equals(id) && !SpadeMusic.bugged(id, x, y, z, pitch, false)) {
			return;
		}
		spade.note(x, y, z, pitch, now);
	}

	/** @return whether "Mute bugged spade sounds" is on */
	boolean muteSpadeMusic() {
		return muteSpadeMusic.get();
	}

	/** @return whether the line and the warp hint lead to a shared mob while its marker shows ("Line to shared mobs"), with Burrows off too */
	boolean linesToShared() {
		return sharedLine.get();
	}

	/** @return whether the parts of a burrow's block past a dying mob are shown ("Show what you can hit") */
	boolean showsOpenParts() {
		return isEnabled() && openParts.get();
	}

	/** @return the note the trail reader heard at a place just before this time, or -1 (for the tests) */
	int noteAt(double x, double y, double z, long now) {
		return spade.noteAt(x, y, z, now);
	}

	/** A right-click with a spade: only where the player looks is noted; the curve starts with its trail's first point. */
	void spadeUsed(Vec3 eyes, Vec3 look) {
		againAt = null;
		if (isEnabled()) {
			spade.used(new double[] {eyes.x, eyes.y, eyes.z}, new double[] {look.x, look.y, look.z}, System.currentTimeMillis());
		}
	}

	/** A packet of particles during the ritual: a point of the trail, or of the arrow. */
	void particle(String kind, double x, double y, double z, float spreadX, float spreadY, float spreadZ, float speed, int count, long now) {
		if (!isEnabled()) {
			return;
		}
		if (DianaParticles.trail(kind, count, speed, spreadX)) {
			spade.point(x, y, z, now);
			return;
		}
		if (DianaParticles.arrow(kind, count)) {
			newArrow(arrowReader.point(new ArrowShape.Point(x, y, z, spreadX, spreadY, spreadZ), now));
		}
	}

	private void newArrow(ArrowReader.Arrow arrow) {
		if (arrow != null) {
			followArrow(Minecraft.getInstance().level, arrow.ray(), ArrowReader.SHAFT, ++arrows);
		}
	}

	/** The player clicked a block with the spade: an arrow can start over it. */
	void blockClicked(int[] block, long now) {
		arrowReader.clicked(block, now);
	}

	/** No block a burrow can be on was found: the player is told to use the spade again, for a moment, until the next use or guess. */
	private void useAgain(double x, double y, double z) {
		againAt = new double[] {x, y, z};
		againSince = System.currentTimeMillis();
	}

	@Override
	public double[] useAgainAt() {
		return isEnabled() ? againAt : null;
	}

	/** A guess with nothing to show: its line, if it had one, goes too (2026-11-28: a line stood in the air over loaded terrain). */
	private void nothing(String source, long use) {
		forget(source, use);
		if (core != null) {
			core.targets().drop(source, use);
		}
	}

	/**
	 * @return whether a stretch may show as a line: both ends inside the Hub and no lower than a burrow can lie; one pointing below the island, into
	 *         the void or out of the Hub never shows, loaded or not (2026-11-28)
	 */
	static boolean lineAllowed(int[] near, int[] far) {
		return BurrowRegion.inBounds(near[0], near[2]) && BurrowRegion.inBounds(far[0], far[2]) && near[1] >= BURROW_LOWEST && far[1] >= BURROW_LOWEST;
	}

	private void remember(Unplaced guess) {
		forget(guess.source(), guess.use());
		unplaced.add(guess);
		if (unplaced.size() > MOST_UNPLACED) {
			unplaced.removeFirst();
		}
	}

	private void forget(String source, long use) {
		unplaced.removeIf(guess -> guess.source().equals(source) && guess.use() == use);
	}

	/**
	 * Now and then: a guess still a line is placed again, as its terrain may have loaded, and after a chunk came an arrow's blocks are looked at again;
	 * one that is gone or placed is let go.
	 */
	private void retryUnplaced(ClientLevel level) {
		if (unplaced.isEmpty() || ++retryTicks % RETRY_TICKS != 0 || core == null) {
			return;
		}
		boolean came = arrowTerrainCame;
		arrowTerrainCame = false;
		for (Unplaced guess : List.copyOf(unplaced)) {
			DianaTargets.Target target = core.targets().find(guess.source(), guess.use());
			if (target == null || guess.curve() != null && !target.stretch()) {
				forget(guess.source(), guess.use());
			} else if (guess.curve() != null) {
				spade.placeUnsure(guess.curve(), guess.use(), guess.firstNote(), guess.secondNote());
			} else if (came) {
				followArrow(level, guess.ray(), guess.points(), guess.use());
			}
		}
	}

	/** A chunk the client loaded during the ritual: a guess waiting for it gets its ground, and the list takes what the world now shows. */
	void chunkLoaded(int chunkX, int chunkZ) {
		terrainCame = true;
		arrowTerrainCame = true;
		if (isEnabled() && hub.known() && chunksLoaded.size() < MOST_CHUNKS_WAITING) {
			chunksLoaded.addLast(HubBurrows.chunkKey(chunkX, chunkZ));
		}
	}

	/** After a chunk came: each guess whose column was not loaded when it was shown goes to its ground, once. */
	private void settleLoaded(ClientLevel level) {
		if (!terrainCame || core == null) {
			return;
		}
		terrainCame = false;
		List<DianaTargets.Target> gone = new ArrayList<>();
		for (DianaTargets.Target target : core.targets().all()) {
			if (target.guess() && target.waitsForGround && !target.stretch() && level.hasChunkAt(new BlockPos(target.block[0], target.block[1], target.block[2]))) {
				if (groundIn(level, target.block[0], target.block[2])) {
					core.targets().settle(target, onGround(level, target.block, target.exact));
				} else {
					gone.add(target);
				}
			}
		}
		for (DianaTargets.Target target : gone) {
			// its chunk came and shows no ground in the column: no burrow can be there
			nothing(target.source, target.use);
			double[] feet = DianaFeature.playerFeet();
			double dx = target.block[0] + 0.5 - feet[0];
			double dz = target.block[2] + 0.5 - feet[2];
			double ahead = AGAIN_AHEAD / Math.max(AGAIN_AHEAD, Math.hypot(dx, dz));
			useAgain(feet[0] + dx * ahead, feet[1] + 1.0, feet[2] + dz * ahead);
		}
	}

	/** @return whether a loaded column has ground a burrow can be on, at a height burrows lie at */
	private static boolean groundIn(ClientLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = BurrowRegion.highest(); y >= BurrowRegion.lowest(); y--) {
			if (BurrowGround.ground(level.getBlockState(pos.set(x, y, z))) && BurrowGround.open(level.getBlockState(pos.set(x, y + 1, z)))) {
				return true;
			}
		}
		return false;
	}

	/** @return a guess's block at the height its marker stands at ({@link BurrowGround#height}); the same block where its column is not loaded */
	static int[] onGround(ClientLevel level, int[] block, boolean exact) {
		BlockPos pos = new BlockPos(block[0], block[1], block[2]);
		if (level == null || !level.hasChunkAt(pos)) {
			return block;
		}
		int y = BurrowGround.height(new BurrowGround.Column() {
			@Override
			public boolean ground(int at) {
				return BurrowGround.ground(level.getBlockState(pos.atY(at)));
			}

			@Override
			public boolean open(int at) {
				return BurrowGround.open(level.getBlockState(pos.atY(at)));
			}

			@Override
			public boolean empty(int at) {
				return level.getBlockState(pos.atY(at)).isAir();
			}
		}, block[1], exact, BurrowRegion.lowest(), BurrowRegion.highest());
		return y == block[1] ? block : new int[] {block[0], y, block[2]};
	}

	/** Every tick: the list is asked for once, one loaded chunk is read again, and a changed list is written now and then. */
	private void keepHubList(ClientLevel level) {
		if (!hubAsked) {
			hubAsked = true;
			HubBurrows.loadLater(read -> hub = read);
		}
		Long chunk = chunksLoaded.pollFirst();
		if (chunk != null && level != null) {
			int chunkX = HubBurrows.chunkX(chunk);
			int chunkZ = HubBurrows.chunkZ(chunk);
			if (level.hasChunk(chunkX, chunkZ) && BurrowRegion.inBounds(chunkX << 4, chunkZ << 4)) {
				hub.update(chunkX, chunkZ, BURROW_LOWEST, BURROW_HIGHEST, (x, y, z) -> burrowable(level, x, y, z));
			}
		}
		if (++hubSaveTicks % HUB_SAVE_TICKS == 0) {
			hub.saveIfChanged();
		}
	}

	/** @return whether a place is known: its terrain is loaded, or the Hub's burrow list read its chunk */
	private boolean knownAt(ClientLevel level, int x, int y, int z) {
		return level != null && level.hasChunkAt(new BlockPos(x, y, z)) || hub.covers(x, z);
	}

	/** @return whether a block can hold a burrow: the world's where it is loaded (the world wins), else the Hub's list */
	private boolean burrowAt(ClientLevel level, int x, int y, int z) {
		return level != null && level.hasChunkAt(new BlockPos(x, y, z)) ? burrowable(level, x, y, z) : hub.has(x, y, z);
	}

	/** A burrow of the player's was dug: the arrow toward the next one comes now. */
	void dug(long now, boolean chainDone) {
		if (!chainDone) {
			newArrow(arrowReader.dug(now));
		}
	}

	/** Every tick while the ritual runs. */
	void tick(Minecraft client, long now) {
		if (!isEnabled() || client.player == null) {
			return;
		}
		Vec3 look = client.player.getLookAngle();
		spade.looked(new double[] {look.x, look.y, look.z});
		spade.tick(now);
		keepHubList(client.level);
		if (againAt != null && now - againSince > AGAIN_MILLIS) {
			againAt = null;
		}
		retryUnplaced(client.level);
		settleLoaded(client.level);
	}

	/**
	 * The blocks the arrow points at ({@link ArrowGuess}): in loaded terrain those that can hold a burrow, elsewhere by their place alone, looked at again
	 * when a chunk came. With none, no marker.
	 */
	private void followArrow(ClientLevel level, ArrowShape.Ray ray, int points, long use) {
		boolean[] unknown = new boolean[1];
		List<int[]> blocks = ArrowGuess.blocks(ray, ARROW_FROM, (x, y, z) -> {
			if (!BurrowRegion.contains(x, y, z)) {
				return false;
			}
			if (!knownAt(level, x, y, z)) {
				unknown[0] = true;
				return true;
			}
			return burrowAt(level, x, y, z);
		});
		forget(ARROW, use);
		if (core != null) {
			core.probe().arrow(use, ray, blocks, unknown[0]);
		}
		if (blocks.isEmpty()) {
			nothing(ARROW, use);
			arrowFailed(ray);
			return;
		}
		if (unknown[0]) {
			remember(new Unplaced(ARROW, use, null, -1, -1, ray, points));
		}
		int[] best = blocks.getFirst();
		DianaTargets.Target shown = show(ARROW, use, best, null, null, blocks.size() > 1 ? blocks : List.of(), true);
		int[] last = blocks.getLast();
		probe(ARROW, use, shown != null && shown.guess() ? shown.block : best, best, last, ArrowShape.score(ray, best), points);
	}

	/** An arrow that leads to no block a burrow can be on: the spade gives the guess, unless it did since the dig. */
	private void arrowFailed(ArrowShape.Ray ray) {
		if (System.currentTimeMillis() - guessedAt > ARROW_MILLIS) {
			double[] at = ray.at(AGAIN_AHEAD);
			useAgain(at[0], at[1] + 1.0, at[2]);
		}
	}

	/** The world as the spade's reader sees it: loaded terrain, else the Hub's burrow list where it knows the place. */
	private final class ClientWorld implements SpadeTrailReader.World {
		@Override
		public boolean known(int x, int y, int z) {
			return knownAt(Minecraft.getInstance().level, x, y, z);
		}

		@Override
		public boolean burrowable(int x, int y, int z) {
			return BurrowRegion.contains(x, y, z) && burrowAt(Minecraft.getInstance().level, x, y, z);
		}

		@Override
		public boolean possible(int x, int y, int z) {
			ClientLevel level = Minecraft.getInstance().level;
			return BurrowRegion.contains(x, y, z) && (level == null || !level.hasChunkAt(new BlockPos(x, y, z)) || groundIn(level, x, z));
		}

		@Override
		public boolean inHub(double x, double z) {
			return BurrowRegion.inBounds(x, z);
		}
	}

	/**
	 * The world under burrow particles. A block being dug is still the burrow's: the client shows it empty a moment, or as the iron block the server
	 * puts there during the dig (both read under burrow particles in the recorded clicks of 2026-12-02 to 05).
	 */
	private final class SeenGround implements DianaParticles.Ground {
		@Override
		public boolean known(int x, int y, int z) {
			return knownAt(Minecraft.getInstance().level, x, y, z);
		}

		@Override
		public boolean holds(int x, int y, int z) {
			ClientLevel level = Minecraft.getInstance().level;
			BlockPos pos = new BlockPos(x, y, z);
			if (level != null && level.hasChunkAt(pos)) {
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.is(Blocks.IRON_BLOCK)) {
					return true;
				}
			}
			return burrowAt(level, x, y, z);
		}
	}

	/** The spade's guesses into the targets, the debug tools and the lines waiting for their terrain. */
	private final class SpadeGuesses implements SpadeTrailReader.Guesses {
		@Override
		public void show(long use, int[] block, int[] near, int[] far, List<int[]> candidates, double score, int points, boolean rough) {
			forget(SPADE, use);
			boolean exact = !rough && candidates.isEmpty() && near == null && score <= SpadeExact.FITS;
			if (!exact && leftToTheArrow(use)) {
				return;
			}
			DianaTargets.Target shown = DianaGuessFeature.this.show(SPADE, use, block, near, far, candidates, exact);
			boolean guess = shown != null && shown.guess();
			if (guess) {
				shown.rough = rough;
			}
			probe(SPADE, use, guess ? shown.block : block, near, far, score, points);
		}

		@Override
		public void waitForTerrain(long use, SpadeCurve curve, int firstNote, int secondNote) {
			if (leftToTheArrow(use)) {
				return;
			}
			remember(new Unplaced(SPADE, use, curve, firstNote, secondNote, null, curve.size()));
		}

		/** @return whether an unsure guess of this use does not show, as the arrow before it knows the burrow ({@link DianaTargets#arrowKnows}) */
		private boolean leftToTheArrow(long use) {
			return core != null && core.targets().find(SPADE, use) == null && core.targets().arrowKnows(System.currentTimeMillis());
		}

		@Override
		public void nothing(long use) {
			DianaGuessFeature.this.nothing(SPADE, use);
		}

		@Override
		public void failed(long use, double x, double y, double z) {
			useAgain(x, y, z);
		}
	}

	/**
	 * Shows a guess on the ground of its column; where that is not loaded, at the height given until its chunk comes ({@link #settleLoaded}). Only the
	 * height changes: which column it is was decided before. A line's ends stay as they are.
	 *
	 * @param exact whether the trail fits this very block
	 * @return the guess shown, the burrow it turned out to be, or null
	 */
	private DianaTargets.Target show(String source, long use, int[] block, int[] near, int[] far, List<int[]> candidates, boolean exact) {
		if (core == null) {
			return null;
		}
		// an unsure guess's blocks are all ones that can hold a burrow, so on their ground already
		boolean place = candidates.isEmpty() && near == null;
		DianaTargets.Target own = core.targets().find(source, use);
		ClientLevel level = Minecraft.getInstance().level;
		boolean again = place && own != null && own.computed != null && java.util.Arrays.equals(own.computed, block);
		int[] at = again ? own.block : place ? onGround(level, block, exact) : block;
		boolean waits = again ? own.waitsForGround : place && (level == null || !level.hasChunkAt(new BlockPos(block[0], block[1], block[2])));
		DianaTargets.Target shown = core.targets().guess(source, use, at, near, far, candidates, System.currentTimeMillis(), true, exact);
		if (shown != null) {
			guessedAt = System.currentTimeMillis();
			againAt = null;
		}
		if (shown != null && shown.guess()) {
			shown.computed = place ? block : null;
			shown.waitsForGround = waits;
		}
		return shown;
	}

	/** Tells the debug tools what was guessed, while one listens. */
	private void probe(String source, long use, int[] block, int[] near, int[] far, double score, int points) {
		if (DebugHooks.ACTIVE && core != null) {
			core.probe().guess(source, use, block, near, far, score, points, DianaFeature.playerFeet());
		}
	}

	/** @return the world under burrow particles: loaded terrain, else the Hub's burrow list where it knows the place */
	DianaParticles.Ground ground() {
		return ground;
	}

	/** @return whether a block can hold a burrow ({@link BurrowGround#holdsBurrow}) */
	static boolean burrowable(ClientLevel level, int x, int y, int z) {
		BlockPos pos = new BlockPos(x, y, z);
		return BurrowGround.holdsBurrow(level.getBlockState(pos), level.getBlockState(pos.above()));
	}

	/** Leaving the ritual or the Hub, or the feature turned off: no trail or arrow is read on. */
	void leave() {
		spade.clear();
		chunksLoaded.clear();
		hub.saveIfChanged();
		unplaced.clear();
		againAt = null;
		arrowReader.clear();
	}

	/** The line to the nearest open target, through walls, with the level. */
	void drawLine(LevelRenderContext context, DianaTargets.Target nearest, int rgb) {
		if (!isEnabled() || !line.get() || nearest == null) {
			return;
		}
		submitLine(context, nearest.block[0] + 0.5, nearest.block[1] + 1.0, nearest.block[2] + 0.5, rgb, 0.0);
	}

	/**
	 * The line to a rare mob another player shared (2026-12-02, SBO's "Rare Mob Line"): with its own switch, whatever the other line's, and only from {@code fromBlocks} away.
	 */
	void drawLineTo(LevelRenderContext context, double x, double y, double z, int rgb, double fromBlocks) {
		submitLine(context, x, y, z, rgb, fromBlocks);
	}

	private void submitLine(LevelRenderContext context, double x, double y, double z, int rgb, double fromBlocks) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || fromBlocks > 0 && client.player.distanceToSqr(x, y, z) < fromBlocks * fromBlocks) {
			return;
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		Vec3 look = client.player.getViewVector(client.getDeltaTracker().getGameTimeDeltaPartialTick(false)).scale(LINE_START_BLOCKS);
		lineFromX = (float) look.x;
		lineFromY = (float) look.y;
		lineFromZ = (float) look.z;
		lineToX = (float) (x - camera.x);
		lineToY = (float) (y - camera.y);
		lineToZ = (float) (z - camera.z);
		// the color of the marker it points to (2026-11-28: its own color setting went)
		lineRgb = rgb & 0xFFFFFF;
		pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / REFERENCE_LINES;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SEE_THROUGH, drawLine);
	}

	private void drawLine(PoseStack.Pose pose, VertexConsumer consumer) {
		WaypointLook.line(pose, consumer, lineFromX, lineFromY, lineFromZ, lineToX, lineToY, lineToZ, lineRgb, LINE_OPACITY, pixelAngle, LINE_PIXELS);
	}
}
