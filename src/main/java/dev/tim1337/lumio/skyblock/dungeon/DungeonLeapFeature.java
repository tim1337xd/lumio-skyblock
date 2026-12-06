package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.MainSettings;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.mixin.accessor.SlotAccess;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * The leap overlay: as soon as the game's Spirit Leap (or Infinileap) menu opens, four big cards in a 2 by 2 grid over it, one per teammate, with
 * their face, name and class in the class color, their distance, and the key 1 to 4. One click on a card (anywhere in its quarter of the
 * grid, the gaps included), or one press of its key, sends exactly one click on that player's head in the game's menu, at once, as the player's
 * own click on it would ({@link LeapClick}); then the overlay steps aside while the game leaps. Dead players, and players the menu does not list,
 * are dimmed and cannot be chosen. Esc closes the menu as always. The game's slots are moved out of the way while the overlay covers the menu.
 */
public class DungeonLeapFeature extends AddonFeature {
	private static final String[] TITLES = {"Spirit Leap", "Teleport to Player"};
	private static final int OFF = -10000;
	/** Inside a card at full size, in GUI pixels: the corners (boxes), the padding, the face and the ring in the class color around it. */
	private static final float RADIUS = 7f;
	private static final float PAD = 12f;
	private static final float FACE = 40f;
	private static final float FACE_RING = 2f;
	private static final float FACE_RADIUS = 3f;
	private static final float FACE_TEXT_GAP = 10f;
	private static final float NAME_Y = 7f;
	private static final float ROLE_Y = 24f;
	private static final float LINE_FROM_BOTTOM = 9f;
	private static final float KEY_BOX = 16f;
	private static final float KEY_RADIUS = 3f;
	private static final float KEY_FILL = 0.9f;
	/** The class color on a card: its light tint (stronger under the mouse) and its border; a dead or missing player's card is faded. */
	private static final float TINT = 0.10f;
	private static final float TINT_HOVER = 0.18f;
	private static final float BORDER = 0.75f;
	private static final float DEAD_STRENGTH = 0.4f;
	private static final int BACKDROP = 0x99000000;
	private static final int TITLE_COLOR = 0xFFB0B0B8;
	private static final int HINT_COLOR = 0xFF8E8E93;
	private static final int TITLE_ABOVE = 34;
	private static final int HINT_ABOVE = 22;
	/** The option row under the cards: its distance from them, its boxes, and the spaced title's width over its plain width. */
	private static final int OPTIONS_BELOW = 14;
	private static final int OPTION_HEIGHT = 13;
	private static final float OPTION_PAD = 6f;
	private static final float OPTION_GAP = 5f;
	private static final float OPTION_RADIUS = 3f;
	/** The mark of a switch in the option row, and its gap to the label, in GUI units. */
	private static final int OPTION_MARK = 5;
	private static final float OPTION_MARK_GAP = 4f;
	private static final float TRACKED_WIDTH = 1.2f;
	/**
	 * After a click was sent the overlay steps aside for this long, showing only whom the game leaps to (the server closes the menu with the
	 * leap); if the menu is still open then, the cards come back.
	 */
	private static final long LEAPING_MILLIS = 750;
	/** How often a teammate's skin is looked up again while the menu is open. */
	private static final long SKIN_LOOKUP_MILLIS = 1000;
	private static final int[] KEYS = {InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4};

	private final Toggle keys = add(make().toggle("keys", Component.literal("Keys 1–4"), true), "General");
	private final Choice<LeapOrder.Sort> order = add(make().choice("order", Component.literal("Order"), LeapOrder.Sort.ODIN,
		value -> Component.literal(value.label())), "General");
	private final List<Choice<DungeonClass>> custom = List.of(
		add(make().choice("custom_top_left", Component.literal("Top left"), DungeonClass.ARCHER, value -> Component.literal(value.label())), "Custom order"),
		add(make().choice("custom_top_right", Component.literal("Top right"), DungeonClass.BERSERK, value -> Component.literal(value.label())), "Custom order"),
		add(make().choice("custom_bottom_left", Component.literal("Bottom left"), DungeonClass.HEALER, value -> Component.literal(value.label())),
			"Custom order"),
		add(make().choice("custom_bottom_right", Component.literal("Bottom right"), DungeonClass.MAGE, value -> Component.literal(value.label())),
			"Custom order"));

