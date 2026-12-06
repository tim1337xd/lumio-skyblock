package dev.tim1337.lumio.skyblock.diana;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** On which block of its column a guess's marker stands: under a tree, under an overhang, in the ground, in the air, and where the column loads later. */
class BurrowGroundTest {
	private static final int LOWEST = 70;
	private static final int HIGHEST = 101;

	/** A column from y 70 up: g grass, d dirt, s stone, l leaves, t trunk, p a plant, space for air (also above the text). */
	private static BurrowGround.Column column(String blocks) {
		return new BurrowGround.Column() {
			private char at(int y) {
				int i = y - LOWEST;
				return i < 0 ? 's' : i < blocks.length() ? blocks.charAt(i) : ' ';
			}

			@Override
			public boolean ground(int y) {
				return at(y) == 'g' || at(y) == 'd';
			}

			@Override
			public boolean open(int y) {
				return " ltp".indexOf(at(y)) >= 0;
			}

			@Override
			public boolean empty(int y) {
				return at(y) == ' ';
			}
		};
	}

	private static int height(String blocks, int y) {
		return BurrowGround.height(column(blocks), y, false, LOWEST, HIGHEST);
	}

	@Test
	void underATreeItIsTheGrassNeverTheTree() {
		// 70 stone, 71 dirt, 72 grass, then air and a canopy; and the trunk itself on the grass
		String canopy = "sdg   llll";
		String trunk = "sdgttttlll";
		for (String tree : new String[] {canopy, trunk}) {
			for (int y = LOWEST; y <= 82; y++) {
				assertEquals(72, height(tree, y), "a height of " + y + " in " + tree);
			}
		}
	}

	@Test
	void underAnOverhangItIsTheGroundTheTrailMeans() {
		// grass at 72, air, and an overhang of earth with grass on top at 82
		String overhang = "sdg      sddg";
		assertEquals(72, height(overhang, 72), "the burrow under the overhang keeps its height");
		assertEquals(72, height(overhang, 71), "a block too low");
		assertEquals(72, height(overhang, 74), "a little above it");
		assertEquals(82, height(overhang, 82), "the burrow on top keeps its height");
		assertEquals(82, height(overhang, 80), "inside the overhang: its top");
		assertEquals(82, height(overhang, 77), "near neither: the highest ground of the column");
	}

	@Test
	void inOrFarBelowTheGroundItIsTheTop() {
		String hill = "ssssssssdddg p";
		assertEquals(81, height(hill, 79), "in the ground");
		assertEquals(81, height(hill, 71), "far below it");
		assertEquals(81, height(hill, 95), "in the air");
		assertEquals(75, height("ssssss", 75), "a column without ground keeps the height");
	}

	@Test
	void theExactBlockStaysWhileItIsBeingDug() {
		// the client takes the grass block away at a click until the server puts it back: air on dirt for a moment
		assertEquals(72, BurrowGround.height(column("sd "), 72, true, LOWEST, HIGHEST));
		assertEquals(73, BurrowGround.height(column("sddg"), 72, true, LOWEST, HIGHEST), "but never inside the ground");
	}

	@Test
	void anUnloadedColumnIsCorrectedOnceWhenItLoads() {
		DianaTargets targets = new DianaTargets();
		DianaTargets.Target guess = targets.guess("spade", 1, new int[] {10, 75, 20}, null, null, 0, true);
		guess.waitsForGround = true;
		int before = targets.changes();
		// its chunk came: the ground lies at 72
		targets.settle(guess, new int[] {10, height("sdg", 75), 20});
		assertEquals(72, guess.block[1]);
		assertEquals(before + 1, targets.changes(), "drawn again once");
		assertFalse(guess.waitsForGround, "never moved again");
		assertEquals(10, guess.block[0]);
		assertEquals(20, guess.block[2]);
	}
}
