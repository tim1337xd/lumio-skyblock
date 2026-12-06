package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the debug tools need to judge the burrow guess by themselves, while the player only plays (2026-11-28): every guess shown (from the spade
 * or the arrow, with what it is unsure about) and every burrow of the player's dug, with the burrow's block and kind from its particles. Probe
 * lines "Diana guess", "Diana dig", "Diana closed" (each guess that goes, and why), "Diana pick" (each next target), "Diana hint" (each time the warp
 * hint shows, changes or goes, with the targets and how long it had stood), "Diana warp key" (each press) and "Diana dug" (the burrow dug, with the
 * guess that led to it) of the diana category; the debug tools score each pick against the guess dug next. Does nothing
 * while no debug tool listens. The text is plain logic, unit tested.
 */
final class DianaProbe {
	/** A burrow's particles stop once it is dug: one seen this recently still counts as the one dug. */
	private static final long SEEN_MILLIS = 5_000L;
	/** The burrow dug lies this near the player (across the ground). */
	private static final double DUG_NEAR = 6.0;
	private static final int MOST_KEPT = 32;

	private record Seen(int[] block, DianaBurrow kind, long at) {
	}

	private final Map<Long, Seen> seen = new LinkedHashMap<>();

	/** A burrow's own particles during the ritual, on a block a burrow can be on: kept a few seconds, for the dig. */
	void seen(int[] block, DianaBurrow burrow, long now) {
		if (!DebugHooks.ACTIVE) {
			return;
		}
		long key = net.minecraft.core.BlockPos.asLong(block[0], block[1], block[2]);
		Seen before = seen.remove(key);
		// a treasure or mob burrow also shows the start burrow's particles: the more telling kind wins
		DianaBurrow taken = before != null && before.kind() != DianaBurrow.START && burrow == DianaBurrow.START ? before.kind() : burrow;
		seen.put(key, new Seen(block, taken, now));
		if (seen.size() > MOST_KEPT) {
			Iterator<Long> oldest = seen.keySet().iterator();
			oldest.next();
			oldest.remove();
		}
	}

