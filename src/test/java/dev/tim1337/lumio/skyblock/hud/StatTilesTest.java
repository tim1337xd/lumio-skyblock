package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Stat tiles share their row evenly in Lumio's font and by their texts in the Minecraft font. */
class StatTilesTest {
	private static StatTiles row(float... needs) {
		StatTiles tiles = new StatTiles();
		tiles.begin(needs.length);
		for (float need : needs) {
			tiles.add(need);
		}
		return tiles;
	}

	@Test
	void evenlyInLumiosFont() {
		StatTiles tiles = row(30, 70, 50);
		for (int i = 0; i < 3; i++) {
			assertEquals((184f - 8f) / 3f, tiles.width(i, 184, false), 1e-4);
		}
	}

	@Test
	void byTheirTextsInTheMinecraftFont() {
		StatTiles tiles = row(30, 70, 50);
		assertEquals(158, tiles.need());
		assertEquals(30, tiles.width(0, 158, true), 1e-4);
		assertEquals(70, tiles.width(1, 158, true), 1e-4);
		// what is left over goes to each alike
		assertEquals(40, tiles.width(0, 188, true), 1e-4);
		assertEquals(60, tiles.width(2, 188, true), 1e-4);
		// not grown yet: evenly
		assertEquals(40, tiles.width(1, 128, true), 1e-4);
	}
}
