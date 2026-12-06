package dev.tim1337.lumio.skyblock.dragons;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.hud.PlainFit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Collection;
import java.util.List;

/** The last three dragons as small cards beside the dragon's profit: kind in its color, eyes placed, place, weight and what dropped. A dragon the player placed no eyes for is faint. */
public class LastDragonsHudFeature extends AddonPanel {
	private static final int WIDTH = 190;
	/** How wide the drops may make the panel in the Minecraft font (2026-12-03); past it they take more lines. */
	private static final int MOST_FOR_DROPS = 230;
	private static final int CARD_HEIGHT = 42;
	/** From one line of drops to the next; a card grows by it. */
	private static final int DROPS_LINE = 11;
	private static final int CARD_GAP = 4;
	private static final int HEAD = 13;
	private static final int DOT = 5;
	private static final float FAINT = 0.5f;
	private static final String UNCOUNTED = "Not placed for · not counted";
	private static final String NOTHING = "Nothing dropped";

	private final DragonProfit dragons;

	public LastDragonsHudFeature(DragonProfit dragons) {
		super("last_dragons", "Last dragons", "Your last three dragons and their drops.", true, Anchor.LEFT, false, 216f, 220f);
		defaultPlaceOn(Screen.MEDIUM, Anchor.RIGHT, false, 86f, 34f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, true, 4f, 4f, 0.6f);
		pageGroup("Dragons");
		this.dragons = dragons;
		iconRgb(SystemColors.ORANGE_RGB);
		iconName("swoosh");
		summary("Your last three dragons");
		lookIn("Look");
		offerNoBackground();
	}

	private Collection<DragonRecord> shownRecords() {
		return simulated() && dragons.last().isEmpty() ? dragons.sampleRecords() : dragons.last();
	}

	@Override
	public boolean shown(Minecraft client) {
		return dragons.showsLast() && SkyBlock.allowed() && ProfitActivity.DRAGONS.engaged() && !dragons.last().isEmpty();
	}

	@Override
	public int panelWidth() {
		return fit.width(WIDTH, !hasBackground());
	}

	/** What the cards need, for the width of a Plain panel (2026-11-29): every card the same width, that of the widest. */
	private final PlainFit fit = new PlainFit();

	@Override
	public int panelHeight() {
		int count = Math.max(1, shownRecords().size());
		return HEAD + count * (CARD_HEIGHT + CARD_GAP) + (Draw.pixelFont() ? moreLines * DROPS_LINE : 0);
	}

	/** The lines of drops past the first of every card together, as last drawn: like the width, the height follows from the next frame on. */
	private int moreLines;

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		ui.textAtScaled("LAST DRAGONS", 2f, 2f, TextScale.SMALL, HudTheme.secondary());
		fit.begin();
		fit.need(2f + ui.widthScaled("LAST DRAGONS", TextScale.SMALL) + PanelKit.PAD);
		int y = HEAD;
		float before = Draw.alpha();
		int more = 0;
		for (DragonRecord record : shownRecords()) {
			Draw.setAlpha(before * (record.counted ? 1f : FAINT));
			int lines = drawCard(ui, record, y);
			more += lines - 1;
			y += cardHeight(lines) + CARD_GAP;
		}
		moreLines = more;
		fit.end();
		Draw.setAlpha(before);
	}

	private static int cardHeight(int dropLines) {
		return CARD_HEIGHT + (dropLines - 1) * DROPS_LINE;
	}

	/** @return how many lines its drops took */
	private int drawCard(Canvas ui, DragonRecord record, int y) {
		List<String> drops = !record.counted ? List.of(UNCOUNTED) : record.drops.isEmpty() ? List.of(NOTHING) : record.drops;
		List<String> lines = dropLines(ui, record.kind, drops, panelWidth());
		drawGlassCard(ui, y, cardHeight(lines.size()));
		float x = PanelKit.PAD;
		ui.rounded(Math.round(x), y + 7, DOT, DOT, Radius.XS, 0xFF000000 | DragonFormats.rgb(record.kind));
		ui.textAtScaledBold(record.kind + " Dragon", x + DOT + 4f, y + 5f, TextScale.BODY, HudTheme.text());
		String eyes = record.eyes == 1 ? "1 eye" : record.eyes + " eyes";
		ui.textAtScaled(eyes, panelWidth() - PanelKit.PAD - ui.widthScaled(eyes, TextScale.SMALL), y + 6f, TextScale.SMALL, HudTheme.secondary());
		String standing = "Place " + (record.place > 0 ? "#" + record.place : "–") + "   Weight " + (record.counted && record.weight > 0 ? record.weight : "–");
		ui.textAtScaled(standing, x, y + 18f, TextScale.SMALL, HudTheme.secondary());
		for (int i = 0; i < lines.size(); i++) {
			ui.textAtScaled(lines.get(i), x, y + 29f + i * DROPS_LINE, TextScale.SMALL, HudTheme.text());
		}
		fit.row(x + DOT + 4f + ui.boldWidthScaled(record.kind + " Dragon", TextScale.BODY), ui.widthScaled(eyes, TextScale.SMALL));
		fit.row(x + ui.widthScaled(standing, TextScale.SMALL), 0f);
		float widest = 0f;
		for (String line : Draw.pixelFont() ? dropLines(ui, record.kind, drops, MOST_FOR_DROPS) : List.of(String.join(DropLines.BETWEEN, drops))) {
			widest = Math.max(widest, ui.widthScaled(line, TextScale.SMALL));
		}
		fit.nameRow(x + widest, 0f);
		return lines.size();
	}

	/** @return the drops as a panel of this width shows them: in Lumio's font on one line, in the Minecraft font on as many as they need */
	private static List<String> dropLines(Canvas ui, String kind, List<String> drops, int width) {
		float room = width - 2f * PanelKit.PAD;
		if (!Draw.pixelFont()) {
			return List.of(ui.fitScaled(String.join(DropLines.BETWEEN, drops), room, TextScale.SMALL));
		}
		return DropLines.of(kind, drops, room, text -> ui.widthScaled(text, TextScale.SMALL), text -> ui.fitScaled(text, room, TextScale.SMALL));
	}

	private void drawGlassCard(Canvas ui, int y, int height) {
		var pose = ui.graphics().pose();
		pose.pushMatrix();
		pose.translate(0f, y);
		drawGlass(ui, panelWidth(), height, PanelKit.RADIUS);
		pose.popMatrix();
	}
}
