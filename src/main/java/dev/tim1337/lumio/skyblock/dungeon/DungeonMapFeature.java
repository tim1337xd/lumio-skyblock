package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.skyblock.hud.MapLabels;
import dev.tim1337.lumio.skyblock.hud.MapMarker;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;

import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * The dungeon map as a HUD panel, without a header: the map is the panel. It shows what the game's own map item shows (the rooms found so far, their
 * kinds, doors and checkmarks), each room as one connected shape with soft corners, the names of rooms the player was in, their secrets, and the
 * players. It never reads the world to show more than the map: unopened rooms are dimmed with a "?", and space not on the map stays empty.
 */
public class DungeonMapFeature extends AddonPanel {
	/** Which rooms are named. */
	public enum RoomNames {
		OFF("Off"), PUZZLES("Puzzles"), ALL("All");

		final String label;

		RoomNames(String label) {
			this.label = label;
		}
	}

	/** When the players have a name tag: only while the leap menu is open (to pick whom to leap to), always, or never. */
	public enum PlayerNames {
		LEAP("Only in leap menu"), ALWAYS("Always"), OFF("Off");

		final String label;

		PlayerNames(String label) {
			this.label = label;
		}
	}

	/** How the teammates are shown: their own face, or an arrow in their class color. */
	public enum Teammates {
		HEADS("Heads"), ARROWS("Arrows");

		final String label;

		Teammates(String label) {
			this.label = label;
		}
	}

	/** How rooms seen on the map but not entered look. */
	public enum Unopened {
		DIM("Dim + ?"), HIDDEN("Hidden");

		final String label;

		Unopened(String label) {
			this.label = label;
		}
	}

	private static final int PAD = PanelKit.PAD;
	private static final int READ_TICKS = 5;
	private static final int HOTBAR_MAP_SLOT = 8;
	/** GUI pixels per map pixel at size 1. */
	private static final float BASE_SCALE = 1.25f;
	/** The map's gap between two rooms, in map pixels. */
	private static final int GAP = 4;
	/** A room's corner radius, as a share of a tile. */
	private static final float CORNER = 0.16f;
	/** The checkmark's size, as a share of a tile. */
	private static final float CHECK = 0.62f;
	/** How tall a bold "?" is at text scale 1, the drop of the marks' soft shadow (a share of their size), and its color. */
	private static final float QUESTION_HEIGHT = 7f;
	private static final float SHADOW_DROP = 0.07f;
	private static final float QUESTION_LINE = 1.25f;
	private static final int MARK_SHADOW = 0x59000000;
	/** Below these tile sizes in GUI pixels, names, secret chips and name tags leave on their own. */
	private static final float NAMES_FROM = 18f;
	private static final float CHIPS_FROM = 15f;
	private static final float TAGS_FROM = 12f;
	/** A room name's text scale, and the smallest it may shrink to before it wraps. */
	private static final float NAME_SCALE = TextScale.SMALL * 0.8f;
	private static final float NAME_SMALLEST = TextScale.SMALL * 0.6f;
	private static final float CHIP_SCALE = TextScale.SMALL * 0.62f;
	/** The secrets count follows the map's size: its scale at this tile size, how far it may grow or shrink, and the smallest still readable. */
	private static final float CHIP_TILE = 20f;
	private static final float CHIP_MOST = 1.6f;
	private static final float CHIP_LEAST = 0.8f;
	/** The mark and the count in one tile: the margin to its edges, the gap between them, and the smallest the mark shrinks to (a share of the tile). */
	private static final float STACK_MARGIN = 1f;
	private static final float STACK_GAP = 0.5f;
	private static final float CHECK_LEAST = 0.4f;
	private static final float TAG_SCALE = TextScale.SMALL * 0.62f;
	/** The player names of configs from before: Team and All are shown always now. */
	private static final String NAMES_KEY = "player_names";
	private static final java.util.Set<String> OLD_ALWAYS = java.util.Set.of("TEAM", "ALL");
	/** A rotated map is drawn smaller, so its corners stay inside the panel. */
	private static final float ROTATED_FIT = 0.7f;
	private static final float DEGREES_PER_ROTATION_STEP = 22.5f;
	private static final int WITHER_DOOR = 0xFF0E0E10;
	private static final int WITHER_EDGE = 0xFF5A5A60;
	private static final int TAG_BACKGROUND = 0xD0141416;
	/** The secrets count's outline: its color, and the offsets it is drawn at around the text (x, y pairs, in GUI pixels). */
	private static final int SECRETS_OUTLINE = 0xD0101012;
	private static final float[] OUTLINE_STEPS = {-0.6f, 0f, 0.6f, 0f, 0f, -0.6f, 0f, 0.6f};
	// the sample map: where the game starts its grid, a room, the gap between rooms, and a door across it
	private static final int SAMPLE_START = 5;
	private static final int SAMPLE_ROOM = 16;
	private static final int SAMPLE_GAP = 4;
	private static final int SAMPLE_STEP = SAMPLE_ROOM + SAMPLE_GAP;
	private static final int SAMPLE_DOOR = 4;
	private static final int SAMPLE_DOOR_FROM = 6;

	/** Its own range, narrower than the panels' (0.5 to 2): a map smaller than this has unreadable rooms, a larger one covers the view. */
	private final Slider size = add(make().slider("size", Component.literal("Size"), 1f, 0.6f, 1.6f, 2).percent(), "General");
	private final Choice<RoomNames> roomNames = add(make().choice("room_name_show", Component.literal("Room names"), RoomNames.PUZZLES,
		value -> Component.literal(value.label), Choice.Style.SEGMENTED), "General");
	private final Choice<Teammates> teammates = add(make().choice("teammates", Component.literal("Teammates"), Teammates.HEADS,
		value -> Component.literal(value.label), Choice.Style.SEGMENTED), "General");
	private final Choice<PlayerNames> playerNames = add(make().choice("player_names", Component.literal("Player names"), PlayerNames.LEAP,
		value -> Component.literal(value.label), Choice.Style.SEGMENTED), "General");
	private final Toggle secrets = add(make().toggle("room_secrets", Component.literal("Secrets per room"), true), "General",
		"Found / total in rooms you were in");
	private final Toggle countOverCheck = add(make().toggle("count_over_check", Component.literal("Count in small rooms"), false),
		"General", "Where a room is too small for both");
	private final Choice<Unopened> unopened = add(make().choice("unopened", Component.literal("Unopened rooms"), Unopened.DIM,
		value -> Component.literal(value.label), Choice.Style.SEGMENTED), "General");
	private final Toggle background = add(make().toggle("background", Component.literal("Background"), true), "Look");
	private final Toggle rotate = add(make().toggle("rotate", Component.literal("Rotate with player"), false), "Look");

