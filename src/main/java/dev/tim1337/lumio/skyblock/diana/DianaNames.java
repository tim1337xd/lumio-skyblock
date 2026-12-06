package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The names of the Diana mobs and drops as the game writes them, from the one data file {@code skyblock/diana/names.json}, by Lumio's own ids. The
 * names there start as examples from the mockup; the name-tag dump and recorded drop lines correct them in that one place.
 */
public final class DianaNames {
	private static final String DATA = "/assets/lumio-skyblock/skyblock/diana/names.json";
	private static final int MOST_NAME = 40;
	private static final Map<String, String> MOBS = new HashMap<>();
	private static final Map<String, String> DROPS = new HashMap<>();
	private static final String SPADE_ID = "ANCESTRAL_SPADE";
	private static String spade = SPADE_ID;

	static {
		try (InputStream in = DianaNames.class.getResourceAsStream(DATA)) {
			if (in == null) {
				Logs.warn("Diana: the names are missing from the jar", new IllegalStateException(DATA));
			} else {
				JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				read(root, "mobs", MOBS);
				read(root, "drops", DROPS);
				if (root.has("spade") && root.get("spade").isJsonObject() && root.getAsJsonObject("spade").has("id")) {
					spade = root.getAsJsonObject("spade").get("id").getAsString();
				}
			}
		} catch (Exception e) {
			Logs.warn("Diana: the names could not be read", e);
		}
	}

	private DianaNames() {
	}

	private static void read(JsonObject root, String group, Map<String, String> into) {
		if (!root.has(group) || !root.get(group).isJsonObject()) {
			return;
		}
		for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject(group).entrySet()) {
			if (entry.getValue().isJsonObject() && entry.getValue().getAsJsonObject().has("name")) {
				String name = entry.getValue().getAsJsonObject().get("name").getAsString().strip();
				if (!name.isEmpty() && name.length() <= MOST_NAME) {
					into.put(entry.getKey(), name);
				}
			}
		}
	}

	/** @return a mob's name, or one made from its id when the file has none */
	static String mob(String id) {
		return MOBS.getOrDefault(id, fromId(id));
	}

	/** @return a drop's name, or one made from its id when the file has none */
	static String drop(String id) {
		return DROPS.getOrDefault(id, fromId(id));
	}

	/** The spades that dig burrows and start a burrow guess: the Ancestral Spade and its upgrades (2026-11-28, from the item repository). */
	private static final java.util.Set<String> UPGRADED_SPADES = java.util.Set.of("ARCHAIC_SPADE", "DEIFIC_SPADE");

	/** @return whether a SkyBlock id is one of the spades, whose use starts a burrow guess */
	public static boolean spade(String id) {
		return id != null && (id.equals(spade) || UPGRADED_SPADES.contains(id));
	}

	/** @return "MINOS_HUNTER" as "Minos Hunter" */
	static String fromId(String id) {
		StringBuilder name = new StringBuilder();
		for (String word : id.toLowerCase(Locale.ROOT).split("_")) {
			if (!word.isEmpty()) {
				name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return name.toString();
	}
}
