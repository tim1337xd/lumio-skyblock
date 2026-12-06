package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** What every store must do with a file it cannot read: go on with nothing, and keep the broken text when it saves next. */
public final class BrokenFile {
	private BrokenFile() {
	}

	/**
	 * @param read  the store's reading; it checks what it gives
	 * @param write the store's writing
	 * @param saved what the store writes after one change
	 */
	public static void isKept(Path folder, String name, Consumer<Path> read, BiConsumer<Path, String> write, String saved) throws IOException {
		int number = 0;
		for (String broken : List.of("{", "", "{\"a\": {\"b\": [1, 2")) {
			Path own = Files.createDirectory(folder.resolve("case" + number++));
			Path file = own.resolve(name + ".json");
			Files.writeString(file, broken);
			read.accept(file);
			write.accept(file, saved);
			assertEquals(saved, Files.readString(file), "the change is saved");
			assertEquals(broken, Files.readString(own.resolve(name + ".unreadable.bak")), "what could not be read is kept");
		}
	}
}
