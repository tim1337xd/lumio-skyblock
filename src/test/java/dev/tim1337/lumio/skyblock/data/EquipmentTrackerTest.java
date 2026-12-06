package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Which slots of the equipment are known from the file: the menu shows all four, so one saved item says the others were read, too. */
class EquipmentTrackerTest {
	private static final int BELT = 2;

	@AfterEach
	void forget() {
		EquipmentTracker.restore(new String[4]);
	}

	@Test
	void nothingIsKnownBeforeTheMenuWasOpened() {
		EquipmentTracker.restore(new String[4]);
		assertFalse(EquipmentTracker.known(BELT));
	}

	@Test
	void anEmptyBeltSlotIsKnownWhenTheOthersWereSaved() {
		EquipmentTracker.restore(new String[] {"a necklace", "", "", ""});
		assertTrue(EquipmentTracker.known(BELT));
	}
}
