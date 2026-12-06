package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.api.feature.AddonPanel;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every tick, HUD and world-draw listener goes through a guard (FeatureGuard), so one that fails cannot end the game: read from the sources. A panel's
 * own render needs none, {@code HudPanelFeature.render} has it.
 */
class GuardedListenersTest {
	private static final Path ROOT = Path.of("src/main/java");
	private static final Pattern REGISTERED = Pattern.compile(
		"(?:_CLIENT_TICK|COLLECT_SUBMITS|AFTER_TRANSLUCENT_TERRAIN)\\.register\\(|HudElementRegistry\\.(?:attachElement\\w+|addFirst|addLast)\\(|ScreenEvents\\.afterExtract\\(\\w+\\)\\.register\\(");
	private static final Pattern PANEL = Pattern.compile("(?:\\w+\\.)*(\\w+)::render\\);$");
	/** Made guarded above its registration; the profit trackers are panels, registered in a loop. */
	private static final List<String> ALLOWED = List.of("afterExtract(screen).register(panelsDrawn)", "profit::render");

	@Test
	void everyListenerIsGuarded() throws IOException {
		List<String> open = new ArrayList<>();
		int guarded = 0;
		try (Stream<Path> files = Files.walk(ROOT)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
				String text = Files.readString(file);
				Matcher matcher = REGISTERED.matcher(text);
				while (matcher.find()) {
					// the first line of the listener, also where it stands on the next line
					int end = text.indexOf('\n', matcher.end());
					String head = text.substring(matcher.start(), end);
					if (head.endsWith(",") || head.endsWith("id())")) {
						head += text.substring(end, text.indexOf('\n', end + 1));
					}
					if (head.toLowerCase(Locale.ROOT).contains("guard") || ALLOWED.stream().anyMatch(head::contains) || panel(file, head)) {
						guarded++;
					} else {
						open.add(file.getFileName() + ": " + head);
					}
				}
			}
		}
		assertEquals(List.of(), open);
		assertTrue(guarded > 100, "the search still finds them: " + guarded);
	}

	private static boolean panel(Path file, String head) {
		Matcher matcher = PANEL.matcher(head);
		if (!matcher.find()) {
			return false;
		}
		String own = ROOT.relativize(file).toString().replace(".java", "").replaceAll("[/\\\\]", ".");
		for (String holder : List.of("dev.tim1337.lumio.skyblock.SkyBlockFeatures", own)) {
			try {
				// not initialized: the features need the running game
				Class<?> type = Class.forName(holder, false, GuardedListenersTest.class.getClassLoader()).getDeclaredField(matcher.group(1)).getType();
				return AddonPanel.class.isAssignableFrom(type);
			} catch (ClassNotFoundException | NoSuchFieldException e) {
				// looked for in the other one
			}
		}
		return false;
	}
}
