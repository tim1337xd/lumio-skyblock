package dev.tim1337.lumio.skyblock.dungeon;

/**
 * How the dungeon map sits in its panel: the panel has one size for every dungeon, a 6×6 grid's at the Size setting, and the dungeon's own grid
 * (6×6, 6×5, 5×5, 4×4…) is scaled to fill it, so a smaller dungeon has larger rooms. The rooms stay square: the largest size that fits both ways,
 * the band left over the other way split evenly on its two sides. The grid is decided once a run's layout is known. Plain logic, tested without
 * the game.
 *
 * @param columns the grid's columns
 * @param rows    its rows
 * @param scale   panel pixels per map pixel
 * @param left    where the grid's first room starts, from the inside's left
 * @param top     the same from the inside's top
 * @param width   the grid's width, in panel pixels
 * @param height  its height
 */
record MapFit(int columns, int rows, float scale, float left, float top, float width, float height) {
	/**
	 * @param columns      the dungeon's columns
	 * @param rows         its rows
	 * @param roomSize     a room's size on the map, in map pixels
	 * @param gap          the gap between two rooms, in map pixels
	 * @param insideWidth  the panel's inside, in panel pixels
	 * @param insideHeight the same down
	 */
	static MapFit of(int columns, int rows, int roomSize, int gap, float insideWidth, float insideHeight) {
		float spanX = columns * roomSize + (columns - 1) * gap;
		float spanY = rows * roomSize + (rows - 1) * gap;
		// one scale both ways keeps the rooms square; the way with room to spare gets an even band on each side
		float scale = Math.min(insideWidth / spanX, insideHeight / spanY);
		float width = spanX * scale;
		float height = spanY * scale;
		return new MapFit(columns, rows, scale, (insideWidth - width) / 2f, (insideHeight - height) / 2f, width, height);
	}

	/** How much larger than in a 6×6 grid the marks, doors and players may grow in a smaller grid's larger rooms, so they never get oversized. */
	static final float ICON_MOST = 1.25f;

	/**
	 * @param room  the map's room size of a 6×6 grid, in map pixels
	 * @param gap   the gap between two rooms, the same
	 * @param scale panel pixels per map pixel, from the Size setting
	 * @param pad   the panel's padding on each side
	 * @return the panel's outer width and height: a 6×6 grid's, for every dungeon
	 */
	static int panel(int room, int gap, float scale, int pad) {
		int cells = DungeonMapData.GRID;
		return Math.round((cells * room + (cells - 1) * gap) * scale) + 2 * pad;
	}

	/**
	 * @param room      a room's size as drawn, in panel pixels
	 * @param wholeRoom a room's size in a 6×6 grid in the same panel
	 * @return how much larger the marks, doors and players are drawn than in a 6×6 grid: as the rooms grow, at most {@link #ICON_MOST}
	 */
	static float iconScale(float room, float wholeRoom) {
		return wholeRoom <= 0f ? 1f : Math.clamp(room / wholeRoom, 1f, ICON_MOST);
	}

	/** @return a room's size in panel pixels in a 6×6 grid of the map's usual rooms, filling a panel's inside */
	static float wholeRoom(int room, int gap, float inside) {
		int cells = DungeonMapData.GRID;
		return room * inside / (cells * room + (cells - 1) * gap);
	}

	/** @return the columns to fit: the run's, once decided (above 0), else the last run's, so the scale does not change when it is */
	static int columns(int decided, LastMapGrid last) {
		return decided > 0 ? decided : last.columns();
	}

	/** @return the rows to fit, the same way as {@link #columns} */
	static int rows(int decided, LastMapGrid last) {
		return decided > 0 ? decided : last.rows();
	}

	/**
	 * @return the cells a grid needs along one side: as many as the layout tells, more only where a room of the map lies beyond them (a layout
	 *         the game drew otherwise than centred), so no room is ever cut off
	 */
	static int needed(int fromLayout, DungeonMapData.Kind[] kinds, int grid, boolean columns) {
		int needed = fromLayout;
		for (int t = 0; t < kinds.length; t++) {
			if (kinds[t] != null) {
				needed = Math.max(needed, (columns ? t % grid : t / grid) + 1);
			}
		}
		return needed;
	}
}