	/** The players of the open menu by quadrant, the slot of each one's head, and their skins. */
	private final DungeonPlayer[] placed = new DungeonPlayer[LeapOrder.QUADRANTS];
	private final int[] headSlot = new int[LeapOrder.QUADRANTS];
	private final PlayerSkin[] skin = new PlayerSkin[LeapOrder.QUADRANTS];
	private final String[] skinOf = new String[LeapOrder.QUADRANTS];
	private long skinsAt;
	/** Whether the menu's heads have arrived: until then a card without its head is only waiting, not missing. */
	private boolean menuFilled;
	private final LeapLayout layout = new LeapLayout();
	private final float[] optionX = new float[2];
	private final float[] optionWidth = new float[2];
	private int optionsY = Integer.MIN_VALUE;
	/** The option row's labels; the order's is remade only when the order changes. */
	private final String[] optionLabels = {"", "Leap message in party chat"};
	private final boolean[] optionOn = {true, false};
	private LeapOrder.Sort orderShown;
	/** The click just sent: on which menu, when, and to whom; the overlay steps aside meanwhile. */
	private Screen leapScreen;
	private long leapAt;
	private String leapName = "";
	/** The last click on the overlay, for the debug view "skyblock.leap". */
	private String lastClick = "";

	public DungeonLeapFeature() {
		super("dungeon_leap", "Leap overlay", "Leap cards; one click sends one click.", false);
		iconRgb(SystemColors.BLUE_RGB);
		iconName("portal");
		summary("Fast, by class");
		for (Choice<DungeonClass> quadrant : custom) {
			quadrant.visibleWhen(() -> order.get() == LeapOrder.Sort.CUSTOM);
		}
	}

	/** @return whether the overlay covers this screen: the leap menu, in a dungeon */
	public boolean active(Screen screen) {
		return isEnabled() && leapMenu(screen);
	}

	/** @return whether a screen is the game's Spirit Leap (or Infinileap) menu, in a dungeon, with or without the overlay */
	public static boolean leapMenu(Screen screen) {
		if (!Dungeon.in() || !(screen instanceof ContainerScreen)) {
			return false;
		}
		String title = screen.getTitle().getString();
		for (String leap : TITLES) {
			if (leap.equals(title)) {
				return true;
			}
		}
		return false;
	}

	/** The menu was laid out: its slots go out of the way, and the players are placed. */
	public void layout(ContainerScreen screen) {
		List<Slot> slots = screen.getMenu().slots;
		for (Slot slot : slots) {
			((SlotAccess) slot).evskyblock$setX(OFF);
			((SlotAccess) slot).evskyblock$setY(OFF);
		}
		skinsAt = 0;
		place(screen);
	}

	/** Finds the heads in the menu and puts the players into the quadrants in the chosen order. */
	private void place(ContainerScreen screen) {
		Minecraft client = Minecraft.getInstance();
		String self = client.player == null ? "" : client.player.getName().getString();
		List<DungeonPlayer> others = new ArrayList<>();
		for (DungeonPlayer player : Dungeon.party()) {
			if (!player.name().equals(self)) {
				others.add(player);
			}
		}
		int[] quadrants = new int[DungeonClass.values().length];
		java.util.Arrays.fill(quadrants, -1);
		for (int i = 0; i < custom.size(); i++) {
			quadrants[custom.get(i).get().ordinal()] = i;
		}
		DungeonPlayer[] order = LeapOrder.place(others, this.order.get(), quadrants);
		menuFilled = anyHead(screen);
		long now = System.currentTimeMillis();
		boolean lookUp = now - skinsAt >= SKIN_LOOKUP_MILLIS;
		for (int i = 0; i < LeapOrder.QUADRANTS; i++) {
			placed[i] = order[i];
			headSlot[i] = order[i] == null ? -1 : headOf(screen, order[i].name());
			String name = order[i] == null ? null : order[i].name();
			if (lookUp || !java.util.Objects.equals(name, skinOf[i])) {
				skinOf[i] = name;
				skin[i] = name == null ? null : skinOf(client, name);
			}
		}
		if (lookUp) {
			skinsAt = now;
		}
	}

