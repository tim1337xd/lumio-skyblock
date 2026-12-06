package dev.tim1337.lumio.skyblock.profit;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.setting.AddonSetting;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import net.minecraft.network.chat.Component;

/**
 * What a profit panel counts and, in the Compact style, shows: one set for all seven panels ({@link ProfitPanelsFeature}), and one of its own for the
 * Diana tracker, which is none of them.
 */
public final class ProfitSettings {
	static final String PRICE_KEY = "price_mode";
	static final String SHARDS_KEY = "count_shards";
	static final String TOP_DROPS_KEY = "top_drops";
	static final String SHOW_DROPS_KEY = "show_drops";
	static final String CHART_KEY = "show_chart";
	static final String PER_HOUR_KEY = "show_per_hour";
	static final String COUNTS_KEY = "show_counts";
	private static final String COUNTING = "Counting";
	private static final String COMPACT = "In the Compact style";

	/** How many rows the chart's top drops list: the most valuable items, coins counted as one. */
	public enum TopDrops {
		THREE("3", 3),
		FIVE("5", 5);

		private final String title;
		final int rows;

		TopDrops(String title, int rows) {
			this.title = title;
			this.rows = rows;
		}

		public Component displayName() {
			return Component.literal(title);
		}
	}

	/** One row for whether the top drops show and how many, which are kept apart since a click on the panel in the HUD editor switches them on and off. */
	public enum TopDropsRow {
		OFF("Off"),
		THREE("3"),
		FIVE("5");

		private final String title;

		TopDropsRow(String title) {
			this.title = title;
		}

		public Component displayName() {
			return Component.literal(title);
		}
	}

	/** Adds a setting to the feature that holds these: its section and its description, null for none. */
	interface Adder {
		<S extends AddonSetting<?>> S add(S setting, String section, String description);
	}

	final Choice<SkyBlockPrices.Mode> priceMode;
	/** Shards (charmed, caught, a loot share of them) go into the Hunting Box, never the inventory: counted from the server's line. */
	final Toggle countShards;
	final Choice<TopDrops> topDrops;
	final Toggle showDrops;
	final Toggle showChart;
	final Toggle showPerHour;
	final Toggle showCounts;

	ProfitSettings(Adder to) {
		priceMode = to.add(make().choice(PRICE_KEY, Component.literal("Price"), SkyBlockPrices.Mode.BUY_ORDER, SkyBlockPrices.Mode::displayName,
			Choice.Style.SEGMENTED), COUNTING, null);
		countShards = to.add(make().toggle(SHARDS_KEY, Component.literal("Count shards"), true), COUNTING, null);
		topDrops = to.add(make().choice(TOP_DROPS_KEY, Component.literal("Top drops"), TopDrops.THREE, TopDrops::displayName, Choice.Style.SEGMENTED),
			COMPACT, null);
		showDrops = to.add(make().toggle(SHOW_DROPS_KEY, Component.literal("Top drops"), true), COMPACT, null);
		to.add(make().derivedChoice("top_drops_row", Component.literal("Top drops"), TopDropsRow.THREE, TopDropsRow::displayName, Choice.Style.SEGMENTED,
			this::topDropsRow, this::setTopDropsRow), COMPACT, null);
		showChart = to.add(make().toggle(CHART_KEY, Component.literal("Chart"), true), COMPACT, null);
		showPerHour = to.add(make().toggle(PER_HOUR_KEY, Component.literal("Per hour"), true), COMPACT, "Time away does not count");
		showCounts = to.add(make().toggle(COUNTS_KEY, Component.literal("Item counts"), true), COMPACT, null);
		// one row stands for these two
		topDrops.visibleWhen(() -> false);
		showDrops.visibleWhen(() -> false);
	}

	private TopDropsRow topDropsRow() {
		if (!showDrops.get()) {
			return TopDropsRow.OFF;
		}
		return topDrops.get() == TopDrops.FIVE ? TopDropsRow.FIVE : TopDropsRow.THREE;
	}

	private void setTopDropsRow(TopDropsRow value) {
		showDrops.set(value != TopDropsRow.OFF);
		if (value != TopDropsRow.OFF) {
			topDrops.set(value == TopDropsRow.FIVE ? TopDrops.FIVE : TopDrops.THREE);
		}
	}
}
