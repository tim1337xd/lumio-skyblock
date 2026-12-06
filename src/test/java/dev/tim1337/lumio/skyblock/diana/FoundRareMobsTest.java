package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** "Find rare mobs around me": whose a rare mob is, and that each of another player's gets one title. The player stands at 0, 70, 0. */
class FoundRareMobsTest {
	private static final DianaMob INQUISITOR = DianaMob.MINOS_INQUISITOR;
	private static final int TAG = 11;
	private static final int OTHER_TAG = 12;
	private static final double Y = 70;
	private static final long SETTLED = FoundRareMobs.SETTLE_MILLIS;

	private final FoundRareMobs found = new FoundRareMobs();

	/** One look in which the client has these mobs, all in the player's sight: tag id and x each. */
	private void look(long now, DianaMob mob, double... tagsAndX) {
		unseenLook(now, mob, tagsAndX);
		for (int i = 0; i < tagsAndX.length; i += 2) {
			found.inSight((int) tagsAndX[i]);
		}
	}

	/** One look in which the client has these mobs and the player sees none of them. */
	private void unseenLook(long now, DianaMob mob, double... tagsAndX) {
		found.begin();
		for (int i = 0; i < tagsAndX.length; i += 2) {
			found.seen((int) tagsAndX[i], mob, false, tagsAndX[i + 1], Y, 0, now);
		}
		found.end(now);
	}

	@Test
	void anotherPlayersMobIsToldOnceAfterAMoment() {
		look(0, INQUISITOR, TAG, 46);
		assertFalse(found.tell(TAG, 0), "a line that says whose it is may still come");
		look(SETTLED, INQUISITOR, TAG, 44);
		assertTrue(found.tell(TAG, SETTLED));
		assertFalse(found.tell(TAG, SETTLED), "never twice");
		look(SETTLED + 100, INQUISITOR, TAG, 40);
		assertFalse(found.tell(TAG, SETTLED + 100));
	}

	@Test
	void twoMobsGetATitleEach() {
		look(0, INQUISITOR, TAG, 20, OTHER_TAG, 22);
		look(SETTLED, INQUISITOR, TAG, 20, OTHER_TAG, 22);
		assertTrue(found.tell(TAG, SETTLED));
		assertTrue(found.tell(OTHER_TAG, SETTLED));
	}

	@Test
	void aMobOutOfReachAndBackIsTheSame() {
		look(0, INQUISITOR, TAG, 46);
		look(SETTLED, INQUISITOR, TAG, 46);
		assertTrue(found.tell(TAG, SETTLED));
		look(2_000, INQUISITOR);
		look(90_000, INQUISITOR, TAG, 30);
		look(92_000, INQUISITOR, TAG, 30);
		assertFalse(found.tell(TAG, 92_000));
	}

	@Test
	void aMobSentAnewKeepsItsTitleAndItsOwner() {
		look(0, INQUISITOR, TAG, 20);
		look(SETTLED, INQUISITOR, TAG, 20);
		assertTrue(found.tell(TAG, SETTLED));
		look(1_100, INQUISITOR);
		look(1_500, INQUISITOR, OTHER_TAG, 23);
		look(3_000, INQUISITOR, OTHER_TAG, 23);
		assertFalse(found.tell(OTHER_TAG, 3_000), "the same mob under a new entity");

		found.clear();
		found.dug(INQUISITOR, 0, Y, 0, 0);
		look(100, INQUISITOR, TAG, 3);
		look(200, INQUISITOR, OTHER_TAG, 3);
		look(3_000, INQUISITOR, OTHER_TAG, 3);
		assertFalse(found.tell(OTHER_TAG, 3_000), "the player's own, sent anew");
	}

	@Test
	void aMobSentAnewBeforeItsTitleDoesNotWaitAgain() {
		look(0, INQUISITOR, TAG, 20);
		look(SETTLED, INQUISITOR, OTHER_TAG, 20);
		assertTrue(found.tell(OTHER_TAG, SETTLED));
	}

