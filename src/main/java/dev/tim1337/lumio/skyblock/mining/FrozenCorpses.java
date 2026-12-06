package dev.tim1337.lumio.skyblock.mining;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The player list's "Frozen Corpses:" widget in a Glacite Mineshaft: one line per corpse of the shaft, " Lapis: NOT LOOTED" or " Tungsten: LOOTED".
 * It names kinds and whether each was looted, never where a corpse lies. Plain text, tested without the game.
 *
 * @param shown   whether the widget is in the player list at all (the player can switch it off with /tab)
 * @param corpses each corpse of the shaft with its kind and whether it is looted, in the widget's order
 */
public record FrozenCorpses(boolean shown, List<Corpse> corpses) {
	private static final String HEADER = "Frozen Corpses:";
	private static final Pattern LINE = Pattern.compile("^(\\w+): (NOT )?LOOTED$");
	/** The order of the kinds in the summary: the most common first. */
	private static final CorpseKind[] ORDER = {CorpseKind.LAPIS, CorpseKind.TUNGSTEN, CorpseKind.UMBER, CorpseKind.VANGUARD};

	/** One corpse of the widget. */
	public record Corpse(CorpseKind kind, boolean looted) {
	}

	/** @return the widget read from the player list's lines (plain text); not shown where its header is missing */
	public static FrozenCorpses of(List<String> tab) {
		List<Corpse> corpses = new ArrayList<>();
		boolean shown = false;
		for (String raw : tab) {
			String line = raw.strip();
			if (line.equals(HEADER)) {
				shown = true;
				continue;
			}
			if (!shown) {
				continue;
			}
			Matcher matcher = LINE.matcher(line);
			CorpseKind kind = matcher.matches() ? CorpseKind.byTitle(matcher.group(1)) : null;
			if (kind == null) {
				// the widget ends at the first line that is no corpse (an empty line, the next widget's header)
				if (!corpses.isEmpty() || line.isEmpty()) {
					break;
				}
				continue;
			}
			corpses.add(new Corpse(kind, matcher.group(2) == null));
		}
		return new FrozenCorpses(shown, List.copyOf(corpses));
	}

	/** @return how many corpses of each kind the shaft has */
	public Map<CorpseKind, Integer> counts() {
		Map<CorpseKind, Integer> counts = new EnumMap<>(CorpseKind.class);
		for (Corpse corpse : corpses) {
			counts.merge(corpse.kind(), 1, Integer::sum);
		}
		return counts;
	}

	/** @return how many corpses are not looted yet */
	public int notLooted() {
		return (int) corpses.stream().filter(corpse -> !corpse.looted()).count();
	}

	/** @return how many of a kind are looted */
	public int looted(CorpseKind kind) {
		return (int) corpses.stream().filter(corpse -> corpse.looted() && corpse.kind() == kind).count();
	}

	/**
	 * One piece of the summary.
	 *
	 * @param text its text
	 * @param kind the corpse kind it names, or null for the counts and commas between
	 */
	public record Part(String text, CorpseKind kind) {
	}

	/** @return the corpses for the player: "2 Lapis, 1 Tungsten, 1 Umber", or "no corpses" */
	public String summary() {
		StringBuilder out = new StringBuilder();
		for (Part part : summaryParts()) {
			out.append(part.text());
		}
		return out.toString();
	}

	/** @return the summary in pieces, so the corpse names can take their colors: "2 ", "Lapis", ", 1 ", "Tungsten" */
	public List<Part> summaryParts() {
		Map<CorpseKind, Integer> counts = counts();
		List<Part> parts = new ArrayList<>();
		for (CorpseKind kind : ORDER) {
			Integer count = counts.get(kind);
			if (count != null) {
				parts.add(new Part((parts.isEmpty() ? "" : ", ") + count + " ", null));
				parts.add(new Part(kind.title(), kind));
			}
		}
		return parts.isEmpty() ? List.of(new Part("no corpses", null)) : parts;
	}
}
