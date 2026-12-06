package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The corpse spots bundled with the add-on (2026-11-29): SkyHanni-REPO's list of the fixed corpse spots per shaft code (its
 * {@code constants/FrozenCorpses.json}, MIT, credited), converted once into our own format in {@link #RESOURCE}. They start as guesses like the
 * player's own spots; the player's visits count against them in the own file ({@link CorpseSpotStore}, source {@code BUNDLED}), and this list is
 * never written. SkyHanni writes a spot as "x:y:z" with y one above the corpse's armor stand; our spots are the stand's block, so y less one.
 */
public final class BundledCorpseSpots implements CorpseSpotSource {
	public static final String RESOURCE = "/assets/lumio-skyblock/skyblock/mining/corpse_spots.json";

	private final Map<String, List<CorpseSpotStore.Spot>> byShaft;

	private BundledCorpseSpots(Map<String, List<CorpseSpotStore.Spot>> byShaft) {
		this.byShaft = byShaft;
	}

	@Override
	public List<CorpseSpotStore.Spot> spots(String code) {
		List<CorpseSpotStore.Spot> spots = byShaft.get(code);
		return spots == null ? List.of() : spots;
	}

	/** @return the codes of the shafts the list has spots of */
	public List<String> codes() {
		return List.copyOf(byShaft.keySet());
	}

	/** @return the spot of this list within {@link CorpseSpotStore#MERGE_BLOCKS} of a block in a shaft, or null */
	public CorpseSpotStore.Spot near(String code, int x, int y, int z) {
		for (CorpseSpotStore.Spot spot : spots(code)) {
			if (spot.near(x, y, z)) {
				return spot;
			}
		}
		return null;
	}

	/** @return the bundled list, read from the add-on's jar; an empty one when it cannot be read */
	public static BundledCorpseSpots load() {
		try (InputStream in = BundledCorpseSpots.class.getResourceAsStream(RESOURCE)) {
			if (in != null) {
				return of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
		} catch (IOException e) {
			Logs.warn("The bundled corpse spots could not be read", e);
		}
		return new BundledCorpseSpots(Map.of());
	}

	/** @return the list read from our format (the bundled resource): every spot of it with the source {@code BUNDLED} */
	public static BundledCorpseSpots of(String json) {
		CorpseSpotStore read = CorpseSpotStore.fromJson(json);
		Map<String, List<CorpseSpotStore.Spot>> byShaft = new TreeMap<>();
		for (String code : read.codes()) {
			List<CorpseSpotStore.Spot> spots = new ArrayList<>();
			for (CorpseSpotStore.Spot spot : read.spots(code)) {
				spots.add(new CorpseSpotStore.Spot(spot.x(), spot.y(), spot.z(), CorpseSpotStore.Source.BUNDLED));
			}
			byShaft.put(code, List.copyOf(spots));
		}
		return new BundledCorpseSpots(Map.copyOf(byShaft));
	}

	/**
	 * Converts SkyHanni-REPO's list into our format, once, for the resource: {"locations": {"TOPA_1": ["-160:5:-157", ...]}} becomes
	 * {"version": 1, "shafts": {"TOPA_1": [{"x": -160, "y": 4, "z": -157, "source": "bundled", "seen": 0, "empty": 0, "kinds": {}}]}}.
	 */
	public static String fromSkyHanni(String json) {
		JsonObject locations = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("locations");
		JsonObject shafts = new JsonObject();
		for (Map.Entry<String, JsonElement> shaft : new TreeMap<>(locations.asMap()).entrySet()) {
			JsonArray spots = new JsonArray();
			for (JsonElement element : shaft.getValue().getAsJsonArray()) {
				String[] parts = element.getAsString().split(":");
				JsonObject spot = new JsonObject();
				spot.addProperty("x", Integer.parseInt(parts[0].strip()));
				// one above the armor stand in SkyHanni's list: the stand's block here
				spot.addProperty("y", Integer.parseInt(parts[1].strip()) - 1);
				spot.addProperty("z", Integer.parseInt(parts[2].strip()));
				spot.addProperty("source", "bundled");
				spot.addProperty("seen", 0);
				spot.addProperty("empty", 0);
				spot.add("kinds", new JsonObject());
				spots.add(spot);
			}
			shafts.add(shaft.getKey(), spots);
		}
		JsonObject root = new JsonObject();
		root.addProperty("version", CorpseSpotStore.VERSION);
		root.addProperty("from", "SkyHanni-REPO constants/FrozenCorpses.json (MIT), y one less (the armor stand's block)");
		root.add("shafts", shafts);
		return root.toString();
	}
}
