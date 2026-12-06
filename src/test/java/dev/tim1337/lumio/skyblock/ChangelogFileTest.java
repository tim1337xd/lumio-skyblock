package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.api.Changelog;
import dev.tim1337.lumio.api.Changelog.Kind;
import dev.tim1337.lumio.api.Changelog.Release;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The add-on's changelog is readable in Lumio's format, so its tab shows in What is new, and its newest section fits the release notes. */
class ChangelogFileTest {
	@Test
	void theChangelogIsReadable() throws IOException {
		try (InputStream in = ChangelogFileTest.class.getResourceAsStream("/" + Changelog.path(SkyBlockAddon.ID))) {
			assertNotNull(in, "no changelog.txt");
			List<Release> releases = Changelog.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
			assertFalse(releases.isEmpty());
			// "In development" and the newest release: 9 entries a group at most (2026-11-30: grouped per feature, nothing cut)
			for (Release newest : releases.subList(0, Math.min(2, releases.size()))) {
				for (Kind kind : Kind.values()) {
					assertTrue(newest.of(kind).size() <= 9, newest.version() + " has more than 9 " + kind + " entries");
				}
			}
		}
	}

	/** Every entry of the newest release and of "In development" is one line of 200 characters at most (rule of 2026-11-30). */
	@Test
	void newestEntriesAreTwoHundredCharactersAtMost() throws IOException {
		try (InputStream in = ChangelogFileTest.class.getResourceAsStream("/" + Changelog.path(SkyBlockAddon.ID))) {
			int sections = 0;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				if (line.startsWith("## ") && ++sections > 2) {
					break;
				}
				if (line.startsWith("+ ") || line.startsWith("* ") || line.startsWith("! ")) {
					assertTrue(line.strip().length() <= 200, line.strip().length() + " characters: " + line);
				}
			}
		}
	}

	@Test
	void theNewestSectionHasFourHighlightsAtMostEachBeforeAnEntry() throws IOException {
		try (InputStream in = ChangelogFileTest.class.getResourceAsStream("/" + Changelog.path(SkyBlockAddon.ID))) {
			String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n");
			int sections = 0;
			int highlights = 0;
			for (int i = 0; i < lines.length; i++) {
				String line = lines[i].strip();
				if (line.startsWith("##") && ++sections > 1) {
					break;
				}
				if (line.equalsIgnoreCase("# highlight")) {
					highlights++;
					String next = i + 1 < lines.length ? lines[i + 1].strip() : "";
					assertTrue(!next.isEmpty() && "+*!".indexOf(next.charAt(0)) >= 0, "a highlight mark not right before an entry: " + next);
				}
			}
			assertTrue(highlights <= 4, highlights + " highlights in the newest section");
		}
	}
}
