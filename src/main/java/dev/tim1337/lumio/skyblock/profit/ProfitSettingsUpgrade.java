package dev.tim1337.lumio.skyblock.profit;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The settings the seven profit panels each had for themselves until 2026-12-04, brought to the one set of "All profit panels". Where they differ, the
 * value most of the switched-on panels have wins; a tie, or none switched on, takes Mining's. Only panels that have a setting are asked (no shards for
 * corpses, experiments and dragons, no rate for corpses), one whose value is not saved counts with the default it had.
 * <p>
 * A setting no panel has saved (a config of the colors or places alone) is left alone. Settings that hold only some of the panels are asked for those
 * alone, and change the shared value only where that is not its default: a config of one panel never puts all of them back to the defaults, and a
 * settings file that lacks a panel starts with the defaults anyway. A value already saved for all panels is never replaced.
 * Plain logic on JSON, tested without the game.
 */
public final class ProfitSettingsUpgrade {
	static final String SHARED = "profit_panels";
	private static final String MINING = "mining_profit";
	private static final String CORPSES = "corpse_profit";
	static final List<String> PANELS = List.of(MINING, "farming_profit", "slayer_profit", "fishing_profit", CORPSES, "experiment_profit", "dragon_profit");
	private static final List<String> WITH_SHARDS = PANELS.subList(0, 4);
	private static final List<String> WITH_RATE = PANELS.stream().filter(id -> !id.equals(CORPSES)).toList();
	static final List<String> KEYS = List.of(ProfitSettings.PRICE_KEY, ProfitSettings.SHARDS_KEY, ProfitSettings.TOP_DROPS_KEY, ProfitSettings.SHOW_DROPS_KEY,
		ProfitSettings.CHART_KEY, ProfitSettings.PER_HOUR_KEY, ProfitSettings.COUNTS_KEY);
	private static final String BUY_ORDER = "BUY_ORDER";
	/** The default Mining's price had, from the shipped default settings. */
	private static final String SELL_OFFER = "SELL_OFFER";
	private static final List<String> PRICES = List.of(BUY_ORDER, SELL_OFFER, "NPC");
	private static final String THREE = "THREE";
	private static final List<String> TOP_DROPS = List.of(THREE, "FIVE");
	private static final String OFF = "OFF";

	/** Reads a panel's value as it worked: the saved one, or the default it had. */
	private interface Reader<T> {
		T of(String panel, JsonObject section);
	}

	private ProfitSettingsUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place, and only where a panel still has a shared value of its own */
	public static void apply(JsonObject all) {
		if (PANELS.stream().noneMatch(id -> KEYS.stream().anyMatch(key -> saved(all, id, key)))) {
			return;
		}
		JsonObject shared = all.get(SHARED) instanceof JsonObject there ? there : new JsonObject();
		String price = elected(all, shared, PANELS, List.of(ProfitSettings.PRICE_KEY), BUY_ORDER,
			(id, section) -> oneOf(section, ProfitSettings.PRICE_KEY, PRICES, id.equals(MINING) ? SELL_OFFER : BUY_ORDER));
		if (price != null) {
			shared.addProperty(ProfitSettings.PRICE_KEY, price);
		}
		takeSwitch(all, shared, WITH_SHARDS, ProfitSettings.SHARDS_KEY);
		takeSwitch(all, shared, PANELS, ProfitSettings.CHART_KEY);
		takeSwitch(all, shared, WITH_RATE, ProfitSettings.PER_HOUR_KEY);
		takeSwitch(all, shared, PANELS, ProfitSettings.COUNTS_KEY);
		takeTopDrops(all, shared);
		for (String id : PANELS) {
			if (all.get(id) instanceof JsonObject section) {
				KEYS.forEach(section::remove);
			}
		}
		if (!shared.isEmpty()) {
			all.add(SHARED, shared);
		}
	}

	private static void takeSwitch(JsonObject all, JsonObject shared, List<String> panels, String key) {
		Boolean on = elected(all, shared, panels, List.of(key), true, (id, section) -> flag(section, key));
		if (on != null) {
			shared.addProperty(key, on);
		}
	}

	/** The top drops are one row (Off, 3, 5) kept in two values: they are asked for as that row. */
	private static void takeTopDrops(JsonObject all, JsonObject shared) {
		List<String> keys = List.of(ProfitSettings.SHOW_DROPS_KEY, ProfitSettings.TOP_DROPS_KEY);
		Reader<String> rows = (id, section) -> oneOf(section, ProfitSettings.TOP_DROPS_KEY, TOP_DROPS, THREE);
		String row = elected(all, shared, PANELS, keys, THREE,
			(id, section) -> flag(section, ProfitSettings.SHOW_DROPS_KEY) ? rows.of(id, section) : OFF);
		if (row == null) {
			return;
		}
		// off, they still remember how many they list when they are switched on again
		String listed = OFF.equals(row) ? elected(all, shared, PANELS, keys, null, rows) : row;
		shared.addProperty(ProfitSettings.SHOW_DROPS_KEY, !OFF.equals(row));
		if (listed != null) {
			shared.addProperty(ProfitSettings.TOP_DROPS_KEY, listed);
		}
	}

	/**
	 * @param keys      where the setting is saved; with one of them saved for all panels already, that stays
	 * @param byDefault the shared value's default
	 * @return the value all panels take, or null to leave the shared one as it is
	 */
	private static <T> T elected(JsonObject all, JsonObject shared, List<String> panels, List<String> keys, T byDefault, Reader<T> reader) {
		if (keys.stream().anyMatch(shared::has) || panels.stream().noneMatch(id -> keys.stream().anyMatch(key -> saved(all, id, key)))) {
			return null;
		}
		Map<T, Integer> votes = new HashMap<>();
		for (String id : panels) {
			if (all.get(id) instanceof JsonObject section && flag(section, "enabled")) {
				votes.merge(reader.of(id, section), 1, Integer::sum);
			}
		}
		int most = votes.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		List<T> first = votes.entrySet().stream().filter(each -> each.getValue() == most).map(Map.Entry::getKey).toList();
		T value = first.size() == 1 ? first.getFirst() : all.get(MINING) instanceof JsonObject mining ? reader.of(MINING, mining) : null;
		boolean whole = PANELS.stream().allMatch(id -> all.get(id) instanceof JsonObject);
		return whole || value != null && !value.equals(byDefault) ? value : null;
	}

	private static boolean saved(JsonObject all, String id, String key) {
		return all.get(id) instanceof JsonObject section && section.has(key);
	}

	/** Every switch asked for here, the panels' own too, was on by default. */
	private static boolean flag(JsonObject section, String key) {
		return !(section.get(key) instanceof JsonPrimitive value && value.isBoolean()) || section.get(key).getAsBoolean();
	}

	private static String oneOf(JsonObject section, String key, List<String> known, String otherwise) {
		return section.get(key) instanceof JsonPrimitive value && known.contains(value.getAsString()) ? value.getAsString() : otherwise;
	}
}
