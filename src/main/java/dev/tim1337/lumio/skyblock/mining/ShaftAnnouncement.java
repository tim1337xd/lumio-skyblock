package dev.tim1337.lumio.skyblock.mining;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When Mineshaft info tells the shaft (2026-11-29): once per visit, as soon as both the shaft's code (on the sidebar) and the corpse lines (the
 * "Frozen Corpses" widget) are there; with the corpse lines but no code after {@link #WAIT_MILLIS} of the visit, without the type, and not again
 * when the code comes later. A visit is the server the shaft runs on, not the world: after leaving, the player list still shows the old shaft's
 * lines for a moment (Hypixel sends the new list a little later), and the same server's visit is never told twice, so nothing is told after
 * leaving. Plain logic, tested without the game.
 */
final class ShaftAnnouncement {
	/** How long the code is waited for after the visit started, and the widget before the hint to turn it on. */
	static final long WAIT_MILLIS = 10_000L;
	/** The player list's server line, " Server: mini107AG". */
	private static final Pattern TAB_SERVER = Pattern.compile("^\\s*Server: (\\S+)");
	/** The sidebar's date line and its server tag, "11/29/26 m107AG PERI_2": the tag is the word after the date. */
	private static final Pattern SIDEBAR_SERVER = Pattern.compile("^\\s*\\d{2}/\\d{2}/\\d{2} (\\S+)");
	private static final Pattern CODES = Pattern.compile("§.");

	/** What to do now. */
	enum Step {
		/** Nothing (yet). */
		WAIT,
		/** Tell the shaft with its type and corpses. */
		TELL,
		/** Tell the corpses without the type: the code did not come. */
		TELL_WITHOUT_TYPE,
		/** The widget did not come: hint to turn it on (once a visit); the corpses are still told once it comes. */
		HINT_WIDGET
	}

	private String visit;
	private long startedAt;
	private boolean done;
	private boolean hinted;

	/**
	 * @param inShaft whether the area reads as a mineshaft now (it can still, a moment after leaving)
	 * @param server  the visit's server, {@link #serverOf}, or null when none shows
	 * @param hasCode whether the sidebar names the shaft's code
	 * @param corpses whether the widget lists the corpses
	 * @return what to do now; telling ends the visit's telling
	 */
	Step look(long nowMillis, boolean inShaft, String server, boolean hasCode, boolean corpses) {
		if (!inShaft) {
			return Step.WAIT;
		}
		String key = server == null ? "" : server;
		if (!key.equals(visit)) {
			visit = key;
			startedAt = nowMillis;
			done = false;
			hinted = false;
		}
		if (done) {
			return Step.WAIT;
		}
		boolean waited = nowMillis - startedAt >= WAIT_MILLIS;
		Step step;
		if (corpses && hasCode) {
			step = Step.TELL;
		} else if (!waited) {
			step = Step.WAIT;
		} else if (corpses) {
			step = Step.TELL_WITHOUT_TYPE;
		} else {
			step = hinted ? Step.WAIT : Step.HINT_WIDGET;
			hinted = true;
			return step;
		}
		done = step != Step.WAIT;
		return step;
	}

	/** @return whether the current visit is told */
	boolean told() {
		return done;
	}

	/** @return the server the shaft runs on: the player list's "Server:" line, else the sidebar's tag after the date; null when neither shows */
	static String serverOf(List<String> tab, List<String> sidebar) {
		for (String line : tab) {
			Matcher matcher = TAB_SERVER.matcher(CODES.matcher(line).replaceAll(""));
			if (matcher.find()) {
				return matcher.group(1);
			}
		}
		for (String line : sidebar) {
			Matcher matcher = SIDEBAR_SERVER.matcher(CODES.matcher(line).replaceAll(""));
			if (matcher.find()) {
				return matcher.group(1);
			}
		}
		return null;
	}
}
