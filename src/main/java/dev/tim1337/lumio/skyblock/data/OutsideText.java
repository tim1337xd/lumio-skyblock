package dev.tim1337.lumio.skyblock.data;

/**
 * How much of a text from the server the readers take. The game's own texts stay far below these (measured 2026-12-05 in the recordings and
 * game logs of 2026-11-26 to 2026-12-05: a mob's name at most 37 characters, a sidebar line 57, a chat message 562 with its color codes, of
 * 28,849); a longer one can only come from a server that wants the readers' patterns to take long, so it is cut or left unread.
 */
public final class OutsideText {
	/** A name: of a mob or an armor stand, an item, a menu, an item id. */
	public static final int MOST_NAME = 256;
	/** A line: of the lore, the tab list, the scoreboard, the action bar, a title. */
	public static final int MOST_LINE = 512;
	/** A chat message, as the chat readers take it. */
	public static final int MOST_CHAT = 1_024;

	private OutsideText() {
	}

	/** @return the text, or its start when it is longer than the most a reader takes; null stays null */
	public static String cut(String text, int most) {
		return text == null || text.length() <= most ? text : text.substring(0, most);
	}
}
