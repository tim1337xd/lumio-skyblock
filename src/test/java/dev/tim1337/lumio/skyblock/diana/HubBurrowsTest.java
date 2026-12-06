package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The Hub's burrow list: read back as written, known only in the chunks it read, and the world's blocks win where a chunk loads. */
class HubBurrowsTest {
	@Test
	void theListKnowsItsChunksAndTheWorldWins() throws Exception {
		HubBurrows hub = new HubBurrows();
		assertFalse(hub.known());
		// a chunk read with grass at height 70 on its even columns
		hub.update(2, 3, 51, 110, (x, y, z) -> y == 70 && x % 2 == 0);
		assertTrue(hub.known() && hub.covers(40, 50));
		assertFalse(hub.covers(200, 50), "a chunk not read is not known");
		assertTrue(hub.has(32, 70, 48));
		assertFalse(hub.has(33, 70, 48), "in a chunk read, a block not listed holds none");
		HubBurrows back = HubBurrows.read(hub.write());
		assertTrue(back.has(32, 70, 48) && !back.has(33, 70, 48) && back.covers(40, 50));
		// the chunk loads and the world shows a block moved: the list takes it, and says it differed
		assertTrue(back.update(2, 3, 51, 110, (x, y, z) -> y == 71 && x == 33 && z == 48));
		assertTrue(back.has(33, 71, 48) && !back.has(32, 70, 48));
		assertFalse(back.update(2, 3, 51, 110, (x, y, z) -> y == 71 && x == 33 && z == 48), "the same again does not differ");
	}
}
