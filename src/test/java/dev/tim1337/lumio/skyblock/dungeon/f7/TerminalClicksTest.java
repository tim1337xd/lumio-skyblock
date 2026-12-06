package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.skyblock.data.MenuClicks;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** The click sent for the player's own click in each terminal: the type only, one click for one. */
class TerminalClicksTest {
	/** The terminals where a middle click counts like the normal one and is sent with "Middle click" on. */
	private static final Terminals.Kind[] MIDDLE = {Terminals.Kind.PANES, Terminals.Kind.NUMBERS, Terminals.Kind.STARTS_WITH, Terminals.Kind.SELECT,
		Terminals.Kind.MELODY};
	private static final int CHEST = 54;

	@Test
	void middleClickInEveryTerminalButTheColorOne() {
		for (Terminals.Kind kind : MIDDLE) {
			assertEquals(TerminalClicks.Click.MIDDLE, TerminalClicks.of(kind, ScreenInput.LEFT, true), kind.name());
			assertEquals(TerminalClicks.Click.MIDDLE, TerminalClicks.of(kind, ScreenInput.RIGHT, true), kind.name());
			assertEquals(TerminalClicks.Click.MIDDLE, TerminalClicks.of(kind, ScreenInput.MIDDLE, true), kind.name());
		}
	}

	@Test
	void theColorTerminalKeepsLeftAndRight() {
		for (boolean middle : new boolean[] {true, false}) {
			assertEquals(TerminalClicks.Click.LEFT, TerminalClicks.of(Terminals.Kind.RUBIX, ScreenInput.LEFT, middle));
			assertEquals(TerminalClicks.Click.RIGHT, TerminalClicks.of(Terminals.Kind.RUBIX, ScreenInput.RIGHT, middle));
		}
	}

	@Test
	void normalClicksWithTheSettingOff() {
		for (Terminals.Kind kind : Terminals.Kind.values()) {
			assertEquals(TerminalClicks.Click.LEFT, TerminalClicks.of(kind, ScreenInput.LEFT, false), kind.name());
			assertEquals(TerminalClicks.Click.RIGHT, TerminalClicks.of(kind, ScreenInput.RIGHT, false), kind.name());
		}
	}

	/** A press of the middle button is the button the player used: a middle click, in every terminal, with the setting on or off (it was a left click with it off). */
	@Test
	void theMiddleButtonIsAlwaysTheMiddleClickItIs() {
		for (Terminals.Kind kind : Terminals.Kind.values()) {
			for (boolean middle : new boolean[] {true, false}) {
				assertEquals(TerminalClicks.Click.MIDDLE, TerminalClicks.of(kind, ScreenInput.MIDDLE, middle), kind.name() + " " + middle);
			}
		}
	}

	/** Never a click the player did not make: no left or right click from the middle button, no middle click from the color terminal's left or right. */
	@Test
	void noClickTurnsIntoAnotherDirection() {
		for (Terminals.Kind kind : Terminals.Kind.values()) {
			for (boolean middle : new boolean[] {true, false}) {
				TerminalClicks.Click left = TerminalClicks.of(kind, ScreenInput.LEFT, middle);
				TerminalClicks.Click right = TerminalClicks.of(kind, ScreenInput.RIGHT, middle);
				// a left press never goes out as a right click, a right press never as a left click
				assertNotEquals(TerminalClicks.Click.RIGHT, left, kind.name());
				assertNotEquals(TerminalClicks.Click.LEFT, right, kind.name());
			}
		}
	}

	@Test
	void sideButtonsSendNothing() {
		for (Terminals.Kind kind : Terminals.Kind.values()) {
			assertNull(TerminalClicks.of(kind, ScreenInput.BACK, true));
			assertNull(TerminalClicks.of(kind, ScreenInput.FORWARD, false));
		}
	}

	@Test
	void theButtonsTheServerGets() {
		assertEquals(0, TerminalClicks.Click.LEFT.button);
		assertEquals(1, TerminalClicks.Click.RIGHT.button);
		assertEquals(MenuClicks.PICK_BLOCK_BUTTON, TerminalClicks.Click.MIDDLE.button);
	}

	/** The melody with the second row's pane in the marked column (slot 3): its button 16 is right now, the third row's button 25 is not. */
	private static Terminals.Solution melodyNow() {
		List<Terminals.Cell> cells = List.of(new Terminals.Cell(3, "magenta_stained_glass_pane", 1, "", false),
			new Terminals.Cell(12, "lime_stained_glass_pane", 1, "", false), new Terminals.Cell(16, "lime_terracotta", 1, "", false),
			new Terminals.Cell(23, "lime_stained_glass_pane", 1, "", false), new Terminals.Cell(25, "red_terracotta", 1, "", false));
		return Terminals.solve(Terminals.Kind.MELODY, "Click the button on time!", cells, Set.of(), Terminals.RubixMode.FEWEST, null);
	}

