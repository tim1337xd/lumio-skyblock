package dev.tim1337.lumio.skyblock.diana;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The keys the Diana settings are saved under where they moved, and the older moves' logic: from the former single "Diana" module into separate features
 * (2026-11-28), those into five, and what followed until 2026-12-02. Each part keeps its stored values; a part's switch is on where Diana was on and the
 * part's own switch inside it was on, so nothing changes for the player. {@link DianaSettingsUpgrade} makes them, in their order. Plain logic, tested
 * without the game.
 */
final class DianaSettingsMove {
	/** A key only the former module had: its section still holds the old settings. */
	static final String OLD_MARK = "burrow_guess";
	static final String GUESS = "diana_burrow_guess";
	static final String NEARBY = "diana_nearby";
	static final String WARPS = "diana_warps";
	static final String RARE_MOBS = "diana_rare_mobs";
	static final String RARE_DROPS = "diana_rare_drops";
	static final String MOBS = "diana_mobs";
	static final String SINCE = "diana_since";
	static final String PROFIT = "diana_profit";
	static final String PARTY = "party_commands";
	/** The former Sphinx feature, a section of Rare mobs since 2026-12-03, and the loot share panel. */
	static final String SPHINX = "diana_sphinx";
	static final String LOOT_SHARE = "diana_lootshare";
	/** What Rare mobs took in: the Sphinx's switch and click, the loot share's range and chat line; and the alerts' selection and switches. */
	static final String SPHINX_ON = "sphinx";
	static final String SPHINX_CLICK = "sphinx_click";
	static final String LOOT_RANGE = "loot_range";
	static final String LOOT_TELL = "loot_tell";
	static final String ALERTS_FOR = "alerts_for";
	static final String TITLES = "titles";
	static final String SOUNDS = "sounds";
	/** The line to shared mobs, in Burrows since 2026-12-03. */
	static final String SHARED_LINE = "shared_line";
	/** The Diana group's keys in the Party commands module. */
	static final String PARTY_ANSWERS = "diana_answers";
	static final String PARTY_COMMANDS = "diana_commands";
	private static final String ENABLED = "enabled";
	/** The Warps sheet's former keys of its two distances: the choices (until 2026-12-01) and, before them, the switch of the second. */
	static final String OLD_SAVES = "warp_saves";
	static final String OLD_NOT_NEAR = "not_near";
	static final String OLDER_QUIET = "quiet_near_burrow";
	/** The two distance sliders: 0 to 100 blocks in steps of 1, at SBO's defaults (2026-12-05): "Warp if it saves" 22, "Dig nearby first" 60. */
	static final float MOST_BLOCKS = 100f;
	static final float STEP_BLOCKS = 1f;
	static final int SAVES_AT_FIRST = 22;
	static final int DIG_FIRST_AT_FIRST = 60;

	private DianaSettingsMove() {
	}

	/** @return the key of a rare mob in the alerts' selection, the one it had in the former list of titles */
	static String alertKey(DianaMob mob) {
		return "title_" + mob.name().toLowerCase(Locale.ROOT);
	}

	/** @return the key of a rare drop in the alerts' selection, the one it had in the former list of titles */
	static String alertKey(DianaDrop drop) {
		return "title_drop_" + drop.name().toLowerCase(Locale.ROOT);
	}

	/** @return whether a saved "diana" section is the former module's, whose settings are still to be moved */
	static boolean needed(JsonObject old) {
		return old != null && old.has(OLD_MARK);
	}

	/** @return per feature id, the settings it takes over from the former module's section */
	static Map<String, JsonObject> split(JsonObject old) {
		boolean on = flag(old, ENABLED, false);
		Map<String, JsonObject> parts = new LinkedHashMap<>();
		parts.put(GUESS, part(old, on && flag(old, OLD_MARK, true), "arrow_guess", "chain_title"));
		parts.put(NEARBY, part(old, on && flag(old, "nearby", true), "start_color", "mob_color", "treasure_color"));
		parts.put(WARPS, part(old, on && flag(old, "warp_hint", true), "warps", OLD_SAVES));
		parts.put(RARE_MOBS, part(old, on, "highlight", "shuriken_tag", "party_waypoints", "share_mob"));
		parts.put(RARE_DROPS, part(old, on && flag(old, "drop_title", true), "drop_detail", "drop_sound"));
		parts.put(MOBS, part(old, on && flag(old, "mobs_panel", true), "count", "pause_idle"));
		parts.put(SINCE, part(old, on && flag(old, "since_panel", true)));
		parts.put(PROFIT, part(old, on && flag(old, "profit_panel", true)));
		JsonObject party = new JsonObject();
		copy(old, "answers", party, PARTY_ANSWERS);
		copy(old, "commands", party, PARTY_COMMANDS);
		parts.put(PARTY, party);
		return parts;
	}

