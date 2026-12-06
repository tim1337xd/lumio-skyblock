package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The warp hint decided as SBO decides its warp (2026-12-05): the warp whose landing is nearest the target, when the walk is longer than the way from it
 * by more than "Warp if it saves", in three dimensions; none while the target or the landing lies within "Dig nearby first". SBO's values: 22 and 60.
 */
class WarpHintTest {
	private static final WarpHint.Point HUB = new WarpHint.Point("Hub", "hub", 0, 70, 0);
	private static final WarpHint.Point CASTLE = new WarpHint.Point("Castle", "castle", -250, 130, 45);
	private static final double SAVES = 22;
	private static final double DIG_FIRST = 60;
	private static final double OFF = 0;
	private static final double GROUND = 70;

	/** The target, as the feature picks it, then the hint for it; the player and the guesses on the ground. */
	private static WarpHint.Hint hint(List<WarpHint.Point> usable, double x, double z, List<double[]> guesses, double saves, double digFirst, int looked) {
		int target = WarpHint.target(usable, x, z, guesses, looked).guess();
		return WarpHint.choose(usable, x, GROUND, z, guesses, target, saves, digFirst);
	}

	private static double[] guess(double x, double z) {
		return new double[] {x, z, GROUND};
	}

	@Test
	void theWarpNearestTheTargetWinsWhenItSavesMore() {
		WarpHint.Hint hint = WarpHint.best(List.of(HUB, CASTLE), 0, GROUND, 0, -240, GROUND, 40, SAVES, OFF);
		assertEquals(CASTLE, hint.warp());
		// with the height: the castle's landing is 60 blocks above the ground
		assertEquals(Math.hypot(240, 40) - Math.sqrt(10 * 10 + 60 * 60 + 5 * 5), hint.saved(), 1e-9);
		assertNull(WarpHint.best(List.of(), 0, GROUND, 0, -240, GROUND, 40, SAVES, OFF));
		// standing near the hub's warp, the hub is no saving
		assertNull(WarpHint.best(List.of(HUB), 5, GROUND, 5, 100, GROUND, 0, SAVES, OFF));
	}

	@Test
	void theWalkMustBeLongerThanTheWayFromTheWarpByMoreThanTheDistanceSet() {
		WarpHint.Point near = new WarpHint.Point("Near", "near", 0, GROUND, 0);
		// 150 on foot, 50 from the warp: saves 100
		List<double[]> guesses = List.of(guess(0, -50));
		assertNull(WarpHint.choose(List.of(near), 0, GROUND, 100, guesses, 0, 100, OFF), "exactly the amount is not enough, as in SBO");
		assertEquals(near, WarpHint.choose(List.of(near), 0, GROUND, 100, guesses, 0, 99, OFF).warp());
		// Off (0): any shorter way counts, 1 block too; the same or a longer one never
		assertEquals(near, WarpHint.choose(List.of(near), 0, GROUND, 1, guesses, 0, OFF, OFF).warp());
		assertNull(WarpHint.choose(List.of(near), 0, GROUND, 0, guesses, 0, OFF, OFF));
		assertNull(WarpHint.choose(List.of(near), 0, GROUND, -1, guesses, 0, OFF, OFF));
	}

	@Test
	void theHeightOfALandingCounts() {
		// a guess on the ground right under the castle's landing, 80 blocks away: 80 across the ground, 60 down from the castle
		List<double[]> guesses = List.of(guess(-250, 45));
		assertNull(WarpHint.choose(List.of(CASTLE), -250, GROUND, 125, guesses, 0, SAVES, OFF), "saves only 20 with the height");
		assertEquals(CASTLE, WarpHint.choose(List.of(CASTLE), -250, GROUND, 125, guesses, 0, 10, OFF).warp());
	}

	@Test
	void ofSeveralGuessesTheQuickestCountsWithItsWarp() {
		// standing at x 300: the guess by the castle is 10 blocks from its warp, the other 150 blocks on foot
		List<double[]> guesses = List.of(guess(150, 0), guess(-240, 40));
		assertEquals(CASTLE, hint(List.of(HUB, CASTLE), 300, 0, guesses, SAVES, OFF, -1).warp());
		// a guess 5 blocks on foot is the target: no hint, although a warp would save for the far one
		assertNull(hint(List.of(HUB, CASTLE), 300, 0, List.of(guess(305, 0), guess(-240, 40)), SAVES, OFF, -1));
	}

