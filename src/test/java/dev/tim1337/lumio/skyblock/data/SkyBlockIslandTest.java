package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** Where the trackers are shown: not on the private island, where neither fishing nor mining is tracked. */
class SkyBlockIslandTest {
	@Test
	void miningIsNotTrackedOnThePrivateIsland() {
		assertFalse(SkyBlockIsland.miningHappensOn("Private Island"));
		assertFalse(SkyBlockIsland.miningHappensOn("The Garden"));
	}

	@Test
	void miningIsTrackedOnTheOthers() {
		for (String island : List.of("Dwarven Mines", "Crystal Hollows", "Glacite Mineshafts", "Deep Caverns", "Gold Mine", "The End", "Hub")) {
			assertTrue(SkyBlockIsland.miningHappensOn(island), island);
		}
		assertTrue(SkyBlockIsland.miningHappensOn(""), "between two worlds the island is not known");
	}

	@Test
	void theMiningIslands() {
		for (String island : List.of("Dwarven Mines", "Crystal Hollows", "Mineshaft", "Glacite Mineshafts", "Deep Caverns", "Gold Mine")) {
			assertTrue(SkyBlockIsland.isMining(island, false), island);
		}
		for (String island : List.of("Hub", "The Park", "The End", "Garden", "Private Island", "Crimson Isle")) {
			assertFalse(SkyBlockIsland.isMining(island, true), island + ", also in a zone named like one of the mines");
		}
		assertTrue(SkyBlockIsland.isMining("", true), "the player list has no area: the zone says it");
		assertFalse(SkyBlockIsland.isMining("", false));
	}
}
