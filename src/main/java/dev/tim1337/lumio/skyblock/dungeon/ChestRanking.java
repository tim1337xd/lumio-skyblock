package dev.tim1337.lumio.skyblock.dungeon;

import java.util.List;

/**
 * Which of a run's reward chests is worth opening: the best and the second best by profit among the chests not opened yet, a loss, a chest
 * without a price, or nothing to say. Plain logic, tested without the game.
 */
final class ChestRanking {
	/** What a chest's frame in a run's list of chests says. */
	enum Rank {
		/** The most profit of the chests still to open: the strong green frame. */
		BEST,
		/** The second most profit, also a gain: the weaker green frame. */
		SECOND,
		/** No frame: opened already, or a gain that is neither best nor second. */
		NONE,
		/** Opening it loses coins: red. */
		LOSS,
		/** Its price is not known well enough to say: grey. */
		NO_PRICE
	}

	/**
	 * One chest as the ranking sees it.
	 *
	 * @param profit its profit, or null where its price is not known well enough
	 * @param opened whether it was opened already
	 */
	record Entry(Double profit, boolean opened) {
	}

	private ChestRanking() {
	}

	/**
	 * Ranks the chests of a run. Only an unopened chest with a profit above zero can be best or second; on equal profit the one earlier in the
	 * list (the menu's order) ranks higher. An opened chest gets no frame, whatever it held.
	 *
	 * @param chests the chests in the menu's order
	 * @return each chest's rank, at the same index
	 */
	static Rank[] rank(List<Entry> chests) {
		Rank[] ranks = new Rank[chests.size()];
		int best = -1;
		int second = -1;
		for (int i = 0; i < chests.size(); i++) {
			Entry chest = chests.get(i);
			if (chest.opened()) {
				ranks[i] = Rank.NONE;
				continue;
			}
			if (chest.profit() == null) {
				ranks[i] = Rank.NO_PRICE;
				continue;
			}
			double profit = chest.profit();
			ranks[i] = profit < 0 ? Rank.LOSS : Rank.NONE;
			if (profit <= 0) {
				continue;
			}
			// strictly more: on a tie the earlier chest keeps its place
			if (best < 0 || profit > chests.get(best).profit()) {
				second = best;
				best = i;
			} else if (second < 0 || profit > chests.get(second).profit()) {
				second = i;
			}
		}
		if (best >= 0) {
			ranks[best] = Rank.BEST;
		}
		if (second >= 0) {
			ranks[second] = Rank.SECOND;
		}
		return ranks;
	}
}
