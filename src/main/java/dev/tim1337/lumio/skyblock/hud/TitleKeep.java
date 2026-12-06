package dev.tim1337.lumio.skyblock.hud;

/**
 * Whether a title of ours that must stay for its whole time (a rare Diana mob's) still shows as it should, without the game: the game's title slot
 * is shared with the server, whose times packet sets the time of whatever title shows (the game recomputes the time left of the title on screen,
 * so a "0 0 0" from the server ends ours at once) and whose clear packet empties the slot. Neither is a title of the server's own: ours is shown
 * again for what is left of its time. A title text the server sends is its own and shows as the game decides: ours gives way for good.
 */
final class TitleKeep {
	/** What to do with the kept title this tick. */
	enum Action {
		/** It shows as it should. */
		NOTHING,
		/** Its time was cut or the slot was emptied: show it again for what is left. */
		RESTORE,
		/** Another title shows: the server's own, which ours never covers. */
		GIVE_UP
	}

	static final int MILLIS_PER_TICK = 50;
	/** How much shorter than its own time left the game's may be before it counts as cut: a tick's rounding and the tick it takes to see it. */
	static final long SLACK_MILLIS = 3L * MILLIS_PER_TICK;
	/**
	 * The game ends a title up to this much before its time in milliseconds is over: its first tick comes less than a tick after the title was put.
	 * Without it every title that simply ended counted as cut short and flashed up once more (2026-12-02).
	 */
	static final long EARLY_MILLIS = MILLIS_PER_TICK;

	private TitleKeep() {
	}

	/**
	 * @param oursShows   whether the game's title is ours (the same title)
	 * @param slotEmpty   whether the game shows no title (none, or its time is over)
	 * @param gameTicks   the time the game has left for the title it shows, in ticks
	 * @param leftMillis  the time ours still has, in milliseconds (above 0)
	 * @param fadeMillis  how long its fade out takes: a title already in it is over, and never comes back at full strength
	 */
	static Action decide(boolean oursShows, boolean slotEmpty, int gameTicks, long leftMillis, long fadeMillis) {
		boolean ending = leftMillis <= fadeMillis + EARLY_MILLIS;
		if (slotEmpty) {
			return ending ? Action.NOTHING : Action.RESTORE;
		}
		if (!oursShows) {
			return Action.GIVE_UP;
		}
		return !ending && (long) gameTicks * MILLIS_PER_TICK + SLACK_MILLIS < leftMillis ? Action.RESTORE : Action.NOTHING;
	}
}
