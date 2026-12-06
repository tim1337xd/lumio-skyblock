package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.skyblock.data.ItemRepo;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * The item window's tab contents besides the market: a recipe (its 3×3 grid on top in the middle, where it is made, and below it every ingredient
 * with have / need, red while missing and green with a tick when enough), a list (a mob's drops, an NPC's shop, who drops the item) and what it is
 * used in. Lists that do not fit their room scroll ({@link ItemWindowScroll}). An ingredient's row and its cells in the grid light up together,
 * whichever of them is under the mouse. Every item is drawn in the exact middle of its slot. What a click on an entry opens goes into the window's
 * hits.
 */
final class ItemWindowBodies {
	/** An ingredient of the shown recipe: what, its name and color, how many the recipe needs, and how many the player has. */
	record Need(String id, String name, int color, long need, long have) {
		boolean enough() {
			return have >= need;
		}
	}

	/** One row of a list: its icon, words on the left and the right, and what a click opens, or null. */
	record Row(String icon, String text, String right, String target) {
	}

	static final String COIN = "SKYBLOCK_COIN";
	static final int GOOD = SystemColors.GREEN;
	static final int BAD = SystemColors.RED;
	private static final int CELL = 20;
	private static final int CELL_GAP = 3;
	private static final int GRID = 3 * CELL + 2 * CELL_GAP;
	private static final int GRID_GAP = 6;
	static final int ROW = ItemWindowScroll.STEP;
	private static final int ROW_ICON = ItemTiles.ITEM;
	private static final int ROW_TEXT_GAP = 6;
	private static final int NOTE_ROW = 11;
	private static final int TILE = 20;
	private static final int TILE_GAP = 4;
	private static final int TICK = 6;
	private static final int TICK_GAP = 2;
	private static final int ROW_ARROW = 5;
	private static final int ROW_ARROW_GAP = 4;
	private static final float TEXT_HALF = 3.5f;
	private static final int COUNT_SHADOW = 0xC0000000;
	private static final float COUNT_SCALE = 0.62f;
	private static final float SLOT_OPACITY = 0.8f;
	private static final float RING_FILL = 0.14f;
	private static final float CELL_LIT = 0.3f;
	private static final float ROW_HOVER = 0.08f;
	private static final float ROW_LINE = 0.07f;
	private static final float ARROW_OPACITY = 0.45f;
	/** The least room of a recipe: the grid, the line of where it is made and two rows of ingredients. */
	static final int RECIPE_LEAST = GRID + GRID_GAP + NOTE_ROW + 2 * ROW;

	private ItemWindowBodies() {
	}

	/**
	 * A recipe: its grid on top in the middle, the line of where it is made (a link where that is a known mob or NPC), and every ingredient below,
	 * scrolling where they do not fit.
	 *
	 * @param lit        the ingredient lit up (under the mouse in the list or the grid last frame), or null
	 * @param sourceLink filled with the where-line's box while it is a link, else emptied
	 */
	static void recipe(Canvas ui, GuiGraphicsExtractor graphics, ItemRepo.Recipe shown, List<Need> needs, int left, int width, int top, int bottom,
		ItemWindowHits hits, int[] sourceLink, String lit, ItemWindowScroll scroll, int mouseX, int mouseY) {
		sourceLink[2] = 0;
		int gridX = left + (width - GRID) / 2;
		for (int i = 0; i < 9; i++) {
			ItemRepo.Stack stack = i < shown.inputs().size() ? shown.inputs().get(i) : null;
			cell(ui, graphics, stack, needs, gridX + i % 3 * (CELL + CELL_GAP), top + i / 3 * (CELL + CELL_GAP), hits, lit);
		}
		int y = top + GRID + GRID_GAP;
		String where = shown.crafting() ? shown.note() : shown.source() + (shown.note().isEmpty() ? "" : " · " + shown.note());
		if (!where.isEmpty() && y + NOTE_ROW <= bottom) {
			boolean link = !shown.sourceId().isEmpty() && ItemRepo.get(shown.sourceId()) != null;
			String text = ui.fitScaled(where, width, TextScale.SMALL);
			float textWidth = ui.widthScaled(text, TextScale.SMALL);
			float x = left + (width - textWidth) / 2f;
			if (link) {
				sourceLink[0] = Math.round(x);
				sourceLink[1] = y - 1;
				sourceLink[2] = Math.round(textWidth);
				sourceLink[3] = NOTE_ROW;
			}
			boolean over = link && PanelKit.inside(sourceLink, mouseX, mouseY);
			ui.textAtScaled(text, x, y, TextScale.SMALL, over ? ui.accent() : HudTheme.secondary());
			y += NOTE_ROW;
		}
		if (bottom <= y) {
			return;
		}
		int offset = scroll.lay(left, y, width, bottom - y, needs.size() * ROW);
		int rowWidth = width - (scroll.scrolls() ? ItemWindowScroll.BAR_ROOM : 0);
		ui.graphics().enableScissor(left - 3, y, left + width + 3, bottom);
		try {
			for (int i = 0; i < needs.size(); i++) {
				int rowY = y + i * ROW - offset;
				float shows = ItemWindowScroll.alpha(rowY, rowY + ROW, y, bottom);
				if (shows > 0f) {
					need(ui, graphics, needs.get(i), left, rowWidth, rowY, y, bottom, shows, hits, lit);
				}
			}
		} finally {
			ui.graphics().disableScissor();
		}
		scroll.bar(ui);
	}