	@Test
	void theGuessLookedAtGetsTheHint() {
		// a guess 80 blocks away and one by the castle: looking at the castle's, the hint is for that one, at its index
		List<double[]> guesses = List.of(guess(380, 0), guess(-240, 40));
		WarpHint.Hint hint = hint(List.of(HUB, CASTLE), 300, 0, guesses, SAVES, DIG_FIRST, 1);
		assertEquals(CASTLE, hint.warp());
		assertEquals(1, hint.guess());
		// looking at the near one: walking is the way, no hint at all (only one guess shows a hint, never another one instead)
		assertNull(hint(List.of(HUB, CASTLE), 300, 0, guesses, SAVES, DIG_FIRST, 0));
	}

	@Test
	void theNearestLandingIsTakenAndItsExtraOnlyLessensTheSaving() {
		// the awkward landing is a block nearer the guess: it is the warp (SBO picks the landing by distance alone), and saves less by its extra
		WarpHint.Point easy = new WarpHint.Point("Easy", "easy", 100, GROUND, 0, 0);
		WarpHint.Point awkward = new WarpHint.Point("Awkward", "awkward", 0, GROUND, 99, 15);
		WarpHint.Hint hint = hint(List.of(easy, awkward), -300, 0, List.of(guess(50, 50)), SAVES, OFF, -1);
		assertEquals(awkward, hint.warp());
		assertEquals(Math.hypot(350, 50) - Math.hypot(50, 49) - 15, hint.saved(), 1e-9);
		// on a tie the first of the list, the hub first as in SBO
		assertEquals(easy, WarpHint.landing(List.of(easy, new WarpHint.Point("Same", "same", 0, GROUND, 100)), 50, GROUND, 50, 0));
	}

	@Test
	void theCastleBeforeTheCryptsOnlyWithABadWarpDistance() {
		// SBO's "Bad Warp Distance" is 0 (off) by default: the crypts' landing, nearer, is the warp
		WarpHint.Point crypts = DianaWarps.CRYPTS.point();
		WarpHint.Point castle = DianaWarps.CASTLE.point();
		assertEquals(0, WarpHint.BAD_WARP_BLOCKS);
		assertEquals(crypts, WarpHint.landing(List.of(castle, crypts), -200, GROUND, -60, WarpHint.BAD_WARP_BLOCKS));
		// with 150 the castle, less than 150 blocks farther, is taken instead
		assertEquals(castle, WarpHint.landing(List.of(castle, crypts), -200, GROUND, -60, 150));
	}

	@Test
	void noGuessNoHint() {
		assertNull(hint(List.of(HUB, CASTLE), 300, 0, List.of(), SAVES, OFF, -1));
	}

	@Test
	void digNearbyFirstHoldsTheHintWhileTheTargetIsClose() {
		// the target itself 50 blocks away, a warp landing by it: within 60 no warp, within 40 it comes
		WarpHint.Point by = new WarpHint.Point("By", "by", 300, GROUND, 52);
		List<double[]> guesses = List.of(guess(300, 50));
		assertNull(WarpHint.choose(List.of(by), 300, GROUND, 0, guesses, 0, SAVES, DIG_FIRST));
		assertEquals(by, WarpHint.choose(List.of(by), 300, GROUND, 0, guesses, 0, SAVES, 40).warp());
		// only the target counts, as in SBO: another one near that the line does not lead to holds nothing back
		assertEquals(CASTLE, WarpHint.choose(List.of(HUB, CASTLE), 300, GROUND, 0, List.of(guess(340, 0), guess(-240, 40)), 1, SAVES, DIG_FIRST).warp());
	}

	@Test
	void digNearbyFirstHoldsTheHintWhileTheLandingIsClose() {
		// standing 50 blocks from the hub's landing, a guess far beyond it: the hub would save, but its landing is within 60
		WarpHint.Point far = new WarpHint.Point("Far", "far", 0, GROUND, 0);
		List<double[]> guesses = List.of(guess(-300, 0));
		assertNull(WarpHint.choose(List.of(far), 50, GROUND, 0, guesses, 0, SAVES, DIG_FIRST));
		assertEquals(far, WarpHint.choose(List.of(far), 70, GROUND, 0, guesses, 0, SAVES, DIG_FIRST).warp());
	}

