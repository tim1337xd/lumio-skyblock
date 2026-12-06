package dev.tim1337.lumio.skyblock.dungeon.waypoints;

import dev.tim1337.lumio.skyblock.data.FuzzText;

import org.junit.jupiter.api.Test;

/** Dungeon waypoint lists and files from anyone (Lumio's, Odin's, packed or plain): no text makes a reader throw. */
class DungeonWaypointsFuzzTest {
	@Test
	void anyTextIsReadOrRefusedWithoutAnError() {
		for (String text : FuzzText.cases(41L, 3000, 60)) {
			DungeonWaypointFormat.read(text, room -> "1x1");
			DungeonWaypointFormat.summarize(text, room -> null);
			DungeonWaypointFormat.fromOdin(text);
			DungeonWaypointFormat.offRooms(text);
		}
	}
}