	/** @return the skin the game has for a teammate (from the player list), or the game's default skin for that name */
	private static PlayerSkin skinOf(Minecraft client, String name) {
		PlayerInfo info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(name);
		return info != null ? info.getSkin() : DefaultPlayerSkin.get(UUIDUtil.createOfflinePlayerUUID(name));
	}

	/** @return whether the menu shows any player head yet */
	private static boolean anyHead(ContainerScreen screen) {
		List<Slot> slots = screen.getMenu().slots;
		int chest = Math.min(screen.getMenu().getRowCount() * 9, slots.size());
		for (int i = 0; i < chest; i++) {
			if (slots.get(i).getItem().is(Items.PLAYER_HEAD)) {
				return true;
			}
		}
		return false;
	}

	/** @return the slot of a player's head in the menu, by the name on it, or -1 */
	private static int headOf(ContainerScreen screen, String name) {
		List<Slot> slots = screen.getMenu().slots;
		int chest = screen.getMenu().getRowCount() * 9;
		for (int i = 0; i < chest && i < slots.size(); i++) {
			ItemStack stack = slots.get(i).getItem();
			if (stack.is(Items.PLAYER_HEAD)) {
				String shown = TextColors.noColors(stack.getHoverName().getString()).strip();
				int space = shown.lastIndexOf(' ');
				if ((space < 0 ? shown : shown.substring(space + 1)).equalsIgnoreCase(name)) {
					return i;
				}
			}
		}
		return -1;
	}

	/** @return whether the overlay stands aside on this menu: a click was sent to it a moment ago */
	private boolean leaping(Screen screen) {
		return screen == leapScreen && System.currentTimeMillis() - leapAt < LEAPING_MILLIS;
	}

	/** Draws the cards over the dimmed world, in the Lumio look: glass cards, each in its player's class color. Nothing fades in. */
	public void draw(ContainerScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		// the heads arrive with the menu's contents: placed again until all are there
		place(screen);
		layout.fit(screen.width, screen.height);
		Minecraft client = Minecraft.getInstance();
		graphics.fill(0, 0, screen.width, screen.height, BACKDROP);
		Canvas ui = Draw.hudCanvas(graphics, 0xFF000000 | MainSettings.accentRgb(), 0f, false);
		int top = Math.round(layout.top());
		if (leaping(screen)) {
			// the click went out: the cards step aside at once, and only whom the game leaps to shows
			String text = "Leaping to " + leapName;
			ui.textAtScaledBold(text, screen.width / 2f - ui.boldWidthScaled(text, TextScale.HEADING) / 2f, screen.height / 2f - 5f, TextScale.HEADING,
				0xFFFFFFFF);
			return;
		}
		// the title small and spaced out, as the section labels of the menus (their spacing is about a fifth more than the plain width)
		String title = "SPIRIT LEAP";
		ui.sectionLabel(title, screen.width / 2f - ui.boldWidthScaled(title, TextScale.SMALL) * TRACKED_WIDTH / 2f, top - TITLE_ABOVE, TITLE_COLOR);
		String hint = keys.get() ? "Click a card or press 1–4 · Esc closes" : "Click a card · Esc closes";
		ui.textAtScaled(hint, screen.width / 2f - ui.widthScaled(hint, TextScale.SMALL) / 2f, top - HINT_ABOVE, TextScale.SMALL, HINT_COLOR);
		int hovered = layout.quadrantAt(mouseX, mouseY);
		for (int i = 0; i < LeapOrder.QUADRANTS; i++) {
			// only real teammates: a place without one stays empty, the others keep their places
			if (placed[i] != null) {
				drawCard(ui, graphics, client, i, hovered == i);
			}
		}
		drawOptions(ui, screen, Math.round(layout.top() + layout.height()) + OPTIONS_BELOW, mouseX, mouseY);
	}

