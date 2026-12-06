package dev.tim1337.lumio.skyblock.profit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitStore;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

/** The real profit panels' numbers while the profile becomes known, changes, or stays the same: nothing lost, nothing twice, nothing in another's file. */
class ProfitProfilesTest {
	private static final String APPLE = "00000000-aaaa-4bbb-8ccc-000000000001";
	private static final String PEACH = "11111111-aaaa-4bbb-8ccc-000000000002";

	@TempDir
	Path folder;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
	}

	/** One start of the game, with the slayer and the mining panel and the store's folder. */
	private final class Game {
		final ProfitHudFeature slayer = new ProfitHudFeature(ProfitActivity.SLAYER, "slayer_profit", "", 0f);
		final ProfitHudFeature mining = new ProfitHudFeature(ProfitActivity.MINING, "mining_profit", "", 0f);
		final ProfitStore store = new ProfitStore(folder);

		Game() {
			store.add(slayer.id(), slayer.stored());
			store.add(mining.id(), mining.stored());
			slay(Slayer.REVENANT);
			store.play(null);
		}

		/** The slayer being done, as the settings file names it at a start. */
		void slay(Slayer kind) {
			JsonObject json = new JsonObject();
			json.addProperty("slayer", kind.name());
			slayer.load(json);
		}

		void boss() {
			slayer.onMessage(Component.literal("  SLAYER QUEST COMPLETE!"));
		}

		void mine(long count) {
			mining.tracker().add("MITHRIL_ORE", "Mithril", count);
		}

		long bosses(ProfitTracker.Range range) {
			return slayer.tracker().bucket(range).events;
		}

		long mithril(ProfitTracker.Range range) {
			ProfitTracker.Entry entry = mining.tracker().bucket(range).items.get("MITHRIL_ORE");
			return entry == null ? 0 : entry.count;
		}

		void holds(ProfitTracker.Range range, long bosses, long mithril) {
			assertEquals(bosses, bosses(range), "bosses, " + range);
			assertEquals(mithril, mithril(range), "mithril, " + range);
		}
	}

	private Path path(String profile) {
		return folder.resolve(ProfitStore.fileName(profile) + ".json");
	}

	private String file(String profile) throws IOException {
		return Files.readString(path(profile));
	}

	@Test
	void aProfileNeverNamedIsKeptUnderNoneAndCountedOnce() {
		Game first = new Game();
		first.boss();
		first.mine(10);
		first.store.save();
		Game second = new Game();
		second.holds(ProfitTracker.Range.LIFETIME, 1, 10);
		second.boss();
		second.store.save();
		second.store.save();
		Game third = new Game();
		third.holds(ProfitTracker.Range.LIFETIME, 2, 10);
		third.holds(ProfitTracker.Range.SESSION, 0, 0);
	}

	@Test
	void theSessionGoesOnWhenTheProfileIsNamedLate() {
		Game first = new Game();
		first.store.play(APPLE);
		first.boss();
		first.mine(10);
		first.store.save();

		Game second = new Game();
		second.boss();
		second.mine(5);
		second.store.save();
		assertTrue(Files.exists(folder.resolve("unknown.json")));
		second.store.play(APPLE);
		second.holds(ProfitTracker.Range.LIFETIME, 2, 15);
		second.holds(ProfitTracker.Range.TODAY, 2, 15);
		second.holds(ProfitTracker.Range.SESSION, 1, 5);
		assertFalse(Files.exists(folder.resolve("unknown.json")));
		second.store.save();

		Game third = new Game();
		third.store.play(APPLE);
		third.holds(ProfitTracker.Range.LIFETIME, 2, 15);
	}

	@Test
	void aSwitchKeepsTheSessionAndEveryProfilesOwnNumbers() throws IOException {
		Game game = new Game();
		game.store.play(APPLE);
		game.boss();
		game.boss();
		game.mine(10);
		game.store.play(PEACH);
		game.holds(ProfitTracker.Range.LIFETIME, 0, 0);
		game.holds(ProfitTracker.Range.TODAY, 0, 0);
		game.holds(ProfitTracker.Range.SESSION, 2, 10);
		String apple = file(APPLE);
		game.slay(Slayer.SVEN);
		game.boss();
		game.mine(3);
		game.store.save();
		assertEquals(apple, file(APPLE), "what is counted on the other profile does not reach this one's file");
		game.store.play(APPLE);
		game.holds(ProfitTracker.Range.LIFETIME, 0, 10);
		game.slay(Slayer.REVENANT);
		game.holds(ProfitTracker.Range.LIFETIME, 2, 10);
		game.holds(ProfitTracker.Range.SESSION, 2, 13);
		game.store.play(PEACH);
		game.holds(ProfitTracker.Range.LIFETIME, 0, 3);
		game.slay(Slayer.SVEN);
		game.holds(ProfitTracker.Range.LIFETIME, 1, 3);
	}

	@Test
	void aWarpOnTheSameProfileChangesNothing() throws IOException {
		Game game = new Game();
		game.store.play(APPLE);
		game.boss();
		game.mine(10);
		game.store.save();
		String before = file(APPLE);
		game.store.play(APPLE);
		game.store.play(APPLE);
		game.holds(ProfitTracker.Range.LIFETIME, 1, 10);
		game.holds(ProfitTracker.Range.SESSION, 1, 10);
		game.store.save();
		assertEquals(before, file(APPLE));
	}

	@Test
	void aFileOfTodaysFormatComesBackAsItWas() throws IOException {
		String day = LocalDate.now().toString();
		String bucket = "{\"coins\":12.5,\"spent\":2000.0,\"active_ms\":60000,\"events\":3,%s\"items\":{\"REVENANT_FLESH\":{\"name\":\"Revenant Flesh\",\"count\":64,\"price\":1100.0}}}";
		String tracker = "{\"today\":" + bucket.formatted("\"day\":\"" + day + "\",") + ",\"lifetime\":" + bucket.formatted("") + "}";
		JsonObject written = JsonParser.parseString("{\"slayer_profit\":{\"profit\":" + tracker + ",\"slayers\":{\"REVENANT\":" + tracker + ",\"SVEN\":" + tracker
			+ "}},\"mining_profit\":{\"profit\":" + tracker + "}}").getAsJsonObject();
		Files.writeString(path(APPLE), written.toString());
		Game game = new Game();
		game.store.play(APPLE);
		game.store.save();
		assertEquals(written, JsonParser.parseString(file(APPLE)));
		assertEquals(3, game.bosses(ProfitTracker.Range.LIFETIME));
		// and once more, through another profile and back
		game.store.play(PEACH);
		game.store.play(APPLE);
		assertEquals(written, game.store.collect());
	}

	@Test
	void aBrokenSlayerLeavesNothingOfTheOtherProfile() throws IOException {
		Files.writeString(path(PEACH), "{\"slayer_profit\":{\"slayers\":{\"REVENANT\":7,\"NO_SUCH_SLAYER\":{}}}}");
		Game game = new Game();
		game.store.play(APPLE);
		game.boss();
		game.store.play(PEACH);
		game.holds(ProfitTracker.Range.LIFETIME, 0, 0);
	}
}
