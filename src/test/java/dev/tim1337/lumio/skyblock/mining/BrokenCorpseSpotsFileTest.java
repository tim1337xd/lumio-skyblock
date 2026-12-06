package dev.tim1337.lumio.skyblock.mining;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.BrokenFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

/** Corpse spots that cannot be read are kept beside the new file. */
class BrokenCorpseSpotsFileTest {
	@TempDir
	Path folder;

	@Test
	void theCorpseSpots() throws IOException {
		CorpseSpotStore changed = new CorpseSpotStore();
		changed.seen("TOPA_1", -160, 4, -157, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		BrokenFile.isKept(folder, "corpse_spots", file -> assertTrue(CorpseSpotsFeature.read(file).codes().isEmpty()), CorpseSpotsFeature::write,
			changed.toJson().toString());
	}
}
