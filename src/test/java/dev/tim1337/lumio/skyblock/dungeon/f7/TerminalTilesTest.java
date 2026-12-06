package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** The tile of every slot of a solved terminal, for each of the six: its meaning and its mark. */
class TerminalTilesTest {
	private static final int ROW = 9;

	private static Terminals.Cell pane(int slot, String color) {
		return new Terminals.Cell(slot, color + "_stained_glass_pane", 1, "", false);
	}

	private static Terminals.Cell item(int slot, String id, String name, boolean shines) {
		return new Terminals.Cell(slot, id, 1, name, shines);
	}

	/** @return the tiles of a menu of {@code rows} rows, its other slots the black frame */
	private static TerminalTiles.Tile[] tiles(Terminals.Kind kind, String title, int rows, List<Terminals.Cell> inner) {
		List<Terminals.Cell> cells = new ArrayList<>(inner);
		for (int slot = 0; slot < rows * ROW; slot++) {
			int at = slot;
			if (inner.stream().noneMatch(cell -> cell.slot() == at)) {
				cells.add(pane(slot, "black"));
			}
		}
		Terminals.Solution solution = Terminals.solve(kind, title, cells, Set.of(), Terminals.RubixMode.FEWEST, null);
		return TerminalTiles.of(kind, cells, solution, rows * ROW);
	}

	private static void assertTile(TerminalTiles.State state, String mark, TerminalTiles.Tile tile) {
		assertEquals(state, tile.state());
		assertEquals(mark, tile.mark());
	}

