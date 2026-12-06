package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.tim1337.lumio.skyblock.hud.WardrobeCardLook.Kind;

import java.util.List;

/** The wardrobe's windows and the tones of its cards. */
class WardrobeWindowsTest {
	private static final int[][] SCREENS = {{960, 540}, {1920, 1080}, {480, 270}, {640, 360}, {427, 240}};

	@Test
	void threeWindowsAndTheHintFitOnTheUsualScreens() {
		for (int[] screen : SCREENS) {
			if (screen[1] < 270) {
				continue;
			}
			WardrobeWindows.Sizes sizes = WardrobeWindows.sizes(screen[0], screen[1], 3);
			float all = WardrobeWindows.BAR + WardrobeWindows.BAR_GAP + WardrobeWindows.height(3, sizes.windowHeight());
			assertTrue(all <= screen[1] - 2 * WardrobeWindows.EDGE + 1f, screen[0] + "x" + screen[1] + " needs " + all);
			assertTrue(sizes.windowWidth() <= screen[0] - 2 * WardrobeWindows.EDGE, "and across");
		}
	}

	@Test
	void theSmallestWindowStillHasNineCardsAcross() {
		WardrobeWindows.Sizes sizes = WardrobeWindows.sizes(427, 240, 3);
		assertTrue(sizes.windowWidth() <= 427 - 2 * WardrobeWindows.EDGE, "they fit: " + sizes.windowWidth());
		assertEquals(sizes.windowWidth(), 2 * WardrobeWindows.PAD + 9 * sizes.cardWidth() + 8 * WardrobeWindows.CARD_GAP);
		assertTrue(sizes.cardWidth() >= 30);
	}

	@Test
	void cardsGrowWithTheScreenButNotWithoutEnd() {
		assertTrue(WardrobeWindows.sizes(960, 540, 3).cardWidth() > WardrobeWindows.sizes(480, 270, 3).cardWidth());
		assertEquals(100, WardrobeWindows.sizes(3840, 2160, 3).cardWidth());
		assertEquals(Math.round(100 * 2.1f), WardrobeWindows.sizes(3840, 2160, 3).cardHeight(), "as tall as it may be, no more");
	}

	@Test
	void cardsAreTallAndThreePagesUseTheHeight() {
		for (int[] screen : SCREENS) {
			if (screen[1] < 270 || screen[0] > 1000) {
				continue;
			}
			WardrobeWindows.Sizes sizes = WardrobeWindows.sizes(screen[0], screen[1], 3);
			assertTrue(sizes.cardHeight() >= 1.6f * sizes.cardWidth(), screen[0] + "x" + screen[1] + ": tall, " + sizes);
			float all = WardrobeWindows.BAR + WardrobeWindows.BAR_GAP + WardrobeWindows.height(3, sizes.windowHeight());
			assertTrue(all >= screen[1] - 2 * WardrobeWindows.EDGE - 3, screen[0] + "x" + screen[1] + ": the height used, " + all);
		}
		WardrobeWindows.Sizes gui2 = WardrobeWindows.sizes(960, 540, 3);
		assertTrue(gui2.cardHeight() >= 135, "clearly taller than the 129 before: " + gui2);
	}

	@Test
	void thePageHeadIsOneSlimLineAndTheGapsAreSmall() {
		assertTrue(WardrobeWindows.cardsTop() <= 14, "head " + WardrobeWindows.cardsTop());
		assertTrue(WardrobeWindows.CARD_GAP <= 4);
		WardrobeWindows.Sizes sizes = WardrobeWindows.sizes(960, 540, 3);
		assertTrue(sizes.windowHeight() - sizes.cardHeight() <= 20, "the card takes the window: " + sizes);
	}

