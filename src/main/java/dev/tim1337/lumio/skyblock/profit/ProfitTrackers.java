package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitStore;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import com.google.gson.JsonObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * The trackers of one profit panel: its activity's, and for the slayer panel one per slayer; and how the profit store keeps them (today and all time,
 * the session stays in memory).
 */
final class ProfitTrackers {
	private final ProfitActivity activity;
	final ProfitTracker tracker = new ProfitTracker();

	/** For the slayer tracker: a separate tracker per slayer, and the slayer currently (or last) being done. */
	final Map<Slayer, ProfitTracker> slayers = new EnumMap<>(Slayer.class);
	Slayer slayer;

	/** @return the tracker currently receiving and displaying gains: the active slayer's for the slayer tracker, otherwise the activity's */
	ProfitTracker current() {
		if (activity != ProfitActivity.SLAYER || slayer == null) {
			return tracker;
		}
		return of(slayer);
	}

	/** The {@link #changes} last given to be saved. */
	int savedChanges = -1;

	ProfitTrackers(ProfitActivity activity) {
		this.activity = activity;
	}

	/**
	 * Clears all time of the activity and of every slayer, shown or not; today and the session go with it, as they would show more than all time
	 * otherwise.
	 */
	void clearAllTime() {
		tracker.clearAllTime();
		slayers.values().forEach(ProfitTracker::clearAllTime);
	}

	/** @return the tracker of a slayer */
	ProfitTracker of(Slayer kind) {
		return slayers.computeIfAbsent(kind, key -> new ProfitTracker());
	}

	/** @return a number that changes with everything counted, for saving */
	int changes() {
		int changesNow = tracker.changes();
		for (ProfitTracker each : slayers.values()) {
			changesNow = changesNow * 31 + each.changes();
		}
		return changesNow;
	}

	/** @return what this tracker counted, as the profit store keeps it: its own, and for the slayer tracker one per slayer */
	JsonObject counted() {
		JsonObject json = new JsonObject();
		json.add("profit", tracker.toJson());
		if (!slayers.isEmpty()) {
			JsonObject each = new JsonObject();
			slayers.forEach((kind, profit) -> each.add(kind.name(), profit.toJson()));
			json.add("slayers", each);
		}
		return json;
	}

	/** Takes counted values: in place of its own (null for none), or added to them. */
	void countedFrom(JsonObject json, boolean added) {
		JsonObject profit = json != null && json.get("profit") instanceof JsonObject found ? found : null;
		if (added) {
			tracker.addSaved(profit);
		} else {
			tracker.replaceSaved(profit);
			// the same trackers, so their session goes on
			slayers.values().forEach(each -> each.replaceSaved(null));
		}
		if (json != null && json.get("slayers") instanceof JsonObject each) {
			for (var entry : each.entrySet()) {
				try {
					ProfitTracker one = of(Slayer.valueOf(entry.getKey()));
					if (added) {
						one.addSaved(entry.getValue().getAsJsonObject());
					} else {
						one.replaceSaved(entry.getValue().getAsJsonObject());
					}
				} catch (RuntimeException ignored) {
					// a slayer this version does not know, or a broken entry: left out
				}
			}
		}
		savedChanges = -1;
	}

	/** This tracker's values in the profit store. */
	final ProfitStore.Part stored = new ProfitStore.Part() {
		@Override
		public JsonObject save() {
			return counted();
		}

		@Override
		public void load(JsonObject json) {
			countedFrom(json, false);
		}

		@Override
		public void merge(JsonObject json) {
			countedFrom(json, true);
		}
	};
}
