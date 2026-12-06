package dev.tim1337.lumio.skyblock.diana;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The current target of the line and the warp hint: the nearest shown one of any kind in every tick. */
class DianaNextTargetTest {
	private static int[] at(int x, int y, int z) {
		return new int[] {x, y, z};
	}

	private static int idAt(DianaTargets targets, int x) {
		for (DianaTargets.Target target : targets.all()) {
			if (target.block[0] == x) {
				return target.id;
			}
		}
		return -2;
	}

	@Test
	void theNearestOfEveryKindFromWhereThePlayerStands() {
		DianaTargets targets = new DianaTargets();
		targets.guess("spade", 1, at(40, 70, 0), null, null, 0, true);
		targets.seen(at(60, 70, 0), DianaBurrow.TREASURE, 0);
		DianaNextTarget next = new DianaNextTarget();
		assertEquals(idAt(targets, 40), next.update(targets, target -> true, -1, new double[] {0, 71, 0}, 0), "a guess nearer than a burrow wins");
		next = new DianaNextTarget();
		assertEquals(idAt(targets, 60), next.update(targets, target -> true, -1, new double[] {100, 71, 0}, 0), "no kind before another");
		assertEquals(2, next.candidates().size());
	}

	@Test
	void theHeightCounts() {
		DianaTargets targets = new DianaTargets();
		targets.seen(at(20, 30, 0), DianaBurrow.START, 0);
		targets.seen(at(-25, 70, 0), DianaBurrow.MOB, 0);
		assertEquals(idAt(targets, -25), new DianaNextTarget().update(targets, target -> true, -1, new double[] {0, 71, 0}, 0),
			"20 blocks away but 40 below is farther than 25 away on the same level");
	}

	@Test
	void onlyATargetWhoseMarkerShows() {
		DianaTargets targets = new DianaTargets();
		targets.seen(at(10, 70, 0), DianaBurrow.START, 0);
		targets.guess("arrow", 1, at(200, 70, 0), null, null, 0, true);
		DianaNextTarget next = new DianaNextTarget();
		assertEquals(idAt(targets, 200), next.update(targets, DianaTargets.Target::guess, -1, new double[] {0, 71, 0}, 0),
			"a burrow without its marker (Burrows near you off) is no target");
		assertEquals(-1, new DianaNextTarget().update(new DianaTargets(), target -> true, -1, new double[3], 0));
	}

	/** One tick with every target shown and none leading. @return the target */
	private static int tick(DianaNextTarget next, DianaTargets targets, double x, long now) {
		return next.update(targets, target -> true, -1, new double[] {x, 71, 0.5}, now);
	}

	@Test
	void ofTwoAboutAsNearTheNearerOneInEveryTick() {
		DianaTargets targets = new DianaTargets();
		targets.guess("spade", 1, at(20, 70, 0), null, null, 0, true);
		targets.guess("arrow", 2, at(-20, 70, 0), null, null, 0, true);
		DianaNextTarget next = new DianaNextTarget();
		assertEquals(idAt(targets, 20), tick(next, targets, 1, 0));
		assertEquals(idAt(targets, -20), tick(next, targets, -1, 50));
		assertEquals(1, next.spots(new java.util.ArrayList<>()), "the hint reads the same one");
		assertEquals(idAt(targets, 20), tick(next, targets, 1, 100));
	}

	@Test
	void aChangeOfTheTargetsChoosesAtOnce() {
		DianaTargets targets = new DianaTargets();
		targets.seen(at(30, 70, 0), DianaBurrow.START, 0);
		DianaNextTarget next = new DianaNextTarget();
		next.update(targets, target -> true, -1, new double[] {0, 71, 0}, 0);
		targets.seen(at(5, 70, 0), DianaBurrow.MOB, 1_100);
		assertEquals(idAt(targets, 5), next.update(targets, target -> true, -1, new double[] {0, 71, 0}, 1_150), "a new burrow nearer");
		targets.clicked(at(5, 70, 0), 1_200);
		targets.line(DianaChat.Kind.BURROW, new double[] {5.5, 71, 0.5}, 1_300);
		assertEquals(idAt(targets, 30), next.update(targets, target -> true, -1, new double[] {0, 71, 0}, 1_350), "the target dug: the next at once");
		java.util.List<double[]> spots = new java.util.ArrayList<>();
		assertEquals(0, next.spots(spots));
		assertEquals(30.5, spots.getFirst()[0]);
	}

