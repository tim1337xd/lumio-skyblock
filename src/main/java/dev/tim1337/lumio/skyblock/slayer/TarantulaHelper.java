package dev.tim1337.lumio.skyblock.slayer;

import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Toggle;

import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * The Tarantula Broodfather's part of the Slayer helpers: its Web of Lies egg sacs get an outline in a color of choice, for the player's own boss and the carried
 * one. The sacs are found by the boss reading ({@link BossReader}). The outline is Lumio's own, drawn with each sac in every frame the game draws it
 * and tested against the world's depth pixel by pixel, so anything in front hides it and it never shows a sac through a wall; no sight check
 * decides it (rule of 2026-11-30).
 */
public final class TarantulaHelper {
	/** How often the egg sac parts are looked at: ten times a second, and in the tick of a teleport of the player. */
	private static final int CHECK_TICKS = 2;
	/** How far from a sac part's stand the stand model may be drawn and still be that part (it is drawn between two ticks), in blocks. */
	private static final double PART_REACH = 0.5;

	private final SlayerHelpersFeature feature;
	private final Toggle highlightEggs;
	private final ColorChoice color;
	/** The ids of the sac parts outlined since the last look, and the parts themselves (for the stand model, which asks by place). */
	private final IntOpenHashSet outlined = new IntOpenHashSet();
	private final List<Entity> outlinedParts = new ArrayList<>();
	private final List<Entity> parts = new ArrayList<>();
	private final dev.tim1337.lumio.skyblock.world.TeleportWatch teleports = new dev.tim1337.lumio.skyblock.world.TeleportWatch();
	private int tick;

	/** @param feature the entry it belongs to: nothing runs while that is off */
	TarantulaHelper(SlayerHelpersFeature feature, Toggle highlightEggs, ColorChoice color) {
		this.feature = feature;
		this.highlightEggs = highlightEggs;
		this.color = color;
	}

	void register() {
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.of(feature.id()).letGo(outlined::clear).tick(this::tick));
	}

	/** @return whether the egg sacs are outlined while a boss has any up */
	boolean on() {
		return feature.isEnabled() && highlightEggs.get();
	}

	/** Looks at the egg sac parts every few ticks; with no egg sacs up or the outline off, nothing is looked at. */
	private void tick(Minecraft client) {
		boolean teleported = client.player != null && teleports.jumped(client.player.getX(), client.player.getY(), client.player.getZ());
		if (++tick % CHECK_TICKS != 0 && !teleported) {
			return;
		}
		outlined.clear();
		outlinedParts.clear();
		if (!on() || client.player == null || !SlayerBosses.anyEggs()) {
			return;
		}
		parts.clear();
		SlayerBosses.addEggParts(parts);
		for (Entity part : parts) {
			// a stand is an egg sac or a cocoon, never both
			if (!part.isRemoved() && !SkyBlockFeatures.COCOONS.claims(part)) {
				outlined.add(part.getId());
				outlinedParts.add(part);
			}
		}
		parts.clear();
	}

	/** @return whether the entity is an outlined egg sac part right now; called per entity and frame, so the cheap checks come first */
	public boolean glows(Entity entity) {
		return !outlined.isEmpty() && on() && outlined.contains(entity.getId());
	}

	/** @return whether any egg sac is outlined right now */
	public boolean anyEggGlows() {
		return !outlined.isEmpty() && on();
	}

	/**
	 * @return whether an outlined egg sac part stands here: the stand model asks with the place it draws a stand at (between two ticks), as its outline
	 *         color is the code of Lumio's outline, not the sac's color
	 */
	public boolean eggAt(double x, double y, double z) {
		for (int i = 0; i < outlinedParts.size(); i++) {
			Entity part = outlinedParts.get(i);
			if (Math.abs(part.getX() - x) < PART_REACH && Math.abs(part.getY() - y) < PART_REACH && Math.abs(part.getZ() - z) < PART_REACH) {
				return true;
			}
		}
		return false;
	}

	/** @return the egg sac outline color as 0xRRGGBB */
	public int eggColor() {
		return color.get() & 0xFFFFFF;
	}
}
