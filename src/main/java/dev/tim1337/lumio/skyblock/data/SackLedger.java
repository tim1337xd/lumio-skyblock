package dev.tim1337.lumio.skyblock.data;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * What reaches the sacks beyond what Hypixel's sack summaries say (2026-11-29). The summaries are sent per server: a window in progress when the player
 * changes server (into a Glacite Mineshaft and out) is never sent, and in a recording of 15 minutes of Peridot mining about 18 % of what reached the
 * sack was in no summary. Three things make up for it, each told what the summaries said so nothing counts twice:
 * <ul>
 * <li>Pristine: each "PRISTINE! You found Flawed Peridot Gemstone x39!" counts its Flawed gems at once. A later summary's Flawed of that gem is
 * matched against those still waiting and counts only what is beyond them (chest loot, a compaction). Flawed that lands in the inventory right
 * after a Pristine line is that line's, counted once.</li>
 * <li>An estimate of the Rough: Pristine Flawed that no summary matched within {@link #PENDING_MILLIS} was in a lost window; the Rough of that
 * window is that Flawed times the Rough per Flawed of the gem's recent summaries.</li>
 * <li>The check against the sack: whenever a sack menu is open, its exact counts are set beside the counts at the last opening plus all that was
 * believed to reach the sack since. What more is there was missed and is counted; what less is there is taken back as far as it was estimated.
 * An item that moved between the inventory and the sacks, or changed while a sack menu was open, is not checked but only read anew, as its
 * difference cannot be told safely from a gain; so is every sack read before a Bazaar order, an auction, a trade or the stash (items from
 * outside), and a reading older than {@link #MOST_CHECKED_MILLIS}. What is found more goes to the trackers that counted the item, each at most
 * what it can have lost at the server changes since (see {@link #shares}): items that came in while no tracker counted them stay outside.</li>
 * </ul>
 * Plain logic, tested without the game, also with a whole recording replayed.
 */
public final class SackLedger {
	/** How long a Pristine line's Flawed may wait for a summary: a summary covers 30 seconds and comes a little late. */
	static final long PENDING_MILLIS = 40_000L;
	/** How long after a Pristine line its Flawed landing in the inventory is that line's. */
	static final long INVENTORY_MILLIS = 5_000L;
	/** A reading older than this is not checked against, only read anew: over hours too much else can have come and gone. */
	static final long MOST_CHECKED_MILLIS = 2 * 60 * 60 * 1000L;
	/** How many recent summaries of a gem make its Rough per Flawed. */
	private static final int RATIO_WINDOWS = 20;

	/** Receives what the ledger finds. */
	public interface Out {
		/** Gems that reached the sacks and no summary will say so: Pristine Flawed, or the Rough estimated for a lost window. */
		void gained(String id, long count);

		/**
		 * The check against the sack: so many more (or, negative, fewer as far as estimated) than counted since a time.
		 *
		 * @param since when the counts this corrects began, the sack's last reading
		 */
		void corrected(String id, long count, long since);
	}

	private record Waiting(long[] count, long at) {
	}

	/** The sack's counts as last read, with when. */
	private record Read(long count, long at) {
	}

	private final Out out;
	/** Per Flawed id: Pristine gems not yet matched by a summary, oldest first. */
	private final Map<String, Deque<Waiting>> pending = new HashMap<>();
	/** Per Flawed id: Pristine gems lately counted that may still land in the inventory. */
	private final Map<String, Deque<Waiting>> credit = new HashMap<>();
	/** Per gem: the Rough and Flawed of its recent summaries, for the Rough per Flawed. */
	private final Map<String, Deque<long[]>> windows = new HashMap<>();
	private final Map<String, Read> reads = new HashMap<>();
	/** Per item, since its last reading: what is believed to have reached the sack, and how much of that was estimated. */
	private final Map<String, Long> believed = new HashMap<>();
	private final Map<String, Long> estimated = new HashMap<>();
	private final Set<String> touched = new HashSet<>();
	/** When something last came from outside (a Bazaar order, an auction, a trade): a reading from before it is not checked against. */
	private long foreignAt = Long.MIN_VALUE;

	public SackLedger(Out out) {
		this.out = out;
	}

	/** @return the gem of a gemstone id ("PERIDOT" of "FLAWED_PERIDOT_GEM"), or null for another item */
	static String gemOf(String id) {
		for (String tier : new String[] {"ROUGH_", "FLAWED_", "FINE_", "FLAWLESS_"}) {
			if (id.startsWith(tier) && id.endsWith("_GEM")) {
				return id.substring(tier.length(), id.length() - "_GEM".length());
			}
		}
		return null;
	}

	/** A Pristine proc: its Flawed gems count now. */
	public void pristine(String flawedId, long count, long now) {
		if (count <= 0) {
			return;
		}
		pending.computeIfAbsent(flawedId, key -> new ArrayDeque<>()).addLast(new Waiting(new long[] {count}, now));
		credit.computeIfAbsent(flawedId, key -> new ArrayDeque<>()).addLast(new Waiting(new long[] {count}, now));
		add(believed, flawedId, count);
		out.gained(flawedId, count);
	}

	/**
	 * A sack summary.
	 *
	 * @param changes by item, as the summary says, what went in (positive) and was taken out (negative)
	 * @return by item, how much of what went in Pristine lines counted already: no gain again
	 */
	public Map<String, Long> summary(Map<String, Long> changes, long now) {
		Map<String, Long> covered = new HashMap<>();
		for (Map.Entry<String, Long> change : changes.entrySet()) {
			String id = change.getKey();
			long count = change.getValue();
			long matched = count > 0 ? take(pending.get(id), count) : 0;
			add(believed, id, count - matched);
			if (matched > 0) {
				covered.put(id, matched);
			}
			String gem = gemOf(id);
			if (gem != null && id.startsWith("FLAWED_") && count > 0) {
				long rough = Math.max(0L, changes.getOrDefault("ROUGH_" + gem + "_GEM", 0L));
				Deque<long[]> recent = windows.computeIfAbsent(gem, key -> new ArrayDeque<>());
				recent.addLast(new long[] {rough, count});
				while (recent.size() > RATIO_WINDOWS) {
					recent.removeFirst();
				}
			}
		}
		tick(now);
		return covered;
	}

	/** @return how much of what landed in the inventory is new: Flawed gems a Pristine line counted a moment ago are not */
	public long landed(String id, long count, long now) {
		long taken = take(fresh(credit.get(id), now), count);
		// those gems are in the inventory, not in the sack: no summary will name them, and they are no lost window
		take(pending.get(id), taken);
		add(believed, id, -taken);
		return count - taken;
	}

	/**
	 * Items counted another way that may have gone into the sacks without a summary (in a lost window): an announced rare drop, a corpse's loot.
	 * Believed to be in the sack, so the check does not count them again; where a summary named them too, the check finds fewer than believed
	 * and leaves the item as it is.
	 */
	public void counted(String id, long count) {
		add(believed, id, count);
	}

	/**
	 * Items came from outside, which a lost summary would have named: a Bazaar order claimed or filled, an auction collected, a trade. Which item
	 * is not told safely, so no sack read before it is checked at its next reading, only read anew.
	 */
	public void foreign(long now) {
		foreignAt = now;
	}

	/** An item moved between the inventory and the sacks: its next reading is not checked. */
	public void touched(String id) {
		touched.add(id);
	}

	/** Pristine gems that no summary matched in time were in a lost window: the Rough of that window is estimated. */
	public void tick(long now) {
		for (Iterator<Map.Entry<String, Deque<Waiting>>> it = pending.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<String, Deque<Waiting>> entry = it.next();
			long lost = 0;
			Deque<Waiting> waiting = entry.getValue();
			while (!waiting.isEmpty() && now - waiting.peekFirst().at() > PENDING_MILLIS) {
				lost += waiting.removeFirst().count()[0];
			}
			if (waiting.isEmpty()) {
				it.remove();
			}
			String gem = gemOf(entry.getKey());
			double ratio = gem == null ? 0 : roughPerFlawed(gem);
			long rough = Math.round(lost * ratio);
			if (rough > 0) {
				String roughId = "ROUGH_" + gem + "_GEM";
				add(believed, roughId, rough);
				add(estimated, roughId, rough);
				out.gained(roughId, rough);
			}
		}
		credit.values().forEach(waiting -> fresh(waiting, now));
		credit.values().removeIf(Deque::isEmpty);
	}

	/** @return the gem's Rough per Flawed in its recent summaries, or 0 while none had both */
	double roughPerFlawed(String gem) {
		Deque<long[]> recent = windows.get(gem);
		if (recent == null) {
			return 0;
		}
		long rough = 0;
		long flawed = 0;
		for (long[] window : recent) {
			if (window[0] > 0) {
				rough += window[0];
				flawed += window[1];
			}
		}
		return flawed > 0 ? rough / (double) flawed : 0;
	}

	/**
	 * A sack menu read.
	 *
	 * @param counts the exact count of each item it shows
	 * @param first  whether it is the first reading since the menu opened: only then is it checked; a later one in the same menu is the player
	 *               taking items out or putting them in
	 */
	public void read(Map<String, Long> counts, long now, boolean first) {
		for (Map.Entry<String, Long> entry : counts.entrySet()) {
			String id = entry.getKey();
			long count = entry.getValue();
			Read last = reads.get(id);
			if (first && last != null && !touched.contains(id) && last.at() > foreignAt && now - last.at() <= MOST_CHECKED_MILLIS) {
				long diff = count - last.count() - believed.getOrDefault(id, 0L);
				if (diff > 0 || diff < 0 && -diff <= estimated.getOrDefault(id, 0L)) {
					out.corrected(id, diff, last.at());
				}
			} else if (!first && last != null && last.count() != count) {
				// moved in the open menu: a summary of it may come late, so its next reading is not checked either
				reads.put(id, new Read(count, now));
				believed.remove(id);
				estimated.remove(id);
				touched.add(id);
				continue;
			}
			reads.put(id, new Read(count, now));
			believed.remove(id);
			estimated.remove(id);
			touched.remove(id);
		}
	}

	/**
	 * Spreads what the check found over the trackers.
	 *
	 * @param count   what the check found: more (positive) or fewer (negative, an estimate too high) than counted
	 * @param counted how much of the item each counted since the sack was read before
	 * @param most    how much each could have lost at all, in the windows lost at server changes while it counted the item; for what was found
	 *                more only
	 * @return each one's share: in proportion to what it counted, never more than it could have lost; what no one could have lost is no one's
	 */
	public static long[] shares(long count, long[] counted, long[] most) {
		long[] shares = new long[counted.length];
		long total = 0;
		for (long each : counted) {
			total += Math.max(0L, each);
		}
		if (total <= 0) {
			return shares;
		}
		int largest = 0;
		for (int i = 1; i < counted.length; i++) {
			largest = counted[i] > counted[largest] ? i : largest;
		}
		long given = 0;
		for (int i = 0; i < counted.length; i++) {
			shares[i] = count * Math.max(0L, counted[i]) / total;
			given += shares[i];
		}
		// what rounding leaves goes to the one that counted most
		shares[largest] += count - given;
		if (count > 0) {
			for (int i = 0; i < shares.length; i++) {
				shares[i] = Math.min(shares[i], Math.max(0L, most[i]));
			}
		}
		return shares;
	}

	/** Another profile: its sacks are others. */
	public void reset() {
		pending.clear();
		credit.clear();
		windows.clear();
		reads.clear();
		believed.clear();
		estimated.clear();
		touched.clear();
		foreignAt = Long.MIN_VALUE;
	}

	private static Deque<Waiting> fresh(Deque<Waiting> waiting, long now) {
		if (waiting != null) {
			while (!waiting.isEmpty() && (now - waiting.peekFirst().at() > INVENTORY_MILLIS || waiting.peekFirst().count()[0] <= 0)) {
				waiting.removeFirst();
			}
		}
		return waiting;
	}

	/** @return how much was taken from what waits, oldest first, up to a count */
	private static long take(Deque<Waiting> waiting, long count) {
		if (waiting == null) {
			return 0;
		}
		long taken = 0;
		for (Iterator<Waiting> it = waiting.iterator(); it.hasNext() && taken < count; ) {
			long[] left = it.next().count();
			long part = Math.min(left[0], count - taken);
			left[0] -= part;
			taken += part;
			if (left[0] <= 0) {
				it.remove();
			}
		}
		return taken;
	}

	private static void add(Map<String, Long> to, String id, long count) {
		if (count != 0) {
			to.merge(id, count, Long::sum);
		}
	}
}
