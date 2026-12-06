package dev.tim1337.lumio.skyblock.diana;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/**
 * The ground of the Hub, the one list of it (2026-12-02): which blocks a burrow can be on, which count as ground, and on which block of its column a
 * guess's marker stands. A guess keeps its height while that is the top of some ground, also under an overhang: the trail or the arrow gives the
 * height too, and in the recorded session every one of 681 guesses stood at its burrow's height. A height inside or below the ground, or in the air,
 * goes to the top of the ground next to it, else to the column's highest; leaves, trunks and whatever else stands above are passed. The choice is
 * plain logic, tested without the game.
 */
final class BurrowGround {
	/** Ground this near a guess's height (up or down) is the one it means: a rough height is off by a block or two, an overhang is farther away. */
	static final int NEAR = 3;
	/** The lists, apart so the choice of a height needs no game. */
	private static final class Kinds {
		/** The block burrows are on; SBO and SkyHanni allow the same. */
		private static final Block BURROW = Blocks.GRASS_BLOCK;
		/** Ground a marker can stand on: the burrows' block and what lies beside and under it. Blocks, not tags: what a server's tags hold differs. */
		private static final Set<Block> GROUND = Set.of(BURROW, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PODZOL, Blocks.MYCELIUM,
			Blocks.DIRT_PATH, Blocks.FARMLAND, Blocks.MOSS_BLOCK, Blocks.MUD);
	}

	/** One column of loaded terrain, asked by height. */
	interface Column {
		/** @return whether the block is ground */
		boolean ground(int y);

		/** @return whether the block leaves room for the ground under it to be a top: air, plants, leaves, a trunk; not ground or a full block */
		boolean open(int y);

		/** @return whether nothing stands in the block */
		boolean empty(int y);
	}

	private BurrowGround() {
	}

	/**
	 * @return whether a burrow can be on a block with another above it: a grass block with air on it, or a plant, leaves or a spruce fence (the Hub's
	 *         burrows lie where its decoration grows; the blocks the other solvers allow, a game fact)
	 */
	static boolean holdsBurrow(BlockState block, BlockState above) {
		return block.is(Kinds.BURROW) && (above.isAir() || above.is(Blocks.SHORT_GRASS) || above.is(Blocks.TALL_GRASS) || above.is(Blocks.FERN)
			|| above.is(Blocks.LARGE_FERN) || above.is(BlockTags.FLOWERS) || above.is(BlockTags.LEAVES) || above.is(Blocks.SPRUCE_FENCE));
	}

	static boolean ground(BlockState block) {
		return Kinds.GROUND.contains(block.getBlock());
	}

	static boolean open(BlockState block) {
		return !ground(block) && (!block.isSolidRender() || block.is(BlockTags.LOGS) || block.is(BlockTags.LEAVES));
	}

	/**
	 * @param y     the height the trail or the arrow gave
	 * @param exact whether the trail fits that very block: then it is the burrow's, and an empty block there is the one the player is digging just now
	 *              (the client takes it away until the server puts it back)
	 * @return the height the marker stands at: {@code y} on the top of ground; else the nearest such top within {@link #NEAR}, the upper of two; else the
	 *         column's highest; {@code y} where the column has none
	 */
	static int height(Column column, int y, boolean exact, int lowest, int highest) {
		if (top(column, y) || exact && column.empty(y)) {
			return y;
		}
		for (int off = 1; off <= NEAR; off++) {
			if (top(column, y + off)) {
				return y + off;
			}
			if (top(column, y - off)) {
				return y - off;
			}
		}
		for (int at = highest; at >= lowest; at--) {
			if (top(column, at)) {
				return at;
			}
		}
		return y;
	}

	private static boolean top(Column column, int y) {
		return column.ground(y) && column.open(y + 1);
	}
}
