package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.config.Feature;
import dev.tim1337.lumio.config.setting.ColorSetting;
import dev.tim1337.lumio.config.setting.EnumSetting;
import dev.tim1337.lumio.config.setting.Setting;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.data.TextContrast;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The real Livid's color, of his outline and the tracer to him alike: the Livid's own (lifted where it would not read), for all nine; and a config
 * from before keeps an outline color the player chose.
 */
class LividColorsTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	@Test
	void everyLividIsMarkedInItsOwnColor() {
		DungeonLividFeature livid = SkyBlockFeatures.DUNGEON_LIVID;
		try {
			for (DyeColor wool : LividState.WOOLS) {
				livid.state.wool(wool);
				int rgb = LividState.rgbFor(wool);
				assertEquals(rgb, livid.color(null), wool + ": the outline takes the Livid's color");
				assertTrue(TextContrast.onDark(rgb) >= LividState.LEAST_CONTRAST - 1e-9, wool + " reads: " + TextContrast.onDark(rgb));
			}
		} finally {
			livid.state.reset();
		}
	}

	@Test
	void liftingKeepsAColorThatReadsAndOnlyLightensTheOthers() {
		for (DyeColor wool : LividState.WOOLS) {
			int game = wool.getTextColor() & 0xFFFFFF;
			int rgb = LividState.rgbFor(wool);
			if (TextContrast.onDark(game) >= LividState.LEAST_CONTRAST) {
				assertEquals(game, rgb, wool + " reads as it is");
			} else {
				assertTrue(TextContrast.luminance(rgb) > TextContrast.luminance(game), wool + " is lifted");
			}
		}
		assertEquals(-1, LividState.rgbFor(DyeColor.ORANGE), "no Livid of that color");
	}

	@Test
	void theOwnColorStaysPossible() {
		DungeonLividFeature livid = SkyBlockFeatures.DUNGEON_LIVID;
		Feature feature = Adapters.featureOf(livid);
		@SuppressWarnings("unchecked")
		EnumSetting<DungeonLividFeature.ColorFrom> from = (EnumSetting<DungeonLividFeature.ColorFrom>) setting(feature, DungeonLividFeature.OUTLINE_COLOR_FROM_KEY);
		ColorSetting own = (ColorSetting) setting(feature, DungeonLividFeature.OWN_OUTLINE_COLOR_KEY);
		from.reset();
		assertEquals(DungeonLividFeature.ColorFrom.LIVID, from.get(), "the Livid's color by default");
		try {
			livid.state.wool(DyeColor.GREEN);
			from.set(DungeonLividFeature.ColorFrom.OWN);
			own.set(0x123456);
			assertEquals(0x123456, livid.color(null), "a fixed color, as chosen");
		} finally {
			from.reset();
			own.reset();
			livid.state.reset();
		}
	}

	@Test
	void aColorThePlayerSetIsKept() {
		// the old default, untouched: the new default, the Livid's color
		assertFalse(migrated("{\"livid_color\":{\"color\":\"#FF6EC7\",\"menu\":false}}").has(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY));
		assertFalse(migrated("{\"livid_color\":\"#ff6ec7\"}").has(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY));
		assertFalse(migrated("{}").has(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY));
		// changed by the player: his own color stays
		assertEquals("OWN", migrated("{\"livid_color\":{\"color\":\"#00AAFF\",\"menu\":false}}").get(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY).getAsString());
		assertEquals("OWN", migrated("{\"livid_color\":{\"color\":\"#FF6EC7\",\"menu\":true}}").get(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY).getAsString());
		assertEquals("OWN", migrated("{\"livid_color\":\"#00AAFF\"}").get(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY).getAsString());
		// a choice saved by this version is never touched
		assertEquals("LIVID", migrated("{\"outline_color_from\":\"LIVID\",\"livid_color\":\"#00AAFF\"}").get(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY).getAsString());
		// a broken value changes nothing
		assertFalse(migrated("{\"livid_color\":\"pink\"}").has(DungeonLividFeature.OUTLINE_COLOR_FROM_KEY));
		assertNotEquals(DungeonLividFeature.OLD_OUTLINE_RGB, LividState.rgbFor(DyeColor.MAGENTA), "the pink of before is no Livid's color");
	}

	private static JsonObject migrated(String json) {
		JsonObject object = JsonParser.parseString(json).getAsJsonObject();
		DungeonLividFeature.keepOwnOutlineColor(object);
		return object;
	}

	private static Setting<?> setting(Feature feature, String key) {
		for (Setting<?> setting : feature.settings()) {
			if (setting.key().equals(key)) {
				return setting;
			}
		}
		throw new AssertionError("no setting " + key);
	}
}
