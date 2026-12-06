package dev.tim1337.lumio.skyblock.hud;

/**
 * The effect on a title's name (2026-12-01, DianaTitles.png; stronger since 2026-12-02): a wide band of light that glides across the word once and
 * rests, with a soft glow behind the word as it passes; two tones of its color far apart, moving; or stars that burst out of it and keep twinkling
 * around it. Off is the plain colored title, as every title is with the menu's animations off.
 */
public enum TitleEffect {
	OFF("Off"), SHIMMER("Shimmer"), GRADIENT("Gradient"), SPARKS("Sparks");

	public final String label;

	TitleEffect(String label) {
		this.label = label;
	}
}
