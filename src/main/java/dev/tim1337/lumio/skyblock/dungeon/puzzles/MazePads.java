/*
 * The Teleport Maze's pads in their order are adapted from Odin (https://github.com/odtheking/Odin), src/main/kotlin/com/odtheking/odin/:
 * features/impl/dungeon/puzzlesolvers/TPMazeSolver.kt (endPortalFrameLocations).
 *
 * Copyright (c) 2025, odtheking
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following
 * conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in
 *    the documentation and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products derived from
 *    this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
 * COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 * HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * (The BSD 3-Clause License, also in this jar as assets/lumio-skyblock/skyblock/dungeon/LICENSE-odin.txt.) The rest of this file is
 * Lumio: Hypixel SkyBlock's own, under the GNU General Public License, version 3.
 */
package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import java.util.ArrayList;
import java.util.List;

/**
 * The Teleport Maze worked out from the player's own teleports, without the game. After each teleport the game turns the player toward the pad
 * that leads out of the maze: the pads his line of view crosses stay possible, every other one is ruled out, and the pads he used and arrived
 * on are done. In the cell he arrived in, the pad to take next is the possible one, or else the one closest to where he faces. Places are in
 * the world, across and down (x and z); the pads are given once, in the order of {@link #ROOM_PADS}.
 */
final class MazePads {
	/**
	 * The pads in the room's own count, across and down: seven cells of four (one at each corner of the cell), then the pad of the middle cell
	 * (where the maze ends, with the chest) and the pad of the entrance. The values are the room's, the same in every run.
	 */
	static final int[][] ROOM_PADS = {{4, 12}, {4, 6}, {10, 12}, {10, 6}, {4, 20}, {4, 14}, {10, 20}, {10, 14}, {4, 28}, {4, 22}, {10, 28}, {10, 22},
		{12, 28}, {12, 22}, {18, 28}, {18, 22}, {20, 28}, {20, 22}, {26, 28}, {26, 22}, {26, 20}, {26, 14}, {20, 20}, {20, 14}, {26, 12}, {26, 6},
		{20, 12}, {20, 6}, {15, 14}, {15, 12}};
	/** The floor the pads stand on, in the room as in the world. */
	static final int PAD_Y = 69;
	static final int CELL_PADS = 4;
	/** The pads of the seven cells; after them the end's pad and the entrance's pad. */
	static final int MAZE_PADS = 28;
	static final int END_PAD = 28;
	/** How far the line of view is followed across the floor, in blocks (shorter by the cosine of the pitch). */
	static final double VIEW_BLOCKS = 32;
	/** How much wider than its block a pad counts for the line of view, on each side, in blocks. */
	static final double PAD_MARGIN = 0.75;
	/** A pad is the one used or arrived on when its middle is at most this far from the player, across and down, in blocks. */
	static final double ON_PAD_BLOCKS = 1.5;

	/** What one teleport told: the pads used and arrived on (-1 when none), the pads it ruled out, how many are left and the pad to take next. */
	record Step(int used, int arrived, List<Integer> ruledOut, int left, int next) {
	}

	private final double[][] middles;
	private final boolean[] done;
	/** The pads still possible; null before the first teleport, when every one is. */
	private boolean[] possible;
	private int next = -1;
	private boolean solved;
	private int teleports;

	/** @param worldPads the pads' blocks in the world, across and down, in the order of {@link #ROOM_PADS} */
	MazePads(int[][] worldPads) {
		middles = new double[worldPads.length][];
		for (int i = 0; i < worldPads.length; i++) {
			middles[i] = new double[] {worldPads[i][0] + 0.5, worldPads[i][1] + 0.5};
		}
		done = new boolean[worldPads.length];
	}

	/**
	 * A teleport of the player, as the server sent it: where he stood before, where he arrived and how he faces after it.
	 *
	 * @return what it told, or null for a teleport that did not end at a pad of the maze (into the room, out of it, back to the entrance)
	 */
	Step teleported(double fromX, double fromZ, double toX, double toZ, float yaw, float pitch) {
		int arrived = padAt(toX, toZ);
		if (arrived < 0 || arrived > END_PAD) {
			return null;
		}
		teleports++;
		int used = padAt(fromX, fromZ);
		if (used >= 0) {
			done[used] = true;
		}
		done[arrived] = true;
		if (arrived == END_PAD) {
			solved = true;
			next = -1;
			return new Step(used, arrived, List.of(), possibleCount(), -1);
		}
		double lookX = -Math.sin(Math.toRadians(yaw));
		double lookZ = Math.cos(Math.toRadians(yaw));
		double reach = VIEW_BLOCKS * Math.abs(Math.cos(Math.toRadians(pitch)));
		boolean[] seen = new boolean[MAZE_PADS];
		for (int i = 0; i < MAZE_PADS; i++) {
			seen[i] = !done[i] && crosses(middles[i][0], middles[i][1], toX, toZ, lookX, lookZ, reach);
		}
		List<Integer> ruledOut = new ArrayList<>();
		boolean[] before = possible;
		boolean keepsAny = false;
		for (int i = 0; i < MAZE_PADS && before != null; i++) {
			keepsAny |= before[i] && seen[i];
		}
		if (before == null || !keepsAny) {
			// the first teleport, or one that agrees with none left (a turn the game made another way): start again from this one
			possible = seen;
		} else {
			possible = new boolean[MAZE_PADS];
			for (int i = 0; i < MAZE_PADS; i++) {
				possible[i] = before[i] && seen[i];
			}
		}
		for (int i = 0; i < MAZE_PADS; i++) {
			boolean was = before == null || before[i];
			if (was && !possible[i]) {
				ruledOut.add(i);
			}
		}
		next = nextInCell(arrived, toX, toZ, lookX, lookZ);
		return new Step(used, arrived, ruledOut, possibleCount(), next);
	}

