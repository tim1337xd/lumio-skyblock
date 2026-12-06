package dev.tim1337.lumio.skyblock.dragons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** A dragon's drops on their lines; every letter counts as one wide. */
class DropLinesTest {
	private static final int ROOM = 36;

	private static List<String> lines(String kind, String... drops) {
		return DropLines.of(kind, List.of(drops), ROOM, String::length, text -> text.substring(0, ROOM - 3) + "...");
	}

	@Test
	void whatFitsStaysInFull() {
		assertEquals(List.of("Strong Dragon Fragment ×2"), lines("Strong", "Strong Dragon Fragment ×2"));
		assertEquals(List.of("Nothing dropped"), lines("Strong", "Nothing dropped"));
	}

	@Test
	void theDragonsOwnNameGoesBeforeASecondLine() {
		assertEquals(List.of("Aspect of the Dragons · Fragment ×3"), lines("Superior", "Aspect of the Dragons", "Superior Dragon Fragment ×3"));
		// another dragon's keeps its name
		assertEquals(List.of("Aspect of the Dragons", "Strong Dragon Fragment ×3"), lines("Superior", "Aspect of the Dragons", "Strong Dragon Fragment ×3"));
	}

	@Test
	void breaksOnlyBetweenDrops() {
		assertEquals(List.of("Fragment ×2 · Chestplate", "Dragon Claw · Dragon Horn", "Enchanted Ender Pearl ×32"),
			lines("Strong", "Strong Dragon Fragment ×2", "Strong Dragon Chestplate", "Dragon Claw", "Dragon Horn", "Enchanted Ender Pearl ×32"));
	}

	@Test
	void aLongListOfLongNamesIsCutOnTheLastLineOnly() {
		List<String> lines = lines("Superior", "Aspect of the Dragons", "Superior Dragon Chestplate", "Enchanted Ender Pearl ×32", "Superior Dragon Leggings",
			"Enchanted Eye of Ender ×16", "Superior Dragon Fragment ×12", "Dragon Claw", "Dragon Horn");
		assertEquals(DropLines.MOST_LINES, lines.size());
		assertEquals("Aspect of the Dragons · Chestplate", lines.get(0));
		assertEquals("Enchanted Ender Pearl ×32 · Leggings", lines.get(1));
		assertEquals("Enchanted Eye of Ender ×16", lines.get(2));
		assertEquals("Fragment ×12 · Dragon Claw · Drag...", lines.get(3));
		assertTrue(lines.stream().allMatch(line -> line.length() <= ROOM));
	}

	@Test
	void theWidthTheLinesNeedGivesTheSameLinesAgain() {
		List<String> drops = List.of("Strong Dragon Fragment ×2", "Strong Dragon Chestplate", "Dragon Claw", "Dragon Horn", "Enchanted Ender Pearl ×32");
		List<String> lines = DropLines.of("Strong", drops, ROOM, String::length, text -> text);
		int needed = lines.stream().mapToInt(String::length).max().orElseThrow();
		assertEquals(lines, DropLines.of("Strong", drops, needed, String::length, text -> text));
	}
}
