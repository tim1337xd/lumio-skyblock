package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * What a profit panel counted lately, item by item, and into which of its trackers (2026-11-29): the check against the sack spreads what the sack
 * summaries missed over the panels that counted the item since the sack was read before, and within a panel gives it to the tracker that counted
 * most of it. Kept a few hours, in memory only.
 */
public final class CountedLog {
	/** How long a count is kept: longer than a mining session goes without opening the sack, mostly. */
	private static final long KEEP_MILLIS = 3 * 60 * 60 * 1000L;
	/** The most counts kept per item. */
	private static final int MOST_PER_ITEM = 4096;

	private record Counted(long at, long count, ProfitTracker into) {
	}

	private final Map<String, ArrayDeque<Counted>> byItem = new HashMap<>();

	public void add(ProfitTracker into, String id, long count, long now) {
		if (count <= 0) {
			return;
		}
		ArrayDeque<Counted> counts = byItem.computeIfAbsent(id, key -> new ArrayDeque<>());
		while (!counts.isEmpty() && (now - counts.peekFirst().at() > KEEP_MILLIS || counts.size() >= MOST_PER_ITEM)) {
			counts.removeFirst();
		}
		counts.addLast(new Counted(now, count, into));
	}

	/** Forgets everything, as when another profile is played. */
	void clear() {
		byItem.clear();
	}

	/** @return how much of an item was counted since a time */
	public long since(String id, long since) {
		ArrayDeque<Counted> counts = byItem.get(id);
		long total = 0;
		if (counts != null) {
			for (Counted counted : counts) {
				total += counted.at() >= since ? counted.count() : 0;
			}
		}
		return total;
	}

	/** How long before a server change the item's rate is taken from, and how long a lost window can be: a summary covers 30 s, plus slack. */
	public static final long RATE_MILLIS = 120_000L;
	public static final long LOST_WINDOW_MILLIS = 45_000L;

	/**
	 * @param serverChanges when the player changed server, the only places where a sack summary is lost
	 * @return how much of an item can have been lost at those changes at all: at each, the rate this panel counted it at in the two minutes before,
	 *     over a lost window; nothing at a change it was not counting the item before
	 */
	public long lostAtMost(String id, long[] serverChanges) {
		ArrayDeque<Counted> counts = byItem.get(id);
		if (counts == null) {
			return 0L;
		}
		long most = 0;
		for (long change : serverChanges) {
			long before = 0;
			for (Counted counted : counts) {
				before += counted.at() < change && change - counted.at() <= RATE_MILLIS ? counted.count() : 0;
			}
			most += before * LOST_WINDOW_MILLIS / RATE_MILLIS;
		}
		return most;
	}

	/** @return the tracker that counted most of an item since a time, or null when none did */
	ProfitTracker mostSince(String id, long since) {
		ArrayDeque<Counted> counts = byItem.get(id);
		if (counts == null) {
			return null;
		}
		Map<ProfitTracker, Long> each = new IdentityHashMap<>();
		for (Counted counted : counts) {
			if (counted.at() >= since) {
				each.merge(counted.into(), counted.count(), Long::sum);
			}
		}
		ProfitTracker most = null;
		long mostCount = 0;
		for (Map.Entry<ProfitTracker, Long> entry : each.entrySet()) {
			if (entry.getValue() > mostCount) {
				most = entry.getKey();
				mostCount = entry.getValue();
			}
		}
		return most;
	}
}
