package dev.tim1337.lumio.skyblock.data;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tells what really came in from outside from what only changed its form or place among the player's own items. Every change of the inventory and every line
 * of the sack summaries passes here: what left recently is kept for a while, and what then arrives is first matched against it, as the same item (moved between
 * the inventory and the sacks, dropped and picked up) or by a crafting recipe (crafted, compacted or taken apart). Only the rest is a gain. A craft is told as
 * a conversion (2026-12-06): what was used leaves the trackers as far as they counted it, and the product comes in for the part made of counted items, so turning
 * items into another form moves the profit only by the price difference. Where a recipe's ingredients were only partly there, the missing ones are what was
 * really gained: a Personal Compactor turns the 80th Rough gem just picked up into a Flawed one before it is ever seen. Sack summaries come up to 30 seconds
 * late, so what they say was taken out can also explain a gain already counted, or an item that appeared from a menu. Plain logic, tested without the game.
 */
final class ItemFlow {
	/** How long what left can still explain what arrives: a sack summary covers 30 seconds and comes a little late. */
	static final long WINDOW_MILLIS = 40_000L;
	/** A recipe counts as what happened only if at least this share of its ingredients really left. */
	private static final double LEAST_COVERED = 0.5;
	/** How deep ingredients are followed: Rough to Flawed to Fine in one go. */
	private static final int MOST_DEPTH = 4;

	/** An amount of an item in a recipe. */
	record Part(String id, long count) {
	}

	/** A way to craft an item: how many one craft makes, of what. */
	record Way(long makes, List<Part> parts) {
	}

	/** Knows the crafting recipes. */
	interface Recipes {
		List<Way> of(String id);
	}

	/** Receives what the flow finds. */
	interface Out {
		void gained(String id, long count, boolean sacks);

		/** A gain counted before turned out to be none. */
		void taken(String id, long count);

		/**
		 * Items of the player's own were turned into another: crafted, compacted (by hand, from the sacks or by a compactor) or taken apart.
		 *
		 * @param used what was used, by item (also what a missing part counted as gained just before)
		 * @param made how many of the product
		 */
		void converted(Map<String, Long> used, String product, long made);
	}

	/** An amount of what left, or of a gain lately counted, and when. */
	private static final class Recent {
		final String id;
		long count;
		long at;

		Recent(String id, long count, long at) {
			this.id = id;
			this.count = count;
			this.at = at;
		}
	}

	/** What becomes of the ingredients a craft lacks: counted as gained (into the sacks or the inventory), or the craft must not lack any. */
	private enum Missing {
		SACKS, INVENTORY, NONE
	}

	/** A craft found: what it used, and how many of the product it made. */
	private record Conversion(Map<String, Long> used, String product, long made) {
	}

	private final Recipes recipes;
	private final Out out;
	private final Map<String, Recent> gone = new HashMap<>();
	private final Deque<Recent> counted = new ArrayDeque<>();
	/** Items that came into the inventory from a menu: no gain, but the product of a craft whose used items may be told later. */
	private final Deque<Recent> appeared = new ArrayDeque<>();

	ItemFlow(Recipes recipes, Out out) {
		this.recipes = recipes;
		this.out = out;
	}

	/** Items left the inventory. */
	void left(String id, long count, long now) {
		leave(id, count, now);
	}

	/**
	 * Items a Personal Deletor took out of the inventory: they leave the profit again only as far as they were counted lately; what was never
	 * counted takes nothing. They are gone for good, so they explain nothing that arrives later. Not called yet: which items a deletor deletes
	 * is read from its item data once that data is known from the game.
	 */
	void deleted(String id, long count, long now) {
		forget(now);
		takeBack(id, count);
	}

	/** Items landed in the inventory. Call after {@link #left} for the same look, so a craft within it is seen whole. */
	void landed(String id, long count, long now) {
		forget(now);
		long rest = count - take(gone, id, count);
		List<Conversion> crafts = new ArrayList<>();
		rest = rest > 0 ? explained(id, rest, Missing.INVENTORY, crafts, now) : 0;
		tell(crafts);
		if (rest > 0) {
			count(id, rest, false, now);
		}
	}

