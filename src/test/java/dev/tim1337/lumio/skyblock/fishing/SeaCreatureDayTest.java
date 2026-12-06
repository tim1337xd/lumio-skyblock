package dev.tim1337.lumio.skyblock.fishing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.skyblock.data.ProfitTracker.Range;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** The sea creatures' "Today" ends at midnight, also while nothing is caught; what the settings file holds comes back as it was. */
class SeaCreatureDayTest {
	private static final String SAVED = """
		{"today": {"catches": 12, "double_hooks": 2, "active_ms": 600000, "day": "2026-12-03", "creatures": {"Squid": 9, "Sea Walker": 3}, "since": {}, "last_at": {"Squid": 1780000000000}},
		"lifetime": {"catches": 4012, "double_hooks": 310, "active_ms": 90000000, "day": "", "creatures": {"Squid": 4000, "Sea Walker": 12}, "since": {}, "last_at": {"Squid": 1780000000000}}}""";
	private long now = at("2026-12-03T23:59:58");

	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static long at(String local) {
		return LocalDateTime.parse(local).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
	}

	private SeaCreatureHudFeature loaded() {
		return loaded(JsonParser.parseString(SAVED).getAsJsonObject());
	}

	private SeaCreatureHudFeature loaded(JsonObject total) {
		SeaCreatureHudFeature feature = new SeaCreatureHudFeature(() -> now);
		JsonObject settings = new JsonObject();
		settings.add("total", total);
		feature.load(settings);
		return feature;
	}

	@Test
	void aSavedFileComesBackAsItWas() {
		SeaCreatureHudFeature feature = loaded();
		assertEquals(12, feature.bucket(Range.TODAY).catches);
		assertEquals(4_012, feature.bucket(Range.LIFETIME).catches);
		assertEquals(JsonParser.parseString(SAVED), feature.save().get("total"));
	}

	@Test
	void todayEndsAtMidnightWithNothingCaught() {
		SeaCreatureHudFeature feature = loaded();
		assertEquals(12, feature.bucket(Range.TODAY).catches);
		now = at("2026-12-04T00:00:00");
		assertEquals(0, feature.bucket(Range.TODAY).catches, "yesterday's catches are not today's");
		assertEquals(4_012, feature.bucket(Range.LIFETIME).catches);
	}

	@Test
	void aBrokenEntryKeepsTheRest() {
		JsonObject total = JsonParser.parseString(SAVED).getAsJsonObject();
		JsonObject lifetime = total.getAsJsonObject("lifetime");
		for (String list : new String[] {"creatures", "since", "last_at"}) {
			lifetime.getAsJsonObject(list).addProperty("Catfish", "many");
		}
		assertEquals(JsonParser.parseString(SAVED), loaded(total).save().get("total"), "only the broken entries are left out");
	}

	@Test
	void aBrokenNumberKeepsTheRest() {
		JsonObject total = JsonParser.parseString(SAVED).getAsJsonObject();
		total.getAsJsonObject("lifetime").addProperty("double_hooks", "many");
		SeaCreatureHudFeature.Bucket lifetime = loaded(total).bucket(Range.LIFETIME);
		assertEquals(0, lifetime.doubleHooks);
		assertEquals(4_012, lifetime.catches);
		assertEquals(4_000, lifetime.counts.get("Squid"));
	}
}
