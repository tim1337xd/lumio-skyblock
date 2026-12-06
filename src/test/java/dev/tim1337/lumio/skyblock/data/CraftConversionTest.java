package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turning items into another form adds no profit (2026-12-06): the used items leave a tracker as far as it counted them, never below zero, and the
 * product comes in for the part made of counted items, whether the player crafts by hand, from the sacks, or a compactor does it. Items are moved,
 * sold or put away as before. The flow, the split between trackers and the trackers are the add-on's own; the recipes are the item repository's
 * ratios (80 of a gem's form make the next, 160 Mithril an Enchanted Mithril, 576 Hard Stone an Enchanted Hard Stone).
 */
class CraftConversionTest {
	private static final String ROUGH = "ROUGH_PERIDOT_GEM";
	private static final String FLAWED = "FLAWED_PERIDOT_GEM";
	private static final String FINE = "FINE_PERIDOT_GEM";
	private static final String FLAWLESS = "FLAWLESS_PERIDOT_GEM";
	private static final String MITHRIL = "MITHRIL_ORE";
	private static final String ENCHANTED_MITHRIL = "ENCHANTED_MITHRIL";
	private static final String HARD_STONE = "HARD_STONE";
	private static final String ENCHANTED_HARD_STONE = "ENCHANTED_HARD_STONE";
	private static final long NOW = 1_000_000L;

	private final ProfitTracker mining = new ProfitTracker();
	private final ProfitTracker fishing = new ProfitTracker();
	private final List<ProfitTracker> trackers = List.of(mining, fishing);
	/** The tracker gains go to, as the activity that is on. */
	private ProfitTracker active = mining;

	private final ItemFlow flow = new ItemFlow(CraftConversionTest::ways, new ItemFlow.Out() {
		@Override
		public void gained(String id, long count, boolean sacks) {
			active.add(id, id, count);
		}

		@Override
		public void taken(String id, long count) {
			active.remove(id, count);
		}

		@Override
		public void converted(Map<String, Long> used, String product, long made) {
			List<ItemGains.ConversionListener> listeners = new ArrayList<>();
			for (ProfitTracker tracker : trackers) {
				listeners.add(new ItemGains.ConversionListener() {
					@Override
					public long holds(String id) {
						return session(tracker, id);
					}

					@Override
					public void converted(Map<String, Long> share, Map<String, Long> all, String into, String name, long count) {
						tracker.convert(share, all, into, name, count);
					}
				});
			}
			List<Map<String, Long>> shares = ItemGains.shares(used, listeners);
			for (int i = 0; i < listeners.size(); i++) {
				if (!shares.get(i).isEmpty()) {
					listeners.get(i).converted(shares.get(i), used, product, product, made);
				}
			}
		}
	});

	private static List<ItemFlow.Way> ways(String id) {
		return switch (id) {
			case FLAWED -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(ROUGH, 80))));
			case FINE -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(FLAWED, 80))));
			case FLAWLESS -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(FINE, 80))));
			case ENCHANTED_MITHRIL -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(MITHRIL, 160))));
			case ENCHANTED_HARD_STONE -> List.of(new ItemFlow.Way(1, List.of(new ItemFlow.Part(HARD_STONE, 576))));
			default -> List.of();
		};
	}

	private static long session(ProfitTracker tracker, String id) {
		ProfitTracker.Entry entry = tracker.bucket(ProfitTracker.Range.SESSION).items.get(id);
		return entry == null ? 0 : entry.count;
	}

	private long of(String id) {
		return session(mining, id);
	}

	private static Map<String, Long> items(Object... pairs) {
		Map<String, Long> changes = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			changes.put((String) pairs[i], ((Number) pairs[i + 1]).longValue());
		}
		return changes;
	}

	@Test
	void handCraftInTheCraftingMenuTurnsTheMinedOreIntoTheEnchantedOne() {
		flow.landed(MITHRIL, 320, NOW);
		// the menu: 160 ore leave the inventory, one Enchanted Mithril comes in as it closes
		flow.left(MITHRIL, 160, NOW + 10_000);
		flow.appeared(ENCHANTED_MITHRIL, 1, NOW + 10_000);
		assertEquals(160, of(MITHRIL));
		assertEquals(1, of(ENCHANTED_MITHRIL));
	}

	@Test
	void craftFromTheSacksTurnsTheCountedFlawedIntoFine() {
		flow.sacks(items(FLAWED, 160), Map.of(), NOW);
		flow.sacks(items(FINE, 2), items(FLAWED, -160), NOW + 30_000);
		assertEquals(0, of(FLAWED));
		assertEquals(2, of(FINE));
	}

	@Test
	void aSupercraftIntoTheInventoryIsToldByTheSummaryAfterIt() {
		// the Flawless gems come into the inventory from the menu; the Fine they were made of leave the sacks in the next summary
		flow.sacks(items(FINE, 160), Map.of(), NOW);
		flow.appeared(FLAWLESS, 2, NOW + 5_000);
		flow.sacks(Map.of(), items(FINE, -160), NOW + 20_000);
		assertEquals(0, of(FINE));
		assertEquals(2, of(FLAWLESS));
	}

	@Test
	void theCompactorInTheSacksTurnsMinedHardStoneIntoEnchanted() {
		// one summary: 1,960 mined, 576 of them compacted into one Enchanted Hard Stone
		flow.sacks(items(HARD_STONE, 1_960, ENCHANTED_HARD_STONE, 1), items(HARD_STONE, -576), NOW);
		assertEquals(1_960 - 576, of(HARD_STONE));
		assertEquals(1, of(ENCHANTED_HARD_STONE));
	}

	@Test
	void thePersonalCompactorInTheInventoryTurnsTheMinedOreIntoTheEnchantedOne() {
		flow.landed(MITHRIL, 159, NOW);
		// the 160th ore is compacted before any scan sees it: the inventory loses the 159 and gains the Enchanted Mithril
		flow.left(MITHRIL, 159, NOW + 1_000);
		flow.landed(ENCHANTED_MITHRIL, 1, NOW + 1_000);
		assertEquals(0, of(MITHRIL));
		assertEquals(1, of(ENCHANTED_MITHRIL));
	}

	@Test
	void craftingOldStockNeverCountsItNorGoesBelowZero() {
		// 120 Flawed counted this session, 160 used: the count stops at zero, and of the two Fine only the part of the counted ones counts
		flow.sacks(items(FLAWED, 120), Map.of(), NOW);
		flow.sacks(items(FINE, 2), items(FLAWED, -160), NOW + 30_000);
		assertEquals(0, of(FLAWED));
		assertEquals(1, of(FINE), "120 of 160 make 1.5 Fine: rounded down");
		// nothing counted at all: nothing changes
		flow.sacks(items(FLAWLESS, 1), items(FINE, -80), NOW + 60_000);
		assertEquals(0, of(FINE));
		assertEquals(0, of(FLAWLESS));
	}

	@Test
	void theWholeChainAtOnceFromRoughToFine() {
		flow.sacks(items(ROUGH, 12_800), Map.of(), NOW);
		// a Supercraft of Flawed, then of Fine, in one summary: the Flawed made of the Rough are used on
		flow.sacks(items(FINE, 2, FLAWED, 160), items(ROUGH, -12_800, FLAWED, -160), NOW + 20_000);
		assertEquals(0, of(ROUGH));
		assertEquals(0, of(FLAWED));
		assertEquals(2, of(FINE));
	}

	@Test
	void aMixedCaseSplitsBetweenTrackersAndLeavesOldStockOut() {
		flow.sacks(items(FLAWED, 480), Map.of(), NOW);
		active = fishing;
		flow.sacks(items(FLAWED, 160, ROUGH, 50), Map.of(), NOW + 30_000);
		active = mining;
		// 800 Flawed used for 10 Fine: 480 of them mining's, 160 fishing's, 160 had before; meanwhile 300 Rough mined, and 64 Flawed put in by hand
		flow.left(FLAWED, 64, NOW + 40_000);
		flow.sacks(items(FINE, 10, ROUGH, 300, FLAWED, 64), items(FLAWED, -800), NOW + 60_000);
		assertEquals(0, session(mining, FLAWED));
		assertEquals(6, session(mining, FINE));
		assertEquals(300, session(mining, ROUGH));
		assertEquals(0, session(fishing, FLAWED));
		assertEquals(2, session(fishing, FINE));
		assertEquals(50, session(fishing, ROUGH));
	}

	@Test
	void everyTimeRangeStopsAtZeroOnItsOwn() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.add(FLAWED, FLAWED, 80);
		tracker.reset(ProfitTracker.Range.SESSION);
		tracker.add(FLAWED, FLAWED, 80);
		// the session holds 80, all time 160: 160 used for two Fine
		tracker.convert(items(FLAWED, 160), items(FLAWED, 160), FINE, "Fine Peridot Gemstone", 2);
		assertEquals(1, tracker.bucket(ProfitTracker.Range.SESSION).items.get(FINE).count);
		assertEquals(null, tracker.bucket(ProfitTracker.Range.SESSION).items.get(FLAWED));
		assertEquals(2, tracker.bucket(ProfitTracker.Range.LIFETIME).items.get(FINE).count);
		assertEquals(null, tracker.bucket(ProfitTracker.Range.LIFETIME).items.get(FLAWED));
	}

	@Test
	void sellingMovingAndPuttingAwayStayAsTheyWere() {
		flow.landed(MITHRIL, 320, NOW);
		// sold to an NPC or the Bazaar, put into a chest or the storage: the items leave the inventory, the count stays
		flow.left(MITHRIL, 160, NOW + 1_000);
		assertEquals(320, of(MITHRIL));
		// put into the sacks: the summary names them, no gain
		flow.left(MITHRIL, 100, NOW + 2_000);
		flow.sacks(items(MITHRIL, 100), Map.of(), NOW + 20_000);
		assertEquals(320, of(MITHRIL));
		// taken back out of a chest: no gain either
		flow.appeared(MITHRIL, 60, NOW + 25_000);
		assertEquals(320, of(MITHRIL));
	}
}
