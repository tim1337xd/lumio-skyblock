package dev.tim1337.lumio.skyblock.slayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeSet;

/** The three slayer helpers as one entry: whatever was on or off before, the same things work after the step and nothing else starts. */
class SlayerHelpersUpgradeTest {
	private static final String[] ENTRIES = {"slayer_helpers", "voidgloom_helper", "tarantula_helper"};
	/** Each part's switches with the entry they were in. */
	private static final Map<String, String> SWITCHES = Map.of("gummy_reminder", "slayer_helpers", "beacon_alert", "voidgloom_helper", "beacon_highlight", "voidgloom_helper",
		"highlight_eggs", "tarantula_helper");

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	private static boolean flag(JsonObject all, String id, String key, boolean otherwise) {
		return all.get(id) instanceof JsonObject section && section.get(key) instanceof JsonPrimitive value ? value.getAsBoolean() : otherwise;
	}

	/** What works, as the build before read it (every entry off by default, every switch in it on) and as the one entry reads it. */
	private static TreeSet<String> works(JsonObject all, boolean before) {
		TreeSet<String> works = new TreeSet<>();
		SWITCHES.forEach((key, entry) -> {
			String id = before ? entry : "slayer_helpers";
			if (flag(all, id, "enabled", false) && flag(all, id, key, true)) {
				works.add(key);
			}
		});
		return works;
	}

	private static void upgraded(JsonObject all) {
		TreeSet<String> before = works(all, true);
		String was = all.toString();
		SlayerHelpersUpgrade.apply(all);
		assertEquals(before, works(all, false), was);
		assertFalse(all.has("voidgloom_helper") || all.has("tarantula_helper"), was);
		JsonObject again = all.deepCopy();
		SlayerHelpersUpgrade.apply(again);
		assertEquals(all, again, "twice: " + was);
	}

	@Test
	void everyCombinationOfSwitchesDoesWhatItDid() {
		String[] keys = SWITCHES.keySet().toArray(String[]::new);
		for (int on = 0; on < 1 << ENTRIES.length; on++) {
			for (int set = 0; set < 1 << keys.length; set++) {
				JsonObject all = new JsonObject();
				for (int i = 0; i < ENTRIES.length; i++) {
					JsonObject entry = new JsonObject();
					entry.addProperty("enabled", (on >> i & 1) == 1);
					all.add(ENTRIES[i], entry);
				}
				for (int i = 0; i < keys.length; i++) {
					all.getAsJsonObject(SWITCHES.get(keys[i])).addProperty(keys[i], (set >> i & 1) == 1);
				}
				boolean any = on != 0;
				upgraded(all);
				assertEquals(any, flag(all, "slayer_helpers", "enabled", false), "on when one of the three was on");
			}
		}
	}

	@Test
	void partlySavedEntriesDoWhatTheyDid() {
		for (String text : new String[] {
			"{\"voidgloom_helper\": {\"enabled\": true}}",
			"{\"tarantula_helper\": {\"enabled\": true}, \"slayer_helpers\": {\"enabled\": false}}",
			"{\"slayer_helpers\": {\"enabled\": true}, \"voidgloom_helper\": {}}",
			"{\"slayer_helpers\": {}, \"voidgloom_helper\": {\"enabled\": false}, \"tarantula_helper\": {\"enabled\": true, \"highlight_eggs\": false}}",
			"{\"slayer_helpers\": {\"enabled\": true}, \"voidgloom_helper\": {\"enabled\": \"yes\"}}"}) {
			upgraded(json(text));
		}
	}

	@Test
	void withEverythingOffTheSwitchesStayAsTheyWere() {
		JsonObject all = json("{\"slayer_helpers\": {\"enabled\": false, \"gummy_reminder\": true}, \"voidgloom_helper\": {\"enabled\": false, \"beacon_alert\": false, "
			+ "\"beacon_highlight\": true}, \"tarantula_helper\": {\"enabled\": false, \"highlight_eggs\": true}}");
		SlayerHelpersUpgrade.apply(all);
		assertEquals(json("{\"slayer_helpers\": {\"enabled\": false, \"gummy_reminder\": true, \"beacon_alert\": false, \"beacon_highlight\": true, \"highlight_eggs\": true}}"), all);
	}

	@Test
	void aConfigOfTheColorsAloneMovesThemAndSwitchesNothing() {
		JsonObject all = json("{\"voidgloom_helper\": {\"beacon_color\": {\"color\": \"#112233\", \"menu\": false}}, \"tarantula_helper\": {\"egg_color\": \"#445566\"}}");
		SlayerHelpersUpgrade.apply(all);
		assertEquals(json("{\"slayer_helpers\": {\"beacon_color\": {\"color\": \"#112233\", \"menu\": false}, \"egg_color\": \"#445566\"}}"), all);
	}

	@Test
	void aNewerValueIsNeverOverwritten() {
		String now = "{\"enabled\": true, \"gummy_reminder\": false, \"beacon_alert\": true, \"beacon_highlight\": false, \"highlight_eggs\": true}";
		JsonObject all = json("{\"slayer_helpers\": " + now + ", \"voidgloom_helper\": {\"enabled\": false, \"beacon_alert\": false, \"beacon_color\": \"#112233\"}}");
		SlayerHelpersUpgrade.apply(all);
		JsonObject expected = json(now);
		expected.addProperty("beacon_color", "#112233");
		assertEquals(expected, all.getAsJsonObject("slayer_helpers"));
		JsonObject fresh = new JsonObject();
		SlayerHelpersUpgrade.apply(fresh);
		assertTrue(fresh.isEmpty(), "nothing saved, nothing made");
	}
}
