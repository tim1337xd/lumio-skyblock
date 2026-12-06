package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.data.OutsideText;
import dev.tim1337.lumio.api.experimental.util.TextColors;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A rare Diana mob's health, read from its name tag as the game writes it ("[Lv290] Empyrean Minos Inquisitor 28.4M/80M❤"). Plain logic, unit tested.
 */
final class RareMobHealth {
	/** Health now and at most, each with an optional k, M or B, right before the heart. */
	private static final Pattern PAIR = Pattern.compile("([\\d.,]+)([kmb]?)/([\\d.,]+)([kmb]?)\\s*❤");
	private static final double THOUSAND = 1_000d;
	private static final double MILLION = 1_000_000d;
	private static final double BILLION = 1_000_000_000d;

	private RareMobHealth() {
	}

	/** @return the share of its health a mob has left, 0 to 1, by its name tag; -1 when the tag shows no "now/most" health */
	static double share(String tagText) {
		if (tagText == null || tagText.indexOf('❤') < 0) {
			return -1;
		}
		Matcher matcher = PAIR.matcher(TextColors.noColors(OutsideText.cut(tagText, OutsideText.MOST_NAME)).toLowerCase(Locale.ROOT));
		if (!matcher.find()) {
			return -1;
		}
		double now = amount(matcher.group(1), matcher.group(2));
		double most = amount(matcher.group(3), matcher.group(4));
		if (!(now >= 0) || !(most > 0)) {
			return -1;
		}
		return Math.min(1d, now / most);
	}

	/** @return the most health a mob's name tag shows ("80M" of "28.4M/80M❤"), or -1 when it shows none */
	static double most(String tagText) {
		if (tagText == null || tagText.indexOf('❤') < 0) {
			return -1;
		}
		Matcher matcher = PAIR.matcher(TextColors.noColors(OutsideText.cut(tagText, OutsideText.MOST_NAME)).toLowerCase(Locale.ROOT));
		return matcher.find() ? amount(matcher.group(3), matcher.group(4)) : -1;
	}

	/** @return a number of the tag ("28.4", "M") as a plain amount, or -1 */
	static double amount(String digits, String unit) {
		double value;
		try {
			value = Double.parseDouble(digits.replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
		return switch (unit) {
			case "k" -> value * THOUSAND;
			case "m" -> value * MILLION;
			case "b" -> value * BILLION;
			default -> value;
		};
	}
}
