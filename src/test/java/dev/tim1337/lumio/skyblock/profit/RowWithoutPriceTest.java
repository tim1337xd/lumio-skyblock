package dev.tim1337.lumio.skyblock.profit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/** A book no market has a price of says "no price" in both looks of a profit panel, the list of top drops and the breakdown beside the ring; one nobody has an order for is a 0. */
class RowWithoutPriceTest {
	private static final String NOBODY_SELLS = "ENCHANTMENT_AQUA_AFFINITY_1";
	private static final String NO_ORDERS = "ENCHANTMENT_INFINITE_QUIVER_6";

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	@BeforeEach
	void prices() throws ReflectiveOperationException {
		forget();
		list("BAZAAR_SELL").put("ENCHANTMENT_ULTIMATE_WISE_5", 5_100_000d);
		list("BAZAAR_OFFER").put(NO_ORDERS, 48_000d);
		list("LOWEST").put("HYPERION", 1e9);
	}

	@AfterEach
	void forget() throws ReflectiveOperationException {
		for (String name : List.of("BAZAAR_SELL", "BAZAAR_OFFER", "BAZAAR_WEEK", "LOWEST")) {
			list(name).clear();
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> list(String name) throws ReflectiveOperationException {
		var field = SkyBlockPrices.class.getDeclaredField(name);
		field.setAccessible(true);
		return (Map<String, Object>) field.get(null);
	}

	@Test
	void aRowWithoutAPriceSaysSo() {
		ProfitHudFeature panel = SkyBlockFeatures.MINING_PROFIT;
		ProfitFigures figures = new ProfitFigures(panel, new ProfitSample(panel.activity()));
		ProfitTracker.Entry nobody = new ProfitTracker.Entry(NOBODY_SELLS, "Aqua Affinity I");
		nobody.count = 1;
		ProfitTracker.Entry noOrders = new ProfitTracker.Entry(NO_ORDERS, "Infinite Quiver VI");
		noOrders.count = 1;
		assertEquals(SkyBlockPrices.Mode.BUY_ORDER, panel.mode());
		figures.list(List.of(nobody, noOrders));

		assertTrue(Double.isNaN(figures.shownValue(0)), "no market has a price of it");
		assertEquals(0d, figures.shownValue(1), "on sale, but nobody has an order");
		assertEquals(SkyBlockPrices.NO_PRICE, new DropTexts().worth(figures.shownValue(0)));
		assertEquals("0", new DropTexts().worth(figures.shownValue(1)));
	}
}