	@Test
	void aTargetGoneOrWithItsMobOutIsFollowedAtOnce() {
		double[] feet = {0.5, 71, 0.5};
		// a chain guess dug before its particles came: its mob is out, the burrow in its place leads at once
		DianaTargets targets = new DianaTargets();
		targets.guess("arrow", 1, at(1, 70, 0), null, null, 0, true);
		DianaNextTarget next = new DianaNextTarget();
		int guess = next.update(targets, target -> true, -1, feet, 0);
		targets.clicked(at(1, 70, 0), 50);
		targets.line(DianaChat.Kind.MOB, feet, 100);
		int mob = next.update(targets, target -> true, -1, feet, 100);
		assertEquals(idAt(targets, 1), mob);
		assertEquals(false, mob == guess);
		// the mob is out: a nearer burrow leads at once, though this one is new
		targets.seen(at(0, 70, 0), DianaBurrow.START, 150);
		assertEquals(idAt(targets, 0), next.update(targets, target -> true, -1, feet, 150));
		// and one that goes (a smoke puff) is followed at once
		targets.gone(at(0, 70, 0), 200);
		assertEquals(mob, next.update(targets, target -> true, -1, feet, 200));
	}

	@Test
	void theChainsGuessLeadsBeforeNearerBurrowsWhenAsked() {
		DianaTargets targets = new DianaTargets();
		targets.seen(at(10, 70, 0), DianaBurrow.MOB, 0);
		DianaNextTarget next = new DianaNextTarget();
		double[] feet = {0, 71, 0};
		assertEquals(idAt(targets, 10), next.update(targets, target -> true, targets.chainGuess(), feet, 0), "no guess yet: the burrow");
		targets.guess("arrow", 1, at(200, 70, 0), null, null, 2_000, true);
		for (long now = 2_000; now < 8_000; now += 50) {
			targets.seen(at(5, 70, 0), DianaBurrow.START, now);
			assertEquals(idAt(targets, 200), next.update(targets, target -> true, targets.chainGuess(), feet, now), "never a nearby burrow, at " + now);
		}
		// the guess found empty: the nearest again at once
		targets.drop("arrow", 1);
		assertEquals(idAt(targets, 5), next.update(targets, target -> true, targets.chainGuess(), feet, 8_000));
	}

	@Test
	void theChainsGuessIsTheNewestAndNeverAnOldOne() {
		DianaTargets targets = new DianaTargets();
		assertEquals(-1, targets.chainGuess());
		targets.guess("spade", 1, at(100, 70, 0), null, null, 0, true);
		assertEquals(idAt(targets, 100), targets.chainGuess());
		targets.guess("arrow", 1, at(200, 70, 0), null, null, 100, true);
		assertEquals(idAt(targets, 200), targets.chainGuess(), "the arrow came later");
		// an older use refined leaves it
		targets.guess("spade", 1, at(102, 70, 0), null, null, 200, true);
		assertEquals(idAt(targets, 200), targets.chainGuess());
		// its burrow showed: no guess any more, and the old one does not take its place
		targets.seen(at(200, 70, 0), DianaBurrow.MOB, 300);
		assertEquals(-1, targets.chainGuess());
		targets.guess("spade", 2, at(-50, 70, 0), null, null, 400, true);
		assertEquals(idAt(targets, -50), targets.chainGuess());
		// a newer use that leads to a burrow already seen: the chain is there now
		targets.guess("arrow", 2, at(200, 70, 0), null, null, 500, true);
		assertEquals(-1, targets.chainGuess());
	}

