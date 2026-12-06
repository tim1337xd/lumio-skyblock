/*
 * The warp decision (choose, best, landing) is adapted from SBO (https://github.com/SkyblockOverhaul/SBO), src/main/kotlin/net/sbo/mod/:
 * utils/waypoint/WaypointManager.kt (getClosestWarp, getFinalClosestWarp).
 *
 * Copyright 2025-2026 the SBO contributors (SkyblockOverhaul)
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
 * The warp hint for the current target, the one the line leads to ({@link DianaNextTarget}, 2026-12-04: one hint, only when it pays), decided as SBO
 * decides its warp ({@link #choose}, 2026-12-05): "Warp if it saves" is its "Warp Block Difference", "Dig nearby first" its "Don't Warp If Close", all
 * distances straight lines in three dimensions (SBO's "Ignore Y Level" is off by default). {@link SteadyWarpHint} keeps it from flickering.
 * {@link #target} is the choice of target of before (the guess looked at, else the cheapest, each costing the walk, or a warp's walk from its landing plus
 * {@link #WARP_BLOCKS} for the warp itself, across the ground), kept for the debug tools' pick; {@link #way} prices one target. Plain logic, unit tested.
 */
final class WarpHint {
	/** What a warp costs by itself, in blocks of walking, when the next target is picked: the command, the load and turning round after it. */
	static final double WARP_BLOCKS = 20.0;
	/** SBO's "Bad Warp Distance" at its default: 0, off (no setting of ours, 2026-12-05). */
	static final double BAD_WARP_BLOCKS = 0;
	/** SBO looks this many warps ahead: after each, from its landing, to the target nearest it. */
	static final int LOOK_AHEAD_WARPS = 10;

	/** A warp point: its name as shown, the word of its command, where it lands, and the blocks added to the way from it for an awkward landing. */
	record Point(String name, String command, double x, double y, double z, double extra) {
		Point(String name, String command, double x, double y, double z) {
			this(name, command, x, y, z, 0);
		}

		/** @return the way from this warp to a place: across the ground, and its extra */
		double way(double toX, double toZ) {
			return Math.hypot(toX - x, toZ - z) + extra;
		}

		/** @return the way from this warp to a place in a straight line with the height, and its extra */
		double way(double toX, double toY, double toZ) {
			return distance(x, y, z, toX, toY, toZ) + extra;
		}
	}

	/**
	 * The hint: which warp, how much shorter the way is with it, and which guess it is for (its index in the list given). {@code next}: the look-ahead put
	 * in a warp other than the line's target's own, one for a target nearer its landing (the hint then says "next", 2026-12-05).
	 */
	record Hint(Point warp, double saved, int guess, boolean next) {
		Hint(Point warp, double saved) {
			this(warp, saved, -1, false);
		}
	}

	/**
	 * The target picked: its index in the list given (-1 for none), whether the player looks at it, the warp of its cheapest way (null when walking
	 * is cheaper), the walk and the cost.
	 */
	record Pick(int guess, boolean looked, Point warp, double walk, double cost) {
		static final Pick NONE = new Pick(-1, false, null, 0, 0);
	}

	private WarpHint() {
	}

	/**
	 * @param usable  the warps the player has and chose (empty while the warp hint is off: then walking is the only way)
	 * @param guesses the open guesses, each {x, z, ...}
	 * @param looked  the guess the player looks at (its index), or negative
	 * @return the target of the line and the hint: the guess looked at, else the cheapest one; {@link Pick#NONE} with no guess
	 */
	static Pick target(List<Point> usable, double playerX, double playerZ, List<double[]> guesses, int looked) {
		if (looked >= 0 && looked < guesses.size()) {
			return pick(usable, playerX, playerZ, guesses, looked, true);
		}
		Pick best = Pick.NONE;
		for (int i = 0; i < guesses.size(); i++) {
			Pick pick = pick(usable, playerX, playerZ, guesses, i, false);
			if (best.guess() < 0 || pick.cost() < best.cost()) {
				best = pick;
			}
		}
		return best;
	}

	/** @return the way to one target of the list: walking, or its nearest warp when that costs less (with {@link #WARP_BLOCKS}) */
	static Pick way(List<Point> usable, double playerX, double playerZ, List<double[]> targets, int index) {
		return index < 0 || index >= targets.size() ? Pick.NONE : pick(usable, playerX, playerZ, targets, index, false);
	}

	private static Pick pick(List<Point> usable, double playerX, double playerZ, List<double[]> guesses, int index, boolean looked) {
		double[] guess = guesses.get(index);
		double walk = Math.hypot(guess[0] - playerX, guess[1] - playerZ);
		Point warp = nearestWarp(usable, guess[0], guess[1]);
		double warped = warp == null ? Double.MAX_VALUE : warp.way(guess[0], guess[1]) + WARP_BLOCKS;
		return warped < walk ? new Pick(index, looked, warp, walk, warped) : new Pick(index, looked, null, walk, walk);
	}

	/**
	 * While the chain's next guess is still coming (a burrow just dug, or a trail with too few points), no new hint comes up: an older guess would show
	 * its warp for the second until the next one takes over (2026-12-02, the recorded cases). A hint that stood stays, also when
	 * a trail or an arrow replaces its guess by one on the same burrow.
	 *
	 * @param advised  the target the hint advised now is for ({x, z, ...}), or null for none
	 * @param standing the target of the hint shown until now, or null with none
	 * @param coming   whether the chain's next guess is still coming
	 */
	static boolean shows(double[] advised, double[] standing, boolean coming) {
		return advised != null && (!coming || standing != null && sameBurrow(advised, standing));
	}

