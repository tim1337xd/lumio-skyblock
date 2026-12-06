package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Diana › Warps without its "Warp hint" switch (2026-12-01): "Show the hint" at the guess or as a title, the warp key working with either, and
 * configs from before that loading without errors, a saved "off" dropped; the key working for the advice whichever way it shows (proposed rule
 * of 2026-12-01, on its branch until it is OKed).
 */
class DianaWarpsFeatureTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	@Test
	void theKeyWarpsForTheAdviceWhicheverWayItShows() {
		// as long as the advice stands, at the guess or as a title, also while another title has taken the warp title's place (2026-12-01)
		assertTrue(DianaWarpsFeature.keyWarps(true));
		// never without an advice
		assertFalse(DianaWarpsFeature.keyWarps(false));
	}

	@Test
	void theLineUnderTheLabelNamesTheWarpAndTheKey() {
		assertEquals("Warp: Hub · Press Mouse 5", DianaWarpsFeature.note("Hub", false, "Mouse 5"));
		assertEquals("Warp: Dark Auction · Set a key", DianaWarpsFeature.note("Dark Auction", false, ""), "unbound");
	}

	@Test
	void aWarpForTheNextTargetSaysSoBesideTheWarpWithTheKeyLast() {
		// the look-ahead's warp, for another target than the line's (2026-12-05): the user's words, then the key as in every form
		assertEquals("Warp: Wizard · next · Press R", DianaWarpsFeature.note("Wizard", true, "R"));
		assertEquals("Warp: Dark Auction · next · Set a key", DianaWarpsFeature.note("Dark Auction", true, ""), "unbound");
	}

	@Test
	void theTitleKeepsTheWarpLargeAndSaysNextInItsSecondLine() {
		// the same large line for either target: "Warp: Dark Auction · next" would be wider than a 1080p screen at the auto GUI scale
		assertEquals("Warp: Castle", DianaWarpsFeature.title("Castle"));
		assertEquals("Warp: Dark Auction", DianaWarpsFeature.title("Dark Auction"));
		assertEquals("Press R", DianaWarpsFeature.keyLine(false, "R"), "the line's own target");
		assertEquals("next · Press R", DianaWarpsFeature.keyLine(true, "R"), "another target");
		assertEquals("Set a key to warp", DianaWarpsFeature.keyLine(false, ""), "unbound");
		assertEquals("next · Set a key to warp", DianaWarpsFeature.keyLine(true, ""), "unbound, another target");
	}

	@Test
	void anOldConfigLoadsAndASavedOffIsDropped() {
		DianaWarpsFeature warps = SkyBlockFeatures.DIANA_WARPS;
		JsonObject before = warps.save();
		try {
			JsonObject old = JsonParser.parseString("""
				{"enabled": true, "warp_hint": false, "warps": {"warp_wizard": true}, "warp_saves": "HUNDRED", "not_near": "THIRTY"}
				""").getAsJsonObject();
			JsonObject all = new JsonObject();
			all.add(DianaSettingsMove.WARPS, old);
			DianaSettingsUpgrade.apply(all);
			assertDoesNotThrow(() -> warps.load(old));
			assertEquals(DianaWarpsFeature.HintPlace.GUESS, warps.place(), "the hint shows at the guess, as before");
			JsonObject saved = warps.save();
			assertFalse(saved.has("warp_hint"), "the former switch is not saved again");
			assertEquals("GUESS", saved.get(DianaWarpsFeature.SHOW_KEY).getAsString());
			// the rest is kept as before
			assertEquals(100f, saved.get(DianaWarpsFeature.SAVES_KEY).getAsFloat());
			assertEquals(30f, saved.get(DianaWarpsFeature.DIG_FIRST_KEY).getAsFloat());
			// the choice itself is saved and read back
			JsonObject title = JsonParser.parseString("{\"enabled\": true, \"show_hint\": \"TITLE\"}").getAsJsonObject();
			warps.load(title);
			assertEquals(DianaWarpsFeature.HintPlace.TITLE, warps.place());
			// a value it does not know changes nothing and breaks nothing
			assertDoesNotThrow(() -> warps.load(JsonParser.parseString("{\"show_hint\": \"BANNER\", \"warp_hint\": \"yes\"}").getAsJsonObject()));
			assertEquals(DianaWarpsFeature.HintPlace.TITLE, warps.place());
		} finally {
			warps.load(before);
		}
	}
}