	@Test
	void withDigNearbyFirstOffNothingNearMatters() {
		List<double[]> guesses = List.of(guess(-240, 40));
		assertEquals(CASTLE, hint(List.of(HUB, CASTLE), 300, 0, guesses, SAVES, OFF, -1).warp());
		// the hub's landing 5 blocks away does not hold it back either
		assertEquals(CASTLE, hint(List.of(HUB, CASTLE), 5, 0, guesses, SAVES, OFF, -1).warp());
	}

	@Test
	void sboLooksAheadFromTheLanding() {
		// at x 400: the target at x 120, whose nearest landing is the hub's; from the hub, the nearest target is one at x -115, nearer the west
		// landing by more than 22: SBO advises the west warp at once, and the hint stays on the line's target
		WarpHint.Point west = new WarpHint.Point("West", "west", -200, GROUND, 0);
		List<double[]> spots = List.of(guess(120, 0), guess(-115, 0));
		for (double digFirst : new double[] {OFF, DIG_FIRST}) {
			WarpHint.Hint hint = WarpHint.choose(List.of(HUB, west), 400, GROUND, 0, spots, 0, SAVES, digFirst);
			assertEquals(west, hint.warp());
			assertEquals(0, hint.guess());
			assertTrue(hint.next(), "the west warp is for the other target");
		}
		// a target there only 20 blocks nearer the west landing: the hub stays, the line's target's own warp
		WarpHint.Hint own = WarpHint.choose(List.of(HUB, west), 400, GROUND, 0, List.of(guess(120, 0), guess(-111, 0)), 0, SAVES, OFF);
		assertEquals(HUB, own.warp());
		assertFalse(own.next());
	}

	@Test
	void theCheapestGuessIsTheTargetAndAWarpCostsItsOwnBlocks() {
		// at x 300: a guess 100 blocks on foot, and one 18 blocks from the castle's landing (cost 18 + 20 = 38): the castle's is cheaper
		List<double[]> guesses = List.of(new double[] {400, 0}, new double[] {-240, 30});
		WarpHint.Pick pick = WarpHint.target(List.of(CASTLE), 300, 0, guesses, -1);
		assertEquals(1, pick.guess());
		assertEquals(CASTLE, pick.warp());
		assertEquals(Math.hypot(10, 15) + WarpHint.WARP_BLOCKS, pick.cost(), 1e-9);
		// a guess 25 blocks on foot beats the castle's 18 + 20
		assertEquals(0, WarpHint.target(List.of(CASTLE), 300, 0, List.of(new double[] {325, 0}, new double[] {-240, 30}), -1).guess());
		// without warps (the hint off) only walking counts: the nearer one
		WarpHint.Pick walking = WarpHint.target(List.of(), 300, 0, guesses, -1);
		assertEquals(0, walking.guess());
		assertNull(walking.warp());
	}

	@Test
	void theGuessLookedAtIsTheTargetWhateverItCosts() {
		List<double[]> guesses = List.of(new double[] {305, 0}, new double[] {-240, 40});
		WarpHint.Pick pick = WarpHint.target(List.of(HUB, CASTLE), 300, 0, guesses, 1);
		assertEquals(1, pick.guess());
		assertTrue(pick.looked());
		assertEquals(-1, WarpHint.target(List.of(HUB, CASTLE), 300, 0, List.of(), -1).guess());
	}

	@Test
	void onlyTheCurrentTargetsWarpCounts() {
		// the line leads to a guess 80 blocks off (index 0), another lies by the castle (index 1), whatever chain it is of
		List<double[]> spots = List.of(guess(380, 0), guess(-240, 40));
		List<WarpHint.Point> usable = List.of(HUB, CASTLE);
		for (double digFirst : new double[] {DIG_FIRST, 10, OFF}) {
			assertNull(WarpHint.choose(usable, 300, GROUND, 0, spots, 0, SAVES, digFirst));
			assertEquals(1, WarpHint.choose(usable, 300, GROUND, 0, spots, 1, SAVES, digFirst).guess());
		}
		assertNull(WarpHint.choose(usable, 300, GROUND, 0, spots, -1, SAVES, OFF), "no current target, no hint");
	}
}
