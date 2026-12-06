package dev.tim1337.lumio.skyblock.diana;

import java.util.HashMap;
import java.util.Map;

/**
 * Which markers are dimmed because a dying mob leaves nothing of their block to hit ("Show what you can hit", {@link DianaOpenParts}): only after
 * a few ticks in a row with nothing open, and normal again in the tick a part opens or the mob is gone, so a player moving at the edge sees no
 * flicker. Plain logic, tested without the game.
 */
final class CoveredMarkers {
	/** Nothing must be open this long before the marker dims, in ticks; the mob lies there for 20. */
	static final int DIM_AFTER_TICKS = 3;

	/** How many ticks in a row nothing of a marker's block was open, up to {@link #DIM_AFTER_TICKS}; only those covered now are kept. */
	private final Map<String, Integer> ticks = new HashMap<>();

	/** Every tick for a marker. @param covered whether a dying mob leaves nothing to hit now @return whether the marker's dimming changed */
	boolean step(String key, boolean covered) {
		if (!covered) {
			Integer before = ticks.remove(key);
			return before != null && before >= DIM_AFTER_TICKS;
		}
		int before = ticks.getOrDefault(key, 0);
		if (before >= DIM_AFTER_TICKS) {
			return false;
		}
		ticks.put(key, before + 1);
		return before + 1 == DIM_AFTER_TICKS;
	}

	boolean dimmed(String key) {
		return ticks.getOrDefault(key, 0) >= DIM_AFTER_TICKS;
	}

	/** @return whether no marker is covered, so nothing is to be done while no dying mob is there */
	boolean isEmpty() {
		return ticks.isEmpty();
	}

	void forget(String key) {
		ticks.remove(key);
	}

	void clear() {
		ticks.clear();
	}
}
