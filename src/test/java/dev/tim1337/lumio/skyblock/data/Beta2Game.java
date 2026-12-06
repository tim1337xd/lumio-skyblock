package dev.tim1337.lumio.skyblock.data;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Games of Beta 2 as its profit store lived through them, for replays: the tag's own store ({@link Beta2ProfitStore}), and around it what Beta 2's
 * {@code ProfitData}, a profit panel and the Powder Helper did with it, step by step: the settings file's copy (written while no profile was settled
 * and no marker there, taken back at the next start), a write at most every 15 seconds, asked for when a tracker changed, and the write at the end.
 * Ticks are 50 ms; the server's profile line arrives before the tick that hears it, as chat comes before the end of a tick.
 */
final class Beta2Game {
	static final String PANEL = "mining_profit";
	static final String POWDER = "powder_helper";
	private static final long TICK_MILLIS = 50L;
	private static final long WRITE_EVERY_MILLIS = 15_000L;
	private static final long SAVE_ASK_MILLIS = 15_000L;
	private static final long BETWEEN_STARTS_MILLIS = 600_000L;

	/** A tracker's all-time coins, as Beta 2's trackers kept them: replaced by a profile's values, added to by what was counted without one. */
	private static final class Tracker implements Beta2ProfitStore.Part {
		private final String key;
		long coins;
		int changes;
		int savedChanges;
		long lastAsk;

		Tracker(String key, int savedChanges) {
			this.key = key;
			this.savedChanges = savedChanges;
		}

		@Override
		public JsonObject save() {
			return Beta2Game.values(key, coins);
		}

		@Override
		public void load(JsonObject json) {
			coins = coinsOf(json, key);
			changes++;
			if (key.equals("profit")) {
				// the panel's countedFrom: asks for a write at its next tick
				savedChanges = -1;
			}
		}

		@Override
		public void merge(JsonObject json) {
			coins += coinsOf(json, key);
			changes++;
			if (key.equals("profit")) {
				savedChanges = -1;
			}
		}
	}

	private final Path folder;
	/** The panel's part of the settings file, kept from start to start. */
	private final JsonObject settings = new JsonObject();
	/** What really was counted, from Beta 1 on. */
	private long counted;

	private Beta2ProfitStore store;
	private Tracker panel;
	private Tracker powder;
	private long now = 1_000_000L;
	private boolean dirty;
	private long writtenAt;
	private boolean followed;
	private String followedName;
	private String profile;

	Beta2Game(Path folder) {
		this.folder = folder;
	}

	/** Beta 1 kept what the panel counted in the settings file alone. */
	Beta2Game fromBeta1(long coins) {
		settings.add("profit", lifetime(coins));
		counted += coins;
		return this;
	}

	/** The game starts and stands on the title screen for a tick: the store opens with no profile. */
	Beta2Game start() {
		now += BETWEEN_STARTS_MILLIS;
		store = new Beta2ProfitStore(folder);
		panel = new Tracker("profit", -1);
		powder = new Tracker("mithril", 0);
		// the settings file is loaded before the first tick
		if (settings.has("profit") && !marked()) {
			panel.coins = settings.getAsJsonObject("profit").getAsJsonObject("lifetime").get("coins").getAsLong();
			panel.changes++;
		}
		store.add(PANEL, new PanelPart());
		store.add(POWDER, powder);
		dirty = false;
		writtenAt = 0;
		followed = false;
		followedName = null;
		profile = null;
		tick(false);
		return this;
	}

	/** The panel's part takes "profit" as Beta 2's panel did. */
	private final class PanelPart implements Beta2ProfitStore.Part {
		@Override
		public JsonObject save() {
			JsonObject json = new JsonObject();
			json.add("profit", lifetime(panel.coins));
			return json;
		}

		@Override
		public void load(JsonObject json) {
			panel.load(json);
		}

		@Override
		public void merge(JsonObject json) {
			panel.merge(json);
		}
	}

	/** The server names the profile: the line comes before the next tick. */
	Beta2Game named(String id) {
		profile = id;
		return this;
	}

	/** In a world where the trackers count, for a tick. */
	Beta2Game join() {
		tick(true);
		return this;
	}

	/** The panel counts coins, and a tick passes in the world. */
	Beta2Game count(long coins) {
		panel.coins += coins;
		panel.changes++;
		counted += coins;
		tick(true);
		return this;
	}

	/** Time in the world. */
	Beta2Game stay(long millis) {
		for (long passed = 0; passed < millis; passed += TICK_MILLIS) {
			tick(true);
		}
		return this;
	}

	/** The game closes: the settings and what changed are written. */
	Beta2Game stop() {
		saveSettings();
		if (dirty || store.settled()) {
			dirty = false;
			store.save();
		}
		return this;
	}

	private void tick(boolean inWorld) {
		if (inWorld) {
			for (Tracker tracker : new Tracker[] {panel, powder}) {
				if (tracker.changes != tracker.savedChanges && now - tracker.lastAsk > SAVE_ASK_MILLIS) {
					tracker.savedChanges = tracker.changes;
					tracker.lastAsk = now;
					dirty = true;
					saveSettings();
				}
			}
		}
		if (!followed || !Objects.equals(profile, followedName)) {
			followed = true;
			followedName = profile;
			boolean settledBefore = store.settled();
			store.play(profile);
			if (store.settled() && !settledBefore) {
				saveSettings();
			}
		}
		if (dirty && now - writtenAt >= WRITE_EVERY_MILLIS) {
			dirty = false;
			writtenAt = now;
			store.save(store.collect());
		}
		now += TICK_MILLIS;
	}

	/** Beta 2's panel kept its counts in the settings file too while no profile was settled and the marker was not there. */
	private void saveSettings() {
		if (!store.settled() && !marked()) {
			settings.add("profit", lifetime(panel.coins));
		} else {
			settings.remove("profit");
		}
	}

	private boolean marked() {
		return Files.exists(folder.resolve("moved-from-settings.txt"));
	}

	/** @return the panel's part of the settings file as it is now */
	JsonObject settings() {
		return settings.deepCopy();
	}

	/** @return what was really counted */
	long counted() {
		return counted;
	}

	/** @return the panel's all-time coins the next version starts with: every profile's file, and what is left under no profile, added to the first */
	long carriedOn() {
		long total = 0;
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.filter(each -> each.getFileName().toString().endsWith(".json")).toList()) {
				JsonObject values = Beta2ProfitStore.read(file);
				if (values != null && values.get(PANEL) instanceof JsonObject part) {
					total += coinsOf(part, "profit");
				}
			}
		} catch (IOException e) {
			// no folder: nothing was written
		}
		return total;
	}

	private static JsonObject lifetime(long coins) {
		JsonObject bucket = new JsonObject();
		bucket.addProperty("coins", coins);
		JsonObject tracker = new JsonObject();
		tracker.add("lifetime", bucket);
		return tracker;
	}

	private static JsonObject values(String key, long coins) {
		JsonObject json = new JsonObject();
		json.add(key, lifetime(coins));
		return json;
	}

	private static long coinsOf(JsonObject json, String key) {
		if (json == null || !(json.get(key) instanceof JsonObject tracker) || !(tracker.get("lifetime") instanceof JsonObject bucket)) {
			return 0;
		}
		return bucket.get("coins").getAsLong();
	}
}
