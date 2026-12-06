package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Higher or Lower and the Quiz: the blazes' name tags and their order in both rooms, and the Quiz read from chat lines as the server sends them. */
class BlazeAndQuizTest {
	// ------------------------------------------------------------------------------------------------ Higher or Lower

	@Test
	void theBlazesNameTags() {
		assertEquals(1_500, BlazeOrder.health("[Lv15] Blaze 1,234/1,500❤"));
		assertEquals(600, BlazeOrder.health("[Lv15] Blaze 600/600❤"));
		assertEquals(1_500, BlazeOrder.health("[Lv15] ♨ Blaze 1,234/1,500❤"), "with the symbol of its kind before the name");
		assertEquals(12_000, BlazeOrder.health("§8[§7Lv15§8] §c♨ §cBlaze §a11,000§f/§a12,000§c❤"), "with the game's color codes");
		assertEquals(1_500, BlazeOrder.health("[Lv15] Blaze 1.2k/1.5k❤"), "shortened numbers");
		assertEquals(2_000_000, BlazeOrder.health("[Lv150] Blaze 1.5M/2M❤"));
		assertEquals(600, BlazeOrder.health("  [Lv15] Blaze 0/600❤  "));
		assertEquals(-1, BlazeOrder.health("[Lv15] Skeleton Soldier 600/600❤"));
		assertEquals(-1, BlazeOrder.health("[Lv15] Blaze"));
		assertEquals(-1, BlazeOrder.health("Blaze 600/600❤"), "no level: not a mob's tag");
		assertEquals(-1, BlazeOrder.health("[Lv15] ♨ Wither Blaze King 600/600❤"), "another mob with Blaze in its name");
		assertEquals(-1, BlazeOrder.health(null));
		assertEquals(-1, BlazeOrder.health(""));
	}

	private static List<BlazeOrder.Blaze> blazes(double y) {
		return List.of(new BlazeOrder.Blaze(1, 900, y), new BlazeOrder.Blaze(2, 300, y), new BlazeOrder.Blaze(3, 1_500, y), new BlazeOrder.Blaze(4, 600, y));
	}

	private static List<Long> healths(BlazeOrder.Order order) {
		List<Long> healths = new ArrayList<>();
		order.blazes().forEach(blaze -> healths.add(blaze.health()));
		return healths;
	}

	@Test
	void theOrderInBothRooms() {
		BlazeOrder.Order lower = BlazeOrder.order(blazes(60), "Lower Blaze", 70);
		assertEquals(List.of(1_500L, 900L, 600L, 300L), healths(lower), "the lower room: from the highest health down");
		assertEquals(BlazeOrder.By.ROOM, lower.by());
		BlazeOrder.Order higher = BlazeOrder.order(blazes(110), "Higher Blaze", 70);
		assertEquals(List.of(300L, 600L, 900L, 1_500L), healths(higher), "the higher room: from the lowest health up");
		assertNull(higher.other());
		// a blaze died: its tag is gone, and the next one is first
		List<BlazeOrder.Blaze> left = new ArrayList<>(blazes(60));
		left.removeIf(blaze -> blaze.health() == 1_500);
		assertEquals(900, BlazeOrder.order(left, "Lower Blaze", 70).blazes().getFirst().health());
		assertNull(BlazeOrder.order(List.of(), "Lower Blaze", 70), "no blazes: nothing to show");
		assertTrue(BlazeOrder.puzzleRoom("Lower Blaze"));
		assertTrue(BlazeOrder.puzzleRoom("Higher Blaze"));
		assertFalse(BlazeOrder.puzzleRoom("Quiz"));
		assertFalse(BlazeOrder.puzzleRoom(null));
	}

