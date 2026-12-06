package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.TextColors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Higher or Lower: the order to shoot the blazes in. The blazes are found by their name tags ("[Lv15] Blaze 1,234/1,500❤", with or without the
 * symbol Hypixel puts before a mob's name), told apart by their full health, and ordered by the room: in "Lower Blaze" from the highest health
 * down, in "Higher Blaze" from the lowest up (as Odin orders them). While the room's name is not known the room is told by where the blazes
 * stand against the player's floor; where that is not clear either, both orders' first blaze are named. Which color a blaze gets is its step in the
 * order counted among the blazes still alive, so a blaze that dies, shot in order or not, drops out at once and the next ones move up. Plain
 * logic, tested without the game.
 */
public final class BlazeOrder {
	/** The two rooms of the puzzle, by their names in the room data. */
	public static final String LOWER_ROOM = "Lower Blaze";
	public static final String HIGHER_ROOM = "Higher Blaze";
	/**
	 * A blaze's name tag: its level, then anything short before the name (a symbol of its kind, such as ♨), "Blaze", its health now and its full
	 * health, each with thousands separators or a k/M ending, and the heart.
	 */
	private static final Pattern TAG = Pattern.compile("^\\[Lv\\d{1,3}]\\s+(?:\\S{1,3}\\s+)?Blaze\\s+([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)\\s*❤$");
	/** How many blazes ahead get a color: the next, the one after it and the third (as NoammAddons marks them); the rest none. */
	public static final int STEPS = 3;
	/**
	 * The steps' colors at first, as 0xRRGGBB: a strong green for the next, yellow for the one after it, red for the third, as NoammAddons orders
	 * them, in Lumio's own shades; the three differ in lightness too, so they stay apart for a red-green blind player.
	 */
	public static final int NEXT_RGB = SystemColors.GREEN_RGB;
	public static final int AFTER_RGB = SystemColors.YELLOW_RGB;
	public static final int THIRD_RGB = SystemColors.RED_RGB;
	/** Blazes whose middle stands this far above or below the player's floor tell the room. */
	private static final double CLEAR_HEIGHT_BLOCKS = 6.0;
	private static final long THOUSAND = 1_000L;
	private static final long MILLION = 1_000_000L;

	/** A blaze of the room: the entity of its name tag, its full health and how high it stands. */
	public record Blaze(int id, long health, double y) {
	}

	/** How the order was decided. */
	public enum By {
		/** By the room's name. */
		ROOM,
		/** The room's name is not known: by where the blazes stand, above or below the player. */
		HEIGHT,
		/** Not known: the first blaze of both orders is named. */
		UNKNOWN
	}

	/**
	 * The blazes in the order to shoot them.
	 *
	 * @param highestFirst whether the highest health goes first (the lower room)
	 * @param other        with {@link By#UNKNOWN}: the first blaze of the other order, else null
	 */
	public record Order(List<Blaze> blazes, boolean highestFirst, By by, Blaze other) {
	}

	private BlazeOrder() {
	}

	/** @return a blaze's full health from its name tag, or -1 when the name is no blaze's tag */
	public static long health(String name) {
		if (name == null) {
			return -1;
		}
		Matcher matcher = TAG.matcher(plain(name));
		return matcher.matches() ? number(matcher.group(2)) : -1;
	}

	/** @return a number as a name tag writes it ("1,500", "1.5k", "2M"), or -1 */
	static long number(String text) {
		String digits = text.replace(",", "");
		long scale = 1;
		char last = Character.toLowerCase(digits.charAt(digits.length() - 1));
		if (last == 'k' || last == 'm') {
			scale = last == 'k' ? THOUSAND : MILLION;
			digits = digits.substring(0, digits.length() - 1);
		}
		try {
			double value = Double.parseDouble(digits);
			return value < 0 || value > Long.MAX_VALUE / (double) MILLION ? -1 : Math.round(value * scale);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** @return a name without the game's color codes, stripped */
	private static String plain(String name) {
		return TextColors.noColors(name).strip();
	}

	/** @return whether a room is one of the puzzle's two */
	public static boolean puzzleRoom(String room) {
		return LOWER_ROOM.equals(room) || HIGHER_ROOM.equals(room);
	}

	/**
	 * @param room    the room's name, or null or anything else while it is not known
	 * @param playerY the height of the player's feet
	 * @return the blazes in the order to shoot them, the next one first; null without any
	 */
	public static Order order(List<Blaze> found, String room, double playerY) {
		if (found.isEmpty()) {
			return null;
		}
		List<Blaze> blazes = new ArrayList<>(found);
		blazes.sort((a, b) -> Long.compare(a.health(), b.health()));
		By by = By.ROOM;
		boolean highestFirst;
		if (LOWER_ROOM.equals(room)) {
			highestFirst = true;
		} else if (HIGHER_ROOM.equals(room)) {
			highestFirst = false;
		} else {
			// the lower room's blazes stand in the pit under the way in, the higher room's above it
			double middle = 0;
			for (Blaze blaze : blazes) {
				middle += blaze.y();
			}
			middle /= blazes.size();
			highestFirst = middle < playerY;
			by = Math.abs(middle - playerY) >= CLEAR_HEIGHT_BLOCKS ? By.HEIGHT : By.UNKNOWN;
		}
		Blaze other = by == By.UNKNOWN && blazes.size() > 1 ? (highestFirst ? blazes.getFirst() : blazes.getLast()) : null;
		if (highestFirst) {
			java.util.Collections.reverse(blazes);
		}
		return new Order(List.copyOf(blazes), highestFirst, by, other);
	}

	/**
	 * A blaze's step in the order, counted among those still alive: 0 for the one to shoot next, 1 for the one after it, 2 for the third.
	 *
	 * @param order  the blazes' entity ids in the order to shoot them
	 * @param count  how many of {@code order} are used
	 * @param either whether the room could not be told: then the first two of {@code order} are both orders' first blaze, each step 0, and no
	 *               other blaze has a step
	 * @return the step, or -1 when the blaze is not in the order, is dead, or comes after the {@link #STEPS} marked ones
	 */
	public static int step(int[] order, int count, int id, boolean either, IntPredicate alive) {
		if (either) {
			for (int i = 0; i < Math.min(count, 2); i++) {
				if (order[i] == id) {
					return alive.test(id) ? 0 : -1;
				}
			}
			return -1;
		}
		int step = 0;
		for (int i = 0; i < count && step < STEPS; i++) {
			if (order[i] == id) {
				return alive.test(id) ? step : -1;
			}
			if (alive.test(order[i])) {
				step++;
			}
		}
		return -1;
	}

	/** @return the color of a step (see {@link #step}) from the colors of the three steps, or -1 for a blaze that is not marked */
	public static int color(int step, int next, int after, int third) {
		return switch (step) {
			case 0 -> next;
			case 1 -> after;
			case 2 -> third;
			default -> -1;
		};
	}

	/**
	 * The marked blazes, the next one first: the first {@link #STEPS} of the order still alive (with {@code either}, none: then no line joins them).
	 *
	 * @param into filled with their entity ids
	 * @return how many there are
	 */
	public static int marked(int[] order, int count, boolean either, IntPredicate alive, int[] into) {
		if (either) {
			return 0;
		}
		int found = 0;
		for (int i = 0; i < count && found < STEPS && found < into.length; i++) {
			if (alive.test(order[i])) {
				into[found++] = order[i];
			}
		}
		return found;
	}
}
