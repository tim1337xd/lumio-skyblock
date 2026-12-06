package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Each kind's color reaches every part of its marker (the block, the beam, the dim candidates, a stretch's line), and the label's counter. */
class DianaMarkerPlanTest {
	private static final int GUESS = 0x112233;
	private static final int START = 0x445566;
	private static final int MOB = 0x778899;
	private static final int TREASURE = 0xAABBCC;

	private static final class Picked implements DianaMarkerPlan.Style {
		boolean beam = true;

		@Override
		public boolean shows(DianaTargets.Target target) {
			return true;
		}

		@Override
		public int rgb(DianaTargets.Kind kind) {
			return switch (kind) {
				case GUESS -> GUESS;
				case START -> START;
				case MOB -> MOB;
				case TREASURE -> TREASURE;
			};
		}

		@Override
		public boolean beam() {
			return beam;
		}
	}

	@Test
	void everyPartTakesItsKindsColor() {
		DianaTargets targets = new DianaTargets();
		targets.seen(new int[] {10, 70, 0}, DianaBurrow.START, 0);
		targets.seen(new int[] {-10, 70, 0}, DianaBurrow.MOB, 0);
		targets.seen(new int[] {0, 70, 10}, DianaBurrow.TREASURE, 0);
		targets.guess("spade", 1, new int[] {200, 70, 0}, new int[] {190, 70, 0}, new int[] {210, 70, 0},
			List.of(new int[] {200, 70, 0}, new int[] {203, 70, 0}, new int[] {206, 70, 0}), 0, true);
		targets.guess("arrow", 2, new int[] {-500, 70, 0}, new int[] {-400, 70, 0}, new int[] {-600, 70, 0}, 0, true);
		List<DianaMarkerPlan.Marker> markers = new ArrayList<>();
		List<DianaMarkerPlan.Line> lines = new ArrayList<>();
		Picked style = new Picked();
		DianaMarkerPlan.plan(targets.all(), style, -1, new double[] {0.5, 71, 0.5}, markers, lines);
		for (DianaMarkerPlan.Marker marker : markers) {
			int expected = switch (marker.name().split(" ")[0]) {
				case "Start" -> START;
				case "Mob" -> MOB;
				case "Treasure" -> TREASURE;
				default -> GUESS;
			};
			assertEquals(expected, marker.rgb(), marker.name());
		}
		assertEquals(6, markers.size(), "three burrows, the guess and its two lesser blocks");
		assertEquals(AddonWaypoints.Look.BLOCK_BEAM, markers.get(3).look(), "the beam on the main guess, in the guess color");
		assertEquals(AddonWaypoints.Look.BLOCK_DIM, markers.get(4).look());
		assertEquals(1, lines.size());
		assertEquals(GUESS, lines.getFirst().rgb(), "the line over a stretch");
		assertEquals("Mob · 0/2", markers.get(1).name());
		assertEquals("Treasure · 0/2", markers.get(2).name());
	}

	@Test
	void aRoughGuessIsMarkedUnsure() {
		DianaTargets targets = new DianaTargets();
		targets.guess("spade", 1, new int[] {50, 70, 0}, null, null, 0, true).rough = true;
		List<DianaMarkerPlan.Marker> markers = new ArrayList<>();
		DianaMarkerPlan.plan(targets.all(), new Picked(), -1, new double[] {0.5, 71, 0.5}, markers, new ArrayList<>());
		assertEquals("Guess?", markers.getFirst().name());
	}

	@Test
	void theTargetsLabelRanksFirst() {
		DianaTargets targets = new DianaTargets();
		targets.seen(new int[] {-10, 70, 0}, DianaBurrow.MOB, 0);
		int id = targets.all().getFirst().id;
		List<DianaMarkerPlan.Marker> markers = new ArrayList<>();
		List<DianaMarkerPlan.Line> lines = new ArrayList<>();
		DianaMarkerPlan.plan(targets.all(), new Picked(), id, new double[] {0.5, 71, 0.5}, markers, lines);
		assertEquals(AddonWaypoints.Rank.TARGET, markers.getFirst().rank());
	}
}