	/** An ingredient's row: its icon, its name in its rarity color, and have / need on the right, red while missing, green with a tick when enough. */
	private static void need(Canvas ui, GuiGraphicsExtractor graphics, Need need, int left, int width, int y, int viewTop, int viewBottom, float shows,
		ItemWindowHits hits, String lit) {
		float alphaBefore = Draw.alpha();
		Draw.setAlpha(alphaBefore * shows);
		try {
			if (need.id().equals(lit)) {
				ui.rounded(left - 3, y, width + 6, ROW, Radius.SM, Draw.withOpacity(HudTheme.text(), ROW_HOVER));
			}
			ItemTiles.item(graphics, stackOf(need.id()), left, y + (ROW - ROW_ICON) / 2, ROW_ICON);
			float middle = y + ROW / 2f - TEXT_HALF;
			int arrowX = left + width - ROW_ARROW;
			rowArrow(ui, arrowX, y);
			String count = PanelKit.count(need.have()) + " / " + PanelKit.count(need.need());
			float countWidth = ui.widthScaled(count, TextScale.SMALL);
			float countX = arrowX - ROW_ARROW_GAP - countWidth;
			int color = need.enough() ? GOOD : BAD;
			ui.textAtScaled(count, countX, middle, TextScale.SMALL, color);
			float textEnd = countX;
			if (need.enough()) {
				int tickX = Math.round(countX - TICK_GAP - TICK);
				ui.icon("check", tickX, Math.round(y + (ROW - TICK) / 2f), TICK, color);
				textEnd = tickX;
			}
			float textX = left + ROW_ICON + ROW_TEXT_GAP;
			ui.textAtScaled(ui.fitScaled(need.name(), textEnd - 6 - textX, TextScale.SMALL), textX, middle, TextScale.SMALL, HudTheme.readable(need.color()));
			ui.fill(left, y + ROW - 1, width, 1, HudTheme.line(ROW_LINE));
		} finally {
			Draw.setAlpha(alphaBefore);
		}
		addClipped(hits, left, y, width, viewTop, viewBottom, need.id());
	}

	/** The small arrow at a row's end that says a click opens it. */
	private static void rowArrow(Canvas ui, int x, int y) {
		var pose = ui.graphics().pose();
		pose.pushMatrix();
		pose.translate(x + ROW_ARROW / 2f, y + ROW / 2f);
		pose.rotate((float) (-Math.PI / 2.0));
		ui.icon("chevron", -ROW_ARROW / 2, -ROW_ARROW / 2, ROW_ARROW, Draw.withOpacity(HudTheme.text(), ARROW_OPACITY));
		pose.popMatrix();
	}

