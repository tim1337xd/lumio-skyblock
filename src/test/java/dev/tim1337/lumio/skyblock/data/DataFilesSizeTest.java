package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** A data file larger than it may be is never read and never copied: it is moved aside whole, under the name the main mod gives it, and a new one is written. */
class DataFilesSizeTest {
	@TempDir
	Path folder;

	@Test
	void anOversizedFileIsMovedAsideUnread() throws IOException {
		Path file = folder.resolve("storage.json");
		Files.writeString(file, "x".repeat(100));
		Files.writeString(folder.resolve("storage.unreadable.bak"), "an older one");
		assertNull(DataFiles.read(file, 10, text -> {
			throw new AssertionError("a file this large must not be read");
		}));
		assertFalse(Files.exists(file));
		assertEquals("an older one", Files.readString(folder.resolve("storage.unreadable.bak")), "an earlier copy stays");
		assertEquals(100, Files.size(folder.resolve("storage.unreadable-2.bak")), "kept whole");
		assertTrue(DataFiles.write(file, "{}"));
	}
}
