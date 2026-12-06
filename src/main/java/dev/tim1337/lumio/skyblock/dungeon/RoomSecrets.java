package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The one rule for a room's secret count, for everything that shows it: a room the game's map marks with a green check has all its secrets
 * found, so it counts as full ("6/6") even where our own count is lower (secrets found by others, or before we tracked the room); a white check
 * or none keeps the count we have; a room whose total is not known counts as nothing, never as a guess.
 */
final class RoomSecrets {
	/** Neither found nor total known. */
	static final int UNKNOWN = -1;
	/** What stands for the secrets found in a room whose total is known but whose count the game has not told yet: "?/6". */
	private static final String UNKNOWN_FOUND = "?";

	private RoomSecrets() {
	}

	/**
	 * @param found our count of the room's secrets found, or {@link #UNKNOWN}
	 * @param total the room's secrets, or {@link #UNKNOWN} (0 counts as unknown: the game shows no count for a room without secrets)
	 * @param check the room's checkmark on the game's map
	 * @return the secrets found as shown: the total for a green check, our count otherwise, {@link #UNKNOWN} where the total is unknown
	 */
	static int found(int found, int total, DungeonMapData.Check check) {
		if (total <= 0) {
			return UNKNOWN;
		}
		if (check == DungeonMapData.Check.GREEN) {
			return total;
		}
		return found < 0 ? UNKNOWN : Math.min(found, total);
	}

	/** @return a room's count as text ("3/5", "?/5", "6/6" for a green check), or null where its total is not known */
	static String text(int found, int total, DungeonMapData.Check check) {
		if (total <= 0) {
			return null;
		}
		int shown = found(found, total, check);
		return (shown < 0 ? UNKNOWN_FOUND : Integer.toString(shown)) + "/" + total;
	}

	/** @return whether every secret of a room counts as found: a green check, or our count at its total */
	static boolean complete(int found, int total, DungeonMapData.Check check) {
		return total > 0 && found(found, total, check) >= total;
	}
}
