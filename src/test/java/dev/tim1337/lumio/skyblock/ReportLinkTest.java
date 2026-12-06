package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * "Report a problem" on the add-on's pages (F7 / M7, Diana) leads to the issues page the add-on names in its fabric.mod.json (Lumio reads it when
 * the add-on registers its pages); it must be the add-on's own repo, never Lumio's.
 */
class ReportLinkTest {
	private static final String OWN_ISSUES = "https://github.com/tim1337xd/Lumio-SkyBlock/issues";

	@Test
	void theAddonPagesLinkToTheAddonRepo() throws IOException {
		// the copy the build made, with its placeholders filled in
		JsonObject mod;
		try (InputStream in = ReportLinkTest.class.getResourceAsStream("/fabric.mod.json")) {
			mod = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
		assertEquals(OWN_ISSUES, mod.getAsJsonObject("contact").get("issues").getAsString());
	}
}
