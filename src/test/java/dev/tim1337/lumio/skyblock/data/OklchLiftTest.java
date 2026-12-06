package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * The rarity colors (2026-12-01: Epic read pale pink and Rare pale lavender): lifted only in their OKLCH lightness, the hue kept, just as far as
 * the contrast rule asks for, and not at all where the game's color already reads.
 */
class OklchLiftTest {
	/** How far the hue of a lifted color may turn, in degrees: rounding to 8 bits moves it a little, never toward another color name. */
	private static final double HUE_TOLERANCE = 2.5;
	/** Below this chroma a color is a grey, whose hue means nothing. */
	private static final double GREY_CHROMA = 0.02;
	/** A step of one in a channel: the lift is the least lightness that reads, so a color one step darker would not. */
	private static final double JUST_ENOUGH = 1.06;

	@Test
	void oklchRoundTripsEveryRarityColor() {
		for (Rarity rarity : Rarity.values()) {
			double[] lch = Oklch.of(rarity.gameRgb());
			assertEquals(rarity.gameRgb(), Oklch.toRgb(lch[0], lch[1], lch[2]), rarity.name());
		}
	}

	@Test
	void liftKeepsTheHueAndMeetsTheContrast() {
		int[] colors = {0xAA00AA, 0x5555FF, 0xAA0000, 0x0000AA, 0x006060, 0x555555, 0x8B4513, 0x3050C0, 0x006400};
		for (int rgb : colors) {
			int lifted = TextContrast.lighten(rgb, Rarity.LEAST_CONTRAST, TextContrast.DARK_BACKGROUND);
			String name = Integer.toHexString(rgb) + " lifted to " + Integer.toHexString(lifted);
			assertTrue(TextContrast.onDark(lifted) >= Rarity.LEAST_CONTRAST, name + ": " + TextContrast.onDark(lifted));
			// no further than asked: never far above the bar
			assertTrue(TextContrast.onDark(lifted) < Rarity.LEAST_CONTRAST * JUST_ENOUGH, name + " is lifted too far: " + TextContrast.onDark(lifted));
			double[] before = Oklch.of(rgb);
			double[] after = Oklch.of(lifted);
			assertTrue(after[0] > before[0], name + " is not lighter");
			if (before[1] > GREY_CHROMA) {
				assertTrue(hueDistance(before[2], after[2]) <= HUE_TOLERANCE, name + ": hue " + before[2] + " to " + after[2]);
			}
		}
	}

	@Test
	void colorsThatReadStayAsTheyAre() {
		for (int rgb : new int[] {0xFFFFFF, 0x55FF55, 0xFFAA00, 0xFF55FF, 0x55FFFF, 0xFF5555, 0xFFD34D}) {
			assertEquals(rgb, TextContrast.lighten(rgb, Rarity.LEAST_CONTRAST, TextContrast.DARK_BACKGROUND), Integer.toHexString(rgb));
		}
		assertEquals(Rarity.UNCOMMON.gameRgb(), Rarity.UNCOMMON.shown() & 0xFFFFFF);
		assertEquals(Rarity.LEGENDARY.gameRgb(), Rarity.LEGENDARY.shown() & 0xFFFFFF);
		assertEquals(Rarity.MYTHIC.gameRgb(), Rarity.MYTHIC.shown() & 0xFFFFFF);
		assertEquals(Rarity.COMMON.gameRgb(), Rarity.COMMON.shown() & 0xFFFFFF);
	}

	@Test
	void everyRarityButEpicKeepsItsHue() {
		for (Rarity rarity : Rarity.values()) {
			double[] game = Oklch.of(rarity.gameRgb());
			double[] shown = Oklch.of(rarity.shown() & 0xFFFFFF);
			if (rarity == Rarity.EPIC || game[1] <= GREY_CHROMA) {
				continue;
			}
			assertTrue(hueDistance(game[2], shown[2]) <= HUE_TOLERANCE, rarity + ": hue " + game[2] + " to " + shown[2]);
		}
	}

