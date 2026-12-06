package dev.tim1337.lumio.skyblock.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No line a player can type reaches the readers of the server's lines: whatever a player writes, in whichever chat, comes after the channel and
 * the name the server puts in front, so {@link ChatGuard} sees it as a player's line. The server's own lines still reach them.
 */
class ChatTrustTest {
	/** Lines of the kind the server-only readers react to (a start, a drop, a summary): what a player could copy into chat. */
	private static final List<String> SERVER_LIKE = List.of("QUEST STARTED!", "RARE DROP! Some Item (+100% Magic Find)", "You summoned your Some Pet!",
		"Team Score: 300 (S+)", "Question", "A) one", "You have joined Someone's party!", "Some Name joined the party.", "[NPC] Someone: hello",
		"Party > Someone: !warp", "From Someone: hi", "+5 Something", "");

	/** Every way a player's line arrives on the server: the channels, ranks, levels and emblems, in front of what the player wrote. */
	private static final List<String> PLAYER_FRONTS = List.of("Party > Steve123: ", "Party > [MVP+] Steve123: ", "Party > [MVP+] Steve123 ♲: ",
		"Guild > Steve123: ", "Guild > [VIP] Steve123 [Member]: ", "Officer > [MVP] Steve123: ", "Co-op > Steve123: ", "Co-op > [VIP+] Steve123: ",
		"From Steve123: ", "From [MVP+] Steve123: ", "To [YOUTUBE] Steve123: ", "[301] Steve123: ", "[301] ✿ Steve123: ", "[301] ♲ [MVP+] Steve123: ",
		"[301] [VIP] Steve123 [GUILD]: ", "[MVP++] Steve123: ", "[1✫] Steve123: ", "[VIP] Steve123: ", "Steve123: ", "  Steve123: ");

	@AfterEach
	void forgetPlayers() {
		ChatGuard.knowPlayersBy(name -> false);
	}

	@Test
	void everyPlayersLineIsKnownAsOne() {
		ChatGuard.knowPlayersBy(Set.of("Steve123")::contains);
		for (String front : PLAYER_FRONTS) {
			for (String said : SERVER_LIKE) {
				assertTrue(ChatGuard.fromPlayer(front + said), "taken for the server's: \"" + front + said + "\"");
				assertTrue(ChatGuard.fromPlayer("§7" + front + "§f" + said), "with colors: \"" + front + said + "\"");
			}
		}
	}

	@Test
	void theServersOwnLinesStillReachTheReaders() {
		ChatGuard.knowPlayersBy(Set.of("Steve123")::contains);
		for (String line : List.of("QUEST STARTED!", "RARE DROP! Some Item (+100% Magic Find)", "Team Score: 300 (S+)", "Question", "A) one",
			"[NPC] Someone: hello", "[BOSS] Someone: hello", "Ability: Something", "Profile ID: x", "Steve12: not a player in this lobby")) {
			assertFalse(ChatGuard.fromPlayer(line), line);
		}
	}

	@Test
	void aLineWithNothingBeforeTheNameIsAPlayersOnlyForAPlayerOfTheLobby() {
		assertFalse(ChatGuard.fromPlayer("Steve123: hi"), "no player list: as before");
		ChatGuard.knowPlayersBy(Set.of("Steve123")::contains);
		assertTrue(ChatGuard.fromPlayer("Steve123: hi"));
		assertFalse(ChatGuard.fromPlayer("Someone: hi"));
	}

	/**
	 * The chat listener gives a player's line only to the readers that are meant to read players (each checks the channel itself); everything
	 * after the player's lines return is for the server's lines. A new reader of players' lines must be added here on purpose.
	 */
	@Test
	void onlyTheNamedReadersSeePlayersLines() throws IOException {
		String source = Files.readString(Path.of("src/main/java/dev/tim1337/lumio/skyblock/SkyBlockChatListener.java"));
		int start = source.indexOf("public void onServerMessage(");
		// the readers before the line that ends a player's line's way: the first return after the trust is decided
		int split = source.indexOf("return;", source.indexOf("boolean fromServer", start));
		Matcher reader = Pattern.compile("ChatGuard\\.read\\(\"([^\"]+)\"").matcher(source.substring(start, split));
		List<String> readers = new ArrayList<>();
		while (reader.find()) {
			readers.add(reader.group(1));
		}
		assertEquals(List.of("corpse waypoints", "dungeon party", "party commands", "party list members", "diana party waypoints",
			"fishing alerts from chat", "auto requeue", "crystal hollows map chat", "recent chat names"), readers);
		assertTrue(source.substring(start, split).contains("boolean fromServer = !ChatGuard.fromPlayer(message);"));
	}
}
