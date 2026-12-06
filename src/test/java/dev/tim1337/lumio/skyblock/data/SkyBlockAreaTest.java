package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

/** What the place and the slayer quest are told from: the island before the zone's words, and the sidebar's lines. */
class SkyBlockAreaTest {
	@AfterEach
	void nothingRead() {
		SkyBlockArea.readLines(List.of("Slayer Quest", "", ""), "");
		SkyBlockArea.readLines(List.of(), "");
	}

	@Test
	void aZoneNamedLikeTheMinesOnAnotherIslandIsNoMine() {
		assertFalse(SkyBlockArea.mines("The Park", "Jungle Island"));
	}

	@Test
	void theMinesAreToldByTheIslandOrWhileItIsNotKnownByTheZone() {
		assertTrue(SkyBlockArea.mines("Crystal Hollows", "Jungle"));
		assertTrue(SkyBlockArea.mines("Dwarven Mines", "Great Ice Wall"));
		assertTrue(SkyBlockArea.mines("Mineshaft", "Glacite Mineshafts"));
		assertTrue(SkyBlockArea.mines("", "Goblin Burrows"), "the player list is not there yet");
		assertTrue(SkyBlockArea.mines("Glacite Tunnels", ""), "an island no place knows, named like the mines");
		assertFalse(SkyBlockArea.mines("", "Village"));
		assertFalse(SkyBlockArea.mines("", ""));
	}

	@Test
	void theBossIsNoLongerUpOnceTheQuestIsGone() {
		SkyBlockArea.readLines(List.of("Slayer Quest", "Revenant Horror IV", "Slay the boss!"), "");
		assertTrue(SkyBlockArea.slayerBossUp());
		SkyBlockArea.readLines(List.of(), "");
		assertTrue(SkyBlockArea.slayerBossUp(), "an empty sidebar says nothing about the quest");
		SkyBlockArea.readLines(List.of("Purse: 1,000"), "");
		assertFalse(SkyBlockArea.slayerBossUp(), "the quest ended without \"Boss slain!\"");
	}
}
