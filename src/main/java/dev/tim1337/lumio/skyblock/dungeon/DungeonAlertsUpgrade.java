package dev.tim1337.lumio.skyblock.dungeon;

import dev.tim1337.lumio.skyblock.hud.ShowAs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * The step on saved settings that gives the dungeon alerts one look for both (2026-12-04): Show as, the sound (its switch off is the sound "Off" now)
 * and the volume are those of "Room cleared", or of "Key picked up" where only that alert was on. The durations are fixed now and dropped. Plain logic
 * on JSON, tested without the game.
 */
public final class DungeonAlertsUpgrade {
	private static final String ID = "dungeon_alerts";
	private static final String ROOM = "room_cleared";
	private static final String KEY = "key_picked";
	private static final String SHOW_AS = "show_as";
	private static final String SOUND = "sound";
	private static final String VOLUME = "volume";
	private static final String NO_SOUND = "OFF";
	/** What each alert had of its own, after its name; "_look" is the one choice before there were chips. */
	private static final String[] OWN = {"_show_as", "_look", "_sound", "_sound_kind", "_volume", "_seconds"};
	private static final String[] WAYS = {"_popup", "_title", "_chat"};

	private DungeonAlertsUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place, and only where an alert has a look of its own */
	public static void apply(JsonObject all) {
		if (!(all.get(ID) instanceof JsonObject alerts)) {
			return;
		}
		String from = !flag(alerts, ROOM, true) && flag(alerts, KEY, true) ? KEY : ROOM;
		put(alerts, SHOW_AS, showAs(alerts, from));
		put(alerts, SOUND, flag(alerts, from + "_sound", true) ? alerts.get(from + "_sound_kind") : new JsonPrimitive(NO_SOUND));
		put(alerts, VOLUME, alerts.get(from + "_volume"));
		for (String own : OWN) {
			alerts.remove(ROOM + own);
			alerts.remove(KEY + own);
		}
	}

	/** @return an alert's chips under the shared row's names, or null where none were saved */
	private static JsonObject showAs(JsonObject alerts, String from) {
		JsonObject chips = new JsonObject();
		if (alerts.get(from + "_show_as") instanceof JsonObject saved) {
			for (String way : WAYS) {
				JsonElement chosen = saved.get(from + "_show_as" + way);
				if (chosen != null) {
					chips.add(SHOW_AS + way, chosen);
				}
			}
		} else if (alerts.get(from + "_look") instanceof JsonPrimitive old && ShowAs.fromOld(old.getAsString()) instanceof ShowAs.Chosen was) {
			chips.addProperty(SHOW_AS + "_popup", was.popup());
			chips.addProperty(SHOW_AS + "_title", was.title());
			chips.addProperty(SHOW_AS + "_chat", was.chat());
		}
		return chips.isEmpty() ? null : chips;
	}

	private static void put(JsonObject alerts, String key, JsonElement value) {
		if (value != null && !alerts.has(key)) {
			alerts.add(key, value);
		}
	}

	private static boolean flag(JsonObject json, String key, boolean otherwise) {
		return json.get(key) instanceof JsonPrimitive value && value.isBoolean() ? value.getAsBoolean() : otherwise;
	}
}
