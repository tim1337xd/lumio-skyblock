package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.ChatGuard;
import dev.tim1337.lumio.skyblock.data.DropMessage;
import dev.tim1337.lumio.skyblock.data.ProfitStore;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * What can write one count into many rows of the Diana loot panel's "All time" (2026-12-05: a player's panel showed six rare drops of four mobs at exactly 9,
 * every other row high, the rates as usual). A fresh profile, one hunt with each of the six drops once, then nine more starts of the game: whatever the
 * order of the profile line, crashes, other profiles and resets, every row stays what was counted, in the loot tracker and the Diana counters alike, as
 * the panel shows them. Up to build 158 the store added a backup left behind by "unknown" at every start (each row it held once was at 9 after nine
 * starts) and doubled everything while the profile was never named; these tests are that replay against the store as it is now.
 */
class DianaLootSourcesTest {
	private static final DianaDrop[] SIX = {DianaDrop.SHIMMERING_WOOL, DianaDrop.LOOTING_VII, DianaDrop.CHIMERA, DianaDrop.FATEFUL_STINGER,
		DianaDrop.BRAIN_FOOD, DianaDrop.CROWN_OF_GREED};
	/** The profile ids the server names, made up. */
	private static final String PROFILE = "0f0e0d0c-0b0a-4908-8706-050403020100";
	private static final String OTHER_PROFILE = "1a1b1c1d-1e1f-4a2b-8c3d-4e5f60718293";
	private static final int STARTS = 9;
	private static final long BURROWS_PER_HUNT = 40;
	private static final long FEATHERS_PER_HUNT = 3;
	private static final String FEATHER = "GRIFFIN_FEATHER";
	/** The ids the profit tracker keeps the two books under; the other drops by their own name. */
	private static final String CHIMERA_BOOK = "ENCHANTMENT_ULTIMATE_CHIMERA_1";
	private static final String LOOTING_BOOK = "ENCHANTMENT_LOOTING_NEW_7";

	@TempDir
	Path folder;
	/** The Diana loot tracker's copy in the settings file, as ProfitHudFeature keeps it until the store has the values; null for none. */
	private JsonObject settingsCopy;
	private long now = 1_796_150_000_000L;

	/** One start of the game as the add-on runs it: the settings load, the store opens at the first tick, then the profile line and the hunt. */
	private final class Game {
		final ProfitTracker loot = new ProfitTracker();
		final DianaStats stats = new DianaStats();
		final ProfitStore store = new ProfitStore(folder);

		Game() {
			// the Diana loot tracker's part, as ProfitTrackers keeps it, and the Diana counters' own
			store.add("diana_profit", new ProfitStore.Part() {
				@Override
				public JsonObject save() {
					JsonObject json = new JsonObject();
					json.add("profit", loot.toJson());
					return json;
				}

				@Override
				public void load(JsonObject json) {
					loot.replaceSaved(json != null && json.get("profit") instanceof JsonObject found ? found : null);
				}

				@Override
				public void merge(JsonObject json) {
					loot.addSaved(json != null && json.get("profit") instanceof JsonObject found ? found : null);
				}
			});
			store.add("diana", stats);
			// ProfitHudFeature.load: the settings file's copy only while the store has none of the values
			if (settingsCopy != null && !store.legacyTaken() && !store.settled()) {
				loot.replaceSaved(settingsCopy);
			}
			store.play(null);
		}

		/** The server's "Profile ID: ..." line. */
		Game named(String profile) {
			store.play(profile);
			return this;
		}

		/** Burrows and feathers, and the drops given, each once: counted as the Diana feature and the profit tracker count them. */
		Game hunt(DianaDrop... drops) {
			for (int i = 0; i < BURROWS_PER_HUNT; i++) {
				now += 1_000L;
				stats.burrow(now);
				loot.addEvent();
			}
			loot.add(FEATHER, "Griffin Feather", FEATHERS_PER_HUNT);
			for (DianaDrop drop : drops) {
				now += 1_000L;
				stats.drop(drop, false, -1, now);
				loot.addDrop(idOf(drop), drop.title(), 1, true);
			}
			return this;
		}

