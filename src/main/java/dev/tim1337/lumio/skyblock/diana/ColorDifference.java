package dev.tim1337.lumio.skyblock.diana;

/**
 * How different two colors look, as CIEDE2000 (the CIE's formula of 2000) on sRGB colors through CIELAB with the D65 white: about 1 is the least a
 * person tells apart side by side, above 10 they read as different colors. Asked only when a setting changes, never per frame.
 */
final class ColorDifference {
	private static final double D65_X = 0.95047;
	private static final double D65_Z = 1.08883;
	private static final double LAB_EPSILON = 216.0 / 24389.0;
	private static final double LAB_KAPPA = 24389.0 / 27.0;
	private static final double POW_25_7 = Math.pow(25.0, 7.0);

	private ColorDifference() {
	}

	/** @return the CIEDE2000 difference of two colors given as 0xRRGGBB */
	static double ciede2000(int rgbA, int rgbB) {
		double[] a = lab(rgbA);
		double[] b = lab(rgbB);
		double chromaMean = (Math.hypot(a[1], a[2]) + Math.hypot(b[1], b[2])) / 2.0;
		double g = 0.5 * (1.0 - Math.sqrt(Math.pow(chromaMean, 7.0) / (Math.pow(chromaMean, 7.0) + POW_25_7)));
		double a1 = (1.0 + g) * a[1];
		double a2 = (1.0 + g) * b[1];
		double c1 = Math.hypot(a1, a[2]);
		double c2 = Math.hypot(a2, b[2]);
		double h1 = hue(a[2], a1);
		double h2 = hue(b[2], a2);
		double deltaL = b[0] - a[0];
		double deltaC = c2 - c1;
		double deltaHue = c1 * c2 == 0.0 ? 0.0 : wrap(h2 - h1);
		double deltaH = 2.0 * Math.sqrt(c1 * c2) * Math.sin(Math.toRadians(deltaHue / 2.0));
		double lMean = (a[0] + b[0]) / 2.0;
		double cMean = (c1 + c2) / 2.0;
		double hMean = h1 + h2;
		if (c1 * c2 != 0.0) {
			if (Math.abs(h1 - h2) > 180.0) {
				hMean += hMean < 360.0 ? 360.0 : -360.0;
			}
			hMean /= 2.0;
		}
		double t = 1.0 - 0.17 * cos(hMean - 30.0) + 0.24 * cos(2.0 * hMean) + 0.32 * cos(3.0 * hMean + 6.0) - 0.20 * cos(4.0 * hMean - 63.0);
		double turn = 30.0 * Math.exp(-Math.pow((hMean - 275.0) / 25.0, 2.0));
		double rc = 2.0 * Math.sqrt(Math.pow(cMean, 7.0) / (Math.pow(cMean, 7.0) + POW_25_7));
		double lShift = Math.pow(lMean - 50.0, 2.0);
		double sl = 1.0 + 0.015 * lShift / Math.sqrt(20.0 + lShift);
		double sc = 1.0 + 0.045 * cMean;
		double sh = 1.0 + 0.015 * cMean * t;
		double rt = -Math.sin(Math.toRadians(2.0 * turn)) * rc;
		double l = deltaL / sl;
		double c = deltaC / sc;
		double h = deltaH / sh;
		return Math.sqrt(l * l + c * c + h * h + rt * c * h);
	}

	private static double hue(double b, double a) {
		double degrees = Math.toDegrees(Math.atan2(b, a));
		return degrees < 0.0 ? degrees + 360.0 : degrees;
	}

	private static double wrap(double degrees) {
		return degrees > 180.0 ? degrees - 360.0 : degrees < -180.0 ? degrees + 360.0 : degrees;
	}

	private static double cos(double degrees) {
		return Math.cos(Math.toRadians(degrees));
	}

	/** @return a color as CIELAB: lightness, a, b */
	private static double[] lab(int rgb) {
		double r = linear(rgb >> 16 & 0xFF);
		double g = linear(rgb >> 8 & 0xFF);
		double b = linear(rgb & 0xFF);
		double x = f((r * 0.4124 + g * 0.3576 + b * 0.1805) / D65_X);
		double y = f(r * 0.2126 + g * 0.7152 + b * 0.0722);
		double z = f((r * 0.0193 + g * 0.1192 + b * 0.9505) / D65_Z);
		return new double[] {116.0 * y - 16.0, 500.0 * (x - y), 200.0 * (y - z)};
	}

	private static double linear(int channel) {
		double v = channel / 255.0;
		return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	private static double f(double t) {
		return t > LAB_EPSILON ? Math.cbrt(t) : (LAB_KAPPA * t + 16.0) / 116.0;
	}
}
