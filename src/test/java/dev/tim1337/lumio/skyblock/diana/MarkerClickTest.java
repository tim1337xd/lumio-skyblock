package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Taking a shared rare mob's marker away with a click (2026-12-04): on its block, or on the marker itself where it floats; and back only with a new line. */
class MarkerClickTest {
	private static final double REACH = 4.5;
	/** The player's eyes: at x 0.5, z 0.5, 1.62 over the ground at 70. He looks along x. */
	private static final double[] EYE = {0.5, 71.62, 0.5};
	private static final double[] AHEAD = {1, 0, 0};

	private final Map<String, String> shown = new TreeMap<>();
	private final SharedRareMobs mobs = new SharedRareMobs("", new SharedRareMobs.Shower() {
		@Override
		public void show(String key, SharedRareMobs.Marker marker) {
			shown.put(key, marker.x + " " + marker.y + " " + marker.z);
		}

		@Override
		public void remove(String key) {
			shown.remove(key);
		}
	});

	private static final class World implements MarkerClick.View {
		private final String crosshair;
		private final Set<String> solid;

		private World(String crosshair, String... solid) {
			this.crosshair = crosshair;
			this.solid = Set.of(solid);
		}

		@Override
		public boolean onBlock(int x, int y, int z) {
			return (x + " " + y + " " + z).equals(crosshair);
		}

		@Override
		public boolean empty(int x, int y, int z) {
			return !solid.contains(x + " " + y + " " + z);
		}
	}

	private void share(String sender, DianaMob mob, int x, int y, int z, long now) {
		mobs.add(new PartyShare.Shared(sender, mob, x, y, z), now);
	}

	private SharedRareMobs.Marker click(World world, double[] look, double free) {
		SharedRareMobs.Marker clicked = MarkerClick.of(mobs.all(), world, EYE, look, free);
		if (clicked != null) {
			mobs.dismiss(clicked);
		}
		return clicked;
	}

	@Test
	void aClickOnItsBlockTakesOnlyThatMarker() {
		// posted where the mobs stand: the markers are on the blocks under them
		share("Ann", DianaMob.SPHINX, 2, 71, 0, 0);
		share("Ben", DianaMob.MANTICORE, 3, 71, 0, 1);
		World beside = new World("2 70 1", "2 70 0", "3 70 0", "2 70 1");
		assertNull(click(beside, AHEAD, REACH), "the block beside it");
		assertNull(click(new World("2 71 0", "2 70 0", "3 70 0", "2 71 0"), AHEAD, REACH), "a block on it");
		assertNull(click(new World("", "2 70 0", "3 70 0"), AHEAD, REACH), "a click in the air, or on a mob over it");
		assertSame(DianaMob.SPHINX, click(new World("2 70 0", "2 70 0", "3 70 0"), AHEAD, REACH).mob);
		assertEquals(Set.of("ben_manticore"), shown.keySet());
		assertSame(DianaMob.MANTICORE, mobs.newest().mob, "the line and the warp hint lead to the other");
		assertEquals(2, mobs.all().size(), "the loot share panel keeps the mob");
	}

	@Test
	void aClickOnAFloatingMarkerTakesItWithinReachOnly() {
		// its block is at eye height, 2.5 to 3.5 blocks ahead
		share("Ann", DianaMob.SPHINX, 3, 72, 0, 0);
		World air = new World("");
		assertNull(click(air, new double[] {-1, 0, 0}, REACH), "looking away");
		double up = Math.sin(Math.toRadians(20));
		assertNull(click(air, new double[] {Math.cos(Math.toRadians(20)), up, 0}, REACH), "past it, over its top");
		assertNull(click(air, AHEAD, 2.4), "a block before it, or too far");
		assertNull(click(new World("", "3 71 0"), AHEAD, REACH), "there is a block: only a click on that counts");
		assertSame(DianaMob.SPHINX, click(air, AHEAD, REACH).mob, "the mob in it does not matter");
		assertTrue(shown.isEmpty());
		assertNull(mobs.newest());
	}

	@Test
	void oneClickTakesOneMarker() {
		share("Ann", DianaMob.SPHINX, 3, 72, 0, 0);
		share("Ben", DianaMob.SPHINX, 3, 72, 0, 1);
		share("Cleo", DianaMob.KING_MINOS, 2, 72, 0, 2);
		World air = new World("");
		assertEquals("Cleo", click(air, AHEAD, REACH).sender, "the nearer one first");
		assertEquals("Ben", click(air, AHEAD, REACH).sender, "two at one place: the newer");
		assertEquals("Ann", click(air, AHEAD, REACH).sender);
		assertNull(click(air, AHEAD, REACH));
	}

	@Test
	void itIsBackOnlyWhenTheMobIsSharedAgain() {
		share("Ann", DianaMob.SPHINX, 2, 71, 0, 0);
		SharedRareMobs.Marker marker = click(new World("2 70 0", "2 70 0"), AHEAD, REACH);
		// seen at its spot, its place in the world known, the settings gone through: still away
		mobs.spotLooked(marker, true, 1_000);
		mobs.hideUnless(mob -> true);
		mobs.metres(0, 70, 0);
		assertTrue(shown.isEmpty());
		assertFalse(marker.shown);
		// a new message, also with the same place
		share("Ann", DianaMob.SPHINX, 2, 71, 0, 5_000);
		assertEquals(Map.of("ann_sphinx", "2 71 0"), shown);
		// and after a server change nothing of it is left to come back
		mobs.dismiss(mobs.newest());
		mobs.clear();
		assertTrue(shown.isEmpty() && mobs.isEmpty());
	}

	@Test
	void theViewFromInsideItIsNone() {
		share("Ann", DianaMob.SPHINX, 0, 72, 0, 0);
		assertNull(click(new World(""), AHEAD, REACH), "he stands in it and looks at something else");
	}
}
