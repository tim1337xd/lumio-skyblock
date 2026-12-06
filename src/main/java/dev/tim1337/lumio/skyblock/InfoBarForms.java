package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.util.InfoShortForms;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The shorter forms of the SkyBlock segments of the info bar, for a bar with more on it than fits: the date loses its first word, then all but the time; coins are 12.35M. */
final class InfoBarForms {
	private static final Pattern PART_OF_SEASON = Pattern.compile("^(?:Early|Late) ");
	private static final String DATE_END = ", ";
	/** More digits than any purse has would not fit a long. */
	private static final int MOST_DIGITS = 18;
	private static final int LEAST_DIGITS = 4;

	private InfoBarForms() {
	}

	/** Names the forms to the bar; while the game starts. */
	static void register() {
		InfoShortForms.of(SkyBlockInfoValues.SKYBLOCK_TIME, InfoBarForms::shorterDate);
		InfoShortForms.of(SkyBlockInfoValues.PURSE, InfoBarForms::shorterAmount);
		InfoShortForms.of(SkyBlockInfoValues.BITS, InfoBarForms::shorterAmount);
		InfoShortForms.of(SkyBlockInfoValues.COPPER, InfoBarForms::shorterAmount);
	}

	/** @return "Late Summer 14th, 12:20pm" as "Summer 14th, 12:20pm", that as "12:20pm", and nothing shorter than that */
	static String shorterDate(String text) {
		Matcher part = PART_OF_SEASON.matcher(text);
		if (part.find()) {
			return text.substring(part.end());
		}
		int time = text.indexOf(DATE_END);
		return time < 0 ? null : text.substring(time + DATE_END.length());
	}

	/** @return "12,345,678" as "12.35M"; null for an amount that is short already */
	static String shorterAmount(String text) {
		long value = 0L;
		int digits = 0;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c >= '0' && c <= '9') {
				value = value * 10 + c - '0';
				digits++;
			} else if (c != ',') {
				return null;
			}
			if (digits > MOST_DIGITS) {
				return null;
			}
		}
		return digits < LEAST_DIGITS ? null : PanelKit.compact(value);
	}
}
