package dev.tim1337.lumio.skyblock.diana;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The parts of a burrow's block a click can hit past a dying mob, held against the game's own line through its boxes ({@link AABB#clip}). */
class OpenFacesTest {
	private static final int[] BLOCK = {0, 63, 3};
	private static final int UP = 3;
	private static final int NORTH = 4;
	private static final double REACH = 4.5;
	/** Standing on the ground (64) three blocks before the burrow. */
	private static final Vec3 EYE = new Vec3(0.5, 65.62, 0.5);
	private static final int CELLS = OpenFaces.CELLS;

	private final OpenFaces faces = new OpenFaces();

	@Test
	void withoutADyingMobNothingIsFound() {
		assertFalse(look(EYE, List.of(), List.of()));
		// one beside the way, and one behind the burrow
		assertFalse(look(EYE, List.of(mob(2.5, 64, 2), mob(0.5, 64, 4.9)), List.of()));
		assertEquals(0, faces.rectCount());
	}

	@Test
	void aMobBeforeTheLeftHalfLeavesTheRight() {
		// its box ends at x = 0.5, the eye's own x: the line to everything beyond passes it
		List<AABB> mobs = List.of(mob(0.2, 64, 2));
		assertTrue(look(EYE, mobs, ground()));
		for (int row = 0; row < CELLS; row++) {
			for (int column = 0; column < CELLS; column++) {
				// a face looking up: its rows run along x, its columns along z
				assertEquals(row >= CELLS / 2, faces.open(UP, row, column), "row " + row + ", column " + column);
			}
		}
		// the ground beside it covers every other face
		assertEquals(CELLS * CELLS / 2, openCells());
		assertEquals(1, faces.rectCount());
		assertAsTheGame(EYE, mobs, ground());
	}

	@Test
	void aMobBeforeAllOfItLeavesNothing() {
		List<AABB> mobs = List.of(new AABB(-1, 64, 1.5, 2, 66, 2.5));
		assertTrue(look(EYE, mobs, ground()));
		assertEquals(0, faces.rectCount());
		assertEquals(0, openCells());
	}

	@Test
	void aMobAroundTheEyeTakesEveryClick() {
		assertTrue(look(EYE, List.of(mob(0.5, 64, 0.6)), ground()));
		assertEquals(0, faces.rectCount());
	}

	@Test
	void aBlockInBetweenHidesToo() {
		List<AABB> mobs = List.of(mob(0.2, 64, 2));
		List<AABB> others = new ArrayList<>(ground());
		others.add(new AABB(0.75, 64, 2, 1.75, 65, 3));
		assertTrue(look(EYE, mobs, others));
		assertTrue(openCells() > 0 && openCells() < CELLS * CELLS / 2);
		assertFalse(faces.open(UP, CELLS - 1, 0));
		assertAsTheGame(EYE, mobs, others);
	}

	@Test
	void aMobBeforeAPartAnotherBlockHidesAnywayChangesNothing() {
		// only the side below the ground lies behind the mob's line, and the ground hides that already
		AABB low = new AABB(0, 63, 2, 1, 63.5, 2.9);
		assertTrue(look(EYE, List.of(low), List.of()));
		assertFalse(look(EYE, List.of(low), ground()));
	}

	@Test
	void onlyWhatIsInReachCounts() {
		// eyes so far back that only the top's near part can be hit
		Vec3 eye = new Vec3(0.5, 65.62, -0.6);
		List<AABB> mobs = List.of(mob(0.2, 64, 2));
		assertTrue(look(eye, mobs, ground()));
		assertTrue(faces.open(UP, CELLS - 1, 0));
		assertFalse(faces.open(UP, CELLS - 1, CELLS - 1));
		assertFalse(look(new Vec3(0.5, 65.62, -3), mobs, ground()));
	}

	@Test
	void theRectanglesAreExactlyTheOpenCells() {
		Random random = new Random(7);
		for (int round = 0; round < 300; round++) {
			Vec3 eye = new Vec3(random.nextDouble() * 6 - 2.5, 63 + random.nextDouble() * 4, random.nextDouble() * 6);
			if (new AABB(0, 63, 3, 1, 64, 4).inflate(0.01).contains(eye)) {
				continue;
			}
			List<AABB> mobs = List.of(mob(random.nextDouble() * 4 - 1.5, 63 + random.nextDouble(), 1 + random.nextDouble() * 3));
			List<AABB> others = List.of(mob(random.nextDouble() * 4 - 1.5, 63 + random.nextDouble() * 2, 1 + random.nextDouble() * 3));
			if (!look(eye, mobs, others)) {
				continue;
			}
			assertAsTheGame(eye, mobs, others);
			boolean[] drawn = new boolean[OpenFaces.FACES * CELLS * CELLS];
			for (int i = 0; i < faces.rectCount(); i++) {
				int at = i * OpenFaces.RECT_VALUES;
				for (int row = faces.rects()[at + 1]; row < faces.rects()[at + 2]; row++) {
					for (int column = faces.rects()[at + 3]; column < faces.rects()[at + 4]; column++) {
						int cell = (faces.rects()[at] * CELLS + row) * CELLS + column;
						assertFalse(drawn[cell], "no cell is drawn twice");
						drawn[cell] = true;
					}
				}
			}
			for (int cell = 0; cell < drawn.length; cell++) {
				assertEquals(faces.open(cell / CELLS / CELLS, cell / CELLS % CELLS, cell % CELLS), drawn[cell]);
			}
		}
	}

	@Test
	void theFaceTowardTheEyeIsTheNorthOne() {
		assertTrue(look(EYE, List.of(mob(0.2, 63, 2)), List.of()));
		// a face looking along z: its rows run along y, its columns along x
		assertTrue(faces.open(NORTH, CELLS - 1, CELLS - 1));
		assertFalse(faces.open(NORTH, CELLS - 1, 0));
	}

	/** Each cell as the game finds it: the first box on the line from the eye, one around the eye before all. */
	private void assertAsTheGame(Vec3 eye, List<AABB> mobs, List<AABB> others) {
		AABB block = new AABB(BLOCK[0], BLOCK[1], BLOCK[2], BLOCK[0] + 1, BLOCK[1] + 1, BLOCK[2] + 1);
		List<AABB> all = new ArrayList<>(mobs);
		all.addAll(others);
		for (int face = 0; face < OpenFaces.FACES; face++) {
			for (int row = 0; row < CELLS; row++) {
				for (int column = 0; column < CELLS; column++) {
					double[] at = new double[3];
					at[OpenFaces.axis(face)] = BLOCK[OpenFaces.axis(face)] + OpenFaces.side(face);
					at[OpenFaces.columnAxis(face)] = BLOCK[OpenFaces.columnAxis(face)] + (column + 0.5) / CELLS;
					at[OpenFaces.rowAxis(face)] = BLOCK[OpenFaces.rowAxis(face)] + (row + 0.5) / CELLS;
					Vec3 cell = new Vec3(at[0], at[1], at[2]);
					// the line goes on a little past the cell, as the player's does
					Vec3 end = eye.add(cell.subtract(eye).scale(1.1));
					Vec3 hit = block.clip(eye, end).orElse(null);
					boolean open = hit != null && hit.distanceTo(cell) < 1.0e-6 && hit.distanceTo(eye) < REACH;
					for (AABB box : all) {
						Vec3 before = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
						open &= before == null || before.distanceTo(eye) >= cell.distanceTo(eye) - 1.0e-6;
					}
					assertEquals(open, faces.open(face, row, column), "face " + face + ", row " + row + ", column " + column + " from " + eye);
				}
			}
		}
	}

	private boolean look(Vec3 eye, List<AABB> mobs, List<AABB> others) {
		return faces.look(BLOCK, eye.x, eye.y, eye.z, REACH, boxes(mobs), boxes(others));
	}

	private static OpenFaces.Boxes boxes(List<AABB> all) {
		OpenFaces.Boxes boxes = new OpenFaces.Boxes();
		for (AABB box : all) {
			boxes.add(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
		}
		return boxes;
	}

	private int openCells() {
		int cells = 0;
		for (int face = 0; face < OpenFaces.FACES; face++) {
			for (int row = 0; row < CELLS; row++) {
				for (int column = 0; column < CELLS; column++) {
					cells += faces.open(face, row, column) ? 1 : 0;
				}
			}
		}
		return cells;
	}

	/** A zombie's box, its feet at a place. */
	private static AABB mob(double x, double y, double z) {
		return new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.95, z + 0.3);
	}

	/** The flat ground around the burrow's block, without it. */
	private static List<AABB> ground() {
		List<AABB> ground = new ArrayList<>();
		for (int x = -2; x <= 2; x++) {
			for (int z = -1; z <= 5; z++) {
				if (x != BLOCK[0] || z != BLOCK[2]) {
					ground.add(new AABB(x, 63, z, x + 1, 64, z + 1));
				}
			}
		}
		return ground;
	}
}
