package dev.tim1337.lumio.skyblock.diana;

/**
 * Which of the Diana alerts' sounds plays when several come close together (2026-12-02: one sound per event, never stacked). What comes within a
 * moment is gathered and the grandest of it plays, once. While that one is young, anything not grander is left out; a grander one takes its place.
 * Plain logic with the time passed in, unit tested.
 */
final class DianaSoundTurn {
	/** What asks for a sound, the lesser first, in the titles' order: a drop gives way to a spawn; a rarest one is above every common one. */
	enum Kind {
		DROP, SPAWN, GRAND_DROP, GRAND_SPAWN
	}

	/** One event's sound: its kind, whether it came back to back, and its notes' choice. */
	record Ask(Kind kind, boolean streak, DianaMelodies.Melody melody) {
		boolean grand() {
			return kind == Kind.GRAND_DROP || kind == Kind.GRAND_SPAWN;
		}

		private boolean above(Ask other) {
			int order = kind.compareTo(other.kind);
			return order > 0 || order == 0 && streak && !other.streak;
		}
	}

	/** How long events are gathered before the one sound plays: two drop lines of one kill come within it, and it is not felt as a delay. */
	static final long GATHER_MILLIS = 100;
	/** How long a sound keeps the turn: about as long as a common and a grand one are more than their ring. */
	static final long COMMON_MILLIS = 1_000;
	static final long GRAND_MILLIS = 2_000;

	private Ask waiting;
	private long waitingSince;
	private Ask playing;
	private long playingUntil;

	/** An event that has a sound. */
	void ask(Ask ask, long now) {
		if (waiting == null) {
			waiting = ask;
			waitingSince = now;
		} else if (ask.above(waiting)) {
			waiting = ask;
		}
	}

	/** @return the sound to start now in place of any that still plays, or null */
	Ask next(long now) {
		if (waiting == null || now - waitingSince < GATHER_MILLIS) {
			return null;
		}
		Ask next = waiting;
		waiting = null;
		if (playing != null && now < playingUntil && next.kind().compareTo(playing.kind()) <= 0) {
			return null;
		}
		playing = next;
		playingUntil = now + (next.grand() ? GRAND_MILLIS : COMMON_MILLIS);
		return next;
	}

	void clear() {
		waiting = null;
		playing = null;
	}
}