	/** The one intended exception to the kept hue (2026-12-01): Epic turns toward violet, as far as reads apart from Mythic's pink and no further. */
	@Test
	void epicTurnsTowardVioletApartFromMythic() {
		int epic = Rarity.EPIC.shown() & 0xFFFFFF;
		double[] shown = Oklch.of(epic);
		double[] game = Oklch.of(Rarity.EPIC.gameRgb());
		double[] mythic = Oklch.of(Rarity.MYTHIC.shown() & 0xFFFFFF);
		assertTrue(hueDistance(shown[2], Rarity.EPIC_HUE_DEGREES) <= HUE_TOLERANCE, "Epic's hue " + shown[2]);
		// the game gives Epic Mythic's hue; shown, they lie well apart, and Epic is still no blue (Rare)
		assertTrue(hueDistance(game[2], mythic[2]) <= HUE_TOLERANCE, "the game's Epic and Mythic share a hue");
		assertTrue(hueDistance(shown[2], mythic[2]) >= 15, "Epic beside Mythic: " + shown[2] + " and " + mythic[2]);
		double[] rare = Oklch.of(Rarity.RARE.shown() & 0xFFFFFF);
		assertTrue(hueDistance(shown[2], rare[2]) >= 30, "Epic beside Rare: " + shown[2] + " and " + rare[2]);
		// at the bar, not above it, and as strong as the game's Epic
		assertTrue(TextContrast.onDark(epic) >= Rarity.LEAST_CONTRAST && TextContrast.onDark(epic) < Rarity.LEAST_CONTRAST * JUST_ENOUGH,
			Integer.toHexString(epic) + ": " + TextContrast.onDark(epic));
		assertTrue(shown[1] >= 0.97 * game[1], "Epic's chroma " + shown[1]);
		assertEquals(Rarity.EPIC, Rarity.ofShown(0xFF000000 | epic));
	}

	@Test
	void epicStaysPurpleAndRareBlue() {
		int epic = Rarity.EPIC.shown() & 0xFFFFFF;
		int rare = Rarity.RARE.shown() & 0xFFFFFF;
		// purple: blue a little above red, both far above green; blue: blue far above red and green
		int epicRed = epic >> 16 & 0xFF;
		int epicBlue = epic & 0xFF;
		assertTrue(epicBlue >= epicRed && epicBlue - epicRed <= 80 && epicRed - (epic >> 8 & 0xFF) >= 80, Integer.toHexString(epic));
		assertTrue((rare & 0xFF) - (rare >> 16 & 0xFF) >= 120 && (rare & 0xFF) - (rare >> 8 & 0xFF) >= 100, Integer.toHexString(rare));
		// both keep almost all of their chroma
		assertTrue(Oklch.of(epic)[1] >= 0.9 * Oklch.of(Rarity.EPIC.gameRgb())[1], "Epic's chroma");
		assertTrue(Oklch.of(rare)[1] >= 0.75 * Oklch.of(Rarity.RARE.gameRgb())[1], "Rare's chroma");
	}

	@Test
	void everyShownColorReadsOnTheGlassAndOnPlain() {
		Set<Integer> shown = new HashSet<>();
		for (Rarity rarity : Rarity.values()) {
			int rgb = rarity.shown() & 0xFFFFFF;
			assertTrue(TextContrast.onDark(rgb) >= Rarity.LEAST_CONTRAST, rarity + " on the glass");
			assertTrue(TextContrast.contrast(rgb, TextContrast.PLAIN_BACKDROP) >= Rarity.LEAST_CONTRAST, rarity + " on Plain");
			assertTrue(shown.add(rgb), rarity + " shares its shown color");
			assertEquals(rarity, Rarity.ofShown(rarity.shown()));
			assertEquals(rarity, Rarity.of(0xFF000000 | rarity.gameRgb()));
		}
	}

	@Test
	void namesAndPlacesFindTheirRarity() {
		assertEquals(Rarity.SPECIAL, Rarity.ofTier("VERY SPECIAL"));
		assertEquals(Rarity.SPECIAL, Rarity.ofTier("very_special"));
		assertEquals(Rarity.LEGENDARY, Rarity.ofTier("LEGENDARY"));
		assertNull(Rarity.ofTier("SWORD"));
		assertEquals(4, Rarity.LEGENDARY.place());
		assertEquals(-1, Rarity.DIVINE.place());
		assertEquals(Rarity.MYTHIC, Rarity.ofPlace(5));
		assertNull(Rarity.ofPlace(6));
		// any other name color is lifted the same way, its opacity kept
		assertEquals(0x80000000 | Rarity.EPIC.shown() & 0xFFFFFF, Rarity.shown(0x80AA00AA));
		assertTrue(TextContrast.onDark(Rarity.shown(0xFF0000AA) & 0xFFFFFF) >= Rarity.LEAST_CONTRAST);
	}

	private static double hueDistance(double one, double other) {
		double distance = Math.abs(one - other) % 360;
		return Math.min(distance, 360 - distance);
	}
}
