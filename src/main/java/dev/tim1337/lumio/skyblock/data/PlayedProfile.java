package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.TextColors;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The SkyBlock profile being played, as the server names it after every change of server ("Profile ID: ..."): the one place that keeps it. Everything
 * that is kept per profile asks here, and whoever holds a profile's values hears of another one at once, before anything else reads that line.
 * On the game's thread only.
 */
public final class PlayedProfile {
	/** Hears that the server named a profile for the first time, or another one than before; not the same one again after a warp. */
	@FunctionalInterface
	public interface Listener {
		/**
		 * @param before the profile until now, null when none was known
		 * @param named  the profile played now, which {@link #id()} answers already
		 */
		void changed(String before, String named);
	}

	private record Listening(String name, Listener listener) {
	}

	private static final List<Listening> LISTENERS = new ArrayList<>();
	private static String id;

	private PlayedProfile() {
	}

	/** @return the id of the profile played, in lower case; null until the server named one */
	public static String id() {
		return id;
	}

	/** @param name who listens, for the log when it fails: the others hear of the profile all the same */
	public static void listen(String name, Listener listener) {
		LISTENERS.add(new Listening(name, listener));
	}

	/** @return the id of the profile a server line names, colors and all, or null when it names none */
	public static String namedBy(String line) {
		return StorageStore.profileOf(TextColors.noColors(line));
	}

	/** Called with every message of the server, before the other readers. */
	public static void onMessage(Component message) {
		String named = namedBy(message.getString());
		if (named == null || named.equals(id)) {
			return;
		}
		String before = id;
		id = named;
		for (Listening each : LISTENERS) {
			ChatGuard.read(each.name(), () -> each.listener().changed(before, named));
		}
	}
}
