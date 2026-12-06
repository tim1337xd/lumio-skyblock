package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.Rarity;

/**
 * The texts of the Diana drops, shared by the drops panel and the overview (2026-11-28): the player's rate ("1 in 57", "none yet"), a share as a
 * percentage, the chance now (only from a confirmed base chance with a known Magic Find), and the Griffin's rarity from its color. Plain logic,
 * unit tested.
 */
final class DropTexts {
	static final String NONE_YET = "none yet";
	static final String[] RARITY_NAMES = {"Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"};

	private DropTexts() {
	}

	/** @return "1 in 57", or "none yet" without one */
	static String rate(long got, long kills) {
		if (got <= 0) {
			return NONE_YET;
		}
		return "1 in " + PanelKit.grouped(Math.max(1, Math.round((double) kills / got)));
	}

	/** @return what came since a drop's last one: "12 dug" for a burrow drop, "1 kill", "340 kills" */
	static String since(long count, DianaDrop drop) {
		return drop.source() == DianaDrop.Source.BURROW ? PanelKit.grouped(count) + " dug" : DianaCommand.counted(count, "kill", "kills");
	}

	/** @return a share as a percentage: "33 %", "4.1 %", "0.16 %" */
	static String percent(double share) {
		double value = share * 100;
		if (value >= 10 || value == 0) {
			return Math.round(value) + " %";
		}
		return PanelKit.decimals(value, value >= 1 ? 1 : 2) + " %";
	}

	/**
	 * @param rarity    the active Griffin's rarity, 0 to 5, or -1
	 * @param magicFind the player's Magic Find, or -1 when unknown
	 * @return the chance per kill now, or null when the drop's base chance is unconfirmed or unknown at this rarity, or the Magic Find is unknown
	 */
	static DropOdds.Chance chanceNow(DianaDrop drop, int rarity, int magicFind) {
		double base = drop.baseChance(rarity);
		if (base < 0 || magicFind < 0) {
			return null;
		}
		return DropOdds.chance(base, magicFind);
	}

	/**
	 * @return the chance per kill now at each Griffin rarity the mob comes at, lowest and highest, for when the active Griffin's rarity is not
	 *         known; null when unconfirmed or the Magic Find is unknown
	 */
	static DropOdds.Chance[] chanceRange(DianaDrop drop, int magicFind) {
		DropOdds.Chance low = null;
		DropOdds.Chance high = null;
		for (int rarity = 0; rarity < DianaDrop.RARITIES; rarity++) {
			DropOdds.Chance chance = chanceNow(drop, rarity, magicFind);
			if (chance != null) {
				low = low == null || chance.once() + chance.twice() < low.once() + low.twice() ? chance : low;
				high = high == null || chance.once() + chance.twice() > high.once() + high.twice() ? chance : high;
			}
		}
		return low == null ? null : new DropOdds.Chance[] {low, high};
	}

	/** @return "1.6 – 4.1 %" over the rarities, or one value where they agree */
	static String chanceRange(DropOdds.Chance[] range) {
		return range[0].equals(range[1]) ? chance(range[0]) : percent(range[0].once()).replace(" %", "") + " – " + chance(range[1]);
	}

	/** @return "2 h ago", "14 min ago", "just now" */
	static String ago(long millis) {
		long minutes = millis / 60_000L;
		return minutes < 1 ? "just now" : minutes < 60 ? minutes + " min ago" : minutes / 60 + " h ago";
	}

	/** @return "4.1 %", or "100 % + 30 % double" past a sure drop */
	static String chance(DropOdds.Chance chance) {
		return chance.twice() > 0 ? "100 % + " + percent(chance.twice()) + " double" : percent(chance.once());
	}

	/** @return the Griffin's rarity from its name's color, 0 (common) to 5 (mythic), or -1 when not known */
	static int rarityOf(int rgb) {
		Rarity rarity = Rarity.of(rgb);
		return rarity == null ? -1 : rarity.place();
	}
}
