package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The map's panel has one size for every dungeon, the 6×6 grid's at the Size setting: the dungeon's grid is scaled to fill it, its rooms square
 * and as large as fit both ways, the band left over split evenly. The marks and markers grow with the rooms up to a limit. Before a run's layout
 * is known, the last run's grid gives the scale.
 */
class MapFitTest {
	private static final int ROOM = 16;
	private static final int GAP = 4;
	private static final int PAD = 6;
	/** Panel pixels per map pixel: the Size setting's 1.6 at the map's 1.25. */
	private static final float SCALE = 2f;
	/** The panel's inside, the same for every dungeon: six rooms of 16 and five gaps of 4, at 2 panel pixels a map pixel. */
	private static final float INSIDE = 116 * SCALE;

	@ParameterizedTest
	@CsvSource({
		// columns, rows, room size, the grid's start across and down as the game draws it
		"6, 6, 16, 5, 5",
		"6, 5, 16, 5, 16",
		"5, 5, 16, 16, 16",
		"4, 5, 18, 22, 11",
		"4, 4, 18, 22, 22"})
	void eachLayoutFillsTheSamePanel(int columns, int rows, int roomSize, int startX, int startY) {
		assertEquals(columns, DungeonMapData.cellsFrom(startX, roomSize));
		assertEquals(rows, DungeonMapData.cellsFrom(startY, roomSize));
		assertEquals(INSIDE + 2 * PAD, MapFit.panel(ROOM, GAP, SCALE, PAD), 0.001f);
		MapFit fit = MapFit.of(columns, rows, roomSize, GAP, INSIDE, INSIDE);
		assertEquals(columns, fit.columns());
		assertEquals(rows, fit.rows());
		// the grid reaches across the panel's inside the longer way; the other way the band left over is split evenly
		assertEquals(INSIDE, Math.max(fit.width(), fit.height()), 0.001f);
		assertEquals(INSIDE, fit.left() * 2 + fit.width(), 0.001f);
		assertEquals(INSIDE, fit.top() * 2 + fit.height(), 0.001f);
		assertEquals(fit.left(), (INSIDE - fit.width()) / 2f, 0.001f);
		// the rooms are square: one scale both ways, and the last room ends at the grid's edge, no empty cell after it
		assertEquals(fit.width(), ((columns - 1) * (roomSize + GAP) + roomSize) * fit.scale(), 0.001f);
		assertEquals(fit.height(), ((rows - 1) * (roomSize + GAP) + roomSize) * fit.scale(), 0.001f);
	}

	@Test
	void smallerGridsHaveLargerRooms() {
		float six = room(6, 6, 16);
		float m4 = room(6, 5, 16);
		float five = room(5, 5, 16);
		float fourByFive = room(4, 5, 18);
		float four = room(4, 4, 18);
		// 6×6: rooms of 16 at the Size setting's scale; M4 (6×5) is as wide, so its rooms are as large
		assertEquals(ROOM * SCALE, six, 0.001f);
		assertEquals(six, m4, 0.001f);
		// 5×5: five rooms and four gaps across the six rooms' width; 4×4: four rooms of 18 and three gaps
		assertEquals(16 * INSIDE / 96f, five, 0.001f);
		assertEquals(18 * INSIDE / 84f, four, 0.001f);
		assertEquals(18 * INSIDE / 106f, fourByFive, 0.001f);
		assertTrue(five > six && four > five);
	}

	@Test
	void aGridNotSquareIsCentredTheShortWay() {
		MapFit m4 = MapFit.of(6, 5, 16, GAP, INSIDE, INSIDE);
		assertEquals(0f, m4.left(), 0.001f);
		// one room and one gap less down: half of it above, half below
		assertEquals((ROOM + GAP) * SCALE / 2f, m4.top(), 0.001f);
		MapFit fourByFive = MapFit.of(4, 5, 18, GAP, INSIDE, INSIDE);
		assertEquals(0f, fourByFive.top(), 0.001f);
		assertEquals((INSIDE - fourByFive.width()) / 2f, fourByFive.left(), 0.001f);
		assertTrue(fourByFive.left() > 0f);
	}

	@Test
	void theMarksGrowWithTheRoomsUpToALimit() {
		float six = room(6, 6, 16);
		assertEquals(1f, MapFit.iconScale(six, six), 0.001f);
		assertEquals(1f, MapFit.iconScale(room(6, 5, 16), six), 0.001f);
		// 5×5 and 4×5 grow with their rooms, under the limit
		assertEquals(116f / 96f, MapFit.iconScale(room(5, 5, 16), six), 0.001f);
		assertEquals(18f * 116f / 106f / 16f, MapFit.iconScale(room(4, 5, 18), six), 0.001f);
		// 4×4's rooms are about 1.55 times as large, its marks only 1.25 times
		assertTrue(room(4, 4, 18) / six > 1.5f);
		assertEquals(MapFit.ICON_MOST, MapFit.iconScale(room(4, 4, 18), six), 0.001f);
		assertEquals(1.25f, MapFit.ICON_MOST, 0.001f);
	}

