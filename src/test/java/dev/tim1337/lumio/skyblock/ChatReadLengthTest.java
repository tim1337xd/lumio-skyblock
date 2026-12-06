package dev.tim1337.lumio.skyblock;

import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A line far longer than any of the game's own is left to the chat: the readers' patterns never run on it. */
class ChatReadLengthTest {
	@Test
	void onlyLinesOfAReadableLengthReachTheReaders() {
		assertTrue(SkyBlockChatListener.readable(Component.literal("a".repeat(600))), "longer than the longest message in the logs");
		assertTrue(SkyBlockChatListener.readable(Component.literal("a".repeat(SkyBlockChatListener.MOST_READ))));
		assertFalse(SkyBlockChatListener.readable(Component.literal("a".repeat(SkyBlockChatListener.MOST_READ + 1))));
		assertFalse(SkyBlockChatListener.readable(Component.literal("a".repeat(800)).append(Component.literal("b".repeat(800)))));
	}
}
