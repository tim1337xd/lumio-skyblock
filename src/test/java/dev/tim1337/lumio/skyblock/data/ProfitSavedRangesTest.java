package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.ProfitTracker.Bucket;
import dev.tim1337.lumio.skyblock.data.ProfitTracker.Range;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** The saved ranges of a profit tracker: a file comes back exactly as it was, "Today" ends at midnight, and one broken entry costs only itself. */
class ProfitSavedRangesTest {
	/** A tracker's part of a profile's file, as it is written since the profit store exists. */
	private static final String SAVED = """
		{
		  "today": {"coins": 1250.5, "spent": 100.0, "active_ms": 1800000, "events": 7, "day": "2026-12-03",
		    "items": {"MITHRIL_ORE": {"name": "Mithril", "count": 640, "price": 9.5}},
		    "counters": {"chests": 4}},
		  "lifetime": {"coins": 98765432.25, "spent": 50000.0, "active_ms": 360000000, "events": 4321,
		    "items": {"MITHRIL_ORE": {"name": "Mithril", "count": 12345678901, "price": 9.5},
		      "JUDGEMENT_CORE": {"name": "Judgement Core", "count": 2, "price": 2.5E8, "drop": true, "chat": true}},
		    "counters": {"chests": 400, "best": 1}},
		  "since": {"coins": 10.0, "spent": 0.0, "active_ms": 60000, "events": 1,
		    "items": {"MITHRIL_ORE": {"name": "Mithril", "count": 64, "price": 9.5}}},
		  "since_start": 1780000000000
		}""";
	private static final String TRACKER = "mining_profit";

	@TempDir
	Path folder;
	private long now = at("2026-12-03T23:59:58");

	private static long at(String local) {
		return LocalDateTime.parse(local).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
	}

	private static JsonObject saved() {
		return JsonParser.parseString(SAVED).getAsJsonObject();
	}

	private ProfitTracker loaded(JsonObject json) {
		ProfitTracker tracker = new ProfitTracker(() -> now);
		tracker.replaceSaved(json);
		return tracker;
	}

	private static ProfitStore.Part part(ProfitTracker tracker) {
		return new ProfitStore.Part() {
			@Override
			public JsonObject save() {
				return tracker.toJson();
			}

			@Override
			public void load(JsonObject json) {
				tracker.replaceSaved(json);
			}

			@Override
			public void merge(JsonObject json) {
				tracker.addSaved(json);
			}
		};
	}

	@Test
	void aProfilesFileComesBackExactlyAsItWas() throws IOException {
		Path file = folder.resolve("mango.json");
		Files.writeString(file, "{\"" + TRACKER + "\": " + SAVED + "}");
		for (int start = 0; start < 3; start++) {
			ProfitTracker tracker = new ProfitTracker(() -> now);
			ProfitStore store = new ProfitStore(folder);
			store.add(TRACKER, part(tracker));
			// the panel reads before the profile is known, then the server names it
			assertTrue(tracker.bucket(Range.TODAY).isEmpty());
			store.play(null);
			store.play("Mango");
			Bucket today = tracker.bucket(Range.TODAY);
			assertEquals(1_250.5, today.coins);
			assertEquals(640, today.items.get("MITHRIL_ORE").count);
			Bucket lifetime = tracker.bucket(Range.LIFETIME);
			assertEquals(98_765_432.25 + 12_345_678_901L * 9.5 + 2 * 2.5E8 - 50_000, lifetime.total());
			assertEquals(400, lifetime.counters.get("chests"));
			assertEquals(saved(), tracker.toJson());
			assertTrue(store.save());
			assertEquals(saved(), ProfitStore.read(file).get(TRACKER));
		}
	}

	@Test
	void todayEndsAtMidnightWithNothingCounted() {
		ProfitTracker tracker = loaded(saved());
		assertEquals(7, tracker.bucket(Range.TODAY).events);
		int before = tracker.changes();
		now = at("2026-12-04T00:00:00");
		assertTrue(tracker.bucket(Range.TODAY).isEmpty(), "yesterday's gains are not today's");
		assertEquals(0, tracker.bucket(Range.TODAY).events);
		assertTrue(tracker.changes() != before, "the panel is drawn anew");
		assertEquals(4_321, tracker.bucket(Range.LIFETIME).events);
		assertEquals(1, tracker.bucket(Range.SINCE_START).events);
		tracker.addEvent();
		assertEquals(1, tracker.bucket(Range.TODAY).events);
		assertEquals(4_322, tracker.bucket(Range.LIFETIME).events);
	}

	@Test
	void readingTodayBeforeAnythingIsLoadedChangesNothing() {
		ProfitTracker tracker = new ProfitTracker(() -> now);
		int before = tracker.changes();
		tracker.bucket(Range.TODAY);
		assertEquals(before, tracker.changes(), "nothing to save");
	}

	@Test
	void aBrokenItemKeepsTheRest() {
		JsonObject json = saved();
		JsonObject lifetime = json.getAsJsonObject("lifetime");
		lifetime.getAsJsonObject("items").addProperty("BROKEN", "no item");
		lifetime.getAsJsonObject("items").add("NO_COUNT", JsonParser.parseString("{\"name\": \"No count\", \"count\": \"many\", \"price\": 1.0}"));
		lifetime.getAsJsonObject("counters").addProperty("broken", "many");
		assertEquals(saved(), loaded(json).toJson(), "only the broken entries are left out");
	}

	@Test
	void aBrokenPriceKeepsTheItemsCount() {
		JsonObject json = saved();
		json.getAsJsonObject("lifetime").getAsJsonObject("items").getAsJsonObject("MITHRIL_ORE").addProperty("price", "dear");
		Bucket lifetime = loaded(json).bucket(Range.LIFETIME);
		assertEquals(12_345_678_901L, lifetime.items.get("MITHRIL_ORE").count);
		assertEquals(2, lifetime.items.get("JUDGEMENT_CORE").count);
	}

	@Test
	void aBrokenNumberKeepsTheRest() {
		JsonObject json = saved();
		json.getAsJsonObject("lifetime").addProperty("spent", "much");
		Bucket lifetime = loaded(json).bucket(Range.LIFETIME);
		assertEquals(0, lifetime.spent);
		assertEquals(98_765_432.25, lifetime.coins);
		assertEquals(4_321, lifetime.events);
		assertEquals(2, lifetime.items.size());
	}

	@Test
	void aBrokenStartKeepsTheOtherRanges() {
		JsonObject json = saved();
		json.addProperty("since_start", "then");
		ProfitTracker tracker = loaded(json);
		assertEquals(4_321, tracker.bucket(Range.LIFETIME).events);
		assertEquals(0, tracker.sinceStart());
		assertFalse(tracker.toJson().has("since"));
	}
}
