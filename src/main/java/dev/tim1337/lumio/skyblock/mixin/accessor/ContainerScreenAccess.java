package dev.tim1337.lumio.skyblock.mixin.accessor;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The add-on's own access to a container screen's slot area: its position and size for what is drawn next to it, the hovered slot, and the
 * area moved for the storage overlay. Separate from the main mod's accessor, with its own names, so the two never clash.
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
	@Accessor("leftPos")
	int evskyblock$left();

	@Accessor("topPos")
	int evskyblock$top();

	@Accessor("imageWidth")
	int evskyblock$width();

	@Accessor("imageHeight")
	int evskyblock$height();

	@Accessor("hoveredSlot")
	Slot evskyblock$hoveredSlot();

	/** The slot at a place of the mouse: for a click, which can come before the next frame has moved the hovered one on. */
	@Invoker("getHoveredSlot")
	Slot evskyblock$slotAt(double mouseX, double mouseY);

	/** The slot of the game's last click: a quick next one on the same slot is its double click. */
	@Accessor("lastClickSlot")
	void evskyblock$setLastClickSlot(Slot slot);

	/** Whether the next release is that of a double click, which sends a "pick up all". */
	@Accessor("doubleclick")
	void evskyblock$setDoubleClick(boolean doubleClick);

	@Accessor("skipNextRelease")
	void evskyblock$setSkipNextRelease(boolean skip);

	/** Whether the player is spreading the cursor's item over slots, with a button held. */
	@Accessor("isQuickCrafting")
	boolean evskyblock$spreading();

	@Mutable
	@Accessor("imageHeight")
	void evskyblock$setHeight(int height);

	@Accessor("topPos")
	void evskyblock$setTop(int top);

	@Accessor("leftPos")
	void evskyblock$setLeft(int left);

	@Mutable
	@Accessor("imageWidth")
	void evskyblock$setWidth(int width);
}
