package dev.tim1337.lumio.skyblock.data;

import java.util.function.LongFunction;

/**
 * Remembers the texts a number formatter made, by the number, so panels that write the same number every frame format it once (a
 * {@code String.format} costs about a microsecond). A fixed number of slots, each holding the last number that fell into it and its text:
 * bounded, and safe from any thread, since a slot is only ever replaced as a whole by an entry that does not change.
 */
public final class NumberTexts {
	private record Entry(long key, String text) {
	}

	private static final int SLOTS = 64;

	private final Entry[] entries = new Entry[SLOTS];
	private final LongFunction<String> make;

	/** @param make the formatter: the same number must always give the same text */
	public NumberTexts(LongFunction<String> make) {
		this.make = make;
	}

	/** @return the formatter's text for the number: the one made before while it is kept, else a new one */
	public String of(long key) {
		int slot = slot(key);
		Entry entry = entries[slot];
		if (entry != null && entry.key() == key) {
			return entry.text();
		}
		String text = make.apply(key);
		entries[slot] = new Entry(key, text);
		return text;
	}

	private static int slot(long key) {
		int hash = Long.hashCode(key);
		return ((hash ^ (hash >>> 16)) * 0x9E3779B1 >>> 16) & (SLOTS - 1);
	}
}
