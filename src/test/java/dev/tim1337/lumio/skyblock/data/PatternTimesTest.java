package dev.tim1337.lumio.skyblock.data;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every precompiled pattern of the add-on runs on text from outside (chat, the scoreboard, the tab list, item names, lore): none may take long on
 * the longest line another player can write, whatever it holds. Each one is run on lines of repeated pieces of the characters such text is made of;
 * a run over the budget is a pattern a player could use to hold the game. The server's lines can be longer: the chat readers take lines up to
 * {@code SkyBlockChatListener.MOST_READ}, and the patterns named in {@link #LINEAR} are checked on far longer ones.
 */
class PatternTimesTest {
	/** The longest chat line a player can send (the game's chat input). */
	private static final int LINE_LENGTH = 256;
	private static final long BUDGET_NANOS = 10_000_000L;
	private static final long LONG_BUDGET_NANOS = 150_000_000L;
	private static final String ROOT = "dev/tim1337/lumio/skyblock";
	private static final String PIECES = "a1 .,:;-_/()[]|!?%+x§✦\t";

	@Test
	void noPatternTakesLongOnAPlayersLine() throws Exception {
		List<String> slow = PatternTimes.onFixedStack(() -> PatternTimes.slowOnes(getClass().getClassLoader(), ROOT, PIECES, LINE_LENGTH, BUDGET_NANOS));
		assertTrue(slow.isEmpty(), "slow on a long line: " + slow);
	}

	/** The check itself: a pattern that recurses once per repeated group overflows the fixed stack on a long line, on every system, and is reported. */
	@Test
	void aPatternThatRecursesPerPieceIsReported() throws Exception {
		Pattern deep = Pattern.compile("^[a-z]+(?:\\.[a-z]+)+$");
		long took = PatternTimes.onFixedStack(() -> PatternTimes.time(deep, "a.".repeat(2_000) + "!", LONG_BUDGET_NANOS));
		assertEquals(PatternTimes.OVERFLOW, took, "a pattern that recurses per piece overflows the stack it is timed on");
	}

	/**
	 * The patterns that read the server's text where it can be long (a chat line, a scoreboard line, an item's name) take time in step with its
	 * length, also on a line far longer than a player could write.
	 */
	@Test
	void theServersLongLinesAreReadInStepWithTheirLength() throws Exception {
		List<PatternTimes.Named> all = PatternTimes.patterns(getClass().getClassLoader(), ROOT);
		assertTrue(all.size() > 20, "the patterns were found: " + all.size());
		assertTrue(all.stream().map(PatternTimes.Named::name).toList().containsAll(LINEAR), "the named patterns were found");
		List<String> slow = PatternTimes.onFixedStack(() -> {
			List<String> found = new ArrayList<>();
			for (PatternTimes.Named named : all) {
				if (!LINEAR.contains(named.name())) {
					continue;
				}
				for (String line : PatternTimes.lines(PIECES, LONG_LINE_LENGTH)) {
					if (PatternTimes.time(named.pattern(), line, LONG_BUDGET_NANOS) >= LONG_BUDGET_NANOS) {
						found.add(named.name() + " on \"" + line.substring(0, 6) + "...\"");
						break;
					}
				}
			}
			return found;
		});
		assertTrue(slow.isEmpty(), "slow on a long line: " + slow);
	}

	/**
	 * Patterns that take time by the square of a line's length, which their readers cut to {@link OutsideText} (a name, a line, a chat message): on
	 * the longest text each reader takes they stay quick.
	 */
	@Test
	void theCutTextsAreReadQuickly() throws Exception {
		List<PatternTimes.Named> all = PatternTimes.patterns(getClass().getClassLoader(), ROOT);
		assertTrue(all.stream().map(PatternTimes.Named::name).toList().containsAll(CUT.keySet()), "the named patterns were found");
		List<String> slow = PatternTimes.onFixedStack(() -> {
			List<String> found = new ArrayList<>();
			for (PatternTimes.Named named : all) {
				Integer most = CUT.get(named.name());
				if (most == null) {
					continue;
				}
				for (String line : PatternTimes.lines(PIECES, most)) {
					long took = PatternTimes.time(named.pattern(), line, CUT_BUDGET_NANOS);
					if (took >= CUT_BUDGET_NANOS / 2) {
						took = Math.min(took, PatternTimes.time(named.pattern(), line, CUT_BUDGET_NANOS));
					}
					if (took >= CUT_BUDGET_NANOS) {
						found.add(named.name() + " at " + most + " on \"" + line.substring(0, 6) + "...\"");
						break;
					}
				}
			}
			return found;
		});
		assertTrue(slow.isEmpty(), "slow on the longest text its reader takes: " + slow);
	}

	private static final long CUT_BUDGET_NANOS = 20_000_000L;
	private static final java.util.Map<String, Integer> CUT = java.util.Map.ofEntries(
		java.util.Map.entry("WikiLink.MOB_TIER", OutsideText.MOST_NAME), java.util.Map.entry("SkyBlockStats.OVERFLOW", OutsideText.MOST_LINE),
		java.util.Map.entry("SkyBlockStats.LONE_NUMBER", OutsideText.MOST_LINE), java.util.Map.entry("SkyBlockStats.FUEL", OutsideText.MOST_LINE),
		java.util.Map.entry("SkyBlockStats.PAIR", OutsideText.MOST_LINE), java.util.Map.entry("RareMobHealth.PAIR", OutsideText.MOST_NAME),
		java.util.Map.entry("DropPriceIds.LEVEL_AT_END", OutsideText.MOST_NAME), java.util.Map.entry("BossReader.TITLE_JUNK", OutsideText.MOST_NAME),
		java.util.Map.entry("BossReader.HEALTH", OutsideText.MOST_NAME), java.util.Map.entry("BossReader.HEALTH_TAIL", OutsideText.MOST_NAME),
		java.util.Map.entry("BossNameText.HEALTH", OutsideText.MOST_NAME), java.util.Map.entry("LootShareRule.HEALTH", OutsideText.MOST_NAME),
		java.util.Map.entry("MarketSearch.LEVELLED_ID", OutsideText.MOST_NAME), java.util.Map.entry("DungeonChestsFeature.COUNTED", OutsideText.MOST_NAME),
		java.util.Map.entry("BossDrops.AMOUNT_AT_END", OutsideText.MOST_NAME), java.util.Map.entry("BossDrops.LEVEL_AT_END", OutsideText.MOST_NAME),
		java.util.Map.entry("StorageOverlay.TITLE_NUMBER", OutsideText.MOST_NAME), java.util.Map.entry("StorageTracker.PAGE_NUMBER", OutsideText.MOST_NAME),
		java.util.Map.entry("HotmTree.SELECTED_SUFFIX", OutsideText.MOST_NAME), java.util.Map.entry("RepoRecipes.WHAT_IT_IS", OutsideText.MOST_NAME),
		java.util.Map.entry("SkyBlockPrices.SIGN_IN_FRONT", OutsideText.MOST_NAME), java.util.Map.entry("PetTracker.TRAILING_STARS", OutsideText.MOST_NAME),
		java.util.Map.entry("DungeonParse.ROOM_SECRETS", OutsideText.MOST_LINE), java.util.Map.entry("DropMessage.AMOUNT_AFTER", OutsideText.MOST_CHAT),
		java.util.Map.entry("DropMessage.MAGIC_FIND", OutsideText.MOST_CHAT), java.util.Map.entry("DropMessage.FORTUNE", OutsideText.MOST_CHAT),
		java.util.Map.entry("ItemGains.CORPSE_ITEM", OutsideText.MOST_CHAT), java.util.Map.entry("ItemGains.CORPSE_HEADER", OutsideText.MOST_CHAT),
		java.util.Map.entry("CorpseHighlightFeature.SENDER", OutsideText.MOST_CHAT));

	private static final int LONG_LINE_LENGTH = 30_000;
	private static final List<String> LINEAR = List.of("HotmTree.WAIT_TIME");

	/** Finds the patterns and times them; shared with the add-on's copy in spirit, kept here so the test needs nothing of it. */
	static final class PatternTimes {
		/**
		 * The stack every timing runs on. Smaller than any platform's default thread stack (1 MB on Windows, 2 MB in HotSpot on macOS and Linux on
		 * ARM), so a pattern that recurses once per piece of a line overflows it on every system alike, not only where the default stack is smallest.
		 */
		static final long STACK_BYTES = 256 * 1024;
		/** What {@link #time} gives for a pattern that overflowed the stack. */
		static final long OVERFLOW = Long.MAX_VALUE;

		private PatternTimes() {
		}

		/** Runs the work on a thread with a stack of {@link #STACK_BYTES}, and passes on what it returns or throws. */
		static <T> T onFixedStack(java.util.concurrent.Callable<T> work) throws Exception {
			List<T> result = new ArrayList<>(1);
			Throwable[] failure = new Throwable[1];
			Thread thread = new Thread(null, () -> {
				try {
					result.add(work.call());
				} catch (Throwable e) {
					failure[0] = e;
				}
			}, "pattern-times", STACK_BYTES);
			thread.start();
			thread.join();
			if (failure[0] instanceof Exception e) {
				throw e;
			}
			if (failure[0] instanceof Error e) {
				throw e;
			}
			return result.getFirst();
		}

		static List<String> slowOnes(ClassLoader loader, String root, String pieces, int length, long budgetNanos) throws IOException, URISyntaxException {
			List<String> slow = new ArrayList<>();
			List<String> lines = lines(pieces, length);
			for (Named named : patterns(loader, root)) {
				long worst = 0;
				String worstLine = "";
				for (String line : lines) {
					long took = time(named.pattern(), line, budgetNanos);
					if (took >= budgetNanos / 2) {
						// once more: the first run of a pattern can be slow by the machine's warming up, not by the pattern
						took = Math.min(took, time(named.pattern(), line, budgetNanos));
					}
					if (took > worst) {
						worst = took;
						worstLine = line.substring(0, Math.min(12, line.length()));
					}
					if (took >= budgetNanos) {
						break;
					}
				}
				if (System.getenv("LUMIO_PATTERN_TIMES") != null && worst > 2_000_000L) {
					System.out.println("PATTERN " + worst / 1_000_000 + " ms " + named.name() + " on \"" + worstLine + "...\"");
				}
				if (worst == OVERFLOW) {
					slow.add(named.name() + " (recurses per piece: overflows a " + STACK_BYTES / 1024 + " KB stack on \"" + worstLine + "...\")");
				} else if (worst >= budgetNanos) {
					slow.add(named.name() + " (" + worst / 1_000_000 + " ms on \"" + worstLine + "...\")");
				}
			}
			return slow;
		}

		/** Lines of one piece repeated, and of two pieces in turn, and each with a different last character, which makes a pattern try harder. */
		static List<String> lines(String pieces, int length) {
			List<String> lines = new ArrayList<>();
			int[] chars = pieces.codePoints().toArray();
			for (int a : chars) {
				for (int b : chars) {
					String unit = a == b ? Character.toString(a) : Character.toString(a) + Character.toString(b);
					String body = unit.repeat(length / unit.length());
					lines.add(body);
					lines.add(body + "\u0000");
				}
			}
			return lines;
		}

		/** @return how long a find and a whole match took, at most a little over the budget, or {@link #OVERFLOW} when the match overflowed the stack */
		static long time(Pattern pattern, String line, long budgetNanos) {
			long start = System.nanoTime();
			try {
				Matcher matcher = pattern.matcher(new Deadline(line, start + budgetNanos));
				while (matcher.find()) {
					if (matcher.end() == matcher.start() && matcher.end() >= line.length()) {
						break;
					}
				}
				matcher.reset();
				matcher.matches();
			} catch (StackOverflowError deep) {
				return OVERFLOW;
			} catch (Deadline.Over over) {
				return budgetNanos;
			} catch (RuntimeException e) {
				// a pattern that refuses this text is not slow
			}
			return System.nanoTime() - start;
		}

		record Named(String name, Pattern pattern) {
		}

		static List<Named> patterns(ClassLoader testLoader, String root) throws IOException, URISyntaxException {
			List<Named> found = new ArrayList<>();
			// the classes start in a loader of their own, so their start never touches the game's classes the other tests start in order
			ClassLoader loader = isolated();
			Enumeration<URL> dirs = testLoader.getResources(root);
			while (dirs.hasMoreElements()) {
				URL url = dirs.nextElement();
				if (!"file".equals(url.getProtocol())) {
					continue;
				}
				Path base = Path.of(url.toURI());
				Path classes = base;
				for (int i = 0; i < root.split("/").length; i++) {
					classes = classes.getParent();
				}
				// only the mod's own classes, not the tests'
				if (classes.toString().replace('\\', '/').contains("/test")) {
					continue;
				}
				Path top = classes;
				try (Stream<Path> files = Files.walk(base)) {
					for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".class"))::iterator) {
						String name = top.relativize(file).toString().replace('\\', '.').replace('/', '.').replace(".class", "");
						found.addAll(of(loader, name));
					}
				}
			}
			return found;
		}

		private static ClassLoader isolated() throws IOException {
			List<URL> urls = new ArrayList<>();
			for (String entry : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
				urls.add(Path.of(entry).toUri().toURL());
			}
			return new java.net.URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
		}

		private static List<Named> of(ClassLoader loader, String className) {
			List<Named> found = new ArrayList<>();
			try {
				Class<?> type = Class.forName(className, false, loader);
				for (Field field : type.getDeclaredFields()) {
					if (Modifier.isStatic(field.getModifiers()) && field.getType() == Pattern.class) {
						field.setAccessible(true);
						Pattern pattern = (Pattern) field.get(null);
						if (pattern != null) {
							found.add(new Named(type.getSimpleName() + "." + field.getName(), pattern));
						}
					}
				}
			} catch (Throwable e) {
				// a class that cannot start without the game holds no pattern we can reach here
			}
			return found;
		}
	}

	/** Text that stops a match once its time is over: a pattern reads it through charAt. */
	static final class Deadline implements CharSequence {
		static final class Over extends RuntimeException {
			Over() {
				super(null, null, false, false);
			}
		}

		private final String text;
		private final long until;
		private int reads;

		Deadline(String text, long until) {
			this.text = text;
			this.until = until;
		}

		@Override
		public int length() {
			return text.length();
		}

		@Override
		public char charAt(int index) {
			if ((++reads & 0xFFF) == 0 && System.nanoTime() > until) {
				throw new Over();
			}
			return text.charAt(index);
		}

		@Override
		public CharSequence subSequence(int start, int end) {
			return text.subSequence(start, end);
		}

		@Override
		public String toString() {
			return text;
		}
	}
}
