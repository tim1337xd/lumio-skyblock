package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the Ancestral Spade's trail leads (2026-11-28). The trail is a cubic Bézier curve the game draws from one block ahead of the eyes to the top
 * of the burrow: its first control point lies four blocks further along the look and three up, its second three blocks above the burrow, and the
 * game spaces the trail's points evenly in the curve's parameter, so many that their number grows with the distance. This is the curve model the
 * open-source Diana solvers share; values and method are game mechanics, this code is our own.
 * <p>
 * For a guessed number of steps the burrow follows from the points by least squares, as the curve is linear in it; every step count from 5 to 200 is
 * tried and the one that fits the points best, and agrees with the distance it predicts, wins. From the third point on that pins the burrow down;
 * with two points the curve allows several places, which come back as a stretch. Plain logic, tested without the game.
 */
final class SpadeCurve {
	/** The first point lies this far ahead of the eyes along the look; within this margin the look is taken from it. */
	private static final double FIRST_AHEAD = 1.0;
	private static final double FIRST_MARGIN = 0.05;
	/** The first control point: this far along the look from the first point, and this far up. */
	private static final double CONTROL_AHEAD = 4.0;
	private static final double CONTROL_UP = 3.0;
	/** How many steps a trail to a burrow at a distance takes: steps = SLOPE · distance + OFFSET. */
	private static final double STEPS_PER_BLOCK = 0.52518;
	private static final double STEPS_OFFSET = 0.179;
	/** How far apart the points are expected to be from the curve, and the step count from its prediction: the weights of the score. */
	private static final double POINT_ERROR = 0.002;
	private static final double STEPS_ERROR = 0.12;
	private static final double FEWEST_STEPS = 5.0;
	private static final double MOST_STEPS = 200.0;
	private static final double STEP = 0.01;
	private static final double COARSE_STEP = 0.1;
	/** With two points: places whose score is below this count as possible. */
	private static final double POSSIBLE_SCORE = 25.0;
	/** Two places closer than this are one. */
	private static final double SAME_PLACE = 1.0;
	/** Scoring a given block: how far the step count may stray from the one its distance predicts, and in what steps it is tried. */
	private static final double FREE_STEPS = 0.6;
	private static final double FREE_STEP = 0.05;
	/** A trail of this many points that stops is a short one, to a burrow a few blocks away. */
	static final int SHORT_POINTS = 3;
	static final int MOST_POINTS = 64;

	/** Where the trail leads: the top middle of the burrow's block, the score, and from how many points. */
	record Place(double x, double y, double z, double score, int points) {
		/** @return the burrow's block: the place is its top middle */
		int[] block() {
			return new int[] {(int) Math.floor(x), (int) Math.round(y - 1.0), (int) Math.floor(z)};
		}
	}

	/** Where the burrow can be while the points do not pin it down: the nearest and the farthest place the curve allows. */
	record Stretch(Place near, Place far) {
	}

	private final double eyeX;
	private final double eyeY;
	private final double eyeZ;
	private final double lookX;
	private final double lookY;
	private final double lookZ;
	private final double[] xs = new double[MOST_POINTS];
	private final double[] ys = new double[MOST_POINTS];
	private final double[] zs = new double[MOST_POINTS];
	private int size;

	/** A spade use: the eyes and the look (unit length) at the right-click. */
	SpadeCurve(double eyeX, double eyeY, double eyeZ, double lookX, double lookY, double lookZ) {
		this.eyeX = eyeX;
		this.eyeY = eyeY;
		this.eyeZ = eyeZ;
		this.lookX = lookX;
		this.lookY = lookY;
		this.lookZ = lookZ;
	}

	/** @return whether the point was taken (false once the trail is full) */
	boolean add(double x, double y, double z) {
		if (size >= MOST_POINTS) {
			return false;
		}
		xs[size] = x;
		ys[size] = y;
		zs[size] = z;
		size++;
		return true;
	}

	/** Takes the last point out again: it did not belong to the trail. */
	void removeLast() {
		if (size > 0) {
			size--;
		}
	}

	int size() {
		return size;
	}

	double lastX() {
		return xs[size - 1];
	}

	double lastY() {
		return ys[size - 1];
	}

	double lastZ() {
		return zs[size - 1];
	}

	/** @return where the trail leads, or null before its third point */
	Place place() {
		if (size < 3) {
			return null;
		}
		// coarse over every step count, then fine around the best: the score changes smoothly with the step count, and a full fine sweep costs
		// too much for a tick
		double fewest = Math.max(FEWEST_STEPS, size - 1);
		double bestSteps = fewest;
		Place best = null;
		for (double steps = fewest; steps <= MOST_STEPS; steps += COARSE_STEP) {
			Place place = fit(steps);
			if (best == null || place.score() < best.score()) {
				best = place;
				bestSteps = steps;
			}
		}
		for (double steps = Math.max(fewest, bestSteps - COARSE_STEP); steps <= Math.min(MOST_STEPS, bestSteps + COARSE_STEP); steps += STEP) {
			Place place = fit(steps);
			if (place.score() < best.score()) {
				best = place;
			}
		}
		return best;
	}

