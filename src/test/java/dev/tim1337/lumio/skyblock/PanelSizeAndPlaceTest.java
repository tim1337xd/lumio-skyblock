package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.addon.Adapters;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.config.Feature;
import dev.tim1337.lumio.hud.HudPanelFeature;
import dev.tim1337.lumio.hud.PanelSizes;

import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Every panel of the add-on has the main mod's size steps and the HUD editor's "Reset place" by being a panel, with nothing to do per panel, and a saved size
 * between the steps stays as it is.
 */
class PanelSizeAndPlaceTest {
	private static final float EPS = 0.0001f;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	private static List<HudPanelFeature> panels() {
		List<HudPanelFeature> panels = new ArrayList<>();
		for (AddonPanel panel : SkyBlockFeatures.HUDS) {
			panels.add((HudPanelFeature) Adapters.featureOf(panel));
		}
		assertFalse(panels.isEmpty());
		return panels;
	}

	@Test
	void everyPanelTakesEveryStep() {
		for (HudPanelFeature panel : panels()) {
			for (int i = 0; i < PanelSizes.stepCount(); i++) {
				panel.hudSetScaleAnchored(PanelSizes.step(i));
				assertEquals(i, PanelSizes.stepOf(panel.hudScale()), panel.id());
			}
			panel.resetSettings();
		}
	}

	@Test
	void aSavedSizeBetweenTheStepsStays() {
		for (HudPanelFeature panel : panels()) {
			for (float saved : new float[]{0.9f, 1.1f}) {
				JsonObject json = panel.save();
				json.addProperty("look_mode", "CUSTOM");
				json.addProperty("scale", saved);
				panel.load(json);
				assertEquals(saved, panel.hudScale(), EPS, panel.id());
				assertEquals(saved, panel.save().get("scale").getAsFloat(), EPS, panel.id());
				assertEquals(-1, PanelSizes.stepOf(panel.hudScale()), panel.id());
			}
			panel.resetSettings();
		}
	}

	/**
	 * "Reset place" in the HUD editor, the only reset of a place: on every size of screen, where a panel nobody moved may have another place and size, it
	 * brings back exactly those.
	 */
	@Test
	void resettingThePlaceBringsBackWhatEachScreenHad() throws ReflectiveOperationException {
		Method onScreen = HudPanelFeature.class.getDeclaredMethod("onScreen", int.class, int.class);
		onScreen.setAccessible(true);
		Method ownPlace = HudPanelFeature.class.getDeclaredMethod("ownPlace");
		ownPlace.setAccessible(true);
		for (HudPanelFeature panel : panels()) {
			Feature sheet = panel.viewOf(panel.settingOf("scale"));
			assertFalse(sheet == null || sheet.settings().stream().anyMatch(setting -> setting.key().equals("reset_position") || setting.key().equals("look_back")),
				panel.id() + ": its Look sheet has no reset");
			JsonObject before = panel.save();
			for (int[] screen : new int[][]{{960, 540}, {640, 360}, {480, 270}}) {
				String where = panel.id() + " on " + screen[0] + "x" + screen[1];
				onScreen.invoke(panel, screen[0], screen[1]);
				Object place = ownPlace.invoke(panel);
				float size = panel.hudScale();
				panel.hudMove(41, -17);
				panel.hudAnchorNearest();
				assertNull(ownPlace.invoke(panel), where + ": moved");
				panel.hudResetPosition();
				assertEquals(place, ownPlace.invoke(panel), where);
				assertEquals(size, panel.hudScale(), EPS, where);
				assertEquals(before, panel.save(), where);
			}
		}
	}
}