	@Test
	void theFigureStandsBetweenTheStarAndTheNumber() {
		assertTrue(WardrobeWindows.figureTop() > WardrobeWindows.STAR_INSET + WardrobeWindows.STAR_SIZE, "under the star");
		for (int[] screen : SCREENS) {
			int height = WardrobeWindows.sizes(screen[0], screen[1], 3).cardHeight();
			assertTrue(WardrobeWindows.figureBottom(height) < height - WardrobeWindows.NUMBER_ROW, "above the number");
			assertTrue(WardrobeWindows.figureBottom(height) - WardrobeWindows.figureTop() >= height * 2 / 5, screen[0] + "x" + screen[1] + ": most of the card");
		}
	}

	@Test
	void windowsAreCentered() {
		assertEquals(80, WardrobeWindows.left(960, 800));
	}

	@Test
	void everyWindowHasItsPlaceWhicheverPageIsOpen() {
		assertEquals(20f, WardrobeWindows.top(0, 100, 20f));
		assertEquals(20f + 100 + WardrobeWindows.WINDOW_GAP, WardrobeWindows.top(1, 100, 20f));
		assertEquals(20f + 2 * (100 + WardrobeWindows.WINDOW_GAP), WardrobeWindows.top(2, 100, 20f));
		assertEquals(3 * 100 + 2 * WardrobeWindows.WINDOW_GAP + WardrobeWindows.HINT_GAP + WardrobeWindows.HINT, WardrobeWindows.height(3, 100));
	}

	@Test
	void aSlotHasItsColumnOnEveryPage() {
		assertEquals(WardrobeWindows.PAD, WardrobeWindows.cardLeft(1, 50));
		assertEquals(WardrobeWindows.cardLeft(2, 50), WardrobeWindows.cardLeft(11, 50), "slot 2 and slot 11 stand one under the other");
		assertEquals(WardrobeWindows.PAD + 8 * (50 + WardrobeWindows.CARD_GAP), WardrobeWindows.cardLeft(27, 50));
	}

	@Test
	void theHeaderAndTheCardsDoNotMeet() {
		assertTrue(WardrobeWindows.cardsTop() >= WardrobeWindows.TOP + WardrobeWindows.HEADER);
	}

	@Test
	void favoritesOnlyLeavesOutEmptyWindows() {
		WardrobeBook book = new WardrobeBook();
		book.see(1, 3, List.of());
		book.toggleFavorite(2);
		book.toggleFavorite(20);
		book.favoritesOnly(true);
		assertEquals(List.of(1, 3), WardrobeWindows.windowsOf(book.shown()), "page 2 has no favorite");
		book.favoritesOnly(false);
		assertEquals(List.of(1, 2, 3), WardrobeWindows.windowsOf(book.shown()));
		assertEquals(27, book.shown().size(), "9 cards per page");
	}

	@Test
	void theCardsAreToned() {
		assertEquals(Kind.WORN, WardrobeCardLook.kind(WardrobeMenu.State.EQUIPPED, true, true));
		assertEquals(Kind.WORN, WardrobeCardLook.kind(WardrobeMenu.State.EQUIPPED, true, false), "on any page");
		assertEquals(Kind.OPEN_PAGE, WardrobeCardLook.kind(WardrobeMenu.State.READY, true, true));
		assertEquals(Kind.OTHER_PAGE, WardrobeCardLook.kind(WardrobeMenu.State.READY, true, false));
		assertEquals(Kind.OTHER_PAGE, WardrobeCardLook.kind(null, false, false), "not seen yet");
		assertEquals(Kind.EMPTY, WardrobeCardLook.kind(WardrobeMenu.State.EMPTY, false, true));
		assertEquals(Kind.EMPTY, WardrobeCardLook.kind(WardrobeMenu.State.EMPTY, false, false));
		assertEquals(Kind.LOCKED, WardrobeCardLook.kind(WardrobeMenu.State.LOCKED, false, false));

		WardrobeCardLook open = WardrobeCardLook.of(Kind.OPEN_PAGE, 0f);
		assertEquals(1f, open.saturation(), "the open page in full color");
		assertEquals(1f, open.brightness());
		WardrobeCardLook other = WardrobeCardLook.of(Kind.OTHER_PAGE, 0f);
		assertTrue(other.saturation() < 0.5f, "greyed: less color");
		assertTrue(other.brightness() < 1f && other.brightness() >= 0.6f, "a little dimmer");
		assertTrue(other.opacity() < 1f);
		WardrobeCardLook worn = WardrobeCardLook.of(Kind.WORN, 0f);
		assertEquals(1f, worn.saturation());
		assertEquals(1f, worn.brightness());
	}

