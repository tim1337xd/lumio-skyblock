package dev.tim1337.lumio.skyblock.data;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The exact counts a sack menu shows (2026-11-29), for the check against the sack ({@link SackLedger}). A gemstone shows one line per tier, " Rough:
 * 174,636 (174,636)"; any other item its "Stored: 12,345/20.5k". The Sack of Sacks lists sacks, which are no items of their own. Plain text, tested
 * without the game.
 */
public final class SackMenu {
	/** A sack menu's title holds this. */
	private static final String SACK = "sack";
	private static final Pattern TIER = Pattern.compile("^(Rough|Flawed|Fine|Flawless): ([\\d,]+)");
	private static final Pattern STORED = Pattern.compile("^Stored: ([\\d,]+)/");
	/** "Peridot Gemstones": the gem of a gemstone sack's item. */
	private static final Pattern GEMSTONES = Pattern.compile("^(\\w+) Gemstones$");
	/** Bounds a count read from a menu. */
	private static final long MOST_COUNT = 10_000_000_000L;

	/** One item of the menu: its name and lore lines, without colors. */
	public record Item(String name, List<String> lore) {
	}

	private SackMenu() {
	}

	/** @return whether a menu with this title is a sack's */
	public static boolean is(String title) {
		return title.toLowerCase(Locale.ROOT).contains(SACK);
	}

	/**
	 * @param idForName the SkyBlock id of an item's name, or null when it is not known
	 * @return each item's exact count by its id; an item whose id or count cannot be read is left out
	 */
	public static Map<String, Long> counts(List<Item> items, Function<String, String> idForName) {
		Map<String, Long> counts = new HashMap<>();
		for (Item item : items) {
			String name = item.name().strip();
			if (name.endsWith(" Sack") || name.endsWith(" Sacks")) {
				continue;
			}
			Matcher gem = GEMSTONES.matcher(name);
			if (gem.matches()) {
				for (String line : item.lore()) {
					Matcher tier = TIER.matcher(line.strip());
					long count = tier.find() ? number(tier.group(2)) : -1;
					if (count >= 0) {
						counts.put(tier.group(1).toUpperCase(Locale.ROOT) + "_" + gem.group(1).toUpperCase(Locale.ROOT) + "_GEM", count);
					}
				}
				continue;
			}
			String id = idForName.apply(name);
			if (id == null) {
				continue;
			}
			for (String line : item.lore()) {
				Matcher stored = STORED.matcher(line.strip());
				long count = stored.find() ? number(stored.group(1)) : -1;
				if (count >= 0) {
					counts.put(id, count);
					break;
				}
			}
		}
		return counts;
	}

	private static long number(String text) {
		try {
			long count = Long.parseLong(text.replace(",", ""));
			return count <= MOST_COUNT ? count : -1;
		} catch (NumberFormatException tooLong) {
			return -1;
		}
	}
}
