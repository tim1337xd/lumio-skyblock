package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The dungeon map of one run: the game's map as read, which of the game's maps it is read from, and the run's grid. The grid is decided once the
 * run's layout is known and only widened after that, where a room lies beyond it; until then the last run's grid gives the scale. Everything but
 * the last run's grid is forgotten when the run is left ({@link Dungeon.Listener#left}: a world change, as every new run on Hypixel brings, or
 * leaving the dungeon), so the next run decides its own grid from its own layout. Plain logic, tested without the game.
 */
final class MapRun implements Dungeon.Listener {
	final DungeonMapData map = new DungeonMapData();
	/** Which of the game's maps is the dungeon's: the one the server sends, else the hotbar's last slot's. */
	final MapSource source = new MapSource();
	/** The last run's grid, kept across game starts: the map's scale until this run's grid is decided. */
	final LastMapGrid lastGrid = new LastMapGrid();
	/** The run's grid, decided once its layout is known: columns and rows, 0 while not known. */
	private int columns;
	private int rows;

	/**
	 * Reads the game's map; the first read that knows the layout decides the run's grid.
	 *
	 * @return whether the run's grid was decided by this read
	 */
	boolean read(byte[] colors) {
		boolean wasKnown = map.known();
		map.read(colors);
		if (!map.known() || wasKnown) {
			return false;
		}
		columns = MapFit.needed(map.columns(), map.kinds, DungeonMapData.GRID, true);
		rows = MapFit.needed(map.rows(), map.kinds, DungeonMapData.GRID, false);
		return true;
	}

	/** Widens the run's grid where a room lies beyond it (a room shown before the map has it). */
	void widen() {
		columns = MapFit.needed(columns, map.kinds, DungeonMapData.GRID, true);
		rows = MapFit.needed(rows, map.kinds, DungeonMapData.GRID, false);
	}

	/** @return whether the run's grid is another than the one kept for the next game start, which then keeps it (and wants saving) */
	boolean keepGrid() {
		return lastGrid.keep(columns, rows);
	}

	/** @return the run's columns, 0 while its layout is not known */
	int decidedColumns() {
		return columns;
	}

	int decidedRows() {
		return rows;
	}

	/** @return the columns the map is scaled to: the run's once decided, before that the last run's */
	int fitColumns() {
		return MapFit.columns(columns, lastGrid);
	}

	int fitRows() {
		return MapFit.rows(rows, lastGrid);
	}

	/** The run is left: its map, its map's id and its grid are forgotten; the last run's grid stays as the next run's first scale. */
	@Override
	public void left() {
		map.reset();
		source.reset();
		columns = 0;
		rows = 0;
	}
}