	@Test
	void anotherMobAfterADeadOneOrFarFromItIsNew() {
		look(0, INQUISITOR, TAG, 20);
		look(SETTLED, INQUISITOR, TAG, 20);
		assertTrue(found.tell(TAG, SETTLED));
		found.begin();
		found.seen(TAG, INQUISITOR, true, 20, Y, 0, 1_500);
		found.end(1_500);
		look(2_000, INQUISITOR, OTHER_TAG, 20);
		look(3_000, INQUISITOR, OTHER_TAG, 20);
		assertTrue(found.tell(OTHER_TAG, 3_000), "the one before died");
		look(3_100, INQUISITOR, 13, 20 + FoundRareMobs.ANEW_NEAR_BLOCKS + 1);
		look(4_100, INQUISITOR, 13, 20 + FoundRareMobs.ANEW_NEAR_BLOCKS + 1);
		assertTrue(found.tell(13, 4_100), "too far to be the same");
	}

	@Test
	void aDeadMobGetsNone() {
		found.begin();
		found.seen(TAG, INQUISITOR, LootShareRule.deadTag("[Lv290]  Empyrean Minos Inquisitor 0/80M❤"), 20, Y, 0, 0);
		found.end(0);
		look(SETTLED, INQUISITOR, TAG, 20);
		assertFalse(found.tell(TAG, SETTLED));
	}

	@Test
	void theOwnMobIsTheNearestThatCameWithTheDig() {
		// another player's Inquisitor already stood nearer to the burrow; a third comes with the dig, farther off
		look(0, INQUISITOR, TAG, 1);
		found.dug(INQUISITOR, 0, Y, 0, 5_000);
		look(5_100, INQUISITOR, TAG, 1, OTHER_TAG, 3, 13, 9);
		look(7_000, INQUISITOR, TAG, 1, OTHER_TAG, 3, 13, 9);
		assertFalse(found.tell(OTHER_TAG, 7_000), "the player's own");
		assertTrue(found.tell(TAG, 7_000));
		assertTrue(found.tell(13, 7_000), "one dig is one mob");
	}

	@Test
	void theDigLineMayComeJustAfterTheTag() {
		look(0, INQUISITOR, TAG, 3);
		found.dug(INQUISITOR, 0, Y, 0, 600);
		look(700, INQUISITOR, TAG, 3);
		look(SETTLED, INQUISITOR, TAG, 3);
		assertFalse(found.tell(TAG, SETTLED));
	}

	@Test
	void aDigCoversItsKindNearItForAShortTimeOnly() {
		found.dug(INQUISITOR, 0, Y, 0, 0);
		look(100, DianaMob.SPHINX, TAG, 3);
		look(1_100, DianaMob.SPHINX, TAG, 3);
		assertTrue(found.tell(TAG, 1_100), "another kind");
		look(1_200, INQUISITOR, OTHER_TAG, 40);
		look(2_200, INQUISITOR, OTHER_TAG, 40);
		assertTrue(found.tell(OTHER_TAG, 2_200), "too far from the dig");
		long later = FoundRareMobs.OWN_MILLIS + 1;
		look(later, INQUISITOR, 13, 3);
		look(later + SETTLED, INQUISITOR, 13, 3);
		assertTrue(found.tell(13, later + SETTLED), "too late for the dig");
	}

	@Test
	void aSharedMobThatHadATitleGetsNoSecond() {
		// the line first, the mob once the player is near
		found.shared("Somebody", INQUISITOR, 100, Y, 0, 0);
		look(20_000, INQUISITOR, TAG, 80);
		look(21_000, INQUISITOR, TAG, 80);
		assertFalse(found.tell(TAG, 21_000));
		// one share is one mob
		look(22_000, INQUISITOR, TAG, 80, OTHER_TAG, 82);
		look(23_000, INQUISITOR, TAG, 80, OTHER_TAG, 82);
		assertTrue(found.tell(OTHER_TAG, 23_000));

		// the mob first, the line within its moment
		found.clear();
		look(0, INQUISITOR, TAG, 30);
		found.shared("Somebody", INQUISITOR, 33, Y, 0, 500);
		look(SETTLED, INQUISITOR, TAG, 30);
		assertFalse(found.tell(TAG, SETTLED));

		// a share from elsewhere in the Hub is another mob
		found.clear();
		found.shared("Somebody", INQUISITOR, 200, Y, 0, 0);
		look(0, INQUISITOR, TAG, 30);
		look(SETTLED, INQUISITOR, TAG, 30);
		assertTrue(found.tell(TAG, SETTLED));
	}

