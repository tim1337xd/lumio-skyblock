package dev.tim1337.lumio.skyblock.diana;

/**
 * The arrow of dust the game draws after a burrow is dug, pointing toward the next one (2026-11-28): a straight shaft of evenly spaced points with a
 * head of extra points at its tip. Its points' spread is a color code that says how far the next burrow is. Read here as a ray from the dug burrow
 * with the distance range of its color; values as the open-source Diana mods read them (game mechanics), to be confirmed in recordings. Plain
 * logic, tested without the game.
 */
final class ArrowShape {
	/** A point of the arrow, with its spread as sent (the color code). */
	record Point(double x, double y, double z, float codeX, float codeY, float codeZ) {
	}

	/** The arrow's ray: where it starts, its direction (unit length) and how far along it the next burrow lies. */
	record Ray(double x, double y, double z, double dx, double dy, double dz, double nearest, double farthest) {
		/** @return the point this far along the ray */
		double[] at(double distance) {
			return new double[] {x + dx * distance, y + dy * distance, z + dz * distance};
		}
	}

	/** How far the next burrow is, by the arrow's color code. */
	enum Range {
		NEAR(0, 128, 0, 0, 117), MIDDLE(255, 255, 0, 112, 282), FAR(255, 0, 0, 281, 600);

		final float codeX;
		final float codeY;
		final float codeZ;
		final double nearest;
		final double farthest;

		Range(float codeX, float codeY, float codeZ, double nearest, double farthest) {
			this.codeX = codeX;
			this.codeY = codeY;
			this.codeZ = codeZ;
			this.nearest = nearest;
			this.farthest = farthest;
		}

		/** @return the range of a color code, or null for another one */
		static Range of(float x, float y, float z) {
			for (Range range : values()) {
				if (Math.round(x) == range.codeX && Math.round(y) == range.codeY && Math.round(z) == range.codeZ) {
					return range;
				}
			}
			return null;
		}
	}

	private ArrowShape() {
	}

	/**
	 * @return how well a block fits the ray: its middle's distance from the ray, weighed by how far along the ray it lies (a block far away may lie
	 *         further off); lower is better
	 */
	static double score(Ray ray, int[] block) {
		double px = block[0] + 0.5 - ray.x();
		double py = block[1] + 0.5 - ray.y();
		double pz = block[2] + 0.5 - ray.z();
		double along = px * ray.dx() + py * ray.dy() + pz * ray.dz();
		if (along <= 0) {
			return Double.MAX_VALUE;
		}
		double off = Math.sqrt(Math.max(0, px * px + py * py + pz * pz - along * along));
		return off / along;
	}
}
