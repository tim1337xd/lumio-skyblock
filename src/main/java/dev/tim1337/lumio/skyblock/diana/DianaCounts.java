package dev.tim1337.lumio.skyblock.diana;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * What was counted in one range (one Diana event, the session, all time): the mobs dug out, the burrows dug, the rare drops, the time spent
 * hunting, and the counters since the last rare thing. Plain data, saved as JSON; unit tested.
 */
final class DianaCounts {
	/**
	 * The "since" counters of the Since panel (2026-11-28: the full set the other trackers have, in our words): mobs since a rare mob, counted in
	 * every mob dug out; and kills of a mob since its rare drop of the player's own (a loot share does not set it back).
	 */
	enum Since {
		MOBS_SINCE_INQUISITOR("Mobs since Inquisitor", "mobs since the last Inquisitor", DianaMob.MINOS_INQUISITOR, null),
		INQUISITORS_SINCE_CHIMERA("Inquisitors since Chimera", "Inquisitors since the last Chimera", DianaMob.MINOS_INQUISITOR, DianaDrop.CHIMERA),
		MINOTAURS_SINCE_STICK("Minotaurs since Stick", "Minotaurs since the last Stick", DianaMob.MINOTAUR, DianaDrop.DAEDALUS_STICK),
		CHAMPIONS_SINCE_RELIC("Champions since Relic", "Champions since the last Relic", DianaMob.MINOS_CHAMPION, DianaDrop.MINOS_RELIC),
		MOBS_SINCE_SPHINX("Mobs since Sphinx", "mobs since the last Sphinx", DianaMob.SPHINX, null),
		SPHINXES_SINCE_BRAIN_FOOD("Sphinxes since Brain Food", "Sphinxes since the last Brain Food", DianaMob.SPHINX, DianaDrop.BRAIN_FOOD),
		SPHINXES_SINCE_LOOTING("Sphinxes since Looting VII", "Sphinxes since the last Looting VII", DianaMob.SPHINX, DianaDrop.LOOTING_VII),
		MOBS_SINCE_MANTICORE("Mobs since Manticore", "mobs since the last Manticore", DianaMob.MANTICORE, null),
		MANTICORES_SINCE_CORE("Manticores since Core", "Manticores since the last Manti-core", DianaMob.MANTICORE, DianaDrop.MANTI_CORE),
		MANTICORES_SINCE_STINGER("Manticores since Stinger", "Manticores since the last Stinger", DianaMob.MANTICORE, DianaDrop.FATEFUL_STINGER),
		MOBS_SINCE_KING("Mobs since King", "mobs since the last King Minos", DianaMob.KING_MINOS, null),
		KINGS_SINCE_WOOL("Kings since Wool", "Kings since the last Wool", DianaMob.KING_MINOS, DianaDrop.SHIMMERING_WOOL);

		final String label;
		/** How the party answer says it. */
		final String spoken;
		/** The rare mob it is about, and for a drop's counter the drop. */
		final DianaMob mob;
		final DianaDrop drop;

		Since(String label, String spoken, DianaMob mob, DianaDrop drop) {
			this.label = label;
			this.spoken = spoken;
			this.mob = mob;
			this.drop = drop;
		}
	}

	private static final int MOST_KEY = 32;
	/**
	 * The mark of a save whose loot share counters follow {@link LootShareRule}. A save without it (before 2026-12-01) counted every own kill into the
	 * loot share counters too ("Chimera" and "Chimera LS" both 6): its loot share "since" counters are set to 0 on loading, once, as no file tells
	 * which of those kills were loot shares; the player's own counters and the loot-shared drops stay.
	 */
	static final String SHARE_RULE_MARK = "ls_rule";
	private static final int SHARE_RULE = 1;
	private static final String CROWN_MILLIS = "crown_ms";
	private static final String CROWN_TIMED_COINS = "crown_timed_coins";
	/** The drops with a loot share counter: those of the Since rows whose mob is a rare one (SBO's six: Chimera, Wool, Core, Stinger, Brain Food, Looting VII). */
	private static final java.util.Set<DianaDrop> SHARE_COUNTED = shareCounted();
	/** The drops a back-to-back streak is kept for: those of the Since rows (the Stats panel's). */
	private static final java.util.Set<DianaDrop> STREAK_DROPS = streakDrops();

