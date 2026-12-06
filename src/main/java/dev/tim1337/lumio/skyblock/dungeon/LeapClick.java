package dev.tim1337.lumio.skyblock.dungeon;

import net.minecraft.world.inventory.ContainerInput;

/**
 * What one click (or key press) of the player on the leap overlay does: at most one click on that player's head in the game's menu, at once, the
 * same click the player would make on the head (the left button, a normal click; Odin and NoammAddons send the same). Nothing is held back to be
 * sent later, nothing is sent without the player's click.
 */
public final class LeapClick {
	/** The button of the click sent: the left one. */
	public static final int BUTTON = 0;
	/** The kind of click sent: a normal click, as on any slot. */
	public static final ContainerInput INPUT = ContainerInput.PICKUP;

	/** What became of a click on a card. */
	public enum Outcome {
		/** One click went to the head. */
		SENT("sent"),
		/** The quadrant has no teammate. */
		EMPTY("empty"),
		/** The teammate is dead; the game would not leap. */
		DEAD("dead"),
		/** The game's menu has not sent its heads yet; nothing to click. */
		NO_HEAD_YET("no head yet"),
		/** The menu's heads are there, but none of this teammate (offline). */
		NOT_IN_MENU("not in the menu"),
		/** A click was sent a moment ago and the overlay stepped aside; the game is leaping. */
		LEAPING("leaping");

		private final String label;

		Outcome(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	private LeapClick() {
	}

	/**
	 * @param player     the teammate of the quadrant clicked, or null
	 * @param headSlot   the slot of their head in the menu, or -1
	 * @param menuFilled whether the menu's heads have arrived (any player head in it)
	 * @param leaping    whether a click was just sent and the overlay stepped aside
	 * @return what the click does; only {@link Outcome#SENT} sends anything, and then exactly one click
	 */
	public static Outcome decide(DungeonPlayer player, int headSlot, boolean menuFilled, boolean leaping) {
		if (leaping) {
			return Outcome.LEAPING;
		}
		if (player == null) {
			return Outcome.EMPTY;
		}
		if (player.dead()) {
			return Outcome.DEAD;
		}
		if (headSlot < 0) {
			return menuFilled ? Outcome.NOT_IN_MENU : Outcome.NO_HEAD_YET;
		}
		return Outcome.SENT;
	}
}
