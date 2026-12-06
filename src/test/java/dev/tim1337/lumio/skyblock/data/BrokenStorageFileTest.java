package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Storage pages and prices that cannot be read are kept beside the new file. */
class BrokenStorageFileTest {
	@TempDir
	Path folder;

	@Test
	void theStorage() throws IOException {
		String changed = StorageStore.toJson(Map.of("e1", new StorageStore.Saved("Ender Chest", 6, 1000L, List.of("{a}"))), Map.of()).toString();
		BrokenFile.isKept(folder, "storage", file -> assertNull(StorageTracker.read(file)), StorageTracker::write, changed);
	}

	@Test
	void thePrices() throws IOException {
		BrokenFile.isKept(folder, "prices", file -> assertTrue(PriceHistory.read(file).isEmpty()), PriceHistory::write, "{}");
	}
}
