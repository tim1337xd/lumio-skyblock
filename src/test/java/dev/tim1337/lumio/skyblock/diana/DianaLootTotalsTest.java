package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.skyblock.data.ProfitStore;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The Diana loot panel's numbers over several game starts (2026-12-02, a player's panel: rows of 892M, a Profit of 4.85B over 63.6 hours beside an
 * active time of 4 h 41 m, shards in multiples of 8). The server's "Profile ID:" line never reached Lumio there, so what was counted stayed both in
 * the settings file and in "unknown.json", and every start added the two. The Diana counters are in the store alone and stayed right.
 */
class DianaLootTotalsTest {
	private static final long EVENT_START = 1_700_000_000_000L;
	private static final long HOUR_MILLIS = 3_600_000L;
	private static final String PROFIT = "diana_profit";
	private static final String DIANA = "diana";
	private static final String PROFILE = "00000000-aaaa-4bbb-8ccc-000000000001";

	@TempDir
	Path folder;

	@BeforeAll
	static void bootstrap() {
		// "Other" takes its color from the HUD theme
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	/** One start of the game: the settings file is read, then the store; both are written when it closes, as the game does. */
	private final class Game {
		final ProfitTracker tracker = new ProfitTracker();
		final DianaStats stats = new DianaStats();
		final ProfitStore store = new ProfitStore(folder);

		Game() {
			store.add(PROFIT, new ProfitStore.Part() {
				@Override
				public JsonObject save() {
					return tracker.toJson();
				}

				@Override
				public void load(JsonObject json) {
					tracker.replaceSaved(json);
				}

				@Override
				public void merge(JsonObject json) {
					tracker.addSaved(json);
				}
			});
			store.add(DIANA, stats);
			// the settings file, as the tracker's feature reads it
			if (settings != null && !store.legacyTaken() && !store.settled()) {
				tracker.replaceSaved(settings);
			}
			store.play(null);
		}

		/** Hunts in the event: burrows with their treasure, a Sphinx's shards and the active time; the profit range follows the event's start. */
		Game hunt(int burrows) {
			stats.event("528", EVENT_START);
			tracker.since(stats.counts(DianaStats.Scope.EVENT).startedAt);
			long step = 10_000L;
			for (int i = 0; i <= burrows; i++) {
				long now = EVENT_START + i * step;
				stats.tick(now, true, HOUR_MILLIS);
				if (i == 0) {
					// the first action only starts the clock
					stats.acted(now);
					continue;
				}
				stats.burrow(now);
				tracker.addEvent();
				tracker.add("ANCIENT_CLAW", "Ancient Claw", 20);
				tracker.add("SHARD_SPHINX", "Sphinx Shard", 1);
			}
			tracker.addTime(stats.takeProfitMillis());
			return this;
		}

		void close() {
			store.save();
			settings = !store.settled() && !store.legacyTaken() ? tracker.toJson() : null;
		}

		ProfitTracker.Bucket event() {
			return tracker.bucket(ProfitTracker.Range.SINCE_START);
		}

		void holds(long burrows) {
			for (ProfitTracker.Range range : new ProfitTracker.Range[] {ProfitTracker.Range.SINCE_START, ProfitTracker.Range.LIFETIME}) {
				ProfitTracker.Bucket bucket = tracker.bucket(range);
				assertEquals(burrows * 20, bucket.items.get("ANCIENT_CLAW").count, "claws, " + range);
				assertEquals(burrows, bucket.items.get("SHARD_SPHINX").count, "shards, " + range);
				assertEquals(burrows, bucket.events, "burrows, " + range);
				assertEquals(burrows * 10_000L, bucket.activeMillis, "active time, " + range);
			}
			assertEquals(burrows, stats.counts(DianaStats.Scope.EVENT).burrows);
			assertEquals(burrows * 10_000L, stats.counts(DianaStats.Scope.EVENT).activeMillis);
		}
	}

	/** The counted values in the settings file between two starts, null for none. */
	private JsonObject settings;

	@Test
	void aProfileNeverNamedIsCountedOnceWhateverTheStarts() {
		new Game().hunt(100).close();
		// three more starts without a hunt: each doubled the loot and its time, 8 times in the end
		for (int start = 0; start < 3; start++) {
			Game game = new Game();
			game.holds(100);
			game.close();
		}
		Game last = new Game().hunt(50);
		last.holds(150);
		last.close();
		new Game().holds(150);
	}

	@Test
	void whatLayUnderNoProfileIsAddedToTheProfileOnce() {
		Game first = new Game().hunt(100);
		// written every 15 seconds: the second write leaves a backup beside the file
		first.store.save();
		first.close();
		Game named = new Game();
		named.store.play(PROFILE);
		named.holds(100);
		named.close();
		for (int start = 0; start < 3; start++) {
			Game game = new Game();
			assertTrue(game.tracker.bucket(ProfitTracker.Range.LIFETIME).isEmpty(), "nothing is left under no profile");
			game.store.play(PROFILE);
			game.holds(100);
			game.close();
		}
		assertFalse(Files.exists(folder.resolve("unknown.json.bak")), "its backup went with it");
	}

	@Test
	void anOldSettingsFileIsNotAddedToWhatIsKeptUnderNoProfile() {
		// as an earlier version left it: the same numbers in the settings file and in "unknown"
		Game first = new Game().hunt(100);
		JsonObject copy = first.tracker.toJson();
		first.close();
		settings = copy;
		new Game().holds(100);
	}

	@Test
	void aBackupAnEarlierVersionLeftBehindIsNotAdded() throws java.io.IOException {
		Game first = new Game().hunt(100);
		first.store.save();
		first.store.save();
		Files.copy(folder.resolve("unknown.json.bak"), folder.resolve("kept"));
		first.store.play(PROFILE);
		first.close();
		Files.move(folder.resolve("kept"), folder.resolve("unknown.json.bak"));
		Game next = new Game();
		next.store.play(PROFILE);
		next.holds(100);
	}

	@Test
	void whatIsCountedBeforeTheProfileIsNamedJoinsTheEvent() {
		Game first = new Game();
		first.store.play(PROFILE);
		first.hunt(100).close();
		Game second = new Game();
		// the event is told anew, a moment later, before the profile is known
		second.stats.event("528", EVENT_START + 1);
		second.tracker.since(EVENT_START + 1);
		second.stats.burrow(EVENT_START + 1);
		second.tracker.addEvent();
		second.store.play(PROFILE);
		assertEquals(101, second.stats.counts(DianaStats.Scope.EVENT).burrows);
		assertEquals(101, second.event().events);
		assertEquals(EVENT_START, second.tracker.sinceStart());
	}

	@Test
	void valuesCollectedForAnotherProfileNeverReachThisOnesFile() {
		Game game = new Game().hunt(100);
		String before = game.store.profile();
		JsonObject collected = game.store.collect();
		game.store.play(PROFILE);
		// the background write comes only now
		assertTrue(game.store.save(before, collected));
		assertFalse(Files.exists(folder.resolve("unknown.json")), "added to the profile already");
		game.close();
		Game next = new Game();
		next.store.play(PROFILE);
		next.holds(100);
	}

	/**
	 * The rows and the coins add up to the Profit, and the Profit over the shown time is the rate, in every range and price type: also with loot
	 * shares, a drop without a price, by-catch, a drop whose line the Diana counters missed, and drops they counted before the loot was tracked.
	 */
	@Test
	void theRowsTheProfitAndTheRateAgree() {
		ProfitTracker tracker = new ProfitTracker();
		tracker.since(EVENT_START);
		DianaStats stats = new DianaStats();
		stats.event("528", EVENT_START);
		for (int i = 0; i < 5; i++) {
			stats.mob(DianaMob.MINOS_INQUISITOR, EVENT_START + i);
			stats.drop(DianaDrop.CHIMERA, false, 250, EVENT_START + i);
		}
		stats.drop(DianaDrop.CHIMERA, true, 250, EVENT_START + 10);
		stats.drop(DianaDrop.DAEDALUS_STICK, true, 250, EVENT_START + 11);
		tracker.addDrop("ENCHANTMENT_ULTIMATE_CHIMERA_1", "Chimera I", 3, true);
		tracker.addDrop("DAEDALUS_STICK", "Daedalus Stick", 1, false);
		tracker.add("GRIFFIN_FEATHER", "Griffin Feather", 40);
		tracker.add("ANCIENT_CLAW", "Ancient Claw", 5_000);
		tracker.add("SHARD_SPHINX", "Sphinx Shard", 7);
		tracker.add("MYTHOS_FRAGMENT", "Mythos Fragment", 2);
		tracker.add("ROTTEN_FLESH", "Rotten Flesh", 640);
		tracker.addCoins(350_000);
		tracker.addTime(2 * HOUR_MILLIS);
		for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
			double price = 1_000;
			for (ProfitTracker.Entry entry : tracker.bucket(range).items.values()) {
				entry.lastPrice = entry.id.equals("MYTHOS_FRAGMENT") ? 0 : (price *= 3);
			}
		}
		for (DianaStats.Scope scope : DianaStats.Scope.values()) {
			ProfitTracker.Bucket bucket = tracker.bucket(switch (scope) {
				case EVENT -> ProfitTracker.Range.SINCE_START;
				case SESSION -> ProfitTracker.Range.SESSION;
				case LIFETIME -> ProfitTracker.Range.LIFETIME;
			});
			for (SkyBlockPrices.Mode mode : SkyBlockPrices.Mode.values()) {
				for (boolean onlyMine : new boolean[] {true, false}) {
					List<DianaLootPanel.Row> rows = DianaLootPanel.rows(stats.counts(scope), bucket, mode, onlyMine);
					double sum = bucket.coins + rows.stream().mapToDouble(DianaLootPanel.Row::worth).sum();
					assertEquals(bucket.total(mode), sum, 0.01, scope + " " + mode + ": " + rows);
					assertEquals(ProfitTracker.coins(sum / 2) + " / h", DianaLootPanel.rateText(bucket, mode));
				}
			}
			List<DianaLootPanel.Row> rows = DianaLootPanel.rows(stats.counts(scope), bucket, SkyBlockPrices.Mode.BUY_ORDER, true);
			List<DianaLootPanel.Row> chimera = rows.stream().filter(row -> row.name().equals("Chimera")).toList();
			assertEquals(2, chimera.get(0).count(), "the player's own, of the three tracked");
			assertEquals("100.00 %", chimera.get(0).rate(), "the rate is the counters': five of five");
			assertEquals(1, chimera.get(1).count());
			assertTrue(chimera.get(1).lootShare());
		}
		// this event started over: it alone is empty, and still counts from its start
		tracker.reset(ProfitTracker.Range.SINCE_START);
		assertTrue(DianaLootPanel.rows(stats.counts(DianaStats.Scope.EVENT), tracker.bucket(ProfitTracker.Range.SINCE_START), SkyBlockPrices.Mode.BUY_ORDER,
			true).isEmpty());
		assertEquals(EVENT_START, tracker.sinceStart());
		assertEquals(3, tracker.bucket(ProfitTracker.Range.LIFETIME).items.get("ENCHANTMENT_ULTIMATE_CHIMERA_1").count);
	}

	/** A range started over stays so, with a profile and without one, also when the file breaks and its backup is read. */
	@Test
	void aRangeStartedOverNeverComesBack() throws java.io.IOException {
		for (String profile : new String[] {null, PROFILE}) {
			Game game = new Game();
			game.store.play(profile);
			game.hunt(100);
			game.store.save();
			game.close();
			JsonObject copy = game.tracker.toJson();
			Game again = new Game();
			again.store.play(profile);
			for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
				again.tracker.reset(range);
			}
			assertEquals(EVENT_START, again.tracker.sinceStart(), "the event goes on");
			assertTrue(again.store.saveStartedOver(again.store.profile(), again.store.collect()));
			// an old settings file still has the numbers, and the store's file is broken
			settings = copy;
			Files.writeString(folder.resolve(again.store.profile() + ".json"), "{\"diana_profit\": {");
			Game next = new Game();
			next.store.play(profile);
			for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
				assertTrue(next.tracker.bucket(range).isEmpty(), profile + " " + range);
				assertEquals(0, next.tracker.bucket(range).activeMillis);
				assertEquals(0, next.tracker.bucket(range).events);
			}
			settings = null;
		}
	}
}
