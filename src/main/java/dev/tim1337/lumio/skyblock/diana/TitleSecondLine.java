package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import java.util.ArrayList;
import java.util.List;

/**
 * The second line of a rare mob's or a rare drop's title (2026-12-01, DianaTitles.png): one calm white line with what belongs to it, its parts
 * apart by " · ". A spawn "after 107 mobs"; a drop "after 3 Inquisitors", then the Magic Find "312 % MF" and the value; a back-to-back streak in
 * gold "b2b"; a shared mob the sender's name. Which parts show is the player's choice ("Second line"), but a streak, which has no switch.
 * Plain logic, unit tested.
 */
final class TitleSecondLine {
	/** What stands between two parts. */
	static final String GAP = " · ";
	/** A loot share's drop says so first. */
	static final String LOOT_SHARE = "loot share";

	/** One part of the line; a gold one is the streak's word. */
	record Part(String text, boolean gold) {
	}

	/** "Second line" of the sheet: which parts the line has; a streak always shows (2026-12-02). */
	record Shows(boolean since, boolean magicFind, boolean value) {
		static final Shows ALL = new Shows(true, true, true);
	}

	private TitleSecondLine() {
	}

	/**
	 * @param mobsSince the mobs dug out since the last one of it before this one (the Stats panel's "Mobs since"), or -1 for a mob without that
	 *                  counter
	 * @param inRow     how many of it came back to back, this one counted
	 * @return the line of the player's own rare mob: "after 107 mobs", "after 0 mobs · b2b"
	 */
	static List<Part> spawn(long mobsSince, long inRow, Shows shows) {
		List<Part> parts = new ArrayList<>(2);
		if (shows.since() && mobsSince >= 0) {
			parts.add(new Part("after " + counted(mobsSince, "mob", "mobs"), false));
		}
		streak(parts, inRow, false);
		return parts;
	}

	/**
	 * @param since     kills of its mob (or burrows, or mobs for a drop of any mob) up to the one that dropped it since the last of its kind, or -1
	 *                  when not counted
	 * @param magicFind the Magic Find its drop line showed, or -1
	 * @param value     what it is worth in coins, or 0 when not known
	 * @return the line of a rare drop: "after 3 Inquisitors · b2b · 312 % MF · +1.2M", a loot share's "loot share · after 3 Inquisitors · LS b2b"
	 */
	static List<Part> drop(DianaDrop drop, boolean lootShare, long since, long inRow, int magicFind, double value, Shows shows) {
		List<Part> parts = new ArrayList<>(5);
		if (lootShare) {
			parts.add(new Part(LOOT_SHARE, false));
		}
		if (shows.since() && since >= 0) {
			parts.add(new Part("after " + chances(drop, since), false));
		}
		streak(parts, inRow, lootShare);
		if (shows.magicFind() && magicFind >= 0) {
			parts.add(new Part(magicFind + " % MF", false));
		}
		if (shows.value() && value > 0) {
			parts.add(new Part("+" + ProfitTracker.coins(value), false));
		}
		return parts;
	}

	/** @return the line of a rare mob a party member shared: who shared it and how far the place is, "Name · 84 m", or the name alone */
	static List<Part> shared(String sender, double distance) {
		return List.of(new Part(RareMobTitles.sharedSubtitle(sender, distance), false));
	}

	/** @return the line of another player's rare mob the client has ("Find rare mobs around me"): "not yours · 46 m" */
	static List<Part> nearby(double distance) {
		return List.of(new Part("not yours", false), new Part(Math.round(distance) + " m", false));
	}

	private static void streak(List<Part> parts, long inRow, boolean lootShare) {
		if (inRow >= BackToBack.LEAST) {
			parts.add(new Part(BackToBack.titleWord(inRow, lootShare), true));
		}
	}

	/** @return whether a line has a streak's word: its mob or drop came back to back */
	static boolean streak(List<Part> line) {
		return line.stream().anyMatch(Part::gold);
	}

	/** @return the chances at a drop counted: "3 Inquisitors", "1 Minotaur", "340 mobs", "12 burrows" */
	static String chances(DianaDrop drop, long count) {
		return switch (drop.source()) {
			case BURROW -> counted(count, "burrow", "burrows");
			case ANY_MOB -> counted(count, "mob", "mobs");
			case MOB -> drop.mob() == null ? counted(count, "kill", "kills") : counted(count, one(drop.mob()), many(drop.mob()));
		};
	}

	/** @return a mob's short name, as the Since rows say it: "Inquisitor", "King" */
	static String one(DianaMob mob) {
		return switch (mob) {
			case MINOS_INQUISITOR -> "Inquisitor";
			case MINOS_CHAMPION -> "Champion";
			case MINOS_HUNTER -> "Hunter";
			case KING_MINOS -> "King";
			default -> mob.title();
		};
	}

	/** @return more than one of it: "Inquisitors", "Sphinxes" */
	static String many(DianaMob mob) {
		String one = one(mob);
		return one.endsWith("x") || one.endsWith("s") ? one + "es" : one + "s";
	}

	private static String counted(long count, String one, String many) {
		return PanelKit.grouped(count) + " " + (count == 1 ? one : many);
	}

	/** @return the line as plain text, the parts apart by " · " */
	static String plain(List<Part> parts) {
		StringBuilder line = new StringBuilder();
		for (Part part : parts) {
			if (!line.isEmpty()) {
				line.append(GAP);
			}
			line.append(part.text());
		}
		return line.toString();
	}
}
