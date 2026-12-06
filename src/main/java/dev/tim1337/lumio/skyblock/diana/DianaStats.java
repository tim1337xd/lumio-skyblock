package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.data.ProfitStore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The Diana trackers' numbers: the current event (one Mythological Ritual, told apart by the year of the mayor's election), the session and all time,
 * and the past events. Only counts what it is told; the time is what lies between two actions of the ritual no further apart than "Pause after"
 * (2026-11-28), so a pause never counts. Kept per profile in the profit trackers' file. Plain logic, unit tested.
 */
final class DianaStats implements ProfitStore.Part {
	/** Which range the panels and the party answers count. */
	enum Scope {
		EVENT("This event", "this event"), SESSION("Session", "this session"), LIFETIME("All time", "all time");

		final String title;
		/** As a sentence names it: "Diana numbers of this session". */
		final String spoken;

		Scope(String title, String spoken) {
			this.title = title;
			this.spoken = spoken;
		}
	}

	/** At most this many past events are kept, the oldest going first. */
	static final int MOST_PAST = 40;
	/** "Pause after" as it ships: a minute. */
	static final long DEFAULT_PAUSE_MILLIS = 60_000L;

	private DianaCounts event = new DianaCounts();
	private final DianaCounts session = new DianaCounts();
	private DianaCounts lifetime = new DianaCounts();
	private final List<DianaCounts> past = new ArrayList<>();
	private long lastAction;
	/** "Pause after", as the last tick had it; the time counted for the profit panel that it has not taken yet. */
	private long pauseMillis = DEFAULT_PAUSE_MILLIS;
	private long profitMillis;
	/** Since when the crown's own time runs, or 0 while it stands; and what of it ended since the last action, waiting for the next one. */
	private long crownFrom;
	private long crownWaiting;
	/** Which kills and drop lines are loot shares; the kills it found, reused. */
	private final LootShareRule shares = new LootShareRule();
	private final List<DianaMob> sharedKills = new ArrayList<>();
	private int lastMagicFind = -1;
	private long lastMagicFindAt;
	private int changes;

	DianaCounts counts(Scope scope) {
		return switch (scope) {
			case EVENT -> event;
			case SESSION -> session;
			case LIFETIME -> lifetime;
		};
	}

	/** @return the past events, the newest first */
	List<DianaCounts> past() {
		return past;
	}

	/**
	 * The event now: when its key is another than the current event's, that one becomes a past event (if anything was counted in it) and a new
	 * one starts.
	 *
	 * @param key the year of the mayor's election, or empty while unknown (nothing changes then)
	 */
	void event(String key, long now) {
		if (key.isEmpty() || key.equals(event.key)) {
			return;
		}
		if (!event.empty()) {
			past.addFirst(event);
			while (past.size() > MOST_PAST) {
				past.removeLast();
			}
		}
		event = new DianaCounts();
		event.key = key;
		event.startedAt = now;
		changes++;
	}

	void mob(DianaMob mob, long now) {
		for (DianaCounts counts : all()) {
			counts.mob(mob);
		}
		acted(now);
	}

	void burrow(long now) {
		for (DianaCounts counts : all()) {
			counts.burrow();
		}
		acted(now);
	}

	/**
	 * A drop of the ritual: counted in every range, the player's own and loot shares apart.
	 *
	 * @param magicFind the Magic Find its drop line showed, or -1; the latest one stands for the player's Magic Find now
	 */
	void drop(DianaDrop drop, boolean lootShare, int magicFind, long now) {
		for (DianaCounts counts : all()) {
			counts.drop(drop, lootShare, magicFind);
		}
		if (magicFind >= 0 && !lootShare) {
			lastMagicFind = magicFind;
			lastMagicFindAt = now;
		}
		acted(now);
	}

