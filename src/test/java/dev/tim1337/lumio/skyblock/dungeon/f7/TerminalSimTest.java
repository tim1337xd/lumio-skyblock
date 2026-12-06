package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.experimental.util.ScreenInput;

import org.junit.jupiter.api.Test;

import java.util.Random;

/** The practice terminals can be solved by following the solver, one click at a time, and wrong clicks change nothing. */
class TerminalSimTest {
	/** How many steps of time the melody's pane may take to reach its column (it moves there and back over five columns). */
	private static final int MELODY_MOST_STEPS = 10;

	@Test
	void everyKindSolvesByTheSolver() {
		for (boolean middle : new boolean[] {true, false}) {
			for (long seed = 0; seed < 30; seed++) {
				for (Terminals.Kind kind : TerminalSim.KINDS) {
					TerminalSim sim = TerminalSim.create(kind, new Random(seed));
					int guard = 0;
					while (!sim.solved() && guard++ < 200) {
						int steps = 0;
						while (sim.solution().isEmpty() && steps++ < MELODY_MOST_STEPS) {
							sim.step();
						}
						Terminals.Solution solution = sim.solution();
						int slot = solution.order().getFirst();
						// the click the solver sends for the player's left or right click, as chosen by "Middle click"
						int button = solution.clicksAt(slot) < 0 ? ScreenInput.RIGHT : ScreenInput.LEFT;
						sim.click(slot, TerminalClicks.of(kind, button, middle));
					}
					assertTrue(sim.solved(), kind + " seed " + seed + " middle " + middle);
				}
			}
		}
	}

	@Test
	void wrongNumberDoesNothing() {
		TerminalSim sim = TerminalSim.create(Terminals.Kind.NUMBERS, new Random(3));
		int second = sim.solution().order().get(1);
		sim.click(second, TerminalClicks.Click.LEFT);
		assertTrue(sim.solution().order().contains(second));
		assertFalse(sim.solved());
	}

	@Test
	void melodyButtonCountsOnlyWhileThePaneIsInTheColumn() {
		TerminalSim sim = TerminalSim.create(Terminals.Kind.MELODY, new Random(5));
		int column = Terminals.melodyColumn(sim.cells());
		// the pane starts at the left: unless the column is there too, the lane's button does nothing yet
		int steps = 0;
		while (!sim.solution().isEmpty() && steps++ < MELODY_MOST_STEPS) {
			sim.step();
		}
		int button = 9 + 7;
		sim.click(button, TerminalClicks.Click.MIDDLE);
		assertEquals(column, Terminals.melodyColumn(sim.cells()));
		assertFalse(sim.solved());
		while (sim.solution().isEmpty()) {
			sim.step();
		}
		sim.click(button, TerminalClicks.Click.MIDDLE);
		// the next lane is played now: its button is lit
		assertEquals("lime_terracotta", sim.cells().get(2 * 9 + 7).item());
	}
}
