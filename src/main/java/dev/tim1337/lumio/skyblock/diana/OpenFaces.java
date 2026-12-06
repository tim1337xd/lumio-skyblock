package dev.tim1337.lumio.skyblock.diana;

import java.util.Arrays;

/**
 * Which parts of a block a click can still hit while a dying mob is in the way, for {@link DianaOpenParts}: every face turned to the eye as a grid of
 * {@link #CELLS} × {@link #CELLS} cells (a texture's pixels), each judged by the straight line from the eye to its middle, the way the game finds
 * what a click hits: the first box on the line takes it, also one around the eye. Only looked at, nothing here changes a click. Plain logic, tested
 * without the game; nothing is allocated once its arrays have grown.
 */
final class OpenFaces {
	/** Cells along a face's side. */
	static final int CELLS = 16;
	/** Two faces per axis: the one on its low side, then the one on its high side. */
	static final int FACES = 6;
	/** A rectangle of open cells in {@link #rects}: face, first row, row after the last, first column, column after the last. */
	static final int RECT_VALUES = 5;
	private static final int AXES = 3;
	private static final int BOX_VALUES = 6;
	/** A box the line only reaches at its very end (the block beside, level with the face) is not in the way. */
	private static final double LINE_END = 1.0 - 1.0e-6;
	/** A face seen this flat, in blocks from its plane, shows nothing to hit. */
	private static final double LEAST_FRONT = 1.0e-3;

	/** Boxes in the world, as plain numbers (the low corner, then the high one), kept and filled anew. */
	static final class Boxes {
		private double[] values = new double[8 * BOX_VALUES];
		private int count;

		void clear() {
			count = 0;
		}

		int count() {
			return count;
		}

		void add(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
			int at = count * BOX_VALUES;
			if (at == values.length) {
				values = Arrays.copyOf(values, 2 * at);
			}
			values[at] = minX;
			values[at + 1] = minY;
			values[at + 2] = minZ;
			values[at + 3] = maxX;
			values[at + 4] = maxY;
			values[at + 5] = maxZ;
			count++;
		}
	}

	/** One bit per column, for each face's rows: what a click can hit, and what only the dying mobs keep it from. */
	private final int[] open = new int[FACES * CELLS];
	private final int[] covered = new int[FACES * CELLS];
	private final int[] left = new int[CELLS];
	private int[] rects = new int[16 * RECT_VALUES];
	private int rectCount;
	private boolean hidden;
	/** The boxes that can stand between the eye and the face looked at: indexes into the boxes given. */
	private int[] between = new int[16];
	private final double[] eye = new double[AXES];
	private final double[] target = new double[AXES];

	/**
	 * Looks at a block from the eye.
	 *
	 * @param block  the block's place
	 * @param reach  how far the player can hit a block, in blocks
	 * @param dying  the dying mobs' boxes, as the game picks them
	 * @param others whatever else takes a click on its way: the blocks around, other mobs
	 * @return whether a dying mob keeps the player from a part of the block that could be hit without it; what is left is then in {@link #rects}
	 */
	boolean look(int[] block, double eyeX, double eyeY, double eyeZ, double reach, Boxes dying, Boxes others) {
		eye[0] = eyeX;
		eye[1] = eyeY;
		eye[2] = eyeZ;
		rectCount = 0;
		hidden = false;
		if (!behind(block, reach, dying)) {
			return false;
		}
		boolean hides = false;
		for (int face = 0; face < FACES; face++) {
			int near = between(block, face, others);
			for (int row = 0; row < CELLS; row++) {
				int at = face * CELLS + row;
				for (int cells = open[at] | covered[at]; cells != 0; cells &= cells - 1) {
					int column = Integer.numberOfTrailingZeros(cells);
					aim(block, face, row, column);
					if (met(others, near)) {
						open[at] &= ~(1 << column);
						covered[at] &= ~(1 << column);
					}
				}
				hides |= covered[at] != 0;
			}
		}
		if (hides) {
			for (int face = 0; face < FACES; face++) {
				merge(face);
			}
		}
		hidden = hides;
		return hides;
	}

	/** @return what {@link #look} found: whether a dying mob hides a part of the block that could be hit */
	boolean hidden() {
		return hidden;
	}

	/** @return whether a dying mob hides all there was to hit */
	boolean covered() {
		return hidden && rectCount == 0;
	}

	/** Fills the rows with the cells in reach, open or behind a dying mob. @return whether any is behind one */
	private boolean behind(int[] block, double reach, Boxes dying) {
		boolean any = false;
		for (int face = 0; face < FACES; face++) {
			boolean seen = front(block, face) > LEAST_FRONT;
			int near = seen ? between(block, face, dying) : 0;
			for (int row = 0; row < CELLS; row++) {
				int free = 0;
				int hidden = 0;
				for (int column = 0; seen && column < CELLS; column++) {
					aim(block, face, row, column);
					if (distanceSquared() >= reach * reach) {
						continue;
					}
					if (met(dying, near)) {
						hidden |= 1 << column;
					} else {
						free |= 1 << column;
					}
				}
				open[face * CELLS + row] = free;
				covered[face * CELLS + row] = hidden;
				any |= hidden != 0;
			}
		}
		return any;
	}

