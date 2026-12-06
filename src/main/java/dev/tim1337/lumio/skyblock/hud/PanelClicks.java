package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.experimental.ui.UiSounds;
import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.skyblock.data.MenuClicks;
import dev.tim1337.lumio.skyblock.mixin.accessor.ContainerScreenAccess;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD panels that can be clicked while the inventory, a menu with slots or the chat is open (2026-11-28, first for the Diana trackers; any tracker
 * can join): a panel says where it lies and what a click at a point of it does. A click on a shown panel never passes through to the screen
 * behind it; with no such screen open nothing is clickable. Only the player's own clicks on the player's own panels: nothing is sent.
 */
public final class PanelClicks {
	/** A panel that takes clicks. */
	public interface Target {
		/** @return whether it shows now and can be clicked */
		boolean clickable();

		/** @return its box on the screen: x, y, width, height */
		int[] hudBounds();

		/** @return its width in its own pixels, to turn a screen point into one of its own */
		int panelWidth();

		/**
		 * A click at a point of the panel, in its own pixels.
		 *
		 * @param button 0 left, 1 right
		 */
		void click(float x, float y, int button);
	}

	private static final List<Target> TARGETS = new ArrayList<>();

	private PanelClicks() {
	}

	/** Adds a panel; once, while the add-on starts. */
	public static void add(Target target) {
		TARGETS.add(target);
	}

	/** Registers the screens' clicks; once, among the add-on's own events. */
	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!takesClicks(screen)) {
				return;
			}
			ScreenMouseEvents.allowMouseClick(screen).register((shown, event) -> !clicked(event.x(), event.y(), ScreenInput.button(event)));
		});
	}

	/** @return whether panels can be clicked over this screen: one the HUD stays visible under (the inventory, a menu with slots, the chat) */
	public static boolean takesClicks(Screen screen) {
		return screen instanceof AbstractContainerScreen<?> || screen instanceof ChatScreen;
	}

	/** @return whether such a screen is open now: the panels then show their switches */
	public static boolean screenOpen() {
		return takesClicks(Minecraft.getInstance().gui.screen());
	}

	/** A panel takes clicks this far past its bounds, so one with no body (Plain) is not hit only on its letters. */
	private static final int REACH = 3;

	/** @return whether a point lies in a panel's bounds or a few pixels past them */
	private static boolean near(int[] box, double mouseX, double mouseY) {
		return mouseX >= box[0] - REACH && mouseY >= box[1] - REACH && mouseX < box[0] + box[2] + REACH && mouseY < box[1] + box[3] + REACH;
	}

	/** @return whether a point lies in the open menu's own window: the menu is drawn over the panels there, so it takes the clicks */
	public static boolean inMenu(double mouseX, double mouseY) {
		if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return false;
		}
		ContainerScreenAccess menu = (ContainerScreenAccess) screen;
		return mouseX >= menu.evskyblock$left() && mouseY >= menu.evskyblock$top() && mouseX < menu.evskyblock$left() + menu.evskyblock$width()
			&& mouseY < menu.evskyblock$top() + menu.evskyblock$height();
	}

	private static boolean clicked(double mouseX, double mouseY, int button) {
		if (inMenu(mouseX, mouseY)) {
			return false;
		}
		for (Target target : TARGETS) {
			if (!target.clickable()) {
				continue;
			}
			int[] box = target.hudBounds();
			if (!near(box, mouseX, mouseY)) {
				continue;
			}
			float scale = box[2] / (float) Math.max(1, target.panelWidth());
			if (button == 0 || button == 1) {
				target.click((float) (mouseX - box[0]) / Math.max(0.01f, scale), (float) (mouseY - box[1]) / Math.max(0.01f, scale), button);
				UiSounds.click();
			}
			// a click on a panel never reaches the screen behind it, nor its release: over a menu with slots the game forgets the click before it, so a
			// quick click on a slot next is no double click of it, and skips this click's release (see MenuClicks#taken)
			if (Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> menu) {
				MenuClicks.taken(menu, button);
			}
			return true;
		}
		return false;
	}

	/** @return the mouse in a panel's own pixels while such a screen is open, or null when it is not over the panel */
	public static float[] mouseIn(Target target) {
		Minecraft client = Minecraft.getInstance();
		if (!screenOpen()) {
			return null;
		}
		double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / Math.max(1, client.getWindow().getScreenWidth());
		double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / Math.max(1, client.getWindow().getScreenHeight());
		int[] box = target.hudBounds();
		if (!near(box, mouseX, mouseY) || inMenu(mouseX, mouseY)) {
			return null;
		}
		float scale = box[2] / (float) Math.max(1, target.panelWidth());
		return new float[] {(float) (mouseX - box[0]) / scale, (float) (mouseY - box[1]) / scale};
	}
}
