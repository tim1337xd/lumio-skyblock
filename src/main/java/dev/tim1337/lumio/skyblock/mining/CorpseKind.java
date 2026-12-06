package dev.tim1337.lumio.skyblock.mining;

import java.util.Locale;

/**
 * A Glacite Mineshaft corpse's kind: the helmet its armor stand wears (by SkyBlock id), and its color. The same four names the server uses in the
 * "Frozen Corpses" widget and the loot line ("LAPIS CORPSE LOOT!").
 */
public enum CorpseKind {
	LAPIS("LAPIS_ARMOR_HELMET", 0x2F6BFF),
	TUNGSTEN("MINERAL_HELMET", 0xC8D2E0),
	UMBER("ARMOR_OF_YOG_HELMET", 0xFF8A2A),
	VANGUARD("VANGUARD_HELMET", 0x3AF2FF);

	private final String helmet;
	private final int rgb;

	CorpseKind(String helmet, int rgb) {
		this.helmet = helmet;
		this.rgb = rgb;
	}

	/** @return the SkyBlock id of the helmet its stand wears */
	public String helmet() {
		return helmet;
	}

	/** @return its color, 0xRRGGBB */
	public int rgb() {
		return rgb;
	}

	/** @return the name as the server writes it: "Vanguard" */
	public String title() {
		return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
	}

	/** @return the kind of a name such as "Lapis" or "LAPIS", or null */
	public static CorpseKind byTitle(String title) {
		for (CorpseKind kind : values()) {
			if (kind.name().equalsIgnoreCase(title.strip())) {
				return kind;
			}
		}
		return null;
	}

	/** @return the kind whose helmet has this SkyBlock id, or null */
	public static CorpseKind byHelmet(String id) {
		for (CorpseKind kind : values()) {
			if (kind.helmet.equals(id)) {
				return kind;
			}
		}
		return null;
	}
}