	private void drawCard(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client, int quadrant, boolean hovered) {
		DungeonPlayer player = placed[quadrant];
		boolean missing = menuFilled && headSlot[quadrant] < 0;
		boolean usable = !player.dead() && headSlot[quadrant] >= 0;
		boolean over = usable && hovered;
		float s = layout.scale();
		int x = Math.round(layout.cardX(quadrant));
		int y = Math.round(layout.cardY(quadrant));
		int width = Math.round(layout.cardWidth());
		int height = Math.round(layout.cardHeight());
		int rgb = player.dungeonClass().rgb();
		int classColor = 0xFF000000 | rgb;
		float strength = player.dead() || missing ? DEAD_STRENGTH : 1f;
		// the glass card, tinted in the class color, with a thin border in it
		HudTheme.panel(ui, x, y, width, height, RADIUS * s, HudTheme.opacity());
		ui.roundedSmooth(x, y, width, height, RADIUS * s, Draw.withOpacity(classColor, (over ? TINT_HOVER : TINT) * strength));
		ui.ring(x, y, width, height, RADIUS * s, 1, Draw.withOpacity(classColor, (over ? 1f : BORDER) * strength));
		// the face from the player's own skin, the hat layer on it, in a ring of the class color
		float faceX = x + PAD * s;
		float faceY = y + (height - FACE * s) / 2f;
		int face = Math.round(FACE * s);
		float ring = FACE_RING * s;
		ui.roundedSmooth(faceX - ring, faceY - ring, face + 2 * ring, face + 2 * ring, (FACE_RADIUS + FACE_RING) * s, Draw.withOpacity(classColor, strength));
		if (skin[quadrant] != null) {
			PlayerFaceExtractor.extractRenderState(graphics, skin[quadrant], Math.round(faceX), Math.round(faceY), face, Draw.withOpacity(0xFFFFFFFF, strength));
		}
		float textX = faceX + face + FACE_TEXT_GAP * s;
		ui.textAtScaledBold(player.name(), textX, faceY + NAME_Y * s, TextScale.HEADING * s, Draw.withOpacity(0xFFFFFFFF, strength));
		String role = player.dungeonClass().label() + (player.dead() ? " · dead" : missing ? " · offline" : "");
		ui.textAtScaledBold(role, textX, faceY + ROLE_Y * s, TextScale.BODY * s, Draw.withOpacity(classColor, strength));
		if (keys.get()) {
			// the number box at the top right, the key that leaps to this card
			float box = KEY_BOX * s;
			float boxX = x + width - PAD * s - box;
			float boxY = y + PAD * s;
			ui.roundedSmooth(boxX, boxY, box, box, KEY_RADIUS * s, Draw.withOpacity(0xFF3A3A3F, KEY_FILL * strength));
			String keyText = String.valueOf(quadrant + 1);
			ui.textAtScaledBold(keyText, boxX + box / 2f - ui.boldWidthScaled(keyText, TextScale.BODY * s) / 2f, boxY + box / 2f - 4f * s, TextScale.BODY * s,
				Draw.withOpacity(0xFFFFFFFF, strength));
		}
		// the distance at the bottom right, under the key
		float lineY = y + height - (PAD + LINE_FROM_BOTTOM) * s;
		String distance = player.dead() ? "—" : distanceTo(client, player.name());
		ui.textAtScaledBold(distance, x + width - PAD * s - ui.boldWidthScaled(distance, TextScale.BODY * s), lineY, TextScale.BODY * s,
			Draw.withOpacity(0xFFFFFFFF, strength));
	}

