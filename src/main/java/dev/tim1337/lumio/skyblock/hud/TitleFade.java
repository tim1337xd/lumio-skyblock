package dev.tim1337.lumio.skyblock.hud;

/**
 * How one title that Lumio draws fades, without the game ({@link TitleEffects}): in and while it stays as the game would, from the time left in the
 * game's title slot. The fade out is one smooth step (2026-12-02): once it began, a clock of its own runs to the end as well, so another time the
 * server sets for the slot neither makes the title stronger again nor holds it half faded.
 */
final class TitleFade {
	private static final int OPAQUE = 255;
	private static final float MILLIS_PER_TICK = 50f;

	/** The title is never stronger than this: from the fade out on, than it was in the frame before. */
	private int strongest = OPAQUE;
	private boolean out;
	private long outAt;
	private float outMillis;
	private int outFrom;

	/** Another title, or the same one shown again for what is left of its time: not fading out. */
	void start() {
		strongest = OPAQUE;
		out = false;
	}

	/** @return whether the fade out began */
	boolean out() {
		return out;
	}

	/** @return when the fade out began, in milliseconds */
	long outAt() {
		return outAt;
	}

	/**
	 * @param ticks   the ticks the game has left for the title
	 * @param partial the part of the tick passed
	 * @param now     the time, in milliseconds
	 * @return the title's opacity this frame, 0 to 255
	 */
	int alpha(int ticks, float partial, int fadeIn, int stay, int fadeOut, long now) {
		int alpha = TitleShine.fadeAlpha(ticks, partial, fadeIn, stay, fadeOut);
		if (!out) {
			if (ticks > fadeOut) {
				return alpha;
			}
			out = true;
			outAt = now;
			outMillis = Math.max(0f, (ticks - partial) * MILLIS_PER_TICK);
			outFrom = alpha;
		}
		float left = outMillis <= 0f ? 0f : 1f - (now - outAt) / outMillis;
		strongest = Math.max(0, Math.min(strongest, Math.min(alpha, (int) (outFrom * left))));
		return strongest;
	}
}
