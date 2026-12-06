package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.feature.AddonFeature;

/**
 * "All profit panels" on the Profit page (2026-12-04): the price, the counting and the Compact style's rows, one value each for the mining, farming,
 * slayer, fishing, corpse, experiment and dragon panel. Diana loot has its own. Without a switch: every panel has one.
 */
public final class ProfitPanelsFeature extends AddonFeature {
	private final ProfitSettings values = new ProfitSettings(this::add);

	public ProfitPanelsFeature() {
		super("profit_panels", "All profit panels", "What all profit panels share.", true, false);
		pageGroup("Trackers");
		searchWords("trackers price");
		iconRgb(SystemColors.YELLOW_RGB);
		iconName("coins");
		summary("Price and rows, the same for all of them");
	}

	ProfitSettings values() {
		return values;
	}
}
