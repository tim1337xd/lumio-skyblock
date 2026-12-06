package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The player's own message for a rare Diana drop (2026-12-02, DianaAdditions.png 2; SBO's Custom Drop Messages in our words): a text with placeholders
 * in braces, filled in with what is known of the drop. One text per drop serves the title's second line, the player's chat and the party; empty means
 * Lumio's own wording. A text is one line of limited length, without color codes, and can never be a command. Plain logic, unit tested.
 */
final class OwnDropText {
	/** The longest text typed, and the longest message made of it: a line of the send queue. */
	static final int MOST_TYPED = 100;
	static final int MOST_MESSAGE = 100;
	/** The placeholders offered as chips. SBO's other names for them are read as well, so a text from there works. */
	static final List<String> CHIPS = List.of("item", "mob", "since", "mf", "b2b", "value", "amount", "ls");

	/**
	 * What a drop's placeholders stand for; a part not known is empty.
	 *
	 * @param since     the chances up to this one, or -1
	 * @param magicFind the Magic Find of its line, or -1
	 * @param value     its worth in coins, or 0
	 * @param amount    how many of it this event, this one counted
	 * @param kills     the kills of its mob this event, for {percentage}; 0 when not counted
	 */
	record Facts(String item, String mob, long since, int magicFind, String backToBack, double value, long amount, long kills, boolean lootShare) {
	}

	/** A piece of a filled-in text, with its placeholder's name, or "" for what the player typed. */
	record Part(String text, String placeholder) {
	}

	private OwnDropText() {
	}

	/** @return what the player typed, made one line without control characters, color codes or a command's slash in front */
	static String clean(String typed) {
		if (typed == null) {
			return "";
		}
		StringBuilder out = new StringBuilder(typed.length());
		for (int i = 0; i < typed.length() && out.length() < MOST_TYPED; i++) {
			char c = typed.charAt(i);
			if (c == '§') {
				i++;
			} else if (c == '\n' || c == '\r' || c == '\t') {
				out.append(' ');
			} else if (c >= ' ' && c != 127) {
				out.append(c);
			}
		}
		int start = 0;
		while (start < out.length() && (out.charAt(start) == '/' || out.charAt(start) == ' ')) {
			start++;
		}
		return out.substring(start);
	}

	/** @return a text with a placeholder added at its end, or taken out everywhere when it is in it */
	static String toggled(String text, String placeholder, boolean in) {
		String braces = "{" + placeholder + "}";
		if (!in) {
			return clean(text.replace(braces, "").replaceAll(" {2,}", " ").strip());
		}
		if (text.contains(braces)) {
			return text;
		}
		String added = text + (text.isEmpty() || text.endsWith(" ") ? "" : " ") + braces;
		// never half a placeholder at the end of a full text
		return added.length() > MOST_TYPED ? text : added;
	}

	/** @return the text filled in, piece by piece; a placeholder that stands for nothing leaves nothing, not even a second space */
	static List<Part> fill(String text, Facts facts) {
		List<Part> parts = new ArrayList<>();
		String from = clean(text);
		StringBuilder plain = new StringBuilder();
		for (int at = 0; at < from.length();) {
			int close = from.charAt(at) == '{' ? from.indexOf('}', at) : -1;
			String value = close < 0 ? null : value(from.substring(at + 1, close).toLowerCase(Locale.ROOT), facts);
			if (value == null) {
				plain.append(from.charAt(at++));
				continue;
			}
			add(parts, plain.toString(), "");
			plain.setLength(0);
			add(parts, value, from.substring(at + 1, close).toLowerCase(Locale.ROOT));
			at = close + 1;
		}
		add(parts, plain.toString(), "");
		// the text's end: no space left over from an empty placeholder
		while (!parts.isEmpty() && parts.getLast().text().isBlank()) {
			parts.removeLast();
		}
		return parts;
	}

	private static void add(List<Part> parts, String text, String placeholder) {
		String shown = text;
		boolean afterSpace = parts.isEmpty() || parts.getLast().text().endsWith(" ");
		while (afterSpace && shown.startsWith(" ")) {
			shown = shown.substring(1);
		}
		if (!shown.isEmpty()) {
			parts.add(new Part(shown, placeholder));
		}
	}

	/** @return what a placeholder stands for, or null for a name that is none (it stays as typed) */
	private static String value(String name, Facts facts) {
		return switch (name) {
			case "item" -> facts.item();
			case "mob" -> facts.mob();
			case "since" -> facts.since() < 0 ? "" : PanelKit.grouped(facts.since());
			case "mf" -> facts.magicFind() < 0 ? "" : String.valueOf(facts.magicFind());
			case "b2b" -> facts.backToBack();
			case "value", "price" -> facts.value() > 0 ? ProfitTracker.coins(facts.value()) : "";
			case "amount" -> PanelKit.grouped(facts.amount());
			case "ls", "lstext" -> facts.lootShare() ? "(LS)" : "";
			case "percentage" -> facts.kills() <= 0 ? "" : String.format(Locale.ROOT, "%.2f%%", 100.0 * facts.amount() / facts.kills());
			default -> null;
		};
	}

	/** @return a filled-in text as one plain line, never longer than a message may be */
	static String plain(List<Part> parts) {
		StringBuilder line = new StringBuilder();
		for (Part part : parts) {
			line.append(part.text());
		}
		return limited(line.toString());
	}

	/** @return the party message as the send queue takes it: plain letters, one line, limited in length, never a command */
	static String party(String text) {
		return limited(clean(text).replace('×', 'x').replace('·', '-'));
	}

	private static String limited(String text) {
		String line = text.strip();
		return line.length() > MOST_MESSAGE ? line.substring(0, MOST_MESSAGE).strip() : line;
	}
}
