package dev.tim1337.lumio.skyblock.diana;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the worn Crown of Avarice tells about itself (2026-12-01): which crown it is and how many coins it has consumed. The one place the crown's item
 * data is read; plain logic, unit tested on the crowns of the player's own wardrobe (1b, the forms Hypixel sends today).
 *
 * <p>The amount comes from the custom data's {@code collected_coins} (a long), else from the lore line "Coins Consumed: 620,000,000"; a crown with
 * neither has consumed nothing yet.
 */
record CrownReading(String uuid, long coins) {
	/** The crown's SkyBlock ids: the crafted one and the Celebration one of the raffle. Its skins ({@code CROWN_OF_AVARICE_ROYAL}) are other items. */
	private static final List<String> IDS = List.of("CROWN_OF_AVARICE", "CROWN_OF_AVARICE_CELEBRATION");
	/** The crown is full at this many coins (ten digits); it consumes no more. */
	static final long FULL = 1_000_000_000L;
	/** The lore line of the amount, its whole number with thousands commas; one of more than 13 digits (more than the crown holds) is not read. */
	private static final Pattern CONSUMED = Pattern.compile("Coins Consumed: ([\\d,]{1,32})(?![\\d,])");
	private static final int MOST_DIGITS = 13;

	/** @return whether an item with this SkyBlock id is the crown */
	static boolean isCrown(String id) {
		return id != null && IDS.contains(id);
	}

	/**
	 * @param id             the item's SkyBlock id
	 * @param uuid           its uuid, or "" (then the crown is told apart by nothing: a change of crown cannot be seen)
	 * @param collectedCoins the custom data's {@code collected_coins}, or -1 when it has none
	 * @param lore           the lore lines as plain text, without format codes
	 * @return the reading, or null when the item is no Crown of Avarice
	 */
	static CrownReading of(String id, String uuid, long collectedCoins, List<String> lore) {
		if (!isCrown(id)) {
			return null;
		}
		long coins = collectedCoins >= 0 ? collectedCoins : consumed(lore);
		return new CrownReading(uuid == null ? "" : uuid, Math.max(0L, coins));
	}

	/** @return the amount of the lore's "Coins Consumed" line, or 0 without one */
	static long consumed(List<String> lore) {
		for (String line : lore) {
			Matcher matcher = CONSUMED.matcher(line);
			if (matcher.find()) {
				String digits = matcher.group(1).replace(",", "");
				if (!digits.isEmpty() && digits.length() <= MOST_DIGITS) {
					return Long.parseLong(digits);
				}
			}
		}
		return 0L;
	}
}
