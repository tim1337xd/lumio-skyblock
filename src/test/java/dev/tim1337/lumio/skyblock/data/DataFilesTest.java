package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

/** A data file that cannot be read is never lost to the next save. */
class DataFilesTest {
	@TempDir
	Path folder;
	private Path file;

	@BeforeEach
	void file() {
		file = folder.resolve("data.json");
	}

	private JsonObject read() {
		return DataFiles.read(file, text -> JsonParser.parseString(text).getAsJsonObject());
	}

	private List<String> names() throws IOException {
		try (var files = Files.list(folder)) {
			return files.map(path -> path.getFileName().toString()).sorted().toList();
		}
	}

	@Test
	void aGoodFileAndNoFileLeaveNoCopy() throws IOException {
		assertNull(read());
		assertTrue(DataFiles.write(file, "{\"a\":1}"));
		assertEquals(1, read().get("a").getAsInt());
		assertEquals(List.of("data.json"), names());
	}

	@Test
	void emptyCutOffAndOtherContentIsKept() throws IOException {
		for (String broken : List.of("", "{\"a\": [1, 2", "[]", "\0\0\0\0")) {
			Files.writeString(file, broken);
			assertNull(read());
			assertEquals(broken, Files.readString(folder.resolve("data.unreadable.bak")));
			assertTrue(DataFiles.write(file, "{}"));
			Files.delete(folder.resolve("data.unreadable.bak"));
		}
	}

	@Test
	void aFileLargerThanAllowedIsKept() throws IOException {
		Files.writeString(file, "{\"a\": 12345}");
		assertNull(DataFiles.read(file, 5, text -> text));
		assertEquals("{\"a\": 12345}", Files.readString(folder.resolve("data.unreadable.bak")));
		assertTrue(DataFiles.write(file, "{}"));
	}

	@Test
	void theLogNeverGetsTheWholeFile() {
		assertEquals("broken", DataFiles.shortened("broken\nSee the manual"));
		assertTrue(DataFiles.shortened("\0".repeat(1_000_000)).length() < 200);
	}

	@Test
	void bytesThatAreNoTextAreBrokenNotLocked() throws IOException {
		byte[] bytes = {'{', (byte) 0xFF, (byte) 0xFE, '}'};
		Files.write(file, bytes);
		assertNull(read());
		assertTrue(DataFiles.write(file, "{}"), "broken, so it is written again");
		assertEquals(-1, Files.mismatch(folder.resolve("data.unreadable.bak"), Files.write(folder.resolve("expected"), bytes)));
	}

	@Test
	void aSecondBrokenFileLeavesTheFirstCopy() throws IOException {
		Files.writeString(file, "{first");
		read();
		// read again at the next start, with nothing saved between: no second copy of the same
		read();
		Files.writeString(file, "{second");
		read();
		assertEquals(List.of("data.json", "data.unreadable-2.bak", "data.unreadable.bak"), names());
		assertEquals("{first", Files.readString(folder.resolve("data.unreadable.bak")));
		assertEquals("{second", Files.readString(folder.resolve("data.unreadable-2.bak")));
	}

	@Test
	void aFileThatCannotBeOpenedIsLeftAloneUntilItCan() throws IOException {
		assumeTrue(Files.getFileStore(folder).supportsFileAttributeView("posix"));
		Files.writeString(file, "{\"a\":1}");
		Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
		assumeTrue(!Files.isReadable(file), "the superuser reads everything");
		assertNull(read());
		assertFalse(DataFiles.write(file, "{}"));
		assertEquals(List.of("data.json"), names(), "it may be whole: no copy, nothing written");
		Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
		assertFalse(DataFiles.write(file, "{}"), "what it holds was not taken in yet");
		assertEquals(1, read().get("a").getAsInt());
		assertTrue(DataFiles.write(file, "{\"a\":2}"));
		assertEquals(2, read().get("a").getAsInt());
	}

	@Test
	void aBrokenFileThatCannotBeCopiedIsNotWrittenOver() throws IOException {
		assumeTrue(Files.getFileStore(folder).supportsFileAttributeView("posix"));
		Files.writeString(file, "{broken");
		Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("r-x------"));
		try {
			assumeTrue(!Files.isWritable(folder), "the superuser writes everywhere");
			assertNull(read());
		} finally {
			Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
		}
		assertFalse(DataFiles.write(file, "{}"));
		assertEquals("{broken", Files.readString(file));
	}
}
