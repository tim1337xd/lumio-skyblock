package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.data.Rarity;

import java.util.HashSet;
import java.util.Set;

/**
 * The colors of the Diana names in the panels, titles and chat lines (2026-11-28, DianaPanels4.png): a mob and a drop each in the color SBO gives it
 * (values, no credit line; the drops' stand in {@code drops.json}), as {@link Rarity} shows it on Lumio's panels (2026-12-01: the game's colors,
 * only as much lighter as reading asks for). Up to 2026-12-04 a drop took its rarity from the item data: that has no "Looting VII" and lists the
 * shards under their attributes, so those were white. What has no color of its own is noted once in the debug log.
 */
final class DianaRarity {
	/** The game's rarity colors, common to mythic, from the one list. */
	static final int COMMON = Rarity.COMMON.gameRgb();
	static final int UNCOMMON = Rarity.UNCOMMON.gameRgb();
	static final int RARE = Rarity.RARE.gameRgb();
	static final int EPIC = Rarity.EPIC.gameRgb();
	static final int LEGENDARY = Rarity.LEGENDARY.gameRgb();
	static final int MYTHIC = Rarity.MYTHIC.gameRgb();
	/** The game's red, for the rarest mobs and drops, and the dark green of the common drops. */
	static final int RED = Rarity.SPECIAL.gameRgb();
	static final int DARK_GREEN = 0x00AA00;
	/**
	 * The colors of the loot panel's blocks, in the order of SBO's loot list (the user, 2026-12-04): green before blue. The order is SBO's
	 * (github.com/SkyblockOverhaul/SBO, Apache-2.0), credited in CREDITS.md.
	 */
	private static final int[] BLOCKS = {soft(RED), soft(MYTHIC), soft(EPIC), soft(LEGENDARY), soft(DARK_GREEN), soft(UNCOMMON), soft(RARE)};

	private static final int RGB = 0xFFFFFF;
	private static final String SHARD = " Shard";
	private static final String SHARD_ID = "SHARD_";
	private static final Set<String> UNKNOWN = new HashSet<>();

	private DianaRarity() {
	}

	/**
	 * @return a mob's name color, the values SBO gives them (2026-11-28, the user's choice): King Minos and Manticore red, the Inquisitor and the
	 *         Sphinx light purple, the Champion dark purple, the Minotaur gold, the others green; a tag color recorded later that differs is for the
	 *         user to decide
	 */
	static int mob(DianaMob mob) {
		return soft(switch (mob) {
			case KING_MINOS, MANTICORE -> RED;
			case MINOS_INQUISITOR, SPHINX -> MYTHIC;
			case MINOS_CHAMPION -> EPIC;
			case MINOTAUR -> LEGENDARY;
			default -> UNCOMMON;
		});
	}

	/** @return a drop's name color, the same in the loot panel, its title and its chat lines */
	static int drop(DianaDrop drop) {
		return soft(drop.rgb() >= 0 ? drop.rgb() : unknown(drop.title(), COMMON));
	}

	/** @return the name color of an item the loot panel lists beside the drops: the burrows' treasure, a mob's shard */
	static int item(String id, String name) {
		int rgb = DianaDrop.otherRgb(id);
		if (rgb >= 0) {
			return soft(rgb);
		}
		DianaMob mob = shardOf(name);
		if (mob == null) {
			return soft(unknown(name, COMMON));
		}
		// the shard under another id than the Bazaar's; one SBO does not list takes its mob's color
		rgb = DianaDrop.otherRgb(SHARD_ID + mob.name());
		return rgb >= 0 ? soft(rgb) : soft(unknown(name, mob(mob) & RGB));
	}

	/** @return the mob whose shard an item is, by its name, or null */
	static DianaMob shardOf(String name) {
		if (name != null && name.endsWith(SHARD)) {
			for (DianaMob mob : DianaMob.all()) {
				if (name.length() == mob.title().length() + SHARD.length() && name.startsWith(mob.title())) {
					return mob;
				}
			}
		}
		return null;
	}

	/** @return which block of the loot panel a name's color belongs to, the topmost 0; the last for any other color */
	static int block(int shownRgb) {
		for (int i = 0; i < BLOCKS.length; i++) {
			if (BLOCKS[i] == shownRgb) {
				return i;
			}
		}
		return BLOCKS.length;
	}

	/** Notes a name without a color of its own, once, so that a new drop does not stay in the wrong one unseen. @return the color it has until then */
	private static int unknown(String name, int until) {
		if (DebugHooks.ACTIVE) {
			if (UNKNOWN.add(String.valueOf(name))) {
				DebugHooks.log(SkyBlockDebug.DIANA, "Diana drop without a color (drops.json): " + name);
			}
		}
		return until;
	}

	/** @return a game color as the panels show it ({@link Rarity#shown(int)}): readable on the dark glass, its hue and strength kept; opaque */
	static int soft(int rgb) {
		return Rarity.shown(0xFF000000 | rgb);
	}
}
