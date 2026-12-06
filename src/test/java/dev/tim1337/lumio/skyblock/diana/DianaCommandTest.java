package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The Diana answers: one short line each, from the counts. */
class DianaCommandTest {
	@Test
	void answersTellTheCounts() {
		DianaCounts counts = new DianaCounts();
		for (int i = 0; i < 4; i++) {
			counts.mob(DianaMob.MINOS_INQUISITOR);
		}
		counts.drop(DianaDrop.CHIMERA, false, -1);
		counts.drop(DianaDrop.CHIMERA, false, -1);
		for (int i = 0; i < 4; i++) {
			counts.mob(DianaMob.MINOS_INQUISITOR);
		}
		counts.burrows = 1284;
		counts.activeMillis = 3 * 3_600_000L + 60_000L;
		assertEquals("Chimeras: 2 (25.00 %) · 4 since", DianaCommand.CHIM.answer(counts, null));
		assertEquals("Burrows: 1,284 · 426 per hour", DianaCommand.BURROWS.answer(counts, null));
		assertEquals("Diana playtime: 3:01 h", DianaCommand.PLAYTIME.answer(counts, null));
		assertNull(DianaCommand.PROFIT.answer(counts, null));
		assertEquals("Profit: 184M · 61.2M per hour", DianaCommand.PROFIT.answer(counts, new DianaCommand.Profit("184M", "61.2M")));
		assertEquals(DianaCommand.STICK, DianaCommand.of("stick"));
		assertNull(DianaCommand.of("warp"));
	}

	@Test
	void oneTakesTheSingular() {
		DianaCounts counts = new DianaCounts();
		counts.mob(DianaMob.MINOS_INQUISITOR);
		counts.mob(DianaMob.MINOTAUR);
		assertEquals("Mobs: 2 · 1 Inquisitor", DianaCommand.MOBS.answer(counts, null));
		assertEquals("Inquisitors: 1 (50.00 %) · 1 since", DianaCommand.INQ.answer(counts, null));
		assertEquals("1 Sphinx", DianaCommand.counted(1, DianaMob.SPHINX));
		assertEquals("2 Sphinxes", DianaCommand.counted(2, DianaMob.SPHINX));
		assertEquals("0 mobs", DianaCommand.counted(0, "mob", "mobs"));
		assertEquals("1,284 burrows", DianaCommand.counted(1284, "burrow", "burrows"));
	}

	@Test
	void noBurrowRateBeforeAMinute() {
		DianaCounts counts = new DianaCounts();
		counts.burrows = 3;
		counts.activeMillis = 30_000L;
		assertEquals("Burrows: 3", DianaCommand.BURROWS.answer(counts, null));
	}
}
