package dev.tim1337.lumio.skyblock.diana;

/**
 * A few buttons that ask before they act, as Lumio's red buttons do: the first click only asks, a second one on the same button within a few seconds acts.
 * A click on another button asks for that one instead. The Diana panels' Reset asks with it, a button per range (2026-12-04). Plain logic, unit tested.
 */
final class AskFirst {
	/** How long a button waits for its second click. */
	static final long WAIT_MILLIS = 3_000L;
	private static final int NONE = -1;

	private int asked = NONE;
	private long askedAt;

	/** @return whether a button waits for its second click now */
	boolean asks(int button, long now) {
		return asked == button && now - askedAt < WAIT_MILLIS;
	}

	/** Nothing waits any more. */
	void forget() {
		asked = NONE;
	}

	/** @return whether this click is the second one: the button acts now */
	boolean click(int button, long now) {
		boolean second = asks(button, now);
		asked = second ? NONE : button;
		askedAt = now;
		return second;
	}
}
