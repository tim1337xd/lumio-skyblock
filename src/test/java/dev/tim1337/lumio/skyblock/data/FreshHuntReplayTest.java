package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.profit.CountedLog;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A first Diana hunt with nothing saved and full sacks (2026-12-02): the sack is opened, burrows give claws and gold into the inventory and the sacks,
 * a compactor works, a rare drop is announced, the server changes and the sack is opened again. Through the readers as {@link ItemGains} joins them,
 * the hunt counts what came in and nothing of the stock: whatever the sack held, it is no gain.
 */
class FreshHuntReplayTest {
	private static final String CLAW = "ANCIENT_CLAW";
	private static final String ENCHANTED_CLAW = "ENCHANTED_ANCIENT_CLAW";
	private static final String GOLD = "ENCHANTED_GOLD";
	private static final String FEATHER = "GRIFFIN_FEATHER";
	private static final long CLAWS_PER_ENCHANTED = 160;
	private static final long SCAN_MILLIS = 100L;
	/** As in {@link ItemGains}: nothing is counted this long after joining a world. */
	private static final long JOINED_MILLIS = 4_000L;

	private long now = 1_000_000L;
	private long joinedAt = now - JOINED_MILLIS - 1;
	private final List<Long> serverChanges = new ArrayList<>();
	private final Map<String, Long> inventory = new HashMap<>();
	private Map<String, Long> before = new HashMap<>();
	private final Map<String, Long> sack = new HashMap<>(Map.of(CLAW, 1_200_000L, GOLD, 900_000L, FEATHER, 5_000L, ENCHANTED_CLAW, 20_000L));
	private final Map<String, Long> counted = new HashMap<>();
	private final CountedGains lately = new CountedGains();
	private final CountedLog log = new CountedLog();

	private void count(String id, long count) {
		counted.merge(id, count, Long::sum);
		log.add(null, id, count, now);
	}

	private final SackLedger ledger = new SackLedger(new SackLedger.Out() {
		@Override
		public void gained(String id, long count) {
			count(id, count);
		}

		@Override
		public void corrected(String id, long count, long since) {
			long[] changes = serverChanges.stream().filter(at -> at >= since).mapToLong(Long::longValue).toArray();
			counted.merge(id, SackLedger.shares(count, new long[] {log.since(id, since)}, new long[] {count > 0 ? log.lostAtMost(id, changes) : 0L})[0], Long::sum);
		}
	});
	private final ItemFlow flow = new ItemFlow(id -> id.equals(ENCHANTED_CLAW)
		? List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(CLAW, CLAWS_PER_ENCHANTED)))) : List.of(), new ItemFlow.Out() {
		@Override
		public void gained(String id, long count, boolean sacks) {
			count(id, count);
			lately.counted(id, count, now);
		}

		@Override
		public void taken(String id, long count) {
			counted.merge(id, -lately.takeBack(id, count, now), Long::sum);
		}

		@Override
		public void converted(Map<String, Long> used, String product, long made) {
			Conversions.apply(counted, used, product, made);
			used.forEach((id, count) -> lately.takeBack(id, count, now));
		}
	});
	private final AnnouncedDrops drops = new AnnouncedDrops(new AnnouncedDrops.Out() {
		@Override
		public void arrived(String key, long count) {
			flow.landed(key, count, now);
		}

		@Override
		public void dropped(String key, String name, long count, boolean fromChat) {
			ledger.counted(key, count);
			count(key, count);
		}
	});

	/** The inventory scan, as {@link ItemGains} does it. */
	private void scan() {
		now += SCAN_MILLIS;
		boolean settled = now - joinedAt > JOINED_MILLIS && !before.isEmpty();
		before.forEach((id, had) -> {
			long lost = had - inventory.getOrDefault(id, 0L);
			if (lost > 0) {
				long at = now;
				ledger.touched(id);
				drops.inOrder(() -> flow.left(id, lost, at));
			}
		});
		inventory.forEach((id, has) -> {
			long gained = has - before.getOrDefault(id, 0L);
			if (gained > 0 && !before.isEmpty()) {
				ledger.touched(id);
			}
			if (gained > 0 && settled) {
				drops.landed(id, gained, now);
			}
		});
		before = new HashMap<>(inventory);
		drops.tick(now);
	}

	private void pass(long millis) {
		for (long until = now + millis; now < until; ) {
			scan();
		}
	}

	/** Items go straight into the sacks; {@code said}: whether the server's summary names them. */
	private void intoSack(Map<String, Long> items, boolean said) {
		items.forEach((id, count) -> sack.merge(id, count, Long::sum));
		if (!said) {
			return;
		}
		Map<String, Long> changes = new HashMap<>();
		items.forEach((id, count) -> {
			long rest = count > 0 ? drops.intoSacks(id, count) : count;
			if (rest != 0) {
				changes.put(id, rest);
			}
		});
		ledger.summary(items, now);
		long at = now;
		drops.inOrder(() -> flow.sacks(changes, at));
	}

	private void joinServer() {
		joinedAt = now;
		serverChanges.add(now);
		before = new HashMap<>();
	}

	@Test
	void fullSacksAreNoGain() {
		inventory.put("ANCESTRAL_SPADE", 1L);
		inventory.put(CLAW, 64L);
		joinServer();
		pass(5_000);
		ledger.read(new HashMap<>(sack), now, true);
		assertTrue(counted.isEmpty(), "the stock of the sacks and the inventory: " + counted);
		// the first burrow: gold lands in the inventory, claws go into the sacks and their summary says so
		inventory.merge(GOLD, 12L, Long::sum);
		pass(2_000);
		intoSack(Map.of(CLAW, 25L), true);
		pass(2_000);
		assertEquals(12, counted.get(GOLD));
		assertEquals(25, counted.get(CLAW));
		// a feather is announced, goes into the sack and is in the summary: one
		drops.announce(FEATHER, "Griffin Feather", 1, now);
		pass(6_000);
		intoSack(Map.of(FEATHER, 1L, CLAW, 40L), true);
		pass(2_000);
		assertEquals(1, counted.get(FEATHER));
		assertEquals(65, counted.get(CLAW));
		// another server: the inventory is filled anew, and a window of 30 claws is never said
		intoSack(Map.of(CLAW, 30L), false);
		joinServer();
		pass(6_000);
		assertEquals(65, counted.get(CLAW));
		// the sack again: no more than the hunt can have lost at the server change, whatever the sack holds
		ledger.read(new HashMap<>(sack), now, true);
		assertTrue(counted.get(CLAW) >= 65 && counted.get(CLAW) <= 95, "claws: " + counted);
		assertEquals(12, counted.get(GOLD));
		assertEquals(1, counted.get(FEATHER));
		assertTrue(counted.getOrDefault(ENCHANTED_CLAW, 0L) == 0, "none came: " + counted);
	}

	@Test
	void compactedClawsCountAsTheClawsTheyWere() {
		inventory.put("ANCESTRAL_SPADE", 1L);
		joinServer();
		pass(5_000);
		// 200 claws land; the compactor makes 160 of them one enchanted claw
		inventory.merge(CLAW, 200L, Long::sum);
		scan();
		inventory.merge(CLAW, -CLAWS_PER_ENCHANTED, Long::sum);
		inventory.merge(ENCHANTED_CLAW, 1L, Long::sum);
		pass(3_000);
		long worth = counted.getOrDefault(CLAW, 0L) + CLAWS_PER_ENCHANTED * counted.getOrDefault(ENCHANTED_CLAW, 0L);
		assertEquals(200, worth, "never the claws and their enchanted form both: " + counted);
	}
}
