package dev.tim1337.lumio.skyblock.diana;

import java.util.Collection;

/**
 * Which shared rare mob's marker the player clicked, to take it away by hand (2026-12-04). A marker stands on a block: a click on that very block is one on it.
 * Where there is no block to hit (it floats in the air or at a mob), a click counts while the player looks at the marker itself: his line of sight enters its
 * block within his reach, and no other block comes first. A click beside it, over it or on something in front of it is none. Plain logic, tested without the
 * game.
 */
final class MarkerClick {
	/** What the client knows of the click. */
	interface View {
		/** @return whether the crosshair is on this block, within reach */
		boolean onBlock(int x, int y, int z);

		/** @return whether there is nothing to hit at this place: air, water */
		boolean empty(int x, int y, int z);
	}

	/** Never reached by the line of sight. */
	private static final double MISSED = Double.POSITIVE_INFINITY;

	private MarkerClick() {
	}

	/**
	 * @param markers the known mobs, the oldest first
	 * @param eye     where the player looks from
	 * @param look    where he looks, of length 1
	 * @param free    how far he sees along it: his reach, or up to the first block
	 * @return the one marker that was clicked, the newest where two stand at the same place, or null
	 */
	static SharedRareMobs.Marker of(Collection<SharedRareMobs.Marker> markers, View view, double[] eye, double[] look, double free) {
		SharedRareMobs.Marker hit = null;
		SharedRareMobs.Marker seen = null;
		double nearest = MISSED;
		for (SharedRareMobs.Marker marker : markers) {
			if (!marker.shown) {
				continue;
			}
			if (view.onBlock(marker.x, marker.blockY(), marker.z)) {
				hit = marker;
			} else if (view.empty(marker.x, marker.blockY(), marker.z)) {
				double away = enters(marker, eye, look);
				if (away <= free && away <= nearest) {
					nearest = away;
					seen = marker;
				}
			}
		}
		return hit != null ? hit : seen;
	}

	/** @return how far along the line of sight it enters the marker's block; never where it misses it, or where the player's eyes are in it */
	private static double enters(SharedRareMobs.Marker marker, double[] eye, double[] look) {
		double[] from = {marker.x, marker.blockY(), marker.z};
		double in = Double.NEGATIVE_INFINITY;
		double out = Double.POSITIVE_INFINITY;
		for (int axis = 0; axis < from.length; axis++) {
			double low = from[axis] - eye[axis];
			double high = low + 1;
			if (look[axis] == 0) {
				if (low > 0 || high < 0) {
					return MISSED;
				}
				continue;
			}
			double first = low / look[axis];
			double second = high / look[axis];
			in = Math.max(in, Math.min(first, second));
			out = Math.min(out, Math.max(first, second));
		}
		return in < 0 || in > out ? MISSED : in;
	}
}
