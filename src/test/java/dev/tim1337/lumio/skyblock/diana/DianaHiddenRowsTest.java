package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Rows the player hid on a Diana panel (2026-12-04, DianaHide.png): left out while playing, and with a screen open too unless the pointer is over the
 * panel (2026-12-06), then there to be brought back; counted in every total as before.
 */
class DianaHiddenRowsTest {
	private static final BooleanSupplier REAL = DianaPanel.screenOpen;
	private static final java.util.function.Function<dev.tim1337.lumio.skyblock.hud.PanelClicks.Target, float[]> REAL_POINTER = DianaPanel.pointerIn;
	/** Made only once the game is there. */
	private static DianaLootPanel loot;
	private static final SkyBlockPrices.Mode MODE = SkyBlockPrices.Mode.BUY_ORDER;
	private ProfitTracker tracker;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
		loot = SkyBlockFeatures.DIANA_LOOT;
	}

	@BeforeEach
	void fill() {
		clear();
		tracker = SkyBlockFeatures.DIANA_PROFIT.tracker();
		tracker.since(1L);
		tracker.add("GRIFFIN_FEATHER", "Griffin Feather", 520);
		tracker.add("ENCHANTED_GOLD", "Enchanted Gold Ingot", 640);
		tracker.add("SHARD_SPHINX", "Sphinx Shard", 138);
		tracker.add("ROTTEN_FLESH", "Rotten Flesh", 12);
		tracker.addCoins(10_000);
		for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
			tracker.bucket(range).items.values().forEach(entry -> entry.lastPrice = 100);
		}
	}

	@AfterEach
	void clear() {
		DianaPanel.screenOpen = REAL;
		DianaPanel.pointerIn = REAL_POINTER;
		hide(loot, "");
		hide(SkyBlockFeatures.DIANA_MOBS, "");
		hide(SkyBlockFeatures.DIANA_SINCE, "");
		for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
			SkyBlockFeatures.DIANA_PROFIT.tracker().reset(range);
		}
		SkyBlockFeatures.DIANA_PROFIT.tracker().since(0L);
	}

	private static void hide(DianaPanel panel, String rows) {
		JsonObject saved = panel.save();
		saved.addProperty(HiddenRows.KEY, rows);
		panel.load(saved);
	}

	@Test
	void aHiddenRowIsLeftOutUnlessThePointerIsOverThePanelWithAScreenOpen() {
		DianaPanel.screenOpen = () -> false;
		DianaPanel.pointerIn = panel -> new float[] {1f, 1f};
		int whole = loot.panelHeight();
		hide(loot, "GRIFFIN_FEATHER,SHARD_SPHINX");
		assertEquals(whole - 2 * DianaPanel.ROW, loot.panelHeight(), "playing: left out, whatever the pointer");
		assertFalse(loot.drawsRow("GRIFFIN_FEATHER"));
		assertTrue(loot.drawsRow("ENCHANTED_GOLD"));
		DianaPanel.screenOpen = () -> true;
		DianaPanel.pointerIn = panel -> null;
		assertEquals(whole - 2 * DianaPanel.ROW, loot.panelHeight(), "a screen open, the pointer elsewhere: still left out, the size as playing");
		assertFalse(loot.drawsRow("GRIFFIN_FEATHER"));
		DianaPanel.pointerIn = panel -> panel == loot ? new float[] {1f, 1f} : null;
		assertEquals(whole, loot.panelHeight(), "the pointer over the panel: shown dimmed, to be brought back with a click on it");
		assertTrue(loot.drawsRow("GRIFFIN_FEATHER"));
	}

	/** What the foot and "Other" show comes from the tracker alone; the rows it is made of are the same with rows hidden. */
	@Test
	void everyTotalIsTheSameWithRowsHidden() {
		DianaPanel.screenOpen = () -> false;
		ProfitTracker.Bucket bucket = tracker.bucket(ProfitTracker.Range.SINCE_START);
		DianaCounts counts = new DianaCounts();
		double total = bucket.total(MODE);
		List<DianaLootPanel.Row> before = DianaLootPanel.rows(counts, bucket, MODE, true);
		hide(loot, "GRIFFIN_FEATHER,ENCHANTED_GOLD,SHARD_SPHINX,OTHER");
		assertEquals(total, bucket.total(MODE), 0.0, "the profit");
		assertEquals(before, DianaLootPanel.rows(counts, bucket, MODE, true), "the rows and \"Other\"");
		assertEquals(before.stream().mapToDouble(DianaLootPanel.Row::worth).sum() + bucket.coins, total, 1e-6, "all rows and the coins are the profit");
		tracker.add("GRIFFIN_FEATHER", "Griffin Feather", 5);
		assertEquals(525, bucket.items.get("GRIFFIN_FEATHER").count, "a hidden drop is still recorded");
	}

	@Test
	void eachPanelKeepsItsOwnOverRangesAndStarts() {
		hide(loot, "CHIMERA");
		assertTrue(loot.isHidden("CHIMERA"));
		assertFalse(SkyBlockFeatures.DIANA_SINCE.isHidden("CHIMERA"), "per panel");
		for (DianaStats.Scope scope : DianaStats.Scope.values()) {
			JsonObject saved = loot.save();
			saved.addProperty("count", scope.name());
			loot.load(saved);
			assertTrue(loot.isHidden("CHIMERA"), "in " + scope);
		}
		assertEquals("CHIMERA", loot.save().get(HiddenRows.KEY).getAsString(), "saved with the settings");
		Adapters.featureOf(loot).resetSettings();
		assertFalse(loot.isHidden("CHIMERA"), "the sheet's reset brings all rows back");
	}

	@Test
	void aClickHidesARowAndBringsItBack() {
		var setting = dev.tim1337.lumio.skyblock.SkyBlockAddon.make().text("hidden_test", net.minecraft.network.chat.Component.literal("Hidden"), "", false);
		HiddenRows rows = new HiddenRows(setting);
		rows.change("CHIMERA");
		rows.change("CHIMERA_LS");
		assertTrue(rows.has("CHIMERA") && rows.has("CHIMERA_LS"));
		rows.change("CHIMERA");
		assertFalse(rows.has("CHIMERA"));
		assertTrue(rows.has("CHIMERA_LS"), "the loot shares are a row of their own");
		rows.change("CHIMERA_LS");
		assertTrue(rows.isEmpty());
		assertEquals("", setting.get());
	}

	/** On the stats panel a mob stands for its whole block; the Champion's, which has only a drop, goes with it. */
	@Test
	void aMobHidesItsBlockOnTheStatsPanel() {
		DianaSincePanel since = SkyBlockFeatures.DIANA_SINCE;
		DianaPanel.screenOpen = () -> false;
		float whole = since.bodyHeight();
		hide(since, DianaMob.SPHINX.name());
		DianaSincePanel.Block sphinx = DianaSincePanel.BLOCKS.stream().filter(block -> block.mob() == DianaMob.SPHINX).findFirst().orElseThrow();
		assertEquals(whole - sphinx.height() - DianaSincePanel.BLOCK_GAP, since.bodyHeight(), 1e-4);
		hide(since, DianaDrop.MINOS_RELIC.name());
		assertEquals(whole - DianaSincePanel.MOB_ROW - DianaPanel.ROW - DianaSincePanel.BLOCK_GAP, since.bodyHeight(), 1e-4);
		hide(since, DianaDrop.CHIMERA.name());
		assertEquals(whole - DianaPanel.ROW, since.bodyHeight(), 1e-4, "only that drop");
	}
}
