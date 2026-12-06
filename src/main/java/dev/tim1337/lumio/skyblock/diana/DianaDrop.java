package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.util.Logs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The Diana drops the title, the panels, the Since counters, the overview and the party commands know, rare ones first (2026-11-28). Their
 * names come from {@code names.json} ({@link DianaNames}); what drops them, whether they are rare, their color and their base chances per
 * Griffin rarity from {@code drops.json}, where a chance stands only when its source was written after the Magic Find rework (SkyBlock 0.27.3, 17 Nov 2026).
 */
public enum DianaDrop {
	CHIMERA("chim"),
	DAEDALUS_STICK("stick"),
	MINOS_RELIC("relic"),
	SHIMMERING_WOOL(null),
	CROWN_OF_GREED(null),
	MANTI_CORE(null),
	FATEFUL_STINGER(null),
	BRAIN_FOOD(null),
	LOOTING_VII(null),
	BRAIDED_GRIFFIN_FEATHER(null),
	MYTHOLOGICAL_DYE(null),
	HILT_OF_REVELATIONS(null),
	CROCHET_TIGER_PLUSHIE(null),
	WASHED_UP_SOUVENIR(null),
	CRETAN_URN(null),
	DWARF_TURTLE_SHELMET(null),
	ANTIQUE_REMEDIES(null),
	MYTHOS_FRAGMENT(null),
	GRIFFIN_FEATHER(null);

	/** Where a drop comes from: one mob, any mob, or a burrow's treasure. */
	enum Source {
		MOB, ANY_MOB, BURROW
	}

	private static final String DATA = "/assets/lumio-skyblock/skyblock/diana/drops.json";
	private static final DianaDrop[] ALL = values();
	/** The name colors of what the loot panel lists beside the drops, by item id: the burrows' treasure and the mobs' shards. */
	private static final Map<String, Integer> OTHERS = new HashMap<>();
	/** The Griffin's rarities the chances are given for, in order. */
	static final int RARITIES = 6;

	private final String title;
	/** Its party command's word, without the prefix, or null. */
	private final String word;
	private Source source = Source.MOB;
	private DianaMob mob;
	private boolean rare;
	/** Its name color as 0xRRGGBB, or -1 without one in the data. */
	private int rgb = -1;
	/** The base chance in percent per Griffin rarity (-1 where the mob does not come then), or null while unconfirmed. */
	private double[] chances;

	static {
		try (InputStream in = DianaDrop.class.getResourceAsStream(DATA)) {
			if (in != null) {
				read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			}
		} catch (Exception e) {
			Logs.warn("The Diana drops could not be read", e);
		}
	}

	DianaDrop(String word) {
		this.title = DianaNames.drop(name());
		this.word = word;
	}

	/** Reads what drops each one, its color and chances: {"drops": {"CHIMERA": {"mob": .., "rare": .., "color": "RED", "chances": [6 numbers or null]}}}. */
	static void read(JsonObject root) {
		if (root.has("others") && root.get("others").isJsonObject()) {
			for (Map.Entry<String, JsonElement> other : root.getAsJsonObject("others").entrySet()) {
				OTHERS.put(other.getKey(), rgb(other.getValue()));
			}
		}
		if (!root.has("drops") || !root.get("drops").isJsonObject()) {
			return;
		}
		for (DianaDrop drop : ALL) {
			JsonElement entry = root.getAsJsonObject("drops").get(drop.name());
			if (entry == null || !entry.isJsonObject()) {
				continue;
			}
			JsonObject json = entry.getAsJsonObject();
			String mob = json.has("mob") ? json.get("mob").getAsString() : "";
			drop.source = "BURROW".equals(mob) ? Source.BURROW : "ANY".equals(mob) ? Source.ANY_MOB : Source.MOB;
			drop.mob = drop.source == Source.MOB ? mobNamed(mob) : null;
			drop.rare = json.has("rare") && json.get("rare").getAsBoolean();
			drop.rgb = rgb(json.get("color"));
			drop.chances = chances(json.get("chances"));
		}
	}

	/** @return a chat color of the game by its name ("LIGHT_PURPLE") as 0xRRGGBB, or -1 */
	private static int rgb(JsonElement name) {
		for (ChatFormatting format : ChatFormatting.values()) {
			if (name != null && format.name().equals(name.getAsString())) {
				TextColor color = TextColor.fromLegacyFormat(format);
				return color == null ? -1 : color.getValue();
			}
		}
		return -1;
	}

	private static DianaMob mobNamed(String id) {
		for (DianaMob mob : DianaMob.all()) {
			if (mob.name().equals(id)) {
				return mob;
			}
		}
		return null;
	}

	private static double[] chances(JsonElement element) {
		if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != RARITIES) {
			return null;
		}
		double[] chances = new double[RARITIES];
		for (int i = 0; i < RARITIES; i++) {
			JsonElement chance = element.getAsJsonArray().get(i);
			double value = chance == null || chance.isJsonNull() ? -1 : chance.getAsDouble();
			chances[i] = value > 100 ? -1 : value;
		}
		return chances;
	}

	public String title() {
		return title;
	}

	String word() {
		return word;
	}

	Source source() {
		return source;
	}

	/** @return the mob that drops it, or null for a burrow's treasure or a drop of any mob */
	DianaMob mob() {
		return mob;
	}

	boolean rare() {
		return rare;
	}

	/** @return its name color as 0xRRGGBB, as the game writes it, or -1 without one in the data ({@link DianaRarity#drop} shows it) */
	int rgb() {
		return rgb;
	}

	/** @return the name color of an item the loot panel lists beside the drops, as 0xRRGGBB, or -1 for one not in the data */
	static int otherRgb(String id) {
		return OTHERS.getOrDefault(id, -1);
	}

	/** @return the color an item's name is shown in: a Diana drop's own, the same everywhere, else the given one */
	public static int shownColor(String item, int otherwise) {
		DianaDrop drop = of(item);
		return drop == null ? otherwise : DianaRarity.drop(drop);
	}

	/** @return whether a base chance after the rework is known for it */
	boolean confirmed() {
		return chances != null;
	}

	/**
	 * @param rarity the Griffin's rarity, 0 (common) to 5 (mythic), or -1 when unknown
	 * @return the base chance in percent at that rarity, or -1 when unconfirmed, the mob does not come then, or the rarity is unknown
	 */
	double baseChance(int rarity) {
		return chances == null || rarity < 0 || rarity >= RARITIES ? -1 : chances[rarity];
	}

	/** @return whether its base chance differs between the Griffin's rarities */
	boolean chanceByRarity() {
		if (chances == null) {
			return false;
		}
		double first = -2;
		for (double chance : chances) {
			if (chance >= 0) {
				if (first > -2 && chance != first) {
					return true;
				}
				first = chance;
			}
		}
		return false;
	}

	/** @return whether a kill of this mob (or a burrow, for treasure) is a chance at this drop */
	boolean droppedBy(DianaMob killed) {
		return source == Source.ANY_MOB || source == Source.MOB && mob == killed;
	}

	/** @return the drop a drop line's item name stands for ("Chimera I" is the Chimera book), or null */
	public static DianaDrop of(String item) {
		for (DianaDrop drop : ALL) {
			if (item.equals(drop.title) || item.startsWith(drop.title + " ")) {
				return drop;
			}
		}
		return null;
	}

	static DianaDrop[] all() {
		return ALL;
	}
}
