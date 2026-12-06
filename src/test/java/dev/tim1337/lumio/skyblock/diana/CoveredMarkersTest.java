package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When a marker is dimmed because a dying mob leaves nothing of its block to hit, and what it then looks like. */
class CoveredMarkersTest {
	private static final int[] BLOCK = {0, 63, 3};
	private static final double REACH = 4.5;

	private final CoveredMarkers markers = new CoveredMarkers();

	@Test
	void dimsOnceNothingWasOpenForAMoment() {
		for (int tick = 1; tick < CoveredMarkers.DIM_AFTER_TICKS; tick++) {
			assertFalse(markers.step("1", true));
			assertFalse(markers.dimmed("1"));
		}
		assertTrue(markers.step("1", true));
		assertTrue(markers.dimmed("1"));
		// it stays so, told only once, and no other marker is touched
		assertFalse(markers.step("1", true));
		assertTrue(markers.dimmed("1"));
		assertFalse(markers.dimmed("2"));
	}

	@Test
	void isNormalAgainInTheTickAPartOpensOrTheMobGoes() {
		cover("1");
		assertTrue(markers.step("1", false));
		assertFalse(markers.dimmed("1"));
		assertTrue(markers.isEmpty());
		assertFalse(markers.step("1", false));
	}

	@Test
	void aPlayerMovingAtTheEdgeSeesNoFlicker() {
		for (int tick = 0; tick < 40; tick++) {
			assertFalse(markers.step("1", tick % CoveredMarkers.DIM_AFTER_TICKS != 0));
			assertFalse(markers.dimmed("1"));
		}
	}

	@Test
	void aMarkerThatWentStartsAnew() {
		cover("1");
		markers.forget("1");
		assertFalse(markers.dimmed("1"));
		cover("1");
		markers.clear();
		assertFalse(markers.dimmed("1"));
		assertTrue(markers.isEmpty());
	}

	@Test
	void onlyADyingMobInReachThatLeavesNothingCovers() {
		OpenFaces faces = new OpenFaces();
		OpenFaces.Boxes none = new OpenFaces.Boxes();
		OpenFaces.Boxes half = new OpenFaces.Boxes();
		half.add(-0.1, 64, 1.7, 0.5, 65.95, 2.3);
		OpenFaces.Boxes wide = new OpenFaces.Boxes();
		wide.add(-1, 62, 1.5, 2, 66, 2.5);
		assertFalse(covered(faces, 0.5, none, none), "no dying mob");
		assertFalse(covered(faces, 0.5, half, none), "a part is open");
		assertTrue(covered(faces, 0.5, wide, none), "nothing is open");
		assertFalse(covered(faces, -3, wide, none), "out of reach");
		assertFalse(covered(faces, 0.5, none, wide), "something else hides it, no dying mob");
		assertFalse(covered(faces, 0.5, wide, wide), "hidden without the dying mob too");
	}

	@Test
	void aDimmedMarkerIsFaintAndDarkerAndOneOfTheDimCandidatesStaysSmall() {
		for (AddonWaypoints.Look look : new AddonWaypoints.Look[] {AddonWaypoints.Look.BLOCK, AddonWaypoints.Look.BLOCK_BEAM}) {
			assertEquals(look, DianaMarkerPlan.look(look, false));
			assertEquals(AddonWaypoints.Look.BLOCK_FAINT, DianaMarkerPlan.look(look, true));
		}
		assertEquals(AddonWaypoints.Look.BLOCK_DIM, DianaMarkerPlan.look(AddonWaypoints.Look.BLOCK_DIM, true));
		assertEquals(0xFF8040, DianaMarkerPlan.rgb(0xFF8040, false));
		assertEquals(0x7F4020, DianaMarkerPlan.rgb(0xFF8040, true));
	}

	private static boolean covered(OpenFaces faces, double eyeZ, OpenFaces.Boxes dying, OpenFaces.Boxes others) {
		faces.look(BLOCK, 0.5, 65.62, eyeZ, REACH, dying, others);
		return faces.covered();
	}

	private void cover(String key) {
		for (int tick = 0; tick < CoveredMarkers.DIM_AFTER_TICKS; tick++) {
			markers.step(key, true);
		}
		assertTrue(markers.dimmed(key));
	}
}
