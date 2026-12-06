package dev.tim1337.lumio.skyblock.diana;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The one step on saved settings that brings every older layout of the Diana page to the one of 2026-12-03, before any feature reads them: for the settings
 * file, a saved config and an imported one. First the older moves ({@link DianaSettingsMove}), each where its mark says it was not made yet, then the new
 * one: the sections of Rare mobs took in Sphinx, the loot share panel's range and chat line and the drops' titles, Chat messages the back to back lines,
 * Burrows the line to shared mobs. What was on stays on and what was off does not start: where an entry is turned on only for a part that moved into it, its
 * other sections are switched off. Plain logic on JSON, tested without the game.
 */
public final class DianaSettingsUpgrade {
	/** The step's name: part of the name of the file kept as it was before. */
	public static final String NAME = "diana-page";
	private static final String ENABLED = "enabled";
	private static final String CORE = "diana";
	/** The sections whose switches tell an older layout; a config of the colors or the places alone has none. */
	private static final String[] SWITCHED = {CORE, DianaSettingsMove.GUESS, DianaSettingsMove.NEARBY, DianaSettingsMove.WARPS, DianaSettingsMove.RARE_MOBS,
		DianaSettingsMove.RARE_DROPS, DianaSettingsMove.SPHINX, DianaSettingsMove.LOOT_SHARE};

	private DianaSettingsUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place, and only where they are of an older layout */
	public static void apply(JsonObject all) {
		if (older(all)) {
			toThePage(all);
		}
		if (all.get(DianaSettingsMove.WARPS) instanceof JsonObject warps) {
			warpDistances(warps);
		}
	}

	private static void toThePage(JsonObject all) {
		if (all.get(CORE) instanceof JsonObject core) {
			earlierMoves(all, core);
		}
		if (has(all, DianaSettingsMove.RARE_MOBS) || has(all, DianaSettingsMove.RARE_DROPS) || has(all, DianaSettingsMove.SPHINX)
			|| has(all, DianaSettingsMove.LOOT_SHARE)) {
			toSections(all);
		}
	}

