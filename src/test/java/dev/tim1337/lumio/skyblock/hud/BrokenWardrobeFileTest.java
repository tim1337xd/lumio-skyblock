package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertNull;

import dev.tim1337.lumio.skyblock.data.BrokenFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

/** A wardrobe that cannot be read is kept beside the new file. */
class BrokenWardrobeFileTest {
	@TempDir
	Path folder;

	@Test
	void theWardrobe() throws IOException {
		BrokenFile.isKept(folder, "wardrobe", file -> assertNull(WardrobeShelf.read(file)), WardrobeShelf::write, new WardrobeBook().toJson().toString());
	}
}
