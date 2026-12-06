package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

/**
 * The price button in the head of a Diana panel that shows values (2026-12-05, DianaHide.png): its words for the price types of the sheet's "Price type",
 * and the order a click goes through them. "Buy order" values an item at what the best buy order pays, which is the bazaar's instant sell price ("Insta
 * sell"); "Sell offer" at the lowest sell offer, which is its instant buy price ("Insta buy"); "NPC" at what an NPC pays. Plain logic, unit tested.
 */
final class HeadPrice {
	/** The order of a left click, and round again: Insta sell, Insta buy, NPC. */
	private static final SkyBlockPrices.Mode[] ORDER = {SkyBlockPrices.Mode.BUY_ORDER, SkyBlockPrices.Mode.SELL_OFFER, SkyBlockPrices.Mode.NPC};
	private static final String INSTA_SELL = "Insta sell";
	private static final String INSTA_BUY = "Insta buy";
	private static final String NPC = "NPC";
	/** The short words where the head has no room for the full ones. */
	private static final String SELL = "Sell";
	private static final String BUY = "Buy";
	/** What a row shows for its value where nothing in it has a price of the type: an item without an NPC price. */
	static final String NO_PRICE = "-";

	private HeadPrice() {
	}

	/** @return the price type after this one; @param step 1 for a left click, -1 for a right click, which goes back */
	static SkyBlockPrices.Mode next(SkyBlockPrices.Mode now, int step) {
		int at = 0;
		for (int i = 0; i < ORDER.length; i++) {
			if (ORDER[i] == now) {
				at = i;
			}
		}
		return ORDER[Math.floorMod(at + step, ORDER.length)];
	}

	/** @return the button's text: "Insta sell", "Insta buy", "NPC" */
	static String title(SkyBlockPrices.Mode mode) {
		return switch (mode) {
			case BUY_ORDER -> INSTA_SELL;
			case SELL_OFFER -> INSTA_BUY;
			case NPC -> NPC;
		};
	}

	/** @return the button's text where the head is narrow: "Sell", "Buy", "NPC" */
	static String shortTitle(SkyBlockPrices.Mode mode) {
		return switch (mode) {
			case BUY_ORDER -> SELL;
			case SELL_OFFER -> BUY;
			case NPC -> NPC;
		};
	}

	/**
	 * @param worth what the row's items are worth at the price type
	 * @param count how many the row holds
	 * @return a row's value: "-" at the NPC price where it holds something none of which an NPC buys (it counts 0 in every total), else the coins
	 */
	static String value(SkyBlockPrices.Mode mode, double worth, long count) {
		return mode == SkyBlockPrices.Mode.NPC && count > 0 && worth <= 0 ? NO_PRICE : ProfitTracker.coins(worth);
	}
}
