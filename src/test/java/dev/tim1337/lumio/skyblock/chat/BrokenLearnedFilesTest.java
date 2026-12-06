package dev.tim1337.lumio.skyblock.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tim1337.lumio.skyblock.data.BrokenFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

/** What the suggestions learned is kept beside the new file when it cannot be read. */
class BrokenLearnedFilesTest {
	@TempDir
	Path folder;

	@Test
	void theLearnedCommands() throws IOException {
		BrokenFile.isKept(folder, "skyblock-learned-commands", file -> assertEquals(0, LearnedCommands.read(file).size()), LearnedCommands::write,
			"{\"uses\":{\"hub\":1}}");
	}

	@Test
	void theAbiphoneContacts() throws IOException {
		BrokenFile.isKept(folder, "skyblock-abiphone-contacts", file -> assertEquals(0, AbiphoneContacts.read(file).size()), AbiphoneContacts::write,
			"{\"unknown\":[\"Kat\"]}");
	}
}