	/** The run's map, the map it is read from and its grid; forgotten when the run is left. */
	private final MapRun run = new MapRun();
	private final DungeonMapData map = run.map;
	private final MapSource source = run.source;
	/** For the debug log: whether the map's first read of the run was told already. */
	private boolean sourceNoted;
	/** The names of the rooms the player was in this run, by tile, and whether each is a puzzle. */
	private final String[] tileNames = new String[DungeonMapData.GRID * DungeonMapData.GRID];
	private final boolean[] tilePuzzle = new boolean[DungeonMapData.GRID * DungeonMapData.GRID];
	/** The secrets found and in all of each discovered room, by tile; -1 while not known. What the map shows of them is {@link RoomSecrets}' rule. */
	private final int[] secretsFound = new int[DungeonMapData.GRID * DungeonMapData.GRID];
	private final int[] secretsTotal = new int[DungeonMapData.GRID * DungeonMapData.GRID];
	/** Each room's count as last drawn ("3/5"), by the room's first tile, with what it was made from: made anew only when that changes. */
	private final String[] countTexts = new String[DungeonMapData.GRID * DungeonMapData.GRID];
	private final int[] countFound = new int[DungeonMapData.GRID * DungeonMapData.GRID];
	private final int[] countTotal = new int[DungeonMapData.GRID * DungeonMapData.GRID];
	private final DungeonMapData.Check[] countCheck = new DungeonMapData.Check[DungeonMapData.GRID * DungeonMapData.GRID];
	/** A room's secrets as {@link #roomSecrets} found them over its tiles: our count and its total, -1 where not known. */
	private int roomFound;
	private int roomTotal;
	/** The other players' places on the map, in map pixels, their facing in degrees, and who they are; filled from the map's markers. */
	private final float[] markerX = new float[Dungeon.MOST_PLAYERS];
	private final float[] markerY = new float[Dungeon.MOST_PLAYERS];
	private final float[] markerYaw = new float[Dungeon.MOST_PLAYERS];
	private final DungeonPlayer[] markerPlayer = new DungeonPlayer[Dungeon.MOST_PLAYERS];
	private final net.minecraft.world.entity.player.PlayerSkin[] markerSkin = new net.minecraft.world.entity.player.PlayerSkin[Dungeon.MOST_PLAYERS];
	private int markerCount;
	private int ticks;
	/** For the debug log only: how long a room takes to show after it was entered, and the game's map item as last seen. */
	private final MapDelay delay = new MapDelay();
	private int mapItemHash;
	/** The tile the player stood on at the last read of the map. */
	private int readForTile = -1;
	private final RoomNameFit nameFit = new RoomNameFit();
	/** The names on their rooms' top edges while a marker covers their usual place (see {@link NameShift}), fitted there on their own. */
	private final NameShift nameShift = new NameShift();
	private final RoomNameFit topNameFit = new RoomNameFit();
	/** Whether the names' places were last decided for the live map or the sample, so the one never carries over to the other. */
	private boolean shiftLive;
	/** This frame's time, and the markers that may cover a name: their middles and how far each reaches, in panel pixels. */
	private long frameMillis;
	private final float[] coverX = new float[Dungeon.MOST_PLAYERS + 1];
	private final float[] coverY = new float[Dungeon.MOST_PLAYERS + 1];
	private final float[] coverReach = new float[Dungeon.MOST_PLAYERS + 1];
	private int coverCount;
	/**
	 * What the map draws from its rooms alone, worked out again only when they changed (see {@link MapSnapshot}): each tile's color, the color of its
	 * plain doors, and the rectangle each room's mark and name are centered on (see {@link MapMarks#markRect}), by the room's first tile.
	 */
	private final MapSnapshot drawnRooms = new MapSnapshot();
	private final int[] tileColors = new int[DungeonMapData.GRID * DungeonMapData.GRID];
	private final int[] doorColors = new int[DungeonMapData.GRID * DungeonMapData.GRID];
	private final int[][] markRects = new int[DungeonMapData.GRID * DungeonMapData.GRID][4];
	private final boolean[] hasMarkRect = new boolean[DungeonMapData.GRID * DungeonMapData.GRID];
	private static final DungeonMapData SAMPLE = sample();
	/**
	 * The sample's names, secrets and players, as in the mockup. Its secrets show the count's rule: the green room top left counts as full though
	 * its own count is lower, the white rooms keep theirs, and the green and white rooms in the middle without a known total show none.
	 */
	private static final Map<Integer, String> SAMPLE_NAMES = Map.of(20, "Water Board", 33, "Ice Path", 26, "Blue Skulls");
	private static final Map<Integer, int[]> SAMPLE_SECRETS = Map.of(0, new int[] {2, 4}, 7, new int[] {5, 7}, 10, new int[] {1, 3}, 16,
		new int[] {4, 6}, 18, new int[] {3, 5}, 25, new int[] {1, 2}, 27, new int[] {2, 2}, 30, new int[] {2, 2});
	private static final float[][] SAMPLE_PLAYERS = {{38, 33, 210}, {96, 28, 160}, {98, 68, 300}, {14, 92, 20}};
	private static final String[] SAMPLE_PLAYER_NAMES = {"", "Kiwi", "Rae", "Nox"};
	private static final DungeonClass[] SAMPLE_CLASSES = {DungeonClass.NONE, DungeonClass.MAGE, DungeonClass.BERSERK, DungeonClass.TANK};

