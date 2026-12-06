package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Ice Path's ice, in the room's own blocks (x and z as the room counts them, unturned), without the game. The silverfish slides over it in one
 * of four directions until a block or the ice's end stops it; it is out once it stops in the gap of the door side. How many slides each place
 * still needs is counted backwards from that gap, once per board: every way out is then read off that count, from wherever the silverfish rests,
 * without a new search.
 */
final class SlideBoard {
	/** The ice: room x from {@link #MIN_X} to {@link #MAX_X}, room z from {@link #MIN_Z} to {@link #MAX_Z}, one layer at {@link #Y}. */
	static final int MIN_X = 7;
	static final int MAX_X = 23;
	static final int MIN_Z = 8;
	static final int MAX_Z = 24;
	static final int Y = 67;
	/** The gap on the door side (the ice's last line, z {@link #MAX_Z}): the room x it spans. */
	static final int GAP_MIN_X = 14;
	static final int GAP_MAX_X = 16;
	private static final int WIDTH = MAX_X - MIN_X + 1;
	private static final int DEPTH = MAX_Z - MIN_Z + 1;
	/** The four directions in room x and z: toward the door side first, then across, then away from it. */
	private static final int[][] DIRECTIONS = {{0, 1}, {1, 0}, {-1, 0}, {0, -1}};
	private static final int NO_WAY = -1;

	private final boolean[] stone = new boolean[WIDTH * DEPTH];
	/** Per place and direction, where a slide that way ends; filled with the count. */
	private final int[] slideEnd = new int[WIDTH * DEPTH * DIRECTIONS.length];
	/** Per place, the slides still needed to the gap; {@link #NO_WAY} where none leads there. */
	private final int[] slidesLeft = new int[WIDTH * DEPTH];
	private boolean counted;

	/** @return whether a room place is on the ice */
	static boolean onIce(int x, int z) {
		return x >= MIN_X && x <= MAX_X && z >= MIN_Z && z <= MAX_Z;
	}

	/** Sets whether a block stands on the ice at a room place; the count is made again on the next question. */
	void setStone(int x, int z, boolean block) {
		int at = place(x, z);
		if (stone[at] != block) {
			stone[at] = block;
			counted = false;
		}
	}

	/**
	 * @return the places the silverfish stops at on a shortest way out, each {room x, room z}, from the given place to the gap; empty where no way
	 *         leads out
	 */
	List<int[]> wayOut(int x, int z) {
		if (!onIce(x, z)) {
			return List.of();
		}
		count();
		int at = place(x, z);
		if (slidesLeft[at] == NO_WAY) {
			return List.of();
		}
		List<int[]> stops = new ArrayList<>(slidesLeft[at] + 1);
		stops.add(new int[] {x, z});
		while (slidesLeft[at] > 0) {
			at = nextStop(at);
			stops.add(new int[] {MIN_X + at % WIDTH, MIN_Z + at / WIDTH});
		}
		return stops;
	}

	/** @return the end of the first slide (in {@link #DIRECTIONS}' order) that brings the silverfish one slide nearer the gap */
	private int nextStop(int at) {
		for (int d = 0; d < DIRECTIONS.length; d++) {
			int end = slideEnd[at * DIRECTIONS.length + d];
			if (slidesLeft[end] == slidesLeft[at] - 1) {
				return end;
			}
		}
		throw new IllegalStateException("the count has no nearer place");
	}

	/** Counts the slides left for every place, from the gap backwards: each round finds the places one slide farther away. */
	private void count() {
		if (counted) {
			return;
		}
		for (int at = 0; at < stone.length; at++) {
			for (int d = 0; d < DIRECTIONS.length; d++) {
				slideEnd[at * DIRECTIONS.length + d] = stone[at] ? at : slide(at, DIRECTIONS[d]);
			}
		}
		Arrays.fill(slidesLeft, NO_WAY);
		int[] ring = new int[stone.length];
		int size = 0;
		for (int x = GAP_MIN_X; x <= GAP_MAX_X; x++) {
			int at = place(x, MAX_Z);
			if (!stone[at]) {
				slidesLeft[at] = 0;
				ring[size++] = at;
			}
		}
		for (int read = 0; read < size; read++) {
			int target = ring[read];
			for (int at = 0; at < stone.length; at++) {
				if (slidesLeft[at] != NO_WAY || stone[at]) {
					continue;
				}
				for (int d = 0; d < DIRECTIONS.length; d++) {
					if (slideEnd[at * DIRECTIONS.length + d] == target) {
						slidesLeft[at] = slidesLeft[target] + 1;
						ring[size++] = at;
						break;
					}
				}
			}
		}
		counted = true;
	}

	/** @return where a slide from a free place in one direction ends: the last free place before a block or the ice's end */
	private int slide(int at, int[] direction) {
		int x = MIN_X + at % WIDTH;
		int z = MIN_Z + at / WIDTH;
		while (onIce(x + direction[0], z + direction[1]) && !stone[place(x + direction[0], z + direction[1])]) {
			x += direction[0];
			z += direction[1];
		}
		return place(x, z);
	}

	private static int place(int x, int z) {
		return (z - MIN_Z) * WIDTH + (x - MIN_X);
	}
}
