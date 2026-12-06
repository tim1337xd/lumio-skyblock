package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The spade guess on trails drawn by the curve model: near, middle and far, flat and up a hill, each back to its burrow's block. They test the
 * solver; whether the game draws its trails this way is what the recordings on the Alpha network check.
 */
class SpadeCurveTest {
	private static final double[] EYES = {10.3, 71.62, -4.8};

	/** @return a spade use toward a burrow block, with its trail's first points */
	private static SpadeCurve use(int[] burrow, int points) {
		double[] top = {burrow[0] + 0.5, burrow[1] + 1.0, burrow[2] + 0.5};
		// the player looks roughly toward the burrow, a little up
		double[] look = {top[0] - EYES[0], 0.25 * Math.hypot(top[0] - EYES[0], top[2] - EYES[2]), top[2] - EYES[2]};
		double length = Math.sqrt(look[0] * look[0] + look[1] * look[1] + look[2] * look[2]);
		for (int axis = 0; axis < 3; axis++) {
			look[axis] /= length;
		}
		double[] first = {EYES[0] + look[0], EYES[1] + look[1], EYES[2] + look[2]};
		double distance = Math.sqrt(Math.pow(top[0] - first[0], 2) + Math.pow(top[1] - first[1], 2) + Math.pow(top[2] - first[2], 2));
		double steps = SpadeCurve.steps(distance);
		SpadeCurve curve = new SpadeCurve(EYES[0], EYES[1], EYES[2], look[0], look[1], look[2]);
		for (int i = 0; i < points && i <= steps; i++) {
			double[] point = SpadeCurve.curve(first, look, top, i / steps);
			curve.add(point[0], point[1], point[2]);
		}
		return curve;
	}

	@Test
	void nearMiddleAndFarBurrowsFromAFewPoints() {
		int[][] burrows = {{25, 70, 3}, {-48, 68, 61}, {140, 74, -120}, {-210, 66, -15}, {60, 82, 190}};
		for (int[] burrow : burrows) {
			for (int points : new int[] {3, 5, 12}) {
				SpadeCurve.Place place = use(burrow, points).place();
				assertNotNull(place);
				assertArrayEquals(burrow, place.block(), "burrow " + burrow[0] + " " + burrow[1] + " " + burrow[2] + " from " + points + " points");
			}
		}
	}

	@Test
	void twoPointsGiveAStretchAroundTheBurrow() {
		int[] burrow = {-48, 68, 61};
		SpadeCurve curve = use(burrow, 2);
		assertNull(curve.place());
		SpadeCurve.Stretch stretch = curve.stretch();
		assertNotNull(stretch);
		double near = Math.hypot(stretch.near().x() - EYES[0], stretch.near().z() - EYES[2]);
		double far = Math.hypot(stretch.far().x() - EYES[0], stretch.far().z() - EYES[2]);
		double real = Math.hypot(burrow[0] + 0.5 - EYES[0], burrow[2] + 0.5 - EYES[2]);
		assertTrue(near <= real + 1.5 && real <= far + 1.5, near + " .. " + far + " should hold " + real);
	}

	@Test
	void oneSpotIsNoGuess() {
		SpadeCurve curve = use(new int[] {25, 70, 3}, 1);
		assertNull(curve.place());
		assertNull(curve.stretch());
	}

	@Test
	void twoPointsGiveCandidatesWithTheBurrowAmongTheBestAndThreeSharpenIt() {
		int[] burrow = {-48, 68, 61};
		// a flat field of grass: every block on the burrow's height can hold one
		BurrowCandidates.World field = new BurrowCandidates.World() {
			@Override
			public boolean loaded(int x, int y, int z) {
				return true;
			}

			@Override
			public boolean burrowable(int x, int y, int z) {
				return y == burrow[1];
			}
		};
		SpadeCurve two = use(burrow, 2);
		BurrowCandidates.Found found = BurrowCandidates.find(TrailNotes.order(two.places(), two.first(), -1, -1), field, two::score);
		assertTrue(!found.blocks().isEmpty() && !found.unloaded());
		int rank = -1;
		for (int i = 0; i < found.blocks().size(); i++) {
			if (java.util.Arrays.equals(found.blocks().get(i), burrow)) {
				rank = i;
			}
		}
		assertTrue(rank >= 0 && rank < DianaMarkerPlan.MOST_DRAWN, "the burrow is among the drawn candidates, at " + rank);
		// a third point: the burrow scores far better than a block a few away
		SpadeCurve three = use(burrow, 3);
		assertTrue(three.score(burrow) < three.score(new int[] {burrow[0] + 3, burrow[1], burrow[2] + 3}));
	}

