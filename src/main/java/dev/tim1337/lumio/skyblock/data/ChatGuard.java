package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.Guard;
import dev.tim1337.lumio.api.experimental.util.TextColors;

import net.minecraft.network.chat.Component;

import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Protects the chat trackers from what other players write. On Hypixel, player chat arrives as system messages like the server's own, so a player
 * typing "SLAYER QUEST STARTED!" would otherwise trigger the trackers, and a crafted message must never break the packet handling.
 */
public final class ChatGuard {
	/** A chat channel or a private message: only players write in these ("Party > ", "Guild > ", "Officer > ", "Co-op > ", "From ", "To "). */
	private static final Pattern CHANNEL = Pattern.compile("^(?:(?:Party|Guild|Officer|Co-op) >|(?:From|To) (?:\\[[^\\]]{1,20}\\] )?[A-Za-z0-9_]{1,16}:)");
	/**
	 * A player's line in public chat: a SkyBlock level (with an optional emblem) or a rank in brackets, the name, an optional guild rank, then a
	 * colon. NPC and boss lines have the same shape ("[NPC] Phillip: ...") and are not player chat.
	 */
	private static final Pattern PUBLIC = Pattern.compile(
		"^(?:\\[\\d{1,3}\\] (?:[^\\w\\s\\[]{1,2} )?(?:\\[[^\\]]{1,20}\\] ?)*|(?:\\[(?!NPC\\]|BOSS\\])[^\\]]{1,20}\\] ?)+)[A-Za-z0-9_]{1,16}(?: \\[[^\\]]{1,10}\\])?: ");

	/**
	 * A player's line in public chat with nothing in front of the name ("Steve123: hi"), as it shows without a rank and without the SkyBlock level
	 * (outside SkyBlock, or with the levels in chat turned off). The game's own lines can start the same way ("Ability: ..."), so the name only
	 * counts when it is a player the game knows in this lobby.
	 */
	private static final Pattern PLAIN = Pattern.compile("^([A-Za-z0-9_]{1,16}): ");
	private static volatile Predicate<String> knownPlayer = name -> false;

	private ChatGuard() {
	}

	/** @return whether a chat message was written by a player rather than by the server */
	public static boolean fromPlayer(Component message) {
		return fromPlayer(message.getString());
	}

	/** @return whether a chat line without colors was written by a player rather than by the server */
	public static boolean fromPlayer(String plain) {
		String text = TextColors.noColors(plain).stripLeading();
		if (CHANNEL.matcher(text).find() || PUBLIC.matcher(text).find()) {
			return true;
		}
		Matcher plainName = PLAIN.matcher(text);
		return plainName.find() && knownPlayer.test(plainName.group(1));
	}

	/** @param known whether a name is a player in the lobby (the game's player list); set once while the add-on starts */
	public static void knowPlayersBy(Predicate<String> known) {
		knownPlayer = known;
	}

	/** @return whether a chat message is a party member's message */
	public static boolean fromParty(String text) {
		return TextColors.noColors(text).stripLeading().startsWith("Party > ");
	}

	/**
	 * @return whether a chat message is a player's line that someone in the same lobby wrote: party chat or public chat, never guild, co-op or
	 *         private messages, which may come from anywhere
	 */
	public static boolean fromLobby(String text) {
		String plain = TextColors.noColors(text).stripLeading();
		return plain.startsWith("Party > ") || PUBLIC.matcher(plain).find();
	}

	/** Runs a chat reader: an error in it is logged once and skipped, so it can never interrupt the game's handling of the message. */
	public static void read(String reader, Runnable action) {
		Guard.run(reader, action);
	}
}
