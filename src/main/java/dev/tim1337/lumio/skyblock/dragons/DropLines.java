package dev.tim1337.lumio.skyblock.dragons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.function.UnaryOperator;

/**
 * A dragon's drops as lines of a limited width (2026-12-03: in the Minecraft font one line made the panel half as wide again): in full on one line
 * where they fit, else without the dragon's own name ("Superior Dragon Fragment" under "Superior Dragon" reads "Fragment"), and only then on several
 * lines, broken between two drops. Only what finds no room on the last line is cut. Plain logic, unit tested.
 */
final class DropLines {
	static final int MOST_LINES = 4;
	static final String BETWEEN = " · ";

	private DropLines() {
	}

	/**
	 * @param kind  the dragon's kind, as the card's title names it
	 * @param room  how wide a line may be
	 * @param width how wide a text is
	 * @param cut   shortens a text to the room, with an ellipsis
	 * @return one to {@link #MOST_LINES} lines, none wider than the room
	 */
	static List<String> of(String kind, List<String> drops, double room, ToDoubleFunction<String> width, UnaryOperator<String> cut) {
		String whole = String.join(BETWEEN, drops);
		if (width.applyAsDouble(whole) <= room) {
			return List.of(whole);
		}
		String own = kind + " Dragon ";
		List<String> lines = new ArrayList<>(MOST_LINES);
		String line = null;
		for (String drop : drops) {
			String name = drop.startsWith(own) ? drop.substring(own.length()) : drop;
			String longer = line == null ? name : line + BETWEEN + name;
			if (line != null && lines.size() < MOST_LINES - 1 && width.applyAsDouble(longer) > room) {
				lines.add(line);
				line = name;
			} else {
				line = longer;
			}
		}
		lines.add(line);
		lines.replaceAll(each -> width.applyAsDouble(each) > room ? cut.apply(each) : each);
		return lines;
	}
}
