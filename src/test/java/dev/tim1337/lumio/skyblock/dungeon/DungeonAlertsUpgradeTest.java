package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** The dungeon alerts with one look for both, and Terracotta without its own switch: what the steps make of settings saved before. */
class DungeonAlertsUpgradeTest {
	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	private static JsonObject upgraded(JsonObject alerts) {
		JsonObject all = new JsonObject();
		all.add("dungeon_alerts", alerts);
		DungeonAlertsUpgrade.apply(all);
		JsonObject again = all.deepCopy();
		DungeonAlertsUpgrade.apply(again);
		assertEquals(all, again, "twice");
		return all.getAsJsonObject("dungeon_alerts");
	}

	private static void look(JsonObject alerts, String alert, boolean title, boolean sound, String kind, float volume) {
		JsonObject chips = new JsonObject();
		chips.addProperty(alert + "_show_as_popup", !title);
		chips.addProperty(alert + "_show_as_title", title);
		chips.addProperty(alert + "_show_as_chat", true);
		alerts.add(alert + "_show_as", chips);
		alerts.addProperty(alert + "_sound", sound);
		alerts.addProperty(alert + "_sound_kind", kind);
		alerts.addProperty(alert + "_volume", volume);
		alerts.addProperty(alert + "_seconds", 4f);
	}

	@Test
	void theLookOfRoomClearedOrOfTheKeyWhenOnlyThatIsOn() {
		for (int bits = 0; bits < 16; bits++) {
			boolean room = (bits & 1) != 0;
			boolean key = (bits & 2) != 0;
			boolean roomSound = (bits & 4) != 0;
			boolean keySound = (bits & 8) != 0;
			JsonObject saved = new JsonObject();
			saved.addProperty("enabled", true);
			saved.addProperty("room_cleared", room);
			saved.addProperty("key_picked", key);
			saved.addProperty("all_secrets", true);
			saved.addProperty("special_rooms", true);
			look(saved, "room_cleared", true, roomSound, "BELL", 0.4f);
			look(saved, "key_picked", false, keySound, "ORB", 0.9f);
			boolean ofKey = key && !room;
			JsonObject expected = json("{\"enabled\": true, \"all_secrets\": true, \"special_rooms\": true}");
			expected.addProperty("room_cleared", room);
			expected.addProperty("key_picked", key);
			JsonObject chips = new JsonObject();
			chips.addProperty("show_as_popup", ofKey);
			chips.addProperty("show_as_title", !ofKey);
			chips.addProperty("show_as_chat", true);
			expected.add("show_as", chips);
			expected.addProperty("sound", (ofKey ? keySound : roomSound) ? ofKey ? "ORB" : "BELL" : "OFF");
			expected.addProperty("volume", ofKey ? 0.9f : 0.4f);
			assertEquals(expected, upgraded(saved));
		}
	}

	@Test
	void aPartlySavedConfigKeepsWhatItHasAndTheDefaultsStand() {
		assertEquals(json("{\"enabled\": true, \"all_secrets\": true}"), upgraded(json("{\"enabled\": true, \"all_secrets\": true}")), "the shipped defaults");
		assertEquals(json("{\"volume\": 0.3}"), upgraded(json("{\"room_cleared_volume\": 0.3, \"key_picked_volume\": 0.8, \"key_picked_seconds\": 2.0}")));
		assertEquals(json("{\"room_cleared\": false, \"volume\": 0.8}"), upgraded(json("{\"room_cleared\": false, \"key_picked_volume\": 0.8}")), "the key's alert is on at first");
		assertEquals(json("{\"show_as\": {\"show_as_popup\": false, \"show_as_title\": true, \"show_as_chat\": false}}"), upgraded(json("{\"room_cleared_look\": \"TITLE\"}")),
			"the one choice of before the chips");
		JsonObject none = new JsonObject();
		DungeonAlertsUpgrade.apply(none);
		assertEquals(new JsonObject(), none);
	}

	@Test
	void aNewerValueIsNeverOverwritten() {
		assertEquals(json("{\"sound\": \"CHIME\", \"volume\": 0.5}"),
			upgraded(json("{\"sound\": \"CHIME\", \"volume\": 0.5, \"room_cleared_sound\": false, \"room_cleared_volume\": 0.9}")));
	}

	@Test
	void terracottaWithItsTimersOffIsOff() {
		for (boolean on : new boolean[] {true, false}) {
			for (Boolean timer : new Boolean[] {true, false, null}) {
				JsonObject all = json("{\"dungeon_terracotta\": {\"text_size\": 1.2}}");
				JsonObject terracotta = all.getAsJsonObject("dungeon_terracotta");
				terracotta.addProperty("enabled", on);
				if (timer != null) {
					terracotta.addProperty("timer", timer);
				}
				TerracottaUpgrade.apply(all);
				assertEquals(on && !Boolean.FALSE.equals(timer), terracotta.get("enabled").getAsBoolean());
				assertFalse(terracotta.has("timer"));
				assertEquals(1.2f, terracotta.get("text_size").getAsFloat());
				JsonObject again = all.deepCopy();
				TerracottaUpgrade.apply(again);
				assertEquals(all, again);
			}
		}
	}
}
