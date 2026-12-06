package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * Every row of the Diana loot panel has a color of its own (2026-12-04: "Looting VII" and "Cretan Bull Shard" were white, as the item data has no
 * Looting VII and lists the shards under their attributes), without the item data, and the same one in the panel, the titles and the chat lines.
 */
class DianaDropColorsTest {
	private static final int WHITE = Rarity.COMMON.shown();
	/** The shards of Diana's mobs there are, by the item data's list of shards (2026-12-04). */
	private static final List<DianaMob> WITH_SHARD = List.of(DianaMob.KING_MINOS, DianaMob.SPHINX, DianaMob.MINOTAUR, DianaMob.MINOS_HUNTER,
		DianaMob.CRETAN_BULL, DianaMob.HARPY);
	private static final Map<String, String> TREASURE = Map.of("ANCIENT_CLAW", "Ancient Claw", "ENCHANTED_ANCIENT_CLAW", "Enchanted Ancient Claw",
		"ENCHANTED_GOLD", "Enchanted Gold Ingot", "ENCHANTED_IRON", "Enchanted Iron Ingot");

	@Test
	void noRowFallsBackToWhite() {
		for (DianaDrop drop : DianaDrop.all()) {
			assertTrue(drop.rgb() >= 0, drop + " has a color in drops.json");
		}
		assertEquals(DianaLootPanel.TREASURE, TREASURE.keySet());
		ProfitTracker tracker = new ProfitTracker();
		TREASURE.forEach((id, name) -> {
			assertTrue(DianaDrop.otherRgb(id) >= 0, id + " has a color in drops.json");
			tracker.add(id, name, 3);
		});
		for (DianaMob mob : WITH_SHARD) {
			assertTrue(DianaDrop.otherRgb("SHARD_" + mob.name()) >= 0, "the shard of " + mob + " has a color in drops.json");
		}
		// every mob, so one whose shard comes later is not white either
		for (DianaMob mob : DianaMob.all()) {
			tracker.add("SHARD_" + mob.name(), mob.title() + " Shard", 2);
		}
		List<DianaLootPanel.Row> rows = DianaLootPanel.rows(new DianaStats().counts(DianaStats.Scope.SESSION), tracker.bucket(ProfitTracker.Range.SESSION),
			SkyBlockPrices.Mode.BUY_ORDER, false);
		// the loot-shared Chimeras have a row of their own
		assertEquals(DianaDrop.all().length + 1 + TREASURE.size() + DianaMob.all().length, rows.size(), rows.toString());
		for (DianaLootPanel.Row row : rows) {
			assertNotEquals(WHITE, row.rgb(), row.name() + " is white");
		}
	}

	@Test
	void theBooksAreLightPurpleInThePanelTheTitleAndTheChat() {
		int book = DianaRarity.soft(DianaRarity.MYTHIC);
		for (DianaDrop drop : List.of(DianaDrop.CHIMERA, DianaDrop.LOOTING_VII)) {
			assertEquals(book, DianaRarity.drop(drop), drop + " in the panel and its back to back line");
			assertEquals(book & 0xFFFFFF, RareMobTitles.dropRgb(drop), drop + " as a title");
		}
		assertEquals(book, DianaDrop.shownColor("Looting VII", WHITE), "the drop alert of the line's \"Looting VII\"");
		assertEquals(book, DianaDrop.shownColor("Chimera I", WHITE), "the drop alert of the line's \"Chimera I\"");
		assertEquals(Rarity.LEGENDARY.shown(), DianaDrop.shownColor("Overflux Capacitor", Rarity.LEGENDARY.shown()), "any other drop keeps its rarity's");
	}

	/** One of each color SBO's loot list has, and a shard by its name alone. */
	@Test
	void theColorsAreTheLists() {
		assertEquals(Rarity.SPECIAL.shown(), DianaRarity.drop(DianaDrop.MANTI_CORE));
		assertEquals(Rarity.EPIC.shown(), DianaRarity.drop(DianaDrop.BRAIN_FOOD));
		assertEquals(Rarity.LEGENDARY.shown(), DianaRarity.drop(DianaDrop.GRIFFIN_FEATHER));
		assertEquals(Rarity.RARE.shown(), DianaRarity.item("ENCHANTED_GOLD", "Enchanted Gold Ingot"));
		assertEquals(DianaRarity.soft(0x00AA00), DianaRarity.item("SHARD_CRETAN_BULL", "Cretan Bull Shard"));
		assertEquals(DianaRarity.soft(0x00AA00), DianaRarity.item("ATTRIBUTE_SHARD", "Cretan Bull Shard"));
	}

	/** The loot panel's order (2026-12-04, DianaHide.png): one block per color in SBO's order, by value inside, whatever was picked up when. */
	@Test
	void theRowsStandInBlocksOfOneColor() {
		ProfitTracker tracker = new ProfitTracker();
		for (DianaDrop drop : DianaDrop.all()) {
			tracker.addDrop(drop.name(), drop.title(), 1 + drop.ordinal() % 5, true);
		}
		TREASURE.forEach((id, name) -> tracker.add(id, name, 30));
		for (DianaMob mob : WITH_SHARD) {
			tracker.add("SHARD_" + mob.name(), mob.title() + " Shard", 2);
		}
		ProfitTracker.Bucket bucket = tracker.bucket(ProfitTracker.Range.SESSION);
		int price = 1;
		for (ProfitTracker.Entry entry : bucket.items.values()) {
			entry.lastPrice = price * 7_919 % 1_000 + 1;
			price++;
		}
		List<DianaLootPanel.Row> rows = DianaLootPanel.rows(new DianaStats().counts(DianaStats.Scope.SESSION), bucket, SkyBlockPrices.Mode.BUY_ORDER, true);
		List<Integer> colors = rows.stream().map(DianaLootPanel.Row::rgb).distinct().toList();
		assertEquals(List.of(DianaRarity.soft(DianaRarity.RED), DianaRarity.soft(DianaRarity.MYTHIC), DianaRarity.soft(DianaRarity.EPIC),
			DianaRarity.soft(DianaRarity.LEGENDARY), DianaRarity.soft(DianaRarity.DARK_GREEN), DianaRarity.soft(DianaRarity.RARE)), colors);
		for (int i = 1; i < rows.size(); i++) {
			DianaLootPanel.Row above = rows.get(i - 1);
			DianaLootPanel.Row row = rows.get(i);
			assertTrue(above.block() <= row.block(), row.name() + " stands in its color's block");
			assertTrue(above.block() < row.block() || above.worth() >= row.worth(), row.name() + " under " + above.name() + ": by value");
		}
	}

}