	final Map<DianaMob, Long> mobs = new EnumMap<>(DianaMob.class);
	final Map<DianaDrop, Long> drops = new EnumMap<>(DianaDrop.class);
	/** The mob rows of the Since counters; per drop: loot shares, kills of its mob (or burrows) since the last own one, the best Magic Find it came with. */
	final Map<Since, Long> since = new EnumMap<>(Since.class);
	final Map<DianaDrop, Long> lootShares = new EnumMap<>(DianaDrop.class);
	final Map<DianaDrop, Long> sinceDrop = new EnumMap<>(DianaDrop.class);
	/**
	 * Loot share kills apart from the player's own (2026-12-01, SBO's rule, {@link LootShareRule}): per rare mob, the kills of other players' mobs that
	 * gave him loot share; per drop of a rare mob's Since row, those kills since its last loot share (the Stats panel's "Chimera LS"). The player's own
	 * kills never count here, and these never in his own counters.
	 */
	final Map<DianaMob, Long> lootShareKills = new EnumMap<>(DianaMob.class);
	final Map<DianaDrop, Long> sinceShare = new EnumMap<>(DianaDrop.class);
	final Map<DianaDrop, Long> bestMagicFind = new EnumMap<>(DianaDrop.class);
	/**
	 * Back to back (2026-12-01, SBO's definition): how many of a rare mob came in a row, with no other mob of the player's between ("mobs since" was 0);
	 * how many times a drop of a Since row came on consecutive kills of its mob ("kills since" was 1, the kill that dropped it), the player's own
	 * and loot shares apart, neither breaking the other. 1 after a single one; read off the Since counters, so the panel and the streak agree.
	 */
	final Map<DianaMob, Long> mobStreak = new EnumMap<>(DianaMob.class);
	final Map<DianaDrop, Long> dropStreak = new EnumMap<>(DianaDrop.class);
	final Map<DianaDrop, Long> shareStreak = new EnumMap<>(DianaDrop.class);
	long burrows;
	long activeMillis;
	/** The coins the worn Crown of Avarice took in, read from the crown itself ({@link DianaCrownPanel}). */
	long crownCoins;
	/**
	 * The crown's own time: the part of the active time in which the crown was followed and could take coins in ({@link DianaStats#crownFills}); and the
	 * coins of {@link #crownCoins} gained in it. A save from before they were counted has neither: its coins stay, and the rate starts with the new ones.
	 */
	long crownMillis;
	long crownTimedCoins;
	/** For an event: its key (the mayor's election year) and when it was first counted; empty and 0 otherwise. */
	String key = "";
	long startedAt;
	/** What the last drop's own "since" counter stood at, read before it set it back (its title's "after 3 Inquisitors"); -1 when not counted. Not saved. */
	long lastDropSince = -1;

	/** A mob came out of a burrow: its count, the mobs since each rare mob, and the kills since each drop it can drop. */
	void mob(DianaMob mob) {
		Since own = mobRow(mob);
		if (own != null) {
			// read before this mob is counted: one of it before, and no other mob since
			boolean again = count(mob) > 0 && since(own) == 0;
			mobStreak.put(mob, again ? streakOf(mobStreak, mob) + 1 : 1L);
		}
		mobs.merge(mob, 1L, Long::sum);
		for (Since row : Since.values()) {
			if (row.drop == null) {
				if (row.mob == mob) {
					since.put(row, 0L);
				} else {
					since.merge(row, 1L, Long::sum);
				}
			}
		}
		for (DianaDrop drop : DianaDrop.all()) {
			if (drop.droppedBy(mob)) {
				sinceDrop.merge(drop, 1L, Long::sum);
			}
		}
	}

	/**
	 * Another player's rare mob died near the player and gave him loot share: counted apart from his own, with the kills since each of its drops'
	 * last loot share. His own mobs, counters and "since" stay as they are.
	 */
	void lootShareKill(DianaMob mob) {
		lootShareKills.merge(mob, 1L, Long::sum);
		for (DianaDrop drop : SHARE_COUNTED) {
			if (drop.droppedBy(mob)) {
				sinceShare.merge(drop, 1L, Long::sum);
			}
		}
	}

