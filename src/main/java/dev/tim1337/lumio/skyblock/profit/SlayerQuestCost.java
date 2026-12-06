package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.skyblock.data.Mayor;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What starting a slayer quest costs, taken off the profit of its slayer: known a moment after the quest started, when the scoreboard names its boss. */
final class SlayerQuestCost {
	private final ProfitTrackers trackers;

	private static final Pattern TIER = Pattern.compile("\\b(I|II|III|IV|V)\\s*$");

	/** @return the boss tier as the scoreboard names it ("Tarantula Broodfather IV" gives 4), or 0 */
	private static int tier(String boss) {
		Matcher matcher = TIER.matcher(boss == null ? "" : boss.strip());
		if (!matcher.find()) {
			return 0;
		}
		return switch (matcher.group(1)) {
			case "I" -> 1;
			case "II" -> 2;
			case "III" -> 3;
			case "IV" -> 4;
			default -> 5;
		};
	}

	/** When a paid quest was started whose cost has not been deducted yet (the scoreboard names its boss shortly after); 0 if none. */
	private long questStartedAt;
	/** Whether the boss was cocooned: the next quest starts with that boss and costs nothing. */
	private boolean cocooned;

	SlayerQuestCost(ProfitTrackers trackers) {
		this.trackers = trackers;
	}

	/** A line of the server's about a quest. */
	void onMessage(String text) {
		// a started quest is paid for, except the one after a cocooned boss, which starts with that boss
		if (text.contains("YOU COCOONED YOUR SLAYER BOSS")) {
			cocooned = true;
		} else if (text.contains("SLAYER QUEST STARTED!")) {
			if (cocooned) {
				cocooned = false;
			} else {
				questStartedAt = System.currentTimeMillis();
			}
		}
	}

	/** Deducts the started quest's cost (by the scoreboard boss) from its slayer's profit; half while the mayor perk is active. */
	void pay() {
		long now = System.currentTimeMillis();
		if (questStartedAt == 0 || now - questStartedAt < 1500L) {
			return;
		}
		String boss = SkyBlockArea.slayerBoss();
		Slayer kind = Slayer.of(boss);
		int tier = tier(boss);
		if (kind == null || tier == 0) {
			// the scoreboard does not show it yet: wait a while, otherwise the cost is unknown
			if (now - questStartedAt > 15_000L) {
				questStartedAt = 0;
			}
			return;
		}
		questStartedAt = 0;
		double cost = kind.cost(tier) * (Mayor.hasPerk("Slashed Pricing") ? 0.5 : 1.0);
		trackers.of(kind).addCost(cost);
		LumioApi.saveSoon();
	}
}
