package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.api.experimental.ui.ResetNumbers;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.config.Feature;
import dev.tim1337.lumio.config.PageOutlines;
import dev.tim1337.lumio.config.setting.Setting;
import dev.tim1337.lumio.skyblock.data.ProfitData;
import dev.tim1337.lumio.skyblock.data.ProfitStore;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.ProfitTracker.Range;
import dev.tim1337.lumio.skyblock.dungeon.DungeonFloor;
import dev.tim1337.lumio.skyblock.fishing.SeaCreatures;
import dev.tim1337.lumio.skyblock.profit.ProfitHudFeature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The add-on's lines in the window "Reset numbers": each button shows its number and clears exactly that one (as the rows on the sheets did before),
 * here and in the files; nothing of another range, tracker, slayer, floor or profile. No sheet has a reset any more.
 */
class SkyBlockResetsTest {
	private static final List<ProfitHudFeature> PROFITS = List.of(SkyBlockFeatures.MINING_PROFIT, SkyBlockFeatures.FARMING_PROFIT, SkyBlockFeatures.SLAYER_PROFIT,
		SkyBlockFeatures.FISHING_PROFIT, SkyBlockFeatures.CORPSE_PROFIT, SkyBlockFeatures.EXPERIMENT_PROFIT, SkyBlockFeatures.DRAGON_PROFIT);
	private static final Range[] RANGES = {Range.SESSION, Range.TODAY, Range.LIFETIME};

