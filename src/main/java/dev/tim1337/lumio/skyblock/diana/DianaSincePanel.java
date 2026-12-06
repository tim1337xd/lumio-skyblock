package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.Rarity;
import dev.tim1337.lumio.skyblock.hud.RarityText;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Diana stats (2026-12-01, variant A of DianaStats2.png): one block per rare mob, in the Mobs panel's order and its name in the Mobs panel's color,
 * with the mobs since the last one on the right ("183 mobs"); under it, indented beside a thin line, its drops with the kills of that mob since the
 * last one ("3 kills"), the Chimera by loot share marked "LS" with the loot share Inquisitors since the last one (never the own kills,
 * {@link LootShareRule}). The Champion and the Minotaur have no counter of their own, only their drops. A gap between the blocks, a small "since the last one" over the numbers, the numbers white in one column. Every counter always shows (2026-11-28); a
 * counter whose mob or drop has not come yet counts from the start of the range.
 */
public final class DianaSincePanel extends DianaPanel {
	/** A drop row: its short name, whether it counts loot share kills since a loot share (else own kills since an own drop), and its counter. */
	record DropRow(String name, boolean lootShare, DianaCounts.Since since) {
		/** @return what hiding it is kept under: the drop's, as on the loot panel */
		String key() {
			return since.drop.name() + (lootShare ? DianaLootPanel.SHARE_KEY : "");
		}

		long of(DianaCounts counts) {
			return lootShare ? counts.sinceShare(since.drop) : counts.since(since);
		}
	}

	/** A rare mob's block: the mob, its "mobs since" counter (null for the Champion and the Minotaur), and its drops, the rarer first. */
	record Block(DianaMob mob, DianaCounts.Since mobsSince, List<DropRow> drops) {
		/** @return the block's height: the mob's row and a row per drop */
		float height() {
			return MOB_ROW + drops.size() * ROW;
		}

		/** @return what hiding the whole block is kept under: its mob's */
		String key() {
			return mob.name();
		}
	}

	private static final int[] TILE = {0xFFA7B4FF, 0xFF8E9BFF};
	/** The contrast every mob name has at least, on the dark glass and on the Plain backdrop alike: the rarity colors' rule (checked by the unit test). */
	static final double LEAST_CONTRAST = Rarity.LEAST_CONTRAST;
	/** The mob's row, a little taller than a drop's row, the gap between two blocks and the caption's row, in panel pixels. */
	static final float MOB_ROW = 12f;
	static final float BLOCK_GAP = 5f;
	static final float CAPTION = 8f;
	/** Where a drop's name starts after the panel's side, and where the thin line beside the drops stands and how wide it is. */
	private static final float DROP_INDENT = 9f;
	private static final float LINE_X = 1.5f;
	private static final float LINE_WIDTH = 1f;
	/** The gap between a number and its unit, and between a name and the number column, in panel pixels. */
	private static final float UNIT_GAP = 5f;
	private static final float NUMBER_GAP = 6f;
	/** How small the units and the caption are against the rows' text, and how quiet they are on the glass. */
	private static final float UNIT_SCALE = 0.85f;
	private static final float FAINT_OPACITY = 0.7f;
	/** How bright a drop's name is on the glass, under its mob's name; the thin line's opacity. */
	private static final float DROP_OPACITY = 0.82f;
	private static final float LINE_OPACITY = 0.14f;
	private static final float PLAIN_LINE_OPACITY = 0.45f;
	static final String CAPTION_TEXT = "since the last one";
	static final String MOBS = "mobs";
	static final String KILLS = "kills";

	/** The blocks, made once: every counter always shows (2026-11-28). */
	static final List<Block> BLOCKS = blocks();

	DianaSincePanel(DianaStats stats, DianaStats sample, BooleanSupplier wanted, Supplier<DianaStats.Scope> former, DianaPanelsFeature panels) {
		super("diana_since", "Diana stats", "Mobs and kills since each rare thing.", STATS_PLACE, stats, sample, wanted, former, panels);
		defaultPlaceOn(Screen.MEDIUM, Anchor.LEFT, false, 4f, 4f, 0.75f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, true, 4f, 4f, 0.6f);
		summary("Mobs and kills since each rare thing");
		sharedRows();
	}

