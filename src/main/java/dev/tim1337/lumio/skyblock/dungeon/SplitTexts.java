package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The texts of the Splits panel's rows as drawn last, by row: a time ("1:12.05") or a "vs. best" cell is made anew only when what it shows changed.
 * The finished rows stand still, so per frame only the running row and the total make new texts. As many rows as the panel has (a few dozen at
 * most); plain logic, tested without the game.
 */
final class SplitTexts {
	private long[] millis = new long[0];
	private String[] times = new String[0];
	private long[] values = new long[0];
	private long[] against = new long[0];
	private boolean[] started = new boolean[0];
	private boolean[] done = new boolean[0];
	private SplitBests.Cell[] cells = new SplitBests.Cell[0];

	/** @return {@link DungeonSplits#time} of a row's time, the same text as long as the time stays */
	String time(int row, long rowMillis) {
		fit(row);
		if (times[row] == null || millis[row] != rowMillis) {
			millis[row] = rowMillis;
			times[row] = DungeonSplits.time(rowMillis);
		}
		return times[row];
	}

	/** @return {@link SplitBests#cell} of a row, the same cell as long as what it is made from stays */
	SplitBests.Cell cell(int row, long value, long best, boolean rowStarted, boolean rowDone) {
		fit(row);
		if (cells[row] == null || values[row] != value || against[row] != best || started[row] != rowStarted || done[row] != rowDone) {
			values[row] = value;
			against[row] = best;
			started[row] = rowStarted;
			done[row] = rowDone;
			cells[row] = SplitBests.cell(value, best, rowStarted, rowDone);
		}
		return cells[row];
	}

	private void fit(int row) {
		if (row < times.length) {
			return;
		}
		int size = row + 1;
		millis = java.util.Arrays.copyOf(millis, size);
		times = java.util.Arrays.copyOf(times, size);
		values = java.util.Arrays.copyOf(values, size);
		against = java.util.Arrays.copyOf(against, size);
		started = java.util.Arrays.copyOf(started, size);
		done = java.util.Arrays.copyOf(done, size);
		cells = java.util.Arrays.copyOf(cells, size);
	}
}