	/** @return whether a drop has a loot share counter: a drop of a rare mob's Since row */
	static boolean shareCounted(DianaDrop drop) {
		return SHARE_COUNTED.contains(drop);
	}

	private static java.util.Set<DianaDrop> shareCounted() {
		java.util.Set<DianaDrop> drops = java.util.EnumSet.noneOf(DianaDrop.class);
		for (Since row : Since.values()) {
			if (row.drop != null && row.mob.rare()) {
				drops.add(row.drop);
			}
		}
		return drops;
	}

	/** A burrow was dug: its count, and the burrows since each treasure. */
	void burrow() {
		burrows++;
		for (DianaDrop drop : DianaDrop.all()) {
			if (drop.source() == DianaDrop.Source.BURROW) {
				sinceDrop.merge(drop, 1L, Long::sum);
			}
		}
	}

	/**
	 * A drop: the player's own sets only his own "since" back and may be its best Magic Find; a loot share is counted apart and sets only its loot
	 * share "since" back.
	 *
	 * @param magicFind the Magic Find its drop line showed, or -1
	 */
	void drop(DianaDrop drop, boolean lootShare, int magicFind) {
		boolean counted = STREAK_DROPS.contains(drop);
		lastDropSince = lootShare ? (shareCounted(drop) ? sinceShare(drop) : -1) : sinceDrop(drop);
		if (lootShare) {
			if (counted) {
				// as the own streak, on the loot share counter: the loot share kill that dropped it is counted before it (LootShareRule), so it is
				// the one loot share kill since the last; a drop without that counter (Stick, Relic) has no loot share streak, as SBO's
				boolean again = shareCounted(drop) && lootShares(drop) > 0 && sinceShare(drop) == 1;
				shareStreak.put(drop, again ? streakOf(shareStreak, drop) + 1 : 1L);
			}
			lootShares.merge(drop, 1L, Long::sum);
			if (shareCounted(drop)) {
				sinceShare.put(drop, 0L);
			}
			return;
		}
		if (counted) {
			// its mob is counted when it is dug out, so the kill that dropped it is the one kill since the last
			boolean again = count(drop) > 0 && sinceDrop(drop) == 1;
			dropStreak.put(drop, again ? streakOf(dropStreak, drop) + 1 : 1L);
		}
		drops.merge(drop, 1L, Long::sum);
		sinceDrop.put(drop, 0L);
		if (magicFind >= 0) {
			bestMagicFind.merge(drop, (long) magicFind, Math::max);
		}
	}

	/** @return how many of this rare mob came in a row, the last one counted (1 for a single one), or 0 for one without a Since row or none yet */
	long streak(DianaMob mob) {
		return mobStreak.getOrDefault(mob, 0L);
	}

	/** @return how many times in a row this drop came on consecutive kills, the player's own or by loot share, or 0 */
	long streak(DianaDrop drop, boolean lootShare) {
		return (lootShare ? shareStreak : dropStreak).getOrDefault(drop, 0L);
	}

	/** @return the streak before this one; a save from before the streaks were kept counts its last one as a single one */
	private static <E extends Enum<E>> long streakOf(Map<E, Long> streaks, E key) {
		return Math.max(1L, streaks.getOrDefault(key, 1L));
	}

	/** @return the Since row of a rare mob's own counter ("Mobs since Inquisitor"), or null */
	private static Since mobRow(DianaMob mob) {
		for (Since row : Since.values()) {
			if (row.drop == null && row.mob == mob) {
				return row;
			}
		}
		return null;
	}

	private static java.util.Set<DianaDrop> streakDrops() {
		java.util.Set<DianaDrop> drops = java.util.EnumSet.noneOf(DianaDrop.class);
		for (Since row : Since.values()) {
			if (row.drop != null) {
				drops.add(row.drop);
			}
		}
		return drops;
	}

	/** @return how many chances at a drop there were: kills of its mob, of every mob, or burrows dug */
	long kills(DianaDrop drop) {
		return switch (drop.source()) {
			case MOB -> count(drop.mob());
			case ANY_MOB -> mobs();
			case BURROW -> burrows;
		};
	}

	long lootShares(DianaDrop drop) {
		return lootShares.getOrDefault(drop, 0L);
	}

