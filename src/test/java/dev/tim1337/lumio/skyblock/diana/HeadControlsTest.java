package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;

import org.junit.jupiter.api.Test;

/**
 * The buttons in a Diana panel's head (2026-12-04, DianaHide.png; the price in place of the hidden rows since 2026-12-05): shortened one after the other,
 * never wider than the room beside the title, and never over it in either font, at every panel size and GUI scale.
 */
class HeadControlsTest {
	private static final HeadControls.Widths THREE = new HeadControls.Widths(50f, 32f, 44f, 26f, 30f, 78f);
	private static final HeadControls.Widths NO_PRICE = new HeadControls.Widths(50f, 32f, 0f, 0f, 30f, 78f);
	/** The head's texts, the title of the widest Diana panel with a price, and the questions of Reset. */
	private static final String TITLE = "Diana loot";
	private static final String[][] RANGES = {{"This event", "Event"}, {"Session", "Session"}, {"All time", "All time"}};
	private static final String[][] PRICES = {{"Insta sell", "Sell"}, {"Insta buy", "Buy"}, {"NPC", "NPC"}};
	/** The Minecraft font's advance of the letters these texts use, in its pixels; Lumio's font is narrower and wider at places, see {@link #FONTS}. */
	private static final String NARROW = "il!.,'";
	private static final float MC_LETTER = 6f;
	private static final float MC_NARROW = 2f;
	private static final float MC_SPACE = 4f;
	/** How a font's widths relate to the Minecraft font's: Lumio's font about 0.8 to 1.1 of it, and the Minecraft font itself. */
	private static final float[] FONTS = {0.8f, 0.9f, 1f, 1.1f};
	private static final float[] SIZES = {0.6f, 0.8f, 1f, 1.2f, 1.4f};
	private static final int[] GUI_SCALES = {2, 3, 4};
	private static final float BUTTON_PAD = 4f;
	private static final float TITLE_SCALE = 1.1f;

	@Test
	void thePriceShortensFirstThenTheRange() {
		float full = 50f + 44f + 30f + 2 * HeadControls.GAP;
		assertEquals(full, THREE.of(HeadControls.FULL));
		assertEquals(HeadControls.FULL, HeadControls.of(full, THREE));
		assertEquals(HeadControls.SHORT_PRICE, HeadControls.of(full - 1f, THREE));
		assertEquals(HeadControls.SHORT_BOTH, HeadControls.of(THREE.of(HeadControls.SHORT_PRICE) - 1f, THREE));
		assertEquals(HeadControls.NOTHING, HeadControls.of(THREE.of(HeadControls.SHORT_BOTH) - 1f, THREE));
	}

	@Test
	void withoutAPriceThereAreTwo() {
		assertEquals(50f + 30f + HeadControls.GAP, NO_PRICE.of(HeadControls.FULL));
		assertEquals(HeadControls.FULL, HeadControls.of(50f + 30f + HeadControls.GAP, NO_PRICE));
		HeadControls.Placed placed = HeadControls.place(0f, 200f, 4f, NO_PRICE);
		assertEquals(-1f, placed.price(), "no price button");
		assertEquals(200f - 30f, placed.reset());
		assertEquals(200f - 30f - HeadControls.GAP - 50f, placed.range());
	}

	@Test
	void whatShowsFitsAndThePanelMakesRoomForTheLeast() {
		for (HeadControls.Widths widths : new HeadControls.Widths[] {THREE, NO_PRICE}) {
			for (float room = 0f; room < 200f; room += 0.5f) {
				assertTrue(widths.of(HeadControls.of(room, widths)) <= room + HeadControls.ROUNDING, "at " + room);
			}
			assertTrue(HeadControls.of(widths.least(), widths) != HeadControls.NOTHING);
			assertTrue(widths.least() >= widths.asking(), "the question has room too");
		}
	}

