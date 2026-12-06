package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.TooltipLine;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;

import org.junit.jupiter.api.Test;

import java.util.List;

/** What a recipe's ingredients cost in the item window: per ingredient, and the sum of what is missing beside Quick craft. */
class RecipeCostTest {
	/** 64 of it cost 13.3M. */
	private static final double EACH = 207_812.5;
	private static final double EPSILON = 1e-6;

	@Test
	void enoughCostsTheWholeAmountAndNothingIsMissing() {
		RecipeCost.Part part = new RecipeCost.Part("Enchanted Diamond", 64, 100, EACH);
		assertTrue(part.enough());
		assertFalse(part.partly());
		assertEquals(0, part.missing());
		assertEquals(13_300_000d, part.neededCost(), EPSILON);
		assertEquals(0d, part.missingCost(), EPSILON);
		RecipeCost.Total total = RecipeCost.total(List.of(part));
		assertEquals(0, total.shortOf());
		assertEquals(0d, total.cost(), EPSILON);
		assertEquals("", RecipeCost.costText(total), "nothing missing, nothing beside Quick craft");
	}

	@Test
	void partlyCostsOnlyWhatIsMissing() {
		RecipeCost.Part part = new RecipeCost.Part("Enchanted Diamond", 64, 24, EACH);
		assertFalse(part.enough());
		assertTrue(part.partly());
		assertEquals(40, part.missing());
		assertEquals(8_312_500d, part.missingCost(), EPSILON);
		RecipeCost.Total total = RecipeCost.total(List.of(part, new RecipeCost.Part("Stick", 2, 5, 3d)));
		assertEquals(1, total.shortOf(), "an ingredient the player has enough of is not missing");
		assertEquals("8.31M", RecipeCost.costText(total));
	}

	@Test
	void noneMissesTheWholeAmount() {
		RecipeCost.Part part = new RecipeCost.Part("Enchanted Diamond", 64, 0, EACH);
		assertFalse(part.partly(), "none at all is not \"partly\"");
		assertEquals(64, part.missing());
		assertEquals(part.neededCost(), part.missingCost(), EPSILON);
		RecipeCost.Total total = RecipeCost.total(List.of(part, new RecipeCost.Part("Enchanted Gold", 32, 0, 253_125d)));
		assertEquals(2, total.shortOf());
		assertEquals(21_400_000d, total.cost(), EPSILON);
		assertEquals("21.4M", RecipeCost.costText(total));
	}

	@Test
	void anIngredientWithoutAPriceIsLeftOutAndNamed() {
		RecipeCost.Part unpriced = new RecipeCost.Part("Wither Catalyst", 4, 1, 0d);
		assertFalse(unpriced.priced());
		assertFalse(new RecipeCost.Part("Wither Catalyst", 4, 1, Double.NaN).priced());
		RecipeCost.Total total = RecipeCost.total(List.of(new RecipeCost.Part("Enchanted Diamond", 64, 0, EACH), unpriced,
			new RecipeCost.Part("Rare Thing", 1, 1, 0d)));
		assertEquals(2, total.shortOf());
		assertTrue(total.someUnknown());
		assertEquals(List.of("Wither Catalyst"), total.unpriced(), "only missing ingredients matter");
		assertEquals("13.3M" + RecipeCost.MORE, RecipeCost.costText(total));
		assertEquals("No price for Wither Catalyst", ItemWindowActions.noPrice(total));
		// none of what is missing has a price: no number at all, the tooltip still names them
		RecipeCost.Total nothingKnown = RecipeCost.total(List.of(unpriced));
		assertEquals("", RecipeCost.costText(nothingKnown));
		assertTrue(nothingKnown.someUnknown());
	}

	@Test
	void theTooltipLinesSayNeededThenMissingOrEnough() {
		List<TooltipLine> partly = ItemSearchHover.recipeLines(new RecipeCost.Part("Enchanted Diamond", 64, 24, EACH));
		assertEquals(2, partly.size());
		assertEquals(ItemSearchHover.NEEDED + "64", partly.get(0).text());
		assertEquals("13.3M", partly.get(0).value());
		assertEquals(ItemSearchHover.MISSING + "40", partly.get(1).text());
		assertEquals("8.31M", partly.get(1).value());

		List<TooltipLine> enough = ItemSearchHover.recipeLines(new RecipeCost.Part("Enchanted Diamond", 64, 64, EACH));
		assertEquals(2, enough.size());
		assertEquals(ItemSearchHover.ENOUGH, enough.get(1).value());
		assertEquals(SystemColors.GREEN_RGB, enough.get(1).valueRgb());

		List<TooltipLine> none = ItemSearchHover.recipeLines(new RecipeCost.Part("Enchanted Diamond", 64, 0, EACH));
		assertEquals(1, none.size(), "with none, missing is the whole amount, which Needed says already");

		List<TooltipLine> unpriced = ItemSearchHover.recipeLines(new RecipeCost.Part("Wither Catalyst", 4, 1, 0d));
		assertEquals(TooltipLine.MISSING, unpriced.get(0).value());
		assertEquals(TooltipLine.MISSING, unpriced.get(1).value());
	}
}
