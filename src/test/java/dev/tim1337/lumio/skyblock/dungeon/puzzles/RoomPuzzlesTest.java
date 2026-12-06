package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The solvers' own logic, without the game: the best Tic Tac Toe move, the way out of Ice Path, the lever order. */
class RoomPuzzlesTest {
	private static char[] board(String rows) {
		return rows.replace('.', TicTacToePuzzle.EMPTY).toCharArray();
	}

	@Test
	void ticTacToeWinsWhenItCan() {
		// X to move with two in the top row
		assertEquals(2, TicTacToePuzzle.bestMove(board("XX.OO...."), 'X'));
	}

	@Test
	void ticTacToeBlocksALine() {
		// O has two in the middle column; X must take the bottom of it
		assertEquals(7, TicTacToePuzzle.bestMove(board(".OX.O.X.."), 'X'));
	}

	@Test
	void ticTacToeKnowsTheWinner() {
		assertEquals('O', TicTacToePuzzle.winner(board("O..O..O..")));
		assertEquals(TicTacToePuzzle.EMPTY, TicTacToePuzzle.winner(board("XO.......")));
		assertEquals(-1, TicTacToePuzzle.bestMove(board("XOXXOOOXX"), 'X'));
	}

	@Test
	void icePathSlidesToTheWayOut() {
		SlideBoard ice = new SlideBoard();
		// the door side walled but for its gap, and one block on the far side to stop at
		for (int x = SlideBoard.MIN_X; x <= SlideBoard.MAX_X; x++) {
			ice.setStone(x, SlideBoard.MAX_Z, x < SlideBoard.GAP_MIN_X || x > SlideBoard.GAP_MAX_X);
		}
		ice.setStone(15, SlideBoard.MIN_Z, true);
		List<int[]> way = ice.wayOut(23, 8);
		assertEquals(3, way.size(), "two slides: along the far side to the block, then out through the gap");
		assertArrayEquals(new int[] {23, 8}, way.getFirst());
		assertArrayEquals(new int[] {16, 8}, way.get(1));
		assertArrayEquals(new int[] {16, 24}, way.getLast());
		// already in the gap: the way is where it stands
		assertEquals(1, ice.wayOut(15, 24).size());
		// a changed board is counted again: a block in the way makes the way longer, never wrong
		ice.setStone(16, 20, true);
		List<int[]> longer = ice.wayOut(23, 8);
		assertTrue(longer.size() > 3);
		for (int i = 0; i + 1 < longer.size(); i++) {
			int[] from = longer.get(i);
			int[] to = longer.get(i + 1);
			assertTrue(from[0] == to[0] || from[1] == to[1], "every step is a slide along one line");
		}
		int[] last = longer.getLast();
		assertEquals(SlideBoard.MAX_Z, last[1]);
		assertTrue(last[0] >= SlideBoard.GAP_MIN_X && last[0] <= SlideBoard.GAP_MAX_X);
	}

	@Test
	void icePathWithoutAWayOut() {
		SlideBoard ice = new SlideBoard();
		for (int x = SlideBoard.MIN_X; x <= SlideBoard.MAX_X; x++) {
			ice.setStone(x, SlideBoard.MAX_Z, true);
		}
		assertTrue(ice.wayOut(15, 16).isEmpty());
		assertTrue(ice.wayOut(0, 0).isEmpty(), "off the ice: no way");
	}

	@Test
	void waterBoardFlicksWhatIsDueFirst() {
		Map<WaterBoardPuzzle.Lever, List<Double>> left = new EnumMap<>(WaterBoardPuzzle.Lever.class);
		left.put(WaterBoardPuzzle.Lever.QUARTZ, new ArrayList<>(List.of(0.0, 10.0)));
		left.put(WaterBoardPuzzle.Lever.GOLD, new ArrayList<>(List.of(0.0)));
		left.put(WaterBoardPuzzle.Lever.EMERALD, new ArrayList<>(List.of(7.9)));
		left.put(WaterBoardPuzzle.Lever.WATER, new ArrayList<>(List.of(0.0)));
		assertEquals(WaterBoardPuzzle.Lever.GOLD, WaterBoardPuzzle.nextLever(left, -1));
		left.get(WaterBoardPuzzle.Lever.GOLD).clear();
		left.get(WaterBoardPuzzle.Lever.QUARTZ).removeFirst();
		left.get(WaterBoardPuzzle.Lever.WATER).clear();
		// after the water: emerald at 7.9 s comes before quartz at 10 s
		assertEquals(WaterBoardPuzzle.Lever.EMERALD, WaterBoardPuzzle.nextLever(left, 1.0));
	}

	@Test
	void theBundledSolutionsLoad() {
		Map<WaterBoardPuzzle.Lever, List<Double>> water = WaterBoardPuzzle.solution("0", "012");
		assertNotNull(water);
		assertEquals(List.of(7.9), water.get(WaterBoardPuzzle.Lever.EMERALD));
		assertFalse(BoulderPuzzle.solutions().isEmpty());
		assertFalse(CreeperBeamsPuzzle.pairs().isEmpty());
		assertEquals(7, RoomPuzzles.create(null).size());
	}
}
