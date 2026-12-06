package dev.tim1337.lumio.skyblock.dungeon.f7;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.ui.Toasts;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.api.experimental.util.ServerTicks;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.feature.KeyPlace;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.data.MenuClicks;
import dev.tim1337.lumio.skyblock.dungeon.Dungeon;
import dev.tim1337.lumio.skyblock.dungeon.DungeonTime;
import dev.tim1337.lumio.skyblock.mixin.accessor.ContainerScreenAccess;
import dev.tim1337.lumio.skyblock.mixin.accessor.SlotAccess;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The terminal solver for the six Floor 7 terminals ({@link Terminals}). Either Lumio's own grid over the game's menu, where one click on a cell is
 * exactly one click on that slot of the menu, or highlights on the game's own menu. Optionally the first clicks after the menu opens are held back
 * for a moment (a click that early is lost on the server anyway). It never clicks by itself and never queues a click: every click is the player's,
 * one for one. With "Middle click" on, the player's click goes out as a middle click ({@link TerminalClicks}); with "Plain tiles" Lumio's grid
 * shows colored tiles instead of the items ({@link TerminalTiles}), and then takes the melody too, where only its three buttons take a click, as in
 * the legit Odin. As Odin does, in the grid and on the game's menu alike: a cell whose click is on its way takes no second one
 * ({@link ClicksOnTheWay}), the melody's slots other than its buttons take none, and first-click protection also holds back the click that would
 * finish the terminal for a moment. "Block wrong clicks" (off by default) drops a click the solver knows is wrong, never in the melody
 * ({@link WrongClicks}).
 */
public class TerminalSolverFeature extends AddonFeature {
	/** Lumio's grid, or highlights on the game's menu. */
	public enum Look {
		LUMIO("Lumio's"), GAME("The game's");

		final String label;

		Look(String label) {
			this.label = label;
		}
	}

	/** How long the first clicks after the menu opens are held back. */
	public enum FirstClick {
		OFF("Off"), MILLIS("200 ms"), TICKS("Lag ticks");

		final String label;

		FirstClick(String label) {
			this.label = label;
		}
	}

	private static final int ROW = 9;
	private static final String FILLER = "black_stained_glass_pane";
	private static final int OFF = -10000;
	private static final long FIRST_CLICK_MILLIS = 200;
	private static final long FIRST_CLICK_TICKS = 4;
	private static final int CELL = 22;
	private static final int CELL_GAP = 3;
	private static final int PAD = 12;
	private static final int HEADER = 18;
	private static final int FOOTER = 18;
	private static final float CELL_RADIUS = 5f;
	private static final int NEXT = TerminalTileLook.NEXT;
	private static final int THEN = TerminalTileLook.THEN;
	/** The footer's note, longest first; the color terminal's tiles say what their signs mean. */
	private static final String[] HINTS = {"Lumio GUI · you click, one click per slot", "One click per slot"};
	private static final String[] RUBIX_HINTS = {"+ left click · - right click", "+ left · - right"};
	private static final int FOOTER_GAP = 12;
	private static final int LATER = TerminalTileLook.DONE;
	private static final int RIGHT_CLICKS = 0xFFB55A1E;
	private static final float SOUND_PITCH = 1.8f;

	private final Choice<Look> look = add(make().choice("look", Component.literal("Look"), Look.LUMIO, value -> Component.literal(value.label),
		Choice.Style.SEGMENTED), "General", "One click on a cell, one slot click");
	private final Toggle tiles = add(make().toggle("tiles", Component.literal("Plain tiles"), true), "General", "Colored tiles instead of the items");
	private final Toggle middleClick = add(make().toggle("middle_click", Component.literal("Middle click"), true), "General", "No item lands on the cursor");
	private final Toggle hideWrong = add(make().toggle("hide_wrong", Component.literal("Hide wrong items"), true), "General", "Only the items to click show");
	private final Choice<Terminals.RubixMode> rubix = add(make().choice("rubix", Component.literal("Color terminal"), Terminals.RubixMode.FEWEST,
		value -> Component.literal(value == Terminals.RubixMode.FEWEST ? "Fewest clicks" : "Left only"), Choice.Style.SEGMENTED), "General");
	private final Choice<FirstClick> firstClick = add(make().choice("first_click", Component.literal("First-click protection"), FirstClick.MILLIS,
		value -> Component.literal(value.label), Choice.Style.SEGMENTED), "General", "Holds back clicks right at the start");
	private final Toggle sounds = add(make().toggle("sounds", Component.literal("Click sound"), true), "General");
	private final Toggle times = add(make().toggle("times", Component.literal("Show time"), true), "General", "A pop-up with the terminal's time");
	private final Toggle blockWrong = add(make().toggle("block_wrong_clicks", Component.literal("Block wrong clicks"), false), "Block wrong clicks",
		"Drops wrong clicks, not in the melody");
	private final Toggle blockedSound = add(make().toggle("blocked_sound", Component.literal("Blocked click sound"), true), "Block wrong clicks");

