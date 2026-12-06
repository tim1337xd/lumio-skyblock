package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ServerTicks;
import dev.tim1337.lumio.api.experimental.util.Sight;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.MarksDrawing;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.PuzzleMarks;
import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.BlazeDrawing;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.BlazeLook;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.BlazeOrder;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.QuizAnswers;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.QuizReader;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.TicTacToePuzzle;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.RoomPuzzles;
import dev.tim1337.lumio.skyblock.dungeon.puzzles.TeleportMazePuzzle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puzzle solvers, visual hints only: the player does every click. Three Weirdos: the truthful one's chest green, the others red. Quiz: the right
 * answer's plate green. Higher or Lower: the next three blazes to shoot outlined thick and faintly filled, each step in its own color, only where the
 * player sees them, with a line from each to the one after it in the color of the blaze it leads to, while both are in sight (see BlazeLook); no
 * numbers. The rules and the quiz answers follow Odin's solvers (BSD-3-Clause, see CREDITS.md). Each solver can be switched on or off; nothing runs outside its room.
 */
public class DungeonPuzzlesFeature extends AddonFeature {
	/** How strong the hints are. */
	public enum Style {
		SUBTLE("Subtle"), CLEAR("Clear");

		final String label;

		Style(String label) {
			this.label = label;
		}
	}

	private static final Pattern NPC = Pattern.compile("^\\[NPC] (\\w+): (.+)$");
	private static final List<Pattern> TRUTH = List.of(Pattern.compile("The reward is not in my chest!"),
		Pattern.compile("At least one of them is lying, and the reward is not in .+'s chest.?"),
		Pattern.compile("My chest doesn't have the reward. We are all telling the truth.?"), Pattern.compile("My chest has the reward and I'm telling the truth!"),
		Pattern.compile("The reward isn't in any of our chests.?"), Pattern.compile("Both of them are telling the truth. Also, .+ has the reward in their chest.?"));
	private static final String QUIZ_ANSWERS = "/assets/lumio-skyblock/skyblock/dungeon/quiz-answers.json";
	private static final String ORUO = "[STATUE] Oruo the Omniscient: ";
	private static final int[][] QUIZ_PLATES = {{20, 69, 6}, {15, 69, 9}, {10, 69, 6}};
	private static final int SCAN_TICKS = 5;
	/** How far from a Weirdo his chest may be, in blocks. */
	private static final int CHEST_REACH = 2;
	private static final int MOST_BLAZES = 10;

	private final Toggle weirdos = add(make().toggle("weirdos", Component.literal("Three Weirdos"), true), "Solvers");
	private final Toggle quiz = add(make().toggle("quiz", Component.literal("Quiz"), true), "Solvers");
	private final ColorChoice answerColor = add(make().color("answer_color", Component.literal("Quiz answer"), SystemColors.GREEN_RGB), "Colors");
	private final Toggle quizChat = add(make().toggle("quiz_chat", Component.literal("Quiz answer in chat"), true), "Hints",
		"Only you see it");
	private final Toggle blaze = add(make().toggle("blaze", Component.literal("Higher or Lower"), true), "Solvers");
	/** The colors of the blazes to shoot, one per step: the next, the one after it, the third. Fixed defaults: the colors carry the order. */
	private final ColorChoice blazeNextColor = add(make().color("blaze_next_color", Component.literal("Next blaze"), BlazeOrder.NEXT_RGB).ownColorOnly(),
		"Colors");
	private final ColorChoice blazeAfterColor = add(make().color("blaze_after_color", Component.literal("Blaze after it"), BlazeOrder.AFTER_RGB).ownColorOnly(),
		"Colors");
	private final ColorChoice blazeThirdColor = add(make().color("blaze_third_color", Component.literal("Third blaze"), BlazeOrder.THIRD_RGB).ownColorOnly(),
		"Colors");
	private final Choice<Style> style = add(make().choice("style", Component.literal("Style"), Style.CLEAR, value -> Component.literal(value.label)),
		"Hints");