	/**
	 * Items came into the inventory while a menu was open, or as it closed (crafted there, bought, taken from a chest): never a gain. What a recipe
	 * explains by what left is a craft; the rest waits a while for a sack summary that tells what it was made of.
	 */
	void appeared(String id, long count, long now) {
		forget(now);
		long rest = count - take(gone, id, count);
		List<Conversion> crafts = new ArrayList<>();
		rest = rest > 0 ? explained(id, rest, Missing.NONE, crafts, now) : 0;
		tell(crafts);
		if (rest > 0) {
			appeared.addLast(new Recent(id, rest, now));
		}
	}

	/** One sack summary, with its signs: what went in (positive), and what was taken out (negative). */
	void sacks(Map<String, Long> changes, long now) {
		Map<String, Long> in = new LinkedHashMap<>();
		Map<String, Long> outOf = new LinkedHashMap<>();
		changes.forEach((id, count) -> (count > 0 ? in : outOf).put(id, count));
		sacks(in, outOf, now);
	}

	/**
	 * One sack summary: what went in (positive counts) and what was taken out (negative counts), by item, each as the summary lists it. An item can be
	 * in both: mined and compacted, or crafted and crafted on, in the same 30 seconds; what went in is then never the same items that went out.
	 */
	void sacks(Map<String, Long> in, Map<String, Long> takenOut, long now) {
		forget(now);
		// moved into the sacks from the inventory: the same items, no gain; before this summary's own items leave, which never explain its own
		Map<String, Long> arrived = new LinkedHashMap<>();
		for (Map.Entry<String, Long> change : in.entrySet()) {
			long rest = change.getValue() - take(gone, change.getKey(), change.getValue());
			if (rest > 0) {
				arrived.put(change.getKey(), rest);
			}
		}
		Map<String, Long> leftNow = new HashMap<>();
		for (Map.Entry<String, Long> change : takenOut.entrySet()) {
			if (change.getValue() < 0) {
				// taken out of the sacks: what landed in the inventory lately was this, no gain; what came from a menu meanwhile was this too
				long rest = takeBack(change.getKey(), -change.getValue());
				rest -= take(appeared, change.getKey(), rest);
				leave(change.getKey(), rest, now);
				if (rest > 0) {
					leftNow.put(change.getKey(), rest);
				}
			}
		}
		// the lower forms first: Rough made into Flawed, then that Flawed made into Fine; of the same form, what this summary also took out first
		List<String> order = new ArrayList<>(arrived.keySet());
		order.sort(Comparator.<String>comparingInt(id -> tier(id, 0)).thenComparing(id -> !leftNow.containsKey(id)));
		List<Conversion> crafts = new ArrayList<>();
		for (String id : order) {
			arrived.put(id, explained(id, arrived.get(id), Missing.SACKS, crafts, now));
		}
		// what this summary took out of an item it also took in, and no craft known used: the two count against each other, as the summary's own
		// net change (a compaction whose recipe is not known yet)
		for (Map.Entry<String, Long> item : leftNow.entrySet()) {
			Long rest = arrived.get(item.getKey());
			Recent known = gone.get(item.getKey());
			if (rest != null && known != null) {
				long both = Math.min(rest, Math.min(item.getValue(), known.count));
				known.count -= both;
				arrived.put(item.getKey(), rest - both);
			}
		}
		// the gains before the crafts, so a craft finds what it used counted
		for (String id : order) {
			long rest = arrived.get(id);
			if (rest > 0) {
				out.gained(id, rest, true);
			}
		}
		tell(crafts);
		rethinkCounted(now);
		rethinkAppeared(now);
	}

	/** @return how much was taken of an item among those kept in a list, oldest first */
	private static long take(Deque<Recent> from, String id, long count) {
		long taken = 0;
		for (Recent item : from) {
			if (taken >= count) {
				break;
			}
			if (item.id.equals(id)) {
				long part = Math.min(item.count, count - taken);
				item.count -= part;
				taken += part;
			}
		}
		return taken;
	}

	/** @return how many recipe steps an item is above what it is made of, at most {@link #MOST_DEPTH} */
	private int tier(String id, int depth) {
		int most = 0;
		if (depth < MOST_DEPTH) {
			for (Way way : recipes.of(id)) {
				for (Part part : way.parts()) {
					most = Math.max(most, 1 + tier(part.id(), depth + 1));
				}
			}
		}
		return most;
	}

