package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The dungeon's doorways as keys, and the Fairy room's entrance as the game's map and the world show it ({@link #unopenedEntrances}), for
 * {@link FairyOutline}; the Fairy room's doors as the map draws them, for the debug log ({@link #allDoors}). Plain data, so it is unit tested.
 */
final class FairyRoute {
	private static final int GRID = DungeonMapData.GRID;
	private static final int TILES = GRID * GRID;
	/** How many doorways the grid has: one east and one south of each tile. */
	static final int KEYS = TILES * 2;

	/** A doorway between two tiles: the tile it lies east or south of. */
	record Doorway(int tile, boolean east) {
		/** @return the tile on its other side */
		int other() {
			return east ? tile + 1 : tile + GRID;
		}

		/** @return the doorway as one number, for arrays: see {@link #ofKey} */
		int key() {
			return tile * 2 + (east ? 0 : 1);
		}

		static Doorway ofKey(int key) {
			return new Doorway(key / 2, key % 2 == 0);
		}
	}

	private FairyRoute() {
	}

	/**
	 * The Fairy room's entrance before anyone opened the room: the game's map draws it as a wither door (black) next to a grey room, while in the
	 * world it is an open doorway without any door blocks (the run of 2026-12-05: "-153 -137 (wither)" on the map until the player walked in,
	 * then the Fairy room's color). So a wither door of the map that stands open in the world, and that was never seen closed this run (a wither
	 * door just opened with a key, before the map turns it plain), into a grey room (or one the map does not show yet), is the Fairy room's
	 * entrance. Only the doors of the player's room on the map.
	 *
	 * @param tile       the tile the player stands on, or -1
	 * @param open       whether each doorway (by key) is open in the world: air where a door's blocks would be
	 * @param seenClosed whether each doorway was seen with a door's blocks since the run started
	 * @param out        filled with the doorways' keys
	 * @return how many were found
	 */
	static int unopenedEntrances(DungeonMapData map, int tile, boolean[] open, boolean[] seenClosed, int[] out) {
		int room = roomAt(map, tile);
		if (!map.known() || room < 0) {
			return 0;
		}
		int found = 0;
		for (int key = 0; key < KEYS && found < out.length; key++) {
			if (!open[key] || seenClosed[key] || !mapsWitherDoor(map, key)) {
				continue;
			}
			int other = otherTile(key);
			int beyond = map.roomOf[key / 2] == room ? other : other < TILES && map.roomOf[other] == room ? key / 2 : -1;
			if (beyond >= 0 && beyond < TILES && grey(map, beyond)) {
				out[found++] = key;
			}
		}
		return found;
	}

	/** @return whether the map shows a tile as an unopened (grey) room, or no room yet */
	private static boolean grey(DungeonMapData map, int tile) {
		int room = map.roomOf[tile];
		return room < 0 || map.kinds[room] == null || map.kinds[room] == DungeonMapData.Kind.UNEXPLORED;
	}

	/** @return whether the map draws a wither door at a doorway, whatever lies beyond it (the room behind an unopened door may not show yet) */
	private static boolean mapsWitherDoor(DungeonMapData map, int key) {
		int tile = key / 2;
		boolean east = key % 2 == 0;
		if (east ? tile % GRID >= GRID - 1 : tile / GRID >= GRID - 1) {
			return false;
		}
		return (east ? map.doorEast[tile] : map.doorSouth[tile]) == DungeonMapData.Door.WITHER;
	}

	/** @return the doorway whose middle column is at a place (see {@link #doorX}, {@link #doorZ}), or -1 where there is none */
	static int keyAt(int x, int z) {
		boolean east = Math.floorMod(x - CurrentRoom.TILE_ORIGIN, CurrentRoom.TILE) == CurrentRoom.TILE / 2;
		boolean south = Math.floorMod(z - CurrentRoom.TILE_ORIGIN, CurrentRoom.TILE) == CurrentRoom.TILE / 2;
		if (east == south) {
			return -1;
		}
		int tileX = CurrentRoom.tileOf(east ? x - CurrentRoom.TILE / 2 : x);
		int tileZ = CurrentRoom.tileOf(south ? z - CurrentRoom.TILE / 2 : z);
		if (tileX < 0 || tileZ < 0 || tileX >= GRID || tileZ >= GRID) {
			return -1;
		}
		return (tileX + tileZ * GRID) * 2 + (east ? 0 : 1);
	}

