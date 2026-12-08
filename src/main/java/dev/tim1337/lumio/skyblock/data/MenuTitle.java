package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.TextColors;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The title of an open menu as plain text, without its colors and the spaces around it, read once per screen: what draws over a menu asks for it on
 * every frame, and a screen keeps its title, so it is made again only for another screen (or a title of its own that changed). Render thread only.
 */
public final class MenuTitle {
	private static Screen screenFor;
	private static Component titleFor;
	private static String noColors = "";
	private static String plain = "";

	private MenuTitle() {
	}

	/** @return the screen's title without colors, stripped: the same as {@code TextColors.noColors(screen.getTitle().getString()).strip()} */
	public static String plain(Screen screen) {
		read(screen);
		return plain;
	}

	/** @return the screen's title without colors, as it is: the same as {@code TextColors.noColors(screen.getTitle().getString())} */
	public static String noColors(Screen screen) {
		read(screen);
		return noColors;
	}

	private static void read(Screen screen) {
		Component title = screen.getTitle();
		if (screen != screenFor || title != titleFor) {
			screenFor = screen;
			titleFor = title;
			noColors = TextColors.noColors(title.getString());
			plain = noColors.strip();
		}
	}
}