	/** A guess was shown: from "spade" or "arrow"; near and far are the stretch's ends while it is one, else null. */
	void guess(String source, long use, int[] block, int[] near, int[] far, double score, int points, double[] player) {
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana guess " + guessJson(source, use, block, near, far, score, points, player));
		}
	}

	/** An arrow was read: "Diana arrow {...}" with its line, the blocks on it (the first is the guess) and whether some of its terrain is not known. */
	void arrow(long use, ArrowShape.Ray ray, java.util.List<int[]> blocks, boolean unknown) {
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana arrow " + arrowJson(use, ray, blocks, unknown));
		}
	}

	static String arrowJson(long use, ArrowShape.Ray ray, java.util.List<int[]> blocks, boolean unknown) {
		StringBuilder out = new StringBuilder(160);
		out.append("{\"use\":").append(use).append(",\"from\":").append(numbers(new double[] {ray.x(), ray.y(), ray.z()})).append(",\"direction\":[")
			.append(String.format(Locale.ROOT, "%.8f,%.8f,%.8f", ray.dx(), ray.dy(), ray.dz())).append("],\"unknown\":").append(unknown).append(",\"blocks\":[");
		for (int i = 0; i < blocks.size(); i++) {
			out.append(i == 0 ? "" : ",").append(block(blocks.get(i)));
		}
		return out.append("]}").toString();
	}

	/** A line said a burrow of the player's was dug ("burrow", "chain done", "mob" with its name): the nearest burrow seen lately is the one. */
	void dug(String line, String mob, double[] player, long now) {
		if (!DebugHooks.ACTIVE) {
			return;
		}
		Seen nearest = null;
		double best = DUG_NEAR;
		for (Seen burrow : seen.values()) {
			double distance = Math.hypot(burrow.block()[0] + 0.5 - player[0], burrow.block()[2] + 0.5 - player[2]);
			if (now - burrow.at() <= SEEN_MILLIS && distance <= best) {
				best = distance;
				nearest = burrow;
			}
		}
		DebugHooks.log(SkyBlockDebug.DIANA, "Diana dig " + digJson(line, mob, nearest == null ? null : nearest.block(),
			nearest == null ? null : nearest.kind().name().toLowerCase(Locale.ROOT), player));
	}

	/** A guess went, and why ({@link DianaTargets.Closing}): "Diana closed {...}". */
	void closed(DianaTargets.Target guess, String why) {
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana closed " + closedJson(guess.id, guess.source, guess.use, guess.block, why));
		}
	}

	/** The next target changed: "Diana pick {...}", with how it was picked and the guesses open then. */
	void pick(int id, WarpHint.Pick pick, List<double[]> guesses) {
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana pick " + pickJson(id, pick, guesses));
		}
	}

	/** The warp hint as last told: its warp (null for none), the current target, and since when the warp stood. */
	private String hintWarp;
	private int hintTarget = -1;
	private long hintSince;

	/**
	 * The warp hint came, changed or went, or its target changed under it: "Diana hint {...}" (2026-12-02), so a session shows how long each hint
	 * stood and what took its place.
	 *
	 * @param target the next target, or null for none or a shared rare mob (its id then tells)
	 * @param chain  the running chain's guess, or null
	 */
	void hint(DianaWarpsFeature warps, DianaTargets.Target target, int targetId, DianaTargets.Target chain, long now) {
		if (!DebugHooks.ACTIVE) {
			return;
		}
		String warp = warps.hint() == null ? null : warps.hint().warp().command();
		boolean same = java.util.Objects.equals(warp, hintWarp);
		if (same && (warp == null || targetId == hintTarget)) {
			return;
		}
		DebugHooks.log(SkyBlockDebug.DIANA, "Diana hint " + hintJson(warp, hintWarp, hintWarp == null ? 0 : now - hintSince, targetId, target, chain,
			warps.setting(), DianaFeature.playerFeet()));
		hintSince = same ? hintSince : now;
		hintWarp = warp;
		hintTarget = targetId;
	}

	/** The warp key was pressed: "Diana warp key {...}" with the warp sent, or null when no hint stood (or a screen was open). */
	static void key(String sent, boolean guessComing) {
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana warp key {\"sent\":" + text(sent) + ",\"coming\":" + guessComing + "}");
		}
	}

	/** @return a hint's change as one JSON line: the warp now and before, how long that one stood, the next target and the chain's guess */
	static String hintJson(String warp, String before, long stood, int targetId, DianaTargets.Target target, DianaTargets.Target chain, String setting,
		double[] player) {
		return "{\"warp\":" + text(warp) + ",\"before\":" + text(before) + ",\"stood\":" + stood + ",\"target\":" + targetId + ",\"kind\":"
			+ text(target == null ? null : target.kind.name().toLowerCase(Locale.ROOT)) + ",\"block\":" + (target == null ? "null" : block(target.block)) + ",\"chain\":"
			+ (chain == null ? -1 : chain.id) + ",\"chainBlock\":" + (chain == null ? "null" : block(chain.block)) + ",\"set\":" + text(setting) + ",\"player\":"
			+ numbers(player) + "}";
	}

	private static String text(String value) {
		return value == null ? "null" : "\"" + value + "\"";
	}

	/** A burrow of the player's was dug (the marker's own): "Diana dug {...}" with the guess that led to it, the line to score the pick against. */
	void dugBurrow(DianaTargets.Target burrow, boolean mobOut) {
		if (DebugHooks.ACTIVE && burrow != null) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana dug {\"burrow\":" + burrow.id + ",\"guess\":" + burrow.fromGuess + ",\"block\":"
				+ block(burrow.block) + ",\"mob\":" + mobOut + "}");
		}
	}

	static String closedJson(int id, String source, long use, int[] block, String why) {
		return "{\"guess\":" + id + ",\"source\":\"" + source + "\",\"use\":" + use + ",\"block\":" + block(block) + ",\"why\":\"" + why + "\"}";
	}

	/** @return a pick as one JSON line: the target (-1 for none), looked at or cheapest, its way and cost, and the ids of the guesses open */
	static String pickJson(int id, WarpHint.Pick pick, List<double[]> guesses) {
		StringBuilder out = new StringBuilder(128);
		out.append("{\"guess\":").append(id).append(",\"looked\":").append(pick.looked()).append(",\"way\":\"")
			.append(pick.warp() == null ? "walk" : "warp " + pick.warp().command()).append("\",\"walk\":").append(round(pick.walk()))
			.append(",\"cost\":").append(round(pick.cost())).append(",\"open\":[");
		for (int i = 0; i < guesses.size(); i++) {
			out.append(i == 0 ? "" : ",").append((int) guesses.get(i)[3]);
		}
		return out.append("]}").toString();
	}

	/** Leaving the ritual or the Hub. */
	void clear() {
		seen.clear();
	}

	/** @return a guess as one JSON line; spread is half the stretch across the ground, or null for one place (its score tells how well it fits) */
	static String guessJson(String source, long use, int[] block, int[] near, int[] far, double score, int points, double[] player) {
		StringBuilder out = new StringBuilder(192);
		out.append("{\"source\":\"").append(source).append("\",\"use\":").append(use).append(",\"block\":").append(block(block));
		if (near != null && far != null) {
			out.append(",\"near\":").append(block(near)).append(",\"far\":").append(block(far)).append(",\"spread\":")
				.append(round(Math.hypot(far[0] - near[0], far[2] - near[2]) / 2));
		} else {
			out.append(",\"spread\":null");
		}
		out.append(",\"score\":").append(Double.isNaN(score) ? "null" : round(score)).append(",\"points\":").append(points);
		out.append(",\"player\":").append(numbers(player)).append(",\"distance\":")
			.append(round(Math.hypot(block[0] + 0.5 - player[0], block[2] + 0.5 - player[2]))).append('}');
		return out.toString();
	}

	/** @return a dig as one JSON line; block and kind are null when no burrow's particles were seen near the player */
	static String digJson(String line, String mob, int[] block, String kind, double[] player) {
		return "{\"line\":\"" + line + "\"" + (mob == null ? "" : ",\"mob\":\"" + mob + "\"") + ",\"block\":" + (block == null ? "null" : block(block))
			+ ",\"kind\":" + (kind == null ? "null" : "\"" + kind + "\"") + ",\"player\":" + numbers(player) + "}";
	}

	private static String block(int[] block) {
		return "[" + block[0] + "," + block[1] + "," + block[2] + "]";
	}

	private static String numbers(double[] values) {
		return "[" + round(values[0]) + "," + round(values[1]) + "," + round(values[2]) + "]";
	}

	private static String round(double value) {
		return String.format(Locale.ROOT, "%.3f", value);
	}
}
