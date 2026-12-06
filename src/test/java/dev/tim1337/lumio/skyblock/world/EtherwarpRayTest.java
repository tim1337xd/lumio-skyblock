package dev.tim1337.lumio.skyblock.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The etherwarp ray visits every block it touches, in order and without gaps, and ends with the block of its end point. */
class EtherwarpRayTest {
	private static List<int[]> walk(double sx, double sy, double sz, double ax, double ay, double az) {
		List<int[]> seen = new ArrayList<>();
		EtherwarpRay.walk(sx, sy, sz, ax, ay, az, (x, y, z, last) -> {
			seen.add(new int[] {x, y, z, last ? 1 : 0});
			return true;
		});
		return seen;
	}

	@Test
	void aStraightRayCountsItsBlocksExactly() {
		List<int[]> seen = walk(0.5, 64.5, 0.5, 57, 0, 0);
		// from block 0 to block 57, the end point's block last
		assertEquals(58, seen.size());
		assertEquals(57, seen.getLast()[0]);
		assertEquals(1, seen.getLast()[3]);
		for (int i = 0; i < seen.size() - 1; i++) {
			assertEquals(0, seen.get(i)[3]);
		}
	}

	@Test
	void aSlantedRayLeavesNoGaps() {
		List<int[]> seen = walk(0.2, 64.7, -0.3, 23.1, -9.4, 31.7);
		for (int i = 1; i < seen.size(); i++) {
			int[] a = seen.get(i - 1);
			int[] b = seen.get(i);
			// each next block shares a face with the one before
			assertEquals(1, Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]));
		}
		int[] end = seen.getLast();
		assertEquals((int) Math.floor(0.2 + 23.1), end[0]);
		assertEquals((int) Math.floor(64.7 - 9.4), end[1]);
		assertEquals((int) Math.floor(-0.3 + 31.7), end[2]);
	}

	@Test
	void theVisitorStopsTheRay() {
		List<int[]> seen = new ArrayList<>();
		EtherwarpRay.walk(0.5, 64.5, 0.5, 0, -20, 0, (x, y, z, last) -> {
			seen.add(new int[] {x, y, z});
			return y > 60;
		});
		assertEquals(5, seen.size());
		assertEquals(60, seen.getLast()[1]);
	}

	@Test
	void theReachOfTheItems() {
		assertEquals(57, EtherwarpItem.range("ASPECT_OF_THE_VOID", 1, 0));
		assertEquals(60, EtherwarpItem.range("ASPECT_OF_THE_END", 1, 3));
		assertEquals(0, EtherwarpItem.range("ASPECT_OF_THE_VOID", 0, 3));
		assertEquals(57 + EtherwarpItem.MAX_TUNERS, EtherwarpItem.range("ETHERWARP_CONDUIT", 0, 99));
		assertEquals(0, EtherwarpItem.range("HYPERION", 1, 0));
		assertTrue(EtherwarpRay.MAX_STEPS > 3 * (57 + EtherwarpItem.MAX_TUNERS));
	}
}
