package dev.tim1337.lumio.skyblock.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Text for fuzz tests of the parsers of files and pasted text: pieces of JSON, numbers that are none or out of range, broken encodings, deep
 * nesting and long runs, mixed at random from a fixed seed, so a failure is the same on every run.
 */
public final class FuzzText {
	private static final String[] PIECES = {"{", "}", "[", "]", ":", ",", "\"", "\"x\"", "\"name\"", "\"groups\"", "\"points\"", "\"x\":", "\"y\":", "\"z\":",
		"0", "-1", "1e999", "-1e999", "NaN", "Infinity", "-Infinity", "1e-400", "99999999999999999999999", "0x10", "null", "true", "false", " ", "\n", "\r",
		"\t", "\u0000", "\uD800", "\uFFFF", "§", "/", "\\", "..", "../", "C:\\", "con", "\u202E", "LUMIO1:", "LUMIO1:H4sI", "[OBJ]", "x: 1, y: 2, z: 3",
		"10 20 30", "\"lumio_waypoints\":1", "\"_version\":1", "\"enabled\":true"};

	private FuzzText() {
	}

	/** @return {@code count} texts of up to {@code longest} pieces each, with a few deeply nested and very long ones among them */
	public static List<String> cases(long seed, int count, int longest) {
		Random random = new Random(seed);
		List<String> cases = new ArrayList<>(count + 8);
		for (int i = 0; i < count; i++) {
			StringBuilder text = new StringBuilder();
			int pieces = random.nextInt(longest + 1);
			for (int p = 0; p < pieces; p++) {
				text.append(PIECES[random.nextInt(PIECES.length)]);
			}
			cases.add(text.toString());
		}
		cases.add("[".repeat(100_000));
		cases.add("{\"a\":".repeat(50_000));
		cases.add("{\"groups\":" + "[".repeat(20_000) + "]".repeat(20_000) + "}");
		cases.add("\"" + "x".repeat(200_000));
		cases.add("1".repeat(100_000));
		cases.add("x: 1e308, y: NaN, z: -1e308");
		return cases;
	}
}
