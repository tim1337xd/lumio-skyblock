package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.skyblock.mixin.accessor.ContainerScreenAccess;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/**
 * The one way the add-on sends the player's own click on a slot of the open menu: always exactly one click, at the moment of the player's click,
 * on the slot the player clicked. It is either the normal click with the player's button, or the same click as a middle click (pick block):
 * the game takes that as a click on the slot too, and the item never lands on the cursor, so a click in lag leaves no ghost item and shifts
 * nothing (the idea is SkyHanni's). Which features may change the click type is named in the project's rules.
 */
public final class MenuClicks {
	/** The button a menu click of the middle mouse button (pick block) carries to the server. */
	public static final int PICK_BLOCK_BUTTON = 2;

	/** Stands for a click on none of a menu's slots. Not null: that is the game's word for a click beside them, whose double click it would count, too. */
	private static final Slot NO_SLOT = new Slot(new SimpleContainer(1), 0, 0, 0);

	private static final int NONE = -1;
	private static final Identifier FIRST = Identifier.fromNamespaceAndPath("lumio-skyblock", "taken_presses");
	private static final Identifier LAST = Identifier.fromNamespaceAndPath("lumio-skyblock", "taken_releases");

	/** The mouse buttons still down whose click was taken, one bit for each button as {@link ScreenInput} gives it. */
	private static int takenButtons;

	private MenuClicks() {
	}

	/** The button of the press the menu is handling now, or -1: a click the item protection holds back during it takes the press. */
	private static int pressing = NONE;

	/** Registers the watch on the presses and the releases of taken clicks; once, among the add-on's own events. */
	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof AbstractContainerScreen<?> menu) {
				takenButtons = 0;
				pressing = NONE;
				// before every other listener: a new press of a button forgets what was kept for the last one (a release that never came, or one
				// another listener used first), so a taken click never holds back the release of a later one
				Event<ScreenMouseEvents.AllowMouseClick> presses = ScreenMouseEvents.allowMouseClick(screen);
				presses.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
				presses.register(FIRST, (shown, event) -> {
					takenButtons &= ~(1 << ScreenInput.button(event));
					return true;
				});
				ScreenMouseEvents.beforeMouseClick(screen).register((shown, event) -> pressing = ScreenInput.button(event));
				ScreenMouseEvents.afterMouseClick(screen).register((shown, event, consumed) -> {
					pressing = NONE;
					return consumed;
				});
				// after every other listener: the item search's panels and the buttons still hear the release of their own click
				Event<ScreenMouseEvents.AllowMouseRelease> releases = ScreenMouseEvents.allowMouseRelease(screen);
				releases.addPhaseOrdering(Event.DEFAULT_PHASE, LAST);
				releases.register(LAST, (shown, event) -> !releasesTaken(menu, ScreenInput.button(event)));
			}
		});
	}

	/**
	 * The item protection held back a click on a slot: when that was the press of a mouse button on the menu, the press is taken, so its release
	 * sends nothing in its place, and a button held meanwhile keeps its own release (two buttons at once: one click, as without Lumio).
	 */
	public static void heldBack(AbstractContainerMenu menu) {
		if (pressing != NONE && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen && screen.getMenu() == menu) {
			taken(screen, pressing);
		}
	}

	/**
	 * The release of a taken click belongs to it and never reaches the game, which skips only one release: with two buttons down at once it would take the
	 * second one for a click of its own. While an item is being spread over slots the release is the game's: it ends the spreading, as any other button does.
	 */
	private static boolean releasesTaken(AbstractContainerScreen<?> screen, int button) {
		int bit = 1 << button;
		boolean taken = (takenButtons & bit) != 0;
		takenButtons &= ~bit;
		return taken && !((ContainerScreenAccess) screen).evskyblock$spreading();
	}

	/** Sends one normal click on a slot. @param button the click's button for the server: 0 left, 1 right @return whether it was sent */
	public static boolean normal(int containerId, int slot, int button) {
		return send(containerId, slot, button, ContainerInput.PICKUP);
	}

	/** Sends one click on a slot as a middle click (pick block). @return whether it was sent */
	public static boolean middle(int containerId, int slot) {
		return send(containerId, slot, PICK_BLOCK_BUTTON, ContainerInput.CLONE);
	}

	/**
	 * A click of the player was taken before the game saw it: sent as a middle click, held back, or used by a button of ours. The game still has the click
	 * before it in mind, so a quick next click on that older slot would be its double click, and one it has not ended would end with the release of this
	 * one; either sends a "pick up all" the player did not make. So the game forgets them, and the release of this click, which belongs to it.
	 *
	 * @param button the mouse button of the click, as {@link ScreenInput} gives it
	 */
	public static void taken(AbstractContainerScreen<?> screen, int button) {
		takenButtons |= 1 << button;
		ContainerScreenAccess access = (ContainerScreenAccess) screen;
		access.evskyblock$setLastClickSlot(NO_SLOT);
		access.evskyblock$setDoubleClick(false);
		access.evskyblock$setSkipNextRelease(true);
	}

	private static boolean send(int containerId, int slot, int button, ContainerInput input) {
		Minecraft client = Minecraft.getInstance();
		if (client.gameMode == null || client.player == null) {
			return false;
		}
		client.gameMode.handleContainerInput(containerId, slot, button, input, client.player);
		return true;
	}
}
