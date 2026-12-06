package dev.tim1337.lumio.skyblock.dungeon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The map panel works its rooms out again whenever a kind, a checkmark, a tile's room or a room's main tile changed, and only then. */
class MapSnapshotTest {
	@Test
	void seesEveryChangeOfTheRooms() {
		DungeonMapData map = new DungeonMapData();
		MapSnapshot snapshot = new MapSnapshot();
		assertTrue(snapshot.changed(map));
		assertFalse(snapshot.changed(map));
		map.kinds[3] = DungeonMapData.Kind.PUZZLE;
		assertTrue(snapshot.changed(map));
		assertFalse(snapshot.changed(map));
		map.checks[3] = DungeonMapData.Check.GREEN;
		assertTrue(snapshot.changed(map));
		map.roomOf[3] = 3;
		assertTrue(snapshot.changed(map));
		map.mainTile[3] = 9;
		assertTrue(snapshot.changed(map));
		assertFalse(snapshot.changed(map));
		// another map with the same rooms needs nothing worked out again
		DungeonMapData same = new DungeonMapData();
		same.kinds[3] = DungeonMapData.Kind.PUZZLE;
		same.checks[3] = DungeonMapData.Check.GREEN;
		same.roomOf[3] = 3;
		same.mainTile[3] = 9;
		System.arraycopy(map.checks, 0, same.checks, 0, same.checks.length);
		System.arraycopy(map.mainTile, 0, same.mainTile, 0, same.mainTile.length);
		assertFalse(snapshot.changed(same));
		map.reset();
		assertTrue(snapshot.changed(map));
	}
}
