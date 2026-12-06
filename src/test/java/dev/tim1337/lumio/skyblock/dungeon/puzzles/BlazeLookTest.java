package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Higher or Lower's look: the colors of the line's pieces, solid and as a gradient, the fill per step, and the sizes. */
class BlazeLookTest {
	private static final int NEXT = 0x30D158;
	private static final int AFTER = 0xFFD60A;
	private static final int THIRD = 0xFF453A;

	@Test
	void eachPieceTakesTheColorOfTheBlazeItLeadsTo() {
		assertEquals(AFTER, BlazeLook.pieceStartRgb(1, false, NEXT, AFTER, THIRD), "from the next to the one after it: yellow");
		assertEquals(THIRD, BlazeLook.pieceStartRgb(2, false, NEXT, AFTER, THIRD), "from there to the third: red");
		// solid: it ends in the same color, the blaze's own
		assertEquals(AFTER, BlazeOrder.color(1, NEXT, AFTER, THIRD));
		assertEquals(THIRD, BlazeOrder.color(2, NEXT, AFTER, THIRD));
	}

	@Test
	void aGradientGoesFromTheBlazeItStartsAtToTheOneItLeadsTo() {
		assertEquals(NEXT, BlazeLook.pieceStartRgb(1, true, NEXT, AFTER, THIRD), "starts green at the next blaze");
		assertEquals(AFTER, BlazeOrder.color(1, NEXT, AFTER, THIRD), "ends yellow at the one after it");
		assertEquals(AFTER, BlazeLook.pieceStartRgb(2, true, NEXT, AFTER, THIRD), "starts yellow");
		assertEquals(THIRD, BlazeOrder.color(2, NEXT, AFTER, THIRD), "ends red at the third");
	}

	@Test
	void theColorsFollowTheSettings() {
		assertEquals(0x0000FF, BlazeLook.pieceStartRgb(2, false, 0xFF0000, 0x00FF00, 0x0000FF));
		assertEquals(0x00FF00, BlazeLook.pieceStartRgb(2, true, 0xFF0000, 0x00FF00, 0x0000FF));
	}

	@Test
	void noPieceLeadsToTheNextBlazeOrPastTheThird() {
		assertEquals(-1, BlazeLook.pieceStartRgb(0, false, NEXT, AFTER, THIRD));
		assertEquals(-1, BlazeLook.pieceStartRgb(0, true, NEXT, AFTER, THIRD));
		assertEquals(-1, BlazeLook.pieceStartRgb(3, false, NEXT, AFTER, THIRD));
		assertEquals(-1, BlazeLook.pieceStartRgb(-1, true, NEXT, AFTER, THIRD));
	}

	@Test
	void theNextBlazeIsFilledMost() {
		assertEquals(0.25f, BlazeLook.fillOpacity(0));
		assertEquals(0.15f, BlazeLook.fillOpacity(1));
		assertEquals(0.10f, BlazeLook.fillOpacity(2));
		assertTrue(BlazeLook.fillOpacity(0) > BlazeLook.fillOpacity(1) && BlazeLook.fillOpacity(1) > BlazeLook.fillOpacity(2));
		assertTrue(BlazeLook.fillOpacity(0) <= 0.3f, "faint: the blaze stays seen through it");
		assertEquals(0f, BlazeLook.fillOpacity(-1), "not marked");
		assertEquals(0f, BlazeLook.fillOpacity(3));
	}

	@Test
	void theLineIsThinnerThanTheOutlineAndSeeThrough() {
		assertTrue(BlazeLook.LINE_PIXELS < BlazeLook.OUTLINE_PIXELS);
		assertTrue(BlazeLook.LINE_OPACITY < 1f && BlazeLook.LINE_OPACITY >= 0.5f);
		assertFalse(BlazeLook.gradientLine(), "solid pieces by default");
	}

	@Test
	void sizesFollowTheScreensHeight() {
		assertEquals(4f, BlazeLook.screenPixels(4f, 1080));
		assertEquals(8f, BlazeLook.screenPixels(4f, 2160));
		assertEquals(4f, BlazeLook.screenPixels(4f, 0), "no window yet");
	}
}
