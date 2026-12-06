package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Back to back (2026-12-01, SBO's definition): a rare mob again with no other mob of the player's between, a drop on consecutive kills of its mob,
 * own and loot-share streaks apart; read off the Stats panel's counters, saved with them.
 */
class BackToBackTest {
	private static final long NOW = 1_000_000L;

	@Test
	void theWordsOfTwoThreeAndFiveInARow() {
		assertEquals("", BackToBack.word(1));
		assertEquals("b2b", BackToBack.word(2));
		assertEquals("b2b2b", BackToBack.word(3));
		assertEquals("b2b ×4", BackToBack.word(4));
		assertEquals("b2b ×5", BackToBack.word(5));
		assertEquals("b2b2b", BackToBack.titleWord(3, false));
		assertEquals("LS b2b", BackToBack.titleWord(2, true));
		assertEquals("", BackToBack.titleWord(1, false));
		assertEquals("b2b Chimera! (2 in a row)", BackToBack.chatLine("Chimera", 2, false));
		assertEquals("b2b2b Minos Inquisitor! (3 in a row)", BackToBack.chatLine("Minos Inquisitor", 3, false));
		assertEquals("b2b ×5 Chimera!", BackToBack.chatLine("Chimera", 5, false));
		assertEquals("b2b Chimera LS! (2 in a row)", BackToBack.chatLine("Chimera", 2, true));
		assertEquals("", BackToBack.chatLine("Chimera", 1, false));
		// a loot share's streak marked "LS", from four on without "(n in a row)"
		assertEquals("b2b ×4 Chimera LS!", BackToBack.chatLine("Chimera", 4, true));
		assertEquals("b2b2b Chimera LS! (3 in a row)", BackToBack.chatLine("Chimera", 3, true));
		assertEquals("b2b Chimera! (2 in a row)", BackToBack.partyLine("Chimera", 2));
		assertEquals("b2b x5 Minos Inquisitor!", BackToBack.partyLine("Minos Inquisitor", 5));
	}

	@Test
	void rareMobsInARowCountUpAndAnyOtherMobBreaksIt() {
		DianaStats stats = new DianaStats();
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		assertEquals(1, stats.streak(DianaMob.MINOS_INQUISITOR), "the first one ever is no b2b");
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		assertEquals(2, stats.streak(DianaMob.MINOS_INQUISITOR));
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		assertEquals(3, stats.streak(DianaMob.MINOS_INQUISITOR));
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		assertEquals(5, stats.streak(DianaMob.MINOS_INQUISITOR));
		// a mob of any kind between breaks it, also another rare one
		stats.mob(DianaMob.SPHINX, NOW);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		assertEquals(1, stats.streak(DianaMob.MINOS_INQUISITOR));
		assertEquals(1, stats.streak(DianaMob.SPHINX));
		stats.mob(DianaMob.MINOS_HUNTER, NOW);
		stats.mob(DianaMob.KING_MINOS, NOW);
		stats.mob(DianaMob.KING_MINOS, NOW);
		assertEquals(2, stats.streak(DianaMob.KING_MINOS));
		assertEquals(0, stats.streak(DianaMob.MINOS_HUNTER), "only the rare mobs with a Since row have a streak");
		// the panel says so too: no mob since the last King
		assertEquals(0, stats.counts(DianaStats.Scope.LIFETIME).since(DianaCounts.Since.MOBS_SINCE_KING));
	}

	@Test
	void dropsOnConsecutiveKillsOfTheirMob() {
		DianaStats stats = new DianaStats();
		for (int i = 1; i <= 5; i++) {
			stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
			stats.drop(DianaDrop.CHIMERA, false, 300, NOW);
			assertEquals(i, stats.streak(DianaDrop.CHIMERA, false));
		}
		// an Inquisitor without a Chimera breaks it; other mobs between do not, they are no kill of its mob
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		stats.mob(DianaMob.MINOS_HUNTER, NOW);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		stats.drop(DianaDrop.CHIMERA, false, 300, NOW);
		assertEquals(1, stats.streak(DianaDrop.CHIMERA, false));
		stats.mob(DianaMob.MINOS_HUNTER, NOW);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		stats.drop(DianaDrop.CHIMERA, false, 300, NOW);
		assertEquals(2, stats.streak(DianaDrop.CHIMERA, false));
		// Wool from two Kings in a row; a drop with no Since row keeps none
		stats.mob(DianaMob.KING_MINOS, NOW);
		stats.drop(DianaDrop.SHIMMERING_WOOL, false, -1, NOW);
		stats.mob(DianaMob.KING_MINOS, NOW);
		stats.drop(DianaDrop.SHIMMERING_WOOL, false, -1, NOW);
		assertEquals(2, stats.streak(DianaDrop.SHIMMERING_WOOL, false));
		stats.drop(DianaDrop.GRIFFIN_FEATHER, false, -1, NOW);
		assertEquals(0, stats.streak(DianaDrop.GRIFFIN_FEATHER, false));
	}

	@Test
	void aLootShareInBetweenNeitherCountsNorBreaksTheOwnStreak() {
		DianaStats stats = new DianaStats();
		long t = NOW;
		stats.mob(DianaMob.MINOS_INQUISITOR, t);
		stats.drop(DianaDrop.CHIMERA, false, 300, t);
		lootShareChimera(stats, t += 10_000);
		stats.mob(DianaMob.MINOS_INQUISITOR, t += 10_000);
		stats.drop(DianaDrop.CHIMERA, false, 300, t);
		assertEquals(2, stats.streak(DianaDrop.CHIMERA, false));
		assertEquals(1, stats.streak(DianaDrop.CHIMERA, true));
		// loot shares count their own streak on the loot share Inquisitors (LootShareRule): two in a row; the player's own between are no loot share kill
		lootShareChimera(stats, t += 10_000);
		assertEquals(2, stats.streak(DianaDrop.CHIMERA, true), "the own Inquisitor between neither counts nor breaks it");
		// a loot share Inquisitor that dropped none breaks it
		stats.lootShareLine(t += 10_000);
		stats.rareMobDied(DianaMob.MINOS_INQUISITOR, t + 100);
		lootShareChimera(stats, t += 10_000);
		assertEquals(1, stats.streak(DianaDrop.CHIMERA, true), "a loot share Inquisitor without a Chimera between breaks the loot-share streak");
		stats.mob(DianaMob.MINOS_INQUISITOR, t += 10_000);
		stats.drop(DianaDrop.CHIMERA, false, 300, t);
		assertEquals(3, stats.streak(DianaDrop.CHIMERA, false), "and the own Chimera from it goes on");
	}

	/** Another player's Inquisitor gives loot share and a Chimera: the server's loot share line, its death beside the player, the drop line. */
	private static void lootShareChimera(DianaStats stats, long now) {
		stats.lootShareLine(now);
		stats.rareMobDied(DianaMob.MINOS_INQUISITOR, now + 100);
		assertTrue(stats.dropLine(DianaDrop.CHIMERA, -1, now + 200));
	}

	@Test
	void aStreakGoesOnAfterARestartAndAnOldSaveLoads() {
		DianaStats stats = new DianaStats();
		stats.mob(DianaMob.SPHINX, NOW);
		stats.drop(DianaDrop.BRAIN_FOOD, false, -1, NOW);
		stats.mob(DianaMob.SPHINX, NOW);
		stats.drop(DianaDrop.BRAIN_FOOD, false, -1, NOW);
		assertEquals(2, stats.streak(DianaMob.SPHINX));
		assertEquals(2, stats.streak(DianaDrop.BRAIN_FOOD, false));

		DianaStats restarted = new DianaStats();
		restarted.load(JsonParser.parseString(stats.save().toString()).getAsJsonObject());
		assertEquals(2, restarted.streak(DianaMob.SPHINX));
		restarted.mob(DianaMob.SPHINX, NOW);
		restarted.drop(DianaDrop.BRAIN_FOOD, false, -1, NOW);
		assertEquals(3, restarted.streak(DianaMob.SPHINX));
		assertEquals(3, restarted.streak(DianaDrop.BRAIN_FOOD, false));

		// a save from before the streaks: it loads, and its last one counts as a single one
		JsonObject old = stats.save();
		for (String part : new String[] {"event", "lifetime"}) {
			for (String streak : new String[] {"streak_mob", "streak_drop", "streak_share"}) {
				old.getAsJsonObject(part).remove(streak);
			}
		}
		DianaStats fromOld = new DianaStats();
		fromOld.load(old);
		assertEquals(0, fromOld.streak(DianaMob.SPHINX));
		fromOld.mob(DianaMob.SPHINX, NOW);
		assertEquals(2, fromOld.streak(DianaMob.SPHINX));
		fromOld.drop(DianaDrop.BRAIN_FOOD, false, -1, NOW);
		assertEquals(2, fromOld.streak(DianaDrop.BRAIN_FOOD, false));
	}
}
