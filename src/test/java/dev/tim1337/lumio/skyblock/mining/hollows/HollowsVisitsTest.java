package dev.tim1337.lumio.skyblock.mining.hollows;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** When the scoreboard's area marks a place: once, as it is entered, and only with the lobby known. */
class HollowsVisitsTest {
	@Test
	void aLobbyLineReadLateStillMarksThePlace() {
		HollowsMapFeature.Visits visits = new HollowsMapFeature.Visits();
		assertNull(visits.entered("Mines of Divan", ""), "no lobby to keep it in yet");
		assertEquals(HollowsStructure.MINES_OF_DIVAN, visits.entered("Mines of Divan", "m14AB"));
	}

	@Test
	void aPlaceIsMarkedOnceWhileThePlayerStaysInIt() {
		HollowsMapFeature.Visits visits = new HollowsMapFeature.Visits();
		assertEquals(HollowsStructure.MINES_OF_DIVAN, visits.entered("Mines of Divan", "m14AB"));
		assertNull(visits.entered("Mines of Divan", "m14AB"));
		assertNull(visits.entered("Mithril Deposits", "m14AB"));
		assertEquals(HollowsStructure.MINES_OF_DIVAN, visits.entered("Mines of Divan", "m14AB"));
	}

	@Test
	void theLobbyLeftGetsNoPlaceOfTheNextWorld() {
		HollowsMapFeature.Visits visits = new HollowsMapFeature.Visits();
		Object left = new Object();
		Object next = new Object();
		visits.read("m14AB", left);
		assertEquals("m14AB", visits.lobbyIn(left));
		assertEquals("", visits.lobbyIn(next), "its lobby line is not read yet");
		visits.read("m22CD", next);
		assertEquals("m22CD", visits.lobbyIn(next));
	}

	@Test
	void theShareKeyWaitsUntilTheNewLobbyIsRead() {
		HollowsMapFeature.Visits visits = new HollowsMapFeature.Visits();
		Object left = new Object();
		Object next = new Object();
		visits.read("m14AB", left);
		assertEquals(HollowsMapFeature.Press.SHARE, visits.press("Crystal Hollows", left));
		// right after the change, also while the island's name has not come yet
		assertEquals(HollowsMapFeature.Press.NOT_READ, visits.press("Crystal Hollows", next), "the places known are those of the lobby just left");
		assertEquals(HollowsMapFeature.Press.NOT_READ, visits.press("", next));
		// read, but its lobby line was not there
		visits.read("", next);
		assertEquals(HollowsMapFeature.Press.NOT_READ, visits.press("Crystal Hollows", next));
		visits.read("m22CD", next);
		assertEquals(HollowsMapFeature.Press.SHARE, visits.press("Crystal Hollows", next));
	}

	@Test
	void theShareKeyIsSilentOutsideTheCrystalHollows() {
		HollowsMapFeature.Visits visits = new HollowsMapFeature.Visits();
		Object left = new Object();
		visits.read("m14AB", left);
		assertEquals(HollowsMapFeature.Press.ELSEWHERE, visits.press("Hub", new Object()));
		assertEquals(HollowsMapFeature.Press.ELSEWHERE, visits.press("Hub", left));
	}
}
