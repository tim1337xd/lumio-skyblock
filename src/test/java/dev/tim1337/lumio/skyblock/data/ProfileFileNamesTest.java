package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.hud.WardrobeBook;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Random;

/**
 * A profile id becomes part of file names (storage, wardrobe, profits): a UUID stays as it is, so the files written before are found again, and
 * nothing else can make a name that leaves the config folder or is no file name.
 */
class ProfileFileNamesTest {
	private static final String UUID = "00000000-0000-4000-8000-000000000001";

	@Test
	void aProfilesUuidStaysAsItIs() {
		assertEquals("storage-" + UUID + ".json", StorageStore.fileName(UUID));
		assertEquals("wardrobe-" + UUID + ".json", WardrobeBook.fileName(UUID));
		assertEquals(StorageStore.NO_PROFILE_FILE, StorageStore.fileName(null));
	}

	@Test
	void noIdLeavesTheFolder() {
		Path folder = Path.of("lumio").toAbsolutePath();
		Random random = new Random(9);
		String alphabet = "aZ09./\\:*?\"<>| -_\u0000‮con";
		for (int i = 0; i < 5000; i++) {
			StringBuilder id = new StringBuilder();
			for (int c = random.nextInt(100); c > 0; c--) {
				id.append(alphabet.charAt(random.nextInt(alphabet.length())));
			}
			for (String name : new String[]{StorageStore.fileName(id.toString()), WardrobeBook.fileName(id.toString()), ProfitStore.fileName(id.toString()) + ".json"}) {
				assertTrue(name.matches("[a-z0-9_.-]{1,90}"), id + " -> " + name);
				assertTrue(folder.resolve(name).normalize().getParent().equals(folder), name);
			}
		}
	}
}
