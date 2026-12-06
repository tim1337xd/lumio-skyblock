package dev.tim1337.lumio.skyblock.misc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** When No paths from grass keeps a block: the switch, SkyBlock, the island, the tool and the block. */
class NoGrassPathsTest {
	private static final String HUB = "Hub";

	private static boolean keeps(String island, boolean shovel, String id) {
		return NoGrassPathsFeature.applies(true, true, island, false, shovel, id, true);
	}

	@Test
	void aShovelOnGrassInTheHubKeepsTheGrass() {
		assertTrue(keeps(HUB, true, null), "a plain shovel");
		assertTrue(keeps(HUB, true, "IRON_SHOVEL"), "a SkyBlock shovel");
		assertTrue(keeps("The Park", true, null));
		assertTrue(keeps("", true, null), "an island not known yet still counts as SkyBlock");
	}

	@Test
	void theDianaSpadesCountByTheirId() {
		assertTrue(keeps(HUB, false, "ANCESTRAL_SPADE"));
		assertTrue(keeps(HUB, false, "ARCHAIC_SPADE"));
		assertTrue(keeps(HUB, false, "DEIFIC_SPADE"));
		assertTrue(keeps(HUB, true, "ANCESTRAL_SPADE"), "the spade is a shovel to the game as well");
	}

	@Test
	void otherToolsDoNot() {
		assertFalse(keeps(HUB, false, null), "no shovel, no id");
		assertFalse(keeps(HUB, false, "TREECAPITATOR_AXE"));
		assertFalse(keeps(HUB, false, "ANCESTRAL_SPADE_FRAGMENT"), "only the spades themselves");
	}

	@Test
	void notOnTheOwnIslandOrInTheGarden() {
		assertFalse(keeps("Private Island", true, null));
		assertFalse(keeps("private island", true, "ANCESTRAL_SPADE"), "the name in any case");
		assertFalse(keeps("Garden", true, null));
		assertFalse(keeps("The Garden", true, null));
		assertFalse(NoGrassPathsFeature.applies(true, true, HUB, true, true, null, true), "in the Garden by the scoreboard's zone");
	}

	@Test
	void onlyForAPathWithTheSwitchOnInSkyBlock() {
		assertFalse(NoGrassPathsFeature.applies(true, true, HUB, false, true, null, false), "a block that does not become a path");
		assertFalse(NoGrassPathsFeature.applies(false, true, HUB, false, true, "ANCESTRAL_SPADE", true), "the switch off");
		assertFalse(NoGrassPathsFeature.applies(true, false, HUB, false, true, "ANCESTRAL_SPADE", true), "not in SkyBlock");
	}
}
