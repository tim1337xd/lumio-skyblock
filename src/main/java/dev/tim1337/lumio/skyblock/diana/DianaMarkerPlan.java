package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Diana markers are, worked out from the open targets ({@link DianaMarkers} shows them): one marker per sure guess and per burrow seen,
 * an unsure guess's main block with its label and the next ones dim, a line for a guess whose terrain is not loaded. Each in its kind's color
 * (2026-12-01: a color setting per kind), which the beam, the block's outline and fill and the label's accent all take; a Mob or Treasure burrow's
 * label with SBO's counter near the player ("Mob · 1/2"). Plain logic, tested without the game.
 */
final class DianaMarkerPlan {
	static final String GUESS_NAME = "Guess";
	/** A guess that is only its trail's best estimate (2026-12-01): shown, marked as unsure. */
	static final String ROUGH_NAME = "Guess?";
	/** Where no block a burrow can be on was found: no marker, this in its place for a moment. */
	static final String AGAIN_TEXT = ROUGH_NAME + " · use the spade again";
	static final String CANDIDATE_NAME = "Burrow candidate";
	/** Between a label's name and what follows it, as between it and the distance. */
	static final String SEPARATOR = " · ";
	/** At most this many candidates of one guess are drawn, the main one with them: the screen stays calm. */
	static final int MOST_DRAWN = 8;
	/** SBO shows the counter only this near (its "Show Distance & Times Dug Cutoff" at first), in blocks. */
	static final double COUNTER_BLOCKS = 50.0;
	/**
	 * SBO's rule for the metres (its "Show Distance & Times Dug Cutoff" at first, 2026-12-01): a label names its distance only farther than this,
	 * in blocks, for every kind (guess, Start, Mob, Treasure, a rare mob the party shares); the name, the warp hint and the counter stay.
	 */
	static final double METRES_FROM_BLOCKS = 50.0;
	/** Once hidden, the metres come back only from this far, so a label standing at the edge never flickers. */
	static final double METRES_AGAIN_BLOCKS = 53.0;

	/** How the markers look: which show, each kind's color, the switches. The Burrows feature; a stand-in in the tests. */
	interface Style {
		boolean shows(DianaTargets.Target target);

		int rgb(DianaTargets.Kind kind);

		boolean beam();

		/** @return where "use the spade again" shows (x, y, z), or null for nowhere */
		default double[] useAgainAt() {
			return null;
		}
	}

	/** A dimmed marker's color is this much of its own, so it stands back clearly beside the usual one. */
	private static final float DIMMED_COLOR = 0.5f;

	/** One marker: its key's end (the target's id, "_i" for a candidate), label, block, color, look and how its text ranks. */
	record Marker(String key, String name, int[] block, int rgb, AddonWaypoints.Look look, AddonWaypoints.Rank rank) {
	}

	/** A stretch's line: its ends (block tops) and color. */
	record Line(int id, int[] near, int[] far, int rgb) {
	}

	private DianaMarkerPlan() {
	}

	/**
	 * @param target the id of the target the line points to (its label is placed first), or -1
	 * @param player the player's feet, for the counter's distance
	 */
	static void plan(List<DianaTargets.Target> targets, Style style, int target, double[] player, List<Marker> markers, List<Line> lines) {
		markers.clear();
		lines.clear();
		boolean beam = style.beam();
		for (DianaTargets.Target open : targets) {
			if (!style.shows(open)) {
				continue;
			}
			int rgb = style.rgb(open.kind);
			String id = String.valueOf(open.id);
			if (!open.guess()) {
				markers.add(new Marker(id, name(open, player), open.block, rgb, AddonWaypoints.Look.BLOCK,
					open.id == target ? AddonWaypoints.Rank.TARGET : AddonWaypoints.Rank.SEEN));
				continue;
			}
			if (open.stretch()) {
				// terrain not loaded: only the thin line, its label at the middle; no marker, as no block is known (never one in the air)
				lines.add(new Line(open.id, open.near, open.far, rgb));
				continue;
			}
			markers.add(new Marker(id, open.rough ? ROUGH_NAME : GUESS_NAME, open.block, rgb, beam ? AddonWaypoints.Look.BLOCK_BEAM : AddonWaypoints.Look.BLOCK,
				open.id == target ? AddonWaypoints.Rank.TARGET : AddonWaypoints.Rank.GUESS));
			for (int i = 1; i < Math.min(MOST_DRAWN, open.candidates.size()); i++) {
				markers.add(new Marker(id + "_" + i, CANDIDATE_NAME, open.candidates.get(i).block, rgb, AddonWaypoints.Look.BLOCK_DIM,
					AddonWaypoints.Rank.LOOK));
			}
		}
	}

	/**
	 * @param before whether the label named its metres until now (true for a new one)
	 * @param blocks how far it is: {@link #blocks}
	 * @return whether it names them now: hidden within {@link #METRES_FROM_BLOCKS}, shown again only from {@link #METRES_AGAIN_BLOCKS}
	 */
	static boolean metres(boolean before, double blocks) {
		return before ? blocks > METRES_FROM_BLOCKS : blocks >= METRES_AGAIN_BLOCKS;
	}

	/**
	 * @param dimmed whether a dying mob leaves nothing of the block to hit ({@link CoveredMarkers})
	 * @return the look a marker is shown in: dimmed a thin outline and a faint fill, with its label; a lesser candidate is dim as it is
	 */
	static AddonWaypoints.Look look(AddonWaypoints.Look own, boolean dimmed) {
		return dimmed && own != AddonWaypoints.Look.BLOCK_DIM ? AddonWaypoints.Look.BLOCK_FAINT : own;
	}

	/** @return the color a marker is shown in: dimmed a darker one */
	static int rgb(int own, boolean dimmed) {
		return !dimmed ? own : (int) ((own >> 16 & 0xFF) * DIMMED_COLOR) << 16 | (int) ((own >> 8 & 0xFF) * DIMMED_COLOR) << 8
			| (int) ((own & 0xFF) * DIMMED_COLOR);
	}

	/** @return how far a marker is from the player's feet, to the middle of its block's top, in blocks (as the counter measures) */
	static double blocks(int[] block, double[] player) {
		double dx = block[0] + 0.5 - player[0];
		double dy = block[1] + 1.0 - player[1];
		double dz = block[2] + 0.5 - player[2];
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** @return a burrow's label: its kind, with SBO's counter while it has one and lies near ("Mob · 1/2"); the distance comes after it */
	static String name(DianaTargets.Target burrow, double[] player) {
		String kind = label(burrow.kind);
		int[] count = DianaTargets.counter(burrow);
		if (count == null || DianaNextTarget.distance(burrow, player) > COUNTER_BLOCKS) {
			return kind;
		}
		return kind + SEPARATOR + count[0] + "/" + count[1];
	}

	/** @return a marker's label: short, the distance comes beside it ("Guess", "Start", "Mob", "Treasure") */
	static String label(DianaTargets.Kind kind) {
		return switch (kind) {
			case GUESS -> GUESS_NAME;
			case START -> "Start";
			case MOB -> "Mob";
			case TREASURE -> "Treasure";
		};
	}
}