	/** @return the blocks in the Mobs panel's order: each rare mob with a counter of its own or of a drop, its drops the rarer first */
	private static List<Block> blocks() {
		List<Block> blocks = new ArrayList<>();
		for (DianaMob mob : DianaMobsPanel.ORDER) {
			DianaCounts.Since mobsSince = null;
			List<DianaCounts.Since> drops = new ArrayList<>();
			for (DianaCounts.Since since : DianaCounts.Since.values()) {
				if (since.mob != mob) {
					continue;
				}
				if (since.drop == null) {
					mobsSince = since;
				} else {
					drops.add(since);
				}
			}
			if (mobsSince == null && drops.isEmpty()) {
				continue;
			}
			// the rarer drop first (2026-11-29), as the loot panel ranks them
			drops.sort(Comparator.comparingDouble(since -> DianaLootPanel.rareness(since.drop)));
			List<DropRow> rows = new ArrayList<>();
			for (DianaCounts.Since since : drops) {
				rows.add(new DropRow(shortName(since.drop), false, since));
				if (since.drop == DianaDrop.CHIMERA) {
					rows.add(new DropRow(shortName(since.drop), true, since));
				}
			}
			blocks.add(new Block(mob, mobsSince, List.copyOf(rows)));
		}
		return List.copyOf(blocks);
	}

	/** @return a drop's name as the block shows it under its mob: the long ones by their last word, as the mockup has them */
	static String shortName(DianaDrop drop) {
		return switch (drop) {
			case SHIMMERING_WOOL -> "Wool";
			case MANTI_CORE -> "Core";
			case FATEFUL_STINGER -> "Stinger";
			default -> drop.title();
		};
	}

	/**
	 * @return a mob's name color: the Mobs panel's, taken only from {@link DianaRarity} so both panels follow its one list; they read with
	 *         {@link #LEAST_CONTRAST} on the dark glass and on the Plain backdrop
	 */
	static int mobColor(DianaMob mob) {
		return 0xFF000000 | DianaRarity.mob(mob);
	}

	/** @return the rows' height: the caption, the blocks and the gaps between them */
	static float rowsHeight() {
		float height = CAPTION;
		for (Block block : BLOCKS) {
			height += block.height();
		}
		return height + (BLOCKS.size() - 1) * BLOCK_GAP;
	}

	@Override
	int[] tile() {
		return TILE;
	}

	/** Every row always shows here: "Only what I have" is for Mobs and Loot (2026-11-28), so this sheet has no such row. */
	@Override
	boolean hasOnlyMine() {
		return false;
	}

	@Override
	float bodyHeight() {
		float height = captionRow;
		int blocks = 0;
		for (Block block : BLOCKS) {
			int drops = dropsDrawn(block);
			if (draws(block, drops)) {
				height += MOB_ROW + drops * ROW;
				blocks++;
			}
		}
		return height + Math.max(0, blocks - 1) * BLOCK_GAP;
	}

	/** @return whether a block is drawn: not a hidden one while playing, nor one with nothing left to show, as the Champion's without its drop */
	private boolean draws(Block block, int drops) {
		return drawsRow(block.key()) && (block.mobsSince() != null || drops > 0);
	}

	private int dropsDrawn(Block block) {
		int drawn = 0;
		for (DropRow drop : block.drops()) {
			drawn += drawsRow(drop.key()) ? 1 : 0;
		}
		return drawn;
	}

	@Override
	String sampleHidden() {
		return DianaDrop.LOOTING_VII.name();
	}

	/**
	 * The caption's row as last drawn: in the Minecraft font its letters are up to as tall as the row, and it stood right on the first mob (2026-12-03);
	 * there the row is the letters and a font pixel or two under them.
	 */
	private float captionRow = CAPTION;
	private static final float CAPTION_PIXELS = 9f;

