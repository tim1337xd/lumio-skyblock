package dev.tim1337.lumio.skyblock.dungeon;

import java.util.Arrays;

/**
 * The rooms of a map as drawn last: their kinds, checkmarks, which room each tile belongs to and each room's main tile. The map panel works out
 * what follows from these alone (colors, where marks sit) only when they changed; the game's map changes a few times a second at most and the
 * editor's example never. Comparing them is a few dozen numbers per frame. Plain logic, tested without the game.
 */
final class MapSnapshot {
	private static final int TILES = DungeonMapData.GRID * DungeonMapData.GRID;

	private final DungeonMapData.Kind[] kinds = new DungeonMapData.Kind[TILES];
	private final DungeonMapData.Check[] checks = new DungeonMapData.Check[TILES];
	private final int[] roomOf = new int[TILES];
	private final int[] mainTile = new int[TILES];
	private boolean taken;

	/** @return whether the map's rooms differ from the ones taken last (always the first time); takes them */
	boolean changed(DungeonMapData map) {
		if (taken && Arrays.equals(kinds, map.kinds) && Arrays.equals(checks, map.checks) && Arrays.equals(roomOf, map.roomOf)
			&& Arrays.equals(mainTile, map.mainTile)) {
			return false;
		}
		System.arraycopy(map.kinds, 0, kinds, 0, TILES);
		System.arraycopy(map.checks, 0, checks, 0, TILES);
		System.arraycopy(map.roomOf, 0, roomOf, 0, TILES);
		System.arraycopy(map.mainTile, 0, mainTile, 0, TILES);
		taken = true;
		return true;
	}
}