	/** @return whether two targets ({x, z, ...}) are the same burrow: a trail or an arrow may have replaced its guess */
	static boolean sameBurrow(double[] a, double[] b) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]) <= DianaTargets.SAME_BURROW;
	}

	/**
	 * The hint for the current target, decided as SBO decides its warp (2026-12-05): the warp whose landing is nearest the target is advised when the walk
	 * to the target is more than its way from the landing (with the landing's extra) and "Warp if it saves" (SBO's "Warp Block Difference"), and, unless
	 * "Dig nearby first" is 0, both the target and the landing lie farther than it from the player (SBO's "Don't Warp If Close"). Then SBO looks ahead: from
	 * the landing, the target nearest it gets the same decision, and a different warp it advises from there takes the first one's place
	 * ({@link #LOOK_AHEAD_WARPS}): the warp then lands nearer where the player goes on after the line's target. The hint stays on the line's target, and
	 * says so when its warp is for another target ({@link Hint#next}).
	 *
	 * @param usable   the warps the player has and chose
	 * @param spots    the shown targets, each {x, z, top y, ...} (without a height the player's own counts)
	 * @param target   the current target's index, or negative for none
	 * @param saves    "Warp if it saves": the walk must be longer than the way from the landing by more than this many blocks
	 * @param digFirst "Dig nearby first": no warp while the target or the landing lies within this many blocks; 0 when off
	 * @return the warp toward the target, or null when walking is the way, something is near or there is no target
	 */
	static Hint choose(List<Point> usable, double playerX, double playerY, double playerZ, List<double[]> spots, int target, double saves,
		double digFirst) {
		if (target < 0 || target >= spots.size()) {
			return null;
		}
		double[] spot = spots.get(target);
		Hint first = best(usable, playerX, playerY, playerZ, spot[0], height(spot, playerY), spot[1], saves, digFirst);
		if (first == null) {
			return null;
		}
		Point warp = first.warp();
		for (int i = 1; i < LOOK_AHEAD_WARPS; i++) {
			int next = nearest(spots, warp.x(), warp.y(), warp.z());
			double[] from = spots.get(next);
			Hint then = best(usable, warp.x(), warp.y(), warp.z(), from[0], height(from, warp.y()), from[1], saves, digFirst);
			if (then == null || then.warp().equals(warp)) {
				break;
			}
			warp = then.warp();
		}
		return new Hint(warp, first.saved(), target, !warp.equals(first.warp()));
	}

	/**
	 * SBO's decision for one target from one place.
	 *
	 * @param saves    the walk must be longer than the way from the landing by more than this many blocks (0: any shorter way)
	 * @param digFirst no warp while the target or the landing lies within this many blocks of the place; 0 when off
	 * @return the warp whose landing is nearest the target, with how much shorter the way is with it, or null when it does not pay
	 */
	static Hint best(List<Point> usable, double playerX, double playerY, double playerZ, double targetX, double targetY, double targetZ, double saves,
		double digFirst) {
		Point warp = landing(usable, targetX, targetY, targetZ, BAD_WARP_BLOCKS);
		if (warp == null) {
			return null;
		}
		double walk = distance(playerX, playerY, playerZ, targetX, targetY, targetZ);
		double saved = walk - warp.way(targetX, targetY, targetZ);
		if (saved <= saves) {
			return null;
		}
		if (digFirst > 0 && (walk <= digFirst || distance(playerX, playerY, playerZ, warp.x(), warp.y(), warp.z()) <= digFirst)) {
			return null;
		}
		return new Hint(warp, saved);
	}

	/**
	 * @param badBlocks SBO's "Bad Warp Distance": the castle is taken instead of the crypts, nearest, while it is less than this many blocks farther; 0 off
	 * @return the warp whose landing is nearest a place, in a straight line without its extra (the first of the list on a tie), or null with none
	 */
	static Point landing(List<Point> usable, double x, double y, double z, double badBlocks) {
		Point nearest = null;
		Point second = null;
		double nearestDistance = Double.MAX_VALUE;
		double secondDistance = Double.MAX_VALUE;
		for (Point warp : usable) {
			double distance = distance(warp.x(), warp.y(), warp.z(), x, y, z);
			if (distance < nearestDistance) {
				second = nearest;
				secondDistance = nearestDistance;
				nearest = warp;
				nearestDistance = distance;
			} else if (distance < secondDistance) {
				second = warp;
				secondDistance = distance;
			}
		}
		// leaving the crypts takes longer than flying down from the castle
		if (badBlocks > 0 && nearest != null && second != null && nearest.equals(DianaWarps.CRYPTS.point()) && second.equals(DianaWarps.CASTLE.point())
			&& secondDistance - nearestDistance < badBlocks) {
			return second;
		}
		return nearest;
	}

	/** @return the index of the spot nearest a place (the list is not empty) */
	private static int nearest(List<double[]> spots, double x, double y, double z) {
		int best = 0;
		double bestDistance = Double.MAX_VALUE;
		for (int i = 0; i < spots.size(); i++) {
			double[] spot = spots.get(i);
			double distance = distance(x, y, z, spot[0], height(spot, y), spot[1]);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = i;
			}
		}
		return best;
	}

	/** @return a guess's height: its top, or the given one for a guess without */
	private static double height(double[] guess, double otherwise) {
		return guess.length > 2 ? guess[2] : otherwise;
	}

	static double distance(double ax, double ay, double az, double bx, double by, double bz) {
		double dx = bx - ax;
		double dy = by - ay;
		double dz = bz - az;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static Point nearestWarp(List<Point> usable, double x, double z) {
		Point best = null;
		double bestWay = Double.MAX_VALUE;
		for (Point warp : usable) {
			double way = warp.way(x, z);
			if (way < bestWay) {
				bestWay = way;
				best = warp;
			}
		}
		return best;
	}
}