	@TempDir
	Path folder;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
		PageOutlines.apply("lumio-skyblock");
	}

	@BeforeEach
	void fill() throws ReflectiveOperationException {
		empty();
		for (int i = 0; i < PROFITS.size(); i++) {
			if (PROFITS.get(i) == SkyBlockFeatures.SLAYER_PROFIT) {
				slayer("REVENANT");
				fill(PROFITS.get(i).tracker(), 900_000);
				slayer("VOIDGLOOM");
			}
			fill(PROFITS.get(i).tracker(), 1_000_000 * (i + 1));
		}
		fill(SkyBlockFeatures.DIANA_PROFIT.tracker(), 55_000_000);
		for (int i = 0; i < 12; i++) {
			call(SkyBlockFeatures.SEA_CREATURES, "caught", SeaCreatures.all().getFirst());
		}
		int amount = 1_000;
		for (ProfitTracker powder : powders()) {
			powder.count("powder", amount);
			powder.count("chests", 3);
			powder.addTime(60_000L);
			amount *= 10;
		}
	}

	@AfterEach
	void empty() throws ReflectiveOperationException {
		for (String kind : new String[] {"REVENANT", "VOIDGLOOM"}) {
			slayer(kind);
			for (Range range : RANGES) {
				SkyBlockFeatures.SLAYER_PROFIT.startOver(range);
			}
		}
		for (Range range : RANGES) {
			PROFITS.forEach(profit -> profit.startOver(range));
			SkyBlockFeatures.DIANA_PROFIT.startOver(range);
			SkyBlockFeatures.SEA_CREATURES.startOver(range);
			SkyBlockFeatures.POWDER_HELPER.startOver(range);
		}
		startedOver(false);
	}

	private static void slayer(String kind) {
		JsonObject json = new JsonObject();
		json.addProperty("slayer", kind);
		SkyBlockFeatures.SLAYER_PROFIT.load(json);
	}

	private static void fill(ProfitTracker tracker, double coins) {
		tracker.addCoins(coins);
		tracker.add("RESET_TEST_ITEM", "Item", 64);
		tracker.addCost(1_000);
		tracker.addTime(3_600_000L);
		tracker.addEvent();
		tracker.count("counted", 5);
	}

	// ------------------------------------------------------------------------------------------------------------ the lines

	@Test
	void theLinesAndWhatTheirButtonsShow() {
		List<String> lines = SkyBlockResets.trackers().stream()
			.map(line -> line.name() + " " + line.session().shown().get() + " " + line.today().shown().get() + " " + line.allTime().shown().get()).toList();
		assertEquals(List.of("Mining 999k 999k 999k", "Farming 2.00M 2.00M 2.00M", "Slayers 3.00M 3.00M 3.00M", "Fishing 4.00M 4.00M 4.00M",
			"Corpses 5.00M 5.00M 5.00M", "Experiments 6.00M 6.00M 6.00M", "Dragons 7.00M 7.00M 7.00M", "Sea creatures 12 12 12", "Powder 111k 111k 111k"), lines);
		assertEquals("Voidgloom", SkyBlockResets.trackers().get(2).note().get(), "each slayer has its own numbers");
		assertEquals(List.of("Best dungeon splits", "Saved terrain"), SkyBlockResets.saved().stream().map(ResetNumbers.Saved::name).toList());
	}

	@Test
	void eachButtonClearsItsNumberAndNoOther() throws ReflectiveOperationException {
		List<ResetNumbers.Tracker> lines = SkyBlockResets.trackers();
		for (int line = 0; line < lines.size(); line++) {
			ResetNumbers.Number[] numbers = {lines.get(line).session(), lines.get(line).today(), lines.get(line).allTime()};
			for (int column = 0; column < numbers.length; column++) {
				fill();
				Map<String, String> before = held();
				String cleared = lines.get(line).name() + " " + RANGES[column];
				assertNotEquals("0", numbers[column].shown().get(), cleared);
				numbers[column].clear().run();
				assertEquals("0", numbers[column].shown().get(), cleared);
				Map<String, String> after = held();
				assertEquals(before.keySet(), after.keySet());
				for (String key : before.keySet()) {
					if (key.equals(cleared)) {
						assertTrue(after.get(key).replaceAll("[^1-9]", "").isEmpty(), key + " holds nothing any more: " + after.get(key));
					} else {
						assertEquals(before.get(key), after.get(key), key + " after " + cleared);
					}
				}
			}
		}
	}

	/** @return all that is counted, by the line and range, with the other slayer and Diana, which have no line */
	private static Map<String, String> held() throws ReflectiveOperationException {
		Map<String, String> held = new LinkedHashMap<>();
		List<String> names = SkyBlockResets.trackers().stream().map(ResetNumbers.Tracker::name).toList();
		Object slayers = get(SkyBlockFeatures.SLAYER_PROFIT, "trackers");
		Map<?, ?> each = (Map<?, ?>) get(slayers, "slayers");
		ProfitTracker revenant = (ProfitTracker) each.entrySet().stream().filter(entry -> entry.getKey().toString().equals("REVENANT")).findFirst().orElseThrow().getValue();
		for (Range range : RANGES) {
			for (int i = 0; i < PROFITS.size(); i++) {
				held.put(names.get(i) + " " + range, text(PROFITS.get(i).tracker(), range));
			}
			held.put("Revenant " + range, text(revenant, range));
			held.put("Diana " + range, text(SkyBlockFeatures.DIANA_PROFIT.tracker(), range));
			StringBuilder powder = new StringBuilder();
			for (ProfitTracker one : powders()) {
				powder.append(text(one, range)).append("; ");
			}
			held.put("Powder " + range, powder.toString());
			Object bucket = get(SkyBlockFeatures.SEA_CREATURES, range.name().toLowerCase(java.util.Locale.ROOT));
			held.put("Sea creatures " + range, get(bucket, "catches") + " " + get(bucket, "counts") + " " + get(bucket, "since") + " " + get(bucket, "lastAt") + " "
				+ get(bucket, "doubleHooks") + " " + get(bucket, "activeMillis"));
		}
		return held;
	}

	private static String text(ProfitTracker tracker, Range range) {
		ProfitTracker.Bucket bucket = tracker.bucket(range);
		StringBuilder text = new StringBuilder();
		bucket.items.values().forEach(item -> text.append(item.id).append(' ').append(item.count).append(' '));
		return text + "coins " + bucket.coins + " spent " + bucket.spent + " rounds " + bucket.events + " time " + bucket.activeMillis + " " + bucket.counters;
	}

	private static ProfitTracker[] powders() throws ReflectiveOperationException {
		return (ProfitTracker[]) get(get(SkyBlockFeatures.POWDER_HELPER, "gains"), "trackers");
	}

	// ------------------------------------------------------------------------------------------------------------ the files

	@Test
	void whatIsClearedStaysClearedInTheFilesOfTheSameProfile() throws Exception {
		ProfitStore store = new ProfitStore(folder);
		PROFITS.forEach(profit -> store.add(profit.id(), profit.stored()));
		store.add(SkyBlockFeatures.POWDER_HELPER.id(), SkyBlockFeatures.POWDER_HELPER.stored());
		store.play("Mango");
		store.save();
		store.play("Peach");
		store.save();
		String otherProfile = Files.readString(folder.resolve("mango.json"));
		fill();
		store.save();
		JsonObject before = JsonParser.parseString(Files.readString(folder.resolve("peach.json"))).getAsJsonObject();
		List<ResetNumbers.Tracker> lines = SkyBlockResets.trackers();
		for (ResetNumbers.Tracker line : List.of(lines.get(0), lines.get(8))) {
			startedOver(false);
			line.allTime().clear().run();
			assertTrue((boolean) staticField("startedOver").get(null), line.name() + " is written at the next tick, the backup too");
		}
		store.saveStartedOver(store.profile(), store.collect());
		for (String file : new String[] {"peach.json", "peach.json.bak"}) {
			JsonObject now = JsonParser.parseString(Files.readString(folder.resolve(file))).getAsJsonObject();
			JsonObject mining = now.getAsJsonObject("mining_profit").getAsJsonObject("profit");
			assertEquals(0, mining.getAsJsonObject("lifetime").getAsJsonObject("items").size(), file);
			assertEquals(0.0, mining.getAsJsonObject("lifetime").get("coins").getAsDouble(), file);
			assertEquals(before.getAsJsonObject("mining_profit").getAsJsonObject("profit").get("today"), mining.get("today"), file);
			for (ProfitHudFeature profit : PROFITS.subList(1, PROFITS.size())) {
				assertEquals(before.get(profit.id()), now.get(profit.id()), file + " " + profit.id());
			}
			JsonObject powder = now.getAsJsonObject("powder_helper").getAsJsonObject("gemstone");
			assertFalse(powder.getAsJsonObject("lifetime").has("counters"), file);
			assertEquals(before.getAsJsonObject("powder_helper").getAsJsonObject("gemstone").get("today"), powder.get("today"), file);
		}
		assertEquals(otherProfile, Files.readString(folder.resolve("mango.json")), "another profile's file");
	}

	@Test
	void resetAllClearsAllTimeOfEveryProfitPanelEverySlayerAndThePowderAndNothingElse() throws ReflectiveOperationException {
		ResetNumbers.ResetAll all = SkyBlockResets.resetAll();
		assertEquals("Reset all", all.button());
		assertEquals("Clear all numbers of all profit panels?", all.question());
		assertEquals("Session, today and all time, every slayer, the powder · this profile", all.note().get());
		Map<String, String> before = held();
		startedOver(false);
		all.clear().run();
		assertTrue((boolean) staticField("startedOver").get(null), "written at the next tick for the profile played, the backup too");
		Map<String, String> after = held();
		for (String key : before.keySet()) {
			boolean kept = key.startsWith("Diana ") || key.startsWith("Sea creatures ");
			if (kept) {
				assertEquals(before.get(key), after.get(key), key + " is not part of it");
			} else {
				// all time, and today and the session with it: they would show more than all time otherwise
				assertTrue(after.get(key).replaceAll("[^1-9]", "").isEmpty(), key + " holds nothing any more: " + after.get(key));
			}
		}
		Object slayers = get(SkyBlockFeatures.SLAYER_PROFIT, "trackers");
		for (Object slayer : ((Map<?, ?>) get(slayers, "slayers")).values()) {
			assertEquals(0.0, ((ProfitTracker) slayer).bucket(Range.LIFETIME).coins, "every slayer, not only the one shown");
		}
	}

	@Test
	void theSingleLinesStayAsTheyWere() {
		List<String> lines = SkyBlockResets.trackers().stream().map(ResetNumbers.Tracker::name).toList();
		assertEquals(List.of("Mining", "Farming", "Slayers", "Fishing", "Corpses", "Experiments", "Dragons", "Sea creatures", "Powder"), lines);
		SkyBlockResets.trackers().get(0).allTime().clear().run();
		assertNotEquals("0", SkyBlockResets.trackers().get(0).today().shown().get(), "a single line clears its own number only, as before");
	}

	@Test
	void theSeaCreaturesAreSavedWithTheSettings() {
		SkyBlockResets.trackers().get(7).allTime().clear().run();
		JsonObject total = SkyBlockFeatures.SEA_CREATURES.save().getAsJsonObject("total");
		assertEquals(0, total.getAsJsonObject("lifetime").get("catches").getAsLong());
		assertEquals(12, total.getAsJsonObject("today").get("catches").getAsLong());
	}

	@Test
	void theBestsOfTheLastFloorGoAndNoOther() throws ReflectiveOperationException {
		JsonObject settings = SkyBlockFeatures.DUNGEON_SPLITS.save();
		ResetNumbers.Saved line = SkyBlockResets.saved().getFirst();
		Field lastFloor = field(SkyBlockFeatures.DUNGEON_SPLITS.getClass(), "lastFloor");
		try {
			JsonObject filled = settings.deepCopy();
			for (String prefix : new String[] {"", "section_"}) {
				for (String list : new String[] {"best", "last", "best_ticks", "last_ticks"}) {
					filled.add(prefix + list, JsonParser.parseString("{\"F7\": [30000, 70000], \"M7\": [40000, 80000]}"));
				}
			}
			SkyBlockFeatures.DUNGEON_SPLITS.load(filled);
			lastFloor.set(SkyBlockFeatures.DUNGEON_SPLITS, null);
			line.clear().run();
			assertEquals(filled, SkyBlockFeatures.DUNGEON_SPLITS.save(), "no floor yet: nothing goes");
			lastFloor.set(SkyBlockFeatures.DUNGEON_SPLITS, DungeonFloor.F7);
			assertEquals("Only F7, the last floor run", line.note().get());
			line.clear().run();
			JsonObject wanted = filled.deepCopy();
			for (String list : new String[] {"best", "best_ticks", "section_best", "section_best_ticks"}) {
				wanted.getAsJsonObject(list).remove("F7");
			}
			assertEquals(wanted, SkyBlockFeatures.DUNGEON_SPLITS.save(), "the last runs and the other floor stay");
		} finally {
			lastFloor.set(SkyBlockFeatures.DUNGEON_SPLITS, null);
			SkyBlockFeatures.DUNGEON_SPLITS.load(settings);
		}
	}

	// ------------------------------------------------------------------------------------------------------------ the sheets

	@Test
	void noSheetHasAResetRowAndThreeLeadToTheWindow() {
		List<String> links = new ArrayList<>();
		for (AddonFeature feature : SkyBlockFeatures.ALL) {
			Feature own = Adapters.featureOf(feature);
			for (String gone : new String[] {"reset_session", "reset_today", "reset_lifetime", "reset_bests", "delete_saved"}) {
				assertNull(own.settingOf(gone), feature.id() + "." + gone);
			}
			Setting<?> link = own.settingOf(ResetNumbers.LINK_KEY);
			if (link != null) {
				links.add(feature.id());
				assertTrue(own.shownSettings().contains(link), feature.id() + ": on the sheet itself");
				assertEquals(ResetNumbers.TITLE, link.labelText());
				assertNull(link.save());
			}
		}
		assertEquals(List.of("sea_creatures", "dungeon_splits", "powder_helper"), links);
		assertFalse(Adapters.featureOf(SkyBlockFeatures.DUNGEON_SPLITS).settingOf(ResetNumbers.LINK_KEY).searchWords().isEmpty());
		for (String word : "reset session today all time start over".split(" ")) {
			assertTrue(Adapters.featureOf(SkyBlockFeatures.POWDER_HELPER).settingOf(ResetNumbers.LINK_KEY).searchWords().contains(word), word);
		}
	}

	/** The end of the Profit page leads there too. */
	@Test
	void theProfitPageLeadsToTheWindow() {
		Feature profit = (Feature) SkyBlockFeatures.SKYBLOCK_CATEGORIES.stream().filter(page -> page.nameText().equals("Profit")).findFirst().orElseThrow();
		Setting<?> last = profit.settings().getLast();
		assertNotNull(last);
		assertEquals("Counted numbers", last.labelText());
	}

	// ------------------------------------------------------------------------------------------------------------ helpers

	private static Field staticField(String name) throws ReflectiveOperationException {
		return field(ProfitData.class, name);
	}

	private static void startedOver(boolean value) throws ReflectiveOperationException {
		staticField("startedOver").setBoolean(null, value);
	}

	private static Field field(Class<?> from, String name) throws ReflectiveOperationException {
		Field field = from.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Object get(Object owner, String name) throws ReflectiveOperationException {
		return field(owner.getClass(), name).get(owner);
	}

	private static void call(Object owner, String name, Object argument) throws ReflectiveOperationException {
		for (Method method : owner.getClass().getDeclaredMethods()) {
			if (method.getName().equals(name) && method.getParameterCount() == 1 && method.getParameterTypes()[0].isInstance(argument)) {
				method.setAccessible(true);
				method.invoke(owner, argument);
				return;
			}
		}
		throw new NoSuchMethodException(name);
	}
}
