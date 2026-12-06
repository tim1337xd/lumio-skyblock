package dev.tim1337.lumio.skyblock.fishing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the debug tools learn about a radar use: why no waypoint came, and the line they get. */
class RadarUseTest {
	private static RadarUse use() {
		return new RadarUse(1000L, 0, 65, 0, 1, 0, 0);
	}

	@Test
	void sayWhyNoWaypointCame() {
		assertEquals("no flame came", use().whyNone());
		RadarUse far = use();
		far.leftOut("far from the start");
		assertEquals("no flame was taken", far.whyNone());
		RadarUse few = use();
		few.taken();
		few.taken();
		few.leftOut("too far from the last");
		assertEquals("only 2 flames taken", few.whyNone());
		RadarUse shown = use();
		shown.shown(4, 64, -2);
		assertEquals("", shown.whyNone());
	}

	@Test
	void theLineHoldsWhatHappened() {
		RadarUse use = use();
		for (int i = 0; i < 5; i++) {
			use.taken();
		}
		use.leftOut("too far from the last");
		use.other("minecraft:dust");
		use.estimate(new RadarTrail.Estimate(4.2, 64.5, -2.1, 0.1, 5));
		use.shown(4, 64, -3);
		String line = use.json("trail ended", 2500L);
		assertTrue(line.contains("\"ms\":1500"), line);
		assertTrue(line.contains("\"taken\":5"), line);
		assertTrue(line.contains("\"left_out\":{\"too far from the last\":1}"), line);
		assertTrue(line.contains("\"other_particles\":{\"minecraft:dust\":1}"), line);
		assertTrue(line.contains("\"block\":[4,64,-3]"), line);
		assertTrue(line.contains("\"why_none\":\"\""), line);
	}

	@Test
	void judgeAGuessAgainstTheHotspotItLedTo() {
		RadarTrail.Estimate guess = new RadarTrail.Estimate(10.5, 64, 20.5, 0.4, 7);
		String line = RadarUse.judged(guess, 10.5, 22.0, 3.0, "bobber", 30_000L);
		assertTrue(line.contains("\"source\":\"radar\""), line);
		assertTrue(line.contains("\"error\":1.500"), line);
		assertTrue(line.contains("\"within_1\":false"), line);
		assertTrue(line.contains("\"truth_from\":\"bobber\""), line);
		assertTrue(RadarUse.judged(guess, 11.0, 20.5, 3.0, "standing", 1L).contains("\"within_1\":true"));
		assertTrue(RadarUse.unjudged(guess, "new use").contains("\"truth\":null,\"why\":\"new use\""));
	}
}
