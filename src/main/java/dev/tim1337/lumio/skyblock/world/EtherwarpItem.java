package dev.tim1337.lumio.skyblock.world;

import dev.tim1337.lumio.skyblock.data.ItemGains;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The held item's etherwarp: the Aspect of the Void or End with Etherwarp merged ({@code ethermerge: 1}), or the Etherwarp Conduit, with a reach of
 * 57 blocks plus one per Tuned Transmission; the Aspects only while sneaking (spec, section 1 and 2). An item's data never changes, so the answer is
 * kept until another item is held.
 */
final class EtherwarpItem {
	/** Etherwarp reach without Tuned Transmission; each tuner adds one block. */
	static final int BASE_RANGE_BLOCKS = 57;
	/** Bound for the tuner count read from the item, which is external data; the game allows only a few. */
	static final int MAX_TUNERS = 10;
	private static final String CONDUIT = "ETHERWARP_CONDUIT";
	private static final String VOID = "ASPECT_OF_THE_VOID";
	private static final String END = "ASPECT_OF_THE_END";

	/** The custom data of the item last checked, and what it allows. */
	private CustomData checkedData;
	private int checkedRange;
	private boolean checkedConduit;

	/** @return the etherwarp reach of the item in blocks, or 0 for an item that does not etherwarp */
	int range(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == checkedData) {
			return checkedRange;
		}
		checkedData = data;
		checkedRange = 0;
		checkedConduit = false;
		String id = data == null ? null : ItemGains.idOf(stack);
		if (id == null) {
			return 0;
		}
		CompoundTag tag = data.copyTag();
		checkedRange = range(id, tag.getIntOr("ethermerge", 0), tag.getIntOr("tuned_transmission", 0));
		checkedConduit = CONDUIT.equals(id);
		return checkedRange;
	}

	/** @return the reach for an item id, its Etherwarp merge value and its tuner count; 0 when it does not etherwarp */
	static int range(String id, int etherMerge, int tuners) {
		boolean conduit = CONDUIT.equals(id);
		if (!conduit && !VOID.equals(id) && !END.equals(id) || !conduit && etherMerge != 1) {
			return 0;
		}
		return BASE_RANGE_BLOCKS + Mth.clamp(tuners, 0, MAX_TUNERS);
	}

	/** @return whether the item last passed to {@link #range(ItemStack)} only etherwarps while sneaking (every one but the conduit) */
	boolean needsSneak() {
		return !checkedConduit;
	}
}
