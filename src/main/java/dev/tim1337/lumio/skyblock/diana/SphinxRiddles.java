package dev.tim1337.lumio.skyblock.diana;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Sphinx's riddles (2026-11-28): the questions with their right answers ({@code skyblock/diana/sphinx.json}, from SkyHanni-REPO), and the
 * reading of a riddle as its chat lines come: the "Question" line, the question, the options "A) ..", "B) .." and "C) ..", and the line of a right
 * or wrong answer, and the command the right option's click runs (2026-12-01: "/sphinxanswer 0" to "2" for A to C, as recorded). A question
 * is known by its text, with small differences in wording allowed; an unknown one marks nothing. The marks are kept per line text, for the chat
 * to ask when it shows the line. Plain logic, tested without the game.
 */
final class SphinxRiddles {
	static final String QUESTION = "Question";
	static final String RIGHT = "Right answer!";
	static final String WRONG = "Wrong answer!";
	/** How alike a question must read to a known one, from 0 to 1 (by the letters to change), after cases, marks and spaces are left out. */
	static final double ALIKE = 0.85;
	/** A riddle is forgotten this long after its question, whatever came. */
	static final long RIDDLE_MILLIS = 60_000L;
	private static final Pattern NOT_WORD = Pattern.compile("[^a-z0-9]+");
	/** The only commands the click answer sends: an option's own, as recorded; any other click of a line is never sent for the player. */
	private static final Pattern ANSWER_COMMAND = Pattern.compile("^/?sphinxanswer [0-2]$");
	private static final Pattern OPTION = Pattern.compile("^\\s*([ABC])\\)\\s*(.+?)\\s*$");

	/** How a line of the riddle is marked. */
	enum Mark {
		NONE, RIGHT_OPTION, OTHER_OPTION
	}

	/** What a line told: nothing, a known question, an unknown one, or the end of the riddle. */
	enum Seen {
		NOTHING, KNOWN, UNKNOWN, ENDED
	}

	private record Riddle(String question, String answer, String key) {
	}

	private final List<Riddle> riddles = new ArrayList<>();
	private final Map<String, Mark> marks = new HashMap<>();
	private boolean awaitingQuestion;
	private String answer;
	private long questionAt;
	private boolean open;
	/** The command the right option's click runs, as the server sent it ("/sphinxanswer 2"), or null; and whether the click answer was used. */
	private String rightClick;
	private boolean clickUsed;

	/** @return the riddles of a file: {"riddles": [{"question": .., "answer": ..}]}; anything odd is left out */
	static SphinxRiddles read(JsonObject root) {
		SphinxRiddles list = new SphinxRiddles();
		if (root != null && root.get("riddles") != null && root.get("riddles").isJsonArray()) {
			for (JsonElement entry : root.getAsJsonArray("riddles")) {
				if (entry.isJsonObject() && entry.getAsJsonObject().has("question") && entry.getAsJsonObject().has("answer")) {
					list.add(entry.getAsJsonObject().get("question").getAsString(), entry.getAsJsonObject().get("answer").getAsString());
				}
			}
		}
		return list;
	}

	void add(String question, String answer) {
		riddles.add(new Riddle(question, answer, key(question)));
	}

	int size() {
		return riddles.size();
	}

	/** @return the right answer to a question as the chat shows it, or null when no known question reads alike */
	String answerTo(String question) {
		String key = key(question);
		Riddle best = null;
		double bestAlike = ALIKE;
		for (Riddle riddle : riddles) {
			if (riddle.key().equals(key)) {
				return riddle.answer();
			}
			double alike = alike(riddle.key(), key);
			if (alike >= bestAlike) {
				bestAlike = alike;
				best = riddle;
			}
		}
		return best == null ? null : best.answer();
	}

	/** A server line, without colors and without a click: the riddle is read on. */
	Seen line(String plain, long now) {
		return line(plain, now, null);
	}

	/**
	 * A server line, without colors: the riddle is read on.
	 *
	 * @param command the command its click runs (an option's "/sphinxanswer 0"), or null
	 * @return what the line told
	 */
	Seen line(String plain, long now, String command) {
		String text = plain.strip();
		if (open && now - questionAt > RIDDLE_MILLIS) {
			end();
		}
		if (QUESTION.equals(text)) {
			marks.clear();
			awaitingQuestion = true;
			open = true;
			answer = null;
			questionAt = now;
			rightClick = null;
			clickUsed = false;
			return Seen.NOTHING;
		}
		if (!open || text.isEmpty()) {
			return Seen.NOTHING;
		}
		if (text.startsWith(RIGHT) || text.startsWith(WRONG)) {
			end();
			return Seen.ENDED;
		}
		if (awaitingQuestion) {
			awaitingQuestion = false;
			answer = answerTo(text);
			return answer == null ? Seen.UNKNOWN : Seen.KNOWN;
		}
		Matcher option = OPTION.matcher(text);
		if (option.matches() && answer != null) {
			boolean right = key(option.group(2)).equals(key(answer));
			marks.put(text, right ? Mark.RIGHT_OPTION : Mark.OTHER_OPTION);
			if (right) {
				rightClick = command != null && ANSWER_COMMAND.matcher(command).matches() ? command : null;
			}
		}
		return Seen.NOTHING;
	}

	/** @return how a line the chat shows is marked: one of the open riddle's options, else none */
	Mark markOf(String plain) {
		Mark mark = marks.get(plain.strip());
		return mark == null ? Mark.NONE : mark;
	}

	/** @return whether a riddle is open now: its question came, and no answer yet */
	boolean open() {
		return open;
	}

	/** @return the right answer of the open riddle, or null when none is open or its question is unknown */
	String answer() {
		return open ? answer : null;
	}

	/**
	 * "Answer with a click": the command of the right option's click, once per riddle. Null when no riddle is open, its question is unknown, its
	 * time is over, the right option came without a click, or the click was used already.
	 */
	String takeClick(long now) {
		if (!open || answer == null || rightClick == null || clickUsed || now - questionAt > RIDDLE_MILLIS) {
			return null;
		}
		clickUsed = true;
		return rightClick;
	}

	/** The riddle is over: its marks stay on the lines already shown, nothing new is marked. */
	void end() {
		rightClick = null;
		open = false;
		awaitingQuestion = false;
		answer = null;
	}

	/** @return a text as it is compared: lower case, letters and digits only, single spaces */
	static String key(String text) {
		return NOT_WORD.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
	}

	/** @return how alike two keys are, from 0 to 1: one less the share of letters to change, add or take away */
	static double alike(String a, String b) {
		int longest = Math.max(a.length(), b.length());
		return longest == 0 ? 1 : 1.0 - (double) distance(a, b) / longest;
	}

	private static int distance(String a, String b) {
		int[] before = new int[b.length() + 1];
		int[] now = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) {
			before[j] = j;
		}
		for (int i = 1; i <= a.length(); i++) {
			now[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int change = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				now[j] = Math.min(Math.min(now[j - 1] + 1, before[j] + 1), before[j - 1] + change);
			}
			int[] swap = before;
			before = now;
			now = swap;
		}
		return before[b.length()];
	}
}
