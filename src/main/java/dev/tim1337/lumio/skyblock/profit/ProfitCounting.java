package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.skyblock.data.CountedGains;
import dev.tim1337.lumio.skyblock.data.FishingRods;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitData;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.slayer.SlayerBosses;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Counts into a profit panel's trackers: items, announced drops, shards and corpses as {@link ItemGains} tells them, catches, mob coins, and the time
 * of the activity; and asks for saving.
 */
final class ProfitCounting {
	private final ProfitHudFeature panel;
	private final ProfitActivity activity;
	private final ProfitTrackers trackers;
	private final SlayerQuestCost questCost;
	/** What each tracker of this panel counted lately, so a gain taken back leaves only the tracker that counted it. */
	private final Map<ProfitTracker, CountedGains> countedLately = new WeakHashMap<>();

	/** An announced drop belongs to the activity done within this long: a loot share while assisting, an RNG meter drop of a hatched cocoon. */
	private static final long DROP_BELONGS_MILLIS = 120_000L;
	/** Duration of an ongoing break, which counts once the activity resumes, but not if it turns into a pause. */
	private long idleMillis;

	/** Fishing: when a fish last bit (Hypixel shows "!!!" above the bobber), and whether the line was cast in the previous tick. */
	private long bitAt;
	private boolean lineOut;
	private long lastSaveAsk;
	private long lastPurse = -1;
	private long lastTick;

	ProfitCounting(ProfitHudFeature panel, ProfitTrackers trackers) {
		this.panel = panel;
		this.activity = panel.activity();
		this.trackers = trackers;
		this.questCost = new SlayerQuestCost(trackers);
	}

	/** Another profile is played: what was counted on the one before is none of this one's, so nothing of it is taken back or checked here. */
	void forgetCounted() {
		counted.clear();
		countedLately.clear();
	}

	/** A line of the server's while the slayer panel is on: a slain boss is one round, a started quest costs. */
	void slayerLine(String text) {
		if (text.contains("SLAYER QUEST COMPLETE!")) {
			trackers.current().addEvent();
		}
		questCost.onMessage(text);
	}

	/** An item was gained: it belongs to this activity if it is active, or was a moment ago (drops arrive after the blow). */
	void gained(String id, String name, long count, boolean sacks) {
		// The server reports sacks every 30 seconds, for the preceding 30 seconds: what was mined right before stopping (walking into a mineshaft, a
		// warp) arrives long after the last blow and still belongs to this activity. Items landing in the inventory arrive immediately.
		// Only the most recent activity gets it: mined items do not go to a slayer done shortly before.
		if (!panel.isEnabled() || !panel.allowedHere() || !activity.within(sacks ? 45_000 : 8000) || ProfitActivity.latest() != activity) {
			return;
		}
		ProfitTracker into = trackers.current();
		into.add(id, name, count);
		counted.add(into, id, count, System.currentTimeMillis());
		countedLately.computeIfAbsent(into, key -> new CountedGains()).counted(id, count, System.currentTimeMillis());
	}

	/** What this panel counted lately, item by item, for the check against the sack. */
	private final CountedLog counted = new CountedLog();

	/**
	 * The check against the sack (see {@link ItemGains.CheckListener}): what the sack summaries missed goes to the tracker of this panel that counted
	 * most of the item since the sack was read before; an estimate the sack showed too high leaves it again.
	 */
	final ItemGains.CheckListener checks = new ItemGains.CheckListener() {
		@Override
		public long countedSince(String id, long since) {
			return panel.isEnabled() ? counted.since(id, since) : 0L;
		}

		@Override
		public long lostAtMost(String id, long since, long[] serverChanges) {
			return panel.isEnabled() ? counted.lostAtMost(id, serverChanges) : 0L;
		}

		@Override
		public void corrected(String id, String name, long count, long since) {
			ProfitTracker into = counted.mostSince(id, since);
			if (into == null || !panel.isEnabled()) {
				return;
			}
			if (count > 0) {
				into.add(id, name, count);
			} else {
				into.remove(id, -count);
			}
		}
	};