	/** Boxes to draw, in the world: six numbers each, with a color. */
	private final PuzzleMarks marks = new PuzzleMarks();
	private final ColorChoice clickNow = add(make().color("click_now_color", Component.literal("Tic Tac Toe: click now"), SystemColors.GREEN_RGB).ownColorOnly(), "Colors");
	private final Toggle showNext = add(make().toggle("show_next", Component.literal("Tic Tac Toe: move after next"), true), "Hints",
		"Weaker: the likely next button");
	private final ColorChoice nextColor = add(make().color("next_color", Component.literal("Tic Tac Toe: after next"), SystemColors.ORANGE_RGB).ownColorOnly(), "Colors");
	private final List<RoomPuzzles.Entry> roomPuzzles = RoomPuzzles.create(new TicTacToePuzzle.Look() {
		@Override
		public int nowRgb() {
			return clickNow.get() & 0xFFFFFF;
		}

		@Override
		public boolean showNext() {
			return showNext.get();
		}

		@Override
		public int nextRgb() {
			return nextColor.get() & 0xFFFFFF;
		}
	});
	private final List<Toggle> roomSwitches = new ArrayList<>();
	/** The Weirdos' chests: the truthful one, and those that lied. */
	private int[] truthChest;
	private final List<int[]> wrongChests = new ArrayList<>();
	private QuizReader quizReader;
	/** How the blazes' order was decided last, and what was logged about them last, so the same is not logged every scan. */
	private BlazeOrder.Order blazeOrder;
	private String blazeLogged = "";
	/** Quiz questions the list did not know, logged once each (Debug). */
	private final java.util.Set<String> unknownQuestions = new java.util.HashSet<>();
	private static final int MOST_UNKNOWN = 32;
	private final boolean[] quizRight = new boolean[3];
	/** The blazes' entity ids in the order to shoot them, from the last scan; with {@code blazeEither} the first two are both orders' first. */
	private final int[] blazeMobs = new int[MOST_BLAZES];
	private int blazeMobCount;
	private boolean blazeEither;
	/** The blazes found in the last scan, to match each name tag with its blaze; and the marked ones of a frame. */
	private final List<Blaze> blazesSeen = new ArrayList<>();
	private final int[] blazesMarked = new int[BlazeOrder.STEPS];
	private final IntPredicate blazeAlive = DungeonPuzzlesFeature::blazeAlive;
	/** The fills of the marked blazes and the lines between them, laid out every frame from where the blazes are. */
	private final BlazeDrawing blazeMarks = new BlazeDrawing();
	private int ticks;
	private final MarksDrawing drawing = new MarksDrawing(marks);

