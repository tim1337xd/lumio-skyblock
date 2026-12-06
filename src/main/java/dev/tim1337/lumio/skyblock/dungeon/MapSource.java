package dev.tim1337.lumio.skyblock.dungeon;

/**
 * Which of the game's maps the dungeon map panel reads. The server's map data for the dungeon map is taken from the first packet of a run that
 * carries it, whatever the hotbar holds; until such a packet came, the map in the hotbar's last slot is read by its id. So the panel fills from the
 * first map data the client gets, even while that slot's item does not carry the map's id yet. Plain logic, tested without the game.
 */
final class MapSource {
	static final int NONE = -1;

	/** The id of the dungeon map the server sent this run, or {@link #NONE}. */
	private int sent = NONE;

	/**
	 * The server sent map data.
	 *
	 * @param id       the map's id
	 * @param inRun    whether a run is being cleared
	 * @param dungeon  whether the map, with this data, is a dungeon map ({@link DungeonMapData#looksLikeDungeon})
	 * @return whether this is the first time the run's dungeon map was told by the server
	 */
	boolean sent(int id, boolean inRun, boolean dungeon) {
		if (!inRun || sent != NONE || !DungeonMapData.dungeonMapId(id) || !dungeon) {
			return false;
		}
		sent = id;
		return true;
	}

	/** @return the id to read: the dungeon map the server sent, else the item's id ({@link #NONE} for none) */
	int pick(int itemId) {
		return sent != NONE ? sent : itemId;
	}

	int sent() {
		return sent;
	}

	/** Forgets the map, for a new run. */
	void reset() {
		sent = NONE;
	}
}