	/**
	 * A gain counted before turned out to be none (crafted, compacted, moved, deleted): it leaves each tracker of this panel only as far as that
	 * tracker counted it, never one that did not, also when the activity or the slayer changed since.
	 */
	void takenBack(String id, long count) {
		long now = System.currentTimeMillis();
		for (Map.Entry<ProfitTracker, CountedGains> entry : countedLately.entrySet()) {
			long counted = entry.getValue().takeBack(id, count, now);
			if (counted > 0) {
				entry.getKey().remove(id, counted);
			}
		}
	}

	/**
	 * Items of the player's turned into another form (see {@link ItemGains.ConversionListener}): in the tracker counting now, as far as it holds the
	 * used items. They are in the product now, so a later take-back does not take them out a second time.
	 */
	final ItemGains.ConversionListener conversions = new ItemGains.ConversionListener() {
		@Override
		public long holds(String id) {
			if (!panel.isEnabled()) {
				return 0L;
			}
			ProfitTracker.Entry entry = trackers.current().bucket(ProfitTracker.Range.SESSION).items.get(id);
			return entry == null ? 0L : entry.count;
		}

		@Override
		public void converted(Map<String, Long> share, Map<String, Long> used, String product, String name, long made) {
			if (!panel.isEnabled()) {
				return;
			}
			ProfitTracker into = trackers.current();
			into.convert(share, used, product, name, made);
			CountedGains lately = countedLately.get(into);
			if (lately != null) {
				long now = System.currentTimeMillis();
				share.forEach((id, count) -> lately.takeBack(id, count, now));
			}
		}
	};

	/**
	 * A drop the server announced (a rare drop, an RNG meter drop, a loot share): it belongs to the activity the player is in, also when the kill was
	 * not theirs or no blow of theirs came just before it, so it is not held to the few seconds after the last blow that items landing need.
	 */
	void dropped(String id, String name, long count, boolean fromChat) {
		if (!panel.isEnabled() || !panel.allowedHere() || !activity.within(DROP_BELONGS_MILLIS) || ProfitActivity.latest() != activity) {
			return;
		}
		ProfitTracker into = trackers.current();
		into.addDrop(id, name, count, fromChat);
		counted.add(into, id, count, System.currentTimeMillis());
	}

	/** Shards the player got belong to the activity the player is in, like announced drops; a normal entry, priced like any item. */
	void shards(String id, String name, long count, boolean fromChat) {
		if (!panel.countsShards() || !panel.isEnabled() || !panel.allowedHere() || !activity.within(DROP_BELONGS_MILLIS) || ProfitActivity.latest() != activity) {
			return;
		}
		ProfitTracker into = trackers.current();
		into.add(id, name, count);
		counted.add(into, id, count, System.currentTimeMillis());
	}

	/** @return the key a corpse type consumes; Lapis corpses need none */
	/**
	 * A corpse was opened, counted like SkyHanni's corpse tracker: its loot (powder is not an item and is excluded), one more corpse, and the
	 * consumed key as a cost, unless the Resourceful perk saved it.
	 */
	void corpseLooted(ItemGains.Corpse corpse) {
		if (!panel.isEnabled() || !panel.allowedHere()) {
			return;
		}
		ProfitTracker into = trackers.current();
		for (ItemGains.Drop drop : corpse.drops()) {
			if (!CorpseProfit.powder(drop.name())) {
				into.add(drop.id(), drop.name(), drop.count());
				counted.add(into, drop.id(), drop.count(), System.currentTimeMillis());
			}
		}
		into.addEvent();
		long now = System.currentTimeMillis();
		panel.corpseOpened(now);
		String key = CorpseProfit.keyOf(corpse.kind());
		if (key != null && corpse.keyUsed()) {
			into.addCost(SkyBlockPrices.price(key, panel.mode()));
		}
		LumioApi.saveSoon();
	}

