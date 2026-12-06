package dev.tim1337.lumio.skyblock.mining;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.TextContrast;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The colors of the Mineshaft info's line: each shaft in its gemstone's or ore's color, readable on the chat, and the corpse names in theirs. */
class MineshaftColorsTest {
	/** Every shaft code known (2026-11-30): the 29 of the corpse spot list and the second layouts the server also names. */
	private static final List<String> CODES = List.of("AMBE_1", "AMBE_2", "AMET_1", "AMET_2", "AQUA_1", "AQUA_2", "AQUA_C", "CITR_1", "CITR_2",
		"CITR_C", "FAIR_1", "JADE_1", "JADE_2", "JASP_1", "JASP_C", "LITT_L", "ONYX_1", "ONYX_2", "ONYX_C", "OPAL_1", "OPAL_C", "PERI_1", "PERI_2",
		"PERI_C", "RUBY_1", "RUBY_2", "RUBY_C", "SAPP_1", "SAPP_2", "TITA_1", "TOPA_1", "TOPA_2", "TUNG_1", "UMBE_1");

	@Test
	void everyShaftCodeHasAReadableColorOfItsOwn() {
		assertEquals(34, CODES.size());
		for (String id : CODES) {
			MineshaftCode code = MineshaftCode.of(List.of("01/01/26 m11A " + id));
			assertTrue(code.known(), id + " is a known kind");
			double contrast = TextContrast.onDark(code.rgb());
			assertTrue(contrast >= MineshaftCode.LEAST_CONTRAST, id + " " + Integer.toHexString(code.rgb()) + " is only " + contrast + ":1");
		}
		// every kind its own color
		Set<Integer> colors = new HashSet<>();
		MineshaftCode.KINDS.values().forEach(kind -> colors.add(kind.rgb()));
		assertEquals(MineshaftCode.KINDS.size(), colors.size());
		assertEquals(MineshaftCode.UNKNOWN_RGB, new MineshaftCode("ZZZZ", "1").rgb(), "an unknown kind keeps the old aqua");
	}

	@Test
	void darkGemstonesAreLiftedAndTheOthersStayAsTheGameHasThem() {
		for (String dark : List.of("ONYX", "CITR", "AMET")) {
			MineshaftCode.Kind kind = MineshaftCode.KINDS.get(dark);
			assertNotEquals(kind.gameRgb(), kind.rgb(), dark + " is lifted");
		}
		for (String light : List.of("SAPP", "JADE", "TOPA", "AMBE", "OPAL", "JASP")) {
			MineshaftCode.Kind kind = MineshaftCode.KINDS.get(light);
			assertEquals(kind.gameRgb(), kind.rgb(), light + " stays the game's color");
		}
		assertEquals(0xFF5555, MineshaftCode.KINDS.get("RUBY").gameRgb(), "the game's red, as Hypixel writes Ruby");
	}

	@Test
	void theCorpseNamesTakeTheirSpotsColorsReadable() {
		FrozenCorpses corpses = FrozenCorpses.of(List.of("Frozen Corpses:", " Tungsten: NOT LOOTED", " Lapis: NOT LOOTED", " Lapis: LOOTED", ""));
		Component list = MineshaftInfoFeature.corpseList(corpses);
		assertEquals(corpses.summary(), list.getString());
		assertEquals("2 Lapis, 1 Tungsten", list.getString());
		List<Component> parts = list.getSiblings();
		assertEquals("Lapis", parts.get(1).getString());
		// the blue of Lapis is lifted to read on the chat, the light Tungsten stays as its spots have it
		int lapis = TextContrast.readableOnDark(CorpseKind.LAPIS.rgb(), MineshaftCode.LEAST_CONTRAST);
		assertNotEquals(CorpseKind.LAPIS.rgb(), lapis);
		assertEquals(TextColor.fromRgb(lapis), parts.get(1).getStyle().getColor());
		assertEquals(TextColor.fromRgb(CorpseKind.TUNGSTEN.rgb()), parts.get(3).getStyle().getColor());
		assertNotEquals(TextColor.fromRgb(lapis), parts.get(0).getStyle().getColor(), "the count stays quiet");
		assertEquals("no corpses", MineshaftInfoFeature.corpseList(FrozenCorpses.of(List.of("Frozen Corpses:"))).getString());
	}
}
