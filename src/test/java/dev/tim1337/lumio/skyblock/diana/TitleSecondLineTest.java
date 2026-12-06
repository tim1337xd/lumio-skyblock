package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The titles' second line (2026-12-01, DianaTitles.png): a spawn "after 107 mobs", a drop "after 3 Inquisitors · 312 % MF", a shared mob its sender,
 * the back-to-back word in gold in that line and never beside the name, each "Shows" part switchable; and the former switches carried over.
 */
class TitleSecondLineTest {
	private static final TitleSecondLine.Shows ALL = TitleSecondLine.Shows.ALL;

	private static String plain(List<TitleSecondLine.Part> parts) {
		return TitleSecondLine.plain(parts);
	}

	@Test
	void aSpawnSaysAfterHowManyMobs() {
		assertEquals("after 107 mobs", plain(TitleSecondLine.spawn(107, 1, ALL)));
		assertEquals("after 1 mob", plain(TitleSecondLine.spawn(1, 1, ALL)));
		assertEquals("after 1,204 mobs", plain(TitleSecondLine.spawn(1_204, 1, ALL)));
		// a rare mob without a Since counter says nothing of it
		assertEquals("", plain(TitleSecondLine.spawn(-1, 0, ALL)));
	}

	@Test
	void backToBackStandsInTheSecondLineInGold() {
		List<TitleSecondLine.Part> parts = TitleSecondLine.spawn(0, 2, ALL);
		assertEquals("after 0 mobs · b2b", plain(parts));
		assertFalse(parts.get(0).gold());
		assertTrue(parts.get(1).gold(), "the streak's word is gold");
		assertEquals("after 0 mobs · b2b2b", plain(TitleSecondLine.spawn(0, 3, ALL)));
		// from four on the count
		assertEquals("after 0 mobs · b2b ×4", plain(TitleSecondLine.spawn(0, 4, ALL)));
	}

