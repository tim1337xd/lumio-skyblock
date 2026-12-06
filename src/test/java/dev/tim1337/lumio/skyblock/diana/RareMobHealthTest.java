package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A rare mob's health is read from its name tag as the game writes it, and the stats line counts the mobs since the last one. */
class RareMobHealthTest {
	@Test
	void theShareComesFromTheTag() {
		assertEquals(1d, RareMobHealth.share("[Lv290]  Empyrean Minos Inquisitor 80M/80M❤"), 1e-9);
		assertEquals(0.355, RareMobHealth.share("§8[§7Lv290§8] §2Minos Inquisitor §a28.4M§f/§a80M§c❤"), 1e-9);
		assertEquals(0.5, RareMobHealth.share("Sphinx 1.5B/3B❤"), 1e-9);
		assertEquals(0.25, RareMobHealth.share("King Minos 250k/1,000k❤"), 1e-9);
		assertEquals(0.1, RareMobHealth.share("Manticore 100/1,000❤"), 1e-9);
	}

	@Test
	void aTagWithoutBothNumbersHasNoShare() {
		assertEquals(-1d, RareMobHealth.share("Minos Inquisitor 28.4M❤"));
		assertEquals(-1d, RareMobHealth.share("Minos Inquisitor"));
		assertEquals(-1d, RareMobHealth.share(null));
		assertEquals(-1d, RareMobHealth.share("Minos Inquisitor 10M/0❤"));
	}

	@Test
	void theStatsLineNamesTheMobsSinceTheLast() {
		assertEquals("Minos Inquisitor after 107 mobs", DianaRareDropsFeature.statsLine("Minos Inquisitor", 107));
		assertEquals("Sphinx after 1 mob", DianaRareDropsFeature.statsLine("Sphinx", 1));
		assertEquals("King Minos after 0 mobs", DianaRareDropsFeature.statsLine("King Minos", 0));
	}
}
