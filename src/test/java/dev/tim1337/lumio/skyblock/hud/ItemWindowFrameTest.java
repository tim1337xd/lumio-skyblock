package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.experimental.hud.GridSnap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** The item window's kept place and size (once for the window, kept across restarts), its pulled corner, its snapping and its scrolling lists. */
class ItemWindowFrameTest {
	private static final int W = 960;
	private static final int H = 540;
	private static final int[] GUI = {392, 187, 176, 166};
	private static final int LEAST_HEIGHT = ItemDetailView.leastHeight();

	/** A snapper with no grid at all, so only the window's own targets (the screen's edges, the item list) snap. */
	private static final class NoGrid implements GridSnap {
		private int x;
		private int y;

		@Override
		public void begin(int screenWidth, int screenHeight) {
		}

		@Override
		public boolean move(int x, int y, int width, int height, boolean free) {
			this.x = x;
			this.y = y;
			return false;
		}

		@Override
		public int x() {
			return x;
		}

		@Override
		public int y() {
			return y;
		}

		@Override
		public int edge(int axis, int edge, boolean free) {
			return edge;
		}

		@Override
		public boolean onGrid(int axis) {
			return false;
		}

		@Override
		public boolean onCenter(int axis) {
			return false;
		}

		@Override
		public int heldAt(int axis) {
			return 0;
		}

		@Override
		public int step() {
			return 8;
		}
	}

	@Test
	void nothingIsKeptUntilThePlayerMovesOrPullsIt() {
		ItemWindowFrame frame = new ItemWindowFrame();
		assertFalse(frame.saved());
		assertNull(frame.box(W, H, GUI, LEAST_HEIGHT), "it opens beside what was clicked");
		assertNull(frame.toJson(), "nothing is written");
	}

	@Test
	void thePlaceAndSizeComeBackExactlyAfterARestart() {
		ItemWindowFrame frame = new ItemWindowFrame();
		int[] box = {612, 40, 300, 380};
		frame.put(box, W, H, GUI);
		assertArrayEquals(box, frame.box(W, H, GUI, LEAST_HEIGHT), "the same box whatever item opens in it");
		JsonObject written = JsonParser.parseString(frame.toJson().toString()).getAsJsonObject();
		ItemWindowFrame restarted = new ItemWindowFrame();
		restarted.load(written);
		assertTrue(restarted.saved());
		assertArrayEquals(box, restarted.box(W, H, GUI, LEAST_HEIGHT), "read back from the settings file");
	}

	@Test
	void aWindowBesideTheInventoryStaysBesideItOnAnotherScreen() {
		ItemWindowFrame frame = new ItemWindowFrame();
		frame.put(new int[]{GUI[0] + GUI[2] + 6, 120, 240, 300}, W, H, GUI);
		int[] wider = {552, 187, 176, 166};
		int[] box = frame.box(1280, 540, wider, LEAST_HEIGHT);
		assertEquals(wider[0] + wider[2] + 6, box[0], "kept the same gap to the inventory");
		assertEquals(240, box[2]);
		assertEquals(300, box[3]);
	}

	@Test
	void onASmallerScreenItStaysOnTheScreenAndNeverUnderItsLeastSize() {
		ItemWindowFrame frame = new ItemWindowFrame();
		frame.put(new int[]{700, 200, 250, 330}, W, H, GUI);
		int[] box = frame.box(640, 360, new int[]{232, 97, 176, 166}, LEAST_HEIGHT);
		int margin = ItemPanelLayout.MARGIN;
		assertTrue(box[0] >= margin && box[0] + box[2] <= 640 - margin, "inside the screen across");
		assertTrue(box[1] >= margin && box[1] + box[3] <= 360 - margin, "inside the screen down");
		int[] tiny = ItemWindowFrame.fitted(new int[]{10, 10, 20, 20}, W, H, ItemWindowFrame.LEAST_WIDTH, LEAST_HEIGHT);
		assertEquals(ItemWindowFrame.LEAST_WIDTH, tiny[2]);
		assertEquals(LEAST_HEIGHT, tiny[3]);
	}

	@Test
	void aDoubleClickForgetsItAndABrokenEntryKeepsNothing() {
		ItemWindowFrame frame = new ItemWindowFrame();
		frame.put(new int[]{100, 100, 240, 260}, W, H, GUI);
		frame.clear();
		assertFalse(frame.saved());
		frame.load(JsonParser.parseString("{\"xa\":0,\"x\":10,\"ya\":0,\"y\":10,\"w\":-5,\"h\":260}"));
		assertFalse(frame.saved(), "a negative width is broken");
		frame.load(JsonParser.parseString("[1,2]"));
		assertFalse(frame.saved());
		frame.load(null);
		assertFalse(frame.saved());
	}