	@Test
	void theNotesPickThePlaceOfTwoAndItsBlockComesFirst() {
		// a flat field of grass, as above; a trail of two points toward near and far burrows, with the notes the game plays for them
		for (int[] burrow : new int[][] {{25, 70, 3}, {-48, 68, 61}, {140, 74, -120}}) {
			BurrowCandidates.World field = new BurrowCandidates.World() {
				@Override
				public boolean loaded(int x, int y, int z) {
					return true;
				}

				@Override
				public boolean burrowable(int x, int y, int z) {
					return y == burrow[1];
				}
			};
			SpadeCurve two = use(burrow, 2);
			double[] first = two.first();
			double distance = Math.sqrt(Math.pow(burrow[0] + 0.5 - first[0], 2) + Math.pow(burrow[1] + 1.0 - first[1], 2) + Math.pow(burrow[2] + 0.5 - first[2], 2));
			int firstNote = (int) Math.round(TrailNotes.FIRST_NOTE_BASE + TrailNotes.FIRST_NOTE_PER_BLOCK * distance);
			int secondNote = firstNote + (int) Math.round(TrailNotes.CLIMB / SpadeCurve.steps(distance));
			java.util.List<SpadeCurve.Place> places = TrailNotes.order(two.places(), first, firstNote, secondNote);
			assertTrue(!places.isEmpty());
			double placeOff = Math.hypot(places.getFirst().x() - burrow[0] - 0.5, places.getFirst().z() - burrow[2] - 0.5);
			assertTrue(placeOff < 3, "the notes keep the burrow's place first, " + placeOff + " off, for " + burrow[0] + " " + burrow[2]);
			BurrowCandidates.Found found = BurrowCandidates.find(places, field, two::score);
			assertArrayEquals(burrow, found.blocks().getFirst(), "the burrow's block is the main candidate");
		}
	}

	@Test
	void theFirstNoteAloneRulesOutFarPlaces() {
		// a first note of 33 means about 100 blocks: a place 300 blocks away does not fit, one 100 away does
		assertTrue(TrailNotes.allows(100, 33, -1));
		org.junit.jupiter.api.Assertions.assertFalse(TrailNotes.allows(300, 33, -1));
		// the step to the second note says the step count: a step of 2 notes means about 31 to 92 steps
		org.junit.jupiter.api.Assertions.assertFalse(TrailNotes.allows(20, 33, 35));
	}

	@Test
	void aShortTrailOfThreePointsIsPlaced() {
		// a burrow a few blocks away: its trail has between two and three steps, so it stops after three points
		int[] burrow = {15, 70, -3};
		SpadeCurve three = use(burrow, 3);
		assertTrue(three.size() == SpadeCurve.SHORT_POINTS, "a short trail of " + three.size() + " points");
		SpadeCurve.Place place = three.shortPlace();
		assertNotNull(place);
		assertArrayEquals(burrow, place.block());
	}

	@Test
	void unloadedTerrainGivesNoCandidates() {
		SpadeCurve two = use(new int[] {-48, 68, 61}, 2);
		BurrowCandidates.World unloaded = new BurrowCandidates.World() {
			@Override
			public boolean loaded(int x, int y, int z) {
				return false;
			}

			@Override
			public boolean burrowable(int x, int y, int z) {
				return true;
			}
		};
		BurrowCandidates.Found found = BurrowCandidates.find(TrailNotes.order(two.places(), two.first(), -1, -1), unloaded, two::score);
		assertTrue(found.blocks().isEmpty() && found.unloaded());
	}
}
