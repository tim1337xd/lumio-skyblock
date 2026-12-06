package dev.tim1337.lumio.skyblock.fishing;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * What happened on one use of the Hotspot Radar, for the debug tools (2026-11-28: in play no waypoint appeared): the flames taken and those left
 * out with why, the other particles near the trail's start, the estimates, whether a waypoint was shown and how the use ended. Written as one JSON
 * line through the debug hooks only while a debug tool listens. Plain data and text, so it is unit tested.
 */
final class RadarUse {
	/** Particles of other kinds this near the trail's start are counted: a radar that sends something else than flames shows here. */
	static final double NEAR_START = 3.0;

	private final long started;
	private final double[] eyes;
	private final double[] look;
	private int taken;
	private final Map<String, Integer> leftOut = new TreeMap<>();
	private final Map<String, Integer> otherParticles = new TreeMap<>();
	private int estimates;
	private double[] lastEstimate;
	private double lastSpread = Double.NaN;
	private boolean shown;
	private int[] shownBlock;

	RadarUse(long started, double eyeX, double eyeY, double eyeZ, double lookX, double lookY, double lookZ) {
		this.started = started;
		eyes = new double[] {eyeX, eyeY, eyeZ};
		look = new double[] {lookX, lookY, lookZ};
	}

	void taken() {
		taken++;
	}

	/** A flame that was not taken, with why: "far from the start" (the first), "too far from the last" (a later one), "trail full". */
	void leftOut(String why) {
		leftOut.merge(why, 1, Integer::sum);
	}

	/** A particle of another kind than the flame, near the trail's start. */
	void other(String kind) {
		otherParticles.merge(kind, 1, Integer::sum);
	}

	void estimate(RadarTrail.Estimate estimate) {
		estimates++;
		lastEstimate = new double[] {estimate.x(), estimate.y(), estimate.z()};
		lastSpread = estimate.spread();
	}

	void shown(int x, int y, int z) {
		shown = true;
		shownBlock = new int[] {x, y, z};
	}

	/** @return why no waypoint came, or "" when one was shown */
	String whyNone() {
		if (shown) {
			return "";
		}
		if (taken == 0) {
			return leftOut.isEmpty() ? "no flame came" : "no flame was taken";
		}
		if (taken < RadarCurve.LEAST_POINTS) {
			return "only " + taken + " flames taken";
		}
		return estimates == 0 ? "no estimate (the last flame moved it too far each time)" : "no estimate shown";
	}

	/** @return the use as one JSON line, ended for this reason ("trail ended", "new use", "radar off", "world changed") */
	String json(String ended, long now) {
		StringBuilder out = new StringBuilder(256);
		out.append("{\"kind\":\"use\",\"ms\":").append(now - started).append(",\"ended\":\"").append(ended).append('"');
		out.append(",\"eyes\":").append(numbers(eyes)).append(",\"look\":").append(numbers(look));
		out.append(",\"taken\":").append(taken).append(",\"left_out\":").append(counts(leftOut)).append(",\"other_particles\":").append(counts(otherParticles));
		out.append(",\"estimates\":").append(estimates);
		if (lastEstimate != null) {
			out.append(",\"last_estimate\":").append(numbers(lastEstimate)).append(",\"last_spread\":").append(round(lastSpread));
		}
		out.append(",\"shown\":").append(shown);
		if (shownBlock != null) {
			out.append(",\"block\":[").append(shownBlock[0]).append(',').append(shownBlock[1]).append(',').append(shownBlock[2]).append(']');
		}
		out.append(",\"why_none\":\"").append(whyNone()).append("\"}");
		return out.toString();
	}

	/** @return the line for a waypoint taken away, with why ("arrived", "timed out", "new use", "radar off") and how long it showed */
	static String removed(String why, long shownMillis) {
		return "{\"kind\":\"waypoint removed\",\"why\":\"" + why + "\",\"shown_ms\":" + shownMillis + "}";
	}

	/**
	 * @param how "bobber" (the player's bobber landed in the hotspot) or "standing" (the player stood in it)
	 * @return a guess against the hotspot it led to, as one JSON line: the error is across the ground, from the guess to the hotspot's middle
	 */
	static String judged(RadarTrail.Estimate guess, double spotX, double spotZ, double spotSize, String how, long sinceMillis) {
		double error = Math.hypot(guess.x() - spotX, guess.z() - spotZ);
		return "{\"kind\":\"guess\",\"source\":\"radar\",\"guess\":" + numbers(new double[] {guess.x(), guess.y(), guess.z()}) + ",\"spread\":"
			+ round(guess.spread()) + ",\"points\":" + guess.points() + ",\"truth\":[" + round(spotX) + "," + round(spotZ) + "],\"truth_from\":\"" + how
			+ "\",\"hotspot_size\":" + round(spotSize) + ",\"error\":" + round(error) + ",\"within_1\":" + (error <= 1.0) + ",\"after_ms\":" + sinceMillis + "}";
	}

	/** @return a guess no hotspot proved, with why ("new use", "world changed", "no hotspot reached in time") */
	static String unjudged(RadarTrail.Estimate guess, String why) {
		return "{\"kind\":\"guess\",\"source\":\"radar\",\"guess\":" + numbers(new double[] {guess.x(), guess.y(), guess.z()}) + ",\"spread\":"
			+ round(guess.spread()) + ",\"points\":" + guess.points() + ",\"truth\":null,\"why\":\"" + why + "\"}";
	}

	private static String numbers(double[] values) {
		return "[" + round(values[0]) + "," + round(values[1]) + "," + round(values[2]) + "]";
	}

	private static String round(double value) {
		return Double.isNaN(value) ? "null" : String.format(Locale.ROOT, "%.3f", value);
	}

	private static String counts(Map<String, Integer> map) {
		StringBuilder out = new StringBuilder("{");
		for (Map.Entry<String, Integer> entry : map.entrySet()) {
			out.append(out.length() > 1 ? "," : "").append('"').append(entry.getKey()).append("\":").append(entry.getValue());
		}
		return out.append('}').toString();
	}
}
