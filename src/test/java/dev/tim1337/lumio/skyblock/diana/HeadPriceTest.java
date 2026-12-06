package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import org.junit.jupiter.api.Test;

/** The price button's words and order (2026-12-05, DianaHide.png): Insta sell, Insta buy, NPC, and round again; a right click goes back. */
class HeadPriceTest {
	private static final SkyBlockPrices.Mode SELL = SkyBlockPrices.Mode.BUY_ORDER;
	private static final SkyBlockPrices.Mode BUY = SkyBlockPrices.Mode.SELL_OFFER;
	private static final SkyBlockPrices.Mode NPC = SkyBlockPrices.Mode.NPC;

	@Test
	void aClickGoesInstaSellInstaBuyNpcAndRoundAgain() {
		assertEquals(BUY, HeadPrice.next(SELL, 1));
		assertEquals(NPC, HeadPrice.next(BUY, 1));
		assertEquals(SELL, HeadPrice.next(NPC, 1));
		assertEquals(NPC, HeadPrice.next(SELL, -1), "a right click goes back");
		assertEquals(SELL, HeadPrice.next(BUY, -1));
	}

	@Test
	void eachPriceTypeOfTheSheetHasOneWord() {
		assertEquals("Insta sell", HeadPrice.title(SELL), "\"Buy order\": what the best buy order pays");
		assertEquals("Insta buy", HeadPrice.title(BUY), "\"Sell offer\": the lowest sell offer");
		assertEquals("NPC", HeadPrice.title(NPC));
		assertEquals("Sell", HeadPrice.shortTitle(SELL));
		assertEquals("Buy", HeadPrice.shortTitle(BUY));
		assertEquals("NPC", HeadPrice.shortTitle(NPC));
	}

	@Test
	void aRowWithoutAnNpcPriceShowsADash() {
		assertEquals("-", HeadPrice.value(NPC, 0, 520), "nothing of it an NPC buys");
		assertEquals("0", HeadPrice.value(NPC, 0, 0), "a row of nothing yet keeps its 0");
		assertEquals("0", HeadPrice.value(SELL, 0, 520), "only at the NPC price");
		assertEquals("4,160", HeadPrice.value(NPC, 4160, 520));
	}
}