	/** Adds a row's box to the hits, cut to the part of it inside the list's room. */
	private static void addClipped(ItemWindowHits hits, int left, int y, int width, int viewTop, int viewBottom, String target) {
		int top = Math.max(y, viewTop);
		int bottom = Math.min(y + ROW, viewBottom);
		if (bottom > top) {
			hits.add(new int[]{left, top, width, bottom - top}, target);
		}
	}

	/** A cell of the grid: empty, or the ingredient in its middle with its count and a green or red edge; lit while it or its row is under the mouse. */
	private static void cell(Canvas ui, GuiGraphicsExtractor graphics, ItemRepo.Stack stack, List<Need> needs, int x, int y, ItemWindowHits hits, String lit) {
		if (stack == null) {
			ui.rounded(x, y, CELL, CELL, Radius.SM, Draw.withOpacity(HudTheme.slot(), SLOT_OPACITY));
			return;
		}
		int ring = ringOf(stack, needs);
		ui.rounded(x, y, CELL, CELL, Radius.SM, Draw.withOpacity(ring == 0 ? HudTheme.slot() : ring, ring == 0 ? SLOT_OPACITY : RING_FILL));
		if (stack.id().equals(lit)) {
			ui.rounded(x, y, CELL, CELL, Radius.SM, Draw.withOpacity(ui.accent(), CELL_LIT));
			ui.ring(x, y, CELL, CELL, Radius.SM, 1, ui.accent());
		} else if (ring != 0) {
			ui.ring(x, y, CELL, CELL, Radius.SM, 1, ring);
		}
		ItemTiles.item(graphics, stackOf(stack.id()), x, y, CELL);
		long count = Math.round(stack.count());
		if (count > 1) {
			graphics.nextStratum();
			String text = PanelKit.count(count);
			float width = ui.boldWidthScaled(text, COUNT_SCALE);
			BoldText.shadow(ui, text, x + CELL - 2f - width + 0.5f, y + CELL - 6.5f + 0.5f, COUNT_SCALE, COUNT_SHADOW, 0xFFFFFFFF);
			ui.textAtScaledBold(text, x + CELL - 2f - width, y + CELL - 6.5f, COUNT_SCALE, 0xFFFFFFFF);
		}
		if (!stack.id().equals(COIN)) {
			hits.add(new int[]{x, y, CELL, CELL}, stack.id());
		}
	}

	/** @return the edge of an ingredient: green when the player has enough of it, red when not, none for coins */
	private static int ringOf(ItemRepo.Stack stack, List<Need> needs) {
		for (Need need : needs) {
			if (need.id().equals(stack.id())) {
				return need.enough() ? GOOD : BAD;
			}
		}
		return 0;
	}

