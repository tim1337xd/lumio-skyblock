package dev.tim1337.lumio.skyblock.diana;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The ritual's server lines about the player's own burrows (plain text, colors taken out): a burrow dug, a chain finished, a mob or a treasure dug
 * out (with the coins of a coin treasure), a burrow whose defenders are still alive, the player's death, and Diana clearing the burrows. Hypixel's
 * own lines, read exactly (2026-11-28; confirmed in the recordings of 2026-11-28 and 2026-12-01). Plain logic.
 */
final class DianaChat {
	enum Kind {
		BURROW, CHAIN_DONE, MOB, TREASURE, COINS, DEFENDERS, DIED, CLEARED
	}

	/** What a line says: its kind, for a mob which one, and for a treasure its coins (0 for every other kind). */
	record Line(Kind kind, DianaMob mob, long coins) {
		Line(Kind kind, DianaMob mob) {
			this(kind, mob, 0L);
		}
	}

	private static final Pattern BURROW = Pattern.compile("^You dug out a Griffin Burrow! \\((\\d{1,2})/(\\d{1,2})\\)$");
	private static final Pattern CHAIN = Pattern.compile("^You finished the Griffin burrow chain! \\((\\d{1,2})/(\\d{1,2})\\)$");
	private static final Pattern MOB = Pattern.compile("^(?:Oh|Uh oh|Yikes|Oi|Good Grief|Danger|Woah)! You dug out (?:a |an )?(.{1,40})!$");
	private static final Pattern TREASURE = Pattern.compile("^(?:RARE DROP!|Wow!) You dug out (?:a |an )?.{1,40}!$");
	private static final String DEFENDERS = "Defeat all the burrow defenders in order to dig it!";
	private static final Pattern DIED = Pattern.compile("^\u2620 You .{1,80}$");
	private static final String CLEARED = "Poof! You have cleared your griffin burrows!";
	/**
	 * The treasure's coins (2026-12-01, the user's recordings of 2026-11-28 and 2026-12-01): "§6§lWow! §r§eYou dug out §r§650,000 coins§r§e!", read
	 * as "Wow! You dug out 50,000 coins!", with 5,000 to 250,000 seen. Also taken: the amount without separators or written short ("1.5M"), and the
	 * " (x2)" a chat that stacks repeated lines puts after it (one line is still one treasure).
	 */
	private static final Pattern COINS = Pattern.compile("^Wow! You dug out (\\d[\\d,.]{0,14})([kKmM]?) coins?!(?: \\(x\\d{1,4}\\))?$");
	/** An amount whose dots group thousands ("10.000"), not one with a fraction. */
	private static final Pattern DOT_GROUPS = Pattern.compile("^\\d{1,3}(?:\\.\\d{3})+$");
	/** A format code, taken out when the line still has one. */
	private static final Pattern FORMAT = Pattern.compile("§[0-9a-fk-orA-FK-OR]?");
	private static final char SECTION = '§';

	private DianaChat() {
	}

	/**
	 * @return the dig's place in its chain from a dig line or the chain's last line ("(2/4)" gives {2, 4}), or null for any other line (format
	 *         codes already taken out)
	 */
	static int[] chainStep(String plain) {
		if (plain == null || plain.length() > 100) {
			return null;
		}
		String text = plain.strip();
		Matcher step = BURROW.matcher(text);
		if (!step.matches()) {
			step = CHAIN.matcher(text);
			if (!step.matches()) {
				return null;
			}
		}
		return new int[] {Integer.parseInt(step.group(1)), Integer.parseInt(step.group(2))};
	}

	/** @return what a line says about the player's burrows, or null for any other line; format codes are taken out first */
	static Line read(String line) {
		if (line == null || line.length() > 100) {
			return null;
		}
		String text = (line.indexOf(SECTION) >= 0 ? FORMAT.matcher(line).replaceAll("") : line).strip();
		if (BURROW.matcher(text).matches()) {
			return new Line(Kind.BURROW, null);
		}
		if (CHAIN.matcher(text).matches()) {
			return new Line(Kind.CHAIN_DONE, null);
		}
		if (text.equals(DEFENDERS)) {
			return new Line(Kind.DEFENDERS, null);
		}
		if (text.equals(CLEARED)) {
			return new Line(Kind.CLEARED, null);
		}
		Matcher coins = COINS.matcher(text);
		if (coins.matches()) {
			long amount = amount(coins.group(1), coins.group(2));
			return amount <= 0 ? null : new Line(Kind.COINS, null, amount);
		}
		// another treasure (a coin treasure is read above, with its coins)
		if (TREASURE.matcher(text).matches()) {
			return new Line(Kind.TREASURE, null);
		}
		if (DIED.matcher(text).matches()) {
			return new Line(Kind.DIED, null);
		}
		Matcher mob = MOB.matcher(text);
		if (mob.matches()) {
			// "Siamese Lynxes" names the Siamese Lynx: the longest known name the text holds
			DianaMob found = DianaMob.in(mob.group(1));
			return found == null ? null : new Line(Kind.MOB, found);
		}
		return null;
	}

	/** @return an amount of coins as the line writes it: "10,000", "10000", "10.000", "1.5" with "M"; -1 when it is no number */
	static long amount(String number, String unit) {
		String digits = number;
		if (unit.isEmpty() && DOT_GROUPS.matcher(digits).matches()) {
			digits = digits.replace(".", "");
		}
		digits = digits.replace(",", "");
		double value;
		try {
			value = Double.parseDouble(digits);
		} catch (NumberFormatException e) {
			return -1;
		}
		double scale = switch (unit.toLowerCase(Locale.ROOT)) {
			case "k" -> 1_000d;
			case "m" -> 1_000_000d;
			default -> 1d;
		};
		return Math.round(value * scale);
	}
}
