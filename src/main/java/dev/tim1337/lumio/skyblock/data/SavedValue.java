package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.function.Function;

/** Reads what a tracker saved, one value at a time, so a broken one costs only itself. */
public final class SavedValue {
	private SavedValue() {
	}

	/** @return a saved value, or the fallback when it is missing or broken */
	public static <T> T read(JsonObject json, String key, Function<JsonElement, T> as, T fallback) {
		JsonElement value = json.get(key);
		if (value == null) {
			return fallback;
		}
		try {
			return as.apply(value);
		} catch (RuntimeException e) {
			Logs.warn("Tracker: the saved value \"{}\" is broken and left out", key);
			return fallback;
		}
	}
}
