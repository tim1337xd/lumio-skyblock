package dev.tim1337.lumio.skyblock.hud;

/**
 * The wardrobe's measures: a bar above one window per page, all of one size, stacked, and a hint row under the last. Every slot has its card at
 * the same place on every page: its column. Plain numbers, so it is unit tested.
 */
public final class WardrobeWindows {
	public static final int EDGE = 4;
	public static final int BAR = 22;
	public static final int BAR_GAP = 6;
	public static final int WINDOW_GAP = 4;
	public static final int PAD = 5;
	/** A page's head is one slim line: the dot, "Page 1" and its count, in small text. */
	public static final int TOP = 3;
	public static final int HEADER = 7;
	public static final int HEADER_GAP = 3;
	public static final int BOTTOM = 5;
	public static final int CARD_GAP = 4;
	public static final int CARDS = WardrobeMenu.SETS;
	/** The hint row under the last window, and the room above it. */
	public static final int HINT = 14;
	public static final int HINT_GAP = 4;
	/** The star in a card's top right corner (the worn set's chip in the top left is as high), and the room between it and the figure. */
	public static final int STAR_SIZE = 9;
	public static final int STAR_INSET = 4;
	private static final int FIGURE_GAP = 1;
	/** The number at the bottom of a card: from its top to the card's bottom. */
	public static final int NUMBER_ROW = 10;
	private static final int CARD_LEAST_WIDTH = 30;
	private static final int CARD_MOST_WIDTH = 100;
	/** Cards are tall, as the mockup's: their height to their width, the least of it where the screen is low and the most where it is narrow. */
	private static final float CARD_RATIO = 1.8f;
	private static final float CARD_LOWEST = 1.35f;
	private static final float CARD_TALLEST = 2.1f;
	/** Windows that fit without scrolling where there is room. */
	private static final int WINDOWS_IN_VIEW = 3;
	/** An empty slot's dashed outline: a dash and the least gap beside it, along a card's straight edges. */
	public static final int DASH = 3;
	public static final int DASH_GAP = 2;
	private static final int LEAST_GAP = 1;

	private WardrobeWindows() {
	}

	/** A card's size and the size of every window. */
	public record Sizes(int cardWidth, int cardHeight, int windowWidth, int windowHeight) {
	}

	/** A card's rectangle in its window. */
	public record Box(int x, int y, int width, int height) {
	}

	/** @return the sizes for a screen: nine tall cards across, as high as the screen lets the windows in view be, as wide as that height and the width let them */
	public static Sizes sizes(int screenWidth, int screenHeight, int windows) {
		int byWidth = (screenWidth - 2 * EDGE - 2 * PAD - (CARDS - 1) * CARD_GAP) / CARDS;
		int inView = Math.clamp(windows, 1, WINDOWS_IN_VIEW);
		float room = screenHeight - 2 * EDGE - BAR - BAR_GAP - HINT_GAP - HINT - (inView - 1) * WINDOW_GAP;
		float byHeight = room / inView - chrome();
		int cardWidth = Math.clamp(Math.min(byWidth, Math.round(byHeight / CARD_RATIO)), CARD_LEAST_WIDTH, CARD_MOST_WIDTH);
		int height = Math.clamp((int) byHeight, Math.round(cardWidth * CARD_LOWEST), Math.round(cardWidth * CARD_TALLEST));
		return new Sizes(cardWidth, height, 2 * PAD + CARDS * cardWidth + (CARDS - 1) * CARD_GAP, chrome() + height);
	}

	private static int chrome() {
		return TOP + HEADER + HEADER_GAP + BOTTOM;
	}

	/** @return where the row of cards starts in a window */
	public static int cardsTop() {
		return TOP + HEADER + HEADER_GAP;
	}

	/** @return where a card's figure may start, from the card's top: under the star and the worn set's chip */
	public static int figureTop() {
		return STAR_INSET + STAR_SIZE + FIGURE_GAP;
	}

	/** @return where a card's figure ends, from the card's top: above its number */
	public static int figureBottom(int cardHeight) {
		return cardHeight - NUMBER_ROW - FIGURE_GAP;
	}

	/** @return how far a slot's card starts in its window: by its column, the same on every page, whatever is shown beside it */
	public static int cardLeft(int number, int cardWidth) {
		return PAD + (number - 1) % CARDS * (cardWidth + CARD_GAP);
	}

	/** @return a slot's card in its window: the same rectangle for every kind of card (a set, the worn one, an empty or a locked slot), by its column */
	public static Box card(int number, Sizes sizes) {
		return new Box(cardLeft(number, sizes.cardWidth()), cardsTop(), sizes.cardWidth(), sizes.cardHeight());
	}

	/**
	 * The dashes of an empty card's outline along one straight edge, between the corner pieces at its two ends: a gap after each corner piece, the gaps
	 * spread evenly so both ends look alike, and nothing beyond the corners.
	 *
	 * @param length the edge's length, corners included
	 * @param corner how far each corner piece reaches along the edge
	 * @return each dash as its start (from the edge's start) and its length
	 */
	public static int[] dashes(int length, int corner) {
		int room = length - 2 * corner;
		int count = Math.max(0, Math.round((room - DASH_GAP) / (float) (DASH + DASH_GAP)));
		while (count > 0 && count * DASH + (count + 1) * LEAST_GAP > room) {
			count--;
		}
		float gap = (room - count * DASH) / (float) (count + 1);
		int[] out = new int[2 * count];
		for (int i = 0; i < count; i++) {
			out[2 * i] = corner + Math.round(gap * (i + 1) + DASH * i);
			out[2 * i + 1] = DASH;
		}
		return out;
	}

	/** @return how high the windows and the hint row under them are together */
	public static int height(int count, int windowHeight) {
		return count <= 0 ? 0 : count * windowHeight + (count - 1) * WINDOW_GAP + HINT_GAP + HINT;
	}

	/** @return where a window starts, below the ones before it */
	public static float top(int window, int windowHeight, float start) {
		return start + window * (windowHeight + WINDOW_GAP);
	}

	/** @return where the windows start across: centered */
	public static int left(int screenWidth, int windowWidth) {
		return (screenWidth - windowWidth) / 2;
	}

	/** @return the pages that have a window: those with a card to show, in order */
	public static java.util.List<Integer> windowsOf(java.util.List<Integer> cards) {
		java.util.List<Integer> pages = new java.util.ArrayList<>();
		for (int number : cards) {
			int page = WardrobeBook.pageOf(number);
			if (pages.isEmpty() || pages.getLast() != page) {
				pages.add(page);
			}
		}
		return pages;
	}

	/** @return where the whole of it starts: centered by its height, which no page change alters */
	public static float start(int screenHeight, float height) {
		return Math.max(EDGE, (screenHeight - BAR - BAR_GAP - height) / 2f);
	}
}
