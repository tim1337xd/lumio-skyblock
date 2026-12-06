package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.hud.RarityText;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Diana mobs (2026-11-28, DianaPanels4.png): every mob of the burrows on a row of its own, rarest first, its name in its rarity's color, then how
 * many and their share in percent; at the foot all mobs and the mobs per hour. With "Only what I have" a mob shows once it came.
 */
public final class DianaMobsPanel extends DianaPanel {
	/** The rows' order: the rarest first, as the trackers list them. */
	static final DianaMob[] ORDER = {DianaMob.KING_MINOS, DianaMob.MANTICORE, DianaMob.SPHINX, DianaMob.MINOS_INQUISITOR,
		DianaMob.MINOS_CHAMPION, DianaMob.MINOTAUR, DianaMob.GAIA_CONSTRUCT, DianaMob.SIAMESE_LYNX, DianaMob.MINOS_HUNTER, DianaMob.CRETAN_BULL,
		DianaMob.HARPY, DianaMob.STRANDED_NYMPH};
	/** The gap between the columns: at least 12 panel pixels (2026-11-29). */
	private static final float COUNT_GAP = dev.tim1337.lumio.skyblock.hud.PlainFit.COLUMN_GAP;
	/** The foot: its line and one row. */
	private static final int FOOTER = 18;
	private static final int[] TILE = {0xFFFFB347, 0xFFE8923C};

	/** The former "Pause when idle" (Off, 1, 2 or 5 min), read once: it went to the Diana page's "Pause after" (2026-11-28). */
	static final String OLD_PAUSE = "pause_idle";

	private java.util.function.IntConsumer onOldPause;

	DianaMobsPanel(DianaStats stats, DianaStats sample, BooleanSupplier wanted, DianaPanelsFeature panels) {
		super("diana_mobs", "Diana mobs", "The Diana mobs you dug out, with their share.", MOBS_PLACE, stats, sample, wanted, null, panels);
		defaultPlaceOn(Screen.MEDIUM, Anchor.RIGHT, false, 86f, 46f, 0.75f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, false, 4f, 4f, 0.6f);
		summary("Diana mobs, mobs per hour");
		sharedRows();
	}

	/** @return the seconds "Pause after" takes from the former "Pause when idle": 1 min stays a minute, Off and longer become the most, 120 s */
	static int pauseFromOld(String old) {
		return "ONE".equals(old) ? 60 : 120;
	}

	@Override
	public void load(JsonObject json) {
		if (json.has(OLD_PAUSE) && json.get(OLD_PAUSE).isJsonPrimitive() && onOldPause != null) {
			onOldPause.accept(pauseFromOld(json.get(OLD_PAUSE).getAsString()));
		}
		super.load(json);
	}

	/** Told where the former setting's value goes, before the settings are read. */
	void onOldPause(java.util.function.IntConsumer consumer) {
		onOldPause = consumer;
	}

	private List<DianaMob> rows(DianaCounts counts) {
		List<DianaMob> shown = new ArrayList<>();
		for (DianaMob mob : ORDER) {
			if ((!onlyMine() || counts.count(mob) > 0) && drawsRow(mob.name())) {
				shown.add(mob);
			}
		}
		return shown;
	}

	@Override
	String sampleHidden() {
		return DianaMob.HARPY.name();
	}

	@Override
	int[] tile() {
		return TILE;
	}

	@Override
	float bodyHeight() {
		return rows(counts()).size() * ROW + FOOTER;
	}

	@Override
	void drawRows(Canvas ui, float top) {
		DianaCounts counts = counts();
		long total = counts.mobs();
		float right = panelWidth() - PanelKit.PAD;
		float y = top;
		List<DianaMob> rows = rows(counts);
		// fixed columns on the right, each as wide as its widest text: the count, then the share at the far right; the name takes what is left
		float shareWidth = 0;
		float countWidth = 0;
		for (DianaMob mob : rows) {
			shareWidth = Math.max(shareWidth, ui.widthScaled(share(counts.count(mob), total), PanelKit.SMALL));
			countWidth = Math.max(countWidth, ui.boldWidthScaled(PanelKit.grouped(counts.count(mob)), PanelKit.META));
		}
		float countRight = right - shareWidth - COUNT_GAP;
		float nameRight = countRight - countWidth - COUNT_GAP;
		for (DianaMob mob : rows) {
			fit.row(PanelKit.PAD + eyeRoom(isHidden(mob.name())) + ui.widthScaled(mob.title(), PanelKit.META), countWidth + COUNT_GAP + shareWidth);
		}
		for (DianaMob mob : rows) {
			long count = counts.count(mob);
			boolean gone = isHidden(mob.name());
			boolean had = count > 0 && !gone;
			row(ui, mob.name(), y, ROW, gone);
			eye(ui, gone, PanelKit.PAD, y, ROW);
			float nameX = PanelKit.PAD + eyeRoom(gone);
			RarityText.text(ui, ui.fitScaled(mob.title(), nameRight - nameX, PanelKit.META), nameX, y + 1f, PanelKit.META, dimmed(shade(DianaRarity.mob(mob)), had));

			String share = share(count, total);
			ui.textAtScaled(share, right - ui.widthScaled(share, PanelKit.SMALL), y + 1.5f, PanelKit.SMALL, dimmed(HudTheme.secondary(), had));
			String number = PanelKit.grouped(count);
			int numberColor = dimmed(HudTheme.text(), had);
			ui.textAtScaledBold(number, countRight - BoldText.width(ui, number, PanelKit.META, numberColor), y + 1f, PanelKit.META, numberColor);
			y += ROW;
		}
		foot(ui, y, "Mobs", PanelKit.grouped(total), perHour(total, counts.activeMillis));
	}

	/** @return "197 / h", or "" before a minute of hunting */
	static String perHour(long count, long activeMillis) {
		return activeMillis < 60_000L ? "" : PanelKit.grouped(Math.round(count / (activeMillis / 3_600_000.0))) + " / h";
	}

	/** @return "44.12 %", "0.05 %", "–" without mobs */
	static String share(long count, long total) {
		if (total <= 0) {
			return "–";
		}
		return PanelKit.decimals(count * 100.0 / total, 2) + " %";
	}
}
