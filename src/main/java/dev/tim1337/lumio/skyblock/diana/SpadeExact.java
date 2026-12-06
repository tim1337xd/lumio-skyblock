/*
 * The exact fit of the spade's trail (constants, the end search, the least-squares loop) is adapted from SBO
 * (https://github.com/SkyblockOverhaul/SBO), src/main/kotlin/net/sbo/mod/: diana/guesses/SpadeCurve.kt.
 *
 * Copyright 2026 the SBO contributors (SkyblockOverhaul)
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0 (also in this jar as
 * assets/lumio-skyblock/skyblock/diana/LICENSE-sbo.txt). Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under the License.
 *
 * Changed: adapted from Kotlin to Java for Lumio: Hypixel SkyBlock (2026), with its own names and parts around it.
 */
package dev.tim1337.lumio.skyblock.diana;

import java.util.List;

/**
 * Whether a burrow block is exactly the one a spade trail leads to (2026-12-01, audit "diana-burrow-removal", section 9). The trail is the cubic
 * Bézier curve of {@link SpadeCurve}; SBO found how the game spaces its points: the point i of n lies at t = i / n, and n is the curve's length
 * divided by {@value #STEP_LENGTH}, the length measured over straight pieces from t = 0 to 0.95 in steps of 0.05. With that, a block either fits the
 * points to within the rounding of their coordinates or it does not, from the second point on. Values and method are game mechanics (SBO's
 * measurements); this code is our own. Plain logic, tested without the game.
 */
final class SpadeExact {
	/** The game's step: n = the curve's length over this. */
	static final double STEP_LENGTH = 1.8875;
	/** The length is measured over this many pieces of t, each this long (so up to t = 0.95). */
	static final int PIECES = 19;
	static final double PIECE_T = 0.05;
	/** A block fits when no point is farther than this from the curve (SBO's value: the points are only off by the rounding to floats). */
	static final double FITS = 0.0001;
	/** The first point lies one block ahead of the eyes: within this, the look is taken from it (SBO's value). */
	static final double EYE_ERROR = 0.001;
	/** Around each place the curve allows, the blocks looked at: this far to the sides and up or down (SBO's values). */
	static final int SIDE = 3;
	static final int UP_DOWN = 2;
	/** The step counts tried for the ends: from this many on, in steps of this, up to this many (SBO's values), and how far off one may be. */
	static final double FEWEST_STEPS = 1.0;
	static final double STEP = 0.02;
	static final double MOST_STEPS = 260.0;
	static final double SLACK = 0.1;
	private static final double CONTROL_AHEAD = 4.0;
	private static final double CONTROL_UP = 3.0;

	/** The block found, how far its curve passes from the points at worst, and whether that is within {@link #FITS}. */
	record Fit(int[] block, double error, boolean exact) {
	}

	/** Whether a block can hold a burrow. */
	interface Holds {
		boolean burrow(int x, int y, int z);

		/** @return whether a burrow can be there at all, when the points fit the block: never in the void, under the island or off it */
		default boolean possible(int x, int y, int z) {
			return true;
		}
	}

	private SpadeExact() {
	}

	/**
	 * @return the look the game used: from the eyes to the first point when that is one block, else the look at the click
	 */
	static double[] look(double[] eyes, double[] clickLook, double[] first) {
		double dx = first[0] - eyes[0];
		double dy = first[1] - eyes[1];
		double dz = first[2] - eyes[2];
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (Math.abs(length - 1.0) < EYE_ERROR) {
			return new double[] {dx / length, dy / length, dz / length};
		}
		return clickLook;
	}

	/**
	 * @param points the trail's points, the first one first, at least two
	 * @param look   the look ({@link #look})
	 * @return how far the curve ending on the block passes from the points at worst; {@link Double#MAX_VALUE} when its step count is too small
	 */
	static double error(List<double[]> points, double[] look, int[] block) {
		double[] p0 = points.getFirst();
		double p1x = p0[0] + look[0] * CONTROL_AHEAD;
		double p1y = p0[1] + look[1] * CONTROL_AHEAD + CONTROL_UP;
		double p1z = p0[2] + look[2] * CONTROL_AHEAD;
		double p3x = block[0] + 0.5;
		double p3y = block[1] + 1.0;
		double p3z = block[2] + 0.5;
		double p2y = p3y + CONTROL_UP;
		double length = 0;
		double lastX = p0[0];
		double lastY = p0[1];
		double lastZ = p0[2];
		double[] at = new double[3];
		for (int i = 1; i <= PIECES; i++) {
			point(i * PIECE_T, p0, p1x, p1y, p1z, p3x, p2y, p3y, p3z, at);
			length += Math.sqrt(square(at[0] - lastX) + square(at[1] - lastY) + square(at[2] - lastZ));
			lastX = at[0];
			lastY = at[1];
			lastZ = at[2];
		}
		double steps = length / STEP_LENGTH;
		if (steps < points.size() - 1) {
			return Double.MAX_VALUE;
		}
		double worst = 0;
		for (int i = 1; i < points.size(); i++) {
			point(i / steps, p0, p1x, p1y, p1z, p3x, p2y, p3y, p3z, at);
			double[] p = points.get(i);
			worst = Math.max(worst, square(at[0] - p[0]) + square(at[1] - p[1]) + square(at[2] - p[2]));
		}
		return Math.sqrt(worst);
	}