	private Screen kindScreen;
	private Terminals.Kind kindOfScreen;
	/** The menu being solved: its id, kind, when it opened, the slots clicked, and the solution of its current contents. */
	private int containerId = -1;
	private Terminals.Kind kind;
	private String title = "";
	private long openedMillis;
	private long openedTick;
	private final Set<Integer> clicked = new HashSet<>();
	private String rubixTarget;
	private int solvedState = -1;
	private Terminals.Solution solution = Terminals.Solution.NONE;
	/** The menu's current contents, and the solution with the player's clicks on their way counted as done (what is drawn and judged). */
	private List<Terminals.Cell> cells = List.of();
	private final ClicksOnTheWay onTheWay = new ClicksOnTheWay();
	private Terminals.Solution predicted = Terminals.Solution.NONE;
	private int chest;
	/** The tiles of the current contents, by slot, for "Plain tiles". */
	private TerminalTiles.Tile[] shownTiles = new TerminalTiles.Tile[0];
	private int clicks;
	/** Whether the menu's contents were read as a terminal's. */
	private boolean loaded;
	/** The slot whose click was blocked last and when, for the short red flash. */
	private int blockedSlot = -1;
	private long blockedMillis;
	private static final long FLASH_MILLIS = 250;
	/** How much a cell fades while the first clicks are held back. */
	private static final float EARLY_OPACITY = 0.5f;
	private static final int BLOCKED = SystemColors.RED;

	public TerminalSolverFeature() {
		super("dungeon_terminals", "Terminal solver", "F7 terminal helpers. Every click is yours.", false);
		iconRgb(SystemColors.GREEN_RGB);
		iconName("terminal");
		summary("Six terminals, every click yours");
		badge("P3");
		// Lumio's grid has only the answers; the switch is for the game's menu
		hideWrong.visibleWhen(() -> look.get() != Look.LUMIO);
		tiles.visibleWhen(() -> look.get() == Look.LUMIO);
		blockedSound.visibleWhen(blockWrong::get);
	}

	/** @return whether the player's terminal clicks go out as middle clicks (also in the practice) */
	public boolean middleClick() {
		return middleClick.get();
	}

	/** @return whether a solved terminal shows plain tiles instead of its items (also in the practice) */
	public boolean plainTiles() {
		return tiles.get();
	}

	/** Starts with the add-on: the key that lets every click through while held, listed in this sheet too. */
	public void register() {
		addKey(WrongClickKey.key(), KeyPlace.SCREENS);
		FeatureGuard.of(id()).wholly();
	}

