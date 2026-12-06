package dev.tim1337.lumio.skyblock.slayer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * The step on saved settings that makes one entry of the three slayer helpers (2026-12-04): the Voidgloom helper's and the Tarantula helper's settings
 * go to the Slayer helpers under the keys they had. The entry is on when one of the three was on, and the switches of a part that was off go off then,
 * so each part does what it did. With all three off every switch stays as it was. Plain logic on JSON, tested without the game.
 */
public final class SlayerHelpersUpgrade {
	private static final String ENABLED = "enabled";
	private static final String HELPERS = "slayer_helpers";
	private static final String VOIDGLOOM = "voidgloom_helper";
	private static final String TARANTULA = "tarantula_helper";
	private static final String[] GUMMY_SWITCHES = {"gummy_reminder"};
	private static final String[] VOIDGLOOM_SWITCHES = {"beacon_alert", "beacon_highlight"};
	private static final String[] TARANTULA_SWITCHES = {"highlight_eggs"};

	private SlayerHelpersUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place, and only while the former entries' sections are there */
	public static void apply(JsonObject all) {
		JsonObject voidgloom = take(all, VOIDGLOOM);
		JsonObject tarantula = take(all, TARANTULA);
		if (voidgloom == null && tarantula == null) {
			return;
		}
		JsonObject helpers = all.get(HELPERS) instanceof JsonObject saved ? saved : new JsonObject();
		// a config of the colors or the places alone says nothing about what is on
		boolean switches = has(voidgloom, ENABLED) || has(tarantula, ENABLED) || helpers.has(ENABLED);
		// saved by a version with the one entry already: its switches are the newer ones
		boolean newer = hasAny(helpers, VOIDGLOOM_SWITCHES) || hasAny(helpers, TARANTULA_SWITCHES);
		boolean gummyOn = on(helpers);
		boolean voidgloomOn = on(voidgloom);
		boolean tarantulaOn = on(tarantula);
		move(voidgloom, helpers);
		move(tarantula, helpers);
		if (switches && !newer) {
			boolean any = gummyOn || voidgloomOn || tarantulaOn;
			helpers.addProperty(ENABLED, any);
			if (any) {
				offUnless(gummyOn, helpers, GUMMY_SWITCHES);
				offUnless(voidgloomOn, helpers, VOIDGLOOM_SWITCHES);
				offUnless(tarantulaOn, helpers, TARANTULA_SWITCHES);
			}
		}
		if (!helpers.isEmpty()) {
			all.add(HELPERS, helpers);
		}
	}

	private static JsonObject take(JsonObject all, String id) {
		return all.remove(id) instanceof JsonObject section ? section : null;
	}

	private static void offUnless(boolean on, JsonObject helpers, String[] switches) {
		if (!on) {
			for (String key : switches) {
				helpers.addProperty(key, false);
			}
		}
	}

	private static void move(JsonObject from, JsonObject to) {
		if (from == null) {
			return;
		}
		for (String key : from.keySet()) {
			if (!key.equals(ENABLED) && !to.has(key)) {
				to.add(key, from.get(key));
			}
		}
	}

	private static boolean has(JsonObject section, String key) {
		return section != null && section.has(key);
	}

	private static boolean hasAny(JsonObject section, String[] keys) {
		for (String key : keys) {
			if (section.has(key)) {
				return true;
			}
		}
		return false;
	}

	/** @return whether a former entry was on; off where its switch was not saved, its default */
	private static boolean on(JsonObject section) {
		JsonElement saved = section == null ? null : section.get(ENABLED);
		return saved instanceof JsonPrimitive value && value.isBoolean() && value.getAsBoolean();
	}
}
