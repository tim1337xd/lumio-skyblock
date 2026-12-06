/*
 * The Hub island's chunk rows and the burrow ranges are adapted from SBO (https://github.com/SkyblockOverhaul/SBO), src/main/kotlin/net/sbo/mod/:
 * utils/hubcache/HubIsland.kt (ISLAND_CHUNKS), diana/guesses/ArrowGuessBurrow.kt (the Hub bounds).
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

/**
 * Where in the Hub burrows spawn (2026-12-02): on its main island, at the heights burrows lie at. Not on the islands at its edge, which the same world
 * holds (the Spider's Den, the Barn, the Park have grass too), not under the island and not in the void. The island's outline by chunks and the ranges
 * are SBO's measurements (its Hub island chunks, from the live and the Alpha network together; the farthest places its players ever dug). All 709
 * burrows and dig places of the user's recordings lie inside, the nearest to the outline about 4 blocks from it; so do all 3,085 burrows seen by their
 * particles in the recordings up to 2026-12-05. Guesses and burrows seen by their particles are both held to it. Plain logic. SBO's license (Apache-2.0)
 * is bundled beside the Diana data, {@code skyblock/diana/LICENSE-sbo.txt}.
 */
final class BurrowRegion {
	/** Every burrow SBO's players dug lay within x -281 to 203, y 71 to 100, z -206 to 192; a block or two to spare. */
	private static final int WEST = -283;
	private static final int EAST = 205;
	private static final int NORTH = -208;
	private static final int SOUTH = 194;
	private static final int LOWEST = 70;
	private static final int HIGHEST = 101;
	/** The island's chunks, row by row from this chunk z on: pairs of the first and last chunk x. */
	private static final int FIRST_ROW = -13;
	private static final int[][] ROWS = {{-10, 0}, {-10, 2}, {-11, 4}, {-12, 6}, {-13, 8}, {-13, 9}, {-13, 9}, {-13, 8}, {-14, 10}, {-14, 10}, {-15, 9},
		{-15, 9}, {-15, 10}, {-15, 11}, {-16, 11}, {-17, 10}, {-18, 10}, {-18, 10}, {-18, 12}, {-18, 13}, {-17, 13}, {-17, 12}, {-17, -11, -5, 12},
		{-3, 11}, {2, 9}, {3, 8}};

	private BurrowRegion() {
	}

	/** @return whether a burrow can lie at a place, by the place alone (its blocks may say otherwise once they are loaded) */
	static boolean contains(int x, int y, int z) {
		return height(y) && inBounds(x, z) && onIsland(x >> 4, z >> 4);
	}

	static int lowest() {
		return LOWEST;
	}

	static int highest() {
		return HIGHEST;
	}

	/** @return whether a place lies within the ranges across the ground (the ends of a guess's line: between them the island's bays may lie) */
	static boolean inBounds(double x, double z) {
		return x > WEST && x < EAST && z > NORTH && z < SOUTH;
	}

	private static boolean height(int y) {
		return y >= LOWEST && y <= HIGHEST;
	}

	private static boolean onIsland(int chunkX, int chunkZ) {
		int row = chunkZ - FIRST_ROW;
		if (row < 0 || row >= ROWS.length) {
			return false;
		}
		int[] ranges = ROWS[row];
		for (int i = 0; i < ranges.length; i += 2) {
			if (chunkX >= ranges[i] && chunkX <= ranges[i + 1]) {
				return true;
			}
		}
		return false;
	}
}