	public DungeonMapFeature() {
		super("dungeon_map", "Map", "The game's map, drawn clean. Nothing more.", false, Anchor.LEFT, false, 8f, 8f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, false, 4f, 121f, 0.6f);
		iconRgb(SystemColors.TEAL_RGB);
		iconName("map");
		summary("Rooms the game map shows");
		lookIn("Look");
		countOverCheck.visibleWhen(secrets::get);
		offerNoBackground();
		java.util.Arrays.fill(secretsFound, -1);
		java.util.Arrays.fill(secretsTotal, -1);
		java.util.Arrays.fill(countFound, Integer.MIN_VALUE);
		Dungeon.listen(run);
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void left() {
				sourceNoted = false;
				delay.reset();
				java.util.Arrays.fill(tileNames, null);
				java.util.Arrays.fill(tilePuzzle, false);
				java.util.Arrays.fill(secretsFound, -1);
				java.util.Arrays.fill(secretsTotal, -1);
				markerCount = 0;
				markerShown.clear();
				nameShift.reset();
				mapItemHash = 0;
				readForTile = -1;
				fairyDoorsNoted = "";
			}
		});
	}

	/**
	 * The sample in the HUD editor, as in the mockup: a whole floor drawn the way the game's map draws it, with rooms of every shape joined across
	 * their gaps, doors (a wither door and the blood door among them), white and green checks and unopened rooms, read like a real map.
	 */
	private static DungeonMapData sample() {
		String[] layout = {"aobbpr", "accydd", "acckef", "ggmnef", "ghhqe.", "ijlu.."};
		Map<Character, Integer> colors = Map.ofEntries(Map.entry('a', 63), Map.entry('o', 62), Map.entry('b', 85), Map.entry('p', 66),
			Map.entry('r', 18), Map.entry('c', 63), Map.entry('y', 74), Map.entry('d', 63), Map.entry('k', 82), Map.entry('e', 63), Map.entry('f', 85),
			Map.entry('g', 63), Map.entry('m', 66), Map.entry('n', 63), Map.entry('h', 63), Map.entry('q', 63), Map.entry('i', 63), Map.entry('j', 30),
			Map.entry('l', 63), Map.entry('u', 66));
		String green = "akqi";
		String unopened = "bfpr";
		byte[] map = new byte[DungeonMapData.SIZE * DungeonMapData.SIZE];
		java.util.Set<Character> checked = new java.util.HashSet<>();
		for (int row = 0; row < DungeonMapData.GRID; row++) {
			for (int column = 0; column < DungeonMapData.GRID; column++) {
				char room = layout[row].charAt(column);
				if (room == '.') {
					continue;
				}
				byte color = (byte) (int) colors.get(room);
				int x = SAMPLE_START + column * SAMPLE_STEP;
				int y = SAMPLE_START + row * SAMPLE_STEP;
				boolean east = column + 1 < DungeonMapData.GRID && layout[row].charAt(column + 1) == room;
				boolean south = row + 1 < DungeonMapData.GRID && layout[row + 1].charAt(column) == room;
				boolean corner = east && south && layout[row + 1].charAt(column + 1) == room;
				fill(map, x, y, SAMPLE_ROOM + (east ? SAMPLE_GAP : 0), SAMPLE_ROOM + (south ? SAMPLE_GAP : 0), color);
				if (corner) {
					fill(map, x + SAMPLE_ROOM, y + SAMPLE_ROOM, SAMPLE_GAP, SAMPLE_GAP, color);
				}
				// a door to each different room east and south: the blood door red, one wither door, the rest in the room's color
				if (column + 1 < DungeonMapData.GRID && !east && layout[row].charAt(column + 1) != '.') {
					fill(map, x + SAMPLE_ROOM, y + SAMPLE_DOOR_FROM, SAMPLE_GAP, SAMPLE_DOOR, doorColor(room, layout[row].charAt(column + 1)));
				}
				if (row + 1 < DungeonMapData.GRID && !south && layout[row + 1].charAt(column) != '.') {
					fill(map, x + SAMPLE_DOOR_FROM, y + SAMPLE_ROOM, SAMPLE_DOOR, SAMPLE_GAP, doorColor(room, layout[row + 1].charAt(column)));
				}
				if (checked.add(room)) {
					byte check = unopened.indexOf(room) >= 0 ? (byte) 119 : green.indexOf(room) >= 0 && room != 'j' ? (byte) 30 : (byte) 34;
					map[x + SAMPLE_ROOM / 2 + (y + SAMPLE_ROOM / 2) * DungeonMapData.SIZE] = check;
				}
			}
		}
		DungeonMapData sample = new DungeonMapData();
		sample.read(map);
		return sample;
	}

	private static byte doorColor(char room, char other) {
		if (room == 'r' || other == 'r') {
			return 18;
		}
		return room == 'c' && other == 'y' ? (byte) 119 : (byte) 63;
	}

	private static void fill(byte[] map, int x, int y, int width, int height, byte color) {
		for (int row = y; row < y + height; row++) {
			java.util.Arrays.fill(map, x + row * DungeonMapData.SIZE, x + width + row * DungeonMapData.SIZE, color);
		}
	}


	@Override
	public void prepare(Minecraft client) {
		readMap(client);
		readThisFrame = true;
		if (isEnabled() && Dungeon.inClear() && client.player != null && client.level != null) {
			MapItemSavedData data = mapItem(client);
			if (data != null) {
				readMarkers(client, data);
			}
		}
	}

	/** Whether the panel took in the map item in this frame, for the world's drawing that follows it. */
	private boolean readThisFrame;

	/**
	 * For the door highlight's drawing with the world, once per frame. The HUD is made before the world is drawn in a frame (the game extracts
	 * the level and the GUI, then renders), so the panel has read the game's map item already and the outline takes that very read: a door
	 * shows on the panel and in the world in the same frame. Only when the panel did not read in this frame (the HUD hidden) is the map item
	 * read here.
	 *
	 * @param read whether to read the map item where the panel did not
	 */
	public void frameForWorld(Minecraft client, boolean read) {
		boolean taken = readThisFrame;
		readThisFrame = false;
		if (read && !taken) {
			readMap(client);
		}
	}

	/**
	 * The game's dungeon map: the map the server sent as the dungeon's this run, read whatever the hotbar holds; until it sent one, the map in the
	 * hotbar's last slot. That slot alone was not enough: its item may not carry the map's id yet while the server's data is already there.
	 */
	private MapItemSavedData mapItem(Minecraft client) {
		int id = source.pick(itemMapId(client));
		MapItemSavedData data = id == MapSource.NONE ? null : client.level.getMapData(new MapId(id));
		if (data == null && id == source.sent()) {
			int itemId = itemMapId(client);
			data = itemId == MapSource.NONE ? null : client.level.getMapData(new MapId(itemId));
		}
		return data;
	}

	/** @return the map id of the item in the hotbar's last slot, or {@link MapSource#NONE} */
	private static int itemMapId(Minecraft client) {
		ItemStack stack = client.player.getInventory().getItem(HOTBAR_MAP_SLOT);
		MapId id = stack.getItem() instanceof MapItem ? stack.get(DataComponents.MAP_ID) : null;
		return id == null ? MapSource.NONE : id.id();
	}

	/**
	 * The server's map data, after the game took it in (on the game's thread). The first dungeon map of a run is kept as the one to read, so the
	 * panel fills from it at once, without the hotbar's map being selected or carrying its id.
	 */
	public void mapData(int id, int patchWidth, int patchHeight) {
		Minecraft client = Minecraft.getInstance();
		if (!isEnabled() || client.level == null || client.player == null || source.sent() != MapSource.NONE || !Dungeon.inClear()) {
			return;
		}
		MapItemSavedData data = client.level.getMapData(new MapId(id));
		if (source.sent(id, true, data != null && DungeonMapData.looksLikeDungeon(data.colors)) && DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Dungeon map: the server's first dungeon map data of the run: map {} ({} x {} pixels); the hotbar's last slot "
				+ "holds {}", id, patchWidth, patchHeight, slotText(client));
		}
	}

	/** For the debug log: what the hotbar's last slot holds, and its map id. */
	private static String slotText(Minecraft client) {
		ItemStack stack = client.player.getInventory().getItem(HOTBAR_MAP_SLOT);
		int id = itemMapId(client);
		return stack.isEmpty() ? "nothing" : stack.getItem() + (id == MapSource.NONE ? " without a map id" : " with map id " + id)
			+ ", slot " + (client.player.getInventory().getSelectedSlot() + 1) + " held";
	}

	/** Reads the game's map item where it changed, once per frame. */
	private void readMap(Minecraft client) {
		boolean inClear = isEnabled() && Dungeon.inClear() && client.player != null && client.level != null;
		boolean timing = inClear && DebugHooks.ACTIVE;
		if (timing) {
			// for the debug log: when the player walks onto a tile, and how long its room takes to show here
			int tile = playerTile(client);
			String line = delay.frame(tile, shownOnMap(tile), System.currentTimeMillis());
			if (line != null && DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, line);
			}
		}
		if (!inClear) {
			return;
		}
		ticks++;
		int tile = playerTile(client);
		// walking into a room discovers it at once, without waiting for the game's map
		DungeonScan.walkedInto(tile);
		MapItemSavedData data = mapItem(client);
		if (data == null) {
			return;
		}
		// the game's map item is taken in the frame it changed (a hash of its colors tells, a few microseconds), not on a timer
		int hash = java.util.Arrays.hashCode(data.colors);
		boolean changed = hash != mapItemHash || !map.known();
		if (changed) {
			mapItemHash = hash;
			if (timing) {
				delay.mapItemChanged(System.currentTimeMillis());
			}
		}
		// read anew when the map changed, when the player stepped onto another tile, and a few times a second for what the scan told since
		if (!changed && tile == readForTile && ticks % READ_TICKS != 0) {
			return;
		}
		readForTile = tile;
		if (run.read(data.colors)) {
			decidedGrid();
		}
		reconcile();
		fillFallbacks(Dungeon.stats());
		CurrentRoom.RoomData room = CurrentRoom.data();
		if (room != null && tile >= 0) {
			tileNames[tile] = room.name();
			tilePuzzle[tile] = "PUZZLE".equals(room.type());
		}
		if (timing) {
			long now = System.currentTimeMillis();
			if (room != null || tile >= 0 && tileNames[tile] != null) {
				delay.named(now);
			}
			String line = delay.read(shownOnMap(tile), now, 1);
			if (line != null && DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, line);
			}
			noteFairyDoors();
		}
	}

	/** The run's grid was decided from its layout ({@link MapRun#read}): kept for the next game start. */
	private void decidedGrid() {
		keepGrid();
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Dungeon map: the grid is {} x {} (rooms of {} pixels, the grid starting at {} {}); read from {}",
				run.decidedColumns(), run.decidedRows(), map.roomSize(), map.tileX(0), map.tileY(0),
				source.sent() != MapSource.NONE ? "the server's map " + source.sent() : "the hotbar's map");
		}
	}

	/** Keeps the run's grid for the next game start, so the panel starts at this size. */
	private void keepGrid() {
		if (run.keepGrid()) {
			LumioApi.saveSoon();
		}
	}

	/**
	 * Brings the game's map and the background scan together. The map wins for what a room's state is (discovered, its checkmark, its doors);
	 * the scan gives what does not change (the name, the kind, the secrets), and only for rooms that count as discovered: those the map shows,
	 * and those the player walked into, which are drawn here before the map has them. A room the map marks as unexplored stays unexplored.
	 */
	private void reconcile() {
		boolean revealed = false;
		for (int t = 0; t < tileNames.length; t++) {
			boolean onMap = shownOnMap(t);
			if (onMap) {
				DungeonScan.mapShows(t);
			}
			CurrentRoom.RoomData room = DungeonScan.room(t);
			if (room == null) {
				continue;
			}
			tileNames[t] = room.name();
			tilePuzzle[t] = "PUZZLE".equals(room.type());
			if (secretsTotal[t] < 0 && room.secrets() > 0) {
				// how many it has is known from the room data; how many were found only once the game says so
				secretsTotal[t] = room.secrets();
			}
			if (!onMap && DungeonScan.walked(t)) {
				revealed |= map.reveal(t, DungeonMapData.kindOf(room.type()));
			}
		}
		if (!revealed) {
			return;
		}
		run.widen();
		keepGrid();
		// the tiles of one room the player walked through lie together as one shape
		for (int t = 0; t < tileNames.length; t++) {
			if (map.kinds[t] == null || tileNames[t] == null) {
				continue;
			}
			int east = t % DungeonMapData.GRID < DungeonMapData.GRID - 1 ? t + 1 : -1;
			int south = t + DungeonMapData.GRID < tileNames.length ? t + DungeonMapData.GRID : -1;
			if (east >= 0 && map.kinds[east] != null && tileNames[t].equals(tileNames[east])) {
				map.joinRevealed(t, true);
			}
			if (south >= 0 && map.kinds[south] != null && tileNames[t].equals(tileNames[south])) {
				map.joinRevealed(t, false);
			}
		}
		map.regroup();
	}

	/** @return whether a tile's room shows on the map as read: a room the game's map has, and not one it still marks as unexplored */
	private boolean shownOnMap(int tile) {
		return tile >= 0 && map.kinds[tile] != null && map.kinds[tile] != DungeonMapData.Kind.UNEXPLORED;
	}

	/**
	 * Gives the score what the map knows while the game has not told the totals yet: the rooms on the map, and the secrets of the rooms whose
	 * names are known from the room data.
	 */
	private void fillFallbacks(DungeonStats stats) {
		int rooms = 0;
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			if (map.roomOf[t] == t) {
				rooms++;
			}
		}
		stats.mapRooms = rooms;
		int secrets = 0;
		java.util.Set<String> counted = new java.util.HashSet<>();
		for (String name : tileNames) {
			if (name != null && counted.add(name)) {
				for (CurrentRoom.RoomData room : CurrentRoom.allRooms()) {
					if (room.name().equals(name)) {
						secrets += room.secrets();
						break;
					}
				}
			}
		}
		// the whole dungeon's secrets from the background scan, once every tile was told: a total the game shows anyway, and all that is used
		// of rooms that are not discovered yet
		int exact = DungeonScan.totalSecrets();
		stats.mapSecrets = exact >= 0 ? exact : secrets;
	}

	/** @return the tile the player stands on, or -1 outside the grid */
	private static int playerTile(Minecraft client) {
		int tileX = CurrentRoom.tileOf(client.player.getBlockX());
		int tileZ = CurrentRoom.tileOf(client.player.getBlockZ());
		return tileX < 0 || tileZ < 0 || tileX >= DungeonMapData.GRID || tileZ >= DungeonMapData.GRID ? -1 : tileX + tileZ * DungeonMapData.GRID;
	}

	/** The action bar: the secrets of the room the player is in, kept for its tile. */
	public void actionBar(String text) {
		Minecraft client = Minecraft.getInstance();
		if (!isEnabled() || !Dungeon.inClear() || client.player == null) {
			return;
		}
		Matcher matcher = DungeonParse.ROOM_SECRETS.matcher(text);
		int tile = playerTile(client);
		if (tile < 0 || !matcher.find()) {
			return;
		}
		try {
			int found = Integer.parseInt(matcher.group(1));
			int total = Integer.parseInt(matcher.group(2));
			if (found != secretsFound[tile] || total != secretsTotal[tile]) {
				secretsFound[tile] = found;
				secretsTotal[tile] = total;
			}
		} catch (NumberFormatException e) {
			// a number too long for an int: not a room's count
		}
	}

	/** The other players' markers on the map, given to the run's living players in their order; the player's own marker is left out. */
	private void readMarkers(Minecraft client, MapItemSavedData data) {
		markerCount = 0;
		List<DungeonPlayer> party = Dungeon.party();
		int next = 0;
		String self = client.player.getName().getString();
		for (MapDecoration decoration : data.getDecorations()) {
			if (decoration.type().is(MapDecorationTypes.FRAME) || markerCount >= markerX.length) {
				continue;
			}
			while (next < party.size() && (party.get(next).dead() || party.get(next).name().equals(self))) {
				next++;
			}
			if (next >= party.size()) {
				break;
			}
			markerX[markerCount] = (decoration.x() + DungeonMapData.SIZE) / 2f;
			markerY[markerCount] = (decoration.y() + DungeonMapData.SIZE) / 2f;
			markerYaw[markerCount] = decoration.rot() * DEGREES_PER_ROTATION_STEP;
			markerPlayer[markerCount] = party.get(next++);
			// the face from the player's own skin, looked up here a few times a second, not while drawing
			var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(markerPlayer[markerCount].name());
			markerSkin[markerCount] = info == null ? null : info.getSkin();
			markerCount++;
		}
		// a teammate the client has loaded stands where the game shows them, every frame; the others where the map's markers are, moved there softly
		for (int i = 0; i < markerCount; i++) {
			String name = markerPlayer[i].name();
			net.minecraft.world.entity.player.Player teammate = map.known() ? loadedPlayer(client, name) : null;
			float[] at = markerShown.get(name);
			if (at == null) {
				// first seen: it starts where the map has it
				at = new float[] {markerX[i], markerY[i]};
				markerShown.put(name, at);
			}
			if (teammate != null) {
				markerX[i] = map.worldToMap(teammate.getX(), false);
				markerY[i] = map.worldToMap(teammate.getZ(), true);
				markerYaw[i] = teammate.getYRot();
			} else {
				markerX[i] = at[0] + (markerX[i] - at[0]) * MARKER_FOLLOW;
				markerY[i] = at[1] + (markerY[i] - at[1]) * MARKER_FOLLOW;
			}
			at[0] = markerX[i];
			at[1] = markerY[i];
		}
	}

	/** How much of the way to the map's marker a teammate's arrow moves per frame while the teammate is not loaded. */
	private static final float MARKER_FOLLOW = 0.25f;
	/** Where each teammate's arrow was drawn last, in map pixels, by name. */
	private final Map<String, float[]> markerShown = new java.util.HashMap<>();

	/** @return a teammate by name among the players the client has loaded, or null */
	private static net.minecraft.world.entity.player.Player loadedPlayer(Minecraft client, String name) {
		for (net.minecraft.world.entity.player.Player player : client.level.players()) {
			if (player != client.player && player.getGameProfile().name().equals(name)) {
				return player;
			}
		}
		return null;
	}

	/**
	 * @return whether the game's map shows a door at a door block (between two tiles, as the doors feature finds them): only those may be outlined
	 *         through walls
	 */
	public boolean doorOnMap(int x, int z) {
		return mapDoorAt(x, z) != DungeonMapData.Door.NONE;
	}

	/** @return the door the game's map shows at a door's middle column (between two tiles), {@link DungeonMapData.Door#NONE} where it shows none */
	DungeonMapData.Door mapDoorAt(int x, int z) {
		int key = FairyRoute.keyAt(x, z);
		if (!map.known() || key < 0) {
			return DungeonMapData.Door.NONE;
		}
		DungeonMapData.Door door = key % 2 == 0 ? map.doorEast[key / 2] : map.doorSouth[key / 2];
		return door == null ? DungeonMapData.Door.NONE : door;
	}

	/** @return this panel's very data, for the Fairy room's entrance in the world (see {@link FairyOutline}); null while the panel is off or the map not read */
	DungeonMapData fairyMap() {
		return isEnabled() && map.known() ? map : null;
	}

	/** @return for the debug log: the kind of room the game's map shows at a tile ("none" where it shows none, "grey" for an unopened one) */
	String mapKindText(int tile) {
		if (!map.known() || tile < 0 || tile >= map.kinds.length || map.kinds[tile] == null) {
			return "none";
		}
		return map.kinds[tile] == DungeonMapData.Kind.UNEXPLORED ? "grey" : map.kinds[tile].name().toLowerCase(java.util.Locale.ROOT);
	}

	/** For the debug log: the Fairy room's doors as this panel draws them, said once per change. */
	private final int[] fairyKeys = new int[FairyRoute.KEYS];
	private String fairyDoorsNoted = "";

	private void noteFairyDoors() {
		int count = FairyRoute.allDoors(map, fairyKeys);
		StringBuilder line = new StringBuilder();
		for (int i = 0; i < count; i++) {
			FairyRoute.Doorway door = FairyRoute.Doorway.ofKey(fairyKeys[i]);
			line.append(i == 0 ? "" : ", ").append(FairyRoute.doorX(fairyKeys[i])).append(' ').append(FairyRoute.doorZ(fairyKeys[i])).append(" (")
				.append(FairyRoute.doorOf(map, door).name().toLowerCase(java.util.Locale.ROOT)).append(')');
		}
		String doors = line.toString();
		if (!doors.equals(fairyDoorsNoted) && DebugHooks.ACTIVE) {
			fairyDoorsNoted = doors;
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Map: the panel draws the Fairy room's doors: {}", doors.isEmpty() ? "none" : doors);
		}
	}

	/** @return the main tile on the game's map of the room at a place, or -1 where the map shows no room there */
	public int roomTileAt(double x, double z) {
		int tileX = CurrentRoom.tileOf((int) Math.floor(x));
		int tileZ = CurrentRoom.tileOf((int) Math.floor(z));
		if (!map.known() || tileX < 0 || tileZ < 0 || tileX >= DungeonMapData.GRID || tileZ >= DungeonMapData.GRID) {
			return -1;
		}
		int room = map.roomOf[tileX + tileZ * DungeonMapData.GRID];
		return room < 0 ? -1 : map.mainTile[room];
	}

	/** @return a room's kind as the game's map shows it, by its main tile */
	public DungeonMapData.Kind kindOf(int mainTile) {
		return map.kinds[mainTile];
	}

	/** @return a room's checkmark as the game's map shows it, by its main tile */
	public DungeonMapData.Check checkOf(int mainTile) {
		return map.checks[mainTile];
	}

	/** @return the name of the room at a place, where the player was in that room this run, or "" */
	public String roomAt(double x, double z) {
		int tileX = CurrentRoom.tileOf((int) Math.floor(x));
		int tileZ = CurrentRoom.tileOf((int) Math.floor(z));
		if (tileX < 0 || tileZ < 0 || tileX >= DungeonMapData.GRID || tileZ >= DungeonMapData.GRID) {
			return "";
		}
		String name = tileNames[tileX + tileZ * DungeonMapData.GRID];
		return name == null ? "" : name;
	}

	private boolean live() {
		return Dungeon.in() && map.known();
	}

	private DungeonMapData shownMap() {
		return live() ? map : SAMPLE;
	}

	@Override
	public boolean shown(Minecraft client) {
		return Dungeon.inClear() && map.known() || simulated();
	}

	@Override
	public boolean inEditorWhenHidden() {
		return true;
	}

	private float scale() {
		return BASE_SCALE * size.get();
	}

	/** The panel has one size for every dungeon, a 6×6 grid's at the Size setting; the grid is scaled to fill it (see {@link MapFit}). */
	@Override
	public int panelWidth() {
		return MapFit.panel(SAMPLE_ROOM, GAP, scale(), PAD);
	}

	@Override
	public int panelHeight() {
		return panelWidth();
	}

	private float inside() {
		return panelWidth() - 2f * PAD;
	}

	/**
	 * @return how the map sits in the panel: the run's grid once decided, before that the last run's, so the scale does not change when it is; the
	 *         whole 6×6 grid for the sample
	 */
	private MapFit fit(DungeonMapData shown, boolean live) {
		int columns = live ? run.fitColumns() : DungeonMapData.GRID;
		int rows = live ? run.fitRows() : DungeonMapData.GRID;
		return MapFit.of(columns, rows, shown.roomSize(), GAP, inside(), inside());
	}

	/**
	 * For the game tests: the grid as drawn now: its columns and rows, where it starts inside the panel, its width and height, the inside's width
	 * and height, a room's size in panel pixels, and how much larger the marks and players are than in a 6×6 grid.
	 */
	public float[] drawnGrid() {
		DungeonMapData shown = shownMap();
		MapFit fit = fit(shown, live());
		float room = shown.roomSize() * fit.scale();
		return new float[] {fit.columns(), fit.rows(), fit.left(), fit.top(), fit.width(), fit.height(), inside(), inside(), room,
			MapFit.iconScale(room, MapFit.wholeRoom(SAMPLE_ROOM, GAP, inside()))};
	}

	@Override
	public JsonObject save() {
		JsonObject json = super.save();
		run.lastGrid.write(json);
		return json;
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		int width = panelWidth();
		int height = panelHeight();
		if (background.get()) {
			drawGlass(ui, width, height, PanelKit.RADIUS);
		}
		boolean live = live();
		boolean turned = rotate.get() && live && client.player != null;
		var pose = graphics.pose();
		if (turned) {
			// the way the player looks is up: north is up when they look north (yaw 180)
			pose.pushMatrix();
			pose.translate(width / 2f, height / 2f);
			pose.rotate((float) Math.toRadians(180f - client.player.getYRot()));
			pose.scale(ROTATED_FIT, ROTATED_FIT);
			pose.translate(-width / 2f, -height / 2f);
		}
		try {
			drawMap(ui, graphics, client, live);
		} finally {
			if (turned) {
				pose.popMatrix();
			}
		}
	}

	private void drawMap(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client, boolean live) {
		DungeonMapData shown = live ? map : SAMPLE;
		MapFit fit = fit(shown, live);
		float s = fit.scale();
		float tile = shown.roomSize() * s;
		float radius = tile * CORNER;
		float gap = GAP * s;
		// the marks, doors and players grow with a smaller grid's larger rooms, up to a limit; a 6×6 grid's are the measure
		wholeRoom = MapFit.wholeRoom(SAMPLE_ROOM, GAP, inside());
		icons = MapFit.iconScale(tile, wholeRoom);
		float door = DOOR * wholeRoom / SAMPLE_ROOM * icons;
		float originX = PAD + fit.left() - shown.tileX(0) * s;
		float originY = PAD + fit.top() - shown.tileY(0) * s;
		boolean hideUnopened = unopened.get() == Unopened.HIDDEN;
		if (drawnRooms.changed(shown)) {
			layOut(shown);
		}
		// the rooms: each tile reaches across its joins, past the next tile's rounded corners, so a room is one shape
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			DungeonMapData.Kind kind = shown.kinds[t];
			if (kind == null || hideUnopened && unopened(shown, t)) {
				continue;
			}
			float x = originX + shown.tileX(t) * s;
			float y = originY + shown.tileY(t) * s;
			int color = tileColors[t];
			ui.roundedSmooth(x, y, tile + (shown.joinedEast[t] ? gap + 2 * radius : 0f), tile, radius, color);
			if (shown.joinedSouth[t]) {
				ui.roundedSmooth(x, y, tile, tile + gap + 2 * radius, radius, color);
			}
			if (shown.joinedEast[t] && shown.joinedSouth[t] && t + 1 < shown.joinedSouth.length && shown.joinedSouth[t + 1]) {
				ui.roundedSmooth(x + tile - radius, y + tile - radius, gap + 2 * radius, gap + 2 * radius, 0f, color);
			}
		}
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			if (shown.kinds[t] == null) {
				continue;
			}
			float x = originX + shown.tileX(t) * s;
			float y = originY + shown.tileY(t) * s;
			drawDoor(ui, doorColors[t], shown.doorEast[t], x + tile, y + tile / 2f - door / 2f, gap, door);
			drawDoor(ui, doorColors[t], shown.doorSouth[t], x + tile / 2f - door / 2f, y + tile, door, gap);
		}
		labels.begin(0f, panelWidth());
		labelCount = 0;
		markCount = 0;
		if (live != shiftLive) {
			shiftLive = live;
			nameShift.reset();
		}
		frameMillis = System.currentTimeMillis();
		collectCovers(client, originX, originY, s, live);
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			if (shown.roomOf[t] == t && !(hideUnopened && unopened(shown, t))) {
				drawRoomMarks(ui, shown, t, originX, originY, s, tile, live);
			}
		}
		// the small name labels once every count is known, then the players' tags, which keep off the marks and the labels too
		for (int i = 0; i < labelCount; i++) {
			drawNameLabel(ui, labelNames[i], labelPlaces[i][0], labelPlaces[i][1], labelPlaces[i][2], labelPlaces[i][3]);
		}
		for (int i = 0; i < markCount; i++) {
			labels.add(markPlaces[i][0], markPlaces[i][1], markPlaces[i][2], markPlaces[i][3]);
		}
		drawPlayers(ui, graphics, client, shown, originX, originY, s, tile, live);
	}

	/** A door's width across, in map pixels of a 6×6 grid. */
	private static final int DOOR = 4;
	/** For this frame: a room's size in a 6×6 grid in this panel, and how much larger the marks and players are drawn (see {@link MapFit#iconScale}). */
	private float wholeRoom;
	private float icons = 1f;

	/** Works out what the map draws from its rooms alone: the tiles' colors, their plain doors' colors, and the rooms' mark rectangles. */
	private void layOut(DungeonMapData shown) {
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			if (shown.kinds[t] != null) {
				tileColors[t] = roomColor(shown, t);
				doorColors[t] = mix(tileColors[t], 0xFF000000, 0.35f);
			}
			hasMarkRect[t] = shown.roomOf[t] == t && MapMarks.markRect(shown.roomOf, t, DungeonMapData.GRID, markRects[t]);
		}
	}

	/** @return whether a room was seen on the map but nobody entered it yet */
	private static boolean unopened(DungeonMapData shown, int t) {
		int room = shown.roomOf[t] < 0 ? t : shown.roomOf[t];
		return shown.kinds[t] == DungeonMapData.Kind.UNEXPLORED || shown.checks[shown.mainTile[room]] == DungeonMapData.Check.QUESTION;
	}

	private static int roomColor(DungeonMapData shown, int t) {
		DungeonMapData.Kind kind = shown.kinds[t];
		int color = 0xFF000000 | color(kind == DungeonMapData.Kind.UNEXPLORED ? DungeonMapData.Kind.NORMAL : kind);
		return unopened(shown, t) ? mix(color, 0xFF26262A, 0.55f) : color;
	}

	/**
	 * The checkmark (or "?"), the room's name and its secrets, inside the room. The mark and the secrets count share the room's main tile: the mark about two
	 * thirds of a tile (a little less where the count stands under it), the count centered under it, both inside that tile, so the count never
	 * hangs over a door or a neighbouring room. The name goes above or below the mark in the room's rectangle.
	 */
	private void drawRoomMarks(Canvas ui, DungeonMapData shown, int room, float originX, float originY, float s, float tile, boolean live) {
		if (!hasMarkRect[room]) {
			return;
		}
		int[] markRect = markRects[room];
		float boxX = originX + shown.tileX(markRect[MapMarks.LEFT] + markRect[MapMarks.TOP] * DungeonMapData.GRID) * s;
		float boxY = originY + shown.tileY(markRect[MapMarks.LEFT] + markRect[MapMarks.TOP] * DungeonMapData.GRID) * s;
		float boxWidth = originX + shown.tileX(markRect[MapMarks.RIGHT]) * s + tile - boxX;
		float boxHeight = originY + shown.tileY(markRect[MapMarks.BOTTOM] * DungeonMapData.GRID) * s + tile - boxY;
		DungeonMapData.Check check = shown.checks[shown.mainTile[room]];
		boolean questionMark = unopened(shown, room);
		boolean marked = questionMark || check != DungeonMapData.Check.NONE;
		// the mark and the secrets count share one tile, the room's main tile: the count under the mark, both inside that tile
		int anchor = MapMarks.anchorTile(shown.roomOf, shown.mainTile, room);
		if (anchor < 0) {
			return;
		}
		float anchorX = originX + shown.tileX(anchor) * s;
		float anchorY = originY + shown.tileY(anchor) * s;
		String count = null;
		if (secrets.get() && tile >= CHIPS_FROM) {
			roomSecrets(shown, room, live);
			count = countText(room, check);
		}
		// the mark and the count as large as in a 6×6 grid's room, grown with the room up to the limit
		float wanted = CHIP_SCALE * Math.clamp(wholeRoom / CHIP_TILE, CHIP_LEAST, CHIP_MOST) * icons;
		float markShare = wholeRoom * icons / tile;
		MapMarks.Stack stack = MapMarks.stack(tile, marked, count != null, CHECK * markShare, CHECK_LEAST * markShare,
			count == null ? 0f : ui.boldWidthScaled(count, 1f), wanted, CHIP_SCALE * CHIP_LEAST, STACK_MARGIN, STACK_GAP, countOverCheck.get());
		marked = stack.mark();
		float markSize = stack.markSize();
		float markX = anchorX + tile / 2f - markSize / 2f;
		float markY = anchorY + stack.markTop();
		boolean question = questionMark && marked;
		if (marked) {
			float[] place = markPlaces[markCount++];
			place[0] = markX;
			place[1] = markY;
			place[2] = markSize;
			// its shadow under it, and the "?" is a letter, whose line reaches a little lower than a check
			place[3] = markSize * (question ? QUESTION_LINE : 1f) + Math.max(1f, markSize * SHADOW_DROP);
		}
		if (question) {
			// the "?" as tall as a check, with the same soft shadow
			float scale = markSize / QUESTION_HEIGHT;
			float x = anchorX + tile / 2f - ui.boldWidthScaled("?", scale) / 2f;
			float y = markY + markSize / 2f - QUESTION_HEIGHT * scale / 2f;
			ui.textAtScaledBold("?", x, y + Math.max(1f, markSize * SHADOW_DROP), scale, MARK_SHADOW);
			ui.textAtScaledBold("?", x, y, scale, 0xE6FFFFFF);
		} else if (marked && check != DungeonMapData.Check.NONE) {
			String icon = check == DungeonMapData.Check.FAILED ? "close" : "check";
			int color = check == DungeonMapData.Check.GREEN ? SystemColors.GREEN : check == DungeonMapData.Check.FAILED ? SystemColors.RED : 0xFFFFFFFF;
			int size = Math.round(markSize);
			ui.icon(icon, Math.round(markX), Math.round(markY + Math.max(1f, markSize * SHADOW_DROP)), size, MARK_SHADOW);
			ui.icon(icon, Math.round(markX), Math.round(markY), size, color);
		}
		String name = nameOf(shown, room, live);
		if (name != null && tile >= NAMES_FROM) {
			// without a mark the name takes the middle; with one, the room above it (or below, where there is more)
			float bandTop = boxY + 1;
			// the mark is in the room's main tile: where that lies outside the name's rectangle (the odd tile of an L), the name has the rectangle to itself
			boolean markInBox = marked && markX >= boxX - 0.5f && markX + markSize <= boxX + boxWidth + 0.5f && markY >= boxY - 0.5f && markY + markSize <= boxY + boxHeight + 0.5f;
			float bandHeight = boxHeight - 2;
			if (markInBox) {
				float above = markY - boxY - 2;
				float below = boxY + boxHeight - (markY + markSize) - 2;
				bandTop = above >= below ? boxY + 1 : markY + markSize + 1;
				bandHeight = Math.max(above, below);
			}
			RoomNameFit.Fit fit = bandHeight <= 0 ? null : nameFit.fit(ui, room, name, boxWidth - 4, bandHeight, NAME_SCALE * icons,
				NAME_SMALLEST * icons);
			boolean onTop = false;
			if (fit != null && nameShift.moved(room, covered(ui, fit, boxX + boxWidth / 2f, bandTop, bandHeight), frameMillis)) {
				// a head or arrow covers the name's place: it goes to the room's top edge, as one line above the mark, smaller where it must
				float topHeight = Math.min(markInBox ? markY - boxY - 2 : boxHeight - 2, NAME_LINE * NAME_SCALE * icons);
				bandTop = boxY + 1;
				bandHeight = topHeight;
				fit = topHeight <= 0 ? null : topNameFit.fit(ui, room, name, boxWidth - 4, topHeight, NAME_SCALE * icons, NAME_SMALLEST * icons);
				onTop = true;
			}
			if (fit == null && (markInBox || onTop)) {
				// no room beside the mark (a one-tile room): a small label on the room's top edge, half over the gap, never over the mark
				labelNames[labelCount] = name;
				float[] place = labelPlaces[labelCount++];
				place[0] = boxX + boxWidth / 2f;
				place[1] = boxY;
				place[2] = boxY + boxHeight;
				place[3] = boxWidth + GAP * s;
			} else if (fit != null) {
				float lineHeight = NAME_LINE * fit.scale();
				float textTop = nameTop(fit, bandTop, bandHeight);
				for (int i = 0; i < fit.lines().length; i++) {
					String line = fit.lines()[i];
					ui.textAtScaledBold(line, boxX + boxWidth / 2f - ui.boldWidthScaled(line, fit.scale()) / 2f, textTop + i * lineHeight, fit.scale(),
						0xFFFFFFFF);
				}
			}
		}
		if (stack.count()) {
			float scale = stack.countScale();
			float countWidth = ui.boldWidthScaled(count, scale);
			labels.add(anchorX + tile / 2f - countWidth / 2f, anchorY + stack.countTop(), countWidth, MapLabels.letters(scale));
			drawSecretCount(ui, count, RoomSecrets.complete(roomFound, roomTotal, check), anchorX + tile / 2f - countWidth / 2f,
				anchorY + stack.countTop(), scale);
		}
	}

	/** How tall a line of a room's name is at text scale 1. */
	private static final float NAME_LINE = 9f;

	/** @return where a fitted name's first line starts, centred in its band */
	private static float nameTop(RoomNameFit.Fit fit, float bandTop, float bandHeight) {
		return bandTop + bandHeight / 2f - fit.lines().length * NAME_LINE * fit.scale() / 2f + 0.5f;
	}

	/** @return whether one of this frame's markers covers a fitted name centred on a point across and in its band */
	private boolean covered(Canvas ui, RoomNameFit.Fit fit, float centerX, float bandTop, float bandHeight) {
		float width = 0f;
		for (String line : fit.lines()) {
			width = Math.max(width, ui.boldWidthScaled(line, fit.scale()));
		}
		float top = nameTop(fit, bandTop, bandHeight);
		float height = fit.lines().length * NAME_LINE * fit.scale();
		for (int i = 0; i < coverCount; i++) {
			if (NameShift.covers(coverX[i], coverY[i], coverReach[i], centerX - width / 2f, top, width, height)) {
				return true;
			}
		}
		return false;
	}

	/** This frame's markers where {@link #drawPlayers} draws them: the teammates' heads or arrows, and the player's own arrow. */
	private void collectCovers(Minecraft client, float originX, float originY, float s, boolean live) {
		coverCount = 0;
		float head = teammates.get() == Teammates.HEADS ? MapMarker.headReach(icons) : MapMarker.arrowReach(icons);
		float arrow = MapMarker.arrowReach(icons);
		if (!live) {
			for (int i = 0; i < SAMPLE_PLAYERS.length; i++) {
				addCover(originX + SAMPLE_PLAYERS[i][0] * s, originY + SAMPLE_PLAYERS[i][1] * s, i == 0 ? arrow : head);
			}
			return;
		}
		for (int i = 0; i < markerCount; i++) {
			addCover(originX + markerX[i] * s, originY + markerY[i] * s, head);
		}
		if (client.player != null) {
			float mapX = map.worldToMap(client.player.getX(), false);
			float mapY = map.worldToMap(client.player.getZ(), true);
			if (mapX >= 0 && mapY >= 0) {
				addCover(originX + mapX * s, originY + mapY * s, arrow);
			}
		}
	}

	private void addCover(float x, float y, float reach) {
		if (coverCount < coverX.length) {
			coverX[coverCount] = x;
			coverY[coverCount] = y;
			coverReach[coverCount++] = reach;
		}
	}

	/**
	 * A room's name as one small label centered on a room's top edge, shortened to the room's width where it is longer; where a secrets count reaches
	 * there, on the room's lower edge.
	 */
	private void drawNameLabel(Canvas ui, String name, float centerX, float topEdge, float lowerEdge, float most) {
		String shown = name;
		float scale = TAG_SCALE * icons;
		while (shown.length() > 1 && ui.boldWidthScaled(shown, scale) + 4 > most) {
			shown = shown.substring(0, shown.length() - 1);
		}
		if (!shown.equals(name)) {
			shown = shown.length() > 1 ? shown.substring(0, shown.length() - 1) + "…" : shown;
		}
		float width = ui.boldWidthScaled(shown, scale) + 4;
		float height = tagHeight(scale);
		labels.name();
		if (!labels.place(centerX - width / 2f, topEdge - height / 2f, width, height, 0f)) {
			labels.place(centerX - width / 2f, lowerEdge - height / 2f, width, height, 0f);
		}
		labels.add(labels.x(), labels.y(), width, height);
		ui.roundedSmooth(labels.x(), labels.y(), width, height, Radius.box(height), TAG_BACKGROUND);
		ui.textAtScaledBold(shown, labels.x() + 2, labels.y() + TAG_PAD, scale, 0xFFFFFFFF);
	}

	/** @return the name shown for a room, by the room-names setting, or null */
	private String nameOf(DungeonMapData shown, int room, boolean live) {
		if (roomNames.get() == RoomNames.OFF) {
			return null;
		}
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			if (shown.roomOf[t] != room) {
				continue;
			}
			String name = live ? tileNames[t] : SAMPLE_NAMES.get(t);
			boolean puzzle = live ? tilePuzzle[t] : shown.kinds[t] == DungeonMapData.Kind.PUZZLE;
			if (name != null && (roomNames.get() == RoomNames.ALL || puzzle)) {
				return name;
			}
		}
		return null;
	}

	/**
	 * Finds a room's secrets over its tiles into {@link #roomFound} and {@link #roomTotal}: the game's count of a tile the player stood on wins over
	 * a total known from the room data alone, and of several counts the highest.
	 */
	private void roomSecrets(DungeonMapData shown, int room, boolean live) {
		roomFound = RoomSecrets.UNKNOWN;
		roomTotal = RoomSecrets.UNKNOWN;
		for (int t = 0; t < DungeonMapData.GRID * DungeonMapData.GRID; t++) {
			if (shown.roomOf[t] != room) {
				continue;
			}
			int found;
			int total;
			if (live) {
				found = secretsFound[t];
				total = secretsTotal[t];
			} else {
				int[] sample = SAMPLE_SECRETS.get(t);
				if (sample == null) {
					continue;
				}
				found = sample[0];
				total = sample[1];
			}
			if (found > roomFound) {
				roomFound = found;
				roomTotal = total;
			} else if (roomFound < 0 && roomTotal <= 0) {
				roomTotal = total;
			}
		}
	}

	/** @return a room's count as the map shows it ("3/5", "6/6" for a green check), or null where its total is not known; made anew only on a change */
	private String countText(int room, DungeonMapData.Check check) {
		if (countFound[room] != roomFound || countTotal[room] != roomTotal || countCheck[room] != check) {
			countFound[room] = roomFound;
			countTotal[room] = roomTotal;
			countCheck[room] = check;
			countTexts[room] = RoomSecrets.text(roomFound, roomTotal, check);
		}
		return countTexts[room];
	}

	/**
	 * The secrets count at a place, without a box: the text on the room, with a thin dark outline so it reads on every room color. Its place and
	 * scale come from {@link MapMarks#stack}: under the mark, inside the room's main tile.
	 */
	private static void drawSecretCount(Canvas ui, String text, boolean complete, float textX, float textY, float scale) {
		int color = complete ? SystemColors.GREEN : 0xFFFFFFFF;
		for (int i = 0; i < OUTLINE_STEPS.length; i += 2) {
			BoldText.shadow(ui, text, textX + OUTLINE_STEPS[i], textY + OUTLINE_STEPS[i + 1], scale, SECRETS_OUTLINE, color);
		}
		ui.textAtScaledBold(text, textX, textY, scale, color);
	}

	/** A door between two rooms: a corridor in a darker tone of the room, a wither door black with a thin edge, the blood door red. */
	private static void drawDoor(Canvas ui, int plainColor, DungeonMapData.Door door, float x, float y, float width, float height) {
		if (door == DungeonMapData.Door.NONE) {
			return;
		}
		switch (door) {
			case WITHER -> {
				ui.roundedSmooth(x - 0.5f, y - 0.5f, width + 1, height + 1, 1.5f, WITHER_EDGE);
				ui.roundedSmooth(x, y, width, height, 1f, WITHER_DOOR);
			}
			case BLOOD -> ui.roundedSmooth(x, y, width, height, 1f, 0xFF000000 | color(DungeonMapData.Kind.BLOOD));
			case FAIRY -> ui.roundedSmooth(x, y, width, height, 1f, 0xFF000000 | color(DungeonMapData.Kind.FAIRY));
			default -> ui.roundedSmooth(x, y, width, height, 1f, plainColor);
		}
	}

	// ------------------------------------------------------------------------------------------------------ players

	/** @return whether the players' name tags show now: always, never, or only while the leap menu is open (to pick whom to leap to) */
	private boolean tagsNow(Minecraft client, boolean live) {
		return switch (playerNames.get()) {
			case OFF -> false;
			case ALWAYS -> true;
			case LEAP -> !live || DungeonLeapFeature.leapMenu(client.gui.screen());
		};
	}

	private void drawPlayers(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client, DungeonMapData shown, float originX, float originY, float s,
		float tile, boolean live) {
		boolean tags = tile >= TAGS_FROM && tagsNow(client, live);
		boolean heads = teammates.get() == Teammates.HEADS;
		if (!live) {
			for (int i = 1; i < SAMPLE_PLAYERS.length; i++) {
				float x = originX + SAMPLE_PLAYERS[i][0] * s;
				float y = originY + SAMPLE_PLAYERS[i][1] * s;
				int color = 0xFF000000 | SAMPLE_CLASSES[i].rgb();
				if (heads) {
					// the sample shows the player's own face, as a real run shows each teammate's
					MapMarker.head(ui, graphics, client.player == null ? null : client.player.getSkin(), x, y, color, icons);
				} else {
					MapMarker.arrow(ui, graphics, x, y, SAMPLE_PLAYERS[i][2], color, icons);
				}
				if (tags) {
					drawTag(ui, shown, SAMPLE_PLAYER_NAMES[i], color, x, y, originX, originY, s, tile);
				}
			}
			MapMarker.arrow(ui, graphics, originX + SAMPLE_PLAYERS[0][0] * s, originY + SAMPLE_PLAYERS[0][1] * s, SAMPLE_PLAYERS[0][2], 0xFFFFFFFF, icons);
			return;
		}
		for (int i = 0; i < markerCount; i++) {
			int color = 0xFF000000 | markerPlayer[i].dungeonClass().rgb();
			float x = originX + markerX[i] * s;
			float y = originY + markerY[i] * s;
			if (heads) {
				MapMarker.head(ui, graphics, markerSkin[i], x, y, color, icons);
			} else {
				MapMarker.arrow(ui, graphics, x, y, markerYaw[i], color, icons);
			}
			if (tags) {
				drawTag(ui, shown, markerPlayer[i].name(), color, x, y, originX, originY, s, tile);
			}
		}
		if (client.player != null) {
			float mapX = map.worldToMap(client.player.getX(), false);
			float mapY = map.worldToMap(client.player.getZ(), true);
			if (mapX >= 0 && mapY >= 0) {
				// the player's own arrow last, on top of the others
				MapMarker.arrow(ui, graphics, originX + mapX * s, originY + mapY * s, client.player.getYRot(), 0xFFFFFFFF, icons);
			}
		}
	}

	/** What the map's names keep off in this frame: the secrets counts, then each other, then the marks. */
	private final MapLabels labels = new MapLabels();
	/** The labels of one-tile rooms (the middle, the two edges, the most width) and the marks (the corner, the width and the height) of this frame. */
	private final String[] labelNames = new String[DungeonMapData.GRID * DungeonMapData.GRID];
	private final float[][] labelPlaces = new float[DungeonMapData.GRID * DungeonMapData.GRID][4];
	private final float[][] markPlaces = new float[DungeonMapData.GRID * DungeonMapData.GRID][4];
	private int labelCount;
	private int markCount;
	/** A name tag reaches this far past its letters, above and below. */
	private static final float TAG_PAD = 1.5f;

	/**
	 * @param scale the name's text scale
	 * @return how tall a name's box is: as it always was in Lumio's font, around its letters in the Minecraft font, which is never drawn that small
	 */
	private static float tagHeight(float scale) {
		return Draw.pixelFont() ? MapLabels.letters(scale) + 2 * TAG_PAD : 9f * scale + 2;
	}

	/**
	 * A small name tag above a marker, or under it where it would cover a room's checkmark or name. Where it would lie over a secrets count or
	 * another tag (2026-12-03) it moves along as far as it still stands over its marker, changes to the marker's other side, or stands beside it.
	 */
	private void drawTag(Canvas ui, DungeonMapData shown, String name, int color, float x, float y, float originX, float originY, float s,
		float tile) {
		float scale = TAG_SCALE * icons;
		float reach = MapMarker.ARROW * 0.7f * icons;
		float width = ui.boldWidthScaled(name, scale) + 4;
		float height = tagHeight(scale);
		float tagY = y - reach - height;
		// the middle of the room under the tag is where its checkmark and name sit: keep clear of it
		int column = Math.round((x - originX) / s - shown.tileX(0)) / (shown.roomSize() + GAP);
		int row = Math.round((tagY + height / 2f - originY) / s - shown.tileY(0)) / (shown.roomSize() + GAP);
		if (column >= 0 && row >= 0 && column < DungeonMapData.GRID && row < DungeonMapData.GRID) {
			float middleY = originY + shown.tileY(column + row * DungeonMapData.GRID) * s + tile / 2f;
			if (Math.abs(tagY + height / 2f - middleY) < tile * CHECK / 2f + height / 2f) {
				tagY = y + reach;
			}
		}
		float above = y - reach - height;
		float under = y + reach;
		labels.name();
		if (!labels.place(x - width / 2f, tagY, width, height, width / 2f)) {
			boolean free = labels.place(x - width / 2f, tagY == under ? above : under, width, height, width / 2f)
				|| labels.place(x + reach, y - height / 2f, width, height, 0f);
			if (!free) {
				labels.place(x - reach - width, y - height / 2f, width, height, 0f);
			}
		}
		labels.add(labels.x(), labels.y(), width, height);
		ui.roundedSmooth(labels.x(), labels.y(), width, height, Radius.box(height), TAG_BACKGROUND);
		ui.textAtScaledBold(name, labels.x() + 2, labels.y() + TAG_PAD, scale, color);
	}

	/** Player names of configs from before: Team and All become Always, Off stays Off. The last run's grid, kept beside the settings. */
	@Override
	public void load(JsonObject json) {
		migrateNames(json);
		super.load(json);
		run.lastGrid.read(json);
	}

	/** Turns the old values of the player names setting into the new ones, in place. */
	static void migrateNames(JsonObject json) {
		var value = json.get(NAMES_KEY);
		if (value != null && value.isJsonPrimitive() && OLD_ALWAYS.contains(value.getAsString())) {
			json.addProperty(NAMES_KEY, PlayerNames.ALWAYS.name());
		}
	}

	/** @return two colors mixed, a share of the second */
	private static int mix(int first, int second, float share) {
		int a = Math.round(((first >>> 24) & 0xFF) * (1 - share) + ((second >>> 24) & 0xFF) * share);
		int r = Math.round(((first >> 16) & 0xFF) * (1 - share) + ((second >> 16) & 0xFF) * share);
		int g = Math.round(((first >> 8) & 0xFF) * (1 - share) + ((second >> 8) & 0xFF) * share);
		int b = Math.round((first & 0xFF) * (1 - share) + (second & 0xFF) * share);
		return a << 24 | r << 16 | g << 8 | b;
	}

	/** @return a room kind's color, as the legend has them */
	static int color(DungeonMapData.Kind kind) {
		return switch (kind) {
			case ENTRANCE -> 0x34C759;
			case FAIRY -> 0xFF6EC7;
			case NORMAL, UNEXPLORED -> 0x8B6A47;
			case BLOOD -> 0xFF453A;
			case MINIBOSS -> 0xFFD60A;
			case PUZZLE -> 0xAF52DE;
			case TRAP -> 0xFF9F0A;
		};
	}
}
