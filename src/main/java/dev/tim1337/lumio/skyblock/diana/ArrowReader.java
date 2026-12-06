/*
 * The reading of the dust arrow after a dig is adapted from SBO (https://github.com/SkyblockOverhaul/SBO), src/main/kotlin/net/sbo/mod/:
 * diana/guesses/ArrowGuessBurrow.kt (findArrow, detectArrow).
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Finds the arrow the game draws after a dig in the dust around the player (2026-12-02). It starts exactly two blocks over the dug burrow's block, so it is
 * looked for only over the blocks clicked with the spade lately; its whole shaft and some of its head must be there. Before, all dust near the player
 * counted: the game draws an arrow again and again for up to 15 s, and with the one of the dig before still about, no arrow of 35 in an evening was read
 * right. An arrow counts as soon as it is drawn after the dig line, and once; one drawn before it is of another dig. Where and how the game draws it are its mechanics; SkyHanni and
 * SBO look for it in the same place. Plain logic, tested without the game.
 */
final class ArrowReader {
	/** The shaft: this many points, this far apart, from {@link #START_UP} over the block's floor; the head's first points lie this far off its last but one. */
	static final int SHAFT = 20;
	static final double STEP = 0.1;
	static final double LENGTH = STEP * (SHAFT - 1);
	static final double START_UP = 2.0;
	static final double HEAD_OFF = 0.08;
	static final int HEAD_POINTS = 2;
	/** How far a point may be from where it belongs (the game rounds its places to floats, far less). */
	static final double NEAR = 0.005;
	/** The line runs through the middles of the dug block and the next burrow's: this far under the shaft. */
	static final double BELOW_SHAFT = 1.5;
	/** A clicked block is looked over this long; an arrow comes only this long after a dig line (0.3 s at most in the recordings). */
	static final long CLICKED_MILLIS = 4_000L;
	static final long DIG_MILLIS = 4_000L;
	/** An arrow first drawn this shortly before a dig line is that dig's too (in the recordings the line always came first). */
	static final long EARLY_MILLIS = 300L;
	/** An arrow drawn again is the same one until it was not seen for this long (the game draws one for up to 15 s; SBO keeps it 18). */
	static final long SAME_MILLIS = 20_000L;
	static final double SAME_DIRECTION = 0.001;
	/** An arrow has 34 points; a few arrows over the same block are the most. */
	private static final int MOST_POINTS = 160;
	private static final int MOST_BLOCKS = 64;

	/** An arrow: its line from the dug block, and the block. */
	record Arrow(ArrowShape.Ray ray, int[] from) {
	}

	private static final class Clicked {
		final int[] block;
		long at;
		final List<ArrowShape.Point> points = new ArrayList<>();

		Clicked(int[] block) {
			this.block = block;
		}
	}

	private static final class Found {
		final Arrow arrow;
		final long firstAt;
		long seenAt;
		boolean told;

		Found(Arrow arrow, long firstAt) {
			this.arrow = arrow;
			this.firstAt = firstAt;
			seenAt = firstAt;
		}
	}

	private final Map<Long, Clicked> clicked = new HashMap<>();
	private final List<Found> found = new ArrayList<>();
	private long dugAt = Long.MIN_VALUE / 2;

	/** The player clicked a block with the spade. */
	void clicked(int[] block, long now) {
		clicked.values().removeIf(one -> now - one.at > CLICKED_MILLIS);
		long key = BurrowCandidates.key(block[0], block[1], block[2]);
		Clicked known = clicked.get(key);
		if (known == null && clicked.size() < MOST_BLOCKS) {
			known = new Clicked(block);
			clicked.put(key, known);
		}
		if (known != null) {
			known.at = now;
		}
	}

	/** A dig line of the player's: its arrow comes now. @return the arrow when it came just before the line; else null */
	Arrow dug(long now) {
		dugAt = now;
		// what was drawn before it belongs to another arrow
		clicked.values().forEach(one -> one.points.clear());
		for (Found one : found) {
			if (!one.told && now - one.firstAt <= EARLY_MILLIS) {
				one.told = true;
				return one.arrow;
			}
		}
		return null;
	}

