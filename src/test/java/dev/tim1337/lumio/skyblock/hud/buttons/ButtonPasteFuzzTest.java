package dev.tim1337.lumio.skyblock.hud.buttons;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.FuzzText;

import org.junit.jupiter.api.Test;

/** Buttons pasted from anyone: no text makes the reader throw, and every button read has a command that can be sent as typed (one line, no "§"). */
class ButtonPasteFuzzTest {
	@Test
	void anyTextIsReadOrRefusedWithoutAnError() {
		for (String text : FuzzText.cases(31L, 3000, 60)) {
			check(ButtonClipboard.read(text));
			check(ButtonClipboard.read(ButtonClipboard.HEADER + "\n" + text));
			check(ButtonClipboard.read(ButtonClipboard.HEADER + "\n[{\"command\":" + text + "}]"));
		}
	}

	private static void check(ButtonClipboard.Read read) {
		assertTrue(read.ok() != read.buttons().isEmpty() || !read.ok());
		for (ButtonLayout.Placed placed : read.buttons()) {
			String command = InventoryButton.clean(placed.button().command());
			if (command != null) {
				assertFalse(command.chars().anyMatch(c -> c < ' ' || c == '§' || c == 0x7F), command);
			}
		}
	}
}