	/**
	 * Coins the worn Crown of Avarice took in, counted in every range. Not an action of its own: the coins come with a dig or a kill, which counted
	 * already, so the active time stays the hunt's.
	 *
	 * @param timed whether they were gained in the crown's own time; only those go into its rate
	 */
	void crown(long coins, boolean timed) {
		if (coins <= 0) {
			return;
		}
		for (DianaCounts counts : all()) {
			counts.crownCoins += coins;
			if (timed) {
				counts.crownTimedCoins += coins;
			}
		}
		changes++;
	}

	/**
	 * Whether the worn crown takes coins in now, told every tick: while it does, the active time is the crown's own time too. Of the time between two
	 * actions exactly the part with the crown counts, and like the active time only once the next action came before a pause.
	 */
	void crownFills(boolean fills, long now) {
		if (fills == crownFrom > 0) {
			return;
		}
		crownWaiting += crownSinceAction(now);
		crownFrom = fills ? now : 0L;
	}

	/** @return how long the crown's own time has run since the last action, without what waits; 0 while it stands or the hunt is paused */
	private long crownSinceAction(long now) {
		return crownFrom == 0 || lastAction == 0 ? 0L : Math.max(0L, now - Math.max(crownFrom, lastAction));
	}

	/**
	 * A drop line of the ritual ("RARE DROP! Enchanted Book (Chimera I) (+254 ✯ Magic Find)"): a loot share when the server's loot share line came
	 * just before it ({@link LootShareRule}), else the player's own; counted as that one kind only.
	 *
	 * @return whether it was a loot share
	 */
	boolean dropLine(DianaDrop drop, int magicFind, long now) {
		boolean lootShare = shares.shared(drop, now);
		if (lootShare && DianaCounts.shareCounted(drop) && shares.droppedBy(drop.mob(), now)) {
			// the kill that dropped it counts before the drop sets its counter back, whenever its death is read
			lootShareKill(drop.mob(), now);
		}
		drop(drop, lootShare, magicFind, now);
		return lootShare;
	}

	/** The server's line "LOOT SHARE You received loot for assisting …!": a rare mob that died just before it was a loot share kill. */
	void lootShareLine(long now) {
		sharedKills.clear();
		shares.line(now, sharedKills);
		for (DianaMob mob : sharedKills) {
			lootShareKill(mob, now);
		}
	}

	/** A rare mob of the ritual died near the player: a loot share kill when the loot share line comes within two seconds of it. */
	void rareMobDied(DianaMob mob, long now) {
		if (shares.died(mob, now)) {
			lootShareKill(mob, now);
		}
	}

	private void lootShareKill(DianaMob mob, long now) {
		for (DianaCounts counts : all()) {
			counts.lootShareKill(mob);
		}
		acted(now);
	}

	/** Leaving the ritual: no loot share line or death waits any more. */
	void leave() {
		shares.clear();
	}

	/**
	 * @return how many of this rare mob came back to back, the last one counted (1 for a single one): all time, whose Since counters go back to
	 *         the last one whenever it was (an event's start from the first of the event), and which is saved, so a streak goes on after a restart
	 */
	long streak(DianaMob mob) {
		return lifetime.streak(mob);
	}

	/** @return how many times in a row this drop came on consecutive kills of its mob, the player's own or by loot share, all time */
	long streak(DianaDrop drop, boolean lootShare) {
		return lifetime.streak(drop, lootShare);
	}

	/** @return the kills of its kind up to the last drop since the one before it, all time ("after 3 Inquisitors"), or -1 when not counted */
	long lastDropSince() {
		return lifetime.lastDropSince;
	}

	/** @return the Magic Find of the player's latest Diana drop line, or -1 when none came yet: the client cannot read it otherwise */
	int lastMagicFind() {
		return lastMagicFind;
	}

	/** @return when that drop line came, or 0 */
	long lastMagicFindAt() {
		return lastMagicFindAt;
	}

