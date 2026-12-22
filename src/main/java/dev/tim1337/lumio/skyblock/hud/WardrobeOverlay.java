package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.MainSettings;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.ui.SlotLayer;
import dev.tim1337.lumio.api.experimental.ui.UiSounds;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.PetItems;
import dev.tim1337.lumio.skyblock.data.PetTracker;
import dev.tim1337.lumio.skyblock.data.PlayedProfile;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;
import dev.tim1337.lumio.skyblock.mixin.accessor.ContainerScreenAccess;
import dev.tim1337.lumio.skyblock.mixin.accessor.GuiStateAccess;
import dev.tim1337.lumio.skyblock.mixin.accessor.SlotAccess;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The game's Wardrobe menu as one window per page, under a small bar: every slot as a tall card with the player wearing that set, drawn large, at the same place on every page; a page's head is one slim
 * line. All windows have one size; the open page is in full color, the others greyed, as last seen, and nothing moves when the page changes. As with the storage overlay it is not a screen of its
 * own: nothing is sent to open it, and no slot of the game is left on the screen. A click on a bright card is one click on its button, a click on a greyed one one click on the game's page button. "Edit" shows the game's own menu, to move pieces, and goes
 * back. The models are drawn once per change into one image ({@link WardrobeModelRenderer}), with a player that exists only here: it never enters the world, and nothing about it is sent. Measures and tones are in {@link WardrobeWindows} and
 * {@link WardrobeCardLook}.
 */
public final class WardrobeOverlay {
	private static final int COLUMNS = WardrobeMenu.SETS;
	private static final int OFF = -10000;
	private static final int CHIP_GAP = 5;
	private static final int BAR_PAD = 4;
	/** The room between a name and the number under it: a name, where the player gave one or asked for the sets' names, stands over the feet. */
	private static final int NAME_GAP = 2;
	/** How tall and how wide a model is, in blocks, with its armor, turned as far as it turns. */
	private static final float BLOCKS_TALL = 2.05f;
	private static final float BLOCKS_WIDE = 1.3f;
	/** Where a model shows its pieces across: a share of its height, from the middle. */
	private static final float PIECES_ACROSS = 0.3f;
	/** Room under the feet in the image: the boots reach a little below them, and must stay out of the cell of the row below. */
	private static final int FEET_ROOM = 3;
	/** And the boots' own reach below the feet, which grows with the model: in blocks. */
	private static final float FEET_BLOCKS = 0.1f;
	/** Room over the helmet in the image, so nothing of it is cut off. */
	private static final int HEAD_ROOM = 1;
	/** The image of the figures is a little sharper than the screen. */
	private static final float IMAGE_DENSITY = 1.25f;
	/** How far a model stands turned, and how it follows the mouse, as the game's inventory model does. */
	private static final float STANDING_TURN_DEGREES = 22f;
	private static final float FOLLOW_DEGREES = 20f;
	private static final float FOLLOW_DISTANCE = 40f;
	private static final int FULL_LIGHT = 15728880;
	/** The stand-in player never enters the world, but the game asks every entity it draws for an id. */
	private static final int STAND_ID = -1337;
	/** Which part of a model is which piece, from the top. */
	private static final float[] PIECE_ENDS = {0.27f, 0.54f, 0.8f, 1f};
	private static final float SCROLL_STEP = 40f;
	private static final float SCROLL_RATE = 18f;
	/** A greyed page: everything in its window a little dimmer. */
	private static final float GREYED_OPACITY = 0.68f;
	/** The open page's window: a thin frame in the accent. */
	private static final float OPEN_FRAME = 0.45f;
	private static final float HOVER_RATE = 16f;
	private static final float CARD_RADIUS = Radius.LG;
	private static final float CARD_LINE = 0.09f;
	private static final float CARD_LINE_HOVER = 0.4f;
	/** An empty slot's dashed outline (its dashes: {@link WardrobeWindows#dashes}): how strong it is. */
	private static final float EMPTY_LINE = 0.16f;
	/** A quarter of a turn, the arc of one rounded corner; and a square corner piece's reach along each side, where arcs cannot be drawn. */
	private static final float QUARTER = 0.25f;
	private static final int DASH_CORNER = 4;
	private static final float EMPTY_LINE_HOVER = 0.3f;
	/** A locked slot: a quiet card, its line, its lock and its number. */
	private static final float LOCKED_LINE = 0.06f;
	private static final float LOCKED_TEXT = 0.36f;
	private static final int LOCKED_ICON = 10;
	/** The worn set: its tinted background, its frame in real pixels, its glow. */
	private static final float WORN_TINT = 0.14f;
	private static final float WORN_FRAME_PIXELS = 2.5f;
	private static final float WORN_GLOW = 0.35f;
	/** A page's slim head line: its dot, and its small text, the cap height of which is 3.5 at size 1 above and below the middle. */
	private static final int DOT = 3;
	private static final float BAR_TEXT = 0.75f;
	private static final float HALF_CAP = 3.5f;
	private static final float HEAD_SPACE = 3f;
	private static final float DOT_OFF = 0.25f;
	private static final int STAR_SIZE = WardrobeWindows.STAR_SIZE;
	private static final int STAR_INSET = WardrobeWindows.STAR_INSET;
	private static final int STAR_COLOR = 0xFFFFD60A;
	private static final float SHADOW_OPACITY = 0.3f;
	private static final String WORN_TAG = "WORN";
	private static final float TAG_SCALE = TextScale.SMALL * 0.75f;
	private static final int TAG_HEIGHT = 9;
	private static final int TAG_PAD = 3;
	private static final String GLASS_PANE = "glass_pane";
	private static final String SETTINGS_TIP = "Wardrobe settings";
	private static final String TITLE = "Wardrobe";
	private static final String FAVORITES = "Favorites only";
	private static final String EDIT = "Edit";
	private static final String EMPTY = "Empty";
	private static final String PAGE_OPEN = "open";
	/** The hint row under the last page: a word in bold, and the rest. */
	private static final String[][] HINTS = {{"Click", " a set to wear it"}, {"Click", " a greyed page to open it"}, {"Star", " marks a favorite"}};
	private static final int GREYED_HINT = 1;
	private static final float HINT_SPACE = 11f;
	private static final int HINT_PAD = 5;
	/** A row of a name, at size 1. */
	private static final float NAME_LINE = 10f;
	private static final int DECODED_MOST = 2 * WardrobeBook.SLOTS_MOST * WardrobeMenu.PIECE_ROWS;
	private static final long FRESH_OPEN_NANOS = 1_500_000_000L;
	/** How long the menu has to stay as it is before it is read, with all of a page's buttons there. */
	private static final long SETTLE_MILLIS = 80L;
	/** The same with some of the buttons missing: they may never come. */
	private static final long SETTLE_PARTLY_MILLIS = 500L;
	private static final float BACKDROP_FADE_SECONDS = 0.15f;
	private static final long NANOS_PER_SECOND = 1_000_000_000L;
	private static final float LONGEST_FRAME_SECONDS = 0.1f;
	/** A head's skin arrives a moment after it is asked for: the image is drawn again after these times since a change, in ms. */
	private static final long[] DRAW_AGAIN_MS = {1000L, 3000L, 8000L};

	private static final int[] favoritesBox = new int[4];
	private static final int[] editBox = new int[4];
	private static final int[] settingsBox = new int[4];
	private static final int[] backBox = new int[4];
	private static final float[] onScreen = new float[4];
	/** The empty cards' dashes, for the card size they were laid out for. */
	private static int dashedWidth = -1;
	private static int dashedHeight = -1;
	private static int[] dashesAcross = new int[0];
	private static int[] dashesDown = new int[0];
	private static final Map<String, ItemStack> decoded = new HashMap<>();
	/** Each slot's way to being under the mouse. */
	private static final float[] hoverAmount = new float[WardrobeBook.SLOTS_MOST + 1];
	/** The windows this frame: their pages and tops. */
	private static final int[] windowPage = new int[WardrobeBook.PAGES_MOST];
	private static final float[] windowTop = new float[WardrobeBook.PAGES_MOST];

