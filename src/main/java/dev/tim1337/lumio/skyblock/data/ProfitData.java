package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.experimental.ui.ResetNumbers;
import dev.tim1337.lumio.api.experimental.ui.WhatsNewNotes;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.ModFiles;
import dev.tim1337.lumio.api.experimental.util.Threads;

import com.google.gson.JsonObject;

import dev.tim1337.lumio.skyblock.SkyBlockAddon;

import net.minecraft.client.Minecraft;

import java.util.concurrent.ExecutorService;

/**
 * The profit trackers' store in the game: it follows the profile played, and writes what the trackers counted a little after it changed (on a
 * background thread, never on the game's) and when the game closes. See {@link ProfitStore} for where and how.
 */
public final class ProfitData {
	/** A change is written at the earliest this long after the last write. */
	private static final long WRITE_EVERY_MILLIS = 15_000L;
	private static final ProfitStore STORE = new ProfitStore(folder());
	private static final ExecutorService WRITER = Threads.daemonExecutor("Lumio profit store");
	private static boolean dirty;
	private static long writtenAt;
	/** Whether the store was opened: at the first tick, or as the profile is named. */
	private static boolean opened;

	private ProfitData() {
	}

	/** @return the store's folder in the mod's config folder; beside the working folder where there is no game (the unit tests, which write nothing) */
	private static java.nio.file.Path folder() {
		try {
			return ModFiles.dir().resolve(ProfitStore.FOLDER);
		} catch (RuntimeException | LinkageError e) {
			return java.nio.file.Path.of("config", "lumio", ProfitStore.FOLDER);
		}
	}

	public static ProfitStore store() {
		return STORE;
	}

	/** A tracker counted something, or was reset: written soon. */
	public static void changed() {
		dirty = true;
	}

	/** Whether a range was started over since the last write. */
	private static boolean startedOver;

	/** A tracker's range was started over: written in the next tick, the backup too, so it cannot come back at the next start of the game. */
	public static void startedOver() {
		dirty = true;
		startedOver = true;
	}

	/** Follows the profile from now on. */
	public static void register() {
		PlayedProfile.listen("profit store profile", (before, named) -> follow(named));
	}

	private static void follow(String named) {
		boolean first = !opened;
		opened = true;
		boolean settledBefore = STORE.settled();
		STORE.play(named);
		if (first && STORE.beta2Note()) {
			// in What is new until it was shown once; remembered beside the profit files
			WhatsNewNotes.show(SkyBlockAddon.ID, new WhatsNewNotes.Note(Beta2Doubling.NOTE, ResetNumbers.TITLE,
				() -> WRITER.execute(STORE::beta2NoteSeen)));
		}
		if (STORE.settled() && !settledBefore) {
			// the settings file no longer needs the values it kept until now
			LumioApi.saveSoon();
		}
	}

	/** A write that failed is tried again with the next one. */
	public static final FeatureGuard GUARD = FeatureGuard.shared("profit files").letGo(() -> dirty = true);

	/** Writes what changed; called every tick. */
	public static void tick(Minecraft client) {
		if (!opened) {
			follow(PlayedProfile.id());
		}
		long now = System.currentTimeMillis();
		if (startedOver || dirty && now - writtenAt >= WRITE_EVERY_MILLIS) {
			dirty = false;
			writtenAt = now;
			// collected on the game's thread, written on another
			JsonObject collected = STORE.collect();
			String profile = STORE.profile();
			boolean over = startedOver;
			startedOver = false;
			WRITER.execute(() -> {
				if (over) {
					STORE.saveStartedOver(profile, collected);
				} else {
					STORE.save(profile, collected);
				}
			});
		}
	}

	/** The game closes: what was counted is written now, on this thread, as a background write might not run any more. */
	public static void stopping() {
		if (dirty || STORE.settled() || STORE.keepsUnnamed()) {
			dirty = false;
			STORE.save();
			if (startedOver) {
				startedOver = false;
				STORE.save();
			}
		}
	}
}
