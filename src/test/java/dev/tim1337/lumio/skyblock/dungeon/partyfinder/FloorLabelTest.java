package dev.tim1337.lumio.skyblock.dungeon.partyfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.TextContrast;

import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * The floor on a Party Finder head reads in white and in red, on a dark or a light head, in the Glass and the Plain look: the plate behind it
 * leaves every background between itself over black and itself over white, so those two bound every head and look.
 */
class FloorLabelTest {
	/** The feature's "can't join" red as shipped, its green and yellow, and the old yellow of the removed level number. */
	private static final int SHIPPED_RED = 0xFF453A;
	private static final int GREEN = 0x34C759;
	private static final int YELLOW = 0xFFCC00;
	/** Under the label: a white or a black head, a head's corner over the game's slot (the Plain look) or over the Glass window's tint. */
	private static final Map<String, Integer> UNDER = Map.of("white head", 0xFFFFFF, "black head", 0x000000, "Plain slot", 0x8B8B8B,
		"Glass window", 0x1C1E2A);

	private static double worst(int rgb) {
		double worst = Double.MAX_VALUE;
		for (int under : UNDER.values()) {
			worst = Math.min(worst, TextContrast.contrast(rgb, FloorLabel.plateOver(under)));
		}
		return worst;
	}

	@Test
	void bothColorsReadOnEveryBackground() {
		int red = FloorLabel.red(SHIPPED_RED) & 0xFFFFFF;
		UNDER.forEach((name, under) -> {
			int plate = FloorLabel.plateOver(under);
			assertTrue(TextContrast.contrast(FloorLabel.NORMAL & 0xFFFFFF, plate) >= FloorLabel.LEAST_CONTRAST, "white on " + name);
			assertTrue(TextContrast.contrast(red, plate) >= FloorLabel.LEAST_CONTRAST, "red on " + name + ": " + TextContrast.contrast(red, plate));
		});
		// the lightest plate is the one over white: it decides
		assertEquals(TextContrast.contrast(red, FloorLabel.plateOver(0xFFFFFF)), worst(red), 1e-9);
	}

	@Test
	void theRedReadsAsWellAsTheOtherMeaningColorsMust() {
		int red = FloorLabel.red(SHIPPED_RED) & 0xFFFFFF;
		// the shipped red alone is too dark on the plate over white, so it is lifted toward white, but stays a red
		assertTrue(TextContrast.contrast(SHIPPED_RED, FloorLabel.plateOver(0xFFFFFF)) < FloorLabel.LEAST_CONTRAST);
		assertTrue((red >> 16 & 0xFF) == 0xFF && (red >> 8 & 0xFF) < 0x90 && (red & 0xFF) < 0x90, Integer.toHexString(red) + " is still red");
		// the same bar the green and yellow of the boxes pass on the plate
		assertTrue(worst(GREEN) >= FloorLabel.LEAST_CONTRAST);
		assertTrue(worst(YELLOW) >= FloorLabel.LEAST_CONTRAST);
		assertTrue(worst(red) >= FloorLabel.LEAST_CONTRAST);
		// and red stands apart from the normal white, by lightness as well as by hue
		assertTrue(TextContrast.contrast(red, FloorLabel.NORMAL & 0xFFFFFF) >= 2.0);
		// a chosen color that already reads stays as chosen
		assertEquals(0xFF000000 | 0xFF8A80, FloorLabel.red(0xFF8A80), "a light enough red is kept");
	}
}
