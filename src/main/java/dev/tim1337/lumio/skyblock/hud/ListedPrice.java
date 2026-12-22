package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.skyblock.data.ItemRepo;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

/**
 * The one price a hover of the item search shows: the Bazaar's, else the lowest BIN. A book is priced by its enchantment, and one without any
 * price says so.
 *
 * @param label what the price is, or "" with no text
 * @param text  the price as shown, "" for none
 */
record ListedPrice(String label, String text) {
	private static final ListedPrice NONE = new ListedPrice("", "");

	/** @param listId the item list's id, "ULTIMATE_WISE;5" */
	static ListedPrice of(String listId) {
		String priced = SkyBlockPrices.priceIdOfListed(listId);
		boolean book = ItemRepo.productOfBook(listId) != null && SkyBlockPrices.onBazaar(priced);
		double buy = SkyBlockPrices.bazaarBuy(priced);
		double value = buy > 0 ? buy : book ? SkyBlockPrices.bazaarSell(priced) : SkyBlockPrices.lowestBin(priced);
		if (value > 0) {
			return new ListedPrice(buy > 0 ? "Bazaar" : book ? "Bazaar sell" : "Lowest BIN", ItemDetailView.coins(value));
		}
		return bookWithoutPrice(listId, value) ? new ListedPrice("Price", SkyBlockPrices.NO_PRICE) : NONE;
	}

	/** @return whether an item of the list is a book no market has a price of */
	static boolean bookWithoutPrice(String listId, double worth) {
		return SkyBlockPrices.bookWithoutPrice(ItemRepo.productOfBook(listId), worth);
	}
}
