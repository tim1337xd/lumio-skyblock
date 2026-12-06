package dev.tim1337.lumio.skyblock.hud;

/**
 * A button that removes something and asks with itself: the first click asks, a second one within a few seconds does it, as the menu's red buttons do.
 * Plain logic, tested without the game.
 */
public final class SecondClick {
	/** How long the button waits for the second click. */
	static final long WAIT_MILLIS = 3000L;

	private long askedUntil = Long.MIN_VALUE;

	/** A click on the button. @return whether it was the second one, so the action runs now */
	public boolean click(long now) {
		boolean second = asking(now);
		askedUntil = second ? Long.MIN_VALUE : now + WAIT_MILLIS;
		return second;
	}

	/** @return whether the button waits for its second click, and shows so */
	public boolean asking(long now) {
		return now < askedUntil;
	}

	/** Takes the question back: something else was clicked. */
	public void forget() {
		askedUntil = Long.MIN_VALUE;
	}
}
