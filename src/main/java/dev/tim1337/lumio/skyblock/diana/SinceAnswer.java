package dev.tim1337.lumio.skyblock.diana;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What "!since" can be asked for, each answered in one short line: "Inqs since loot share Chimera: 157". The words are those players know from SBO, and
 * "sphinx"; a loot share's number is from its own counter ({@link LootShareRule}), never the own kills. Everybody's answer covers the same range, whatever a
 * panel shows ({@link #RANGE}). Without one of these words nothing is answered. Plain logic, tested without the game.
 */
enum SinceAnswer {
	INQUISITOR("Mobs since Inquisitor", DianaCounts.Since.MOBS_SINCE_INQUISITOR, false, "inq", "inqs", "inquis", "inquisitor", "inquisitors"),
	SPHINX("Mobs since Sphinx", DianaCounts.Since.MOBS_SINCE_SPHINX, false, "sphinx"),
	MANTICORE("Mobs since Manticore", DianaCounts.Since.MOBS_SINCE_MANTICORE, false, "manti"),
	KING("Mobs since King", DianaCounts.Since.MOBS_SINCE_KING, false, "king", "kings"),
	CHIMERA("Inqs since Chimera", DianaCounts.Since.INQUISITORS_SINCE_CHIMERA, false, "chim", "chims", "chimera", "chimeras", "book", "books"),
	LS_CHIMERA("Inqs since loot share Chimera", DianaCounts.Since.INQUISITORS_SINCE_CHIMERA, true, "lschim", "chimls", "lschimera", "chimerals", "lsbook", "bookls",
		"lootsharechim"),
	STICK("Minotaurs since Stick", DianaCounts.Since.MINOTAURS_SINCE_STICK, false, "stick", "sticks"),
	RELIC("Champs since Relic", DianaCounts.Since.CHAMPIONS_SINCE_RELIC, false, "relic", "relics"),
	CORE("Mantis since Core", DianaCounts.Since.MANTICORES_SINCE_CORE, false, "core", "cores"),
	LS_CORE("Mantis since loot share Core", DianaCounts.Since.MANTICORES_SINCE_CORE, true, "lscore", "corels"),
	WOOL("Kings since Wool", DianaCounts.Since.KINGS_SINCE_WOOL, false, "wool", "wools"),
	LS_WOOL("Kings since loot share Wool", DianaCounts.Since.KINGS_SINCE_WOOL, true, "lswool", "woolls"),
	LOOTING("Sphinxes since Looting VII", DianaCounts.Since.SPHINXES_SINCE_LOOTING, false, "looting", "looting7", "loot7"),
	LS_LOOTING("Sphinxes since loot share Looting VII", DianaCounts.Since.SPHINXES_SINCE_LOOTING, true, "lslooting", "lootingls", "looting7ls");

	/**
	 * What the answers count in: all time, as SBO's (2026-12-04). Its counters belong to the SkyBlock profile and run on from one event to the next until the
	 * thing comes, or the player starts them over.
	 */
	static final DianaStats.Scope RANGE = DianaStats.Scope.LIFETIME;
	private static final Map<String, SinceAnswer> BY_WORD = new HashMap<>();
	static {
		for (SinceAnswer answer : values()) {
			for (String word : answer.words) {
				BY_WORD.put(word, answer);
			}
		}
	}

	private final String line;
	private final DianaCounts.Since row;
	private final boolean lootShare;
	private final List<String> words;

	SinceAnswer(String line, DianaCounts.Since row, boolean lootShare, String... words) {
		this.line = line;
		this.row = row;
		this.lootShare = lootShare;
		this.words = List.of(words);
	}

	/** @return its first word, the one the settings name */
	String word() {
		return words.getFirst();
	}

	List<String> words() {
		return words;
	}

	/** @return the words the settings name, in one line: "inq, sphinx, manti ..." */
	static String list() {
		StringBuilder list = new StringBuilder();
		for (SinceAnswer answer : values()) {
			list.append(list.isEmpty() ? "" : ", ").append(answer.word());
		}
		return list.toString();
	}

	/** @param argument what was said after "!since"; its first word counts. @return the one asked for, or null for none or an unknown one */
	static SinceAnswer of(String argument) {
		String said = argument == null ? "" : argument.strip().toLowerCase(Locale.ROOT);
		int space = said.indexOf(' ');
		return BY_WORD.get(space < 0 ? said : said.substring(0, space));
	}

	/** @param counts the counts of {@link #RANGE}. @return "Inqs since Chimera: 1" */
	String answer(DianaCounts counts) {
		return line + ": " + DianaCommand.grouped(lootShare ? counts.sinceShare(row.drop) : counts.since(row));
	}
}
