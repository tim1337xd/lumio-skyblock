package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.data.TextContrast;

import org.junit.jupiter.api.Test;

/**
 * Every rarity color reads on the dark panel (2026-11-28: the dark purple did not), by the rarity colors' rule, and is the one list's shown color
 * (2026-12-01: no longer paled toward white).
 */
class DianaRarityTest {
	@Test
	void everyRarityColorIsLightEnough() {
		int[] colors = {DianaRarity.COMMON, DianaRarity.UNCOMMON, DianaRarity.RARE, DianaRarity.EPIC, DianaRarity.LEGENDARY, DianaRarity.MYTHIC,
			DianaRarity.RED, 0x00AA00, 0x0000AA, 0x5555FF};
		for (int rgb : colors) {
			int soft = DianaRarity.soft(rgb) & 0xFFFFFF;
			double contrast = TextContrast.onDark(soft);
			assertTrue(contrast >= Rarity.LEAST_CONTRAST, Integer.toHexString(rgb) + " shown as " + Integer.toHexString(soft) + ": " + contrast);
		}
	}

	@Test
	void namesTakeTheListsColors() {
		assertEquals(Rarity.EPIC.shown(), DianaRarity.soft(Rarity.EPIC.gameRgb()));
		assertEquals(Rarity.RARE.shown(), DianaRarity.soft(Rarity.RARE.gameRgb()));
		assertEquals(Rarity.SPECIAL.shown(), DianaRarity.mob(DianaMob.KING_MINOS));
		assertEquals(Rarity.EPIC.shown(), DianaRarity.mob(DianaMob.MINOS_CHAMPION));
	}

	/** 2026-12-01: an Epic name read close to a Mythic one beside it; Epic is shown more violet (less red, as much blue), Mythic as the game's. */
	@Test
	void epicReadsApartFromMythic() {
		int epic = DianaRarity.soft(DianaRarity.EPIC) & 0xFFFFFF;
		int mythic = DianaRarity.soft(DianaRarity.MYTHIC) & 0xFFFFFF;
		assertEquals(DianaRarity.MYTHIC, mythic);
		assertTrue((mythic >> 16 & 0xFF) - (epic >> 16 & 0xFF) >= 50, Integer.toHexString(epic) + " beside " + Integer.toHexString(mythic));
		assertTrue((epic & 0xFF) >= (epic >> 16 & 0xFF), Integer.toHexString(epic) + " leans violet");
	}
}
