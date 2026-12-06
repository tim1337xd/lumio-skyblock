package dev.tim1337.lumio.skyblock.fishing;

import java.util.ArrayList;
import java.util.List;

/**
 * One use of the Hotspot Radar: the flame trail the game sends after it, and where the trail leads. The trail starts about one block ahead of the
 * eyes; the place comes from the curve through its flames ({@link RadarCurve}, the method the open-source radar solvers share, 2026-11-28), from
 * the fourth flame on, and each flame refines it. How far the last flame moved the place says how sure it is. Plain logic, tested with the
 * recorded trails.
 */
final class RadarTrail {
	/** The first flame lies this near one block ahead of the eyes (it is exactly there; the margin covers the player moving meanwhile). */
	static final double START_NEAR = 2.5;
	/** Flames of the trail lie at most this far apart (the recorded steps grow to 2.7 blocks). */
	static final double STEP_MOST = 4.0;
	/** An estimate the last flame moved further than this is not given: the curve has not settled yet. */
	static final double MOST_SPREAD = 8.0;
	private static final int MOST_POINTS = 64;

	/** Where the trail leads, how far the last flame moved it (0 for the first estimate), and from how many flames. */
	record Estimate(double x, double y, double z, double spread, int points) {
	}

	private final double startX;
	private final double startY;
	private final double startZ;
	private final double[] xs = new double[MOST_POINTS];
	private final double[] ys = new double[MOST_POINTS];
	private final double[] zs = new double[MOST_POINTS];
	private int size;
	private double[] previous;
	/** Why the last flame was not taken, for the debug tools. */
	private String refusal = "";

	/** A use: the player's eyes and look (unit length) at the right-click. */
	RadarTrail(double eyeX, double eyeY, double eyeZ, double lookX, double lookY, double lookZ) {
		startX = eyeX + lookX;
		startY = eyeY + lookY;
		startZ = eyeZ + lookZ;
	}

	/** @return whether a flame is the trail's next point (and was taken) */
	boolean add(double x, double y, double z) {
		if (size >= MOST_POINTS) {
			refusal = "trail full";
			return false;
		}
		double fromX = size == 0 ? startX : xs[size - 1];
		double fromY = size == 0 ? startY : ys[size - 1];
		double fromZ = size == 0 ? startZ : zs[size - 1];
		double most = size == 0 ? START_NEAR : STEP_MOST;
		double dx = x - fromX;
		double dy = y - fromY;
		double dz = z - fromZ;
		if (dx * dx + dy * dy + dz * dz > most * most) {
			refusal = size == 0 ? "far from the start" : "too far from the last";
			return false;
		}
		xs[size] = x;
		ys[size] = y;
		zs[size] = z;
		size++;
		return true;
	}

	int size() {
		return size;
	}

	/** @return why the last flame offered was not taken */
	String refusal() {
		return refusal;
	}

	/** @return where the trail is expected to start: one block ahead of the eyes along the look */
	double[] start() {
		return new double[] {startX, startY, startZ};
	}

	/** @return where the trail leads, or null while the flames do not fix it yet (fewer than four, or the last one moved it too far) */
	Estimate estimate() {
		double[] place = RadarCurve.target(xs, ys, zs, size);
		if (place == null) {
			return null;
		}
		double spread = previous == null ? 0.0 : Math.sqrt(square(place[0] - previous[0]) + square(place[1] - previous[1]) + square(place[2] - previous[2]));
		boolean first = previous == null;
		previous = place;
		if (!first && spread > MOST_SPREAD) {
			return null;
		}
		return new Estimate(place[0], place[1], place[2], spread, size);
	}

	private static double square(double value) {
		return value * value;
	}
}
