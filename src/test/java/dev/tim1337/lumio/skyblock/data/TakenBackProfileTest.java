package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.profit.ProfitHudFeature;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Map;

/** A gain taken back after a profile switch leaves the numbers of the profile played now alone: they never held it. */
class TakenBackProfileTest {
	private static final String APPLE = "22222222-aaaa-4bbb-8ccc-000000000001";
	private static final String PEACH = "33333333-aaaa-4bbb-8ccc-000000000002";
	private static final String ITEM = "TEST_TAKEN_BACK";

	@TempDir
	Path folder;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
		// its own panels listen to the gains too: there before the first gain
		assertNotNull(SkyBlockFeatures.MINING_PROFIT);
	}

	private final ProfitHudFeature mining = new ProfitHudFeature(ProfitActivity.MINING, "mining_profit", "", 0f);
	private ProfitStore store;

	@BeforeEach
	void start() throws ReflectiveOperationException {
		SkyBlock.evidence(60_000L);
		Field seen = ProfitActivity.class.getDeclaredField("lastSeen");
		seen.setAccessible(true);
		seen.setLong(ProfitActivity.MINING, System.currentTimeMillis());
		// a start of the game: no profile known yet
		Field played = PlayedProfile.class.getDeclaredField("id");
		played.setAccessible(true);
		played.set(null, null);
		store = new ProfitStore(folder);
		store.add(mining.id(), mining.stored());
	}

	private void named(String profile) {
		PlayedProfile.onMessage(Component.literal("Profile ID: " + profile));
		store.play(profile);
	}

	private long total() {
		ProfitTracker.Entry entry = mining.tracker().bucket(ProfitTracker.Range.LIFETIME).items.get(ITEM);
		return entry == null ? 0 : entry.count;
	}

	private static ItemFlow flow() throws ReflectiveOperationException {
		Field field = ItemGains.class.getDeclaredField("FLOW");
		field.setAccessible(true);
		return (ItemFlow) field.get(null);
	}

	@Test
	void itIsNotTakenFromTheOtherProfile() throws ReflectiveOperationException {
		named(PEACH);
		mining.tracker().add(ITEM, "Item", 1000);
		named(APPLE);
		flow().landed(ITEM, 64, System.currentTimeMillis());
		assertEquals(64, total());
		named(PEACH);
		assertEquals(1000, total());
		flow().sacks(Map.of(ITEM, -64L), System.currentTimeMillis());
		assertEquals(1000, total());
	}

	@Test
	void itIsStillTakenBackOnceTheSameProfileIsNamed() throws ReflectiveOperationException {
		flow().landed(ITEM, 64, System.currentTimeMillis());
		assertEquals(64, total());
		named(APPLE);
		flow().sacks(Map.of(ITEM, -64L), System.currentTimeMillis());
		assertEquals(0, total());
	}
}