	/** The melody's three buttons take a click whenever the player clicks (its timing is the player's); none of its other cells takes one. */
	@Test
	void melodyOnlyItsThreeButtonsTakeAClick() {
		for (Terminals.Solution solution : new Terminals.Solution[] {melodyNow(), Terminals.Solution.NONE}) {
			for (int slot = 0; slot < CHEST; slot++) {
				boolean button = slot == 16 || slot == 25 || slot == 34;
				assertEquals(button, TerminalClicks.gridTakes(Terminals.Kind.MELODY, solution, slot), "grid, slot " + slot);
				// on the game's menu the same, as the legit Odin does it: every other slot of the melody is held back
				assertEquals(!button, TerminalClicks.melodyHolds(slot, CHEST), "game's menu, slot " + slot);
			}
		}
		// the player's inventory below the menu is not the melody's
		assertFalse(TerminalClicks.melodyHolds(CHEST + 3, CHEST));
		assertFalse(TerminalClicks.melodyHolds(-999, CHEST));
		// and a click on a button goes out as the player's own click, one for one
		assertEquals(TerminalClicks.Click.MIDDLE, TerminalClicks.of(Terminals.Kind.MELODY, ScreenInput.LEFT, true));
		assertEquals(TerminalClicks.Click.LEFT, TerminalClicks.of(Terminals.Kind.MELODY, ScreenInput.LEFT, false));
	}

	@Test
	void theGridTakesOnlyTheAnswer() {
		Terminals.Solution numbers = new Terminals.Solution(List.of(11, 10, 13), List.of(1, 1, 1));
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, numbers, 11), "the next number");
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, numbers, 10), "a later number");
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, numbers, 12), "no answer");
		Terminals.Solution panes = new Terminals.Solution(List.of(11, 13), List.of(1, 1));
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.PANES, panes, 13));
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.PANES, panes, 12));
		Terminals.Solution rubix = new Terminals.Solution(List.of(12), List.of(-2));
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.RUBIX, rubix, 12));
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.RUBIX, rubix, 13));
	}

	/** First-click protection's guard on the finishing click: Odin's 350 ms, only the last click the answer needs, only with protection on. */
	@Test
	void theFinishingClickWaitsOutTheFirstMoment() {
		long opened = 10_000;
		Terminals.Solution lastOne = new Terminals.Solution(List.of(11), List.of(1));
		Terminals.Solution two = new Terminals.Solution(List.of(11, 12), List.of(1, 1));
		// the last click: held back until 350 ms after the terminal opened, then let through
		assertTrue(TerminalClicks.heldAtFinish(true, Terminals.Kind.PANES, lastOne, 11, opened, opened));
		assertTrue(TerminalClicks.heldAtFinish(true, Terminals.Kind.PANES, lastOne, 11, opened, opened + 349));
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.PANES, lastOne, 11, opened, opened + TerminalClicks.FINISH_GUARD_MILLIS));
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.PANES, lastOne, 11, opened, opened + 5_000));
		// not the finishing click: two left, or a slot that is no answer
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.PANES, two, 11, opened, opened + 10));
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.PANES, lastOne, 12, opened, opened + 10));
		// first-click protection off: nothing
		assertFalse(TerminalClicks.heldAtFinish(false, Terminals.Kind.PANES, lastOne, 11, opened, opened + 10));
		// the color terminal counts clicks, not panes: one pane needing two clicks is not finished by one
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.RUBIX, new Terminals.Solution(List.of(12), List.of(-2)), 12, opened, opened + 10));
		assertTrue(TerminalClicks.heldAtFinish(true, Terminals.Kind.RUBIX, new Terminals.Solution(List.of(12), List.of(-1)), 12, opened, opened + 10));
		// the melody: its last lane's button (slot 34), as Odin does, whatever the moment; its other buttons are not held
		assertTrue(TerminalClicks.heldAtFinish(true, Terminals.Kind.MELODY, melodyNow(), 34, opened, opened + 100));
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.MELODY, melodyNow(), 16, opened, opened + 100));
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.MELODY, melodyNow(), 34, opened, opened + 400));
	}

	/** With clicks on their way counted, the click after them can be the finishing one (Odin's prediction does the same). */
	@Test
	void theFinishingClickCountsTheClicksOnTheirWay() {
		long opened = 10_000;
		Terminals.Solution numbers = new Terminals.Solution(List.of(11, 10), List.of(1, 1));
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		onTheWay.sent(11, new Terminals.Cell(11, "red_stained_glass_pane", 1, "1", false), opened + 50);
		Terminals.Solution predicted = onTheWay.apply(numbers);
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, predicted, 10), "the number after the one on its way is the next");
		assertTrue(TerminalClicks.heldAtFinish(true, Terminals.Kind.NUMBERS, predicted, 10, opened, opened + 100));
		assertFalse(TerminalClicks.heldAtFinish(true, Terminals.Kind.NUMBERS, predicted, 10, opened, opened + 400));
	}

	/** Only a click the game's menu sends is on its way: the middle button sends nothing there (out of Creative), so the next left click is no second one. */
	@Test
	void onlyAClickTheMenuSendsIsOnItsWay() {
		assertTrue(TerminalClicks.gameSends(ScreenInput.LEFT, false));
		assertTrue(TerminalClicks.gameSends(ScreenInput.RIGHT, false));
		assertFalse(TerminalClicks.gameSends(ScreenInput.MIDDLE, false));
		assertTrue(TerminalClicks.gameSends(ScreenInput.MIDDLE, true), "in Creative the middle button copies the item: a click goes out");
		assertFalse(TerminalClicks.gameSends(ScreenInput.BACK, false));
		assertFalse(TerminalClicks.gameSends(ScreenInput.FORWARD, true));
	}
}
