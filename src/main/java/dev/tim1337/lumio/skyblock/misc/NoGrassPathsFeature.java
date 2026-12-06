package dev.tim1337.lumio.skyblock.misc;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.data.SkyBlockIsland;
import dev.tim1337.lumio.skyblock.diana.DianaNames;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * No paths from grass: a right click with a shovel or a Diana spade no longer turns grass into a path on the client, where the server keeps the grass
 * anyway. Only the client's own guess is left out (the block change, its sound, particles and game event); the click goes to the server exactly as
 * the game sends it, and the game's answer to the click stays the same, so no packet is added, dropped or changed. Not on the player's own island or
 * in the Garden, where a path is what the player wants.
 */
public final class NoGrassPathsFeature extends AddonFeature {
	private static final String TEXT = "Shovels and spades leave grass as it is.";

	public NoGrassPathsFeature() {
		super("no_grass_paths", "No paths from grass", TEXT, false);
		pageGroup("Visual");
		iconRgb(SystemColors.GREEN_RGB);
		iconName("footsteps");
		summary("Shovels and spades leave grass as it is, but on your island and in the Garden");
	}

	/**
	 * @param switchOn   the feature's switch
	 * @param inSkyBlock whether the player is on Hypixel SkyBlock
	 * @param island     the island as the player list names it after "Area:"
	 * @param garden     whether the player is in the Garden (also by the scoreboard's zone)
	 * @param shovel     whether the held item is a shovel to the game
	 * @param skyBlockId the held item's SkyBlock id, or null
	 * @param becomesPath whether the block would turn into a path
	 * @return whether the client keeps the block as it is
	 */
	static boolean applies(boolean switchOn, boolean inSkyBlock, String island, boolean garden, boolean shovel, String skyBlockId, boolean becomesPath) {
		if (!switchOn || !inSkyBlock || !becomesPath || garden || !(shovel || DianaNames.spade(skyBlockId))) {
			return false;
		}
		SkyBlockIsland place = SkyBlockIsland.ofArea(island);
		return place != SkyBlockIsland.PRIVATE_ISLAND && place != SkyBlockIsland.GARDEN;
	}

	/**
	 * Asked by the game's code while a tool turns a block, before the block is set.
	 *
	 * @return whether the client leaves the block, and what comes with its change, as it is
	 */
	public boolean keepsBlock(Level level, ItemStack tool, BlockState becomes) {
		// the cheap checks first: almost every call is the server's in singleplayer or no path at all
		if (!level.isClientSide() || !becomes.is(Blocks.DIRT_PATH) || !isEnabled()) {
			return false;
		}
		return applies(true, SkyBlock.inSkyBlock(), SkyBlockArea.island(), SkyBlockArea.inGarden(), tool.is(ItemTags.SHOVELS), ItemGains.idOf(tool), true);
	}
}
