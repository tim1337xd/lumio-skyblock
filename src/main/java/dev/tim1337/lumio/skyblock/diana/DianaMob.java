package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;

/**
 * The mobs a Diana burrow can hold, in the order the Mobs panel lists them, the rare ones last. Their names come from the data file
 * ({@link DianaNames}), where the name-tag dump corrects them.
 */
public enum DianaMob {
	MINOS_HUNTER(false),
	SIAMESE_LYNX(false),
	MINOTAUR(false),
	GAIA_CONSTRUCT(false),
	MINOS_CHAMPION(false),
	CRETAN_BULL(false),
	HARPY(false),
	STRANDED_NYMPH(false),
	MINOS_INQUISITOR(true),
	SPHINX(true),
	MANTICORE(true),
	KING_MINOS(true);

	private static final DianaMob[] ALL = values();
	/** The dots of the Mobs panel: common mobs in one calm color, the rare ones warm, the rarest pink. */
	private static final int COMMON_RGB = 0x8E9BFF;
	private static final int RARE_RGB = SystemColors.ORANGE_RGB;
	private static final int RAREST_RGB = 0xFF5CD6;

	private final String title;
	private final boolean rare;

	DianaMob(boolean rare) {
		this.title = DianaNames.mob(name());
		this.rare = rare;
	}

	public String title() {
		return title;
	}

	/** @return whether the mob is one of the rare ones: highlighted, tagged, shared and marked on the panel */
	public boolean rare() {
		return rare;
	}

	/** @return the color of its dot on the panel */
	public int rgb() {
		return this == KING_MINOS ? RAREST_RGB : rare ? RARE_RGB : COMMON_RGB;
	}

	/** @return the mob of this exact name, or null */
	public static DianaMob byTitle(String title) {
		for (DianaMob mob : ALL) {
			if (mob.title.equals(title)) {
				return mob;
			}
		}
		return null;
	}

	/** @return the mob whose name a text contains (a name tag "Minos Inquisitor 28.4M❤"), the longest name first, or null */
	public static DianaMob in(String text) {
		DianaMob found = null;
		for (DianaMob mob : ALL) {
			if (text.contains(mob.title) && (found == null || mob.title.length() > found.title.length())) {
				found = mob;
			}
		}
		return found;
	}

	/**
	 * @return the rare mob a name tag names, or null: by its text alone, codes taken out ("[Lv290]  Empyrean Minos Inquisitor 80M/80M❤", any level,
	 *         variant word, health, Shuriken mark or color), never by how the mob under it looks
	 */
	public static DianaMob rareInTag(String tagText) {
		DianaMob mob = in(dev.tim1337.lumio.api.experimental.util.TextColors.noColors(tagText));
		return mob != null && mob.rare ? mob : null;
	}

	/** @return the mob whose name a text contains in any case, the longest name first, or null */
	public static DianaMob inAnyCase(String text) {
		String lower = text.toLowerCase(java.util.Locale.ROOT);
		DianaMob found = null;
		for (DianaMob mob : ALL) {
			if (lower.contains(mob.title.toLowerCase(java.util.Locale.ROOT)) && (found == null || mob.title.length() > found.title.length())) {
				found = mob;
			}
		}
		return found;
	}

	static DianaMob[] all() {
		return ALL;
	}
}
