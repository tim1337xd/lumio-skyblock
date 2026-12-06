package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.inventory.ContainerInput;

import org.junit.jupiter.api.Test;

/** One click on a leap card: the same normal left click the player would make on the head, sent at once, or nothing. */
class LeapClickTest {
	private static final DungeonPlayer MAGE = new DungeonPlayer("Kiwi", DungeonClass.MAGE, 40);

	@Test
	void theClickSentIsANormalLeftClick() {
		assertEquals(0, LeapClick.BUTTON);
		assertEquals(ContainerInput.PICKUP, LeapClick.INPUT);
	}

	@Test
	void aHeadInTheMenuIsClickedAtOnce() {
		assertEquals(LeapClick.Outcome.SENT, LeapClick.decide(MAGE, 11, true, false));
	}

	@Test
	void nothingIsSentWithoutAHeadToClick() {
		assertEquals(LeapClick.Outcome.EMPTY, LeapClick.decide(null, -1, true, false));
		assertEquals(LeapClick.Outcome.NO_HEAD_YET, LeapClick.decide(MAGE, -1, false, false));
		assertEquals(LeapClick.Outcome.NOT_IN_MENU, LeapClick.decide(MAGE, -1, true, false));
	}

	@Test
	void deadPlayersCannotBeChosen() {
		DungeonPlayer dead = new DungeonPlayer("Sol", DungeonClass.HEALER, 35);
		dead.dead(true);
		assertEquals(LeapClick.Outcome.DEAD, LeapClick.decide(dead, 12, true, false));
	}

	@Test
	void whileTheGameLeapsAnotherClickSendsNothing() {
		assertEquals(LeapClick.Outcome.LEAPING, LeapClick.decide(MAGE, 11, true, true));
	}
}
