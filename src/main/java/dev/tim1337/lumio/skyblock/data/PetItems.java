package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pets as items: the pet a menu item stands for (its data and name), whether it is the equipped one, the rarity colors, and an item written as
 * text so a pet's head can be shown again after a restart. For {@link PetTracker} and the panels that show pets.
 */
public final class PetItems {
	private static final Pattern HOVER_NAME = Pattern.compile("^(?:⭐\\s*)?\\[Lvl\\s+(\\d{1,9})]\\s*(.+?)(?:\\s*✦)?$");

	private PetItems() {
	}

	/** @return whether a pet item of the Pets menu is the equipped one: its data says so, or its lore offers to despawn it */
	public static boolean isEquipped(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data != null) {
			JsonObject info = petInfo(data);
			if (info != null && info.has("active") && info.get("active").isJsonPrimitive() && info.get("active").getAsBoolean()) {
				return true;
			}
		}
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				if (line.getString().toLowerCase(Locale.ROOT).contains("click to despawn")) {
					return true;
				}
			}
		}
		return false;
	}

	static JsonObject petInfo(CustomData data) {
		Optional<String> raw = data.copyTag().getString("petInfo");
		if (raw.isEmpty()) {
			return null;
		}
		try {
			return JsonParser.parseString(raw.get()).getAsJsonObject();
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** @return the pet represented by a menu item, or null if it is not one */
	static PetTracker.Pet read(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		JsonObject info = data == null ? null : petInfo(data);
		if (info == null) {
			return null;
		}
		String type = info.has("type") ? info.get("type").getAsString() : "";
		Matcher matcher = HOVER_NAME.matcher(stack.getHoverName().getString().strip());
		int level = 0;
		String name = pretty(type);
		if (matcher.matches()) {
			level = Integer.parseInt(matcher.group(1));
			name = PetTracker.cleanName(matcher.group(2));
		}
		String held = info.has("heldItem") && info.get("heldItem").isJsonPrimitive() ? pretty(info.get("heldItem").getAsString().replace("PET_ITEM_", "")) : "";
		if (held.equalsIgnoreCase("none") || held.equalsIgnoreCase("null")) {
			held = "";
		}
		int color = rarityColor(info.has("tier") ? info.get("tier").getAsString() : "");
		return new PetTracker.Pet(name, level, color, held, stack.copyWithCount(1));
	}

	private static String pretty(String id) {
		StringBuilder out = new StringBuilder();
		for (String word : id.toLowerCase(Locale.ROOT).split("_")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	/** @return a pet's rarity color as the game gives it (0xRRGGBB, from the one {@link Rarity} list), white for common or unknown */
	public static int rarityColor(String tier) {
		Rarity rarity = petRarity(Rarity.ofTier(tier));
		return rarity == null ? Rarity.COMMON.gameRgb() : rarity.gameRgb();
	}

	/** @return the rarity of a pet by its rarity color, as SkyBlock writes it ("LEGENDARY"), or "" for white (common, or unknown) */
	public static String rarityName(int color) {
		Rarity rarity = petRarity(Rarity.of(color));
		return rarity == null ? "" : rarity.tier();
	}

	/** @return the rarity if a pet can have it and it has a color of its own (uncommon to divine), else null */
	private static Rarity petRarity(Rarity rarity) {
		return rarity == null || rarity == Rarity.COMMON || rarity == Rarity.SPECIAL || rarity == Rarity.ULTIMATE ? null : rarity;
	}


	/** @return the item serialized as text, so the pet head can be shown again after a restart, or an empty string */
	public static String encodeIcon(ItemStack stack) {
		Minecraft client = Minecraft.getInstance();
		if (stack == null || stack.isEmpty() || client.level == null) {
			return "";
		}
		try {
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, client.level.registryAccess());
			return ItemStack.CODEC.encodeStart(ops, stack).result().map(Tag::toString).orElse("");
		} catch (RuntimeException e) {
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PANELS, "Could not keep the head of a pet", e);
			}
			return "";
		}
	}

	/** @return the item deserialized from text, or an empty stack if it cannot be read yet */
	public static ItemStack decodeIcon(String text) {
		Minecraft client = Minecraft.getInstance();
		if (text == null || text.isEmpty() || client.level == null) {
			return ItemStack.EMPTY;
		}
		try {
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, client.level.registryAccess());
			return ItemStack.CODEC.parse(ops, TagParser.parseCompoundFully(text)).result().orElse(ItemStack.EMPTY);
		} catch (Exception e) {
			return ItemStack.EMPTY;
		}
	}
}
