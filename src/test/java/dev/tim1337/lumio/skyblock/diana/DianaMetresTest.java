package dev.tim1337.lumio.skyblock.diana;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The metres on the Diana labels (2026-12-01, SBO's rule): named only farther than 50 blocks, for every kind and the rare mobs the party shares;
 * once hidden they come back only from 53, so a label at the edge never flickers.
 */
class DianaMetresTest {
	@Test
	void hiddenWithinFiftyShownAgainFromFiftyThree() {
		// the edge going in: shown down to just above 50, hidden at 50
		assertTrue(DianaMarkerPlan.metres(true, 50.01));
		assertFalse(DianaMarkerPlan.metres(true, 50.0));
		// the edge going out: still hidden just under 53, back at 53
		assertFalse(DianaMarkerPlan.metres(false, 52.99));
		assertTrue(DianaMarkerPlan.metres(false, 53.0));
		// a new label far away shows them at once, a new one near never does
		assertTrue(DianaMarkerPlan.metres(true, 109));
		assertFalse(DianaMarkerPlan.metres(true, 12));
	}

	@Test
	void standingAtTheEdgeNeverFlickers() {
		double[] walk = {60, 51, 50.2, 49.8, 50.4, 49.6, 51, 52, 52.5, 51.5, 52.9, 53.1, 52, 51, 50.5};
		boolean shown = true;
		int changes = 0;
		for (double blocks : walk) {
			boolean now = DianaMarkerPlan.metres(shown, blocks);
			changes += now != shown ? 1 : 0;
			shown = now;
		}
		assertEquals(2, changes, "hidden once on the way in, back once past 53");
		assertTrue(shown);
	}

	@Test
	void everyKindOfMarkerFollowsIt() {
		// a burrow 30 blocks away and a guess 109 blocks away, from the player's feet to the middle of the block's top
		double[] player = {0.5, 71, 0.5};
		assertEquals(30.0, DianaMarkerPlan.blocks(new int[] {30, 70, 0}, player), 1e-9);
		assertFalse(DianaMarkerPlan.metres(true, DianaMarkerPlan.blocks(new int[] {30, 70, 0}, player)));
		assertTrue(DianaMarkerPlan.metres(true, DianaMarkerPlan.blocks(new int[] {109, 70, 0}, player)));
	}

	@Test
	void aSharedRareMobDropsItsMetresNearAndGetsThemBack() {
		// what each showing tells Lumio: whether the label names its metres
		List<Boolean> metres = new ArrayList<>();
		SharedRareMobs mobs = new SharedRareMobs("k:", new SharedRareMobs.Shower() {
			@Override
			public void show(String key, SharedRareMobs.Marker marker) {
				metres.add(marker.metres);
			}

			@Override
			public void remove(String key) {
			}
		});
		mobs.metres(0.5, 70, 0.5);
		mobs.add(new PartyShare.Shared("Friend", DianaMob.SPHINX, 20, 70, 0), 0L);
		assertEquals(List.of(false), metres, "shared near: no metres from the start, never for a moment");
		mobs.metres(-60, 70, 0.5);
		assertEquals(true, metres.getLast(), "far: the metres");
		int shown = metres.size();
		mobs.metres(-29.6, 70, 0.5);
		assertEquals(shown, metres.size(), "at 50.1 blocks it keeps them");
		mobs.metres(-29.4, 70, 0.5);
		assertEquals(false, metres.getLast(), "within 50: gone again");
	}
}
