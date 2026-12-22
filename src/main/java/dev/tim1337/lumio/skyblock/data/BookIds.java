package dev.tim1337.lumio.skyblock.data;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The ids an enchanted book goes by: the Bazaar's product ("ENCHANTMENT_ULTIMATE_WISE_5"), the item list's and the auction list's id
 * ("ULTIMATE_WISE;5"), and the name on the book, which for some enchantments says something else than their id ("Drain IV" is
 * ENCHANTMENT_SYPHON_4). No game, no files, no network, so it is unit tested.
 */
public final class BookIds {
	private static final String PREFIX = "ENCHANTMENT_";
	private static final Pattern LISTED = Pattern.compile("^([A-Z0-9_]+);(\\d+)$");
	/** The level in a book's name is a Roman number, now and then a plain one ("Scuba 2", "Chimera 1"). */
	private static final Pattern NAME = Pattern.compile("^(.{1,41}?)\\s+([IVXLC]{1,7}|\\d{1,2})$");
	/** Enchantments the game shows under another name than their id has: by the shown name as an id. Without the ultimate ones, which only lack the word. */
	private static final Map<String, String> SHOWN_OTHERWISE = Map.ofEntries(
		Map.entry("DRAGON_TRACER", "AIMING"),
		Map.entry("DRAIN", "SYPHON"),
		Map.entry("DUPLEX", "ULTIMATE_REITERATE"),
		Map.entry("GRAVITY", "DRAGON_HUNTER"),
		Map.entry("HARDENED_VITALITY", "HARDENED_MANA"),
		Map.entry("LOOTING", "LOOTING_NEW"),
		Map.entry("PRISMATIC", "PRISTINE"),
		Map.entry("PYROCLASM", "MAGMARIZER"),
		Map.entry("STRONG_VITALITY", "STRONG_MANA"),
		Map.entry("TURBO_CACTI", "TURBO_CACTUS"),
		Map.entry("TURBO_COCOA", "TURBO_COCO"),
		Map.entry("VAMPIRIC_VITALITY", "MANA_VAMPIRE"),
		Map.entry("VIVACIOUS_VITALITY", "FEROCIOUS_MANA"),
		Map.entry("WOODSPLITTER", "ARCANE"));

	private BookIds() {
	}

	/** @return whether an id is a book's product */
	public static boolean isBook(String id) {
		return id != null && id.startsWith(PREFIX);
	}

	/** @return the product of a book by the item list's id ("ULTIMATE_WISE;5"), or null for an id without a level */
	static String product(String listId) {
		Matcher listed = listId == null ? null : LISTED.matcher(listId);
		return listed != null && listed.matches() ? PREFIX + listed.group(1) + "_" + listed.group(2) : null;
	}

	/** @return the product as a book's shown name spells it ("Drain IV" gives ENCHANTMENT_DRAIN_4), or null when it names no level */
	public static String spelled(String shownName) {
		Matcher name = shownName == null ? null : NAME.matcher(OutsideText.cut(shownName, OutsideText.MOST_NAME).strip());
		if (name == null || !name.matches()) {
			return null;
		}
		int level = level(name.group(2));
		return level <= 0 ? null : PREFIX + name.group(1).toUpperCase(Locale.ROOT).replace("'", "").replace('-', '_').replace(' ', '_') + "_" + level;
	}

	/** @return a book's level, written as a Roman or a plain number; 0 when it is neither */
	public static int level(String text) {
		return !text.isEmpty() && Character.isDigit(text.charAt(0)) ? Integer.parseInt(text) : Roman.strict(text, 0);
	}

	/** @return the product under the enchantment's real id: ENCHANTMENT_DRAIN_4 is ENCHANTMENT_SYPHON_4; others as they are */
	public static String real(String spelled) {
		int cut = isBook(spelled) ? spelled.lastIndexOf('_') : -1;
		if (cut <= PREFIX.length()) {
			return spelled;
		}
		String real = SHOWN_OTHERWISE.get(spelled.substring(PREFIX.length(), cut));
		return real == null ? spelled : PREFIX + real + spelled.substring(cut);
	}
}
