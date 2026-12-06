package dev.tim1337.lumio.skyblock.tooltip;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;

import org.junit.jupiter.api.Test;

/** Prices are asked for ahead only for the player's own inventory; another player's items (a trade, the auction house) only when hovered. */
class PriceAheadTest {
	@Test
	void onlyThePlayersOwnInventoryIsAskedForAhead() {
		assertTrue(ItemTooltipLinesFeature.askAhead(Inventory.class));
		assertFalse(ItemTooltipLinesFeature.askAhead(SimpleContainer.class), "a chest, a trade or the auction house: only on hover");
		assertFalse(ItemTooltipLinesFeature.askAhead(null));
	}
}
