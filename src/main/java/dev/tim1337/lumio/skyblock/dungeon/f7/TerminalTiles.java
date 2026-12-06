package dev.tim1337.lumio.skyblock.dungeon.f7;

import java.util.Arrays;
import java.util.List;

/**
 * A solved terminal as plain tiles instead of items: what each slot shows, from the menu's cells and the solution. The same meaning in all six
 * terminals: green is the slot to click (where the order matters, the next one), a dimmer green one to click later, gray one done or not part of
 * the solution, red one not to click where such a click costs something. Where the color is not enough a short mark stands on the tile: the place
 * in the order terminal's order, the clicks still needed in the color terminal with the sign of their direction. Plain logic, tested without the
 * game.
 */
public final class TerminalTiles {
	/** What a tile means. */
	public enum State {
		/** Click this (in the order terminal: the next one). */
		NEXT,
		/** To click later; in the melody, the column to hit. */
		LATER,
		/** Done, or not part of the solution. */
		DONE,
		/** Wrong: a click here costs (the melody's button while its pane is not in the column). */
		WRONG,
		/** The menu's frame or an empty slot: no tile of its own. */
		EMPTY
	}

	/**
	 * One slot's tile.
	 *
	 * @param mark the text on it, or null
	 */
	public record Tile(State state, String mark) {
		static final Tile EMPTY = new Tile(State.EMPTY, null);
		static final Tile NEXT = new Tile(State.NEXT, null);
		static final Tile LATER = new Tile(State.LATER, null);
		static final Tile DONE = new Tile(State.DONE, null);
		static final Tile WRONG = new Tile(State.WRONG, null);
	}

	/** How many of the order terminal's next tiles carry their place in the order. */
	static final int ORDER_MARKS = 3;
	/** The marks of the color terminal's two directions: left clicks turn forward, right clicks back. */
	static final String FORWARD = "+";
	static final String BACK = "-";
	private static final int ROW = 9;
	private static final String PANE = "_stained_glass_pane";
	private static final String FILLER = "black" + PANE;
	private static final String MELODY_COLUMN = "magenta" + PANE;
	private static final String MELODY_MOVER = "lime" + PANE;

	private TerminalTiles() {
	}

	/**
	 * @param cells    the menu's cells; slots without a cell are empty
	 * @param solution the solution of these cells ({@link Terminals#solve})
	 * @param slots    how many slots the terminal has
	 * @return the tile of every slot, by its index
	 */
	public static Tile[] of(Terminals.Kind kind, List<Terminals.Cell> cells, Terminals.Solution solution, int slots) {
		Tile[] tiles = new Tile[slots];
		Arrays.fill(tiles, Tile.EMPTY);
		Melody melody = kind == Terminals.Kind.MELODY ? Melody.of(cells) : null;
		for (Terminals.Cell cell : cells) {
			if (cell.slot() >= 0 && cell.slot() < slots && !cell.item().equals(FILLER)) {
				tiles[cell.slot()] = tile(kind, cell, solution, melody);
			}
		}
		return tiles;
	}

	private static Tile tile(Terminals.Kind kind, Terminals.Cell cell, Terminals.Solution solution, Melody melody) {
		int place = solution.place(cell.slot());
		return switch (kind) {
			case NUMBERS -> place < 0 ? Tile.DONE : new Tile(place == 0 ? State.NEXT : State.LATER, place < ORDER_MARKS ? String.valueOf(place + 1) : null);
			case RUBIX -> rubix(cell, solution);
			case MELODY -> melody.tile(cell, place);
			default -> place < 0 ? Tile.DONE : Tile.NEXT;
		};
	}

	private static Tile rubix(Terminals.Cell cell, Terminals.Solution solution) {
		if (!cell.item().endsWith(PANE)) {
			return Tile.EMPTY;
		}
		int clicks = solution.clicksAt(cell.slot());
		if (clicks == 0) {
			return Tile.DONE;
		}
		return new Tile(State.NEXT, (clicks > 0 ? FORWARD : BACK) + Math.abs(clicks));
	}

	/** The melody's layout: the marked column, and the row and column of the moving pane. */
	private record Melody(int column, int moverRow, int moverColumn) {
		static Melody of(List<Terminals.Cell> cells) {
			int row = -1;
			int column = -1;
			for (Terminals.Cell cell : cells) {
				if (cell.item().equals(MELODY_MOVER)) {
					row = cell.slot() / ROW;
					column = cell.slot() % ROW;
				}
			}
			return new Melody(Terminals.melodyColumn(cells), row, column);
		}

		Tile tile(Terminals.Cell cell, int place) {
			int row = cell.slot() / ROW;
			int column = cell.slot() % ROW;
			if (Terminals.melodyButton(cell.item())) {
				// only the button of the moving pane's row can be hit; it is right only while its pane stands in the column
				if (row != moverRow) {
					return Tile.DONE;
				}
				return place >= 0 ? Tile.NEXT : Tile.WRONG;
			}
			if (cell.item().equals(MELODY_MOVER)) {
				return this.column >= 0 && column == this.column ? Tile.NEXT : Tile.DONE;
			}
			return this.column >= 0 && column == this.column ? Tile.LATER : Tile.EMPTY;
		}
	}
}
