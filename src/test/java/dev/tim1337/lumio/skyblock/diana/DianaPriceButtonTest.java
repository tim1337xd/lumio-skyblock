package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import com.google.gson.JsonPrimitive;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * The price button in the head of Diana loot (2026-12-05, DianaHide.png): the same saved setting as the sheet's "Price type", the values and the Profit
 * at the price at once; at the NPC price an item no NPC buys counts 0 and its row shows "-". The other Diana panels show no values and have no button.
 */
class DianaPriceButtonTest {
	private static DianaLootPanel loot;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
		loot = SkyBlockFeatures.DIANA_LOOT;
	}

	@AfterEach
	void back() {
		sheet(SkyBlockPrices.Mode.BUY_ORDER.name());
		for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
			SkyBlockFeatures.DIANA_PROFIT.tracker().reset(range);
		}
	}

	/** Sets the sheet's row as the menu or a loaded config does. */
	private static void sheet(String saved) {
		Adapters.featureOf(loot).settingOf(DianaLootPanel.PRICE_KEY).load(new JsonPrimitive(saved));
	}

	private static String saved() {
		return loot.save().get(DianaLootPanel.PRICE_KEY).getAsString();
	}

	@Test
	void theButtonAndTheSheetAreOneSetting() {
		assertEquals(SkyBlockPrices.Mode.BUY_ORDER, loot.priceShown());
		loot.switchPrice(1);
		assertEquals("SELL_OFFER", saved(), "a click is the sheet's \"Sell offer\", saved with it");
		assertEquals(SkyBlockPrices.Mode.SELL_OFFER, SkyBlockFeatures.DIANA_PROFIT.priceMode(), "the values follow at once");
		loot.switchPrice(1);
		assertEquals("NPC", saved());
		loot.switchPrice(1);
		assertEquals("BUY_ORDER", saved(), "and round again");
		sheet("NPC");
		assertEquals(SkyBlockPrices.Mode.NPC, loot.priceShown(), "the sheet's choice shows on the button");
		assertEquals("NPC", HeadPrice.title(loot.priceShown()));
	}

	/** A saved value that is none of the three (an old save, an imported config) is passed over: the row keeps what it had. */
	@Test
	void anUnknownSavedPriceKeepsWhatItHad() {
		sheet("INSTA_SELL");
		assertEquals(SkyBlockPrices.Mode.BUY_ORDER, loot.priceShown());
	}

	@Test
	void onlyThePanelWithValuesHasTheButton() {
		assertEquals(null, SkyBlockFeatures.DIANA_MOBS.priceShown());
		assertEquals(null, SkyBlockFeatures.DIANA_SINCE.priceShown());
		assertEquals(null, SkyBlockFeatures.DIANA_CROWN.priceShown(), "the crown counts coins, it prices nothing");
	}

	/** @return one of the price lists, as the bazaar and the item list would fill it */
	@SuppressWarnings("unchecked")
	private static Map<String, Double> prices(String name) throws ReflectiveOperationException {
		var field = SkyBlockPrices.class.getDeclaredField(name);
		field.setAccessible(true);
		return (Map<String, Double>) field.get(null);
	}

	@Test
	void atTheNpcPriceAnItemNoNpcBuysCountsNothingAndShowsADash() throws ReflectiveOperationException {
		prices("BAZAAR_SELL").put("GRIFFIN_FEATHER", 150_000d);
		prices("BAZAAR_SELL").put("ENCHANTED_GOLD", 450d);
		prices("BAZAAR_OFFER").put("GRIFFIN_FEATHER", 170_000d);
		prices("BAZAAR_OFFER").put("ENCHANTED_GOLD", 500d);
		prices("NPC_SELL").put("ENCHANTED_GOLD", 640d);
		ProfitTracker tracker = new ProfitTracker();
		tracker.add("GRIFFIN_FEATHER", "Griffin Feather", 10);
		tracker.add("ENCHANTED_GOLD", "Enchanted Gold Ingot", 100);
		tracker.addCoins(1_000);
		ProfitTracker.Bucket bucket = tracker.bucket(ProfitTracker.Range.SESSION);
		DianaCounts counts = new DianaCounts();

		assertEquals(1_000 + 10 * 150_000 + 100 * 450, bucket.total(SkyBlockPrices.Mode.BUY_ORDER), 1e-6, "Insta sell");
		assertEquals(1_000 + 10 * 170_000 + 100 * 500, bucket.total(SkyBlockPrices.Mode.SELL_OFFER), 1e-6, "Insta buy");
		assertEquals(1_000 + 100 * 640, bucket.total(SkyBlockPrices.Mode.NPC), 1e-6, "NPC: the feather counts 0");

		List<DianaLootPanel.Row> rows = DianaLootPanel.rows(counts, bucket, SkyBlockPrices.Mode.NPC, true);
		DianaLootPanel.Row feather = row(rows, "GRIFFIN_FEATHER");
		assertEquals("-", feather.value());
		assertEquals(0, feather.worth());
		assertEquals("64k", row(rows, "ENCHANTED_GOLD").value());
		assertEquals("1.5M", row(DianaLootPanel.rows(counts, bucket, SkyBlockPrices.Mode.BUY_ORDER, true), "GRIFFIN_FEATHER").value());
		assertEquals("1.7M", row(DianaLootPanel.rows(counts, bucket, SkyBlockPrices.Mode.SELL_OFFER, true), "GRIFFIN_FEATHER").value());
		double worth = rows.stream().mapToDouble(DianaLootPanel.Row::worth).sum();
		assertEquals(bucket.total(SkyBlockPrices.Mode.NPC), worth + bucket.coins, 1e-6, "the rows and the coins are the Profit at every price");
		tracker.addTime(2 * 3_600_000L);
		assertEquals("32.5k / h", DianaLootPanel.rateText(bucket, SkyBlockPrices.Mode.NPC), "per hour at the price too");
		assertEquals("773k / h", DianaLootPanel.rateText(bucket, SkyBlockPrices.Mode.BUY_ORDER));
	}

	private static DianaLootPanel.Row row(List<DianaLootPanel.Row> rows, String key) {
		return rows.stream().filter(row -> row.key().equals(key)).findFirst().orElseThrow(() -> new AssertionError(key + " in " + rows));
	}
}
