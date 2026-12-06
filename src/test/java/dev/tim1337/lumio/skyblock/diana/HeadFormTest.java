package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The Diana heads' right side gives way to the title: status and range, the status, the range, nothing; what shows always fits (2026-12-02). */
class HeadFormTest {
	private static final float PAUSED = 34f;
	private static final float THIS_EVENT = 54f;
	private static final float DOT = 8f;

	@Test
	void theStatusShortensFirst() {
		assertEquals(HeadForm.BOTH, HeadForm.of(PAUSED + DOT + THIS_EVENT, PAUSED, THIS_EVENT, DOT));
		assertEquals(HeadForm.STATUS, HeadForm.of(PAUSED + DOT + THIS_EVENT - 1f, PAUSED, THIS_EVENT, DOT));
		assertEquals(HeadForm.STATUS, HeadForm.of(PAUSED, PAUSED, THIS_EVENT, DOT));
		assertEquals(HeadForm.NOTHING, HeadForm.of(PAUSED - 1f, PAUSED, THIS_EVENT, DOT));
		// a range shorter than the status still has room where the status has none
		assertEquals(HeadForm.RANGE, HeadForm.of(PAUSED - 1f, PAUSED, PAUSED - 2f, DOT));
	}

	@Test
	void whileHuntingTheRangeStandsAlone() {
		assertEquals(HeadForm.BOTH, HeadForm.of(THIS_EVENT, 0f, THIS_EVENT, 0f));
		assertEquals(HeadForm.NOTHING, HeadForm.of(THIS_EVENT - 1f, 0f, THIS_EVENT, 0f));
	}

	@Test
	void whatShowsNeverReachesIntoTheTitle() {
		for (float room = -20f; room < 130f; room += 0.5f) {
			for (float status : new float[] {0f, PAUSED}) {
				HeadForm form = HeadForm.of(room, status, THIS_EVENT, status > 0f ? DOT : 0f);
				float shown = (form.status() ? status : 0f) + (form.range() ? THIS_EVENT : 0f) + (form == HeadForm.BOTH && status > 0f ? DOT : 0f);
				assertTrue(shown == 0f || shown <= room, form + " at " + room);
			}
		}
	}
}