	/** A click that was not sent: the slot flashes red, the sound plays if wanted, and the debug log counts it. */
	private void blocked(int slot, String reason) {
		blockedSlot = slot;
		blockedMillis = System.currentTimeMillis();
		if (blockedSound.get()) {
			WrongClickKey.playBlocked();
		}
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Terminal: {}", WrongClicks.note(kind == null ? "terminal" : kind.title(), reason));
		}
	}

	private boolean flashes(int slot) {
		return slot == blockedSlot && System.currentTimeMillis() - blockedMillis < FLASH_MILLIS;
	}

	/** @return the terminal of a screen, while in a dungeon, or null */
	private Terminals.Kind kindOf(Screen screen) {
		if (!isEnabled() || !Dungeon.in() || !(screen instanceof ContainerScreen)) {
			return null;
		}
		// asked several times a frame: the title is read once per screen
		if (screen != kindScreen) {
			kindScreen = screen;
			kindOfScreen = Terminals.kindOf(screen.getTitle().getString());
		}
		return kindOfScreen;
	}

	/**
	 * @return whether Lumio's grid covers this screen. The melody is about timing, not about which slot: it keeps the game's menu, unless the grid
	 * shows plain tiles; then a click on one of its three buttons goes through whenever the player clicks.
	 */
	public boolean takesOver(Screen screen) {
		Terminals.Kind found = kindOf(screen);
		return found != null && look.get() == Look.LUMIO && (found != Terminals.Kind.MELODY || tiles.get());
	}

	/** The menu was laid out: under Lumio's grid its slots go out of the way, so no click lands on them. */
	public void layout(ContainerScreen screen) {
		for (Slot slot : screen.getMenu().slots) {
			((SlotAccess) slot).evskyblock$setX(OFF);
			((SlotAccess) slot).evskyblock$setY(OFF);
		}
	}

	/** Keeps the solution of the menu's current contents; solved again only when the server changed them. */
	private boolean refresh(AbstractContainerScreen<?> screen) {
		Terminals.Kind found = kindOf(screen);
		if (found == null) {
			return false;
		}
		int id = screen.getMenu().containerId;
		if (id != containerId || found != kind) {
			containerId = id;
			kind = found;
			title = screen.getTitle().getString();
			openedMillis = System.currentTimeMillis();
			openedTick = ServerTicks.count();
			clicked.clear();
			rubixTarget = null;
			solvedState = -1;
			clicks = 0;
			loaded = false;
			onTheWay.clear();
			blockedSlot = -1;
		}
		int state = screen.getMenu().getStateId();
		if (state != solvedState) {
			solvedState = state;
			cells = cells(screen);
			chest = chestSize(screen);
			// the menu answered: the clicks whose slots it changed have arrived
			onTheWay.arrived(cells);
			loaded = kind == Terminals.Kind.MELODY ? Terminals.melodyColumn(cells) >= 0 : !cells.isEmpty();
			if (kind == Terminals.Kind.RUBIX && rubixTarget == null && !cells.isEmpty()) {
				rubixTarget = Terminals.rubixTarget(cells, rubix.get());
			}
			Terminals.Solution previous = solution;
			solution = Terminals.solve(kind, title, cells, clicked, rubix.get(), rubixTarget);
			predict();
			if (solution.isEmpty() && !previous.isEmpty() && clicks > 0 && kind != Terminals.Kind.MELODY) {
				finished();
			}
		} else if (onTheWay.expire(System.currentTimeMillis())) {
			// a click the menu never showed: the menu counts as it is again
			predict();
		}
		return true;
	}

	/** Counts the clicks on their way as done, for what is drawn and judged; the melody's buttons take every click, so it has none. */
	private void predict() {
		onTheWay.expire(System.currentTimeMillis());
		predicted = kind == Terminals.Kind.MELODY ? solution : onTheWay.apply(solution);
		shownTiles = TerminalTiles.of(kind, cells, predicted, chest);
	}

	private static List<Terminals.Cell> cells(AbstractContainerScreen<?> screen) {
		List<Slot> slots = screen.getMenu().slots;
		int chest = chestSize(screen);
		List<Terminals.Cell> cells = new ArrayList<>(chest);
		for (int i = 0; i < chest && i < slots.size(); i++) {
			ItemStack stack = slots.get(i).getItem();
			if (stack.isEmpty()) {
				continue;
			}
			String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			boolean shines = stack.hasFoil() && !new ItemStack(stack.getItem()).hasFoil();
			cells.add(new Terminals.Cell(i, id, stack.getCount(), stack.getHoverName().getString(), shines));
		}
		return cells;
	}

	private static int chestSize(AbstractContainerScreen<?> screen) {
		return screen instanceof ContainerScreen container ? container.getMenu().getRowCount() * ROW : 0;
	}

	private void finished() {
		if (times.get()) {
			long ticks = ServerTicks.count() - openedTick;
			Toasts.brief("terminal", "Terminal done", DungeonTime.seconds(ticks) + " · " + clicks + " clicks", 4f);
		}
	}

	/** @return whether a click now would be one of the first ones the player chose to hold back */
	private boolean tooEarly() {
		return switch (firstClick.get()) {
			case OFF -> false;
			case MILLIS -> System.currentTimeMillis() - openedMillis < FIRST_CLICK_MILLIS;
			case TICKS -> ServerTicks.count() - openedTick < FIRST_CLICK_TICKS;
		};
	}

	/**
	 * @return whether first-click protection holds back a click on a slot as the one that would finish the terminal, in the first moment after it
	 * opened (as the legit Odin does)
	 */
	private boolean heldAtFinish(int slot) {
		return TerminalClicks.heldAtFinish(firstClick.get() != FirstClick.OFF, kind, predicted, slot, openedMillis, System.currentTimeMillis());
	}

	/** A click of the player's on a cell of the answer went out: it is on its way until the menu shows it. */
	private void onItsWay(int slot) {
		if (kind == Terminals.Kind.STARTS_WITH || kind == Terminals.Kind.SELECT) {
			clicked.add(slot);
		}
		clicks++;
		if (kind != Terminals.Kind.MELODY) {
			onTheWay.sent(slot, ClicksOnTheWay.cellAt(cells, slot), System.currentTimeMillis());
			predict();
		}
	}

	/** Sends exactly one click on a slot for the player's own click on it, of the type {@link TerminalClicks} chose. */
	private void clickSlot(AbstractContainerScreen<?> screen, int slot, TerminalClicks.Click click) {
		int id = screen.getMenu().containerId;
		boolean sent = click == TerminalClicks.Click.MIDDLE ? MenuClicks.middle(id, slot) : MenuClicks.normal(id, slot, click.button);
		if (!sent) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		onItsWay(slot);
		if (sounds.get()) {
			client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, SOUND_PITCH));
		}
	}

	// ---- Lumio's grid -------------------------------------------------------------------------------------------------------------------------

	private int gridWidth() {
		return ROW * CELL + (ROW - 1) * CELL_GAP;
	}

	private int panelWidth() {
		return gridWidth() + 2 * PAD;
	}

	private int panelHeight(int rows) {
		return PAD + HEADER + rows * CELL + (rows - 1) * CELL_GAP + FOOTER + PAD;
	}

	/** Draws the grid over the dimmed world. */
	public void draw(ContainerScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (!refresh(screen)) {
			return;
		}
		int rows = screen.getMenu().getRowCount();
		int width = panelWidth();
		int height = panelHeight(rows);
		int left = (screen.width - width) / 2;
		int top = (screen.height - height) / 2;
		graphics.fill(0, 0, screen.width, screen.height, 0x99000000);
		Canvas ui = Draw.hudCanvas(graphics, SystemColors.GREEN, 0f, false);
		HudTheme.panel(ui, left, top, width, height, 12f, Math.max(0.85f, HudTheme.opacity()));
		ui.sectionLabel(kind.title().toUpperCase(java.util.Locale.ROOT), left + PAD, top + PAD, HudTheme.secondary());
		// the melody has one button at a time: only its time
		String time = DungeonTime.seconds(ServerTicks.count() - openedTick);
		String progress = kind == Terminals.Kind.MELODY ? time : predicted.order().size() + " left · " + time;
		ui.textAtScaled(progress, left + width - PAD - ui.widthScaled(progress, TextScale.SMALL), top + PAD, TextScale.SMALL, HudTheme.secondary());
		int gridTop = top + PAD + HEADER;
		boolean early = tooEarly();
		boolean plain = tiles.get();
		int hovered = slotAt(screen, mouseX, mouseY);
		for (int slot = 0; slot < rows * ROW; slot++) {
			int x = left + PAD + slot % ROW * (CELL + CELL_GAP);
			int y = gridTop + slot / ROW * (CELL + CELL_GAP);
			int place = predicted.place(slot);
			// faded while first-click protection holds the cell's click back
			boolean held = early && place >= 0 || heldAtFinish(slot);
			if (plain) {
				drawTile(ui, slot, x, y, held, slot == hovered);
				continue;
			}
			int color = place < 0 ? Draw.withOpacity(HudTheme.slot(), 0.6f) : cellColor(slot, place);
			if (held) {
				color = Draw.withOpacity(color, EARLY_OPACITY);
			}
			if (flashes(slot)) {
				color = BLOCKED;
			}
			ui.roundedSmooth(x, y, CELL, CELL, CELL_RADIUS, color);
			if (kind == Terminals.Kind.STARTS_WITH || kind == Terminals.Kind.SELECT) {
				// the items themselves, so the player sees what the cell is (the frame's black panes stay empty cells)
				ItemStack stack = screen.getMenu().slots.get(slot).getItem();
				if (!stack.isEmpty() && !BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals(FILLER)) {
					graphics.item(stack, x + (CELL - 16) / 2, y + (CELL - 16) / 2);
				}
			}
			String label = label(screen, slot, place);
			if (label != null) {
				ui.textCentered(label, x + CELL / 2, y + CELL / 2, 0xFFFFFFFF);
			}
		}
		int footerY = top + height - PAD - 8;
		ui.discAt(left + PAD + 4, footerY + 4, 7, NEXT);
		ui.textAtScaled("Next", left + PAD + 12, footerY, TextScale.SMALL, HudTheme.secondary());
		ui.discAt(left + PAD + 46, footerY + 4, 7, THEN);
		ui.textAtScaled("Then", left + PAD + 54, footerY, TextScale.SMALL, HudTheme.secondary());
		// the note on the right only where it fits beside the legend, else its short form, else nothing
		float legendEnd = left + PAD + 54 + ui.widthScaled("Then", TextScale.SMALL) + FOOTER_GAP;
		for (String hint : plain && kind == Terminals.Kind.RUBIX ? RUBIX_HINTS : HINTS) {
			float hintX = left + width - PAD - ui.widthScaled(hint, TextScale.SMALL);
			if (hintX >= legendEnd) {
				ui.textAtScaled(hint, hintX, footerY, TextScale.SMALL, HudTheme.secondary());
				break;
			}
		}
	}

	/** One slot as a plain tile: its meaning's color and mark, dimmed while clicks are held back, red for a moment when a click was blocked. */
	private void drawTile(Canvas ui, int slot, int x, int y, boolean dim, boolean hovered) {
		TerminalTiles.Tile tile = slot < shownTiles.length ? shownTiles[slot] : TerminalTiles.Tile.EMPTY;
		int fill = TerminalTileLook.color(tile.state());
		if (dim) {
			fill = Draw.withOpacity(fill, EARLY_OPACITY);
		}
		if (flashes(slot)) {
			fill = BLOCKED;
		}
		TerminalTileLook.draw(ui, tile, fill, x, y, CELL, CELL_RADIUS, hovered);
	}

	/** @return the slot of the grid's cell under the mouse, or -1 */
	private int slotAt(ContainerScreen screen, double mouseX, double mouseY) {
		int rows = screen.getMenu().getRowCount();
		int left = (screen.width - panelWidth()) / 2 + PAD;
		int top = (screen.height - panelHeight(rows)) / 2 + PAD + HEADER;
		int column = (int) Math.floor((mouseX - left) / (CELL + CELL_GAP));
		int row = (int) Math.floor((mouseY - top) / (CELL + CELL_GAP));
		return column < 0 || column >= ROW || row < 0 || row >= rows ? -1 : row * ROW + column;
	}

	private int cellColor(int slot, int place) {
		if (kind == Terminals.Kind.RUBIX && predicted.clicksAt(slot) < 0) {
			return RIGHT_CLICKS;
		}
		if (kind == Terminals.Kind.NUMBERS) {
			return place == 0 ? NEXT : place == 1 ? THEN : LATER;
		}
		return NEXT;
	}

	/** @return the text on a cell: the number for the order terminal, the clicks for the color terminal, else none */
	private String label(ContainerScreen screen, int slot, int place) {
		if (place < 0) {
			return null;
		}
		if (kind == Terminals.Kind.NUMBERS) {
			return String.valueOf(screen.getMenu().slots.get(slot).getItem().getCount());
		}
		if (kind == Terminals.Kind.RUBIX) {
			return String.valueOf(Math.abs(predicted.clicksAt(slot)));
		}
		return null;
	}

	/** @return whether the player's click on a slot of the open terminal is one "Block wrong clicks" holds back (never in the melody) */
	private boolean wrongClick(int slot, boolean holding) {
		return WrongClicks.terminal(blockWrong.get(), holding, kind, predicted, loaded, slot, chest);
	}

	/**
	 * A click on the grid: on a cell that takes one ({@link TerminalClicks#gridTakes}: a cell of the answer, in the melody one of its three
	 * buttons), exactly one click on that slot; everything else does nothing. A cell whose click is on its way takes no second one, and the click
	 * that would finish the terminal waits out the first moment after it opened, as in the legit Odin. The game never sees a click on the grid.
	 *
	 * @param button the mouse button, as {@link ScreenInput} gives it
	 */
	public boolean mouseClicked(ContainerScreen screen, double mouseX, double mouseY, int button) {
		MenuClicks.taken(screen, button);
		if (!refresh(screen) || tooEarly()) {
			return true;
		}
		int slot = slotAt(screen, mouseX, mouseY);
		if (slot < 0) {
			return true;
		}
		if (!TerminalClicks.gridTakes(kind, predicted, slot)) {
			// the grid never sends such a click; with "Block wrong clicks" on it also says so, but not for a second press on a cell whose click
			// is on its way, which only waits for the menu
			if (!onTheWay.covers(slot, predicted) && wrongClick(slot, false)) {
				blocked(slot, "slot " + slot + " is not the next click (Lumio GUI)");
			}
			return true;
		}
		if (heldAtFinish(slot)) {
			return true;
		}
		TerminalClicks.Click click = TerminalClicks.of(kind, button, middleClick.get());
		if (click != null) {
			clickSlot(screen, slot, click);
		}
		return true;
	}

	// ---- highlights on the game's menu ---------------------------------------------------------------------------------------------------------

	/** Highlights on the game's menu (and the melody, which keeps the game's menu unless Lumio's grid shows plain tiles). */
	public void drawOnMenu(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
		if (takesOver(screen) || !refresh(screen)) {
			return;
		}
		ContainerScreenAccess access = (ContainerScreenAccess) screen;
		int chest = chestSize(screen);
		List<Slot> slots = screen.getMenu().slots;
		for (int i = 0; i < chest && i < slots.size(); i++) {
			Slot slot = slots.get(i);
			int x = access.evskyblock$left() + slot.x;
			int y = access.evskyblock$top() + slot.y;
			int place = predicted.place(i);
			if (place >= 0) {
				graphics.fill(x, y, x + 16, y + 16, Draw.withOpacity(cellColor(i, place), 0.55f));
			} else if (hideWrong.get() && kind != Terminals.Kind.MELODY && !slot.getItem().isEmpty()) {
				graphics.fill(x, y, x + 16, y + 16, 0xF0202024);
			}
			if (flashes(i)) {
				graphics.fill(x, y, x + 16, y + 16, Draw.withOpacity(BLOCKED, 0.7f));
			}
		}
	}

	/**
	 * A click on the game's menu, on the slot under the mouse at the click, as for the game's own click: the hovered one is that of the last frame. Of a click
	 * taken here the game sends nothing, and for a quick click before or after it nothing more than that click ({@link MenuClicks#taken}).
	 *
	 * @param button the mouse button, as {@link ScreenInput} gives it
	 * @return whether the click was taken: held back, or sent as a middle click
	 */
	public boolean clickOnMenu(Screen screen, double mouseX, double mouseY, int button) {
		// no click is held back once the marks that show the right one are gone
		if (FeatureGuard.of(id()).off() || !(screen instanceof AbstractContainerScreen<?> container) || takesOver(screen) || !refresh(container)
			|| !takesOnMenu(container, ((ContainerScreenAccess) container).evskyblock$slotAt(mouseX, mouseY), button)) {
			return false;
		}
		MenuClicks.taken(container, button);
		return true;
	}

	/**
	 * Whether a click on the game's menu is taken. Held back (not sent, nothing sent in its place) while it is too early; as in the legit Odin, a click on a slot
	 * of the melody other than its three buttons, a second click on a slot whose click is on its way, and the click that would finish the
	 * terminal in the first moment after it opened; with "Block wrong clicks" on, a click the solver knows is wrong. Otherwise it goes to the game
	 * unchanged and is only noted. With "Middle click" on, a left or right click on a slot of the terminal is sent as the one middle click in its
	 * place (not in the color terminal, which needs both directions).
	 */
	private boolean takesOnMenu(AbstractContainerScreen<?> container, Slot clicked, int button) {
		if (tooEarly()) {
			return true;
		}
		if (clicked == null) {
			return false;
		}
		int slot = clicked.index;
		if (kind == Terminals.Kind.MELODY ? TerminalClicks.melodyHolds(slot, chest) : onTheWay.covers(slot, predicted)) {
			return true;
		}
		if (heldAtFinish(slot)) {
			return true;
		}
		if (wrongClick(slot, WrongClickKey.holding())) {
			blocked(slot, "slot " + slot + (predicted.place(slot) < 0 ? " is no answer" : " is not the next number"));
			return true;
		}
		boolean answer = kind == Terminals.Kind.MELODY ? predicted.place(slot) >= 0 : TerminalClicks.gridTakes(kind, predicted, slot);
		var player = Minecraft.getInstance().player;
		if (answer && TerminalClicks.gameSends(button, player != null && player.hasInfiniteMaterials())) {
			onItsWay(slot);
		}
		if (slot < chest && (button == ScreenInput.LEFT || button == ScreenInput.RIGHT)
			&& TerminalClicks.of(kind, button, middleClick.get()) == TerminalClicks.Click.MIDDLE) {
			// the player's click itself, only as a middle click: the game's own click is not sent
			return MenuClicks.middle(container.getMenu().containerId, slot);
		}
		return false;
	}
}
