package dev.tim1337.lumio.skyblock.farming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.BrokenFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The learned pest heads: only texture ids, bounded, kept in a file that is read back the same and set aside when broken. */
class PestHeadsTest {
	@TempDir
	Path folder;

	@Test
	void onlyTextureIdsAreLearnedAndAtMostTheBound() {
		PestHeads heads = new PestHeads();
		assertFalse(heads.learn(""));
		assertFalse(heads.learn("../../etc"));
		assertFalse(heads.learn("a".repeat(129)));
		assertTrue(heads.learn("4ceb0ed8"));
		assertFalse(heads.learn("4ceb0ed8"), "known already: nothing to save");
		for (int i = 0; i < 200; i++) {
			heads.learn("h" + i);
		}
		assertEquals(PestHeads.MOST_HEADS, heads.size());
		heads.forget();
		assertEquals(0, heads.size());
		assertFalse(heads.known(""));
	}

	@Test
	void theFileIsReadBackAndOnlyItsValidHeads() throws IOException {
		Set<String> saved = new LinkedHashSet<>(List.of("4ceb0ed8", "2739d7f4"));
		Path file = folder.resolve("skyblock-pest-heads.json");
		PestHeads.write(file, PestHeads.text(saved));
		assertEquals(saved, PestHeads.read(file));
		assertEquals(Set.of("ab12"), PestHeads.parse("{\"heads\":[\"ab12\",\"no way\",3,{\"x\":1},\"\"]}"));
		assertEquals(Set.of(), PestHeads.parse("{}"));
	}

	@Test
	void aBrokenFileIsKept() throws IOException {
		BrokenFile.isKept(folder, "skyblock-pest-heads", file -> assertEquals(0, PestHeads.read(file).size()), PestHeads::write, "{\"heads\":[\"ab12\"]}");
	}
}