	private static WardrobeBook book;
	private static Object screenFor;
	private static boolean wardrobeResult;
	private static WardrobeMenu.Page page;
	private static Object readFor;
	private static int stateFor = -1;
	private static long lastSeen;
	/** When a real opening began, for the fade of the backdrop, which a page switch leaves alone. */
	private static long openedAt;
	/** When the menu's contents last changed, and whether that is not read yet. */
	private static long menuChangedAt;
	private static boolean unread;
	private static long lastFrame;
	private static boolean editing;
	private static WardrobeWindows.Sizes sizes = new WardrobeWindows.Sizes(1, 1, 1, 1);
	private static int screenWidth;
	private static int screenHeight;
	private static int windowCount;
	private static int gridTop;
	private static float scroll;
	private static float scrollShown;
	private static float contentHeight;
	private static List<Integer> cards = List.of();
	private static int renaming;
	private static String nameDraft = "";
	/** The first opening after the menu was closed puts the open page in view and shows the windows at rest. */
	private static boolean freshOpen;
	private static int hoveredNumber;

	private static RemotePlayer stand;
	private static Object standFor;
	private static List<WardrobeModelRenderer.Model> models = List.of();
	private static int version;
	private static boolean modelsStale = true;
	private static long changedAt;
	private static int drawAgain;
	private static double followedX = Double.NaN;
	private static double followedY = Double.NaN;
	private static int cellWidth = 1;
	private static int cellHeight = 1;
	private static int imageRows = 1;

	/** Slots' places in the game's own menu, kept to give them back for "Edit". */
	private static Object placesFor;
	private static int[] placeX = new int[0];
	private static int[] placeY = new int[0];
	private static int imageWidth;
	private static int imageHeight;

	private WardrobeOverlay() {
	}

