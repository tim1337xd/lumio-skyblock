package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A room's name that moves to its room's top edge while a player's marker covers it, and back once none does. */
class NameShiftTest {
	private static final int ROOM = 7;
	private static final long FRAME = 16;

	@Test
	void theNameMovesOnlyOnceAMarkerCoveredItForTheDelay() {
		NameShift shift = new NameShift();
		assertFalse(shift.moved(ROOM, true, 1_000), "not at once");
		assertFalse(shift.moved(ROOM, true, 1_000 + NameShift.MOVE_MILLIS - 1));
		assertTrue(shift.moved(ROOM, true, 1_000 + NameShift.MOVE_MILLIS));
		assertTrue(shift.moved(ROOM));
	}

	@Test
	void theNameComesBackOnlyOnceNoMarkerCoveredItForTheLongerDelay() {
		NameShift shift = new NameShift();
		shift.moved(ROOM, true, 0);
		assertTrue(shift.moved(ROOM, true, NameShift.MOVE_MILLIS));
		long left = 2_000;
		assertTrue(shift.moved(ROOM, false, left), "the marker just left: the name stays where it went");
		assertTrue(shift.moved(ROOM, false, left + NameShift.BACK_MILLIS - 1));
		assertFalse(shift.moved(ROOM, false, left + NameShift.BACK_MILLIS));
		assertFalse(shift.moved(ROOM));
	}

	@Test
	void aMarkerThatOnlyPassesOverTheNameDoesNotMoveIt() {
		NameShift shift = new NameShift();
		for (long now = 0; now < NameShift.MOVE_MILLIS - FRAME; now += FRAME) {
			assertFalse(shift.moved(ROOM, true, now));
		}
		assertFalse(shift.moved(ROOM, false, NameShift.MOVE_MILLIS), "gone before the delay: the name stays");
		// covered again later: the delay starts again
		assertFalse(shift.moved(ROOM, true, 5_000));
		assertFalse(shift.moved(ROOM, true, 5_000 + NameShift.MOVE_MILLIS - 1));
		assertTrue(shift.moved(ROOM, true, 5_000 + NameShift.MOVE_MILLIS));
	}

	@Test
	void aMarkerMovingAlongTheNamesEdgeDoesNotMakeItFlicker() {
		NameShift shift = new NameShift();
		// the name's rectangle, and a head of 9 pixels walking along its lower edge, a little up and down, in and out of it every few frames
		float nameX = 10;
		float nameY = 20;
		float nameWidth = 30;
		float nameHeight = 6;
		float head = 9;
		boolean last = false;
		int changes = 0;
		long now = 0;
		for (int frame = 0; frame < 600; frame++, now += FRAME) {
			float x = frame * 0.1f;
			float y = nameY + nameHeight + head / 2f - 0.5f + (float) Math.sin(frame * 0.7) * 1.2f;
			boolean covered = NameShift.covers(x, y, head / 2f, nameX, nameY, nameWidth, nameHeight);
			boolean moved = shift.moved(ROOM, covered, now);
			if (moved != last) {
				changes++;
				last = moved;
			}
		}
		assertTrue(changes <= 1, "the name went to and fro " + changes + " times");
		// the head left for good: the name comes back once, and stays
		for (int frame = 0; frame < 200; frame++, now += FRAME) {
			boolean moved = shift.moved(ROOM, NameShift.covers(200, 200, head / 2f, nameX, nameY, nameWidth, nameHeight), now);
			if (moved != last) {
				changes++;
				last = moved;
			}
		}
		assertFalse(last);
		assertTrue(changes <= 2);
	}

	@Test
	void aMarkerInAndOutOfTheNameInLongerStepsMovesItOnceAndItStays() {
		NameShift shift = new NameShift();
		// covered for 0.6 s, free for 0.6 s, again and again: longer than the delay to move, shorter than the one to come back
		int changes = 0;
		boolean last = false;
		for (long now = 0; now < 10_000; now += FRAME) {
			boolean covered = now % 1_200 < 600;
			boolean moved = shift.moved(ROOM, covered, now);
			if (moved != last) {
				changes++;
				last = moved;
			}
		}
		assertTrue(last);
		assertTrue(changes == 1, "the name went to and fro " + changes + " times");
	}

	@Test
	void aMarkerCoversWhereTheRectanglesOverlap() {
		assertTrue(NameShift.covers(15, 15, 4, 10, 10, 20, 6), "over the middle");
		assertTrue(NameShift.covers(8, 12, 4, 10, 10, 20, 6), "over the left end");
		assertFalse(NameShift.covers(5, 12, 4, 10, 10, 20, 6), "beside it");
		assertFalse(NameShift.covers(15, 21, 4, 10, 10, 20, 6), "under it");
	}

	@Test
	void eachRoomHasItsOwnStateAndAResetPutsEveryNameBack() {
		NameShift shift = new NameShift();
		shift.moved(ROOM, true, 0);
		shift.moved(ROOM, true, NameShift.MOVE_MILLIS);
		assertFalse(shift.moved(ROOM + 1, false, NameShift.MOVE_MILLIS));
		assertTrue(shift.moved(ROOM));
		shift.reset();
		assertFalse(shift.moved(ROOM));
		assertFalse(shift.moved(ROOM, true, 10_000), "after a reset the delay starts again");
	}
}
