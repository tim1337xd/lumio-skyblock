package dev.tim1337.lumio.skyblock.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An item as Coflnet prices it: what makes it this item and not just its id (enchants, stars, recombobulator, gems, reforge, attributes, a pet's level), what is sent about it, and how Coflnet's answers are read. External data: everything is bounded and
 * what is no number counts as nothing. Plain data, so it is unit tested with Coflnet's real answers.
 */
public final class ExactItem {
	private static final String ID = "id";
	private static final String PET_INFO = "petInfo";
	private static final String ENCHANTMENTS = "enchantments";
	/** Never sent: these say which single item it is and when it was made, which says nothing of its value. */
	private static final Set<String> NOT_SENT = Set.of("uuid", "timestamp", "originTag", "uniqueId", "spawnedFor", "bossId");
	/** Nor any text that is an id of the kind accounts and single items have, wherever it stands: with or without its dashes. */
	private static final Pattern AN_ID = Pattern.compile("[0-9a-fA-F]{8}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{12}");
	/** How deep an item's data is taken: an item's own data is a few levels deep; anything deeper is left out rather than sent. */
	private static final int MOST_DEPTH = 8;
	/** Nor anything that could name a person: an item can be signed, or kept for its owner. */
	private static final Pattern NAMES_SOMEONE = Pattern.compile("(?i)uuid|owner|player|signature|signed|profile|username|skull");
	/** Do not change an item's value: without anything else it is priced by its id alone. */
	private static final Set<String> SAYS_NOTHING = Set.of(ID, "uuid", "timestamp", "originTag", "uniqueId", "donated_museum", "stats_book", "quality");
	/** Coflnet's filter for a pet is by its experience, which finds no pet of exactly that much: its own site filters by the level and rarity. */
	private static final String PET_EXP_FILTER = "CostPerExpPlusBase";
	private static final String LEVEL_FILTER = "PetLevel";
	private static final String RARITY_FILTER = "Rarity";
	private static final Pattern PET_LEVEL = Pattern.compile("\\[Lvl (\\d{1,3})]");
	private static final String CRAFT_LIST = "craftPrice";
	/** The whole item again, under its base price: counting it would count the item twice. */
	private static final String SAME_ITEM = "id";
	private static final int MOST_PARTS = 256;
	private static final double MOST_COINS = 1e15;

	private ExactItem() {
	}

	/** @return whether anything about an item changes its value beyond its id, from the keys of its data */
	public static boolean relevant(Set<String> keys) {
		for (String key : keys) {
			if (!SAYS_NOTHING.contains(key)) {
				return true;
			}
		}
		return false;
	}

	private static JsonObject petInfo(JsonObject data) {
		if (!data.has(PET_INFO) || !data.get(PET_INFO).isJsonPrimitive()) {
			return null;
		}
		try {
			JsonElement parsed = JsonParser.parseString(data.get(PET_INFO).getAsString());
			return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** @return all that is sent about an item: its id, name and its own data, without what says which single item it is. Never the player's name, profile or anything else. */
	public static JsonObject request(String tag, String name, JsonObject data) {
		JsonObject extra = withoutIdentifiers(data, 0);
		JsonObject item = new JsonObject();
		item.addProperty("count", 1);
		item.addProperty("tag", tag);
		item.addProperty("itemName", name);
		if (data.has(ENCHANTMENTS) && data.get(ENCHANTMENTS).isJsonObject()) {
			item.add(ENCHANTMENTS, data.get(ENCHANTMENTS));
		}
		item.add("extraAttributes", extra);
		return item;
	}

	/**
	 * @return an object's data without what says which single item or which person it is, at every depth: those keys, any text that is such an id,
	 *         and a pet's data (a text of JSON) the same way; null for nesting deeper than {@link #MOST_DEPTH}
	 */
	private static JsonObject withoutIdentifiers(JsonObject data, int depth) {
		JsonObject kept = new JsonObject();
		for (Map.Entry<String, JsonElement> entry : data.entrySet()) {
			if (NOT_SENT.contains(entry.getKey()) || NAMES_SOMEONE.matcher(entry.getKey()).find() || tooDeep(entry.getValue(), depth + 1)) {
				continue;
			}
			JsonElement value = entry.getKey().equals(PET_INFO) ? petInfoWithoutIdentifiers(entry.getValue(), depth) : withoutIdentifiers(entry.getValue(), depth + 1);
			if (value != null) {
				kept.add(entry.getKey(), value);
			}
		}
		return kept;
	}

	/** @return whether a value nests deeper than {@link #MOST_DEPTH}, counted from this depth */
	private static boolean tooDeep(JsonElement value, int depth) {
		if (depth > MOST_DEPTH) {
			return true;
		}
		if (value.isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet()) {
				if (tooDeep(entry.getValue(), depth + 1)) {
					return true;
				}
			}
		} else if (value.isJsonArray()) {
			for (JsonElement each : value.getAsJsonArray()) {
				if (tooDeep(each, depth + 1)) {
					return true;
				}
			}
		}
		return false;
	}

	/** @return a value without identifiers, or null when nothing of it may be sent */
	private static JsonElement withoutIdentifiers(JsonElement value, int depth) {
		if (value.isJsonObject()) {
			return withoutIdentifiers(value.getAsJsonObject(), depth);
		}
		if (value.isJsonArray()) {
			JsonArray kept = new JsonArray();
			for (JsonElement each : value.getAsJsonArray()) {
				JsonElement clean = withoutIdentifiers(each, depth + 1);
				if (clean != null) {
					kept.add(clean);
				}
			}
			return kept;
		}
		if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && AN_ID.matcher(value.getAsString()).matches()) {
			return null;
		}
		return value;
	}

	/** @return a pet's data, a text of JSON, without its identifiers; unchanged when it has none; null when it is no readable object */
	private static JsonElement petInfoWithoutIdentifiers(JsonElement value, int depth) {
		if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
			return withoutIdentifiers(value, depth + 1);
		}
		JsonElement parsed;
		try {
			parsed = JsonParser.parseString(value.getAsString());
		} catch (RuntimeException e) {
			return null;
		}
		if (!parsed.isJsonObject()) {
			return null;
		}
		JsonObject clean = withoutIdentifiers(parsed.getAsJsonObject(), depth + 1);
		return clean.equals(parsed) ? value : new JsonPrimitive(clean.toString());
	}

	/**
	 * @param filters what Coflnet says makes items like this one
	 * @param name    the item's name, which has a pet's level
	 * @param data    the item's own data, which has a pet's rarity
	 * @return the filters as the end of a URL, "?Stars=5&Recombobulated=1", or "" for none
	 */
	public static String query(JsonElement filters, String name, JsonObject data) {
		Map<String, String> sorted = new TreeMap<>();
		if (filters != null && filters.isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : filters.getAsJsonObject().entrySet()) {
				if (entry.getValue().isJsonPrimitive()) {
					sorted.put(entry.getKey(), entry.getValue().getAsString());
				}
			}
		}
		if (sorted.remove(PET_EXP_FILTER) != null) {
			Matcher level = PET_LEVEL.matcher(name);
			if (level.find()) {
				sorted.put(LEVEL_FILTER, level.group(1));
			}
			JsonObject pet = petInfo(data);
			if (pet != null && pet.has("tier") && pet.get("tier").isJsonPrimitive()) {
				sorted.put(RARITY_FILTER, pet.get("tier").getAsString());
			}
		}
		StringBuilder query = new StringBuilder();
		for (Map.Entry<String, String> entry : sorted.entrySet()) {
			query.append(query.isEmpty() ? '?' : '&').append(encoded(entry.getKey())).append('=').append(encoded(entry.getValue()));
		}
		return query.toString();
	}

	private static String encoded(String text) {
		return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/** @return a number in an answer, as coins; NaN when it is missing, no number, not above zero or beyond all reason: Coflnet says 0 when it has no such item */
	public static double coins(JsonElement answer, String key) {
		if (answer == null || !answer.isJsonObject() || !answer.getAsJsonObject().has(key)) {
			return Double.NaN;
		}
		try {
			double value = answer.getAsJsonObject().get(key).getAsDouble();
			return value > 0d && value <= MOST_COINS ? value : Double.NaN;
		} catch (RuntimeException e) {
			return Double.NaN;
		}
	}

	/** @return what an item costs from its parts in Coflnet's breakdown: the base item and all that is applied to it; NaN when it says nothing */
	public static double craftCost(JsonElement breakdown) {
		if (breakdown == null || !breakdown.isJsonArray() || breakdown.getAsJsonArray().isEmpty() || !breakdown.getAsJsonArray().get(0).isJsonObject()) {
			return Double.NaN;
		}
		JsonObject first = breakdown.getAsJsonArray().get(0).getAsJsonObject();
		if (!first.has(CRAFT_LIST) || !first.get(CRAFT_LIST).isJsonArray()) {
			return Double.NaN;
		}
		JsonArray parts = first.getAsJsonArray(CRAFT_LIST);
		double total = 0d;
		for (int i = 0; i < parts.size() && i < MOST_PARTS; i++) {
			if (parts.get(i).isJsonObject()) {
				JsonObject part = parts.get(i).getAsJsonObject();
				JsonElement attribute = part.get("attribute");
				boolean sameItem = attribute != null && attribute.isJsonPrimitive() && SAME_ITEM.equals(attribute.getAsString());
				double price = coins(part, "price");
				if (!sameItem && !Double.isNaN(price)) {
					total += price;
				}
			}
		}
		return total > 0d && total <= MOST_COINS ? total : Double.NaN;
	}

	/** @return the keys of an item's data, for {@link #relevant} */
	public static List<String> keys(JsonObject data) {
		return List.copyOf(data.keySet());
	}
}
