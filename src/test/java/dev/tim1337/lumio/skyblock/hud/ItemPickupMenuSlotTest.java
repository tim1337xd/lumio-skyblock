package dev.tim1337.lumio.skyblock.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.skyblock.data.MenuSlot;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;

/** The pickup log leaves the 9th slot out: the bait or the quiver's arrow shown there was neither gained nor lost. */
class ItemPickupMenuSlotTest {
	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		// the game binds an item's components when a world loads; without them no stack of it can be made
		Items.PRISMARINE_CRYSTALS.builtInRegistryHolder().bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
	}

	private static ItemStack item(String id, int count) {
		ItemStack stack = new ItemStack(Items.PRISMARINE_CRYSTALS, count);
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return stack;
	}

	@Test
	void theBaitShownInTheMenuSlotIsNotCounted() {
		ItemPickupFeature feature = new ItemPickupFeature();
		Inventory inventory = new Inventory(null, new EntityEquipment());
		inventory.setItem(0, item("ROD_OF_THE_SEA", 1));
		inventory.setItem(20, item("WHALE_BAIT", 3));
		inventory.setItem(MenuSlot.SLOT, item("SKYBLOCK_MENU", 1));
		Map<String, Long> own = Map.of("ROD_OF_THE_SEA", 1L, "WHALE_BAIT", 3L);
		assertEquals(own, feature.count(inventory));
		inventory.setItem(MenuSlot.SLOT, item("WHALE_BAIT", 64));
		assertEquals(own, feature.count(inventory), "the bait in use, shown in place of the menu item");
	}
}
