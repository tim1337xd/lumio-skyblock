package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The markers of rare mobs party members shared: one per sender and mob, and each goes when it died, its spot is empty, or its time is up. */
class SharedRareMobsTest {
	private static final long STAY = 30_000L;

	/** The markers shown now, by key, as the waypoints would be. */
	private final Map<String, String> shown = new LinkedHashMap<>();
	private final SharedRareMobs mobs = new SharedRareMobs("k:", new SharedRareMobs.Shower() {
		@Override
		public void show(String key, SharedRareMobs.Marker marker) {
			shown.put(key, marker.mob.title() + " " + marker.x + " " + marker.y + " " + marker.z);
		}

		@Override
		public void remove(String key) {
			shown.remove(key);
		}
	});

	private static PartyShare.Shared share(String sender, DianaMob mob, int x) {
		return new PartyShare.Shared(sender, mob, x, 70, 0);
	}

	@Test
	void aNewLineForTheSameMobAndSenderReplacesItsMarker() {
		assertTrue(mobs.add(share("Friend", DianaMob.SPHINX, 10), 0), "a new marker: its title shows");
		assertFalse(mobs.add(share("Friend", DianaMob.SPHINX, 20), 1_000), "only moved: no second title for the same mob");
		assertEquals(Map.of("k:friend_sphinx", "Sphinx 20 70 0"), shown);
		// another mob of the same sender, or the same mob of another sender, is a marker of its own
		mobs.add(share("Friend", DianaMob.KING_MINOS, 30), 2_000);
		mobs.add(share("Other", DianaMob.SPHINX, 40), 3_000);
		assertEquals(3, shown.size());
		// the replaced one's time starts again
		mobs.expire(1_000 + STAY - 1, STAY);
		assertTrue(shown.containsKey("k:friend_sphinx"));
		mobs.expire(1_000 + STAY, STAY);
		assertEquals(List.of("k:friend_king_minos", "k:other_sphinx"), List.copyOf(shown.keySet()));
	}

	@Test
	void aFewAtMostTheOldestGoingFirst() {
		for (int i = 0; i <= SharedRareMobs.MOST; i++) {
			mobs.add(share("P" + i, DianaMob.MANTICORE, i), i);
		}
		assertEquals(SharedRareMobs.MOST, shown.size());
		assertTrue(!shown.containsKey("k:p0_manticore"));
	}

	@Test
	void aDeadLineTakesTheSendersMarkerOfThatMob() {
		mobs.add(share("Friend", DianaMob.SPHINX, 1), 0);
		mobs.add(share("Friend", DianaMob.KING_MINOS, 2), 0);
		mobs.add(share("Other", DianaMob.SPHINX, 3), 0);
		mobs.dead(PartyShare.dead("Party > [MVP+] Friend: [SBO] Took 11.4s to kill the Sphinx!"));
		assertEquals(List.of("k:friend_king_minos", "k:other_sphinx"), List.copyOf(shown.keySet()));
		// SkyHanni's line names no mob: all of the sender's go
		mobs.add(share("Friend", DianaMob.SPHINX, 1), 0);
		mobs.dead(PartyShare.dead("Party > Friend: Rare Diana Mob dead!"));
		assertEquals(List.of("k:other_sphinx"), List.copyOf(shown.keySet()));
	}

	@Test
	void anEmptySpotTakesItsMarkerAfterAFewSeconds() {
		mobs.add(share("Friend", DianaMob.SPHINX, 100), 0);
		List<SharedRareMobs.Marker> at = new ArrayList<>();
		// far from the spot: nothing looked at
		assertEquals(0, mobs.atSpot(0, 70, 0, at).size());
		// at the spot with the mob there: it stays
		mobs.atSpot(100.5, 70, 0.5, at);
		assertEquals(1, at.size());
		mobs.spotLooked(at.getFirst(), true, 1_000);
		mobs.spotLooked(at.getFirst(), true, 10_000);
		assertEquals(1, shown.size());
		// no mob: it goes after the wait, not before
		mobs.spotLooked(at.getFirst(), false, 11_000);
		mobs.spotLooked(at.getFirst(), false, 11_000 + SharedRareMobs.EMPTY_SPOT_MILLIS - 1);
		assertEquals(1, shown.size());
		// leaving the spot starts the wait again
		mobs.leftSpots(List.of());
		mobs.spotLooked(at.getFirst(), false, 20_000);
		mobs.spotLooked(at.getFirst(), false, 20_000 + SharedRareMobs.EMPTY_SPOT_MILLIS - 1);
		assertEquals(1, shown.size());
		mobs.spotLooked(at.getFirst(), false, 20_000 + SharedRareMobs.EMPTY_SPOT_MILLIS);
		assertTrue(shown.isEmpty());
	}