	@Override
	void drawRows(Canvas ui, float top) {
		DianaCounts counts = counts();
		boolean plain = Draw.plain();
		float unitScale = PanelKit.SMALL * UNIT_SCALE;
		int faint = plain ? HudTheme.secondary() : Draw.withOpacity(HudTheme.secondary(), FAINT_OPACITY);
		float right = panelWidth() - PanelKit.PAD;
		float unitWidth = Math.max(ui.widthScaled(MOBS, unitScale), ui.widthScaled(KILLS, unitScale));
		float numberWidth = 0f;
		for (Block block : BLOCKS) {
			if (block.mobsSince() != null) {
				numberWidth = Math.max(numberWidth, ui.boldWidthScaled(PanelKit.grouped(counts.since(block.mobsSince())), PanelKit.META));
			}
			for (DropRow drop : block.drops()) {
				numberWidth = Math.max(numberWidth, ui.boldWidthScaled(PanelKit.grouped(drop.of(counts)), PanelKit.META));
			}
		}
		float numberRight = right - unitWidth - UNIT_GAP;
		float nameRoom = numberRight - numberWidth - NUMBER_GAP;
		float columns = numberWidth + UNIT_GAP + unitWidth;

		// the caption over the number column, right-aligned with the units
		captionRow = Draw.pixelFont() ? Math.max(CAPTION, CAPTION_PIXELS * Draw.pixelFontPixel(unitScale)) : CAPTION;
		float captionWidth = ui.widthScaled(CAPTION_TEXT, unitScale);
		ui.textAtScaled(CAPTION_TEXT, right - captionWidth, top, unitScale, faint);
		fit.need(2 * PanelKit.PAD + captionWidth);

		float y = top + captionRow;
		for (Block block : BLOCKS) {
			int dropsDrawn = dropsDrawn(block);
			if (!draws(block, dropsDrawn)) {
				continue;
			}
			// a hidden mob hides its block: a click on any row of it brings the block back
			boolean blockGone = isHidden(block.key());
			String name = block.mob().title();
			boolean counted = block.mobsSince() != null;
			// up to this row's own number, not the widest one: "Minos Inquisitor" stays whole in the Minecraft font at 0.8
			float nameEnd = counted ? numberRight - ui.boldWidthScaled(PanelKit.grouped(counts.since(block.mobsSince())), PanelKit.META) - NUMBER_GAP : right;
			row(ui, block.key(), y, MOB_ROW, blockGone);
			eye(ui, blockGone, PanelKit.PAD, y, MOB_ROW);
			float mobX = PanelKit.PAD + eyeRoom(blockGone);
			int color = dimmed(shade(mobColor(block.mob())), !blockGone);
			RarityText.bold(ui, BoldText.fit(ui, name, nameEnd - mobX, PanelKit.META, color), mobX, y + 1.5f, PanelKit.META, color);
			if (counted) {
				number(ui, PanelKit.grouped(counts.since(block.mobsSince())), MOBS, numberRight, right, y + 0.5f, unitScale, faint, !blockGone);
			}
			fit.row(mobX + ui.boldWidthScaled(name, PanelKit.META), counted ? columns : 0f);
			y += MOB_ROW;

			// the drops, indented beside a thin line that runs along all of them
			float dropsTop = y;
			float nameX = PanelKit.PAD + DROP_INDENT;
			int dropColor = plain ? HudTheme.text() : Draw.withOpacity(HudTheme.text(), DROP_OPACITY);
			for (DropRow drop : block.drops()) {
				if (!drawsRow(drop.key())) {
					continue;
				}
				boolean gone = isHidden(drop.key());
				boolean had = !gone && !blockGone;
				row(ui, blockGone ? block.key() : drop.key(), y, ROW, !had);
				eye(ui, gone, nameX, y, ROW);
				float dropX = nameX + eyeRoom(gone);
				float markWidth = drop.lootShare() ? ui.boldWidthScaled("LS", unitScale) + 4f : 0f;
				String dropName = ui.fitScaled(drop.name(), nameRoom - dropX - markWidth, PanelKit.META);
				ui.textAtScaled(dropName, dropX, y + 1f, PanelKit.META, dimmed(dropColor, had));
				if (drop.lootShare()) {
					lootShareMark(ui, dropX + ui.widthScaled(dropName, PanelKit.META) + 4f, y, 0);
				}
				number(ui, PanelKit.grouped(drop.of(counts)), KILLS, numberRight, right, y, unitScale, faint, had);
				fit.row(dropX + ui.widthScaled(drop.name(), PanelKit.META) + markWidth, columns);
				y += ROW;
			}
			if (dropsDrawn > 0) {
				int line = plain ? Draw.withOpacity(HudTheme.secondary(), PLAIN_LINE_OPACITY) : Draw.withOpacity(HudTheme.text(), LINE_OPACITY);
				ui.roundedSmooth(PanelKit.PAD + LINE_X, dropsTop + 1f, LINE_WIDTH, y - dropsTop - 2f, LINE_WIDTH / 2f, line);
			}
			y += BLOCK_GAP;
		}
	}

	/** Draws a number white and bold, right-aligned on the number column, and its small quiet unit after it, right-aligned on the panel's side. */
	private static void number(Canvas ui, String number, String unit, float numberRight, float right, float y, float unitScale, int faint,
		boolean had) {
		ui.textAtScaledBold(number, numberRight - ui.boldWidthScaled(number, PanelKit.META), y + 1f, PanelKit.META, dimmed(HudTheme.text(), had));
		ui.textAtScaled(unit, right - ui.widthScaled(unit, unitScale), y + 2f, unitScale, dimmed(faint, had));
	}
}
