package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The note about Beta 2's doubling (2026-12-05): from build 90 to 158 (1.0.0-beta.2) what was counted while the SkyBlock profile was not named yet
 * was added again at game starts (the backup of {@code unknown.json} left behind, or the settings file's copy and {@code unknown.json} both read), so
 * all-time totals can be too high. They cannot be corrected; the note in What is new says so and where they are started clean. Nothing is reset here.
 * <p>
 * Whether a profile went through it is looked at once per game folder, at the first start of the store, before its cleanup removes what Beta 2 left:
 * the result is kept in {@value #FILE} beside the profit files until the note was seen. Replayed on Beta 2's own store, the signs it leaves are
 * neither complete nor free of false alarms ({@code Beta2DoublingTest}), so the note goes to everyone whose profit files were there before this
 * version, the players who come from Beta 2.
 */
public final class Beta2Doubling {
	/** The note, the one place of its wording. */
	public static final String NOTE = "Played Beta 2? A fault counted profit numbers again at every start of the game, so your all-time totals can be too "
		+ "high. They can't be corrected: \"Reset numbers\" (Profit page, at the end) starts them clean.";
	/** The file beside the profit files that keeps the result: {@code show <why>}, {@code none <why>} or {@code seen <why>}. */
	static final String FILE = "beta2-note.txt";
	private static final String SHOW = "show";
	private static final String NONE = "none";
	private static final String SEEN = "seen";
	private static final String UNKNOWN = ProfitStore.UNKNOWN + ".json";
	private static final String BACKUP = ".bak";
	private static final String MOVED_FROM_SETTINGS = "moved-from-settings.txt";
	/** What a count of a tracker is kept under; prices beside a count are no count. */
	private static final String ALL_TIME = "lifetime";
	private static final String PRICE = "price";

	/** What Beta 2 left in the folder, read before anything of it is cleaned up. */
	public enum Look {
		/** {@code unknown.json.bak} with counts beside the marker, without {@code unknown.json}: Beta 2 added it at every start since it arose. */
		LEFT_BACKUP,
		/** {@code unknown.json} with counts, the settings file's copy with counts, no marker: Beta 2 read and added both at every start. */
		SETTINGS_COPY,
		/** Profit files of an earlier version without either sign: played Beta 2 (or a build since), maybe without being hit. */
		FROM_BETA2,
		/** No profit files: a new player, or one from Beta 1, which kept no profit files and had no doubling. */
		NONE
	}

	/**
	 * Whether the note goes only to the players with a sign. The replay of Beta 2 finds false alarms and players hit without a sign (see the class
	 * comment), so it goes to everyone from Beta 2.
	 */
	static final boolean ONLY_WITH_SIGN = false;

	private Beta2Doubling() {
	}

	/** @return whether a look gets the note */
	static boolean shows(Look look) {
		return ONLY_WITH_SIGN ? look == Look.LEFT_BACKUP || look == Look.SETTINGS_COPY : look != Look.NONE;
	}

	/**
	 * Looks once per game folder, at the store's first start: what Beta 2 left, kept in {@value #FILE} before the store cleans up.
	 *
	 * @param settingsCopy whether the settings file still had a tracker's counts of before the store ({@link ProfitStore#settingsCopy})
	 * @return whether the note waits to be seen: at this first start when it is due, and at later ones until it was seen
	 */
	static boolean opened(Path folder, boolean settingsCopy) {
		Path kept = folder.resolve(FILE);
		if (Files.exists(kept)) {
			return state(kept).equals(SHOW);
		}
		Look look = look(folder, settingsCopy);
		boolean show = shows(look);
		write(kept, (show ? SHOW : NONE) + " " + look.name().toLowerCase(Locale.ROOT));
		return show;
	}

	/** The note was shown in What is new: it is not shown again. */
	static void seen(Path folder) {
		Path kept = folder.resolve(FILE);
		String before = read(kept);
		int space = before.indexOf(' ');
		write(kept, SEEN + (space > 0 ? before.substring(space) : ""));
	}

	/** @return what Beta 2 left in a profit folder; read only, nothing changes */
	static Look look(Path folder, boolean settingsCopy) {
		Path unknown = folder.resolve(UNKNOWN);
		Path backup = folder.resolve(UNKNOWN + BACKUP);
		boolean moved = Files.exists(folder.resolve(MOVED_FROM_SETTINGS));
		if (moved && !Files.exists(unknown) && holdsCounts(parse(backup))) {
			return Look.LEFT_BACKUP;
		}
		if (!moved && settingsCopy && (holdsCounts(parse(unknown)) || holdsCounts(parse(backup)))) {
			return Look.SETTINGS_COPY;
		}
		return anyProfitFile(folder) ? Look.FROM_BETA2 : Look.NONE;
	}

	/** @return whether values hold a count above nothing in an all-time part: what doubles when it is added again */
	static boolean holdsCounts(JsonElement values) {
		return holdsCounts(values, false);
	}

	private static boolean holdsCounts(JsonElement values, boolean allTime) {
		if (values instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!entry.getKey().equals(PRICE) && holdsCounts(entry.getValue(), allTime || entry.getKey().equals(ALL_TIME))) {
					return true;
				}
			}
			return false;
		}
		return allTime && values instanceof JsonPrimitive primitive && primitive.isNumber() && primitive.getAsDouble() != 0;
	}

	private static boolean anyProfitFile(Path folder) {
		if (!Files.isDirectory(folder)) {
			return false;
		}
		try (Stream<Path> files = Files.list(folder)) {
			return files.map(file -> file.getFileName().toString()).anyMatch(name -> name.endsWith(".json") || name.endsWith(".json" + BACKUP)
				|| name.equals(MOVED_FROM_SETTINGS));
		} catch (IOException e) {
			Logs.warn("Could not look into {}", folder.getFileName(), e);
			return false;
		}
	}

	private static JsonElement parse(Path file) {
		try {
			return Files.isRegularFile(file) ? JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)) : null;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static String state(Path kept) {
		String text = read(kept);
		int space = text.indexOf(' ');
		return space > 0 ? text.substring(0, space) : text;
	}

	private static String read(Path kept) {
		try {
			return Files.readString(kept, StandardCharsets.UTF_8).strip();
		} catch (IOException e) {
			return "";
		}
	}

	private static void write(Path kept, String text) {
		try {
			Files.createDirectories(kept.getParent());
			Files.writeString(kept, text + "\n", StandardCharsets.UTF_8);
		} catch (IOException e) {
			Logs.warn("Could not write {}", kept.getFileName(), e);
		}
	}
}
