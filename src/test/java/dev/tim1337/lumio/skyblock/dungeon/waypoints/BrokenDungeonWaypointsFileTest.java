package dev.tim1337.lumio.skyblock.dungeon.waypoints;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.BrokenFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

/** Dungeon waypoints that cannot be read are kept beside the new file, and quick edits are written in their order. */
class BrokenDungeonWaypointsFileTest {
	@TempDir
	Path folder;

	@Test
	void theDungeonWaypoints() throws IOException {
		BrokenFile.isKept(folder, "dungeon_waypoints", file -> assertNull(DungeonWaypointsFeature.read(file)), DungeonWaypointsFeature::write,
			DungeonWaypointFormat.write(Map.of("Admin", List.of())));
	}

	@Test
	void aFileTooLargeToReadIsKeptToo() throws IOException {
		Path file = folder.resolve("dungeon_waypoints.json");
		String large = " ".repeat(DungeonWaypointFormat.MOST_TEXT_BYTES) + "{}";
		Files.writeString(file, large);
		assertNull(DungeonWaypointsFeature.read(file));
		DungeonWaypointsFeature.write(file, "{}");
		assertEquals(large.length(), Files.size(folder.resolve("dungeon_waypoints.unreadable.bak")));
	}

	@Test
	void theLastOfManyQuickEditsStays() throws Exception {
		Path file = folder.resolve("dungeon_waypoints.json");
		for (int round = 0; round < 10; round++) {
			for (int edit = 0; edit < 50; edit++) {
				DungeonWaypointsFeature.saveLater(file, round + "." + edit);
			}
			String last = round + ".49";
			long until = System.currentTimeMillis() + 5_000L;
			while (!(Files.exists(file) && Files.readString(file).equals(last)) && System.currentTimeMillis() < until) {
				Thread.sleep(5L);
			}
			Thread.sleep(20L);
			assertTrue(Files.readString(file).equals(last), "an older text was written last: " + Files.readString(file));
		}
	}
}