	/**
	 * A panel keeps the width it has while playing when a screen opens (2026-12-06): where the shortest buttons have no room beside the whole title, they
	 * still stand whole and in order at the head's right, and the title gives way to them.
	 */
	@Test
	void whereTheyHaveNoRoomTheTitleGivesWay() {
		float titleEnd = 80f;
		for (float right = 20f; right < titleEnd + PanelKit.HEADER_GAP + THREE.least(); right += 0.5f) {
			HeadControls.Placed placed = HeadControls.place(titleEnd, right, PanelKit.HEADER_GAP, THREE);
			assertEquals(HeadControls.SHORT_BOTH, placed.form(), "at " + right);
			assertEquals(right - THREE.of(HeadControls.SHORT_BOTH), placed.left(), 1e-4f, "at the head's right, at " + right);
			assertEquals(right - THREE.reset(), placed.reset(), 1e-4f);
			assertTrue(placed.range() + THREE.rangeIn(HeadControls.SHORT_BOTH) <= placed.price() - HeadControls.GAP + HeadControls.ROUNDING);
			assertTrue(placed.left() < titleEnd + PanelKit.HEADER_GAP, "the title gives way, at " + right);
		}
	}

	/**
	 * The room (2026-12-05): in either font, at panel sizes 0.6 to 1.4 and GUI scales 2 to 4, for every range and price, on a panel as narrow as its head
	 * allows and wider: the buttons stand side by side in order, inside the head's right edge, and never reach into the title or its gap.
	 */
	@Test
	void theButtonsNeverReachIntoTheTitle() {
		for (float font : FONTS) {
			for (float size : SIZES) {
				for (int gui : GUI_SCALES) {
					float pixel = 1f / (size * gui);
					float titleEnd = PanelKit.PAD + PanelKit.TILE + PanelKit.GAP + snap(width(TITLE, font) * TITLE_SCALE, pixel);
					for (String[] range : RANGES) {
						for (String[] price : PRICES) {
							String where = font + " font, size " + size + ", GUI " + gui + ", " + range[0] + ", " + price[0];
							HeadControls.Widths widths = new HeadControls.Widths(button(range[0], font, pixel), button(range[1], font, pixel), button(price[0], font, pixel),
								button(price[1], font, pixel), button("Reset", font, pixel), button("Clear " + range[0].toLowerCase() + "?", font, pixel));
							float least = titleEnd + PanelKit.HEADER_GAP + widths.least() + PanelKit.PAD;
							for (float width = (float) Math.ceil(least); width < least + 120f; width += 1f) {
								HeadControls.Placed placed = HeadControls.place(titleEnd, width - PanelKit.PAD, PanelKit.HEADER_GAP, widths);
								HeadControls form = placed.form();
								assertTrue(form != HeadControls.NOTHING, where + ": the buttons show at " + width);
								assertTrue(placed.left() >= titleEnd + PanelKit.HEADER_GAP - 2 * HeadControls.ROUNDING, where + ": over the title at " + width);
								assertTrue(placed.range() + widths.rangeIn(form) <= placed.price() - HeadControls.GAP + 2 * HeadControls.ROUNDING, where + ": range and price");
								assertTrue(placed.price() + widths.priceIn(form) <= placed.reset() - HeadControls.GAP + 2 * HeadControls.ROUNDING, where + ": price and Reset");
								assertTrue(placed.reset() + widths.reset() <= width - PanelKit.PAD + 2 * HeadControls.ROUNDING, where + ": inside the head");
								assertTrue(widths.asking() <= width - PanelKit.PAD - titleEnd - PanelKit.HEADER_GAP + 2 * HeadControls.ROUNDING, where + ": the question has room");
							}
						}
					}
				}
			}
		}
	}

	/** A text's width in the panel's pixels: the Minecraft font's advances, times the font's factor, at the small scale. */
	private static float width(String text, float font) {
		float sum = 0f;
		for (char letter : text.toCharArray()) {
			sum += letter == ' ' ? MC_SPACE : NARROW.indexOf(letter) >= 0 ? MC_NARROW : MC_LETTER;
		}
		return sum * font * PanelKit.SMALL;
	}

	/** A button's width as the panel measures it: its text in whole pixels, with its sides, on the screen's pixel grid. */
	private static float button(String text, float font, float pixel) {
		return snap((float) Math.ceil(width(text, font)) + 2 * BUTTON_PAD, pixel);
	}

	private static float snap(float width, float pixel) {
		return (float) Math.ceil(width / pixel) * pixel;
	}
}