	private static String distanceTo(Minecraft client, String name) {
		Player entity = findPlayer(client, name);
		return entity == null || client.player == null ? "—" : Math.round(Math.sqrt(entity.distanceToSqr(client.player))) + " m";
	}

	private static Player findPlayer(Minecraft client, String name) {
		if (client.level == null) {
			return null;
		}
		for (Player player : client.level.players()) {
			if (player.getName().getString().equals(name)) {
				return player;
			}
		}
		return null;
	}

	/**
	 * The option row under the cards, small boxes on the HUD's panel (readable over the hotbar) that each switch their setting at once: the order
	 * and the leap message. The switch carries a small mark, filled while on.
	 */
	private void drawOptions(Canvas ui, ContainerScreen screen, int y, int mouseX, int mouseY) {
		if (orderShown != order.get()) {
			orderShown = order.get();
			optionLabels[0] = "Order: " + orderShown.label();
		}
		boolean[] on = optionOn;
		on[1] = SkyBlockFeatures.DUNGEON_ANNOUNCEMENTS.leapMessage();
		float total = -OPTION_GAP;
		for (int i = 0; i < optionLabels.length; i++) {
			total += optionWidth(ui, i) + OPTION_GAP;
		}
		float x = screen.width / 2f - total / 2f;
		float textY = y + (OPTION_HEIGHT - 7) / 2f;
		for (int i = 0; i < optionLabels.length; i++) {
			float width = optionWidth(ui, i);
			boolean over = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + OPTION_HEIGHT;
			optionX[i] = x;
			optionWidth[i] = width;
			HudTheme.panel(ui, Math.round(x), y, Math.round(width), OPTION_HEIGHT, Math.round(OPTION_RADIUS), HudTheme.opacity());
			if (over) {
				ui.roundedSmooth(x, y, width, OPTION_HEIGHT, OPTION_RADIUS, Draw.withOpacity(0xFFFFFFFF, TINT));
			}
			ui.ring(Math.round(x), y, Math.round(width), OPTION_HEIGHT, OPTION_RADIUS, 1, Draw.withOpacity(0xFFFFFFFF, over ? 0.45f : 0.2f));
			float textX = x + OPTION_PAD;
			if (i > 0) {
				int markY = y + (OPTION_HEIGHT - OPTION_MARK) / 2;
				if (on[i]) {
					ui.roundedSmooth(textX, markY, OPTION_MARK, OPTION_MARK, 1.5f, SystemColors.GREEN);
				} else {
					ui.ring(Math.round(textX), markY, OPTION_MARK, OPTION_MARK, 1.5f, 1, Draw.withOpacity(0xFFFFFFFF, 0.5f));
				}
				textX += OPTION_MARK + OPTION_MARK_GAP;
			}
			ui.textAtScaled(optionLabels[i], textX, textY, TextScale.SMALL, Draw.withOpacity(0xFFFFFFFF, on[i] ? 0.95f : 0.6f));
			x += width + OPTION_GAP;
		}
		optionsY = y;
	}

	private float optionWidth(Canvas ui, int index) {
		float mark = index > 0 ? OPTION_MARK + OPTION_MARK_GAP : 0;
		return ui.widthScaled(optionLabels[index], TextScale.SMALL) + mark + 2 * OPTION_PAD;
	}

	/** @return whether a click was on an option of the row, which then switched its setting */
	private boolean clickOption(double mouseX, double mouseY) {
		if (mouseY < optionsY || mouseY >= optionsY + OPTION_HEIGHT) {
			return false;
		}
		for (int i = 0; i < optionX.length; i++) {
			if (mouseX >= optionX[i] && mouseX < optionX[i] + optionWidth[i]) {
				switch (i) {
					case 0 -> order.set(LeapOrder.Sort.values()[(order.get().ordinal() + 1) % LeapOrder.Sort.values().length]);
					default -> SkyBlockFeatures.DUNGEON_ANNOUNCEMENTS.leapMessage(!SkyBlockFeatures.DUNGEON_ANNOUNCEMENTS.leapMessage());
				}
				dev.tim1337.lumio.api.LumioApi.saveSoon();
				return true;
			}
		}
		return false;
	}

