package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A Personal Compactor, a Super Compactor and a Personal Deletor at work, seen as the inventory scan sees them: every scan's changes go through the
 * drop-line hold ({@link AnnouncedDrops}) and the flow ({@link ItemFlow}) into the trackers, as in the game. Whatever the compactor does, the profit is
 * what was collected, never more; a deleted item leaves only the tracker that counted it.
 */
class CompactorFlowTest {
	private static final String RAW = "MITHRIL_ORE";
	private static final String ENCHANTED = "ENCHANTED_MITHRIL";
	private static final String BLOCK = "REFINED_MITHRIL";
	private static final String COBBLE = "COBBLESTONE";
	private static final long ENCHANTED_TAKES = 160;
	private static final long BLOCK_TAKES = 160;
	/** The game's inventory scan runs every other tick. */
	private static final long SCAN_MILLIS = 100L;
	private static final Map<String, Double> VALUE = Map.of(RAW, 1.0, ENCHANTED, 160.0, BLOCK, 25_600.0, COBBLE, 1.0);

	private long now = 1_000_000L;
	private final Map<String, Long> inventory = new HashMap<>();
	private Map<String, Long> before = new HashMap<>();
	private final Set<String> deletes = new HashSet<>();
	/** How far the Super Compactor goes: one step (raw to enchanted) or two (on to the block). */
	private int compactorSteps;

	private final Tracker mining = new Tracker();
	private final Tracker fishing = new Tracker();
	private Tracker active = mining;

	/** One profit tracker: its items, and what it counted lately. */
	private static final class Tracker {
		final Map<String, Long> items = new HashMap<>();
		final CountedGains lately = new CountedGains();

		double value() {
			double total = 0;
			for (Map.Entry<String, Long> item : items.entrySet()) {
				total += item.getValue() * VALUE.getOrDefault(item.getKey(), 0.0);
			}
			return total;
		}

		long of(String id) {
			return items.getOrDefault(id, 0L);
		}
	}

