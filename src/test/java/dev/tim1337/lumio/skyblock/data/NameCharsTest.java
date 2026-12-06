package dev.tim1337.lumio.skyblock.data;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The highlights look for the star (and, for hiding plain tags, the heart) and the fishing alerts for the bracket of a level in a tag's parts instead
 * of in its whole text: the answer must be the whole text's, for tags in one piece, in colored pieces as the server sends them, with the sign in any
 * piece, split, or missing.
 */
class NameCharsTest {
	private static List<Component> tags() {
		MutableComponent pieces = Component.literal("✯ ").withStyle(ChatFormatting.GOLD);
		pieces.append(Component.literal("Zombie Commander ").withStyle(ChatFormatting.RED));
		pieces.append(Component.literal("12k").withStyle(ChatFormatting.YELLOW));
		pieces.append(Component.literal("❤").withStyle(ChatFormatting.RED));
		MutableComponent nested = Component.literal("");
		nested.append(Component.literal("Crypt Lurker ").append(Component.literal("18k").append(Component.literal("❤"))));
		MutableComponent starLast = Component.literal("Skeleton Master 30k❤ ");
		starLast.append(Component.literal("").append(Component.literal("✯")));
		MutableComponent level = Component.literal("");
		level.append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)).append(Component.literal("Lv400").withStyle(ChatFormatting.GRAY))
			.append(Component.literal("] Thunder 35M/35M").withStyle(ChatFormatting.DARK_GRAY));
		return List.of(Component.literal("✯ Zombie Commander 12k❤"), Component.literal("Zombie Commander 12k❤"), Component.literal("§6✯ §cLost Adventurer"),
			Component.literal(""), Component.literal("Bat"), pieces, nested, starLast, Component.literal("Ooze 5❤").append(Component.literal(" ✯")),
			Component.literal("✯✯✯"), Component.literal("❤"), level, Component.literal("§8[§7Lv250§8] §cLord Jawbus"), Component.literal("Sea Walker"));
	}

	@Test
	void aSignInAnyPartIsASignInTheWholeText() {
		for (Component tag : tags()) {
			String text = tag.getString();
			assertEquals(text.contains("✯"), NameChars.STAR.in(tag), text);
			assertEquals(text.contains("❤"), NameChars.HEART.in(tag), text);
			assertEquals(text.contains("["), NameChars.BRACKET.in(tag), text);
		}
	}
}
