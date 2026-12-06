package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The Hub's warp points the warp hint knows, in the order the settings list them. Where each lands and the word of its /warp command come from the
 * data file {@code skyblock/diana/warps.json}, made from recordings in the game; a warp the file does not know is never hinted.
 */
enum DianaWarps {
	HUB("Hub", true), CASTLE("Castle", true), DARK_AUCTION("Dark Auction", true), MUSEUM("Museum", true), WIZARD("Wizard", false), CRYPTS("Crypts", false),
	STONKS("Stonks", false);

	private static final String DATA = "/assets/lumio-skyblock/skyblock/diana/warps.json";
	/** A warp's command word: letters only, as the server's warp names are. */
	private static final Pattern WORD = Pattern.compile("^[a-z_]{1,24}$");
	private static final double MOST_COORDINATE = 30_000_000;
	/** A warp's extra blocks for an awkward landing are at most this many. */
	private static final double MOST_EXTRA = 100;
	private static final Map<DianaWarps, WarpHint.Point> POINTS = new EnumMap<>(DianaWarps.class);

	static {
		try (InputStream in = DianaWarps.class.getResourceAsStream(DATA)) {
			if (in != null) {
				read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			}
		} catch (Exception e) {
			Logs.warn("Diana: the warps could not be read", e);
		}
	}

	private final String title;
	/** Whether it is on in "Warps to use" at first: the warps every player has. */
	private final boolean onAtFirst;

	DianaWarps(String title, boolean onAtFirst) {
		this.title = title;
		this.onAtFirst = onAtFirst;
	}

	String title() {
		return title;
	}

	boolean onAtFirst() {
		return onAtFirst;
	}

	/** @return where it lands and its command, or null while the data file does not know it */
	WarpHint.Point point() {
		return POINTS.get(this);
	}

	/** Reads the warps: {"warps": {"CASTLE": {"command": "castle", "x": .., "y": .., "z": ..}}}; a warp with anything odd is left out. */
	static void read(JsonObject root) {
		if (!root.has("warps") || !root.get("warps").isJsonObject()) {
			return;
		}
		for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("warps").entrySet()) {
			for (DianaWarps warp : values()) {
				if (warp.name().equals(entry.getKey()) && entry.getValue().isJsonObject()) {
					WarpHint.Point point = point(warp, entry.getValue().getAsJsonObject());
					if (point != null) {
						POINTS.put(warp, point);
					}
				}
			}
		}
	}

	private static WarpHint.Point point(DianaWarps warp, JsonObject json) {
		try {
			String command = json.get("command").getAsString();
			double x = json.get("x").getAsDouble();
			double y = json.get("y").getAsDouble();
			double z = json.get("z").getAsDouble();
			double extra = json.has("extra") ? json.get("extra").getAsDouble() : 0;
			if (!WORD.matcher(command).matches() || Math.abs(x) > MOST_COORDINATE || Math.abs(z) > MOST_COORDINATE || extra < 0 || extra > MOST_EXTRA) {
				return null;
			}
			return new WarpHint.Point(warp.title, command, x, y, z, extra);
		} catch (RuntimeException e) {
			return null;
		}
	}
}
