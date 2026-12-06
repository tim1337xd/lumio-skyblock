package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.skyblock.data.TextContrast;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which Glacite Mineshaft the player is in, as the sidebar's date line names it at its end: "11/29/26 m45CD TOPA_1". Four letters for the kind of
 * shaft, an underscore, then its layout: 1 the original one, 2 the secondary one, C the crystal one (Hypixel's patch of 2025-10-16). FAIR_1 is the
 * Vanguard shaft, with its single corpse; LITT_L is Littlefoot's Den. Plain text, tested without the game.
 *
 * @param kind    the four letters, "TOPA"
 * @param variant the layout, "1", "2", "C" or "L"
 */
public record MineshaftCode(String kind, String variant) {
	/** The date line: a date, the server, the shaft's code last. */
	private static final Pattern LINE = Pattern.compile("^\\d{1,2}/\\d{1,2}/\\d{2,4}\\s+\\S+\\s+([A-Z]{4})_([A-Z0-9])$");
	/** The contrast the line's names keep on the dark chat, as the Diana names do; a darker color is lifted toward white, its hue kept. */
	static final double LEAST_CONTRAST = 5.0;
	/** The color of a shaft whose kind is not known, and of the word "Mineshaft" alone. */
	public static final int UNKNOWN_RGB = legacy(ChatFormatting.AQUA);
	/** Light silver, for Titanium. */
	private static final int TITANIUM_RGB = 0xE2E6EC;
	/** Periwinkle, for the Vanguard shaft: a color no gemstone has. */
	private static final int VANGUARD_RGB = 0x8FA8FF;
	/** Sand, for Littlefoot's Den. */
	private static final int LITTLEFOOT_RGB = 0xD8B48A;
	private static final String LITTLEFOOT = "LITT";

	/**
	 * A kind of shaft.
	 *
	 * @param name    its name for the player
	 * @param gameRgb its color in the game, 0xRRGGBB
	 * @param rgb     that color made readable on the dark chat
	 */
	record Kind(String name, int gameRgb, int rgb) {
		Kind(String name, int gameRgb) {
			this(name, gameRgb, TextContrast.readableOnDark(gameRgb, LEAST_CONTRAST));
		}
	}

	/** Each gemstone in the color Hypixel writes its name in; the ores of the Glacite Tunnels in their corpses' colors where they have one. */
	static final Map<String, Kind> KINDS = Map.ofEntries(
		gem("RUBY", "Ruby", ChatFormatting.RED), gem("AMBE", "Amber", ChatFormatting.GOLD), gem("SAPP", "Sapphire", ChatFormatting.AQUA),
		gem("JADE", "Jade", ChatFormatting.GREEN), gem("AMET", "Amethyst", ChatFormatting.DARK_PURPLE), gem("TOPA", "Topaz", ChatFormatting.YELLOW),
		gem("JASP", "Jasper", ChatFormatting.LIGHT_PURPLE), gem("OPAL", "Opal", ChatFormatting.WHITE), gem("AQUA", "Aquamarine", ChatFormatting.DARK_AQUA),
		gem("CITR", "Citrine", ChatFormatting.DARK_RED), gem("ONYX", "Onyx", ChatFormatting.DARK_GRAY), gem("PERI", "Peridot", ChatFormatting.DARK_GREEN),
		Map.entry("TITA", new Kind("Titanium", TITANIUM_RGB)), Map.entry("UMBE", new Kind("Umber", CorpseKind.UMBER.rgb())),
		Map.entry("TUNG", new Kind("Tungsten", CorpseKind.TUNGSTEN.rgb())), Map.entry("FAIR", new Kind("Vanguard", VANGUARD_RGB)),
		Map.entry(LITTLEFOOT, new Kind("Littlefoot's Den", LITTLEFOOT_RGB)));

	/** @return the shaft's code read from the sidebar's lines (plain text), or null where none names one */
	public static MineshaftCode of(List<String> sidebar) {
		for (String line : sidebar) {
			Matcher matcher = LINE.matcher(line.strip());
			if (matcher.find()) {
				return new MineshaftCode(matcher.group(1), matcher.group(2));
			}
		}
		return null;
	}

	/** @return the code as the server writes it, "TOPA_1": the key its corpse spots are kept under */
	public String id() {
		return kind + "_" + variant;
	}

	/** @return whether it is the Vanguard shaft, whose one corpse always lies at its one spot */
	public boolean vanguard() {
		return kind.equals("FAIR");
	}

	/** @return whether its kind is one of the known shafts */
	public boolean known() {
		return KINDS.containsKey(kind);
	}

	/** @return its name's color, 0xRRGGBB: its gemstone's or ore's, lifted where it would be too dark on the chat; {@link #UNKNOWN_RGB} for an unknown kind */
	public int rgb() {
		Kind known = KINDS.get(kind);
		return known != null ? known.rgb() : UNKNOWN_RGB;
	}

	/** @return its name for the player: "Topaz Mineshaft", "Topaz Mineshaft II", "Crystal Topaz Mineshaft", "Vanguard Mineshaft", "Littlefoot's Den" */
	public String displayName() {
		Kind known = KINDS.get(kind);
		if (kind.equals(LITTLEFOOT)) {
			return known.name();
		}
		String name = (known != null ? known.name() : kind.charAt(0) + kind.substring(1).toLowerCase(Locale.ROOT)) + " Mineshaft";
		return switch (variant) {
			case "2" -> name + " II";
			case "C" -> "Crystal " + name;
			default -> name;
		};
	}

	private static Map.Entry<String, Kind> gem(String kind, String name, ChatFormatting color) {
		return Map.entry(kind, new Kind(name, legacy(color)));
	}

	/** @return the color of one of the game's format codes, 0xRRGGBB */
	private static int legacy(ChatFormatting format) {
		return TextColor.fromLegacyFormat(format).getValue();
	}
}
