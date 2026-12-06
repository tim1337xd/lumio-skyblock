package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.skyblock.dungeon.DungeonAlertsUpgrade;
import dev.tim1337.lumio.skyblock.dungeon.TerracottaUpgrade;
import dev.tim1337.lumio.skyblock.fishing.FishingAlertsUpgrade;
import dev.tim1337.lumio.skyblock.profit.ProfitSettingsUpgrade;
import dev.tim1337.lumio.skyblock.slayer.SlayerHelpersUpgrade;

import com.google.gson.JsonObject;

/**
 * The step on saved settings that brings them to the layout of the settings review (2026-12-04), before any feature reads them: for the settings file, a
 * saved config and an imported one. One call per area; each takes its old keys out and leaves what is there under a new one, so it can run again on
 * settings it already changed. Plain logic on JSON, tested without the game.
 */
public final class SettingsReviewUpgrade {
	/** The step's name: part of the name of the file kept as it was before. */
	public static final String NAME = "settings-review";

	private SettingsReviewUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place, and only where they are of an older layout */
	public static void apply(JsonObject all) {
		DungeonAlertsUpgrade.apply(all);
		TerracottaUpgrade.apply(all);
		SlayerHelpersUpgrade.apply(all);
		FishingAlertsUpgrade.apply(all);
		ProfitSettingsUpgrade.apply(all);
		// the panels' small animations follow the general "Animations": their own switch is gone, on or off
		all.remove("celebrations");
	}
}
