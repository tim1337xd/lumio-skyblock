package dev.tim1337.lumio.skyblock.farming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Which stands are pests: by the name tag over them near the player, and by their head at any distance. The Garden of 2026-12-06 sent a pest's name tag
 * only within about 25 blocks (eight head stands, one name tag), so the pests at 30 and 60 blocks come without one.
 */
class PestBodiesTest {
	private static final String FLY = "4ceb0ed8fc2272b3d3d820676d52a38e7b2e8da8c687a233e0dabaa16c0e96df";
	private static final String BEETLE = "2739d7f4e66a7db2ea6cd414e4c4ba41df7a92455c9fc42caab014665c367ad5";
	private static final String DECORATION = "49f7cec00afe9f7c624ae8df5c033cb419f6ea41017021b9befd91970b833a5c";

	@Test
	void farPestsWithoutTheirNameTagsAreKnownByTheHeadTheNearOneShowed() {
		PestHeads heads = new PestHeads();
		PestBodies bodies = new PestBodies();
		bodies.clear();
		bodies.head(0.5, 64.6, 10.5, FLY);
		bodies.head(2.5, 64.6, 30.5, FLY);
		bodies.head(-1.5, 64.6, 60.5, FLY);
		bodies.head(4.5, 64.6, 200.5, FLY);
		bodies.tag(0.5, 66.5, 10.5, heads);
		bodies.byHead(heads);
		for (int i = 0; i < 4; i++) {
			assertTrue(bodies.pest(i), "the pest at " + new int[] {10, 30, 60, 200}[i] + " blocks");
		}
		assertTrue(bodies.learned(), "the head is new: to be saved");
	}

	@Test
	void beforeAnyNameTagWasSeenAFarPestOfAnUnknownKindIsNot() {
		PestHeads heads = new PestHeads();
		PestBodies bodies = new PestBodies();
		bodies.clear();
		bodies.head(0.5, 64.6, 60.5, BEETLE);
		bodies.byHead(heads);
		assertFalse(bodies.pest(0));
		assertFalse(bodies.learned());
		// a Beetle comes near with its name tag: the far one is known from the next look on
		bodies.clear();
		bodies.head(0.5, 64.6, 60.5, BEETLE);
		bodies.head(-3.5, 64.6, 8.5, BEETLE);
		bodies.tag(-3.5, 66.5, 8.5, heads);
		bodies.byHead(heads);
		assertTrue(bodies.pest(0));
		assertTrue(bodies.pest(1));
	}

	@Test
	void aDecorationIsNeverAPestNorLearned() {
		PestHeads heads = new PestHeads();
		PestBodies bodies = new PestBodies();
		bodies.clear();
		bodies.head(0.5, 64.6, 10.5, FLY);
		bodies.head(1.3, 64.6, 10.5, DECORATION);
		bodies.head(9.5, 64.0, 40.5, DECORATION);
		bodies.tag(0.5, 66.5, 10.5, heads);
		bodies.byHead(heads);
		assertTrue(bodies.pest(0));
		assertFalse(bodies.pest(2), "far from any name tag, with a head no pest showed");
		assertFalse(heads.known(FLY), "two heads in the name tag's reach: which one is the pest's head is not sure, nothing is learned");
		assertFalse(heads.known(DECORATION));
	}

	@Test
	void aHeadWithoutATextureIsNeverLearned() {
		PestHeads heads = new PestHeads();
		PestBodies bodies = new PestBodies();
		bodies.clear();
		bodies.head(0.5, 64.6, 10.5, "");
		bodies.head(0.5, 64.6, 40.5, "");
		bodies.tag(0.5, 66.5, 10.5, heads);
		bodies.byHead(heads);
		assertTrue(bodies.pest(0), "under its name tag it is a pest");
		assertFalse(bodies.pest(1));
		assertEquals(0, heads.size());
	}

	@Test
	void manyStandsFitAndEachLookStartsAnew() {
		PestHeads heads = new PestHeads();
		heads.learn(FLY);
		PestBodies bodies = new PestBodies();
		bodies.clear();
		for (int i = 0; i < 100; i++) {
			bodies.head(i, 64, i, i % 2 == 0 ? FLY : DECORATION);
		}
		bodies.byHead(heads);
		assertEquals(100, bodies.count());
		assertTrue(bodies.pest(98));
		assertFalse(bodies.pest(99));
		bodies.clear();
		assertEquals(0, bodies.count());
	}
}
