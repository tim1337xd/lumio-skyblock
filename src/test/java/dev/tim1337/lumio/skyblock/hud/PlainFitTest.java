package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;

import org.junit.jupiter.api.Test;

/** The width of a panel by its rows: in Lumio's font as it always was, in the Minecraft font past the width set where the rows need more. */
class PlainFitTest {
	private static final int SET = 200;

	private static PlainFit of(java.util.function.Consumer<PlainFit> rows) {
		PlainFit fit = new PlainFit();
		fit.begin();
		rows.accept(fit);
		fit.end();
		return fit;
	}

	@Test
	void lumiosFontNeverGrows() {
		PlainFit wide = of(fit -> fit.row(180, 90));
		assertEquals(SET, wide.width(SET, false, false));
		assertEquals(SET, wide.width(SET, true, false));
		PlainFit narrow = of(fit -> fit.row(60, 40));
		assertEquals(SET, narrow.width(SET, false, false));
		assertEquals(60 + 16 + 40 + PanelKit.PAD, narrow.width(SET, true, false));
	}

	@Test
	void theMinecraftFontGrowsForNumbersAsFarAsNeeded() {
		PlainFit wide = of(fit -> fit.row(180, 190));
		assertEquals(180 + 12 + 190 + PanelKit.PAD, wide.width(SET, false, true));
		assertEquals(180 + 12 + 190 + PanelKit.PAD, wide.width(SET, true, true));
		// what fits keeps its width: on glass the one set, a Plain panel still hugs its rows
		PlainFit narrow = of(fit -> fit.row(60, 40));
		assertEquals(SET, narrow.width(SET, false, true));
		assertEquals(60 + 16 + 40 + PanelKit.PAD, narrow.width(SET, true, true));
	}

	@Test
	void namesGrowThePanelToItsLargestWidthOnly() {
		assertEquals(240 + 12 + 30 + PanelKit.PAD, of(fit -> fit.nameRow(240, 30)).width(SET, false, true));
		assertEquals(300, of(fit -> fit.nameRow(500, 30)).width(SET, false, true));
		// the width the player set is the least one, and the largest follows it
		assertEquals(450, of(fit -> fit.nameRow(500, 30)).width(300, false, true));
		// numbers are never cut, however long the names are
		assertEquals(400, of(fit -> {
			fit.nameRow(500, 30);
			fit.need(400);
		}).width(SET, false, true));
	}

	@Test
	void whatGivesWayDoesNotGrowThePanel() {
		assertEquals(SET, of(fit -> fit.measure(260)).width(SET, false, true));
	}

	@Test
	void aGrownWidthDoesNotWobble() {
		PlainFit.Held held = new PlainFit.Held();
		assertEquals(250, step(held, 250, 0, false));
		// a digit less, and back: it stays
		for (long now = 1000; now < 25_000; now += 1000) {
			assertEquals(250, step(held, now % 2000 == 0 ? 250 : 244, now, false));
		}
		// wider at once
		assertEquals(256, step(held, 256, 25_000, false));
		// narrower only after nothing needed it for a while, to the most needed meanwhile
		float width = 0;
		for (long now = 26_000; now <= 25_000 + PlainFit.Held.KEPT_MILLIS; now += 1000) {
			width = step(held, now % 2000 == 0 ? 240 : 234, now, false);
			assertEquals(256, width);
		}
		assertEquals(240, step(held, 234, 26_000 + PlainFit.Held.KEPT_MILLIS, false));
	}

	@Test
	void anotherFontSizeOrAPanelThatWasGoneStartsAnew() {
		PlainFit.Held held = new PlainFit.Held();
		step(held, 250, 0, false);
		assertEquals(210, step(held, 210, 16, true));
		step(held, 250, 32, false);
		assertEquals(220, step(held, 220, 40 + PlainFit.Held.GONE_MILLIS, false));
	}

	private static float step(PlainFit.Held held, float need, long now, boolean anew) {
		held.begin();
		held.need(need);
		held.end(now, anew);
		return held.width();
	}
}