	/** @return the open parts after {@link #look} found some hidden, {@link #RECT_VALUES} numbers each */
	int[] rects() {
		return rects;
	}

	int rectCount() {
		return rectCount;
	}

	/** @return whether a cell's middle can be hit, after {@link #look} */
	boolean open(int face, int row, int column) {
		return (open[face * CELLS + row] >>> column & 1) != 0;
	}

	/** @return the axis a face looks along: 0 for x, 1 for y, 2 for z */
	static int axis(int face) {
		return face / 2;
	}

	/** @return where a face lies on its axis within the block: 0 on its low side, 1 on its high side */
	static int side(int face) {
		return face % 2;
	}

	/** @return the axis a face's columns run along; with {@link #rowAxis} and the face's own axis they turn as x, y, z do */
	static int columnAxis(int face) {
		return (axis(face) + 1) % AXES;
	}

	/** @return the axis a face's rows follow each other on */
	static int rowAxis(int face) {
		return (axis(face) + 2) % AXES;
	}

	/** @return how far the eye is in front of a face, negative behind it */
	private double front(int[] block, int face) {
		double away = eye[axis(face)] - (block[axis(face)] + side(face));
		return side(face) == 1 ? away : -away;
	}

	/** Aims the line at a cell's middle. */
	private void aim(int[] block, int face, int row, int column) {
		target[axis(face)] = block[axis(face)] + side(face);
		target[columnAxis(face)] = block[columnAxis(face)] + (column + 0.5) / CELLS;
		target[rowAxis(face)] = block[rowAxis(face)] + (row + 0.5) / CELLS;
	}

	private double distanceSquared() {
		double sum = 0;
		for (int axis = 0; axis < AXES; axis++) {
			sum += (target[axis] - eye[axis]) * (target[axis] - eye[axis]);
		}
		return sum;
	}

	/** Picks the boxes that reach into the space between the eye and a face, so the cells are not held against every block around. @return how many */
	private int between(int[] block, int face, Boxes boxes) {
		if (between.length < boxes.count) {
			between = new int[2 * boxes.count];
		}
		int found = 0;
		for (int i = 0; i < boxes.count; i++) {
			boolean near = true;
			for (int axis = 0; near && axis < AXES; axis++) {
				double low = block[axis] + (axis == axis(face) ? side(face) : 0);
				double high = block[axis] + (axis == axis(face) ? side(face) : 1);
				near = boxes.values[i * BOX_VALUES + axis] <= Math.max(high, eye[axis]) && boxes.values[i * BOX_VALUES + AXES + axis] >= Math.min(low, eye[axis]);
			}
			if (near) {
				between[found++] = i;
			}
		}
		return found;
	}

	/** @return whether the line from the eye meets one of the boxes picked before it reaches the cell */
	private boolean met(Boxes boxes, int picked) {
		for (int i = 0; i < picked; i++) {
			int at = between[i] * BOX_VALUES;
			double enter = 0;
			double leave = LINE_END;
			for (int axis = 0; axis < AXES && enter <= leave; axis++) {
				double from = eye[axis];
				double way = target[axis] - from;
				double low = boxes.values[at + axis];
				double high = boxes.values[at + AXES + axis];
				if (way == 0) {
					if (from < low || from > high) {
						leave = -1;
					}
					continue;
				}
				double a = (low - from) / way;
				double b = (high - from) / way;
				enter = Math.max(enter, Math.min(a, b));
				leave = Math.min(leave, Math.max(a, b));
			}
			if (enter <= leave) {
				return true;
			}
		}
		return false;
	}

	/** Joins a face's open cells into as few rectangles as a simple pass finds: a run of columns, down every row that has all of them. */
	private void merge(int face) {
		System.arraycopy(open, face * CELLS, left, 0, CELLS);
		for (int row = 0; row < CELLS; row++) {
			while (left[row] != 0) {
				int column = Integer.numberOfTrailingZeros(left[row]);
				int end = column + Integer.numberOfTrailingZeros(~(left[row] >>> column));
				int run = (1 << end) - (1 << column);
				int last = row;
				while (last < CELLS && (left[last] & run) == run) {
					left[last++] &= ~run;
				}
				int at = rectCount++ * RECT_VALUES;
				if (at == rects.length) {
					rects = Arrays.copyOf(rects, 2 * at);
				}
				rects[at] = face;
				rects[at + 1] = row;
				rects[at + 2] = last;
				rects[at + 3] = column;
				rects[at + 4] = end;
			}
		}
	}
}
