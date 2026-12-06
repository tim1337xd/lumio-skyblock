package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

/**
 * Two runs in a row, as Hypixel plays them: every run is its own server, so a world change lies between two runs (a requeue as well as a new
 * party finder run), and leaving early goes to the Dungeon Hub. The map of the run before, its map id (1024 in every run) and its grid are
 * forgotten through the dungeon's own reset, the one a world change and leaving call; the next run is drawn at the last run's scale until its
 * layout is known and takes its own grid as soon as it is.
 */
class MapRunTest {
	private static final int SIZE = 128;
	private static final int STEP_GAP = 4;
	private static final int MAP_ID = 1024;
	private static final byte ENTRANCE = 30;
	private static final byte ROOM = 63;

	@Test
	void sixBySixThenSixByFive() {
		MapRun run = listening();
		inRun(run, layout(6, 6, 5, 5, 16, true));
		assertGrid(run, 6, 6);
		worldChange();
		assertGrid(run, 6, 6);
		assertEquals(0, run.decidedColumns(), "the new run's grid is not decided before its layout is known");
		assertEquals(MapSource.NONE, run.source.sent(), "the last run's map id is forgotten");
		assertFalse(run.map.known());
		// the M4 run's start: its entrance alone tells the grid
		inRun(run, layout(6, 5, 5, 16, 16, false));
		assertGrid(run, 6, 5);
		run.read(layout(6, 5, 5, 16, 16, true));
		assertGrid(run, 6, 5);
	}

	@Test
	void fourByFourThenSixBySix() {
		MapRun run = listening();
		inRun(run, layout(4, 4, 22, 22, 18, true));
		assertGrid(run, 4, 4);
		worldChange();
		assertGrid(run, 4, 4);
		inRun(run, layout(6, 6, 5, 5, 16, false));
		assertGrid(run, 6, 6);
	}

	@Test
	void aRunLeftEarlyThenANewOne() {
		MapRun run = listening();
		// left at its start: only the entrance was on the map
		inRun(run, layout(6, 6, 5, 5, 16, false));
		assertGrid(run, 6, 6);
		worldChange();
		inRun(run, layout(4, 4, 22, 22, 18, false));
		assertGrid(run, 4, 4);
		// left before the map came at all: nothing of this run was decided, the next takes its own
		worldChange();
		enter();
		assertGrid(run, 4, 4);
		worldChange();
		inRun(run, layout(6, 5, 5, 16, 16, false));
		assertGrid(run, 6, 5);
	}

	@Test
	void withoutTheResetTheGridWouldStay() {
		// what the reset guards against: the same map id with another layout, read without a run's end in between, keeps the first grid
		MapRun run = new MapRun();
		assertTrue(run.read(layout(6, 6, 5, 5, 16, true)));
		assertFalse(run.read(layout(6, 5, 5, 16, 16, true)));
		assertGrid(run, 6, 6);
	}

	/** @return the run's map, listening to the dungeon as the map panel's does */
	private static MapRun listening() {
		MapRun run = new MapRun();
		Dungeon.listen(run);
		return run;
	}

	/** In a run: the scoreboard told the Catacombs, and the server sent the dungeon map. */
	private static void inRun(MapRun run, byte[] colors) {
		enter();
		assertTrue(run.source.sent(MAP_ID, true, DungeonMapData.looksLikeDungeon(colors)));
		assertEquals(MAP_ID, run.source.pick(MapSource.NONE));
		run.read(colors);
		run.keepGrid();
	}

	private static void assertGrid(MapRun run, int columns, int rows) {
		assertEquals(columns, run.fitColumns(), "columns");
		assertEquals(rows, run.fitRows(), "rows");
	}

	/** The scoreboard told the Catacombs: as {@link Dungeon#tick} sets it. */
	private static void enter() {
		try {
			Field in = Dungeon.class.getDeclaredField("inDungeon");
			in.setAccessible(true);
			in.set(null, true);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A world change (and leaving for the Dungeon Hub): the dungeon's own reset, which tells its listeners the run was left. */
	private static void worldChange() {
		try {
			Method reset = Dungeon.class.getDeclaredMethod("reset");
			reset.setAccessible(true);
			reset.invoke(null);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		assertFalse(Dungeon.in());
	}

	/**
	 * A dungeon map as the game draws it: the entrance on the bottom row, and with {@code whole} every other cell a room.
	 *
	 * @param startX where the grid starts across, the game centring the dungeon on its map
	 * @param startY the same down
	 * @param room   a room's size in map pixels
	 */
	private static byte[] layout(int columns, int rows, int startX, int startY, int room, boolean whole) {
		byte[] colors = new byte[SIZE * SIZE];
		int step = room + STEP_GAP;
		for (int row = 0; row < rows; row++) {
			for (int column = 0; column < columns; column++) {
				boolean entrance = row == rows - 1 && column == 1;
				if (!entrance && !whole) {
					continue;
				}
				for (int y = 0; y < room; y++) {
					java.util.Arrays.fill(colors, startX + column * step + (startY + row * step + y) * SIZE,
						startX + column * step + room + (startY + row * step + y) * SIZE, entrance ? ENTRANCE : ROOM);
				}
			}
		}
		return colors;
	}
}