	/** A burrow dug at 1,000 with the line on it, an older guess 60 blocks off still open: the next ticks are at 1,010, 1,060 and so on. */
	private static DianaTargets dug(DianaNextTarget next, double[] feet, int step, int max) {
		DianaTargets targets = new DianaTargets();
		targets.guess("spade", 1, at(60, 70, 0), null, null, 0, true);
		targets.seen(at(1, 70, 0), DianaBurrow.MOB, 0);
		assertEquals(idAt(targets, 1), next.update(targets, target -> true, -1, feet, 960));
		targets.clicked(at(1, 70, 0), 900);
		targets.line(DianaChat.Kind.BURROW, feet, 1_000);
		targets.chainDug(step, max, 1_000);
		return targets;
	}

	@Test
	void afterADigTheLineWaitsForTheArrow() {
		double[] feet = {0.5, 71, 0.5};
		DianaNextTarget next = new DianaNextTarget();
		DianaTargets targets = dug(next, feet, 3, 10);
		assertEquals(-1, next.update(targets, target -> true, -1, feet, 1_010), "a tick before the arrow: no other target");
		targets.guess("arrow", 1, at(30, 70, 0), null, null, 1_025, true);
		assertEquals(idAt(targets, 30), next.update(targets, target -> true, -1, feet, 1_060), "the next tick: the arrow's guess");
	}

	@Test
	void aNearerTargetTakesTheLineAtTheNextTick() {
		double[] feet = {0.5, 71, 0.5};
		DianaTargets targets = new DianaTargets();
		DianaNextTarget next = new DianaNextTarget();
		targets.guess("arrow", 1, at(60, 70, 0), null, null, 0, true);
		assertEquals(idAt(targets, 60), next.update(targets, target -> true, -1, feet, 50));
		targets.seen(at(30, 70, 0), DianaBurrow.MOB, 90);
		assertEquals(idAt(targets, 30), next.update(targets, target -> true, -1, feet, 100), "a nearer one came");
		assertEquals(idAt(targets, 60), next.update(targets, target -> true, -1, new double[] {46.5, 71, 0.5}, 150), "the player moved");
	}

	@Test
	void withoutAnArrowTheNearestAfterTheWait() {
		double[] feet = {0.5, 71, 0.5};
		DianaNextTarget next = new DianaNextTarget();
		DianaTargets targets = dug(next, feet, 3, 10);
		assertEquals(-1, next.update(targets, target -> true, -1, feet, 1_149));
		assertEquals(idAt(targets, 60), next.update(targets, target -> true, -1, feet, 1_150));
	}

	@Test
	void aDigThatEndsItsChainLeadsToTheNearestAtOnce() {
		double[] feet = {0.5, 71, 0.5};
		DianaNextTarget next = new DianaNextTarget();
		DianaTargets targets = dug(next, feet, 10, 10);
		assertEquals(idAt(targets, 60), next.update(targets, target -> true, -1, feet, 1_010));
	}

	@Test
	void aTargetLedToBeforeTheDigStaysWhileTheArrowComes() {
		double[] feet = {0.5, 71, 0.5};
		DianaTargets targets = new DianaTargets();
		DianaNextTarget next = new DianaNextTarget();
		targets.guess("arrow", 1, at(60, 70, 0), null, null, 0, true);
		targets.seen(at(90, 70, 0), DianaBurrow.MOB, 0);
		int open = next.update(targets, target -> true, -1, feet, 960);
		targets.chainDug(3, 10, 1_000);
		targets.seen(at(20, 70, 0), DianaBurrow.START, 1_005);
		assertEquals(open, next.update(targets, target -> true, -1, feet, 1_010), "still open: it stays, no other one is chosen");
		targets.gone(at(60, 70, 0), 1_020);
		assertEquals(-1, next.update(targets, target -> true, -1, feet, 1_060), "gone: none until the arrow");
		// the arrow leads to a burrow already seen
		targets.guess("arrow", 2, at(90, 70, 0), null, null, 1_070, true);
		assertEquals(idAt(targets, 20), next.update(targets, target -> true, -1, feet, 1_110), "then the nearest of all");
	}
}
