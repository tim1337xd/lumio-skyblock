package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.TextInput;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.data.CommandSender;
import dev.tim1337.lumio.skyblock.data.PartyList;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Diana › Chat messages (2026-12-03; from 2026-12-01 "Drop messages", before that the Rare drops feature, whose id it keeps): the player's own text per
 * rare drop ({@link OwnDropText}), in the title, in his chat or both; one party message per drop, off at first; the stats line of his own rare mob, off at
 * first; and the back to back lines, in his chat and to the party (off at first). The titles and sounds themselves are the alerts of Rare mobs.
 */
public final class DianaRareDropsFeature extends AddonFeature {
	/** The sections of the sheet, in this order. */
	private static final String OWN_GROUP = "My own text";
	private static final String PARTY_GROUP = "Tell the party";
	private static final String STATS_GROUP = "Stats line";
	private static final String BACK_TO_BACK_GROUP = "Back to back";
	private static final int PREVIEW_HEIGHT = 44;
	private static final int PREVIEW_PAD = 10;
	/** The preview lies over a little landscape, so its text is white with a shadow, as a title is. */
	private static final int PREVIEW_SHADOW = 0xB0000000;
	/** The rare drops, which may have a text of their own and may be told. */
	private static final List<DianaDrop> RARE = Arrays.stream(DianaDrop.all()).filter(DianaDrop::rare).toList();

	/** Whose text the group shows and edits. */
	private final Choice<DianaDrop> ownDrop = make().choice("own_drop", Component.literal("Drop"), DianaDrop.CHIMERA,
		drop -> Component.literal(shortTitle(drop)), Choice.Style.DROPDOWN, RARE);
	/** One text per rare drop; empty: Lumio's own wording. */
	private final Map<DianaDrop, TextInput> ownTexts = new EnumMap<>(DianaDrop.class);
	/** "Shown as": the title's second line, a chat line of the player's own, and the party (the same switch as "Tell the party"). */
	private final Toggle ownTitle = make().toggle("own_title", Component.literal("Title"), true, Toggle.Style.CHECKBOX);
	private final Toggle ownChat = make().toggle("own_chat", Component.literal("My chat"), false, Toggle.Style.CHECKBOX);
	private final Toggle tellParty = make().toggle("tell_party", Component.literal("Tell the party"), false);
	private final Map<DianaDrop, Toggle> tellFor = new EnumMap<>(DianaDrop.class);
	/**
	 * "Stats line" (2026-12-01, DianaMenu2; SBO's Stats Message in our words): one chat line only the player sees when his own rare mob comes, with the
	 * mobs since the last of its kind, as the Stats panel counts them. Off at first.
	 */
	private final Toggle statsMessage = make().toggle("stats_message", Component.literal("Stats line"), false);
	/** A back-to-back streak of mobs and drops: one chat line of the player's own, and one party message per step of his own (off at first). */
	private final Toggle backToBackChat = make().toggle(DianaSettingsMove.BACK_TO_BACK_CHAT, Component.literal("Back to back in my chat"), true);
	private final Toggle backToBackParty = make().toggle(DianaSettingsMove.BACK_TO_BACK_PARTY, Component.literal("Back to back to the party"), false);

	public DianaRareDropsFeature() {
		super(DianaSettingsMove.RARE_DROPS, "Chat messages", "Your own texts, party, stats, back to back", false);
		pageGroup(DianaFeature.CHAT_GROUP);
		searchWords("drop messages rare drops chimera stick relic own custom message text placeholder party announce tell b2b back to back streak mobs since");
		iconRgb(SystemColors.PINK_RGB);
		iconName("bubble");
		summary("Your own texts, party, stats, back to back");
		ownRows();
		add(tellParty, PARTY_GROUP, "One party message per rare drop");
		List<Toggle> told = new ArrayList<>();
		for (DianaDrop drop : RARE) {
			Toggle toggle = make().toggle("tell_" + drop.name().toLowerCase(Locale.ROOT), Component.literal(drop.title()), true, Toggle.Style.CHECKBOX);
			tellFor.put(drop, toggle);
			told.add(toggle);
		}
		add(make().multi("tell_drops", Component.literal("For"), told), PARTY_GROUP).under(tellParty);
		add(statsMessage, STATS_GROUP, "Mobs since the last one of its kind");
		add(backToBackChat, BACK_TO_BACK_GROUP, "A line when yours come in a row");
		add(backToBackParty, BACK_TO_BACK_GROUP, "One party message each time");
	}