	@Test
	void hoverBringsAnyCardBack() {
		for (Kind kind : Kind.values()) {
			WardrobeCardLook full = WardrobeCardLook.of(kind, 1f);
			assertEquals(1f, full.saturation(), kind.name());
			assertEquals(1f, full.brightness(), kind.name());
			assertEquals(1f, full.opacity(), kind.name());
		}
		assertEquals(0.6f, WardrobeCardLook.of(Kind.OTHER_PAGE, 0.5f).saturation(), 0.001f, "on the way");
	}

	@Test
	void theShaderGetsItsNumbersInTheColor() {
		int color = new WardrobeCardLook(0f, 0.4f, 0.55f, 0f).shaderColor();
		assertEquals(Math.round(0.55f * 255f), color >>> 24);
		assertEquals(0, color >> 16 & 0xFF);
		assertEquals(Math.round(0.4f * 255f), color >> 8 & 0xFF);
		int plain = new WardrobeCardLook(0f, 0.4f, 0.5f, 0f).plainColor();
		assertEquals(Math.round(0.2f * 255f), plain & 0xFF, "premultiplied, as the image is");
	}

	/** The "Empty" card (slot 5 of the scene) has the same rectangle as its neighbours, only moved by its column, on every screen. */
	@Test
	void theEmptyCardHasTheSameRectangleAsItsNeighbours() {
		for (int[] screen : SCREENS) {
			WardrobeWindows.Sizes sizes = WardrobeWindows.sizes(screen[0], screen[1], 3);
			WardrobeWindows.Box empty = WardrobeWindows.card(5, sizes);
			for (int neighbour : new int[] {4, 6, 14}) {
				WardrobeWindows.Box other = WardrobeWindows.card(neighbour, sizes);
				assertEquals(List.of(other.y(), other.width(), other.height()), List.of(empty.y(), empty.width(), empty.height()), screen[0] + "x" + screen[1] + ": " + neighbour);
			}
			assertEquals(WardrobeWindows.card(4, sizes).x() + sizes.cardWidth() + WardrobeWindows.CARD_GAP, empty.x(), "right after slot 4");
			assertEquals(empty.x() + sizes.cardWidth() + WardrobeWindows.CARD_GAP, WardrobeWindows.card(6, sizes).x(), "right before slot 6");
		}
	}

	/** The dashes along each edge lie between the corner pieces, with a gap at each end, the two ends alike, and never beyond the card. */
	@Test
	void theDashesCloseCleanlyAtTheCorners() {
		int corner = 10;
		for (int length = 2 * corner; length <= 260; length++) {
			int[] dashes = WardrobeWindows.dashes(length, corner);
			if (length - 2 * corner >= WardrobeWindows.DASH + 2) {
				assertTrue(dashes.length > 0, length + ": dashes where there is room");
			}
			int end = corner;
			for (int i = 0; i < dashes.length; i += 2) {
				assertTrue(dashes[i] > end, length + ": a gap before dash " + i / 2);
				end = dashes[i] + dashes[i + 1];
			}
			if (dashes.length > 0) {
				int before = dashes[0] - corner;
				int after = length - corner - end;
				assertTrue(after >= 1, length + ": a gap before the far corner");
				assertTrue(Math.abs(before - after) <= 1, length + ": both ends alike, " + before + " and " + after);
			}
		}
		WardrobeWindows.Sizes sizes = WardrobeWindows.sizes(960, 540, 3);
		int[] down = WardrobeWindows.dashes(sizes.cardHeight(), corner);
		assertTrue(down[0] >= corner && down[down.length - 2] + down[down.length - 1] <= sizes.cardHeight() - corner, "inside the card, between its corners");
	}
}
