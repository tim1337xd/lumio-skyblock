package dev.tim1337.lumio.skyblock;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The readers of the chat, the scoreboard and the tab list get text the server and other players choose: fed with random lines (pieces of real
 * lines, color signs, control characters, other scripts, long runs, empty ones), none of them throws, and none takes long.
 */
class OutsideTextFuzzTest {
	private static final long SEED = 20261205L;
	private static final int ROUNDS = 3_000;
	private static final long BUDGET_NANOS = 50_000_000L;
	/** Pieces the lines are made of: the shapes the readers look for, and what breaks careless ones. */
	private static final String[] PIECES = {"Party > ", "Guild > ", "From ", "[MVP+] ", "[301] ", "✿ ", "Steve123", ": ", "!", "warp", "RARE DROP! ",
		"(+100% ✯ Magic Find)", "x", "1", "-", ",", ".", "1,234", "§", "§c", "§k", "\n", "\r", "\u0000", "\t", " ", "(", ")", "[", "]", "|", "/",
		"⏣ ", "Area: ", "Hub", "Purse: ", "Server: ", "m12AB", "Lvl ", "✦", "x: 87, y: 118, z: -132", "日本", "😀", "\uD800", "a".repeat(200),
		"9".repeat(40), " ".repeat(100), "NaN", "Infinity", "-2147483648", "99999999999999999999"};

	/** One reader: a method of the add-on that takes one text, a list of texts or a list of lines as components. */
	private record Reader(String className, String method, Class<?> parameter) {
	}

