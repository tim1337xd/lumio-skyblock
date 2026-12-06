package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The leap overlay's cards: full size at GUI scale 2 and 3 of a 1080p window, shrunk on smaller screens, and a click area with the gaps. */
class LeapLayoutTest {
	/** A 1080p window at GUI scale 2, 3 and 4, in GUI pixels. */
	private static final int[][] SCREENS = {{960, 540}, {640, 360}, {480, 270}};

	@Test
	void cardsAreOneAndAHalfTimesTheFirstOnes() {
		assertEquals(225, LeapLayout.CARD_WIDTH);
		assertEquals(111, LeapLayout.CARD_HEIGHT);
	}

	@Test
	void fullSizeAtGuiScaleTwoAndNearlyAtThree() {
		LeapLayout two = new LeapLayout();
		two.fit(SCREENS[0][0], SCREENS[0][1]);
		assertEquals(1f, two.scale(), "full size at GUI scale 2");
		assertFits(two, SCREENS[0][0], SCREENS[0][1]);
		// at GUI scale 3 the info bar, the title, four cards, the option row and the hotbar all fit only a little smaller
		LeapLayout three = new LeapLayout();
		three.fit(SCREENS[1][0], SCREENS[1][1]);
		assertTrue(three.scale() > 0.9f, "nearly full size at GUI scale 3: " + three.scale());
		assertFits(three, SCREENS[1][0], SCREENS[1][1]);
	}

	@Test
	void shrinksWhereItDoesNotFit() {
		LeapLayout layout = new LeapLayout();
		layout.fit(SCREENS[2][0], SCREENS[2][1]);
		assertTrue(layout.scale() < 1f);
		assertFits(layout, SCREENS[2][0], SCREENS[2][1]);
	}

	@Test
	void theGapsBelongToTheNearestCard() {
		LeapLayout layout = new LeapLayout();
		layout.fit(960, 540);
		float middleX = layout.left() + layout.width() / 2f;
		float middleY = layout.top() + layout.height() / 2f;
		// in the gap between the two top cards: left of the middle line is the left card, right of it the right one
		float gapTopY = layout.cardY(0) + 10;
		assertEquals(0, layout.quadrantAt(middleX - 1, gapTopY));
		assertEquals(1, layout.quadrantAt(middleX + 1, gapTopY));
		// in the gap between the rows, and where all four gaps meet
		assertEquals(0, layout.quadrantAt(layout.cardX(0) + 10, middleY - 1));
		assertEquals(2, layout.quadrantAt(layout.cardX(0) + 10, middleY + 1));
		assertEquals(3, layout.quadrantAt(middleX + 1, middleY + 1));
		// each card's own middle is its own quadrant
		for (int quadrant = 0; quadrant < LeapOrder.QUADRANTS; quadrant++) {
			assertEquals(quadrant, layout.quadrantAt(layout.cardX(quadrant) + layout.cardWidth() / 2, layout.cardY(quadrant) + layout.cardHeight() / 2));
		}
		// outside the block of cards nothing is hit
		assertEquals(-1, layout.quadrantAt(layout.left() - 1, middleY));
		assertEquals(-1, layout.quadrantAt(middleX, layout.top() + layout.height()));
		assertEquals(-1, layout.quadrantAt(middleX, layout.top() - 1));
	}

	/** The title above, the cards and the option row below all lie inside the screen: nothing to scroll. */
	private static void assertFits(LeapLayout layout, int width, int height) {
		String at = width + "x" + height;
		assertTrue(layout.left() >= LeapLayout.MARGIN, "left edge at " + at);
		assertTrue(layout.left() + layout.width() <= width - LeapLayout.MARGIN, "right edge at " + at);
		assertTrue(layout.top() - LeapLayout.ABOVE >= LeapLayout.TOP_HUD - 0.01f, "title clear of the info bar at " + at);
		assertTrue(layout.top() + layout.height() + LeapLayout.BELOW <= height - LeapLayout.BOTTOM_HUD + 0.01f, "option row clear of the hotbar at " + at);
	}
}
