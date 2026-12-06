package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * When the Ice Path's route is worked out again: only when the silverfish rests off the route. A board of our own (room x and z): the door side
 * (z 24) walled but for its gap (x 14 to 16), and one block at x 15 on the far side (z 8), so from the far corner (23, 8) the route slides along
 * the far side to x 16, then toward the door side and out (16, 24). The solver looks every {@link #LOOK_TICKS} ticks, as in the game.
 */
class IcePathRouteTest {
	private static final int LOOK_TICKS = 5;

	private final SlideBoard ice = new SlideBoard();
	private int boardReads;
	private final IcePathRoute.Board board = (x, z) -> {
		boardReads++;
		return ice.wayOut(x, z);
	};
	private IcePathRoute route;
	private long tick;

	@BeforeEach
	void setUp() {
		for (int x = SlideBoard.MIN_X; x <= SlideBoard.MAX_X; x++) {
			ice.setStone(x, SlideBoard.MAX_Z, x < SlideBoard.GAP_MIN_X || x > SlideBoard.GAP_MAX_X);
		}
		ice.setStone(15, SlideBoard.MIN_Z, true);
		route = new IcePathRoute();
		tick = 0;
		assertEquals(IcePathRoute.Change.WORKED_OUT, look(23, 8), "the route is worked out when the silverfish is first seen");
		assertStops(route.stops(), 23, 8, 16, 8, 16, 24);
	}

	/** One look of the solver at the silverfish resting or moving on a block (its middle), then the solver's next look is due. */
	private IcePathRoute.Change look(int x, int z) {
		IcePathRoute.Change change = route.update(x, z, x + 0.5, 67, z + 0.5, tick, board);
		tick += LOOK_TICKS;
		return change;
	}

	/** Looks at a resting silverfish until it counts as resting, and @return every change seen meanwhile, the last one first. */
	private IcePathRoute.Change rest(int x, int z) {
		IcePathRoute.Change last = IcePathRoute.Change.NONE;
		int changes = 0;
		for (int waited = 0; waited <= IcePathRoute.STILL_TICKS + LOOK_TICKS; waited += LOOK_TICKS) {
			IcePathRoute.Change change = look(x, z);
			if (change != IcePathRoute.Change.NONE) {
				last = change;
				changes++;
			}
		}
		assertTrue(changes <= 1, "one rest changes the route at most once");
		return last;
	}

	@Test
	void slidingAlongTheRouteNeverWorksItOutAgain() {
		List<int[]> drawn = route.stops();
		for (int x = 22; x >= 16; x--) {
			assertEquals(IcePathRoute.Change.NONE, look(x, 8));
			assertSame(drawn, route.stops(), "the drawn route stays exactly as it is while the silverfish slides");
			assertEquals(0, route.doneSlide());
		}
		for (int z = 9; z <= 21; z += 3) {
			assertEquals(IcePathRoute.Change.NONE, look(16, z));
			assertSame(drawn, route.stops());
		}
		assertEquals(1, route.timesWorkedOut());
	}

	@Test
	void restingOnTheRouteKeepsItAndMarksTheDonePart() {
		look(20, 8);
		look(17, 8);
		List<int[]> drawn = route.stops();
		assertEquals(IcePathRoute.Change.DONE_MARKED, rest(16, 8));
		assertSame(drawn, route.stops(), "the route is kept");
		assertEquals(1, route.timesWorkedOut());
		// the first slide is done: the silverfish rests at the start of the second
		assertEquals(1, route.doneSlide());
		assertArrayEquals(new int[] {16, 8}, route.doneAt());
		assertEquals(IcePathRoute.Change.NONE, look(16, 8), "a rest is handled once");
	}

	@Test
	void restingInTheMiddleOfASlideOfTheRouteKeepsIt() {
		look(20, 8);
		assertEquals(IcePathRoute.Change.DONE_MARKED, rest(19, 8));
		assertEquals(0, route.doneSlide());
		assertArrayEquals(new int[] {19, 8}, route.doneAt());
		assertEquals(1, route.timesWorkedOut());
	}

	@Test
	void restingOffTheRouteWorksItOutOnceFromThere() {
		// pushed toward the door side instead of across: it slides along x 23 and stops before the wall
		for (int z = 11; z <= 23; z += 4) {
			assertEquals(IcePathRoute.Change.NONE, look(23, z));
		}
		int readsBefore = boardReads;
		assertEquals(IcePathRoute.Change.WORKED_OUT, rest(23, 23));
		assertEquals(2, route.timesWorkedOut());
		assertEquals(readsBefore + 1, boardReads, "the board is read once, for the new route");
		assertArrayEquals(new int[] {23, 23}, route.stops().getFirst(), "the new route starts where the silverfish rests");
		assertEquals("rested off the route", route.reason());
		assertFalse(route.noRoute());
		for (int i = 0; i < 10; i++) {
			assertEquals(IcePathRoute.Change.NONE, look(23, 23));
		}
		assertEquals(2, route.timesWorkedOut());
	}

	@Test
	void movingOffTheRouteButNotYetAtRestKeepsTheRoute() {
		List<int[]> drawn = route.stops();
		assertEquals(IcePathRoute.Change.NONE, look(23, 15));
		// one look on its last block: not still long enough yet
		assertEquals(IcePathRoute.Change.NONE, look(23, 23));
		assertEquals(IcePathRoute.Change.NONE, look(23, 23));
		assertTrue(LOOK_TICKS < IcePathRoute.STILL_TICKS);
		assertSame(drawn, route.stops());
		assertEquals(1, route.timesWorkedOut());
		// a short stop off the route, then on along it: still nothing worked out
		assertEquals(IcePathRoute.Change.NONE, look(20, 23));
		assertEquals(IcePathRoute.Change.NONE, look(18, 23));
		assertEquals(1, route.timesWorkedOut());
	}

	@Test
	void restingWhereNoRouteIsLeftSaysSoOnce() {
		// a corner block walled in by two blocks and the ice's two ends: no way out from it
		ice.setStone(8, 8, true);
		ice.setStone(7, 9, true);
		look(11, 8);
		assertEquals(IcePathRoute.Change.WORKED_OUT, rest(7, 8));
		assertTrue(route.noRoute());
		assertArrayEquals(new int[] {7, 8}, route.from());
		for (int i = 0; i < 10; i++) {
			assertEquals(IcePathRoute.Change.NONE, look(7, 8), "no route from here is said, not looked for again");
		}
		assertEquals(2, route.timesWorkedOut());
	}

	@Test
	void aTeleportCountsAtOnce() {
		// a jump of many blocks between two looks, as a teleport of the server moves it: a move like any other, then a rest
		assertEquals(IcePathRoute.Change.NONE, look(11, 20));
		assertEquals(IcePathRoute.Change.WORKED_OUT, rest(11, 20));
		assertArrayEquals(new int[] {11, 20}, route.stops().getFirst());
	}

	private static void assertStops(List<int[]> stops, int... places) {
		assertEquals(places.length / 2, stops.size(), "stops");
		for (int i = 0; i < stops.size(); i++) {
			assertArrayEquals(new int[] {places[2 * i], places[2 * i + 1]}, stops.get(i));
		}
	}
}