	long sinceDrop(DianaDrop drop) {
		return sinceDrop.getOrDefault(drop, 0L);
	}

	/** @return loot share kills of a drop's mob since its last loot share */
	long sinceShare(DianaDrop drop) {
		return sinceShare.getOrDefault(drop, 0L);
	}

	/** @return the kills of other players' mobs of this kind that gave the player loot share */
	long lootShareKills(DianaMob mob) {
		return lootShareKills.getOrDefault(mob, 0L);
	}

	/** @return the best Magic Find the player's own drop came with, or -1 */
	long bestMagicFind(DianaDrop drop) {
		return bestMagicFind.getOrDefault(drop, -1L);
	}

	long mobs() {
		long total = 0;
		for (long count : mobs.values()) {
			total += count;
		}
		return total;
	}

	long count(DianaMob mob) {
		return mobs.getOrDefault(mob, 0L);
	}

	long count(DianaDrop drop) {
		return drops.getOrDefault(drop, 0L);
	}

	/** @return the mobs dug out since the last of this rare mob ("Mobs since Inquisitor"), or -1 for a mob without such a counter */
	long mobsSince(DianaMob mob) {
		Since row = mobRow(mob);
		return row == null ? -1 : since(row);
	}

	long since(Since which) {
		return which.drop != null ? sinceDrop(which.drop) : since.getOrDefault(which, 0L);
	}

	/** @return whether a Since row shows in this range: its mob came at least once */
	boolean met(Since which) {
		return count(which.mob) > 0;
	}

	/** @return the burrows per hour of hunting, or -1 before there is a minute of it */
	long burrowsPerHour() {
		return activeMillis < 60_000L ? -1 : Math.round(burrows / (activeMillis / 3_600_000.0));
	}

	boolean empty() {
		return burrows == 0 && mobs.isEmpty() && drops.isEmpty() && lootShares.isEmpty() && lootShareKills.isEmpty() && activeMillis == 0 && crownCoins == 0
			&& crownMillis == 0;
	}

	void clear() {
		mobs.clear();
		drops.clear();
		since.clear();
		lootShares.clear();
		sinceDrop.clear();
		lootShareKills.clear();
		sinceShare.clear();
		bestMagicFind.clear();
		mobStreak.clear();
		dropStreak.clear();
		shareStreak.clear();
		burrows = 0;
		activeMillis = 0;
		crownCoins = 0;
		crownMillis = 0;
		crownTimedCoins = 0;
	}

