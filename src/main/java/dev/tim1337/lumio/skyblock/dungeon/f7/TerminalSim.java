package dev.tim1337.lumio.skyblock.dungeon.f7;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * An offline terminal for practice: made up here, with the same rules the server's terminals follow, and clicked only on the player's screen.
 * Nothing of it ever reaches a server. Plain logic, tested without the game.
 */
public final class TerminalSim {
	/** The terminals that can be practised: all six. */
	public static final List<Terminals.Kind> KINDS = List.of(Terminals.Kind.PANES, Terminals.Kind.NUMBERS, Terminals.Kind.RUBIX, Terminals.Kind.STARTS_WITH,
		Terminals.Kind.SELECT, Terminals.Kind.MELODY);
	private static final int ROW = 9;
	private static final String PANE = "_stained_glass_pane";
	private static final String FILLER = "black" + PANE;
	private static final String[][] ITEMS = {{"apple", "Apple"}, {"arrow", "Arrow"}, {"bone", "Bone"}, {"bread", "Bread"}, {"book", "Book"},
		{"carrot", "Carrot"}, {"coal", "Coal"}, {"cookie", "Cookie"}, {"diamond", "Diamond"}, {"egg", "Egg"}, {"emerald", "Emerald"},
		{"feather", "Feather"}, {"flint", "Flint"}, {"gold_ingot", "Gold Ingot"}, {"iron_ingot", "Iron Ingot"}, {"leather", "Leather"},
		{"melon_slice", "Melon Slice"}, {"paper", "Paper"}, {"potato", "Potato"}, {"redstone", "Redstone Dust"}, {"stick", "Stick"},
		{"sugar", "Sugar"}, {"string", "String"}, {"wheat", "Wheat"}};
	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple",
		"blue", "brown", "green", "red", "black"};
	private static final String[] COLORED = {"_wool", "_stained_glass", "_dye", "_concrete"};
	private static final int MOST_NUMBERS = 14;
	/** The melody: its rows (the column's marks above and below, the three lanes between), the lanes' columns and the buttons' column. */
	private static final int MELODY_ROWS = 5;
	private static final int MELODY_FIRST_LANE = 1;
	private static final int MELODY_LAST_LANE = 3;
	private static final int MELODY_LEFT = 1;
	private static final int MELODY_RIGHT = 5;
	private static final int MELODY_BUTTON = 7;

	private final Terminals.Kind kind;
	private final String title;
	private final int rows;
	private final List<Terminals.Cell> cells;
	/** The melody's state: the lane being played, the column to hit, and where its moving pane stands and goes. */
	private Random random;
	private int lane;
	private int column;
	private int mover;
	private int direction;

	private TerminalSim(Terminals.Kind kind, String title, int rows, List<Terminals.Cell> cells) {
		this.kind = kind;
		this.title = title;
		this.rows = rows;
		this.cells = cells;
	}

	/** @return a new terminal of a kind, with its inner area filled at random and the frame around it */
	public static TerminalSim create(Terminals.Kind kind, Random random) {
		return switch (kind) {
			case PANES -> area(kind, kind.title(), 5, 1, 2, 3, 5, random, slot -> pane(slot, random.nextInt(3) == 0 ? "lime" : "red"));
			case NUMBERS -> numbers(random);
			case RUBIX -> area(kind, kind.title(), 5, 1, 3, 3, 3, random,
				slot -> pane(slot, Terminals.RUBIX_ORDER.get(random.nextInt(Terminals.RUBIX_ORDER.size()))));
			case STARTS_WITH -> startsWith(random);
			case SELECT -> select(random);
			case MELODY -> melody(random);
		};
	}

	private interface Filler {
		Terminals.Cell cell(int slot);
	}

	private static TerminalSim area(Terminals.Kind kind, String title, int rows, int top, int left, int height, int width, Random random, Filler filler) {
		List<Terminals.Cell> cells = new ArrayList<>();
		for (int slot = 0; slot < rows * ROW; slot++) {
			int row = slot / ROW;
			int column = slot % ROW;
			boolean inside = row >= top && row < top + height && column >= left && column < left + width;
			cells.add(inside ? filler.cell(slot) : pane(slot, "black"));
		}
		return new TerminalSim(kind, title, rows, cells);
	}

	private static Terminals.Cell pane(int slot, String color) {
		return new Terminals.Cell(slot, color + PANE, 1, "", false);
	}

	private static TerminalSim numbers(Random random) {
		List<Integer> numbers = new ArrayList<>();
		for (int i = 1; i <= MOST_NUMBERS; i++) {
			numbers.add(i);
		}
		Collections.shuffle(numbers, random);
		int[] next = {0};
		return area(Terminals.Kind.NUMBERS, Terminals.Kind.NUMBERS.title(), 4, 1, 1, 2, 7, random, slot -> {
			int number = numbers.get(next[0]++);
			return new Terminals.Cell(slot, "red" + PANE, number, String.valueOf(number), false);
		});
	}

	private static TerminalSim startsWith(Random random) {
		String[] pick = ITEMS[random.nextInt(ITEMS.length)];
		String letter = pick[1].substring(0, 1).toUpperCase(Locale.ROOT);
		return area(Terminals.Kind.STARTS_WITH, "What starts with: '" + letter + "'?", 5, 1, 1, 3, 7, random, slot -> {
			String[] item = ITEMS[random.nextInt(ITEMS.length)];
			return new Terminals.Cell(slot, item[0], 1, item[1], false);
		});
	}

	private static TerminalSim select(Random random) {
		String target = COLORS[random.nextInt(COLORS.length)];
		String title = "Select all the " + target.replace('_', ' ').toUpperCase(Locale.ROOT) + " items!";
		return area(Terminals.Kind.SELECT, title, 6, 1, 1, 4, 7, random, slot -> {
			String color = random.nextInt(4) == 0 ? target : COLORS[random.nextInt(COLORS.length)];
			String suffix = COLORED[random.nextInt(COLORED.length)];
			return new Terminals.Cell(slot, color + suffix, 1, nameOf(color, suffix), false);
		});
	}

	private static TerminalSim melody(Random random) {
		List<Terminals.Cell> cells = new ArrayList<>();
		for (int slot = 0; slot < MELODY_ROWS * ROW; slot++) {
			cells.add(pane(slot, "black"));
		}
		TerminalSim sim = new TerminalSim(Terminals.Kind.MELODY, Terminals.Kind.MELODY.title(), MELODY_ROWS, cells);
		sim.random = random;
		sim.lane = MELODY_FIRST_LANE;
		sim.newLane();
		return sim;
	}

	/** The melody moves on to its lane: a new column to hit, the pane back at the left. */
	private void newLane() {
		column = MELODY_LEFT + random.nextInt(MELODY_RIGHT - MELODY_LEFT + 1);
		mover = MELODY_LEFT;
		direction = 1;
		layMelody();
	}

	/** Lays the melody's items out: the column's marks, the lanes (the played one with its moving pane) and the buttons. */
	private void layMelody() {
		boolean done = solved();
		for (int slot = 0; slot < cells.size(); slot++) {
			int row = slot / ROW;
			int at = slot % ROW;
			String item;
			if (row < MELODY_FIRST_LANE || row > MELODY_LAST_LANE) {
				item = at == column && !done ? "magenta" + PANE : FILLER;
			} else if (at == MELODY_BUTTON) {
				item = row == lane ? "lime_terracotta" : "red_terracotta";
			} else if (at < MELODY_LEFT || at > MELODY_RIGHT) {
				item = FILLER;
			} else if (row != lane) {
				item = "white" + PANE;
			} else {
				item = at == mover ? "lime" + PANE : "red" + PANE;
			}
			cells.set(slot, new Terminals.Cell(slot, item, 1, "", false));
		}
	}

	/** One step of time: the melody's pane moves one column, turning at the lane's ends. Nothing for the other terminals. */
	public void step() {
		if (kind != Terminals.Kind.MELODY || solved()) {
			return;
		}
		if (mover + direction < MELODY_LEFT || mover + direction > MELODY_RIGHT) {
			direction = -direction;
		}
		mover += direction;
		layMelody();
	}

	private static String nameOf(String color, String suffix) {
		StringBuilder name = new StringBuilder();
		for (String word : (color + suffix).split("_")) {
			if (!word.isEmpty()) {
				name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return name.toString();
	}

	/**
	 * One click of the player on a slot, with the terminal's own rules: a wrong click changes nothing. A middle click counts as a left click, as
	 * on Hypixel's terminals.
	 */
	public void click(int slot, TerminalClicks.Click click) {
		if (slot < 0 || slot >= cells.size()) {
			return;
		}
		boolean right = click == TerminalClicks.Click.RIGHT;
		if (kind == Terminals.Kind.MELODY) {
			// the button of the played lane, while its pane stands in the column
			if (!solved() && slot == lane * ROW + MELODY_BUTTON && mover == column) {
				lane++;
				if (solved()) {
					layMelody();
				} else {
					newLane();
				}
			}
			return;
		}
		Terminals.Cell cell = cells.get(slot);
		if (cell.item().equals(FILLER)) {
			return;
		}
		Terminals.Solution solution = solution();
		Terminals.Cell changed = switch (kind) {
			case PANES -> pane(slot, cell.item().equals("red" + PANE) ? "lime" : "red");
			case NUMBERS -> solution.place(slot) == 0 ? new Terminals.Cell(slot, "lime" + PANE, cell.count(), cell.name(), false) : null;
			case RUBIX -> rubixTurn(cell, right);
			default -> solution.place(slot) >= 0 ? new Terminals.Cell(slot, cell.item(), cell.count(), cell.name(), true) : null;
		};
		if (changed != null) {
			cells.set(slot, changed);
		}
	}

	private static Terminals.Cell rubixTurn(Terminals.Cell cell, boolean right) {
		String color = cell.item().substring(0, cell.item().length() - PANE.length());
		int index = Terminals.RUBIX_ORDER.indexOf(color);
		if (index < 0) {
			return null;
		}
		int size = Terminals.RUBIX_ORDER.size();
		return pane(cell.slot(), Terminals.RUBIX_ORDER.get(Math.floorMod(index + (right ? -1 : 1), size)));
	}

	/** @return what is left to click (the color terminal toward the color with the fewest clicks) */
	public Terminals.Solution solution() {
		return Terminals.solve(kind, title, cells, Set.of(), Terminals.RubixMode.FEWEST, null);
	}

	/** @return whether the terminal is done (the color terminal: all one color; the melody: every lane played) */
	public boolean solved() {
		return kind == Terminals.Kind.MELODY ? lane > MELODY_LAST_LANE : solution().isEmpty();
	}

	public Terminals.Kind kind() {
		return kind;
	}

	public String title() {
		return title;
	}

	public int rows() {
		return rows;
	}

	public List<Terminals.Cell> cells() {
		return cells;
	}
}