	/** The player's own message (DianaAdditions.png 2): the drop, its text, the placeholders to click in, where it shows, how it looks, and Reset. */
	private void ownRows() {
		add(ownDrop, OWN_GROUP);
		for (DianaDrop drop : RARE) {
			TextInput text = make().text("own_" + drop.name().toLowerCase(Locale.ROOT), Component.literal("Text"), "", false).cleaned(OwnDropText::clean);
			ownTexts.put(drop, text);
			add(text, OWN_GROUP, "Empty: Lumio's own wording").visibleWhen(() -> ownDrop.get() == drop);
		}
		List<Toggle> chips = new ArrayList<>();
		for (String name : OwnDropText.CHIPS) {
			chips.add(make().derivedToggle("insert_" + name, Component.literal("{" + name + "}"), () -> editedText().get().contains("{" + name + "}"),
				in -> editedText().set(OwnDropText.toggled(editedText().get(), name, in))));
		}
		add(make().multi("own_insert", Component.literal("Insert"), chips).asChips(), OWN_GROUP);
		add(make().multi("own_shown_as", Component.literal("Shown as"), List.of(ownTitle, ownChat,
			make().derivedToggle("own_party", Component.literal("Party chat"), tellParty::get, tellParty::set))).asChips(), OWN_GROUP);
		add(make().preview("own_preview", Component.literal("Preview"), PREVIEW_HEIGHT, this::paintPreview), OWN_GROUP);
		add(make().action("own_reset", Component.literal("Lumio's own wording"), Component.literal("Reset"), false, () -> editedText().reset()), OWN_GROUP);
	}

	/** @return a drop's name as the dropdown has room for it */
	private static String shortTitle(DianaDrop drop) {
		return drop == DianaDrop.BRAIDED_GRIFFIN_FEATHER ? "Braided Feather" : drop.title();
	}

	private TextInput editedText() {
		return ownTexts.get(ownDrop.get());
	}

	/** The chosen drop's message with example numbers, in its colors: the chat and party line where those show it, else the title's own text. */
	private void paintPreview(Canvas ui, int x, int y, int width, int height) {
		DianaDrop drop = ownDrop.get();
		String mob = drop.mob() == null ? "" : drop.mob().title();
		OwnDropText.Facts facts = new OwnDropText.Facts(drop.title(), mob, 3, 312, BackToBack.word(BackToBack.LEAST), 0, 2, 41, false);
		List<OwnDropText.Part> parts = ownChat.get() || tellParty.get() ? parts(drop, facts, facts.since(), 1) : titleParts(drop, facts);
		float at = x + PREVIEW_PAD;
		float right = x + width - PREVIEW_PAD;
		float top = y + height / 2f - 4f;
		for (OwnDropText.Part part : parts) {
			int color = colorOf(part, drop);
			String shown = ui.fitScaled(part.text(), right - at, PanelKit.TITLE);
			ui.textAtScaledBold(shown, at + 0.5f, top + 0.5f, PanelKit.TITLE, PREVIEW_SHADOW);
			ui.textAtScaledBold(shown, at, top, PanelKit.TITLE, 0xFF000000 | (color < 0 ? RareMobTitles.LINE_RGB : color));
			at += ui.boldWidthScaled(shown, PanelKit.TITLE);
			if (at >= right - 1) {
				return;
			}
		}
	}

	/** @return a piece's color as 0xRRGGBB: "RARE DROP" and the item in its own, the mob in its, the streak in gold; -1 for the plain text's */
	private static int colorOf(OwnDropText.Part part, DianaDrop drop) {
		return switch (part.placeholder()) {
			case "item", RareDropLine.HEAD_PART -> RareMobTitles.dropRgb(drop);
			case "mob" -> drop.mob() == null ? -1 : DianaRarity.mob(drop.mob()) & 0xFFFFFF;
			case "b2b" -> BackToBack.GOLD_RGB;
			default -> -1;
		};
	}

