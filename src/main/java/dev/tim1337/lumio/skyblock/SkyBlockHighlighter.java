package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.api.EntityHighlighter;
import dev.tim1337.lumio.skyblock.dungeon.DungeonHighlightsFeature;
import dev.tim1337.lumio.skyblock.world.MobOutlines;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * The SkyBlock outlines: corpses of the Glacite Mineshafts (after the player has seen them, the game's own outline: the one exception that shows
 * through walls), the Tarantula's egg sacs, and the minibosses, the boss and the drops of the own slayer quest, in this order; a rare sea creature of
 * someone else nearby, when the fishing alerts are set to mark it; the pests of the Garden for the Pest highlight, the Diana rare mobs, the dungeon's
 * highlights and the next blazes to shoot in Higher or Lower. Every outline but the corpses' is Lumio's own: drawn with the entity in each frame the game
 * draws it, hidden by anything in front of it pixel by pixel, never through walls; no sight check decides it. A mob loses its outline in the frame it
 * dies (health zero, death animation) or goes, whatever feature outlined it: the features only look for their mobs every few ticks.
 */
final class SkyBlockHighlighter implements EntityHighlighter {
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	/**
	 * The width of the outlines that had the game's glow (egg sacs, slayer minibosses, the boss and its drops) and of a sea creature the fishing alerts
	 * mark, in screen pixels: about as thick as the game's glowing outline, which shows through walls; Lumio's never does.
	 */
	private static final float THIN_OUTLINE_PIXELS = 2f;

	@Override
	public boolean glows(Entity entity) {
		return (SkyBlockFeatures.CORPSES.glows(entity) || SkyBlockFeatures.SLAYER_HELPERS.tarantula().glows(entity) || SkyBlockFeatures.MINIBOSSES.glows(entity)
			|| SkyBlockFeatures.DUNGEON_HIGHLIGHTS.glows(entity) || SkyBlockFeatures.DUNGEON_THORN.glows(entity) || SkyBlockFeatures.DUNGEON_LIVID.glows(entity)
			|| SkyBlockFeatures.FISHING_ALERTS.glows(entity) || SkyBlockFeatures.PEST_HIGHLIGHT.glows(entity) || SkyBlockFeatures.DIANA_RARE_MOBS.glows(entity)
			|| SkyBlockFeatures.DUNGEON_PUZZLES.glows(entity))
			&& MobOutlines.shows(entity) && hasModel(entity);
	}

	/**
	 * @return whether there is anything to outline: no invisible mob or helper ever is, only a stand that is invisible itself but wears what is seen, as an egg sac or a corpse does
	 */
	private static boolean hasModel(Entity entity) {
		if (!entity.isInvisible()) {
			return true;
		}
		if (entity instanceof ArmorStand stand) {
			for (EquipmentSlot slot : WORN) {
				if (!stand.getItemBySlot(slot).isEmpty()) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Every outline but the corpses' is Lumio's own, never through walls: the dungeon's as wide as the Highlights page sets, the others as their
	 * features set or about as thick as the game's glow. The corpses keep the game's glow, which shows through walls (their rule).
	 */
	@Override
	public float outlineWidth(Entity entity) {
		if (SkyBlockFeatures.CORPSES.glows(entity)) {
			return 0f;
		}
		if (SkyBlockFeatures.DUNGEON_PUZZLES.glows(entity)) {
			// Lumio's own outline: drawn only where the blaze is seen, never through walls (as the legit NoammAddons draws its blaze outlines)
			return SkyBlockFeatures.DUNGEON_PUZZLES.outlineWidth();
		}
		if (SkyBlockFeatures.PEST_HIGHLIGHT.glows(entity)) {
			// Lumio's own outline: drawn only where the pest is seen, never through walls or crops
			return SkyBlockFeatures.PEST_HIGHLIGHT.lineWidth();
		}
		if (SkyBlockFeatures.FISHING_ALERTS.glows(entity)) {
			// Lumio's own outline: drawn only where the creature is seen, never through walls
			return THIN_OUTLINE_PIXELS;
		}
		if (SkyBlockFeatures.DIANA_RARE_MOBS.glows(entity)) {
			// Lumio's own outline, as the dungeon's starred mobs: only where the rare mob is seen, never through walls
			return SkyBlockFeatures.DIANA_RARE_MOBS.lineWidth();
		}
		if (dungeonOutline(entity)) {
			return SkyBlockFeatures.DUNGEON_HIGHLIGHTS.lineWidth();
		}
		// the egg sacs, the slayer minibosses, the boss and its drops: about the game's glow, but hidden by the world
		return THIN_OUTLINE_PIXELS;
	}

	@Override
	public float glowWidth(Entity entity) {
		if (SkyBlockFeatures.DUNGEON_PUZZLES.glows(entity)) {
			return SkyBlockFeatures.DUNGEON_PUZZLES.outlineGlow();
		}
		if (SkyBlockFeatures.PEST_HIGHLIGHT.glows(entity)) {
			return SkyBlockFeatures.PEST_HIGHLIGHT.glowPixels();
		}
		if (SkyBlockFeatures.DIANA_RARE_MOBS.glows(entity)) {
			return SkyBlockFeatures.DIANA_RARE_MOBS.glowPixels();
		}
		return dungeonOutline(entity) && SkyBlockFeatures.DUNGEON_HIGHLIGHTS.starredLook() == DungeonHighlightsFeature.Look.GLOW
			? SkyBlockFeatures.DUNGEON_HIGHLIGHTS.glowPixels() : 0f;
	}

	private static boolean dungeonOutline(Entity entity) {
		return SkyBlockFeatures.DUNGEON_HIGHLIGHTS.glows(entity) || SkyBlockFeatures.DUNGEON_THORN.glows(entity) || SkyBlockFeatures.DUNGEON_LIVID.glows(entity);
	}

	@Override
	public int outlineColor(Entity entity) {
		int corpse = SkyBlockFeatures.CORPSES.color(entity);
		if (corpse >= 0) {
			return corpse;
		}
		int blaze = SkyBlockFeatures.DUNGEON_PUZZLES.color(entity);
		if (blaze >= 0) {
			return blaze;
		}
		// the egg sacs' own color; it also tells the armor stand model to hide its sticks
		if (SkyBlockFeatures.SLAYER_HELPERS.tarantula().glows(entity)) {
			return SkyBlockFeatures.SLAYER_HELPERS.tarantula().eggColor();
		}
		if (SkyBlockFeatures.DUNGEON_THORN.glows(entity)) {
			return SkyBlockFeatures.DUNGEON_THORN.color(entity);
		}
		if (SkyBlockFeatures.DUNGEON_LIVID.glows(entity)) {
			return SkyBlockFeatures.DUNGEON_LIVID.color(entity);
		}
		if (SkyBlockFeatures.DUNGEON_HIGHLIGHTS.glows(entity)) {
			return SkyBlockFeatures.DUNGEON_HIGHLIGHTS.color(entity);
		}
		if (SkyBlockFeatures.FISHING_ALERTS.glows(entity)) {
			return SkyBlockFeatures.FISHING_ALERTS.color();
		}
		if (SkyBlockFeatures.PEST_HIGHLIGHT.glows(entity)) {
			return SkyBlockFeatures.PEST_HIGHLIGHT.color();
		}
		if (SkyBlockFeatures.DIANA_RARE_MOBS.glows(entity)) {
			return SkyBlockFeatures.DIANA_RARE_MOBS.outlineColor(entity);
		}
		return SkyBlockFeatures.MINIBOSSES.glows(entity) ? SkyBlockFeatures.MINIBOSSES.color(entity) : -1;
	}
}
