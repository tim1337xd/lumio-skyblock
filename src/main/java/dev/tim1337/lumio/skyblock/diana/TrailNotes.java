package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What the spade's notes tell of a trail that has only two points (2026-11-28). Each point of the trail comes with a harp note at its block, a
 * moment before it, and the pitch climbs over the whole trail: the first note's pitch says roughly how far the burrow is, and the step from the
 * first note to the second says how many points the trail will have, so which of the places the curve allows is the right one. The first note's
 * line is the value the open-source solvers use; the climb of about 92 sixty-thirds over a trail was read from the player's own Alpha trails (it
 * decided all 12 two-point cases there). Plain logic, tested without the game.
 */
final class TrailNotes {
	/** A note's pitch in sixty-thirds of the game's pitch, as the note block's steps are. */
	static final double STEPS_PER_PITCH = 63.0;
	/** The first note against the distance to the burrow: note = BASE + PER_BLOCK · distance, with this much slack either way, in blocks. */
	static final double FIRST_NOTE_BASE = 30.87;
	static final double FIRST_NOTE_PER_BLOCK = 0.0214;
	static final double FIRST_NOTE_SLACK_BLOCKS = 20.0;
	/** How far the pitch climbs over a whole trail, in sixty-thirds: the step between two notes is this over the trail's step count. */
	static final double CLIMB = 92.0;

	private TrailNotes() {
	}

	/** @return a pitch as the note it is, in sixty-thirds */
	static int note(float pitch) {
		return (int) Math.round(pitch * STEPS_PER_PITCH);
	}

	/**
	 * The places a two-point trail allows, those the notes allow first, the farthest first (with no note heard, all of them, the farthest first: it
	 * was right most often).
	 *
	 * @param places   the places the curve allows
	 * @param first    the first point of the trail
	 * @param firstNote the first note in sixty-thirds, or -1 when none was heard
	 * @param secondNote the second note, or -1
	 * @return the places to look at, in order
	 */
	static List<SpadeCurve.Place> order(List<SpadeCurve.Place> places, double[] first, int firstNote, int secondNote) {
		List<SpadeCurve.Place> allowed = new ArrayList<>();
		for (SpadeCurve.Place place : places) {
			if (allows(distance(place, first), firstNote, secondNote)) {
				allowed.add(place);
			}
		}
		List<SpadeCurve.Place> ordered = new ArrayList<>(allowed.isEmpty() ? places : allowed);
		ordered.sort(Comparator.comparingDouble((SpadeCurve.Place place) -> distance(place, first)).reversed());
		return ordered;
	}

	/** @return whether a burrow this far from the trail's first point fits the notes heard */
	static boolean allows(double distance, int firstNote, int secondNote) {
		if (firstNote >= 0) {
			double nearest = (firstNote - 0.5 - FIRST_NOTE_BASE) / FIRST_NOTE_PER_BLOCK - FIRST_NOTE_SLACK_BLOCKS;
			double farthest = (firstNote + 0.5 - FIRST_NOTE_BASE) / FIRST_NOTE_PER_BLOCK + FIRST_NOTE_SLACK_BLOCKS;
			if (distance < nearest || distance > farthest) {
				return false;
			}
		}
		if (firstNote >= 0 && secondNote >= firstNote) {
			int step = secondNote - firstNote;
			double steps = SpadeCurve.steps(distance);
			// the step is rounded to a whole note: the trail's step count lies between what one note more and one less would give
			if (steps < CLIMB / (step + 1) || step > 1 && steps > CLIMB / (step - 1)) {
				return false;
			}
		}
		return true;
	}

	private static double distance(SpadeCurve.Place place, double[] first) {
		return Math.sqrt(square(place.x() - first[0]) + square(place.y() - first[1]) + square(place.z() - first[2]));
	}

	private static double square(double value) {
		return value * value;
	}
}
