package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.List;

/**
 * The blocks the arrow after a dig points at (2026-12-02): it points exactly at the next burrow's block, so only blocks on its line count, as SBO and
 * SkyHanni take them. The grass block nearest to the line, taken before, stood beside it whenever the real one was not loaded yet: at 22:51:54 of that
 * day on the Spider's Den, 0.1 % off the line, while the line runs exactly through -170 71 -126. Plain logic, tested without the game.
 */
final class ArrowGuess {
	/**
	 * How far off the line a block's middle can be, per block of distance: the line runs exactly from the dug block's middle to the next burrow's, and only
	 * the tip's place is rounded, to a float (at most 0.0000044 in SBO's measurements, whose value this is). The line runs through several blocks when its
	 * direction is a simple one; they fit equally well.
	 */
	static final double ON_LINE = 0.00001;
	/** At most this many are kept, the nearest: a line straight along the ground runs through many, and the burrow lay behind 8 of them once. */
	static final int MOST = 32;
	private static final double STEP = 0.5;

	private ArrowGuess() {
	}

	/**
	 * @param from  the first distance looked at (nearer blocks are the burrow just dug)
	 * @param holds whether a burrow can be on a block: in the region, and where it is loaded by its blocks
	 * @return the blocks the arrow can mean, the nearest first; empty for none
	 */
	static List<int[]> blocks(ArrowShape.Ray ray, double from, SpadeExact.Holds holds) {
		return blocks(ray, from, holds, ON_LINE);
	}

	/** @param onLine how far off the line a block's middle can be ({@link #ON_LINE}; more for recordings, which round to four digits) */
	static List<int[]> blocks(ArrowShape.Ray ray, double from, SpadeExact.Holds holds, double onLine) {
		List<int[]> on = new ArrayList<>();
		int[] last = null;
		for (double distance = Math.max(from, ray.nearest()); distance <= ray.farthest() && on.size() < MOST; distance += STEP) {
			double[] at = ray.at(distance);
			int[] block = {(int) Math.floor(at[0]), (int) Math.floor(at[1]), (int) Math.floor(at[2])};
			if (last != null && java.util.Arrays.equals(last, block)) {
				continue;
			}
			last = block;
			if (ArrowShape.score(ray, block) <= onLine && holds.burrow(block[0], block[1], block[2])) {
				on.add(block);
			}
		}
		return on;
	}
}
