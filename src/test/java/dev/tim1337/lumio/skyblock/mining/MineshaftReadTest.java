package dev.tim1337.lumio.skyblock.mining;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** The shaft's code from the sidebar and its corpses from the player list, as the server writes them (lines of 2026-11-29, plain). */
class MineshaftReadTest {
	@Test
	void theShaftsCodeIsTheDateLinesLastWord() {
		MineshaftCode code = MineshaftCode.of(List.of("Winter 14th", "01/01/26 m11A TOPA_1", "Glacite Mineshafts"));
		assertEquals("TOPA_1", code.id());
		assertEquals("Topaz Mineshaft", code.displayName());
		assertEquals("Topaz Mineshaft II", MineshaftCode.of(List.of("01/01/26 m11A TOPA_2")).displayName());
		assertEquals("Crystal Peridot Mineshaft", MineshaftCode.of(List.of("01/01/26 mini8CQ PERI_C")).displayName());
		assertEquals("Vanguard Mineshaft", MineshaftCode.of(List.of("01/01/26 m11A FAIR_1")).displayName());
		assertTrue(MineshaftCode.of(List.of("01/01/26 m11A FAIR_1")).vanguard());
		assertEquals("Littlefoot's Den", MineshaftCode.of(List.of("01/01/26 m11A LITT_L")).displayName());
		// right after entering the line has no code yet
		assertNull(MineshaftCode.of(List.of("01/01/26 m11A", "Glacite Mineshafts")));
	}

	@Test
	void theWidgetNamesEachCorpseAndWhetherItIsLooted() {
		FrozenCorpses corpses = FrozenCorpses.of(List.of("Area: Mineshaft", " Server: mini11A", "", "Frozen Corpses:", " Tungsten: NOT LOOTED",
			" Lapis: NOT LOOTED", " Lapis: LOOTED", " Umber: NOT LOOTED", "", "Pity:", " Scrap: 0"));
		assertTrue(corpses.shown());
		assertEquals(4, corpses.corpses().size());
		assertEquals(3, corpses.notLooted());
		assertEquals(1, corpses.looted(CorpseKind.LAPIS));
		assertEquals("2 Lapis, 1 Tungsten, 1 Umber", corpses.summary());
	}

	@Test
	void aMissingWidgetIsNotShown() {
		FrozenCorpses corpses = FrozenCorpses.of(List.of("Area: Mineshaft", " Server: mini11A", " Scrap: 0"));
		assertFalse(corpses.shown());
		assertEquals("no corpses", corpses.summary());
	}
}