	/** Draws the way back over the game's menu while it is being edited. */
	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.shared("wardrobe").tick(WardrobeOverlay::release));
		SlotLayer.add(FeatureGuard.shared("wardrobe way back").slots((screen, graphics, mouseX, mouseY) -> {
			if (screen instanceof ContainerScreen chest && editing(chest)) {
				drawBack(chest, graphics, mouseX, mouseY);
			}
		}));
	}

	/** Lets go of all that belongs to the menu once no screen has been open for a moment: a page switch may pass through none, and keeps all of it (its settings page opens over it and comes back to it): the stand-in player holds on to the world it was made in. */
	private static void release(Minecraft client) {
		if (stand != null && client.gui.screen() == null && System.nanoTime() - lastSeen > FRESH_OPEN_NANOS) {
			stand = null;
			standFor = null;
			models = List.of();
			modelsStale = true;
			decoded.clear();
			screenFor = null;
			readFor = null;
			placesFor = null;
		}
	}

	/** @return whether a screen is the Wardrobe menu, with the feature on. Asked for every slot: a screen's title does not change, so it is checked once per screen */
	private static boolean wardrobe(Object screen) {
		if (!(screen instanceof ContainerScreen chest) || !SkyBlockFeatures.WARDROBE.isEnabled() || !SkyBlockFeatures.SKYBLOCK_ON.get()) {
			return false;
		}
		if (screen != screenFor) {
			screenFor = screen;
			page = WardrobeMenu.page(chest.getTitle().getString());
			wardrobeResult = page != null && chest.getMenu().getRowCount() > WardrobeMenu.BUTTON_ROW;
			if (wardrobeResult && System.nanoTime() - lastSeen > FRESH_OPEN_NANOS) {
				// a page switch opens a new menu as well; only a real opening starts over
				editing = false;
				renaming = 0;
				freshOpen = true;
				openedAt = System.nanoTime();
			}
		}
		return wardrobeResult;
	}

	/** @return whether the overlay covers this screen */
	public static boolean active(Object screen) {
		return wardrobe(screen) && !editing;
	}

	/** @return whether the game's own menu is shown for editing */
	public static boolean editing(Object screen) {
		return editing && wardrobe(screen);
	}

	/** Moves the game's slots out of the way: nothing of the menu is on the screen, and nothing can be clicked by accident. */
	public static void layout(ContainerScreen screen) {
		var access = (ContainerScreenAccess) screen;
		var slots = screen.getMenu().slots;
		// a page's menu is still drawn for a moment after the next page's opened (Lumio's stand-in): its slots are away already, and the places kept are the new menu's
		if (screen != placesFor && (slots.isEmpty() || slots.get(0).x != OFF)) {
			placesFor = screen;
			imageWidth = access.evskyblock$width();
			imageHeight = access.evskyblock$height();
			placeX = new int[slots.size()];
			placeY = new int[slots.size()];
			for (int i = 0; i < slots.size(); i++) {
				placeX[i] = slots.get(i).x;
				placeY[i] = slots.get(i).y;
			}
		}
		access.evskyblock$setLeft(0);
		access.evskyblock$setTop(0);
		access.evskyblock$setWidth(screen.width);
		access.evskyblock$setHeight(screen.height);
		for (Slot slot : slots) {
			((SlotAccess) slot).evskyblock$setX(OFF);
			((SlotAccess) slot).evskyblock$setY(OFF);
		}
		read(screen);
		measure(screen);
	}

	/** Gives the game's menu its own places back. */
	private static void restore(ContainerScreen screen) {
		var access = (ContainerScreenAccess) screen;
		if (screen != placesFor) {
			return;
		}
		access.evskyblock$setWidth(imageWidth);
		access.evskyblock$setHeight(imageHeight);
		access.evskyblock$setLeft((screen.width - imageWidth) / 2);
		access.evskyblock$setTop((screen.height - imageHeight) / 2);
		var slots = screen.getMenu().slots;
		for (int i = 0; i < slots.size() && i < placeX.length; i++) {
			((SlotAccess) slots.get(i)).evskyblock$setX(placeX[i]);
			((SlotAccess) slots.get(i)).evskyblock$setY(placeY[i]);
		}
	}

	/** Works out the sizes, and which pages have a window. */
	private static void measure(ContainerScreen screen) {
		screenWidth = screen.width;
		screenHeight = screen.height;
		List<Integer> pages = WardrobeWindows.windowsOf(cards);
		windowCount = Math.min(pages.size(), windowPage.length);
		for (int i = 0; i < windowCount; i++) {
			windowPage[i] = pages.get(i);
		}
		WardrobeWindows.Sizes now = WardrobeWindows.sizes(screen.width, screen.height, book.pages());
		if (!now.equals(sizes)) {
			sizes = now;
			modelsStale = true;
		}
	}

	/** Places the windows: all of one size, one under the other, so a page change moves nothing. */
	private static void placeWindows(float dt) {
		int height = WardrobeWindows.height(windowCount, sizes.windowHeight());
		gridTop = Math.round(WardrobeWindows.start(screenHeight, height)) + WardrobeWindows.BAR + WardrobeWindows.BAR_GAP;
		int room = screenHeight - WardrobeWindows.EDGE - gridTop;
		contentHeight = height;
		float most = Math.max(0f, height - room);
		if (freshOpen) {
			freshOpen = false;
			for (int i = 0; i < windowCount; i++) {
				if (windowPage[i] == page.page()) {
					scroll = WardrobeWindows.top(i, sizes.windowHeight(), 0f);
				}
			}
			scrollShown = Math.clamp(scroll, 0f, most);
		}
		scroll = Math.clamp(scroll, 0f, most);
		scrollShown += (scroll - scrollShown) * (1f - (float) Math.exp(-dt * SCROLL_RATE));
		if (Math.abs(scroll - scrollShown) < 0.5f) {
			scrollShown = scroll;
		}
		for (int i = 0; i < windowCount; i++) {
			windowTop[i] = WardrobeWindows.top(i, sizes.windowHeight(), gridTop - scrollShown);
		}
	}

	/**
	 * Writes where a card is on the screen: x, y, width and height.
	 *
	 * @return whether it has a place
	 */
	private static boolean cardOnScreen(int number) {
		if (!cards.contains(number)) {
			return false;
		}
		int cardPage = WardrobeBook.pageOf(number);
		for (int i = 0; i < windowCount; i++) {
			if (windowPage[i] == cardPage) {
				onScreen[0] = WardrobeWindows.left(screenWidth, sizes.windowWidth()) + WardrobeWindows.cardLeft(number, sizes.cardWidth());
				onScreen[1] = windowTop[i] + WardrobeWindows.cardsTop();
				onScreen[2] = sizes.cardWidth();
				onScreen[3] = sizes.cardHeight();
				return true;
			}
		}
		return false;
	}

	/** @return the slot of the card under the mouse, or 0 */
	private static int cardUnder(double mouseX, double mouseY) {
		if (mouseY < gridTop || mouseY >= screenHeight - WardrobeWindows.EDGE) {
			return 0;
		}
		for (int number : cards) {
			if (cardOnScreen(number) && mouseX >= onScreen[0] && mouseX < onScreen[0] + onScreen[2] && mouseY >= onScreen[1] && mouseY < onScreen[1] + onScreen[3]) {
				return number;
			}
		}
		return 0;
	}

	/** @return how high a card's figure is: the whole card between the star and the number */
	private static int figureHeight() {
		return WardrobeWindows.figureBottom(sizes.cardHeight()) - WardrobeWindows.figureTop();
	}

	/** @return how large a block of a model is on the screen: as tall as its figure's room, never wider than its card */
	private static float figureBlock() {
		return Math.min((figureHeight() - FEET_ROOM - HEAD_ROOM) / (BLOCKS_TALL + FEET_BLOCKS), sizes.cardWidth() / BLOCKS_WIDE);
	}

	/** @return how far above the bottom of its room a model's feet stand */
	private static float feetRoom() {
		return FEET_ROOM + FEET_BLOCKS * figureBlock();
	}

	/** Reads the open page again when the menu changed. */
	private static void read(ContainerScreen screen) {
		book = WardrobeShelf.book(PlayedProfile.id());
		boolean changed = WardrobeShelf.arrived();
		int state = screen.getMenu().getStateId();
		long nowMillis = System.currentTimeMillis();
		if (state != stateFor || screen != readFor) {
			readFor = screen;
			stateFor = state;
			menuChangedAt = nowMillis;
			unread = true;
		}
		if (unread && nowMillis - menuChangedAt >= SETTLE_MILLIS) {
			List<WardrobeBook.Slot> seen = new ArrayList<>(COLUMNS);
			int withButton = 0;
			for (int set = 0; set < COLUMNS; set++) {
				WardrobeBook.Slot slot = readSet(screen, set);
				if (slot.state() != WardrobeMenu.State.UNKNOWN) {
					withButton++;
				}
				seen.add(slot);
			}
			// the server fills the menu a moment after it opens, perhaps in steps. What is known stays on the screen until the whole page is here: a page
			// read half way would draw the players without their armor for a moment. An empty read says nothing about the page
			boolean whole = withButton == COLUMNS;
			if (whole || nowMillis - menuChangedAt >= SETTLE_PARTLY_MILLIS) {
				unread = false;
				if (withButton > 0 && book.see(page.page(), page.pages(), seen)) {
					changed = true;
					WardrobeShelf.save();
				}
			}
			if (DebugHooks.ACTIVE) {
				logMenu(screen);
			}
		}
		if (changed) {
			markChanged();
		}
		List<Integer> now = book.shown();
		if (!now.equals(cards)) {
			cards = now;
		}
	}

	private static void markChanged() {
		modelsStale = true;
		changedAt = System.currentTimeMillis();
		drawAgain = 0;
	}

	private static WardrobeBook.Slot readSet(ContainerScreen screen, int set) {
		var slots = screen.getMenu().slots;
		ItemStack button = slots.get(WardrobeMenu.BUTTON_ROW * COLUMNS + set).getItem();
		String buttonName = plain(button.getHoverName());
		WardrobeMenu.State state = WardrobeMenu.state(buttonName, BuiltInRegistries.ITEM.getKey(button.getItem()).getPath());
		int number = WardrobeMenu.number(buttonName, (page.page() - 1) * COLUMNS + set + 1);
		List<String> pieces = new ArrayList<>(WardrobeMenu.PIECE_ROWS);
		List<String> clean = new ArrayList<>(WardrobeMenu.PIECE_ROWS);
		int color = 0xFFFFFF;
		boolean first = true;
		for (int row = 0; row < WardrobeMenu.PIECE_ROWS; row++) {
			ItemStack piece = slots.get(row * COLUMNS + set).getItem();
			if (emptyPlace(piece)) {
				pieces.add("");
				continue;
			}
			pieces.add(PetItems.encodeIcon(piece));
			String id = ItemGains.idOf(piece);
			clean.add(id == null ? plain(piece.getHoverName()) : SkyBlockPrices.nameOf(id));
			if (first) {
				color = nameRgb(piece.getHoverName(), color);
				first = false;
			}
		}
		String rank = state == WardrobeMenu.State.LOCKED ? WardrobeMenu.neededRank(loreOf(button)) : null;
		return new WardrobeBook.Slot(number, state, rank, List.copyOf(pieces), clean.isEmpty() ? "" : WardrobeMenu.setName(clean), color);
	}

	/** @return whether a stack in a piece's place is no piece: the server's glass pane there, whatever it is named */
	private static boolean emptyPlace(ItemStack stack) {
		return stack.isEmpty() || ItemGains.idOf(stack) == null && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith(GLASS_PANE);
	}

	private static void logMenu(ContainerScreen screen) {
		var slots = screen.getMenu().slots;
		for (int set = 0; set < COLUMNS; set++) {
			ItemStack button = slots.get(WardrobeMenu.BUTTON_ROW * COLUMNS + set).getItem();
			String name = plain(button.getHoverName());
			WardrobeMenu.State state = WardrobeMenu.state(name, BuiltInRegistries.ITEM.getKey(button.getItem()).getPath());
			if (state == WardrobeMenu.State.UNKNOWN || state == WardrobeMenu.State.LOCKED && WardrobeMenu.neededRank(loreOf(button)) == null) {
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.PANELS, "Wardrobe: a button that could not be read: {} / {}", name, loreOf(button));
				}
			}
		}
		for (int i = (WardrobeMenu.BUTTON_ROW + 1) * COLUMNS; i < (WardrobeMenu.BUTTON_ROW + 2) * COLUMNS && i < slots.size(); i++) {
			ItemStack item = slots.get(i).getItem();
			if (!item.isEmpty() && !StorageOverlay.isFiller(item)) {
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.PANELS, "Wardrobe: the last row has {} at {}", plain(item.getHoverName()), i);
				}
			}
		}
	}

	private static String plain(Component text) {
		return TextColors.noColors(text.getString()).strip();
	}

	private static List<String> loreOf(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return List.of();
		}
		List<String> lines = new ArrayList<>(lore.lines().size());
		for (Component line : lore.lines()) {
			lines.add(plain(line));
		}
		return lines;
	}

	/** @return the color of the first words of a name, as 0xRRGGBB: from its style, or from a color code in its text, as the server may send it */
	private static int nameRgb(Component name, int otherwise) {
		Optional<Integer> found = name.visit((Style style, String text) -> {
			if (text.isBlank()) {
				return Optional.empty();
			}
			if (text.length() > 1 && text.charAt(0) == '§') {
				ChatFormatting code = ChatFormatting.getByCode(text.charAt(1));
				TextColor color = code == null ? null : TextColor.fromLegacyFormat(code);
				if (color != null) {
					return Optional.of(color.getValue());
				}
			}
			return style.getColor() != null ? Optional.of(style.getColor().getValue()) : Optional.empty();
		}, Style.EMPTY);
		return found.orElse(otherwise);
	}

	private static ItemStack stackOf(String encoded) {
		return encoded.isEmpty() ? ItemStack.EMPTY : decoded.computeIfAbsent(encoded, PetItems::decodeIcon);
	}

	/** Builds the model of every slot again, with the stand-in player wearing that slot's set: each has its cell in one image, wherever its card stands. */
	private static void rebuildModels(Minecraft client, double mouseX, double mouseY) {
		if (client.level == null || client.player == null) {
			return;
		}
		if (stand == null || standFor != client.level) {
			stand = new RemotePlayer(client.level, client.player.getGameProfile());
			stand.setId(STAND_ID);
			standFor = client.level;
		}
		if (decoded.size() > DECODED_MOST) {
			decoded.clear();
		}
		boolean follow = SkyBlockFeatures.WARDROBE.followsMouse();
		cellWidth = Math.round(sizes.cardWidth() * IMAGE_DENSITY);
		cellHeight = Math.round(figureHeight() * IMAGE_DENSITY);
		float perBlock = figureBlock() * IMAGE_DENSITY;
		int slots = book.pages() * COLUMNS;
		imageRows = book.pages();
		var renderer = client.getEntityRenderDispatcher();
		EquipmentSlot[] order = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		List<WardrobeModelRenderer.Model> built = new ArrayList<>(slots);
		for (int number = 1; number <= slots; number++) {
			WardrobeBook.Slot slot = book.slot(number);
			for (int row = 0; row < order.length; row++) {
				stand.setItemSlot(order[row], slot == null ? ItemStack.EMPTY : stackOf(slot.pieces().get(row)));
			}
			var drawer = renderer.getRenderer(stand);
			if (!(drawer.createRenderState(stand, 1f) instanceof AvatarRenderState state)) {
				continue;
			}
			state.nameTag = null;
			state.shadowPieces.clear();
			state.outlineColor = 0;
			state.lightCoords = FULL_LIGHT;
			state.showHat = client.player.isModelPartShown(PlayerModelPart.HAT);
			state.showJacket = client.player.isModelPartShown(PlayerModelPart.JACKET);
			state.showLeftPants = client.player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
			state.showRightPants = client.player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
			state.showLeftSleeve = client.player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
			state.showRightSleeve = client.player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
			state.showCape = false;
			float turn = STANDING_TURN_DEGREES;
			float look = 0f;
			if (follow && cardOnScreen(number)) {
				turn = (float) Math.atan((onScreen[0] + onScreen[2] / 2f - mouseX) / FOLLOW_DISTANCE) * FOLLOW_DEGREES;
				look = (float) Math.atan((onScreen[1] + onScreen[3] * 0.2f - mouseY) / FOLLOW_DISTANCE) * FOLLOW_DEGREES;
			}
			state.bodyRot = 180f + turn;
			state.yRot = follow ? turn : 0f;
			state.xRot = -look;
			int column = (number - 1) % COLUMNS;
			int row = (number - 1) / COLUMNS;
			built.add(new WardrobeModelRenderer.Model(state, (column + 0.5f) * cellWidth, (row + 1) * cellHeight - feetRoom() * IMAGE_DENSITY, perBlock));
		}
		models = built;
		version++;
		modelsStale = false;
	}

	/** Draws the windows in place of the chest. */
	public static void drawBackground(ContainerScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (renaming != 0) {
			ScreenInput.wantText();
		}
		long now = System.nanoTime();
		float dt = lastFrame == 0L ? 0f : Math.min(LONGEST_FRAME_SECONDS, (float) (now - lastFrame) / NANOS_PER_SECOND);
		lastFrame = now;
		lastSeen = now;
		layout(screen);
		placeWindows(dt);
		Draw.setZoom(1f);
		OverlayBackdrop.draw(Draw.hudCanvas(graphics, 0xFF000000 | MainSettings.accentRgb(), dt, true), graphics, screen.width, screen.height, SkyBlockFeatures.WARDROBE.background(),
			SkyBlockFeatures.WARDROBE.backgroundStrength(), Mth.clamp((float) (now - openedAt) / NANOS_PER_SECOND / BACKDROP_FADE_SECONDS, 0f, 1f));
		drawBar(graphics, dt, mouseX, mouseY);

		Minecraft client = Minecraft.getInstance();
		if (SkyBlockFeatures.WARDROBE.followsMouse() && (mouseX != followedX || mouseY != followedY)) {
			followedX = mouseX;
			followedY = mouseY;
			modelsStale = true;
		}
		if (drawAgain < DRAW_AGAIN_MS.length && System.currentTimeMillis() - changedAt >= DRAW_AGAIN_MS[drawAgain]) {
			drawAgain++;
			modelsStale = true;
		}
		if (modelsStale) {
			rebuildModels(client, mouseX, mouseY);
		}
		hoveredNumber = renaming == 0 ? cardUnder(mouseX, mouseY) : 0;
		float hoverStep = MainSettings.animations() ? 1f - (float) Math.exp(-dt * HOVER_RATE) : 1f;
		for (int number = 1; number < hoverAmount.length; number++) {
			hoverAmount[number] += ((number == hoveredNumber ? 1f : 0f) - hoverAmount[number]) * hoverStep;
		}

		int clipLeft = 0;
		int clipTop = gridTop;
		graphics.enableScissor(clipLeft, clipTop, screen.width, screen.height - WardrobeWindows.EDGE);
		for (int i = 0; i < windowCount; i++) {
			if (windowVisible(i)) {
				drawWindowBack(graphics, i, dt);
			}
		}
		graphics.nextStratum();
		addFigures(graphics);
		graphics.nextStratum();
		for (int i = 0; i < windowCount; i++) {
			if (windowVisible(i)) {
				drawWindowFront(graphics, i, dt, mouseX, mouseY);
			}
		}
		if (windowCount > 0) {
			drawHints(canvas(graphics, dt), windowTop[windowCount - 1] + sizes.windowHeight() + WardrobeWindows.HINT_GAP);
		}
		graphics.disableScissor();
		Canvas ui = canvas(graphics, dt);
		drawScrollBar(ui);
		if (cards.isEmpty()) {
			String none = "No favorites yet";
			ui.textAtScaled(none, (screen.width - ui.widthScaled(none, TextScale.SMALL)) / 2f, gridTop + 8f, TextScale.SMALL, HudTheme.secondary());
		}
		if (hoveredNumber != 0) {
			ItemStack piece = pieceUnder(hoveredNumber, mouseX, mouseY);
			if (!piece.isEmpty()) {
				graphics.setTooltipForNextFrame(client.font, piece, mouseX, mouseY);
			}
		}
	}

	private static Canvas canvas(GuiGraphicsExtractor graphics, float dt) {
		return Draw.hudCanvas(graphics, 0xFF000000 | MainSettings.accentRgb(), dt, true);
	}

	private static boolean windowVisible(int window) {
		return windowTop[window] + sizes.windowHeight() > gridTop && windowTop[window] < screenHeight;
	}

	/** The title and the buttons, each on a small panel of its own above the windows. */
	private static void drawBar(GuiGraphicsExtractor graphics, float dt, int mouseX, int mouseY) {
		Canvas ui = canvas(graphics, dt);
		int left = (screenWidth - sizes.windowWidth()) / 2;
		int right = left + sizes.windowWidth();
		int top = gridTop - WardrobeWindows.BAR - WardrobeWindows.BAR_GAP;
		// the overlay's column: the HUD behind it keeps clear of it, and shows beside it
		ScreenRoom.hud(left, top, sizes.windowWidth(), Math.min(screenHeight - top, WardrobeWindows.BAR + WardrobeWindows.BAR_GAP + Math.round(contentHeight)));
		int favoritesWidth = PanelKit.chipWidth(ui, FAVORITES);
		int editWidth = PanelKit.chipWidth(ui, EDIT);
		int buttonsWidth = 2 * BAR_PAD + favoritesWidth + editWidth + SettingsButton.SIZE + 2 * CHIP_GAP;
		int buttonsLeft = right - buttonsWidth;
		HudTheme.panel(ui, buttonsLeft, top, buttonsWidth, WardrobeWindows.BAR, Radius.LG, HudTheme.opacity());
		int chipTop = top + (WardrobeWindows.BAR - PanelKit.CHIP_HEIGHT) / 2;
		place(favoritesBox, buttonsLeft + BAR_PAD, chipTop, favoritesWidth, PanelKit.CHIP_HEIGHT);
		place(editBox, favoritesBox[0] + favoritesWidth + CHIP_GAP, chipTop, editWidth, PanelKit.CHIP_HEIGHT);
		place(settingsBox, editBox[0] + editWidth + CHIP_GAP, top + (WardrobeWindows.BAR - SettingsButton.SIZE) / 2, SettingsButton.SIZE, SettingsButton.SIZE);
		PanelKit.chip(ui, favoritesBox, FAVORITES, book.favoritesOnly(), mouseX, mouseY);
		PanelKit.chip(ui, editBox, EDIT, false, mouseX, mouseY);
		SettingsButton.draw(ui, graphics, settingsBox, SETTINGS_TIP, mouseX, mouseY);

		float titleWidth = ui.boldWidthScaled(TITLE, 1f);
		String summary = book.summary();
		float room = buttonsLeft - left - 2 * BAR_PAD - 2 * CHIP_GAP - titleWidth - CHIP_GAP;
		String shown = ui.fitScaled(summary, Math.max(0f, room), TextScale.SMALL);
		int titleBar = Math.round(2 * BAR_PAD + 2f + titleWidth + CHIP_GAP + ui.widthScaled(shown, TextScale.SMALL));
		HudTheme.panel(ui, left, top, titleBar, WardrobeWindows.BAR, Radius.LG, HudTheme.opacity());
		ui.textAtScaledBold(TITLE, left + BAR_PAD + 1f, top + 7f, 1f, HudTheme.text());
		ui.textAtScaled(shown, left + BAR_PAD + 1f + titleWidth + CHIP_GAP, top + 8f, TextScale.SMALL, HudTheme.secondary());
	}

	private static void place(int[] box, int x, int y, int width, int height) {
		box[0] = x;
		box[1] = y;
		box[2] = width;
		box[3] = height;
	}

	/** Moves the drawing into a window. */
	private static void enterWindow(GuiGraphicsExtractor graphics, int window) {
		var pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(WardrobeWindows.left(screenWidth, sizes.windowWidth()), windowTop[window]);
	}

	private static void leaveWindow(GuiGraphicsExtractor graphics) {
		graphics.pose().popMatrix();
		Draw.setAlpha(1f);
	}

	private static WardrobeCardLook.Kind kindOf(int number) {
		WardrobeBook.Slot slot = book.slot(number);
		return WardrobeCardLook.kind(slot == null ? null : slot.state(), slot != null && slot.hasPieces(), WardrobeBook.pageOf(number) == page.page());
	}

	/** @return whether a slot's card shows its figure: only a set with pieces; empty, locked and unseen slots show none */
	private static boolean showsFigure(int number) {
		WardrobeBook.Slot slot = book.slot(number);
		return slot != null && slot.hasPieces() && slot.state() != WardrobeMenu.State.LOCKED;
	}

	/** @return how strong everything in a page's window is drawn: the open page in full, the others greyed */
	private static float windowOpacity(int pageNumber) {
		return pageNumber == page.page() ? 1f : GREYED_OPACITY;
	}

	/** The window's panel, its head and its cards' backs. */
	private static void drawWindowBack(GuiGraphicsExtractor graphics, int window, float dt) {
		enterWindow(graphics, window);
		Canvas ui = canvas(graphics, dt);
		int pageNumber = windowPage[window];
		boolean open = pageNumber == page.page();
		Draw.setAlpha(windowOpacity(pageNumber));
		HudTheme.panel(ui, 0, 0, sizes.windowWidth(), sizes.windowHeight(), Radius.XL, HudTheme.opacity());
		if (open) {
			ui.ring(0, 0, sizes.windowWidth(), sizes.windowHeight(), Radius.XL, 1, Draw.withOpacity(0xFF000000 | MainSettings.accentRgb(), OPEN_FRAME));
		}
		drawHeader(ui, pageNumber, open);
		for (int number : cards) {
			if (WardrobeBook.pageOf(number) == pageNumber) {
				drawCardBack(ui, number);
			}
		}
		leaveWindow(graphics);
	}

	/** The page's head, one slim line in small text: the dot, "Page 1", "open" beside the open one, and on the right its count. */
	private static void drawHeader(Canvas ui, int pageNumber, boolean open) {
		float middle = WardrobeWindows.TOP + WardrobeWindows.HEADER / 2f;
		int x = WardrobeWindows.PAD + 1;
		ui.rounded(x, Math.round(middle - DOT / 2f), DOT, DOT, DOT / 2f, open ? SystemColors.GREEN : Draw.withOpacity(HudTheme.text(), DOT_OFF));
		String title = "Page " + pageNumber;
		float textY = middle - HALF_CAP * BAR_TEXT;
		float titleX = x + DOT + HEAD_SPACE;
		ui.textAtScaledBold(title, titleX, textY, BAR_TEXT, HudTheme.text());
		String count = countOf(pageNumber);
		float right = sizes.windowWidth() - WardrobeWindows.PAD - 1f;
		float countWidth = ui.widthScaled(count, BAR_TEXT);
		ui.textAtScaled(count, right - countWidth, textY, BAR_TEXT, HudTheme.secondary());
		if (open) {
			float afterTitle = titleX + ui.boldWidthScaled(title, BAR_TEXT) + HEAD_SPACE;
			ui.textAtScaled(ui.fitScaled(PAGE_OPEN, Math.max(0f, right - countWidth - afterTitle - HEAD_SPACE), BAR_TEXT), afterTitle, textY, BAR_TEXT, HudTheme.secondary());
		}
	}

	/** @return a page's count, as "9 slots" or "5 slots · 4 locked", or nothing for a page not seen yet */
	private static String countOf(int pageNumber) {
		int open = 0;
		int locked = 0;
		boolean seen = false;
		int first = (pageNumber - 1) * COLUMNS + 1;
		for (int number = first; number < first + COLUMNS; number++) {
			WardrobeBook.Slot slot = book.slot(number);
			if (slot == null) {
				continue;
			}
			seen = true;
			if (slot.state() == WardrobeMenu.State.LOCKED) {
				locked++;
			} else {
				open++;
			}
		}
		return seen ? WardrobeMenu.pageCount(open, locked) : "";
	}

	/** A card's back: the worn set framed in the accent with a soft glow, an empty slot a dashed outline, a locked one a quiet card. All of one size and place. */
	private static void drawCardBack(Canvas ui, int number) {
		WardrobeWindows.Box card = WardrobeWindows.card(number, sizes);
		int x = card.x();
		int y = card.y();
		int width = card.width();
		int height = card.height();
		float hover = hoverAmount[number];
		int line = HudTheme.text();
		switch (kindOf(number)) {
			case WORN -> {
				int accent = 0xFF000000 | MainSettings.accentRgb();
				ui.softLight(x + width / 2f, y + height / 2f, width * 0.75f, height * 0.65f, Draw.withOpacity(accent, WORN_GLOW));
				ui.rounded(x, y, width, height, CARD_RADIUS, Draw.withOpacity(accent, WORN_TINT));
				int frame = Math.max(1, Math.round(WORN_FRAME_PIXELS / Minecraft.getInstance().getWindow().getGuiScale()));
				ui.ring(x, y, width, height, CARD_RADIUS, frame, accent);
			}
			case EMPTY -> dashed(ui, x, y, width, height, Draw.withOpacity(line, EMPTY_LINE + (EMPTY_LINE_HOVER - EMPTY_LINE) * hover));
			case LOCKED -> {
				ui.rounded(x, y, width, height, CARD_RADIUS, Draw.withOpacity(line, WardrobeCardLook.of(WardrobeCardLook.Kind.LOCKED, 0f).background()));
				ui.ring(x, y, width, height, CARD_RADIUS, 1, Draw.withOpacity(line, LOCKED_LINE));
			}
			default -> {
				ui.rounded(x, y, width, height, CARD_RADIUS, Draw.withOpacity(line, WardrobeCardLook.of(kindOf(number), hover).background()));
				ui.ring(x, y, width, height, CARD_RADIUS, 1, Draw.withOpacity(line, CARD_LINE + (CARD_LINE_HOVER - CARD_LINE) * hover));
			}
		}
		if (showsFigure(number)) {
			// a soft shadow under the feet
			int shadow = Math.round(width * 0.46f);
			ui.rounded(x + (width - shadow) / 2, Math.round(y + WardrobeWindows.figureBottom(height) - feetRoom() - 1), shadow, 3, Radius.XS, Draw.withOpacity(0xFF000000, SHADOW_OPACITY));
		}
	}

	/**
	 * A dashed outline inside the card's rectangle, as large as every other card: a quarter circle at each corner, as round as the other cards' corners,
	 * and dashes along the straight parts with an even gap at both ends, so it closes cleanly. Nothing of it lies beyond the rectangle.
	 */
	private static void dashed(Canvas ui, int x, int y, int width, int height, int color) {
		int corner = Math.round(CARD_RADIUS);
		if (width != dashedWidth || height != dashedHeight) {
			// every empty card has the same size: its dashes are laid out once per size
			dashedWidth = width;
			dashedHeight = height;
			dashesAcross = WardrobeWindows.dashes(width, corner);
			dashesDown = WardrobeWindows.dashes(height, corner);
		}
		int[] across = dashesAcross;
		for (int i = 0; i < across.length; i += 2) {
			ui.fill(x + across[i], y, across[i + 1], 1, color);
			ui.fill(x + across[i], y + height - 1, across[i + 1], 1, color);
		}
		int[] down = dashesDown;
		for (int i = 0; i < down.length; i += 2) {
			ui.fill(x, y + down[i], 1, down[i + 1], color);
			ui.fill(x + width - 1, y + down[i], 1, down[i + 1], color);
		}
		if (ui.arcsAvailable()) {
			// the arc's radius is its outer edge: it touches the rectangle's sides exactly where the other cards' rounded outline does
			ui.arc(x + corner, y + corner, corner, 1f, QUARTER * 3, 1f, color);
			ui.arc(x + width - corner, y + corner, corner, 1f, 0f, QUARTER, color);
			ui.arc(x + width - corner, y + height - corner, corner, 1f, QUARTER, QUARTER * 2, color);
			ui.arc(x + corner, y + height - corner, corner, 1f, QUARTER * 2, QUARTER * 3, color);
		} else {
			// without the arc shader: square corner pieces, a dash long on each side
			for (int[] at : new int[][] {{x, y}, {x + width - 1, y}, {x, y + height - 1}, {x + width - 1, y + height - 1}}) {
				boolean right = at[0] > x;
				boolean bottom = at[1] > y;
				ui.fill(right ? at[0] - DASH_CORNER + 1 : at[0], at[1], DASH_CORNER, 1, color);
				ui.fill(at[0], bottom ? at[1] - DASH_CORNER + 1 : at[1] + 1, 1, DASH_CORNER - 1, color);
			}
		}
	}

	/** Adds the image of the models, and the part of it each card with a set shows. */
	private static void addFigures(GuiGraphicsExtractor graphics) {
		if (models.isEmpty()) {
			return;
		}
		int imageWide = COLUMNS * cellWidth;
		int imageHigh = imageRows * cellHeight;
		List<WardrobeModelRenderer.Part> parts = new ArrayList<>(cards.size());
		for (int i = 0; i < windowCount; i++) {
			if (!windowVisible(i)) {
				continue;
			}
			enterWindow(graphics, i);
			for (int number : cards) {
				if (WardrobeBook.pageOf(number) != windowPage[i] || !showsFigure(number)) {
					continue;
				}
				int x = WardrobeWindows.cardLeft(number, sizes.cardWidth());
				int column = (number - 1) % COLUMNS;
				int row = (number - 1) / COLUMNS;
				int y = WardrobeWindows.cardsTop() + WardrobeWindows.figureTop();
				// the image lies upside down in its texture, as all of the game's pictures do
				parts.add(new WardrobeModelRenderer.Part(new Matrix3x2f(graphics.pose()), x, y, x + sizes.cardWidth(), y + figureHeight(), (float) column / COLUMNS, (float) (column + 1) / COLUMNS,
					1f - (float) row / imageRows, 1f - (float) (row + 1) / imageRows, WardrobeCardLook.of(kindOf(number), hoverAmount[number])));
			}
			leaveWindow(graphics);
		}
		ScreenRectangle scissor = new ScreenRectangle(0, gridTop, screenWidth, Math.max(1, screenHeight - WardrobeWindows.EDGE - gridTop));
		((GuiStateAccess) graphics).evskyblock$state().addPicturesInPictureState(new WardrobeModelRenderer.Picture(version, models, parts, 0, 0, imageWide, imageHigh, scissor,
			PictureInPictureRenderState.getBounds(0, gridTop, screenWidth, screenHeight, scissor)));
	}

	/** What lies over the figures: numbers, stars, the worn set's chip, an empty slot's word and a locked one's lock. */
	private static void drawWindowFront(GuiGraphicsExtractor graphics, int window, float dt, int mouseX, int mouseY) {
		enterWindow(graphics, window);
		Canvas ui = canvas(graphics, dt);
		Draw.setAlpha(windowOpacity(windowPage[window]));
		for (int number : cards) {
			if (WardrobeBook.pageOf(number) == windowPage[window]) {
				drawCardFront(ui, number, mouseX, mouseY);
			}
		}
		leaveWindow(graphics);
	}

	private static void drawCardFront(Canvas ui, int number, int mouseX, int mouseY) {
		WardrobeBook.Slot slot = book.slot(number);
		WardrobeCardLook.Kind kind = kindOf(number);
		boolean worn = kind == WardrobeCardLook.Kind.WORN;
		boolean locked = kind == WardrobeCardLook.Kind.LOCKED;
		boolean holds = slot != null && slot.hasPieces();
		boolean over = number == hoveredNumber;
		int x = WardrobeWindows.cardLeft(number, sizes.cardWidth());
		int y = WardrobeWindows.cardsTop();
		int width = sizes.cardWidth();
		int height = sizes.cardHeight();
		drawLabel(ui, number, slot, x, y + height - WardrobeWindows.NUMBER_ROW - NAME_GAP - Math.round(NAME_LINE * TextScale.SMALL), holds);
		String under = String.valueOf(number);
		float underX = x + (width - ui.widthScaled(under, TextScale.SMALL)) / 2f;
		float underY = y + height - WardrobeWindows.NUMBER_ROW;
		if (worn) {
			ui.textAtScaledBold(under, x + (width - ui.boldWidthScaled(under, TextScale.SMALL)) / 2f, underY, TextScale.SMALL, 0xFFFFFFFF);
		} else {
			ui.textAtScaled(under, underX, underY, TextScale.SMALL, locked ? Draw.withOpacity(HudTheme.text(), LOCKED_TEXT) : HudTheme.secondary());
		}
		if (kind == WardrobeCardLook.Kind.EMPTY) {
			ui.textAtScaled(EMPTY, x + (width - ui.widthScaled(EMPTY, TextScale.SMALL)) / 2f, y + (height - NAME_LINE * TextScale.SMALL) / 2f, TextScale.SMALL, HudTheme.secondary());
		} else if (locked) {
			ui.icon("lock", x + (width - LOCKED_ICON) / 2, y + (height - LOCKED_ICON) / 2, LOCKED_ICON, Draw.withOpacity(HudTheme.text(), LOCKED_TEXT));
		}
		if (holds && !locked) {
			int starX = x + width - STAR_INSET - STAR_SIZE;
			int starY = y + STAR_INSET;
			boolean overStar = over && inStar(number, mouseX, mouseY);
			ui.icon("star", starX, starY, STAR_SIZE, book.favorite(number) ? STAR_COLOR : Draw.withOpacity(HudTheme.text(), overStar ? 0.9f : over ? 0.5f : 0.22f));
		}
		// only under the mouse: at rest a card shows its number and its star, nothing else
		if (over && holds && !worn && !locked && pieceProtected(slot)) {
			ui.icon("lock", x + STAR_INSET, y + STAR_INSET, STAR_SIZE - 3, Draw.withOpacity(HudTheme.text(), 0.7f));
		}
		if (over && !locked && renaming != number) {
			drawPencil(ui, x + STAR_INSET, y + height - STAR_INSET - STAR_SIZE, Draw.withOpacity(HudTheme.text(), inPencil(number, mouseX, mouseY) ? 0.9f : 0.45f));
		}
		if (worn) {
			float tagWidth = ui.boldWidthScaled(WORN_TAG, TAG_SCALE) + 2 * TAG_PAD;
			int tagX = x + STAR_INSET;
			int tagY = y + STAR_INSET;
			ui.rounded(tagX, tagY, Math.round(tagWidth), TAG_HEIGHT, Radius.XS, 0xFF000000 | MainSettings.accentRgb());
			ui.textAtScaledBold(WORN_TAG, tagX + TAG_PAD, tagY + (TAG_HEIGHT - NAME_LINE * TAG_SCALE) / 2f + 1f, TAG_SCALE, 0xFFFFFFFF);
		}
	}

	/** The hint row under the last page, said once, on a small panel of its own as the bar's: what a click on a set, on a greyed page and on the star does. */
	private static void drawHints(Canvas ui, float top) {
		int left = WardrobeWindows.left(screenWidth, sizes.windowWidth());
		float room = sizes.windowWidth() - 2 * HINT_PAD;
		float width = 0f;
		int shown = 0;
		for (int i = 0; i < HINTS.length; i++) {
			if (i == GREYED_HINT && windowCount < 2) {
				continue;
			}
			float one = ui.boldWidthScaled(HINTS[i][0], TextScale.SMALL) + ui.widthScaled(HINTS[i][1], TextScale.SMALL) + (shown > 0 ? HINT_SPACE : 0f);
			if (width + one > room) {
				break;
			}
			width += one;
			shown = i + 1;
		}
		int panelTop = Math.round(top);
		HudTheme.panel(ui, left, panelTop, Math.round(width) + 2 * HINT_PAD, WardrobeWindows.HINT, Radius.LG, HudTheme.opacity());
		float x = left + HINT_PAD;
		float textY = panelTop + (WardrobeWindows.HINT - NAME_LINE * TextScale.SMALL) / 2f + 1f;
		for (int i = 0; i < shown; i++) {
			if (i == GREYED_HINT && windowCount < 2) {
				continue;
			}
			float bold = ui.boldWidthScaled(HINTS[i][0], TextScale.SMALL);
			ui.textAtScaledBold(HINTS[i][0], x, textY, TextScale.SMALL, HudTheme.text());
			ui.textAtScaled(HINTS[i][1], x + bold, textY, TextScale.SMALL, HudTheme.secondary());
			x += bold + ui.widthScaled(HINTS[i][1], TextScale.SMALL) + HINT_SPACE;
		}
	}

	/** @return whether the mouse is on a part of a card, in the card's own measures from its corner */
	private static boolean inCardPart(int number, double mouseX, double mouseY, float left, float top, float size) {
		if (!cardOnScreen(number)) {
			return false;
		}
		double x = mouseX - onScreen[0];
		double y = mouseY - onScreen[1];
		return x >= left && x < left + size && y >= top && y < top + size;
	}

	/** @return whether a set holds a favorite piece; the models show no slots to put the marker on, so the set's card has it */
	private static boolean pieceProtected(WardrobeBook.Slot slot) {
		for (String piece : slot.pieces()) {
			if (SkyBlockFeatures.ITEM_PROTECTION.isFavorite(stackOf(piece))) {
				return true;
			}
		}
		return false;
	}

	private static boolean inStar(int number, double mouseX, double mouseY) {
		return inCardPart(number, mouseX, mouseY, sizes.cardWidth() - STAR_INSET - STAR_SIZE, STAR_INSET, STAR_SIZE);
	}

	private static boolean inPencil(int number, double mouseX, double mouseY) {
		return inCardPart(number, mouseX, mouseY, STAR_INSET, sizes.cardHeight() - STAR_INSET - STAR_SIZE, STAR_SIZE);
	}

	/** A small pencil, of little squares along a diagonal: the icons have none. */
	private static void drawPencil(Canvas ui, int x, int y, int color) {
		for (int i = 1; i < STAR_SIZE - 1; i++) {
			ui.fill(x + STAR_SIZE - 1 - i, y + i, 2, 2, color);
		}
		ui.fill(x, y + STAR_SIZE - 1, 2, 1, color);
	}

	/** A name above the number: the player's own, the one being typed, or the set's name where the player asked for those. Nothing else. */
	private static void drawLabel(Canvas ui, int number, WardrobeBook.Slot slot, int x, int top, boolean holds) {
		int width = sizes.cardWidth();
		float room = width - 4f;
		if (renaming == number) {
			ui.rounded(x + 2, top, width - 4, Math.round(NAME_LINE * TextScale.SMALL) + 1, Radius.XS, HudTheme.slot());
			String shown = nameDraft + (System.currentTimeMillis() / 500L % 2L == 0L ? "|" : " ");
			drawFit(ui, fit(ui, shown, room), x, top + 1, HudTheme.text());
			return;
		}
		String own = book.name(number);
		if (!own.isEmpty()) {
			drawFit(ui, fit(ui, own, room), x, top, HudTheme.text());
		} else if (holds && SkyBlockFeatures.WARDROBE.showsSetNames() && !slot.setName().isEmpty()) {
			drawFit(ui, fit(ui, slot.setName(), room), x, top, PanelKit.readable(0xFF000000 | slot.color()));
		}
	}

	/** @return how a text stands on a card: one row above the number, smaller where it does not fit */
	private static WardrobeMenu.NameFit fit(Canvas ui, String text, float room) {
		return WardrobeMenu.fitName(text, room, TextScale.SMALL, false, line -> ui.widthScaled(line, 1f));
	}

	private static void drawFit(Canvas ui, WardrobeMenu.NameFit fit, int x, int top, int color) {
		float lineHeight = NAME_LINE * fit.scale();
		int width = sizes.cardWidth();
		ui.textAtScaled(fit.first(), x + (width - ui.widthScaled(fit.first(), fit.scale())) / 2f, top, fit.scale(), color);
		if (!fit.second().isEmpty()) {
			ui.textAtScaled(fit.second(), x + (width - ui.widthScaled(fit.second(), fit.scale())) / 2f, top + lineHeight, fit.scale(), color);
		}
	}

	private static void drawScrollBar(Canvas ui) {
		int room = screenHeight - WardrobeWindows.EDGE - gridTop;
		if (contentHeight <= room) {
			return;
		}
		int barHeight = Math.max(12, Math.round(room * room / contentHeight));
		int barY = gridTop + Math.round((room - barHeight) * scrollShown / Math.max(1f, contentHeight - room));
		int x = (screenWidth + sizes.windowWidth()) / 2 + 1;
		ui.rounded(Math.min(x, screenWidth - 3), barY, 2, barHeight, 1f, Draw.withOpacity(HudTheme.text(), 0.25f));
	}

	/** @return the piece of a set the mouse is over on its model: the game's whole item, with its tooltip */
	private static ItemStack pieceUnder(int number, double mouseX, double mouseY) {
		WardrobeBook.Slot slot = book.slot(number);
		if (slot == null || !cardOnScreen(number)) {
			return ItemStack.EMPTY;
		}
		float feet = WardrobeWindows.figureBottom(sizes.cardHeight()) - feetRoom();
		float height = BLOCKS_TALL * figureBlock();
		double x = mouseX - onScreen[0];
		double y = mouseY - onScreen[1] - (feet - height);
		if (y < 0.0 || y >= height || Math.abs(x - sizes.cardWidth() / 2f) > height * PIECES_ACROSS) {
			return ItemStack.EMPTY;
		}
		float along = (float) (y / height);
		for (int row = 0; row < PIECE_ENDS.length; row++) {
			if (along < PIECE_ENDS[row]) {
				return stackOf(slot.pieces().get(row));
			}
		}
		return ItemStack.EMPTY;
	}

	/**
	 * Handles every click over the windows: on a card it is at most one click in the game's menu.
	 *
	 * @return whether the overlay used it
	 */
	public static boolean mouseClicked(ContainerScreen screen, double mouseX, double mouseY, int button) {
		if (button == ScreenInput.LEFT && SettingsButton.clicked(settingsBox, screen, SkyBlockFeatures.WARDROBE, mouseX, mouseY)) {
			return true;
		}
		if (renaming != 0) {
			finishRename(true);
		}
		if (button == ScreenInput.LEFT && PanelKit.inside(favoritesBox, mouseX, mouseY)) {
			UiSounds.click();
			book.favoritesOnly(!book.favoritesOnly());
			scroll = 0f;
			WardrobeShelf.save();
			return true;
		}
		if (button == ScreenInput.LEFT && PanelKit.inside(editBox, mouseX, mouseY)) {
			UiSounds.click();
			editing = true;
			restore(screen);
			return true;
		}
		int number = cardUnder(mouseX, mouseY);
		if (number == 0) {
			return true;
		}
		WardrobeBook.Slot slot = book.slot(number);
		boolean locked = slot != null && slot.state() == WardrobeMenu.State.LOCKED;
		if (button != ScreenInput.LEFT) {
			if (!locked) {
				startRename(number);
			}
			return true;
		}
		if (slot != null && slot.hasPieces() && inStar(number, mouseX, mouseY)) {
			UiSounds.click();
			book.toggleFavorite(number);
			WardrobeShelf.save();
			return true;
		}
		if (!locked && inPencil(number, mouseX, mouseY)) {
			startRename(number);
			return true;
		}
		// a piece held on the cursor is the game's own business: it is put down in "Edit"
		if (!screen.getMenu().getCarried().isEmpty()) {
			return true;
		}
		switch (WardrobeMenu.clickFor(number, page.page(), slot == null ? WardrobeMenu.State.UNKNOWN : slot.state())) {
			case WEAR -> clickOnce(screen, WardrobeMenu.BUTTON_ROW * COLUMNS + (number - 1) % COLUMNS);
			case NEXT_PAGE -> clickOnce(screen, WardrobeMenu.NEXT_PAGE_SLOT);
			case PREVIOUS_PAGE -> clickOnce(screen, WardrobeMenu.PREVIOUS_PAGE_SLOT);
			case NONE -> {
			}
		}
		return true;
	}

	private static void startRename(int number) {
		UiSounds.click();
		renaming = number;
		nameDraft = book.name(number);
	}

	private static void finishRename(boolean keep) {
		if (keep && book.rename(renaming, nameDraft)) {
			WardrobeShelf.save();
		}
		renaming = 0;
		nameDraft = "";
	}

	/** The one click the player would make in the game's menu, and then nothing further: the menu answers by itself. */
	static void clickOnce(ContainerScreen screen, int slot) {
		UiSounds.click();
		Minecraft client = Minecraft.getInstance();
		client.gameMode.handleContainerInput(screen.getMenu().containerId, slot, 0, ContainerInput.PICKUP, client.player);
		screen.getMenu().setCarried(ItemStack.EMPTY);
	}

	/** @return whether the wheel scrolled the windows */
	public static boolean mouseScrolled(double amount) {
		scroll = Math.max(0f, scroll - (float) amount * SCROLL_STEP);
		return true;
	}

	/** @return whether a key was for the windows: a name being typed, or Esc leaving "Edit" */
	public static boolean keyPressed(int key, ContainerScreen screen) {
		if (editing) {
			if (key == InputConstants.KEY_ESCAPE) {
				leaveEdit(screen);
				return true;
			}
			return false;
		}
		if (renaming == 0) {
			return false;
		}
		if (key == InputConstants.KEY_BACKSPACE) {
			if (!nameDraft.isEmpty()) {
				nameDraft = nameDraft.substring(0, nameDraft.length() - 1);
			}
		} else if (key == InputConstants.KEY_ESCAPE) {
			finishRename(false);
		} else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
			finishRename(true);
		}
		return true;
	}

	/** @return whether a typed character went into a name */
	public static boolean charTyped(int codepoint) {
		if (renaming == 0) {
			return false;
		}
		if (codepoint >= ' ' && nameDraft.length() < WardrobeBook.NAME_MOST) {
			nameDraft += new String(Character.toChars(codepoint));
		}
		return true;
	}

	/** @return whether keys are being typed into a name */
	public static boolean typing() {
		return renaming != 0;
	}

	private static void leaveEdit(ContainerScreen screen) {
		editing = false;
		layout(screen);
	}

	/** Draws "Edit" over the game's menu, the way back. */
	private static void drawBack(ContainerScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		lastSeen = System.nanoTime();
		var access = (ContainerScreenAccess) screen;
		Canvas ui = Draw.hudCanvas(graphics, 0xFF000000 | MainSettings.accentRgb(), 0f, true);
		graphics.nextStratum();
		backBox[0] = access.evskyblock$left() + access.evskyblock$width() - PanelKit.chipWidth(ui, EDIT);
		backBox[1] = Math.max(WardrobeWindows.EDGE, access.evskyblock$top() - PanelKit.CHIP_HEIGHT - 3);
		backBox[2] = PanelKit.chipWidth(ui, EDIT);
		backBox[3] = PanelKit.CHIP_HEIGHT;
		PanelKit.chip(ui, backBox, EDIT, true, mouseX, mouseY);
	}

	/** @return whether a click over the game's menu was the way back */
	public static boolean editClicked(ContainerScreen screen, double mouseX, double mouseY, int button) {
		if (button != ScreenInput.LEFT || !PanelKit.inside(backBox, mouseX, mouseY)) {
			return false;
		}
		UiSounds.click();
		leaveEdit(screen);
		return true;
	}
}
