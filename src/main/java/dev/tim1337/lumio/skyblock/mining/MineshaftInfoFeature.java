package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.skyblock.data.SkyBlock;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.data.TextContrast;
import dev.tim1337.lumio.skyblock.hud.TitleQueue;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

/**
 * Mineshaft info (asked for on 2026-11-29): on entering a Glacite Mineshaft, which shaft it is and which corpses it has, "Topaz Mineshaft · 2 Lapis,
 * 1 Tungsten, 1 Umber", once per visit, as soon as both are there ({@link ShaftAnnouncement}: looked at every tick, never again for the same
 * shaft, never after leaving). The shaft's name shows in its gemstone's or ore's color ({@link MineshaftCode#rgb()}), the corpse names in the
 * colors of their spots. The shaft comes from the sidebar's date line, which names it a few seconds after entering; the corpses from the
 * player list's "Frozen Corpses" widget. Where no code shows within 10 seconds, it tells the corpses alone; where the widget is switched off, it
 * says so once instead of guessing. Only reads what the server shows.
 */
public class MineshaftInfoFeature extends AddonFeature {
	/** Where it tells it. */
	public enum ShowAs {
		CHAT("Chat"), TITLE("Title"), BOTH("Both");

		final String label;

		ShowAs(String label) {
			this.label = label;
		}
	}

	/** How long the title shows, in milliseconds. */
	private static final long TITLE_MILLIS = 3_500L;
	private static final int DIM_RGB = 0xAAAAAA;
	/** Once the visit is told, how often it looks for the next one, in ticks. */
	private static final int TOLD_LOOK_TICKS = 20;

	private final Choice<ShowAs> showAs = add(make().choice("show_as", Component.literal("Show as"), ShowAs.CHAT, show -> Component.literal(show.label),
		Choice.Style.SEGMENTED), "General");

	private final ShaftAnnouncement announcement = new ShaftAnnouncement();
	private int tick;
	/** The hint to switch the widget on is given once per game. */
	private boolean widgetHinted;

	public MineshaftInfoFeature() {
		super("mineshaft_info", "Mineshaft info", "Which mineshaft you are in and its corpses.", false);
		iconRgb(0x3AF2FF);
		iconName("pickaxe");
		summary("Tells the shaft and its corpses when you enter");
	}

	public void register() {
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.of(id()).tick(this::tick));
	}

	private void tick(Minecraft client) {
		if (!isEnabled() || client.level == null || !SkyBlock.inSkyBlock()) {
			return;
		}
		boolean inShaft = SkyBlockArea.inMineshaft();
		// every tick until this visit is told, then once a second, only to notice the next shaft
		if (announcement.told() && ++tick % TOLD_LOOK_TICKS != 0) {
			return;
		}
		if (!inShaft) {
			announcement.look(System.currentTimeMillis(), false, null, false, false);
			return;
		}
		List<String> tab = SkyBlockArea.tab();
		List<String> sidebar = SkyBlockArea.sidebar();
		FrozenCorpses corpses = FrozenCorpses.of(tab);
		MineshaftCode code = MineshaftCode.of(sidebar);
		boolean listed = corpses.shown() && !corpses.corpses().isEmpty();
		switch (announcement.look(System.currentTimeMillis(), true, ShaftAnnouncement.serverOf(tab, sidebar), code != null, listed)) {
			case TELL -> tell(code.displayName(), code.rgb(), corpses);
			case TELL_WITHOUT_TYPE -> tell("Mineshaft", MineshaftCode.UNKNOWN_RGB, corpses);
			case HINT_WIDGET -> {
				if (!corpses.shown() && !widgetHinted) {
					widgetHinted = true;
					LumioChat.info(Component.literal("Turn on the Frozen Corpses widget with /tab").withStyle(ChatFormatting.GRAY));
				}
			}
			case WAIT -> {
			}
		}
	}

	private void tell(String shaft, int shaftRgb, FrozenCorpses corpses) {
		ShowAs where = showAs.get();
		if (where != ShowAs.TITLE) {
			LumioChat.info(Component.literal(shaft).withColor(shaftRgb).append(Component.literal(" · ").withColor(DIM_RGB)).append(corpseList(corpses)));
		}
		if (where != ShowAs.CHAT) {
			TitleQueue.show(Component.literal(shaft).withColor(shaftRgb), corpseList(corpses), TITLE_MILLIS, false);
		}
	}

	/**
	 * @return the corpses, "2 Lapis, 1 Tungsten": the names in the colors of their spots (lifted where too dark for the chat, as the blue of
	 *         Lapis), the rest quiet
	 */
	static Component corpseList(FrozenCorpses corpses) {
		MutableComponent list = Component.empty();
		for (FrozenCorpses.Part part : corpses.summaryParts()) {
			list.append(Component.literal(part.text()).withColor(part.kind() == null ? DIM_RGB
				: TextContrast.readableOnDark(part.kind().rgb(), MineshaftCode.LEAST_CONTRAST)));
		}
		return list;
	}
}