	/** @return whether the settings are of a layout before the sections: every save since has the Sphinx's switch in Rare mobs */
	private static boolean older(JsonObject all) {
		if (all.get(DianaSettingsMove.RARE_MOBS) instanceof JsonObject mobs && mobs.has(DianaSettingsMove.SPHINX_ON)) {
			return false;
		}
		for (String id : SWITCHED) {
			if (all.get(id) instanceof JsonObject section && section.has(ENABLED)) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------------------------------------ the moves until 2026-12-02, in their order

	private static void earlierMoves(JsonObject all, JsonObject core) {
		if (DianaSettingsMove.needed(core)) {
			take(all, DianaSettingsMove.split(core));
			core.remove(DianaSettingsMove.OLD_MARK);
		}
		if (!core.has(DianaSettingsMove.FIVE_MARK)) {
			Map<String, JsonObject> saved = new LinkedHashMap<>();
			for (String id : new String[] {DianaSettingsMove.GUESS, DianaSettingsMove.NEARBY, DianaSettingsMove.MOBS, DianaSettingsMove.SINCE,
				DianaSettingsMove.DROPS, DianaSettingsMove.PROFIT, DianaSettingsMove.RARE_DROPS}) {
				saved.put(id, has(all, id) ? all.getAsJsonObject(id) : new JsonObject());
			}
			take(all, DianaSettingsMove.toFive(saved));
		}
		if (!core.has(DianaSettingsMove.PANELS_HOME_MARK)) {
			JsonObject panels = has(all, DianaSettingsMove.PANELS) ? all.getAsJsonObject(DianaSettingsMove.PANELS) : new JsonObject();
			DianaSettingsMove.panelSwitches(new boolean[] {flag(panels, ENABLED, false), flag(panels, "mobs", true), flag(panels, "loot", true),
				flag(panels, "stats", true)}).forEach((id, on) -> section(all, id).addProperty(ENABLED, on));
		}
		JsonObject alerts = has(all, DianaSettingsMove.DROP_ALERTS) ? all.getAsJsonObject(DianaSettingsMove.DROP_ALERTS) : new JsonObject();
		if (!core.has(DianaSettingsMove.DROP_MESSAGES_MARK)) {
			section(all, DianaSettingsMove.RARE_DROPS).addProperty(ENABLED, flag(alerts, ENABLED, true) && flag(alerts, "diana_titles", false));
		}
		if (has(all, DianaSettingsMove.RARE_MOBS)) {
			titlesOfBefore(all.getAsJsonObject(DianaSettingsMove.RARE_MOBS));
		}
		if (!core.has(DianaSettingsMove.DROP_SOUND_MARK) && !flag(alerts, "sound", true)) {
			section(all, DianaSettingsMove.RARE_MOBS).addProperty(DianaSettingsMove.SOUND_DROP, DianaMelodies.Drop.OFF.name());
		}
		for (String mark : new String[] {DianaSettingsMove.FIVE_MARK, DianaSettingsMove.PANELS_HOME_MARK, DianaSettingsMove.DROP_MESSAGES_MARK,
			DianaSettingsMove.DROP_SOUND_MARK}) {
			core.remove(mark);
		}
	}

	/** The titles' former switches: "Title for yours", "Back to back" and "Sound", each only where its new value is not saved yet. */
	private static void titlesOfBefore(JsonObject mobs) {
		DianaSettingsMove.TitleCarry carry = DianaSettingsMove.titleCarry(mobs);
		if (carry.backToBackChat() != null) {
			mobs.addProperty(DianaSettingsMove.BACK_TO_BACK_CHAT, carry.backToBackChat());
		}
		if (carry.noMobTitles()) {
			JsonObject none = section(mobs, DianaSettingsMove.TITLE_MOBS);
			chooseMobs(none, false);
		}
		if (DianaSettingsMove.soundsOff(mobs)) {
			mobs.addProperty(DianaSettingsMove.SOUND_SPAWN, DianaMelodies.Spawn.OFF.name());
			mobs.addProperty(DianaSettingsMove.SOUND_DROP, DianaMelodies.Drop.OFF.name());
		}
	}

	/** The two distances of Warps were choices until 2026-12-01, before that a switch and a distance: read into the sliders, rounded to their steps. */
	private static void warpDistances(JsonObject warps) {
		if (!warps.has(DianaWarpsFeature.SAVES_KEY) && warps.has(DianaSettingsMove.OLD_SAVES)) {
			warps.addProperty(DianaWarpsFeature.SAVES_KEY, DianaSettingsMove.savesBlocks(warps));
		}
		if (!warps.has(DianaWarpsFeature.DIG_FIRST_KEY) && (warps.has(DianaSettingsMove.OLD_NOT_NEAR) || warps.has(DianaSettingsMove.OLDER_QUIET))) {
			warps.addProperty(DianaWarpsFeature.DIG_FIRST_KEY, DianaSettingsMove.digFirstBlocks(warps));
		}
		for (String former : new String[] {DianaSettingsMove.OLD_SAVES, DianaSettingsMove.OLD_NOT_NEAR, DianaSettingsMove.OLDER_QUIET, "quiet_within"}) {
			warps.remove(former);
		}
	}

	// ------------------------------------------------------------------------------------------------ the sections (2026-12-03)

	private static void toSections(JsonObject all) {
		JsonObject mobs = section(all, DianaSettingsMove.RARE_MOBS);
		JsonObject messages = section(all, DianaSettingsMove.RARE_DROPS);
		JsonObject sphinx = has(all, DianaSettingsMove.SPHINX) ? all.getAsJsonObject(DianaSettingsMove.SPHINX) : new JsonObject();
		JsonObject panel = has(all, DianaSettingsMove.LOOT_SHARE) ? all.getAsJsonObject(DianaSettingsMove.LOOT_SHARE) : new JsonObject();
		boolean mobsOn = flag(mobs, ENABLED, false);
		boolean messagesOn = flag(messages, ENABLED, false);
		boolean sphinxOn = flag(sphinx, ENABLED, false);
		boolean dropTitles = messagesOn && flag(messages, "titles", true);
		// the chat line came with the panel only
		boolean tells = flag(panel, ENABLED, false) && flag(panel, "message", false);
		boolean streakChat = mobsOn && flag(mobs, DianaSettingsMove.BACK_TO_BACK_CHAT, true);
		boolean streakParty = mobsOn && flag(mobs, DianaSettingsMove.BACK_TO_BACK_PARTY, false);

		// the one selection, from the two lists, each thing with the key it had
		JsonObject chosen = new JsonObject();
		for (String list : new String[] {DianaSettingsMove.TITLE_MOBS, "title_drops"}) {
			if (mobs.remove(list) instanceof JsonObject saved) {
				saved.entrySet().forEach(each -> chosen.add(each.getKey(), each.getValue()));
			}
		}
		move(mobs, DianaSettingsMove.SHARED_LINE, has(all, DianaSettingsMove.GUESS) || mobs.has(DianaSettingsMove.SHARED_LINE)
			? section(all, DianaSettingsMove.GUESS) : new JsonObject(), DianaSettingsMove.SHARED_LINE);
		move(panel, "range", mobs, DianaSettingsMove.LOOT_RANGE);
		move(panel, "message", mobs, DianaSettingsMove.LOOT_TELL);
		move(sphinx, "answer_click", mobs, DianaSettingsMove.SPHINX_CLICK);
		move(mobs, DianaSettingsMove.BACK_TO_BACK_CHAT, messages, DianaSettingsMove.BACK_TO_BACK_CHAT);
		move(mobs, DianaSettingsMove.BACK_TO_BACK_PARTY, messages, DianaSettingsMove.BACK_TO_BACK_PARTY);
		messages.remove("titles");
		all.remove(DianaSettingsMove.SPHINX);

		if (mobsOn && flag(mobs, "party_waypoints", true) && none(mobs.get("receive_mobs"))) {
			// every mob taken out of the former list: no marker came
			mobs.addProperty("party_waypoints", false);
		}
		if (mobsOn || sphinxOn || dropTitles || tells) {
			if (!mobsOn) {
				for (String quiet : new String[] {"party_waypoints", "share_mob", "find_around", "highlight", "shared_title"}) {
					mobs.addProperty(quiet, false);
				}
				chooseMobs(chosen, false);
			}
			if (!dropTitles) {
				for (DianaDrop drop : DianaDrop.all()) {
					if (drop.rare()) {
						chosen.addProperty(DianaSettingsMove.alertKey(drop), false);
					}
				}
			}
			mobs.addProperty(DianaSettingsMove.LOOT_TELL, tells);
			mobs.addProperty(ENABLED, true);
		}
		if (!chosen.isEmpty()) {
			mobs.add(DianaSettingsMove.ALERTS_FOR, chosen);
		}
		mobs.addProperty(DianaSettingsMove.TITLES, true);
		mobs.addProperty(DianaSettingsMove.SOUNDS, true);
		mobs.addProperty(DianaSettingsMove.SPHINX_ON, sphinxOn);

		if (messagesOn || streakChat || streakParty) {
			if (!messagesOn) {
				messages.addProperty("stats_message", false);
				messages.addProperty("tell_party", false);
				section(messages, "own_shown_as").addProperty("own_chat", false);
			}
			messages.addProperty(DianaSettingsMove.BACK_TO_BACK_CHAT, streakChat);
			messages.addProperty(DianaSettingsMove.BACK_TO_BACK_PARTY, streakParty);
			messages.addProperty(ENABLED, true);
		}
	}

	private static void chooseMobs(JsonObject chosen, boolean on) {
		for (DianaMob mob : DianaMob.all()) {
			if (mob.rare()) {
				chosen.addProperty(DianaSettingsMove.alertKey(mob), on);
			}
		}
	}

	/** @return whether a saved list names every rare mob and has none of them on */
	private static boolean none(JsonElement list) {
		return list instanceof JsonObject saved && !saved.isEmpty() && saved.keySet().stream().noneMatch(key -> flag(saved, key, true));
	}

	private static void move(JsonObject from, String key, JsonObject to, String as) {
		JsonElement value = from.remove(key);
		if (value != null && !to.has(as)) {
			to.add(as, value);
		}
	}

	/** Puts the values of moved parts over those of their sections. */
	private static void take(JsonObject all, Map<String, JsonObject> parts) {
		parts.forEach((id, part) -> {
			JsonObject section = section(all, id);
			part.entrySet().forEach(value -> section.add(value.getKey(), value.getValue()));
		});
	}

	private static boolean has(JsonObject all, String id) {
		return all.get(id) instanceof JsonObject;
	}

	private static JsonObject section(JsonObject all, String id) {
		if (!has(all, id)) {
			all.add(id, new JsonObject());
		}
		return all.getAsJsonObject(id);
	}

	private static boolean flag(JsonObject json, String key, boolean otherwise) {
		return json.get(key) instanceof JsonPrimitive value && value.isBoolean() ? value.getAsBoolean() : otherwise;
	}
}