	/** @return the pad to take next in the cell of a pad: one still possible, or else the free one closest to the way the player faces */
	private int nextInCell(int arrived, double x, double z, double lookX, double lookZ) {
		int first = arrived / CELL_PADS * CELL_PADS;
		int best = -1;
		boolean bestPossible = false;
		double bestAngle = Double.MAX_VALUE;
		for (int i = first; i < first + CELL_PADS; i++) {
			if (done[i]) {
				continue;
			}
			double angle = angleTo(middles[i][0], middles[i][1], x, z, lookX, lookZ);
			if (possible[i] && !bestPossible || possible[i] == bestPossible && angle < bestAngle) {
				bestPossible = possible[i];
				bestAngle = angle;
				best = i;
			}
		}
		return best;
	}

	/** @return the angle between the way the player faces and the way to a place, in radians */
	static double angleTo(double padX, double padZ, double x, double z, double lookX, double lookZ) {
		double toX = padX - x;
		double toZ = padZ - z;
		double length = Math.sqrt(toX * toX + toZ * toZ);
		if (length < 1e-9) {
			return Math.PI;
		}
		return Math.acos(Math.max(-1, Math.min(1, (toX * lookX + toZ * lookZ) / length)));
	}

	/**
	 * @return whether the line of view, from a place across the floor and as far as it reaches, crosses a pad's square (its block and the margin
	 *         around it)
	 */
	static boolean crosses(double padX, double padZ, double x, double z, double lookX, double lookZ, double reach) {
		double half = 0.5 + PAD_MARGIN;
		double enter = 0;
		double leave = reach;
		double[] starts = {x, z};
		double[] steps = {lookX, lookZ};
		double[] lows = {padX - half, padZ - half};
		double[] highs = {padX + half, padZ + half};
		for (int axis = 0; axis < 2; axis++) {
			if (Math.abs(steps[axis]) < 1e-9) {
				if (starts[axis] < lows[axis] || starts[axis] > highs[axis]) {
					return false;
				}
				continue;
			}
			double a = (lows[axis] - starts[axis]) / steps[axis];
			double b = (highs[axis] - starts[axis]) / steps[axis];
			enter = Math.max(enter, Math.min(a, b));
			leave = Math.min(leave, Math.max(a, b));
		}
		return enter <= leave;
	}

	/** @return the pad whose middle is within {@link #ON_PAD_BLOCKS} of a place, across and down, or -1 */
	int padAt(double x, double z) {
		for (int i = 0; i < middles.length; i++) {
			if (Math.abs(middles[i][0] - x) <= ON_PAD_BLOCKS && Math.abs(middles[i][1] - z) <= ON_PAD_BLOCKS) {
				return i;
			}
		}
		return -1;
	}

	private int possibleCount() {
		int count = 0;
		for (int i = 0; possible != null && i < MAZE_PADS; i++) {
			if (possible[i]) {
				count++;
			}
		}
		return count;
	}

	/** @return whether a pad is used or arrived on */
	boolean done(int pad) {
		return done[pad];
	}

	/** @return whether a pad may still be the way out; false for every pad before the first teleport */
	boolean possible(int pad) {
		return possible != null && pad < MAZE_PADS && possible[pad];
	}

	/** @return how many pads may still be the way out (0 before the first teleport) */
	int left() {
		return possibleCount();
	}

	/** @return the pad to take next in the cell the player arrived in, or -1 */
	int next() {
		return next;
	}

	/** @return whether the player arrived in the end of the maze */
	boolean solved() {
		return solved;
	}

	int teleports() {
		return teleports;
	}

	/** @return the middle of a pad in the world, across and down */
	double[] middle(int pad) {
		return middles[pad];
	}

	int pads() {
		return middles.length;
	}
}
