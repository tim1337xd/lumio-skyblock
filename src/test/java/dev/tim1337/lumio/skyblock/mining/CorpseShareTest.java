package dev.tim1337.lumio.skyblock.mining;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Where a corpse a party member shares is taken: its position is one of a mineshaft. */
class CorpseShareTest {
	@Test
	void aShareOutsideAMineshaftIsLeftOut() {
		assertFalse(CorpseHighlightFeature.takesShare(false, "Hub"));
		assertFalse(CorpseHighlightFeature.takesShare(false, "Dwarven Mines"));
	}

	@Test
	void aShareInAMineshaftIsTaken() {
		assertTrue(CorpseHighlightFeature.takesShare(true, "Mineshaft"));
		assertTrue(CorpseHighlightFeature.takesShare(true, ""));
		assertTrue(CorpseHighlightFeature.takesShare(false, ""), "just entered: the island is not known yet");
	}
}
