package dev.tim1337.lumio.skyblock.data;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A head's texture property comes from the server: read only at the size the game's have, and anything odd gives no texture. */
class SkullTexturesTest {
	private static String property(String json) {
		return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void aHeadsTextureIdIsRead() {
		String id = "a".repeat(64);
		assertEquals(id, SkullTextures.ofProperty(property("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + id + "\"}}}")));
	}

	@Test
	void anOddOrOversizedPropertyGivesNone() {
		assertEquals("", SkullTextures.ofProperty(null));
		assertEquals("", SkullTextures.ofProperty(""));
		assertEquals("", SkullTextures.ofProperty("not base64 !!"));
		assertEquals("", SkullTextures.ofProperty(property("{\"url\":\"x/" + "b".repeat(64) + "\"," + "\"pad\":\"" + "c".repeat(10_000) + "\"}")),
			"a property far longer than the game's is not decoded");
		assertEquals("", SkullTextures.ofProperty(property("{\"url\":\"x/" + "d".repeat(500) + "\"}")), "an id far longer than the game's");
		assertEquals("", SkullTextures.ofProperty(property("{\"url\" " + " ".repeat(2_000))));
	}
}
