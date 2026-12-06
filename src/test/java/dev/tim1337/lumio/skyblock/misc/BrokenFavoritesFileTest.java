package dev.tim1337.lumio.skyblock.misc;

import static org.junit.jupiter.api.Assertions.assertNull;

import dev.tim1337.lumio.skyblock.data.BrokenFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

/** Favorites that cannot be read are kept beside the new file. */
class BrokenFavoritesFileTest {
	@TempDir
	Path folder;

	@Test
	void theFavoriteItems() throws IOException {
		ProtectedItems changed = new ProtectedItems();
		changed.add(null, "11111111-2222-3333-4444-555555555555");
		BrokenFile.isKept(folder, "item_protection", file -> assertNull(ItemProtectionFeature.read(file)), ItemProtectionFeature::write,
			changed.toJson().toString());
	}
}