	private static final List<Reader> READERS = List.of(
		new Reader("dev.tim1337.lumio.skyblock.data.ChatGuard", "fromPlayer", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.ChatGuard", "fromParty", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.ChatGuard", "fromLobby", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.DropMessage", "parse", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.DropMessage", "lootShare", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.DropMessage", "shards", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.PlayedProfile", "namedBy", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SackMessage", "is", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SkyBlockTime", "parse", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.RecentChatNames", "senderOf", String.class),
		new Reader("dev.tim1337.lumio.skyblock.mining.hollows.HollowsChat", "read", String.class),
		new Reader("dev.tim1337.lumio.skyblock.diana.DianaChat", "read", String.class),
		new Reader("dev.tim1337.lumio.skyblock.diana.DianaChat", "chainStep", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SkyBlockArea", "plainLine", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SkyBlockArea", "isLocationLine", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SkyBlockArea", "isLocationRaw", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SkyBlockArea", "locationName", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.TabStats", "plain", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.LobbyId", "of", List.class),
		new Reader("dev.tim1337.lumio.skyblock.data.TabInfoCards", "read", List.class));

	/** Patterns whose numbers are parsed as whole numbers: a run of digits from outside longer than a number holds must not reach the parse. */
	private static final List<String> PARSED_NUMBERS = List.of("data.SkyBlockTime.PART", "dungeon.CroesusRuns.RUN_LIST", "profit.GummyReminder.TAB_LINE",
		"farming.VisitorHudFeature.TITLE", "farming.FarmingHudFeature.ALIVE", "farming.FarmingHudFeature.FORTUNE", "mining.MiningAbilityHudFeature.ON_COOLDOWN",
		"farming.PestHudFeature.ALIVE", "farming.PestHudFeature.MANY_PESTS", "farming.PestHudFeature.OFFLINE_PESTS", "data.PetItems.HOVER_NAME",
		"hud.DeployableHudFeature.TIMED");

	@Test
	void aParsedNumberHasAnEnd() throws Exception {
		List<String> open = new ArrayList<>();
		for (String name : PARSED_NUMBERS) {
			int dot = name.lastIndexOf('.');
			java.lang.reflect.Field field = Class.forName("dev.tim1337.lumio.skyblock." + name.substring(0, dot), false, getClass().getClassLoader())
				.getDeclaredField(name.substring(dot + 1));
			field.setAccessible(true);
			String pattern = ((java.util.regex.Pattern) field.get(null)).pattern();
			if (pattern.contains("(\\d+)")) {
				open.add(name);
			}
		}
		assertTrue(open.isEmpty(), "a digit run without an end: " + open);
	}

	/** Readers of names and lines that cut a text longer than the game's own: on a far longer one they take no longer than on a short one. */
	private static final List<Reader> CUTTING = List.of(
		new Reader("dev.tim1337.lumio.skyblock.diana.RareMobHealth", "share", String.class),
		new Reader("dev.tim1337.lumio.skyblock.diana.RareMobHealth", "most", String.class),
		new Reader("dev.tim1337.lumio.skyblock.slayer.BossNameText", "health", String.class),
		new Reader("dev.tim1337.lumio.skyblock.diana.LootShareRule", "deadTag", String.class),
		new Reader("dev.tim1337.lumio.skyblock.hud.MarketSearch", "bookBazaarId", String.class),
		new Reader("dev.tim1337.lumio.skyblock.slayer.BossDrops", "nameKey", String.class),
		new Reader("dev.tim1337.lumio.skyblock.slayer.BossDrops", "withoutLevel", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.RepoRecipes", "shownName", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.SkyBlockPrices", "clean", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.PetTracker", "cleanName", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.HotmTree", "clean", String.class),
		new Reader("dev.tim1337.lumio.skyblock.data.StorageTracker", "keyOf", String.class));
	private static final String[] LONG_UNITS = {" ", "\t ", "1", "1,", ",.", "1.", "_1", "[", "(\t", "|,"};

	@Test
	void aFarLongerTextIsCutByItsReader() throws Exception {
		List<String> slow = new ArrayList<>();
		for (Reader reader : CUTTING) {
			Method method = Class.forName(reader.className()).getDeclaredMethod(reader.method(), reader.parameter());
			method.setAccessible(true);
			for (String unit : LONG_UNITS) {
				String text = "x " + unit.repeat(30_000 / unit.length()) + "\u0000";
				method.invoke(null, text);
				long start = System.nanoTime();
				method.invoke(null, text);
				long took = System.nanoTime() - start;
				if (took > BUDGET_NANOS) {
					slow.add(reader.method() + " of " + reader.className() + " took " + took / 1_000_000 + " ms on \"" + unit + "...\"");
				}
			}
		}
		assertTrue(slow.isEmpty(), String.join("\n", slow));
	}

	/** Some readers' classes start with the game's registries: the game starts first, as in the game. */
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static String line(Random random) {
		StringBuilder line = new StringBuilder();
		for (int pieces = random.nextInt(12); pieces > 0; pieces--) {
			line.append(PIECES[random.nextInt(PIECES.length)]);
		}
		return line.toString();
	}

	@Test
	void noReaderThrowsOrTakesLongOnAnyLine() throws Exception {
		Random random = new Random(SEED);
		List<String> problems = new ArrayList<>();
		for (Reader reader : READERS) {
			Method method = Class.forName(reader.className()).getDeclaredMethod(reader.method(), reader.parameter());
			method.setAccessible(true);
			boolean components = reader.className().endsWith("TabInfoCards");
			for (int round = 0; round < ROUNDS && problems.size() < 10; round++) {
				Object argument;
				if (reader.parameter() == String.class) {
					argument = line(random);
				} else {
					List<Object> lines = new ArrayList<>();
					for (int i = random.nextInt(25); i > 0; i--) {
						lines.add(components ? Component.literal(line(random)) : line(random));
					}
					argument = lines;
				}
				long start = System.nanoTime();
				try {
					method.invoke(null, argument);
				} catch (InvocationTargetException e) {
					problems.add(reader.method() + " of " + reader.className() + " threw " + e.getCause());
				}
				long took = System.nanoTime() - start;
				if (took > BUDGET_NANOS && round > 0) {
					problems.add(reader.method() + " of " + reader.className() + " took " + took / 1_000_000 + " ms");
				}
			}
		}
		assertTrue(problems.isEmpty(), String.join("\n", problems));
	}
}
