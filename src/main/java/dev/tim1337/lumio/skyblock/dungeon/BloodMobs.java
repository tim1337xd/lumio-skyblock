package dev.tim1337.lumio.skyblock.dungeon;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Which skulls belong to the blood room, by their texture hash (the end of the skin's address, which stays the same; the whole texture value carries a
 * time and does not): the Watcher's own, and his mobs'. The Watcher is found by his list; the blood camp follows his throws without the mob list
 * (it misses newer skins), which only keeps the blood mobs visible elsewhere. The lists are data in one resource file (NoammAddons, CC0, see CREDITS.md).
 */
public final class BloodMobs {
	private static final String DATA = "/assets/lumio-skyblock/skyblock/dungeon/blood-mob-textures.json";
	/** A mob must be this close to the Watcher, in blocks. */
	public static final double NEAR_WATCHER_BLOCKS = 20;

	private static Set<String> watcher;
	private static Set<String> mobs;

	private BloodMobs() {
	}

	/** @return whether a skull texture hash is one of the Watcher's */
	public static boolean watcher(String hash) {
		load();
		return watcher.contains(hash);
	}

	/** @return whether a skull texture hash is one of the blood mobs' */
	public static boolean mob(String hash) {
		load();
		return mobs.contains(hash);
	}

	/** @return whether a skull texture hash is the player's own Soulweaver skull, which flies to a mob and is never one of the Watcher's */
	public static boolean playersOwn(String hash) {
		return DungeonVisualRules.SOUL_WEAVER.equals(hash);
	}

	/**
	 * Why no mob is followed although the Blood room is open, in words for the debug log.
	 *
	 * @param watcherFound whether an entity wearing one of the Watcher's heads is there
	 * @param stands       the armor stands near him
	 * @param skulls       those wearing a player head
	 * @param waiting      the skull stands that wait away from him (by the walls) and have not been thrown
	 */
	public static String whyNothing(boolean watcherFound, int stands, int skulls, int waiting) {
		if (!watcherFound) {
			return "the Watcher was not found: no entity in sight wears one of his heads (his texture changed, or he is out of the loaded area)";
		}
		if (stands == 0) {
			return "no armor stand within " + (int) NEAR_WATCHER_BLOCKS + " blocks of the Watcher";
		}
		if (skulls == 0) {
			return stands + " armor stands near the Watcher, none wears a player head";
		}
		if (waiting == skulls) {
			return skulls + " skulls near the Watcher, all waiting away from him; none was put down within " + (int) BloodCamp.THROWN_FROM_BLOCKS
				+ " blocks of him and flew away";
		}
		return (skulls - waiting) + " skulls by the Watcher, none has flown away from him yet";
	}

	private static synchronized void load() {
		if (mobs != null) {
			return;
		}
		Set<String> readWatcher = new HashSet<>();
		Set<String> readMobs = new HashSet<>();
		try (InputStream in = BloodMobs.class.getResourceAsStream(DATA)) {
			if (in != null) {
				JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				root.getAsJsonArray("watcher").forEach(element -> readWatcher.add(element.getAsString()));
				for (JsonElement element : root.getAsJsonArray("mobs")) {
					readMobs.add(element.getAsString());
				}
			}
		} catch (Exception e) {
			Logs.warn("Could not read the blood mob textures", e);
		}
		watcher = Set.copyOf(readWatcher);
		mobs = Set.copyOf(readMobs);
	}
}
