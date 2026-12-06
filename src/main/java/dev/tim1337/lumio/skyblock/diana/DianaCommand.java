package dev.tim1337.lumio.skyblock.diana;

import java.util.Locale;

/**
 * The Diana answers of the party commands: a party member writes "!chim" and the player's game answers in one line of party chat with its own
 * numbers ("Chimeras: 3 (6.25 %) · 18 since"). Which words there are and what they answer is worked out here, tested without the game.
 */
public enum DianaCommand {
	BURROWS("burrows"), MOBS("mobs"), PROFIT("profit"), CHIM("chim"), INQ("inq"), STICK("stick"), RELIC("relic"), SINCE("since"), PLAYTIME("playtime");

	private static final DianaCommand[] ALL = values();
	private static final long MILLIS_PER_MINUTE = 60_000L;
	private static final long MINUTES_PER_HOUR = 60L;

	private final String word;

	DianaCommand(String word) {
		this.word = word;
	}

	/** @return the word after the prefix, "chim" */
	public String word() {
		return word;
	}

	/** @return the command of a word said after the prefix (lower case), or null */
	public static DianaCommand of(String word) {
		for (DianaCommand command : ALL) {
			if (command.word.equals(word)) {
				return command;
			}
		}
		return null;
	}

	public static DianaCommand[] all() {
		return ALL;
	}

	/** @return what "!since" can be asked for, in one line */
	public static String sinceWords() {
		return SinceAnswer.list();
	}

	/** The profit the answer to "!profit" tells: the tracker's total and per hour, as shown ("184M", "61.2M"), or null while none is known. */
	record Profit(String total, String perHour) {
	}

	/** @return the one line of the answer, without the party chat command; null when there is nothing to say */
	String answer(DianaCounts counts, Profit profit) {
		return switch (this) {
			case BURROWS -> "Burrows: " + grouped(counts.burrows) + perHour(counts.burrowsPerHour());
			case MOBS -> "Mobs: " + grouped(counts.mobs()) + " · " + counted(counts.count(DianaMob.MINOS_INQUISITOR), DianaMob.MINOS_INQUISITOR);
			case PROFIT -> profit == null ? null : "Profit: " + profit.total() + (profit.perHour().isEmpty() ? "" : " · " + profit.perHour() + " per hour");
			case CHIM -> rare("Chimeras", counts, DianaCounts.Since.INQUISITORS_SINCE_CHIMERA);
			case INQ -> rare("Inquisitors", counts, DianaCounts.Since.MOBS_SINCE_INQUISITOR);
			case STICK -> rare("Daedalus Sticks", counts, DianaCounts.Since.MINOTAURS_SINCE_STICK);
			case RELIC -> rare("Minos Relics", counts, DianaCounts.Since.CHAMPIONS_SINCE_RELIC);
			// only with what it is asked for (SinceAnswer)
			case SINCE -> null;
			case PLAYTIME -> "Diana playtime: " + hours(counts.activeMillis);
		};
	}

	/**
	 * @return a rare mob's or drop's line: how many, the rate its row of the Mobs or Loot panel shows (of all mobs, or of its mob's kills; without it while
	 *         there is none yet), and the chances at it since the last one: "Inquisitors: 48 (2.34 %) · 70 since"
	 */
	private static String rare(String name, DianaCounts counts, DianaCounts.Since row) {
		long count = row.drop != null ? counts.count(row.drop) : counts.count(row.mob);
		long chances = row.drop != null ? counts.kills(row.drop) : counts.mobs();
		return name + ": " + grouped(count) + (chances <= 0 ? "" : " (" + DianaMobsPanel.share(count, chances) + ")") + " · " + grouped(counts.since(row)) + " since";
	}

	/** @return the word that goes with a count: one for exactly 1, else many ("1 mob", "0 mobs", "310 mobs") */
	static String word(long count, String one, String many) {
		return count == 1 ? one : many;
	}

	/** @return a count with its word: "1 mob", "1,284 mobs" */
	static String counted(long count, String one, String many) {
		return grouped(count) + " " + word(count, one, many);
	}

	/** @return a count of a mob with its short name: "1 Inquisitor", "4 Inquisitors", "2 Sphinxes" */
	static String counted(long count, DianaMob mob) {
		return grouped(count) + " " + unit(mob, count);
	}

	/** @return a mob's short name as a count says it: "Inquisitor" for 1, "Inquisitors" for more or none */
	static String unit(DianaMob mob, long count) {
		return switch (mob) {
			case MINOS_INQUISITOR -> word(count, "Inquisitor", "Inquisitors");
			case MINOTAUR -> word(count, "Minotaur", "Minotaurs");
			case MINOS_CHAMPION -> word(count, "Champion", "Champions");
			case SPHINX -> word(count, "Sphinx", "Sphinxes");
			case MANTICORE -> word(count, "Manticore", "Manticores");
			case KING_MINOS -> word(count, "King", "Kings");
			default -> word(count, mob.title(), mob.title() + "s");
		};
	}

	private static String perHour(long rate) {
		return rate < 0 ? "" : " · " + grouped(rate) + " per hour";
	}

	/** @return "1,284" */
	static String grouped(long value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	/** @return "3:01 h" */
	static String hours(long millis) {
		long minutes = millis / MILLIS_PER_MINUTE;
		return minutes / MINUTES_PER_HOUR + ":" + String.format(Locale.ROOT, "%02d", minutes % MINUTES_PER_HOUR) + " h";
	}
}