	@Test
	void aFoundMobWaitsForTheFirstSight() {
		unseenLook(0, INQUISITOR, TAG, 20);
		unseenLook(5_000, INQUISITOR, TAG, 20);
		assertTrue(found.unseen(TAG));
		assertFalse(found.shows(TAG), "no outline before it was in sight");
		assertFalse(found.tell(TAG, 5_000), "no title before it was in sight");
		found.inSight(TAG);
		assertFalse(found.unseen(TAG), "looked for no more");
		assertTrue(found.shows(TAG));
		assertTrue(found.tell(TAG, 5_000));
		// behind a hill again: still outlined (the world hides it), no second title; also when it is sent anew there
		unseenLook(6_000, INQUISITOR, TAG, 20);
		assertTrue(found.shows(TAG));
		unseenLook(6_100, INQUISITOR, OTHER_TAG, 20);
		assertTrue(found.shows(OTHER_TAG));
		assertFalse(found.tell(OTHER_TAG, 6_100));
	}

	@Test
	void theOwnAndASharedMobNeedNoSight() {
		found.dug(INQUISITOR, 0, Y, 0, 0);
		unseenLook(100, INQUISITOR, TAG, 3);
		assertTrue(found.shows(TAG), "the player's own, in the look it comes");
		assertFalse(found.unseen(TAG));

		found.clear();
		assertFalse(found.shared("Somebody", INQUISITOR, 30, Y, 0, 0), "the share shows its title");
		unseenLook(100, INQUISITOR, TAG, 30);
		assertTrue(found.shows(TAG));
		assertFalse(found.unseen(TAG));
		found.inSight(TAG);
		assertFalse(found.tell(TAG, 5_000), "its title is the share's");
	}

	@Test
	void aFoundMobSharedAfterwardsHasOneTitle() {
		look(0, INQUISITOR, TAG, 30);
		look(SETTLED, INQUISITOR, TAG, 30);
		assertTrue(found.tell(TAG, SETTLED));
		assertTrue(found.shared("Somebody", INQUISITOR, 33, Y, 0, 3_000), "it had its title: the share shows none");
		assertTrue(found.shared("Another", INQUISITOR, 31, Y, 0, 4_000), "whoever shares it");
		assertFalse(found.tell(TAG, 5_000));

		// found but never in sight: the share's title is its one, and the outline no longer waits
		found.clear();
		unseenLook(0, INQUISITOR, TAG, 30);
		unseenLook(2_000, INQUISITOR, TAG, 30);
		assertFalse(found.shared("Somebody", INQUISITOR, 33, Y, 0, 2_050));
		assertTrue(found.shows(TAG));
		found.inSight(TAG);
		assertFalse(found.tell(TAG, 5_000));
	}

	@Test
	void aShareOfAnotherMobKeepsItsTitle() {
		look(0, INQUISITOR, TAG, 30);
		look(SETTLED, INQUISITOR, TAG, 30);
		assertTrue(found.tell(TAG, SETTLED));
		double elsewhere = 30 + FoundRareMobs.SHARED_HERE_BLOCKS + 1;
		assertFalse(found.shared("Somebody", INQUISITOR, elsewhere, Y, 0, 2_000), "another Inquisitor, not loaded yet");
		unseenLook(2_100, INQUISITOR, TAG, 30, OTHER_TAG, elsewhere);
		assertTrue(found.shows(OTHER_TAG), "that one is the shared one");
		// a share of a mob that went long ago is of a new one
		assertFalse(found.shared("Somebody", INQUISITOR, 30, Y, 0, 60_000));
	}

	@Test
	void aNewLineOfTheSameSenderIsTheSameMob() {
		found.shared("Somebody", INQUISITOR, 100, Y, 0, 0);
		found.shared("somebody", INQUISITOR, 104, Y, 0, 5_000);
		unseenLook(6_000, INQUISITOR, TAG, 100, OTHER_TAG, 80);
		unseenLook(6_100, INQUISITOR, TAG, 100, OTHER_TAG, 80);
		assertTrue(found.shows(TAG));
		assertFalse(found.shows(OTHER_TAG), "two lines, one mob");
	}

	@Test
	void whatIsRememberedStaysBounded() {
		for (int i = 0; i < 3 * FoundRareMobs.MOST; i++) {
			look(i * 20_000L, INQUISITOR, i, 20);
		}
		assertEquals(FoundRareMobs.MOST, found.size());
		found.clear();
		assertEquals(0, found.size());
	}

	@Test
	void theTitlesWords() {
		assertEquals("Minos Inquisitor nearby", RareMobTitles.nearbyHeadline(INQUISITOR));
		assertEquals("not yours · 46 m", TitleSecondLine.plain(TitleSecondLine.nearby(46.3)));
	}
}
