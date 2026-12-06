package dev.tim1337.lumio.skyblock.diana;

/**
 * The odds of a Diana drop (2026-11-28): the chance now from a confirmed base chance and the player's Magic Find (since SkyBlock 0.27.3 it works
 * like Fortune: base × (1 + MF / 100), Magic Find capped at 500, and past 100 % the rest is a chance at a second drop), the player's own rate with
 * the range it likely lies in, how many were to be expected, the luck mark and the share of players still waiting after a dry streak. Plain
 * logic, unit tested.
 */
final class DropOdds {
	/** Magic Find counts up to this much. */
	static final int MOST_MAGIC_FIND = 500;
	/** Below this many kills, a rate says too little to tell. */
	static final int FEWEST_KILLS = 10;
	/** The range of the rate: 95 % of the time the true rate lies in it (the Wilson interval, sound also for few drops). */
	private static final double Z = 1.959964;
	/** The luck mark: lucky when fewer than this share of players got as many, dry when fewer got as few. */
	static final double LUCKY_SHARE = 0.2;

	/** The luck mark. */
	enum Luck {
		LUCKY("Lucky"), EXPECTED("As expected"), DRY("Dry");

		final String title;

		Luck(String title) {
			this.title = title;
		}
	}

	/** A chance per kill: of one drop, and of a second one on top where the chance passed 100 %. */
	record Chance(double once, double twice) {
	}

	/** A rate with the range it likely lies in, all as shares (0 to 1). */
	record Rate(double rate, double low, double high) {
	}

	private DropOdds() {
	}

	/**
	 * @param basePercent the base chance in percent
	 * @param magicFind   the player's Magic Find, or a negative number when unknown (then the base chance stands)
	 * @return the chance per kill now
	 */
	static Chance chance(double basePercent, int magicFind) {
		double found = Math.clamp(magicFind, 0, MOST_MAGIC_FIND);
		double chance = basePercent / 100.0 * (1.0 + found / 100.0);
		return new Chance(Math.min(chance, 1.0), Math.clamp(chance - 1.0, 0.0, 1.0));
	}

	/** @return how many were to be expected in so many kills at a chance per kill */
	static double expected(long kills, Chance chance) {
		return kills * (chance.once() + chance.twice());
	}

	/** @return the player's own rate and its likely range, or null below {@link #FEWEST_KILLS} kills */
	static Rate rate(long got, long kills) {
		if (kills < FEWEST_KILLS) {
			return null;
		}
		double share = Math.min(1.0, (double) got / kills);
		double z2 = Z * Z;
		double middle = (share + z2 / (2 * kills)) / (1 + z2 / kills);
		double half = Z * Math.sqrt(share * (1 - share) / kills + z2 / (4.0 * kills * kills)) / (1 + z2 / kills);
		return new Rate(share, Math.max(0, middle - half), Math.min(1, middle + half));
	}

	/**
	 * The luck mark: where the player's count lies among all players with as many kills at that chance (half of those with exactly as many count
	 * below it); lucky in the top {@link #LUCKY_SHARE}, dry in the bottom one.
	 *
	 * @return the mark, or null below {@link #FEWEST_KILLS} kills
	 */
	static Luck luck(long got, long kills, double chance) {
		if (kills < FEWEST_KILLS || chance <= 0 || chance >= 1) {
			return null;
		}
		double below = 0;
		double exactly = 0;
		// the binomial probabilities, built up term by term in logarithms so many kills stay exact
		double logChance = Math.log(chance);
		double logMiss = Math.log1p(-chance);
		double logTerm = kills * logMiss;
		for (long k = 0; k <= Math.min(got, kills); k++) {
			if (k > 0) {
				logTerm += Math.log((double) (kills - k + 1) / k) + logChance - logMiss;
			}
			double term = Math.exp(logTerm);
			if (k < got) {
				below += term;
			} else {
				exactly = term;
			}
		}
		double place = below + exactly / 2;
		return place > 1 - LUCKY_SHARE ? Luck.LUCKY : place < LUCKY_SHARE ? Luck.DRY : Luck.EXPECTED;
	}

	/** @return the share of players who would still be waiting after so many kills without the drop */
	static double stillWaiting(long since, double chance) {
		return Math.pow(1 - Math.clamp(chance, 0, 1), since);
	}
}
