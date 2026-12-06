package dev.tim1337.lumio.skyblock.data;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Counts crops immediately as they are farmed, like other trackers. The server stores the number of harvested crops in the farming tool itself (the
 * Counter, "mined_crops", and Cultivating, "farmed_cultivating") and updates it with every crop: its increase is the crops gained. Sacks report the
 * same crops only every 30 seconds, so what was counted here is subtracted from their later reports (and from what lands in the inventory, also as
 * enchanted crops), and nothing is counted twice. Only the held item is read; nothing is sent.
 * <p>
 * The block looked at names the crop before the tool does: a flower tool's counter rises for any crop (the recording of 2026-12-06: the Sunflower's
 * tool on Wild Rose bushes, and the sacks took in Wild Rose, exactly as many). Sunflower and Moonflower grow on the same block (a sunflower) and
 * count on the same tool: which of the two it was is left to the server's own word, the item names of the sack summary (or of the items landing in
 * the inventory), see {@link #named}.
 */
public final class CropCounter {
	enum Crop {
		WHEAT("WHEAT", "Wheat", null, "WHEAT"),
		CARROT("CARROT_ITEM", "Carrot", "carrot", "CARROT_ITEM", "CARROT"),
		POTATO("POTATO_ITEM", "Potato", "potato", "POTATO_ITEM", "POTATO"),
		CANE("SUGAR_CANE", "Sugar Cane", "sugar", "SUGAR_CANE"),
		WART("NETHER_STALK", "Nether Wart", "nether wart", "NETHER_STALK", "NETHER_WART"),
		MELON("MELON", "Melon", "melon", "MELON", "MELON_SLICE"),
		PUMPKIN("PUMPKIN", "Pumpkin", "pumpkin", "PUMPKIN"),
		CACTUS("CACTUS", "Cactus", "cactus", "CACTUS"),
		COCOA("INK_SACK:3", "Cocoa Beans", "cocoa", "INK_SACK:3", "COCOA_BEANS"),
		RED_MUSHROOM("RED_MUSHROOM", "Red Mushroom", "red mushroom", "RED_MUSHROOM"),
		BROWN_MUSHROOM("BROWN_MUSHROOM", "Brown Mushroom", "brown mushroom", "BROWN_MUSHROOM"),
		// the Garden's flowers (Hypixel's ids: the Sunflower is the old "DOUBLE_PLANT"); Sunflower and Moonflower share their block and tool
		WILD_ROSE("WILD_ROSE", "Wild Rose", "wild rose", "WILD_ROSE"),
		SUNFLOWER("DOUBLE_PLANT", "Sunflower", "sunflower", "DOUBLE_PLANT", "SUNFLOWER"),
		MOONFLOWER("MOONFLOWER", "Moonflower", "moonflower", "MOONFLOWER");

		final String id;
		final String name;
		/** A word in the name of its enchanted form ("Enchanted Sugar"), crafted from 160 of it, or null. */
		final String enchanted;
		final String[] ids;

		Crop(String id, String name, String enchanted, String... ids) {
			this.id = id;
			this.name = name;
			this.enchanted = enchanted;
			this.ids = ids;
		}

		boolean is(String other) {
			for (String known : ids) {
				if (known.equalsIgnoreCase(other)) {
					return true;
				}
			}
			return false;
		}
	}

	/** How long a counted crop waits for the sacks to report it: they report every 30 seconds, sometimes slightly later. */
	private static final long WAIT = 120_000L;
	private static final int ENCHANTED = 160;
	/**
	 * The most one counter update can add: the server raises the tool's counter about every 3 seconds, by up to 3,498 crops in the recording of
	 * 2026-12-06; a larger jump is a tool changed in a menu, no crops.
	 */
	private static final long MOST_PER_UPDATE = 20_000L;
	/** How long crops a sack summary named before the tool's counter showed them wait for it: the counter lags the crops by about one update. */
	private static final long NAMED_WAIT = 6_000L;

	/** Crops counted from the tool but not yet reported by the sacks or seen in the inventory, per crop, with the last count time. */
	private static final Map<Crop, long[]> AHEAD = new EnumMap<>(Crop.class);
	/**
	 * Crops of the sunflower block counted from the tool, not yet named by the server: Sunflower by day, Moonflower by night ("☀"/"☽" on the
	 * scoreboard, which is not the clock: in the recording it turned at 8:10am).
	 */
	private static long unnamedFlowers;
	/** Sunflower or Moonflower a sack summary named and counted before the tool's counter showed them, per flower, with the time of the summary. */
	private static final Map<Crop, long[]> NAMED_FIRST = new EnumMap<>(Crop.class);
	/** The last counter update on the sunflower block: its time and size. */
	private static long flowersAt;
	private static long flowersStep;
	private static String toolUuid = "";
	private static long lastCounter = -1;
	private static Crop lastCrop;

	private CropCounter() {
	}

	/** @return the crop of a farmed block, or null */
	private static Crop cropOf(Block block) {
		if (block == Blocks.WHEAT) return Crop.WHEAT;
		if (block == Blocks.CARROTS) return Crop.CARROT;
		if (block == Blocks.POTATOES) return Crop.POTATO;
		if (block == Blocks.SUGAR_CANE) return Crop.CANE;
		if (block == Blocks.NETHER_WART) return Crop.WART;
		if (block == Blocks.MELON) return Crop.MELON;
		if (block == Blocks.PUMPKIN) return Crop.PUMPKIN;
		if (block == Blocks.CACTUS) return Crop.CACTUS;
		if (block == Blocks.COCOA) return Crop.COCOA;
		if (block == Blocks.RED_MUSHROOM) return Crop.RED_MUSHROOM;
		if (block == Blocks.BROWN_MUSHROOM) return Crop.BROWN_MUSHROOM;
		// seen in the recording of 2026-12-06: Wild Rose is a rose bush, Sunflower and Moonflower are both a sunflower (only the upper half is aimed at)
		if (block == Blocks.ROSE_BUSH) return Crop.WILD_ROSE;
		if (block == Blocks.SUNFLOWER) return Crop.SUNFLOWER;
		return null;
	}

	/** @return the crop of a crop-specific tool: "THEORETICAL_HOE_CANE_3", "MELON_DICER_2", "THEORETICAL_HOE_WILD_ROSE_1" */
	static Crop cropOf(String toolId) {
		String id = toolId.toUpperCase(Locale.ROOT);
		// the flowers first: no other crop's name is part of theirs. The Sunflower's tool (Eclipse Sickle) farms the Moonflower too; there is no own
		// Moonflower tool
		if (id.contains("WILD_ROSE")) return Crop.WILD_ROSE;
		if (id.contains("SUNFLOWER")) return Crop.SUNFLOWER;
		if (id.contains("WHEAT")) return Crop.WHEAT;
		if (id.contains("CARROT")) return Crop.CARROT;
		if (id.contains("POTATO")) return Crop.POTATO;
		if (id.contains("CANE")) return Crop.CANE;
		if (id.contains("WART")) return Crop.WART;
		if (id.contains("MELON")) return Crop.MELON;
		if (id.contains("PUMPKIN")) return Crop.PUMPKIN;
		if (id.contains("CACTUS")) return Crop.CACTUS;
		if (id.contains("COCO")) return Crop.COCOA;
		return null;
	}

	/** @return the harvested crop count stored in the tool, or -1 for a tool without a counter */
	private static long counterOf(CompoundTag tag) {
		long counter = tag.getLongOr("mined_crops", -1L);
		return counter >= 0 ? counter : tag.getLongOr("farmed_cultivating", -1L);
	}

	/** The held tool's custom data in the previous tick. */
	private static CustomData lastData;

	/** Called every tick while trackers need gains: compares the held tool's counter with the previous value, then notes the block looked at. */
	static void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		ItemStack held = client.player.getMainHandItem();
		CustomData data = held.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			heldTool(null, false, now);
			lastData = null;
		} else if (data != lastData) {
			// same data instance as last tick means the same count: the tool gets new data when its counter rises, and reading it copies all of it
			lastData = data;
			heldTool(data.copyTag(), SkyBlock.inSkyBlock(), now);
		}
		// after the tool: a tool taken in hand forgets the block looked at before, but not one looked at in the same tick
		if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			looked(client.level.getBlockState(hit.getBlockPos()).getBlock());
		}
	}

	/** The block the player looks at: a crop's block names the crop the held tool farms, whatever crop the tool is made for. */
	static void looked(Block block) {
		Crop looked = cropOf(block);
		if (looked != null) {
			lastCrop = looked;
		}
	}

	/**
	 * The held item's data, read anew (null for an item without any): a farming tool's counter that rose is farming, whatever the crop, so the
	 * activity never waits for a crop this class knows by name (Wild Rose, Sunflower and Moonflower once were not, 2026-12-06); the crops are counted
	 * when the tool or the looked-at block says which.
	 */
	static void heldTool(CompoundTag tag, boolean inSkyBlock, long now) {
		AHEAD.values().removeIf(ahead -> now - ahead[1] > WAIT);
		if (now - flowersAt > WAIT) {
			unnamedFlowers = 0;
		}
		long counter = tag == null ? -1 : counterOf(tag);
		if (counter < 0) {
			if (!toolUuid.isEmpty()) {
				lastCrop = null;
			}
			toolUuid = "";
			lastCounter = -1;
			return;
		}
		String uuid = tag.getStringOr("uuid", "") + "|" + tag.getStringOr("id", "");
		// another tool in hand: its counter is only the new baseline, and the crop looked at with the tool before is no longer its crop
		if (!uuid.equals(toolUuid) || lastCounter < 0) {
			if (!uuid.equals(toolUuid)) {
				lastCrop = null;
			}
			toolUuid = uuid;
			lastCounter = counter;
			return;
		}
		long gained = counter - lastCounter;
		lastCounter = counter;
		// a jump larger than one update of the server brings is not crops (a tool modified in a menu)
		if (gained <= 0 || gained > MOST_PER_UPDATE || !inSkyBlock) {
			return;
		}
		ProfitActivity.cropCounted(now);
		// the block looked at with this tool first: the Sunflower's tool on Wild Rose counts Wild Rose (2026-12-06)
		Crop crop = lastCrop != null ? lastCrop : cropOf(tag.getStringOr("id", ""));
		if (crop == null) {
			return;
		}
		if (crop == Crop.SUNFLOWER) {
			sunflowerBlock(gained, now);
			return;
		}
		counted(crop, gained, now);
	}

	/** Crops counted as one crop: they wait for the sacks' report of them, and go to the trackers now. */
	private static void counted(Crop crop, long count, long now) {
		long[] ahead = AHEAD.computeIfAbsent(crop, key -> new long[2]);
		ahead[0] += count;
		ahead[1] = now;
		ItemGains.emit(crop.id, crop.name, count, true);
	}

	/**
	 * Sunflower or Moonflower, the same block and the same counter: what a sack summary already named and counted (the counter lags the crops) is
	 * not counted again, the rest waits for the server's name, see {@link #named}.
	 */
	private static void sunflowerBlock(long gained, long now) {
		flowersAt = now;
		flowersStep = gained;
		long rest = gained;
		for (long[] named : NAMED_FIRST.values()) {
			long taken = now - named[1] > NAMED_WAIT ? 0 : Math.min(rest, named[0]);
			named[0] -= taken;
			rest -= taken;
		}
		NAMED_FIRST.values().removeIf(named -> named[0] <= 0 || now - named[1] > NAMED_WAIT);
		unnamedFlowers += rest;
	}

	/**
	 * An item a sack summary took in, by the server's name ("+32,934 Sunflower", "+29,202 Moonflower"), before anything is subtracted: names the
	 * sunflower block's crops the tool counted, as many as the server says came in, and counts them now as that flower; what the counter has not
	 * shown yet is that flower when it does (within {@link #NAMED_WAIT}). Each flower thus gets the server's own amount: safe at dusk and dawn, where
	 * a summary that spans the turn lists both flowers with their own amounts, and a crop not in this summary waits for the next one, which names it.
	 * The recording of 2026-12-06 has a turn from Sunflower to Moonflower ("☀" to "☽" at 8:10am): the tool's count matched the named Sunflower to the
	 * crop, and the Moonflower after it.
	 */
	static void named(String id, long added, long now) {
		Crop crop = flowerOf(id);
		if (crop == null || added <= 0) {
			return;
		}
		long taken = Math.min(added, unnamedFlowers);
		unnamedFlowers -= taken;
		// named while the tool farms the sunflower block: up to one counter update of the rest is still to come on the counter (more is no crop
		// of the tool: put into the sacks by hand, it is left to the summary's own count)
		long first = now - flowersAt <= NAMED_WAIT ? Math.min(added - taken, flowersStep) : 0;
		if (first > 0) {
			long[] named = NAMED_FIRST.computeIfAbsent(crop, key -> new long[2]);
			named[0] += first;
			named[1] = now;
		}
		if (taken + first > 0) {
			counted(crop, taken + first, now);
		}
	}

	/** @return Sunflower or Moonflower for their own item id (not the enchanted form), else null */
	private static Crop flowerOf(String id) {
		if (Crop.SUNFLOWER.is(id)) return Crop.SUNFLOWER;
		if (Crop.MOONFLOWER.is(id)) return Crop.MOONFLOWER;
		return null;
	}

	/** Forgets the tool, the crop looked at and what waits for the sacks (for tests). */
	static void forget() {
		unnamedFlowers = 0;
		NAMED_FIRST.clear();
		flowersAt = 0;
		flowersStep = 0;
		AHEAD.clear();
		toolUuid = "";
		lastCounter = -1;
		lastCrop = null;
		lastData = null;
	}

	/** @return the amount the sacks or inventory report for an item minus what was already counted from the tool: how many are still new */
	static long settle(String id, String name, long count) {
		long fresh = settleAhead(id, name, count);
		// Sunflower or Moonflower landing in the inventory (no sack took them): counted as they come, so the tool's unnamed ones were these
		if (fresh > 0 && flowerOf(id) != null) {
			unnamedFlowers -= Math.min(fresh, unnamedFlowers);
		}
		return fresh;
	}

	private static long settleAhead(String id, String name, long count) {
		for (Map.Entry<Crop, long[]> entry : AHEAD.entrySet()) {
			Crop crop = entry.getKey();
			long[] ahead = entry.getValue();
			if (ahead[0] <= 0) {
				continue;
			}
			if (crop.is(id)) {
				long taken = Math.min(ahead[0], count);
				ahead[0] -= taken;
				return count - taken;
			}
			// an enchanted crop the compactor made in the inventory is 160 crops that were already counted
			String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
			if (crop.enchanted != null && id.toUpperCase(Locale.ROOT).startsWith("ENCHANTED_") && lower.startsWith("enchanted ") && lower.contains(crop.enchanted)) {
				long covered = Math.min(count, ahead[0] / ENCHANTED);
				ahead[0] -= covered * ENCHANTED;
				return count - covered;
			}
		}
		return count;
	}

	/** @return the id under which a crop's remainder is counted: the same as the tool-counted crops, so they share one row */
	static String canonical(String id) {
		for (Crop crop : Crop.values()) {
			if (crop.is(id)) {
				return crop.id;
			}
		}
		return id;
	}
}
