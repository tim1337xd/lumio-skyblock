package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A map's names give way to its counts and to each other. */
class MapLabelsTest {
	@Test
	void aFreePlaceIsKept() {
		MapLabels labels = new MapLabels();
		labels.begin(0, 100);
		labels.add(50, 50, 20, 6);
		labels.name();
		assertTrue(labels.place(20, 50, 30, 6, 15));
		assertEquals(20, labels.x());
		assertEquals(50, labels.y());
	}

	@Test
	void aTakenPlaceMovesAlongAsLittleAsNeeded() {
		MapLabels labels = new MapLabels();
		labels.begin(0, 100);
		labels.add(40, 50, 10, 6);
		labels.name();
		assertTrue(labels.place(45, 48, 30, 8, 15));
		assertEquals(51, labels.x());
	}

	@Test
	void neverPastTheMapAndElseTheLeastCovered() {
		MapLabels labels = new MapLabels();
		labels.begin(0, 60);
		labels.add(0, 50, 60, 6);
		labels.name();
		assertFalse(labels.place(20, 50, 30, 6, 10));
		assertFalse(labels.place(20, 46, 30, 6, 10));
		assertEquals(46, labels.y());
		assertTrue(labels.x() >= 0 && labels.x() + 30 <= 60);
		// a later free place wins
		assertTrue(labels.place(20, 60, 30, 6, 10));
		assertEquals(60, labels.y());
	}
}
