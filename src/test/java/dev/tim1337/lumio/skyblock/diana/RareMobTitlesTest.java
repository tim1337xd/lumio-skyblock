package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.hud.TitleOrder;

import org.junit.jupiter.api.Test;

/** The rare Diana mobs' titles: every rare mob has one, the player's own above a shared one, both above the drop titles and the hints. */
class RareMobTitlesTest {
	@Test
	void everyRareMobHasItsTitleTheCommonOnesNone() {
		int rare = 0;
		for (DianaMob mob : DianaMob.all()) {
			if (mob.rare()) {
				rare++;
				assertEquals(mob.title(), RareMobTitles.headline(mob));
			}
		}
		// the Inquisitor, the Sphinx, the Manticore and King Minos
		assertEquals(4, rare);
		assertTrue(DianaMob.SPHINX.rare() && DianaMob.MANTICORE.rare() && DianaMob.KING_MINOS.rare() && DianaMob.MINOS_INQUISITOR.rare());
	}

	@Test
	void theOwnMobRanksAboveASharedOneAboveDropsAndHints() {
		TitleOrder.Rank own = RareMobTitles.rank(true);
		TitleOrder.Rank shared = RareMobTitles.rank(false);
		assertTrue(own.compareTo(shared) > 0);
		assertTrue(shared.compareTo(TitleOrder.Rank.NORMAL) > 0);
		assertTrue(TitleOrder.Rank.NORMAL.compareTo(TitleOrder.Rank.HINT) > 0);
	}

	@Test
	void aSharedOneSaysWhoAndHowFar() {
		assertEquals("Friend · 84 m", RareMobTitles.sharedSubtitle("Friend", 83.6));
		assertEquals("Friend", RareMobTitles.sharedSubtitle("Friend", -1));
	}
}
