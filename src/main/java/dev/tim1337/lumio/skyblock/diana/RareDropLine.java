package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;

import java.util.ArrayList;
import java.util.List;

/**
 * A rare Diana drop's line in the player's chat and to the party (2026-12-05): one fixed form, "RARE DROP | Braided Griffin Feather (241 % MF) |
 * 1,831 since last". The Magic Find's brackets only when it is known, the count since the last one (as the Stats panel and the overview count it:
 * burrows, mobs or kills of its mob) only when there was one before; a loot share says "(LS)" after the name, a streak adds its word at the end. The
 * player's own text stands in for the name only. The line is never longer than a party message may be: an own text too long for it is cut, the
 * frame stays whole. Plain logic, unit tested.
 */
final class RareDropLine {
	static final String HEAD = "RARE DROP";
	static final String BAR = " | ";
	static final String CUT = "...";
	/** The placeholder name of the head's piece, so it takes the drop's color. */
	static final String HEAD_PART = "head";

	private RareDropLine() {
	}

	/**
	 * @param item      the drop's name
	 * @param name      the drop's name part: its name, or the player's own text filled in; empty pieces fall back to the name
	 * @param magicFind the Magic Find of its drop line, or -1 when not known
	 * @param sinceLast the chances at it since the last one before it, or -1 for the first one ever (or one not counted)
	 * @param inRow     how many came back to back, this one counted
	 * @return the line in its pieces, at most {@link OwnDropText#MOST_MESSAGE} characters together
	 */
	static List<OwnDropText.Part> parts(String item, List<OwnDropText.Part> name, boolean lootShare, int magicFind, long sinceLast, long inRow) {
		List<OwnDropText.Part> named = name == null || OwnDropText.plain(name).isBlank() ? List.of(new OwnDropText.Part(item, "item")) : name;
		StringBuilder after = new StringBuilder();
		if (lootShare) {
			after.append(" (LS)");
		}
		if (magicFind >= 0) {
			after.append(" (").append(magicFind).append(" % MF)");
		}
		if (sinceLast >= 0) {
			after.append(BAR).append(PanelKit.grouped(sinceLast)).append(" since last");
		}
		String streak = BackToBack.word(inRow);
		String tail = after.toString();
		int room = OwnDropText.MOST_MESSAGE - HEAD.length() - BAR.length() - tail.length() - (streak.isEmpty() ? 0 : BAR.length() + streak.length());

		List<OwnDropText.Part> parts = new ArrayList<>();
		parts.add(new OwnDropText.Part(HEAD, HEAD_PART));
		parts.add(new OwnDropText.Part(BAR, ""));
		parts.addAll(fitted(named, room));
		parts.add(new OwnDropText.Part(tail, ""));
		if (!streak.isEmpty()) {
			parts.add(new OwnDropText.Part(BAR, ""));
			parts.add(new OwnDropText.Part(streak, "b2b"));
		}
		parts.removeIf(part -> part.text().isEmpty());
		return parts;
	}

	/** @return the name's pieces within room characters: a name too long is cut at its end and ends in "..." */
	private static List<OwnDropText.Part> fitted(List<OwnDropText.Part> name, int room) {
		int length = 0;
		for (OwnDropText.Part part : name) {
			length += part.text().length();
		}
		if (length <= room) {
			return name;
		}
		List<OwnDropText.Part> out = new ArrayList<>();
		int left = Math.max(0, room - CUT.length());
		for (OwnDropText.Part part : name) {
			if (left <= 0) {
				break;
			}
			String text = part.text().length() <= left ? part.text() : part.text().substring(0, left).stripTrailing();
			out.add(new OwnDropText.Part(text, part.placeholder()));
			left -= part.text().length();
		}
		out.add(new OwnDropText.Part(CUT, ""));
		return out;
	}

	/**
	 * @param all the all-time counts, this drop counted already
	 * @return the chances at it since the last one before it, or -1 for the first one ever: before that, its counter ran from the start of counting,
	 *         not from a drop; a loot share by the loot share counter
	 */
	static long sinceLast(DianaCounts all, DianaDrop drop, boolean lootShare) {
		boolean first = (lootShare ? all.lootShares(drop) : all.count(drop)) <= 1;
		return first ? -1 : all.lastDropSince;
	}

	/** @return the line as one plain text */
	static String plain(List<OwnDropText.Part> parts) {
		StringBuilder line = new StringBuilder();
		for (OwnDropText.Part part : parts) {
			line.append(part.text());
		}
		return line.toString();
	}
}
