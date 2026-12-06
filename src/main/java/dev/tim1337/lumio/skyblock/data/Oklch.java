package dev.tim1337.lumio.skyblock.data;

/**
 * Colors in OKLCH, a perceptual space (Björn Ottosson's Oklab in polar form): lightness from 0 to 1, chroma (how colorful) and hue as an angle.
 * A color made lighter there keeps the hue the eye sees, which mixing toward white does not: that turns purple pink and blue lavender. Plain
 * math, tested without the game.
 */
final class Oklch {
	/** How many halvings find the most chroma that fits the screen's colors at a lightness: far finer than one step of 8 bits. */
	private static final int CHROMA_STEPS = 20;
	/** How far a channel may lie outside of 0 to 1 and still count as a screen color: rounding to 8 bits takes it in. */
	private static final double GAMUT_SLACK = 1e-4;
	private static final double DEGREES = 360;

	private Oklch() {
	}

	/** @return the color (0xRRGGBB, alpha ignored) as {lightness, chroma, hue in degrees} */
	static double[] of(int rgb) {
		double r = linear(rgb >> 16 & 0xFF);
		double g = linear(rgb >> 8 & 0xFF);
		double b = linear(rgb & 0xFF);
		double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
		double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
		double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
		double lightness = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s;
		double a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s;
		double bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s;
		double hue = Math.toDegrees(Math.atan2(bb, a));
		return new double[] {lightness, Math.hypot(a, bb), hue < 0 ? hue + DEGREES : hue};
	}

	/**
	 * @return the color at a lightness and hue (0xRRGGBB), with the chroma asked for, or less where the screen cannot show that much at this
	 *         lightness: only as much less as it must, the lightness and the hue kept
	 */
	static int toRgb(double lightness, double chroma, double hue) {
		double[] linear = new double[3];
		if (inGamut(lightness, chroma, hue, linear)) {
			return rgb(linear);
		}
		double low = 0;
		double high = chroma;
		inGamut(lightness, 0, hue, linear);
		double[] found = linear.clone();
		for (int i = 0; i < CHROMA_STEPS; i++) {
			double middle = (low + high) / 2;
			if (inGamut(lightness, middle, hue, linear)) {
				low = middle;
				found = linear.clone();
			} else {
				high = middle;
			}
		}
		return rgb(found);
	}

	/** Writes the linear red, green and blue of a color into {@code out}. @return whether the screen can show it */
	private static boolean inGamut(double lightness, double chroma, double hue, double[] out) {
		double radians = Math.toRadians(hue);
		double a = chroma * Math.cos(radians);
		double b = chroma * Math.sin(radians);
		double l = cube(lightness + 0.3963377774 * a + 0.2158037573 * b);
		double m = cube(lightness - 0.1055613458 * a - 0.0638541728 * b);
		double s = cube(lightness - 0.0894841775 * a - 1.2914855480 * b);
		out[0] = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s;
		out[1] = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s;
		out[2] = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s;
		for (double channel : out) {
			if (channel < -GAMUT_SLACK || channel > 1 + GAMUT_SLACK) {
				return false;
			}
		}
		return true;
	}

	private static int rgb(double[] linear) {
		return channel(linear[0]) << 16 | channel(linear[1]) << 8 | channel(linear[2]);
	}

	private static double cube(double value) {
		return value * value * value;
	}

	private static double linear(int channel) {
		double value = channel / 255.0;
		return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
	}

	private static int channel(double linear) {
		double clamped = Math.min(1, Math.max(0, linear));
		double value = clamped <= 0.0031308 ? clamped * 12.92 : 1.055 * Math.pow(clamped, 1 / 2.4) - 0.055;
		return (int) Math.round(value * 255);
	}
}