	@Test
	void theLeastHeightHoldsTwoRowsOfTheList() {
		assertTrue(LEAST_HEIGHT >= ItemWindowBodies.RECIPE_LEAST + ItemWindowActions.HEIGHT, "grid, where it is made, two rows and the buttons");
		assertTrue(ItemListLayout.DETAIL_HEIGHT >= LEAST_HEIGHT, "the usual size is no smaller than the least");
	}

	@Test
	void theCornerPullsFromTheTopLeftThatStays() {
		int[] start = {200, 60, 236, 250};
		assertArrayEquals(new int[]{200, 60, 336, 330}, ItemWindowFrame.pulled(start, 100, 80, ItemWindowFrame.LEAST_WIDTH, LEAST_HEIGHT, W, H));
		int[] small = ItemWindowFrame.pulled(start, -500, -500, ItemWindowFrame.LEAST_WIDTH, LEAST_HEIGHT, W, H);
		assertEquals(ItemWindowFrame.LEAST_WIDTH, small[2], "never under its least width");
		assertEquals(LEAST_HEIGHT, small[3], "never under its least height");
		int[] large = ItemWindowFrame.pulled(start, 5000, 5000, ItemWindowFrame.LEAST_WIDTH, LEAST_HEIGHT, W, H);
		assertEquals(W - ItemPanelLayout.MARGIN, large[0] + large[2], "never off the screen");
		assertEquals(H - ItemPanelLayout.MARGIN, large[1] + large[3]);
	}

	@Test
	void itSnapsBesideTheItemListAndToTheScreensEdges() {
		int[] list = {700, 40, 220, 400};
		int[] box = {700 - ItemPanelLayout.GAP - 236 - 4, 200, 236, 250};
		PanelSnap.Result beside = ItemWindowSnap.move(new NoGrid(), box, false, W, H, list);
		assertEquals(700 - ItemPanelLayout.GAP - 236, beside.box()[0], "right beside the list");
		assertEquals(ItemWindowSnap.ON_LIST, beside.guides().getFirst().label());
		PanelSnap.Result edge = ItemWindowSnap.move(new NoGrid(), new int[]{10, 290, 236, 250}, false, W, H, list);
		assertEquals(ItemPanelLayout.MARGIN, edge.box()[0], "to the left edge");
		assertEquals(H - ItemPanelLayout.MARGIN - 250, edge.box()[1], "and the bottom edge");
		PanelSnap.Result free = ItemWindowSnap.move(new NoGrid(), new int[]{10, 290, 236, 250}, true, W, H, list);
		assertArrayEquals(new int[]{10, 290, 236, 250}, free.box(), "Shift places it freely");
		PanelSnap.Result nothing = ItemWindowSnap.move(new NoGrid(), new int[]{300, 150, 236, 250}, false, W, H, null);
		assertArrayEquals(new int[]{300, 150, 236, 250}, nothing.box(), "nothing within reach: it stays");
	}

	@Test
	void aListScrollsWithinItsContentAndFadesWhereItIsCut() {
		ItemWindowScroll scroll = new ItemWindowScroll();
		assertEquals(0, scroll.lay(10, 100, 200, 54, 9 * ItemWindowBodies.ROW));
		assertTrue(scroll.scrolls());
		assertFalse(scroll.scroll(5, 120, -1), "the wheel beside the list does nothing");
		assertTrue(scroll.scroll(50, 120, -1));
		assertEquals(ItemWindowScroll.STEP, scroll.offset());
		assertTrue(scroll.scroll(50, 120, -100));
		assertEquals(9 * ItemWindowBodies.ROW - 54, scroll.offset(), "never past the end");
		scroll.lay(10, 100, 200, 400, 9 * ItemWindowBodies.ROW);
		assertEquals(0, scroll.offset(), "a window pulled large enough shows them all");
		assertFalse(scroll.scrolls());
		assertEquals(1f, ItemWindowScroll.alpha(110, 128, 100, 154));
		assertEquals(0f, ItemWindowScroll.alpha(160, 178, 100, 154));
		float cut = ItemWindowScroll.alpha(145, 163, 100, 154);
		assertTrue(cut > 0f && cut < 1f, "a row the room cuts fades");
	}
}
