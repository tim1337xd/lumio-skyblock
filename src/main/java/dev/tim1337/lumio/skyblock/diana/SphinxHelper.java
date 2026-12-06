package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.api.experimental.util.ChatClicks;
import dev.tim1337.lumio.api.experimental.util.ChatMarks;
import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ScreenInput;
import dev.tim1337.lumio.api.experimental.util.TextColors;

import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * The Sphinx's riddles, a section of Diana › Rare mobs (2026-11-28 a feature of its own, until 2026-12-03): after the Sphinx is dug out it asks a riddle in
 * chat with three options. Its switch marks the right option with the theme's accent and dims the others; Hypixel's lines stay exactly as sent, nothing is
 * added to them. An unknown question marks nothing and gets one short note of Lumio's own. The questions are SkyHanni-REPO's ({@link SphinxRiddles}).
 * <p>
 * "Answer with a click" (offered, off by default, decided by the user 2026-12-01; a named exception of the one-click-one-action kind, see the
 * add-on's rules): while a riddle is open and the chat is open, one left click of the player's anywhere on the screen that did nothing else
 * (Lumio's {@link ChatClicks#addAnywhere}: no link, line's button, tab, scroll bar, suggestion, the input or a panel) sends exactly the click of the
 * right option, as the player's own click on it would (the game's path for a "run command" click: the command without its slash, as an unattended
 * command); never without the player's click, never with the chat closed, never twice for one riddle, and nothing when the question is unknown. No
 * wait after the riddle's coming or the chat's opening, as in SBO (the user, 2026-12-03). Recorded 2026-12-01: each option's click runs "/sphinxanswer 0", "1" or "2" for A, B and C.
 */
final class SphinxHelper {
	private static final String DATA = "/assets/lumio-skyblock/skyblock/diana/sphinx.json";

	private final BooleanSupplier on;
	private final BooleanSupplier answerClick;
	private final SphinxRiddles riddles = load();

	/**
	 * @param on          whether the right answer is marked: the section's switch, with Rare mobs on
	 * @param answerClick its "Answer with a click"
	 */
	SphinxHelper(BooleanSupplier on, BooleanSupplier answerClick) {
		this.on = on;
		this.answerClick = answerClick;
	}

	/** Registers the marks of the riddle's lines with the chat, and the click answer while the chat is open; once, while the add-on starts. */
	void register() {
		ChatMarks.add((message, plain) -> switch (riddles.markOf(TextColors.noColors(plain))) {
			case RIGHT_OPTION -> ChatMarks.Mark.ACCENT;
			case OTHER_OPTION -> ChatMarks.Mark.DIM;
			case NONE -> ChatMarks.Mark.NONE;
		});
		ChatClicks.addAnywhere((x, y, button) -> answered(button));
	}

	/** @return whether the click answer is on: switched on, and the riddles' own switch */
	private boolean clickOn() {
		return on.getAsBoolean() && answerClick.getAsBoolean();
	}

	/**
	 * A click of the player's while the chat is open that did nothing else: with the click answer on, a left click while a known riddle is open
	 * sends the right option's click, once per riddle.
	 *
	 * @return whether the click was taken for the answer
	 */
	private boolean answered(int button) {
		Minecraft client = Minecraft.getInstance();
		Screen shown = client.gui.screen();
		long now = System.currentTimeMillis();
		boolean chatOpen = shown instanceof ChatScreen && client.player != null;
		String command = clickAnswer(riddles, clickOn(), chatOpen, button == ScreenInput.LEFT, now);
		if (command == null) {
			return false;
		}
		// as the game runs a "run command" click of the chat: without its slash, as an unattended command
		client.player.connection.sendUnattendedCommand(Commands.trimOptionalPrefix(command), shown);
		return true;
	}

	/**
	 * @param on          whether the click answer is switched on
	 * @param chatOpen    whether the chat is the open screen
	 * @param left        whether it was a left click
	 * @return the command of the right option's click to send for a click, or null: only with the answer on, the chat open and a left
	 *     click, and then once per riddle (the riddle's click is used up only by a click that sends)
	 */
	static String clickAnswer(SphinxRiddles riddles, boolean on, boolean chatOpen, boolean left, long now) {
		return on && chatOpen && left ? riddles.takeClick(now) : null;
	}

	/** A server line during the ritual: the riddle is read on, with what its click runs; an unknown question gets a short note. */
	void onServerMessage(Component message, long now) {
		if (!on.getAsBoolean()) {
			return;
		}
		SphinxRiddles.Seen seen = riddles.line(TextColors.noColors(message.getString()), now, runCommandOf(message));
		if (seen == SphinxRiddles.Seen.UNKNOWN) {
			LumioChat.info(Component.literal("Sphinx: this question is not known yet, so no answer is marked."));
		}
	}

	/** @return the command the first "run command" click of a message runs ("/sphinxanswer 2"), or null */
	static String runCommandOf(Component message) {
		return message.visit((Style style, String part) -> style.getClickEvent() instanceof ClickEvent.RunCommand run
			? Optional.of(run.command()) : Optional.<String>empty(), Style.EMPTY).orElse(null);
	}

	/** Leaving the ritual or the Hub: no riddle stays open. */
	void leave() {
		riddles.end();
	}

	private static SphinxRiddles load() {
		try (InputStream in = SphinxHelper.class.getResourceAsStream(DATA)) {
			if (in != null) {
				return SphinxRiddles.read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			}
		} catch (Exception e) {
			Logs.warn("The Sphinx's riddles could not be read", e);
		}
		return new SphinxRiddles();
	}
}
