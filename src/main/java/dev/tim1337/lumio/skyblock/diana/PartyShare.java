package dev.tim1337.lumio.skyblock.diana;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A rare Diana mob a party member posts in party chat with its place: the coordinates (three whole numbers, with or without "x:", "y:", "z:"),
 * the mob's name somewhere in the same line, and who posted it; and the lines that say such a mob died. Only lines of party chat; the chat itself
 * already shows the place. Plain logic, unit tested.
 *
 * <p>The forms read: ours and the other mods' "x: -111, y: 74, z: -194 | King Minos" (SBO, SkyHanni), a name with three numbers ("Sphinx at 5 64
 * 9"), SkyHanni's older "A MINOS INQUISITOR has spawned near [Hub] at Coords 120 72 -40"; the Inquisitor also by its short name. A death:
 * "&lt;mob&gt; dead!" ("Inquisitor dead!", "Sphinx dead!"), SkyHanni's "Rare Diana Mob dead!" (any mob of that sender), and SBO's "[SBO] Took 11.4s to
 * kill the Sphinx!" (recorded 2026-12-01).
 */
final class PartyShare {
	/** What a party line shares: the sender, the rare mob and where. */
	record Shared(String sender, DianaMob mob, int x, int y, int z) {
	}

	/** A party line saying a rare mob died: who said it, and which mob, or null when the line names none ("Rare Diana Mob dead!"). */
	record Dead(String sender, DianaMob mob) {
	}

	private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]{1,20}] )?(\\w{1,16})(?: [^:]{0,8})?: (.+)$");
	private static final Pattern COORDS = Pattern.compile("(?:x:\\s*)?(-?\\d{1,8})[,\\s]+(?:y:\\s*)?(-?\\d{1,3})[,\\s]+(?:z:\\s*)?(-?\\d{1,8})",
		Pattern.CASE_INSENSITIVE);
	/** "Rare Diana Mob dead!" (SkyHanni's, no mob named) and "&lt;mob&gt; dead!". */
	private static final Pattern DEAD = Pattern.compile("^(.{1,40}?) dead!?$", Pattern.CASE_INSENSITIVE);
	private static final String ANY_RARE_MOB = "rare diana mob";
	/** SBO's line after a kill: "[SBO] Took 11.4s to kill the Sphinx!". */
	private static final Pattern SBO_KILLED = Pattern.compile("^\\[SBO] Took [\\d.,]{1,8}s to kill (?:the |a |an )?(.{1,40}?)!?$", Pattern.CASE_INSENSITIVE);
	/** The Minos Inquisitor's short name, as players and older lines write it. */
	private static final String INQUISITOR_SHORT = "inquisitor";
	static final int LOWEST_Y = -64;
	static final int HIGHEST_Y = 320;

	private PartyShare() {
	}

	/** @return what a plain chat line shares, or null when it is no party line with a rare mob and coordinates */
	static Shared read(String line) {
		Matcher party = PARTY.matcher(line);
		if (!party.matches()) {
			return null;
		}
		String text = party.group(2);
		DianaMob mob = rareMobIn(text);
		if (mob == null) {
			return null;
		}
		Matcher coords = COORDS.matcher(text);
		if (!coords.find()) {
			return null;
		}
		try {
			int y = Integer.parseInt(coords.group(2));
			if (y < LOWEST_Y || y > HIGHEST_Y) {
				return null;
			}
			return new Shared(party.group(1), mob, Integer.parseInt(coords.group(1)), y, Integer.parseInt(coords.group(3)));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** @return who said a rare mob died and which, or null when the line says no such thing */
	static Dead dead(String line) {
		Matcher party = PARTY.matcher(line);
		if (!party.matches()) {
			return null;
		}
		String text = party.group(2).strip();
		Matcher killed = SBO_KILLED.matcher(text);
		if (killed.matches()) {
			DianaMob mob = rareMob(killed.group(1));
			return mob == null ? null : new Dead(party.group(1), mob);
		}
		Matcher dead = DEAD.matcher(text);
		if (!dead.matches()) {
			return null;
		}
		String named = dead.group(1).strip();
		if (named.equalsIgnoreCase(ANY_RARE_MOB)) {
			return new Dead(party.group(1), null);
		}
		DianaMob mob = rareMob(named);
		return mob == null ? null : new Dead(party.group(1), mob);
	}

	/** @return the one party message that shares the player's own rare mob: "x: 12, y: 70, z: -40 | Minos Inquisitor" */
	static String message(DianaMob mob, int x, int y, int z) {
		return "x: " + x + ", y: " + y + ", z: " + z + " | " + mob.title();
	}

	/**
	 * @return the rare mob what a player wrote names, in any chat ("x: -88, y: 82, z: 94 | Minos Inquisitor" in public chat, read on the player's click
	 *         of "+ Waypoint"); or null
	 */
	static DianaMob rareMobNamed(String message) {
		return message == null || message.isEmpty() ? null : rareMobIn(message);
	}

	/** @return the rare mob a text names somewhere, as sent or in any case, the Inquisitor also by its short name; or null */
	private static DianaMob rareMobIn(String text) {
		// the name as sent, or in capitals ("A MINOS INQUISITOR has spawned near [...] at Coords 12 70 -40", an older SkyHanni line)
		DianaMob mob = DianaMob.in(text);
		if (mob == null) {
			mob = DianaMob.inAnyCase(text);
		}
		if (mob == null && text.toLowerCase(Locale.ROOT).contains(INQUISITOR_SHORT)) {
			mob = DianaMob.MINOS_INQUISITOR;
		}
		return mob != null && mob.rare() ? mob : null;
	}

	/** @return the rare mob a text is exactly the name of (any case, the Inquisitor also short), or null */
	private static DianaMob rareMob(String name) {
		if (name.equalsIgnoreCase(INQUISITOR_SHORT)) {
			return DianaMob.MINOS_INQUISITOR;
		}
		for (DianaMob mob : DianaMob.all()) {
			if (mob.rare() && mob.title().equalsIgnoreCase(name)) {
				return mob;
			}
		}
		return null;
	}
}
