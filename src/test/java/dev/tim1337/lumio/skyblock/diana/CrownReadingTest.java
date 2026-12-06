package dev.tim1337.lumio.skyblock.diana;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The crown's item data. FULL_CROWN is a full crown of the player's own wardrobe (saved by the wardrobe overlay, the lore as plain text, the
 * resource pack's icons left out): what Hypixel sends today. FILLING_CROWN is a crown on its way, worded as the wiki gives the ability below the
 * billion; no recording of one exists yet.
 */
class CrownReadingTest {
	private static final List<String> FULL_CROWN = List.of("Ability: Overindulgence", " Mythological mobs deal 1.5x", "damage.", "",
		"You gain 2x Coins from Griffin", "Burrows and  Mythological mobs.", "", "Grants +1 Magic Find against ", "Mythological mobs and deal +0.015x",
		"Damage for each digit of Coins", "consumed.", "", "Coins Consumed: 1,000,000,000", "  +1.15x Damage", "  +10 Magic Find ", "",
		"Renowned Bonus");
	private static final List<String> FILLING_CROWN = List.of("Ability: Overindulgence", "You gain 5x Coins from Griffin", "Burrows and Mythological",
		"mobs, but they are consumed by this", "helmet.", "", "Coins Consumed: 620,000,000", "  +1.135x Damage", "  +9 Magic Find");

	@Test
	void theAmountComesFromTheCustomDataFirst() {
		CrownReading reading = CrownReading.of("CROWN_OF_AVARICE", "7c6f4159", 1_000_000_000L, FULL_CROWN);
		assertEquals(1_000_000_000L, reading.coins());
		assertEquals("7c6f4159", reading.uuid());
	}

	@Test
	void withoutCustomDataTheLoreLineGivesTheAmount() {
		assertEquals(1_000_000_000L, CrownReading.of("CROWN_OF_AVARICE", "", -1L, FULL_CROWN).coins());
		CrownReading filling = CrownReading.of("CROWN_OF_AVARICE_CELEBRATION", "a", -1L, FILLING_CROWN);
		assertEquals(620_000_000L, filling.coins());
	}

	@Test
	void aFreshCrownHasConsumedNothing() {
		CrownReading fresh = CrownReading.of("CROWN_OF_AVARICE", "b", -1L, List.of("Ability: Overindulgence"));
		assertEquals(0L, fresh.coins());
	}

	@Test
	void otherItemsAndTheSkinsAreNoCrown() {
		assertNull(CrownReading.of("CROWN_OF_AVARICE_ROYAL", "", 5L, FULL_CROWN));
		assertNull(CrownReading.of("NECRON_HELMET", "", -1L, FULL_CROWN));
		assertNull(CrownReading.of(null, "", -1L, FULL_CROWN));
	}

	@Test
	void anAbsurdAmountInTheLoreIsNotRead() {
		assertEquals(0L, CrownReading.consumed(List.of("Coins Consumed: 99,999,999,999,999,999")));
	}

	@Test
	void theCounterCountsOnlyGainsOfTheSameCrown() {
		CrownCounter counter = new CrownCounter();
		assertEquals(0L, counter.read(new CrownReading("a", 100L)));
		assertEquals(50L, counter.read(new CrownReading("a", 150L)));
		assertEquals(0L, counter.read(new CrownReading("a", 150L)));
		// another crown, and one that went down: only a new starting point
		assertEquals(0L, counter.read(new CrownReading("b", 9_000L)));
		assertEquals(0L, counter.read(new CrownReading("b", 10L)));
		assertEquals(5L, counter.read(new CrownReading("b", 15L)));
		// taking the crown off counts nothing and keeps the last reading
		assertEquals(0L, counter.read(null));
		assertEquals(15L, counter.latest().coins());
	}
}