	JsonObject toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("burrows", burrows);
		json.addProperty("active_ms", activeMillis);
		if (crownCoins > 0) {
			json.addProperty("crown_coins", crownCoins);
		}
		if (crownMillis > 0 || crownTimedCoins > 0) {
			json.addProperty(CROWN_MILLIS, crownMillis);
			json.addProperty(CROWN_TIMED_COINS, crownTimedCoins);
		}
		if (!key.isEmpty()) {
			json.addProperty("key", key);
			json.addProperty("started", startedAt);
		}
		json.add("mobs", names(mobs));
		json.add("drops", names(drops));
		json.add("since", names(since));
		json.add("loot_shares", names(lootShares));
		json.add("since_drop", names(sinceDrop));
		json.add("ls_kills", names(lootShareKills));
		json.add("since_share", names(sinceShare));
		json.addProperty(SHARE_RULE_MARK, SHARE_RULE);
		json.add("best_mf", names(bestMagicFind));
		json.add("streak_mob", names(mobStreak));
		json.add("streak_drop", names(dropStreak));
		json.add("streak_share", names(shareStreak));
		return json;
	}

	/** @return the counts in the JSON; what it cannot read is left at 0 */
	static DianaCounts fromJson(JsonObject json) {
		DianaCounts counts = new DianaCounts();
		try {
			counts.burrows = Math.max(0, number(json, "burrows"));
			counts.activeMillis = Math.max(0, number(json, "active_ms"));
			counts.crownCoins = Math.max(0, number(json, "crown_coins"));
			if (json.has(CROWN_MILLIS) && json.has(CROWN_TIMED_COINS)) {
				// only together: the one without the other would make a wrong rate
				counts.crownMillis = Math.max(0, number(json, CROWN_MILLIS));
				counts.crownTimedCoins = Math.clamp(number(json, CROWN_TIMED_COINS), 0, counts.crownCoins);
			}
			String key = json.has("key") ? json.get("key").getAsString() : "";
			counts.key = key.length() > MOST_KEY ? key.substring(0, MOST_KEY) : key;
			counts.startedAt = Math.max(0, number(json, "started"));
			read(json, "mobs", DianaMob.class, counts.mobs);
			read(json, "drops", DianaDrop.class, counts.drops);
			read(json, "since", Since.class, counts.since);
			read(json, "loot_shares", DianaDrop.class, counts.lootShares);
			read(json, "since_drop", DianaDrop.class, counts.sinceDrop);
			if (number(json, SHARE_RULE_MARK) >= SHARE_RULE) {
				read(json, "ls_kills", DianaMob.class, counts.lootShareKills);
				read(json, "since_share", DianaDrop.class, counts.sinceShare);
				counts.sinceShare.keySet().retainAll(SHARE_COUNTED);
				// the loot share streak is read off those counters: one of before the rule goes on from a single one
				read(json, "streak_share", DianaDrop.class, counts.shareStreak);
			}
			// else a save from before the rule: its loot share "since" followed the own kills, so it starts at 0 (SHARE_RULE_MARK)
			read(json, "best_mf", DianaDrop.class, counts.bestMagicFind);
			// a save from before the streaks has none: each goes on from a single one
			read(json, "streak_mob", DianaMob.class, counts.mobStreak);
			read(json, "streak_drop", DianaDrop.class, counts.dropStreak);
			// the drop rows of the Since counters were kept with the mob rows before (2026-11-28): they go to their drops
			for (Since row : Since.values()) {
				Long old = row.drop == null ? null : counts.since.remove(row);
				if (old != null) {
					counts.sinceDrop.putIfAbsent(row.drop, old);
				}
			}
		} catch (RuntimeException e) {
			counts.clear();
		}
		return counts;
	}

	private static long number(JsonObject json, String name) {
		return json.has(name) && json.get(name).isJsonPrimitive() ? json.get(name).getAsLong() : 0;
	}

	private static <E extends Enum<E>> JsonObject names(Map<E, Long> map) {
		JsonObject json = new JsonObject();
		map.forEach((key, value) -> json.addProperty(key.name(), value));
		return json;
	}

	private static <E extends Enum<E>> void read(JsonObject json, String name, Class<E> type, Map<E, Long> into) {
		if (!json.has(name) || !json.get(name).isJsonObject()) {
			return;
		}
		for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject(name).entrySet()) {
			for (E value : type.getEnumConstants()) {
				if (value.name().equals(entry.getKey()) && entry.getValue().isJsonPrimitive()) {
					into.put(value, Math.max(0, entry.getValue().getAsLong()));
				}
			}
		}
	}

	/** Adds what another range counted to this one (what was counted before the profile was known); the "since" counters go on from the other's. */
	void merge(DianaCounts other) {
		burrows += other.burrows;
		activeMillis += other.activeMillis;
		crownCoins += other.crownCoins;
		crownMillis += other.crownMillis;
		crownTimedCoins += other.crownTimedCoins;
		other.mobs.forEach((mob, count) -> mobs.merge(mob, count, Long::sum));
		other.drops.forEach((drop, count) -> drops.merge(drop, count, Long::sum));
		other.since.forEach((which, count) -> since.merge(which, count, Long::sum));
		other.lootShares.forEach((drop, count) -> lootShares.merge(drop, count, Long::sum));
		other.sinceDrop.forEach((drop, count) -> sinceDrop.merge(drop, count, Long::sum));
		other.lootShareKills.forEach((mob, count) -> lootShareKills.merge(mob, count, Long::sum));
		other.sinceShare.forEach((drop, count) -> sinceShare.merge(drop, count, Long::sum));
		other.bestMagicFind.forEach((drop, found) -> bestMagicFind.merge(drop, found, Math::max));
		// the other's streaks are the newer ones, as its since counters go on
		mobStreak.putAll(other.mobStreak);
		dropStreak.putAll(other.dropStreak);
		shareStreak.putAll(other.shareStreak);
	}
}
