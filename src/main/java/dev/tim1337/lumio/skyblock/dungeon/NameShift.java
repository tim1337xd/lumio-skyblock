package dev.tim1337.lumio.skyblock.dungeon;

/**
 * Whether a room's name on the dungeon map stands on its room's top edge instead of its usual place: while a player's marker (a teammate's head
 * or arrow, or the player's own arrow) covers the name's usual place, it goes to the top edge, and back once none does. Each way waits a moment,
 * the way back longer, so a marker that passes over the name or walks along its edge does not make it jump to and fro; the move itself is
 * instant. Kept per room, nothing allocated per frame. Plain logic, tested without the game.
 */
final class NameShift {
	/** How long a marker must cover a name before it moves, and how long none may before it comes back. */
	static final long MOVE_MILLIS = 500;
	static final long BACK_MILLIS = 1_000;
	private static final long NOT_PENDING = Long.MIN_VALUE;

	private static final int ROOMS = DungeonMapData.GRID * DungeonMapData.GRID;
	private final boolean[] moved = new boolean[ROOMS];
	/** Since when a room's name has been covered (or uncovered) against where it stands, or {@link #NOT_PENDING}. */
	private final long[] since = new long[ROOMS];

	NameShift() {
		reset();
	}

	/**
	 * Every frame the room's name is drawn.
	 *
	 * @param covered whether a marker covers the name's usual place now
	 * @return whether the name stands on the room's top edge in this frame
	 */
	boolean moved(int room, boolean covered, long now) {
		if (covered == moved[room]) {
			since[room] = NOT_PENDING;
			return moved[room];
		}
		if (since[room] == NOT_PENDING) {
			since[room] = now;
		}
		if (now - since[room] >= (covered ? MOVE_MILLIS : BACK_MILLIS)) {
			moved[room] = covered;
			since[room] = NOT_PENDING;
		}
		return moved[room];
	}

	/** @return whether the room's name stands on its top edge, as last decided */
	boolean moved(int room) {
		return moved[room];
	}

	/** Every name back at its usual place, as at a run's start. */
	void reset() {
		java.util.Arrays.fill(moved, false);
		java.util.Arrays.fill(since, NOT_PENDING);
	}

	/**
	 * @param half a marker's half size: it covers a square around its middle
	 * @return whether a marker at x, y covers a name's rectangle (they overlap)
	 */
	static boolean covers(float x, float y, float half, float nameX, float nameY, float nameWidth, float nameHeight) {
		return x + half > nameX && x - half < nameX + nameWidth && y + half > nameY && y - half < nameY + nameHeight;
	}
}
