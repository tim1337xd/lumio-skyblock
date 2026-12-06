package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.config.Feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * No setting of the add-on gets lost: every saved key of the list taken before the settings were tidied up is still there, or is named here with where its value went. The list itself never changes;
 * {@code ./gradlew test -PupdateSettingKeys} only writes it when it does not exist yet.
 */
class SkyBlockSettingKeysTest {
	private static final Path BASELINE = Path.of("src/test/resources/settings-keys.txt");
	/** What left, on purpose, and where its value went. */
	private static final Map<String, String> GONE = new TreeMap<>(Map.of("pest_hud.show_spray", "removed: the Pests panel has no spray line any more; the Farming module shows it", "pest_hud.show_visitors", "removed: the Pests panel has no visitors line any more; the Visitors module shows them", "item_tooltip_lines.stack_price", "the row with a fixed stack size is gone: Shift prices the real stack",
		"item_tooltip_lines.dungeon_data", "moved out to a debug tool: shows a dungeon item's data", "minibosses.drop_debug",
		"moved out to a debug tool: logs every dropped item", "experiments.debug_overlay", "moved out to a debug tool: shows the experiments' state",
		"break_reset_fix.debug_log", "moved out to a debug tool: the break trace", "item_list.favorites",
		"moved: the item list's favorites are Pinned now, and Favorite items keeps them as its starred kinds (item_protection.kinds)",
		"item_list.favorites_first", "renamed: its value is item_list.pinned_first"));

	static {
		// the settings review (2026-12-04), the pages Panels, Farming and Misc
		GONE.put("celebrations.enabled", "removed: the panels' small animations follow the general Animations setting");
		GONE.put("item_list.right_clear", "removed: a right-click always clears the search");
		GONE.put("item_list.snap_grid", "removed: the panels always snap, Shift places them freely");
		GONE.put("pest_highlight.glow", "removed: always 6");
		GONE.put("pest_highlight.line_width", "removed: always 2 px");
		GONE.put("drop_toasts.title_seconds", "removed: always 1.5 s");
		GONE.put("slot_binds.line_width", "removed: always 1.5 px");
		// the Background switch of the panels became the style; its off became Plain (PlainMigration in the main mod, 2026-11-29)
		for (String id : new String[] {"arrows", "commissions_hud", "corpse_profit", "deployables", "dragon_profit", "equipment_hud", "experiment_profit", "farming_hud",
			"farming_profit", "fishing_profit", "grappling_hook", "hotm_tree_hud", "last_dragons", "mineshaft_pity", "mining_ability", "mining_profit", "mouse_lock",
			"pest_hud", "pet_hud", "sea_creatures", "slayer_phase", "slayer_profit", "visitor_hud"}) {
			GONE.put(id + ".background", "moved: panel_style, the Background switch's off became Plain");
		}
		// the settings review of 2026-12-04, Fishing and Mining
		GONE.put("fishing_alerts.from_chat", "moved: none of the four channels chosen means off");
		GONE.put("fishing_alerts.sound", "moved: sound_which has Off");
		GONE.put("fishing_alerts.others_sound", "moved: others_sound_which has Off");
		GONE.put("hotspot_helper.label", "removed: the waypoint always has its label");
		GONE.put("powder_helper.line_width", "removed: always 2 pixels");
		// the Pickobulus preview is gone (2026-12-05): its saved values are dropped
		for (String key : new String[] {"pickobulus", "pickobulus_color", "pickobulus_full", "pickobulus_ready"}) {
			GONE.put("mining_ability." + key, "removed: the Pickobulus preview is gone");
		}
		// each profit panel's own value became one for all seven (ProfitSettingsUpgrade, 2026-12-04)
		for (String id : new String[] {"corpse_profit", "dragon_profit", "experiment_profit", "farming_profit", "fishing_profit", "mining_profit", "slayer_profit"}) {
			for (String key : new String[] {"price_mode", "show_chart", "show_counts", "show_drops", "show_per_hour", "top_drops"}) {
				GONE.put(id + "." + key, "moved: profit_panels." + key + ", one value for all profit panels");
			}
		}
	}

