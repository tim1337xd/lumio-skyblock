package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.config.Feature;
import dev.tim1337.lumio.config.FeatureManager;
import dev.tim1337.lumio.config.setting.InfoSetting;
import dev.tim1337.lumio.config.setting.NoteSetting;
import dev.tim1337.lumio.config.setting.Setting;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The menus hold settings, not notes on how they were reworked (2026-12-02): no group of a page, Lumio's or the add-on's, is made of nothing but
 * named information rows ("Rare drops: Misc › Drop alerts"), and the rows removed then are not found again. A single such row among settings is
 * not caught: it looks like one that shows a live state.
 */
class SettingsNotesTest {
	/** What the removed rows and their tab were called. */
	private static final List<String> REMOVED = List.of("What was bundled", "Burrow guess + Burrows near you", "Diana mobs + Diana drops + Since",
		"Warps, Rare mobs, Sphinx", "Comes with Drop messages", "In Drop messages, per drop");
	private static final Set<String> REMOVED_KEYS = Set.of("bundled_0", "bundled_1", "bundled_2", "bundled_3", "bundled_4", "own_text");

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	private static Set<Feature> features() {
		Set<Feature> features = new LinkedHashSet<>(FeatureManager.features());
		for (AddonFeature addon : SkyBlockFeatures.ALL) {
			features.add(Adapters.featureOf(addon));
		}
		return features;
	}

	/** An explanation without a name ("It works by itself.") is no such row: it says what the feature does. */
	private static boolean namedInformation(Setting<?> setting) {
		return setting instanceof NoteSetting || setting instanceof InfoSetting && !setting.labelText().isBlank();
	}

	@Test
	void noGroupIsMadeOfNotesOnly() {
		List<String> notes = new ArrayList<>();
		for (Feature feature : features()) {
			Map<String, Boolean> onlyNotes = new LinkedHashMap<>();
			for (Setting<?> setting : feature.settings()) {
				String group = feature.sectionOf(setting);
				if (group != null && !group.isEmpty()) {
					onlyNotes.merge(group, namedInformation(setting), Boolean::logicalAnd);
				}
			}
			onlyNotes.forEach((group, only) -> {
				if (only) {
					notes.add(feature.id() + " › " + group);
				}
			});
		}
		assertEquals(List.of(), notes, "groups without a setting");
	}

	@Test
	void theRemovedNotesAreGoneFromWhatTheSearchReads() {
		for (Feature feature : features()) {
			for (Setting<?> setting : feature.settings()) {
				String read = (setting.labelText() + " " + feature.sectionOf(setting) + " " + setting.description() + " " + setting.searchText()).toLowerCase(Locale.ROOT);
				for (String removed : REMOVED) {
					assertFalse(read.contains(removed.toLowerCase(Locale.ROOT)), feature.id() + "." + setting.key() + ": " + removed);
				}
				assertFalse(setting instanceof InfoSetting && REMOVED_KEYS.contains(setting.key()), feature.id() + "." + setting.key());
			}
		}
	}
}