	@Test
	void withoutTheRoomsNameTheHeightTells() {
		// the room is not known yet: blazes well below the player are the lower room's, well above the higher room's
		BlazeOrder.Order below = BlazeOrder.order(blazes(55), null, 70);
		assertEquals(BlazeOrder.By.HEIGHT, below.by());
		assertEquals(1_500, below.blazes().getFirst().health());
		BlazeOrder.Order above = BlazeOrder.order(blazes(95), "", 70);
		assertEquals(BlazeOrder.By.HEIGHT, above.by());
		assertEquals(300, above.blazes().getFirst().health());
		// about level with the player it cannot be told: one order is shown and the other order's first blaze is named too
		BlazeOrder.Order level = BlazeOrder.order(blazes(72), null, 70);
		assertEquals(BlazeOrder.By.UNKNOWN, level.by());
		assertNotNull(level.other());
		assertEquals(300L + 1_500L, level.blazes().getFirst().health() + level.other().health(), "the first of both orders");
	}

	/** The blazes' entity ids in the order to shoot them; the predicate says which are still alive. */
	private static final int[] IN_ORDER = {11, 12, 13, 14, 15};

	@Test
	void theStepsAreTheNextThreeInTheOrder() {
		java.util.function.IntPredicate all = id -> true;
		assertEquals(0, BlazeOrder.step(IN_ORDER, 5, 11, false, all), "the next to shoot");
		assertEquals(1, BlazeOrder.step(IN_ORDER, 5, 12, false, all), "the one after it");
		assertEquals(2, BlazeOrder.step(IN_ORDER, 5, 13, false, all), "the third");
		assertEquals(-1, BlazeOrder.step(IN_ORDER, 5, 14, false, all), "the rest are not marked");
		assertEquals(-1, BlazeOrder.step(IN_ORDER, 5, 99, false, all), "a blaze of no tag");
		assertEquals(-1, BlazeOrder.step(IN_ORDER, 2, 13, false, all), "only the ids in use count");
		int[] marked = new int[BlazeOrder.STEPS];
		assertEquals(3, BlazeOrder.marked(IN_ORDER, 5, false, all, marked));
		assertEquals(List.of(11, 12, 13), List.of(marked[0], marked[1], marked[2]));
	}

	@Test
	void aDeadBlazeDropsOutAtOnce() {
		// the next one was shot: the one after it is next at once, without waiting for a new scan
		java.util.function.IntPredicate firstDead = id -> id != 11;
		assertEquals(-1, BlazeOrder.step(IN_ORDER, 5, 11, false, firstDead), "a dead blaze has no color");
		assertEquals(0, BlazeOrder.step(IN_ORDER, 5, 12, false, firstDead));
		assertEquals(1, BlazeOrder.step(IN_ORDER, 5, 13, false, firstDead));
		assertEquals(2, BlazeOrder.step(IN_ORDER, 5, 14, false, firstDead), "the fourth moves up to third");
		// a wrong hit: the third was killed out of order; the steps are worked out again from the blazes still alive
		java.util.function.IntPredicate thirdDead = id -> id != 13;
		assertEquals(0, BlazeOrder.step(IN_ORDER, 5, 11, false, thirdDead));
		assertEquals(1, BlazeOrder.step(IN_ORDER, 5, 12, false, thirdDead));
		assertEquals(-1, BlazeOrder.step(IN_ORDER, 5, 13, false, thirdDead));
		assertEquals(2, BlazeOrder.step(IN_ORDER, 5, 14, false, thirdDead));
		int[] marked = new int[BlazeOrder.STEPS];
		assertEquals(3, BlazeOrder.marked(IN_ORDER, 5, false, thirdDead, marked));
		assertEquals(List.of(11, 12, 14), List.of(marked[0], marked[1], marked[2]), "the line goes from the second to the fourth");
		// the last one left
		assertEquals(0, BlazeOrder.step(IN_ORDER, 5, 15, false, id -> id == 15));
		assertEquals(1, BlazeOrder.marked(IN_ORDER, 5, false, id -> id == 15, marked));
		assertEquals(0, BlazeOrder.marked(IN_ORDER, 5, false, id -> false, marked), "all dead: nothing");
	}