	/** A click on the overlay: in a card's quarter of the grid, at most one click on that player's head; anywhere else, nothing. @return whether it was used */
	public boolean mouseClicked(ContainerScreen screen, double mouseX, double mouseY, int button) {
		if (!leaping(screen) && clickOption(mouseX, mouseY)) {
			return true;
		}
		layout.fit(screen.width, screen.height);
		int quadrant = layout.quadrantAt(mouseX, mouseY);
		if (quadrant >= 0) {
			leap(screen, quadrant, "click");
		}
		return true;
	}

	/** Keys 1 to 4: at most one click on that quadrant's head. @return whether the key was used */
	public boolean keyPressed(ContainerScreen screen, int key) {
		if (!keys.get()) {
			return false;
		}
		for (int i = 0; i < KEYS.length; i++) {
			if (key == KEYS[i]) {
				leap(screen, i, "key");
				return true;
			}
		}
		return false;
	}

	/**
	 * Sends one click on a quadrant's head, at once, as the player's own click would; nothing for a dead player, an empty quadrant, a head the menu
	 * has not sent, or while the overlay stands aside after a click. The heads are looked up again first, so a head that arrived since the last
	 * frame counts.
	 */
	private void leap(ContainerScreen screen, int quadrant, String how) {
		Minecraft client = Minecraft.getInstance();
		if (client.gameMode == null || client.player == null) {
			return;
		}
		boolean leaping = leaping(screen);
		if (!leaping) {
			place(screen);
		}
		DungeonPlayer player = placed[quadrant];
		int slot = headSlot[quadrant];
		LeapClick.Outcome outcome = LeapClick.decide(player, slot, menuFilled, leaping);
		if (outcome == LeapClick.Outcome.SENT) {
			ItemStack head = screen.getMenu().getSlot(slot).getItem().copy();
			client.gameMode.handleContainerInput(screen.getMenu().containerId, slot, LeapClick.BUTTON, LeapClick.INPUT, client.player);
			keepCursorEmpty(screen.getMenu(), slot, head);
			leapScreen = screen;
			leapAt = System.currentTimeMillis();
			leapName = player.name();
		}
		if (DebugHooks.ACTIVE) {
			lastClick = "{\"at\":" + System.currentTimeMillis() + ",\"how\":\"" + how + "\",\"quadrant\":" + quadrant + ",\"slot\":" + slot + ",\"outcome\":\""
				+ outcome.label() + "\",\"menu_filled\":" + menuFilled + "}";
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Leap overlay: " + how + " on quadrant " + (quadrant + 1) + " (" + (player == null ? "nobody" : "a player")
				+ ", head slot " + slot + "): " + outcome.label());
		}
	}

	/**
	 * The game guesses at once that a normal click picks the head up, and shows it on the cursor until the server answers (the vanilla menu draws
	 * it over the overlay). Hypixel's leap menu never lets a head be taken, so that guess is taken back here, on this side only: the head stays in
	 * its slot and the cursor stays empty. The click that went out is unchanged, and nothing more is sent.
	 */
	private static void keepCursorEmpty(AbstractContainerMenu menu, int slot, ItemStack head) {
		if (!head.isEmpty() && ItemStack.matches(menu.getCarried(), head) && menu.getSlot(slot).getItem().isEmpty()) {
			menu.setCarried(ItemStack.EMPTY);
			menu.getSlot(slot).set(head);
		}
	}

	/** @return for the debug view "skyblock.leap": the last click on the overlay as one JSON line, or nothing */
	public List<String> debugLines() {
		return lastClick.isEmpty() ? List.of() : List.of(lastClick);
	}
}