	@Test
	void theSizeSettingSizesThePanel() {
		assertEquals(116 + 2 * PAD, MapFit.panel(ROOM, GAP, 1f, PAD));
		assertEquals(Math.round(116 * 1.6f) + 2 * PAD, MapFit.panel(ROOM, GAP, 1.6f, PAD));
		// the rooms follow it, the marks' share stays
		MapFit small = MapFit.of(4, 4, 18, GAP, 116, 116);
		MapFit large = MapFit.of(4, 4, 18, GAP, INSIDE, INSIDE);
		assertEquals(SCALE, large.scale() / small.scale(), 0.001f);
	}

	@Test
	void beforeTheLayoutTheLastRunsGridGivesTheScale() {
		LastMapGrid last = new LastMapGrid();
		last.keep(5, 5);
		// a new run: its grid not decided yet, so the last run's; once decided, its own
		assertEquals(5, MapFit.columns(0, last));
		assertEquals(5, MapFit.rows(0, last));
		assertEquals(4, MapFit.columns(4, last));
		assertEquals(6, MapFit.rows(6, last));
		// the same dungeon again: the scale at its start and with its layout is the same, nothing jumps
		MapFit waiting = MapFit.of(MapFit.columns(0, last), MapFit.rows(0, last), 16, GAP, INSIDE, INSIDE);
		MapFit decided = MapFit.of(MapFit.columns(5, last), MapFit.rows(5, last), 16, GAP, INSIDE, INSIDE);
		assertEquals(waiting, decided);
		// and from a saved state, after a game start
		JsonObject saved = new JsonObject();
		last.write(saved);
		LastMapGrid read = new LastMapGrid();
		read.read(saved);
		assertEquals(waiting, MapFit.of(MapFit.columns(0, read), MapFit.rows(0, read), 16, GAP, INSIDE, INSIDE));
	}

	@Test
	void aRoomBeyondTheLayoutWidensTheGrid() {
		DungeonMapData.Kind[] kinds = new DungeonMapData.Kind[36];
		kinds[1 + 4 * 6] = DungeonMapData.Kind.ENTRANCE;
		assertEquals(5, MapFit.needed(5, kinds, 6, false));
		kinds[2 + 5 * 6] = DungeonMapData.Kind.NORMAL;
		assertEquals(6, MapFit.needed(5, kinds, 6, false));
		assertEquals(5, MapFit.needed(5, kinds, 6, true));
	}

	@Test
	void theLastGridIsSixBySixTheFirstTime() {
		LastMapGrid last = new LastMapGrid();
		assertEquals(6, last.columns());
		assertEquals(6, last.rows());
		last.read(new JsonObject());
		assertEquals(6, last.columns());
		assertEquals(6, last.rows());
	}

	@Test
	void theLastGridIsKeptAcrossGameStarts() {
		LastMapGrid last = new LastMapGrid();
		assertTrue(last.keep(6, 5));
		assertEquals(false, last.keep(6, 5));
		JsonObject saved = new JsonObject();
		last.write(saved);
		LastMapGrid next = new LastMapGrid();
		next.read(saved);
		assertEquals(6, next.columns());
		assertEquals(5, next.rows());
		assertTrue(next.keep(5, 5));
		next.write(saved);
		LastMapGrid third = new LastMapGrid();
		third.read(saved);
		assertEquals(5, third.columns());
		assertEquals(5, third.rows());
	}

	@Test
	void aBrokenSavedGridIsSixBySix() {
		JsonObject saved = new JsonObject();
		JsonObject grid = new JsonObject();
		grid.addProperty("columns", 9);
		grid.addProperty("rows", "five");
		saved.add(LastMapGrid.KEY, grid);
		LastMapGrid last = new LastMapGrid();
		last.read(saved);
		assertEquals(6, last.columns());
		assertEquals(6, last.rows());
		saved.addProperty(LastMapGrid.KEY, 4);
		last.read(saved);
		assertEquals(6, last.columns());
		assertEquals(6, last.rows());
	}

	/** @return a room's size in panel pixels, for a grid in the panel */
	private static float room(int columns, int rows, int roomSize) {
		return roomSize * MapFit.of(columns, rows, roomSize, GAP, INSIDE, INSIDE).scale();
	}
}