	@Test
	void aDropSaysAfterHowManyOfItsMobThenTheMagicFind() {
		assertEquals("after 3 Inquisitors · 312 % MF", plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, 3, 1, 312, 0, ALL)));
		assertEquals("after 1 Inquisitor · b2b · 312 % MF", plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, 1, 2, 312, 0, ALL)));
		assertEquals("after 41 Sphinxes", plain(TitleSecondLine.drop(DianaDrop.BRAIN_FOOD, false, 41, 1, -1, 0, ALL)));
		assertEquals("after 7 Kings", plain(TitleSecondLine.drop(DianaDrop.SHIMMERING_WOOL, false, 7, 1, -1, 0, ALL)));
		assertEquals("after 12 Minotaurs", plain(TitleSecondLine.drop(DianaDrop.DAEDALUS_STICK, false, 12, 1, -1, 0, ALL)));
		assertEquals("after 340 mobs", plain(TitleSecondLine.drop(DianaDrop.MYTHOLOGICAL_DYE, false, 340, 1, -1, 0, ALL)));
		assertEquals("after 25 burrows", plain(TitleSecondLine.drop(DianaDrop.BRAIDED_GRIFFIN_FEATHER, false, 25, 1, -1, 0, ALL)));
		// the value last, when known
		assertTrue(plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, 3, 1, 312, 1_200_000, ALL)).startsWith("after 3 Inquisitors · 312 % MF · +"));
	}

	@Test
	void aLootShareSaysSoWithItsOwnStreak() {
		List<TitleSecondLine.Part> parts = TitleSecondLine.drop(DianaDrop.CHIMERA, true, 1, 2, -1, 0, ALL);
		assertEquals("loot share · after 1 Inquisitor · LS b2b", plain(parts));
		assertTrue(parts.get(2).gold());
		assertEquals("loot share", plain(TitleSecondLine.drop(DianaDrop.MINOS_RELIC, true, -1, 0, -1, 0, ALL)));
	}

	@Test
	void aSharedMobHasItsSender() {
		assertEquals("Friend · 84 m", plain(TitleSecondLine.shared("Friend", 83.6)));
		assertEquals("Friend", plain(TitleSecondLine.shared("Friend", -1)));
	}

	@Test
	void eachShowsSwitchTakesItsPartOutButTheStreakStays() {
		TitleSecondLine.Shows noSince = new TitleSecondLine.Shows(false, true, true);
		TitleSecondLine.Shows noMagicFind = new TitleSecondLine.Shows(true, false, true);
		TitleSecondLine.Shows noValue = new TitleSecondLine.Shows(true, true, false);
		TitleSecondLine.Shows none = new TitleSecondLine.Shows(false, false, false);
		assertEquals("b2b", plain(TitleSecondLine.spawn(0, 2, noSince)));
		assertEquals("after 1 Inquisitor · b2b", plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, 1, 2, 312, 0, noMagicFind)));
		assertEquals("after 1 Inquisitor · b2b · 312 % MF", plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, 1, 2, 312, 5_000_000, noValue)));
		// back to back has no switch of its own (2026-12-02): with everything else off it still stands there
		assertEquals("b2b", plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, 1, 2, 312, 5_000_000, none)));
		assertEquals("loot share · LS b2b ×4", plain(TitleSecondLine.drop(DianaDrop.CHIMERA, true, 1, 4, -1, 0, none)));
		assertEquals("", plain(TitleSecondLine.spawn(0, 1, none)));
	}

	@Test
	void theCountersGiveTheNumbersAtThatMoment() {
		DianaStats stats = new DianaStats();
		long now = 1_000_000L;
		stats.mob(DianaMob.MINOS_INQUISITOR, now);
		for (int i = 0; i < 107; i++) {
			stats.mob(DianaMob.MINOS_HUNTER, now);
		}
		// read before the Inquisitor sets its counter back, as the dig line does
		assertEquals(107, mobsSince(stats, DianaMob.MINOS_INQUISITOR));
		stats.mob(DianaMob.MINOS_INQUISITOR, now);
		long since = mobsSince(stats, DianaMob.MINOS_INQUISITOR);
		assertEquals(0, since);
		stats.mob(DianaMob.MINOS_INQUISITOR, now);
		assertEquals("after 0 mobs · b2b", plain(TitleSecondLine.spawn(since, stats.streak(DianaMob.MINOS_INQUISITOR), ALL)));
		assertEquals(-1, mobsSince(stats, DianaMob.MINOS_HUNTER), "a mob without a Since counter");
		stats.mob(DianaMob.MINOS_HUNTER, now);
		stats.drop(DianaDrop.CHIMERA, false, 312, now);
		assertEquals(3, stats.lastDropSince(), "the three Inquisitors up to the one that dropped it");
		stats.mob(DianaMob.MINOS_INQUISITOR, now);
		stats.drop(DianaDrop.CHIMERA, false, 312, now);
		assertEquals("after 1 Inquisitor · b2b · 312 % MF",
			plain(TitleSecondLine.drop(DianaDrop.CHIMERA, false, stats.lastDropSince(), stats.streak(DianaDrop.CHIMERA, false), 312, 0, ALL)));
	}

	private static long mobsSince(DianaStats stats, DianaMob mob) {
		return stats.counts(DianaStats.Scope.LIFETIME).mobsSince(mob);
	}

	@Test
	void theFormerSwitchesCarryOver() {
		// a new file: nothing to carry
		DianaSettingsMove.TitleCarry fresh = DianaSettingsMove.titleCarry(new JsonObject());
		assertNull(fresh.backToBackChat());
		assertFalse(fresh.noMobTitles());
		// "Back to back" off kept its chat line away (the message stays off); "Title for yours" off took every rare mob's title away
		DianaSettingsMove.TitleCarry off = DianaSettingsMove.titleCarry(JsonParser.parseString(
			"{\"own_title\": false, \"back_to_back\": false, \"shared_title\": true}").getAsJsonObject());
		assertEquals(Boolean.FALSE, off.backToBackChat());
		assertTrue(off.noMobTitles());
		DianaSettingsMove.TitleCarry on = DianaSettingsMove.titleCarry(JsonParser.parseString(
			"{\"own_title\": true, \"back_to_back\": true}").getAsJsonObject());
		assertEquals(Boolean.TRUE, on.backToBackChat());
		assertFalse(on.noMobTitles());
		// once saved in the new form, the old keys no longer count
		DianaSettingsMove.TitleCarry saved = DianaSettingsMove.titleCarry(JsonParser.parseString(
			"{\"own_title\": false, \"back_to_back\": false, \"b2b_chat\": true, \"title_mobs\": {}}").getAsJsonObject());
		assertNull(saved.backToBackChat());
		assertFalse(saved.noMobTitles());
		// a broken value is left alone
		assertNull(DianaSettingsMove.titleCarry(JsonParser.parseString("{\"back_to_back\": \"yes\"}").getAsJsonObject()).backToBackChat());
	}
}
