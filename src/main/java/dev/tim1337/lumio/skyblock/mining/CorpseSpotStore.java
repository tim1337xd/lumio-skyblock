package dev.tim1337.lumio.skyblock.mining;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The corpse spots the player has seen, per shaft code ("TOPA_1"): the corpses of a shaft lie on fixed spots of its layout, which kind lies on a
 * spot changes from visit to visit, and not every spot is used each time. A spot belongs to the shaft, not to a kind: corpses seen within
 * {@link #MERGE_BLOCKS} of each other are one spot. Each keeps how often a corpse was seen there and how often it was found empty, so a rate per spot
 * exists, and the kinds seen there as a statistic only. Read and written as JSON; plain logic, tested without the game.
 */
public final class CorpseSpotStore implements CorpseSpotSource {
	/** Corpses this close (in blocks, straight) are on the same spot: a stand's position drifts a little between visits. */
	public static final double MERGE_BLOCKS = 2.0;
	/** The format of the stored file; a newer one is read as far as it can be. */
	static final int VERSION = 1;
	/** Bounds the file: a shaft has a handful of spots, so more are noise. */
	private static final int MOST_SPOTS_PER_SHAFT = 32;
	private static final int MOST_SHAFTS = 64;
	/** A bundled spot visited and found empty this often with no corpse ever seen there is doubtful (listed for debug tools, never deleted). */
	static final int DOUBTFUL_EMPTY = 3;

	/** Where a spot comes from: the player's own visits, or the list bundled with the add-on, whose counts are kept here. */
	public enum Source {
		OWN, BUNDLED
	}

	/** A spot: its block, how often a corpse was seen there and how often it was empty, and the kinds seen there. */
	public static final class Spot {
		final int x;
		final int y;
		final int z;
		final Source source;
		int seen;
		int empty;
		final Map<CorpseKind, Integer> kinds = new EnumMap<>(CorpseKind.class);

		Spot(int x, int y, int z, Source source) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.source = source;
		}

		public Source source() {
			return source;
		}

		public int x() {
			return x;
		}

		public int y() {
			return y;
		}

		public int z() {
			return z;
		}

		public int seen() {
			return seen;
		}

		public int empty() {
			return empty;
		}

		/** @return how many times each kind was seen here */
		public Map<CorpseKind, Integer> kinds() {
			return Map.copyOf(kinds);
		}

		/** @return how likely a corpse lies here, from what was seen: an unseen spot counts as even (Laplace's rule) */
		public double likelihood() {
			return (seen + 1.0) / (seen + empty + 2.0);
		}

		/** @return whether a block lies within {@link #MERGE_BLOCKS} of this spot */
		public boolean near(int bx, int by, int bz) {
			double dx = bx - x;
			double dy = by - y;
			double dz = bz - z;
			return dx * dx + dy * dy + dz * dz <= MERGE_BLOCKS * MERGE_BLOCKS;
		}
	}

	private final Map<String, List<Spot>> byShaft = new TreeMap<>();
	private boolean dirty;

	@Override
	public List<Spot> spots(String code) {
		List<Spot> spots = byShaft.get(code);
		return spots == null ? List.of() : List.copyOf(spots);
	}

	/** @return the shafts with spots, by code */
	public List<String> codes() {
		return List.copyOf(byShaft.keySet());
	}

	/**
	 * A corpse of a kind was seen at a block in a shaft: on its spot, or a new spot.
	 *
	 * @param source {@link Source#BUNDLED} where it lies on a spot of the bundled list (then the block is that spot's), else {@link Source#OWN}
	 */
	public void seen(String code, int x, int y, int z, CorpseKind kind, Source source) {
		Spot spot = spotAt(code, x, y, z, source);
		if (spot != null) {
			spot.seen++;
			spot.kinds.merge(kind, 1, Integer::sum);
			dirty = true;
		}
	}

	/** A spot was visited and no corpse lay there: counted here also for a spot of the bundled list, which is never written. */
	public void empty(String code, int x, int y, int z, Source source) {
		Spot spot = spotAt(code, x, y, z, source);
		if (spot != null) {
			spot.empty++;
			dirty = true;
		}
	}

	/** @return the spot at a block, or a new one where none is near; null where the file holds as many as it may */
	private Spot spotAt(String code, int x, int y, int z, Source source) {
		List<Spot> spots = byShaft.get(code);
		if (spots != null) {
			for (Spot spot : spots) {
				if (spot.near(x, y, z)) {
					return spot;
				}
			}
		}
		if (spots == null && byShaft.size() >= MOST_SHAFTS || spots != null && spots.size() >= MOST_SPOTS_PER_SHAFT) {
			return null;
		}
		Spot spot = new Spot(x, y, z, source);
		byShaft.computeIfAbsent(code, key -> new ArrayList<>()).add(spot);
		return spot;
	}

	/** @return the spots of the bundled list that were visited and empty at least {@link #DOUBTFUL_EMPTY} times with no corpse ever seen, by code */
	public Map<String, List<Spot>> doubtful() {
		Map<String, List<Spot>> doubtful = new TreeMap<>();
		byShaft.forEach((code, spots) -> spots.stream().filter(spot -> spot.source == Source.BUNDLED && spot.seen == 0 && spot.empty >= DOUBTFUL_EMPTY)
			.forEach(spot -> doubtful.computeIfAbsent(code, key -> new ArrayList<>()).add(spot)));
		return doubtful;
	}

	/** @return whether anything changed since it was last written, and from now on not */
	public boolean takeDirty() {
		boolean was = dirty;
		dirty = false;
		return was;
	}

	/** @return the spots as JSON: {"version": 1, "shafts": {"TOPA_1": [{"x":, "y":, "z":, "seen":, "empty":, "kinds": {"LAPIS": 2}}]}} */
	public JsonObject toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("version", VERSION);
		JsonObject shafts = new JsonObject();
		for (Map.Entry<String, List<Spot>> shaft : byShaft.entrySet()) {
			JsonArray spots = new JsonArray();
			for (Spot spot : shaft.getValue()) {
				JsonObject one = new JsonObject();
				one.addProperty("x", spot.x);
				one.addProperty("y", spot.y);
				one.addProperty("z", spot.z);
				one.addProperty("source", spot.source.name().toLowerCase(java.util.Locale.ROOT));
				one.addProperty("seen", spot.seen);
				one.addProperty("empty", spot.empty);
				JsonObject kinds = new JsonObject();
				spot.kinds.forEach((kind, count) -> kinds.addProperty(kind.name(), count));
				one.add("kinds", kinds);
				spots.add(one);
			}
			shafts.add(shaft.getKey(), spots);
		}
		root.add("shafts", shafts);
		return root;
	}

	/** @return the spots read from JSON; what cannot be read is left out, so a damaged file loses only its damaged parts */
	public static CorpseSpotStore fromJson(String text) {
		CorpseSpotStore store = new CorpseSpotStore();
		try {
			JsonElement parsed = JsonParser.parseString(text);
			if (!parsed.isJsonObject() || !(parsed.getAsJsonObject().get("shafts") instanceof JsonObject shafts)) {
				return store;
			}
			for (Map.Entry<String, JsonElement> shaft : shafts.entrySet()) {
				if (!shaft.getValue().isJsonArray() || store.byShaft.size() >= MOST_SHAFTS) {
					continue;
				}
				List<Spot> spots = new ArrayList<>();
				for (JsonElement element : shaft.getValue().getAsJsonArray()) {
					if (spots.size() >= MOST_SPOTS_PER_SHAFT || !(element instanceof JsonObject one) || !one.has("x") || !one.has("y") || !one.has("z")) {
						continue;
					}
					try {
						Source source = one.has("source") && "bundled".equalsIgnoreCase(one.get("source").getAsString()) ? Source.BUNDLED : Source.OWN;
						Spot spot = new Spot(one.get("x").getAsInt(), one.get("y").getAsInt(), one.get("z").getAsInt(), source);
						spot.seen = Math.max(0, one.has("seen") ? one.get("seen").getAsInt() : 0);
						spot.empty = Math.max(0, one.has("empty") ? one.get("empty").getAsInt() : 0);
						if (one.get("kinds") instanceof JsonObject kinds) {
							for (Map.Entry<String, JsonElement> kind : kinds.entrySet()) {
								CorpseKind known = CorpseKind.byTitle(kind.getKey());
								if (known != null) {
									spot.kinds.put(known, Math.max(0, kind.getValue().getAsInt()));
								}
							}
						}
						spots.add(spot);
					} catch (RuntimeException unreadable) {
						// this spot only
					}
				}
				if (!spots.isEmpty()) {
					store.byShaft.put(shaft.getKey(), spots);
				}
			}
		} catch (RuntimeException unreadable) {
			// not JSON: an empty store, the next save writes a good file
		}
		return store;
	}
}
