package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.util.Map;

/** The former single Diana module's settings go to the separate features with every value kept. */
class DianaSettingsMoveTest {
	private static final String OLD = """
		{"enabled": true, "burrow_guess": true, "arrow_guess": false, "nearby": false, "start_color": {"color": "#112233"},
		 "chain_title": true, "warp_hint": true, "warps": {"warp_wizard": true}, "warp_saves": "HUNDRED", "drop_title": false, "drop_detail": false,
		 "drop_sound": false, "mobs_panel": true, "profit_panel": false, "since_panel": true, "count": "SESSION", "pause_idle": "FIVE",
		 "highlight": false, "shuriken_tag": true, "party_waypoints": false, "share_mob": true,
		 "answers": true, "commands": {"command_inq": false}}
		""";

	private static boolean enabled(Map<String, JsonObject> parts, String id) {
		return parts.get(id).get("enabled").getAsBoolean();
	}

	@Test
	void everyValueGoesToItsFeature() {
		Map<String, JsonObject> parts = DianaSettingsMove.split(JsonParser.parseString(OLD).getAsJsonObject());
		assertTrue(enabled(parts, DianaSettingsMove.GUESS));
		assertFalse(parts.get(DianaSettingsMove.GUESS).get("arrow_guess").getAsBoolean());
		assertTrue(parts.get(DianaSettingsMove.GUESS).get("chain_title").getAsBoolean());
		// a part whose own switch was off inside the module starts off, its values kept
		assertFalse(enabled(parts, DianaSettingsMove.NEARBY));
		assertEquals("#112233", parts.get(DianaSettingsMove.NEARBY).getAsJsonObject("start_color").get("color").getAsString());
		assertTrue(enabled(parts, DianaSettingsMove.WARPS));
		assertEquals("HUNDRED", parts.get(DianaSettingsMove.WARPS).get("warp_saves").getAsString());
		assertTrue(parts.get(DianaSettingsMove.WARPS).getAsJsonObject("warps").get("warp_wizard").getAsBoolean());
		assertFalse(enabled(parts, DianaSettingsMove.RARE_DROPS));
		assertFalse(parts.get(DianaSettingsMove.RARE_DROPS).get("drop_sound").getAsBoolean());
		assertTrue(enabled(parts, DianaSettingsMove.MOBS));
		assertEquals("SESSION", parts.get(DianaSettingsMove.MOBS).get("count").getAsString());
		assertEquals("FIVE", parts.get(DianaSettingsMove.MOBS).get("pause_idle").getAsString());
		assertFalse(enabled(parts, DianaSettingsMove.PROFIT));
		assertTrue(enabled(parts, DianaSettingsMove.SINCE));
		assertTrue(enabled(parts, DianaSettingsMove.RARE_MOBS));
		assertTrue(parts.get(DianaSettingsMove.RARE_MOBS).get("share_mob").getAsBoolean());
		assertTrue(parts.get(DianaSettingsMove.PARTY).get(DianaSettingsMove.PARTY_ANSWERS).getAsBoolean());
		assertFalse(parts.get(DianaSettingsMove.PARTY).getAsJsonObject(DianaSettingsMove.PARTY_COMMANDS).get("command_inq").getAsBoolean());
	}

	/** Each panel became a feature of its own (2026-12-01): on where the former Panels feature and its own switch inside it were. */
	@Test
	void eachPanelTakesItsSwitchFromTheFormerPanelsFeature() {
		Map<String, Boolean> on = DianaSettingsMove.panelSwitches(new boolean[] {true, true, false, true});
		assertEquals(Map.of(DianaSettingsMove.MOBS, true, DianaSettingsMove.LOOT, false, DianaSettingsMove.SINCE, true), on);
		Map<String, Boolean> off = DianaSettingsMove.panelSwitches(new boolean[] {false, true, true, true});
		assertFalse(off.containsValue(true), "Panels off: every panel off, whatever its own switch inside it");
	}

	@Test
	void dianaOffLeavesEveryPartOff() {
		JsonObject old = JsonParser.parseString(OLD).getAsJsonObject();
		old.addProperty("enabled", false);
		for (Map.Entry<String, JsonObject> part : DianaSettingsMove.split(old).entrySet()) {
			if (!part.getKey().equals(DianaSettingsMove.PARTY)) {
				assertFalse(part.getValue().get("enabled").getAsBoolean(), part.getKey());
			}
		}
	}

