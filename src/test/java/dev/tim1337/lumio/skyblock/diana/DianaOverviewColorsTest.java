package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.data.TextContrast;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import org.junit.jupiter.api.Test;

import java.util.List;

/** The Diana overview's names (2026-12-04: gold for the rare drops, white for the rest): a drop's and a mob's color is the panels', and reads on the selected row. */
class DianaOverviewColorsTest {
	private static final int RGB = 0xFFFFFF;
	/** The same hue to the eye is up to this far apart on the color wheel, which is not even. */
	private static final double HUE_DEGREES = 14;

	@Test
	void everyDropHasTheLootPanelsColorEverywhere() {
		List<DianaLootPanel.Row> rows = DianaLootPanel.rows(new DianaCounts(), new ProfitTracker.Bucket(), SkyBlockPrices.Mode.BUY_ORDER, false);
		for (DianaDrop drop : DianaDrop.all()) {
			DianaLootPanel.Row row = rows.stream().filter(each -> each.name().equals(drop.title())).findFirst().orElse(null);
			assertNotNull(row, drop.title());
			assertEquals(row.rgb(), DianaOverviewScreen.dropColor(drop), drop.title() + ": the loot panel's");
			assertEquals(RareMobTitles.dropRgb(drop), DianaOverviewScreen.dropColor(drop) & RGB, drop.title() + ": its title's and its chat line's");
			assertEquals(DianaDrop.shownColor(drop.title(), 0), DianaOverviewScreen.dropColor(drop), drop.title() + ": wherever an item's name is shown");
		}
	}

	@Test
	void theMobADropComesFromHasThePanelsColor() {
		for (DianaDrop drop : DianaDrop.all()) {
			if (drop.source() == DianaDrop.Source.MOB) {
				assertEquals(DianaSincePanel.mobColor(drop.mob()), DianaOverviewScreen.fromColor(drop), drop.title());
			} else {
				assertEquals(0, DianaOverviewScreen.fromColor(drop), drop.title() + ": any mob or burrow stays as it is");
			}
		}
	}

	/**
	 * On the window (2026-12-04: the dark green names were hard to read there): each name has its contrast on every dark theme, in its own hue, and one that has
	 * it already stays. The panels have the same (2026-12-04); titles and chat lines keep the color as it is.
	 */
	@Test
	void aNameTooDarkForTheWindowIsLighterThereInItsOwnHue() {
		for (double behind : new double[] {0.025, 0.07, 0.085}) {
			for (DianaDrop drop : DianaDrop.all()) {
				for (int color : new int[] {DianaOverviewScreen.dropColor(drop), DianaOverviewScreen.fromColor(drop)}) {
					if (color == 0) {
						continue;
					}
					int shown = NameShades.onDark(color, behind);
					String what = drop.title() + String.format(" %06X to %06X on %.3f", color & RGB, shown & RGB, behind);
					double contrast = (TextContrast.luminance(shown) + 0.05) / (behind + 0.05);
					assertTrue(contrast >= Rarity.LEAST_CONTRAST - 0.02, what + " has " + contrast);
					boolean green = NameShades.green(color);
					assertTrue(!green || TextContrast.luminance(shown) >= NameShades.GREEN_LUMINANCE - 0.01, what + ": the greens are brighter still");
					if ((TextContrast.luminance(color) + 0.05) / (behind + 0.05) >= Rarity.LEAST_CONTRAST
						&& (!green || TextContrast.luminance(color) >= NameShades.GREEN_LUMINANCE)) {
						assertEquals(color, shown, what + ": bright enough as it is");
					}
					assertTrue(Math.abs(hue(color) - hue(shown)) <= HUE_DEGREES, what + " keeps its hue: " + hue(color) + " " + hue(shown));
				}
			}
		}
	}

	/** @return the hue in degrees, as the color wheel has it */
	private static double hue(int rgb) {
		return java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null)[0] * 360;
	}

	/** What lies under the selected row goes away from its text, so no name reads worse there than on the window. */
	@Test
	void theSelectedRowReadsAtLeastAsWell() {
		int glass = 0x2A2E3C;
		int onGlass = over(DianaOverviewScreen.selectedFill(true), glass);
		int light = 0xF5F5F7;
		int onLight = over(DianaOverviewScreen.selectedFill(false), light);
		for (DianaDrop drop : DianaDrop.all()) {
			int color = DianaOverviewScreen.dropColor(drop) & RGB;
			assertTrue(TextContrast.contrast(color, onGlass) >= TextContrast.contrast(color, glass), drop.title());
			assertTrue(TextContrast.contrast(color, onGlass) >= Rarity.LEAST_CONTRAST, drop.title() + " " + TextContrast.contrast(color, onGlass));
			assertTrue(TextContrast.contrast(0x303030, onLight) >= TextContrast.contrast(0x303030, light), "dark text on a light window");
		}
	}

	private static int over(int argb, int rgb) {
		float a = (argb >>> 24) / 255f;
		int mixed = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			mixed |= Math.round((argb >> shift & 0xFF) * a + (rgb >> shift & 0xFF) * (1 - a)) << shift;
		}
		return mixed;
	}
}
