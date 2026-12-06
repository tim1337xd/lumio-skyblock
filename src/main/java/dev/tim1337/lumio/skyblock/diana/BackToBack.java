package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.data.Rarity;

/**
 * The words of a back-to-back streak (2026-12-01): a rare mob or drop that came again in a row ({@link DianaCounts}). Two are "b2b", three
 * "b2b2b", from four on "b2b ×4". The word stands in the title's second line in gold, never beside the
 * name, and one local chat line says it in the thing's color. Plain logic, unit tested.
 */
final class BackToBack {
	/** The least streak that is one: two in a row. */
	static final long LEAST = 2;
	/** Up to this many the letters may be repeated ("b2b2b"); from the next one on the count is written. */
	private static final long MOST_LETTERS = 3;
	/** The word's color in a title: the game's gold. */
	static final int GOLD_RGB = Rarity.LEGENDARY.gameRgb();
	/** What a loot share's word starts with. */
	static final String LOOT_SHARE = "LS";

	private BackToBack() {
	}

	/** @return the streak's word: "b2b", "b2b2b", "b2b ×4" from four on; empty below two */
	static String word(long inRow) {
		if (inRow < LEAST) {
			return "";
		}
		return inRow > MOST_LETTERS ? "b2b ×" + inRow : "b2b" + "2b".repeat((int) (inRow - LEAST));
	}

	/** @return the word in a title's second line: "b2b", a loot share's "LS b2b"; empty below two */
	static String titleWord(long inRow, boolean lootShare) {
		return inRow < LEAST ? "" : (lootShare ? LOOT_SHARE + " " : "") + word(inRow);
	}

	/**
	 * @return the local chat line: "b2b Chimera! (2 in a row)", "b2b2b Minos Inquisitor! (3 in a row)", "b2b ×4 Chimera!" (the count is in the
	 *         word already), a loot share's "b2b Chimera LS! (2 in a row)"; empty below two
	 */
	static String chatLine(String name, long inRow, boolean lootShare) {
		if (inRow < LEAST) {
			return "";
		}
		String word = word(inRow);
		String line = word + " " + name + (lootShare ? " " + LOOT_SHARE : "") + "!";
		return word.indexOf('×') >= 0 ? line : line + " (" + inRow + " in a row)";
	}

	/**
	 * @return the one party message of a streak step ("Tell the party"): the chat line in plain letters, "b2b x4" for the "×" the server may not
	 *         take; empty below two
	 */
	static String partyLine(String name, long inRow) {
		return chatLine(name, inRow, false).replace('×', 'x');
	}

}