	@Test
	void onlyTheFormerSectionIsMoved() {
		assertTrue(DianaSettingsMove.needed(JsonParser.parseString(OLD).getAsJsonObject()));
		assertFalse(DianaSettingsMove.needed(JsonParser.parseString("{\"enabled\": false}").getAsJsonObject()));
		assertFalse(DianaSettingsMove.needed(null));
	}

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	@Test
	void eightFeaturesBecomeFiveAndWhatWasOnStaysOn() {
		Map<String, JsonObject> saved = new java.util.LinkedHashMap<>();
		saved.put(DianaSettingsMove.GUESS, json("{\"enabled\": true, \"arrow_guess\": false, \"several\": true, \"line_color\": 16711680}"));
		saved.put(DianaSettingsMove.NEARBY, json("{\"enabled\": true, \"start_color\": 255}"));
		saved.put(DianaSettingsMove.MOBS, json("{\"enabled\": true, \"only_mine\": false}"));
		saved.put(DianaSettingsMove.SINCE, json("{\"enabled\": false}"));
		saved.put(DianaSettingsMove.DROPS, json("{\"enabled\": true}"));
		saved.put(DianaSettingsMove.PROFIT, json("{\"enabled\": false}"));
		saved.put(DianaSettingsMove.RARE_DROPS, json("{\"enabled\": true}"));
		Map<String, JsonObject> five = DianaSettingsMove.toFive(saved);
		JsonObject burrows = five.get(DianaSettingsMove.GUESS);
		assertTrue(burrows.get("enabled").getAsBoolean());
		assertTrue(burrows.get("spade_guess").getAsBoolean());
		assertFalse(burrows.get("arrow_guess").getAsBoolean(), "the arrow guess stays as it was");
		assertTrue(burrows.get("near_me").getAsBoolean(), "Burrows near you was on");
		assertEquals(16711680, burrows.get("guess_color").getAsInt(), "the line's own color becomes the guess color");
		JsonObject panels = five.get(DianaSettingsMove.PANELS);
		assertTrue(panels.get("enabled").getAsBoolean());
		assertTrue(panels.get("mobs").getAsBoolean());
		assertFalse(panels.get("stats").getAsBoolean());
		assertTrue(panels.get("loot").getAsBoolean(), "the drops panel was on: its place is the loot panel");
		assertFalse(panels.get("only_mine").getAsBoolean());
		assertTrue(five.get(DianaSettingsMove.DROP_ALERTS).get("diana_titles").getAsBoolean(), "Rare drops was on");
	}

	@Test
	void onlyBurrowsNearYouMakesBurrowsWithoutGuesses() {
		Map<String, JsonObject> saved = Map.of(DianaSettingsMove.GUESS, json("{\"enabled\": false}"), DianaSettingsMove.NEARBY, json("{\"enabled\": true}"));
		JsonObject burrows = DianaSettingsMove.toFive(saved).get(DianaSettingsMove.GUESS);
		assertTrue(burrows.get("enabled").getAsBoolean());
		assertFalse(burrows.get("spade_guess").getAsBoolean());
		assertFalse(burrows.get("arrow_guess").getAsBoolean());
		assertTrue(burrows.get("near_me").getAsBoolean());
		JsonObject panels = DianaSettingsMove.toFive(saved).get(DianaSettingsMove.PANELS);
		assertFalse(panels.get("enabled").getAsBoolean(), "no panel was on");
	}

	@Test
	void theFormerSwitchAndDistanceBecomeDigNearbyFirst() {
		assertEquals(0, DianaSettingsMove.digFirstBlocks(json("{\"quiet_near_burrow\": false, \"quiet_within\": \"HUNDRED\"}")));
		assertEquals(100, DianaSettingsMove.digFirstBlocks(json("{\"quiet_near_burrow\": true, \"quiet_within\": \"HUNDRED\"}")));
		assertEquals(60, DianaSettingsMove.digFirstBlocks(json("{}")));
	}

	@Test
	void theFormerChoicesBecomeTheSliders() {
		// "Not near a burrow": Off, within 30, 60, 100 blocks
		assertEquals(0, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": \"OFF\"}")));
		assertEquals(30, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": \"THIRTY\"}")));
		assertEquals(60, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": \"SIXTY\"}")));
		assertEquals(100, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": \"HUNDRED\"}")));
		// the choice wins over the older switch it was made from
		assertEquals(30, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": \"THIRTY\", \"quiet_near_burrow\": false}")));
		// "Only when it saves": 30, 60, 100, and 150 kept within the slider's 100
		assertEquals(30, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": \"THIRTY\"}")));
		assertEquals(60, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": \"SIXTY\"}")));
		assertEquals(100, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": \"HUNDRED\"}")));
		assertEquals(100, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": \"ONE_FIFTY\"}")));
		// nothing saved: SBO's values (2026-12-05)
		assertEquals(22, DianaSettingsMove.savesBlocks(json("{}")));
		assertEquals(60, DianaSettingsMove.digFirstBlocks(json("{}")));
	}

	@Test
	void numbersAreRoundedToWholeBlocks() {
		assertEquals(22, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": 22}")));
		assertEquals(25, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": 24.6}")));
		assertEquals(0, DianaSettingsMove.savesBlocks(json("{\"warp_saves\": -12}")));
		assertEquals(100, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": 140}")));
		// an unknown word keeps the value at first
		assertEquals(60, DianaSettingsMove.digFirstBlocks(json("{\"not_near\": \"FAR\"}")));
	}
}
