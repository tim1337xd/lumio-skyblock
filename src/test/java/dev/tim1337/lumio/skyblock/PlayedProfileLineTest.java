package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.ModFeatures;
import dev.tim1337.lumio.skyblock.data.PlayedProfile;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The server's line about the profile, wherever it is seen, names it once and for everyone; nobody else's line does. */
class PlayedProfileLineTest {
	private static final String APPLE = "44444444-aaaa-4bbb-8ccc-000000000001";
	private static final String PEACH = "55555555-aaaa-4bbb-8ccc-000000000002";
	private static final List<String> HEARD = new ArrayList<>();

	private final SkyBlockChatListener chat = new SkyBlockChatListener();

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ModFeatures.createAll();
		PlayedProfile.listen("test that fails", (before, named) -> {
			throw new IllegalStateException("a listener that fails");
		});
		PlayedProfile.listen("test", (before, named) -> HEARD.add(before + " > " + named + " > " + PlayedProfile.id()));
	}

	private void isNamed(String profile, String line, boolean inChatAlone) {
		String before = PlayedProfile.id();
		HEARD.clear();
		if (!inChatAlone) {
			chat.onServerMessage(Component.literal(line));
		}
		chat.onChatLine(Component.literal(line));
		assertEquals(profile, PlayedProfile.id());
		assertEquals(profile, new SkyBlockLocation().profileId());
		assertEquals(List.of(before + " > " + profile + " > " + profile), HEARD, "heard once, whoever else failed");
		// the same line after a warp
		chat.onServerMessage(Component.literal(line));
		chat.onChatLine(Component.literal(line));
		assertEquals(1, HEARD.size());
	}

	@Test
	void theLineNamesItHoweverItComes() {
		isNamed(APPLE, "Profile ID: " + APPLE, false);
		isNamed(PEACH, "Profile ID: " + PEACH, true);
		isNamed(APPLE, "§8Profile ID: " + APPLE + "§r", false);
	}

	@Test
	void aPlayersLineNamesNothing() {
		isNamed(APPLE.replace('4', '6'), "Profile ID: " + APPLE.replace('4', '6'), false);
		String before = PlayedProfile.id();
		chat.onServerMessage(Component.literal("Party > Bob: Profile ID: " + PEACH));
		chat.onChatLine(Component.literal("[123] [MVP+] Bob: Profile ID: " + PEACH));
		chat.onServerMessage(Component.literal("Profile ID: ../../evil"));
		assertEquals(before, PlayedProfile.id());
	}
}
