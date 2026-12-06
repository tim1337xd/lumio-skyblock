package dev.tim1337.lumio.skyblock.dungeon.waypoints;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointStyle;

import org.junit.jupiter.api.Test;

/** The dungeon waypoints' look: the general one unless the player set their own. */
class DungeonLookTest {
	private static final WaypointStyle OWN = new WaypointStyle(1.5f, WaypointStyle.TextScaling.SIGN, true, true, false, true, WaypointStyle.Marker.OUTLINE, 3f, 1f, true, 40f, 1f,
		false, 48, 1f);

	@Test
	void theGeneralLookUnlessTheSwitchIsOff() {
		WaypointStyle general = WaypointStyle.DEFAULT;
		assertSame(general, WaypointStyle.pick(true, general, OWN));
		assertSame(general, WaypointStyle.pick(true, general, null));
		assertSame(OWN, WaypointStyle.pick(false, general, OWN));
		// a changed general look reaches the dungeon waypoints while they use it
		WaypointStyle changed = new WaypointStyle(1f, WaypointStyle.TextScaling.SMALLER_FAR, true, true, true, false, WaypointStyle.Marker.BEAM, 2f, 1f, true, 80f, 1f, true, 0, 1f);
		assertSame(changed, WaypointStyle.pick(true, changed, OWN));
	}

	@Test
	void theDefaultsKeepTheDungeonPointsAsTheyWere() {
		WaypointStyle look = WaypointStyle.pick(true, WaypointStyle.DEFAULT, null);
		assertTrue(look.boxed());
		assertEquals(0.28f, look.fillOpacity(0.28f), "an open point's fill");
		assertEquals(0.6f, look.fillOpacity(0.6f), "a filled point's fill");
		assertEquals(2f, look.lineWidth());
		assertFalse(look.beamOn(false), "dungeon points have no beam");
		assertFalse(look.iconLabel());
		assertFalse(look.textBackground());
		assertTrue(look.textShadow());
		assertEquals(WaypointLook.labelSize(12), look.labelScale(12));
		assertTrue(look.inReach(400));
		assertFalse(DungeonLook.showsDistance(true, look), "no distance on dungeon labels, as before");
	}

	@Test
	void theirOwnLook() {
		assertTrue(DungeonLook.showsDistance(false, OWN), "a style with the distance shows it");
		assertFalse(DungeonLook.showsDistance(true, OWN));
		assertEquals(0f, OWN.fillOpacity(0.6f), "the outline alone");
		assertFalse(OWN.inReach(49));
		assertEquals(1f, OWN.nearOpacity(0.2));
	}

	@Test
	void anOldOwnLookReadsWithoutErrorsAndKeepsItsStrength() {
		com.google.gson.JsonObject old = com.google.gson.JsonParser.parseString("""
			{"use_general_look": false, "look_marker": "BEAM", "look_line_width": 5.0, "look_fill": 40.0, "look_beam_strength": 180.0,
			 "look_beam_height": 20.0, "look_text_distance": "SIGN", "look_show_distance": true}""").getAsJsonObject();
		DungeonLook.migrate(old);
		assertEquals(40f, old.get(DungeonLook.STRENGTH_KEY).getAsFloat(), "the fill wins");
		com.google.gson.JsonObject beamOnly = com.google.gson.JsonParser.parseString("{\"look_beam_strength\": 180.0}").getAsJsonObject();
		DungeonLook.migrate(beamOnly);
		assertEquals(180f, beamOnly.get(DungeonLook.STRENGTH_KEY).getAsFloat());
		com.google.gson.JsonObject defaults = com.google.gson.JsonParser.parseString("{\"look_fill\": 100.0, \"look_beam_strength\": \"x\"}").getAsJsonObject();
		DungeonLook.migrate(defaults);
		assertFalse(defaults.has(DungeonLook.STRENGTH_KEY));
		DungeonLook.migrate(null);
	}

	@Test
	void theOwnLookHasFourRowsTheRestAsTheDungeonPointsAlwaysHad() {
		WaypointStyle own = DungeonLook.ownStyle(1f, false, 1f, 0);
		assertEquals(WaypointStyle.Marker.BOX, own.marker());
		assertEquals(2f, own.lineWidth());
		assertFalse(own.beamOn(false), "no beam");
		assertFalse(DungeonLook.showsDistance(false, own), "no distance, as by default before");
		assertTrue(own.textShadow());
		assertEquals(WaypointLook.labelSize(12), own.labelScale(12));
		assertEquals(0.28f, own.fillOpacity(0.28f), 1e-6);
		WaypointStyle set = DungeonLook.ownStyle(1.5f, true, 0.5f, 48);
		assertEquals(0.14f, set.fillOpacity(0.28f), 1e-6);
		assertTrue(set.textBackground());
		assertFalse(set.inReach(49));
	}
}