	/** Counts a gain from the inventory, and keeps it for a while so a later sack summary or deletion can take it back. */
	private void count(String id, long count, boolean sacks, long now) {
		counted.addLast(new Recent(id, count, now));
		out.gained(id, count, sacks);
	}

	private void leave(String id, long count, long now) {
		if (count > 0) {
			Recent known = gone.computeIfAbsent(id, key -> new Recent(key, 0L, now));
			known.count += count;
			known.at = now;
		}
	}

	private void forget(long now) {
		gone.values().removeIf(recent -> recent.count <= 0 || now - recent.at > WINDOW_MILLIS);
		counted.removeIf(recent -> recent.count <= 0 || now - recent.at > WINDOW_MILLIS);
		appeared.removeIf(recent -> recent.count <= 0 || now - recent.at > WINDOW_MILLIS);
	}

	private long takeBack(String id, long count) {
		long rest = count;
		for (Iterator<Recent> it = counted.descendingIterator(); it.hasNext() && rest > 0; ) {
			Recent gain = it.next();
			if (gain.id.equals(id)) {
				long taken = Math.min(rest, gain.count);
				gain.count -= taken;
				rest -= taken;
				out.taken(id, taken);
			}
		}
		return rest;
	}

	/** Gains lately counted that a craft used are in the product now: no later summary takes them back a second time. */
	private void usedUp(Map<String, Long> used) {
		used.forEach((id, count) -> {
			long rest = count;
			for (Iterator<Recent> it = counted.descendingIterator(); it.hasNext() && rest > 0; ) {
				Recent gain = it.next();
				if (gain.id.equals(id)) {
					long taken = Math.min(rest, gain.count);
					gain.count -= taken;
					rest -= taken;
				}
			}
		});
	}

	/** Tells the crafts found, in the order they happened. */
	private void tell(List<Conversion> crafts) {
		for (Conversion craft : crafts) {
			usedUp(craft.used());
			out.converted(craft.used(), craft.product(), craft.made());
		}
	}

	/** Ingredients the sacks gave up may have made what landed before the summary came: that gain was a craft. */
	private void rethinkCounted(long now) {
		if (gone.isEmpty()) {
			return;
		}
		// a copy: what a craft finds missing is counted, and kept, as it goes
		for (Recent gain : new ArrayList<>(counted)) {
			if (gain.count <= 0) {
				continue;
			}
			List<Conversion> crafts = new ArrayList<>();
			long rest = crafted(gain.id, gain.count, Missing.INVENTORY, crafts, now);
			if (rest < gain.count) {
				out.taken(gain.id, gain.count - rest);
				gain.count = rest;
				tell(crafts);
			}
		}
	}

	/** Ingredients the sacks gave up may have made what appeared from a menu: the Supercraft of a product into the inventory. */
	private void rethinkAppeared(long now) {
		if (gone.isEmpty()) {
			return;
		}
		for (Recent item : appeared) {
			item.count -= take(gone, item.id, item.count);
			if (item.count > 0) {
				List<Conversion> crafts = new ArrayList<>();
				item.count = explained(item.id, item.count, Missing.NONE, crafts, now);
				tell(crafts);
			}
		}
	}

	/** @return how much of what arrived is new, once crafts of what left and what came of taking something apart are taken away */
	private long explained(String id, long count, Missing missing, List<Conversion> crafts, long now) {
		if (gone.isEmpty()) {
			return count;
		}
		long rest = crafted(id, count, missing, crafts, now);
		return rest > 0 ? takenApart(id, rest, crafts) : 0;
	}

	private static long take(Map<String, Recent> from, String id, long count) {
		Recent known = from.get(id);
		if (known == null) {
			return 0;
		}
		long taken = Math.min(count, known.count);
		known.count -= taken;
		return taken;
	}

	/** What a number of crafts takes from what left, and lacks of it. */
	private record Plan(Map<String, Long> used, Map<String, Long> missing) {
		long had() {
			return sum(used);
		}

		long lacking() {
			return sum(missing);
		}
	}

