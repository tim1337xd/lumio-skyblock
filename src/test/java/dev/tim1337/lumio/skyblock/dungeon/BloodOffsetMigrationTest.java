package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/** The blood camp's timer offset moved to a new key: the untouched old default goes, a value the player set is kept. */
class BloodOffsetMigrationTest {
	private static JsonObject oldConfig(double millis) {
		JsonObject json = new JsonObject();
		json.addProperty(DungeonBloodCampFeature.OLD_OFFSET_KEY, millis);
		return json;
	}

	@Test
	void theUntouchedOldDefaultMovesToTheNewDefault() {
		JsonObject json = oldConfig(DungeonBloodCampFeature.OLD_DEFAULT_OFFSET_MILLIS);
		DungeonBloodCampFeature.keepOwnOffset(json);
		assertFalse(json.has(DungeonBloodCampFeature.OFFSET_KEY));
	}

	@Test
	void aValueThePlayerSetIsKept() {
		JsonObject json = oldConfig(-25);
		DungeonBloodCampFeature.keepOwnOffset(json);
		assertEquals(-25, json.get(DungeonBloodCampFeature.OFFSET_KEY).getAsDouble());
	}

	@Test
	void aConfigWithTheNewKeyIsLeftAlone() {
		JsonObject json = oldConfig(70);
		json.addProperty(DungeonBloodCampFeature.OFFSET_KEY, 10);
		DungeonBloodCampFeature.keepOwnOffset(json);
		assertEquals(10, json.get(DungeonBloodCampFeature.OFFSET_KEY).getAsDouble());
	}

	@Test
	void aConfigWithoutAnOffsetGetsNone() {
		JsonObject json = new JsonObject();
		DungeonBloodCampFeature.keepOwnOffset(json);
		assertFalse(json.has(DungeonBloodCampFeature.OFFSET_KEY));
	}
}
