package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The Diana drop odds and counters: Magic Find as since 0.27.3, the rate's range, the luck rule, the dry streak, and the Since counters. */
class DropOddsTest {
	@Test
	void magicFindWorksLikeFortuneAndIsCapped() {
		// 2.5 % base with 312 % Magic Find: 10.3 %
		assertEquals(0.103, DropOdds.chance(2.5, 312).once(), 1e-9);
		// past the cap of 500 nothing more counts
		assertEquals(DropOdds.chance(1.0, 500).once(), DropOdds.chance(1.0, 900).once(), 1e-12);
		// past 100 %: a sure drop, and the rest a chance at a second one
		DropOdds.Chance sure = DropOdds.chance(50, 150);
		assertEquals(1.0, sure.once(), 1e-12);
		assertEquals(0.25, sure.twice(), 1e-12);
		assertEquals("100 % + 25 % double", DropTexts.chance(sure));
		// an unknown Magic Find leaves the base chance
		assertEquals(0.02, DropOdds.chance(2.0, -1).once(), 1e-12);
	}

	@Test
	void theRateHasItsRangeAndFewKillsTellNothing() {
		assertNull(DropOdds.rate(1, 9), "too few kills to tell");
		DropOdds.Rate rate = DropOdds.rate(3, 171);
		assertEquals(3.0 / 171, rate.rate(), 1e-12);
		// the Wilson range of 3 in 171: about 0.6 % to 5.0 %
		assertEquals(0.006, rate.low(), 0.001);
		assertEquals(0.050, rate.high(), 0.002);
		assertTrue(DropOdds.rate(0, 50).low() == 0 && DropOdds.rate(0, 50).high() > 0, "none yet still has a range above 0");
	}

	@Test
	void theLuckMarkFollowsTheShareOfPlayers() {
		// 1 % per kill, 100 kills: 1 expected
		assertEquals(DropOdds.Luck.EXPECTED, DropOdds.luck(1, 100, 0.01));
		assertEquals(DropOdds.Luck.LUCKY, DropOdds.luck(4, 100, 0.01));
		assertEquals(DropOdds.Luck.DRY, DropOdds.luck(0, 400, 0.01));
		assertNull(DropOdds.luck(0, 5, 0.01), "too few kills to tell");
		// many kills stay exact
		assertEquals(DropOdds.Luck.EXPECTED, DropOdds.luck(100, 10_000, 0.01));
		// the dry streak: after 69 kills at 1 %, about half the players would still wait
		assertEquals(0.5, DropOdds.stillWaiting(69, 0.01), 0.01);
		assertEquals(4.0, DropOdds.expected(400, DropOdds.chance(1.0, 0)), 1e-9);
	}

	@Test
	void ratesAndRarities() {
		assertEquals("1 in 57", DropTexts.rate(3, 171));
		assertEquals("none yet", DropTexts.rate(0, 40));
		assertEquals("4.1 %", DropTexts.percent(0.041));
		assertEquals("0.16 %", DropTexts.percent(0.0016));
		assertEquals("33 %", DropTexts.percent(0.333));
		assertEquals(4, DropTexts.rarityOf(0xFFAA00), "legendary");
		assertEquals(5, DropTexts.rarityOf(0xFF55FF), "mythic");
		assertEquals(-1, DropTexts.rarityOf(0x123456));
		// the chance by the Griffin's rarity: Chimera 2 % at legendary, 2.5 % at mythic, none below
		assertEquals(2.0, DianaDrop.CHIMERA.baseChance(4), 1e-12);
		assertEquals(2.5, DianaDrop.CHIMERA.baseChance(5), 1e-12);
		assertEquals(-1, DianaDrop.CHIMERA.baseChance(3), 1e-12);
		assertTrue(DianaDrop.CHIMERA.chanceByRarity());
		assertNull(DropTexts.chanceNow(DianaDrop.GRIFFIN_FEATHER, 5, 300), "an unconfirmed chance is never shown");
		assertNull(DropTexts.chanceNow(DianaDrop.CHIMERA, 5, -1), "without a Magic Find no chance now");
	}