	/**
	 * The block that fits the points best around the places given: one that can hold a burrow when it fits, else any possible one that fits, else the
	 * best one that can hold a burrow (as SBO picks; then not exact). Two points fit a block of the void now and then by chance, so what is not
	 * possible never counts (2026-12-02).
	 *
	 * @param places where the trail can end (each a point x, y, z: the top middle of a burrow block)
	 * @return the fit, or null when no block around the places can hold a burrow and none fits
	 */
	static Fit solve(List<double[]> points, double[] look, List<double[]> places, Holds holds) {
		return solve(points, look, places, holds, FITS);
	}

	/** @param fits how far a point may be from the curve for a block to fit ({@link #FITS}; more for recordings, which round) */
	static Fit solve(List<double[]> points, double[] look, List<double[]> places, Holds holds, double fits) {
		Fit best = null;
		Fit bestOfAny = null;
		for (double[] place : places) {
			int cx = (int) Math.floor(place[0]);
			int cy = (int) Math.round(place[1] - 1.0);
			int cz = (int) Math.floor(place[2]);
			for (int dx = -SIDE; dx <= SIDE; dx++) {
				for (int dz = -SIDE; dz <= SIDE; dz++) {
					for (int dy = -UP_DOWN; dy <= UP_DOWN; dy++) {
						int[] block = {cx + dx, cy + dy, cz + dz};
						double error = error(points, look, block);
						if ((bestOfAny == null || error < bestOfAny.error()) && holds.possible(block[0], block[1], block[2])) {
							bestOfAny = new Fit(block, error, error <= fits);
						}
						if ((best == null || error < best.error()) && holds.burrow(block[0], block[1], block[2])) {
							best = new Fit(block, error, error <= fits);
						}
					}
				}
			}
		}
		if (best != null && best.exact()) {
			return best;
		}
		return bestOfAny != null && bestOfAny.exact() ? bestOfAny : best;
	}

	/**
	 * The places the trail can end, found as SBO finds them: for a step count n the end follows from the points by least squares (the curve is
	 * linear in it), and it is kept where the curve to that end has about n steps itself, for every n from the points' count up to
	 * {@value #MOST_STEPS} in steps of {@value #STEP}.
	 *
	 * @return the ends (each the top middle of a block), nearest first
	 */
	static List<double[]> ends(List<double[]> points, double[] look) {
		List<double[]> ends = new java.util.ArrayList<>();
		if (points.size() < 2) {
			return ends;
		}
		double[] p0 = points.getFirst();
		double p1x = p0[0] + look[0] * CONTROL_AHEAD;
		double p1y = p0[1] + look[1] * CONTROL_AHEAD + CONTROL_UP;
		double p1z = p0[2] + look[2] * CONTROL_AHEAD;
		double offBefore = Double.MAX_VALUE;
		double off = Double.MAX_VALUE;
		double[] end = null;
		double[] candidate = new double[3];
		for (double n = Math.max(FEWEST_STEPS, points.size() - 1.0); n <= MOST_STEPS; n += STEP) {
			double x = 0;
			double y = 0;
			double z = 0;
			double weight = 0;
			for (int i = 1; i < points.size(); i++) {
				double t = i / n;
				double u = 1 - t;
				double a = u * u * u;
				double b = 3 * u * u * t;
				double c = 3 * u * t * t;
				double w = c + t * t * t;
				double[] p = points.get(i);
				x += w * (p[0] - a * p0[0] - b * p1x);
				y += w * (p[1] - a * p0[1] - b * p1y - c * CONTROL_UP);
				z += w * (p[2] - a * p0[2] - b * p1z);
				weight += w * w;
			}
			candidate[0] = x / weight;
			candidate[1] = y / weight;
			candidate[2] = z / weight;
			double offNow = Math.abs(steps(p0, p1x, p1y, p1z, candidate) - n);
			// a local least of how far the step count is off, close enough: an end
			if (off < SLACK && off <= offBefore && off <= offNow) {
				ends.add(end);
			}
			offBefore = off;
			off = offNow;
			end = candidate.clone();
		}
		if (off < SLACK && off <= offBefore && end != null) {
			ends.add(end);
		}
		return ends;
	}

	/** @return the step count of the curve to an end: its length over {@link #STEP_LENGTH} */
	private static double steps(double[] p0, double p1x, double p1y, double p1z, double[] end) {
		double length = 0;
		double lastX = p0[0];
		double lastY = p0[1];
		double lastZ = p0[2];
		double[] at = new double[3];
		for (int i = 1; i <= PIECES; i++) {
			point(i * PIECE_T, p0, p1x, p1y, p1z, end[0], end[1] + CONTROL_UP, end[1], end[2], at);
			length += Math.sqrt(square(at[0] - lastX) + square(at[1] - lastY) + square(at[2] - lastZ));
			lastX = at[0];
			lastY = at[1];
			lastZ = at[2];
		}
		return length / STEP_LENGTH;
	}

	/** Puts the curve's point at t into {@code at}: P0, P1, then P2 three blocks above the burrow P3. */
	private static void point(double t, double[] p0, double p1x, double p1y, double p1z, double p3x, double p2y, double p3y, double p3z, double[] at) {
		double u = 1 - t;
		double a = u * u * u;
		double b = 3 * u * u * t;
		double c = 3 * u * t * t;
		double d = t * t * t;
		at[0] = a * p0[0] + b * p1x + c * p3x + d * p3x;
		at[1] = a * p0[1] + b * p1y + c * p2y + d * p3y;
		at[2] = a * p0[2] + b * p1z + c * p3z + d * p3z;
	}

	private static double square(double value) {
		return value * value;
	}
}
