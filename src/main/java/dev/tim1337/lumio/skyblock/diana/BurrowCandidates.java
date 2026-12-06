package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * The blocks an unsure spade guess can be (2026-11-28), in the order found best on the player's Alpha trails: place by place as the notes and the
 * distance order them ({@link TrailNotes}), and within a place the blocks that can hold a burrow by how well a burrow there fits the trail; blocks
 * that fit about equally go by how near they lie to the place's fitted end, which was within a block of the burrow in 10 of 12 trails. No fixed
 * score cut: far out every block fits, near in the burrow's own block can score high. Where none of the places is in loaded terrain nothing can be
 * told yet: the guess stays a line until it loads. Plain logic, tested without the game.
 */
final class BurrowCandidates {
	/** Around a place, the burrow's block is looked for this far to the sides and up or down. */
	static final int SIDE = 3;
	static final int UP_DOWN = 2;
	/** Blocks whose scores differ by less than this fit equally well; their distance to the place's end decides. */
	static final double SAME_FIT = 1.0;
	/** This many blocks are kept per place, the best ones. */
	static final int PER_PLACE = 4;

	/** What the world says of a block: whether its terrain is loaded, and whether it can hold a burrow. */
	interface World {
		boolean loaded(int x, int y, int z);

		boolean burrowable(int x, int y, int z);
	}

	/** The candidates, best first; and whether no place lay in loaded terrain (then the list is empty). */
	record Found(List<int[]> blocks, boolean unloaded) {
	}

	private record Scored(int[] block, double score, double offEnd) {
	}

	private BurrowCandidates() {
	}

	/**
	 * @param places the places in the order to look at them
	 * @param score  how well a burrow at a block fits the trail (lower is better)
	 */
	static Found find(List<SpadeCurve.Place> places, World world, ToDoubleFunction<int[]> score) {
		Set<Long> looked = new HashSet<>();
		List<int[]> blocks = new ArrayList<>();
		boolean anyLoaded = false;
		for (SpadeCurve.Place place : places) {
			int[] end = place.block();
			if (!world.loaded(end[0], end[1], end[2])) {
				continue;
			}
			anyLoaded = true;
			List<Scored> scored = new ArrayList<>();
			for (int dx = -SIDE; dx <= SIDE; dx++) {
				for (int dz = -SIDE; dz <= SIDE; dz++) {
					for (int dy = -UP_DOWN; dy <= UP_DOWN; dy++) {
						int x = end[0] + dx;
						int y = end[1] + dy;
						int z = end[2] + dz;
						if (!looked.add(key(x, y, z)) || !world.burrowable(x, y, z)) {
							continue;
						}
						int[] block = {x, y, z};
						double offEnd = Math.sqrt(square(x + 0.5 - place.x()) + square(y + 1.0 - place.y()) + square(z + 0.5 - place.z()));
						scored.add(new Scored(block, score.applyAsDouble(block), offEnd));
					}
				}
			}
			blocks.addAll(best(scored));
		}
		return new Found(blocks, !anyLoaded);
	}

	/** @return the best few of a place's blocks: by fit in steps of {@link #SAME_FIT} from the best one, then by how near the fitted end */
	static List<int[]> best(List<Scored> scored) {
		double least = Double.MAX_VALUE;
		for (Scored block : scored) {
			least = Math.min(least, block.score());
		}
		double floor = least;
		scored.sort(Comparator.comparingInt((Scored block) -> (int) Math.floor((block.score() - floor) / SAME_FIT)).thenComparingDouble(Scored::offEnd));
		List<int[]> blocks = new ArrayList<>();
		for (int i = 0; i < Math.min(PER_PLACE, scored.size()); i++) {
			blocks.add(scored.get(i).block());
		}
		return blocks;
	}

	static long key(int x, int y, int z) {
		return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
	}

	private static double square(double value) {
		return value * value;
	}
}
