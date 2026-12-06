package dev.tim1337.lumio.skyblock.fishing;

/**
 * Where a Hotspot Radar's flame trail leads, by the method the open-source radar solvers share (2026-11-28, values and idea taken over under the
 * game-mechanics rule, our own code): each axis of the trail is a cubic in the flame's number, fitted by least squares; the start of that curve
 * gives the direction the server launched the trail in, and from its pitch how far along the curve the hotspot lies.
 * <p>
 * With {@code v} the curve's velocity at the first flame and {@code φ} its pitch (down positive), the launch pitch is
 * {@code p = φ + asin(0.75 · cos φ)}, and the hotspot lies on the curve at {@code t = 3 · √(25 − 24 · sin p) / |v|} flames. Pure math, no
 * game classes.
 */
final class RadarCurve {
	/** Fewer flames fix no cubic. */
	static final int LEAST_POINTS = 4;
	/** The launch direction's downward offset the trail's start leans by: the pitch of the trail's start is that of (cos p, sin p − LIFT). */
	private static final double LIFT = 0.75;
	/** The constants of the length of the trail's way: {@code 25 − 24·sin p} under the root, three times that over the start speed. */
	private static final double WAY_BASE = 25.0;
	private static final double WAY_PITCH = 24.0;
	private static final double WAY_SCALE = 3.0;

	private RadarCurve() {
	}

	/**
	 * @param xs the flames' x in order, as many as {@code count}
	 * @param count how many flames there are
	 * @return the place the trail leads to (x, y, z), or null with fewer than {@link #LEAST_POINTS} flames or a trail that fits no curve
	 */
	static double[] target(double[] xs, double[] ys, double[] zs, int count) {
		if (count < LEAST_POINTS) {
			return null;
		}
		double[] cx = cubic(xs, count);
		double[] cy = cubic(ys, count);
		double[] cz = cubic(zs, count);
		if (cx == null || cy == null || cz == null) {
			return null;
		}
		// the velocity at the first flame is the linear coefficient of each axis
		double vx = cx[1];
		double vy = cy[1];
		double vz = cz[1];
		double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
		if (speed < 1e-9) {
			return null;
		}
		double phi = -Math.atan2(vy, Math.hypot(vx, vz));
		double launch = phi + Math.asin(Math.clamp(LIFT * Math.cos(phi), -1.0, 1.0));
		double way = Math.sqrt(Math.max(0.0, WAY_BASE - WAY_PITCH * Math.sin(launch)));
		double t = WAY_SCALE * way / speed;
		return new double[] {at(cx, t), at(cy, t), at(cz, t)};
	}

	private static double at(double[] c, double t) {
		return c[0] + t * (c[1] + t * (c[2] + t * c[3]));
	}

	/** @return the least-squares cubic a + b·t + c·t² + d·t³ through the values at t = 0, 1, 2, ..., as {a, b, c, d}; null when singular */
	private static double[] cubic(double[] values, int count) {
		double[][] m = new double[4][5];
		for (int i = 0; i < count; i++) {
			double[] powers = {1.0, i, (double) i * i, (double) i * i * i};
			for (int r = 0; r < 4; r++) {
				for (int c = 0; c < 4; c++) {
					m[r][c] += powers[r] * powers[c];
				}
				m[r][4] += powers[r] * values[i];
			}
		}
		for (int col = 0; col < 4; col++) {
			int pivot = col;
			for (int r = col + 1; r < 4; r++) {
				if (Math.abs(m[r][col]) > Math.abs(m[pivot][col])) {
					pivot = r;
				}
			}
			if (Math.abs(m[pivot][col]) < 1e-12) {
				return null;
			}
			double[] swap = m[col];
			m[col] = m[pivot];
			m[pivot] = swap;
			for (int r = 0; r < 4; r++) {
				if (r != col) {
					double factor = m[r][col] / m[col][col];
					for (int c = col; c < 5; c++) {
						m[r][c] -= factor * m[col][c];
					}
				}
			}
		}
		return new double[] {m[0][4] / m[0][0], m[1][4] / m[1][1], m[2][4] / m[2][2], m[3][4] / m[3][3]};
	}
}
