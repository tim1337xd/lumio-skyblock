package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.util.HttpLimits;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;

import com.google.gson.JsonParser;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** The SkyBlock mayor and minister with their perks, from the public Hypixel API (no key needed), refreshed every twenty minutes while needed. */
public final class Mayor {
	private static volatile String line = "";
	private static volatile Set<String> perks = Set.of();
	private static volatile long askedAt;
	/** The year of the election that made this mayor, or -1 while unknown: one mayor's term, so it tells one term's events from the next. */
	private static volatile int year = -1;

	private Mayor() {
	}

	/** @return the perks and the year as the election data gave them, for the debug tools */
	public static String describe() {
		return "perks " + perks + ", year " + year + ", asked " + (askedAt == 0 ? "never" : (System.currentTimeMillis() - askedAt) / 1000 + " s ago");
	}

	/** @return the scoreboard line "Mayor: Aatrox · Diana", or empty while unknown */
	public static String line() {
		askIfOld();
		return line;
	}

	/** @return whether the mayor or minister has a perk with this name ("Slashed Pricing"); false while unknown */
	public static boolean hasPerk(String name) {
		askIfOld();
		return perks.contains(name.toLowerCase(Locale.ROOT));
	}

	/** @return the year of the election the current mayor won, or -1 while unknown */
	public static int year() {
		askIfOld();
		return year;
	}

	private static void askIfOld() {
		long now = System.currentTimeMillis();
		if (now - askedAt > 20 * 60_000L) {
			askedAt = now;
			Thread thread = new Thread(Mayor::fetch, "Lumio mayor");
			thread.setDaemon(true);
			thread.start();
		}
	}

	private static void fetch() {
		try {
			URI address = URI.create("https://api.hypixel.net/v2/resources/skyblock/election");
			HttpURLConnection connection = HostRedirects.get(address, Set.of(address.getHost()), open -> {
				open.setConnectTimeout(8000);
				open.setReadTimeout(15000);
				open.setRequestProperty("User-Agent", "Lumio (Minecraft mod)");
			});
			try (var reader = new InputStreamReader(HttpLimits.limited(connection.getInputStream(), HttpLimits.DATA_BYTES), StandardCharsets.UTF_8)) {
				var root = JsonParser.parseReader(reader).getAsJsonObject();
				var mayor = root.getAsJsonObject("mayor");
				String name = mayor.get("name").getAsString();
				Set<String> found = new HashSet<>();
				if (mayor.has("perks") && mayor.get("perks").isJsonArray()) {
					for (var perk : mayor.getAsJsonArray("perks")) {
						if (perk.isJsonObject() && perk.getAsJsonObject().has("name")) {
							found.add(perk.getAsJsonObject().get("name").getAsString().toLowerCase(Locale.ROOT));
						}
					}
				}
				String minister = "";
				if (mayor.has("minister") && mayor.get("minister").isJsonObject()) {
					var ministerJson = mayor.getAsJsonObject("minister");
					minister = ministerJson.has("name") ? ministerJson.get("name").getAsString() : "";
					// the minister has a single perk
					if (ministerJson.has("perk") && ministerJson.get("perk").isJsonObject() && ministerJson.getAsJsonObject("perk").has("name")) {
						found.add(ministerJson.getAsJsonObject("perk").get("name").getAsString().toLowerCase(Locale.ROOT));
					}
				}
				perks = Set.copyOf(found);
				if (mayor.has("election") && mayor.get("election").isJsonObject() && mayor.getAsJsonObject("election").has("year")) {
					year = mayor.getAsJsonObject("election").get("year").getAsInt();
				}
				line = "§fMayor: §d" + name + (minister.isEmpty() ? "" : " §8· §7" + minister);
			} finally {
				connection.disconnect();
			}
		} catch (Exception e) {
			// retry in a minute
			askedAt = System.currentTimeMillis() - 19 * 60_000L;
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PRICES, "Could not fetch the mayor: {}", e.toString());
			}
		}
	}
}
