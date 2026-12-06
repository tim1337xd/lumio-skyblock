package dev.tim1337.lumio.skyblock.dungeon.f7;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The player's terminal clicks that went out and that the menu has not shown yet: "on their way". The solver counts them as done, the way the
 * legit Odin's client prediction does, so a cell whose clicks on their way already cover what it needs takes no second click, and in the order
 * terminal the number after them is the next one. A click stays on its way until its slot's contents change, and for {@link #TIMEOUT_MILLIS} at
 * most (Odin's "Resolve timeout"); after that the menu counts as it is. Nothing is ever sent from here, and nothing is kept to be sent later.
 * Plain logic: the time is given by the caller, so it is tested with a clock of its own.
 */
public final class ClicksOnTheWay {
	/** How long a click counts as on its way at most, in milliseconds. */
	public static final long TIMEOUT_MILLIS = 600;

	/** One click on its way: its slot, what the slot showed when it went (null: empty), and when it went. */
	private record Click(int slot, Terminals.Cell shown, long sentMillis) {
	}

	private final List<Click> clicks = new ArrayList<>();

	/** Forgets every click, for a new menu. */
	public void clear() {
		clicks.clear();
	}

	/** A click on a slot went out now; {@code shown} is what the slot showed (null for an empty slot). */
	public void sent(int slot, Terminals.Cell shown, long nowMillis) {
		clicks.add(new Click(slot, shown, nowMillis));
	}

	/** @return how many clicks on a slot are on their way */
	public int at(int slot) {
		int count = 0;
		for (Click click : clicks) {
			if (click.slot == slot) {
				count++;
			}
		}
		return count;
	}

	public boolean isEmpty() {
		return clicks.isEmpty();
	}

	/**
	 * Drops the clicks that went out longer ago than {@link #TIMEOUT_MILLIS}: the menu never showed them, so they no longer count.
	 *
	 * @return whether any was dropped
	 */
	public boolean expire(long nowMillis) {
		// asked every frame: no allocation, and nothing to do while no click is on its way
		boolean any = false;
		for (int i = clicks.size() - 1; i >= 0; i--) {
			if (nowMillis - clicks.get(i).sentMillis >= TIMEOUT_MILLIS) {
				clicks.remove(i);
				any = true;
			}
		}
		return any;
	}

	/**
	 * The menu changed: for each slot whose contents are no longer what they were when its oldest click on its way went out, that click has
	 * arrived. One click per slot and change, so two clicks on the same pane of the color terminal arrive one by one.
	 *
	 * @param cells the menu's cells now; a slot without a cell is empty
	 * @return whether any click arrived
	 */
	public boolean arrived(List<Terminals.Cell> cells) {
		boolean any = false;
		for (int i = 0; i < clicks.size(); i++) {
			Click oldest = clicks.get(i);
			if (firstOf(oldest.slot) != i) {
				continue;
			}
			Terminals.Cell now = cellAt(cells, oldest.slot);
			if (!Objects.equals(now, oldest.shown)) {
				clicks.remove(i);
				// the slot's next clicks on their way went out when it showed the same as this one did; from now on they wait for a change from this
				for (int j = i; j < clicks.size(); j++) {
					Click later = clicks.get(j);
					if (later.slot == oldest.slot) {
						clicks.set(j, new Click(later.slot, now, later.sentMillis));
					}
				}
				i--;
				any = true;
			}
		}
		return any;
	}

	private int firstOf(int slot) {
		for (int i = 0; i < clicks.size(); i++) {
			if (clicks.get(i).slot == slot) {
				return i;
			}
		}
		return -1;
	}

	/** @return the cell of a slot, or null when it is empty */
	public static Terminals.Cell cellAt(List<Terminals.Cell> cells, int slot) {
		for (Terminals.Cell cell : cells) {
			if (cell.slot() == slot) {
				return cell;
			}
		}
		return null;
	}

	/**
	 * @return the solution with the clicks on their way counted as done: each slot needs that many clicks fewer (the color terminal keeps the
	 * direction), and a slot they cover is gone, so the order terminal's next number is the one after them
	 */
	public Terminals.Solution apply(Terminals.Solution solution) {
		if (clicks.isEmpty()) {
			return solution;
		}
		List<Integer> order = new ArrayList<>();
		List<Integer> needed = new ArrayList<>();
		for (int i = 0; i < solution.order().size(); i++) {
			int slot = solution.order().get(i);
			int clicksThere = solution.clicks().get(i);
			int left = Math.abs(clicksThere) - at(slot);
			if (left > 0) {
				order.add(slot);
				needed.add(clicksThere < 0 ? -left : left);
			}
		}
		return new Terminals.Solution(order, needed);
	}

	/**
	 * @param predicted the solution with the clicks on their way counted ({@link #apply})
	 * @return whether a slot has a click on its way and needs no more: a second press on it is not sent
	 */
	public boolean covers(int slot, Terminals.Solution predicted) {
		return predicted.clicksAt(slot) == 0 && at(slot) > 0;
	}
}
