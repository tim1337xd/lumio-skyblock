package dev.tim1337.lumio.skyblock.diana;

/**
 * The bugged spade sounds (2026-12-02, as SBO's "Mute Bugged Spade Sounds", which took it from SkyHanni): now and then a spade use sends the note
 * at each point of its trail not as the harp but under a music id ("minecraft:music.overworld.forest", "...bamboo_jungle", "...dripstone_caves" in
 * the recordings of 2026-12-01), at the point's block and with the harp's pitch. The game then starts a whole music track there, which does not end.
 * <p>
 * Which sounds: any music id played at a place in the world. The game's own background music is never one of them: it plays without a place
 * (relative to the listener, at 0 0 0), and SBO keeps any music at 0 0 0 with the pitch 1 as well. When: the switch "Mute bugged spade sounds" of
 * Burrows is on, and Diana is active (the Hub, the ritual, a spade in the inventory: where SBO asks for the Hub and a spade).
 * <p>
 * Only the playing is left out, in the game's sound engine; the sound packet itself is handled as always, so Lumio's own listeners of the server's
 * sounds (the guess reads the pitch of each note) have it before, and nothing is sent or held back.
 */
public final class SpadeMusic {
	private static final String MUSIC = "minecraft:music";
	/** Set each tick by {@link DianaFeature}: whether the switch is on and Diana active. */
	private static volatile boolean muting;
	/** How many sounds were left out, and the last one, for the debug tools and the game test. */
	private static int muted;
	private static String lastMuted = "";

	private SpadeMusic() {
	}

	/**
	 * @param relative whether it plays relative to the listener (the game's own music does; a sound from the server plays at a place)
	 * @return whether this is a bugged spade sound: a music id at a place in the world, not the game's own music
	 */
	public static boolean bugged(String id, double x, double y, double z, float pitch, boolean relative) {
		if (id == null || !id.startsWith(MUSIC) || relative) {
			return false;
		}
		// the game's own music and SBO's "real music": at 0 0 0 with the pitch 1
		return !(x == 0 && y == 0 && z == 0 && pitch == 1f);
	}

	/** @return whether this sound is left out now: a bugged spade sound while the switch is on and Diana active */
	public static boolean mutes(String id, double x, double y, double z, float pitch, boolean relative) {
		if (!muting || !bugged(id, x, y, z, pitch, relative)) {
			return false;
		}
		muted++;
		lastMuted = id;
		return true;
	}

	static void muting(boolean on) {
		muting = on;
	}

	/** @return whether the bugged spade sounds are left out now */
	public static boolean muting() {
		return muting;
	}

	/** @return how many sounds were left out since the game started */
	public static int muted() {
		return muted;
	}

	/** @return the id of the last sound left out, or "" */
	public static String lastMuted() {
		return lastMuted;
	}
}