	/**
	 * An action of the ritual (a spade use, a dig, a hit on or from a mob, a warp with the warp key): the time since the one before counts, when it
	 * was no longer than "Pause after" and the player stayed in the ritual (2026-11-28). So a pause, and the seconds stood still before it, never
	 * count: the rates are the same before and after it, and the first action after it resumes.
	 */
	void acted(long now) {
		long gap = now - lastAction;
		if (lastAction > 0 && gap > 0 && gap <= pauseMillis) {
			event.activeMillis += gap;
			session.activeMillis += gap;
			lifetime.activeMillis += gap;
			profitMillis += gap;
			long crown = Math.min(gap, crownWaiting + crownSinceAction(now));
			event.crownMillis += crown;
			session.crownMillis += crown;
			lifetime.crownMillis += crown;
		}
		crownWaiting = 0;
		lastAction = now;
		changes++;
	}

	/**
	 * Every tick: out of the ritual, or past "Pause after" since the last action, the time is paused; the next action starts it again.
	 *
	 * @param hunting     whether Diana is active (the Hub, the ritual, a spade in the inventory)
	 * @param pauseMillis after how long without an action everything pauses
	 */
	void tick(long now, boolean hunting, long pauseMillis) {
		this.pauseMillis = pauseMillis;
		if (lastAction > 0 && (!hunting || now - lastAction > pauseMillis)) {
			lastAction = 0;
			changes++;
		}
	}

	/** @return whether the time is paused now: no action within "Pause after" */
	boolean paused() {
		return lastAction == 0;
	}

	/** @return the time counted since the profit panel last asked, for its own clock */
	long takeProfitMillis() {
		long taken = profitMillis;
		profitMillis = 0;
		return taken;
	}

	/** @return whether the player hunted within the time given: a burrow, a mob or a spade use */
	boolean actedWithin(long now, long millis) {
		return lastAction != 0 && now - lastAction <= millis;
	}

	/**
	 * Starts one range over; the others and the past events stay. The event keeps its year and its start, so it goes on as the same event: the next tick
	 * or start makes no new one of it, and the profit tracker's range since that start goes on too.
	 */
	void reset(Scope scope) {
		counts(scope).clear();
		changes++;
	}

	/** @return a number that changes whenever something was counted, so the panels and the store know when to look again */
	int changes() {
		return changes;
	}

	private DianaCounts[] all() {
		return new DianaCounts[] {event, session, lifetime};
	}

	// ------------------------------------------------------------------------------------------------ the store

	@Override
	public JsonObject save() {
		JsonObject json = new JsonObject();
		json.add("event", event.toJson());
		json.add("lifetime", lifetime.toJson());
		JsonArray list = new JsonArray();
		for (DianaCounts counts : past) {
			list.add(counts.toJson());
		}
		json.add("past", list);
		return json;
	}

	@Override
	public void load(JsonObject json) {
		past.clear();
		if (json == null) {
			event = new DianaCounts();
			lifetime = new DianaCounts();
			changes++;
			return;
		}
		event = json.has("event") && json.get("event").isJsonObject() ? DianaCounts.fromJson(json.getAsJsonObject("event")) : new DianaCounts();
		lifetime = json.has("lifetime") && json.get("lifetime").isJsonObject() ? DianaCounts.fromJson(json.getAsJsonObject("lifetime")) : new DianaCounts();
		if (json.has("past") && json.get("past").isJsonArray()) {
			for (JsonElement element : json.getAsJsonArray("past")) {
				if (element.isJsonObject() && past.size() < MOST_PAST) {
					past.add(DianaCounts.fromJson(element.getAsJsonObject()));
				}
			}
		}
		changes++;
	}

	@Override
	public void merge(JsonObject json) {
		if (json == null) {
			return;
		}
		if (json.has("lifetime") && json.get("lifetime").isJsonObject()) {
			lifetime.merge(DianaCounts.fromJson(json.getAsJsonObject("lifetime")));
		}
		if (json.has("event") && json.get("event").isJsonObject()) {
			DianaCounts before = DianaCounts.fromJson(json.getAsJsonObject("event"));
			if (before.key.equals(event.key) || event.key.isEmpty()) {
				if (event.key.isEmpty()) {
					event.key = before.key;
					event.startedAt = before.startedAt;
				}
				event.merge(before);
			}
		}
		changes++;
	}
}