	/** E3 of 2026-12-01, each way a marker is shown and goes, one by one. */
	@Test
	void drawnThroughTerrainWithItsLabelAndTheSlimBeam() {
		// SHARED (2026-12-02): the whole block, seen through walls, with the thicker slim beam and a glow, the larger label on; ranked above all
		assertEquals(dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints.Look.SHARED, SharedRareMobs.LOOK);
		assertEquals(dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints.Rank.SHARED, SharedRareMobs.RANK);
		assertTrue(SharedRareMobs.LABELLED);
	}

	@Test
	void staysForThirtySeconds() {
		assertEquals(30_000L, SharedRareMobs.STAY_MILLIS);
		mobs.add(share("Friend", DianaMob.SPHINX, 1), 0);
		mobs.expire(SharedRareMobs.STAY_MILLIS - 1, SharedRareMobs.STAY_MILLIS);
		assertEquals(1, shown.size(), "kept until its time is up");
		mobs.expire(SharedRareMobs.STAY_MILLIS, SharedRareMobs.STAY_MILLIS);
		assertTrue(shown.isEmpty(), "gone after 30 s");
	}

	@Test
	void goneOnLeavingTheHubTheRitualOrTheServer() {
		assertTrue(SharedRareMobs.keptHere(true, false, true), "in the Hub during the ritual");
		assertFalse(SharedRareMobs.keptHere(false, false, true), "the Hub or the ritual left");
		assertFalse(SharedRareMobs.keptHere(true, true, true), "another server or lobby");
		assertFalse(SharedRareMobs.keptHere(true, false, false), "the party waypoints off");
	}

	@Test
	void onlyAMobInSightNearTheSpotKeepsTheMarker() {
		mobs.add(share("Friend", DianaMob.SPHINX, 100), 0);
		List<SharedRareMobs.Marker> at = new ArrayList<>();
		mobs.atSpot(100.5, 70, 0.5, at);
		SharedRareMobs.Marker marker = at.getFirst();
		double[] near = {104.5, 71.5, 3.5};
		double[] far = {100.5 + SharedRareMobs.MOB_NEAR_SPOT_BLOCKS + 1, 71.5, 0.5};
		SharedRareMobs.LineOfSight open = (x, y, z) -> true;
		SharedRareMobs.LineOfSight hill = (x, y, z) -> false;
		// its tag clear, or only the body under it
		SharedRareMobs.LineOfSight bodyOnly = (x, y, z) -> y < 71;
		assertTrue(SharedRareMobs.mobInSight(marker, near, 1, 1.5, open), "near the spot and in sight");
		assertTrue(SharedRareMobs.mobInSight(marker, near, 1, 1.5, bodyOnly), "the body in sight under its tag");
		assertFalse(SharedRareMobs.mobInSight(marker, near, 1, 1.5, hill), "behind a hill: not in sight");
		assertFalse(SharedRareMobs.mobInSight(marker, far, 1, 1.5, open), "in sight but far from the spot: another one");
		assertFalse(SharedRareMobs.mobInSight(marker, near, 0, 1.5, open), "no such mob at all");
		// a mob behind a hill counts as none: the marker goes after the wait
		boolean seen = SharedRareMobs.mobInSight(marker, near, 1, 1.5, hill);
		mobs.spotLooked(marker, seen, 1_000);
		mobs.spotLooked(marker, seen, 1_000 + SharedRareMobs.EMPTY_SPOT_MILLIS);
		assertTrue(shown.isEmpty());
	}

	@Test
	void goneWhenReportedDead() {
		mobs.add(share("Friend", DianaMob.MINOS_INQUISITOR, 1), 0);
		mobs.dead(PartyShare.dead("Party > [MVP+] Friend: Inquisitor dead!"));
		assertTrue(shown.isEmpty());
	}

/** The line and the warp hint lead to the newest line's marker (SBO's "Rare Mob Line"); a line that moves a marker makes it the newest. */	@Test	void theNewestLeadsTheLine() {		assertEquals(null, mobs.newest());		mobs.add(share("Friend", DianaMob.SPHINX, 1), 0);		mobs.add(share("Other", DianaMob.KING_MINOS, 2), 1_000);		assertEquals(DianaMob.KING_MINOS, mobs.newest().mob);		mobs.add(share("Friend", DianaMob.SPHINX, 5), 2_000);		assertEquals(DianaMob.SPHINX, mobs.newest().mob, "moved: the newest again");		assertEquals(5, mobs.newest().x);		mobs.dead(PartyShare.dead("Party > Friend: Sphinx dead!"));		assertEquals(DianaMob.KING_MINOS, mobs.newest().mob, "gone: the one before leads");		assertEquals("k:other_king_minos", mobs.key(mobs.newest()));	}
	@Test
	void clearTakesAll() {
		mobs.add(share("Friend", DianaMob.SPHINX, 1), 0);
		mobs.add(share("Other", DianaMob.MINOS_INQUISITOR, 2), 0);
		mobs.clear();
		assertTrue(shown.isEmpty());
		assertTrue(mobs.isEmpty());
	}
}
