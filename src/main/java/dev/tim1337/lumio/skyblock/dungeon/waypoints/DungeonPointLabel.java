package dev.tim1337.lumio.skyblock.dungeon.waypoints;

import dev.tim1337.lumio.api.experimental.util.TextColors;

import java.util.List;

/**
 * What the label above a dungeon point says: its title, its step number, or both. As in Odin's dungeon waypoints, a label is the point's own title
 * and nothing else unless the player asks for numbers, and a point without a title shows no label (before 2026-11-30 it showed its place in the
 * room's list, so an untitled start box read "2" beside the next point's box, and "1" beside a route's own step "1").
 * <p>
 * A number counts one thing only: the order in which the room's steps are taken (secrets, etherwarps, levers, bats, in the list's order, from 1). A
 * note (a start, a hint, Odin's "none" and "normal") never gets one. A room whose titles carry numbers of their own (a route imported from another
 * mod, "1", "2 down", "7 bat") keeps exactly those texts and gets none of ours, so a number on a marker never means two things in one room.
 */
final class DungeonPointLabel {
	/** What the labels show. */
	enum Mode {
		NUMBER("Number"), TITLE("Title"), BOTH("Both"), OFF("Off");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		String label() {
			return label;
		}
	}

	private DungeonPointLabel() {
	}

	/** @return whether points of a type are steps of a route, which get a number; a note never does */
	static boolean numbered(DungeonWaypoint.Type type) {
		return type != DungeonWaypoint.Type.NORMAL;
	}

	/**
	 * @return each point's step number, from 1 in the list's order; 0 for a point that gets none: a note, and every point of a room whose titles carry
	 *         numbers of their own
	 */
	static int[] numbers(List<DungeonWaypoint> points) {
		int[] numbers = new int[points.size()];
		if (ownNumbers(points)) {
			return numbers;
		}
		int step = 0;
		for (int i = 0; i < numbers.length; i++) {
			if (numbered(points.get(i).type())) {
				numbers[i] = ++step;
			}
		}
		return numbers;
	}

	/**
	 * @param existing the point being edited, or null for a new one of {@code newType} added at the end
	 * @return the step number the point has or would get, 0 for none
	 */
	static int stepOf(List<DungeonWaypoint> points, DungeonWaypoint existing, DungeonWaypoint.Type newType) {
		if (existing != null) {
			int index = points.indexOf(existing);
			return index < 0 ? 0 : numbers(points)[index];
		}
		if (!numbered(newType) || ownNumbers(points)) {
			return 0;
		}
		int steps = 0;
		for (DungeonWaypoint point : points) {
			steps += numbered(point.type()) ? 1 : 0;
		}
		return steps + 1;
	}

	/** @return whether any title of the room starts with a number: the route numbers its steps itself */
	static boolean ownNumbers(List<DungeonWaypoint> points) {
		for (DungeonWaypoint point : points) {
			String title = plain(point.title());
			if (!title.isEmpty() && Character.isDigit(title.charAt(0))) {
				return true;
			}
		}
		return false;
	}

	/** @return the number a label shows in a mode: its step number where the mode shows numbers, else 0 */
	static int shownNumber(Mode mode, int number) {
		return mode == Mode.NUMBER || mode == Mode.BOTH ? number : 0;
	}

	/** @return the label's text beside its number (with a background the number stands on its own disc): the title, or "" */
	static String name(Mode mode, String title, int number) {
		return switch (mode) {
			case OFF -> "";
			case NUMBER -> number > 0 ? "" : plain(title);
			case TITLE, BOTH -> plain(title);
		};
	}

	/**
	 * @param number the point's step number from {@link #numbers}, 0 for none
	 * @return the label's whole text on one line ("2 · Chest"), or "" where it says nothing
	 */
	static String text(Mode mode, String title, int number) {
		int shown = shownNumber(mode, number);
		String name = name(mode, title, number);
		if (shown <= 0) {
			return name;
		}
		return name.isEmpty() ? String.valueOf(shown) : shown + " · " + name;
	}

	/** @return a title without the game's color codes (Odin's titles may carry them), stripped */
	static String plain(String title) {
		if (title == null || title.isEmpty()) {
			return "";
		}
		return TextColors.noColors(title).strip();
	}
}
