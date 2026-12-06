package dev.tim1337.lumio.skyblock.diana;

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

/** The player's own drop message (2026-12-02): its placeholders, what a text can never be, and when a drop is told to the party. */
class OwnDropTextTest {
	private static final OwnDropText.Facts FACTS = new OwnDropText.Facts("Chimera", "Minos Inquisitor", 3, 312, "b2b", 1_200_000, 2, 40, false);
	private static final OwnDropText.Facts BARE = new OwnDropText.Facts("Minos Relic", "", -1, -1, "", 0, 1, 0, true);

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	private static String filled(String text, OwnDropText.Facts facts) {
		return OwnDropText.plain(OwnDropText.fill(text, facts));
	}

	@Test
	void thePlaceholdersAreFilledIn() {
		assertEquals("Chimera after 3 Inquisitors b2b", filled("{item} after {since} Inquisitors {b2b}", FACTS));
		assertEquals("Minos Inquisitor: 312 MF, #2", filled("{mob}: {mf} MF, #{amount}", FACTS));
		assertEquals("5.00%", filled("{percentage}", FACTS), "SBO's names work too");
		assertEquals(filled("{value}", FACTS), filled("{price}", FACTS));
		assertEquals("{unknown} {item", filled("{unknown} {item", FACTS), "what is no placeholder stays as typed");
		assertEquals("item", OwnDropText.fill("{ITEM}!", FACTS).get(0).placeholder());
	}

	@Test
	void whatIsNotKnownLeavesNoGap() {
		assertEquals("Minos Relic (LS) got", filled("{b2b} {item} {since} {mf} {ls} got {value} ", BARE));
		assertEquals("", filled("{b2b}", BARE));
	}

	@Test
	void aTextIsOneLineAndNeverACommand() {
		assertEquals("warp hub", OwnDropText.clean(" //warp hub"));
		assertEquals("a b", OwnDropText.clean("a\nb"));
		assertEquals("red", OwnDropText.clean("§cred\u0007"));
		assertEquals(OwnDropText.MOST_TYPED, OwnDropText.clean("x".repeat(500)).length());
		assertTrue(OwnDropText.party(filled("{item}".repeat(16), FACTS)).length() <= OwnDropText.MOST_MESSAGE);
		// a placeholder cannot bring one in either
		OwnDropText.Facts odd = new OwnDropText.Facts("/p leave", "", -1, -1, "b2b ×4", 0, 1, 0, false);
		assertEquals("p leave b2b x4", OwnDropText.party(filled("{item} {b2b}", odd)));
	}

	@Test
	void aChipPutsItsPlaceholderInAndTakesItOut() {
		assertEquals("{item}", OwnDropText.toggled("", "item", true));
		assertEquals("Got {item} {mf}", OwnDropText.toggled("Got {item}", "mf", true));
		assertEquals("Got {item}", OwnDropText.toggled("Got {item}", "item", true), "once");
		assertEquals("Got it", OwnDropText.toggled("Got {mf} it", "mf", false));
		String full = "x".repeat(OwnDropText.MOST_TYPED - 2);
		assertEquals(full, OwnDropText.toggled(full, "item", true), "never half a placeholder");
	}

	@Test
	void theTextsComeBackFromTheConfigAsTheyWere() {
		DianaRareDropsFeature drops = SkyBlockFeatures.DIANA_RARE_DROPS;
		JsonObject before = drops.save();
		try {
			JsonObject saved = JsonParser.parseString("{\"enabled\": true, \"own_drop\": \"MINOS_RELIC\", \"own_chimera\": \"{item} {mf}!\","
				+ " \"own_minos_relic\": \"Got {item}\", \"tell_party\": true}").getAsJsonObject();
			drops.load(saved);
			JsonObject first = drops.save();
			// the chips only show and change the text: saving and loading them again leaves every text alone
			drops.load(first.deepCopy());
			assertEquals(first, drops.save());
			assertEquals("{item} {mf}!", first.get("own_chimera").getAsString());
			assertEquals("Got {item}", first.get("own_minos_relic").getAsString());
			assertTrue(first.get("tell_party").getAsBoolean());
		} finally {
			drops.load(before);
		}
	}

	@Test
	void thePartyIsToldOnlyWhenChosen() {
		DianaRareDropsFeature drops = SkyBlockFeatures.DIANA_RARE_DROPS;
		JsonObject before = drops.save();
		try {
			drops.load(JsonParser.parseString("{\"enabled\": true}").getAsJsonObject());
			assertFalse(drops.tells(DianaDrop.CHIMERA, true), "off at first");
			drops.load(JsonParser.parseString("{\"enabled\": true, \"tell_party\": true, \"tell_drops\": {\"tell_minos_relic\": false}}").getAsJsonObject());
			assertTrue(drops.tells(DianaDrop.CHIMERA, true));
			assertFalse(drops.tells(DianaDrop.CHIMERA, false), "only in a party");
			assertFalse(drops.tells(DianaDrop.MINOS_RELIC, true), "a drop taken out");
			assertFalse(drops.tells(DianaDrop.GRIFFIN_FEATHER, true), "rare drops only");
		} finally {
			drops.load(before);
		}
	}
}