	public DungeonPuzzlesFeature() {
		super("dungeon_puzzles", "Puzzles", "Hints for every puzzle. You do every click.", false);
		iconRgb(SystemColors.PURPLE_RGB);
		iconName("sparkle");
		summary("Solvers for room puzzles");
		for (RoomPuzzles.Entry entry : roomPuzzles) {
			Toggle solver = add(make().toggle(entry.key(), Component.literal(entry.label()), true), "Solvers");
			roomSwitches.add(solver);
			if (entry.solver() instanceof TicTacToePuzzle) {
				clickNow.visibleWhen(solver::get);
				showNext.visibleWhen(solver::get);
				nextColor.visibleWhen(() -> solver.get() && showNext.get());
			}
		}
		answerColor.visibleWhen(quiz::get);
		quizChat.visibleWhen(quiz::get);
		blazeNextColor.visibleWhen(blaze::get);
		blazeAfterColor.visibleWhen(blaze::get);
		blazeThirdColor.visibleWhen(blaze::get);
		ServerTicks.listen(() -> roomPuzzles.forEach(entry -> entry.solver().serverTick()));
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void serverLine(String line) {
				read(line);
			}

			@Override
			public void left() {
				truthChest = null;
				wrongChests.clear();
				if (quizReader != null) {
					quizReader.reset();
				}
				java.util.Arrays.fill(quizRight, false);
				blazeMobCount = 0;
				blazesSeen.clear();
				blazeOrder = null;
				blazeLogged = "";
				roomPuzzles.forEach(entry -> entry.solver().reset());
			}
		});
	}

	/**
	 * A teleport of the player by the server, after the game applied it: the Teleport Maze reads each one at once (2026-11-30: read a few times a
	 * second from how far the player had moved, walking fast counted as a teleport and the view was read after the player had turned), and its
	 * marks are laid out on the next tick.
	 */
	public void teleported(double fromX, double fromZ, LocalPlayer player, ClientboundPlayerPositionPacket packet) {
		if (!isEnabled() || !Dungeon.inClear() || CurrentRoom.data() == null) {
			return;
		}
		for (int i = 0; i < roomPuzzles.size(); i++) {
			if (roomSwitches.get(i).get() && roomPuzzles.get(i).solver() instanceof TeleportMazePuzzle maze && CurrentRoom.name().equals(maze.room())) {
				boolean pitchKept = packet.relatives().contains(Relative.X_ROT);
				String sent = DebugHooks.ACTIVE ? "packet yaw " + packet.change().yRot() + (packet.relatives().contains(Relative.Y_ROT) ? " relative" : "") + ", pitch "
					+ packet.change().xRot() + (pitchKept ? " relative" : "") : "";
				maze.teleported(fromX, fromZ, player.getX(), player.getY(), player.getZ(), player.getYRot(), pitchKept ? 0f : packet.change().xRot(), sent);
				// the marks follow on the very next tick, not up to a quarter second later
				ticks = -1;
			}
		}
	}

	/** For debug tools: what the Teleport Maze solver knows and marks ({@link TeleportMazePuzzle#debugLines}). */
	public List<String> mazeLines() {
		for (RoomPuzzles.Entry entry : roomPuzzles) {
			if (entry.solver() instanceof TeleportMazePuzzle maze) {
				return maze.debugLines();
			}
		}
		return List.of();
	}

	/** A block the player used: a lever of the Water Board, a box of the Boulder. */
	public void used(net.minecraft.core.BlockPos pos) {
		if (!isEnabled() || CurrentRoom.data() == null) {
			return;
		}
		for (int i = 0; i < roomPuzzles.size(); i++) {
			if (roomSwitches.get(i).get() && CurrentRoom.name().equals(roomPuzzles.get(i).solver().room())) {
				roomPuzzles.get(i).solver().used(pos);
			}
		}
	}

	private void read(String line) {
		if (!isEnabled()) {
			return;
		}
		// the Quiz is read from the chat alone, in any room: Oruo's lines reach every player of the run, and the answer is said in chat; the mark on
		// the option stays in the Quiz room (2026-11-30: read only in that room or before the map told the room, the answer never came while the
		// player was a room away)
		if (quiz.get()) {
			for (String part : line.split("\n")) {
				quizLine(part);
			}
		}
		if (CurrentRoom.data() == null) {
			return;
		}
		String room = CurrentRoom.name();
		if (weirdos.get() && room.equals("Three Weirdos")) {
			Matcher npc = NPC.matcher(line);
			if (npc.matches()) {
				weirdo(npc.group(1), npc.group(2));
			}
		}
	}

	/** A Weirdo spoke: the one telling the truth has the reward's chest beside him, one block on in the room. */
	private void weirdo(String name, String said) {
		boolean truth = false;
		for (Pattern pattern : TRUTH) {
			truth |= pattern.matcher(said).matches();
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof ArmorStand stand && stand.getName().getString().equals(name)) {
				int[] chest = chestBeside(client, stand);
				if (chest == null) {
					return;
				}
				if (truth) {
					truthChest = chest;
				} else {
					wrongChests.add(chest);
				}
				return;
			}
		}
	}

	/** @return the chest each Weirdo stands at: the nearest chest a step or two from him, or null */
	private static int[] chestBeside(Minecraft client, Entity weirdo) {
		BlockPos feet = weirdo.blockPosition();
		int[] nearest = null;
		double nearestSq = Double.MAX_VALUE;
		for (BlockPos at : BlockPos.betweenClosed(feet.offset(-CHEST_REACH, -1, -CHEST_REACH), feet.offset(CHEST_REACH, 1, CHEST_REACH))) {
			if (client.level.getBlockState(at).is(Blocks.CHEST)) {
				double distanceSq = at.distToCenterSqr(weirdo.position());
				if (distanceSq < nearestSq) {
					nearestSq = distanceSq;
					nearest = new int[] {at.getX(), at.getY(), at.getZ()};
				}
			}
		}
		return nearest;
	}

	private void quizLine(String line) {
		if (line.startsWith(ORUO) && line.contains("answered Question #")) {
			java.util.Arrays.fill(quizRight, false);
		}
		if (quizReader == null) {
			quizReader = new QuizReader(loadAnswers());
		}
		QuizReader.Result result = quizReader.read(line, System.currentTimeMillis() / 1000L);
		if (result == null) {
			return;
		}
		java.util.Arrays.fill(quizRight, false);
		if (result.kind() == QuizReader.Kind.ANSWER) {
			quizRight[result.option()] = true;
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Quiz: \"{}\": {} {} (room {})", result.question(), QuizAnswers.LETTERS[result.option()], result.text(),
					CurrentRoom.data() == null ? "not known" : CurrentRoom.name());
			}
			if (quizChat.get()) {
				LumioChat.info(Component.literal("Quiz: " + QuizAnswers.LETTERS[result.option()] + " " + result.text()));
			}
			return;
		}
		if (quizChat.get()) {
			LumioChat.info(Component.literal("Quiz: no answer known for this question"));
		}
		if (DebugHooks.ACTIVE && unknownQuestions.size() < MOST_UNKNOWN && unknownQuestions.add(result.question())) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Quiz: no answer for \"{}\": {}", result.question(),
				result.known() ? "on the list, but none of the options was one of its answers" : "not on the list");
		}
	}

	private static Map<String, List<String>> loadAnswers() {
		Map<String, List<String>> map = new HashMap<>();
		try (InputStream in = DungeonPuzzlesFeature.class.getResourceAsStream(QUIZ_ANSWERS)) {
			if (in != null) {
				JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
					List<String> list = new ArrayList<>();
					entry.getValue().getAsJsonArray().forEach(answer -> list.add(answer.getAsString()));
					map.put(entry.getKey(), list);
				}
			}
		} catch (Exception e) {
			Logs.warn("Could not read the quiz answers", e);
		}
		return map;
	}

	/** Nothing stays marked once the tick is off ({@link FeatureGuard}). */
	public void clear() {
		marks.clear();
		blazeMobCount = 0;
	}

	/** Finds the blazes of Higher or Lower and lays out the boxes, a few times a second. */
	public void tick(Minecraft client) {
		if (++ticks % SCAN_TICKS != 0) {
			return;
		}
		marks.clear();
		blazeMobCount = 0;
		if (!isEnabled() || !Dungeon.inClear() || client.level == null || client.player == null) {
			return;
		}
		// Higher or Lower needs no room data: its blazes are known by their name tags, and without the room's name their height tells the order
		String known = CurrentRoom.data() == null ? null : CurrentRoom.name();
		if (blaze.get() && (known == null || BlazeOrder.puzzleRoom(known))) {
			findBlazes(client, known);
		} else if (blaze.get()) {
			logBlazes("not in a room of Higher or Lower (" + known + ")");
		}
		if (known == null) {
			return;
		}
		String room = known;
		if (weirdos.get() && room.equals("Three Weirdos")) {
			if (truthChest != null) {
				box(truthChest, SystemColors.GREEN);
			}
			for (int[] chest : wrongChests) {
				box(chest, SystemColors.RED);
			}
		}
		if (quiz.get() && room.equals("Quiz")) {
			for (int i = 0; i < QUIZ_PLATES.length; i++) {
				if (quizRight[i]) {
					// the whole floor block under the right answer's plate, filled and outlined, and a beam from it seen across the room
					int[] floor = CurrentRoom.toWorld(QUIZ_PLATES[i][0], QUIZ_PLATES[i][1] - 1, QUIZ_PLATES[i][2]);
					int rgb = answerColor.get() & 0xFFFFFF;
					marks.block(floor, rgb, true);
					marks.beam(new int[] {floor[0], floor[1] + 1, floor[2]}, rgb);
				}
			}
		}
		for (int i = 0; i < roomPuzzles.size(); i++) {
			RoomPuzzles.Entry entry = roomPuzzles.get(i);
			if (roomSwitches.get(i).get() && room.equals(entry.solver().room())) {
				entry.solver().tick(client, marks);
			}
		}
	}

	/**
	 * Finds the blazes by their name tags, orders them (see {@link BlazeOrder}) and keeps the blaze of each tag in that order; the outlines and
	 * lines are worked out from it every frame, among the blazes still alive, so a blaze that dies drops out at once.
	 *
	 * @param room the room's name, or null while the map has not told it
	 */
	private void findBlazes(Minecraft client, String room) {
		List<BlazeOrder.Blaze> found = new ArrayList<>();
		blazesSeen.clear();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof Blaze mob) {
				if (!mob.isDeadOrDying()) {
					blazesSeen.add(mob);
				}
			} else if (found.size() < MOST_BLAZES && entity instanceof ArmorStand stand && stand.hasCustomName() && !stand.isDeadOrDying()) {
				long health = BlazeOrder.health(stand.getCustomName().getString());
				if (health >= 0) {
					found.add(new BlazeOrder.Blaze(stand.getId(), health, stand.getY()));
				}
			}
		}
		blazeOrder = BlazeOrder.order(found, room, client.player.getY());
		if (blazeOrder == null) {
			blazesSeen.clear();
			logBlazes(room == null ? "the room is not known, and no blaze's name tag is in reach" : room + ": no blaze's name tag is in reach (not loaded, or all dead)");
			return;
		}
		blazeEither = blazeOrder.by() == BlazeOrder.By.UNKNOWN && blazeOrder.other() != null;
		if (blazeEither) {
			// the room could not be told: only the first blaze of each order, both in the color of the next one
			addBlazeOf(client, blazeOrder.blazes().getFirst().id());
			addBlazeOf(client, blazeOrder.other().id());
		} else {
			for (BlazeOrder.Blaze each : blazeOrder.blazes()) {
				addBlazeOf(client, each.id());
			}
		}
		// the entities are only needed to match the tags; the order keeps their ids
		blazesSeen.clear();
		if (DebugHooks.ACTIVE) {
			StringBuilder order = new StringBuilder();
			for (BlazeOrder.Blaze each : blazeOrder.blazes()) {
				order.append(order.isEmpty() ? "" : ", ").append(each.health());
			}
			logBlazes((room == null ? "room not known" : room) + ", " + found.size() + " blazes, " + (blazeOrder.highestFirst() ? "highest first" : "lowest first")
				+ " by " + blazeOrder.by() + ": " + order + "; target " + blazeOrder.blazes().getFirst().health() + (blazeEither ? " or " + blazeOrder.other().health() : "")
				+ "; " + blazeMobCount + " of " + found.size() + " tags matched with their blaze");
		}
	}

	/** Adds the blaze under a name tag to the order: the entity spawned just before its tag, else the nearest blaze under the tag. */
	private void addBlazeOf(Minecraft client, int tagId) {
		if (!(client.level.getEntity(tagId) instanceof ArmorStand tag)) {
			return;
		}
		Blaze mob = client.level.getEntity(tagId - 1) instanceof Blaze before && under(tag, before) ? before : nearestUnder(tag);
		if (mob != null && blazeMobCount < blazeMobs.length) {
			blazeMobs[blazeMobCount++] = mob.getId();
		}
	}

	/** @return the blaze of the last scan nearest under a name tag, or null */
	private Blaze nearestUnder(ArmorStand tag) {
		Blaze nearest = null;
		double nearestSq = Double.MAX_VALUE;
		for (Blaze each : blazesSeen) {
			double distanceSq = each.distanceToSqr(tag);
			if (under(tag, each) && distanceSq < nearestSq) {
				nearestSq = distanceSq;
				nearest = each;
			}
		}
		return nearest;
	}

	/** @return whether a blaze stands under a name tag: about the same place, a little lower */
	private static boolean under(ArmorStand tag, Blaze mob) {
		double below = tag.getY() - mob.getY();
		return Math.abs(tag.getX() - mob.getX()) <= TAG_REACH_BLOCKS && Math.abs(tag.getZ() - mob.getZ()) <= TAG_REACH_BLOCKS && below >= 0
			&& below <= TAG_ABOVE_BLOCKS;
	}

	/** @return whether a blaze of the order is still there and alive */
	private static boolean blazeAlive(int id) {
		Minecraft client = Minecraft.getInstance();
		return client.level != null && client.level.getEntity(id) instanceof Blaze mob && !mob.isDeadOrDying() && !mob.isRemoved();
	}

	/** @return the step of a blaze in the order (0 for the one to shoot next), or -1 when it is not marked */
	private int blazeStep(Entity entity) {
		if (blazeMobCount == 0 || !(entity instanceof Blaze) || !blaze.get() || !isEnabled()) {
			return -1;
		}
		return BlazeOrder.step(blazeMobs, blazeMobCount, entity.getId(), blazeEither, blazeAlive);
	}

	/**
	 * @return whether a blaze of Higher or Lower is outlined now: one of the next three to shoot, alive. Lumio's own outline is drawn only where the
	 *         player sees the blaze, never through walls.
	 */
	public boolean glows(Entity entity) {
		return blazeStep(entity) >= 0;
	}

	/** @return the outline color of a blaze: its step's color, as 0xRRGGBB; -1 for one that is not outlined */
	public int color(Entity entity) {
		int step = blazeStep(entity);
		return step < 0 ? -1 : BlazeOrder.color(step, blazeNextColor.get() & 0xFFFFFF, blazeAfterColor.get() & 0xFFFFFF, blazeThirdColor.get() & 0xFFFFFF);
	}

	/** With the debug probe: what the Higher or Lower solver sees, said once per change, also every reason for showing nothing. */
	private void logBlazes(String what) {
		if (DebugHooks.ACTIVE && !what.equals(blazeLogged)) {
			blazeLogged = what;
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Higher or Lower: {}", what);
		}
	}

	/** How far a blaze may stand beside its name tag, and how far below it, in blocks. */
	private static final double TAG_REACH_BLOCKS = 1.0;
	private static final double TAG_ABOVE_BLOCKS = 3.5;
	/** @return the width of the blazes' outline, in real screen pixels (see {@link BlazeLook}: the same look at every resolution) */
	public float outlineWidth() {
		return BlazeLook.screenPixels(BlazeLook.OUTLINE_PIXELS, Minecraft.getInstance().getWindow().getHeight());
	}

	/** @return how far the soft glow reaches beyond the blazes' outline, in real screen pixels */
	public float outlineGlow() {
		return BlazeLook.screenPixels(BlazeLook.OUTLINE_GLOW_PIXELS, Minecraft.getInstance().getWindow().getHeight());
	}

	private void box(int[] at, int argb) {
		marks.block(at, argb & 0xFFFFFF, true);
	}

	/** Draws the boxes and lines with the world, hidden by walls. */
	public void draw(LevelRenderContext context) {
		drawing.draw(context, style.get() == Style.CLEAR ? 0.35f : 0.18f);
		layOutBlazeMarks();
		blazeMarks.draw(context);
	}

	/**
	 * The marked blazes' fills and the lines from each to the one after it, from where they are drawn this frame, so they follow the blazes. Each
	 * blaze is looked at once: its fill shows only while the player sees it, and a line only between two blazes the player sees (stricter than the
	 * depth test alone: a line never leads to a blaze behind a wall). Without a known order (both firsts marked) there is neither fill nor line.
	 */
	private void layOutBlazeMarks() {
		blazeMarks.clear();
		Minecraft client = Minecraft.getInstance();
		if (blazeMobCount == 0 || client.level == null || !blaze.get() || !isEnabled()) {
			return;
		}
		int marked = BlazeOrder.marked(blazeMobs, blazeMobCount, blazeEither, blazeAlive, blazesMarked);
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int next = blazeNextColor.get() & 0xFFFFFF;
		int after = blazeAfterColor.get() & 0xFFFFFF;
		int third = blazeThirdColor.get() & 0xFFFFFF;
		boolean gradient = BlazeLook.gradientLine();
		for (int step = 0; step < marked; step++) {
			Entity mob = client.level.getEntity(blazesMarked[step]);
			if (mob == null) {
				// a gap: the next one starts a new line
				blazeMarks.add(0, 0, 0, 0, 0, 0, 0, 0, 0f, false);
				continue;
			}
			// the box where the blaze is drawn this frame: between its last two ticks, as the game draws it
			AABB box = mob.getBoundingBox();
			double dx = Mth.lerp(partial, mob.xo, mob.getX()) - mob.getX();
			double dy = Mth.lerp(partial, mob.yo, mob.getY()) - mob.getY();
			double dz = Mth.lerp(partial, mob.zo, mob.getZ()) - mob.getZ();
			int rgb = BlazeOrder.color(step, next, after, third);
			int start = step == 0 ? rgb : BlazeLook.pieceStartRgb(step, gradient, next, after, third);
			blazeMarks.add(box.minX + dx, box.minY + dy, box.minZ + dz, box.maxX + dx, box.maxY + dy, box.maxZ + dz, rgb, start, BlazeLook.fillOpacity(step),
				Sight.visible(client, mob));
		}
	}

	/** The labels, with the HUD: the solvers' labels (the Water Board's timers). Higher or Lower shows no numbers, only its colors. */
	public void drawLabels(GuiGraphicsExtractor graphics, DeltaTracker tracker) {
		drawing.drawLabels(graphics);
	}
}
