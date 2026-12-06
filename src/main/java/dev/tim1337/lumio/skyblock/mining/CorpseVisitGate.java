package dev.tim1337.lumio.skyblock.mining;

import java.util.Objects;

/**
 * When a corpse spots visit starts, waits and ends (2026-11-29). A visit belongs to one shaft server. It ends for good as soon as the player is
 * shown elsewhere: the sidebar or the player list says another area, or names another server. It only waits through a moment where neither the
 * sidebar nor the player list shows anything, on the same server. A new visit starts only in a shaft whose code and server are known, and never on
 * the server of the visit that just ended: right after leaving, the new world can still show the old shaft's lines for a moment (seen on
 * 2026-11-29: the guesses of the shaft left came back in the Dwarven Mines and stayed). A world change ends the visit before this is asked.
 * Plain logic, tested without the game.
 */
final class CorpseVisitGate {
	/** What to do with the visit on this look. */
	enum Step {
		/** No visit, and none to start: nothing is shown. */
		NONE,
		/** Start a visit on this shaft server. */
		START,
		/** Go on with the open visit. */
		KEEP,
		/** The open visit waits as it is: nothing is known on this look. */
		WAIT,
		/** End the open visit for good: its markers, guesses and line go at once. */
		END
	}

	/** What one look shows: whether the sidebar or the player list shows anything, whether that is a Glacite Mineshaft, its server and code. */
	record Look(boolean shown, boolean inShaft, String server, boolean codeKnown) {
	}

	private CorpseVisitGate() {
	}

	/**
	 * @param visitServer the server of the open visit, or null while none is open
	 * @param leftServer  the server of the visit that ended last, or null
	 */
	static Step step(String visitServer, String leftServer, Look look) {
		if (visitServer == null) {
			boolean fresh = look.server() != null && !look.server().equals(leftServer);
			return look.shown() && look.inShaft() && look.codeKnown() && fresh ? Step.START : Step.NONE;
		}
		if (!look.shown()) {
			return Step.WAIT;
		}
		if (!look.inShaft() || look.server() != null && !Objects.equals(look.server(), visitServer)) {
			return Step.END;
		}
		return Step.KEEP;
	}
}
