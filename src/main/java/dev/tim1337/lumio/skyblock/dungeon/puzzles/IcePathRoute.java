package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import java.util.List;

/**
 * The Ice Path's route and when it is worked out again, without the game. The route found when the silverfish is first seen is kept; while the
 * silverfish moves, nothing changes. Only once it rests (its place unchanged for {@link #STILL_TICKS}) is it looked at: on a cell of the route, the
 * route stays and the part behind it counts as done; off the route, the route is worked out once more, from where it rests.
 */
final class IcePathRoute {
	/**
	 * How long the silverfish's place must stay the same to count as resting, in client ticks. The server sends a moving mob's place every 3
	 * ticks at most, a packet can come a tick or two late, and the last step of a slide is followed by nothing: 10 ticks (half a second) are
	 * three of those updates in a row without a change, so a slide is never taken for a rest, and a rest is seen half a second after it began
	 * (up to a quarter second more, as the solver looks a few times a second).
	 */
	static final int STILL_TICKS = 10;
	/** How far the place must change between two looks to count as a move, in blocks: a resting mob's place does not change at all. */
	static final double MOVED_BLOCKS = 0.05;

	/** What a look at the silverfish changed. */
	enum Change {
		/** Nothing: it moves, or rests where it rested before. */
		NONE,
		/** The route was worked out (anew), or found to be missing. */
		WORKED_OUT,
		/** It rests on the route: the part behind it is done. */
		DONE_MARKED
	}

	/** The ice, read only when a route is worked out: the stops of a shortest way out from a place (room x and z), empty when there is none. */
	interface Board {
		List<int[]> wayOut(int x, int z);
	}

	/** The cells the silverfish stops at along the route, from where it was worked out to the way out; empty when there is none. */
	private List<int[]> stops = List.of();
	private boolean workedOut;
	/** Where the route was last worked out from. */
	private final int[] from = new int[2];
	/** Where the silverfish rests on the route: the slide (from stop i to stop i + 1) it lies on, and its cell; before that the route's start. */
	private int doneSlide;
	private final int[] doneAt = new int[2];
	private boolean seen;
	private double lastX;
	private double lastY;
	private double lastZ;
	private long movedAt;
	/** Whether the current rest was looked at already: each rest is handled once. */
	private boolean restHandled;
	private int timesWorkedOut;
	private String reason = "";

	/**
	 * One look at the silverfish.
	 *
	 * @param cellX the room x of the block it is on, from the server's place of it
	 * @param cellZ the room z of that block
	 * @param x the server's place of it, to tell a move
	 * @param tick the client's tick count now
	 * @return what changed
	 */
	Change update(int cellX, int cellZ, double x, double y, double z, long tick, Board board) {
		if (!seen || Math.abs(x - lastX) > MOVED_BLOCKS || Math.abs(y - lastY) > MOVED_BLOCKS || Math.abs(z - lastZ) > MOVED_BLOCKS) {
			seen = true;
			lastX = x;
			lastY = y;
			lastZ = z;
			movedAt = tick;
			restHandled = false;
			if (!workedOut) {
				workOut(cellX, cellZ, board, "start");
				return Change.WORKED_OUT;
			}
			return Change.NONE;
		}
		if (restHandled || tick - movedAt < STILL_TICKS) {
			return Change.NONE;
		}
		restHandled = true;
		int slide = slideOf(cellX, cellZ);
		if (slide >= 0) {
			boolean changed = slide != doneSlide || doneAt[0] != cellX || doneAt[1] != cellZ;
			doneSlide = slide;
			doneAt[0] = cellX;
			doneAt[1] = cellZ;
			return changed ? Change.DONE_MARKED : Change.NONE;
		}
		if (stops.isEmpty() && from[0] == cellX && from[1] == cellZ) {
			// no route from here was found already; the board does not change
			return Change.NONE;
		}
		workOut(cellX, cellZ, board, "rested off the route");
		return Change.WORKED_OUT;
	}

	private void workOut(int cellX, int cellZ, Board board, String why) {
		stops = board.wayOut(cellX, cellZ);
		workedOut = true;
		from[0] = cellX;
		from[1] = cellZ;
		doneSlide = 0;
		doneAt[0] = cellX;
		doneAt[1] = cellZ;
		timesWorkedOut++;
		reason = why;
	}

	/** @return the last slide of the route whose line holds a cell (its two ends included), or -1 when the cell is not on the route */
	private int slideOf(int cellX, int cellZ) {
		if (stops.size() == 1) {
			return stops.getFirst()[0] == cellX && stops.getFirst()[1] == cellZ ? 0 : -1;
		}
		for (int i = stops.size() - 2; i >= 0; i--) {
			int[] a = stops.get(i);
			int[] b = stops.get(i + 1);
			boolean alongX = a[1] == cellZ && b[1] == cellZ && cellX >= Math.min(a[0], b[0]) && cellX <= Math.max(a[0], b[0]);
			boolean alongZ = a[0] == cellX && b[0] == cellX && cellZ >= Math.min(a[1], b[1]) && cellZ <= Math.max(a[1], b[1]);
			if (alongX || alongZ) {
				return i;
			}
		}
		return -1;
	}

	/** @return the route's stops, from where it was worked out to the way out; empty when there is none */
	List<int[]> stops() {
		return stops;
	}

	/** @return whether a route was worked out and none was found */
	boolean noRoute() {
		return workedOut && stops.isEmpty();
	}

	/** @return where the route was last worked out from: room x and z */
	int[] from() {
		return from;
	}

	/** @return the slide the silverfish rests on: the route before it, and the part of it up to {@link #doneAt()}, are done */
	int doneSlide() {
		return doneSlide;
	}

	/** @return the block the silverfish rests on along the route: room x and z */
	int[] doneAt() {
		return doneAt;
	}

	/** @return how often the route was worked out since the run began (for the debug probe) */
	int timesWorkedOut() {
		return timesWorkedOut;
	}

	/** @return why the route was last worked out (for the debug probe) */
	String reason() {
		return reason;
	}

	/** Forgets everything: a new run. */
	void reset() {
		stops = List.of();
		workedOut = false;
		seen = false;
		restHandled = false;
		doneSlide = 0;
		timesWorkedOut = 0;
		reason = "";
	}
}