	/**
	 * Counts a fishing catch: Hypixel shows "!!!" above the bobber on a bite, and reeling in shortly after catches it. Reeling in without a bite is
	 * not a catch.
	 */
	private void countCatch(Minecraft client, long now) {
		var hook = FishingRods.holding(client.player.getMainHandItem()) ? client.player.fishing : null;
		if (hook != null) {
			for (var stand : client.level.getEntitiesOfClass(ArmorStand.class, hook.getBoundingBox().inflate(2.5, 3.0, 2.5))) {
				if (stand.hasCustomName() && stand.getCustomName().getString().contains("!!!")) {
					bitAt = now;
					break;
				}
			}
		} else if (lineOut && now - bitAt < 2500L) {
			trackers.current().addEvent();
			bitAt = 0;
		}
		lineOut = hook != null;
	}

	/** Called every tick: activity time, coins gained passively, and saving. */
	void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		long dt = lastTick == 0 ? 0 : Math.min(1000, now - lastTick);
		lastTick = now;
		if (!panel.isEnabled() || client.level == null || client.player == null || !panel.allowedHere()) {
			lastPurse = -1;
			return;
		}
		// prices are only fetched while a tracker is enabled on SkyBlock: they are irrelevant otherwise, and fetching is a download
		if (SkyBlock.inSkyBlock()) {
			SkyBlockPrices.refreshIfOld();
		}
		if (activity == ProfitActivity.SLAYER) {
			// the active slayer receives and shows its own profit until another one is started
			Slayer now2 = Slayer.of(SkyBlockArea.slayerBoss());
			if (now2 == null) {
				// fall back to the boss name tag when the scoreboard does not show the quest
				now2 = Slayer.of(SlayerBosses.ownBossName());
			}
			if (now2 != null && now2 != trackers.slayer) {
				trackers.slayer = now2;
				LumioApi.saveSoon();
			}
			questCost.pay();
		}
		if (activity == ProfitActivity.FISHING) {
			countCatch(client, now);
		}
		// Activity time: a short break (checking the inventory, walking to the next spot) still counts once the activity resumes while its panel
		// still shows; a break that hid the panel does not count, and the timer stands meanwhile.
		if (activity == ProfitActivity.DIANA) {
			// Diana's time is what lies between its actions no further apart than "Pause after": a pause never counts
			trackers.current().addTime(dev.tim1337.lumio.skyblock.SkyBlockFeatures.DIANA.takeProfitMillis());
			idleMillis = 0;
		} else if (activity.now()) {
			trackers.current().addTime(dt + idleMillis);
			idleMillis = 0;
		} else if (activity.engaged()) {
			idleMillis += dt;
		} else {
			idleMillis = 0;
		}
		// the session's profit over time, for the chart: recorded whatever the panel shows, even while it is hidden
		trackers.current().recordHistory(panel.mode());
		if (activity == ProfitActivity.SLAYER) {
			// mob coins: the purse rises a little while the quest is active and no menu is open (buying or selling does not count)
			long purse = SkyBlockArea.purse();
			boolean menuOpen = client.gui.screen() != null;
			if (purse >= 0 && lastPurse >= 0 && !menuOpen && activity.within(8000)) {
				long gained = purse - lastPurse;
				if (gained > 0 && gained <= 50_000L) {
					trackers.current().addCoins(gained);
				}
			}
			lastPurse = menuOpen ? -1 : purse;
		}
		int changesNow = trackers.changes();
		if (changesNow != trackers.savedChanges && now - lastSaveAsk > 15_000L) {
			trackers.savedChanges = changesNow;
			lastSaveAsk = now;
			ProfitData.changed();
			LumioApi.saveSoon();
		}
	}
}
