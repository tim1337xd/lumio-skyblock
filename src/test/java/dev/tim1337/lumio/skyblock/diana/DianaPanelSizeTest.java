package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.config.setting.Setting;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The Diana panels keep their size whether a menu or the chat is open or not (2026-12-02): the switch at the foot that showed only then is gone,
 * "Only what I have" is a row of the sheets of Diana mobs and Diana loot, with the same saved value.
 */
class DianaPanelSizeTest {
	private static final BooleanSupplier REAL = DianaPanel.screenOpen;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	@AfterEach
	void putBack() {
		DianaPanel.screenOpen = REAL;
	}

	private static List<DianaPanel> panels() {
		return List.of(SkyBlockFeatures.DIANA_MOBS, SkyBlockFeatures.DIANA_LOOT, SkyBlockFeatures.DIANA_SINCE, SkyBlockFeatures.DIANA_CROWN, SkyBlockFeatures.DIANA_LOOT_SHARE);
	}

	@Test
	void theSizeIsTheSameWithAScreenOpenAndWithout() {
		for (boolean onlyMine : new boolean[] {true, false}) {
			SkyBlockFeatures.DIANA_PANELS.load(com.google.gson.JsonParser.parseString("{\"only_mine\": " + onlyMine + "}").getAsJsonObject());
			for (DianaPanel panel : panels()) {
				DianaPanel.screenOpen = () -> false;
				int height = panel.panelHeight();
				int width = panel.panelWidth();
				DianaPanel.screenOpen = () -> true;
				assertEquals(height, panel.panelHeight(), panel.id() + ": the same height with a screen open");
				assertEquals(width, panel.panelWidth(), panel.id() + ": the same width with a screen open");
			}
		}
	}

	@Test
	void onlyWhatIHaveStaysARowOfTheSheetsWithOneValue() {
		Setting<?> inMobs = row(SkyBlockFeatures.DIANA_MOBS);
		Setting<?> inLoot = row(SkyBlockFeatures.DIANA_LOOT);
		assertTrue(inMobs != null && inLoot != null, "Diana mobs and Diana loot have the row");
		((dev.tim1337.lumio.config.setting.BooleanSetting) inMobs).set(false);
		assertFalse((Boolean) inLoot.get(), "one value for both");
		assertFalse(SkyBlockFeatures.DIANA_PANELS.save().get("only_mine").getAsBoolean(), "saved where it was");
		((dev.tim1337.lumio.config.setting.BooleanSetting) inLoot).set(true);
		assertTrue(SkyBlockFeatures.DIANA_PANELS.save().get("only_mine").getAsBoolean());
		assertEquals(null, row(SkyBlockFeatures.DIANA_SINCE), "Diana stats shows every row");
	}

	private static Setting<?> row(DianaPanel panel) {
		for (Setting<?> setting : Adapters.featureOf(panel).settings()) {
			if (setting.key().equals("only_mine")) {
				return setting;
			}
		}
		return null;
	}
}
