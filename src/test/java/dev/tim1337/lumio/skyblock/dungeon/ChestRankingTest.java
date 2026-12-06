package dev.tim1337.lumio.skyblock.dungeon;

import dev.tim1337.lumio.skyblock.dungeon.ChestRanking.Entry;
import dev.tim1337.lumio.skyblock.dungeon.ChestRanking.Rank;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** The frames of a run's chests: the best and the second best still to open in green, losses red, unknown prices grey. */
class ChestRankingTest {
	private static Entry gain(double profit) {
		return new Entry(profit, false);
	}

	private static Entry opened(double profit) {
		return new Entry(profit, true);
	}

	private static final Entry NO_PRICE = new Entry(null, false);

	@Test
	void bestAndSecondByProfitTheRestUnframed() {
		Rank[] ranks = ChestRanking.rank(List.of(gain(13_100), gain(-184_500), NO_PRICE, gain(619_000_000), gain(618_000_000)));
		assertArrayEquals(new Rank[] {Rank.NONE, Rank.LOSS, Rank.NO_PRICE, Rank.BEST, Rank.SECOND}, ranks);
	}

	@Test
	void onATieTheEarlierChestInTheMenuWins() {
		assertArrayEquals(new Rank[] {Rank.BEST, Rank.SECOND, Rank.NONE}, ChestRanking.rank(List.of(gain(500), gain(500), gain(500))));
		assertArrayEquals(new Rank[] {Rank.SECOND, Rank.BEST, Rank.NONE}, ChestRanking.rank(List.of(gain(300), gain(900), gain(300))));
		// a later chest with the same profit as the second stays unframed
		assertArrayEquals(new Rank[] {Rank.BEST, Rank.SECOND, Rank.NONE}, ChestRanking.rank(List.of(gain(900), gain(300), gain(300))));
	}

	@Test
	void oneChestIsOnlyTheBest() {
		assertArrayEquals(new Rank[] {Rank.BEST}, ChestRanking.rank(List.of(gain(1_000))));
		assertArrayEquals(new Rank[] {Rank.LOSS}, ChestRanking.rank(List.of(gain(-1_000))));
		assertArrayEquals(new Rank[0], ChestRanking.rank(List.of()));
	}

	@Test
	void allLossesNoGreenAtAll() {
		assertArrayEquals(new Rank[] {Rank.LOSS, Rank.LOSS, Rank.NO_PRICE}, ChestRanking.rank(List.of(gain(-10), gain(-250_000), NO_PRICE)));
	}

	@Test
	void secondOnlyWithAProfit() {
		assertArrayEquals(new Rank[] {Rank.LOSS, Rank.BEST, Rank.LOSS}, ChestRanking.rank(List.of(gain(-5), gain(40_000), gain(-90_000))));
		// nothing gained is no profit: no frame, and never best or second
		assertArrayEquals(new Rank[] {Rank.BEST, Rank.NONE}, ChestRanking.rank(List.of(gain(40_000), gain(0))));
		assertArrayEquals(new Rank[] {Rank.NONE, Rank.LOSS}, ChestRanking.rank(List.of(gain(0), gain(-1))));
	}

	@Test
	void openedChestsGiveTheirPlaceToTheBestStillClosed() {
		Rank[] ranks = ChestRanking.rank(List.of(gain(13_100), opened(900_000_000), gain(619_000_000), opened(-50), gain(618_000_000)));
		assertArrayEquals(new Rank[] {Rank.NONE, Rank.NONE, Rank.BEST, Rank.NONE, Rank.SECOND}, ranks);
		// every gain opened: no green left
		assertArrayEquals(new Rank[] {Rank.NONE, Rank.LOSS}, ChestRanking.rank(List.of(opened(500), gain(-5))));
		// an opened chest without a price has no grey frame either
		assertArrayEquals(new Rank[] {Rank.NONE, Rank.BEST}, ChestRanking.rank(List.of(new Entry(null, true), gain(5))));
	}
}
