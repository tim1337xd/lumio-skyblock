package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.feature.AddonPage;
import dev.tim1337.lumio.api.feature.FeatureView;
import dev.tim1337.lumio.config.Feature;
import dev.tim1337.lumio.config.setting.Setting;
import dev.tim1337.lumio.menu.FeatureListFeature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Diana is no longer marked as work in progress (the user, 2026-12-05): no tag on its features, its page or its sidebar entry and tile, no note at
 * the top of its page; since the same night no "Report a problem" row either, Pause after and the overview lead it. Every default of Diana stays as it was
 * before (the file was written from the build before the change), and the setup still offers none of its features.
 */
class DianaNoWipTest {
	private static final String DEFAULTS_BEFORE = "/diana/defaults-before-no-wip.txt";
	private static final List<String> SHIPPED = List.of("/assets/lumio-skyblock/defaults.json", "/assets/lumio-skyblock/defaults-fresh.json",
		"/assets/lumio-skyblock/presets/skyblock.json");

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	/** @return the Diana page, as listed under SkyBlock in the sidebar */
	private static FeatureListFeature page() {
		for (AddonPage page : SkyBlockFeatures.SKYBLOCK_CATEGORIES) {
			if (Adapters.featureOf(page).nameText().equals("Diana")) {
				return (FeatureListFeature) Adapters.featureOf(page);
			}
		}
		throw new AssertionError("no Diana page");
	}

	/** @return every feature of Diana: those whose id says so (its parts and panels too) */
	private static List<AddonFeature> dianaFeatures() {
		return SkyBlockFeatures.ALL.stream().filter(feature -> feature.id().startsWith("diana")).toList();
	}

	@Test
	void noDianaFeaturePageOrEntryCarriesTheTag() {
		FeatureListFeature page = page();
		// the rows are made with the note and the tags of a group still being tested
		List<Setting<?>> rows = page.settings();
		assertFalse(page.isWorkInProgress(), "the page's title, its sidebar entry and its tile");
		assertFalse(((FeatureListFeature) Adapters.featureOf(SkyBlockFeatures.SKYBLOCK_PAGE)).isWorkInProgress("Diana"), "Diana under SkyBlock");
		List<String> tagged = new ArrayList<>();
		for (AddonFeature feature : dianaFeatures()) {
			if (Adapters.featureOf(feature).isWorkInProgress()) {
				tagged.add(feature.id());
			}
		}
		page.groups().forEach((group, features) -> {
			if (page.isWorkInProgress(group)) {
				tagged.add("group " + group);
			}
			features.stream().filter(Feature::isWorkInProgress).forEach(feature -> tagged.add(feature.id()));
		});
		assertEquals(List.of(), tagged, "tagged as work in progress");
		assertTrue(rows.stream().noneMatch(row -> row.labelText().contains("still being tested") || String.valueOf(row.description()).contains("still being tested")),
			"no note at the top");
	}

	@Test
	void pauseAfterAndTheOverviewLeadThePageWithoutAReportRow() {
		List<Setting<?>> rows = page().settings();
		assertTrue(rows.size() >= 2, "rows: " + rows.size());
		// the user, 2026-12-05: no "Report a problem" row any more; reporting stays on Home's GitHub button and in Menu settings
		assertTrue(rows.stream().noneMatch(row -> row.labelText().equals("Report a problem")), "no report row");
		assertEquals(List.of(SkyBlockFeatures.DIANA.pauseAfter().key(), SkyBlockFeatures.DIANA.overviewButton().key()),
			List.of(rows.get(0).key(), rows.get(1).key()), "Pause after and the overview first");
		assertEquals(rows.get(0).section(), rows.get(1).section(), "one card with Pause after and the overview");
	}

	/** Other features keep their tag: the F7 / M7 tab of Dungeons. */
	@Test
	void theOthersKeepTheirTag() {
		SkyBlockFeatures.DUNGEONS_PAGE.toString();
		List<String> tagged = new ArrayList<>();
		for (AddonFeature feature : SkyBlockFeatures.ALL) {
			if (Adapters.featureOf(feature).isWorkInProgress()) {
				tagged.add(feature.id());
			}
		}
		assertEquals(List.of("dungeon_terminals", "dungeon_f7", "dungeon_f7_devices", "dungeon_terminal_status", "dungeon_practice", "wither_dragons"), tagged);
	}

	/** The setup turned no feature still being tested on; without the tag Diana must still be in none of its groups. */
	@Test
	void theSetupOffersNoDianaFeature() {
		SkyBlockSetup setup = new SkyBlockSetup();
		List<FeatureView> offered = new ArrayList<>(setup.world().features().get());
		setup.activities().forEach(choice -> offered.addAll(choice.features().get()));
		assertTrue(offered.stream().noneMatch(feature -> feature.id().startsWith("diana")), "offered: " + offered.stream().map(FeatureView::id).toList());
	}

	/** Every setting of every Diana feature at its default, and what the shipped files hold for them, as before the change. */
	@Test
	void everyDianaDefaultStaysAsItWas() throws IOException {
		String now = defaults();
		String before;
		try (InputStream in = DianaNoWipTest.class.getResourceAsStream(DEFAULTS_BEFORE)) {
			assertNotNull(in, DEFAULTS_BEFORE + " (written from the build before):\n" + now);
			before = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		assertEquals(withoutDay(before), withoutDay(now));
	}

	/** @return the text with the profit tracker's "today" stamp left out: it is the day the test runs, no default */
	private static String withoutDay(String text) {
		return text.replaceAll("\"day\":\"\\d{4}-\\d{2}-\\d{2}\"", "\"day\":\"<today>\"");
	}

	/** @return one line per Diana feature and setting: "id.key = default", then the shipped files' lines for those features */
	private static String defaults() throws IOException {
		Map<String, String> lines = new TreeMap<>();
		for (AddonFeature addon : dianaFeatures()) {
			Feature feature = Adapters.featureOf(addon);
			JsonObject saved = feature.save();
			feature.resetSettings();
			JsonObject defaults = feature.save();
			feature.load(saved);
			defaults.entrySet().forEach(entry -> lines.put(feature.id() + "." + entry.getKey(), entry.getValue().toString()));
		}
		for (String name : SHIPPED) {
			JsonObject file;
			try (InputStream in = DianaNoWipTest.class.getResourceAsStream(name)) {
				assertNotNull(in, name);
				file = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			}
			for (AddonFeature addon : dianaFeatures()) {
				JsonElement own = file.get(addon.id());
				if (own != null) {
					lines.put(name + " " + addon.id(), own.toString());
				}
			}
		}
		StringBuilder text = new StringBuilder();
		lines.forEach((key, value) -> text.append(key).append(" = ").append(value).append('\n'));
		return text.toString();
	}
}
