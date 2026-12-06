package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.List;

/**
 * The check of the confirmed drop chances against the player's own drops (2026-11-28), for the debug summary: where a base chance is confirmed
 * and there are enough kills, a chance outside the range the player's own rate likely lies in is flagged. That is how a stale value is noticed.
 * Plain logic, unit tested.
 */
final class DropCheck {
	/** Kills a drop needs before its rate is held against its chance. */
	static final int ENOUGH_KILLS = 100;

	private DropCheck() {
	}

	/** @return one line per drop whose confirmed chance lies clearly outside the player's own rate */
	static List<String> disagreements(DianaCounts counts, int rarity, int magicFind) {
		List<String> lines = new ArrayList<>();
		for (DianaDrop drop : DianaDrop.all()) {
			long kills = counts.kills(drop);
			DropOdds.Chance chance = DropTexts.chanceNow(drop, rarity, magicFind);
			DropOdds.Rate rate = DropOdds.rate(counts.count(drop), kills);
			if (chance == null || rate == null || kills < ENOUGH_KILLS) {
				continue;
			}
			double expected = chance.once() + chance.twice();
			if (expected < rate.low() || expected > rate.high()) {
				lines.add("Drop chance disagrees: " + drop.title() + " confirmed " + DropTexts.percent(expected) + " now, own rate "
					+ DropTexts.percent(rate.rate()) + " (likely " + DropTexts.percent(rate.low()) + " to " + DropTexts.percent(rate.high()) + ") over "
					+ kills + " kills");
			}
		}
		return lines;
	}
}
