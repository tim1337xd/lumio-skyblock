package dev.tim1337.lumio.skyblock.dungeon;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * The step on saved settings for the Terracotta entry without its one switch "Timer over each pot" (2026-12-04): the timers are all it does, so where
 * they were off, the entry is off now. Plain logic on JSON, tested without the game.
 */
public final class TerracottaUpgrade {
	private static final String ID = "dungeon_terracotta";
	private static final String TIMER = "timer";

	private TerracottaUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place */
	public static void apply(JsonObject all) {
		if (all.get(ID) instanceof JsonObject terracotta && terracotta.remove(TIMER) instanceof JsonPrimitive timer && timer.isBoolean() && !timer.getAsBoolean()) {
			terracotta.addProperty("enabled", false);
		}
	}
}
