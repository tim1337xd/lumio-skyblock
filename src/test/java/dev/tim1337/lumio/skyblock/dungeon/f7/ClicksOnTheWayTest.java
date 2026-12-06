package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Clicks on their way (Odin's client prediction and its 600 ms resolve timeout): a cell whose click went out takes no second press until the
 * menu changes it or 600 ms pass; nothing is ever kept to be sent later. The clock is the test's own.
 */
class ClicksOnTheWayTest {
	private static final long START = 50_000;

	private static Terminals.Cell pane(int slot, String color) {
		return new Terminals.Cell(slot, color + "_stained_glass_pane", 1, "", false);
	}

	private static Terminals.Cell number(int slot, String color, int count) {
		return new Terminals.Cell(slot, color + "_stained_glass_pane", count, String.valueOf(count), false);
	}

	@Test
	void aSecondPressOnACellOnItsWayIsNotTaken() {
		List<Terminals.Cell> before = List.of(pane(11, "red"), pane(12, "red"));
		Terminals.Solution solution = Terminals.solve(Terminals.Kind.PANES, "Correct all the panes!", before, Set.of(), Terminals.RubixMode.FEWEST, null);
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.PANES, onTheWay.apply(solution), 11), "the first press");
		onTheWay.sent(11, before.get(0), START);
		Terminals.Solution predicted = onTheWay.apply(solution);
		assertTrue(onTheWay.covers(11, predicted), "on its way");
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.PANES, predicted, 11), "a second press on it");
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.PANES, predicted, 12), "another cell of the answer");
		assertFalse(onTheWay.covers(12, predicted));
		// the menu has not changed the slot yet: still on its way, at 599 ms too
		assertFalse(onTheWay.arrived(before));
		assertFalse(onTheWay.expire(START + ClicksOnTheWay.TIMEOUT_MILLIS - 1));
		assertTrue(onTheWay.covers(11, onTheWay.apply(solution)));
	}

	@Test
	void theMenuShowingTheClickEndsIt() {
		List<Terminals.Cell> before = List.of(pane(11, "red"), pane(12, "red"));
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		onTheWay.sent(11, before.get(0), START);
		// another slot changed: this click is still on its way
		assertFalse(onTheWay.arrived(List.of(pane(11, "red"), pane(12, "lime"))));
		assertEquals(1, onTheWay.at(11));
		// its slot changed: arrived; the menu's new solution decides from here
		assertTrue(onTheWay.arrived(List.of(pane(11, "lime"), pane(12, "lime"))));
		assertEquals(0, onTheWay.at(11));
		assertTrue(onTheWay.isEmpty());
	}

	@Test
	void afterTheTimeoutTheMenuCountsAsItIs() {
		List<Terminals.Cell> before = List.of(pane(11, "red"));
		Terminals.Solution solution = new Terminals.Solution(List.of(11), List.of(1));
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		onTheWay.sent(11, before.get(0), START);
		assertTrue(onTheWay.expire(START + ClicksOnTheWay.TIMEOUT_MILLIS));
		assertEquals(600, ClicksOnTheWay.TIMEOUT_MILLIS, "Odin's resolve timeout");
		// the server never showed it: the cell takes a click again (the player's next one, nothing was kept to be sent)
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.PANES, onTheWay.apply(solution), 11));
		assertFalse(onTheWay.covers(11, onTheWay.apply(solution)));
	}

	@Test
	void theOrderTerminalsNextNumberIsTheOneAfterThoseOnTheirWay() {
		List<Terminals.Cell> cells = List.of(number(10, "red", 2), number(11, "red", 1), number(13, "red", 3));
		Terminals.Solution solution = Terminals.solve(Terminals.Kind.NUMBERS, "Click in order!", cells, Set.of(), Terminals.RubixMode.FEWEST, null);
		assertEquals(List.of(11, 10, 13), solution.order());
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		onTheWay.sent(11, cells.get(1), START);
		Terminals.Solution predicted = onTheWay.apply(solution);
		assertEquals(List.of(10, 13), predicted.order());
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, predicted, 11), "the number on its way");
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, predicted, 10), "the number after it");
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.NUMBERS, predicted, 13), "a later one");
	}

	/** A pane of the color terminal that needs two clicks takes the second while the first is on its way, but not a third. */
	@Test
	void theColorTerminalCountsClicksPerPane() {
		Terminals.Cell blue = pane(12, "blue");
		Terminals.Solution solution = new Terminals.Solution(List.of(12), List.of(-2));
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		onTheWay.sent(12, blue, START);
		Terminals.Solution predicted = onTheWay.apply(solution);
		assertEquals(-1, predicted.clicksAt(12), "one right click left, the direction kept");
		assertTrue(TerminalClicks.gridTakes(Terminals.Kind.RUBIX, predicted, 12));
		onTheWay.sent(12, blue, START + 20);
		predicted = onTheWay.apply(solution);
		assertFalse(TerminalClicks.gridTakes(Terminals.Kind.RUBIX, predicted, 12), "a third press");
		assertTrue(onTheWay.covers(12, predicted));
		// the menu shows the first click (blue turned green): one of the two has arrived, the other is still on its way
		assertTrue(onTheWay.arrived(List.of(pane(12, "green"))));
		assertEquals(1, onTheWay.at(12));
		// and the second, when the pane changes again
		assertTrue(onTheWay.arrived(List.of(pane(12, "yellow"))));
		assertEquals(0, onTheWay.at(12));
	}

	@Test
	void eachClickHasItsOwnTimeout() {
		ClicksOnTheWay onTheWay = new ClicksOnTheWay();
		onTheWay.sent(11, pane(11, "red"), START);
		onTheWay.sent(12, pane(12, "red"), START + 300);
		assertTrue(onTheWay.expire(START + 650));
		assertEquals(0, onTheWay.at(11));
		assertEquals(1, onTheWay.at(12));
		assertTrue(onTheWay.expire(START + 900));
		assertTrue(onTheWay.isEmpty());
		onTheWay.sent(11, pane(11, "red"), START);
		onTheWay.clear();
		assertTrue(onTheWay.isEmpty(), "a new menu forgets them");
	}
}