	/**
	 * @param sinceLast the chances at it since the last one, or -1 for the first one ever
	 * @return the drop's line in its pieces ({@link RareDropLine}): "RARE DROP | Chimera (312 % MF) | 3 since last", the player's own text in the
	 *         name's place
	 */
	private List<OwnDropText.Part> parts(DianaDrop drop, OwnDropText.Facts facts, long sinceLast, long inRow) {
		String own = ownText(drop);
		List<OwnDropText.Part> name = own.isBlank() ? null : OwnDropText.fill(own, facts);
		return RareDropLine.parts(facts.item(), name, facts.lootShare(), facts.magicFind(), sinceLast, inRow);
	}

	/** @return the title's second line in its pieces, as the preview shows it: the player's own text, or the item and Lumio's line after it */
	private List<OwnDropText.Part> titleParts(DianaDrop drop, OwnDropText.Facts facts) {
		String own = ownText(drop);
		if (!own.isBlank()) {
			return OwnDropText.fill(own, facts);
		}
		List<TitleSecondLine.Part> line = TitleSecondLine.drop(drop, false, facts.since(), BackToBack.LEAST, facts.magicFind(), 0, TitleSecondLine.Shows.ALL);
		List<OwnDropText.Part> parts = new ArrayList<>();
		parts.add(new OwnDropText.Part(facts.item(), "item"));
		for (int i = 0; i < line.size(); i++) {
			parts.add(new OwnDropText.Part(i == 0 ? " " : TitleSecondLine.GAP, ""));
			parts.add(new OwnDropText.Part(line.get(i).text(), line.get(i).gold() ? "b2b" : ""));
		}
		return parts;
	}

	private String ownText(DianaDrop drop) {
		TextInput text = ownTexts.get(drop);
		return text == null ? "" : text.get();
	}

	private static Component colored(List<OwnDropText.Part> parts, DianaDrop drop) {
		MutableComponent line = Component.empty();
		for (OwnDropText.Part part : parts) {
			int color = colorOf(part, drop);
			line.append(Component.literal(part.text()).withColor(color < 0 ? RareMobTitles.LINE_RGB : color));
		}
		return line;
	}

	/**
	 * The player got a rare drop: its line in his chat and to the party, where he switched that on. The party gets one message per drop, only while
	 * he is in a party, only for the drops chosen, through the send queue.
	 *
	 * @param sinceLast the chances at it since the last one, or -1 for the first one ever
	 */
	void tell(DianaDrop drop, OwnDropText.Facts facts, long sinceLast, long inRow, CommandSender sender) {
		if (!isEnabled() || !ownChat.get() && !tellParty.get()) {
			return;
		}
		List<OwnDropText.Part> parts = parts(drop, facts, sinceLast, inRow);
		if (ownChat.get()) {
			dev.tim1337.lumio.skyblock.chat.AfterBlock.line(colored(parts, drop));
		}
		if (tells(drop, PartyList.INSTANCE.withOthers())) {
			String text = OwnDropText.party(RareDropLine.plain(parts));
			if (!text.isEmpty()) {
				sender.send("pc " + text);
			}
		}
	}

	/** @return whether a drop is told to the party: the switch on, the drop chosen, and the player in a party */
	boolean tells(DianaDrop drop, boolean inParty) {
		Toggle chosen = tellFor.get(drop);
		return isEnabled() && tellParty.get() && inParty && chosen != null && chosen.get();
	}

	/** @return whether the player's own rare mob gets its stats line in the chat */
	boolean statsMessage() {
		return isEnabled() && statsMessage.get();
	}

	/** @return whether a streak gets its local chat line */
	boolean backToBackChat() {
		return isEnabled() && backToBackChat.get();
	}

	/** @return whether a step of the player's own streak goes to the party as one message */
	boolean backToBackParty() {
		return isEnabled() && backToBackParty.get();
	}

	/** @return the stats line of a rare mob: "Minos Inquisitor after 107 mobs", "Sphinx after 1 mob" */
	static String statsLine(String mob, long mobsSince) {
		long mobs = Math.max(0L, mobsSince);
		return mob + " after " + mobs + (mobs == 1 ? " mob" : " mobs");
	}

	/** @return the player's own text for a drop as its title's second line, or null: none written, not shown in the title, or this feature off */
	Component titleText(DianaDrop drop, OwnDropText.Facts facts) {
		String own = isEnabled() && ownTitle.get() ? ownText(drop) : "";
		return own.isBlank() ? null : colored(OwnDropText.fill(own, facts), drop);
	}
}