	@Test
	void whenTheRoomCannotBeToldBothFirstsAreNext() {
		java.util.function.IntPredicate all = id -> true;
		int[] either = {11, 15};
		assertEquals(0, BlazeOrder.step(either, 2, 11, true, all));
		assertEquals(0, BlazeOrder.step(either, 2, 15, true, all));
		assertEquals(-1, BlazeOrder.step(either, 2, 15, true, id -> id != 15));
		assertEquals(0, BlazeOrder.marked(either, 2, true, all, new int[BlazeOrder.STEPS]), "no line while it is not known which comes first");
	}

	@Test
	void eachStepHasItsColor() {
		assertEquals(0x00FF00, BlazeOrder.color(0, 0x00FF00, 0xFFFF00, 0xFF0000));
		assertEquals(0xFFFF00, BlazeOrder.color(1, 0x00FF00, 0xFFFF00, 0xFF0000));
		assertEquals(0xFF0000, BlazeOrder.color(2, 0x00FF00, 0xFFFF00, 0xFF0000));
		assertEquals(-1, BlazeOrder.color(-1, 0x00FF00, 0xFFFF00, 0xFF0000));
		assertEquals(-1, BlazeOrder.color(3, 0x00FF00, 0xFFFF00, 0xFF0000));
		// the colors at first: green, yellow, red, as NoammAddons orders them
		int[] colors = {BlazeOrder.NEXT_RGB, BlazeOrder.AFTER_RGB, BlazeOrder.THIRD_RGB};
		assertTrue(green(colors[0]) > red(colors[0]) && green(colors[0]) > blue(colors[0]), "the next one is green");
		assertTrue(red(colors[1]) > 0xC0 && green(colors[1]) > 0xC0 && blue(colors[1]) < 0x40, "the one after it is yellow");
		assertTrue(red(colors[2]) > green(colors[2]) && red(colors[2]) > blue(colors[2]), "the third is red");
		// told apart by lightness too (for a red-green blind player), and each clearly seen against a dark room
		for (int i = 0; i < colors.length; i++) {
			assertTrue(contrast(colors[i], 0x2B2B2B) >= 4.0, "step " + i + " against a dark wall: " + contrast(colors[i], 0x2B2B2B));
			for (int j = i + 1; j < colors.length; j++) {
				assertTrue(contrast(colors[i], colors[j]) >= 1.4, "steps " + i + " and " + j + " differ in lightness: " + contrast(colors[i], colors[j]));
			}
		}
	}

	private static int red(int rgb) {
		return rgb >> 16 & 0xFF;
	}

	private static int green(int rgb) {
		return rgb >> 8 & 0xFF;
	}

	private static int blue(int rgb) {
		return rgb & 0xFF;
	}

	/** The relative luminance of a color, as WCAG defines it. */
	private static double luminance(int rgb) {
		return 0.2126 * linear(red(rgb)) + 0.7152 * linear(green(rgb)) + 0.0722 * linear(blue(rgb));
	}

