package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Rare mobs › Sharing as a table (2026-12-04): what the two switches were moves over, a column with nothing ticked is off, and each mob counts alone. */
class DianaSharingTest {
	private static final List<DianaMob> RARE = Stream.of(DianaMob.all()).filter(DianaMob::rare).toList();
	private static final DianaRareMobsFeature FEATURE = SkyBlockFeatures.DIANA_RARE_MOBS;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void asAtFirst() {
		load("""
			{"enabled": false, "show_shared": {"show_minos_inquisitor": true, "show_sphinx": true, "show_manticore": true, "show_king_minos": true},
			 "share_mobs": {"share_minos_inquisitor": false, "share_sphinx": false, "share_manticore": false, "share_king_minos": false}}""");
	}

	/** Loads a saved section of before or now, as the game does: the step first. */
	private static JsonObject load(String section) {
		JsonObject all = new JsonObject();
		all.add("diana_rare_mobs", JsonParser.parseString(section));
		DianaSharingUpgrade.apply(all);
		JsonObject upgraded = all.getAsJsonObject("diana_rare_mobs");
		FEATURE.load(upgraded);
		JsonObject again = all.deepCopy();
		DianaSharingUpgrade.apply(again);
		assertEquals(all, again, "the step leaves its own result alone");
		return upgraded;
	}

	private static List<DianaMob> which(Predicate<DianaMob> does) {
		return RARE.stream().filter(does).toList();
	}

	@Test
	void everySwitchOfBeforeMovesOver() {
		// both on, the Sphinx taken out of the own ones
		JsonObject saved = load("""
			{"enabled": true, "party_waypoints": true, "share_mob": true,
			 "share_mobs": {"share_minos_inquisitor": true, "share_sphinx": false, "share_manticore": true, "share_king_minos": true}}""");
		assertEquals(RARE, which(FEATURE::showsShared), "all four");
		assertEquals(List.of(DianaMob.MINOS_INQUISITOR, DianaMob.MANTICORE, DianaMob.KING_MINOS), which(FEATURE::sharesMine), "my mobs");
		assertFalse(saved.has("party_waypoints") || saved.has("share_mob"), "the switches are gone");
		// both off, the list still full
		load("""
			{"enabled": true, "party_waypoints": false, "share_mob": false,
			 "share_mobs": {"share_minos_inquisitor": true, "share_sphinx": true, "share_manticore": true, "share_king_minos": true}}""");
		assertEquals(List.of(), which(FEATURE::showsShared));
		assertEquals(List.of(), which(FEATURE::sharesMine), "off is nothing ticked");
		// share mine on before there was a list: every mob
		load("{\"enabled\": true, \"party_waypoints\": true, \"share_mob\": true}");
		assertEquals(RARE, which(FEATURE::sharesMine));
	}

	@Test
	void aConfigWithoutThemStaysAsItIs() {
		JsonObject all = JsonParser.parseString("{\"diana_rare_mobs\": {\"enabled\": true, \"color\": {}}, \"pet\": {}}").getAsJsonObject();
		JsonObject before = all.deepCopy();
		DianaSharingUpgrade.apply(all);
		assertEquals(before, all);
		DianaSharingUpgrade.apply(new JsonObject());
	}

	@Test
	void anOlderLayoutGoesThroughBothSteps() {
		// Rare mobs off, only the Sphinx on: its section is on now, and nothing of the sharing starts by that
		JsonObject all = JsonParser.parseString("""
			{"diana_rare_mobs": {"enabled": false, "party_waypoints": true, "share_mob": true}, "diana_sphinx": {"enabled": true}}""").getAsJsonObject();
		DianaSettingsUpgrade.apply(all);
		DianaSharingUpgrade.apply(all);
		FEATURE.load(all.getAsJsonObject("diana_rare_mobs"));
		assertEquals(List.of(), which(FEATURE::showsShared));
		assertEquals(List.of(), which(FEATURE::sharesMine));
	}

	@Test
	void aColumnWithNothingTickedIsOffAndEachMobCountsAlone() {
		load("""
			{"enabled": true, "show_shared": {"show_minos_inquisitor": false, "show_sphinx": true, "show_manticore": false, "show_king_minos": false},
			 "share_mobs": {"share_minos_inquisitor": false, "share_sphinx": false, "share_manticore": false, "share_king_minos": false}}""");
		assertEquals(List.of(DianaMob.SPHINX), which(FEATURE::showsShared));
		assertEquals(List.of(), which(FEATURE::sharesMine));
		assertEquals(true, FEATURE.showsAnyShared());
		load("""
			{"enabled": true, "show_shared": {"show_minos_inquisitor": false, "show_sphinx": false, "show_manticore": false, "show_king_minos": false}}""");
		assertFalse(FEATURE.showsAnyShared(), "an empty column is off");
		assertFalse(FEATURE.showsShared(DianaMob.MINOTAUR), "a common mob is never shared");
		// with the module off nothing is shown or shared, whatever is ticked
		load("""
			{"enabled": false, "show_shared": {"show_sphinx": true}, "share_mobs": {"share_sphinx": true}}""");
		assertFalse(FEATURE.showsAnyShared() || FEATURE.showsShared(DianaMob.SPHINX) || FEATURE.sharesMine(DianaMob.SPHINX));
	}

	@Test
	void aMarkerGoesWhenItsMobIsClearedAndTheOthersStay() {
		java.util.Set<String> shown = new java.util.TreeSet<>();
		SharedRareMobs shared = new SharedRareMobs("t_", new SharedRareMobs.Shower() {
			@Override
			public void show(String key, SharedRareMobs.Marker marker) {
				shown.add(marker.mob.name());
			}

			@Override
			public void remove(String key) {
				shown.removeIf(name -> key.toUpperCase(java.util.Locale.ROOT).contains(name));
			}
		});
		shared.add(new PartyShare.Shared("Ann", DianaMob.SPHINX, 0, 70, 0), 0);
		shared.add(new PartyShare.Shared("Ben", DianaMob.MANTICORE, 50, 70, 0), 0);
		shared.hideUnless(mob -> mob != DianaMob.MANTICORE);
		assertEquals(DianaMob.SPHINX, shared.newest().mob, "the line leads to the one still shown");
		assertEquals(2, shared.size(), "both stay known, for the loot share panel");
	}
}
