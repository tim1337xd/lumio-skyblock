package dev.tim1337.lumio.skyblock.farming;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.hud.HudEditor;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Toggle;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.Radius;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.motion.Spring;
import dev.tim1337.lumio.api.experimental.ui.Toasts;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.data.SkyBlockTime;
import dev.tim1337.lumio.skyblock.hud.PlainFit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Garden visitors for Hypixel SkyBlock, like SkyHanni: who is there, how many of the maximum, and when the next one arrives. Everything is read
 * from the "Visitors" player list widget (enabled via /widgets): the title holds the count, the lines below the names, and the next visitor time
 * is a separate line. A notification can be shown when a new visitor arrives.
 */
public class VisitorHudFeature extends AddonPanel {
	/** The widget title with the count: "Visitors: (3)". */
	private static final Pattern TITLE = Pattern.compile("^Visitors:?\\s*\\((\\d{1,9})\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern NEXT = Pattern.compile("Next Visitor:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
	private static final int MOST = 5;

	private static final int PAD = PanelKit.PAD;
	/** How far the header reaches above the content, which starts 6 below it. */
	private static final int HEADER_ABOVE = 6;
	private static final int LINE_BASE = 13;
	/** The widest countdown the next visitor usually shows, measured so a Plain panel keeps its width while it counts down. */
	private static final String CLOCK_SAMPLE = "00:00";

	private final Toggle showNames = add(make().toggle("show_names", Component.literal("Visitor names"), true), "General");
	private final Toggle showNext = add(make().toggle("show_next", Component.literal("Next visitor timer"), true), "General");
	private final Toggle notify = add(make().toggle("notify", Component.literal("Visitor alert"), false), "General");

	private final Spring shownAmount = Spring.bouncy(Spring.GENTLE);
	private final Spring height = Spring.smooth(Spring.DEFAULT);
	private List<String> visitors = List.of();
	private int count = -1;
	/** When the next visitor arrives, or 0 if unknown. */
	private long nextAt;
	private boolean seen;

	public VisitorHudFeature() {
		super("visitor_hud", "Visitors", "Garden visitors: who, how many, next one.", false, Anchor.LEFT, false, 200f, 230f);
		defaultPlaceOn(Screen.MEDIUM, Anchor.RIGHT, false, 86f, 93f);
		defaultPlaceOn(Screen.SMALL, Anchor.RIGHT, false, 83f, 110f, 0.6f);
		offerCardSize();
		iconRgb(SystemColors.GREEN_RGB);
		iconName("person");
		summary("Garden visitors and the next one");
		lookIn("Look");
		offerHeader();
		offerNoBackground();
	}

	private boolean allowedHere() {
		return SkyBlock.allowed();
	}

	/** The player list read last; the same list is not parsed again (it refreshes once per second, while this runs every frame). */
	private List<String> readTab;

	private void readWidget() {
		List<String> tab = SkyBlockArea.tab();
		if (tab == readTab) {
			return;
		}
		readTab = tab;
		List<String> names = new ArrayList<>();
		boolean inBox = false;
		boolean found = false;
		int newCount = -1;
		for (String line : tab) {
			String plain = line.strip();
			Matcher next = NEXT.matcher(plain);
			if (next.find()) {
				long left = SkyBlockTime.parse(next.group(1));
				if (left >= 0) {
					long end = System.currentTimeMillis() + left;
					// whole seconds: keep the counted time while it agrees
					if (nextAt == 0 || Math.abs(end - nextAt) > 1500) {
						nextAt = end;
					}
				} else if (next.group(1).toLowerCase().contains("full") || next.group(1).toLowerCase().contains("queue")) {
					nextAt = 0;
				}
				continue;
			}
			Matcher title = TITLE.matcher(plain);
			if (title.find()) {
				inBox = true;
				found = true;
				newCount = Integer.parseInt(title.group(1));
				continue;
			}
			if (!inBox) {
				continue;
			}
			if (plain.isEmpty() || plain.endsWith(":")) {
				inBox = false;
				continue;
			}
			names.add(plain);
		}
		if (!found) {
			return;
		}
		if (notify.get() && seen && newCount > count && count >= 0) {
			Toasts.info("Visitor", newCount + (newCount == 1 ? " visitor is" : " visitors are") + " in the Garden");
		}
		seen = true;
		count = newCount;
		visitors = names;
	}

	@Override
	public void prepare(Minecraft client) {
		boolean here = allowedHere() && SkyBlockArea.inGarden();
		if (here) {
			readWidget();
		}
		// only where relevant, also in the HUD editor, where it then appears in its displayed position
		shownAmount.follow(simulated() || here ? 1f : 0f);
		height.follow(panelHeightNow());
	}

	@Override
	public boolean shown(Minecraft client) {
		return shownAmount.value() > 0.01f;
	}

	@Override
	public boolean inEditorWhenHidden() {
		return false;
	}

	@Override
	public int panelWidth() {
		return fit.width(cardWidth(), !hasBackground());
	}

	/** What the rows need, for the width of a Plain panel. */
	private final PlainFit fit = new PlainFit();

	private List<String> shownNames() {
		if (HudEditor.isOpen() && !seen) {
			return List.of("Jacob", "Andrew", "Liam");
		}
		return visitors;
	}

	private int panelHeightNow() {
		int lines = (showNames.get() ? Math.max(1, shownNames().size()) : 0) + (showNext.get() ? 1 : 0);
		return header() + 6 + lines * line(LINE_BASE) + PAD - 3;
	}

	/** @return where the header row ends: 6 above the content, which starts under the header or at the top when it is hidden */
	private int header() {
		return contentTop() - HEADER_ABOVE;
	}

	@Override
	public int panelHeight() {
		return Math.max(header() + 8, Math.round(height.value()));
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		float amount = Mth.clamp(shownAmount.value(), 0f, 1f);
		float alphaBefore = Draw.alpha();
		Draw.setAlpha(alphaBefore * amount);
		try {
			int h = panelHeight();
			int width = panelWidth();
			drawGlass(ui, width, h, PanelKit.RADIUS);
			graphics.enableScissor(0, 0, width, h);
			fit.begin();
			int text = HudTheme.text();
			int secondary = HudTheme.secondary();
			int shownCount = HudEditor.isOpen() && !seen ? 3 : Math.max(0, count);
			String meta = shownCount + " / " + MOST;
			familyHeader(ui, width, "people", PanelKit.TILE_GARDEN, "Visitors", meta, shownCount >= MOST ? SystemColors.ORANGE : 0, false);
			fit.header(ui, "Visitors", ui.widthScaled(meta, PanelKit.META));
			int y = header() + 6;
			if (showNames.get()) {
				List<String> names = shownNames();
				if (names.isEmpty()) {
					String empty = seen ? "No visitors" : "Visitors widget missing: /widgets";
					ui.textAtScaled(empty, PAD + 1, y + 1f, TextScale.SMALL, secondary);
					fit.row(PAD + 1 + ui.widthScaled(empty, TextScale.SMALL), 0f);
					y += line(LINE_BASE);
				}
				for (String name : names) {
					ui.roundedSmooth(PAD + 1, y + 4f, 4f, 4f, Radius.pill(4f), accentArgb());
					fit.nameRow(PAD + 10 + ui.widthScaled(name, TextScale.SMALL), 0f);
					// a Plain panel hugs its names, so its room is its own width (2026-11-29)
					float room = hasBackground() ? width - PAD * 2 - 12 : width - PAD * 2 - 10;
					ui.textAtScaled(ui.fitScaled(name, room, TextScale.SMALL), PAD + 10, y + 1f, TextScale.SMALL, text);
					y += line(LINE_BASE);
				}
			}
			if (showNext.get()) {
				long left = nextAt == 0 ? -1 : nextAt - System.currentTimeMillis();
				String value = shownCount >= MOST ? "full" : left < 0 ? "not known" : left == 0 ? "now" : SkyBlockTime.clock(left);
				ui.textAtScaled("Next visitor", PAD + 1, y + 1f, TextScale.SMALL, secondary);
				float vw = ui.widthScaled(value, TextScale.SMALL);
				// the countdown measured as at least "00:00", so the Plain width does not change with every second
				fit.row(PAD + 1 + ui.widthScaled("Next visitor", TextScale.SMALL), Math.max(vw, ui.widthScaled(CLOCK_SAMPLE, TextScale.SMALL)));
				ui.textAtScaled(value, width - PAD - vw, y + 1f, TextScale.SMALL, text);
			}
			graphics.disableScissor();
		} finally {
			fit.end();
			Draw.setAlpha(alphaBefore);
		}
	}
}
