package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.dungeon.DungeonMapData.Check;

import org.junit.jupiter.api.Test;

/** A room's secret count: full for a green check, our own count for a white one, nothing where the total is not known. */
class RoomSecretsTest {
	private static final int UNKNOWN = RoomSecrets.UNKNOWN;

	@Test
	void greenCheckCountsAsFull() {
		assertEquals("6/6", RoomSecrets.text(6, 6, Check.GREEN));
		assertEquals(6, RoomSecrets.found(6, 6, Check.GREEN));
		assertTrue(RoomSecrets.complete(6, 6, Check.GREEN));
	}

	@Test
	void greenCheckOverOurLowerCount() {
		// found by others, or before we tracked the room
		assertEquals("6/6", RoomSecrets.text(2, 6, Check.GREEN));
		assertEquals("6/6", RoomSecrets.text(0, 6, Check.GREEN));
		assertEquals("6/6", RoomSecrets.text(UNKNOWN, 6, Check.GREEN), "never entered, total from the room data");
		assertEquals(6, RoomSecrets.found(2, 6, Check.GREEN));
		assertTrue(RoomSecrets.complete(2, 6, Check.GREEN));
	}

	@Test
	void whiteCheckKeepsOurCount() {
		assertEquals("2/6", RoomSecrets.text(2, 6, Check.WHITE));
		assertEquals("?/6", RoomSecrets.text(UNKNOWN, 6, Check.WHITE), "the total known, the count not yet");
		assertEquals("6/6", RoomSecrets.text(6, 6, Check.WHITE));
		assertFalse(RoomSecrets.complete(2, 6, Check.WHITE));
		assertTrue(RoomSecrets.complete(6, 6, Check.WHITE));
		assertEquals("3/5", RoomSecrets.text(3, 5, Check.NONE), "no check: our count too");
		assertEquals("1/4", RoomSecrets.text(1, 4, Check.FAILED));
	}

	@Test
	void unknownTotalShowsNothing() {
		for (Check check : Check.values()) {
			assertNull(RoomSecrets.text(UNKNOWN, UNKNOWN, check), check + ": nothing at all");
			assertNull(RoomSecrets.text(3, UNKNOWN, check), check + ": no guessed total from our count");
			assertNull(RoomSecrets.text(0, 0, check), check + ": a room without secrets");
			assertEquals(UNKNOWN, RoomSecrets.found(3, UNKNOWN, check));
			assertFalse(RoomSecrets.complete(3, UNKNOWN, check));
		}
	}
}
