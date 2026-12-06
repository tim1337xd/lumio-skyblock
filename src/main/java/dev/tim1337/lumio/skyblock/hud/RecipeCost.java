package dev.tim1337.lumio.skyblock.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * What the ingredients of a recipe cost at the prices already known: per ingredient the amount the recipe needs and what is still missing, and
 * for the recipe the sum of what is missing. An ingredient that has a recipe itself counts at its buy price, never at what crafting it would cost.
 * Plain numbers, so it is unit tested without the game.
 */
final class RecipeCost {
	/** What stands after a sum that leaves out an ingredient without a price. */
	static final String MORE = "+";

	private RecipeCost() {
	}

	/**
	 * One ingredient of the recipe.
	 *
	 * @param name its name, for the list of the ones without a price
	 * @param need how many the recipe needs
	 * @param have how many the player has
	 * @param each what one costs: the Bazaar's buy price or the lowest BIN, 0 (or NaN) while not known
	 */
	record Part(String name, long need, long have, double each) {
		/** @return whether the player has as many as the recipe needs */
		boolean enough() {
			return have >= need;
		}

		/** @return whether the player has some, but not enough */
		boolean partly() {
			return have > 0 && !enough();
		}

		/** @return how many the player still needs, 0 when he has enough */
		long missing() {
			return Math.max(0L, need - have);
		}

		/** @return whether its price is known */
		boolean priced() {
			return each > 0d && !Double.isInfinite(each);
		}

		/** @return what the whole amount the recipe needs costs, 0 without a price */
		double neededCost() {
			return priced() ? each * need : 0d;
		}

		/** @return what the missing amount costs, 0 without a price or when nothing is missing */
		double missingCost() {
			return priced() ? each * missing() : 0d;
		}
	}

	/**
	 * What is missing of a whole recipe.
	 *
	 * @param shortOf  how many ingredients the player has too few of
	 * @param cost     what the missing amounts of the priced ones cost together
	 * @param unpriced the names of the missing ingredients without a price, which the cost leaves out
	 */
	record Total(int shortOf, double cost, List<String> unpriced) {
		/** @return whether the cost leaves out an ingredient without a price */
		boolean someUnknown() {
			return !unpriced.isEmpty();
		}
	}

	/** @return what is missing of a recipe, over its ingredients */
	static Total total(List<Part> parts) {
		int shortOf = 0;
		double cost = 0d;
		List<String> unpriced = new ArrayList<>();
		for (Part part : parts) {
			if (part.enough()) {
				continue;
			}
			shortOf++;
			if (part.priced()) {
				cost += part.missingCost();
			} else {
				unpriced.add(part.name());
			}
		}
		return new Total(shortOf, cost, List.copyOf(unpriced));
	}

	/** @return the sum as the action bar shows it: "21.4M", "21.4M+" when an ingredient has no price, "" when nothing is missing or nothing is priced */
	static String costText(Total total) {
		if (total.cost() <= 0d) {
			return "";
		}
		return ItemDetailView.coins(total.cost()) + (total.someUnknown() ? MORE : "");
	}
}