	/** A list: a mob's drops with their chances, an NPC's shop, or who drops the item, scrolling where it does not fit. A click on a row opens it. */
	static void rows(Canvas ui, GuiGraphicsExtractor graphics, List<Row> rows, String note, int left, int width, int top, int bottom, ItemWindowHits hits,
		ItemWindowScroll scroll, int mouseX, int mouseY) {
		int y = top;
		if (!note.isEmpty()) {
			ui.textAtScaled(ui.fitScaled(note, width, TextScale.SMALL), left, y, TextScale.SMALL, HudTheme.secondary());
			y += NOTE_ROW + 2;
		}
		if (bottom <= y) {
			return;
		}
		int offset = scroll.lay(left, y, width, bottom - y, rows.size() * ROW);
		int rowWidth = width - (scroll.scrolls() ? ItemWindowScroll.BAR_ROOM : 0);
		ui.graphics().enableScissor(left - 3, y, left + width + 3, bottom);
		float alphaBefore = Draw.alpha();
		try {
			for (int i = 0; i < rows.size(); i++) {
				int rowY = y + i * ROW - offset;
				float shows = ItemWindowScroll.alpha(rowY, rowY + ROW, y, bottom);
				if (shows <= 0f) {
					continue;
				}
				Draw.setAlpha(alphaBefore * shows);
				Row row = rows.get(i);
				boolean known = row.target() != null && ItemRepo.get(row.target()) != null;
				if (known && mouseX >= left && mouseX < left + rowWidth && mouseY >= Math.max(rowY, y) && mouseY < Math.min(rowY + ROW, bottom)) {
					ui.rounded(left - 3, rowY, rowWidth + 6, ROW, Radius.SM, Draw.withOpacity(HudTheme.text(), ROW_HOVER));
				}
				ItemTiles.item(graphics, stackOf(row.icon()), left, rowY + (ROW - ROW_ICON) / 2, ROW_ICON);
				float middle = rowY + ROW / 2f - TEXT_HALF;
				float rightWidth = row.right().isEmpty() ? 0f : Math.min(rowWidth * 0.5f, ui.widthScaled(row.right(), TextScale.SMALL));
				float textX = left + ROW_ICON + ROW_TEXT_GAP;
				ui.textAtScaled(ui.fitScaled(row.text(), left + rowWidth - rightWidth - 6f - textX, TextScale.SMALL), textX, middle, TextScale.SMALL,
					HudTheme.text());
				if (rightWidth > 0f) {
					String right = ui.fitScaled(row.right(), rightWidth, TextScale.SMALL);
					ui.textAtScaled(right, left + rowWidth - ui.widthScaled(right, TextScale.SMALL), middle, TextScale.SMALL, HudTheme.secondary());
				}
				ui.fill(left, rowY + ROW - 1, rowWidth, 1, HudTheme.line(ROW_LINE));
				if (known) {
					addClipped(hits, left, rowY, rowWidth, y, bottom, row.target());
				}
			}
		} finally {
			Draw.setAlpha(alphaBefore);
			ui.graphics().disableScissor();
		}
		scroll.bar(ui);
	}

	/** What it is used in: its items as tiles, scrolling by rows where they do not fit. */
	static void usedIn(Canvas ui, GuiGraphicsExtractor graphics, List<String> ids, int left, int width, int top, int bottom, ItemWindowHits hits,
		ItemWindowScroll scroll, int mouseX, int mouseY) {
		int columns = Math.max(1, (width - ItemWindowScroll.BAR_ROOM + TILE_GAP) / (TILE + TILE_GAP));
		int lines = (ids.size() + columns - 1) / columns;
		int line = TILE + TILE_GAP;
		int offset = scroll.lay(left, top, width, bottom - top, lines * line - TILE_GAP);
		ui.graphics().enableScissor(left - 2, top, left + width + 2, bottom);
		float alphaBefore = Draw.alpha();
		try {
			for (int i = 0; i < ids.size(); i++) {
				ItemRepo.Entry entry = ItemRepo.get(ids.get(i));
				int x = left + i % columns * line;
				int y = top + i / columns * line - offset;
				float shows = ItemWindowScroll.alpha(y, y + TILE, top, bottom);
				if (entry == null || shows <= 0f) {
					continue;
				}
				Draw.setAlpha(alphaBefore * shows);
				boolean over = mouseX >= x && mouseX < x + TILE && mouseY >= Math.max(y, top) && mouseY < Math.min(y + TILE, bottom);
				ItemTiles.draw(ui, graphics, entry, x, y, TILE, over ? 1f : 0f, 0f);
				int hitTop = Math.max(y, top);
				int hitBottom = Math.min(y + TILE, bottom);
				hits.add(new int[]{x, hitTop, TILE, hitBottom - hitTop}, entry.id);
			}
		} finally {
			Draw.setAlpha(alphaBefore);
			ui.graphics().disableScissor();
		}
		scroll.bar(ui);
	}

	static ItemStack stackOf(String itemId) {
		ItemRepo.Entry item = ItemRepo.get(itemId);
		if (item != null) {
			return item.stack();
		}
		return new ItemStack(itemId != null && itemId.equals(COIN) ? Items.GOLD_NUGGET : Items.BARRIER);
	}

	static String nameOf(String itemId) {
		ItemRepo.Entry item = ItemRepo.get(itemId);
		return item == null ? SkyBlockPrices.nameOf(itemId) : item.plainName();
	}
}
