package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.experimental.draw.Draw;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * How a panel comes and goes: it fades, enters from slightly above and grows a little, like a card being laid down.
 * <pre>{@code
 * float alpha = PanelEntrance.begin(graphics, shown, width);
 * try {
 *     // the panel
 * } finally {
 *     PanelEntrance.end(graphics, alpha);
 * }
 * }</pre>
 * A pair of calls and no body to run, so a frame makes no object.
 */
public final class PanelEntrance {
	private static final float FROM_ABOVE = -8f;
	private static final float SMALLEST = 0.94f;
	private static final float GROWTH = 0.06f;

	private PanelEntrance() {
	}

	/**
	 * @param shown how far the panel is in, 0 to 1; a spring may go beyond
	 * @param width the panel's width, as it grows from its middle
	 * @return the opacity before, for {@link #end}
	 */
	public static float begin(GuiGraphicsExtractor graphics, float shown, int width) {
		float amount = Mth.clamp(shown, 0f, 1f);
		float alphaBefore = Draw.alpha();
		Draw.setAlpha(alphaBefore * amount);
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(0f, (1f - amount) * FROM_ABOVE);
		pose.translate(width / 2f, 0f);
		pose.scale(SMALLEST + GROWTH * amount, SMALLEST + GROWTH * amount);
		pose.translate(-width / 2f, 0f);
		return alphaBefore;
	}

	public static void end(GuiGraphicsExtractor graphics, float alphaBefore) {
		graphics.pose().popMatrix();
		Draw.setAlpha(alphaBefore);
	}
}
