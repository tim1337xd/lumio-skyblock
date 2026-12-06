package dev.tim1337.lumio.skyblock.farming;

import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ModFiles;
import dev.tim1337.lumio.api.experimental.util.Threads;
import dev.tim1337.lumio.skyblock.data.DataFiles;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;

/**
 * The heads the pests of the Garden wear, learned from what the game shows: a stand that wears a head and has a pest's name tag over it shows that
 * head to be a pest's. The Garden sends a pest's name tag only near the player (about 25 blocks; on 2026-12-06 the client had eight head stands and
 * one name tag), its body much farther: by its head a far pest is known without its name tag. Kept in a file in the mod's folder (read and written
 * in the background, not part of shared configs), so a kind seen once is known from the start of the next game; nothing of it is ever sent.
 */
final class PestHeads {
	private static final String FILE = "skyblock-pest-heads.json";
	private static final String HEADS = "heads";
	/** Far more than the Garden's kinds of pests (about a dozen): a bound, should anything else ever be learned. */
	static final int MOST_HEADS = 64;
	private static final long MOST_FILE_BYTES = 64_000L;
	/** A head's texture id as {@link dev.tim1337.lumio.skyblock.data.SkullTextures} gives it: letters and digits, at most this long. */
	private static final int MOST_ID = 128;

	private static final ExecutorService WORKER = Threads.daemonExecutor("Lumio pest heads");

	private final Set<String> heads = new LinkedHashSet<>();
	private boolean loadStarted;

	/** @return whether a head's texture is one a pest was seen wearing */
	boolean known(String texture) {
		return !texture.isEmpty() && heads.contains(texture);
	}

	/** @return whether the texture is new (then it is to be saved); a head without a texture or past the bound is not learned */
	boolean learn(String texture) {
		return valid(texture) && heads.size() < MOST_HEADS && heads.add(texture);
	}

	/** Forgets every learned head (the game tests start from none). */
	void forget() {
		heads.clear();
	}

	int size() {
		return heads.size();
	}

	/** Reads the file once, in the background; what it holds is taken on the game's thread. */
	void load(Executor gameThread) {
		if (loadStarted) {
			return;
		}
		loadStarted = true;
		CompletableFuture.supplyAsync(() -> read(ModFiles.file(FILE)), WORKER).thenAcceptAsync(read -> {
			for (String texture : read) {
				learn(texture);
			}
		}, gameThread);
	}

	/** Writes the learned heads in the background. */
	void save() {
		String text = text(heads);
		WORKER.execute(() -> write(ModFiles.file(FILE), text));
	}

	static void write(Path file, String text) {
		try {
			DataFiles.write(file, text);
		} catch (IOException e) {
			Logs.warn("Could not write the learned pest heads", e);
		}
	}

	/** @return the heads a file holds, only those of a texture id's form; none without a file or with a broken one (kept beside it) */
	static Set<String> read(Path file) {
		Set<String> read = DataFiles.read(file, MOST_FILE_BYTES, PestHeads::parse);
		return read == null ? new LinkedHashSet<>() : read;
	}

	static Set<String> parse(String text) {
		Set<String> read = new LinkedHashSet<>();
		JsonObject root = JsonParser.parseString(text).getAsJsonObject();
		if (root.has(HEADS)) {
			for (JsonElement element : root.getAsJsonArray(HEADS)) {
				String texture = element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() ? element.getAsString() : "";
				if (valid(texture) && read.size() < MOST_HEADS) {
					read.add(texture);
				}
			}
		}
		return read;
	}

	static String text(Set<String> heads) {
		JsonArray array = new JsonArray();
		heads.forEach(array::add);
		JsonObject root = new JsonObject();
		root.add(HEADS, array);
		return root.toString();
	}

	/** @return whether a text has a texture id's form: 1 to {@link #MOST_ID} letters and digits */
	static boolean valid(String texture) {
		if (texture == null || texture.isEmpty() || texture.length() > MOST_ID) {
			return false;
		}
		for (int i = 0; i < texture.length(); i++) {
			char c = texture.charAt(i);
			if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z')) {
				return false;
			}
		}
		return true;
	}
}