	static {
		// the settings review (2026-12-04): Dungeons and Slayer
		for (String alert : new String[] {"room_cleared", "key_picked"}) {
			GONE.put("dungeon_alerts." + alert + "_show_as", "moved: show_as, one look for both alerts");
			GONE.put("dungeon_alerts." + alert + "_sound", "moved: sound, whose Off was this switch's off");
			GONE.put("dungeon_alerts." + alert + "_sound_kind", "moved: sound, one for both alerts");
			GONE.put("dungeon_alerts." + alert + "_volume", "moved: volume, one for both alerts");
			GONE.put("dungeon_alerts." + alert + "_seconds", "removed: fixed at 1.5 s");
		}
		GONE.put("dungeon_highlights.line_width", "removed: fixed at 2 px, door outlines too");
		GONE.put("dungeon_highlights.glow_size", "removed: fixed at medium");
		GONE.put("dungeon_livid.tracer_color_from", "removed: the tracer takes the outline's color");
		GONE.put("dungeon_livid.tracer_color", "removed: the tracer takes the outline's color");
		GONE.put("dungeon_livid.tracer_width", "removed: fixed at 2 px");
		GONE.put("dungeon_leap.show_room", "removed: the leap cards show no room any more");
		GONE.put("dungeon_terracotta.timer", "removed: always on while Terracotta is; its off became the entry's off");
		GONE.put("voidgloom_helper.enabled", "moved: part of slayer_helpers.enabled, its off the beacon's two switches there");
		GONE.put("tarantula_helper.enabled", "moved: part of slayer_helpers.enabled, its off the egg sacs' switch there");
		for (String key : new String[] {"voidgloom_helper.beacon_alert", "voidgloom_helper.beacon_highlight", "voidgloom_helper.beacon_color",
			"tarantula_helper.highlight_eggs", "tarantula_helper.egg_color"}) {
			GONE.put(key, "moved: slayer_helpers, the same key");
		}
	}

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	private static TreeSet<String> keysNow() {
		TreeSet<String> keys = new TreeSet<>();
		for (AddonFeature addon : SkyBlockFeatures.ALL) {
			Feature feature = Adapters.featureOf(addon);
			for (Map.Entry<String, JsonElement> entry : feature.save().entrySet()) {
				keys.add(feature.id() + "." + entry.getKey());
			}
		}
		return keys;
	}

	/** The item search's settings removed on 2026-11-24: always None, off and the inventory only, Both sides the one layout. */
	private static final List<String> ITEM_SEARCH_REMOVED = List.of("item_list.panel_background", "item_list.rarity_line", "item_list.slot_background",
		"item_list.show_chests", "item_list.show_menus", "item_list.layout_preset");

	@Test
	void autoIsAlwaysTheLastOption() {
		List<String> wrong = new ArrayList<>();
		for (AddonFeature addon : SkyBlockFeatures.ALL) {
			Feature feature = Adapters.featureOf(addon);
			for (dev.tim1337.lumio.config.setting.Setting<?> setting : feature.settings()) {
				if (setting instanceof dev.tim1337.lumio.config.setting.EnumSetting<?> choice) {
					Enum<?>[] options = choice.get().getDeclaringClass().getEnumConstants();
					for (int i = 0; i < options.length - 1; i++) {
						if (options[i].name().equals("AUTO")) {
							wrong.add(feature.id() + "." + setting.key());
						}
					}
				}
			}
		}
		assertEquals(List.of(), wrong, "Auto is not the last option");
	}

	@Test
	void theRemovedItemSearchSettingsAreGoneAndASavedOneIsDroppedSilently() {
		TreeSet<String> now = keysNow();
		for (String key : ITEM_SEARCH_REMOVED) {
			assertFalse(now.contains(key), key);
		}
		Feature items = Adapters.featureOf(SkyBlockFeatures.ITEM_LIST);
		JsonObject saved = items.save();
		saved.addProperty("panel_background", "SOLID");
		saved.addProperty("rarity_line", true);
		saved.addProperty("slot_background", true);
		saved.addProperty("show_chests", true);
		saved.addProperty("show_menus", true);
		saved.addProperty("layout_preset", "RIGHT_SIDE");
		items.load(saved);
		JsonObject again = items.save();
		for (String key : List.of("panel_background", "rarity_line", "slot_background", "show_chests", "show_menus", "layout_preset")) {
			assertFalse(again.has(key), key + " is dropped");
		}
	}

	@Test
	void everyKeyOfTheListIsStillThereOrNamedAsGone() throws IOException {
		TreeSet<String> now = keysNow();
		if (Boolean.getBoolean("lumio.updateSettingKeys") && !Files.exists(BASELINE)) {
			Files.createDirectories(BASELINE.getParent());
			Files.write(BASELINE, now, StandardCharsets.UTF_8);
		}
		List<String> lost = new ArrayList<>();
		for (String key : Files.readAllLines(BASELINE, StandardCharsets.UTF_8)) {
			if (!now.contains(key) && !GONE.containsKey(key)) {
				lost.add(key);
			}
		}
		assertEquals(List.of(), lost, "settings lost without a word");
	}
}