	/** A point of dust. @return the arrow it completes, when it is a new one; else null */
	Arrow point(ArrowShape.Point point, long now) {
		if (clicked.isEmpty() || ArrowShape.Range.of(point.codeX(), point.codeY(), point.codeZ()) == null) {
			return null;
		}
		Iterator<Clicked> it = clicked.values().iterator();
		while (it.hasNext()) {
			Clicked one = it.next();
			if (now - one.at > CLICKED_MILLIS) {
				it.remove();
				continue;
			}
			if (off(point, start(one.block)) > LENGTH + NEAR || one.points.size() >= MOST_POINTS || known(one.points, point)) {
				continue;
			}
			one.points.add(point);
			ArrowShape.Ray ray = arrow(one.points, one.block);
			if (ray != null) {
				one.points.clear();
				Arrow arrow = new Arrow(ray, one.block);
				Found drawn = drawn(arrow, now);
				if (!drawn.told && drawn.firstAt >= dugAt && now - dugAt <= DIG_MILLIS) {
					drawn.told = true;
					return arrow;
				}
			}
		}
		return null;
	}

	void clear() {
		clicked.clear();
		found.clear();
		dugAt = Long.MIN_VALUE / 2;
	}

	/** @return what is known of an arrow: the same one drawn again, or a new one */
	private Found drawn(Arrow arrow, long now) {
		found.removeIf(one -> now - one.seenAt > SAME_MILLIS);
		for (Found one : found) {
			ArrowShape.Ray a = one.arrow.ray();
			ArrowShape.Ray b = arrow.ray();
			if (java.util.Arrays.equals(one.arrow.from(), arrow.from())
				&& Math.abs(a.dx() - b.dx()) + Math.abs(a.dy() - b.dy()) + Math.abs(a.dz() - b.dz()) < SAME_DIRECTION) {
				one.seenAt = now;
				return one;
			}
		}
		Found one = new Found(arrow, now);
		found.add(one);
		return one;
	}

	/** @return the line of the arrow over a block, when the points hold all of its shaft and some of its head; else null */
	static ArrowShape.Ray arrow(List<ArrowShape.Point> points, int[] block) {
		if (points.size() < SHAFT + HEAD_POINTS) {
			return null;
		}
		double[] start = start(block);
		for (ArrowShape.Point tip : points) {
			double length = off(tip, start);
			if (Math.abs(length - LENGTH) > NEAR) {
				continue;
			}
			double dx = (tip.x() - start[0]) / length;
			double dy = (tip.y() - start[1]) / length;
			double dz = (tip.z() - start[2]) / length;
			if (shaft(points, start, dx, dy, dz) && head(points, start, dx, dy, dz)) {
				ArrowShape.Range range = ArrowShape.Range.of(tip.codeX(), tip.codeY(), tip.codeZ());
				return new ArrowShape.Ray(start[0], start[1] - BELOW_SHAFT, start[2], dx, dy, dz, range.nearest, range.farthest);
			}
		}
		return null;
	}

	private static boolean shaft(List<ArrowShape.Point> points, double[] start, double dx, double dy, double dz) {
		for (int i = 0; i < SHAFT; i++) {
			double[] at = {start[0] + dx * STEP * i, start[1] + dy * STEP * i, start[2] + dz * STEP * i};
			boolean there = false;
			for (ArrowShape.Point point : points) {
				if (off(point, at) <= NEAR) {
					there = true;
					break;
				}
			}
			if (!there) {
				return false;
			}
		}
		return true;
	}

	/** Without its head, the shaft of another arrow pointing at this block would count as one starting here. */
	private static boolean head(List<ArrowShape.Point> points, double[] start, double dx, double dy, double dz) {
		double along = LENGTH - STEP;
		double[] neck = {start[0] + dx * along, start[1] + dy * along, start[2] + dz * along};
		int there = 0;
		for (ArrowShape.Point point : points) {
			if (Math.abs(off(point, neck) - HEAD_OFF) <= NEAR) {
				there++;
			}
		}
		return there >= HEAD_POINTS;
	}

	private static boolean known(List<ArrowShape.Point> points, ArrowShape.Point point) {
		for (ArrowShape.Point one : points) {
			if (one.x() == point.x() && one.y() == point.y() && one.z() == point.z()) {
				return true;
			}
		}
		return false;
	}

	private static double[] start(int[] block) {
		return new double[] {block[0] + 0.5, block[1] + START_UP, block[2] + 0.5};
	}

	private static double off(ArrowShape.Point point, double[] at) {
		double x = point.x() - at[0];
		double y = point.y() - at[1];
		double z = point.z() - at[2];
		return Math.sqrt(x * x + y * y + z * z);
	}
}