	private Plan plan(Way way, long crafts) {
		Plan plan = new Plan(new HashMap<>(), new HashMap<>());
		for (Part part : way.parts()) {
			need(part.id(), part.count() * crafts, plan.used(), plan.missing(), 0);
		}
		return plan;
	}

	/** @return how much of an item is left once what its recipes made of what left is taken away; the crafts found go to the list */
	private long crafted(String id, long count, Missing missing, List<Conversion> crafts, long now) {
		long rest = count;
		for (Way way : recipes.of(id)) {
			if (rest <= 0) {
				break;
			}
			long makes = Math.max(1L, way.makes());
			long wanted = (rest + makes - 1) / makes;
			// as many crafts as what left covers in full, all at once: a Supercraft makes thousands
			long low = 0;
			long high = wanted;
			while (low < high) {
				long mid = (low + high + 1) / 2;
				if (plan(way, mid).lacking() == 0) {
					low = mid;
				} else {
					high = mid - 1;
				}
			}
			if (low > 0) {
				Plan whole = plan(way, low);
				whole.used().forEach((item, amount) -> take(gone, item, amount));
				long made = Math.min(rest, low * makes);
				rest -= made;
				crafts.add(new Conversion(whole.used(), id, made));
			}
			if (rest <= 0 || missing == Missing.NONE) {
				continue;
			}
			// one more craft, of what left and what came in right into it
			Plan part = plan(way, 1);
			long had = part.had();
			if (had == 0 || had < LEAST_COVERED * (had + part.lacking())) {
				continue;
			}
			part.used().forEach((item, amount) -> take(gone, item, amount));
			// what was not there before came from outside, and went straight into the craft
			part.missing().forEach((item, amount) -> count(item, amount, missing == Missing.SACKS, now));
			Map<String, Long> used = new HashMap<>(part.used());
			part.missing().forEach((item, amount) -> used.merge(item, amount, Long::sum));
			long made = Math.min(rest, makes);
			rest -= made;
			crafts.add(new Conversion(used, id, made));
		}
		return rest;
	}

	/** Finds an amount among what left, by this frame's plan: from itself, else from what it is crafted from. */
	private void need(String id, long count, Map<String, Long> used, Map<String, Long> missing, int depth) {
		Recent known = gone.get(id);
		long free = known == null ? 0 : known.count - used.getOrDefault(id, 0L);
		long have = Math.clamp(free, 0L, count);
		if (have > 0) {
			used.merge(id, have, Long::sum);
		}
		long rest = count - have;
		if (rest <= 0) {
			return;
		}
		List<Way> ways = depth < MOST_DEPTH ? recipes.of(id) : List.of();
		if (ways.isEmpty() || !anyLeft(ways.getFirst(), depth + 1)) {
			missing.merge(id, rest, Long::sum);
			return;
		}
		Way way = ways.getFirst();
		long crafts = (rest + way.makes() - 1) / Math.max(1L, way.makes());
		for (Part part : way.parts()) {
			need(part.id(), part.count() * crafts, used, missing, depth + 1);
		}
	}

	private boolean anyLeft(Way way, int depth) {
		for (Part part : way.parts()) {
			Recent known = gone.get(part.id());
			if (known != null && known.count > 0) {
				return true;
			}
			if (depth < MOST_DEPTH) {
				for (Way deeper : recipes.of(part.id())) {
					if (anyLeft(deeper, depth + 1)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** @return how much of an item is left once what came of taking apart something that left is taken away */
	private long takenApart(String id, long count, List<Conversion> crafts) {
		long rest = count;
		for (Recent left : new ArrayList<>(gone.values())) {
			for (Way way : recipes.of(left.id)) {
				long each = 0;
				for (Part part : way.parts()) {
					each += part.id().equals(id) ? part.count() : 0;
				}
				long makes = Math.max(1L, way.makes());
				if (each > 0 && rest > 0 && left.count >= makes) {
					long units = Math.min((rest + each - 1) / each, left.count / makes);
					left.count -= units * makes;
					long made = Math.min(rest, units * each);
					rest -= made;
					crafts.add(new Conversion(Map.of(left.id, units * makes), id, made));
				}
			}
		}
		return rest;
	}

	private static long sum(Map<String, Long> amounts) {
		long total = 0;
		for (long amount : amounts.values()) {
			total += amount;
		}
		return total;
	}
}
