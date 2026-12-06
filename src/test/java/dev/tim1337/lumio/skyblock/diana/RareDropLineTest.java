package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

/** A rare drop's line in the chat and to the party (2026-12-05): "RARE DROP | <drop> (<x> % MF) | <n> since last". */
class RareDropLineTest {
	private static final String FEATHER = "Braided Griffin Feather";
	private static final OwnDropText.Facts FACTS = new OwnDropText.Facts("Chimera", "Minos Inquisitor", 3, 312, "", 1_200_000, 2, 40, false);

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static String line(String item, String own, OwnDropText.Facts facts, boolean lootShare, int magicFind, long since, long inRow) {
		List<OwnDropText.Part> name = own == null ? null : OwnDropText.fill(own, facts);
		return RareDropLine.plain(RareDropLine.parts(item, name, lootShare, magicFind, since, inRow));
	}

	private static String line(String item, int magicFind, long since) {
		return line(item, null, FACTS, false, magicFind, since, 1);
	}

	@Test
	void theFormWithEverythingKnown() {
		assertEquals("RARE DROP | Braided Griffin Feather (241 % MF) | 1,831 since last", line(FEATHER, 241, 1831));
	}

	@Test
	void noMagicFindNoBrackets() {
		assertEquals("RARE DROP | Braided Griffin Feather | 1,831 since last", line(FEATHER, -1, 1831));
	}

	@Test
	void theFirstOneEverHasNoSinceLast() {
		assertEquals("RARE DROP | Chimera (312 % MF)", line("Chimera", 312, -1));
		assertEquals("RARE DROP | Chimera", line("Chimera", -1, -1));
	}

	@Test
	void numbersWithTheirSeparators() {
		assertEquals("RARE DROP | Minos Relic (1234 % MF) | 12,345,678 since last", line("Minos Relic", 1234, 12_345_678));
		assertEquals("RARE DROP | Chimera | 0 since last", line("Chimera", -1, 0));
	}

	@Test
	void aLootShareAndAStreakSaySo() {
		assertEquals("RARE DROP | Chimera (LS) | 1 since last | b2b", line("Chimera", null, FACTS, true, -1, 1, 2));
		assertEquals("RARE DROP | Chimera (312 % MF) | 1 since last | b2b ×9", line("Chimera", null, FACTS, false, 312, 1, 9));
	}

	@Test
	void theOwnTextTakesTheNamesPlaceOnly() {
		assertEquals("RARE DROP | Chimera after 3 Inquisitors (312 % MF) | 3 since last",
			line("Chimera", "{item} after {since} Inquisitors", FACTS, false, 312, 3, 1));
		assertEquals("RARE DROP | Minos Inquisitor gave Chimera #2 at 312 MF, 1.2M (312 % MF) | 3 since last",
			line("Chimera", "{mob} gave {item} #{amount} at {mf} MF, {value}", FACTS, false, 312, 3, 1));
		assertEquals("RARE DROP | Chimera | 3 since last", line("Chimera", "{b2b}", FACTS, false, -1, 3, 1), "an own text of nothing: the name");
	}

	@Test
	void theLongestNameWithTheLongestNumbersFits() {
		// the most Magic Find a drop line can show, a billion burrows, a streak of 99, a loot share: the name stays whole
		String longest = line(FEATHER, null, FACTS, true, 99_999, 999_999_999, 99);
		assertEquals("RARE DROP | Braided Griffin Feather (LS) (99999 % MF) | 999,999,999 since last | b2b ×99", longest);
		assertTrue(longest.length() <= OwnDropText.MOST_MESSAGE, longest.length() + " characters");
		// numbers past anything real: the name gives way, the line still fits
		String absurd = line(FEATHER, null, FACTS, true, 99_999, Long.MAX_VALUE, Long.MAX_VALUE);
		assertTrue(absurd.length() <= OwnDropText.MOST_MESSAGE && absurd.endsWith("since last | b2b ×9223372036854775807"), absurd);
	}

	@Test
	void aTooLongOwnTextIsCutTheFrameStays() {
		String own = "x".repeat(OwnDropText.MOST_TYPED);
		String cut = line(FEATHER, own, FACTS, false, 241, 1831, 1);
		assertEquals(OwnDropText.MOST_MESSAGE, cut.length(), cut);
		assertTrue(cut.startsWith("RARE DROP | xxx"), cut);
		assertTrue(cut.endsWith("x... (241 % MF) | 1,831 since last"), cut);
		assertEquals(cut, OwnDropText.party(cut), "the party gets the same line");
	}

	@Test
	void sinceLastOnlyFromTheSecondOne() {
		DianaCounts all = new DianaCounts();
		for (int i = 0; i < 5; i++) {
			all.burrow();
		}
		DianaDrop feather = DianaDrop.BRAIDED_GRIFFIN_FEATHER;
		all.drop(feather, false, 241);
		assertEquals(-1, RareDropLine.sinceLast(all, feather, false), "the first one ever");
		for (int i = 0; i < 1831; i++) {
			all.burrow();
		}
		all.drop(feather, false, 241);
		assertEquals(1831, RareDropLine.sinceLast(all, feather, false), "as the Stats panel counts it");
	}
}
