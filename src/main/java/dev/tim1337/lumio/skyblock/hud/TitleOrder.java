package dev.tim1337.lumio.skyblock.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * The order of Lumio's on-screen titles, without the game: one title at a time. A title that comes while another shows waits for it instead
 * of taking its place, and while titles wait each one shows only briefly, so several at once (three drops in a second) are all seen. An
 * urgent title (a dungeon alert that is about this very moment) shows at once, as it always did; what waits follows it.
 * <p>
 * Each title has a {@link Rank}: a title never takes the place of one of a higher rank that still shows, urgent or not, and never cuts it short
 * by waiting behind it; a title of a higher rank than the one showing shows at once. What waits shows highest rank first, in the order it came.
 *
 * @param <T> what a title is, to the caller
 */
public final class TitleOrder<T> {
	/** How long a title shows while others wait behind it, and how many may wait; older ones give way. */
	public static final long BRIEF_MILLIS = 1_200;
	public static final int MOST_WAITING = 6;

	/**
	 * How much a title matters, lowest first: a later title of a lower rank never wipes one of a higher rank (2026-12-01). Hints (a burrow, a warp,
	 * a chain, a timer) below the usual titles (alerts and drops, the rare Diana drops among them), below a rare Diana mob a party member shared,
	 * below the player's own rare Diana mob.
	 */
	public enum Rank {
		HINT, NORMAL, SHARED_RARE_MOB, OWN_RARE_MOB
	}

	/** A title to show now, and for how long. */
	public record Showing<T>(T title, long millis) {
	}

	private record Waiting<T>(T title, long millis, Rank rank) {
	}

	/** What waits, highest rank first, the same rank in the order it came. */
	private final List<Waiting<T>> waiting = new ArrayList<>();
	private long shownAt = Long.MIN_VALUE / 2;
	private long busyUntil = Long.MIN_VALUE / 2;
	private Rank shownRank = Rank.HINT;
	/** The title showing now (until {@link #busyUntil}), or null. */
	private T shown;

	/** A new title of the usual rank; see {@link #offer(Object, long, boolean, Rank, long)}. */
	public Showing<T> offer(T title, long millis, boolean urgent, long now) {
		return offer(title, millis, urgent, Rank.NORMAL, now);
	}

	/**
	 * A new title.
	 *
	 * @param millis how long it shows when nothing of its rank or higher waits behind it
	 * @param urgent whether it shows at once, also over a title of its rank or lower that shows
	 * @param rank   how much it matters: it never takes the place of a higher one
	 * @return the title to show now, or null when it waits for its turn
	 */
	public Showing<T> offer(T title, long millis, boolean urgent, Rank rank, long now) {
		boolean showing = now < busyUntil;
		boolean higher = showing && rank.compareTo(shownRank) > 0;
		boolean urgentHere = urgent && (!showing || rank.compareTo(shownRank) >= 0);
		if (higher || urgentHere || !showing && waiting.isEmpty()) {
			// a title that shows when it comes keeps its whole time: what waits follows it
			return show(title, millis, rank, now);
		}
		for (Waiting<T> each : waiting) {
			if (each.title().equals(title)) {
				return null;
			}
		}
		if (waiting.size() >= MOST_WAITING && !makeRoom(rank)) {
			return null;
		}
		int at = 0;
		while (at < waiting.size() && waiting.get(at).rank().compareTo(rank) >= 0) {
			at++;
		}
		waiting.add(at, new Waiting<>(title, millis, rank));
		// the one showing makes room once it was seen for a moment, unless it matters more than what waits
		if (!showing || rank.compareTo(shownRank) >= 0) {
			busyUntil = Math.min(busyUntil, Math.max(now, shownAt + BRIEF_MILLIS));
		}
		return null;
	}

	/** @return whether a waiting place was freed for a title of this rank: the oldest of the lowest rank gives way, never for a lower one */
	private boolean makeRoom(Rank rank) {
		Rank lowest = waiting.get(waiting.size() - 1).rank();
		if (rank.compareTo(lowest) < 0) {
			return false;
		}
		for (int i = 0; i < waiting.size(); i++) {
			if (waiting.get(i).rank() == lowest) {
				waiting.remove(i);
				return true;
			}
		}
		return false;
	}

	/** Once per tick. @return the next waiting title when its turn has come, or null */
	public Showing<T> next(long now) {
		if (waiting.isEmpty() || now < busyUntil) {
			return null;
		}
		Waiting<T> next = waiting.remove(0);
		boolean pressed = !waiting.isEmpty() && waiting.get(0).rank().compareTo(next.rank()) >= 0;
		return show(next.title(), pressed ? Math.min(next.millis(), BRIEF_MILLIS) : next.millis(), next.rank(), now);
	}

	private Showing<T> show(T title, long shown, Rank rank, long now) {
		shownAt = now;
		busyUntil = now + shown;
		shownRank = rank;
		this.shown = title;
		return new Showing<>(title, shown);
	}

	/**
	 * A hint that stands as long as its advice (the Diana warp title, 2026-12-01, as SBO's): offered again every tick while it stands, so it
	 * stays. It shows only while no title of a higher rank shows and none waits, and it never waits itself: a hint that waited would be stale
	 * when its turn came. Any title of a higher rank takes its place at once, and the hint comes back once that one is over.
	 *
	 * @param millis how long it shows from now unless offered again
	 * @return the hint to show now, or null while another title has the screen
	 */
	public Showing<T> standing(T title, long millis, long now) {
		if (!waiting.isEmpty() || now < busyUntil && shownRank != Rank.HINT) {
			return null;
		}
		return show(title, millis, Rank.HINT, now);
	}

	/**
	 * A standing hint whose advice is gone: it makes room in this many milliseconds (its fade), when it still shows.
	 *
	 * @return whether it was showing
	 */
	public boolean end(T title, long millis, long now) {
		if (!shows(title, now)) {
			return false;
		}
		busyUntil = Math.min(busyUntil, now + millis);
		return true;
	}

	/** A title that is no longer wanted: what of it waits goes. The one showing is ended with {@link #end}. */
	public void withdraw(java.util.function.Predicate<T> which) {
		waiting.removeIf(each -> which.test(each.title()));
	}

	/** @return the title showing now, or null */
	public T showing(long now) {
		return now < busyUntil ? shown : null;
	}

	/** @return whether this title is the one showing now */
	public boolean shows(T title, long now) {
		return now < busyUntil && shown != null && shown.equals(title);
	}

	/** @return whether a hint shows now (of {@link Rank#HINT}) */
	public boolean hintShows(long now) {
		return now < busyUntil && shownRank == Rank.HINT;
	}

	/** @return how many milliseconds the title showing now still shows, 0 with none */
	public long left(long now) {
		return Math.max(0, busyUntil - now);
	}

	/** Nothing shows and nothing waits: another world. */
	public void clear() {
		waiting.clear();
		shownAt = Long.MIN_VALUE / 2;
		busyUntil = Long.MIN_VALUE / 2;
		shownRank = Rank.HINT;
		shown = null;
	}

	public int waiting() {
		return waiting.size();
	}
}
