package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.dungeon.AnnouncementQueue;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * "!since" answers for the one thing it is asked for (2026-12-04; before, "!since lschim" told "15 mobs since Inquisitor · 1 Inquisitor since Chimera · 98
 * Minotaurs since Stick · 110 mobs since King"): from those numbers, and for the rest from numbers that are each different.
 */
class SinceAnswerTest {
	private static final String EVENT = """
		{"ls_rule": 1, "mobs": {"MINOS_INQUISITOR": 49, "SPHINX": 50, "MANTICORE": 8, "KING_MINOS": 12, "MINOTAUR": 161, "MINOS_CHAMPION": 140},
		"since": {"MOBS_SINCE_INQUISITOR": 15, "MOBS_SINCE_KING": 110, "MOBS_SINCE_SPHINX": 21, "MOBS_SINCE_MANTICORE": 1284},
		"since_drop": {"CHIMERA": 1, "DAEDALUS_STICK": 98, "MINOS_RELIC": 67, "MANTI_CORE": 8, "SHIMMERING_WOOL": 12, "LOOTING_VII": 50},
		"since_share": {"CHIMERA": 157, "MANTI_CORE": 23, "SHIMMERING_WOOL": 31, "LOOTING_VII": 44}}
		""";

	private static DianaCounts event() {
		return DianaCounts.fromJson(JsonParser.parseString(EVENT).getAsJsonObject());
	}

	private static String said(String argument) {
		SinceAnswer asked = SinceAnswer.of(argument);
		return asked == null ? null : asked.answer(event());
	}

	@Test
	void everyWordHasItsOwnLine() {
		Map<String, String> lines = new LinkedHashMap<>();
		lines.put("inq", "Mobs since Inquisitor: 15");
		lines.put("sphinx", "Mobs since Sphinx: 21");
		lines.put("manti", "Mobs since Manticore: 1,284");
		lines.put("king", "Mobs since King: 110");
		lines.put("chim", "Inqs since Chimera: 1");
		lines.put("lschim", "Inqs since loot share Chimera: 157");
		lines.put("stick", "Minotaurs since Stick: 98");
		lines.put("relic", "Champs since Relic: 67");
		lines.put("core", "Mantis since Core: 8");
		lines.put("lscore", "Mantis since loot share Core: 23");
		lines.put("wool", "Kings since Wool: 12");
		lines.put("lswool", "Kings since loot share Wool: 31");
		lines.put("looting", "Sphinxes since Looting VII: 50");
		lines.put("lslooting", "Sphinxes since loot share Looting VII: 44");
		lines.forEach((word, line) -> assertEquals(line, said(word), word));
		assertEquals(String.join(", ", lines.keySet()), DianaCommand.sinceWords(), "the settings name each");
		for (SinceAnswer answer : SinceAnswer.values()) {
			for (String word : answer.words()) {
				assertEquals(lines.get(answer.word()), said(word), word);
			}
		}
	}

	/** The words SBO takes (its dev branch on 2026-12-04), each with what it counts there. */
	@Test
	void theWordsOfSboMeanTheSame() {
		for (String word : "chimera chim chims chimeras book books".split(" ")) {
			assertEquals(SinceAnswer.CHIMERA, SinceAnswer.of(word));
		}
		for (String word : "lschim chimls lschimera chimerals lsbook bookls lootsharechim".split(" ")) {
			assertEquals(SinceAnswer.LS_CHIMERA, SinceAnswer.of(word));
		}
		for (String word : "inq inqs inquisitor inquisitors inquis".split(" ")) {
			assertEquals(SinceAnswer.INQUISITOR, SinceAnswer.of(word));
		}
		assertEquals(SinceAnswer.STICK, SinceAnswer.of("sticks"));
		assertEquals(SinceAnswer.RELIC, SinceAnswer.of("relics"));
		assertEquals(SinceAnswer.KING, SinceAnswer.of("kings"));
		assertEquals(SinceAnswer.CORE, SinceAnswer.of("cores"));
		assertEquals(SinceAnswer.LS_CORE, SinceAnswer.of("corels"));
		assertEquals(SinceAnswer.WOOL, SinceAnswer.of("wools"));
		assertEquals(SinceAnswer.LS_WOOL, SinceAnswer.of("woolls"));
		assertEquals(SinceAnswer.LOOTING, SinceAnswer.of("looting7"));
		assertEquals(SinceAnswer.LOOTING, SinceAnswer.of("loot7"));
		assertEquals(SinceAnswer.LS_LOOTING, SinceAnswer.of("lootingls"));
		assertEquals(SinceAnswer.LS_LOOTING, SinceAnswer.of("looting7ls"));
	}

	@Test
	void theLootShareCountIsTheStatsPanelsRow() {
		DianaSincePanel.DropRow ls = DianaSincePanel.BLOCKS.stream().flatMap(block -> block.drops().stream()).filter(DianaSincePanel.DropRow::lootShare)
			.findFirst().orElseThrow();
		DianaCounts counts = event();
		assertEquals("Inqs since loot share Chimera: " + ls.of(counts), SinceAnswer.LS_CHIMERA.answer(counts));
		counts.mob(DianaMob.MINOS_INQUISITOR);
		assertEquals("Inqs since loot share Chimera: 157", SinceAnswer.LS_CHIMERA.answer(counts), "an own one does not count");
		counts.lootShareKill(DianaMob.MINOS_INQUISITOR);
		assertEquals("Inqs since loot share Chimera: 158", SinceAnswer.LS_CHIMERA.answer(counts));
	}

	/** Everybody's answer covers the same range, SBO's: the counters run on from one event to the next, whatever the panels show. */
	@Test
	void theAnswerRunsOnFromOneEventToTheNext() {
		DianaStats stats = new DianaStats();
		stats.event("449", 0);
		stats.mob(DianaMob.MINOS_INQUISITOR, 1);
		stats.mob(DianaMob.HARPY, 2);
		stats.mob(DianaMob.HARPY, 3);
		stats.event("450", 4);
		stats.mob(DianaMob.HARPY, 5);
		assertEquals("Mobs since Inquisitor: 3", SinceAnswer.INQUISITOR.answer(stats.counts(SinceAnswer.RANGE)));
		assertEquals("Mobs since Inquisitor: 1", SinceAnswer.INQUISITOR.answer(stats.counts(DianaStats.Scope.EVENT)), "this event's alone would say");
	}

	@Test
	void noWordOrAnUnknownOneIsNothing() {
		for (String argument : new String[] {null, "", "  ", "crown", "in", "last inq", "since"}) {
			assertNull(SinceAnswer.of(argument), argument);
		}
		assertNull(DianaCommand.SINCE.answer(event(), null));
		assertEquals(SinceAnswer.INQUISITOR, SinceAnswer.of(" INQ pls"), "in any case, the first word counts");
	}

	@Test
	void noWordIsTakenTwiceAndEveryLineIsShort() {
		Set<String> words = new HashSet<>();
		for (SinceAnswer answer : SinceAnswer.values()) {
			answer.words().forEach(word -> assertTrue(words.add(word), word));
			assertTrue(answer.answer(event()).length() <= AnnouncementQueue.MOST_TEXT);
		}
	}
}