	@Test
	void panes() {
		TerminalTiles.Tile[] tiles = tiles(Terminals.Kind.PANES, "Correct all the panes!", 5, List.of(pane(11, "red"), pane(12, "lime")));
		assertTile(TerminalTiles.State.NEXT, null, tiles[11]);
		assertTile(TerminalTiles.State.DONE, null, tiles[12]);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[0]);
	}

	@Test
	void numbersShowTheirPlaceOnTheNextFew() {
		List<Terminals.Cell> cells = new ArrayList<>();
		int[] numbers = {4, 2, 5, 1, 3};
		for (int i = 0; i < numbers.length; i++) {
			cells.add(new Terminals.Cell(10 + i, "red_stained_glass_pane", numbers[i], String.valueOf(numbers[i]), false));
		}
		cells.add(new Terminals.Cell(16, "lime_stained_glass_pane", 6, "6", false));
		TerminalTiles.Tile[] tiles = tiles(Terminals.Kind.NUMBERS, "Click in order!", 4, cells);
		// 1 is next, 2 and 3 come after it with their place, 4 and 5 later without one, the green one is done
		assertTile(TerminalTiles.State.NEXT, "1", tiles[13]);
		assertTile(TerminalTiles.State.LATER, "2", tiles[11]);
		assertTile(TerminalTiles.State.LATER, "3", tiles[14]);
		assertTile(TerminalTiles.State.LATER, null, tiles[10]);
		assertTile(TerminalTiles.State.LATER, null, tiles[12]);
		assertTile(TerminalTiles.State.DONE, null, tiles[16]);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[0]);
	}

	@Test
	void rubixShowsTheClicksWithTheirDirection() {
		// toward red: orange is one right click back, blue one left click on, green two on, red done
		TerminalTiles.Tile[] tiles = tiles(Terminals.Kind.RUBIX, "Change all to same color!", 5, List.of(pane(12, "orange"), pane(13, "blue"),
			pane(14, "red"), pane(21, "red"), pane(22, "red"), pane(23, "green")));
		assertTile(TerminalTiles.State.NEXT, "-1", tiles[12]);
		assertTile(TerminalTiles.State.NEXT, "+1", tiles[13]);
		assertTile(TerminalTiles.State.DONE, null, tiles[14]);
		assertTile(TerminalTiles.State.NEXT, "+2", tiles[23]);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[0]);
	}

	@Test
	void startsWithAndSelect() {
		TerminalTiles.Tile[] tiles = tiles(Terminals.Kind.STARTS_WITH, "What starts with: 'B'?", 5, List.of(item(10, "bread", "Bread", false),
			item(11, "bone", "Bone", true), item(12, "apple", "Apple", false)));
		assertTile(TerminalTiles.State.NEXT, null, tiles[10]);
		// already clicked (it shines), and no answer at all: both gray
		assertTile(TerminalTiles.State.DONE, null, tiles[11]);
		assertTile(TerminalTiles.State.DONE, null, tiles[12]);
		TerminalTiles.Tile[] select = tiles(Terminals.Kind.SELECT, "Select all the BLUE items!", 6, List.of(item(10, "blue_wool", "Blue Wool", false),
			item(11, "light_blue_wool", "Light Blue Wool", false)));
		assertTile(TerminalTiles.State.NEXT, null, select[10]);
		assertTile(TerminalTiles.State.DONE, null, select[11]);
	}

	/** A melody of 5 rows: the column's marks in rows 0 and 4, lanes 1 to 3 in columns 1 to 5, buttons in column 7; lane 2 is played. */
	private static List<Terminals.Cell> melody(int column, int mover) {
		List<Terminals.Cell> cells = new ArrayList<>();
		cells.add(pane(column, "magenta"));
		cells.add(pane(4 * ROW + column, "magenta"));
		for (int lane = 1; lane <= 3; lane++) {
			for (int at = 1; at <= 5; at++) {
				cells.add(pane(lane * ROW + at, lane != 2 ? "white" : at == mover ? "lime" : "red"));
			}
			cells.add(item(lane * ROW + 7, lane == 2 ? "lime_terracotta" : "red_terracotta", "", false));
		}
		return cells;
	}

	@Test
	void melodyWhileThePaneIsAway() {
		TerminalTiles.Tile[] tiles = tiles(Terminals.Kind.MELODY, "Click the button on time!", 5, melody(3, 1));
		// the column to hit, marks and lanes alike
		assertTile(TerminalTiles.State.LATER, null, tiles[3]);
		assertTile(TerminalTiles.State.LATER, null, tiles[4 * ROW + 3]);
		assertTile(TerminalTiles.State.LATER, null, tiles[ROW + 3]);
		// the pane not in it yet, and its button wrong to click now
		assertTile(TerminalTiles.State.DONE, null, tiles[2 * ROW + 1]);
		assertTile(TerminalTiles.State.WRONG, null, tiles[2 * ROW + 7]);
		// the other lanes' buttons, and the lanes' other panes
		assertTile(TerminalTiles.State.DONE, null, tiles[ROW + 7]);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[ROW + 1]);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[2 * ROW + 2]);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[0]);
	}

	@Test
	void melodyWhileThePaneIsInTheColumn() {
		TerminalTiles.Tile[] tiles = tiles(Terminals.Kind.MELODY, "Click the button on time!", 5, melody(3, 3));
		assertTile(TerminalTiles.State.NEXT, null, tiles[2 * ROW + 3]);
		assertTile(TerminalTiles.State.NEXT, null, tiles[2 * ROW + 7]);
		assertTile(TerminalTiles.State.DONE, null, tiles[3 * ROW + 7]);
	}

	@Test
	void slotsWithoutACellAreEmpty() {
		TerminalTiles.Tile[] tiles = TerminalTiles.of(Terminals.Kind.PANES, List.of(pane(3, "red")), Terminals.Solution.NONE, 9);
		assertTile(TerminalTiles.State.EMPTY, null, tiles[0]);
		assertTile(TerminalTiles.State.DONE, null, tiles[3]);
		assertNull(tiles[8].mark());
	}

	@Test
	void everyPracticeTerminalHasTilesForAllItsSlots() {
		for (Terminals.Kind kind : TerminalSim.KINDS) {
			TerminalSim sim = TerminalSim.create(kind, new Random(7));
			TerminalTiles.Tile[] tiles = TerminalTiles.of(kind, sim.cells(), sim.solution(), sim.rows() * ROW);
			assertEquals(sim.rows() * ROW, tiles.length, kind.name());
			for (TerminalTiles.Tile tile : tiles) {
				assertNotNull(tile, kind.name());
			}
		}
	}
}