	private static double linear(int channel) {
		double c = channel / 255.0;
		return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	private static double contrast(int a, int b) {
		double la = luminance(a);
		double lb = luminance(b);
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	// ------------------------------------------------------------------------------------------------ the Quiz

	private static final Map<String, List<String>> KNOWN = Map.of("What is the status of The Watcher?", List.of("Stalker"),
		"What is the name of the vendor in the Hub who sells stained", List.of("Wool Weaver"),
		"How many total Fairy Souls are there?", List.of("289 Fairy Souls"));
	private static final long NOW = 1_800_000_000L;

	private static QuizReader.Result ask(QuizReader reader, String... lines) {
		QuizReader.Result last = null;
		for (String line : lines) {
			QuizReader.Result result = reader.read(line, NOW);
			if (result != null) {
				assertNull(last, "one line per question");
				last = result;
			}
		}
		return last;
	}

	@Test
	void theRightOptionOfAQuestion() {
		QuizReader reader = new QuizReader(KNOWN);
		QuizReader.Result result = ask(reader, "[STATUE] Oruo the Omniscient: I am Oruo the Omniscient. I have lived many lives.",
			"                                Question #1", "                 What is the status of The Watcher?", "", "       ⓐ Watcher", "       ⓑ Stalker",
			"       ⓒ Overseer");
		assertEquals(QuizReader.Kind.ANSWER, result.kind());
		assertEquals(1, result.option());
		assertEquals("Stalker", result.text());
		// the next question starts afresh
		QuizReader.Result next = ask(reader, "[STATUE] Oruo the Omniscient: Kiwi answered Question #1 correctly!", "Question #2",
			"How many total Fairy Souls are there?", "ⓐ 289 Fairy Souls", "ⓑ 266 Fairy Souls", "ⓒ 247 Fairy Souls");
		assertEquals(0, next.option());
		assertEquals("289 Fairy Souls", next.text());
	}

	@Test
	void aQuestionBrokenOverTwoLines() {
		QuizReader.Result result = ask(new QuizReader(KNOWN), "Question #3", "   What is the name of the vendor in the Hub who sells stained", "   glass?",
			"ⓐ Wool Weaver", "ⓑ Builder", "ⓒ Librarian");
		assertEquals(QuizReader.Kind.ANSWER, result.kind());
		assertEquals(0, result.option());
		assertEquals("What is the name of the vendor in the Hub who sells stained glass?", result.question());
	}

	@Test
	void theYearIsWorkedOut() {
		long year = QuizAnswers.skyblockYear(NOW);
		QuizReader.Result result = ask(new QuizReader(KNOWN), "Question #1", "What SkyBlock year is it?", "ⓐ Year " + (year - 1), "ⓑ Year " + (year + 1),
			"ⓒ Year " + year);
		assertEquals(2, result.option());
		assertEquals("Year " + year, result.text());
	}

	@Test
	void noAnswerKnown() {
		// a question the list does not have
		QuizReader.Result unknown = ask(new QuizReader(KNOWN), "Question #2", "Who is the mayor of the moon?", "ⓐ Nobody", "ⓑ Diana", "ⓒ Paul");
		assertEquals(QuizReader.Kind.NO_ANSWER, unknown.kind());
		assertFalse(unknown.known());
		assertEquals("Who is the mayor of the moon?", unknown.question());
		// a question on the list whose answer is not among the options (the list is out of date)
		QuizReader.Result outdated = ask(new QuizReader(KNOWN), "Question #2", "How many total Fairy Souls are there?", "ⓐ 301 Fairy Souls", "ⓑ 302 Fairy Souls",
			"ⓒ 303 Fairy Souls");
		assertEquals(QuizReader.Kind.NO_ANSWER, outdated.kind());
		assertTrue(outdated.known());
	}

	@Test
	void aQuestionWithoutItsHeaderAndOtherChat() {
		// the "Question #n" line was missed: the list still knows the question
		QuizReader.Result result = ask(new QuizReader(KNOWN), "What is the status of The Watcher?", "ⓐ Stalker", "ⓑ Watcher", "ⓒ Overseer");
		assertEquals(0, result.option());
		// options without any question, and other chat, say nothing
		QuizReader reader = new QuizReader(KNOWN);
		assertNull(ask(reader, "ⓐ Stalker", "ⓑ Watcher", "ⓒ Overseer", "Is this a question?", "[NPC] Mort: Good luck."));
		// answers of the question before never count for the next one
		QuizReader two = new QuizReader(KNOWN);
		ask(two, "Question #1", "What is the status of The Watcher?", "ⓐ Stalker", "ⓑ Watcher", "ⓒ Overseer");
		QuizReader.Result next = ask(two, "Question #2", "Who is the mayor of the moon?", "ⓐ Stalker", "ⓑ Diana", "ⓒ Paul");
		assertEquals(QuizReader.Kind.NO_ANSWER, next.kind());
	}
}
