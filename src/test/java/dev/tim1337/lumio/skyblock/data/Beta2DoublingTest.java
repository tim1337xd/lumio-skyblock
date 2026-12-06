package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * The note about Beta 2's doubling: Beta 2's own store ({@link Beta2Game}) replayed through the ways a player played it, then this version's first
 * start. For each way: whether the numbers really came out too high, which sign Beta 2 left, and that the note goes to everyone from Beta 2 and to
 * nobody else. The signs alone miss players hit and alarm players who were not ({@link #theSignsAloneAreNotReliable}), which is why.
 */
class Beta2DoublingTest {
	@TempDir
	Path root;

	/** A way of playing Beta 2: its name, the games, whether its numbers came out too high, and what this version reads at its first start. */
	private record Way(String name, UnaryOperator<Beta2Game> games, boolean tooHigh, Beta2Doubling.Look look) {
	}

	/** The profile line came late: something was written under no profile, then the profile was named. */
	private static Beta2Game namedLate(Beta2Game game, String profile) {
		return game.start().join().count(40).named(profile).count(100).stay(1_000).stop();
	}

	/** The profile line came before the trackers wrote anything. */
	private static Beta2Game namedFirst(Beta2Game game, String profile) {
		return game.start().named(profile).join().count(100).stay(1_000).stop();
	}

	/** Long without a profile, counting, three writes under no profile (so a backup with counts), then named. */
	private static Beta2Game longUnnamed(Beta2Game game, String profile) {
		return game.start().join().count(50).stay(16_000).count(20).stay(16_000).count(5).stay(16_000).named(profile).count(10).stay(1_000).stop();
	}

	/** The profile was never named: counted, written under no profile, then the game closed. */
	private static Beta2Game neverNamed(Beta2Game game) {
		return game.start().join().count(100).stay(16_000).stop();
	}

	private static final List<Way> WAYS = List.of(
		new Way("one start, named before anything was written", game -> namedFirst(game, "a"), false, Beta2Doubling.Look.FROM_BETA2),
		new Way("one start, named late", game -> namedLate(game, "a"), false, Beta2Doubling.Look.FROM_BETA2),
		new Way("many starts, named late every time", game -> namedLate(namedLate(namedLate(game, "a"), "a"), "a"), false, Beta2Doubling.Look.FROM_BETA2),
		new Way("one start, long unnamed, then named", game -> longUnnamed(game, "a"), false, Beta2Doubling.Look.LEFT_BACKUP),
		new Way("long unnamed, then one more start", game -> namedLate(longUnnamed(game, "a"), "a"), true, Beta2Doubling.Look.LEFT_BACKUP),
		new Way("long unnamed, then many starts named first", game -> namedFirst(namedFirst(namedFirst(longUnnamed(game, "a"), "a"), "a"), "a"), true,
			Beta2Doubling.Look.LEFT_BACKUP),
		new Way("never named, one start", Beta2DoublingTest::neverNamed, false, Beta2Doubling.Look.SETTINGS_COPY),
		new Way("never named, two starts", game -> neverNamed(neverNamed(game)), true, Beta2Doubling.Look.SETTINGS_COPY),
		new Way("never named, then a start named first", game -> namedFirst(neverNamed(game), "a"), true, Beta2Doubling.Look.FROM_BETA2),
		new Way("never named, then a start named late", game -> namedLate(neverNamed(game), "a"), true, Beta2Doubling.Look.LEFT_BACKUP),
		new Way("Beta 1's copy, first start named first", game -> namedFirst(game.fromBeta1(500), "a"), false, Beta2Doubling.Look.FROM_BETA2),
		new Way("Beta 1's copy, first start named late", game -> namedLate(game.fromBeta1(500), "a"), false, Beta2Doubling.Look.FROM_BETA2),
		new Way("Beta 1's copy, never named, one start", game -> neverNamed(game.fromBeta1(500)), false, Beta2Doubling.Look.SETTINGS_COPY),
		new Way("Beta 1's copy, never named, then named first", game -> namedFirst(neverNamed(game.fromBeta1(500)), "a"), true,
			Beta2Doubling.Look.LEFT_BACKUP),
		new Way("several profiles, long unnamed on one, then switched", game -> namedFirst(namedLate(longUnnamed(game, "a"), "b"), "a").named("b").stay(100)
			.stop(), true, Beta2Doubling.Look.LEFT_BACKUP),
		new Way("co-op and several profiles, always named first", game -> namedFirst(namedFirst(namedFirst(game, "coop"), "b"), "coop").named("b").count(30)
			.stop(), false, Beta2Doubling.Look.FROM_BETA2),
		new Way("started, never in a world", game -> game.start().stop(), false, Beta2Doubling.Look.NONE));

	private Beta2Game replay(Way way, int index) throws IOException {
		Path folder = root.resolve("way" + index);
		Files.createDirectories(folder);
		return way.games().apply(new Beta2Game(folder));
	}

	private static boolean settingsCopy(Beta2Game game) {
		JsonObject settings = game.settings();
		return settings.has("profit") && Beta2Doubling.holdsCounts(settings.get("profit"));
	}

	@Test
	void everyWayOfBeta2() throws IOException {
		for (int i = 0; i < WAYS.size(); i++) {
			Way way = WAYS.get(i);
			Beta2Game game = replay(way, i);
			assertEquals(way.tooHigh(), game.carriedOn() > game.counted(), way.name() + ": too high (counted " + game.counted() + ", kept " + game.carriedOn() + ")");
			Path folder = root.resolve("way" + i);
			assertEquals(way.look(), Beta2Doubling.look(folder, settingsCopy(game)), way.name() + ": the sign read");
			// the first start of this version: the store reads what Beta 2 left before it cleans up, and keeps the result
			ProfitStore store = new ProfitStore(folder);
			store.settingsCopy(game.settings());
			store.play(null);
			boolean fromBeta2 = way.look() != Beta2Doubling.Look.NONE;
			assertEquals(fromBeta2, store.beta2Note(), way.name() + ": the note goes to everyone from Beta 2, and to nobody else");
			assertFalse(Files.exists(folder.resolve("unknown.json.bak")) && !Files.exists(folder.resolve("unknown.json")),
				way.name() + ": the left backup is gone after the first start");
			// the next start keeps the note until it was seen, and never looks again
			ProfitStore next = new ProfitStore(folder);
			next.play(null);
			assertEquals(fromBeta2, next.beta2Note(), way.name() + ": the note waits until seen");
			next.beta2NoteSeen();
			ProfitStore after = new ProfitStore(folder);
			after.play(null);
			assertFalse(after.beta2Note(), way.name() + ": once seen, it is gone");
		}
	}

	/** Every way whose numbers came out too high gets the note, and every way that got it came from Beta 2. */
	@Test
	void theNoteReachesEveryPlayerHit() throws IOException {
		for (int i = 0; i < WAYS.size(); i++) {
			Way way = WAYS.get(i);
			if (way.tooHigh()) {
				assertTrue(Beta2Doubling.shows(way.look()), way.name());
			}
		}
	}

	/** The signs Beta 2 leaves, if they alone decided: some players hit have none, and some not hit have one. */
	@Test
	void theSignsAloneAreNotReliable() {
		List<String> missed = new ArrayList<>();
		List<String> falseAlarms = new ArrayList<>();
		int detected = 0;
		for (Way way : WAYS) {
			boolean sign = way.look() == Beta2Doubling.Look.LEFT_BACKUP || way.look() == Beta2Doubling.Look.SETTINGS_COPY;
			if (way.tooHigh() && sign) {
				detected++;
			} else if (way.tooHigh()) {
				missed.add(way.name());
			} else if (sign) {
				falseAlarms.add(way.name());
			}
		}
		assertEquals(17, WAYS.size());
		assertEquals(6, detected, "hit, with a sign");
		assertEquals(List.of("never named, then a start named first"), missed);
		assertEquals(List.of("one start, long unnamed, then named", "never named, one start", "Beta 1's copy, never named, one start"), falseAlarms);
		assertFalse(Beta2Doubling.ONLY_WITH_SIGN, "so the note goes to everyone from Beta 2");
	}

	@Test
	void countsAreAllTimeNumbersAboveNothing() {
		assertFalse(Beta2Doubling.holdsCounts(JsonParser.parseString("{\"profit\":{\"today\":{\"coins\":5},\"lifetime\":{\"coins\":0,\"items\":{\"X\":{\"count\":0,\"price\":12.5}}}}}")));
		assertTrue(Beta2Doubling.holdsCounts(JsonParser.parseString("{\"profit\":{\"lifetime\":{\"coins\":0,\"items\":{\"X\":{\"count\":3,\"price\":12.5}}}}}")));
		assertTrue(Beta2Doubling.holdsCounts(JsonParser.parseString("{\"mithril\":{\"lifetime\":{\"coins\":-40}}}")));
		assertFalse(Beta2Doubling.holdsCounts(null));
	}

	@Test
	void aNewPlayerAndOneFromBeta1GetNoNote() throws IOException {
		Path fresh = root.resolve("fresh");
		ProfitStore store = new ProfitStore(fresh);
		store.play(null);
		assertFalse(store.beta2Note(), "nothing there before: no note");
		Path beta1 = root.resolve("beta1");
		ProfitStore fromBeta1 = new ProfitStore(beta1);
		fromBeta1.settingsCopy(JsonParser.parseString("{\"profit\":{\"lifetime\":{\"coins\":500}}}").getAsJsonObject());
		fromBeta1.play(null);
		assertFalse(fromBeta1.beta2Note(), "Beta 1 kept no profit files and had no doubling");
		// counted in this version without a profile, the settings file's copy beside it: no note, it was looked at once already
		Files.writeString(beta1.resolve("unknown.json"), "{\"mining_profit\":{\"profit\":{\"lifetime\":{\"coins\":500}}}}");
		ProfitStore later = new ProfitStore(beta1);
		later.settingsCopy(JsonParser.parseString("{\"profit\":{\"lifetime\":{\"coins\":500}}}").getAsJsonObject());
		later.play(null);
		assertFalse(later.beta2Note(), "looked at once per game folder");
	}
}