	private static JsonObject part(JsonObject old, boolean enabled, String... keys) {
		JsonObject part = new JsonObject();
		part.addProperty(ENABLED, enabled);
		for (String key : keys) {
			copy(old, key, part, key);
		}
		return part;
	}

	private static void copy(JsonObject from, String key, JsonObject to, String as) {
		JsonElement value = from.get(key);
		if (value != null) {
			to.add(as, value.deepCopy());
		}
	}

	private static boolean flag(JsonObject json, String key, boolean otherwise) {
		return json.get(key) instanceof JsonPrimitive value && value.isBoolean() ? value.getAsBoolean() : otherwise;
	}

	// ------------------------------------------------------------------------------------------------ eight features become five (2026-11-28)

	/** The Panels feature and the general drop alerts, which take over from Diana's panels and Rare drops. */
	static final String PANELS = "diana_panels";
	static final String DROPS = "diana_drops";
	static final String DROP_ALERTS = "drop_toasts";
	/** The core's mark that the move to five features was made. */
	static final String FIVE_MARK = "moved_to_five";

	/**
	 * @param saved per former feature id, its settings as they stand (Burrow guess, Burrows near you, the three panels, Diana profit, Rare drops)
	 * @return per feature id, the settings it takes over: Burrows from Burrow guess and Burrows near you, Panels from the panels, the drop alerts'
	 *         Diana titles from Rare drops; a feature that was on stays on
	 */
	static Map<String, JsonObject> toFive(Map<String, JsonObject> saved) {
		JsonObject guess = saved.getOrDefault(GUESS, new JsonObject());
		boolean guessOn = flag(guess, ENABLED, false);
		boolean nearbyOn = flag(saved.getOrDefault(NEARBY, new JsonObject()), ENABLED, false);
		Map<String, JsonObject> parts = new LinkedHashMap<>();
		JsonObject burrows = new JsonObject();
		burrows.addProperty(ENABLED, guessOn || nearbyOn);
		burrows.addProperty("spade_guess", guessOn);
		burrows.addProperty("arrow_guess", guessOn && flag(guess, "arrow_guess", true));
		burrows.addProperty("near_me", nearbyOn);
		// the line had its own color until the guess had one: a color chosen there becomes the guess color
		copy(guess, "line_color", burrows, "guess_color");
		parts.put(GUESS, burrows);
		boolean mobs = on(saved, MOBS);
		boolean stats = on(saved, SINCE);
		boolean loot = on(saved, PROFIT) || on(saved, DROPS);
		JsonObject panels = new JsonObject();
		panels.addProperty(ENABLED, mobs || stats || loot);
		panels.addProperty("mobs", mobs);
		panels.addProperty("loot", loot);
		panels.addProperty("stats", stats);
		for (String panel : new String[] {MOBS, SINCE, DROPS}) {
			JsonObject old = saved.get(panel);
			if (old != null && old.has("only_mine")) {
				copy(old, "only_mine", panels, "only_mine");
				break;
			}
		}
		parts.put(PANELS, panels);
		JsonObject alerts = new JsonObject();
		alerts.addProperty("diana_titles", on(saved, RARE_DROPS));
		parts.put(DROP_ALERTS, alerts);
		return parts;
	}

	// ------------------------------------------------------------------------------------------------ each panel a feature (2026-12-01)

	/** The core's mark that each Diana panel took its switch from the former Panels feature. */
	static final String PANELS_HOME_MARK = "panels_home";
	/** The core's mark that Chat messages (then Drop messages) took its switch from the drop alerts' "Rare Diana drops" (2026-12-01). */
	static final String DROP_MESSAGES_MARK = "drop_messages_home";
	static final String LOOT = "diana_loot";

	/**
	 * The former Panels feature switched the three panels on together, each with its own switch inside it; each panel is a feature of its own now.
	 *
	 * @param former the Panels feature's switch, then its Mobs, Loot and Stats switches, as stored
	 * @return per panel id, whether it is on: where Panels was on and its own switch inside it, so the same panels show as before
	 */
	static Map<String, Boolean> panelSwitches(boolean[] former) {
		Map<String, Boolean> on = new LinkedHashMap<>();
		on.put(MOBS, former[0] && former[1]);
		on.put(LOOT, former[0] && former[2]);
		on.put(SINCE, former[0] && former[3]);
		return on;
	}

