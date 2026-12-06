package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.api.draw.Canvas;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tabular numbers drawn with a digit cell measured once per frame land exactly where the remembered cell puts them, in both weights and when the
 * weights take turns (as in the Splits panel's rows).
 */
class TabularTextTest {
	/** A canvas whose characters have their own widths (the bold face a little wider), and which writes down every text drawn. */
	private static Canvas canvas(List<String> drawn) {
		return (Canvas) Proxy.newProxyInstance(Canvas.class.getClassLoader(), new Class<?>[] {Canvas.class}, (proxy, method, args) -> {
			switch (method.getName()) {
				case "widthScaled", "boldWidthScaled" -> {
					String text = (String) args[0];
					float scale = (Float) args[1];
					float width = 0;
					for (int i = 0; i < text.length(); i++) {
						char c = text.charAt(i);
						width += (c == '1' ? 3.5f : c == ':' || c == '.' ? 2f : 5f + (c % 3) * 0.25f) + (method.getName().startsWith("bold") ? 0.5f : 0f);
					}
					return width * scale;
				}
				case "textAtScaled", "textAtScaledBold" -> {
					drawn.add(method.getName() + " " + args[0] + " " + args[1] + " " + args[2] + " " + args[3] + " " + args[4]);
					return null;
				}
				default -> throw new UnsupportedOperationException(method.getName());
			}
		});
	}

	@Test
	void measuredCellDrawsTheSameAsTheRememberedOne() {
		String[] texts = {"1:12.05", "0:31.40", "−1.2", "+10.8", "00:00.00", "9:59.99"};
		float[] scales = {0.75f, 1f, 1.5f};
		List<String> remembered = new ArrayList<>();
		List<String> measured = new ArrayList<>();
		Canvas before = canvas(remembered);
		Canvas after = canvas(measured);
		for (float scale : scales) {
			float boldCell = TabularText.measureCell(after, scale, true);
			float regularCell = TabularText.measureCell(after, scale, false);
			for (String text : texts) {
				// the weights take turns, as a row's time, tick time and difference do
				TabularText.drawRight(before, text, 200f, 10f, scale, true, 0xFFFFFFFF);
				TabularText.drawRight(before, text, 150f, 10f, scale, false, 0xFF888888);
				TabularText.draw(before, text, 20f, 30f, scale, true, 0xFFFFFFFF);
				TabularText.drawRight(after, text, 200f, 10f, scale, true, 0xFFFFFFFF, boldCell);
				TabularText.drawRight(after, text, 150f, 10f, scale, false, 0xFF888888, regularCell);
				TabularText.draw(after, text, 20f, 30f, scale, true, 0xFFFFFFFF, boldCell);
				assertEquals(TabularText.width(before, text, scale, true), TabularText.width(after, text, scale, true, boldCell));
				assertEquals(TabularText.width(before, text, scale, false), TabularText.width(after, text, scale, false, regularCell));
			}
		}
		assertEquals(remembered, measured);
	}
}