	/** @return with two points, the nearest and the farthest place the curve allows; null with fewer, or when none fits */
	Stretch stretch() {
		if (size < 2) {
			return null;
		}
		Place near = null;
		Place far = null;
		Place before = null;
		Place now = fit(FEWEST_STEPS);
		for (double steps = FEWEST_STEPS + STEP; steps <= MOST_STEPS + STEP / 2; steps += STEP) {
			Place next = fit(steps);
			// a local least score that is low enough is a place the burrow can be
			boolean least = (before == null || now.score() <= before.score()) && now.score() <= next.score();
			if (least && now.score() < POSSIBLE_SCORE) {
				double distance = distance(now);
				if (near == null || distance < distance(near)) {
					near = now;
				}
				if (far == null || distance > distance(far)) {
					far = now;
				}
			}
			before = now;
			now = next;
		}
		if (near == null) {
			return null;
		}
		return new Stretch(near, Math.sqrt(square(far.x() - near.x()) + square(far.z() - near.z())) < SAME_PLACE ? near : far);
	}

	/**
	 * @return the distinct places a trail of few points allows: each step count whose fit is a local best with a score below
	 *         {@link #POSSIBLE_SCORE} (with two points mostly a near and a far one, both fitting about equally well)
	 */
	List<Place> places() {
		List<Place> places = new ArrayList<>();
		if (size < 2) {
			return places;
		}
		Place before = null;
		Place now = fit(FEWEST_STEPS);
		for (double steps = FEWEST_STEPS + STEP; steps <= MOST_STEPS + STEP / 2; steps += STEP) {
			Place next = fit(steps);
			if ((before == null || now.score() <= before.score()) && now.score() <= next.score() && now.score() < POSSIBLE_SCORE) {
				places.add(now);
			}
			before = now;
			now = next;
		}
		return places;
	}

	/**
	 * A trail that stopped after three points: the burrow is so near that the trail has fewer steps than the usual search allows, and its last point
	 * lies on the burrow (one of the player's Alpha trails, within 0.005 of the block's middle). The step count is looked for between the points
	 * less one and the points.
	 *
	 * @return the place that fits best, or null unless the trail has exactly three points
	 */
	Place shortPlace() {
		if (size != SHORT_POINTS) {
			return null;
		}
		Place best = null;
		for (double steps = size - 1; steps <= size + STEP / 2; steps += STEP) {
			Place place = fit(steps);
			if (best == null || place.score() < best.score()) {
				best = place;
			}
		}
		return best;
	}

