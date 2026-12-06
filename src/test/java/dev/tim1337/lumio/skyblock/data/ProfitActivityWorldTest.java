package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A tracker's panels hide on a world change until its activity happens in the new world; what was done before only keeps counting gains. */
class ProfitActivityWorldTest {
	private static final long CAST = 1_000_000L;
	private static final long WARP = CAST + 5_000L;

	@AfterEach
	void idle() {
		ProfitActivity.worldChanged(0L);
		ProfitActivity.set(ProfitActivity.FISHING, false, 0L, 0L);
	}

	@Test
	void aCastBeforeTheWarpShowsNoPanelAfterIt() {
		ProfitActivity.set(ProfitActivity.FISHING, true, CAST, CAST);
		assertTrue(ProfitActivity.FISHING.workOutEngaged(CAST));
		ProfitActivity.worldChanged(WARP);
		// the cast is less than half a minute old, so gains still count as fished
		ProfitActivity.set(ProfitActivity.FISHING, true, WARP + 1_000L, CAST);
		assertTrue(ProfitActivity.FISHING.now());
		assertFalse(ProfitActivity.FISHING.workOutEngaged(WARP + 1_000L));
		ProfitActivity.set(ProfitActivity.FISHING, false, WARP + 30_000L, CAST);
		assertFalse(ProfitActivity.FISHING.workOutEngaged(WARP + 30_000L));
	}

	@Test
	void aCastInTheNewWorldBringsItBack() {
		ProfitActivity.set(ProfitActivity.FISHING, true, CAST, CAST);
		ProfitActivity.worldChanged(WARP);
		ProfitActivity.set(ProfitActivity.FISHING, true, WARP + 2_000L, WARP + 2_000L);
		assertTrue(ProfitActivity.FISHING.workOutEngaged(WARP + 2_000L));
		ProfitActivity.set(ProfitActivity.FISHING, false, WARP + 40_000L, WARP + 2_000L);
		assertTrue(ProfitActivity.FISHING.workOutEngaged(WARP + 40_000L));
	}
}