	@Test
	void anUnknownGriffinGivesTheRangeOverItsRarities() {
		// Daedalus Stick: 0.3 / 0.35 / 0.4 % at epic, legendary, mythic; with no Magic Find
		DropOdds.Chance[] range = DropTexts.chanceRange(DianaDrop.DAEDALUS_STICK, 0);
		assertEquals(0.003, range[0].once(), 1e-12);
		assertEquals(0.004, range[1].once(), 1e-12);
		assertEquals("0.30 – 0.40 %", DropTexts.chanceRange(range));
		assertNull(DropTexts.chanceRange(DianaDrop.GRIFFIN_FEATHER, 0), "unconfirmed: no range either");
		assertEquals("2 h ago", DropTexts.ago(2 * 3_600_000L + 5_000));
		assertEquals("14 min ago", DropTexts.ago(14 * 60_000L));
		assertEquals("just now", DropTexts.ago(5_000));
	}

	@Test
	void aStaleChanceIsFlagged() {
		DianaCounts counts = new DianaCounts();
		for (int i = 0; i < 400; i++) {
			counts.mob(DianaMob.MINOTAUR);
		}
		// 0.4 % with no Magic Find is 1.6 expected in 400: 2 sticks agree, 20 do not
		counts.drops.put(DianaDrop.DAEDALUS_STICK, 2L);
		assertTrue(DropCheck.disagreements(counts, 5, 0).isEmpty());
		counts.drops.put(DianaDrop.DAEDALUS_STICK, 20L);
		assertEquals(1, DropCheck.disagreements(counts, 5, 0).size());
		assertTrue(DropCheck.disagreements(counts, 5, -1).isEmpty(), "without a Magic Find nothing is held against it");
	}

	@Test
	void theSinceCountersAndTheDropsCountAsTheyShould() {
		DianaCounts counts = new DianaCounts();
		assertTrue(!counts.met(DianaCounts.Since.KINGS_SINCE_WOOL), "a row shows once its mob came");
		for (int i = 0; i < 5; i++) {
			counts.mob(DianaMob.MINOS_HUNTER);
		}
		counts.mob(DianaMob.KING_MINOS);
		counts.mob(DianaMob.MINOS_HUNTER);
		assertEquals(1, counts.since(DianaCounts.Since.MOBS_SINCE_KING));
		assertEquals(1, counts.since(DianaCounts.Since.KINGS_SINCE_WOOL));
		assertTrue(counts.met(DianaCounts.Since.KINGS_SINCE_WOOL));
		assertEquals(7, counts.since(DianaCounts.Since.MOBS_SINCE_INQUISITOR));
		counts.mob(DianaMob.KING_MINOS);
		assertEquals(2, counts.since(DianaCounts.Since.KINGS_SINCE_WOOL));
		// a loot share is counted apart and does not set the counter back; the player's own does
		counts.drop(DianaDrop.SHIMMERING_WOOL, true, -1);
		assertEquals(2, counts.since(DianaCounts.Since.KINGS_SINCE_WOOL));
		assertEquals(1, counts.lootShares(DianaDrop.SHIMMERING_WOOL));
		counts.drop(DianaDrop.SHIMMERING_WOOL, false, 412);
		assertEquals(0, counts.since(DianaCounts.Since.KINGS_SINCE_WOOL));
		assertEquals(1, counts.count(DianaDrop.SHIMMERING_WOOL));
		assertEquals(412, counts.bestMagicFind(DianaDrop.SHIMMERING_WOOL));
		assertEquals(2, counts.kills(DianaDrop.SHIMMERING_WOOL));
		// burrow treasure counts in burrows
		counts.burrow();
		counts.burrow();
		assertEquals(2, counts.kills(DianaDrop.GRIFFIN_FEATHER));
		assertEquals(2, counts.sinceDrop(DianaDrop.GRIFFIN_FEATHER));
		// saved and read back, and an older file's drop counters move to their drops
		DianaCounts back = DianaCounts.fromJson(counts.toJson());
		assertEquals(412, back.bestMagicFind(DianaDrop.SHIMMERING_WOOL));
		assertEquals(1, back.lootShares(DianaDrop.SHIMMERING_WOOL));
		com.google.gson.JsonObject old = new com.google.gson.JsonObject();
		com.google.gson.JsonObject since = new com.google.gson.JsonObject();
		since.addProperty("INQUISITORS_SINCE_CHIMERA", 4);
		since.addProperty("MOBS_SINCE_INQUISITOR", 87);
		old.add("since", since);
		DianaCounts before = DianaCounts.fromJson(old);
		assertEquals(4, before.since(DianaCounts.Since.INQUISITORS_SINCE_CHIMERA));
		assertEquals(87, before.since(DianaCounts.Since.MOBS_SINCE_INQUISITOR));
	}
}
