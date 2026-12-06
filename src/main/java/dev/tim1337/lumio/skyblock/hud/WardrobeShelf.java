package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ModFiles;
import dev.tim1337.lumio.api.experimental.util.Threads;
import dev.tim1337.lumio.skyblock.data.DataFiles;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

/** Holds the wardrobe of the profile being played, a file for each profile, and reads and writes those files away from the game's thread. */
final class WardrobeShelf {
	private static final ExecutorService FILES = Threads.daemonExecutor("Lumio wardrobe");

	private static WardrobeBook book;
	private static String bookProfile;
	private static CompletableFuture<WardrobeBook> reading;

	private WardrobeShelf() {
	}

	/** @return the wardrobe of a profile: at once, and what its file kept joins it a moment later */
	static WardrobeBook book(String profile) {
		if (book == null || !java.util.Objects.equals(profile, bookProfile)) {
			book = new WardrobeBook();
			bookProfile = profile;
			Path file = ModFiles.file(WardrobeBook.fileName(profile));
			reading = CompletableFuture.supplyAsync(() -> read(file), FILES);
		}
		return book;
	}

	/** @return whether what a file kept has joined the wardrobe just now */
	static boolean arrived() {
		if (reading == null || !reading.isDone()) {
			return false;
		}
		WardrobeBook kept = reading.join();
		reading = null;
		if (kept == null) {
			return false;
		}
		book.adopt(kept);
		return true;
	}

	static WardrobeBook read(Path file) {
		return DataFiles.read(file, text -> WardrobeBook.fromJson(JsonParser.parseString(text).getAsJsonObject()));
	}

	/** Writes the wardrobe to its file, away from the game's thread. */
	static void save() {
		if (book == null) {
			return;
		}
		JsonObject root = book.toJson();
		Path file = ModFiles.file(WardrobeBook.fileName(bookProfile));
		FILES.execute(() -> write(file, new Gson().toJson(root)));
	}

	static void write(Path file, String text) {
		try {
			DataFiles.write(file, text);
		} catch (IOException e) {
			Logs.warn("Could not keep the wardrobe", e);
		}
	}
}