	private static boolean on(Map<String, JsonObject> saved, String id) {
		JsonObject json = saved.get(id);
		return json != null && flag(json, ENABLED, false);
	}

	/**
	 * @return "Dig nearby first" in blocks, from the former choice "Not near a burrow" (Off, within 30, 60 or 100 blocks) or, before that, its
	 *         switch and distance; 60 when neither was saved
	 */
	static int digFirstBlocks(JsonObject warps) {
		if (warps.get(OLD_NOT_NEAR) instanceof JsonPrimitive value) {
			return blocks(value, DIG_FIRST_AT_FIRST);
		}
		if (!flag(warps, OLDER_QUIET, true)) {
			return 0;
		}
		return blocks(warps.get("quiet_within") instanceof JsonPrimitive value ? value : null, DIG_FIRST_AT_FIRST);
	}

	/** @return "Warp if it saves" in blocks, from the former choice "Only when it saves" (30, 60, 100 or 150 blocks), at most 100 */
	static int savesBlocks(JsonObject warps) {
		return blocks(warps.get(OLD_SAVES) instanceof JsonPrimitive value ? value : null, SAVES_AT_FIRST);
	}

	/** @return a saved distance (a former choice's name, or a number) in blocks, rounded to whole blocks and kept within 0 to 100 */
	private static int blocks(JsonPrimitive saved, int otherwise) {
		if (saved == null) {
			return otherwise;
		}
		double blocks;
		if (saved.isNumber()) {
			blocks = saved.getAsDouble();
		} else {
			blocks = switch (saved.getAsString()) {
				case "OFF" -> 0;
				case "THIRTY" -> 30;
				case "SIXTY" -> 60;
				case "HUNDRED" -> 100;
				case "ONE_FIFTY" -> 150;
				default -> otherwise;
			};
		}
		if (!Double.isFinite(blocks)) {
			return otherwise;
		}
		return (int) Math.round(Math.clamp(blocks, 0, MOST_BLOCKS) / STEP_BLOCKS) * (int) STEP_BLOCKS;
	}

	// ------------------------------------------------------------------------------------------------ the titles' sheet (2026-12-01)

	/** The Rare mobs sheet's former switches: "Title for yours" (until 2026-12-01) and "Back to back" (until 2026-12-02, its key dropped). */
	static final String OLD_OWN_TITLE = "own_title";
	static final String OLD_BACK_TO_BACK = "back_to_back";
	/** Where their values went: "Message in my chat", the list of rare mobs with a title. */
	static final String BACK_TO_BACK_CHAT = "b2b_chat";
	static final String BACK_TO_BACK_PARTY = "b2b_party";
	static final String TITLE_MOBS = "title_mobs";

	/** The titles' former switch "Sound" (until 2026-12-02, its key dropped), and the choices of the spawn's and the drop's sound it became. */
	static final String OLD_TITLE_SOUND = "title_sound";
	static final String SOUND_SPAWN = "sound_spawn";
	static final String SOUND_DROP = "sound_drop";
	/** The core's mark that the drop's sound took the drop alerts' "Sound" off with it, whose sound it was (2026-12-02). */
	static final String DROP_SOUND_MARK = "drop_sound_home";

	/** @return whether a saved Rare mobs section had the titles' "Sound" off and no choice of its own yet: the spawn's and the drop's sound are off then */
	static boolean soundsOff(JsonObject saved) {
		return !flag(saved, OLD_TITLE_SOUND, true) && !saved.has(SOUND_SPAWN) && !saved.has(SOUND_DROP);
	}

	/**
	 * What the former switches give the titles' sheet, each only where its new value is not saved yet.
	 *
	 * @param backToBackChat "Message in my chat", or null to leave as it is
	 * @param noMobTitles    whether every rare mob of "Titles for" is taken out: "Title for yours" was off
	 */
	record TitleCarry(Boolean backToBackChat, boolean noMobTitles) {
	}

	/** @return what the Rare mobs sheet's former switches give its title groups: "Back to back" off kept the chat line away */
	static TitleCarry titleCarry(JsonObject saved) {
		Boolean backToBack = saved.get(OLD_BACK_TO_BACK) instanceof JsonPrimitive value && value.isBoolean() ? value.getAsBoolean() : null;
		return new TitleCarry(saved.has(BACK_TO_BACK_CHAT) ? null : backToBack,
			!saved.has(TITLE_MOBS) && !flag(saved, OLD_OWN_TITLE, true));
	}
}
