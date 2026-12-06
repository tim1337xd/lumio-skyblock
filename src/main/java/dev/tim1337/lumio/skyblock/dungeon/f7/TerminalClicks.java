package dev.tim1337.lumio.skyblock.dungeon.f7;

import dev.tim1337.lumio.api.experimental.util.ScreenInput;

/**
 * The player's own click in a terminal: which cells take one, whether it is held back as the click that would finish the terminal too early, and
 * which click goes out for it. Always exactly one click, on the slot the player clicked, at once, or none; only its type is chosen here. With
 * "Middle click" on it is a middle click (pick block), which Hypixel's terminals take like a normal click while the item never lands on the
 * cursor. The color terminal keeps the player's left and right click, since they turn the pane in opposite directions. A press of the middle
 * button is always the middle click it is, as the game's menu sends it. Shift and other keys held change nothing: the type comes from the button
 * alone, so no shift-click (quick move) ever goes out from here. Plain logic, tested without the game.
 */
public final class TerminalClicks {
	/**
	 * How long after a terminal opens the click that would finish it is held back, in milliseconds: the legit Odin's "End Term Prot Time", part of
	 * first-click protection here.
	 */
	public static final long FINISH_GUARD_MILLIS = 350;

	/** The click sent to the server. */
	public enum Click {
		LEFT(0), RIGHT(1), MIDDLE(2);

		/** The button the click carries to the server. */
		final int button;

		Click(int button) {
			this.button = button;
		}
	}

	private TerminalClicks() {
	}

	/**
	 * @param button the player's mouse button, as {@link ScreenInput#LEFT}, {@link ScreenInput#RIGHT} or {@link ScreenInput#MIDDLE}
	 * @param middle whether the solver's "Middle click" is on
	 * @return the click to send for that press, or null for a button that is no click in a terminal (the mouse's side buttons)
	 */
	public static Click of(Terminals.Kind kind, int button, boolean middle) {
		if (button == ScreenInput.MIDDLE) {
			// the button the player used: the game's menu sends this press as a middle click too
			return Click.MIDDLE;
		}
		if (button != ScreenInput.LEFT && button != ScreenInput.RIGHT) {
			return null;
		}
		boolean right = button == ScreenInput.RIGHT;
		if (kind == Terminals.Kind.RUBIX) {
			// both directions are needed: a middle click would only turn one way
			return right ? Click.RIGHT : Click.LEFT;
		}
		if (middle) {
			return Click.MIDDLE;
		}
		return right ? Click.RIGHT : Click.LEFT;
	}

	/**
	 * Whether the game's own menu sends a click for a press there with an empty cursor or an item on it: the left and right button always (at the press or at
	 * the release); the middle button only as the copy of an item (pick block) while the player has infinite materials (Creative), else it sends nothing;
	 * the mouse's side buttons nothing (a hotbar key on one swaps, but never on a slot of a terminal's answer). Only a click that goes out is noted as on
	 * its way: a noted one would hold back the player's next click on that slot.
	 *
	 * @param button the player's mouse button, as {@link ScreenInput} gives it
	 */
	public static boolean gameSends(int button, boolean infiniteMaterials) {
		return button == ScreenInput.LEFT || button == ScreenInput.RIGHT || button == ScreenInput.MIDDLE && infiniteMaterials;
	}

	/**
	 * Whether a cell of Lumio's grid takes the player's click: a cell of the answer (in the order terminal only the next number), and in the
	 * melody one of its three buttons, whenever the player clicks (its timing is the player's). A cell whose clicks on their way already cover it
	 * is no longer part of the answer, so it takes no second click.
	 *
	 * @param predicted the solution with the clicks on their way counted ({@link ClicksOnTheWay#apply}); the melody's own solution
	 */
	public static boolean gridTakes(Terminals.Kind kind, Terminals.Solution predicted, int slot) {
		if (kind == Terminals.Kind.MELODY) {
			return Terminals.melodyButtonSlot(slot);
		}
		int place = predicted.place(slot);
		return kind == Terminals.Kind.NUMBERS ? place == 0 : place >= 0;
	}

	/**
	 * @param chest the slots of the terminal itself; the player's inventory below is not the melody's
	 * @return whether a click on the game's melody menu is held back as Odin does: only its three buttons take a click, never any other of its slots
	 */
	public static boolean melodyHolds(int slot, int chest) {
		return slot >= 0 && slot < chest && !Terminals.melodyButtonSlot(slot);
	}

	/**
	 * @param predicted the solution with the clicks on their way counted
	 * @return whether a click on a slot would finish the terminal: the last click its answer still needs, or in the melody a click on its last
	 * lane's button
	 */
	public static boolean finishes(Terminals.Kind kind, Terminals.Solution predicted, int slot) {
		if (kind == Terminals.Kind.MELODY) {
			return slot == Terminals.MELODY_LAST_BUTTON;
		}
		int left = 0;
		for (int i = 0; i < predicted.clicks().size(); i++) {
			left += Math.abs(predicted.clicks().get(i));
		}
		return left == 1 && predicted.clicksAt(slot) != 0;
	}

	/**
	 * The finishing click's guard: held back only while first-click protection is on and the terminal opened less than
	 * {@link #FINISH_GUARD_MILLIS} ago. A held-back click is simply not sent.
	 *
	 * @param protection whether first-click protection is on (any setting but Off)
	 */
	public static boolean heldAtFinish(boolean protection, Terminals.Kind kind, Terminals.Solution predicted, int slot, long openedMillis,
		long nowMillis) {
		return protection && nowMillis - openedMillis < FINISH_GUARD_MILLIS && finishes(kind, predicted, slot);
	}
}