		/** The store's background write (every 15 s while something changed), and the settings file's save. */
		Game write() {
			store.save(store.profile(), store.collect());
			saveSettings();
			return this;
		}

		/** The game closes: ProfitData.stopping, and the settings file's last save. */
		void close() {
			store.save();
			saveSettings();
		}

		/** ProfitHudFeature.save: the copy stays in the settings file only until the store has the values. */
		private void saveSettings() {
			if (!store.settled() && !store.legacyTaken()) {
				settingsCopy = loot.toJson();
			}
		}

		/** @return a drop's count in the loot panel's "All time", as the panel shows it */
		long shown(DianaDrop drop) {
			List<DianaLootPanel.Row> rows = DianaLootPanel.rows(stats.counts(DianaStats.Scope.LIFETIME), loot.bucket(ProfitTracker.Range.LIFETIME),
				SkyBlockPrices.Mode.BUY_ORDER, false);
			return rows.stream().filter(row -> row.key().equals(drop.name())).mapToLong(DianaLootPanel.Row::count).sum();
		}

		long counted(DianaDrop drop) {
			return stats.counts(DianaStats.Scope.LIFETIME).count(drop);
		}

		long burrows() {
			return loot.bucket(ProfitTracker.Range.LIFETIME).events;
		}

		long feathers() {
			ProfitTracker.Entry entry = loot.bucket(ProfitTracker.Range.LIFETIME).items.get(FEATHER);
			return entry == null ? 0 : entry.count;
		}
	}

	private static String idOf(DianaDrop drop) {
		return switch (drop) {
			case CHIMERA -> CHIMERA_BOOK;
			case LOOTING_VII -> LOOTING_BOOK;
			default -> drop.name();
		};
	}

	/** After {@code hunts} hunts, the first with the six drops: each drop once, burrows and feathers of every hunt once, in the panel and the counters. */
	private static void countedOnce(Game game, int hunts) {
		for (DianaDrop drop : SIX) {
			assertEquals(1, game.shown(drop), drop + " in the loot panel");
			assertEquals(1, game.counted(drop), drop + " in the Diana counters");
		}
		assertEquals(hunts * BURROWS_PER_HUNT, game.burrows(), "burrows");
		assertEquals(hunts * BURROWS_PER_HUNT, game.stats.counts(DianaStats.Scope.LIFETIME).burrows, "burrows of the counters");
		assertEquals(hunts * FEATHERS_PER_HUNT, game.feathers(), "feathers");
	}

	/** Nine more starts after the first, each with a hunt; {@code start} plays one of them up to its hunt. */
	private Game restarts(java.util.function.Supplier<Game> start) {
		start.get().hunt(SIX).write().write().close();
		Game game = null;
		for (int i = 1; i < STARTS; i++) {
			game = start.get();
			game.hunt();
			game.write();
			game.close();
		}
		return game;
	}

	@Test
	void theProfileNamedAtEveryStart() {
		Game last = restarts(() -> new Game().named(PROFILE));
		countedOnce(last, STARTS);
		countedOnce(new Game().named(PROFILE), STARTS);
	}

	/** Builds up to 158 doubled every row at every start here: the settings file's copy and "unknown" were both read. */
	@Test
	void theProfileNeverNamed() {
		Game last = restarts(Game::new);
		countedOnce(last, STARTS);
		countedOnce(new Game(), STARTS);
	}

	/**
	 * Builds up to 158 added the backup "unknown" left at every start here: a write under "unknown" before the profile line (twice, so it had a backup)
	 * left it, and each row it held once was at 9 after nine starts.
	 */
	@Test
	void theProfileNamedAfterAWriteUnderUnknown() {
		Game last = restarts(() -> {
			Game game = new Game();
			game.write().write();
			return game.named(PROFILE);
		});
		countedOnce(last, STARTS);
		countedOnce(new Game().named(PROFILE), STARTS);
	}

