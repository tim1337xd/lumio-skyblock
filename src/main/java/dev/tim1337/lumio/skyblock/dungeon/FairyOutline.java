package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The one thing the Fairy room's outline does (the user, 2026-12-05 night): while the player is outside the Fairy room, its entrance is outlined
 * when it is a door of his room, a wither door on the game's map into a grey room, open in the world and never seen closed this run
 * ({@link FairyRoute#unopenedEntrances}). The moment he stands in the Fairy room it outlines nothing more for the rest of the run: not the
 * entrance, not the room's other doorways.
 * <p>
 * "Seen closed" counts from the run's start only: in the run of 2026-12-05 19:41 the doors were looked at from the start room before the run
 * began, two tiles from the Fairy room's entrance, and the entrance stayed out all run although it stood open after the start.
 * <p>
 * Plain logic, fed with the map panel's data, the player's place and the doorways' blocks, so a run's log can be replayed in a unit test frame by
 * frame; {@link DungeonDoorsFeature} draws what it picks.
 */
final class FairyOutline {
	private final int[] entranceKeys = new int[4];
	private int entrances;
	/** The doorways seen with a wither or blood door's blocks since the run started, by key: such a doorway is never the Fairy room's entrance. */
	private final boolean[] seenClosed = new boolean[FairyRoute.KEYS];
	/** The tiles behind the entrances found: the grey room beyond the map's black door, which is the Fairy room before the map says so. */
	private final boolean[] behindEntrance = new boolean[DungeonMapData.GRID * DungeonMapData.GRID];
	/** Whether the player stood in the Fairy room this run: from then on nothing is outlined. */
	private boolean done;
	/** Whether the last frame was the one he first stood in it. */
	private boolean enteredNow;

	/**
	 * A look at a doorway's block at the door's height.
	 *
	 * @param doorBlocks whether it holds a wither or blood door's blocks
	 * @return whether this look first saw it closed this run
	 */
	boolean look(int key, boolean doorBlocks) {
		if (!doorBlocks || seenClosed[key]) {
			return false;
		}
		seenClosed[key] = true;
		return true;
	}

	/** @return whether a doorway was seen closed since the run started */
	boolean seenClosed(int key) {
		return seenClosed[key];
	}

	/** The run starts: what was seen closed before is forgotten; no door can be opened with a key before the start. */
	void runStarted() {
		java.util.Arrays.fill(seenClosed, false);
	}

	/**
	 * The doorways to outline in this frame: the Fairy room's entrance while the player is outside the room and it is a door of his room; none
	 * from the moment he stands in the room.
	 *
	 * @param map  the map panel's data in this frame, or null while the panel is off
	 * @param open whether each doorway is open in the world, by key
	 * @param out  filled with the doorways' keys
	 * @return how many
	 */
	int frame(DungeonMapData map, double x, double z, boolean[] open, int[] out) {
		enteredNow = false;
		entrances = 0;
		int tile = FairyRoute.tileAt(x, z);
		if (done || map == null || !map.known() || tile < 0) {
			return 0;
		}
		int room = map.roomOf[tile];
		if (behindEntrance[tile] || room >= 0 && map.kinds[room] == DungeonMapData.Kind.FAIRY) {
			done = true;
			enteredNow = true;
			return 0;
		}
		entrances = FairyRoute.unopenedEntrances(map, tile, open, seenClosed, entranceKeys);
		int found = 0;
		for (int i = 0; i < entrances && found < out.length; i++) {
			int key = entranceKeys[i];
			int a = key / 2;
			int b = FairyRoute.Doorway.ofKey(key).other();
			behindEntrance[map.roomOf[a] == room ? b : a] = true;
			out[found++] = key;
		}
		return found;
	}

	/** @return whether the player has stood in the Fairy room this run */
	boolean done() {
		return done;
	}

	/** @return whether the last frame was the first one he stood in the Fairy room */
	boolean enteredNow() {
		return enteredNow;
	}

	/** @return how many entrances the last frame found */
	int entrances() {
		return entrances;
	}

	/** Forgets the run. */
	void reset() {
		java.util.Arrays.fill(seenClosed, false);
		java.util.Arrays.fill(behindEntrance, false);
		done = false;
		enteredNow = false;
		entrances = 0;
	}
}
