package dev.tim1337.lumio.skyblock.dungeon;

/**
 * One count's text as drawn last ("9", "max 317", "9/39", "9/–"), made anew only when its numbers change, so a panel that draws it every frame
 * makes no new text while the count stands still. Each place on a panel has its own; one instance is used for one kind of text only.
 */
final class CountText {
	private boolean made;
	private int first;
	private int second;
	private String prefix;
	private String text;

	/** @return the number as text, {@code String.valueOf(value)} */
	String number(int value) {
		if (!made || value != first) {
			first = value;
			made = true;
			text = String.valueOf(value);
		}
		return text;
	}

	/** @return the number after a fixed word, {@code prefix + value} ("max 317") */
	String prefixed(String prefix, int value) {
		if (!made || value != first || !prefix.equals(this.prefix)) {
			first = value;
			this.prefix = prefix;
			made = true;
			text = prefix + value;
		}
		return text;
	}

	/** @return "9/39", or "9/–" while the total is not known (0 or less) */
	String fraction(int have, int of) {
		if (!made || have != first || of != second) {
			first = have;
			second = of;
			made = true;
			text = have + "/" + (of > 0 ? String.valueOf(of) : "–");
		}
		return text;
	}
}