	/** @return the trail's points, the first one first (a copy) */
	List<double[]> points() {
		List<double[]> points = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			points.add(new double[] {xs[i], ys[i], zs[i]});
		}
		return points;
	}

	/** @return the eyes at the use */
	double[] eyes() {
		return new double[] {eyeX, eyeY, eyeZ};
	}

	/** @return the look at the use */
	double[] clickLook() {
		return new double[] {lookX, lookY, lookZ};
	}

	/** @return the trail's first point */
	double[] first() {
		return new double[] {xs[0], ys[0], zs[0]};
	}

	/**
	 * How well a burrow at a given block fits the points: the step count may differ a little from the one its distance predicts (the game rounds
	 * it), and the best of those counts.
	 *
	 * @return the score of a burrow block (lower fits better, as {@link Place#score()}), or {@link Double#MAX_VALUE} with fewer than two points
	 */
	double score(int[] block) {
		if (size < 2) {
			return Double.MAX_VALUE;
		}
		double bx = block[0] + 0.5;
		double by = block[1] + 1.0;
		double bz = block[2] + 0.5;
		double predicted = steps(Math.sqrt(square(bx - xs[0]) + square(by - ys[0]) + square(bz - zs[0])));
		double fewest = Math.max(Math.max(FEWEST_STEPS, size - 1), predicted - FREE_STEPS);
		double most = Math.min(MOST_STEPS, predicted + FREE_STEPS);
		double best = Double.MAX_VALUE;
		double[] look = look();
		for (double steps = fewest; steps <= most; steps += FREE_STEP) {
			double score = residual(steps, look, bx, by, bz) / (POINT_ERROR * POINT_ERROR) + square((predicted - steps) / STEPS_ERROR);
			best = Math.min(best, score);
		}
		return best;
	}

	/** @return the squared distances of the points from the curve to a given burrow top, for a step count */
	private double residual(double steps, double[] look, double bx, double by, double bz) {
		double p1x = xs[0] + CONTROL_AHEAD * look[0];
		double p1y = ys[0] + CONTROL_AHEAD * look[1] + CONTROL_UP;
		double p1z = zs[0] + CONTROL_AHEAD * look[2];
		double residual = 0;
		for (int i = 0; i < size; i++) {
			double t = i / steps;
			double u = 1 - t;
			double w0 = u * u * u;
			double w1 = 3 * u * u * t;
			double w2 = 3 * u * t * t;
			double c = w2 + t * t * t;
			residual += square(xs[i] - w0 * xs[0] - w1 * p1x - c * bx);
			residual += square(ys[i] - w0 * ys[0] - w1 * p1y - w2 * CONTROL_UP - c * by);
			residual += square(zs[i] - w0 * zs[0] - w1 * p1z - c * bz);
		}
		return residual;
	}

	private double distance(Place place) {
		return Math.sqrt(square(place.x() - xs[0]) + square(place.y() - ys[0]) + square(place.z() - zs[0]));
	}

	/** @return the burrow that fits the points best for this step count, with its score */
	private Place fit(double steps) {
		double[] look = look();
		double p0x = xs[0];
		double p0y = ys[0];
		double p0z = zs[0];
		double p1x = p0x + CONTROL_AHEAD * look[0];
		double p1y = p0y + CONTROL_AHEAD * look[1] + CONTROL_UP;
		double p1z = p0z + CONTROL_AHEAD * look[2];
		// each point i at t = i / steps: point = a + c · burrow, where a holds the known parts of the curve
		double sumCC = 0;
		double sumX = 0;
		double sumY = 0;
		double sumZ = 0;
		for (int i = 0; i < size; i++) {
			double t = i / steps;
			double u = 1 - t;
			double w0 = u * u * u;
			double w1 = 3 * u * u * t;
			double w2 = 3 * u * t * t;
			double c = w2 + t * t * t;
			sumCC += c * c;
			sumX += c * (xs[i] - w0 * p0x - w1 * p1x);
			sumY += c * (ys[i] - w0 * p0y - w1 * p1y - w2 * CONTROL_UP);
			sumZ += c * (zs[i] - w0 * p0z - w1 * p1z);
		}
		if (sumCC <= 0) {
			return new Place(p0x, p0y, p0z, Double.MAX_VALUE, size);
		}
		double bx = sumX / sumCC;
		double by = sumY / sumCC;
		double bz = sumZ / sumCC;
		double residual = 0;
		for (int i = 0; i < size; i++) {
			double t = i / steps;
			double u = 1 - t;
			double w0 = u * u * u;
			double w1 = 3 * u * u * t;
			double w2 = 3 * u * t * t;
			double c = w2 + t * t * t;
			residual += square(xs[i] - w0 * p0x - w1 * p1x - c * bx);
			residual += square(ys[i] - w0 * p0y - w1 * p1y - w2 * CONTROL_UP - c * by);
			residual += square(zs[i] - w0 * p0z - w1 * p1z - c * bz);
		}
		double distance = Math.sqrt(square(bx - p0x) + square(by - p0y) + square(bz - p0z));
		double predicted = STEPS_PER_BLOCK * distance + STEPS_OFFSET;
		double score = residual / (POINT_ERROR * POINT_ERROR) + square((predicted - steps) / STEPS_ERROR);
		return new Place(bx, by, bz, score, size);
	}

	/** @return the look the trail starts along: from the eyes to the first point when that lies where it should, else the look at the click */
	private double[] look() {
		double dx = xs[0] - eyeX;
		double dy = ys[0] - eyeY;
		double dz = zs[0] - eyeZ;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (Math.abs(length - FIRST_AHEAD) <= FIRST_MARGIN) {
			return new double[] {dx / length, dy / length, dz / length};
		}
		return new double[] {lookX, lookY, lookZ};
	}

	/** @return the trail's point at a parameter t, for a burrow's top middle and a look (for the tests: the trail the game would draw) */
	static double[] curve(double[] first, double[] look, double[] burrowTop, double t) {
		double u = 1 - t;
		double w0 = u * u * u;
		double w1 = 3 * u * u * t;
		double w2 = 3 * u * t * t;
		double w3 = t * t * t;
		double[] point = new double[3];
		for (int axis = 0; axis < 3; axis++) {
			double p1 = first[axis] + CONTROL_AHEAD * look[axis] + (axis == 1 ? CONTROL_UP : 0);
			double p2 = burrowTop[axis] + (axis == 1 ? CONTROL_UP : 0);
			point[axis] = w0 * first[axis] + w1 * p1 + w2 * p2 + w3 * burrowTop[axis];
		}
		return point;
	}

	/** @return how many steps the game takes for a trail to a burrow this far from its first point */
	static double steps(double distance) {
		return STEPS_PER_BLOCK * distance + STEPS_OFFSET;
	}

	private static double square(double value) {
		return value * value;
	}
}
