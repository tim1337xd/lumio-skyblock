package dev.tim1337.lumio.skyblock.dungeon;

/**
 * Where the leap overlay's four cards stand on the screen, and which card a click hits. The cards are at full size wherever they fit (at GUI
 * scale 2 on a 1080p window they do, with the title above and the option row below, clear of the info bar and the hotbar; at GUI scale 3 they
 * are a little smaller, still four without scrolling); on a smaller screen they shrink together. A click
 * anywhere in the block of the four cards counts, the gaps included: the block is cut into four quarters at its middle lines.
 */
public final class LeapLayout {
	/** A card at full size, in GUI pixels: one and a half times the first cards (150 by 74). */
	public static final int CARD_WIDTH = 225;
	public static final int CARD_HEIGHT = 111;
	/** The gap between the cards, part of the click area. */
	public static final int GAP = 12;
	/** Room above the cards for the title and the hint, and below them for the option row, in GUI pixels. */
	public static final int ABOVE = 36;
	public static final int BELOW = 28;
	/** The least room kept free at the screen's edges. */
	public static final int MARGIN = 6;
	/** Room kept free at the bottom for the game's hotbar, hearts and experience bar, so the option row never lies over them. */
	public static final int BOTTOM_HUD = 42;
	/** Room kept free at the top for Lumio's info bar, so the title never lies over it. */
	public static final int TOP_HUD = 30;
	/** How far the cards sit below the middle, so the title keeps clear of the bar at the top of the screen. */
	public static final int DROP = 16;

	private float scale = 1f;
	private float left;
	private float top;
	private float cardWidth = CARD_WIDTH;
	private float cardHeight = CARD_HEIGHT;
	private float gap = GAP;

	/** Lays the cards out for a screen of this size, in GUI pixels. */
	public void fit(int screenWidth, int screenHeight) {
		float fullWidth = 2f * CARD_WIDTH + GAP;
		float fullHeight = 2f * CARD_HEIGHT + GAP;
		float byWidth = (screenWidth - 2f * MARGIN) / fullWidth;
		float byHeight = (screenHeight - TOP_HUD - BOTTOM_HUD - ABOVE - BELOW) / fullHeight;
		scale = Math.max(0.1f, Math.min(1f, Math.min(byWidth, byHeight)));
		cardWidth = CARD_WIDTH * scale;
		cardHeight = CARD_HEIGHT * scale;
		gap = GAP * scale;
		left = (screenWidth - width()) / 2f;
		float centered = (screenHeight - height()) / 2f + DROP * scale;
		float lowest = screenHeight - BOTTOM_HUD - BELOW - height();
		top = Math.max(TOP_HUD + ABOVE, Math.min(centered, lowest));
	}

	/** @return the size of everything against the full size: 1 where it fits, less on a small screen */
	public float scale() {
		return scale;
	}

	/** @return the left edge of the block of four cards */
	public float left() {
		return left;
	}

	/** @return the top edge of the block of four cards */
	public float top() {
		return top;
	}

	/** @return the width of the block of four cards, the gap included */
	public float width() {
		return 2f * cardWidth + gap;
	}

	/** @return the height of the block of four cards, the gap included */
	public float height() {
		return 2f * cardHeight + gap;
	}

	public float cardWidth() {
		return cardWidth;
	}

	public float cardHeight() {
		return cardHeight;
	}

	/** @return the left edge of a quadrant's card (0 top left, 1 top right, 2 bottom left, 3 bottom right) */
	public float cardX(int quadrant) {
		return left + quadrant % 2 * (cardWidth + gap);
	}

	/** @return the top edge of a quadrant's card */
	public float cardY(int quadrant) {
		return top + quadrant / 2 * (cardHeight + gap);
	}

	/** @return the quadrant a point is in: the block of cards cut at its middle lines, the gaps included; -1 outside it */
	public int quadrantAt(double x, double y) {
		if (x < left || x >= left + width() || y < top || y >= top + height()) {
			return -1;
		}
		int column = x < left + width() / 2f ? 0 : 1;
		int row = y < top + height() / 2f ? 0 : 1;
		return row * 2 + column;
	}
}
