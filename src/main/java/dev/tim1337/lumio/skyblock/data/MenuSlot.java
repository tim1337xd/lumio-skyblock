package dev.tim1337.lumio.skyblock.data;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * The 9th hotbar slot, where SkyBlock shows its menu item, and in its place what is in use: the bait while fishing, the quiver's arrow while a bow
 * is held. It is a display, never an item the player gained, lost or holds there (2026-11-28: Whale Bait counted as fishing profit each time it
 * showed there). The inventory readers of the profit trackers and of the holdings leave it out.
 */
public final class MenuSlot {
	/** Its index in the inventory's slots (0 to 35, the hotbar first). */
	public static final int SLOT = 8;

	private MenuSlot() {
	}

	/** @return whether an inventory slot holds the player's own items: every one but the menu slot */
	public static boolean counts(int slot) {
		return slot != SLOT;
	}

	/**
	 * @param key the key an item is counted by, or null for one not counted
	 * @return how many of each key the inventory's slots hold, the menu slot left out
	 */
	static <T> Map<String, Long> tally(List<T> slots, Function<T, String> key, ToIntFunction<T> amount) {
		Map<String, Long> counts = new HashMap<>();
		for (int slot = 0; slot < slots.size(); slot++) {
			if (!counts(slot)) {
				continue;
			}
			T item = slots.get(slot);
			String id = key.apply(item);
			if (id != null) {
				counts.merge(id, (long) amount.applyAsInt(item), Long::sum);
			}
		}
		return counts;
	}
}
