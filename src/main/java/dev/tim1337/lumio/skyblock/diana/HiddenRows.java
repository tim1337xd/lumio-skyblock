package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.setting.TextInput;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The rows of a Diana panel the player hid (2026-12-04, DianaHide.png), by a drop's, an item's or a mob's id: only what is drawn, never what is counted.
 * Kept in a setting of the panel without a row, so it holds over ranges and game starts and goes with the sheet's reset, which brings all rows back. Plain logic, unit tested.
 */
final class HiddenRows {
	static final String KEY = "hidden_rows";
	/** More than every row there is; a saved text longer than that is not ours. */
	private static final int MOST_CHARACTERS = 4_000;
	private static final String BETWEEN = ",";

	private final TextInput saved;
	/** The text the rows were last read from. */
	private String read = "";
	private Set<String> rows = Set.of();

	HiddenRows(TextInput saved) {
		this.saved = saved;
	}

	private Set<String> rows() {
		String text = saved.get();
		if (!text.equals(read)) {
			read = text;
			Set<String> found = new LinkedHashSet<>();
			if (text.length() <= MOST_CHARACTERS) {
				for (String row : text.split(BETWEEN)) {
					if (!row.isBlank()) {
						found.add(row);
					}
				}
			}
			rows = found;
		}
		return rows;
	}

	boolean has(String row) {
		return rows().contains(row);
	}

	boolean isEmpty() {
		return rows().isEmpty();
	}

	/** Hides a row, or brings it back. */
	void change(String row) {
		Set<String> changed = new LinkedHashSet<>(rows());
		if (!changed.remove(row)) {
			changed.add(row);
		}
		saved.set(String.join(BETWEEN, changed));
	}
}
