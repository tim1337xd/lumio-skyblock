package dev.tim1337.lumio.skyblock.data;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SkyBlock's rarities with their colors: the one list every part of the add-on takes them from (2026-12-01). Each has the game's color, which
 * is what the server sends and what names and lore are recognized by, and the color Lumio's own panels and lines show: the game's color lifted
 * only in its perceptual lightness, just as far as {@link #LEAST_CONTRAST} on the dark glass asks for, so it keeps its hue and strength (Rare
 * stays blue, Epic purple); Epic alone also turns a little toward violet ({@link #EPIC_HUE_DEGREES}), since the game gives it Mythic's hue.
 * Over a bright scene the glass gets lighter; there the names carry a thin shadow instead of a paler color. The game's own tooltips and chat
 * keep the game's colors. Plain logic, tested without the game.
 */
public enum Rarity {
	COMMON("COMMON", 0xFFFFFF),
	UNCOMMON("UNCOMMON", 0x55FF55),
	RARE("RARE", 0x5555FF),
	EPIC("EPIC", 0xAA00AA, Rarity.EPIC_HUE_DEGREES),
	LEGENDARY("LEGENDARY", 0xFFAA00),
	MYTHIC("MYTHIC", 0xFF55FF),
	DIVINE("DIVINE", 0x55FFFF),
	/** Special and Very Special, which the game colors alike. */
	SPECIAL("SPECIAL", 0xFF5555),
	/** Ultimate and Admin, which the game colors alike. */
	ULTIMATE("ULTIMATE", 0xAA0000);

	/** The contrast every shown rarity color has at least on the dark glass: the meaning colors' rule (WCAG AA for text). */
	public static final double LEAST_CONTRAST = 4.5;
	/**
	 * The OKLCH hue Epic is shown at, in degrees (2026-12-01): the game gives Epic and Mythic the same hue (about 328), so lifted to the contrast
	 * Epic read close to Mythic's pink. At 310 it is still clearly purple, as violet as it gets with the game's chroma whole (any further the
	 * screen's blue runs out), and 18 degrees from Mythic and 35 from Rare.
	 */
	public static final double EPIC_HUE_DEGREES = 310;
	/** The rarities a pet or a drop's name can have, common to mythic, in the order of their place in a pet's price id ("ENDERMAN;4"). */
	private static final Rarity[] COMMON_TO_MYTHIC = {COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, MYTHIC};
	private static final int RGB = 0xFFFFFF;
	private static final int OPAQUE = 0xFF000000;
	/** Other colors shown as a name (a formatting color that is no rarity's), lifted once each; there are only a few. */
	private static final int MOST_OTHERS = 64;
	private static final Map<Integer, Integer> OTHERS = new ConcurrentHashMap<>();

	private final String tier;
	private final int gameRgb;
	private final int shownRgb;

	Rarity(String tier, int gameRgb) {
		this(tier, gameRgb, Double.NaN);
	}

	/** @param shownHue the OKLCH hue the shown color turns to, in degrees, or NaN to keep the game's */
	Rarity(String tier, int gameRgb, double shownHue) {
		this.tier = tier;
		this.gameRgb = gameRgb;
		this.shownRgb = Double.isNaN(shownHue)
			? TextContrast.lighten(gameRgb, LEAST_CONTRAST, TextContrast.DARK_BACKGROUND)
			: TextContrast.lighten(gameRgb, LEAST_CONTRAST, TextContrast.DARK_BACKGROUND, shownHue);
	}

	/** @return the rarity as SkyBlock writes it ("LEGENDARY") */
	public String tier() {
		return tier;
	}

	/** @return the game's color of the rarity, as 0xRRGGBB: what the server colors names and lore with */
	public int gameRgb() {
		return gameRgb;
	}

	/** @return the color Lumio's own panels and lines show the rarity in, as opaque 0xAARRGGBB */
	public int shown() {
		return OPAQUE | shownRgb;
	}

	/** @return the rarity's place among common to mythic (0 to 5), as a pet's price id counts it; -1 for the rarer ones */
	public int place() {
		for (int i = 0; i < COMMON_TO_MYTHIC.length; i++) {
			if (COMMON_TO_MYTHIC[i] == this) {
				return i;
			}
		}
		return -1;
	}

	/** @return the rarity of a place among common to mythic (0 to 5), or null */
	public static Rarity ofPlace(int place) {
		return place >= 0 && place < COMMON_TO_MYTHIC.length ? COMMON_TO_MYTHIC[place] : null;
	}

	/** @return the rarity whose game color this is (alpha ignored), or null; Special stands for Very Special and Ultimate for Admin */
	public static Rarity of(int argb) {
		int rgb = argb & RGB;
		for (Rarity rarity : values()) {
			if (rarity.gameRgb == rgb) {
				return rarity;
			}
		}
		return null;
	}

	/** @return the rarity whose shown color this is (alpha ignored), or null */
	public static Rarity ofShown(int argb) {
		int rgb = argb & RGB;
		for (Rarity rarity : values()) {
			if (rarity.shownRgb == rgb) {
				return rarity;
			}
		}
		return null;
	}

	/** @return the rarity as SkyBlock writes it ("EPIC", "very_special", "VERY SPECIAL"), or null when it is none */
	public static Rarity ofTier(String tier) {
		String wanted = tier == null ? "" : tier.strip().toUpperCase(Locale.ROOT).replace(' ', '_');
		return switch (wanted) {
			case "VERY_SPECIAL" -> SPECIAL;
			case "ADMIN" -> ULTIMATE;
			case "SUPREME" -> DIVINE;
			default -> {
				for (Rarity rarity : values()) {
					if (rarity.tier.equals(wanted)) {
						yield rarity;
					}
				}
				yield null;
			}
		};
	}

	/**
	 * @param argb a name's color as the game gives it (a rarity's, or another formatting color); its alpha is kept, none counts as opaque
	 * @return the color Lumio's own panels show that name in: the rarity's shown color, or any other color lifted the same way
	 */
	public static int shown(int argb) {
		int alpha = (argb & OPAQUE) == 0 ? OPAQUE : argb & OPAQUE;
		Rarity rarity = of(argb);
		if (rarity != null) {
			return alpha | rarity.shownRgb;
		}
		int rgb = argb & RGB;
		Integer lifted = OTHERS.get(rgb);
		if (lifted == null) {
			lifted = TextContrast.lighten(rgb, LEAST_CONTRAST, TextContrast.DARK_BACKGROUND);
			if (OTHERS.size() >= MOST_OTHERS) {
				OTHERS.clear();
			}
			OTHERS.put(rgb, lifted);
		}
		return alpha | lifted;
	}
}
