package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.ui.ResetNumbers;
import dev.tim1337.lumio.skyblock.data.ProfitTracker.Range;
import dev.tim1337.lumio.skyblock.profit.ProfitHudFeature;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The add-on's lines in Lumio's window "Reset numbers": the profit trackers, the sea creatures and the powder with session, today and all time, and
 * the saved bests and terrain. What a line clears is its feature's own code. The Diana panels are not among them: their overview has their resets.
 */
final class SkyBlockResets {
	private static final long FULL_BELOW = 1_000_000L;
	/**
	 * "Reset all" at the window's end (2026-12-05): session, today and all time of the seven profit panels, every slayer and the powder, for the
	 * profile played; Diana has its own Reset. The texts are the user's (2026-12-05 evening).
	 */
	static final String ALL_NAME = "All profit panels";
	static final String ALL_NOTE = "Session, today and all time, every slayer, the powder · this profile";
	static final String ALL_BUTTON = "Reset all";
	static final String ALL_QUESTION = "Clear all numbers of all profit panels?";
	private static final List<ProfitHudFeature> PROFITS = List.of(SkyBlockFeatures.MINING_PROFIT, SkyBlockFeatures.FARMING_PROFIT,
		SkyBlockFeatures.SLAYER_PROFIT, SkyBlockFeatures.FISHING_PROFIT, SkyBlockFeatures.CORPSE_PROFIT, SkyBlockFeatures.EXPERIMENT_PROFIT,
		SkyBlockFeatures.DRAGON_PROFIT);

	private SkyBlockResets() {
	}

	static void register() {
		trackers().forEach(ResetNumbers::add);
		saved().forEach(ResetNumbers::add);
		ResetNumbers.add(resetAll());
	}

	static ResetNumbers.ResetAll resetAll() {
		return new ResetNumbers.ResetAll(ALL_NAME, () -> ALL_NOTE, ALL_BUTTON, ALL_QUESTION, SkyBlockResets::clearAllTime);
	}

	/** All time of the profit panels, every slayer and the powder; the single lines and Diana are not touched. */
	static void clearAllTime() {
		PROFITS.forEach(ProfitHudFeature::clearAllTime);
		SkyBlockFeatures.POWDER_HELPER.clearAllTime();
	}

	static List<ResetNumbers.Tracker> trackers() {
		return List.of(
			profit("Mining", SkyBlockFeatures.MINING_PROFIT),
			profit("Farming", SkyBlockFeatures.FARMING_PROFIT),
			profit("Slayers", SkyBlockFeatures.SLAYER_PROFIT),
			profit("Fishing", SkyBlockFeatures.FISHING_PROFIT),
			profit("Corpses", SkyBlockFeatures.CORPSE_PROFIT),
			profit("Experiments", SkyBlockFeatures.EXPERIMENT_PROFIT),
			profit("Dragons", SkyBlockFeatures.DRAGON_PROFIT),
			tracker("Sea creatures", null, range -> count(SkyBlockFeatures.SEA_CREATURES.caught(range)), SkyBlockFeatures.SEA_CREATURES::startOver),
			tracker("Powder", null, range -> PanelKit.compact(SkyBlockFeatures.POWDER_HELPER.gained(range)), SkyBlockFeatures.POWDER_HELPER::startOver));
	}

	static List<ResetNumbers.Saved> saved() {
		return List.of(
			new ResetNumbers.Saved("Best dungeon splits", SkyBlockFeatures.DUNGEON_SPLITS::bestsFloorName, "Reset", SkyBlockFeatures.DUNGEON_SPLITS::resetBests),
			new ResetNumbers.Saved("Saved terrain", null, "Delete", SkyBlockFeatures.KEEP_TERRAIN::deleteSaved));
	}

	/** @return a count in full ("4,120") while it fits its button, else short */
	private static String count(long value) {
		return value < FULL_BELOW ? PanelKit.grouped(value) : PanelKit.compact(value);
	}

	private static ResetNumbers.Tracker profit(String name, ProfitHudFeature feature) {
		// each slayer has its own numbers: the line names the one whose they are
		Supplier<String> note = feature == SkyBlockFeatures.SLAYER_PROFIT ? feature::slayerTitle : null;
		return tracker(name, note, range -> PanelKit.compact(feature.profit(range)), feature::startOver);
	}

	private static ResetNumbers.Tracker tracker(String name, Supplier<String> note, Function<Range, String> shown, Consumer<Range> clear) {
		return new ResetNumbers.Tracker(name, note, number(Range.SESSION, shown, clear), number(Range.TODAY, shown, clear), number(Range.LIFETIME, shown, clear));
	}

	private static ResetNumbers.Number number(Range range, Function<Range, String> shown, Consumer<Range> clear) {
		return new ResetNumbers.Number(() -> shown.apply(range), () -> clear.accept(range));
	}
}
