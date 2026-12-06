package dev.tim1337.lumio.skyblock.chat;

import dev.tim1337.lumio.skyblock.data.CommandSender;
import dev.tim1337.lumio.skyblock.data.PartyList;
import dev.tim1337.lumio.skyblock.dungeon.AnnouncementQueue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nothing that comes from outside reaches a sent message unchecked: whatever another player writes after a party command, the one command it leads to
 * is one of a few fixed shapes, carries at most a player name of theirs, and is one line the player could have typed. And whatever reaches the
 * send queue, it never lets out a second line, a longer one or one with characters the game does not let a player type.
 */
class SendingFromOutsideTest {
	/** What a request may lead to: the leader's commands (with at most a player name) and the short replies made of the player's own numbers. */
	private static final List<Pattern> SHAPES = List.of(
		Pattern.compile("^p (?:warp|kickoffline|settings allinvite)$"),
		Pattern.compile("^p (?:transfer|kick|promote|demote|invite) \\w{1,16}$"),
		Pattern.compile("^joininstance (?:MASTER_)?CATACOMBS_FLOOR_(?:ONE|TWO|THREE|FOUR|FIVE|SIX|SEVEN)$"),
		Pattern.compile("^(?:pc|gc|msg \\w{1,16}) (?:Coords|Ping|TPS|FPS|Time|Commands|Dice|Coin): [\\w ,.:+\\-]{1,200}$"));
	private static final String[] FRONTS = {"Party > Bob: ", "Party > [MVP+] Bob: ", "Party > Ash: ", "Guild > Bob [Member]: ", "From [VIP] Bob: ",
		"From Ash: ", "Party > Bob ♲: "};
	/** Pieces of what a player could write after a command: names, slashes, color signs, line breaks, long runs, other scripts. */
	private static final String[] PIECES = {"Bob", "Zq", " ", "/", "//", "§c", "\n", "\r", "\u0000", "\u007f", "x".repeat(300), "ß", "日本", "-", "..",
		"@a", "\t", "Ash", "a_b", "1234567890123456789"};

	private static PartyCommands.Context leading() {
		return new PartyCommands.Context() {
			public String self() {
				return "Ash";
			}

			public PartyList.Lead lead() {
				return PartyList.Lead.SELF;
			}

			public String lastLeft() {
				return "Nox";
			}

			public String coords() {
				return "-12, 70, 340";
			}

			public int ping() {
				return 42;
			}

			public String tps() {
				return "19.8";
			}

			public int fps() {
				return 240;
			}

			public String time() {
				return "21:04";
			}

			public int roll(int most) {
				return 1;
			}
		};
	}

	@Test
	void whatAPlayerWritesNeverBecomesMoreThanAFixedCommand() {
		Random random = new Random(20261205L);
		List<String> names = new ArrayList<>();
		for (PartyCommands.Command command : PartyCommands.Command.values()) {
			names.addAll(command.names());
		}
		int answered = 0;
		for (int i = 0; i < 20_000; i++) {
			StringBuilder argument = new StringBuilder();
			for (int p = random.nextInt(5); p > 0; p--) {
				argument.append(PIECES[random.nextInt(PIECES.length)]);
			}
			String line = FRONTS[random.nextInt(FRONTS.length)] + "!" + names.get(random.nextInt(names.size())) + " " + argument;
			PartyCommands.Request request = PartyCommands.read(line, "!");
			if (request == null) {
				continue;
			}
			String command = PartyCommands.answer(request, leading(), each -> true);
			if (command == null) {
				continue;
			}
			answered++;
			String sent = command;
			assertTrue(SHAPES.stream().anyMatch(shape -> shape.matcher(sent).matches()), "not a fixed shape: " + sent);
			assertTrue(AnnouncementQueue.sendable(sent), "not one typed line: " + sent);
			if (!request.command().leaderOnly()) {
				assertFalse(sent.contains("Zq"), "the asker's words came back: " + sent);
			}
		}
		assertTrue(answered > 1_000, "the requests were read: " + answered);
	}

	@Test
	void theSendQueueLetsOutOnlyOneTypedLine() {
		for (String text : new String[]{null, "", "  ", "pc a\nb", "pc a\rb", "pc §cred", "pc \u0000", "pc \u007f", "/pc hi", "pc " + "x".repeat(253)}) {
			AnnouncementQueue queue = new AnnouncementQueue(() -> 0L, most -> 0L);
			assertFalse(queue.add("e", text), String.valueOf(text));
			assertEquals(0, queue.waiting());
		}
		AnnouncementQueue queue = new AnnouncementQueue(() -> 0L, most -> 0L);
		assertTrue(queue.add("e", "pc " + "x".repeat(252)), "the longest the chat input takes");
		assertTrue(queue.add("f", "pc ✦ ß 日本"), "any character a player can type");
	}

	@Test
	void aCommandAskedForWithAClickIsOneTypedLine() {
		CommandSender sender = new CommandSender(new AnnouncementQueue(() -> 0L, most -> 0L));
		assertFalse(sender.send("bz Some§cItem"));
		assertFalse(sender.send("bz a\rb"));
		assertFalse(sender.send("//bz x"));
		assertTrue(sender.send("/bz Enchanted Diamond"));
		List<String> sent = new ArrayList<>();
		sender.poll(sent::add);
		assertEquals(List.of("bz Enchanted Diamond"), sent);
	}
}