	private final ItemFlow flow = new ItemFlow(id -> switch (id) {
		case ENCHANTED -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(RAW, ENCHANTED_TAKES))));
		case BLOCK -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(ENCHANTED, BLOCK_TAKES))));
		default -> List.of();
	}, new ItemFlow.Out() {
		@Override
		public void gained(String id, long count, boolean sacks) {
			active.items.merge(id, count, Long::sum);
			active.lately.counted(id, count, now);
		}

		@Override
		public void taken(String id, long count) {
			for (Tracker tracker : List.of(mining, fishing)) {
				long counted = tracker.lately.takeBack(id, count, now);
				tracker.items.merge(id, -counted, Long::sum);
			}
		}

		@Override
		public void converted(Map<String, Long> used, String product, long made) {
			// as the add-on splits it: each tracker gives up what it holds, in proportion, never more than was used
			List<Tracker> trackers = List.of(mining, fishing);
			List<Map<String, Long>> shares = ItemGains.shares(used, trackers.stream().<ItemGains.ConversionListener>map(tracker -> new ItemGains.ConversionListener() {
				@Override
				public long holds(String id) {
					return tracker.of(id);
				}

				@Override
				public void converted(Map<String, Long> share, Map<String, Long> all, String into, String name, long count) {
				}
			}).toList());
			for (int i = 0; i < trackers.size(); i++) {
				Tracker tracker = trackers.get(i);
				Map<String, Long> share = shares.get(i);
				if (!share.isEmpty()) {
					ProfitTracker real = new ProfitTracker();
					tracker.items.forEach((id, count) -> real.add(id, id, count));
					real.convert(share, used, product, product, made);
					tracker.items.clear();
					real.bucket(ProfitTracker.Range.SESSION).items.forEach((id, entry) -> tracker.items.put(id, entry.count));
					share.forEach((id, count) -> tracker.lately.takeBack(id, count, now));
				}
			}
		}
	});

	private final AnnouncedDrops drops = new AnnouncedDrops(new AnnouncedDrops.Out() {
		@Override
		public void arrived(String key, long count) {
			flow.landed(key, count, now);
		}

		@Override
		public void dropped(String key, String name, long count, boolean fromChat) {
			active.items.merge(key, count, Long::sum);
		}
	});

	/** Picks up items: a deleted one is gone at once, the compactor works right away, as Hypixel's do. */
	private void pickUp(String id, long count) {
		if (deletes.contains(id)) {
			return;
		}
		inventory.merge(id, count, Long::sum);
		compact();
	}

	private void compact() {
		if (compactorSteps >= 1) {
			step(RAW, ENCHANTED, ENCHANTED_TAKES);
		}
		if (compactorSteps >= 2) {
			step(ENCHANTED, BLOCK, BLOCK_TAKES);
		}
	}

	private void step(String from, String into, long takes) {
		long have = inventory.getOrDefault(from, 0L);
		long made = have / takes;
		if (made > 0) {
			inventory.put(from, have - made * takes);
			inventory.merge(into, made, Long::sum);
		}
	}

	/** One inventory scan, as {@code ItemGains.tick} does it. */
	private void scan() {
		now += SCAN_MILLIS;
		for (Map.Entry<String, Long> entry : before.entrySet()) {
			long lost = entry.getValue() - inventory.getOrDefault(entry.getKey(), 0L);
			if (lost > 0) {
				String key = entry.getKey();
				long at = now;
				boolean deleted = deletes.contains(key);
				drops.inOrder(deleted ? () -> flow.deleted(key, lost, at) : () -> flow.left(key, lost, at));
			}
		}
		for (Map.Entry<String, Long> entry : inventory.entrySet()) {
			long gained = entry.getValue() - before.getOrDefault(entry.getKey(), 0L);
			if (gained > 0) {
				drops.landed(entry.getKey(), gained, now);
			}
		}
		before = new HashMap<>(inventory);
		drops.tick(now);
	}

	/** Mines for a while: so many items per scan, for so many scans. */
	private void mine(String id, long perScan, int scans) {
		for (int i = 0; i < scans; i++) {
			pickUp(id, perScan);
			scan();
		}
	}

	/** Lets the hold pass, so everything has reached the trackers. */
	private void settle() {
		for (int i = 0; i < 40; i++) {
			scan();
		}
	}

	private void startWith(String id, long count) {
		inventory.put(id, count);
		before = new HashMap<>(inventory);
	}

	@Test
	void collectCompactCollectAgainCountsWhatWasCollected() {
		compactorSteps = 1;
		// slow: every item seen in the inventory before the compactor takes it
		mine(RAW, 2, 100);
		settle();
		assertEquals(200.0, mining.value(), "collect: 200 ore, one compaction among them");
		mine(RAW, 2, 100);
		settle();
		assertEquals(400.0, mining.value(), "collect again: 400 ore in all, never the enchanted form on top");
		assertEquals(2, mining.of(ENCHANTED), "the two compactions: their ore left the count");
		assertEquals(80, mining.of(RAW));
	}

	@Test
	void fastPickupWithinTheDropHoldCountsEachItemOnce() {
		compactorSteps = 1;
		// 15 a scan: many items land and are compacted while the hold still keeps them back for a drop line
		mine(RAW, 15, 64);
		settle();
		assertEquals(960.0, mining.value());
		mine(RAW, 15, 64);
		settle();
		assertEquals(1920.0, mining.value());
		assertEquals(12, mining.of(ENCHANTED));
		assertEquals(0, mining.of(RAW));
	}

	@Test
	void anItemCompactedTheMomentItLandsWithOldStockNeverCountsTheOldStock() {
		compactorSteps = 1;
		startWith(RAW, 150);
		// the 160th ore is compacted before any scan sees it: ten counted, 150 had before; 10/160 of the enchanted one rounds down
		mine(RAW, 10, 1);
		settle();
		assertEquals(0.0, mining.value(), "the count stops at zero, the old stock is no profit");
		mine(RAW, 10, 16);
		settle();
		assertEquals(160.0, mining.value(), "the next compaction is all counted ore");
		assertEquals(1, mining.of(ENCHANTED));
	}

	@Test
	void theSuperCompactorsTwoStepsCountNothingTwice() {
		compactorSteps = 2;
		startWith(RAW, 0);
		// 160 x 160 ore, all collected: both steps turn them into the block, worth what was collected, never more
		mine(RAW, 160, 160);
		settle();
		assertEquals(25_600.0, mining.value());
		assertEquals(1, mining.of(BLOCK));
		assertEquals(0, mining.of(ENCHANTED));
	}

	@Test
	void theSuperCompactorWithOldStockCountsNoneOfIt() {
		compactorSteps = 2;
		inventory.put(RAW, 100L);
		startWith(ENCHANTED, 159);
		// 60 ore make the 160th enchanted, which makes the block, all at once: 60 of the 25,600 ore in it were counted, which rounds down
		mine(RAW, 20, 3);
		settle();
		assertEquals(0.0, mining.value());
		assertEquals(0, mining.of(BLOCK));
	}

	@Test
	void compactedIntoTheSacksOfOldStockIsNoGain() {
		startWith(RAW, 159);
		// the 160th ore is picked up and compacted, and the enchanted one goes straight into the sacks: the inventory only loses its 159
		inventory.put(RAW, 0L);
		scan();
		now += 20_000L;
		long at = now;
		drops.inOrder(() -> flow.sacks(Map.of(ENCHANTED, 1L), at));
		settle();
		assertEquals(0.0, mining.value(), "one ore of the 160 was picked up: never the enchanted one, the count stops at zero");
	}

	@Test
	void aDeletedItemThatWasNeverCountedTakesNothing() {
		deletes.add(COBBLE);
		mine(RAW, 4, 10);
		mine(COBBLE, 8, 10);
		settle();
		assertEquals(40.0, mining.value(), "deleted on pickup: never seen, never counted, nothing taken");
	}

	@Test
	void aDeletedItemThatWasCountedLeavesTheProfitAgain() {
		mine(COBBLE, 8, 10);
		settle();
		assertEquals(80, mining.of(COBBLE));
		// the deletor is set up for it afterwards and deletes the stack
		deletes.add(COBBLE);
		inventory.put(COBBLE, 0L);
		scan();
		settle();
		assertEquals(0, mining.of(COBBLE));
	}

	@Test
	void aTakeBackLeavesOnlyTheTrackerThatCountedIt() {
		mine(COBBLE, 8, 5);
		settle();
		// fishing counted the same item earlier, in another activity; the take-back is not its own
		fishing.items.put(COBBLE, 500L);
		active = fishing;
		deletes.add(COBBLE);
		inventory.put(COBBLE, 0L);
		scan();
		settle();
		assertEquals(0, mining.of(COBBLE));
		assertEquals(500, fishing.of(COBBLE));
	}
}
