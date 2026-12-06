package dev.tim1337.lumio.skyblock.mining;

import java.util.HashMap;
import java.util.Map;

/**
 * Where a corpse's body really is (2026-11-29): corpses stand, sit or lie, posed armor stands in armor, so the stand's own block (its feet) is often
 * not where the body shows. The armor's parts (helmet, chest, arms, legs) are placed as the game draws them on a posed stand, and the block holding
 * most of them is the one to mark. Only what is drawn moves: the spot is still stored at the stand's block. Plain math, tested without the game.
 */
final class CorpseBody {
	/** The game's model space: 16 pixels a block, y downwards, the feet 24 pixels below the model's origin; the draw lifts the model this much. */
	private static final double PIXELS = 16.0;
	private static final double MODEL_LIFT_BLOCKS = 1.501;
	/** A small armor stand is drawn at half size. */
	private static final double SMALL_SCALE = 0.5;
	/** Points sampled along each edge of a part: 4 × 4 × 4 per part, each weighted by the part's size. */
	private static final int SAMPLES = 4;

	/** An armor part as the game shapes it on an armor stand: its pivot and its box, in model pixels. */
	private record Part(double pivotX, double pivotY, double pivotZ, double x, double y, double z, double width, double height, double depth) {
		double volume() {
			return width * height * depth;
		}
	}

	private static final Part HEAD = new Part(0, 1, 0, -4, -8, -4, 8, 8, 8);
	private static final Part BODY = new Part(0, 0, 0, -4, 0, -2, 8, 12, 4);
	private static final Part RIGHT_ARM = new Part(-5, 2, 0, -3, -2, -2, 4, 12, 4);
	private static final Part LEFT_ARM = new Part(5, 2, 0, -1, -2, -2, 4, 12, 4);
	private static final Part RIGHT_LEG = new Part(-1.9, 11, 0, -2, 0, -2, 4, 12, 4);
	private static final Part LEFT_LEG = new Part(1.9, 11, 0, -2, 0, -2, 4, 12, 4);

	/** A part's rotation, in degrees, as the stand keeps it (x, then y, then z). */
	record Pose(float x, float y, float z) {
		static final Pose ZERO = new Pose(0, 0, 0);
	}

	/** A posed stand: where it stands, which way it faces (degrees, as the game's yaw), whether it is small, and the pose of each part. */
	record Stand(double x, double y, double z, float yaw, boolean small, Pose head, Pose body, Pose leftArm, Pose rightArm, Pose leftLeg, Pose rightLeg) {
	}

	private CorpseBody() {
	}

	/** @return the block holding most of the body, {x, y, z} */
	static int[] block(Stand stand) {
		Map<Long, Double> weights = new HashMap<>();
		double scale = stand.small() ? SMALL_SCALE : 1.0;
		double turn = Math.toRadians(180.0 - stand.yaw());
		double cos = Math.cos(turn);
		double sin = Math.sin(turn);
		Part[] parts = {HEAD, BODY, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG};
		Pose[] poses = {stand.head(), stand.body(), stand.leftArm(), stand.rightArm(), stand.leftLeg(), stand.rightLeg()};
		int[] best = null;
		double bestWeight = -1;
		for (int p = 0; p < parts.length; p++) {
			Part part = parts[p];
			Pose pose = poses[p];
			double weight = part.volume() / (SAMPLES * SAMPLES * SAMPLES);
			for (int i = 0; i < SAMPLES; i++) {
				for (int j = 0; j < SAMPLES; j++) {
					for (int k = 0; k < SAMPLES; k++) {
						double[] point = rotated(pose, part.x() + part.width() * (i + 0.5) / SAMPLES, part.y() + part.height() * (j + 0.5) / SAMPLES,
							part.z() + part.depth() * (k + 0.5) / SAMPLES);
						// the draw: flipped on x and y, lifted, turned to face the stand's way, scaled, at the stand
						double mx = -(point[0] + part.pivotX()) / PIXELS;
						double my = MODEL_LIFT_BLOCKS - (point[1] + part.pivotY()) / PIXELS;
						double mz = (point[2] + part.pivotZ()) / PIXELS;
						int bx = (int) Math.floor(stand.x() + scale * (mx * cos + mz * sin));
						int by = (int) Math.floor(stand.y() + scale * my);
						int bz = (int) Math.floor(stand.z() + scale * (-mx * sin + mz * cos));
						double sum = weights.merge(key(bx, by, bz), weight, Double::sum);
						if (sum > bestWeight) {
							bestWeight = sum;
							best = new int[] {bx, by, bz};
						}
					}
				}
			}
		}
		return best;
	}

	/** @return a point of a part turned by its pose, as the game turns a model part (z, then y, then x, applied to the point in reverse) */
	private static double[] rotated(Pose pose, double x, double y, double z) {
		double ax = Math.toRadians(pose.x());
		double ay = Math.toRadians(pose.y());
		double az = Math.toRadians(pose.z());
		// about x
		double y1 = y * Math.cos(ax) - z * Math.sin(ax);
		double z1 = y * Math.sin(ax) + z * Math.cos(ax);
		// about y
		double x2 = x * Math.cos(ay) + z1 * Math.sin(ay);
		double z2 = -x * Math.sin(ay) + z1 * Math.cos(ay);
		// about z
		double x3 = x2 * Math.cos(az) - y1 * Math.sin(az);
		double y3 = x2 * Math.sin(az) + y1 * Math.cos(az);
		return new double[] {x3, y3, z2};
	}

	private static long key(int x, int y, int z) {
		return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
	}
}