	/**
	 * Every door of the Fairy room the map draws, wither and blood doors too, for the debug log: when the panel first draws one.
	 *
	 * @return how many were found
	 */
	static int allDoors(DungeonMapData map, int[] out) {
		if (!map.known()) {
			return 0;
		}
		int found = 0;
		for (int key = 0; key < KEYS && found < out.length; key++) {
			if (fairyDoor(map, key, doorOf(map, key))) {
				out[found++] = key;
			}
		}
		return found;
	}

	/** @return whether a door the map draws belongs to the Fairy room: the Fairy room on one of its sides, or drawn in the Fairy room's color */
	private static boolean fairyDoor(DungeonMapData map, int key, DungeonMapData.Door kind) {
		if (kind == DungeonMapData.Door.NONE) {
			return false;
		}
		return kind == DungeonMapData.Door.FAIRY || map.kinds[map.roomOf[key / 2]] == DungeonMapData.Kind.FAIRY
			|| map.kinds[map.roomOf[otherTile(key)]] == DungeonMapData.Kind.FAIRY;
	}

	private static int roomAt(DungeonMapData map, int tile) {
		return tile < 0 || tile >= TILES ? -1 : map.roomOf[tile];
	}

	private static int otherTile(int key) {
		return key % 2 == 0 ? key / 2 + 1 : key / 2 + GRID;
	}

	/** @return the door the map draws at a doorway; none at the grid's edge or where a side is no room */
	static DungeonMapData.Door doorOf(DungeonMapData map, Doorway door) {
		return doorOf(map, door.key());
	}

	private static DungeonMapData.Door doorOf(DungeonMapData map, int key) {
		int tile = key / 2;
		boolean east = key % 2 == 0;
		if (east ? tile % GRID >= GRID - 1 : tile / GRID >= GRID - 1) {
			return DungeonMapData.Door.NONE;
		}
		if (map.roomOf[tile] < 0 || map.roomOf[otherTile(key)] < 0) {
			return DungeonMapData.Door.NONE;
		}
		DungeonMapData.Door kind = east ? map.doorEast[tile] : map.doorSouth[tile];
		return kind == null ? DungeonMapData.Door.NONE : kind;
	}

	/** @return the middle column of a doorway, across (x) */
	static int doorX(int key) {
		int middle = CurrentRoom.middleOf(key / 2 % GRID);
		return key % 2 == 0 ? middle + CurrentRoom.TILE / 2 : middle;
	}

	/** @return the middle column of a doorway, down (z) */
	static int doorZ(int key) {
		int middle = CurrentRoom.middleOf(key / 2 / GRID);
		return key % 2 == 0 ? middle : middle + CurrentRoom.TILE / 2;
	}

	/** @return the tile at a place in the world, or -1 outside the grid */
	static int tileAt(double x, double z) {
		int tileX = CurrentRoom.tileOf((int) Math.floor(x));
		int tileZ = CurrentRoom.tileOf((int) Math.floor(z));
		return tileX < 0 || tileZ < 0 || tileX >= GRID || tileZ >= GRID ? -1 : tileX + tileZ * GRID;
	}

	/** @return the tile on a doorway's other side from a tile, or -1 when the doorway is not one of that tile's */
	static int across(int key, int tile) {
		int a = key / 2;
		int b = otherTile(key);
		return tile == a ? b : tile == b ? a : -1;
	}

	/** The four sides of a tile. */
	static final int NORTH = 0;
	static final int EAST = 1;
	static final int SOUTH = 2;
	static final int WEST = 3;

	/** @return the doorway on one side of a tile, or -1 at the grid's edge */
	static int sideDoorway(int tileX, int tileZ, int side) {
		if (tileX < 0 || tileZ < 0 || tileX >= GRID || tileZ >= GRID) {
			return -1;
		}
		return switch (side) {
			case NORTH -> tileZ > 0 ? (tileX + (tileZ - 1) * GRID) * 2 + 1 : -1;
			case EAST -> tileX < GRID - 1 ? (tileX + tileZ * GRID) * 2 : -1;
			case SOUTH -> tileZ < GRID - 1 ? (tileX + tileZ * GRID) * 2 + 1 : -1;
			default -> tileX > 0 ? (tileX - 1 + tileZ * GRID) * 2 : -1;
		};
	}
}