	@Test
	void huntingBeforeTheProfileLineAndAGameThatEndsWithoutClosing() {
		Game first = new Game();
		first.hunt(SIX).write().write();
		first.named(PROFILE);
		first.write();
		for (int i = 1; i < STARTS; i++) {
			Game game = new Game();
			game.hunt().write().write();
			if (i % 3 == 0) {
				// a crash: no close, nor the profile line
				continue;
			}
			game.named(PROFILE);
			game.close();
		}
		countedOnce(new Game().named(PROFILE), STARTS);
	}

	/** The backup "unknown" of an old build: the first start of this one takes it away with nothing added, and it never comes back. */
	@Test
	void theBackupAnOldBuildLeftBehindIsNeverAdded() throws IOException {
		restarts(() -> new Game().named(PROFILE));
		// what an old build left: "unknown" gone into the profile's file, its backup still there, holding the six drops once
		Game old = new Game();
		old.hunt(SIX);
		Files.writeString(folder.resolve("unknown.json.bak"), old.store.collect().toString());
		for (int i = 0; i < STARTS; i++) {
			Game game = new Game().named(PROFILE);
			game.close();
		}
		assertTrue(Files.notExists(folder.resolve("unknown.json.bak")));
		countedOnce(new Game().named(PROFILE), STARTS);
	}

	@Test
	void anotherProfileBetweenTheHunts() {
		Game last = restarts(() -> {
			Game game = new Game().named(OTHER_PROFILE).named(PROFILE).named(OTHER_PROFILE);
			return game.named(PROFILE);
		});
		countedOnce(last, STARTS);
		Game other = new Game().named(OTHER_PROFILE);
		assertEquals(0, other.burrows(), "the other profile has none of it");
	}

	/** Reset of the session or this event clears that range alone: nothing of it goes into All time, nor All time into it. */
	@Test
	void aResetOfOneRangeCopiesNothing() {
		Game game = new Game().named(PROFILE);
		game.stats.event("528", now);
		game.hunt(SIX);
		for (DianaStats.Scope scope : new DianaStats.Scope[] {DianaStats.Scope.SESSION, DianaStats.Scope.EVENT}) {
			game.stats.reset(scope);
			game.loot.reset(DianaFeature.rangeOf(scope));
		}
		game.close();
		countedOnce(game, 1);
		Game next = new Game().named(PROFILE);
		countedOnce(next, 1);
		assertEquals(0, next.stats.counts(DianaStats.Scope.EVENT).count(DianaDrop.CHIMERA));
	}

	/**
	 * Lines of the party are never the player's drops: the drop readers take server lines only, and every party line is a player's (another player's
	 * drop, his own "Tell the party", SBO's and SkyHanni's messages, back to back). The line Lumio tells the party is no drop line either.
	 */
	@Test
	void partyLinesAreNeverOwnDrops() {
		for (String line : List.of("Party > [MVP+] Friend: RARE DROP! Enchanted Book (Chimera I) (+312 ✯ Magic Find)",
			"Party > [MVP+] Player: RARE DROP | Chimera (312 % MF) | 3 since last", "Party > [VIP] Friend: [SBO] RARE DROP! Shimmering Wool",
			"Party > Friend: RARE DROP! Crown of Greed (+250 ✯ Magic Find)", "Party > [MVP++] Friend: b2b Chimera! (2 in a row)",
			"Party > [MVP+] Friend: RARE DROP! Brain Food (+300% ✯ Magic Find)", "Guild > [VIP] Friend: RARE DROP! Fateful Stinger (+300 ✯ Magic Find)",
			"Co-op > Friend: RARE DROP! Looting VII (+300 ✯ Magic Find)", "From [MVP+] Friend: RARE DROP! Shimmering Wool")) {
			assertTrue(ChatGuard.fromPlayer(line), line);
		}
		assertNull(DropMessage.parse("RARE DROP | Chimera (312 % MF) | 3 since last"), "Lumio's party line names no drop");
	}
}
