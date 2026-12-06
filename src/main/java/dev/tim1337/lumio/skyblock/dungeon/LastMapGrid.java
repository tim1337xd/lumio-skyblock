package dev.tim1337.lumio.skyblock.dungeon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The grid of the last run's dungeon, kept in the map's saved state across game starts: the map is scaled to it until a new run's layout is
 * known, so its rooms do not jump in size at the start. 6×6 the first time, and for anything saved that is no grid.
 */
final class LastMapGrid {
	/** Its key in the map's saved state. */
	static final String KEY = "last_grid";
	private static final String COLUMNS = "columns";
	private static final String ROWS = "rows";

	private int columns = DungeonMapData.GRID;
	private int rows = DungeonMapData.GRID;

	int columns() {
		return columns;
	}

	int rows() {
		return rows;
	}

	/** @return whether the grid is another than the one kept, which is then kept instead (and wants saving) */
	boolean keep(int columns, int rows) {
		if (!fits(columns) || !fits(rows) || columns == this.columns && rows == this.rows) {
			return false;
		}
		this.columns = columns;
		this.rows = rows;
		return true;
	}

	void write(JsonObject json) {
		JsonObject grid = new JsonObject();
		grid.addProperty(COLUMNS, columns);
		grid.addProperty(ROWS, rows);
		json.add(KEY, grid);
	}

	void read(JsonObject json) {
		int readColumns = DungeonMapData.GRID;
		int readRows = DungeonMapData.GRID;
		if (json.get(KEY) instanceof JsonObject grid) {
			int c = cells(grid.get(COLUMNS));
			int r = cells(grid.get(ROWS));
			if (c > 0 && r > 0) {
				readColumns = c;
				readRows = r;
			}
		}
		columns = readColumns;
		rows = readRows;
	}

	/** @return the cells a saved value tells, or 0 where it is no number of cells a dungeon can have */
	private static int cells(JsonElement value) {
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
			return 0;
		}
		double cells = value.getAsDouble();
		return cells == Math.rint(cells) && fits((int) cells) ? (int) cells : 0;
	}

	private static boolean fits(int cells) {
		return cells >= 1 && cells <= DungeonMapData.GRID;
	}
}
