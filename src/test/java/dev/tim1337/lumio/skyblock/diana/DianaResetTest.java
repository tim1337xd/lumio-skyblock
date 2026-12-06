package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.config.setting.Setting;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The resets of the Diana panels (2026-12-02): each clears one range in both places the panels read, the counters and the profit tracker, and nothing
 * else; the event's holds over the next tick and a restart; no Diana sheet has one.
 */
class DianaResetTest {
	private static final long NOW = 1_000_000L;
	private static final long LATER = NOW + 30_000L;

	private final DianaStats stats = new DianaStats();
	private ProfitTracker tracker;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	@BeforeEach
	void fill() {
		tracker = SkyBlockFeatures.DIANA_PROFIT.tracker();
		clearTracker();
		// a past event, then this one
		stats.event("526", 1L);
		stats.burrow(1L);
		stats.event("527", NOW);
		tracker.since(stats.counts(DianaStats.Scope.EVENT).startedAt);
		stats.mob(DianaMob.MINOS_INQUISITOR, NOW);
		stats.burrow(LATER);
		stats.drop(DianaDrop.CHIMERA, false, 260, LATER);
		stats.crown(5_000L, true);
		tracker.add("ENCHANTED_GOLD", "Enchanted Gold Ingot", 640);
		tracker.addCoins(10_000);
		tracker.addTime(60_000L);
		tracker.addEvent();
	}

	@AfterEach
	void clearTracker() {
		for (ProfitTracker.Range range : ProfitTracker.Range.values()) {
			tracker.reset(range);
		}
		tracker.since(0L);
	}

	@Test
	void eachResetClearsItsRangeInBothPlacesAndNoOther() {
		for (DianaStats.Scope scope : DianaStats.Scope.values()) {
			assertFalse(cleared(scope), scope + " is filled");
		}
		DianaStats.Scope[] order = {DianaStats.Scope.EVENT, DianaStats.Scope.SESSION, DianaStats.Scope.LIFETIME};
		for (int i = 0; i < order.length; i++) {
			DianaFeature.resetRange(order[i], stats, SkyBlockFeatures.DIANA_PROFIT);
			for (int other = 0; other < order.length; other++) {
				assertEquals(other <= i, cleared(order[other]), order[other] + " after the reset of " + order[i]);
			}
		}
		assertEquals(1, stats.past().size(), "the past events stay");
		assertEquals(1, stats.past().getFirst().burrows);
	}

	@Test
	void theEventsResetHoldsOverTheNextTickAndARestart() {
		DianaFeature.resetRange(DianaStats.Scope.EVENT, stats, SkyBlockFeatures.DIANA_PROFIT);
		// the next tick names the same event again
		stats.event("527", LATER + 1);
		tracker.since(stats.counts(DianaStats.Scope.EVENT).startedAt);
		assertTrue(cleared(DianaStats.Scope.EVENT));
		assertEquals(NOW, stats.counts(DianaStats.Scope.EVENT).startedAt, "it goes on as the same event");
		assertEquals(1, stats.past().size(), "the event started over is no past one");

		// a restart, then the first tick and a burrow of the same event
		JsonObject savedStats = stats.save();
		JsonObject savedProfit = tracker.toJson();
		DianaStats loaded = new DianaStats();
		loaded.load(savedStats);
		ProfitTracker loadedProfit = new ProfitTracker();
		loadedProfit.replaceSaved(savedProfit);
		loaded.event("527", LATER + 2);
		loadedProfit.since(loaded.counts(DianaStats.Scope.EVENT).startedAt);
		assertTrue(loaded.counts(DianaStats.Scope.EVENT).empty());
		assertTrue(loadedProfit.bucket(ProfitTracker.Range.SINCE_START).isEmpty());
		assertEquals(1, loaded.counts(DianaStats.Scope.LIFETIME).count(DianaDrop.CHIMERA), "all time stays");
		assertEquals(10_000, loadedProfit.bucket(ProfitTracker.Range.LIFETIME).coins);
		assertEquals(1, loaded.past().size());
		loaded.burrow(LATER + 3);
		loadedProfit.addCoins(7);
		assertEquals(1, loaded.counts(DianaStats.Scope.EVENT).burrows, "the event counts on");
		assertEquals(7, loadedProfit.bucket(ProfitTracker.Range.SINCE_START).coins);
	}

	/** The panels' heads have it (2026-12-04); no sheet has one. */
	@Test
	void noDianaSheetHasAReset() {
		for (AddonPanel panel : List.of(SkyBlockFeatures.DIANA_MOBS, SkyBlockFeatures.DIANA_LOOT, SkyBlockFeatures.DIANA_SINCE, SkyBlockFeatures.DIANA_CROWN)) {
			for (Setting<?> setting : Adapters.featureOf(panel).settings()) {
				assertFalse(setting.key().startsWith("reset_") && DianaPanel.GENERAL.equals(setting.section()), panel.id() + ": " + setting.key());
			}
		}
	}

	/** @return whether a range holds nothing, in the counters and in the profit tracker */
	private boolean cleared(DianaStats.Scope scope) {
		DianaCounts counts = stats.counts(scope);
		ProfitTracker.Bucket bucket = tracker.bucket(DianaFeature.rangeOf(scope));
		boolean noCounts = counts.empty() && counts.since.isEmpty() && counts.sinceDrop.isEmpty() && counts.bestMagicFind.isEmpty() && counts.dropStreak.isEmpty();
		boolean noProfit = bucket.isEmpty() && bucket.activeMillis == 0 && bucket.events == 0;
		assertEquals(noCounts, noProfit, scope + ": both places are cleared together");
		return noCounts;
	}
}
