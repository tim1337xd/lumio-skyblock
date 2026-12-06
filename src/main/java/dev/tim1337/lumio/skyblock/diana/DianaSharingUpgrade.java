package dev.tim1337.lumio.skyblock.diana;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/**
 * The step on saved settings that brings "Show shared mobs" and "Share mine", two switches of which one had a list, to the table of 2026-12-04: a list per
 * column, off with nothing ticked. Share mine keeps its mobs, or none while it was off; Show shared has all four, or none. The old switches are taken out, so
 * it can run again. Plain logic on JSON, tested without the game; it runs after {@link DianaSettingsUpgrade}, which still reads the switches.
 */
public final class DianaSharingUpgrade {
	/** The step's name: part of the name of the file kept as it was before. */
	public static final String NAME = "diana-sharing";
	/** The two columns, and what each of their mobs' keys starts with. */
	static final String SHOW_SHARED = "show_shared";
	static final String SHOW_PREFIX = "show_";
	static final String SHARE_MINE = "share_mobs";
	static final String SHARE_PREFIX = "share_";
	private static final String OLD_SHOW = "party_waypoints";
	private static final String OLD_SHARE = "share_mob";

	private DianaSharingUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place, and only where they still have a switch */
	public static void apply(JsonObject all) {
		if (!(all.get(DianaSettingsMove.RARE_MOBS) instanceof JsonObject mobs)) {
			return;
		}
		if (mobs.has(OLD_SHOW)) {
			boolean on = flag(mobs, OLD_SHOW, true);
			mobs.remove(OLD_SHOW);
			column(mobs, SHOW_SHARED, SHOW_PREFIX, on, new JsonObject());
		}
		if (mobs.has(OLD_SHARE)) {
			boolean on = flag(mobs, OLD_SHARE, false);
			mobs.remove(OLD_SHARE);
			column(mobs, SHARE_MINE, SHARE_PREFIX, on, mobs.get(SHARE_MINE) instanceof JsonObject chosen ? chosen : new JsonObject());
		}
	}

	/** Writes a column: what was chosen (all where nothing is saved) while its switch was on, else nothing. */
	private static void column(JsonObject mobs, String key, String prefix, boolean on, JsonObject chosen) {
		JsonObject column = new JsonObject();
		for (DianaMob mob : DianaMob.all()) {
			if (mob.rare()) {
				column.addProperty(key(prefix, mob), on && flag(chosen, key(prefix, mob), true));
			}
		}
		mobs.add(key, column);
	}

	/** @return the key of a mob's tick in a column */
	static String key(String prefix, DianaMob mob) {
		return prefix + mob.name().toLowerCase(Locale.ROOT);
	}

	private static boolean flag(JsonObject json, String key, boolean otherwise) {
		return json.get(key) instanceof JsonPrimitive value && value.isBoolean() ? value.getAsBoolean() : otherwise;
	}
}
