package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The warp hint that shows, from the one that pays in each tick ({@link WarpHint#choose}), without flicker (2026-12-04). It only ever leaves a hint out: one
 * that no longer pays, or whose target is no longer the current one, goes in the same tick. A hint that went less than {@link #AGAIN_MILLIS} ago comes back
 * for the same target only once it has paid that long on end, so it does not blink while the player walks along a slider's limit or between two targets
 * about as near. The first hint for a target comes at once. Plain logic, unit tested.
 */
final class SteadyWarpHint {
	/** A hint that went comes back for the same target when it has paid, or has been gone, this long. */
	static final long AGAIN_MILLIS = 1_000L;

	/** A target whose hint went: until when it had none that pays, and since when it pays again (-1 while it does not). */
	private static final class Left {
		private final double[] spot;
		private long goneAt;
		private long paysSince = -1;

		private Left(double[] spot, long goneAt) {
			this.spot = spot;
			this.goneAt = goneAt;
		}
	}

	private final List<Left> left = new ArrayList<>();
	/** The target of the hint that shows ({x, z, ...}), or null with none, and its warp. */
	private double[] standing;
	private String warp;

	/**
	 * @param pays   the hint that pays now, or null
	 * @param spots  the targets its index is for, each {x, z, ...}
	 * @param coming whether the chain's next guess is still coming ({@link WarpHint#shows})
	 * @return the hint to show, which the warp key goes by too: {@code pays} or null
	 */
	WarpHint.Hint tick(WarpHint.Hint pays, List<double[]> spots, boolean coming, long now) {
		double[] spot = pays == null ? null : spots.get(pays.guess());
		if (!WarpHint.shows(spot, standing, coming)) {
			spot = null;
		}
		boolean shows = spot != null;
		Left again = forget(spot, now);
		// the same warp for the next target stays as it stands
		if (again != null && !(standing != null && pays.warp().command().equals(warp))) {
			if (again.paysSince < 0 || now < again.paysSince) {
				again.paysSince = now;
			}
			shows = now - again.paysSince >= AGAIN_MILLIS;
		}
		if (shows && again != null) {
			left.remove(again);
		}
		if (standing != null && !(shows && WarpHint.sameBurrow(standing, spot))) {
			left.add(new Left(standing, now));
		}
		standing = shows ? spot : null;
		warp = shows ? pays.warp().command() : null;
		return shows ? pays : null;
	}

	/** Drops the targets whose hint has been gone long enough; one that had begun to pay again and does not now is gone anew. @return the one at a spot */
	private Left forget(double[] spot, long now) {
		Left at = null;
		for (Iterator<Left> it = left.iterator(); it.hasNext();) {
			Left one = it.next();
			boolean pays = spot != null && WarpHint.sameBurrow(one.spot, spot);
			if (!pays && one.paysSince >= 0) {
				one.paysSince = -1;
				one.goneAt = now;
			}
			if (one.paysSince < 0 && (now < one.goneAt || now - one.goneAt >= AGAIN_MILLIS)) {
				it.remove();
			} else if (pays) {
				at = one;
			}
		}
		return at;
	}

	/** No hint any more (the feature off, the ritual or the Hub left). */
	void clear() {
		left.clear();
		standing = null;
		warp = null;
	}
}
