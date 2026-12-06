package dev.tim1337.lumio.skyblock.mixin.accessor;

import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The add-on's read of the game's title slot: which title shows and how long it has left, so a rare mob's title the server cut short can show
 * again; and its second line and fade times, so a title Lumio draws itself fades as the game's would.
 */
@Mixin(Hud.class)
public interface HudTitleAccess {
	@Accessor("title")
	Component evskyblock$title();

	@Accessor("subtitle")
	Component evskyblock$subtitle();

	@Accessor("titleTime")
	int evskyblock$titleTime();

	@Accessor("titleFadeInTime")
	int evskyblock$titleFadeInTime();

	@Accessor("titleStayTime")
	int evskyblock$titleStayTime();

	@Accessor("titleFadeOutTime")
	int evskyblock$titleFadeOutTime();
}
