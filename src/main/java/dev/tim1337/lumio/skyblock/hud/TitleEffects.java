package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.MainSettings;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.skyblock.mixin.accessor.HudTitleAccess;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Draws the titles whose name is lit by an effect (2026-12-01, the rare Diana mobs' and drops'; {@link TitleEffect}, {@link TitleShine}) in the
 * game's place: the name and its second line at the game's size, place and fade, in the font of Lumio's other text (the Font setting). Since
 * 2026-12-02 Lumio draws them whole, so light can lie behind the word and its letters can pop in one by one. The title itself stays in the game's
 * title slot: while that slot shows another title (the server's, or one of ours without an effect) the game draws as always. With the menu's
 * animations off, or the effect Off, it is the plain colored title. The second line never moves.
 */
public final class TitleEffects {
	/** How the name of a title is lit: its effect, the stronger one for the rarest, and its color as 0xRRGGBB. */
	public record Look(TitleEffect effect, boolean strong, int rgb) {
	}

	/** A piece of the second line in one color. */
	private record Run(String text, int rgb) {
	}

	/** The game's title: in the middle of the screen, four times the text size, 10 text pixels above the middle; the second line twice, 5 below. */
	private static final float NAME_SCALE = 4f;
	private static final float NAME_TOP = -10f * NAME_SCALE;
	private static final float LINE_SCALE = 2f;
	private static final float LINE_TOP = 5f * LINE_SCALE;
	/** The letters' height at a text size of 1, and the row of their middle. */
	private static final float LETTER_HEIGHT = 8f;
	private static final float LETTER_MIDDLE = 4f;
	/** A name wider than this share of the screen is drawn smaller. */
	private static final float WIDEST = 0.92f;
	/** Below this much opacity nothing is drawn, as the game does. */
	private static final int LEAST_ALPHA = 8;
	private static final float LEAST_LIGHT = 0.02f;
	private static final float MILLIS_PER_SECOND = 1000f;

	/** The shadow: a quarter of the color a text pixel off, as the game's; in Lumio's font black and nearer, as it is finer. */
	private static final float SHADOW_SHARE = 0.25f;
	private static final float SMOOTH_SHADOW_OFFSET = 1.5f;
	private static final int SMOOTH_SHADOW_ALPHA = 150;

	/** The band and the two tones are drawn in strips this wide, cut to a letter's rows with this much room above and below. */
	private static final int STRIP = 2;
	private static final int STRIP_ROOM = 8;
	/** The glow behind the word while the band passes: a wide one behind it all and a brighter one that goes with the band. */
	private static final float WORD_GLOW_WIDTH = 0.62f;
	private static final float WORD_GLOW_HEIGHT = 1.5f;
	private static final float WORD_GLOW = 0.45f;
	private static final float BAND_GLOW_WIDTH = 0.26f;
	private static final float BAND_GLOW_HEIGHT = 1.7f;
	private static final float BAND_GLOW = 0.6f;
	private static final float STRONGER_GLOW = 1.3f;
	private static final float GLOW_LIGHT_TONE = 0.25f;

	/** A star: its arms' length at its largest, how thick they are at the middle, its halo, and its two colors. */
	static final float STAR_ARM = 14f;
	static final float STAR_ARM_STRONG = 16f;
	private static final float STAR_THICKNESS = 0.2f;
	private static final float STAR_HALO = 1.1f;
	private static final float STAR_HALO_LIGHT = 0.4f;
	private static final float STAR_LIGHT = 0.3f;
	private static final int GOLD_RGB = 0xFFCC3D;
	/** Stars are drawn in units of half a menu pixel, so their tapering arms are finer. */
	private static final float STAR_UNIT = 0.5f;

	private static Component title;
	private static Look look;
	private static long startedAt;
	private static final TitleFade FADE = new TitleFade();
	/** The name's letters, and each one's place from the name's left at a text size of 1 times the size it was measured for. */
	private static String[] letters = {};
	private static float[] places = {};
	private static float nameWidth;
	/** What the places were measured for. */
	private static float measuredScale = -1f;
	private static boolean measuredPixelFont;
	private static double measuredGuiScale;
	/** The second line the runs were made from. */
	private static Component lineOf;
	private static List<Run> line = List.of();

	private TitleEffects() {
	}

	/** A title of ours was put on screen: its effect starts now. */
	static void shown(Component shown, Look with, long now) {
		if (shown == title) {
			return;
		}
		title = with == null ? null : shown;
		look = with;
		letters = title == null ? new String[0] : title.getString().codePoints().mapToObj(Character::toString).toArray(String[]::new);
		places = new float[letters.length + 1];
		measuredScale = -1f;
		startedAt = now;
		FADE.start();
	}

	/** The title was cut short and is put on screen again for what is left: its effect goes on, at full strength. */
	static void shownAgain() {
		FADE.start();
	}

	/** Another world: nothing shows. */
	static void clear() {
		title = null;
		look = null;
		lineOf = null;
		line = List.of();
	}

	/** @return whether the title slot shows one of these titles, which is drawn here; otherwise the game draws its own */
	public static boolean draw(GuiGraphicsExtractor graphics, DeltaTracker tracker) {
		if (title == null) {
			return false;
		}
		HudTitleAccess slot = (HudTitleAccess) Minecraft.getInstance().gui.hud;
		int time = slot.evskyblock$titleTime();
		if (slot.evskyblock$title() != title || time <= 0) {
			return false;
		}
		long now = System.currentTimeMillis();
		int alpha = FADE.alpha(time, tracker.getGameTimeDeltaPartialTick(false), slot.evskyblock$titleFadeInTime(), slot.evskyblock$titleStayTime(),
			slot.evskyblock$titleFadeOutTime(), now);
		if (alpha < LEAST_ALPHA) {
			return true;
		}
		graphics.nextStratum();
		Canvas canvas = Draw.hudCanvas(graphics, argb(alpha, look.rgb()), 0f, false);
		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(graphics.guiWidth() / 2, graphics.guiHeight() / 2);
		// the light stands still while the title fades out: a star or the band growing brighter would work against the fade
		name(canvas, graphics, alpha, ((FADE.out() ? FADE.outAt() : now) - startedAt) / MILLIS_PER_SECOND);
		secondLine(canvas, slot.evskyblock$subtitle(), alpha);
		pose.popMatrix();
		return true;
	}

	private static void name(Canvas canvas, GuiGraphicsExtractor graphics, int alpha, float seconds) {
		float scale = NAME_SCALE;
		measure(canvas, scale);
		float widest = graphics.guiWidth() * WIDEST;
		if (nameWidth > widest) {
			scale *= widest / nameWidth;
			measure(canvas, scale);
		}
		boolean lit = look.effect() != TitleEffect.OFF && MainSettings.animations();
		float left = -nameWidth / 2f;
		float middle = NAME_TOP + LETTER_MIDDLE * NAME_SCALE;
		float top = middle - LETTER_MIDDLE * scale;
		if (lit && look.effect() == TitleEffect.SHIMMER) {
			glow(canvas, left, middle, scale, seconds, alpha);
		}
		boolean popping = lit && look.strong();
		float shadow = Draw.pixelFont() ? scale : SMOOTH_SHADOW_OFFSET;
		int shadowColor = Draw.pixelFont() ? argb(alpha, TitleShine.mix(0x000000, look.rgb(), SHADOW_SHARE)) : argb(alpha * SMOOTH_SHADOW_ALPHA / 255, 0x000000);
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < letters.length; i++) {
				float size = popping ? TitleShine.pop(i, letters.length, seconds) : 1f;
				if (size <= 0f || letters[i].isBlank()) {
					continue;
				}
				if (pass == 0) {
					letter(canvas, i, left + shadow, top + shadow, middle + shadow, scale, size, shadowColor);
				} else {
					letter(canvas, i, left, top, middle, scale, size, argb(alpha, look.rgb()));
					if (lit && look.effect() != TitleEffect.SPARKS) {
						light(canvas, graphics, i, left, top, middle, scale, size, seconds, alpha);
					}
				}
			}
		}
		if (lit) {
			stars(canvas, graphics, left, middle, seconds, FADE.out() ? TitleShine.starFade(alpha) : alpha);
		}
	}

	/** The letters' places in the font and at the size they are drawn; measured again only when one of them changes. */
	private static void measure(Canvas canvas, float scale) {
		double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
		if (measuredScale == scale && measuredPixelFont == Draw.pixelFont() && measuredGuiScale == guiScale) {
			return;
		}
		measuredScale = scale;
		measuredPixelFont = Draw.pixelFont();
		measuredGuiScale = guiScale;
		StringBuilder before = new StringBuilder();
		for (int i = 0; i < letters.length; i++) {
			before.append(letters[i]);
			places[i + 1] = width(canvas, before.toString(), scale);
		}
		nameWidth = places[letters.length];
	}

	/** The game's font as the game draws its titles, in its one weight; Lumio's in its heavier one. */
	private static float width(Canvas canvas, String text, float scale) {
		return Draw.pixelFont() ? canvas.widthScaled(text, scale) : canvas.boldWidthScaled(text, scale);
	}

	private static void text(Canvas canvas, String text, float x, float y, float scale, int color) {
		if (Draw.pixelFont()) {
			canvas.textAtScaled(text, x, y, scale, color);
		} else {
			canvas.textAtScaledBold(text, x, y, scale, color);
		}
	}

	/** One letter at its place, grown or shrunk around its own middle while it pops in. */
	private static void letter(Canvas canvas, int i, float left, float top, float middle, float scale, float size, int color) {
		if (color >>> 24 < LEAST_ALPHA) {
			return;
		}
		if (size == 1f) {
			text(canvas, letters[i], left + places[i], top, scale, color);
			return;
		}
		float center = left + (places[i] + places[i + 1]) / 2f;
		Matrix3x2fStack pose = canvas.graphics().pose();
		pose.pushMatrix();
		pose.translate(center, middle);
		pose.scale(size, size);
		text(canvas, letters[i], left + places[i] - center, top - middle, scale, color);
		pose.popMatrix();
	}

	/** The effect's light on one letter: the letter again in strips, each as bright as the band is there, or in its mix of the two tones. */
	private static void light(Canvas canvas, GuiGraphicsExtractor graphics, int i, float left, float top, float middle, float scale, float size, float seconds,
		int alpha) {
		boolean shimmer = look.effect() == TitleEffect.SHIMMER;
		float from = places[i];
		float to = places[i + 1];
		if (shimmer) {
			// only the letters the band is on
			float band = TitleShine.bandMiddle(seconds, look.strong()) * nameWidth;
			float reach = TitleShine.bandReach(look.strong()) * nameWidth;
			if (to < band - reach || from > band + reach) {
				return;
			}
		}
		int lightTone = TitleShine.gradientLight(look.rgb(), look.strong());
		int deepTone = TitleShine.gradientDeep(look.rgb(), look.strong());
		// a popping letter is a little wider than its place
		int room = size == 1f ? 0 : STRIP_ROOM;
		int first = (int) Math.floor(left + from) - room;
		int last = (int) Math.ceil(left + to) + room;
		int rowsFrom = (int) Math.floor(top) - STRIP_ROOM;
		int rowsTo = (int) Math.ceil(top + LETTER_HEIGHT * scale) + STRIP_ROOM;
		for (int x = first; x < last; x += STRIP) {
			float across = (x + STRIP / 2f - left) / nameWidth;
			int color;
			if (shimmer) {
				float shine = TitleShine.shimmer(across, seconds, look.strong());
				if (shine < LEAST_LIGHT) {
					continue;
				}
				color = argb(Math.round(alpha * shine), 0xFFFFFF);
			} else {
				color = argb(alpha, TitleShine.mix(deepTone, lightTone, TitleShine.gradient(across, seconds)));
			}
			graphics.enableScissor(x, rowsFrom, Math.min(last, x + STRIP), rowsTo);
			letter(canvas, i, left, top, middle, scale, size, color);
			graphics.disableScissor();
		}
	}

	/** The soft light behind the word while the band passes. */
	private static void glow(Canvas canvas, float left, float middle, float scale, float seconds, int alpha) {
		float glow = TitleShine.glow(seconds, look.strong()) * (look.strong() ? STRONGER_GLOW : 1f);
		if (glow < LEAST_LIGHT) {
			return;
		}
		float height = LETTER_HEIGHT * scale;
		canvas.softLight(0f, middle, nameWidth * WORD_GLOW_WIDTH, height * WORD_GLOW_HEIGHT, argb(Math.round(alpha * glow * WORD_GLOW), look.rgb()));
		float band = left + Math.clamp(TitleShine.bandMiddle(seconds, look.strong()), 0f, 1f) * nameWidth;
		canvas.softLight(band, middle, nameWidth * BAND_GLOW_WIDTH, height * BAND_GLOW_HEIGHT,
			argb(Math.round(alpha * glow * BAND_GLOW), TitleShine.mix(look.rgb(), 0xFFFFFF, GLOW_LIGHT_TONE)));
	}

	/** The stars: those that burst out around the word as it shows, never over a letter, and those that keep twinkling above it and at its sides. */
	private static void stars(Canvas canvas, GuiGraphicsExtractor graphics, float left, float middle, float seconds, int alpha) {
		float arm = look.strong() ? STAR_ARM_STRONG : STAR_ARM;
		float burstLight = TitleShine.burstLight(seconds);
		if (burstLight >= LEAST_LIGHT) {
			int burst = TitleShine.burst(look.effect(), look.strong());
			for (int i = 0; i < burst; i++) {
				float size = arm * TitleShine.burstSize(i);
				float x = left + TitleShine.burstAcross(i) * nameWidth + TitleShine.burstBesidePx(i, seconds, size);
				star(canvas, graphics, x, middle - TitleShine.burstUpPx(i, seconds, size, LETTER_MIDDLE * NAME_SCALE), size, burstLight, i, alpha);
			}
		}
		int count = TitleShine.sparks(look.effect(), look.strong());
		for (int i = 0; i < count; i++) {
			float x = left + TitleShine.sparkAcross(i) * nameWidth + TitleShine.sparkBesidePx(i);
			star(canvas, graphics, x, NAME_TOP + TitleShine.sparkBelowTopPx(i), arm * TitleShine.sparkSize(i), TitleShine.spark(i, seconds), i, alpha);
		}
	}

	/** A four-pointed star with tapering arms and a soft halo, in the name's color or gold, growing with its light. */
	private static void star(Canvas canvas, GuiGraphicsExtractor graphics, float x, float y, float arm, float light, int index, int alpha) {
		int starAlpha = Math.round(alpha * Math.min(1f, light * 1.4f));
		if (light < LEAST_LIGHT || starAlpha < LEAST_ALPHA) {
			return;
		}
		int rgb = index % 2 == 0 ? GOLD_RGB : TitleShine.mix(look.rgb(), 0xFFFFFF, STAR_LIGHT);
		float length = arm * (0.35f + 0.65f * light);
		canvas.softLight(x, y, length * STAR_HALO, argb(Math.round(starAlpha * STAR_HALO_LIGHT), rgb));
		int reach = Math.max(2, Math.round(length / STAR_UNIT));
		int thick = Math.max(1, Math.round(reach * STAR_THICKNESS));
		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(STAR_UNIT, STAR_UNIT);
		int color = argb(starAlpha, rgb);
		// from the thin long cross to the thick short one: each a little shorter, so the arms taper
		for (int half = 0; half < thick; half++) {
			int along = Math.max(half + 1, Math.round(reach * (1f - (float) Math.sqrt(half / (float) thick))));
			graphics.fill(-along, -half, along + 1, half + 1, color);
			graphics.fill(-half, -along, half + 1, along + 1, color);
		}
		int core = Math.max(1, thick / 2);
		graphics.fill(-core, -core, core + 1, core + 1, argb(starAlpha, TitleShine.mix(rgb, 0xFFFFFF, 0.75f)));
		pose.popMatrix();
	}

	/** The second line: calm, in its own colors, with the same shadow; it only fades with the title. */
	private static void secondLine(Canvas canvas, Component subtitle, int alpha) {
		if (subtitle != lineOf) {
			lineOf = subtitle;
			line = runs(subtitle);
		}
		float width = 0f;
		for (Run run : line) {
			width += width(canvas, run.text(), LINE_SCALE);
		}
		float shadow = Draw.pixelFont() ? LINE_SCALE : 1f;
		float x = -width / 2f;
		for (Run run : line) {
			int shadowColor = Draw.pixelFont() ? argb(alpha, TitleShine.mix(0x000000, run.rgb(), SHADOW_SHARE)) : argb(alpha * SMOOTH_SHADOW_ALPHA / 255, 0x000000);
			text(canvas, run.text(), x + shadow, LINE_TOP + shadow, LINE_SCALE, shadowColor);
			text(canvas, run.text(), x, LINE_TOP, LINE_SCALE, argb(alpha, run.rgb()));
			x += width(canvas, run.text(), LINE_SCALE);
		}
	}

	private static List<Run> runs(Component text) {
		List<Run> runs = new ArrayList<>();
		if (text != null) {
			text.visit((style, part) -> {
				if (!part.isEmpty()) {
					runs.add(new Run(part, style.getColor() == null ? 0xFFFFFF : style.getColor().getValue()));
				}
				return Optional.empty();
			}, Style.EMPTY);
		}
		return runs;
	}

	private static int argb(int alpha, int rgb) {
		return Math.clamp(alpha, 0, 255) << 24 | rgb & 0xFFFFFF;
	}
}
