package dev.tim1337.lumio.skyblock.mining;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** The corpse spots: kept per shaft code, merged within 2 blocks, stored as JSON, and narrowed during a visit. */
class CorpseSpotsTest {
	private static final MineshaftCode TOPA = new MineshaftCode("TOPA", "1");

	@Test
	void corpsesWithinTwoBlocksAreOneSpot() {
		CorpseSpotStore store = new CorpseSpotStore();
		store.seen("TOPA_1", -160, 4, -157, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		// the same spot next visit, the stand a block off, another kind
		store.seen("TOPA_1", -161, 4, -157, CorpseKind.UMBER, CorpseSpotStore.Source.OWN);
		// another spot
		store.seen("TOPA_1", -131, 26, -192, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		// the same block in another shaft is a spot of that shaft
		store.seen("AMET_1", -160, 4, -157, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		List<CorpseSpotStore.Spot> spots = store.spots("TOPA_1");
		assertEquals(2, spots.size());
		assertEquals(2, spots.getFirst().seen());
		assertEquals(1, (int) spots.getFirst().kinds().get(CorpseKind.UMBER));
		assertEquals(1, store.spots("AMET_1").size());
		// 3 blocks off is another spot
		store.seen("TOPA_1", -157, 4, -157, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		assertEquals(3, store.spots("TOPA_1").size());
	}

	@Test
	void anEmptyVisitCountsOnTheSpotWithinTwoBlocks() {
		CorpseSpotStore store = new CorpseSpotStore();
		store.seen("TOPA_1", -160, 4, -157, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		store.empty("TOPA_1", -160, 5, -157, CorpseSpotStore.Source.OWN);
		assertEquals(1, store.spots("TOPA_1").getFirst().empty());
		assertEquals(1, store.spots("TOPA_1").size());
	}

	@Test
	void theSpotsSurviveTheirFile() {
		CorpseSpotStore store = new CorpseSpotStore();
		store.seen("TOPA_1", -160, 4, -157, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		store.seen("TOPA_1", -160, 4, -157, CorpseKind.TUNGSTEN, CorpseSpotStore.Source.OWN);
		store.empty("TOPA_1", -160, 4, -157, CorpseSpotStore.Source.OWN);
		store.seen("FAIR_1", -139, 3, -171, CorpseKind.VANGUARD, CorpseSpotStore.Source.OWN);
		assertTrue(store.takeDirty());
		CorpseSpotStore read = CorpseSpotStore.fromJson(store.toJson().toString());
		assertEquals(store.toJson(), read.toJson());
		CorpseSpotStore.Spot spot = read.spots("TOPA_1").getFirst();
		assertEquals(2, spot.seen());
		assertEquals(1, spot.empty());
		assertEquals(1, (int) spot.kinds().get(CorpseKind.TUNGSTEN));
		// a damaged file loses only what is damaged
		assertEquals(0, CorpseSpotStore.fromJson("not json").codes().size());
		assertEquals(1, CorpseSpotStore.fromJson("{\"shafts\":{\"TOPA_1\":[{\"x\":1,\"y\":2,\"z\":3},{\"y\":5}]}}").spots("TOPA_1").size());
	}

	@Test
	void guessesComeMostLikelyFirstAndSourcesMerge() {
		CorpseSpotStore own = new CorpseSpotStore();
		own.seen("TOPA_1", 0, 10, 0, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		own.empty("TOPA_1", 0, 10, 0, CorpseSpotStore.Source.OWN);
		own.seen("TOPA_1", 20, 10, 0, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		own.seen("TOPA_1", 20, 10, 0, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		// a bundled list later: another source with a spot of its own and one the player has too
		CorpseSpotStore bundled = new CorpseSpotStore();
		bundled.seen("TOPA_1", 21, 10, 0, CorpseKind.UMBER, CorpseSpotStore.Source.OWN);
		bundled.seen("TOPA_1", 40, 10, 0, CorpseKind.UMBER, CorpseSpotStore.Source.OWN);
		List<CorpseVisit.Guess> guesses = CorpseVisit.guessesFrom(TOPA, List.of(own, bundled));
		assertEquals(3, guesses.size(), "the shared spot is one");
		assertEquals(20, guesses.getFirst().x(), "seen three times: most likely first");
		assertEquals(0, own.spots("TOPA_1").stream().filter(spot -> spot.x() == 40).count(), "the bundled spot is never written into the own store");
	}

	@Test
	void theVanguardShaftsOneSpotIsCertain() {
		CorpseSpotStore own = new CorpseSpotStore();
		own.seen("FAIR_1", -139, 3, -171, CorpseKind.VANGUARD, CorpseSpotStore.Source.OWN);
		List<CorpseVisit.Guess> guesses = CorpseVisit.guessesFrom(new MineshaftCode("FAIR", "1"), List.of(own));
		assertEquals(1, guesses.size());
		assertTrue(guesses.getFirst().certain());
	}

	@Test
	void guessesNarrowAsCorpsesAreSeenAndLooted() {
		CorpseSpotStore own = new CorpseSpotStore();
		for (int x = 0; x <= 40; x += 10) {
			own.seen("TOPA_1", x, 10, 0, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		}
		CorpseVisit visit = new CorpseVisit(TOPA, CorpseVisit.guessesFrom(TOPA, List.of(own)));
		assertEquals(5, visit.guesses().size());
		assertEquals(-1, visit.stillToFind(), "the widget not read yet");
		FrozenCorpses two = FrozenCorpses.of(List.of("Frozen Corpses:", " Lapis: NOT LOOTED", " Umber: NOT LOOTED"));
		visit.widget(two, 0, 10, 0);
		assertEquals(2, visit.stillToFind());
		// a corpse seen on a guessed spot: that guess is the corpse now
		assertTrue(visit.corpseSeen(10, 10, 0, CorpseKind.LAPIS));
		assertEquals(4, visit.guesses().size());
		assertEquals(1, visit.stillToFind());
		// the player stands at a guess with no corpse: dropped, the spot empty this time
		CorpseVisit.Guess empty = visit.standingAt(20.5, 10, 0.5, guess -> false);
		assertEquals(20, empty.x());
		assertEquals(3, visit.guesses().size());
		// a corpse standing there is never dropped
		assertNull(visit.standingAt(30.5, 10, 0.5, guess -> true));
		// the second corpse seen: every corpse of the shaft is seen, all guesses go at once
		assertTrue(visit.corpseSeen(40, 10, 0, CorpseKind.UMBER));
		assertEquals(0, visit.stillToFind());
		assertTrue(visit.guesses().isEmpty());
		// looted: its marker goes
		assertEquals(10, visit.looted(CorpseKind.LAPIS, 10.5, 10, 0.5).x());
		assertEquals(1, visit.openCorpses().size());
		// the widget saying it is looted does not take another one
		visit.widget(FrozenCorpses.of(List.of("Frozen Corpses:", " Lapis: LOOTED", " Umber: NOT LOOTED")), 40, 10, 0);
		assertEquals(1, visit.openCorpses().size());
		assertEquals(0, visit.stillToFind());
	}

	@Test
	void theWidgetTellsALootTheChatLineDidNot() {
		CorpseVisit visit = new CorpseVisit(TOPA, List.of());
		visit.corpseSeen(0, 10, 0, CorpseKind.TUNGSTEN);
		visit.widget(FrozenCorpses.of(List.of("Frozen Corpses:", " Tungsten: LOOTED")), 1, 10, 1);
		assertTrue(visit.openCorpses().isEmpty());
	}

	/** What the player sees of every guess: the same distance, corpse and sight for all. */
	private static CorpseVisit.GuessView view(double distance, boolean corpse, boolean inSight) {
		return new CorpseVisit.GuessView() {
			@Override
			public double distance(CorpseVisit.Guess guess) {
				return distance;
			}

			@Override
			public boolean corpseNear(CorpseVisit.Guess guess) {
				return corpse;
			}

			@Override
			public boolean inSight(CorpseVisit.Guess guess) {
				return inSight;
			}
		};
	}

	private static CorpseVisit oneGuess() {
		CorpseSpotStore own = new CorpseSpotStore();
		own.seen("TOPA_1", 0, 10, 0, CorpseKind.LAPIS, CorpseSpotStore.Source.OWN);
		return new CorpseVisit(TOPA, CorpseVisit.guessesFrom(TOPA, List.of(own)));
	}

	@Test
	void aGuessSeenEmptyInRangeIsDroppedAfterHalfASecond() {
		CorpseVisit visit = oneGuess();
		CorpseVisit.GuessView empty = view(12, false, true);
		assertTrue(visit.looked(1_000, empty).isEmpty(), "just seen: a stand may still be loading");
		assertTrue(visit.looked(1_200, empty).isEmpty());
		assertEquals(1, visit.looked(1_600, empty).size(), "in sight for half a second, nothing there: empty");
		assertTrue(visit.guesses().isEmpty());
	}

	@Test
	void theHalfSecondStartsAgainWhenTheSightBreaks() {
		CorpseVisit visit = oneGuess();
		visit.looked(1_000, view(12, false, true));
		visit.looked(1_200, view(12, false, false));
		assertTrue(visit.looked(1_600, view(12, false, true)).isEmpty(), "seen again only now");
		assertEquals(1, visit.looked(2_100, view(12, false, true)).size());
	}

	@Test
	void aGuessOutOfRangeIsKeptHoweverClearlySeen() {
		CorpseVisit visit = oneGuess();
		for (long now = 0; now <= 10_000; now += 200) {
			assertTrue(visit.looked(now, view(CorpseVisit.SETTLE_DISTANCE + 5, false, true)).isEmpty());
		}
		assertEquals(1, visit.guesses().size());
	}

	@Test
	void aCorpseThereConfirmsTheGuess() {
		CorpseVisit visit = oneGuess();
		for (long now = 0; now <= 2_000; now += 200) {
			assertTrue(visit.looked(now, view(12, true, true)).isEmpty(), "a corpse stands there: never empty");
		}
		assertTrue(visit.corpseSeen(0, 10, 0, CorpseKind.LAPIS), "seen: it becomes the corpse");
		assertTrue(visit.guesses().isEmpty());
		assertEquals(1, visit.openCorpses().size());
	}
}
