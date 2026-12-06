package dev.tim1337.lumio.skyblock.data;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

import java.util.Optional;

/**
 * Whether a name (a name tag, an entity's custom name) holds a character, asked of its parts: the answer of its whole text, which is its parts one
 * after the other (a single character never spans two), without putting that text together. For checks that run on many names per tick, such as
 * the star of a dungeon mob's tag, where building every tag's text only to look for one character was most of the work. Made once per character;
 * a check makes nothing.
 */
public final class NameChars implements FormattedText.ContentConsumer<Boolean> {
	/** The star of a starred dungeon mob's tag. */
	public static final NameChars STAR = new NameChars('✯');
	/** The heart of a mob's health in its tag. */
	public static final NameChars HEART = new NameChars('❤');
	/** The bracket that opens a level, "[Lv400]". */
	public static final NameChars BRACKET = new NameChars('[');

	private static final Optional<Boolean> FOUND = Optional.of(Boolean.TRUE);

	private final char sign;

	private NameChars(char sign) {
		this.sign = sign;
	}

	/** @return whether the name's text holds the character: as {@code name.getString().indexOf(sign) >= 0} */
	public boolean in(Component name) {
		return name.visit(this).isPresent();
	}

	@Override
	public Optional<Boolean> accept(String part) {
		return part.indexOf(sign) >= 0 ? FOUND : Optional.empty();
	}
}
